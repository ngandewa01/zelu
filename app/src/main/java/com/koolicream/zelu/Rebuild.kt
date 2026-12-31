package com.koolicream.zelu

// A rebuild (a new parser version, or "Read everything again") reads every message afresh. A payment, AutoPay or bill
// whose message is no longer in the inbox (deleted, older than the read, or brought from another phone in a backup) is
// read again from the copy of the message stored with it, so a rebuild never loses it.
object Rebuild {
    private val WS = Regex("""\s+""")

    /** messages: stored copies to read along with the inbox. keep: payments to keep exactly as stored. */
    class Plan(val messages: List<RawSms>, val keep: List<Row>)

    fun plan(inbox: List<RawSms>, rows: Collection<Row>, mandates: Collection<Mandate>, reminders: Collection<Reminder>): Plan {
        // When each text came. Some alerts carry no date ("PAYMENT ALERT! INR 7450.00 deducted ..."), so every month's reads the same.
        val inInbox = HashMap<String, MutableSet<Long>>()
        for (m in inbox) for (t in setOf(Parser.normalize(m.body), WS.replace(m.body, " ").trim())) inInbox.getOrPut(t) { HashSet() }.add(m.date)
        val copies = rows.groupingBy { it.raw }.eachCount()
        val messages = ArrayList<RawSms>()
        val keep = ArrayList<Row>()
        val seen = HashSet<String>()
        fun archive(source: String, text: String, ms: Long) {
            if (text.isBlank() || !seen.add(source.uppercase() + "|" + text + "|" + ms / DAY)) return
            messages.add(RawSms(source, text, ms))
        }
        for (r in rows) {
            // Still there: a message with these words on that day, or one for each payment with these words.
            val came = inInbox[r.raw]; val at = if (r.ms > 0) r.ms else noonOf(r.date)
            if (came != null && (came.size >= (copies[r.raw] ?: 1) || came.any { kotlin.math.abs(it - at) <= DAY })) continue
            // A payment read with a shape you taught is named after its original message, which is gone: kept as it is.
            if (r.id.startsWith("man-")) { keep.add(r); continue }
            archive(r.source, r.raw, if (r.ms > 0) r.ms else noonOf(r.date))
        }
        for (m in mandates) if (m.raw !in inInbox) archive(m.source, m.raw, m.lastMs)
        // A bill line made from an AutoPay comes back from that AutoPay; one you added yourself is stored elsewhere.
        for (r in reminders) if ((!r.id.startsWith("mand-") || '~' in r.id) && r.source != "manual" && r.raw !in inInbox) archive(r.source, r.raw, noonOf(r.dueDate))
        return Plan(messages.sortedByDescending { it.date }, keep)
    }

    private const val DAY = 86_400_000L

    /**
     * The payments just read, each under the ID it was stored with. Where several messages have the same words, the newest one read gets
     * the plain ID and the others a time after it, so a new month would take the ID of the last one, and with it what you said about it.
     */
    fun keepIds(read: List<Row>, stored: Collection<Row>): List<Row> {
        fun base(id: String) = id.substringBefore('~')
        val had = HashMap<String, String>()
        for (r in stored) if (r.id.startsWith("sms-") && r.ms > 0) had[base(r.id) + "|" + r.ms] = r.id
        val taken = HashSet<String>(); val ids = arrayOfNulls<String>(read.size)
        read.forEachIndexed { i, r -> had[base(r.id) + "|" + r.ms]?.let { if (taken.add(it)) ids[i] = it } }
        return read.mapIndexed { i, r ->
            val id = ids[i] ?: r.id.takeIf { !r.id.startsWith("sms-") || taken.add(it) } ?: (base(r.id) + "~" + r.ms / 60_000L).also { taken.add(it) }
            if (id == r.id) r else r.copy(id = id)
        }
    }

    private fun noonOf(date: String): Long = try { Dates.parse(date).timeInMillis + 12 * 3_600_000L } catch (_: Exception) { 0L }

    private val OLD_CREDIT_ID = Regex("""^ref-\d+$""")

    /** Stored credits that still carry a reference ID without the credit mark: old ID -> new ID. */
    fun creditRenames(rows: Collection<Row>): Map<String, String> =
        rows.filter { it.direction == Dir.CREDIT && OLD_CREDIT_ID.matches(it.id) }.associate { it.id to it.id + Parser.CREDIT_ID_SUFFIX }

    /** A key naming payments ("id", a split part "id#2", a pair "id1|id2") with the renamed IDs. */
    fun renameKey(key: String, renames: Map<String, String>): String =
        key.split('|').joinToString("|") { part ->
            val base = part.substringBefore('#')
            renames[base]?.let { it + part.substring(base.length) } ?: part
        }
}
