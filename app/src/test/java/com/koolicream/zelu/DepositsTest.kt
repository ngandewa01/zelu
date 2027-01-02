package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Fixed and recurring deposits from the bank's messages: what each is, what it is worth today and when it matures.
// Made-up messages; every account and deposit number is zeros.
class DepositsTest {
    private val today = "2026-07-12"
    private var n = 0
    private fun row(raw: String, amount: Double, date: String, kind: Kind = Kind.INVEST, dir: Dir = Dir.DEBIT, account: String = "HDFC 0000", source: String = "AD-HDFCBK") =
        Row("d" + n++, date, paiseOf(amount), dir, null, null, raw, source, account, kind, if (kind == Kind.INVEST) "Investment" else "Transfer", 0)
    private fun ms(date: String) = Dates.parse(date).timeInMillis

    @Test fun aFixedDepositFromItsPaymentWithRateAndMaturity() {
        val r = row("Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-01-2026. ROI 7.20% p.a. Maturity Date 12-01-2027, Maturity Amount Rs.1,07,400.00", 100000.0, "2026-01-12")
        val d = Deposits.all(listOf(r), emptyList(), emptyMap(), today).single()
        assertEquals("fd", d.kind); assertEquals("0000", d.digits); assertEquals("HDFC", d.bank)
        assertEquals("2027-01-12", d.maturesOn); assertEquals(10740000L, d.atMaturity); assertEquals(7.2, d.rate!!, 0.001)
        assertEquals(10000000L, d.putIn); assertTrue(d.estimated)
        // 181 days: one quarter added, then simple interest for the rest.
        val want = Math.round(10000000 * (1 + 7.2 / 400) * (1 + 7.2 / 100 * 90 / 365.0))
        assertEquals(want, d.worth)
        assertEquals("HDFC fixed deposit", d.name); assertEquals(184, d.daysLeft(today))
    }

    @Test fun aRecurringDepositIsTheSameSumEveryMonth() {
        val rows = listOf("2026-04-05", "2026-05-05", "2026-06-05").map { row("Rs.5,000.00 debited from A/c XX0000 for RD instalment. RD A/c XX0000.", 5000.0, it) }
        val d = Deposits.all(rows, emptyList(), emptyMap(), today).single()
        assertEquals("rd", d.kind); assertEquals(3, d.paid); assertEquals(500000L, d.instalment); assertEquals(1500000L, d.putIn)
        assertFalse("no rate, no maturity amount", d.estimated); assertEquals(d.putIn, d.worth); assertNull(d.maturesOn)
        assertEquals("2026-04-05", d.since); assertTrue(d.recurring)
    }

    @Test fun withoutANumberEachFixedDepositIsItsOwn() {
        val rows = listOf(row("Rs.20,000 transferred to Fixed Deposit from A/c XX0000", 20000.0, "2026-02-01"), row("Rs.30,000 transferred to Fixed Deposit from A/c XX0000", 30000.0, "2026-03-01"))
        assertEquals(2, Deposits.all(rows, emptyList(), emptyMap(), today).size)
    }

    @Test fun anAccountYouSaidIsADepositCountsToo() {
        val r = row("Rs.10,000.00 credited to A/c XX0000 on 01-03-26", 10000.0, "2026-03-01", Kind.TRANSFER, Dir.CREDIT, account = "SBI 0000")
        val d = Deposits.all(listOf(r), emptyList(), mapOf("SBI 0000" to "rd"), today).single()
        assertEquals("rd", d.kind); assertEquals("SBI", d.bank); assertEquals(1000000L, d.putIn)
    }

    @Test fun aBankNoteAloneMakesADeposit() {
        val note = DepositNote("Dear Customer, your Fixed Deposit A/c XXXX0000 for Rs 50,000.00 has been booked. Maturity amount Rs 52,000.00 on 05-Mar-2027.", ms("2026-03-05"), "AX-SBIINB")
        val d = Deposits.all(emptyList(), listOf(note), emptyMap(), today).single()
        assertEquals("SBI", d.bank); assertEquals(5000000L, d.putIn); assertEquals("2027-03-05", d.maturesOn); assertEquals(5200000L, d.atMaturity)
        assertEquals("2026-03-05", d.since)
        // No rate: the interest is spread evenly over its year.
        val gone = Dates.daysBetween("2026-03-05", today).toDouble() / Dates.daysBetween("2026-03-05", "2027-03-05")
        assertEquals(5000000L + Math.round(200000 * gone), d.worth)
    }

    @Test fun aNoteTellsTheMaturityOfThePaymentWithTheSameNumber() {
        val r = row("Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-01-2026", 100000.0, "2026-01-12")
        val note = DepositNote("Your FD XXXX0000 will mature on 12/01/2027. Maturity value Rs.1,07,000.00", ms("2026-06-30"), "AD-HDFCBK")
        val d = Deposits.all(listOf(r), listOf(note), emptyMap(), today).single()
        assertEquals("2027-01-12", d.maturesOn); assertEquals(10700000L, d.atMaturity)
    }

