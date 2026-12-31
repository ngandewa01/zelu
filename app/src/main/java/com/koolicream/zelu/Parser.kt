package com.koolicream.zelu

import java.text.SimpleDateFormat
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

// Parses bank / UPI SMS alerts into transactions.
// Patterns are deliberately loose because bank SMS formats vary.
object Parser {

    // Hindi and Tamil alerts write the rupee as "रु." and "ரூ.".
    private val AMOUNT = Regex("""(?:Rs\.?|INR\.?|₹|रु\.?|ரூ\.?)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    // "Rs.1.5 lakh", "INR 2 crore": the figure is in lakhs or crores.
    private val SCALE = Regex("""^\s*(lakhs?|lacs?|crores?)\b""", RegexOption.IGNORE_CASE)
    private fun valueOf(m: MatchResult, text: String): Double? {
        val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val unit = SCALE.find(text.substring(m.range.last + 1))?.groupValues?.get(1)?.lowercase() ?: return v
        return Math.round(v * (if (unit.startsWith("cr")) 1e7 else 1e5) * 100) / 100.0
    }
    // "Rs.499.00 + GST Rs.89.82 has been charged", "INR 2,104.18 and GST of INR 378.75": the fee and its tax are one payment.
    private val FEE_GST = Regex(
        """(?:Rs\.?|INR\.?|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)\s*(?:\+|and|plus)\s*(?:[ics]gst|""" +
            """gst)\s*(?:of\s*)?(?:Rs\.?|INR\.?|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    // A bank fee, interest or tax that has been put on the account or card ("Late Payment Charges ... levied on").
    private val FEE_DONE = Regex("""\b(?:fees?|charges?|chgs|interest|markup|penalty|gst)\b.{0,90}?\b(?:levied|charged|posted)\s+(?:on|to)\b""", RegexOption.IGNORE_CASE)
    // "Never share OTP/PIN": a safety line at the end of a real alert, not an OTP message.
    private val SAFETY_LINE = Regex(
        """\b(?:never|do not|don'?t|pls do not|please do not)\s+share\s+(?:your\s+)?(?:otp|""" +
            """pin|cvv|password|card details|bank details)(?:\s*(?:[/,]|or|and)\s*(?:your\s+)?(?:otp|pin|cvv|password|card details|bank details))*|""" +
            // "Pay ... by 23-Dec. Ignore if paid.": a reminder's sign-off, not a payment that happened.
            """\b(?:please\s+|kindly\s+|pls\s+)?ignore\s+if\s+(?:already\s+)?paid\b|\bif\s+(?:already\s+)?paid,?\s+(?:please\s+|kindly\s+)?ignore\b""",
        RegexOption.IGNORE_CASE,
    )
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
    // "Charges Rs.5.90 will be debited separately": a note about a fee to come, inside a completed transfer.
    private val GLUED = Regex("""(\d)(debited|credited)\b""", RegexOption.IGNORE_CASE)
    private val ORIGINAL_AMT = Regex("""\b(?:original|orig\.?|actual|total order)\s*(?:amt|amount|value)?\s*:?\s*$""", RegexOption.IGNORE_CASE)
    private val NOTHING_DUE = Regex("""\b(?:total\s*)?(?:amt|amount)\s*due\s*:?\s*(?:Rs\.?|INR|₹)\s*0(?:\.0+)?(?![\d.,]*[1-9])|\bno payment is required\b""", RegexOption.IGNORE_CASE)
    private val CHARGES_LATER = Regex("""\bcharges?\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,50}?\bwill be (?:debited|levied|charged|recovered) separately\b""", RegexOption.IGNORE_CASE)
    // A payment that did not happen or has not finished.
    // "was not paid", "did not go through", "timed out", "was abandoned", "No money was debited", Hindi "असफल" (failed) and
    // "डेबिट नहीं" (not debited) are failures too: nothing left the account.
    private val NOT_DONE = Regex(
        """\bnot\s+(?:been\s+)?(?:debited|deducted|charged)\b|\bunder process\b|\bis pending\b|\bstatus will be updated\b|""" +
            """\bdid\s+not\s+go\s+through\b|\btimed\s+out\b|\bwas\s+abandoned\b|\baborted\b|""" +
            """\bno\s+(?:money|amount|funds?)\s+(?:was\s+|has\s+been\s+|is\s+)?(?:debited|deducted|spent|charged|taken)\b|असफल|डेबिट\s+नहीं""",
        RegexOption.IGNORE_CASE,
    )
    // "Your EMI ... was not paid", "was not approved": nothing left the account. Kept apart from NOT_DONE because a fee
    // levied *because* a bill was not paid ("Late Payment Charges ... levied ... as Min. Amount Due was not paid") is a
    // real charge.
    private val NOT_HAPPENED = Regex("""\b(?:was|were|has|have|is|are)\s+not\s+(?:been\s+)?(?:paid|approved|processed|successful|completed|honou?red)\b|\b(?:fee|charges?|amount|dues?)\s+(?:of\s+)?(?:Rs\.?|INR|₹)\s*[\d,.]+\s+(?:is\s+)?(?:not\s+paid|unpaid)\b""", RegexOption.IGNORE_CASE)
    private val CARD_BLOCKED = Regex("""\b(?:card|a/?c|account)\b[^.]{0,40}\b(?:has been|is|was)\s+(?:blocked|hotlisted|deactivated|permanently blocked)\b""", RegexOption.IGNORE_CASE)
    // "...has been successfully converted into SmartEMI": the purchase was already counted when it was made.
    // Messages with an amount in them where no money moved: an offer to turn a purchase into EMIs, reward coins and gift
    // credits inside an app, "scan and enter PIN to return", job and crypto lures, a refund that asks for your UPI ID,
    // a payment link someone sent you, a cancelled AutoPay, money only blocked for an IPO, a cheque still clearing, a
    // card's spending cap, an interest certificate or tax form, and a new insurance policy.
    private val NO_MONEY_MOVED = Regex(
        // "Thank you for cash withdrawal request of Rs. 9730. Ref No. XX1234 is valid for 24 hours", "Cardless Cash Withdrawal request
        // of Rs. 9730.00 ... has been created": the bank texts again once the ATM gives the cash.
        """\bcash\s+withdrawal\s+request\s+of\b|""" +
        """\b(?:turn|convert)\s+(?:it|this|the\s+(?:purchase|amount|spend)|your\s+(?:purchase|spend))\s+(?:in)?to\s+(?:\d+\s+)?(?:easy\s+|no[- ]cost\s+)?(?:emis?|instal+ments?)\b|\breply\s+emi\b|""" +
            """\bis\s+now\s+an?\s+(?:\d+[- ]months?\s+)?(?:smart\s*|easy\s*|flexi\s*)?emi\b|""" +
            """\breward\s+points?\b|\bbirthday\s+(?:gift|bonus)\b|\breferral\s+(?:reward|bonus)\b|""" +
            """\b(?:scan|enter)\b[^.]{0,30}\bpin\b[^.]{0,30}\b(?:return|receive|get|accept)\b|""" +
            """\bpart[- ]?time\s+job\b|\bearn\s+(?:rs\.?|inr|₹)\s*[\d,]+\s*(?:daily|per\s+day|a\s+day)\b|\bto\s+unlock\b|""" +
            """\b(?:send|share)\s+(?:your\s+)?upi\s+id\b|""" +
            """\bsent\s+you\s+a\s+payment\s+(?:link|request)\b|\bpayment\s+link\s+for\s+(?:rs|inr|₹)|""" +
            """\b(?:mandate|auto-?pay|standing\s+instruction|e-?mandate|si)\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,80}\b(?:revoked|cancell?ed|deactivated|paused|stopped)\b|""" +
            """\bblocked\b[^.]{0,60}\bipo\b|\bipo\s+application\b|\b(?:debited|deducted)\s+only\s+on\s+allotment\b|""" +
            """\bsent\s+for\s+clearing\b|\bsubject\s+to\s+realis|""" +
            """\bcap\s+of\s+(?:rs\.?|inr|₹)|\binternational\s+(?:use|usage|transactions?)\s+(?:is\s+)?(?:on|enabled|activated)\b|""" +
            """\binterest\s+certificate\b|\bform\s*16a?\b|\bform\s*26as\b|""" +
            """\bpolicy\b[^.]{0,40}\bis\s+issued\b|\bsum\s+(?:insured|assured)\b""",
        RegexOption.IGNORE_CASE,
    )
    // Words that are often only a shop's name ("COIN LAUNDRY", "CRYPTO CAFE"): they drop a message only when it is not a
    // finished payment from one of your own accounts or cards.
    private val NO_MONEY_SOFT = Regex("""\bcoins?\b|\b(?:usdt|btc|bitcoin|crypto(?:currency)?)\b|\bwork\s+from\s+home\b""", RegexOption.IGNORE_CASE)
    private val CONVERTED_EMI = Regex("""\bconverted\s+(?:in)?to\s+(?:a\s+)?(?:\d+\s+)?(?:smart\s*|easy\s*|flexi\s*)?emis?\b""", RegexOption.IGNORE_CASE)
    // Hinglish, Hindi and Tamil wording for money in and out.
    // Hinglish in Latin letters too: "Rs.99 kat gaye hain" (cut), "kata gaya", "bheje gaye" (sent).
    private val LOCAL_DEBIT = Regex("""डेबिट|नामे|\bkharch\b|\bdebit kiye\b|பற்று|\bkat\s+gay[ae]\b|\bkata\s+gaya\b|\bbheje\s+gaye\b""", RegexOption.IGNORE_CASE)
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
    // "RTGS Money Deposited~INR 3,17,450.00~To ASHA KULKARNI~Txn No: HDFCR5...": so did this one, named after "To".
    private val TO_BENEFICIARY = Regex("""\bcredited to (?:the )?beneficiary\b|\b(?:RTGS|NEFT|IMPS) Money Deposited\b.{0,40}\bTo\b""", RegexOption.IGNORE_CASE)
    // HDFC's UPI texts put the name on its own between "To" and the date or "On": "UPI Mandate: Sent Rs.207.35 from HDFC Bank A/c 4321 To
    // Example Music 03/01/26 Ref 6001...", "To THE GREEN STORE On", "To M/S.DR.RAO'S CLINIC On", "To 7TH LANE CAFE On".
    private val HDFC_SENT_TO = Regex("""\bSent\s+Rs\.?\s?[\d,.]+\s+From\s+HDFC\s+Bank\s+A/C\s+[*x]?\d+\s+To\s+(\S.{0,60}?)\s+(?:On\s+)?\d{1,2}[-/]\d{1,2}(?:[-/]\d{2,4})?\s+Ref\b""", RegexOption.IGNORE_CASE)
    // "At ..HILLVIEW ELECTRONIC_ On 2026-01-01:...", "at 2ND 3RD LANE,6-3-12, on 2026-01-01": the card machine's own way of writing a shop.
    private val SWIPED_AT = Regex("""\bcard\b.{0,20}\bat\s+(\S.{0,40}?)\s+on\s+\d{4}-\d{2}-\d{2}""", RegexOption.IGNORE_CASE)
    // "Received! INR 1.00 in HDFC Bank A/c xx4321 On 01-01-26 For IMPS -EXAMPLE PAYMENTS INDIA PRIVA- 600112345678"
    private val IMPS_FROM = Regex("""\bfor\s+IMPS\s*-\s*([A-Za-z][A-Za-z0-9 .&']{2,60}?)\s*-""", RegexOption.IGNORE_CASE)
    private val AT_COLON = Regex("""\bAt:\s+(\S.{0,60}?)\s+On:""")
    private fun sentTo(text: String): String? {
        val s = (HDFC_SENT_TO.find(text) ?: AT_COLON.find(text))?.groupValues?.get(1)?.replace('_', ' ')?.trim() ?: return null
        if (s.count { it.isLetter() } < 2 || s.contains('@')) return null
        return cleanCp(s.replace(Regex("""(?i)^(?:the\s+|m/s[ .]*)"""), ""))
    }
    // "deposited in HDFC Bank A/c XX4321 on 01-JAN-26 for NEFT RETURN-ASHA KULKARNI-rent-1234...": your own transfer, come back.
    val SENT_BACK = Regex("""\bfor\s+(?:NEFT|RTGS|IMPS)\s+RETURN\b""", RegexOption.IGNORE_CASE)
    private val DEPOSITED_TO = Regex("""\b(?:RTGS|NEFT|IMPS) Money Deposited\b.{0,40}?\bTo\s+([A-Za-z][A-Za-z0-9 .&'-]{1,60}?)\s*[~=,;]""", RegexOption.IGNORE_CASE)
    // Billers (electricity, telecom, insurers, lenders) text bill reminders, so their sender ids are let in. A biller's own
    // "payment received" note repeats the debit your bank already sent, so from these senders only reminders are read.
    private val BILLER_SENDERS = listOf("BESCOM", "MSEDCL", "TPDDL", "BSESRJ", "BSESYM", "TATAPW", "ADANIE", "LICIND", "BAJAJF", "JIOPAY", "JIOINF", "VFIDEA", "VIINFO", "ACTFBR", "HATHWY", "TATAPL", "MAHAGS", "IGLGAS")
    private val BILLER_NAMES = mapOf("BESCOM" to "BESCOM", "MSEDCL" to "MSEDCL", "TPDDL" to "Tata Power DDL", "BSESRJ" to "BSES Rajdhani",
        "BSESYM" to "BSES Yamuna", "TATAPW" to "Tata Power", "ADANIE" to "Adani Electricity", "LICIND" to "LIC", "BAJAJF" to "Bajaj Finance",
        "JIOPAY" to "Jio", "JIOINF" to "Jio", "VFIDEA" to "Vi", "VIINFO" to "Vi", "ACTFBR" to "ACT Fibernet", "HATHWY" to "Hathway",
        "TATAPL" to "Tata Play", "MAHAGS" to "Mahanagar Gas", "IGLGAS" to "IGL")
    fun isBillerSender(address: String): Boolean {
        val a = address.uppercase()
        return BILLER_SENDERS.any { a.contains(it) }
    }
    private val AMOUNT_BARE = Regex("""\b(?:debited|credited)\s+(?:by|with|for|of)\s+([\d,]+(?:\.\d{1,2})?)(?=\s+on\b)""", RegexOption.IGNORE_CASE)
    // Bank statement style narration: "UPI/P2A/607222223333/LANDLORD" or "UPI/607111100002/SPOTIFY".
    // Also "IMPS/629445678901/RAVI ELECTRICALS" and "UPI-629523456789-MSEDCL"; the name may be several words, and may
    // start with digits ("UPI/P2M/628163353261/101society"). Axis follows the name with "WhatsApp BAL to <number>".
    private val UPI_SLASH = Regex(
        """\b(?:UPI|IMPS|NEFT|RTGS)[/-](?:P2[AMP][/-])?\d{6,}[/-](?=\d{0,5}[A-Za-z])([A-Za-z0-9][A-Za-z0-9 .&']{1,30}?)(?=\s*(?:[.,;/(]|$)|""" +
            """\s+(?:on|avl|avbl|bal|ref|via|not|is|was|for|from|sms|call|info|txn|upi|total|whatsapp)\b|\s+-)""",
        RegexOption.IGNORE_CASE,
    )
    private val DEBIT = Regex(
        """\b(debited|debit(?!\s*card)|sent|paid|spent|spend\s+of|withdrawn|withdrawal|deducted|purchase|thank you for using|""" +
            """used for (?:a )?transaction|(?:is|was|been) used for|(?:levied|charged|posted)\s+(?:on|to)|""" +
            // Card alerts that say "used at", "swiped", "You've been charged", "Rs 430 moved out of your A/c".
            """(?:card|cc)\b[^.]{0,40}\bused\s+at|(?:has|have|was)\s+been\s+used\s+at|swiped|(?:been|was|were)\s+charged|charged\s+(?:rs\.?|inr\.?|₹)|moved\s+out\s+of|""" +
            """(?:txn|transaction)\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+\s+(?:on|at)|(?:imps|neft|rtgs)\b.{0,120}?\bfrom\s+(?:your\s+)?(?:a/?c|acct|account)\b.{0,90}?\bis successful|""" +
            """transferred\s+from\s+(?:your\s+)?(?:a/c|ac|acct|account)|transferred\s+(?:via|by|through|using)\s+(?:imps|neft|rtgs|upi)\s+from|""" +
            """(?:txn|transaction)\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+\s+(?:done|made)|""" +
            // Airtel Payments Bank: "Payment of Rs.640 to KIRANA MART from your Airtel Payments Bank a/c is successful".
            """payment\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+\s+to\b[^.]{1,60}?\bfrom\s+your\b[^.]{0,60}?\b(?:is|was)\s+successful)\b""",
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
    // "credited to your SBI Card ending 7788" names the card without the word "credit".
    private val TO_YOUR_CARD = Regex("""\b(?:towards|to|on|in)\s+your\b[^.]{0,30}\b(?:credit\s*card\b|card\s+(?:ending|no\.?|number|[xX*#]+\s*\d))""", RegexOption.IGNORE_CASE)

    // A payment you MADE (biller confirms receipt), not income.
    private fun isOutgoingPayment(text: String): Boolean =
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

    // FASTag / toll transactions come from the FASTag wallet, not the bank account.
    // "Call toll free 1800..." is a helpline, not a toll.
    private val FASTAG = Regex("""\b(fastt?ag|toll(?![\s-]*free)|netc)\b""", RegexOption.IGNORE_CASE)

    // HDFC ends its FASTag texts with its own short link, which SKIP drops elsewhere because loan offers carry it too:
    // "Alert! Paid Rs.117.4 toll for KA05MN4321 at ...", "Toll Paid! Rs.85.0 for ...", "Paid: Rs.117.4 At: ... Via HDFC Bank NETC FASTag",
    // and the tag being filled, "Rs.471 credited to HDFC Bank NETC FASTag 3416...".
    val TOLL_PAID = Regex("""\btoll\s+paid\b|\bpaid\s+(?:rs\.?|inr|₹)\s?[\d,.]+\s+toll\b|\bpaid\b.{0,160}\bvia\b.{0,30}\bfastt?ag\b""", RegexOption.IGNORE_CASE)
    val TAG_FILLED = Regex("""\bcredited\s+to\b.{0,30}\bfastt?ag\s+\d""", RegexOption.IGNORE_CASE)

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
            """\bdeclined\b|payment (failed|declined)|unable to confirm (txn|transaction)|mandate\b.{0,120}(received today for processing|registered successfully|has been registered|is registered)|could not be processed|was unsuccessful|usage disabled|""" +
            // A loan just opened ("sanctioned loan account … installment will be of Rs …"): news, not money moving yet.
            """sanctioned loan|loan account[^.]{0,40}is opened|installment will be|instalment will be)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Words in the list above that are often just part of a shop's or person's name ("OFFER ZONE", "OTP CAFE", "LUCKY
    // WINNER STORES"), the payment's note ("milk reminder", "overdue rent") or a normal footer ("T&C apply", "Do not
    // share your UPI PIN", "Your limit is updated", "statement is generated on 5th"). In a finished payment from one
    // of your own accounts (see DONE_FROM_YOURS) they no longer drop it.
    private val SKIP_SOFT = Regex(
        """^(?:otp|offer|loan offer|pre-?approved|do not share|t\s?&\s?cs?|terms (?:and|&) conditions|due on|due date|""" +
            """payment is due|is due|overdue|statement (?:is )?generated|bill generated|scheduled|has expired|expiring|""" +
            """payment reminder|reminder|limit.*|.*limit|up ?to rs|cashback up to|eligible for|smart emi|lucky winner|have won|""" +
            // "Rs.2,000 debited for NEFT. Amount will be credited to ANITA R shortly": when the other person gets it.
            """will be credited|""" +
            """kyc (?:expired|update|suspend)|bodhi|get credit)$""",
        RegexOption.IGNORE_CASE,
    )
    // A payment that has happened, from one of your own accounts or cards: a past-tense verb and a masked number
    // ("A/c XX5997", "*5997", "Card x7781", "ending 7788"). "to be debited" is not past tense.
    private val DONE_VERB = Regex("""(?<!\bbe\s)(?<!\bbeen\s)\b(?:debited|spent|withdrawn|deducted|credited|sent|paid)\b""", RegexOption.IGNORE_CASE)
    private val YOUR_MASKED = Regex("""(?:a/?c|acct|account|card)[^.]{0,30}?(?:[xX*#]+\s*\d{3,4}\b|\bending\s+(?:with\s+|in\s+)?\d{4}\b)|(?<![A-Za-z0-9])[xX*#]{2,}\d{3,4}\b|""" +
        // "debited from your Airtel Payments Bank a/c": money left your account, even with no number shown.
        """\bfrom\s+your\b[^.]{0,40}\b(?:a/?c|acct|account|card)\b""", RegexOption.IGNORE_CASE)
    // A past-tense money verb right beside an amount, in the same sentence ("Rs.640.00 debited", "Sent Rs.250.00",
    // "Rs.2,140.00 for MSEDCL, due date 30-12-26, paid"). "e-statement ... is sent to your email. Total Amount Due Rs ..."
    // is not: the verb is about the email, and a full stop stands between it and the amount.
    private val SENTENCE_END = Regex("""(?<![Rr][Ss])(?<!\d)\.\s""")
    private fun verbNearAmount(text: String): Boolean {
        val amounts = AMOUNT.findAll(text).toList()
        return DONE_VERB.findAll(text).any { v ->
            amounts.any { a ->
                val between = if (a.range.first < v.range.first) text.substring(a.range.last + 1, v.range.first) else text.substring(v.range.last + 1, a.range.first)
                between.length <= 60 && !SENTENCE_END.containsMatchIn(between)
            }
        }
    }
    // Codes for a payment, written other ways than "OTP": "O.T.P.", Hindi "ओटीपी", "Secure code 118822", "Passcode 449021".
    private val PAY_CODE = Regex(
        """\bo\.\s?t\.\s?p\b|ओटीपी|\b(?:secure|security|verification|authentication|3d\s?secure|one[- ]time)\s+(?:code|pin|passcode)\b|""" +
            """\bpasscode\s*:?\s*\d{4,8}\b|\b(?:code|pin)\s*(?:is\s*)?:?\s*\d{4,8}\s+(?:for|to)\b|\bdo not disclose\b""",
        RegexOption.IGNORE_CASE,
    )
    // A card's or bank's summary of many payments ("You have spent Rs.42,300 ... this quarter", "Your spends in Nov",
    // "2026 in review: you paid ... across 418 payments"): the payments were each counted already.
    private val SPEND_SUMMARY = Regex(
        """\byou(?:'ve| have)\s+(?:spent|paid)\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,80}\b(?:this|last|in the)\s+(?:week|month|quarter|year)\b|""" +
            """\bspends?\s+(?:in|for)\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\b|\bin review\b|""" +
            """\bacross\s+\d+\s+(?:payments|transactions|txns|purchases)\b|\bspend\s+(?:rs\.?|inr|₹)\s?[\d,.]+\s+more\b|\bview (?:your )?summary\b""",
        RegexOption.IGNORE_CASE,
    )
    // Adverts and lures written as if money moved: a loan "credited in 10 seconds", "Rs.50,000 sent ... instantly",
    // a credit line "ready to be transferred", "would have received Rs.24.6 lakh", a gold price "paid per gram", a car
    // "paid the same day", a lottery "draw", a voucher "sent to your registered email", a parcel's "value Rs.2,399".
    // Only read in messages that are not a finished payment from your own account (see DONE_FROM_YOURS).
    private val PROMO_MONEY = Regex(
        """\bin\s+\d+\s+(?:seconds?|secs?|minutes?|mins?)\b|\b(?:sent|credited|transferred|disbursed)\b[^.!]{0,40}\binstantly\b|\bno paperwork\b|\binstall\b|""" +
            """\bready to be\s+(?:transferred|credited|disbursed|sent)\b|\bcredit line\b|\b(?:click|tap) to accept\b|\baccept in the app\b|""" +
            """\bho sakta hai\b|\btak ka loan\b|\bwould have\s+(?:received|earned|got|made)\b|\bif you had invested\b|\bstart (?:a|your) sip\b|""" +
            """\bper gram\b|\bsell your\b|\bbook an? (?:inspection|puja|demo)\b|\bour members\b|\bpaid proof\b|\bblessings\b|""" +
            """\byour friend\s+(?:paid|sent|got)\b|\brecharge today\b|\bvoucher\b(?:[^.]|\.(?=\d)|(?<=rs)\.){0,60}\bsent to your\b|\bregistered e-?mail\b|\bshipment\b|""" +
            """\b(?:of )?value\s+(?:rs\.?|inr|₹)|\bdraw\b|\bto claim\b|\bcongratulations\b""",
        RegexOption.IGNORE_CASE,
    )

    // A debit that has NOT happened yet: a scheduled / future auto-debit, e.g.
    // "your EMI will be auto-debited on 5th". Money hasn't left the account.
    private val FUTURE_DEBIT = Regex(
        """\b(will|shall|would|to|going to|may|might|could) be[a-z '-]{0,18}(debit|debited|deduct|deducted|charged|levied)\b|\b(will|shall) (be )?(debit|deduct|charge)\b|""" +
            // "INSTALLMENT of RS.9731 NACH scheduled for debit on 05-apr-26 … Please maintain sufficient funds": not yet taken.
            """\bscheduled\s+(?:for\s+)?(?:debit|deduction|auto[- ]?debit|presentation|presentment)\b|\bmaintain\s+(?:sufficient|adequate|enough)\s+(?:funds|balance)\b|""" +
            // "Rs.649 gets debited ... on 31-12-26", "is set for debit on", "is set to be debited", "Keep A/c XX funded",
            // and Hindi "डेबिट किया जाएगा" (will be debited): a debit still to come.
            """\bgets?\s+(?:auto[- ]?)?(?:debited|deducted|charged)\b|\b(?:is|are)\s+set\s+(?:to\s+be\s+|for\s+)(?:auto[- ]?)?(?:debit|deduct)(?:ed|ion)?\b|""" +
            """\bkeep\b[^.]{0,30}\bfunded\b|किया\s+जाएगा|काटा\s+जाएगा""",
        RegexOption.IGNORE_CASE,
    )
    // A dues / reminder notice (bill due, amount payable) — not a completed payment.
    private val DUES_NOTICE = Regex(
        """\b(is|are) due\b|\bdue (on|by|date)\b|payment (is )?due|amount due|amt due|\bpayable\b|""" +
            """please pay|kindly pay|do pay|\bpay (now|by|before|your|total due|minimum due)\b|\brepay\b|last date to pay|""" +
            """use this link\b.{0,120}\bto pay\b|\boverdue\b|\b(?:is|are|has been) scheduled\b""",
        RegexOption.IGNORE_CASE,
    )
    // "Please deposit premium of Rs.1,450 before 22-12": asked for without the word due.
    private val ASKED_FOR = Regex("""\b(?:please|kindly)\s+(?:deposit|remit|clear)\s+(?:the\s+|your\s+)?(?:\w+\s+)?(?:premium|emi|instal?lment|bill|dues)\b(?!\s+(?:fd|rates?))""", RegexOption.IGNORE_CASE)
    // Money that has ACTUALLY left the account (past tense / completed).
    private val DEBIT_DONE = Regex(
        """\b(kat\s+gay[ae]|kata\s+gaya|bheje\s+gaye|spent|spend\s+of|withdrawn|withdrawal|purchased?|debited|deducted|paid|sent|transferred|w/?d|swiped|charged|moved\s+out|used\s+at)\b|""" +
            """\b(?:txn|transaction)\s+of\s+(?:rs\.?|inr\.?|₹)\s*[\d,.]+[^.]{0,60}\bdone\b""",
        RegexOption.IGNORE_CASE,
    )

    // ---- Reminder / dues parsing (the Dues page) ----
    // Promo / OTP / phishing text that must never become a bill reminder.
    private val NOT_REMINDER = Regex(
        """\b(otp|one[- ]time password|do not share|offer|pre-?approved|loan offer|cashback|""" +
            """apply now|pre-?qualified|eligible for|lottery|lucky|have won|claim|kyc|vvip|astro|""" +
            """bodhi|declined|failed|unsuccessful|up ?to rs|save \d{1,2}%|limit[^.]{0,25}(changed|revised|enhanced|increased)|""" +
            """collect request|has requested|requested rs|converted into|if not maintained|minimum balance|min(?:imum)?\.?\s+(?:avg|average)\s+bal)\b""",
        RegexOption.IGNORE_CASE,
    )
    // An amount to ignore when picking the bill amount (a balance, limit or min-due figure, an insurance's cover).
    private val REM_SKIP_AMT = Regex(
        """(?:(min(?:imum)?(\s*(amt|amount|due))?|disburse(?:d|ment)?|avl|avbl|available|balance|\bbal\b|limit|o/s|outstanding)[^.]{0,10}|""" +
            """\b(?:cover(?:age)?|sum\s+(?:assured|insured)|principal|loan\s+(?:amount\s+)?of|cashless)\b[^.\d]{0,16}(?:rs\.?|inr|₹)?\s*)$""",
        RegexOption.IGNORE_CASE,
    )
    // A deposit of yours maturing or renewing, closing a loan early, a purchase turned into EMIs: told with an amount and a date,
    // and nothing to pay on that date.
    private val NOT_A_BILL = Regex(
        """\b(?:fd|fixed\s+deposit|term\s+deposit|deposit)\b(?!.{0,80}\binstal)[^\n]{0,90}?\b(?:matur\w*|renew\w*|interest)\b|\bmaturity\s+(?:date|amount|value|proceeds)\b|""" +
            """\binterest\s+on\s+(?:your\s+)?(?:fd|fixed\s+deposit|deposit)\b|\bfore-?clos\w*|\bpre-?clos\w*|\bconverted\s+to\b""", RegexOption.IGNORE_CASE)
    // The same words also stand in a real reminder: "EMI is due ... deposit it to avoid penal interest", "For foreclosure visit the app",
    // "please deposit premium ... to renew". An EMI, a premium, a bill or a total that is due on a day is still to be paid.
    private val STILL_DUE = Regex(
        """(?<!\bno\s)(?<!\bno\sfurther\s)(?<!\bno\smore\s)\b(?:emi|instal?lment|premium(?!\s+(?:fd|fixed|deposit|rates?|interest|customers?|members?\w*|accounts?|cards?|banking|plans?))|bill|dues|rent|maintenance|fees?)\b""" +
            """(?:[^\n.]|\.(?=\d)|(?<=rs)\.){0,90}?(?:\b(?:is|are|now|falls?)\s+(?:due|payable|overdue)\b|(?<!was\s)\bdue\s+(?:on|by|date|for\s+payment)\b|\boverdue\b|\bpayable\b)""" +
            """(?!\s+(?:for|towards|on)\s+(?:matur|fore-?clos|pre-?clos))|""" +
            """\b(?:total|min(?:imum)?)\s+(?:(?:amt|amount|outstanding)\s+)?due\b(?!\s+(?:for|towards|on)\s+(?:matur|fore-?clos|pre-?clos))|""" +
            """\b(?:pay|deposit|remit|clear)\s+(?:the\s+|your\s+|this\s+)?(?:\w+\s+){0,2}?(?:premium(?!\s+(?:fd|fixed|deposit|rates?|interest))|emi|instal?lment|bill|dues)\b""", RegexOption.IGNORE_CASE)
    // Said first, these are what the message is about, whatever else it mentions after them.
    private val CLOSES = Regex(
        """\bfore-?clos(?:ed|ure\s+(?:amount|amt|value|charges?|statement|letter|request|quote))\b|\bpre-?clos(?:ed|ure\s+(?:amount|amt|value|charges?|statement|letter|request|quote))\b|""" +
            """\bmaturity\s+(?:date|amount|value|proceeds|benefit)\b|\b(?:fd|fixed\s+deposit|term\s+deposit)\b|(?<!can\sbe\s)(?<!may\sbe\s)(?<!could\sbe\s)\bconverted\s+to\b""", RegexOption.IGNORE_CASE)
    /** [NOT_A_BILL]'s words in a message that asks for nothing. One that also names an EMI, a premium or a total due on a day is a bill. */
    private fun asksForNothing(text: String, receivedMs: Long?): Boolean {
        if (!NOT_A_BILL.containsMatchIn(text)) return false
        val due = STILL_DUE.find(text) ?: return true
        val closes = CLOSES.find(text)
        return (closes != null && closes.range.first < due.range.first) || (parseDueDate(text, receivedMs) == null && firstDate(text) == null)
    }
    private val MONEY_TO_COME = Regex("""\b(?:will|shall|to|would)\s+be\s+(?:\w+\s+)?(?:credited|refunded|deposited|settled|paid\s+(?:out|to\s+you))\b|\bpayable\s+to\s+you\b""", RegexOption.IGNORE_CASE)
    private val PAY_IT = Regex("""\b(?:debit(?:ed)?|deduct(?:ed)?|emi|premium|bill|dues?|please\s+pay|kindly\s+pay|pay\s+(?:now|by|before|your))\b""", RegexOption.IGNORE_CASE)
    private val MIN_AMT = Regex(
        """min(?:imum)?\s*(?:amt|amount)?\s*(?:due)?\s*(?:of\s*)?[:\-]?\s*(?:Rs\.?|INR|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val RECURRING = Regex(
        """\b(emi|sip|auto ?pay|autopay|auto[- ]?debit|e-?mandate|nach|standing instruction|mandate|subscription|monthly|every month|recurring|renewal|renews)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CARD_BILL = Regex("""\bcredit\s*card\b""", RegexOption.IGNORE_CASE)
    private val DUE_KW = Regex("""\b(due(?:\s*(?:on|date|by))?|pay(?:able)?\s*by|last date(?:\s*to pay)?)\b""", RegexOption.IGNORE_CASE)
    private val DATE_NAMED = Regex("""\b(\d{1,2})[-/ ]([A-Za-z]{3,9})[-/ ]?(\d{2,4})?\b""")
    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    // Investment contributions (EPF/NPS/funds) — tracked separately, kept out of the account
    // filter so they don't create phantom bank accounts.
    private val INVESTMENT = Regex(
        """\b(epf|epfo|provident fund|(?:epf|pf)\s+passbook|uan|nps|tier\s?1|tier\s?2|pran|mutual fund|zerodha|""" +
            """groww|upstox|kuvera|smallcase|indmoney|demat|elss|folio|icici direct|hdfc securities|""" +
            """paytm money|angel ?one|ppf|nippon india|sovereign gold|etmoney|5paisa|motilal)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Amounts described as a balance / limit / due are NOT the transaction amount.
    private val BALANCE_LABEL = Regex("""(bal(ance)?|avbl|avl|available|limit|o/s|outstanding|due|mandate|min(imum)? (amt|amount|due))[^.]{0,12}$""", RegexOption.IGNORE_CASE)

    private val REF = Regex("""\b(?:UPI\s*Ref(?:erence)?\.?(?:\s*No\.?)?|RRN|Ref\.?(?:\s*No\.?)?)\s*[:#-]?\s*(\d{6,})""", RegexOption.IGNORE_CASE)
    private val BANK = Regex("""\b(HDFC|SBI|ICICI|AXIS|KOTAK|IDFC|YES ?BANK|PNB|BOB|CANARA|INDUSIND|RBL|AU ?BANK|BANDHAN|FEDERAL|IDBI|UNION|UCO|IOB|DBS|HSBC|CITI|AMEX|DCB|PAYTM|IPPB|EQUITAS|UJJIVAN|SARASWAT|""" + IndianBanks.namePattern + """)\b""", RegexOption.IGNORE_CASE)

    // A UPI address such as "paytm.s20uk16@pty" belongs to the other person, so a bank name inside one is not your bank.
    private val VIRTUAL_ADDR = Regex("""(?i)\b(?:virtual address|vpa)\s+([\w.\-]+)@[\w.\-]+""")
    private val VPA_TOKEN = Regex("""\S+@\S+""")
    // The text may name the bank only in full ("HDFC Bank", "Telangana Grameena Bank"). A short name on its own
    // ("MGB", "SBI") can be a shop, a payee or a signature, so it never decides the bank: the sender does.
    /** The bank a lender's name says: "Union Bank Of India" is UNION; null for one that is no bank. */
    fun bankNamed(name: String): String? = IndianBanks.labelFor(name) ?: bankInText(name).takeIf { it.isNotEmpty() }
    private fun bankInText(text: String): String {
        val m = BANK.find(VPA_TOKEN.replace(text, " "))?.value ?: return ""
        val label = IndianBanks.labelFor(m)
        val at = text.indexOf(m, ignoreCase = true)
        val tail = if (at < 0) "" else text.substring(at + m.length).trimStart()
        val full = label != null || m.trim().endsWith("BANK", ignoreCase = true) || tail.startsWith("bank", ignoreCase = true)
        if (!full) return ""
        return label ?: m.uppercase().replace(" ", "").removeSuffix("BANK").ifEmpty { m.uppercase() }
    }

    /** The bank part of a sender id: "AX-MGBBNK-S" -> "MGBBNK". */
    fun senderCore(source: String): String {
        val p = source.uppercase().trim().split('-').filter { it.isNotEmpty() }
        return when {
            p.size >= 3 -> p[1]
            p.size == 2 -> if (p[1].length <= 1) p[0] else p[1]
            else -> p.firstOrNull() ?: ""
        }
    }

    /** Sender id -> bank label, learned from you when you tell Zelu which bank an account belongs to. */
    @Volatile var taughtBanks: Map<String, String> = emptyMap()

    // Bank codes inside an SMS sender id (e.g. "AD-HDFCBK", "JX-UNIONB", "CBSSBI"), matched
    // as a substring because the code runs into surrounding letters. Specific codes first.
    private val SENDER_CODES: List<Pair<String, String>> = listOf(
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
            """NSDL|NPS|PFRDA|PRAN|CAMS|KFIN|CDSL|MFUT|DEPOS|INVEST|SEBI|""" +
            // Fund houses send SIP and purchase confirmations from their own IDs: SBIMF, HDFCMF, INVESC, IVZMF...
            """MF|INVESC|AMC|MUTUAL|""" +
            // Neobanks, UPI apps' wallets and pay-later: slice, Google Pay, PhonePe, Amazon Pay (Later), Simpl, LazyPay.
            """SLICE|GPAY|PHONPE|PHONEPE|AMZPAY|SIMPL|LAZYPY|LAZYPAY|JUPITR|MOBIKW)""",
        RegexOption.IGNORE_CASE,
    )

    // Senders you told Zelu are your bank (Menu > Messages > Unrecognised senders). Loaded by Storage.loadTrust.
    @Volatile var trusted: Set<String> = emptySet()
    // Of those, the ones you said are wallets (their spends are not counted again) or something else.
    @Volatile var walletSenders: Set<String> = emptySet()
    @Volatile var otherSenders: Set<String> = emptySet()

    // Depositories and stock exchanges (CDSL, NSDL, NSE, BSE) text about share holdings and tiny demat entries, not
    // money in a bank account. Their messages are left out. (NSDL Payments Bank, "NSDLPB", is a real bank and stays in.)
    private val DEMAT_SENDER = Regex("""^(CDSL|NSDL|NSE|BSE)[A-Z0-9]*$""")

    /** The bank a sender id belongs to ("AX-HDFCBK-S" -> "HDFC"), or null for a sender that is not a bank's own. */
    fun bankOfSender(source: String): String? {
        val src = senderCore(source).uppercase()
        return SENDER_CODES.firstOrNull { codeHit(src, it.first) }?.second?.takeIf { it != "PAYTM" }
    }

    fun isFinancialSender(address: String): Boolean {
        val a = address.uppercase()
        if (a in trusted) return true
        if (a.split('-').any { it != "NSDLPB" && DEMAT_SENDER.matches(it) }) return false
        if (a.none { it.isLetter() }) return false          // plain phone number -> personal
        // Banks text from short headers. A mail-style sender ("hdfcbank@alert-kyc.example.com") is someone posing as one.
        if ('@' in a || '.' in a) return false
        // Real bank alerts come from a 6-letter header ("AD-HDFCBK"), sometimes with "-S" (service) or "-T" (transaction).
        // "-P" marks a promotion by rule, so offers sent from a bank's header are never read as payments.
        if (a.endsWith("-P")) return false
        if (bankLike(a)) return true
        // Airtel also runs a payments bank, so its own sender is read in full, like a bank's.
        return isBillerSender(a) || a.contains("AIRTEL")
    }

    /** A short code (IOB, BOB, UCO...) counts only at the start of the sender's name, so "JioBln" is not "IOB". */
    private fun codeHit(src: String, code: String): Boolean =
        if (code.length >= 4) src.contains(code)
        else { val core = senderCore(src); core.startsWith(code) || src.split('-').any { it == code } }

    private fun bankLike(a: String): Boolean =
        SENDER_CODES.any { codeHit(a, it.first) } || BANK.containsMatchIn(a) || FIN_TOKEN.containsMatchIn(a)

    /** A biller's own sender (BESCOM, LIC...): its bill reminders are read, but its payment notes are not payments. */
    fun isBillerOnly(address: String): Boolean {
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
            """canarabank\.com|cnrb\.in|americanexpress\.com|[a-z0-9-]+\.bank\.in)/\S*|""" +
            // "Help: https://wa.me/91..." at the end of a card alert: a WhatsApp help number, not a link to act on.
            """\b(?:help|support|chat\s+with\s+us|whatsapp)\s*:?\s*(?:on\s+)?https?://wa\.me/\d{10,13}\b""",
        RegexOption.IGNORE_CASE,
    )
    // Any other bank's own link is fine too when its name is part of the sender ID (hdfcbk.io from
    // HDFCBK, axisbk.com from AXISBK). Those are removed before the shortener check.
    private val ANY_LINK = Regex("""(?:https?://)?(?:www\.)?([a-z0-9-]+)\.[a-z]{2,4}/\S*""", RegexOption.IGNORE_CASE)

    fun hasSuspiciousLink(body: String, address: String = ""): Boolean {
        val sender = address.uppercase().filter { it.isLetterOrDigit() }
        var rest = TRUSTED_LINK.replace(body, " ")
        if (sender.isNotEmpty()) rest = ANY_LINK.replace(rest) { m ->
            val label = m.groupValues[1].uppercase().replace("-", "")
            if (label.length >= 4 && sender.contains(label)) " " else m.value
        }
        if (SHORTENER.containsMatchIn(rest) || SHORT_LINK.containsMatchIn(rest)) return true
        // Any other web address, with a message that asks you to act on it ("Update PAN at ...", "Redeem to bank: ...",
        // "Confirm your account at ...", "Pay at ..."): banks don't send you to an unknown site to undo a debit or
        // claim money. Only short links were caught before, so "sbi-pan-update.example.com" passed.
        return WEB_ADDRESS.containsMatchIn(BANK_SITE.replace(withoutWebShop(rest), " ")) && LURE.containsMatchIn(body)
    }
    // "Card blocked? Visit www.hdfcbank.com": the bank's own site, written without https. The whole address has to be the bank's
    // ("hdfcbank-help.com" and "hdfcbank.com.xyz.in" are not).
    private val BANK_SITE = Regex("""(?<![\w.@/-])(?:www\.)?(?:icicibank|sbicard|hdfcbank|axisbank|kotak|idfcfirstbank|indusind|canarabank|americanexpress)\.com(?![\w-]|\.\w)|""" +
        """(?<![\w.@/-])(?:www\.)?(?:sbi\.co|yesbank|aubank|federalbank\.co|pnbindia|bankofbaroda|unionbankofindia\.co|[a-z0-9]+\.bank)\.in(?![\w-]|\.\w)""", RegexOption.IGNORE_CASE)
    // "INR 1,499.00 spent on your IndusInd Card XX1234 ... at WWW.FLIPKART.COM. ... Click to block": the address is the shop's name
    // in the payment's own sentence, not a place you are sent to. One with a path ("/verify") or in another sentence still counts.
    private val WEB_SHOP = Regex("""\b(at|to|on|for|towards)\s+(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|net|org|in|co|io|app|store|shop)(?![\w/@-])(?!\.\w)""", RegexOption.IGNORE_CASE)
    private fun withoutWebShop(body: String): String {
        val text = normalize(body)
        val end = paymentEnd(text) ?: return body
        return WEB_SHOP.replace(text.take(end), "$1 ") + text.substring(end)
    }
    private val WEB_ADDRESS = Regex("""(?:https?://|www\.)\S+|\b[a-z0-9][a-z0-9-]*(?:\.[a-z0-9-]+)*\.(?:com|net|org|in|co|io|info|xyz|app|online|site|link|top|me|live|club|cc)(?:/\S*)?(?![\w.])""", RegexOption.IGNORE_CASE)
    private val LURE = Regex("""\b(?:update|verify|confirm|redeem|log ?in|claim|reverse|unblock|reactivate|kyc|pan|apk|expire[sd]?|pay at|click|blocked|penalty)\b""", RegexOption.IGNORE_CASE)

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
    private val DATE = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{2}|\d{4})\b""")
    private val DATE_ISO = Regex("""\b(20\d{2})-(\d{1,2})-(\d{1,2})\b""")
    private val CP = Regex(
        """\b(?:to|from|by|at)\s+(?:VPA\s+)?(?:M/S\.?\s*)?([\w.\-]+@[\w.\-]+|[A-Za-z][A-Za-z0-9 .&'\-*]{1,70}?)(?=\s*\(|\s+(?:on|upi|ref|refno|via|of|rs|inr|using|by\s+upi)\b|\s+from\s+your\b|[.,;]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val CP_SHORT = Regex(
        """\b(?:to|from|by|at)\s+(?:VPA\s+)?(?:M/S\.?\s*)?([\w.\-]+@[\w.\-]+|[A-Za-z][A-Za-z0-9 .&'\-*]{1,40}?)(?=\s*\(|\s+(?:on|upi|ref|refno|via|of|rs|inr|using|by\s+upi)\b|\s+from\s+your\b|[.,;]|$)""",
        RegexOption.IGNORE_CASE,
    )
    // Fallback merchant: NAME right after the amount, e.g. "INR2100.76 TOIT BREWPUB."
    private val MERCHANT_AFTER = Regex("""(?:Rs\.?|INR|₹)\s*:?\s*[\d,]+(?:\.\d{1,2})?\s+(?:to\s+|at\s+)?([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\s+(?:on|upi|ref|via|avbl|available|bal)\b|[.,;]|$)""", RegexOption.IGNORE_CASE)

    // Promotional / instructional phrases that must never be treated as a payee.
    private val CP_JUNK = Regex(
        """^(register|continue|enjoy|enjoying|setup|set|click|share|download|restart|your|is|""" +
            """was|will|now|pay|visit|call|the|update|info|dear|team|please|to|thank|get|go|use|""" +
            """tap|view|check|received|debited|credited|payment|paid|spent|sent|txn|transaction|""" +
            """amount|rs|inr|bal|balance|avl|available|successful|successfully|a/c|acct|account|""" +
            """report|block|dispute|verify|helpline|sms|transfer|transferred|a year|a month|year|""" +
            """month|months|annual|debit|debited|vide|clearing|has|have|we|hi|dear|avoid|mob bk|mob|ref|charges)\b""",
        RegexOption.IGNORE_CASE,
    )

    // Union Bank style: "... by Mob Bk ref no 1896..., Fvg: RAHUL S Avl Bal ..." names the payee after Fvg.
    private val FVG_PAYEE = Regex("""\b(?:fvg|favou?ring)\s*:?\s*([A-Za-z][A-Za-z .]{1,30}?)(?=\s+(?:avl|bal|not|ref|on)\b|[.,;]|$)""", RegexOption.IGNORE_CASE)

    // ICICI account alerts name the payee between a semicolon and "credited": "...on 11-Oct-26; Akshay Medical credited."
    private val SEMI_PAYEE = Regex("""[;:]\s*([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)\s+credited\b""", RegexOption.IGNORE_CASE)
    // Bill-desk style narration: "InfoBIL*INFT*FJ27" is a bill paid through BillDesk.
    private val BILLDESK = Regex("""\b(?:infobil|billdesk|billdk)\b""", RegexOption.IGNORE_CASE)
    // A date is never a payee ("on 11-Oct-26").
    private val DATE_LIKE = Regex("""^(?:on\s+)?\d{1,2}[-/ ][A-Za-z0-9]{2,9}[-/ ]\d{2,4}$""", RegexOption.IGNORE_CASE)

    // ACH / NACH mandate debits name the biller after "ACH D-" or "ACH/".
    // An auto-debit names who it went to after "towards", then its mandate number: "deducted from HDFC Bank A/C No 5997
    // towards HDFC LTD UMRN: HDFC7000…".
    private val CODE_SLASH_NAME = Regex("""\b(?:[Rr][Ee][Ff]\s*:?|[Ff][Rr][Oo][Mm])\s*[A-Z]{3,}[A-Z0-9]{6,}/([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\.\s|\.$|\.[A-Z]|\s+(?:avl|aval|charges)\b|$)""")
    private val DEPOSIT_FROM = Regex("""\b(?:deposit|credit)\s+by\s+transfer\s+from\s+([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\.\s|\.$|\s+avl\b|$)""", RegexOption.IGNORE_CASE)
    // Axis: "Spent INR 940.00 Axis Bank Card no. XX5566 14-12-26 12:10:10 IST SHOPPERS STOP Avl Limit": the shop follows the time.
    private val CARD_SPENT = Regex("""\bspent\b.{0,40}\bcard\b""", RegexOption.IGNORE_CASE)
    private val AFTER_TIME_SHOP = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\s+(?:[ap]\.?m\.?\s+)?(?:IST\s+)?(?!(?:IST|[AP]M)\b)([A-Za-z][A-Za-z0-9 .&'\-*]{1,40}?)(?=\s+(?:avl|available|bal|not you|ref|if)\b|[.,;]|$)""", RegexOption.IGNORE_CASE)
    private val AFTER_DATE_SHOP = Regex("""\bon\s+\d{1,2}[-/ ](?:[A-Za-z]{3}|\d{1,2})[-/ ]\d{2,4}\s+(?:at|on)\s+([A-Za-z][A-Za-z0-9 .&'\-*]{1,40}?)(?=\s*\.(?:\s|$)|\s*,|\s+(?:avl|available|if|ref)\b|$)""", RegexOption.IGNORE_CASE)
    private val TOWARDS_PAYEE = Regex("""\btowards\s+([A-Za-z][A-Za-z0-9 .&'\-]{1,40}?)(?=\s*(?:umrn|mandate|ref|on\s+\d|for\s+(?:umrn|mandate|loan))\b|\s*[.,;:]|$)""", RegexOption.IGNORE_CASE)
    private val ACH_PAYEE = Regex("""ACH[ /-]?(?:DR?)?[-/ ]+(?:TP\s+ACH\s+)?([A-Za-z][A-Za-z .&]{2,40}?)[-/]""", RegexOption.IGNORE_CASE)
    // NEFT/IMPS/RTGS strings name the sender after the bank code: "NEFT Cr-BOFA0CN6215-ACME TECHNOLOGIES PVT LTD-…".
    private val NEFT_SENDER = Regex("""(?:NEFT|IMPS|RTGS)[^-]{0,12}[-:]\s*[A-Za-z0-9]{6,}\s*[-]\s*([A-Za-z][A-Za-z .&]{2,40}?)\s*[-]""", RegexOption.IGNORE_CASE)

    // A loan EMI debit notice (NACH / ACH / e-mandate / installment). Captured as a real
    // monthly expense even though it reads like a reminder; de-duplicated to once a month.
    private val LENDER_EMI_ACK = Regex("""\byour\s+payment\s+of\s+(?:loan\s+)?emi\b.{0,40}\b(?:has been|is|was)\s+received\b""", RegexOption.IGNORE_CASE)
    private val ACCT_HINT = Regex("""\b(?:a/?c|account|acct)\b""", RegexOption.IGNORE_CASE)
    private val EMI_DEBIT = Regex(
        """\b(nach|ach|e-?mandate|installment|instalment|loan a/?c|loan ac|emi)\b.{0,70}\b(debit|debited|deduct|deducted)\b|""" +
            """\b(debit|debited|deduct|deducted)\b.{0,50}\b(nach|ach|emi|loan|installment|instalment)\b""",
        RegexOption.IGNORE_CASE,
    )
    // "Your Loan A/c *0126 Credited for Rs:72894.00 ... by BRANCH": the bank took the EMI from your own
    // account and the loan account received it. That is an EMI paid (money out), never money in.
    private val LOAN_CREDIT = Regex("""loan\s*a/?c.{0,40}\b(credited|credit)\b""", RegexOption.IGNORE_CASE)
    private val LOAN_AC = Regex("""loan\s*a(?:/c|c{1,2}(?:ount)?)(?:\s*(?:no|number|num)\.?)?\s*:?\s*(?:\d{0,4}[xX*#]+)?\s*\d*?(\d{3,4})\b""", RegexOption.IGNORE_CASE)

    private val TO_LOAN = Regex("""\bto\s+([A-Za-z][A-Za-z .&]{1,30}?)\s+(?:home\s+|car\s+|personal\s+)?loan\s+(?:no\.?\s*)?[xX*#]*\d*?(\d{4})\b""", RegexOption.IGNORE_CASE)

    // Canonical merchant names, so "ZOMATO LTD" / "Zomato Media Pvt Ltd" group as one payee.
    private val MERCHANT_MAP: List<Pair<Regex, String>> = listOf(
        Regex("""jio\s*fiber|jiofiber|jiohome""", RegexOption.IGNORE_CASE) to "JioFiber",
        Regex("""\bjio\b""", RegexOption.IGNORE_CASE) to "Jio",
        Regex("""zomato""", RegexOption.IGNORE_CASE) to "Zomato",
        Regex("""instamart""", RegexOption.IGNORE_CASE) to "Swiggy Instamart",
        Regex("""swiggy|bundl""", RegexOption.IGNORE_CASE) to "Swiggy",
        Regex("""blinkit|grofers|blink\s*commerce""", RegexOption.IGNORE_CASE) to "Blinkit",
        Regex("""zepto""", RegexOption.IGNORE_CASE) to "Zepto",
        Regex("""bigbasket|big ?basket|bbnow|innovative retail""", RegexOption.IGNORE_CASE) to "BigBasket",
        Regex("""avenue supermart|\bdmart\b|d mart""", RegexOption.IGNORE_CASE) to "DMart",
        Regex("""q ?mart retail|\bqmart\b""", RegexOption.IGNORE_CASE) to "Q Mart",
        Regex("""pure o natural""", RegexOption.IGNORE_CASE) to "Pure O Natural",
        Regex("""eatsure""", RegexOption.IGNORE_CASE) to "EatSure",
        Regex("""jubilant food|\bdominos\b|domino's""", RegexOption.IGNORE_CASE) to "Domino's",
        Regex("""pizza ?hut""", RegexOption.IGNORE_CASE) to "Pizza Hut",
        Regex("""\badobe\b""", RegexOption.IGNORE_CASE) to "Adobe",
        Regex("""olamoney|ola money""", RegexOption.IGNORE_CASE) to "OlaMoney",
        Regex("""google\s+india\s+digital""", RegexOption.IGNORE_CASE) to "Google Pay",    // the company behind Google Pay takes its recharges and bills
        Regex("""nobroker""", RegexOption.IGNORE_CASE) to "NoBroker",
        Regex("""propelld""", RegexOption.IGNORE_CASE) to "Propelld",
        Regex("""tier\s?1|tier\s?2|\bnps\b|\bpran\b""", RegexOption.IGNORE_CASE) to "NPS",
        Regex("""\bepf\b|epfo|provident fund|\bpf\s+passbook|\buan\b""", RegexOption.IGNORE_CASE) to "EPF",
        // Paid to Amazon Pay by UPI: it can be shopping, a gas cylinder or a recharge, so it keeps its own name and is asked about.
        Regex("""\bto\s+amazon\s*pay(?=\s+on\s+\d)""", RegexOption.IGNORE_CASE) to "Amazon Pay",
        Regex("""amazon""", RegexOption.IGNORE_CASE) to "Amazon",
        Regex("""flipkart""", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("""myntra""", RegexOption.IGNORE_CASE) to "Myntra",
        Regex("""urban\s*company|urbanclap""", RegexOption.IGNORE_CASE) to "Urban Company",
        Regex("""country\s*delight""", RegexOption.IGNORE_CASE) to "Country Delight",
        Regex("""mother\s*dairy""", RegexOption.IGNORE_CASE) to "Mother Dairy",
        Regex("""netflix""", RegexOption.IGNORE_CASE) to "Netflix",
        Regex("""spotify""", RegexOption.IGNORE_CASE) to "Spotify",
        Regex("""hotstar""", RegexOption.IGNORE_CASE) to "Hotstar",
        Regex("""\bcred\b""", RegexOption.IGNORE_CASE) to "CRED",
        Regex("""\buber\b""", RegexOption.IGNORE_CASE) to "Uber",
        Regex("""\bola\b""", RegexOption.IGNORE_CASE) to "Ola",
        Regex("""rapido""", RegexOption.IGNORE_CASE) to "Rapido",
        Regex("""snabbit""", RegexOption.IGNORE_CASE) to "Snabbit",
        Regex("""\bairtel\b""", RegexOption.IGNORE_CASE) to "Airtel",
    )

    // Canonical names, used to collapse duplicate biller confirmation SMS.
    val CANON_NAMES: Set<String> = MERCHANT_MAP.map { it.second }.toSet()

    private val WS = Regex("""\s+""")

    private val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    /** Added to a reference-based ID when the money came in ("ref-629112345678-cr"). */
    const val CREDIT_ID_SUFFIX = "-cr"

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
    // "Late payment charges of INR 1,200.00 + GST have been levied on your Axis Bank Credit Card": a fee already
    // charged, written without "debited". Booked as money out even though it also says "please pay your dues".
    private val FEE_LEVIED = Regex(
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
    private val STRONG_DONE = Regex("""\b(spent|debited|withdrawn|paid|sent|transferred|deducted)\b|\b(?:dr|cr)\.?\s*(?:with|by)?\s*(?:rs|inr|₹)""", RegexOption.IGNORE_CASE)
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
    // Characters you can't see (zero-width space, soft hyphen...) inside a word like "deb\u200Bited" hide it from every check.
    private val INVISIBLE = Regex("[\u200B-\u200D\u2060\uFEFF\u00AD]")
    // "Rs. 1, 234.00": a space after the thousands comma, so the whole amount is read and not "Rs.1".
    private val SPACED_THOUSANDS = Regex("""((?:rs\.?|inr\.?|₹)\s*\d{1,3}),\s+(\d{2,3}(?:,\d{3})*(?:\.\d{1,2})?)(?![\d,])""", RegexOption.IGNORE_CASE)
    fun normalize(body: String): String =
        SPACED_THOUSANDS.replace(WS.replace(INVISIBLE.replace(body, ""), " ").trim(), "$1,$2").replace(GLUED, "$1 $2")

    // What the first checks of a message found: null when it is set aside on purpose (a declined or failed attempt, an
    // OTP or offer, a debit still to come, a bill reminder...), otherwise what reading it needs.
    private class Screen(val billerOnly: Boolean, val feeDone: Boolean, val loanCredit: Boolean, val isEmiDebit: Boolean, val fee: MatchResult?)

    // "Your first try was declined; this one went through.": the failed try is news about an earlier attempt, and the
    // payment in this message did happen. The sentence about the failed try is set aside before the checks.
    private val RETRY_WORKED = Regex("""\b(?:this\s+(?:one|time|payment|attempt)|(?:second|next|later)\s+(?:try|attempt)|on\s+retry)\b[^.]{0,30}\b(?:went\s+through|succeeded|was\s+successful|is\s+successful|worked)\b""", RegexOption.IGNORE_CASE)
    private val FAILED_SENTENCE = Regex("""[^.;]*\b(?:declined|failed|unsuccessful|timed\s+out)\b[^.;]*[.;]?""", RegexOption.IGNORE_CASE)

    // A purchase on a pay-later account ("Rs.640 paid at Amazon using Amazon Pay Later on 28-12-26. Due on 05-01-27"):
    // money spent from an account of yours, even though the message also gives the date the bill is due.
    private val PAY_LATER_SPEND = Regex("""\b(?:paid|charged|spent)\b[^.]{0,40}\b(?:on|using|via|with)\s+(?:amazon\s+pay\s*later|simpl|lazypay|pay\s*later)\b""", RegexOption.IGNORE_CASE)

    // Two HDFC card alerts that never say "spent". A card used by UPI: "Txn Rs.320.00 On HDFC Bank Card 4821 At
    // paytmqr12@ptys by UPI 635212345678 On 18-12"; and one charged with no code: "Rs.450.00 without OTP/PIN HDFC Bank
    // Card x4821 At NETFLIX On 18-12-2026". The whole opening has to be there, so an offer or a rule about such payments isn't one.
    private const val HDFC_CARD = """hdfc\s+bank\s+(?:credit\s+|debit\s+|rupay\s+){0,2}card\s+(?:ending\s+)?[xX*]*\d{4}\s+at\s+"""
    private const val RUPEES = """(?:rs\.?|inr|₹)\s*[\d,]+(?:\.\d{1,2})?"""
    private val CARD_BY_UPI = Regex("""^(?:alert\s*[:!]\s*)?txn\s+($RUPEES)\s+on\s+($HDFC_CARD\S.{0,60}?)\s+by\s+upi\s+(?:ref\.?\s*(?:no\.?)?\s*)?(\d{6,})\b""", RegexOption.IGNORE_CASE)
    private val CARD_NO_CODE = Regex("""^(?:alert\s*[:!]\s*)?($RUPEES)\s+without\s+(?:otp\s*/\s*pin|pin\s*/\s*otp)\s+(?:on\s+|from\s+)?($HDFC_CARD)(?=\S)""", RegexOption.IGNORE_CASE)
    // Turned down, or sent back: then it is not a spend, and the message's own words say what it is.
    private val CARD_UNDONE = Regex("""\b(?:declined|failed|unsuccessful|not\s+(?:approved|debited|charged|completed|processed|successful)|cancell?ed|pending|refund(?:ed)?|revers(?:ed|al)|credited)\b""", RegexOption.IGNORE_CASE)
    /** Those two said as a plain card spend, which the rest of the parser reads; null for any other message. */
    private fun plainCardSpend(text: String): String? = when {
        CARD_UNDONE.containsMatchIn(text) -> null
        CARD_BY_UPI.containsMatchIn(text) -> CARD_BY_UPI.replace(text) { m -> m.groupValues[1] + " spent on " + m.groupValues[2] + " by UPI Ref " + m.groupValues[3] }
        CARD_NO_CODE.containsMatchIn(text) -> CARD_NO_CODE.replace(text) { m -> m.groupValues[1] + " spent on " + m.groupValues[2] }
        else -> null
    }

    // HDFC ends the payment with its reference and no full stop, so what follows a long number starts a sentence too.
    // A finished payment is one sentence with an amount beside "spent", "debited"..., your account or card, and the day, the
    // reference, the time or what is left. The sentences after it can only add a line ("You have earned 12 reward points", "Do not
    // disclose your PIN", "If this was not approved by you, call..."), so words that set aside an advert don't set aside the payment.
    private val SENTENCES = Regex("""(?<!\b(?:rs|no|ref|inr|dr|mr|ms|mrs|smt|sri|st|pvt|ltd|co|acct|info|avl|bal|amt)[.]?)(?<=[.?!])\s+(?=[A-Z])|(?<=\d{9})\s+(?!(?:On|Avl|Avail|Bal|Not|From|To|At|By|Via|Is|Of)\b)(?=[A-Z][a-z]+\s)""")
    private val SETTLED_BY = Regex("""\b(?:ref|refno|utr|rrn|upi)\b[^.]{0,24}\d{6,}|\b\d{1,2}:\d{2}\b|\b(?:avl|avbl|avail\w*|bal|balance|limit|lmt|limt)\b[^\d]{0,20}\d""", RegexOption.IGNORE_CASE)
    private val IF_SO = Regex("""^(?:if|in case|for failed|for any)\b""", RegexOption.IGNORE_CASE)
    private val EMI_PITCH = Regex("""\bemis?\b|\binstal+ments?\b""", RegexOption.IGNORE_CASE)
    private val DID_NOT = Regex("""\b(?:declined|failed|unsuccessful|revers(?:ed|al)|refund(?:ed)?)\b""", RegexOption.IGNORE_CASE)
    private val NAMED_IN_CAPS = Regex("""\b((?i:at|to|from|for))\s+(?!EMIS?\b)[A-Z][A-Z0-9&.'*-]*(?:\s+[A-Z0-9&.'*-]+)*""")

    /** Where the sentence of a finished payment ends in [text], or null when the message has no such sentence. */
    private fun paymentEnd(text: String): Int? {
        var from = 0
        for (cut in SENTENCES.findAll(text).map { it.range.first } + text.length) {
            val one = text.substring(from, cut)
            if (verbNearAmount(one) && (YOUR_MASKED.containsMatchIn(one) || PAY_LATER_SPEND.containsMatchIn(one)) && !FUTURE_DEBIT.containsMatchIn(one) &&
                (SETTLED_BY.containsMatchIn(one) || firstDate(one) != null)) return cut
            from = cut
        }
        return null
    }

    /** [text] without the lines that only follow a finished payment; the text itself when there is no such payment, or none such line. */
    private fun withoutAsides(text: String): String {
        val end = paymentEnd(text) ?: return text
        if (end >= text.length) return text
        val settled = SETTLED_BY.containsMatchIn(text)
        val rest = SENTENCES.split(text.substring(end).trim()).filterNot { s ->
            if (IF_SO.containsMatchIn(s)) return@filterNot true
            if (NOT_DONE.containsMatchIn(s) || NOT_HAPPENED.containsMatchIn(s) || DID_NOT.containsMatchIn(s)) return@filterNot false
            // "Turn it into 6 instalments of Rs.3,199" is an offer about a payment told before, unless this message is the payment's own.
            if (EMI_PITCH.containsMatchIn(s) && (!settled || AMOUNT.containsMatchIn(s))) return@filterNot false
            NO_MONEY_MOVED.containsMatchIn(s) || PAY_CODE.containsMatchIn(s) || SPEND_SUMMARY.containsMatchIn(s) || (LEVY.containsMatchIn(s) && !AMOUNT.containsMatchIn(s))
        }
        return (listOf(text.take(end)) + rest).joinToString(" ")
    }
    private val LEVY = Regex("""\bcharges?\s+(?:may|might|could)\s+be\b""", RegexOption.IGNORE_CASE)

    private fun screen(told: String, source: String): Screen? {
        val said = withoutAsides(told)
        val raw = plainCardSpend(said) ?: said
        val text = if (RETRY_WORKED.containsMatchIn(raw)) FAILED_SENTENCE.replace(raw, " ") else raw
        if (INSURER_ACK.containsMatchIn(text)) return null
        // A lender's receipt for an EMI ("Your payment of Loan EMI Rs.14849 has been received ... dashboard") names no
        // account of yours; the bank's debit for it is the payment, so the receipt would only count it twice.
        if (LENDER_EMI_ACK.containsMatchIn(text) && !ACCT_HINT.containsMatchIn(text)) return null
        // Your bank's debit already records a bill payment; the biller's "payment received" would count it twice.
        // A biller's own sender (ACT, BESCOM...) is read only when it confirms a payment you made. The ledger drops that
        // note when your bank's debit for the same amount is also there, so it is never counted twice.
        val billerOnly = isBillerOnly(source)
        if (billerOnly && !isOutgoingPayment(text)) return null
        // "REWARD POINTS CAFE" and "TIMED OUT CAFE" are who was paid, not what happened.
        val unnamed = if (paymentEnd(text) != null) NAMED_IN_CAPS.replace(text, "$1 ") else text
        if (NOT_DONE.containsMatchIn(unnamed) || CARD_BLOCKED.containsMatchIn(text) || CONVERTED_EMI.containsMatchIn(text)) return null
        if (NO_MONEY_MOVED.containsMatchIn(unnamed)) return null
        // Text that only looks like a warning or a future step inside a real alert is set aside before the checks below.
        val safe = CHARGES_LATER.replace(SAFETY_LINE.replace(text, " "), " ")
        val core = AFTER_NOTE.replace(safe, " ")
        // A bank's own link or a WhatsApp help number at the end of a real alert is not a reason to drop it.
        val check = TRUSTED_LINK.replace(if (MOVED.containsMatchIn(core)) core else safe, " ")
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
        if (PAY_CODE.containsMatchIn(text) || SPEND_SUMMARY.containsMatchIn(text)) return null
        if (NOT_HAPPENED.containsMatchIn(text) && !anyFee) return null
        // A finished payment from your own account or card: words that are only a name, a note or a footer don't drop it.
        val doneFromYours = !future && verbNearAmount(check) && (YOUR_MASKED.containsMatchIn(check) || PAY_LATER_SPEND.containsMatchIn(check))
        if (!doneFromYours && (PROMO_MONEY.containsMatchIn(check) || NO_MONEY_SOFT.containsMatchIn(check))) return null
        val tagText = bankOfSender(source) != null && (TOLL_PAID.containsMatchIn(check) || TAG_FILLED.containsMatchIn(check))
        val skipped = SKIP.findAll(check).any { !(doneFromYours && SKIP_SOFT.matches(it.value.trim())) && !(tagText && it.value.trim().equals("hdfcbk.io", true)) }
        if (text.isEmpty() || (skipped && !isEmiDebit && !anyFee)) return null
        if (future || (duesOnly && !anyFee)) return null
        return Screen(billerOnly, feeDone, loanCredit, isEmiDebit, fee)
    }

    /**
     * True when the message is not a payment by Zelu's own rules (the checks parseSms starts with), as opposed to a
     * payment it could not read. Only the second kind belongs under Missed messages.
     */
    fun isNotAPayment(body: String, source: String): Boolean = screen(normalize(body), source) == null

    /**
     * A message Zelu's rules set aside that still reads like a finished payment from one of your own accounts or cards
     * (a past-tense debit or credit, a masked account number, an amount) and is not a failure, a code, a summary or a
     * debit still to come. Missed messages lists these, so a real payment dropped by a rule can be found and added.
     */
    fun mayBeDroppedPayment(body: String, source: String): Boolean {
        val t = normalize(body)
        if (!verbNearAmount(t) || !YOUR_MASKED.containsMatchIn(t)) return false
        if (NOT_DONE.containsMatchIn(t) || NOT_HAPPENED.containsMatchIn(t) || FUTURE_DEBIT.containsMatchIn(t) || PAY_CODE.containsMatchIn(t) || SPEND_SUMMARY.containsMatchIn(t) ||
            DEBIT_FAILED.containsMatchIn(t) || hasSuspiciousLink(body, source)) return false
        return screen(t, source) == null
    }

    // "Service charges for A/c no. XX7865 for May 24: … Total: INR 1103.54": the bank listing the charges it took.
    // One payment of the total, named for what it is (the separate figures inside are parts of it, never income).
    private val SERVICE_NOTICE = Regex("""(?i)^\s*service\s+charges?\s+for\s+a/?c""")
    private val TOTAL_AMT = Regex("""(?i)\btotal\s*:?\s*(?:inr|rs\.?|₹)\s*([\d,]+(?:\.\d{1,2})?)""")
    // Fees a bank or card takes, named plainly so they stand out: "Dr Card Charges ANNUAL" is a card's annual fee.
    private val CHARGE_NAMES = listOf(
        Regex("""(?i)\b(?:dr|debit)\s+card\s+charges?\b|\bannual\s+maintenance\s+charges?\b[^.]{0,40}\bdebit\s+card\b""") to "Debit card charges",
        Regex("""(?i)\bannual\s+maintenance\s+charges?\b|\bamc\b""") to "Annual maintenance charges",
        Regex("""(?i)\bcredit\s+card\s+(?:charges?|annual\s+fee)\b""") to "Credit card charges",
        Regex("""(?i)\bcard\s+charges?\b|\bannual\s+(?:fee|charges?)\b""") to "Card charges",
        Regex("""(?i)\bsms\s+(?:alert\s+)?charges?\b""") to "SMS charges",
        Regex("""(?i)\b(?:min(?:imum)?\s+bal(?:ance)?|non[- ]?maintenance)\b[^.]{0,20}\b(?:charges?|chrgs?|chgs?)\b""") to "Minimum balance charges",
        Regex("""(?i)\bsms\s*(?:chg|chrg|charge)s?\b""") to "SMS charges",
        Regex("""(?i)\b(?:nach|ecs|cheque|chq)\s*(?:/\s*ecs)?\s+return\b""") to "Return charges",
        Regex("""(?i)\blate\s+(?:payment\s+)?(?:fee|charges?)\b""") to "Late payment fee",
    )

    // Airtel Payments Bank: "Your transaction of amount 2000.0 against AEPS Cash Withdrawal … is successful" (no "Rs").
    private val AEPS_AMOUNT = Regex("""(?i)\btransaction\s+of\s+amount\s+([\d,]+(?:\.\d{1,2})?)\s+against\s+(AEPS\s+cash\s+withdrawal)""")

    // A fund house confirming money went into a fund: "Folio XX1974 - Your SIP instalment of Rs. 9999.50 towards Invesco India
    // Small Cap Fund - Regular Plan Growth is processed. Units Allotted ...". No "debited" in it, but the money has left the
    // account; it is read as a payment to the fund (Investments, not spending, because it names a folio or fund).
    private val FUND_BUY = Regex("""(?i)\b(?:your\s+)?((?:sip\s+)?(?:instal?ment|purchase|investment|lump\s?sum))\s+of\s+(?:rs\.?|inr|₹)\s*([\d,]+(?:\.\d{1,2})?)\s+(?:towards|in|for)\s+(.+?)\s+(?:is|has\s+been)\s+(?:processed|successful|received|confirmed|allotted)""")
    private val FUND_HINT = Regex("""(?i)\b(?:folio|units?\s+allotted|mutual\s+fund|nav)\b|\bMF\b""")

    private val FAVOURING = Regex("""(?i)\bby\s+(?:MB|IB|UPI|NEFT|IMPS|RTGS)?\s*\d{6,}\s+Fv\.?\s*([A-Za-z0-9][^,]{0,40}?)\s*(?:,|\bBal\b|$)""")
    private val AT_NAV = Regex("""(?i)\s+at\s+(?:a\s+)?nav\s+(?:of\s+)?(?:rs\.?\s*)?[\d,.]+""")

    /** The fund a fund-house confirmation is about ("Invesco India Small Cap Fund"), or null for any other message. */
    private fun fundOf(text: String): String? =
        if (!FUND_HINT.containsMatchIn(text)) null
        else FUND_BUY.find(text)?.groupValues?.get(3)?.substringBefore(" - ")?.substringBefore(" under ")?.trim()?.takeIf { it.isNotEmpty() }

    fun parseSms(body: String, receivedMs: Long?, source: String): Txn? {
        val fund = fundOf(normalize(body))
        val txn = parseSmsCore(body, receivedMs, source, fund) ?: return null
        // The payee of a fund purchase is the fund itself, not words like "NAV" that follow it.
        if (fund != null) return txn.copy(counterparty = fund)
        // Union Bank: "Dr Rs1000.00 on 23-11-26 22:07 by MB 493189447977 Fv.Meta, Bal ...": the payee follows "Fv."
        // (favouring); the number before it is only the reference.
        FAVOURING.find(normalize(body))?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { n ->
            // It writes only the first letters of the name ("Fv. Zoma,"): enough for a shop everyone knows.
            return txn.copy(counterparty = Brands.cutShop(n)?.first ?: n) }
        return txn
    }

    // True when position [at] sits inside an open "(" ... ")" of [text].
    private fun insideBrackets(text: String, at: Int): Boolean {
        val open = text.lastIndexOf('(', at)
        if (open < 0) return false
        val close = text.indexOf(')', open)
        return close > at
    }

    private val YOUR_PAYMENT_REACHED = Regex(
        """\bpayment\b(?:\s+of)?\s*(?:(?:rs\.?|inr|₹)\s*)?(?:[\d,]+(?:\.\d+)?)?\s*(?:has\s+been\s+|is\s+|was\s+)?received\s+(?:from\s+you|(?:towards|for|against)\s+(?:your|flat|unit|maintenance|the\s+maintenance|society))\b|""" +
            """\breceived\s+your\s+payment\b|\bthank(?:s|\s+you)\s+for\s+(?:paying|your\s+payment)\b""", RegexOption.IGNORE_CASE)

    private fun parseSmsCore(body: String, receivedMs: Long?, source: String, fund: String?): Txn? {
        val said = normalize(body); val cardSpend = plainCardSpend(said)
        val text = (cardSpend ?: said).let { t -> AEPS_AMOUNT.replace(t) { m -> "Rs " + m.groupValues[1] + " debited for " + m.groupValues[2] } }
            .let { t -> if (fund == null) t else AT_NAV.replace(FUND_BUY.replace(t) { m ->
                // Rewritten as a plain debit so the rest of the parser reads it; "mutual fund" keeps it under Investments.
                "Rs " + m.groupValues[2] + " debited for " + m.groupValues[1].replaceFirstChar { it.uppercase() } + " in " + fund + " (mutual fund)" }, "") }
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
        // A society, school or shop saying your payment reached it: the bank's own message has already told that payment, and it
        // is no money coming in.
        if (direction == Dir.CREDIT && YOUR_PAYMENT_REACHED.containsMatchIn(text) && bankOfSender(source) == null && accountOf(text, source, direction).isBlank()) return null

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
            // "Rs.560.00 (incl tip Rs.60.00) spent": a figure in brackets is a part or a note; the one outside is the payment.
            val pool1 = pool0.filter { !ORIGINAL_AMT.containsMatchIn(text.substring(0, it.range.first)) }.ifEmpty { pool0 }
            val pool = pool1.filter { !insideBrackets(text, it.range.first) }.ifEmpty { pool1 }
            val chosen = pool.minByOrNull { abs(it.range.first - keywordIndex) } ?: pool.first()
            valueOf(chosen, text)
        } ?: return null
        if (amount <= 0.0) return null

        val date = paymentDate(parseDate(text, receivedMs), receivedMs)
        val ref = REF.find(text)?.groupValues?.get(1)
        // Prefer a known merchant (clean, groups duplicates); then the ACH biller name;
        // then the generic "to/at NAME" and "after-amount NAME" fallbacks, junk filtered out.
        var counterparty = canonicalMerchant(text)
        // "a/c linked to virtual address paytm.s20uk16@pty is credited": the payee is that UPI address.
        if (counterparty == null) counterparty = VIRTUAL_ADDR.find(text)?.groupValues?.get(1)?.takeIf { it.length >= 3 }
        if (counterparty == null) counterparty = DEPOSITED_TO.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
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
        if (counterparty == null && direction == Dir.DEBIT && CARD_SPENT.containsMatchIn(text)) counterparty = AFTER_TIME_SHOP.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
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
        // A name of up to 40 letters first: a longer read can start too early and swallow it ("from your ICICI Bank FASTag for toll at NELAMANGALA TOLL PLAZA").
        if (counterparty == null) counterparty = CP_SHORT.findAll(text).firstNotNullOfOrNull { cleanCp(it.groupValues[1]) }
        if (counterparty == null) counterparty = CP.findAll(text).firstNotNullOfOrNull { cleanCp(it.groupValues[1]) }
        if (counterparty == null) counterparty = cleanCp(MERCHANT_AFTER.find(text)?.groupValues?.get(1))

        if (counterparty == null && direction == Dir.DEBIT) counterparty = sentTo(text) ?: SWIPED_AT.find(text)?.groupValues?.get(1)?.substringBefore(',')?.replace('_', ' ')?.trim(' ', '.')?.takeIf { s -> s.count { it.isLetter() } >= 3 }?.let { cleanCp(it) }
        if (counterparty == null && direction == Dir.CREDIT) counterparty = IMPS_FROM.find(text)?.groupValues?.get(1)?.let { cleanCp(it) }
        // A shop's name the bank cut off ("At Blin On 28-12"), when only one well-known shop starts so.
        if (direction == Dir.DEBIT) Brands.cutShop(counterparty)?.first?.takeIf { Regex("(?i)\\bat\\s+" + Regex.escape(counterparty!!) + "\\b").containsMatchIn(text) }?.let { counterparty = it }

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
        // "sent to UNION BANK LOAN 0455": your own transfer to the loan names it without the word "account".
        if (direction == Dir.DEBIT && counterparty == null) TO_LOAN.find(text)?.let { m -> counterparty = (bankNamed(m.groupValues[1]) ?: m.groupValues[1].trim()) + " Loan " + m.groupValues[2] }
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
        else if (loanCredit) LOAN_AC.find(text)?.groupValues?.get(1)?.let { n -> accountOf(text, source, direction).substringBefore(' ') + " Loan " + n }
            ?: accountOf(text, source, direction).substringBefore(' ')
        else accountOf(text, source, direction)

        // A refund or reversal often quotes the reference of the payment it undoes, and a transfer between your own accounts
        // carries one reference on both banks' messages: the money coming in gets its own ID, so neither replaces the other.
        val id = if (ref != null) "ref-$ref" + (if (direction == Dir.CREDIT) CREDIT_ID_SUFFIX else "")
        else "sms-" + hash("$date|$amount|${direction.key}|$text")   // .key: the same ids as before the enum

        // Stored in the bank's own words, so a rebuild finds the message it came from.
        return Txn(id, date, paiseOf(amount), direction, counterparty, ref, if (cardSpend != null) said else text, source, account, receivedMs ?: 0L)
    }

    // For the "add by hand" screen: the first rupee amount in a message, and the account it names.
    fun firstAmount(body: String): Double? =
        AMOUNT.find(WS.replace(body, " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    fun accountFor(body: String, source: String, direction: Dir): String =
        accountOf(WS.replace(body, " ").trim(), source, direction)

    // ---- UPI AutoPay / mandates ----
    private val M_WORD = Regex("""\b(upi[- ]?(?:auto ?pay|mandate)|auto ?pay|e-?mandate|mandate)\b""", RegexOption.IGNORE_CASE)
    private val M_END = Regex("""\b(revok(?:ed|e)|cancel+ed|deleted|removed|expired|terminated|declined|rejected|failed|unsuccessful|closed)\b""", RegexOption.IGNORE_CASE)
    private val M_PAUSE = Regex("""\bpaus(?:ed|e)\b""", RegexOption.IGNORE_CASE)
    private val M_NEW = Regex("""\b(created|registered|activated|approved|set ?up|successfully|resumed|modified|accepted)\b""", RegexOption.IGNORE_CASE)
    private val M_SCHED = Regex("""\b(scheduled|will be debited|pre-?debit|upcoming)\b""", RegexOption.IGNORE_CASE)
    private val M_OTP = Regex("""\b(otp|one[- ]time password|offer|cashback|click|apply now)\b""", RegexOption.IGNORE_CASE)
    private val M_NAME = listOf(
        Regex("""towards\s+(.+?)\s*(?:auto ?pay\b|from\b|for\b|of\b|(?:is|has|was|will)\s+(?:been|be|scheduled|due|set|created|registered)\b|(?:scheduled|via|umrn|umn)\b|on\s+\d|\.|,|$)""", RegexOption.IGNORE_CASE),
        Regex("""auto ?pay\s+for\s+(.+?)\s+(?:debit|of|is|has|for|from)\b""", RegexOption.IGNORE_CASE),
        Regex("""mandate\s+(?:on|for|with|to|towards)\s+(.+?)\s+(?:for|of|from|is|has|worth|rs|inr|₹)\b""", RegexOption.IGNORE_CASE),
        Regex("""merchant\s*(?:name)?\s*[:\-]\s*(.+?)(?:\.|,|\s{2}|$)""", RegexOption.IGNORE_CASE),
    )
    private val M_ON = Regex("""\bon\s*\.?\s*(\d{1,2})[-/](\d{1,2})[-/](\d{2}|\d{4})\b""", RegexOption.IGNORE_CASE)

    // HDFC writes the month first here: "Upcoming mandate set for 01/23/26 12:00 AM ,your account will be debited with Rs 186.00towards ...".
    // It comes a day or so ahead, so of the two ways to read it the one nearest the message's own day is right.
    private val M_SET_FOR = Regex("""\bmandate\s+set\s+for\s+(\d{1,2})/(\d{1,2})/(\d{4}|\d{2})\b""", RegexOption.IGNORE_CASE)
    private fun setForDay(text: String, ms: Long): String? {
        val (a, b, y) = M_SET_FOR.find(text)?.destructured ?: return null
        val year = y.toInt().let { if (it < 100) it + 2000 else it }
        return listOf(a.toInt() to b.toInt(), b.toInt() to a.toInt()).mapNotNull { (mm, dd) ->
            try { val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(year, mm - 1, dd); cal.timeInMillis } catch (_: Exception) { null }
        }.minByOrNull { kotlin.math.abs(it - ms) }?.let { fmt(it) }
    }

    fun parseMandate(body: String, receivedMs: Long?, source: String): Mandate? {
        val text = WS.replace(body, " ").trim()
        if (text.isEmpty() || !M_WORD.containsMatchIn(text) || M_OTP.containsMatchIn(text)) return null
        val status = when {
            M_END.containsMatchIn(text) -> "ended"
            M_PAUSE.containsMatchIn(text) -> "paused"
            M_SCHED.containsMatchIn(text) -> "scheduled"
            M_NEW.containsMatchIn(text) -> "active"
            else -> return null
        }
        var name: String? = null
        for (r in M_NAME) {
            val g = r.find(text)?.groupValues?.get(1)?.replace("<", "")?.replace(">", "")?.trim(' ', '.', ',', ':', '-') ?: continue
            if (g.length in 2..90 && !g.equals("upi", true)) { name = g; break }
        }
        name ?: return null
        val merchant = if (name == name.uppercase()) titleCase(name) else name
        val amount = AMOUNT.find(text)?.let { valueOf(it, text) }
        val next = if (status == "scheduled") M_ON.find(text)?.let { m ->
            try {
                val dd = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
                var yy = m.groupValues[3].toInt(); if (yy < 100) yy += 2000
                val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
                fmt(cal.timeInMillis)
            } catch (_: Exception) { null }
        } ?: setForDay(text, receivedMs ?: System.currentTimeMillis()) else null
        val ms = receivedMs ?: System.currentTimeMillis()
        val account = accountOf(text, source, Dir.DEBIT)
        return Mandate(merchant.lowercase().replace(Regex("[^a-z0-9]"), ""), merchant, amount, account, if (status == "scheduled" && next == null) "active" else status, next, ms, ms, text, source)
    }

    // "EMI of Rs.10,000 ... has been debited ... Next EMI of Rs.10,000 will be debited on 05-11-26": the payment is read
    // by parseSms, and the line about the next one is a reminder for the Dues page.
    private val NEXT_EMI = Regex("""\bnext\s+(?:emi|instal?ment)\b(?:[^.]|\.(?=\d)|(?<=rs)\.)*""", RegexOption.IGNORE_CASE)

    /** The reminder in a completed payment's "Next EMI ... will be debited on ..." line, if it has one. */
    fun nextReminder(body: String, receivedMs: Long?, source: String): Reminder? {
        val text = WS.replace(body, " ").trim()
        val next = NEXT_EMI.find(text)?.value ?: return null
        val loan = LOAN_AC.find(text)?.value?.let { " for $it" } ?: ""
        val r = parseReminder("$next$loan.", receivedMs, source) ?: return null
        return r.copy(raw = text)
    }

    // Parse a bill / payment reminder (a "due" or "will be debited" notice) into a Reminder.
    // Called by Ingest only when parseSms returned null, so a completed payment is never a reminder.
    fun parseReminder(body: String, receivedMs: Long?, source: String): Reminder? {
        // "Total amount due: INR Dr. 13028.96": the "Dr." between the currency and the figure is a label, not text.
        val text = Regex("""(?i)\b(INR|Rs\.?|₹)\s*Dr\.?\s*(?=\d)""").replace(WS.replace(body, " ").trim(), "$1 ")
        if (text.isEmpty() || NOT_REMINDER.containsMatchIn(text)) return null
        // Must read like an upcoming / due payment.
        if (!FUTURE_DEBIT.containsMatchIn(text) && !DUES_NOTICE.containsMatchIn(text) && !ASKED_FOR.containsMatchIn(text)) return null
        // A statement with nothing to pay ("Total Amt Due: Rs.0.00 ... No payment is required").
        if (NOTHING_DUE.containsMatchIn(text)) return null
        // Money that comes to you, or stays yours: a deposit that matures, a salary on its way, a payout.
        if (asksForNothing(text, receivedMs) || (MONEY_TO_COME.containsMatchIn(text) && !PAY_IT.containsMatchIn(text))) return null

        val amounts = AMOUNT.findAll(text).toList()
        if (amounts.isEmpty()) return null
        val loanNo = LOAN_AC.find(text)?.groupValues?.get(1)
        // The bill amount: the first figure that isn't a balance / limit / min-due.
        val billAmt = amounts.firstOrNull { m ->
            !REM_SKIP_AMT.containsMatchIn(text.substring(0, m.range.first))
        } ?: (if (loanNo != null) return null else amounts.first())
        val amount = valueOf(billAmt, text)?.takeIf { it > 0.0 } ?: return null
        val minAmount = MIN_AMT.find(text)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
        val dueDate = parseDueDate(text, receivedMs) ?: parseDate(text, receivedMs)
        val recurring = RECURRING.containsMatchIn(text)

        var cp = canonicalMerchant(text)
            ?: ACH_PAYEE.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) }
            ?: billerName(text, source)
            ?: comingPayee(text)
            ?: CP.findAll(text).firstNotNullOfOrNull { cleanCp(it.groupValues[1]) }
        // A message about a loan names the loan, never a savings account of yours.
        if (loanNo != null) {
            val bk = accountOf(text, source, Dir.DEBIT).substringBefore(' ').takeIf { it.isNotBlank() && !it.all { c -> c.isDigit() } } ?: bankInText(text)
            cp = (if (bk.isNotEmpty()) "$bk " else "") + "Loan $loanNo"
        }
        var account = if (loanNo != null) accountOf(text, source, Dir.DEBIT).substringBefore(' ') else accountOf(text, source, Dir.DEBIT)
        // An insurance premium names the insurer and the policy, never a bank account or a phrase from its last sentence
        // ("Pay to keep the policy in force").
        if (loanNo == null) POLICY_NO.find(text)?.let { m ->
            val insurer = INSURER.find(text)?.value ?: INSURER.find(source)?.value ?: (if (source.uppercase().contains("LICIND")) "LIC" else null)
            if (insurer != null) {
                cp = "${if (insurer.equals("lic", true)) "LIC" else insurer} policy ${m.groupValues[1].takeLast(4)}"
                if (account.contains(m.groupValues[1].takeLast(4))) account = ""
            }
        }
        // A card bill is named after the card ("ICICI CC 8003"), never a word from its warning ("reported to Credit Bureaus").
        if (loanNo == null && account.isNotBlank() && CARD_BILL.containsMatchIn(text)) cp = null
        val ref = REF.find(text)?.groupValues?.get(1)
        val id = if (ref != null) "rem-$ref" else "rem-" + hash("$dueDate|$amount|$text")
        return Reminder(id, dueDate, amount, minAmount, cp, account, recurring, text, source)
    }

    // Who a coming autopay is for: "will be deducted on 01/01/27 For NETFLIX mandate", "towards ACH D- ASHA FINANCE INDIA P".
    private val FOR_MANDATE = Regex("""\bfor\s+(?!(?:the|your|a|an|upi|e-?)\b)([A-Za-z][A-Za-z0-9 .&'\-]{2,60}?)\s+(?:e-?|upi )?mandate\b""", RegexOption.IGNORE_CASE)
    private val TOWARDS_ACH = Regex("""\btowards\s+(?:NACH|ACH|ECS)[ /-]*(?:DR|D)?[-/ ]+([A-Za-z][A-Za-z0-9 .&']{2,60}?)(?=\s*(?:umrn|umn|mandate|ref|on\s+\d)\b|\s*[-.,;:/]|\s*$)""", RegexOption.IGNORE_CASE)
    private val TOWARDS_FAILED = Regex("""\btowards\s+([A-Za-z][A-Za-z0-9 .&'\-]{2,40}?)\s+(?:could|was|is|has|will)\b""", RegexOption.IGNORE_CASE)
    private fun comingPayee(text: String): String? = (FOR_MANDATE.find(text) ?: TOWARDS_ACH.find(text) ?: TOWARDS_FAILED.find(text) ?: TOWARDS_PAYEE.find(text))?.groupValues?.get(1)?.let { cleanCp(it) }
        ?.takeIf { n -> n.length >= 3 && !NOT_A_NAME.containsMatchIn(n) }?.let { if (it == it.uppercase()) titleCase(it) else it }
    private val NOT_A_NAME = Regex("""\b(?:your|a/?c|account|loan|card|payment|nach|ach|ecs|emi|premium|policy|dues?|bill|mandate|minimum|auto ?pay|upi|si|standing|instructions?)\b""", RegexOption.IGNORE_CASE)

    private val POLICY_NO = Regex("""\bpolicy\s*(?:no\.?|number|#)?\s*:?\s*(?:XX|x+|\*+)?(\d{4,})""", RegexOption.IGNORE_CASE)
    private val INSURER = Regex("""\b(?:LIC|HDFC Life|HDFC Ergo|ICICI Lombard|ICICI Pru(?:dential)?(?: Life)?|SBI Life|Max Life|Tata AIA|Bajaj Allianz|Kotak Life|Star Health|Niva Bupa|Care Health|Aditya Birla Health|PNB MetLife|Canara HSBC)\b""", RegexOption.IGNORE_CASE)

    // Electricity, gas, water, internet, DTH, society and school bills, named for who sends them: the biller list by word in
    // the message or by sender ("MSEDCL", "BESCOM"), "Your <NAME> electricity bill", or the kind of bill ("Society
    // maintenance", "School fees"). Before, only a few phone companies got a name and the rest showed as a blank "Bill".
    private val EXTRA_BILLERS = mapOf("MNGL" to "MNGL", "BSES" to "BSES", "TATA POWER" to "Tata Power", "TATA PLAY" to "Tata Play",
        "MAHANAGAR GAS" to "Mahanagar Gas", "ACT FIBERNET" to "ACT Fibernet", "HATHWAY" to "Hathway", "TORRENT POWER" to "Torrent Power",
        "ADANI ELECTRICITY" to "Adani Electricity", "IGL" to "IGL", "BWSSB" to "BWSSB")
    private val YOUR_X_BILL = Regex("""\byour\s+([A-Za-z][A-Za-z&.' ]{1,30}?)\s+(?:electricity|power|gas|piped gas|water|broadband|internet|fibre|fiber|dth|postpaid|landline)\b""", RegexOption.IGNORE_CASE)
    private val KIND_BILL = Regex("""\b(society|apartment|school|college|tuition)\s+(?:maintenance\s+)?(fees?|charges|bill|dues|maintenance)\b""", RegexOption.IGNORE_CASE)
    private fun billerName(text: String, source: String): String? {
        val up = text.uppercase()
        (BILLER_NAMES + EXTRA_BILLERS).entries.firstOrNull { (k, _) -> Regex("""\b${Regex.escape(k)}\b""").containsMatchIn(up) }?.let { return it.value }
        BILLER_NAMES.entries.firstOrNull { source.uppercase().contains(it.key) }?.let { return it.value }
        YOUR_X_BILL.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 && !it.equals("monthly", true) && !it.equals("latest", true) }
            ?.let { return if (it == it.uppercase()) it else titleCase(it) }
        KIND_BILL.find(text)?.let { m ->
            val k = m.groupValues[1].lowercase()
            return if (k == "society" || k == "apartment") "Society maintenance" else if (k == "tuition") "Tuition fees" else titleCase(k) + " fees"
        }
        return null
    }

    // The date following a "due on / due by / payable by / last date" keyword — numeric
    // (02/11/26) or named-month (02 Nov 26). Null if none found.
    // "Total Amt Due Rs 119; … Payable by 10/08/2024": the first "due" has no date after it, so every one is tried.
    private fun parseDueDate(text: String, receivedMs: Long? = null): String? =
        DUE_KW.findAll(text).firstNotNullOfOrNull { dueDateAfter(text, it, receivedMs) }

    private fun dueDateAfter(text: String, kw: MatchResult, receivedMs: Long? = null): String? {
        // A date that starts within the next 24 characters, read whole: cut at 32, "14-01-2027" once became 2020.
        val after = text.substring((kw.range.last + 1).coerceAtMost(text.length)).take(40)
        DATE.find(after)?.takeIf { it.range.first <= 24 }?.let { m ->
            return try {
                val dd = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
                var yy = m.groupValues[3].toInt(); if (yy < 100) yy += 2000
                val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
                fmt(cal.timeInMillis)
            } catch (_: Exception) { null }
        }
        DATE_NAMED.find(after)?.takeIf { it.range.first <= 24 }?.let { m ->
            val mm = MONTHS[m.groupValues[2].lowercase().take(3)] ?: return null
            val dd = m.groupValues[1].toInt()
            // No year ("payable by 05 Jan"): a due date is ahead of the message, so a December statement's "05 Jan" is next
            // January, not the January already gone.
            val sent = fmt(receivedMs ?: System.currentTimeMillis())
            var yy = m.groupValues[3].toIntOrNull() ?: sent.take(4).toInt().let { y ->
                if (Dates.daysBetween("%04d-%02d-%02d".format(y, mm, dd.coerceIn(1, 28)), sent) > 60) y + 1 else y }
            if (yy < 100) yy += 2000
            return try {
                val cal = GregorianCalendar(IST); cal.isLenient = false; cal.clear(); cal.set(yy, mm - 1, dd)
                fmt(cal.timeInMillis)
            } catch (_: Exception) { null }
        }
        return null
    }

    // Balance-only alerts ("Available Bal in HDFC Bank A/c XX5997 ... is INR 77,617.50").
    // Returns (account label, balance, received ms) or null if this isn't a balance message.
    private val BAL_WORD = Regex("""\b(avail(?:able)?\.?\s*bal(?:ance)?|a/?c\s*bal(?:ance)?|current\s*balance|bal(?:ance)?\s*(?:is|:))""", RegexOption.IGNORE_CASE)
    private val BAL_AMT = Regex("""bal(?:ance)?.{0,90}?(?:Rs\.?|INR|₹)\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val TXN_WORD = Regex("""\b(debited|credited|spent|withdrawn|paid|sent|received|purchase|txn|transaction)\b""", RegexOption.IGNORE_CASE)

    // A plain "Bal Rs762.15" (Union Bank) counts too; "Avl", "Current" and the rest are optional in front of it.
    private val TXN_BAL = Regex("""(?:(?:avl|avail(?:able)?|current|curr|closing)\.?\s*)?bal(?:ance)?\.?\s*(?:is|:|-)?\s*(?:Rs\.?|INR|₹)?\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    // "Avl Bal Rs 12,855.00" tail on a debit/credit alert (for banks with no daily balance SMS).
    fun balanceFromTxn(body: String): Double? =
        TXN_BAL.find(body.replace("\n", " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    private val TXN_LIMIT = Regex("""(?:avl|avbl|available)\.?\s*(?:cr(?:edit)?\.?\s*)?(?:lmt|limit)\.?\s*(?:is|:|-)?\s*(?:Rs\.?|INR|₹)?\s*:?\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    // "Avl Lmt Rs 1,20,000" on a credit-card alert.
    fun limitFromTxn(body: String): Double? =
        TXN_LIMIT.find(body.replace("\n", " "))?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    private val CARD_DIGITS = Regex("""(?:card|ending(?:\s*with)?)\s*(?:no\.?\s*)?[\dXx*]*?(\d{4})\b""", RegexOption.IGNORE_CASE)
    private val CARD_TOTAL_LIMIT = Regex("""credit\s*limit.{0,80}?changed\s+from\s+(?:INR|Rs\.?|₹)?\s*[\d,]+(?:\.\d+)?\s+to\s+(?:INR|Rs\.?|₹)?\s*([\d,]+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    // Any bank SMS (payment received, limit change, enquiry reply...) that states a card's limit.
    // Returns (account label, amount, isTotalLimit). Available limit beats total limit in the UI.
    fun cardLimit(body: String, source: String): Triple<String, Double, Boolean>? {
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
    fun isLoanAccountText(body: String): Boolean {
        val t = body.replace("\n", " ")
        return LOAN_CREDIT.containsMatchIn(t) || LOAN_AC.containsMatchIn(t)
    }

    fun parseBalance(body: String, receivedMs: Long?, source: String): Triple<String, Double, Long>? {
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

    // Best-effort account label, e.g. "HDFC 5997" or "HDFC CC 1291".
    private fun accountOf(rawText: String, source: String, direction: Dir?): String {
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

    private fun canonicalMerchant(text: String): String? {
        val t = withoutPaymentsBank(text)
        return MERCHANT_MAP.firstOrNull { it.first.containsMatchIn(t) }?.second
    }

    // "Airtel Payments Bank", "Jio Payments Bank": the bank a payment left from. Airtel and Jio are also billers, so the
    // bank's name must not make the payee "Airtel" or the category Bills.
    private val PAYMENTS_BANK = Regex("""\b(?:airtel|jio|paytm|fino|nsdl|india\s+post)\s+payments?\s+bank\b""", RegexOption.IGNORE_CASE)
    fun withoutPaymentsBank(text: String): String = PAYMENTS_BANK.replace(text, " ")

    private val SALUTATION = Regex("""^(m/?s|mr|mrs|ms|dr|shri|smt|sri)\.?\s+""", RegexOption.IGNORE_CASE)

    private val UPI_REF_ONLY = Regex("""(?i)^(?:upi|imps|neft)[-/ ]?[\w-]*\d{6,}$""")
    private val NOT_A_PAYEE = setOf("cr", "dr", "upi", "imps", "neft", "rtgs", "you", "your", "us", "me", "self", "user")
    // "towards NACH-DR-BAJAJ FINANCE LTD" -> "BAJAJ FINANCE LTD": how it was paid, not who.
    private val CP_LEAD = Regex("""^(?:(?:towards|for)\s+)?(?:(?:NACH|ACH)[- ]?(?:DR|D)?[- /]+)?(?:(?:POS|UPI|IMPS|NEFT|RTGS)(?:\s+(?:from|to|txn at|at))?\s+(?=[A-Za-z]))?""", RegexOption.IGNORE_CASE)

    private val TRAIL_WORDS = Regex("""(?i)\s+(?:(?:is|was|has\s+been)\s+(?:successful|completed|done)\b.*|shortly\b.*|for\s*$|for\s+(?:INR|Rs\.?|₹)\b.*|(?:from|via|using)\s+(?:your\s+)?(?:phonepe|paytm|amazon\s*pay|mobikwik)\s+(?:wallet|balance)\b.*)$""")
    private fun cleanCp(raw: String?): String? {
        val s = (raw?.trim()?.trim('.', ',', ';', ':')?.trim() ?: return null).replace(SALUTATION, "").replace(CP_LEAD, "").trim()
            // "To The Belgian Waffle Co": a capitalised "The" starts a shop's name; keep the name, drop the article.
            .replace(Regex("""^The\s+(?=[A-Z])"""), "").trim()
            // "GOOGLE *Bigo": a card network's marker between the gateway and the shop.
            .replace(Regex("""\s*\*\s*"""), " ").trim()
            // Words that follow the name in the sentence, not part of it: "SHARMA STORES is successful", "ANITA R shortly",
            // "KIRANA MART from PhonePe Wallet".
            .replace(TRAIL_WORDS, "").trim()
        if (s.length < 2) return null
        if (s.startsWith("through ", ignoreCase = true)) return null     // "through By Transfer", "through BULK POSTING": how, not who
        if (s.lowercase() in NOT_A_PAYEE || UPI_REF_ONLY.matches(s)) return null
        if (DATE_LIKE.matches(s) || s.matches(Regex("""(?i)^on\s+\d.*"""))) return null
        if (CP_JUNK.containsMatchIn(s) && !s.startsWith("go digit", ignoreCase = true)) return null
        // "mobile XXXXXXX288", "a/c XXXX1234": a masked number, not a name.
        if (Regex("""(?i)\b(?:mobile|a/?c|account|card)\b.*[x*]{3,}""").containsMatchIn(s) || Regex("""[Xx*]{4,}\d""").containsMatchIn(s)) return null
        // A bank/account/card string (bank name plus digits) is your own account, not a payee.
        if (BANK.containsMatchIn(s) && s.any { it.isDigit() }) return null
        return s
    }

    private val SUG_JUNK = setOf("rs", "inr", "upi", "call", "sms", "block", "acct", "acc", "account", "bank", "avl", "bal", "available",
        "balance", "debited", "credited", "dispute", "not", "you", "your", "info", "ref", "refund", "dear", "customer", "card", "txn",
        "transaction", "payment", "paid", "sent", "received", "transfer", "thru", "through", "via", "vide", "the", "for", "from", "with",
        "and", "total", "limit", "lmt", "convert", "missed", "know", "more", "emi", "conversion", "mob", "bk", "dont", "share", "pin", "cvv",
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec", "xx", "to", "on", "at", "by", "umrn", "mandate", "alert",
        "wdl", "pos", "atm", "withdrawal", "cash", "maintain", "sufficient", "interest", "int", "cr", "dr", "neft", "imps")
    private val CAP_SEQ = Regex("""\b([A-Z][A-Za-z]{2,}(?: [A-Z][A-Za-z]{2,}){0,3})\b""")
    private val CAMEL = Regex("""\b([a-z]+[A-Z][A-Za-z]+)\b""")
    private val VPA = Regex("""\b([A-Za-z][\w.\-]{2,})@[A-Za-z][\w.\-]*\b""")

    // Names that could be the payee, read out of the SMS, best guesses first. Offered when a title looks wrong.
    /** A word from the bank's own wording, not a name for whoever was paid: the bank itself ("Hdfc") or a line like "To Block & Reissue Call". */
    fun isBankWord(s: String, source: String): Boolean {
        val w = s.trim().lowercase()
        if (w in SUG_JUNK || w in BANK_WORDS) return true
        val bank = bankOfSender(source)?.lowercase()
        if (bank != null && (w == bank || w.startsWith("$bank ") || bank.startsWith(w))) return true
        return IndianBanks.forAccount(s)?.let { true } ?: false
    }
    private val BANK_WORDS = setOf("reissue", "re-issue", "blocked", "unblock", "helpline", "customer care", "contact", "report", "fraud", "immediately",
        "otp", "never", "statement", "credit card", "debit card", "netbanking", "net banking", "mobile banking", "bank card", "your card", "kindly", "please")

    fun suggestTitles(body: String, current: String?): List<String> {
        val text = WS.replace(body, " ").trim()
        val found = ArrayList<String>()
        fun add(raw: String?) {
            var s = cleanCp(raw) ?: return
            s = s.split("*").first().trim()
            if (s.length < 3 || DATE_LIKE.matches(s)) return
            // "HDFC LTD UMRN": drop the filler words at the end and keep the name before them.
            val words = s.split(" ").filter { it.isNotBlank() }.dropLastWhile { it.lowercase().trim(':', '.', ',') in SUG_JUNK }
            if (words.isEmpty() || words.any { it.lowercase() in SUG_JUNK } || BANK.matches(s)) return
            // A name followed by "BANK" in the message is the bank itself ("-SHANKAR BANK"), and a month-year is a date.
            if (Regex("""\b${Regex.escape(s)}\s+bank\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) return
            if (Regex("""^[A-Za-z]{3}-\d{4}$""").matches(s)) return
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

    private fun titleCase(s: String): String =
        s.lowercase().split(" ").joinToString(" ") { w ->
            if (w.isEmpty()) w else w.replaceFirstChar { it.uppercase() }
        }

    private val DATE_MON = Regex("""\b(\d{1,2})[-/ ]?([A-Za-z]{3})[a-z]*[-/ ]?(\d{2}|\d{4})\b""")

    // The earliest date written in the message, as numbers (14-03-26) or with a month name (11-Mar-26, 12Mar26).
    private fun firstDate(text: String): Triple<Int, Int, Int>? {
        DATE_ISO.find(text)?.let { iso ->
            val other = listOfNotNull(DATE.find(text), DATE_MON.findAll(text).firstOrNull { MONTHS.containsKey(it.groupValues[2].lowercase()) })
            if (other.none { it.range.first < iso.range.first })
                return Triple(iso.groupValues[3].toInt(), iso.groupValues[2].toInt(), iso.groupValues[1].toInt())
        }
        val a = DATE.find(text)
        val b = DATE_MON.findAll(text).firstOrNull { MONTHS.containsKey(it.groupValues[2].lowercase()) }
        val useB = b != null && (a == null || b.range.first < a.range.first)
        if (useB) return Triple(b!!.groupValues[1].toInt(), MONTHS[b.groupValues[2].lowercase()]!!, b.groupValues[3].toInt())
        if (a != null) return Triple(a.groupValues[1].toInt(), a.groupValues[2].toInt(), a.groupValues[3].toInt())
        // "on 31-Dec" with no year: year 0 means "the year it was sent" (see parseDate).
        DATE_MON_NO_YEAR.find(text)?.let { m -> MONTHS[m.groupValues[2].lowercase()]?.let { return Triple(m.groupValues[1].toInt(), it, 0) } }
        return null
    }
    private val DATE_MON_NO_YEAR = Regex("""\b(\d{1,2})[-/ ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\b(?![-/ ]?\d)""", RegexOption.IGNORE_CASE)

    // A payment can't happen in a later month than the message telling you about it: a bank that writes a wrong month
    // or year ("28-12-26" in October) gets the day the message arrived. Bills (due dates) are not checked here.
    internal fun paymentDate(parsed: String, receivedMs: Long?): String {
        val arrived = fmt(receivedMs ?: System.currentTimeMillis())
        return if (parsed.take(7) > arrived.take(7)) arrived else parsed
    }

    private val MONTH_FIRST = Regex("""\b\d{1,2}/\d{1,2}/\d{4}\s+\d{1,2}:\d{2}:\d{2}\s*[AP]M\b""", RegexOption.IGNORE_CASE)
    private fun parseDate(text: String, receivedMs: Long?): String {
        var m = firstDate(text)
        // "on 3/11/2026 9:12:33 AM" (HDFC's tag texts) puts the month first: with both ways possible, the day nearest the message's arrival is right.
        if (m != null && receivedMs != null && m.first in 1..12 && m.second in 1..12 && MONTH_FIRST.containsMatchIn(text)) {
            fun off(d: Int, mo: Int) = kotlin.math.abs(GregorianCalendar(IST).apply { clear(); set(m!!.third, mo - 1, d) }.timeInMillis - receivedMs)
            if (off(m.second, m.first) < off(m.first, m.second)) m = Triple(m.second, m.first, m.third)
        }
        if (m != null) {
            val dd = m.first
            val mm = m.second
            var yy = m.third
            // No year in the message: the year it arrived, or the year before when that would put the payment after the
            // message ("on 31-Dec", received just after midnight on 1 January, is last year's 31 December).
            val sent = fmt(receivedMs ?: System.currentTimeMillis())
            if (yy == 0) yy = sent.take(4).toInt().let { y -> if ("%04d-%02d-%02d".format(y, mm, dd) > sent) y - 1 else y }
            if (yy < 100) yy += 2000
            try {
                val cal = GregorianCalendar(IST)
                cal.isLenient = false
                cal.clear()
                cal.set(yy, mm - 1, dd)
                return fmt(cal.timeInMillis)
            } catch (_: Exception) {
                // invalid date, fall through to received time
            }
        }
        val base = receivedMs ?: System.currentTimeMillis()
        return fmt(base)
    }

    private fun fmt(ms: Long): String {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        f.timeZone = IST
        return f.format(Date(ms))
    }

    // Non-cryptographic 32-bit string hash (cyrb53-style) to dedupe SMS without a ref.
    private fun hash(s: String): String {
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
