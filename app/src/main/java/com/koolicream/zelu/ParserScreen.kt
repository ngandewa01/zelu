package com.koolicream.zelu


// Which messages are not payments by Zelu's rules (OTPs, offers, declined or future debits, bill reminders,
// mandates being set up...), checked before a message is read as a payment.
// Part of Parser: these read the same normalised message text and share its patterns.

// A payment that did not happen or has not finished.
private val NOT_DONE = Regex("""\bnot\s+(?:been\s+)?(?:debited|deducted|charged)\b|\bunder process\b|\bis pending\b|\bstatus will be updated\b""", RegexOption.IGNORE_CASE)

private val CARD_BLOCKED = Regex("""\b(?:card|a/?c|account)\b[^.]{0,40}\b(?:has been|is|was)\s+(?:blocked|hotlisted|deactivated|permanently blocked)\b""", RegexOption.IGNORE_CASE)

// "...has been successfully converted into SmartEMI": the purchase was already counted when it was made.
private val CONVERTED_EMI = Regex("""\bconverted\s+(?:in)?to\s+(?:a\s+)?(?:smart\s*|easy\s*|flexi\s*)?emis?\b""", RegexOption.IGNORE_CASE)

private val CHARGES_LATER = Regex("""\bcharges?\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,50}?\bwill be (?:debited|levied|charged|recovered) separately\b""", RegexOption.IGNORE_CASE)

// The tail of a completed payment's alert that talks about something else: cashback still to come ("Cashback of
// Rs.60 will be credited within 3 days"), the next due date or the next EMI ("Next EMI of Rs.10,000 will be debited
// on 05-11-26"). A dot inside "Rs." or an amount does not end the sentence.
private val AFTER_NOTE = Regex(
    """\b(?:cashback|reward points?)\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,40}?\b(?:will|shall) be (?:credited|added|posted)\b(?:[^.]|\.(?=\d)|(?<=rs)\.)*|""" +
        """\bnext\s+(?:due|emi|instal?ment|payment|bill|debit)\b(?:[^.]|\.(?=\d)|(?<=rs)\.)*""",
    RegexOption.IGNORE_CASE,
)

// Money that has moved, after the notes above are taken out; without it the notes are the message.
private val MOVED = Regex("""\b(?:spent|withdrawn|debited|deducted|paid|sent|transferred|credited|received|deposited|refunded)\b""", RegexOption.IGNORE_CASE)

// A bank fee, interest or tax that has been put on the account or card ("Late Payment Charges ... levied on").
private val FEE_DONE = Regex("""\b(?:fees?|charges?|chgs|interest|markup|penalty|gst)\b.{0,90}?\b(?:levied|charged|posted)\s+(?:on|to)\b""", RegexOption.IGNORE_CASE)

// OTPs, offers and loan promos contain amounts too; they are not transactions.
private val SKIP = Regex(
    """\b(otp|one[- ]time password|do not share|offer|pre-?approved|loan offer|will be debited|""" +
        """will be deducted|(?:charges?|fees?|penalty) will be (?:levied|charged|imposed)|will be auto[- ]?debited|""" +
        """will be (credited|refunded|reversed)|initiated (for )?(a )?refund|refund (has been |is )?initiated|""" +
        """auto[- ]?debited on|request(ed)? (money|rs|inr)|collect request|has requested|t\s?&\s?cs?|""" +
        """terms (and|&) conditions|get\s+(rs\.?|inr|₹)|due on|due date|payment is due|is due|""" +
        """kindly pay|please pay|pay by|pay now|pay your|overdue|statement (is )?generated|""" +
        """bill generated|scheduled|recharge due|has expired|expiring|payment reminder|reminder|""" +
        """changed from (inr|rs)|limit[^.]{0,25}(changed|revised|enhanced|increased|upgraded|updated)|""" +
        """(enhanced|increased|revised|upgraded)[^.]{0,15}limit|up ?to rs|cashback up to|is waiting for|""" +
        """save \d{1,2}%|get credit|apply now|pre-?qualified|eligible for|pay instantly|smart emi|""" +
        """payable in \d|hdfcbk\.io|shrtsms|bit\.ly|tinyurl|rb\.gy|cutt\.ly|ow\.ly|is\.gd|t\.me|""" +
        """wa\.me|shorturl|lottery|lucky winner|have won|claim your prize|withdraw process|""" +
        """account (blocked|suspended)|kyc (expired|update|suspend)|vvip|consult your astro|""" +
        """astro now|bodhi|you'?re blessed|get rs [\d,]+[ -]?code|txn declined|transaction (declined|failed|unsuccessful)|""" +
        """\bdeclined\b|payment (failed|declined)|could not be processed|was unsuccessful|usage disabled|""" +
        // A loan just opened ("sanctioned loan account … installment will be of Rs …"): news, not money moving yet.
        """sanctioned loan|loan account[^.]{0,40}is opened|installment will be|instalment will be)\b""",
    RegexOption.IGNORE_CASE,
)

