package com.koolicream.zelu

// Balances and card limits stated in bank messages.
// Part of Parser: these read the same normalised message text and share its patterns.

// Balance-only alerts ("Available Bal in HDFC Bank A/c XX5997 ... is INR 77,617.50").
// Returns (account label, balance, received ms) or null if this isn't a balance message.
private val BAL_WORD = Regex("""\b(avail(?:able)?\.?\s*bal(?:ance)?|a/?c\s*bal(?:ance)?|current\s*balance|bal(?:ance)?\s*(?:is|:))""", RegexOption.IGNORE_CASE)

private val BAL_AMT = Regex("""bal(?:ance)?.{0,90}?(?:Rs\.?|INR|₹)\s*:?\s*(${Parser.NUM})""", RegexOption.IGNORE_CASE)

private val TXN_WORD = Regex("""\b(debited|credited|spent|withdrawn|paid|sent|received|purchase|txn|transaction)\b""", RegexOption.IGNORE_CASE)

private val TXN_BAL = Regex("""(?:avl|avail(?:able)?|current|curr|closing)\.?\s*bal(?:ance)?\.?\s*(?:is|:|-)?\s*(?:Rs\.?|INR|₹)?\s*:?\s*(${Parser.NUM})""", RegexOption.IGNORE_CASE)

// "Avl Bal Rs 32,855.00" tail on a debit/credit alert (for banks with no daily balance SMS).
fun Parser.balanceFromTxn(body: String): Double? =
    TXN_BAL.find(body.replace("\n", " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

private val TXN_LIMIT = Regex("""(?:avl|avbl|available)\.?\s*(?:cr(?:edit)?\.?\s*)?(?:lmt|limit)\.?\s*(?:is|:|-)?\s*(?:Rs\.?|INR|₹)?\s*:?\s*(${Parser.NUM})""", RegexOption.IGNORE_CASE)

// "Avl Lmt Rs 1,20,000" on a credit-card alert.
fun Parser.limitFromTxn(body: String): Double? =
    TXN_LIMIT.find(body.replace("\n", " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

private val CARD_DIGITS = Regex("""(?:card|ending(?:\s*with)?)\s*(?:no\.?\s*)?[\dXx*]*?(\d{4})\b""", RegexOption.IGNORE_CASE)

private val CARD_TOTAL_LIMIT = Regex("""credit\s*limit.{0,80}?changed\s+from\s+(?:INR|Rs\.?|₹)?\s*[\d,]+(?:\.\d+)?\s+to\s+(?:INR|Rs\.?|₹)?\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

// Any bank SMS (payment received, limit change, enquiry reply...) that states a card's limit.
// Returns (account label, amount, isTotalLimit). Available limit beats total limit in the UI.
fun Parser.cardLimit(body: String, source: String): Triple<String, Double, Boolean>? {
    val text = body.replace("\n", " ")
    val avail = TXN_LIMIT.find(text)?.groupValues?.get(1)
    val total = if (avail == null) CARD_TOTAL_LIMIT.find(text)?.groupValues?.get(1) else null
    val amt = (avail ?: total)?.replace(",", "")?.toDoubleOrNull() ?: return null
    val last4 = CARD_DIGITS.find(text)?.groupValues?.get(1) ?: return null
    var bank = bankInText(text)
    if (bank == "YESBANK") bank = "YES"
    if (bank.isEmpty()) {
        val src = source.uppercase()
        bank = SENDER_CODES.firstOrNull { codeHit(src, it.first) }?.second ?: ""
    }
    if (bank.isEmpty()) return null
    return Triple("$bank CC $last4", amt, avail == null)
}

// A message about a LOAN account ("Your Loan A/c *0126 Credited ... Avl Bal Rs:32855"): its balance is what is
// left of the loan, not money in any account of yours, so it must never become an account balance.
fun Parser.isLoanAccountText(body: String): Boolean {
    val t = body.replace("\n", " ")
    return LOAN_CREDIT.containsMatchIn(t) || LOAN_AC.containsMatchIn(t)
}

fun Parser.parseBalance(body: String, receivedMs: Long?, source: String): Triple<String, Double, Long>? {
    val text = body.replace("\n", " ").trim()
    if (isLoanAccountText(text) || TELECOM_ALERT.containsMatchIn(text)) return null
    if (!BAL_WORD.containsMatchIn(text) || TXN_WORD.containsMatchIn(text)) return null
    val amt = BAL_AMT.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
    val acct = accountOf(text, source, null)
    if (acct.isEmpty()) return null
    return Triple(acct, amt, receivedMs ?: 0L)
}

// Mobile / broadband usage alerts (voice, data, plan, recharge balance) are not a bank balance.
private val TELECOM_ALERT = Regex(
    """\b(voice call|data (?:used|balance|left|pack)|daily data|sms pack|plan (?:validity|expires?)|""" +
        """validity|talktime|main balance|recharge (?:now|pack))\b""",
    RegexOption.IGNORE_CASE,
)
