package com.koolicream.zelu

/**
 * The email sent when you report a message Zelu read wrong. Laid out for a program to read: a fixed subject start
 * ("[Zelu][Misread]"), then "key: value" lines between "---" rules, then the message (long numbers and UPI names
 * hidden) and your note last. Keep the keys stable; a reader depends on them.
 */
object ReportMail {
    const val SUBJECT_TAG = "[Zelu][Misread]"

    fun subject(r: Row, version: String): String =
        "$SUBJECT_TAG ${bankOf(r.source)} | ${r.kind.key}/${r.category} | v$version"

    fun body(r: Row, version: String, code: Long, android: Int, note: String): String = buildString {
        append("ZELU MISREAD REPORT\n")
        append("---\n")
        append("app_version: ").append(version).append(" (").append(code).append(")\n")
        append("android_sdk: ").append(android).append('\n')
        append("sender: ").append(r.source).append('\n')
        append("bank: ").append(bankOf(r.source)).append('\n')
        append("account: ").append(r.account.ifBlank { "-" }).append('\n')
        append("direction: ").append(if (r.direction == Dir.DEBIT) "debit" else "credit").append('\n')
        append("amount: ").append(String.format(java.util.Locale.US, "%.2f", r.amount)).append('\n')
        append("date: ").append(r.date).append('\n')
        append("read_kind: ").append(r.kind.key).append('\n')
        append("read_category: ").append(r.category).append('\n')
        append("read_payee: ").append(r.counterparty?.takeIf { it.isNotBlank() } ?: "-").append('\n')
        append("---\n")
        append("message:\n").append(Redact.message(r.raw)).append('\n')
        append("---\n")
        append("expected (write below):\n").append(note)
    }

    const val ACCOUNT_TAG = "[Zelu][Account]"

    /** An account read wrongly: missing, joined to the wrong one, or the wrong type. */
    fun accountSubject(key: String, type: String, version: String): String = "$ACCOUNT_TAG $key | $type | v$version"

    fun accountBody(key: String, type: String, payments: Int, version: String, code: Long, android: Int, sample: Row?): String = buildString {
        append("ZELU ACCOUNT REPORT\n")
        append("---\n")
        append("app_version: ").append(version).append(" (").append(code).append(")\n")
        append("android_sdk: ").append(android).append('\n')
        append("account: ").append(key).append('\n')
        append("type: ").append(type).append('\n')
        append("payments: ").append(payments).append('\n')
        append("sender: ").append(sample?.source ?: "-").append('\n')
        append("---\n")
        append("latest_message:\n").append(sample?.let { Redact.message(it.raw) } ?: "-").append('\n')
        append("---\n")
        append("expected (write below):\n")
    }

    /** "JK-UNIONB-S" -> "UNIONB": the bank's part of an SMS sender. */
    fun bankOf(source: String): String =
        source.uppercase().split('-').filter { it.length >= 4 }.maxByOrNull { it.length } ?: source.uppercase()
}
