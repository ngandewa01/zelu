package com.koolicream.zelu

import android.content.Context
import org.json.JSONObject

// The inbox side: senders you trust, payments you added by hand from a message, messages already handled,
// when the inbox was last read, the Missed count, and where reports are sent.
// Part of Storage: these use its lock and its database helpers (readKv, putKv, doc...).

fun Storage.trustedSenders(context: Context): Set<String> = synchronized(lock) { readKv(context, SENDER_FILE).keys }

fun Storage.loadTrust(context: Context) = synchronized(lock) {
    applyTrust(readKv(context, SENDER_FILE))
    Parser.taughtBanks = readKv(context, SENDER_BANK_FILE).mapValues { it.value.first }
}

private fun Storage.applyTrust(kv: Map<String, Pair<String, String>>) {
    Parser.trusted = kv.keys.toSet()
    Parser.walletSenders = kv.filter { it.value.first == "wallet" }.keys.toSet()
    Parser.otherSenders = kv.filter { it.value.first == "other" }.keys.toSet()
}

// type: "bank" (read as an account), "wallet" (spends not counted again) or "other" (read, with no account).
fun Storage.trustSender(context: Context, address: String, type: String = "bank"): Unit = synchronized(lock) {
    val kv = readKv(context, SENDER_FILE).toMutableMap()
    kv[address.uppercase()] = type to ""
    writeKv(context, SENDER_FILE, kv)
    applyTrust(kv)
}

// "Do it later" on the refund question hides that whole card for a day, then it comes back.
fun Storage.refundSnoozed(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("refund_later_until", 0L) > System.currentTimeMillis()

fun Storage.snoozeRefund(context: Context, hours: Int = 24) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putLong("refund_later_until", System.currentTimeMillis() + hours * 3_600_000L).apply()
}

// How many missed messages you have already seen, so the menu can show a dot when new ones appear.
fun Storage.missedSeen(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("missed_seen", 0)

fun Storage.setMissedSeen(context: Context, n: Int) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("missed_seen", n).apply() }

// When messages were last read, and the date of the newest bank message found. A quick read sees only recent
// messages, so the newest date seen before is kept when this read found nothing newer.
fun Storage.setReadStamp(context: Context, readAt: Long, newestBank: Long) {
    val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    sp.edit().putLong("last_read", readAt).putLong("newest_bank", maxOf(newestBank, sp.getLong("newest_bank", 0L))).apply()
}

// A bank message arrived (even with the app closed): remember its time, for the "last SMS" line on Home.
fun Storage.noteBankSms(context: Context, ms: Long) {
    val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (ms > sp.getLong("newest_bank", 0L)) sp.edit().putLong("newest_bank", ms).apply()
}

fun Storage.lastRead(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last_read", 0L)

fun Storage.newestBank(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("newest_bank", 0L)

fun Storage.reportEmail(context: Context): String {
    val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // Earlier versions saved the report address on the phone; forget it once so everyone uses the current one.
    if (!p.getBoolean("report_email_reset_v2", false)) p.edit().remove("report_email").putBoolean("report_email_reset_v2", true).apply()
    return DEFAULT_REPORT_EMAIL
}

fun Storage.setReportEmail(context: Context, email: String) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("report_email", email.trim()).apply()
}

// ---- payments you added by hand from a message Zelu couldn't read ----
fun Storage.addManualTxn(context: Context, row: Row, smsKey: String?): Unit = synchronized(lock) {
    val f = doc(context, MANUAL_TXN_FILE)
    val obj = try { if (f.exists()) f.readWithBackup { JSONObject(it) } else JSONObject() } catch (e: Exception) { CrashLog.warn("Storage.addManualTxn", e); JSONObject() }
    obj.put(row.id, rowToJson(row))
    f.writeKeepingBackup(obj.toString())
    if (smsKey != null) markSmsHandled(context, smsKey)
}

internal fun Storage.manualTxns(context: Context): Map<String, Row> {
    val f = doc(context, MANUAL_TXN_FILE)
    if (!f.exists()) return emptyMap()
    return try {
        val obj = f.readWithBackup { JSONObject(it) }; val out = HashMap<String, Row>()
        for (k in obj.keys()) out[k] = rowFromJson(obj.getJSONObject(k))
        out
    } catch (e: Exception) { CrashLog.warn("Storage.manualTxns", e); emptyMap() }
}

// A message you added as a payment, or told Zelu to stop listing.
fun Storage.markSmsHandled(context: Context, key: String): Unit = synchronized(lock) {
    val kv = readKv(context, HANDLED_FILE).toMutableMap()
    kv[key] = "1" to ""
    writeKv(context, HANDLED_FILE, kv)
}

fun Storage.handledSms(context: Context): Set<String> = synchronized(lock) { readKv(context, HANDLED_FILE).keys }