    @Test fun aClosedOrLongMaturedDepositIsGone() {
        val r = row("Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-01-2026", 100000.0, "2026-01-12")
        val closed = DepositNote("Your FD XXXX0000 has been closed and proceeds credited to A/c XX0000.", ms("2026-07-01"), "AD-HDFCBK")
        assertTrue(Deposits.all(listOf(r), listOf(closed), emptyMap(), today).isEmpty())
        val old = row("Rs.50,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 10-01-2025. Maturity Date 10-04-2026", 50000.0, "2025-01-10")
        assertTrue("matured three months ago", Deposits.all(listOf(old), emptyList(), emptyMap(), today).isEmpty())
        val renewed = DepositNote("Your FD XXXX0000 has been renewed. New maturity date 10-04-2027.", ms("2026-04-10"), "AD-HDFCBK")
        assertEquals("2027-04-10", Deposits.all(listOf(old), listOf(renewed), emptyMap(), today).single().maturesOn)
    }

    @Test fun aBookedNoteIsNoPaymentAndNoBill() {
        val t = "Dear Customer, your Fixed Deposit A/c XXXX0000 for Rs 50,000.00 has been booked. ROI 6.80% p.a. Maturity amount Rs 53,400.00 on 14-Feb-2027."
        assertNull(Parser.parseSms(t, ms("2026-02-14"), "AX-SBIINB-S")); assertNull(Parser.parseReminder(t, ms("2026-02-14"), "AX-SBIINB-S"))
        assertTrue(Deposits.isNote(t)); assertTrue(Parser.isFinancialSender("AX-SBIINB-S"))
    }

    @Test fun aFooterAboutDepositRatesIsNoDeposit() {
        val r = row("Rs.2,000 sent to Ravi from A/c XX0000. Book an FD at 7.5% today!", 2000.0, "2026-07-01", Kind.TRANSFER)
        assertTrue(Deposits.all(listOf(r), emptyList(), emptyMap(), today).isEmpty())
        assertFalse(Deposits.isNote("Rs.500 spent on card XX0000 at Swiggy"))
        assertTrue(Deposits.isNote("Your RD XX0000 matures on 05-03-2027"))
    }

    @Test fun datesAreReadTheWaysBanksWriteThem() {
        assertEquals("2027-02-12", Deposits.dateAt("on 12-Feb-27"))
        assertEquals("2027-03-05", Deposits.dateAt("on 05/03/2027"))
        assertEquals("2027-03-05", Deposits.dateAt("on 2027-03-05"))
        assertEquals("2027-03-05", Deposits.dateAt("on 5th March 2027"))
        assertNull(Deposits.dateAt("Rs 1,00,000.00 only"))
        assertEquals("2027-03-05", Deposits.maturityIn("booked on 05-03-2026, maturity date 05-03-2027"))
    }

    @Test fun theBankIsTakenFromTheSender() {
        assertEquals("HDFC", Deposits.bankOfSender("AD-HDFCBK")); assertEquals("SBI", Deposits.bankOfSender("JM-SBIINB")); assertEquals("ICICI", Deposits.bankOfSender("VM-ICICIB"))
        assertEquals("HDFC", Deposits.bankOfSender("AX-HDFCBK-S")); assertEquals("ICICI", Deposits.bankOfSender("JD-ICICIT-S"))
    }

    @Test fun worthIsNeverMoreThanItPaysAtMaturity() {
        val (w, est) = Deposits.worthOf(listOf("2025-01-01" to 10000000L), 9.0, 10500000L, "2026-01-01", "2026-06-01")
        assertEquals(10500000L, w); assertTrue(est)
        assertEquals(10000000L to false, Deposits.worthOf(listOf("2026-01-01" to 10000000L), null, null, null, today))
    }

    @Test fun theCardSaysTheNextMaturity() {
        val r = row("Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-01-2026. Maturity Date 20-07-2026, Maturity Amount Rs.1,03,000.00", 100000.0, "2026-01-12")
        val v = DepositsView(Deposits.all(listOf(r), emptyList(), emptyMap(), today), today)
        assertEquals("Next matures in 8 days, ₹1,03,000", depositsFoot(v, today) { money(it / 100.0) })
        assertEquals("1 fixed", v.kinds)
        assertEquals("12 Feb 2027", Deposits.longDay("2027-02-12")); assertEquals("today", Deposits.whenWords(today, today))
    }

    @Test fun twoBanksEndingInTheSameDigitsAreTwoDeposits() {
        val hdfc = row("Rs.1,00,000.00 debited from A/c XX0000 towards FD No. XXXX0000 on 12-01-2026. ROI 7.10% p.a. Maturity Date 12-01-2027", 100000.0, "2026-01-12")
        val sbi = DepositNote("Dear Customer, your Fixed Deposit A/c XXXX0000 for Rs 50,000.00 has been booked. ROI 6.80% p.a. Maturity amount Rs 53,400.00 on 14-Feb-2027.", ms("2026-02-14"), "AX-SBIINB-S")
        val all = Deposits.all(listOf(hdfc), listOf(sbi), emptyMap(), today)
        assertEquals(2, all.size)
        assertEquals("2027-01-12", all.first { it.bank == "HDFC" }.maturesOn)
        assertEquals(5340000L, all.first { it.bank != "HDFC" }.atMaturity)
    }
}
