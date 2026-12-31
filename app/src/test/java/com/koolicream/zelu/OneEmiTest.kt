package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Test

/** One loan has one EMI of an amount within a few days, however many messages tell of it and whatever label an older version gave them. */
class OneEmiTest {
    private var n = 0
    private fun r(date: String, who: String?, acc: String, raw: String, from: String = "AX-HDFCBK-S", hour: Int = 10, amount: Long = 3120000L) =
        Row("e" + n++, date, amount, Dir.DEBIT, who, null, raw, from, acc, Kind.EXPENSE, "EMI", Dates.parse(date).timeInMillis + hour * 3_600_000L)
    private val loan = "UNION Loan 0455"
    private val ach = "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 02-DEC-26. Info: ACH D- UNION BANK OF INDIA-UBIN0000455112277. Avl bal:INR 84,120.00"
    private val umrn = "PAYMENT ALERT! INR 31200.00 deducted from HDFC Bank A/C No 0001 towards UNION BANK OF INDIA UMRN: HDFC7021408260011223"
    private val credited = "Your Loan A/c *0455 Credited for Rs:31200.00 on 02-12-2026 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India"
    private val saving = "Your SB A/c *7711 Debited for Rs:31200.00 on 02-12-2026 16:09:30 by Transfer Avl Bal Rs:1655.00 -Union Bank of India"
    private fun counted(vararg l: Row) = listOf(l.toList(), l.reversed()).map { x -> LoanAccounts.joinHalves(x, x.map { it.id }.toSet()).filter { it.kind == Kind.EXPENSE && it.category == "EMI" } }

    @Test fun bothRowsAlreadyCarryTheLoansName() {
        // The accounts are those that versions from 1.5.75 to 1.6.03 saved, or that you joined or retyped.
        for (acc in listOf("UNION 0455", "UNION Loan 0455", "UNION", "", "UNION 7711", "HDFC 0001")) for ((pay, from) in listOf(ach to "HDFC 0001", umrn to "HDFC 0001", saving to "UNION 7711"))
            for (l in counted(r("2026-12-02", loan, acc, credited, "VA-UNIONB-S", 14), r("2026-12-02", loan, from, pay, if (from == "HDFC 0001") "AX-HDFCBK-S" else "VA-UNIONB-S", 16)))
                assertEquals("$acc / $from: $l", listOf(from), l.map { it.account })
    }

    @Test fun oneBankTellsItTwiceInOtherWords() {
        for (d in listOf("2026-12-02", "2026-12-03")) for (l in counted(r("2026-12-02", loan, "HDFC 0001", ach, hour = 14), r(d, loan, "HDFC 0001", umrn, hour = 16))) assertEquals(1, l.size)
        for (l in counted(r("2026-12-02", loan, "HDFC 0001", ach, hour = 14), r("2026-12-02", loan, "HDFC 0001", umrn, hour = 16), r("2026-12-02", loan, "UNION Loan 0455", credited, "VA-UNIONB-S", 15))) assertEquals(1, l.size)
    }

    @Test fun aLendersReceiptIsNoPayment() {
        val bank = "PAYMENT ALERT! INR 7450.00 deducted from HDFC Bank A/C No 0001 towards ASHA SAISON FINANCE INDIA P UMRN: HDFC7021408260099887"
        for (acc in listOf("", "ASHA", "SAISON 1234", "HDFC 0001", "Loan 1234")) for (name in listOf("Payment", null, "Loan 1234", "Asha Saison", "Credit Saison"))
            for (raw in listOf("Your Payment of Loan EMI for Rs. 7450 for Loan Account XXXXXX1234 has been received.", "Dear Customer, your EMI of Rs 7450 for loan A/c 12341234 is debited by Payment through NACH."))
                for (l in counted(r("2026-12-05", name, acc, raw, "VM-SAISON-S", 11, 745000L), r("2026-12-05", "Asha Saison Finance India P", "HDFC 0001", bank, hour = 14, amount = 745000L)))
                    assertEquals("$acc $name $l", listOf("Asha Saison Finance India P"), l.map { it.counterparty })
    }

    @Test fun theLendersNameIsKeptWhereTheBankGivesNone() {
        val l = counted(r("2026-12-05", "Asha Saison", "", "Thank you, your EMI of Rs.7450 has been received", "VM-SAISON-S", 11, 745000L), r("2026-12-05", null, "AXIS 7788", "INR 7,450.00 debited from A/c no. XX7788 on 05-12-26. EMI", "AX-AXISBK-S", 14, 745000L))
        for (x in l) assertEquals(listOf("Asha Saison" to "AXIS 7788"), x.map { it.counterparty to it.account })
    }

