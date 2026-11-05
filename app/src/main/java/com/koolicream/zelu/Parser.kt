package com.koolicream.zelu

import java.util.TimeZone
import kotlin.math.abs

// Parses bank / UPI SMS alerts into transactions.
// Patterns are deliberately loose because bank SMS formats vary.
object Parser {

    // A figure as banks write it: "1,25,000.50". It starts with a digit, so "INR, 500" never reads "," as the amount.
    internal const val NUM = """\d[\d,]*(?:\.\d{1,2})?"""
    // Hindi and Tamil alerts write the rupee as "रु." and "ரூ.". "Rs" and "INR" are not the end of a longer word
    // ("2 years 3 months" is not Rs 3); a figure just before them ("500Rs") is fine.
    internal val AMOUNT = Regex("""(?:(?<![A-Za-z])(?:Rs\.?|INR\.?)|₹|रु\.?|ரூ\.?)\s*:?\s*($NUM)""", RegexOption.IGNORE_CASE)
    // "Rs.1.5 lakh", "INR 2 crore": the figure is in lakhs or crores.
    private val SCALE = Regex("""^\s*(lakhs?|lacs?|crores?)\b""", RegexOption.IGNORE_CASE)
    internal fun valueOf(m: MatchResult, text: String): Double? {
        val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val unit = SCALE.find(text.substring(m.range.last + 1))?.groupValues?.get(1)?.lowercase() ?: return v
        return Math.round(v * (if (unit.startsWith("cr")) 1e7 else 1e5) * 100) / 100.0
    }
    // "Rs.499.00 + GST Rs.89.82 has been charged", "INR 2,104.18 and GST of INR 378.75": the fee and its tax are one payment.
    private val FEE_GST = Regex(
        """(?:Rs\.?|INR\.?|₹)\s*:?\s*($NUM)\s*(?:\+|and|plus)\s*(?:[ics]gst|""" +
            """gst)\s*(?:of\s*)?(?:Rs\.?|INR\.?|₹)\s*:?\s*($NUM)""",
        RegexOption.IGNORE_CASE,
    )
    // "Never share OTP/PIN": a safety line at the end of a real alert, not an OTP message.
    internal val SAFETY_LINE = Regex(
        """\b(?:never|do not|don'?t|pls do not|please do not)\s+share\s+(?:your\s+)?(?:otp|""" +
            """pin|cvv|password|card details|bank details)(?:\s*(?:[/,]|or|and)\s*(?:your\s+)?(?:otp|pin|cvv|password|card details|bank details))*""",
        RegexOption.IGNORE_CASE,
    )
    // "Charges Rs.5.90 will be debited separately": a note about a fee to come, inside a completed transfer.
    private val GLUED = Regex("""(\d)(debited|credited)\b""", RegexOption.IGNORE_CASE)
    private val ORIGINAL_AMT = Regex("""\b(?:original|orig\.?|actual|total order)\s*(?:amt|amount|value)?\s*:?\s*$""", RegexOption.IGNORE_CASE)
    // Hinglish, Hindi and Tamil wording for money in and out.
    private val LOCAL_DEBIT = Regex("""डेबिट|नामे|\bkharch\b|\bdebit kiye\b|பற்று""", RegexOption.IGNORE_CASE)
    private val LOCAL_CREDIT = Regex("""जमा|வரவு|\bjama\b|\bcredit kiye\b""", RegexOption.IGNORE_CASE)
    // "Rs.85.00 Dr. from A/C", "Rs.25,000.00 Dr A/c 5xxxx2210": the abbreviation comes before the account, not the amount.
    private val DR_AC = Regex("""\bdr\.?\s+(?:from\s+)?(?:a/?c|acct|account)\b""", RegexOption.IGNORE_CASE)
    private val CR_AC = Regex("""\bcr\.?\s+(?:to|in)\s+(?:a/?c|acct|account)\b""", RegexOption.IGNORE_CASE)
    // "the amount ... debited ... has been refunded and credited back": money in. "earlier reversed ... has been debited again": money out.
    // "Your Debit Card XX3308 has been credited with Rs.1,200.00 towards refund from AMAZON": money in, to the card.
    private val CREDITED_BACK = Regex(
        """\b(?:has been|have been|was|is)\s+(?:refunded|reversed|credited back)\b|""" +
            """\b(?:has been|is|was)\s+credited\b[^.]{0,60}?\b(?:towards|as|for)\s+(?:a\s+)?(?:refund|reversal)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val DEBITED_AGAIN = Regex("""\bdebited again\b|\bre-?debited\b""", RegexOption.IGNORE_CASE)
    // "NEFT ... from your A/c ... has been credited to beneficiary NAME": your transfer reached them.
    private val TO_BENEFICIARY = Regex("""\bcredited to (?:the )?beneficiary\b""", RegexOption.IGNORE_CASE)
    private val AMOUNT_BARE = Regex("""\b(?:debited|credited)\s+(?:by|with|for|of)\s+($NUM)(?=\s+on\b)""", RegexOption.IGNORE_CASE)
    // Bank statement style narration: "UPI/P2A/607222223333/LANDLORD" or "UPI/607111100002/SPOTIFY".
    // Also "IMPS/629445678901/RAVI ELECTRICALS" and "UPI-629523456789-MSEDCL"; the name may be several words, and may
    // start with digits ("UPI/P2M/628163353261/101society"). Axis follows the name with "WhatsApp BAL to <number>".
    private val UPI_SLASH = Regex(
        """\b(?:UPI|IMPS|NEFT|RTGS)[/-](?:P2[AMP][/-])?\d{6,}[/-](?=\d{0,5}[A-Za-z])([A-Za-z0-9][A-Za-z0-9 .&']{1,30}?)(?=\s*(?:[.,;/(]|$)|""" +
            """\s+(?:on|avl|avbl|bal|ref|via|not|is|was|for|from|sms|call|info|txn|upi|total|whatsapp)\b|\s+-)""",
        RegexOption.IGNORE_CASE,
    )
    private val DEBIT = Regex(
        """\b(debited|debit(?!\s*card)|sent|paid|spent|withdrawn|withdrawal|deducted|purchase|thank you for using|""" +
            """used for (?:a )?transaction|(?:is|was|been) used for|(?:levied|charged|posted)\s+(?:on|to)|""" +
            """(?:txn|transaction)\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+\s+(?:on|at)|(?:imps|neft|rtgs)\b.{0,120}?\bfrom\s+(?:your\s+)?(?:a/?c|acct|account)\b.{0,90}?\bis successful|""" +
            """transferred\s+from\s+(?:your\s+)?(?:a/c|ac|acct|account)|transferred\s+(?:via|by|through|using)\s+(?:imps|neft|rtgs|upi)\s+from|""" +
            """(?:txn|transaction)\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+\s+(?:done|made))\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CREDIT = Regex("""\b(credited|credit(?!\s+(?:card|limit|lmt|bal))|thank you for (?:paying|your payment)|received|deposited|refunded?|reversed|reversal)\b""", RegexOption.IGNORE_CASE)
    // Government and regional banks abbreviate: "A/c XX9988 Dr INR 1,100.00", "is Cr with Rs.7,500.00", "Cr by Rs.3,000".
    private val DR_ABBR = Regex("""\bdr\.?\s*(?:with|by|for|of)?\s*(?=(?:rs\.?|inr\.?|₹))""", RegexOption.IGNORE_CASE)
    private val CR_ABBR = Regex("""\bcr\.?\s*(?:with|by|for|of)?\s*(?=(?:rs\.?|inr\.?|₹))""", RegexOption.IGNORE_CASE)
    // A refund, or a failed payment's money coming back ("Rs 300 reversed to your a/c", "credited ... for failed UPI txn").
    val REFUND = Regex("""\b(refund|reversed|reversal|failed\s+(?:upi\s+)?(?:txn|transaction))""", RegexOption.IGNORE_CASE)

    // "Payment of Rs X for your <service> connection ... received" is an OUTGOING bill
    // payment (the biller received your money) even though it contains the word "received".
    // "a biller/merchant received YOUR money" (you paid) vs real income ("credited to your a/c").
    private val RECV_PAYMENT = Regex("""received a?\s*payment\b""", RegexOption.IGNORE_CASE)
    // "your payment ... received", "Your Airtel bill payment of Rs.599 has been received".
    private val YOUR_PAYMENT_RECV = Regex("""\byour\b(?:\s+[a-z]+){0,3}\s+payment\b.{0,60}\breceived\b""", RegexOption.IGNORE_CASE)
    private val RECV_FROM_YOU = Regex("""\breceived from you\b""", RegexOption.IGNORE_CASE)
    private val HAS_RECEIVED = Regex("""\b(?:has been|is|was)\s+received\b""", RegexOption.IGNORE_CASE)
    private val BILLER_FOR = Regex("""\bfor your\b|\btowards your\b""", RegexOption.IGNORE_CASE)
    private val INBOUND = Regex("""\bcredited (?:to|in) your\b|\breceived in your\b|\bin your a/?c\b|\bto your a/?c\b""", RegexOption.IGNORE_CASE)

    // "Payment of Rs 1,850 for BESCOM electricity bill received via BillPay": the biller received it.
    private val PAYMENT_FOR_RECV = Regex("""\bpayment of\s*(?:rs\.?|inr|₹)\s*:?\s*[\d,]+(?:\.\d+)?\s+(?:for|towards)\b.{0,100}\breceived\b""", RegexOption.IGNORE_CASE)
    // Money landing on YOUR credit card ("received payment of Rs X towards your SBI Credit Card") settles the
    // card bill. It must stay money in, so the classifier files it as a card-bill transfer and not as a spend.
    private val TO_YOUR_CARD = Regex("""\b(?:towards|to|on|in)\s+your\b[^.]{0,30}\bcredit\s*card\b""", RegexOption.IGNORE_CASE)

    // A payment you MADE (biller confirms receipt), not income.
    internal fun isOutgoingPayment(text: String): Boolean =
        !TO_YOUR_CARD.containsMatchIn(text) && (
            RECV_PAYMENT.containsMatchIn(text) || RECV_FROM_YOU.containsMatchIn(text) ||
                YOUR_PAYMENT_RECV.containsMatchIn(text) ||
                PAYMENT_FOR_RECV.containsMatchIn(text) ||
                (HAS_RECEIVED.containsMatchIn(text) && BILLER_FOR.containsMatchIn(text) && !INBOUND.containsMatchIn(text))
            )

    // An NPS contribution ("credited to RAHUL TIER1") is money going OUT into an investment,
    // not income — flip it to a debit.
    private val INVEST_OUT = Regex("""\b(tier\s?1|tier\s?2|\bnps\b|pran)\b""", RegexOption.IGNORE_CASE)

    // "RTGS money transfer ... has been credited to <PERSON>" is the bank telling YOU a transfer you made reached them: money out.
    // "credited to your a/c" or to a masked account is the opposite, and stays money in.
    private val BENEFICIARY_CREDIT = Regex(
        """\b(?:neft|rtgs|imps)\b[^.]{0,40}\btransfer\b.{0,120}\bhas been credited to\s+(?!your\b|""" +
            """a/?c\b|account\b|[xX*#]|(?:hdfc|icici|sbi|axis|kotak|union|yes|idfc|pnb|bob|canara)\b)[A-Za-z]""",
        RegexOption.IGNORE_CASE,
    )

    // A debit that has NOT happened yet: a scheduled / future auto-debit, e.g.
    // "your EMI will be auto-debited on 5th". Money hasn't left the account.
    internal val FUTURE_DEBIT = Regex(
        """\b(will|shall|would|to|going to) be[a-z '-]{0,18}(debit|debited|deduct|deducted|charged)\b|\b(will|shall) (be )?(debit|deduct|charge)\b|""" +
            // "INSTALLMENT of RS.9731 NACH scheduled for debit on 05-apr-26 … Please maintain sufficient funds": not yet taken.
            """\bscheduled\s+(?:for\s+)?(?:debit|deduction|auto[- ]?debit|presentation|presentment)\b|\bmaintain\s+(?:sufficient|adequate|enough)\s+(?:funds|balance)\b""",
        RegexOption.IGNORE_CASE,
    )
    // A dues / reminder notice (bill due, amount payable) — not a completed payment.
    internal val DUES_NOTICE = Regex(
        """\b(is|are) due\b|\bdue (on|by|date)\b|payment (is )?due|amount due|amt due|\bpayable\b|""" +
            """please pay|kindly pay|do pay|\bpay (now|by|before|your)\b|\brepay\b|last date to pay|""" +
            """use this link\b.{0,120}\bto pay\b|\boverdue\b|\b(?:is|are|has been) scheduled\b""",
        RegexOption.IGNORE_CASE,
    )
    // Money that has ACTUALLY left the account (past tense / completed).
    internal val DEBIT_DONE = Regex(
        """\b(spent|withdrawn|withdrawal|purchased?|debited|deducted|paid|sent|transferred|w/?d)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Amounts described as a balance / limit / due are NOT the transaction amount.
    private val BALANCE_LABEL = Regex("""(bal(ance)?|avbl|avl|available|limit|o/s|outstanding|due|mandate|min(imum)? (amt|amount|due))[^.]{0,12}$""", RegexOption.IGNORE_CASE)

    // The payment's reference number. "Reference No 123456" is read too (it once was missed), but a payment's ID
    // still comes from REF_ID, the pattern IDs were always made with, so payments saved before keep their IDs and
    // everything you decided about them.
    internal val REF = Regex("""\b(?:UPI\s*Ref(?:erence)?\.?(?:\s*No\.?)?|RRN|Ref(?:erence)?\.?(?:\s*No\.?)?)\s*[:#-]?\s*(\d{6,})""", RegexOption.IGNORE_CASE)
    internal val REF_ID = Regex("""\b(?:UPI\s*Ref(?:erence)?\.?(?:\s*No\.?)?|RRN|Ref\.?(?:\s*No\.?)?)\s*[:#-]?\s*(\d{6,})""", RegexOption.IGNORE_CASE)
    internal val BANK = Regex("""\b(HDFC|SBI|ICICI|AXIS|KOTAK|IDFC|YES ?BANK|PNB|BOB|CANARA|INDUSIND|RBL|AU ?BANK|BANDHAN|FEDERAL|IDBI|UNION|UCO|IOB|DBS|HSBC|CITI|AMEX|DCB|PAYTM|IPPB|EQUITAS|UJJIVAN|SARASWAT|""" + IndianBanks.namePattern + """)\b""", RegexOption.IGNORE_CASE)

    // A UPI address such as "paytm.s20uk16@pty" belongs to the other person, so a bank name inside one is not your bank.
    private val VIRTUAL_ADDR = Regex("""(?i)\b(?:virtual address|vpa)\s+([\w.\-]+)@[\w.\-]+""")

    /** Sender id -> bank label, learned from you when you tell Zelu which bank an account belongs to. */
    @Volatile var taughtBanks: Map<String, String> = emptyMap()

    // Senders you told Zelu are your bank (Menu > Messages > Unrecognised senders). Loaded by Storage.loadTrust.
    @Volatile var trusted: Set<String> = emptySet()
    // Of those, the ones you said are wallets (their spends are not counted again) or something else.
    @Volatile var walletSenders: Set<String> = emptySet()
    @Volatile var otherSenders: Set<String> = emptySet()

    internal val CP = Regex(
        """\b(?:to|from|by|at)\s+(?:VPA\s+)?(?:M/S\.?\s*)?([\w.\-]+@[\w.\-]+|[A-Za-z][A-Za-z0-9 .&'\-*]{1,40}?)(?=\s*\(|\s+(?:on|upi|ref|refno|via|of|rs|inr)\b|[.,;]|$)""",
        RegexOption.IGNORE_CASE,
    )
    // Fallback merchant: NAME right after the amount, e.g. "INR2100.76 TOIT BREWPUB."
    private val MERCHANT_AFTER = Regex("""(?:Rs\.?|INR|₹)\s*:?\s*[\d,]+(?:\.\d{1,2})?\s+(?:to\s+|at\s+)?([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\s+(?:on|upi|ref|via|avbl|available|bal)\b|[.,;]|$)""", RegexOption.IGNORE_CASE)

    // Union Bank style: "... by Mob Bk ref no 1896..., Fvg: RAHUL S Avl Bal ..." names the payee after Fvg.
    internal val FVG_PAYEE = Regex("""\b(?:fvg|favou?ring)\s*:?\s*([A-Za-z][A-Za-z .]{1,30}?)(?=\s+(?:avl|bal|not|ref|on)\b|[.,;]|$)""", RegexOption.IGNORE_CASE)

    // ICICI account alerts name the payee between a semicolon and "credited": "...on 11-Oct-26; Akshay Medical credited."
    internal val SEMI_PAYEE = Regex("""[;:]\s*([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)\s+credited\b""", RegexOption.IGNORE_CASE)
    // Bill-desk style narration: "InfoBIL*INFT*FJ27" is a bill paid through BillDesk.
    internal val BILLDESK = Regex("""\b(?:infobil|billdesk|billdk)\b""", RegexOption.IGNORE_CASE)
    // A date is never a payee ("on 11-Oct-26").
    internal val DATE_LIKE = Regex("""^(?:on\s+)?\d{1,2}[-/ ][A-Za-z0-9]{2,9}[-/ ]\d{2,4}$""", RegexOption.IGNORE_CASE)

    // ACH / NACH mandate debits name the biller after "ACH D-" or "ACH/".
    // An auto-debit names who it went to after "towards", then its mandate number: "deducted from HDFC Bank A/C No 5997
    // towards HDFC LTD UMRN: HDFC7000…".
    private val CODE_SLASH_NAME = Regex("""\b(?:[Rr][Ee][Ff]\s*:?|[Ff][Rr][Oo][Mm])\s*[A-Z]{3,}[A-Z0-9]{6,}/([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\.\s|\.$|\.[A-Z]|\s+(?:avl|aval|charges)\b|$)""")
    private val DEPOSIT_FROM = Regex("""\b(?:deposit|credit)\s+by\s+transfer\s+from\s+([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\.\s|\.$|\s+avl\b|$)""", RegexOption.IGNORE_CASE)
    private val AFTER_DATE_SHOP = Regex("""\bon\s+\d{1,2}[-/ ](?:[A-Za-z]{3}|\d{1,2})[-/ ]\d{2,4}\s+(?:at|on)\s+([A-Za-z][A-Za-z0-9 .&'\-*]{1,40}?)(?=\s*\.(?:\s|$)|\s*,|\s+(?:avl|available|if|ref)\b|$)""", RegexOption.IGNORE_CASE)
    internal val TOWARDS_PAYEE = Regex("""\btowards\s+([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\s*(?:umrn|mandate|ref|on\s+\d|for\s+(?:umrn|mandate|loan))\b|\s*[.,;:]|$)""", RegexOption.IGNORE_CASE)
    internal val ACH_PAYEE = Regex("""ACH[ /]?D?[-/ ]+([A-Za-z][A-Za-z .&]{2,40}?)[-/]""", RegexOption.IGNORE_CASE)
    // NEFT/IMPS/RTGS strings name the sender after the bank code: "NEFT Cr-BOFA0CN6215-ACME TECHNOLOGIES PVT LTD-…".
    internal val NEFT_SENDER = Regex("""(?:NEFT|IMPS|RTGS)[^-]{0,12}[-:]\s*[A-Za-z0-9]{6,}\s*[-]\s*([A-Za-z][A-Za-z .&]{2,40}?)\s*[-]""", RegexOption.IGNORE_CASE)

    // A loan EMI debit notice (NACH / ACH / e-mandate / installment). Captured as a real
    // monthly expense even though it reads like a reminder; de-duplicated to once a month.
    internal val EMI_DEBIT = Regex(
        """\b(nach|ach|e-?mandate|installment|instalment|loan a/?c|loan ac|emi)\b.{0,70}\b(debit|debited|deduct|deducted)\b|""" +
            """\b(debit|debited|deduct|deducted)\b.{0,50}\b(nach|ach|emi|loan|installment|instalment)\b""",
        RegexOption.IGNORE_CASE,
    )
    // "Your Loan A/c *0126 Credited for Rs:72894.00 ... by BRANCH": the bank took the EMI from your own
    // account and the loan account received it. That is an EMI paid (money out), never money in.
    // Bank of India writes the same as "Rs 25535.00 Credited(TRF)Loan Coll. From4313...223 in your Ac XX0081": the loan
    // account XX0081 collected the EMI from savings. Its "Avl Bal-1764614.00" is what is left of the loan.
    internal val LOAN_CREDIT = Regex("""loan\s*a/?c.{0,40}\b(credited|credit)\b|\bcredited\b[^.]{0,20}?\bloan\s+coll(?:ection)?\b""", RegexOption.IGNORE_CASE)
    private val LOAN_COLL = Regex("""\bloan\s+coll(?:ection)?\b""", RegexOption.IGNORE_CASE)
    // The savings side of that EMI: "Debited(TRF) Loan Rec/1375110000081/MIRJA A": the loan's number ends the same (0081).
    private val LOAN_REC = Regex("""\bloan\s+rec(?:overy)?\s*/\s*\d*?(\d{4})(?!\d)""", RegexOption.IGNORE_CASE)
    internal val LOAN_AC = Regex("""loan\s*a(?:/c|c{1,2}(?:ount)?)(?:\s*(?:no|number|num)\.?)?\s*:?\s*(?:\d{0,4}[xX*#]+)?\s*\d*?(\d{3,4})\b""", RegexOption.IGNORE_CASE)

    // Canonical names, used to collapse duplicate biller confirmation SMS.
    val CANON_NAMES: Set<String> = MERCHANT_MAP.map { it.second }.toSet()

    internal val WS = Regex("""\s+""")

    internal val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    /** Added to a reference-based ID when the money came in ("ref-629112345678-cr"). */
    const val CREDIT_ID_SUFFIX = "-cr"

    // "Late payment charges of INR 1,200.00 + GST have been levied on your Axis Bank Credit Card": a fee already
    // charged, written without "debited". Booked as money out even though it also says "please pay your dues".
    internal val FEE_LEVIED = Regex(
        """\b(?:fee|fees|charges?|penalty|surcharge)\b(?:[^.]|\.\d){0,60}?\b(?:has|have)\s+been\s+(?:levied|""" +
            """charged|imposed|applied|billed|debited)\b""",
        RegexOption.IGNORE_CASE,
    )
    // Cash taken out at an ATM, micro ATM or AEPS point.
    private val CASH_OUT = Regex(
        """\b(?:atm\s*wdl|cash\s*(?:wdl|withdrawal|withdrawn)|aeps\b[^.]{0,30}withdraw|(?:withdrawn|withdrawal)\b[^.]{0,90}\b(?:atm|micro\s*atm)\b|""" +
            """\b(?:atm|micro\s*atm)\b[^.]{0,90}\b(?:withdrawn|withdrawal|debit transaction)|""" +
            // "Withdrawn Rs.10000 From HDFC Bank Card x1208 At +HAFEEZPET": money withdrawn on a card is cash, even with no "ATM".
            """\bwithdrawn\s+(?:rs\.?|inr|₹)\s*[\d,]+(?:\.\d+)?\s+from\b[^.]{0,60}\bcard\b|""" +
            // "Rs.20000 withdrawn from HDFC Bank Card x1208 at +KPHB-6": the same with the amount first.
            """(?:rs\.?|inr|₹)\s*[\d,]+(?:\.\d+)?\s+withdrawn\s+from\b[^.]{0,60}\bcard\b)""",
        RegexOption.IGNORE_CASE,
    )
    // "(SURESH PATIL)" after the other party's account: their name.
    private val NAME_BEFORE_AC = Regex("""\bto\s+(?:the\s+)?(?:beneficiary\s+)?([A-Z][A-Z.]+(?: [A-Z][A-Z.]+){0,3})\s+(?i:a/?c|acct|account)\b""")
    // "அனுப்பியவர்: முருகன் எஸ்." (Tamil), "भेजने वाला: रमेश कुमार" (Hindi): the person who sent the money.
    private val LOCAL_SENDER = Regex("""(?:அனுப்பியவர்|भेजने वाले|भेजने वाला|प्रेषक)\s*:?\s*([\p{L}\p{M}]+(?: [\p{L}\p{M}]+\.?){0,3}?)(?=\s*(?:\.\s|\.?$|,|\|))""")
    private val PAREN_NAME = Regex("""(?:a/?c|acct|account)\s*(?:no\.?)?\s*[xX*#]*\d+\s*\(([A-Za-z][A-Za-z .]{2,40})\)""", RegexOption.IGNORE_CASE)
    // Money that a lender sent you: a loan, not income (the classifier files it as a loan transfer).
    val LOAN_DISBURSAL = Regex("""\bdisburs(?:ed|al|ement)\b""", RegexOption.IGNORE_CASE)

    /** The foreign-currency amount behind a payment, when its message gave one ("USD 25.00 spent ..."). */
    fun foreign(raw: String): Fx.Spend? {
        val text = WS.replace(raw, " ").trim()
        val fx = Fx.find(text) ?: return null
        val inr = AMOUNT.findAll(text).any { !BALANCE_LABEL.containsMatchIn(text.substring(0, it.range.first)) }
        return if (inr) fx.copy(estimated = false) else fx
    }

    /** The message as a payment stores it: on one line, and "Rs.2000.00debited" spaced (some banks leave out the space). */
    fun normalize(body: String): String = WS.replace(body, " ").trim().replace(GLUED, "$1 $2")

    // What the first checks of a message found: null when it is set aside on purpose (a declined or failed attempt, an
    // OTP or offer, a debit still to come, a bill reminder...), otherwise what reading it needs.
    internal class Screen(val billerOnly: Boolean, val feeDone: Boolean, val loanCredit: Boolean, val isEmiDebit: Boolean, val fee: MatchResult?)

    // "Service charges for A/c no. XX7865 for May 24: … Total: INR 1103.54": the bank listing the charges it took.
    // One payment of the total, named for what it is (the separate figures inside are parts of it, never income).
    private val SERVICE_NOTICE = Regex("""(?i)^\s*service\s+charges?\s+for\s+a/?c""")
    private val TOTAL_AMT = Regex("""(?i)\btotal\s*:?\s*(?:inr|rs\.?|₹)\s*($NUM)""")
    // Fees a bank or card takes, named plainly so they stand out: "Dr Card Charges ANNUAL" is a card's annual fee.
    private val CHARGE_NAMES = listOf(
        Regex("""(?i)\b(?:dr|debit)\s+card\s+charges?\b|\bannual\s+maintenance\s+charges?\b[^.]{0,40}\bdebit\s+card\b""") to "Debit card charges",
        Regex("""(?i)\bannual\s+maintenance\s+charges?\b|\bamc\b""") to "Annual maintenance charges",
        Regex("""(?i)\bcredit\s+card\s+(?:charges?|annual\s+fee)\b""") to "Credit card charges",
        Regex("""(?i)\bcard\s+charges?\b|\bannual\s+(?:fee|charges?)\b""") to "Card charges",
        Regex("""(?i)\bsms\s+(?:alert\s+)?charges?\b""") to "SMS charges",
        Regex("""(?i)\b(?:min(?:imum)?\s+bal(?:ance)?|non[- ]?maintenance)\b[^.]{0,20}\b(?:charges?|chrgs?|chgs?)\b""") to "Minimum balance charges",
        // "SMSChrgsOCT-DEC25": the quarter runs straight on, so no word boundary after "Chrgs".
        Regex("""(?i)\bsms\s*(?:chg|chrg|charge)s?""") to "SMS charges",
        Regex("""(?i)\b(?:nach|ecs|cheque|chq)\s*(?:/\s*ecs)?\s+return\b""") to "Return charges",
        Regex("""(?i)\blate\s+(?:payment\s+)?(?:fee|charges?)\b""") to "Late payment fee",
    )

    // Airtel Payments Bank: "Your transaction of amount 2000.0 against AEPS Cash Withdrawal … is successful" (no "Rs").
    private val AEPS_AMOUNT = Regex("""(?i)\btransaction\s+of\s+amount\s+($NUM)\s+against\s+(AEPS\s+cash\s+withdrawal)""")

    fun parseSms(body: String, receivedMs: Long?, source: String): Txn? {
        val text = normalize(body).let { t -> AEPS_AMOUNT.replace(t) { m -> "Rs " + m.groupValues[1] + " debited for " + m.groupValues[2] } }
        if (SERVICE_NOTICE.containsMatchIn(text)) {
            val amt = TOTAL_AMT.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
            val date = paymentDate(parseDate(text, receivedMs), receivedMs)
            return Txn("sms-" + hash("$date|$amt|debit|$text"), date, paiseOf(amt), Dir.DEBIT, "Service charges", null, text, source,
                accountOf(text, source, Dir.DEBIT), receivedMs ?: 0L)
        }
        val sc = screen(text, source) ?: return null
        val billerOnly = sc.billerOnly
        val feeDone = sc.feeDone
        val loanCredit = sc.loanCredit
        val isEmiDebit = sc.isEmiDebit
        val fee = sc.fee

        // Direction, from the earliest transaction keyword present.
        val d = listOfNotNull(DEBIT.find(text), DR_ABBR.find(text), DR_AC.find(text), LOCAL_DEBIT.find(text)).minByOrNull { it.range.first }
        val c = listOfNotNull(CREDIT.find(text), CR_ABBR.find(text), CR_AC.find(text), LOCAL_CREDIT.find(text)).minByOrNull { it.range.first }
        var direction: Dir
        val keywordIndex: Int
        when {
            fee != null && c == null -> {
                direction = Dir.DEBIT; keywordIndex = fee.range.first
            }
            d != null && (c == null || d.range.first < c.range.first) -> {
                direction = Dir.DEBIT; keywordIndex = d.range.first
            }
            c != null -> {
                direction = Dir.CREDIT; keywordIndex = c.range.first
            }
            else -> return null
        }
        // A biller confirming it received your bill payment is money going OUT.
        if (direction == Dir.CREDIT && (isOutgoingPayment(text) || INVEST_OUT.containsMatchIn(text) || BENEFICIARY_CREDIT.containsMatchIn(text))) direction = Dir.DEBIT
        if (direction == Dir.CREDIT && (TO_BENEFICIARY.containsMatchIn(text) || DEBITED_AGAIN.containsMatchIn(text))) direction = Dir.DEBIT
        if (billerOnly) direction = Dir.DEBIT
        // "INR 799.00 debited ... on 12-Oct for AJIO has been refunded and credited back": the message is about the money coming back.
        if (direction == Dir.DEBIT && CREDITED_BACK.containsMatchIn(text) && !DEBITED_AGAIN.containsMatchIn(text)) direction = Dir.CREDIT
        if (loanCredit) direction = Dir.DEBIT

        // Pick the amount nearest the transaction keyword, skipping balance/limit figures.
        var amounts = AMOUNT.findAll(text).toList()
        // Some banks (SBI UPI) write the amount with no currency: "debited by 320.0 on date ...".
        if (amounts.isEmpty()) amounts = AMOUNT_BARE.findAll(text).toList()
        val notBalance = amounts.filter { m ->
            val pre = text.substring(0, m.range.first)
            !BALANCE_LABEL.containsMatchIn(pre)
        }
        // "USD 25.00 spent ... Avl Lmt Rs.1,35,000": the only rupee figure is the limit. Book the foreign amount
        // at an estimate instead (the payment is shown as foreign), never the limit.
        val fx = if (notBalance.isEmpty()) Fx.find(text) else null
        if (amounts.isEmpty() && fx == null) return null
        val feeGst = if (feeDone) FEE_GST.find(text) else null
        val amount = fx?.inr ?: feeGst?.let { m ->
            val a = m.groupValues[1].replace(",", "").toDoubleOrNull(); val g = m.groupValues[2].replace(",", "").toDoubleOrNull()
            if (a != null && g != null) Math.round((a + g) * 100) / 100.0 else null
        } ?: run {
            // "Partial refund of Rs.450 (original amt Rs.1,899)": the original amount is context, not this payment.
            val pool0 = if (notBalance.isNotEmpty()) notBalance else amounts
            val pool = pool0.filter { !ORIGINAL_AMT.containsMatchIn(text.substring(0, it.range.first)) }.ifEmpty { pool0 }
            val chosen = pool.minByOrNull { abs(it.range.first - keywordIndex) } ?: pool.first()
            valueOf(chosen, text)
        } ?: return null
        if (amount <= 0.0) return null

        val date = paymentDate(parseDate(text, receivedMs), receivedMs)
        val ref = REF.find(text)?.groupValues?.get(1)
        val idRef = REF_ID.find(text)?.groupValues?.get(1)
        // Prefer a known merchant (clean, groups duplicates); then the ACH biller name;
        // then the generic "to/at NAME" and "after-amount NAME" fallbacks, junk filtered out.
        var counterparty = canonicalMerchant(text)
        // "a/c linked to virtual address paytm.s20uk16@pty is credited": the payee is that UPI address.
        if (counterparty == null) counterparty = VIRTUAL_ADDR.find(text)?.groupValues?.get(1)?.takeIf { it.length >= 3 }
        if (counterparty == null) {
            counterparty = ACH_PAYEE.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) }
        }
        if (counterparty == null) {
            counterparty = FVG_PAYEE.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) }
        }
        // PNB: "via NEFT Ref:PUNBX26260555045/TIYA GARMENTS." and "thru NEFT from AXISCN1497337454/RAZORPAY PAYMENTS PVT."
        if (counterparty == null) counterparty = CODE_SLASH_NAME.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
        // SBI: "Credited INR 5,844.00 on 01/01/25 -Deposit by transfer from LISTENER SUPREME SOL. Avl Bal": who sent it.
        if (counterparty == null) counterparty = DEPOSIT_FROM.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
        // "spent using ICICI Bank Card XX8003 on 20-Oct-26 on Google Play.": the shop comes after the date.
        if (counterparty == null && direction == Dir.DEBIT) counterparty = AFTER_DATE_SHOP.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
        if (counterparty == null && direction == Dir.DEBIT) counterparty = TOWARDS_PAYEE.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }?.let { titleCase(it) }
        if (counterparty == null && BILLDESK.containsMatchIn(text)) counterparty = "BillDesk"
        if (counterparty == null) {
            counterparty = SEMI_PAYEE.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
                ?.let { if (it == it.uppercase()) titleCase(it) else it }
        }
        if (counterparty == null) {
            counterparty = NEFT_SENDER.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) }
        }
        if (counterparty == null) counterparty = UPI_SLASH.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
            ?.let { if (it == it.uppercase()) titleCase(it) else it }
        // "to RAJESH KUMAR A/c XX4450", "credited to beneficiary ANJALI SINGH A/c XXXX7781": the other person, named before their account.
        if (counterparty == null && direction == Dir.DEBIT) counterparty = NAME_BEFORE_AC.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }?.let { titleCase(it) }
        if (counterparty == null) counterparty = LOCAL_SENDER.find(text)?.groupValues?.get(1)?.trim()?.trimEnd('.')?.takeIf { it.length >= 2 }
        if (counterparty == null) counterparty = PAREN_NAME.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
        // Scan all "to/from/by/at NAME" matches and take the first real one (skips "by Rs …").
        if (counterparty == null) counterparty = CP.findAll(text).firstNotNullOfOrNull { cleanCp(it.groupValues[1]) }
        if (counterparty == null) counterparty = cleanCp(MERCHANT_AFTER.find(text)?.groupValues?.get(1))

        // A biller's own note names that biller, not the customer ID in it.
        if (billerOnly) counterparty = canonicalMerchant(text) ?: BILLER_NAMES.entries.firstOrNull { source.uppercase().contains(it.key) }?.value ?: counterparty
        // For a loan EMI, name the payee after the loan account ("HDFC Loan 448") so each
        // loan is distinct in the ledger — without the loan number polluting the account filter.
        if (isEmiDebit) {
            LOAN_AC.find(text)?.groupValues?.get(1)?.let { ln ->
                val bk = bankInText(text)
                counterparty = (if (bk.isNotEmpty()) "$bk " else "") + "Loan $ln"
            }
        }
        // "Loan Rec/1375110000081" (the EMI leaving savings) and "Loan Coll." (the loan account receiving it) name the loan by
        // the bank that sent them and the loan's last four digits, so both sides are the same loan.
        val loanBank = accountOf(text, source, Dir.CREDIT).substringBefore(' ')
        val collNo = if (loanCredit && LOAN_COLL.containsMatchIn(text) && LOAN_AC.find(text) == null)
            accountOf(text, source, Dir.CREDIT).substringAfterLast(' ').takeIf { it.length == 4 && it.all(Char::isDigit) } else null
        if (collNo != null && loanBank.isNotEmpty()) counterparty = "$loanBank Loan $collNo"
        if (isEmiDebit && LOAN_AC.find(text) == null && loanBank.isNotEmpty())
            LOAN_REC.find(text)?.groupValues?.get(1)?.let { counterparty = "$loanBank Loan $it" }
        // A loan account's own message ("Loan Account XXXXX48453 has been Debited ...") is named after the loan.
        if (counterparty == null || counterparty == "CR" || counterparty == "DR") {
            LOAN_AC.find(text)?.groupValues?.get(1)?.let { ln ->
                val bk = bankInText(text)
                counterparty = (if (bk.isNotEmpty()) "$bk " else "") + "Loan $ln"
            }
        }

        if (direction == Dir.DEBIT && counterparty.isNullOrBlank()) CHARGE_NAMES.firstOrNull { it.first.containsMatchIn(text) }?.let { counterparty = it.second }
        // Cash taken out is one payee, "Cash withdrawal", whether the message says ATM, card, micro ATM or AEPS, and never
        // the machine's code ("ATM S1BW000123 THANE").
        if (direction == Dir.DEBIT && fee == null && CASH_OUT.containsMatchIn(text)) counterparty = "Cash withdrawal"
        // EPFO texts from its own sender ("AD-EPFOHO-S"): that is the PF, whatever the wording. Banks also say "passbook".
        val epfo = senderCore(source).startsWith("EPFO")
        if (epfo) counterparty = "EPF"

        // A loan-account credit ("Your Loan A/c *0126 Credited") is the loan's own account, kept apart from your
        // savings so the loan shows under Loans. Without a loan number it falls back to the bank alone.
        // The number in a biller's note is your customer ID with that biller, not a bank account.
        val account = if (billerOnly || epfo) ""
        else if (collNo != null && loanBank.isNotEmpty()) "$loanBank Loan $collNo"
        else if (loanCredit) LOAN_AC.find(text)?.groupValues?.get(1)?.let { n -> accountOf(text, source, direction).substringBefore(' ') + " Loan " + n }
            ?: accountOf(text, source, direction).substringBefore(' ')
        else accountOf(text, source, direction)

        // A refund or reversal often quotes the reference of the payment it undoes, and a transfer between your own accounts
        // carries one reference on both banks' messages: the money coming in gets its own ID, so neither replaces the other.
        val id = if (idRef != null) "ref-$idRef" + (if (direction == Dir.CREDIT) CREDIT_ID_SUFFIX else "")
        else "sms-" + hash("$date|$amount|${direction.key}|$text")   // .key: the same ids as before the enum

        return Txn(id, date, paiseOf(amount), direction, counterparty, ref, text, source, account, receivedMs ?: 0L)
    }

    // For the "add by hand" screen: the first rupee amount in a message, and the account it names.
    fun firstAmount(body: String): Double? =
        AMOUNT.find(WS.replace(body, " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    // Non-cryptographic 32-bit string hash (cyrb53-style) to dedupe SMS without a ref.
    internal fun hash(s: String): String {
        var h1 = 0xdeadbeef.toInt()
        var h2 = 0x41c6ce57
        for (ch in s) {
            val code = ch.code
            h1 = (h1 xor code) * -1640531535
            h2 = (h2 xor code) * 1597334677
        }
        h1 = (h1 xor (h1 ushr 16)) * -2048144789 xor ((h2 xor (h2 ushr 13)) * -1028477387)
        h2 = (h2 xor (h2 ushr 16)) * -2048144789 xor ((h1 xor (h1 ushr 13)) * -1028477387)
        val value = 4294967296L * (2097151 and h2).toLong() + (h1.toLong() and 0xFFFFFFFFL)
        return value.toString(36)
    }
}