// An insurer saying it received your premium. Your bank's own debit message already records the payment, and the
// insurer's text has no account in it, so it must not become an account or a second payment.
private val INSURER_ACK = Regex(
    """(received your (premium )?payment|premium.{0,40}received|thank you for choosing.{0,60}insurance).{0,160}(policy|premium|insurance)|""" +
        """against policy (no\b|number)""",
    RegexOption.IGNORE_CASE,
)

// An auto-pay mandate being set up ("E-mandate registered successfully for Rs 15,000 ... First debit on 05-11")
// moves no money; the debits come later as their own messages.
private val MANDATE_SETUP = Regex(
    """\b(?:e-?mandate|mandate|auto-?pay|standing instruction)\b[^.]{0,60}\b(?:registered|created|set ?up|activated)\b|""" +
        """\bfirst debit (?:on|date|will)\b""",
    RegexOption.IGNORE_CASE,
)

// "Credits in ICICI Bank OD XX173 did not cover interest debited ... Credit min Rs 72554.34": a warning asking for money, not a payment.
private val CREDIT_ASK = Regex("""\bdid not cover\b|\bout of order\b|\bcredit\s+(?:a\s+)?min(?:imum)?\b""", RegexOption.IGNORE_CASE)

// A debit that did not go through ("NACH debit of Rs 15,432 could not be processed due to insufficient balance").
private val DEBIT_FAILED = Regex("""\b(could not be processed|bounced|dishono(?:u)?red|returned unpaid|insufficient (?:balance|funds))\b""", RegexOption.IGNORE_CASE)

// "Convert your recent purchase of Rs 7,900 into easy EMIs": an offer about a spend already recorded. (A real spend
// alert that ends with "To convert this txn to EMI give a missed call" still names the payment as spent/debited.)
private val EMI_CONVERT_OFFER = Regex("""\bconvert\b[^.]{0,80}?\b(?:into|to)\s+(?:easy\s+|no[- ]cost\s+)?emis?\b""", RegexOption.IGNORE_CASE)

private val STRONG_DONE = Regex("""\b(spent|debited|withdrawn|paid|sent|transferred|deducted)\b|\b(?:dr|cr)\.?\s*(?:with|by)?\s*(?:rs|inr|₹)""", RegexOption.IGNORE_CASE)

internal fun Parser.screen(text: String, source: String): Parser.Screen? {
    if (INSURER_ACK.containsMatchIn(text)) return null
    // Your bank's debit already records a bill payment; the biller's "payment received" would count it twice.
    // A biller's own sender (ACT, BESCOM...) is read only when it confirms a payment you made. The ledger drops that
    // note when your bank's debit for the same amount is also there, so it is never counted twice.
    val billerOnly = isBillerOnly(source)
    if (billerOnly && !isOutgoingPayment(text)) return null
    if (NOT_DONE.containsMatchIn(text) || CARD_BLOCKED.containsMatchIn(text) || CONVERTED_EMI.containsMatchIn(text)) return null
    // Text that only looks like a warning or a future step inside a real alert is set aside before the checks below.
    val safe = CHARGES_LATER.replace(SAFETY_LINE.replace(text, " "), " ")
    val core = AFTER_NOTE.replace(safe, " ")
    val check = if (MOVED.containsMatchIn(core)) core else safe
    // A fee, interest or tax put on the account is a payment that has happened, even when the message also says to pay.
    val feeDone = FEE_DONE.containsMatchIn(check) && !FUTURE_DEBIT.containsMatchIn(check)
    if (MANDATE_SETUP.containsMatchIn(text)) return null
    if (DEBIT_FAILED.containsMatchIn(text) || CREDIT_ASK.containsMatchIn(text)) return null
    if (EMI_CONVERT_OFFER.containsMatchIn(text) && !STRONG_DONE.containsMatchIn(text)) return null
    // Only count money that has actually left the account. A future auto-debit
    // ("will be debited") or a pure dues/reminder notice (no completed payment in it)
    // never counts. A completed debit that merely MENTIONS a future due date still counts.
    val future = FUTURE_DEBIT.containsMatchIn(check)
    val completed = !future && (DEBIT_DONE.containsMatchIn(check) || feeDone)
    val duesOnly = DUES_NOTICE.containsMatchIn(check) && !completed
    // A completed EMI/NACH debit survives SKIP; a future or dues-only EMI notice does not.
    val loanCredit = LOAN_CREDIT.containsMatchIn(text) && !future && !duesOnly &&
        !text.contains("disburs", ignoreCase = true)
    val isEmiDebit = (EMI_DEBIT.containsMatchIn(text) || loanCredit) && !future && !duesOnly
    val fee = if (future) null else FEE_LEVIED.find(text)
    val anyFee = feeDone || fee != null
    if (text.isEmpty() || (SKIP.containsMatchIn(check) && !isEmiDebit && !anyFee)) return null
    if (future || (duesOnly && !anyFee)) return null
    return Parser.Screen(billerOnly, feeDone, loanCredit, isEmiDebit, fee)
}

/**
 * True when the message is not a payment by Zelu's own rules (the checks parseSms starts with), as opposed to a
 * payment it could not read. Only the second kind belongs under Missed messages.
 */
fun Parser.isNotAPayment(body: String, source: String): Boolean = screen(normalize(body), source) == null
