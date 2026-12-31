package com.koolicream.zelu
import org.junit.Test
class ProbeTest {
    @Test fun probe() {
        val t = Dates.parse("2026-12-18").timeInMillis + 40_000_000L
        val out = StringBuilder()
        for ((from, m) in listOf(
            "AX-HDFCBK-S" to "Spent Rs.1250 On HDFC Bank Card 4821 At SWIGGY On 2026-12-18:14:22:10.Not You? To Block+Reissue Call 18002586161/SMS BLOCK CC 4821 to 7308080808",
            "AX-HDFCBK-S" to "Spent Rs.1250 From HDFC Bank Card x4821 At BLINKIT On 2026-12-18:14:22:10 Bal Rs.85000 Not You? Call 18002586161/SMS BLOCK DC 4821 to 7308080808",
            "AX-HDFCBK-S" to "Rs.450.00 without OTP/PIN HDFC Bank Card x4821 At NETFLIX On 18-12-2026. Not you?Block&Reissue:Call 18002586161",
            "AX-HDFCBK-S" to "Txn Rs.320.00 On HDFC Bank Card 4821 At paytmqr12@ptys by UPI 635212345678 On 18-12 Not You? Call 18002586161/SMS BLOCK CC 4821 to 7308080808",
            "JD-SBICRD-S" to "Rs.899.00 spent on your SBI Credit Card ending 5544 at AMAZON on 18/12/26. Trxn. not done by you? Report at https://sbicard.com/Dispute",
            "JD-SBICRD-S" to "Rs.300.00 spent on your SBI Credit Card ending with 5544 at SWIGGY on 18-12-26 via UPI (Ref No. 635212345678). Trxn. Not done by you? Report at https://sbicards.com/Dispute",
            "JD-SBICRD-S" to "E-statement of SBI Credit Card ending XX5544 dated 16/12/2026 has been mailed. If not received, SMS ENRS to 5676791. Total Amt Due Rs 7419; Min Amt Due Rs 371; Payable by 05/01/2027. Click https://sbicard.com/quickpaynet to pay your bill",
            "JD-SBICRD-S" to "We have received payment of Rs.7,419.00 via UPI & the same has been credited to your SBI Credit Card. Your available limit is Rs.93,000.00.",
            "AD-ICICIT-S" to "INR 640.00 spent using ICICI Bank Card XX7003 on 18-Dec-26 on ZOMATO. Avl Limit: INR 1,23,456.00. If not you, call 1800 2662/SMS BLOCK 7003 to 9215676766.",
            "AD-ICICIT-S" to "ICICI Bank Credit Card XX7003 Statement is sent to me@x.com. Total of Rs 12,240.50 or minimum of Rs 620.00 is due by 05-JAN-27.",
            "AD-ICICIT-S" to "Rs 640.00 debited from ICICI Bank Credit Card XX7003 on 18-Dec-26 for UPI to Zomato. UPI Ref 635212345678.",
            "VK-AXISBK-S" to "Spent INR 780 Axis Bank Card no. XX4455 18-12-26 18:30:11 IST UBER India Avl Limit: INR 119220 Not you? SMS BLOCK 4455 to 919951860002",
            "VK-AXISBK-S" to "Payment due for Axis Bank Credit Card no. XX4455. Total amt due: INR 9,870.00, Min amt due: INR 494.00, due date: 04-01-27.",
            "BZ-KOTAKB-S" to "INR 1,500.00 spent on Kotak Credit Card x3311 on 18-DEC-26 at MYNTRA. Avl limit INR 48,500. Not you? Tap kotak.com/fraud",
            "JM-ONECRD-S" to "You've spent Rs. 420.00 at Swiggy on your One Credit Card ending 8899. Not you? Call",
            "JM-ONECRD-S" to "Hi, your OneCard bill of Rs. 5,120 is due on 05 Jan 2027. Minimum due Rs 256.",
            "VM-IDFCFB-S" to "Transaction Successful! INR 999.00 spent on your IDFC FIRST Bank Credit Card ending XX6677 at DECATHLON on 18 DEC 2026 at 07:10 PM. Avbl Limit: INR 70000.00",
            "VM-RBLCRD-S" to "Your RBL Bank Credit Card (8877) payment of Rs 4,000 is due on 06-01-2027. Min due Rs 200. Total due Rs 4000",
            "JK-AUBANK-S" to "INR 610.00 spent on AU Bank Credit Card x2211 at DMART on 18-Dec-26. Avl Lmt INR 61,000",
            "AX-AMEXIN-S" to "Alert: You've spent INR 2,300.00 on your AMEX card ** 41005 at TITAN on 18 December 2026 at 05:10 PM IST. Call 18004190691 if this was not made by you.",
            "AX-INDUSB-S" to "INR 560.00 spent on IndusInd Card XX7766 on 18-12-2026 at ZOMATO. Avl Lmt: INR 74,440.00",
            "VM-YESBNK-S" to "INR 1,200.00 spent on YES BANK Card X9911 @UPI_RAMESH 18-12-2026 07:10:11 pm. Avl Lmt INR 38,800.00. SMS BLKCC 9911 to 9840909000 if not you",
            "BP-HSBCIN-S" to "Your Credit Card no ending with 0110, has been used for INR 700.00 for payment to DOMINOS on 18 Dec 2026 at 19:20.",
            "AX-HDFCBK-S" to "HDFC Bank Credit Card XX4821 Statement: Total due: Rs.18,240.00 Min.due: Rs.910.00 Due date: 05-01-2027 Pay: hdfcbk.io/x",
            "AX-HDFCBK-S" to "DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 18240.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 4821 ON 16-12-2026.YOUR AVAILABLE LIMIT IS RS. 181760.00",
        )) {
            fun <T> q(f: () -> T): Any? = try { f() } catch (e: Throwable) { e.toString().take(80) }
            val p = q { Parser.parseSms(m, t, from)?.let { "TXN ${it.direction} ${it.amount} [${it.account}] ${it.counterparty} ${Classifier.classify(it, emptyList())}" } }
            val r = q { Parser.parseReminder(m, t, from)?.let { "BILL ${it.dueDate} ${it.amount} min ${it.minAmount} [${it.account}] ${it.counterparty} ${dueType(it)}" } }
            out.append("PROBE ").append(from).append(' ').append(m.take(46)).append(" => fin=").append(Parser.isFinancialSender(from)).append(" susp=").append(Parser.hasSuspiciousLink(m, from)).append(" | ").append(p).append(" | ").append(if (p == null) r else "-").append(" | LIM ").append(q { Parser.cardLimit(m, from) }).append('\n')
        }
        throw AssertionError(out.toString())
    }
}
