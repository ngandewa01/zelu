package com.koolicream.zelu

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Made-up messages that copy the sample data of the design page (29 Dec 2026), so app and design can sit side by side.
internal object QaDesign {
    private fun f(p: String, t: Long) = SimpleDateFormat(p, Locale.US).apply { timeZone = Dates.IST }.format(t)
    fun on(y: Int, m: Int, d: Int, h: Int = 12, mi: Int = 0): Long = Calendar.getInstance(Dates.IST).apply { clear(); set(y, m - 1, d, h, mi, 0) }.timeInMillis
    private fun a(v: Double) = String.format(Locale.US, "%,.2f", v)
    private var ref = 710000000000L
    private fun r() = (ref++).toString()
    fun upi(to: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Sent Rs.${a(v)}\nFrom HDFC Bank A/C *5512\nTo $to\nOn ${f("dd/MM/yy", t)}\nRef ${r()}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", t)
    fun hcard(at: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Rs.${a(v)} spent on HDFC Bank Card x4821 at $at on ${f("yyyy-MM-dd:HH:mm:ss", t)}.Avl Lmt: 137600.00. Not U? To Block & Reissue Call 18000000000", t)
    fun icard(at: String, v: Double, t: Long) = RawSms("JD-ICICIT-S", "INR ${a(v)} spent using ICICI Bank Card XX0937 on ${f("dd-MMM-yy", t)} on $at. Avl Limit: INR 179,000.00. If not you, call 1800 0000/SMS BLOCK 0937 to 9200000000.", t)
    fun inn(who: String, v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Credit Alert!\nRs.${a(v)} credited to HDFC Bank A/c XX5512 on ${f("dd-MM-yy", t)} from VPA ${who.lowercase().replace(" ", "")}@okaxis (UPI ${r()})", t)
    fun sal(v: Double, t: Long) = RawSms("AX-HDFCBK-S", "Update! INR ${a(v)} deposited in HDFC Bank A/c XX5512 on ${f("dd-MMM-yy", t).uppercase()} for NEFT Cr-CITI0000002-ACME TECHNOLOGIES PVT LTD-SALARY-CITIN26000000000.Avl bal INR 1,42,310.55. Cheque deposits in A/C are subject to clearing", t)
    fun bill(from: String, what: String, v: Double, due: Long, t: Long) = RawSms(from, "Your $what bill of Rs ${a(v)} is due on ${f("dd-MMM-yyyy", due)}. Consumer no 170000000001.", t)

    private val totals = mapOf(1 to 47300, 2 to 43800, 3 to 51900, 4 to 49200, 5 to 55400, 6 to 50100, 7 to 48200, 8 to 52600, 9 to 44900, 10 to 61300, 11 to 46100, 12 to 42680)
    private val shops = listOf("SWIGGY" to 180..420, "ZOMATO" to 220..520, "BIGBASKET" to 500..1400, "BLINKIT" to 150..600, "UBER INDIA" to 120..450, "HP PETROL PUMP" to 500..1200,
        "APOLLO PHARMACY" to 150..700, "PVR CINEMAS" to 300..800, "MYNTRA" to 700..2200, "AMAZON" to 400..2400, "CULT FIT" to 500..900, "STARBUCKS" to 250..500)

    fun main(now: Long): List<RawSms> {
        ref = 710000000000L
        val rnd = java.util.Random(11); val o = ArrayList<RawSms>()
        for (m in 1..12) {
            var left = totals.getValue(m).toDouble()
            fun pay(x: RawSms, v: Double) { o.add(x); left -= v }
            o.add(sal(125000.0, on(2026, m, 1, 10, 5)))
            pay(upi("SOCIETY MAINTENANCE", 1500.0, on(2026, m, 2, 9, 30)), 1500.0)
            pay(upi("AIRTEL POSTPAID", 649.0, on(2026, m, 5, 9, 12)), 649.0); pay(icard("NETFLIX", 199.0, on(2026, m, 5, 9, 40)), 199.0)
            if (m >= 10) pay(RawSms("AX-HDFCBK-S", "EMI of Rs.14,849.00 for HDFC Bank Loan A/c XX5448 has been debited from A/c XX5512 on ${f("dd-MM-yy", on(2026, m, 5))} through autopay.", on(2026, m, 5, 6, 0)), 14849.0)
            if (m >= 9) pay(RawSms("AX-HDFCBK-S", "Rs.7,250.00 debited from HDFC Bank A/c XX5512 on ${f("dd-MM-yy", on(2026, m, 10))} towards BAJAJ FINANCE LTD UMRN HDFC0000000000 EMI.", on(2026, m, 10, 6, 0)), 7250.0)
            if (m == 12) {
                pay(upi("SWIGGY", 161.0, on(2026, 12, 29, 13, 20)), 161.0); pay(hcard("BIGBASKET", 375.0, on(2026, 12, 29, 11, 42)), 375.0); pay(upi("R K TRADERS", 1850.0, on(2026, 12, 29, 10, 5)), 1850.0)
                o.add(inn("Meera Rao", 2000.0, on(2026, 12, 28, 19, 30))); pay(upi("UBER INDIA", 650.0, on(2026, 12, 28, 18, 10)), 650.0); pay(hcard("PVR CINEMAS", 720.0, on(2026, 12, 28, 9, 0)), 720.0)
                pay(hcard("AMAZON", 2499.0, on(2026, 12, 27, 20, 15)), 2499.0); pay(upi("STARBUCKS", 410.0, on(2026, 12, 27, 16, 40)), 410.0); pay(upi("BLINKIT", 281.0, on(2026, 12, 27, 11, 0)), 281.0)
                pay(upi("9876500210", 500.0, on(2026, 12, 27, 10, 0)), 500.0); pay(icard("CROMA", 4999.0, on(2026, 12, 13, 17, 0)), 4999.0)
                pay(upi("RAMOJI FILM CITY HYDERABAD", 900.0, on(2026, 12, 19, 11, 0)), 900.0); pay(upi("PARADISE BIRYANI HYDERABAD", 640.0, on(2026, 12, 19, 20, 0)), 640.0); pay(upi("ASIAN PAINTS STORE", 1240.0, on(2026, 12, 15, 11, 0)), 1240.0)
            }
            val last = if (m == 12) 26 else Dates.daysInMonth("2026-%02d".format(m))
            var guard = 0
            while (left > 1300 && guard++ < 120) { val (n, g) = shops[rnd.nextInt(shops.size)]; val v = (g.first + rnd.nextInt(g.last - g.first)).toDouble(); if (v > left) continue
                val t = on(2026, m, 1 + rnd.nextInt(last), 8 + rnd.nextInt(14), rnd.nextInt(60)); pay(if (rnd.nextInt(4) == 0) hcard(n, v, t) else upi(n, v, t), v) }
            if (left > 0) pay(upi("DMART", left, on(2026, m, minOf(20, last), 18, 30)), left)
        }
        o += bill("VM-MSEDCL-S", "MSEDCL electricity", 1640.0, on(2026, 12, 18), on(2026, 12, 5))
        o += bill("AX-AIRTEL-S", "Airtel", 649.0, on(2026, 12, 5), on(2026, 11, 28)); o += bill("AX-AIRTEL-S", "Airtel", 649.0, on(2027, 1, 5), on(2026, 12, 27))
        o += bill("AX-JIOPAY-S", "Jio", 399.0, on(2026, 12, 31), on(2026, 12, 25))
        o += RawSms("VM-LICIND-S", "Dear Policyholder, premium of Rs 2,400.00 under policy XX4410 is due on 30/12/2026. Pay to keep the policy in force. LIC", on(2026, 12, 20))
        o += RawSms("AX-HDFCBK-S", "Dear Customer, your HDFC Bank Credit Card XX4821 statement is generated. Total Amt Due Rs 3,200.00, Min Amt Due Rs 160.00, payable by 30/12/2026.", on(2026, 12, 12))
        return o.filter { it.date <= now }.sortedByDescending { it.date }
    }

    fun extra(c: android.content.Context, electricity: Boolean = true) {
        for ((k, v) in mapOf("Shopping" to 25000.0, "Food" to 16000.0, "Groceries" to 18000.0, "Travel" to 12000.0, "Entertainment" to 500.0)) Storage.setBudget(c, k, v)
        Storage.saveMonthlyBudget(c, 55000.0)
        for ((n, v, d) in listOf(Triple("Gym", 1500.0, "2026-12-30"), Triple("Maintenance", 1500.0, "2027-01-02"), Triple("Netflix", 199.0, "2027-01-05"))) { Storage.addManualReminder(c, n, v, d, true); Thread.sleep(3) }
        val rows = Storage.loadRows(c)
        fun ev(name: String, f: (Row) -> Boolean) = rows.filter { it.kind == Kind.EXPENSE && f(it) }.forEach { Storage.setEvent(c, it.id, name) }
        ev("Travel – Hyderabad") { it.raw.contains("HYDERABAD") || it.date == "2026-12-19" }
        ev("Home – Balcony renovation") { it.raw.contains("ASIAN PAINTS") }
        ev("Travel – Shimla") { it.date in "2026-05-10".."2026-05-14" }; ev("Family wedding") { it.date in "2026-02-14".."2026-02-19" }; ev("Adhikmas") { it.date in "2026-06-01".."2026-06-04" }
        ev("Home – Interiors") { it.date in setOf("2026-02-05", "2026-04-08", "2026-07-11", "2026-10-15") || it.raw.contains("DMART") && it.date > "2026-08-01" }
    }

    fun stress(now: Long): List<RawSms> = main(now) + listOf(
        upi("SHREE VENKATESHWARA PROVISION STORES AND GENERAL MERCHANTS PVT LTD", 12345678.0, on(2026, 12, 12, 0, 5)), upi("RAJESHWARI CHANDRASHEKHARAN VENKATARAMANI", 60.5, on(2026, 12, 29, 0, 5)),
        inn("Meera Rao", 9876543.0, on(2026, 12, 28, 9, 5)), bill("VM-MSEDCL-S", "MSEDCL electricity", 1234567.0, on(2026, 12, 30), on(2026, 12, 20)), bill("AX-JIOPAY-S", "Jio", 10000000.0, on(2027, 1, 3), on(2026, 12, 26)),
        RawSms("BZ-MAHABK-S", "Dear Customer, your Bank of Maharashtra Credit Card XX1234 statement is generated. Total Amt Due Rs 12,34,567.00, Min Amt Due Rs 61,728.00, payable by 02/01/2027.", on(2026, 12, 20)),
        RawSms("BZ-MAHABK-S", "INR 45,000.00 spent using Bank of Maharashtra Credit Card XX1234 on 11-Dec-26 on CROMA ELECTRONICS. Avl Limit: INR 1,200.00.", on(2026, 12, 11, 15, 0))).sortedByDescending { it.date }

    fun cards5(now: Long): List<RawSms> = main(now) + listOf(
        RawSms("JM-SBICRD-S", "Rs.1,250.00 spent on your SBI Credit Card ending 4412 at BARISTA on 11/12/26. Trxn. not done by you? Report at 18600000000", on(2026, 12, 11, 15, 0)),
        RawSms("BP-AXISBK-S", "Spent INR 940.00 Axis Bank Card no. XX5566 14-12-26 12:10:10 IST SHOPPERS STOP Avl Limit: INR 88,000.00 Not you? SMS BLOCK 5566 to 910000000000", on(2026, 12, 14, 12, 10)),
        RawSms("AD-KOTAKB-S", "Rs.2,310.00 spent via Kotak Credit Card XX7788 at CROMA on 16/12/2026. Avl limit Rs.52,000.00. Not you? Tap kotak.com/fraud", on(2026, 12, 16, 15, 0))).sortedByDescending { it.date }
}
