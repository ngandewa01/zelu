package com.koolicream.zelu

// Payee names: cleaning a name read out of a message, and the names offered when a title looks wrong.
// Part of Parser: these read the same normalised message text and share its patterns.

// Promotional / instructional phrases that must never be treated as a payee.
private val CP_JUNK = Regex(
    """^(register|continue|enjoy|enjoying|setup|set|click|share|download|restart|your|is|""" +
        """was|will|now|pay|visit|call|the|update|info|dear|team|please|to|thank|get|go|use|""" +
        """tap|view|check|received|debited|credited|payment|paid|spent|sent|txn|transaction|""" +
        """amount|rs|inr|bal|balance|avl|available|successful|successfully|a/c|acct|account|""" +
        """report|block|dispute|verify|helpline|sms|transfer|transferred|a year|a month|year|""" +
        """month|months|annual|debit|vide|clearing|has|have|we|hi|avoid|mob bk|mob|ref|charges)\b""",
    RegexOption.IGNORE_CASE,
)

private val SALUTATION = Regex("""^(m/?s|mr|mrs|ms|dr|shri|smt|sri)\.?\s+""", RegexOption.IGNORE_CASE)

private val UPI_REF_ONLY = Regex("""(?i)^(?:upi|imps|neft)[-/ ]?[\w-]*\d{6,}$""")

private val NOT_A_PAYEE = setOf("cr", "dr", "upi", "imps", "neft", "rtgs", "you", "your", "us", "me", "self", "user")

// "towards NACH-DR-BAJAJ FINANCE LTD" -> "BAJAJ FINANCE LTD": how it was paid, not who.
private val CP_LEAD = Regex("""^(?:(?:towards|for)\s+)?(?:(?:NACH|ACH)[- ]?(?:DR|D)?[- /]+)?(?:(?:POS|UPI|IMPS|NEFT|RTGS)(?:\s+(?:from|to|txn at|at))?\s+(?=[A-Za-z]))?""", RegexOption.IGNORE_CASE)

// cleanCp runs for every "to/from/at NAME" candidate in every message, so its patterns are compiled once.
private val LEADING_THE = Regex("""^The\s+(?=[A-Z])""")

private val STAR = Regex("""\s*\*\s*""")

private val ON_DATE = Regex("""(?i)^on\s+\d.*""")

private val MASKED_WORD = Regex("""(?i)\b(?:mobile|a/?c|account|card)\b.*[x*]{3,}""")

private val MASKED_DIGITS = Regex("""[Xx*]{4,}\d""")

internal fun Parser.cleanCp(raw: String?): String? {
    val s = (raw?.trim()?.trim('.', ',', ';', ':')?.trim() ?: return null).replace(SALUTATION, "").replace(CP_LEAD, "").trim()
        // "To The Belgian Waffle Co": a capitalised "The" starts a shop's name; keep the name, drop the article.
        .replace(LEADING_THE, "").trim()
        // "GOOGLE *Bigo": a card network's marker between the gateway and the shop.
        .replace(STAR, " ").trim()
    if (s.length < 2) return null
    if (s.startsWith("through ", ignoreCase = true)) return null     // "through By Transfer", "through BULK POSTING": how, not who
    if (s.lowercase() in NOT_A_PAYEE || UPI_REF_ONLY.matches(s)) return null
    if (DATE_LIKE.matches(s) || ON_DATE.matches(s)) return null
    if (CP_JUNK.containsMatchIn(s)) return null
    // "mobile XXXXXXX288", "a/c XXXX1234": a masked number, not a name.
    if (MASKED_WORD.containsMatchIn(s) || MASKED_DIGITS.containsMatchIn(s)) return null
    // A bank/account/card string (bank name plus digits) is your own account, not a payee.
    if (BANK.containsMatchIn(s) && s.any { it.isDigit() }) return null
    return s
}

private val SUG_JUNK = setOf("rs", "inr", "upi", "call", "sms", "block", "acct", "acc", "account", "bank", "avl", "bal", "available",
    "balance", "debited", "credited", "dispute", "not", "you", "your", "info", "ref", "refund", "dear", "customer", "card", "txn",
    "transaction", "payment", "paid", "sent", "received", "transfer", "thru", "through", "via", "vide", "the", "for", "from", "with",
    "and", "total", "limit", "lmt", "convert", "missed", "know", "more", "emi", "conversion", "mob", "bk", "dont", "share", "pin", "cvv",
    "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec", "xx", "to", "on", "at", "by", "umrn", "mandate", "alert")

private val CAP_SEQ = Regex("""\b([A-Z][A-Za-z]{2,}(?: [A-Z][A-Za-z]{2,}){0,3})\b""")

private val CAMEL = Regex("""\b([a-z]+[A-Z][A-Za-z]+)\b""")

internal val VPA = Regex("""\b([A-Za-z][\w.\-]{2,})@[A-Za-z][\w.\-]*\b""")

// Names that could be the payee, read out of the SMS, best guesses first. Offered when a title looks wrong.
fun Parser.suggestTitles(body: String, current: String?): List<String> {
    val text = WS.replace(body, " ").trim()
    val found = ArrayList<String>()
    fun add(raw: String?) {
        var s = cleanCp(raw) ?: return
        s = s.split("*").first().trim()
        if (s.length < 3 || DATE_LIKE.matches(s)) return
        // "HDFC LTD UMRN": drop the filler words at the end and keep the name before them.
        val words = s.split(" ").filter { it.isNotBlank() }.dropLastWhile { it.lowercase().trim(':', '.', ',') in SUG_JUNK }
        if (words.isEmpty() || words.any { it.lowercase() in SUG_JUNK } || BANK.matches(s)) return
        s = words.joinToString(" ")
        if (s == s.uppercase() && s.any { it.isLetter() }) s = titleCase(s)
        if (found.none { it.equals(s, ignoreCase = true) } && !s.equals(current?.trim(), ignoreCase = true)) found.add(s)
    }
    if (BILLDESK.containsMatchIn(text)) add("BillDesk")
    SEMI_PAYEE.find(text)?.let { add(it.groupValues[1]) }
    FVG_PAYEE.find(text)?.let { add(it.groupValues[1]) }
    ACH_PAYEE.find(text)?.let { add(it.groupValues[1]) }
    TOWARDS_PAYEE.find(text)?.let { add(it.groupValues[1]) }
    NEFT_SENDER.find(text)?.let { add(it.groupValues[1]) }
    CP.findAll(text).forEach { add(it.groupValues[1]) }
    VPA.findAll(text).forEach { add(it.groupValues[1]) }
    CAP_SEQ.findAll(text).forEach { add(it.groupValues[1]) }
    CAMEL.findAll(text).forEach { add(it.groupValues[1]) }
    return found.take(6)
}

internal fun Parser.titleCase(s: String): String =
    s.lowercase().split(" ").joinToString(" ") { w ->
        if (w.isEmpty()) w else w.replaceFirstChar { it.uppercase() }
    }
