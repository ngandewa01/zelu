package com.koolicream.zelu

// Which senders and links Zelu trusts: the anti-phishing gate Ingest runs before a message is parsed, and the bank
// a sender id names.
// Part of Parser: these read the same normalised message text and share its patterns.

// Billers (electricity, telecom, insurers, lenders) text bill reminders, so their sender ids are let in. A biller's own
// "payment received" note repeats the debit your bank already sent, so from these senders only reminders are read.
private val BILLER_SENDERS = listOf("BESCOM", "MSEDCL", "TPDDL", "BSESRJ", "BSESYM", "TATAPW", "ADANIE", "LICIND", "BAJAJF", "JIOPAY", "JIOINF", "VFIDEA", "VIINFO", "ACTFBR", "HATHWY", "TATAPL", "MAHAGS", "IGLGAS")

internal val BILLER_NAMES = mapOf("BESCOM" to "BESCOM", "MSEDCL" to "MSEDCL", "TPDDL" to "Tata Power DDL", "BSESRJ" to "BSES Rajdhani",
    "BSESYM" to "BSES Yamuna", "TATAPW" to "Tata Power", "ADANIE" to "Adani Electricity", "LICIND" to "LIC", "BAJAJF" to "Bajaj Finance",
    "JIOPAY" to "Jio", "JIOINF" to "Jio", "VFIDEA" to "Vi", "VIINFO" to "Vi", "ACTFBR" to "ACT Fibernet", "HATHWY" to "Hathway",
    "TATAPL" to "Tata Play", "MAHAGS" to "Mahanagar Gas", "IGLGAS" to "IGL")

fun Parser.isBillerSender(address: String): Boolean {
    val a = address.uppercase()
    return BILLER_SENDERS.any { a.contains(it) }
}

/** The bank part of a sender id: "AX-MGBBNK-S" -> "MGBBNK". */
fun Parser.senderCore(source: String): String {
    val p = source.uppercase().trim().split('-').filter { it.isNotEmpty() }
    return when {
        p.size >= 3 -> p[1]
        p.size == 2 -> if (p[1].length <= 1) p[0] else p[1]
        else -> p.firstOrNull() ?: ""
    }
}

// Bank codes inside an SMS sender id (e.g. "AD-HDFCBK", "JX-UNIONB", "CBSSBI"), matched
// as a substring because the code runs into surrounding letters. Specific codes first.
internal val SENDER_CODES: List<Pair<String, String>> = listOf(
    "HDFC" to "HDFC", "ICIC" to "ICICI", "AXIS" to "AXIS", "KOTAK" to "KOTAK",
    "UBOI" to "UNION", "UBIN" to "UNION", "UNION" to "UNION",
    "CBSSBI" to "SBI", "ATMSBI" to "SBI", "SBIINB" to "SBI", "SBIPSG" to "SBI", "SBICRD" to "SBI", "SBI" to "SBI",
    "PNB" to "PNB", "BARODA" to "BOB", "BOBTXN" to "BOB", "CANBNK" to "CANARA", "CANARA" to "CANARA",
    "INDUS" to "INDUSIND", "RBLBNK" to "RBL", "AUBANK" to "AU", "BANDHAN" to "BANDHAN", "BANDAN" to "BANDHAN",
    "FEDBNK" to "FEDERAL", "IDBI" to "IDBI", "IDFC" to "IDFC", "YESBNK" to "YES", "YESBK" to "YES",
    "BOIIND" to "BOI", "INDBNK" to "INDIAN", "INDBK" to "INDIAN", "CENTBK" to "CENTRAL",
    "UCOBNK" to "UCO", "IOBCHN" to "IOB", "PAYTM" to "PAYTM", "PYTM" to "PAYTM",
    "DBS" to "DBS", "HSBC" to "HSBC", "CITI" to "CITI", "SCBANK" to "SCB", "AMEX" to "AMEX",
    "ONECRD" to "ONECARD", "SARASB" to "SARASWAT", "SURYDY" to "SURYODAY", "UTKSFB" to "UTKARSH",
    "KVBANK" to "KVB", "KARUR" to "KVB", "RBL" to "RBL", "BOB" to "BOB", "UCO" to "UCO", "IOB" to "IOB", "BOI" to "BOI",
) + IndianBanks.senderCodes

// ---- Anti-phishing gate (Ingest calls these BEFORE a message is parsed) ----
// Step 1: is the sender a bank/financial sender ID? A genuine bank/UPI alert
// carries a bank code (HDFCBK, ICICIB, SBIINB…) or a financial token. Personal
// phone numbers and promo/scam senders (astrology apps, lotteries, fake KYC) do not.
// Matched as substrings because sender headers are smooshed (e.g. "VM-HDFCBK").
private val FIN_TOKEN = Regex(
    """(BANK|BNK|BK|UPI|PAYTM|CARD|FINSERV|FINANC|NBFC|CRED|FINO|INB|MUDRA|EPF|EPFO|UAN|""" +
        """NSDL|NPS|PFRDA|PRAN|CAMS|KFIN|CDSL|MFUT|DEPOS|INVEST|SEBI)""",
    RegexOption.IGNORE_CASE,
)

