package com.koolicream.zelu

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Made-up bank messages for the screen checks. Every name, number and reference here is invented.
internal object QaData {
    private fun f(p: String, t: Long) = SimpleDateFormat(p, Locale.US).apply { timeZone = Dates.IST }.format(t)
    fun at(back: Int, h: Int, m: Int, now: Long = System.currentTimeMillis()): Long = Calendar.getInstance(Dates.IST).apply {
        timeInMillis = now; add(Calendar.DAY_OF_MONTH, -back); set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private fun a(v: Double) = String.format(Locale.US, "%,.2f", v)
    private var ref = 700000000000L
    private fun r() = (ref++).toString()

    fun upi(to: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Sent Rs.${a(v)}\nFrom HDFC Bank A/C *5997\nTo $to\nOn ${f("dd/MM/yy", t)}\nRef ${r()}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", t)
    fun card(at: String, v: Double, t: Long, lim: Double = 137600.0) = RawSms("JD-ICICIT-S", "INR ${a(v)} spent using ICICI Bank Card XX0937 on ${f("dd-MMM-yy", t)} on $at. Avl Limit: INR ${a(lim)}. If not you, call 1800 0000/SMS BLOCK 0937 to 9200000000.", t)
    fun hdfcCard(at: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Rs.${a(v)} spent on HDFC Bank Card x4821 at $at on ${f("yyyy-MM-dd:HH:mm:ss", t)}.Not U? To Block & Reissue Call 18000000000", t)
    fun inFrom(who: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Credit Alert!\nRs.${a(v)} credited to HDFC Bank A/c XX5997 on ${f("dd-MM-yy", t)} from VPA ${who.lowercase().replace(" ", "")}@okaxis (UPI ${r()})", t)
    fun salary(v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Update! INR ${a(v)} deposited in HDFC Bank A/c XX5997 on ${f("dd-MMM-yy", t).uppercase()} for NEFT Cr-CITI0000002-ACME TECHNOLOGIES PVT LTD-SALARY-CITIN26000000000.Avl bal INR 1,48,210.40", t)
    fun statement(bank: String, sender: String, last: String, total: Double, due: Long, t: Long) = RawSms(sender, "Dear Customer, your $bank Bank Credit Card XX$last statement is generated. Total Amt Due Rs ${a(total)}, Min Amt Due Rs ${a(total / 20)}. Due Date ${f("dd-MMM-yy", due)}.", t)
    fun emi(v: Double, t: Long) = RawSms("VM-SBIINB-S", "Your A/C XXXXX981190 has been debited by Rs ${a(v)} on ${f("dd/MM/yy", t)} towards NACH EMI of LOAN A/c XX7781 BAJAJ FINANCE LTD. Avl Bal Rs 32,110.20 -SBI", t)

    /** 14 months of an ordinary life, newest first. */
    fun rich(now: Long = System.currentTimeMillis()): List<RawSms> {
        ref = 700000000000L
        val rnd = java.util.Random(7); val out = ArrayList<RawSms>()
        val shops = listOf("SWIGGY" to 180..640, "ZOMATO" to 220..780, "UBER INDIA" to 120..420, "BLINKIT" to 150..690, "BIGBASKET" to 600..2400, "APOLLO PHARMACY" to 180..950, "PVR CINEMAS" to 300..900, "RK TRADERS" to 200..1900)
        val cards = listOf("AMAZON PAY IN" to 400..2900, "MYNTRA" to 700..2600, "DMART" to 900..3100, "STARBUCKS" to 260..640, "INDIGO" to 3200..8200)
        fun add(m: RawSms) { if (m.date <= now) out.add(m) }
        for (back in 0 until 430) {
            val c = Calendar.getInstance(Dates.IST).apply { timeInMillis = now; add(Calendar.DAY_OF_MONTH, -back) }
            repeat(1 + rnd.nextInt(3)) { val (n, g) = shops[rnd.nextInt(shops.size)]; add(upi(n, (g.first + rnd.nextInt(g.last - g.first)).toDouble(), at(back, 8 + rnd.nextInt(14), rnd.nextInt(60), now))) }
            if (rnd.nextInt(3) == 0) { val (n, g) = cards[rnd.nextInt(cards.size)]; add(card(n, (g.first + rnd.nextInt(g.last - g.first)).toDouble(), at(back, 12 + rnd.nextInt(9), rnd.nextInt(60), now))) }
            if (rnd.nextInt(5) == 0) add(hdfcCard("DECATHLON", (300 + rnd.nextInt(2500)).toDouble(), at(back, 17, rnd.nextInt(60), now)))
            when (c.get(Calendar.DAY_OF_MONTH)) {
                1 -> add(salary(125000.0, at(back, 10, 5, now)))
                2 -> add(upi("RAMESH KULKARNI RENT", 18000.0, at(back, 9, 30, now)))
                5 -> { add(upi("MSEDCL", 1440.0 + rnd.nextInt(700), at(back, 11, 12, now))); add(emi(8450.0, at(back, 6, 10, now))) }
                7 -> add(upi("AIRTEL POSTPAID", 649.0, at(back, 19, 2, now)))
                10 -> add(card("NETFLIX", 649.0, at(back, 23, 1, now)))
                12 -> add(inFrom("Meera Rao", 1200.0, at(back, 18, 40, now)))
                16 -> add(RawSms("JD-ICICIT-S", "INR 799.00 refund credited to your ICICI Bank Credit Card XX0937 on ${f("dd-MM-yy", at(back, 20, 0, now))} from MYNTRA.", at(back, 20, 30, now)))
            }
        }
        // Bills: one overdue, one tomorrow, one in ten days on a card with no spending yet, one old one never marked paid.
        add(RawSms("VM-MAHAVT-S", "Dear Consumer, your MSEDCL electricity bill for consumer no 170000000001 is Rs 2,140.00. Due date ${f("dd-MMM-yyyy", at(11, 9, 0, now))}. Please pay on time.", at(20, 9, 0, now)))
        add(statement("ICICI", "JD-ICICIT-S", "0937", 14200.0, at(-1, 9, 0, now), at(17, 10, 0, now)))
        add(statement("Axis", "BP-AXISBK-S", "5512", 38900.0, at(-10, 9, 0, now), at(5, 10, 0, now)))
        add(RawSms("VM-LICIND-S", "Dear Policyholder, premium of Rs 3,200.00 under policy XX4410 is due on ${f("dd/MM/yyyy", at(-6, 9, 0, now))}. Pay to keep the policy in force. LIC", at(3, 9, 0, now)))
        add(RawSms("AX-JIOPAY-S", "Your JioFiber bill of Rs 399.00 is due on ${f("dd-MMM-yyyy", at(-4, 9, 0, now))}. Bill no 5550001.", at(2, 9, 0, now)))
        add(RawSms("VM-MAHGAS-S", "Your gas bill of Rs 910.00 is due on ${f("dd-MMM-yyyy", at(52, 9, 0, now))}. Consumer no 2100001.", at(60, 9, 0, now)))
        return out.sortedByDescending { it.date }
    }

    /** Long names and very large amounts, on top of a few normal ones. */
    fun hard(now: Long = System.currentTimeMillis()): List<RawSms> {
        ref = 800000000000L
        val o = ArrayList<RawSms>()
        o += upi("SHREE SIDDHIVINAYAK ENTERPRISES AND GENERAL MERCHANTS PRIVATE LIMITED", 12345678.0, at(0, 0, 1, now))
        o += upi("RAJESHWARI CHANDRASHEKHARAN VENKATARAMANIYER", 98765432.10, at(1, 13, 5, now))
        o += card("THE ORIENTAL INTERNATIONAL FURNITURE AND HOME DECOR EMPORIUM", 4567890.0, at(1, 12, 1, now), 12.0)
        o += salary(98765432.0, at(2, 10, 5, now)); o += upi("X", 1.0, at(2, 9, 0, now)); o += upi("AB", 0.5, at(3, 9, 0, now))
        o += upi("CHAI", 10.0, at(3, 9, 1, now)); o += upi("SWIGGY", 161.0, at(1, 13, 20, now)); o += upi("BLINKIT", 1000.0, at(33, 12, 0, now))
        o += statement("ICICI", "JD-ICICIT-S", "0937", 9876543.0, at(-1, 9, 0, now), at(9, 10, 0, now))
        o += RawSms("VM-MAHAVT-S", "Dear Consumer, your MAHARASHTRA STATE ELECTRICITY DISTRIBUTION COMPANY LIMITED bill is Rs 12,34,567.00. Due date ${f("dd-MMM-yyyy", at(-2, 9, 0, now))}.", at(4, 9, 0, now))
        return o.sortedByDescending { it.date }
    }
}
