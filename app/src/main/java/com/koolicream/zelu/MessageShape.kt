package com.koolicream.zelu

/**
 * The shape of a bank message with no payee name: the sending bank and the message's words with every number taken
 * out. Two cash withdrawals at the KPHB machine share a shape ("rs withdrawn from hdfc bank card at kphb cd on avl
 * bal"); one at Hafeezpet does not. What you decide for one payment of a shape is used for the others.
 */
object MessageShape {
    const val PREFIX = "~shape:"
    private val TAIL = Regex("""(?i)\b(not\s+you|if\s+not\s+(?:done|you)|call\s+\d|sms\s+block|to\s+block)\b.*$""", RegexOption.DOT_MATCHES_ALL)
    private val PIECE = Regex("""[A-Za-z0-9]+""")

    private val TO_ACCOUNT = Regex("""(?i)\bto\s+(?:a/?c|acct|account)\s*(?:no\.?\s*)?[x*]*\d*(\d{4})\b""")
    // "for Money Transfer via HDFC Bank Online Banking", "for NEFT txn via ...": nothing says who got it.
    private val NO_ONE = Regex("""(?i)\bfor\s+(?:money\s+transfer|(?:neft|imps|rtgs)\s+(?:txn|transaction))\s+via\b""")

    /** What a choice for this payment is remembered under. A transfer to an account goes by that account, so rent to one is not rent to all;
     *  one that says nothing of who got it is remembered under nothing, and each is asked about. */
    fun key(raw: String, source: String): String? {
        val words = wordsKey(raw, source) ?: return null
        if (NO_ONE.containsMatchIn(raw)) return null
        return TO_ACCOUNT.find(raw)?.let { words + "|to" + it.groupValues[1] } ?: words
    }

    /** The key versions before 1.6.07 used, where it differs: a choice saved then still holds. */
    fun olderKey(raw: String, source: String): String? = wordsKey(raw, source)?.takeIf { it != key(raw, source) }

    private fun wordsKey(raw: String, source: String): String? {
        val body = TAIL.replace(raw, "")
        val words = PIECE.findAll(body).map { it.value.lowercase() }
            .filter { w -> w.none { it.isDigit() } && w.length >= 2 }
            .take(24).toList()
        if (words.size < 4) return null
        val bank = source.uppercase().split('-').filter { it.length >= 4 }.maxByOrNull { it.length } ?: source.uppercase()
        return PREFIX + bank + "|" + words.joinToString(" ")
    }
}
