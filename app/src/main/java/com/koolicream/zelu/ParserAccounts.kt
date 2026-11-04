package com.koolicream.zelu


// Which account a message is about: the bank, the last digits, and whether it is a card, a debit card, a loan or FASTag.
// Part of Parser: these read the same normalised message text and share its patterns.

// FASTag / toll transactions come from the FASTag wallet, not the bank account.
// "Call toll free 1800..." is a helpline, not a toll.
private val FASTAG = Regex("""\b(fastt?ag|toll(?![\s-]*free)|netc)\b""", RegexOption.IGNORE_CASE)

// Investment contributions (EPF/NPS/funds) — tracked separately, kept out of the account
// filter so they don't create phantom bank accounts.
private val INVESTMENT = Regex(
    """\b(epf|epfo|provident fund|(?:epf|pf)\s+passbook|uan|nps|tier\s?1|tier\s?2|pran|mutual fund|zerodha|""" +
        """groww|upstox|kuvera|smallcase|indmoney|demat|elss|folio|icici direct|hdfc securities|""" +
        """paytm money|angel ?one|ppf|nippon india|sovereign gold|etmoney|5paisa|motilal)\b""",
    RegexOption.IGNORE_CASE,
)

private val VPA_TOKEN = Regex("""\S+@\S+""")

// The text may name the bank only in full ("HDFC Bank", "Telangana Grameena Bank"). A short name on its own
// ("MGB", "SBI") can be a shop, a payee or a signature, so it never decides the bank: the sender does.
fun Parser.bankInText(text: String): String {
    val m = BANK.find(VPA_TOKEN.replace(text, " "))?.value ?: return ""
    val label = IndianBanks.labelFor(m)
    val at = text.indexOf(m, ignoreCase = true)
    val tail = if (at < 0) "" else text.substring(at + m.length).trimStart()
    val full = label != null || m.trim().endsWith("BANK", ignoreCase = true) || tail.startsWith("bank", ignoreCase = true)
    if (!full) return ""
    return label ?: m.uppercase().replace(" ", "").removeSuffix("BANK").ifEmpty { m.uppercase() }
}

// A real account/card tail: exactly 4 digits anchored to a mask (XX5997, ****9065)
// or an explicit a/c|account|card keyword. Avoids grabbing stray 3-digit numbers.
// A masked account tail: one or more mask chars then 4 digits (*5997, **2931, XX5997).
private val LAST4_MASK = Regex("""(?<![A-Za-z0-9])[xX*#]+\s*([\dxX*#]*\d)(?!\d)""")

private val LAST4_KW = Regex("""(?:a/?c|acct|account|card)\s*(?:no\.?|number|ending(?:\s*(?:with|in))?|is)?\s*[xX*#]*\s*([\dxX*#]*\d)(?!\d)""", RegexOption.IGNORE_CASE)

// Your account is the one money leaves FROM (debit) or lands in / TO (credit) — never the
// other party's account. "debited from a/c *5997 ... to a/c **2931" -> your a/c is 5997.
// Matches "from a/c *5997", "from HDFC Bank XX5997", etc. (a/c word optional if masked).
private val FROM_AC = Regex("""\b(?:from|frm)\b[A-Za-z:. ]{0,22}?(?:(?:a/?c|acct|account)\s*(?:no\.?|number)?\s*[xX*#]*|[xX*#]+)\s*([\dxX*#]*\d)(?!\d)""", RegexOption.IGNORE_CASE)

private val TO_AC = Regex("""\b(?:to|into|in)\b[A-Za-z:. ]{0,22}?(?:(?:a/?c|acct|account)\s*(?:no\.?|number)?\s*[xX*#]*|[xX*#]+)\s*([\dxX*#]*\d)(?!\d)""", RegexOption.IGNORE_CASE)

// A credit card is marked by an explicit "credit card" or by a spending LIMIT (debit
// cards / bank accounts show a balance, never a limit).
private val IS_CARD = Regex("""\b(credit card|\bcc\b|card ending|on card|your card|bank card|avl lmt|avl limit|available limit|credit limit)\b""", RegexOption.IGNORE_CASE)

// "debited from A/c XX5997 towards your ICICI Bank Credit Card XX9012": the card is being paid, the account is savings.
private val CARD_AS_TARGET = Regex("""\b(?:towards|to|for)\s+(?:your\s+)?[^.]{0,25}?\bcredit\s*card\b""", RegexOption.IGNORE_CASE)

// A debit card is linked to a bank account, not a separate credit-card bill.
private val DEBIT_CARD = Regex("""\b(debit card|\bdc\b)\b""", RegexOption.IGNORE_CASE)

// Digits that are NOT an account: a mobile number ("linked to mobile number XXXXX64606"), a reference number.
private val PHONE_NOISE = Regex("""\b(?:mobile|mob|phone|ph|contact|cell|registered)\s*(?:no\.?|number|num|#)?\s*[:.\-]?\s*\+?\d?[xX*#]*\s*[\d ]{4,}""", RegexOption.IGNORE_CASE)

private val REF_NOISE = Regex("""\b(?:ref(?:erence)?|utr|rrn|txn|trans(?:action)?|order|id|otp)\s*(?:no\.?|number|id|#)?\s*[:.\-]?\s*[A-Za-z]{0,6}\d{5,}""", RegexOption.IGNORE_CASE)