// Depositories and stock exchanges (CDSL, NSDL, NSE, BSE) text about share holdings and tiny demat entries, not
// money in a bank account. Their messages are left out. (NSDL Payments Bank, "NSDLPB", is a real bank and stays in.)
private val DEMAT_SENDER = Regex("""^(CDSL|NSDL|NSE|BSE)[A-Z0-9]*$""")

fun Parser.isFinancialSender(address: String): Boolean {
    val a = address.uppercase()
    if (a in trusted) return true
    if (a.split('-').any { it != "NSDLPB" && DEMAT_SENDER.matches(it) }) return false
    if (a.none { it.isLetter() }) return false          // plain phone number -> personal
    // Real bank alerts come from a 6-letter header ("AD-HDFCBK"), sometimes with "-S" (service) or "-T" (transaction).
    // "-P" marks a promotion by rule, so offers sent from a bank's header are never read as payments.
    if (a.endsWith("-P")) return false
    if (bankLike(a)) return true
    // Airtel also runs a payments bank, so its own sender is read in full, like a bank's.
    return isBillerSender(a) || a.contains("AIRTEL")
}

/** A short code (IOB, BOB, UCO...) counts only at the start of the sender's name, so "JioBln" is not "IOB". */
internal fun Parser.codeHit(src: String, code: String): Boolean =
    if (code.length >= 4) src.contains(code)
    else { val core = senderCore(src); core.startsWith(code) || src.split('-').any { it == code } }

private fun Parser.bankLike(a: String): Boolean =
    SENDER_CODES.any { codeHit(a, it.first) } || BANK.containsMatchIn(a) || FIN_TOKEN.containsMatchIn(a)

/** A biller's own sender (BESCOM, LIC...): its bill reminders are read, but its payment notes are not payments. */
fun Parser.isBillerOnly(address: String): Boolean {
    val a = address.uppercase()
    return a !in trusted && isBillerSender(a) && !bankLike(a)
}

// Step 2: banks never send URL shorteners or throwaway short links. A message
// that carries one is spoofed / phishing even if the sender header looks bank-like.
private val SHORTENER = Regex(
    """\b(bit\.ly|tinyurl|rb\.gy|cutt\.ly|ow\.ly|is\.gd|t\.me|wa\.me|t\.co|goo\.gl|tiny\.cc|""" +
        """bit\.do|rebrand\.ly|shorturl|shrtsms|hdfcbk\.io|clck\.ru|short\.gy)\b""",
    RegexOption.IGNORE_CASE,
)

// A generic short link: scheme + a very short host + a short path code (bit.ly/aB3x).
private val SHORT_LINK = Regex("""https?://[a-z0-9-]{1,8}\.[a-z]{2,4}/[A-Za-z0-9]{3,}""", RegexOption.IGNORE_CASE)


// Banks' own short-link domains. ICICI ends every card alert with an icici.co/... link,
// which SHORT_LINK would otherwise flag; links on these exact hosts are ignored.
// Also the big banks' and card issuers' own domains, and any *.bank.in address (RBI reserves .bank.in for banks).
private val TRUSTED_LINK = Regex(
    """https?://(?:www\.)?(?:icici\.co|icicibank\.com|sbicard\.com|sbi\.co\.in|onlinesbi\.sbi|""" +
        """hdfcbank\.com|axisbank\.com|kotak\.com|yesbank\.in|airtel\.in|idfcfirstbank\.com|""" +
        """indusind\.com|aubank\.in|federalbank\.co\.in|pnbindia\.in|bankofbaroda\.in|unionbankofindia\.co\.in|""" +
        """canarabank\.com|americanexpress\.com|[a-z0-9-]+\.bank\.in)/\S*""",
    RegexOption.IGNORE_CASE,
)

// Any other bank's own link is fine too when its name is part of the sender ID (hdfcbk.io from
// HDFCBK, axisbk.com from AXISBK). Those are removed before the shortener check.
private val ANY_LINK = Regex("""(?:https?://)?(?:www\.)?([a-z0-9-]+)\.[a-z]{2,4}/\S*""", RegexOption.IGNORE_CASE)


fun Parser.hasSuspiciousLink(body: String, address: String = ""): Boolean {
    val sender = address.uppercase().filter { it.isLetterOrDigit() }
    var rest = TRUSTED_LINK.replace(body, " ")
    if (sender.isNotEmpty()) rest = ANY_LINK.replace(rest) { m ->
        val label = m.groupValues[1].uppercase().replace("-", "")
        if (label.length >= 4 && sender.contains(label)) " " else m.value
    }
    return SHORTENER.containsMatchIn(rest) || SHORT_LINK.containsMatchIn(rest)
}