    @Test fun realSecondPaymentsStay() {
        fun upi(ref: String, hour: Int) = r("2026-12-05", "BAJAJ FINANCE LTD", "HDFC 0001", "Sent Rs.7,450.00 From HDFC Bank A/C *0001 To BAJAJ FINANCE LTD On 05/12/26 Ref $ref", hour = hour, amount = 745000L)
        for (l in counted(upi("636200012777", 10), upi("636200012888", 14))) assertEquals(2, l.size)
        val asha = ach.replace("UNION BANK OF INDIA", "ASHA FINANCE")
        // Two loans of one amount: two lenders, or one lender's two mandates.
        for (l in counted(r("2026-12-05", "Asha Finance", "HDFC 0001", asha), r("2026-12-05", "Kaveri Fincorp", "HDFC 0001", umrn.replace("UNION BANK OF INDIA", "KAVERI FINCORP")))) assertEquals(2, l.size)
        for (l in counted(r("2026-12-05", "Asha Finance", "HDFC 0001", asha), r("2026-12-05", "Asha Finance", "HDFC 0001", asha.replace("112277", "998877")))) assertEquals(2, l.size)
        // The same EMI of the next month, and a loan of another bank.
        for (l in counted(r("2026-11-02", loan, "HDFC 0001", ach), r("2026-12-02", loan, "HDFC 0001", ach))) assertEquals(2, l.size)
        for (l in counted(r("2026-12-02", "SBI Loan 4481", "SBI Loan 4481", credited.replace("Union", "SBI"), "VM-SBIINB-S"), r("2026-12-02", "Union Bank Of India", "HDFC 0001", ach))) assertEquals(2, l.size)
    }

    @Test fun twoLoansOfOneLenderAndAmountOnOneDayStayTwoHoweverOftenTheyAreTold() {
        fun one(no: String, acc: String, h: Int) = listOf(r("2026-12-02", loan, "HDFC 0001", ach.replace("112277", no), hour = h), r("2026-12-02", loan, "HDFC 0001", umrn.replace("011223", no), hour = h + 1),
            r("2026-12-02", loan, "UNION Loan 0455", credited.replace("0455", acc), "VA-UNIONB-S", h + 2))
        val all = one("112277", "0455", 9) + one("998877", "0456", 12)
        for (l in counted(*all.toTypedArray()) + counted(*all.sortedBy { it.ms % 7 }.toTypedArray())) assertEquals(l.toString(), 2, l.size)
        for (l in counted(all[0], all[3])) assertEquals(2, l.size)
    }

    @Test fun aPartPaymentAndTheEmiInOneWeekStayTwo() {
        val sent = "Sent Rs.31200.00 From HDFC Bank A/C *0001 To Union Bank of India On 04/12/26 Ref 636200000777 Not You? Call 18002586161"
        for (amount in listOf(3120000L, 10000000L)) for (l in counted(r("2026-12-02", loan, "HDFC 0001", ach), r("2026-12-04", loan, "HDFC 0001", sent, amount = amount),
            r("2026-12-02", loan, "UNION Loan 0455", credited, "VA-UNIONB-S", 15), r("2026-12-04", loan, "UNION Loan 0455", credited.replace("02-12", "04-12"), "VA-UNIONB-S", 15, amount))) assertEquals("$amount $l", listOf("2026-12-02", "2026-12-04"), l.map { it.date }.sorted())
    }

    @Test fun anEmiThatCameBackWasNeverPaid() {
        val back = r("2026-12-03", "Union Bank Of India", "HDFC 0001", "INR 31,200.00 credited to HDFC Bank XX0001 on 03-DEC-26. Info: ACH D- UNION BANK OF INDIA-RETURN").copy(direction = Dir.CREDIT, kind = Kind.INCOME, category = "Income")
        val all = LoanAccounts.joinHalves(listOf(r("2026-12-02", loan, "HDFC 0001", ach), back, r("2026-12-05", loan, "HDFC 0001", ach.replace("112277", "998877"))), emptySet())
        assertEquals(listOf("2026-12-05"), all.filter { it.kind == Kind.EXPENSE }.map { it.date }); assertEquals(0, all.count { it.kind == Kind.INCOME })
    }

    @Test fun theLoanTellsItTwiceInItsNewAndOldWords() {
        val new = "Dear Customer, Your Loan A/c *0455 credited for Rs.31200.00 on 02-12-2026 17:13:13. Outstanding Balance is Rs. -4113273.00. -Union Bank of India."
        for (acc in listOf("UNION Loan 0455", "UNION 0455")) for (l in counted(r("2026-12-02", loan, "HDFC 0001", ach, hour = 14), r("2026-12-02", loan, acc, credited, "VA-UNIONB-S", 16), r("2026-12-02", loan, acc, new, "VA-UNIONB-S", 17)))
            assertEquals(l.toString(), listOf("HDFC 0001"), l.map { it.account })
    }

    @Test fun theBankTellsItWithoutTheLenderAndHoursLaterWithIt() {
        // The first alert has only a code where the lender's name stands; this is what doubled on a real phone.
        val code = "UPDATE: INR 7,450.00 debited from HDFC Bank XX0001 on 05-DEC-26. Info: ACH D- ABC1234567-1234XY5Z67890. Avl bal:INR 45,678.90"
        val named = "PAYMENT ALERT! INR 7450.00 deducted from HDFC Bank A/C No 0001 towards Example Learn Finance India Pvt UMRN: HDFC7000000000000000"
        fun read(raw: String, h: Int): Row { val ms = Dates.parse("2026-12-05").timeInMillis + h * 3_600_000L; val t = Parser.parseSms(raw, ms, "AX-HDFCBK-S")!!; val c = Classifier.classify(t, emptyList())
            return Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms) }
        val a = read(code, 11); val b = read(named, 15); assertEquals("EMI", b.category)
        for (first in listOf(a, a.copy(category = "EMI"), a.copy(counterparty = "Payment", category = "EMI"))) for (l in counted(first, b))
            assertEquals(l.toString(), listOf("Example Learn Finance India Pvt"), l.map { it.counterparty })
    }
}