private val EXPLICIT_CARD = Regex("""\b(credit card|\bcc\b)""", RegexOption.IGNORE_CASE)

private val LIMIT_WORD = Regex("""\b(avl\.?\s*lmt|avl\.?\s*limit|available\s*limit|credit\s*limit|total\s*limit)""", RegexOption.IGNORE_CASE)

private val BAL_AFTER = Regex("""\b(avl\.?|available|avbl\.?|closing)\s*bal(ance)?""", RegexOption.IGNORE_CASE)

private val ATM_WORD = Regex("""\b(atm|withdrawn|withdrawal)\b""", RegexOption.IGNORE_CASE)

private val ATM_MACHINE = Regex("""\batm\b""", RegexOption.IGNORE_CASE)

private val MICRO_ATM = Regex("""\b(?:micro\s*atm|aeps)\b""", RegexOption.IGNORE_CASE)

private val AC_KEYWORD = Regex("""\b(a/?c|acct|account)\b""", RegexOption.IGNORE_CASE)

fun Parser.accountFor(body: String, source: String, direction: Dir): String =
    accountOf(WS.replace(body, " ").trim(), source, direction)

// Best-effort account label, e.g. "HDFC 5997" or "HDFC CC 1291".
fun Parser.accountOf(rawText: String, source: String, direction: Dir?): String {
    // "Do not share your card details" is the bank's warning: it says nothing about which account paid.
    val text = REF_NOISE.replace(PHONE_NOISE.replace(SAFETY_LINE.replace(rawText, " "), " "), " ")
    // The sender id names the bank first; only when it doesn't, the message text does.
    val src = source.uppercase()
    var bank = SENDER_CODES.firstOrNull { codeHit(src, it.first) }?.second ?: ""
    if (bank.isEmpty()) bank = taughtBanks[senderCore(source)] ?: ""
    if (bank.isEmpty()) bank = bankInText(rawText)
    if (bank == "YESBANK") bank = "YES"
    // Investments aren't bank accounts you spend from — keep them out of the account filter.
    if (INVESTMENT.containsMatchIn(text)) return ""
    // FASTag / toll debits come from the FASTag wallet, not the bank account.
    if (FASTAG.containsMatchIn(text)) return if (bank.isNotEmpty()) "$bank FASTag" else "FASTag"
    // Prefer the YOUR-side account: "from" on a debit, "to" on a credit.
    val directional = when (direction) {
        Dir.DEBIT -> FROM_AC.find(text)?.groupValues?.get(1)
        Dir.CREDIT -> TO_AC.find(text)?.groupValues?.get(1)
        null -> null
    }
    var last4 = directional
        ?: LAST4_KW.find(text)?.groupValues?.get(1)
        ?: LAST4_MASK.find(text)?.groupValues?.get(1) ?: ""
    // "4xxx8003": the tail is the digits after the last mask character. A full account number is shown by its end.
    last4 = last4.takeLastWhile { it.isDigit() }
    if (last4.length > 6) last4 = last4.takeLast(4)
    // "Loan A/c *0126" names the LOAN's number: that is not a savings account of yours.
    LOAN_AC.find(text)?.groupValues?.get(1)?.let { ln -> if (last4.isNotEmpty() && (last4 == ln || ln.endsWith(last4) || last4.endsWith(ln))) last4 = "" }
    // A debit card is the bank account, not a separate credit-card bill.
    // Cash from an ATM (not a micro ATM or AEPS point) is taken with a debit card, even when the message never says so.
    val atmCard = ATM_MACHINE.containsMatchIn(text) && !MICRO_ATM.containsMatchIn(text) && !EXPLICIT_CARD.containsMatchIn(text)
    val debitCard = DEBIT_CARD.containsMatchIn(text) || atmCard
    // When a debit card shows only its card number (no a/c), attribute it to the bank
    // account itself (which then folds into the main savings) rather than the card number.
    // The card number is kept so the card can be linked to its account on the Your accounts screen.
    var cardNo = ""
    if (debitCard && !AC_KEYWORD.containsMatchIn(text)) { cardNo = last4; last4 = "" }
    // A credit card is named as one or shows a spending limit. "Your card" or "block card" alone is not enough: an ATM
    // withdrawal or a message that reports an available balance belongs to a bank account.
    val explicitCard = EXPLICIT_CARD.containsMatchIn(text) || LIMIT_WORD.containsMatchIn(text)
    val weakOnly = !explicitCard && (BAL_AFTER.containsMatchIn(text) || ATM_WORD.containsMatchIn(text))
    val cardIsPayee = direction == Dir.DEBIT && directional != null && CARD_AS_TARGET.containsMatchIn(text)
    val isCard = IS_CARD.containsMatchIn(text) && !debitCard && !weakOnly && !cardIsPayee
    return when {
        bank.isNotEmpty() && last4.isEmpty() && cardNo.length in 3..4 && !isCard -> "$bank DC $cardNo"
        bank.isNotEmpty() && last4.isNotEmpty() -> "$bank ${if (isCard) "CC " else ""}$last4"
        // A card with no readable number still stays a card, so it won't merge into savings.
        bank.isNotEmpty() -> bank + if (isCard) " CC" else ""
        last4.isNotEmpty() -> (if (isCard) "CC " else "") + last4
        else -> ""
    }
}
