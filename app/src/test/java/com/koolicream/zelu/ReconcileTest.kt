package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The steps between stored payments and what the screens count (see Reconcile).
class ReconcileTest {
    private fun row(id: String, date: String, amount: Double, dir: String, kind: String, cat: String, account: String = "HDFC 5997",
                    payee: String? = null, ref: String? = null, raw: String = "", source: String = "AX-HDFCBK-S") =
        Row(id, date, paiseOf(amount), Dir.of(dir), payee, ref, raw, source, account, Kind.of(kind), cat)

    @Test
    fun aReversalWithTheSameReferenceNetsAgainstItsSpend() {
        val spend = row("ref-1", "2026-10-12", 500.0, "debit", "expense", "Shopping", payee = "Amazon", ref = "628745678901")
        val back = row("ref-1-cr", "2026-10-12", 500.0, "credit", "refund", "Refund", ref = "628745678901")
        val p = Reconcile.pairRefunds(listOf(spend, back), emptyMap())
        assertEquals("Shopping", p.rows.first { it.id == "ref-1-cr" }.category)
        assertTrue("paired without asking", p.suggestions.isEmpty())
        // "No, not related" is respected even then.
        val no = Reconcile.pairRefunds(listOf(spend, back), mapOf("ref-1-cr" to false))
        assertEquals("Refund", no.rows.first { it.id == "ref-1-cr" }.category)
    }

    // One income tax refund, told by SBI (the refund banker) and by HDFC (where the money landed).
    @Test
    fun aCreditToldByTwoBanksCountsOnce() {
        val sbi = row("s", "2026-10-29", 20990.0, "credit", "income", "Tax refund", account = "SBI 5997", source = "JM-SBIBNK-S",
            raw = "Dear Customer, For PAN XXXXXX066M, An IT Refund amount of Rs 20990 for AY-2026-27 has been credited to your " +
                "account XXXXXXXXXX5997 on 2026-10-29. -SBI").copy(ms = 1792821540000L)
        val hdfc = row("h", "2026-10-29", 20990.0, "credit", "income", "Tax refund", account = "HDFC 5997", source = "BP-HDFCBK-S",
            raw = "Update! INR 20,990.00 deposited in HDFC Bank A/c XX5997 on 29-OCT-26 for NEFT Cr-SBIN0000TBU-ITDTAX REFUND " +
                "2026-27. Avl bal INR 44,050.68.").copy(ms = 1792822020000L)
        val other = row("o", "2026-10-20", 500.0, "debit", "expense", "Food", account = "HDFC 5997")
        // The account labels are joined first (HDFC 5997 is where 5997 mostly appears), then the SBI notice drops out.
        val out = Reconcile.dedupCrossBank(Reconcile.canonicalizeAccounts(listOf(sbi, hdfc, other)))
        assertEquals(listOf("h", "o"), out.map { it.id }.sorted())
        // Two equal credits from your own bank on one day are two payments.
        val twice = hdfc.copy(id = "h2", ms = hdfc.ms + 3600_000L)
        assertEquals(2, Reconcile.dedupCrossBank(listOf(hdfc, twice)).size)
        // Days apart, the other bank's message is not an echo.
        val late = sbi.copy(account = "HDFC 5997", date = "2026-10-25", ms = sbi.ms - 4 * 86_400_000L)
        assertEquals(2, Reconcile.dedupCrossBank(listOf(late, hdfc)).size)
    }

    @Test
    fun aTaxRefundIsIncome() {
        fun cls(raw: String) = Classifier.classify(Txn("t", "2026-10-29", 2_099_000, Dir.CREDIT, null, null, raw, "BP-HDFCBK-S", "HDFC 5997"), emptyList())
        val r = cls("Update! INR 20,990.00 deposited in HDFC Bank A/c XX5997 on 29-OCT-26 for NEFT Cr-SBIN0000TBU-ITDTAX REFUND 2026-27")
        assertEquals("income" to "Tax refund", r.kind.key to r.category)
        val s = cls("An IT Refund amount of Rs 20990 for AY-2026-27 has been credited to your account XXXXXXXXXX5997")
        assertEquals("income" to "Tax refund", s.kind.key to s.category)
    }

    // A failed ATM withdrawal: the reversal arrives seconds after the withdrawal, for the same amount on the same card.
    @Test
    fun aReversalWithinMinutesNetsWithoutAsking() {
        val spend = row("w", "2026-04-03", 10000.0, "debit", "expense", "ATM / Cash", account = "HDFC 5997",
            raw = "Withdrawn Rs.10000 From HDFC Bank Card x1208 At +HAFEEZPET On 2026-04-03:08:40:38 Bal Rs.747635 Not You?")
            .copy(ms = 1775185838000L)
        val back = row("r", "2026-04-03", 10000.0, "credit", "refund", "Refund", account = "HDFC 5997",
            raw = "ATM Txn Reversed:Rs.10000 reversed to your HDFC Bank Card 1208 At +HAFEEZPET On 2026-04-03:08:40:40.Inconvenience regretted")
            .copy(ms = 1775185840000L)
        val p = Reconcile.pairRefunds(listOf(spend, back), emptyMap())
        assertEquals("ATM / Cash", p.rows.first { it.id == "r" }.category)
        assertTrue("paired without asking", p.suggestions.isEmpty())
        // "Not related" still wins.
        assertEquals("Refund", Reconcile.pairRefunds(listOf(spend, back), mapOf("r" to false)).rows.first { it.id == "r" }.category)
        // Hours later, or on another account, it is a real refund to ask about (or leave alone).
        val later = back.copy(raw = "Rs.10000 refunded to your HDFC Bank Card 1208 at 14:05:10", ms = 1775185840000L + 5 * 3600_000L)
        assertEquals(1, Reconcile.pairRefunds(listOf(spend, later), emptyMap()).suggestions.size)
        val other = back.copy(account = "SBI 4821")
        assertEquals("Refund", Reconcile.pairRefunds(listOf(spend, other), emptyMap()).rows.first { it.id == "r" }.category)
    }

    @Test
    fun aRefundOfTheSameAmountIsAskedAboutFirst() {
        val spend = row("a", "2026-10-01", 1299.0, "debit", "expense", "Shopping", payee = "Myntra")
        val refund = row("b", "2026-10-09", 1299.0, "credit", "refund", "Refund", payee = "Myntra")
        val asked = Reconcile.pairRefunds(listOf(spend, refund), emptyMap())
        assertEquals(listOf("b" to "a"), asked.suggestions.map { it.first.id to it.second.id })
        assertEquals("Refund", asked.rows.first { it.id == "b" }.category)
        val yes = Reconcile.pairRefunds(listOf(spend, refund), mapOf("b" to true))
        assertEquals("Shopping", yes.rows.first { it.id == "b" }.category)
        assertTrue(yes.suggestions.isEmpty())
        // A refund older than the spend, or far bigger than what is left of it, is not suggested.
        val late = Reconcile.pairRefunds(listOf(spend.copy(date = "2026-10-10"), refund), emptyMap())
        assertTrue(late.suggestions.isEmpty())
    }

    @Test
    fun oneReferenceOnTwoOfYourAccountsIsATransfer() {
        val out = row("ref-9", "2026-10-12", 10000.0, "debit", "expense", "Unknown", payee = "RAHUL SHARMA", ref = "628745670000")
        val inn = row("ref-9-cr", "2026-10-12", 10000.0, "credit", "transfer", "Transfer", account = "SBI 1234", payee = "RAHUL SHARMA", ref = "628745670000")
        val r = Reconcile.detectSelfTransfers(listOf(out, inn))
        assertEquals(listOf("transfer", "transfer"), r.map { it.kind.key })
        // A payment you categorised yourself stays as you set it.
        val mine = Reconcile.detectSelfTransfers(listOf(out, inn), setOf("ref-9"))
        assertEquals("expense", mine.first { it.id == "ref-9" }.kind.key)
        // The same reference on the same account (a payment and its reversal) is not a transfer.
        val same = Reconcile.detectSelfTransfers(listOf(out, inn.copy(account = "HDFC 5997", kind = Kind.REFUND, category = "Refund")))
        assertEquals("expense", same.first { it.id == "ref-9" }.kind.key)
    }

    @Test
    fun theSameAmountLeavingAndArrivingNextDayIsATransfer() {
        val out = row("o", "2026-10-12", 7000.0, "debit", "expense", "Unknown")
        val inn = row("i", "2026-10-13", 7000.0, "credit", "income", "Income", account = "SBI 1234")
        assertEquals(listOf("transfer", "transfer"), Reconcile.detectSelfTransfers(listOf(out, inn)).map { it.kind.key })
        val far = inn.copy(date = "2026-10-16")
        assertEquals(listOf("expense", "income"), Reconcile.detectSelfTransfers(listOf(out, far)).map { it.kind.key })
    }

    @Test
    fun repeatedNoticesCountOnce() {
        // A biller's own "payment received" note (no account) beside your bank's debit of the same amount.
        val bank = row("d", "2026-10-15", 1850.0, "debit", "expense", "Bills", payee = "BESCOM")
        val echo = row("e", "2026-10-16", 1850.0, "debit", "expense", "Bills", account = "", payee = "BESCOM", source = "VM-BESCOM-S")
        assertEquals(listOf("d"), Reconcile.dedupBillers(listOf(bank, echo)).map { it.id })
        // Two EMI notices for one installment: the one with the account stays.
        val emi1 = row("n1", "2026-10-05", 15432.0, "debit", "expense", "EMI", account = "")
        val emi2 = row("n2", "2026-10-05", 15432.0, "debit", "expense", "EMI")
        assertEquals(listOf("n2"), Reconcile.dedupBillers(listOf(emi1, emi2)).map { it.id })
        // A known brand's two confirmations of one payment (the brand's own note names no account).
        val j1 = row("j1", "2026-10-03", 299.0, "debit", "expense", "Bills", payee = "Jio", account = "")
        val j2 = row("j2", "2026-10-03", 299.0, "debit", "expense", "Bills", payee = "Jio", account = "HDFC 1111")
        assertEquals(1, Reconcile.dedupBillers(listOf(j1, j2)).size)
        // Two payments to one brand with their own references, or from two different cards, are two payments.
        val r1 = row("r1", "2026-12-28", 20.0, "debit", "expense", "Travel", payee = "Rapido", ref = "636200000021")
        val r2 = row("r2", "2026-12-28", 20.0, "debit", "expense", "Travel", payee = "Rapido", ref = "636200000022")
        assertEquals(2, Reconcile.dedupBillers(listOf(r1, r2)).size)
        val c1 = row("c1", "2026-12-28", 999.0, "debit", "expense", "Shopping", payee = "Amazon", account = "HDFC CC 1291")
        val c2 = row("c2", "2026-12-28", 999.0, "debit", "expense", "Shopping", payee = "Amazon", account = "ICICI CC 9012")
        assertEquals(2, Reconcile.dedupBillers(listOf(c1, c2)).size)
        // Two loans with the same EMI from one account are two EMIs.
        val l1 = row("l1", "2026-12-05", 10000.0, "debit", "expense", "EMI", payee = "HDFC Loan 4481")
        val l2 = row("l2", "2026-12-07", 10000.0, "debit", "expense", "EMI", payee = "HDFC Loan 4482")
        assertEquals(2, Reconcile.dedupBillers(listOf(l1, l2)).size)
    }

    @Test
    fun anEmiSeriesIsRecognisedFromOneKnownMonth() {
        val known = row("k", "2026-09-05", 12450.0, "debit", "expense", "EMI")
        val next = row("n", "2026-10-06", 12450.0, "debit", "expense", "Unknown")
        val other = row("x", "2026-10-06", 12450.0, "debit", "expense", "Unknown", account = "SBI 1234")
        val r = Reconcile.inferEmiSeries(listOf(known, next, other), emptySet())
        assertEquals("EMI", r.first { it.id == "n" }.category)
        assertEquals("Unknown", r.first { it.id == "x" }.category)
        assertEquals("Unknown", Reconcile.inferEmiSeries(listOf(known, next), setOf("n")).first { it.id == "n" }.category)
    }

    @Test
    fun oneAccountWrittenSeveralWaysBecomesOne() {
        val rows = List(5) { row("a$it", "2026-10-0${it + 1}", 10.0, "debit", "expense", "Food", account = "HDFC 4898") } +
            row("b", "2026-10-07", 10.0, "debit", "expense", "Food", account = "HDFC 898") +
            // A loan EMI that named only the bank folds into that bank's main savings account.
            row("c", "2026-10-08", 10.0, "debit", "expense", "EMI", account = "HDFC")
        val r = Reconcile.canonicalizeAccounts(rows)
        assertEquals(setOf("HDFC 4898"), r.map { it.account }.toSet())
        // ... unless you separated them.
        val apart = Reconcile.canonicalizeAccounts(rows, setOf("HDFC 898"))
        assertTrue("HDFC 898" in apart.map { it.account })
    }

    @Test
    fun aCardWithTheSameLastFourAsASavingsAccountStaysApart() {
        // A savings account ending 1234 with its salary and spends, and one credit card message for a card also ending 1234.
        val sav = listOf(
            row("s1", "2026-10-01", 50000.0, "credit", "income", "Income", account = "HDFC 1234", raw = "Credited to A/c XX1234. Avl bal INR 61,000.00"),
            row("s2", "2026-10-03", 400.0, "debit", "expense", "Food", account = "HDFC 1234", raw = "Debited from A/c XX1234. Avl bal INR 60,600.00"),
            row("s3", "2026-10-05", 900.0, "debit", "expense", "Shopping", account = "HDFC 1234", raw = "Debited from A/c XX1234"))
        val card = row("c1", "2026-10-06", 1200.0, "debit", "expense", "Shopping", account = "HDFC CC 1234",
            raw = "Spent INR 1,200 on HDFC Bank Credit Card XX1234. Avl Lmt INR 88,800")
        val out = Reconcile.canonicalizeAccounts(sav + card).associate { it.id to it.account }
        assertEquals("HDFC 1234", out["s1"]); assertEquals("HDFC 1234", out["s2"]); assertEquals("HDFC 1234", out["s3"])
        assertEquals("HDFC CC 1234", out["c1"])
        // One stray "card" word in a savings account's message, with no limit, still doesn't make a second account.
        val stray = row("x", "2026-10-07", 100.0, "debit", "expense", "Food", account = "HDFC CC 1234", raw = "Debited from A/c XX1234 using card")
        assertEquals(setOf("HDFC 1234"), Reconcile.canonicalizeAccounts(sav + stray).map { it.account }.toSet())
    }

    @Test
    fun aDebitCardJoinsItsOnlySavingsAccountAndOtherwiseStaysACard() {
        fun ex(id: String, account: String) = row(id, "2026-10-0${id.length}", 10.0, "debit", "expense", "ATM / Cash", account = account)
        // HDFC has one savings account: the ATM cash taken with its card is that account's.
        val one = listOf(ex("a", "HDFC 9065"), ex("bb", "HDFC DC 4421"))
        assertEquals(setOf("HDFC 9065"), Reconcile.canonicalizeAccounts(one).map { it.account }.toSet())
        // ICICI has two: the card is not guessed onto either, and keeps being a card.
        val two = listOf(ex("a", "ICICI 2211"), ex("bb", "ICICI 7765"), ex("ccc", "ICICI DC 9012"))
        assertEquals(setOf("ICICI 2211", "ICICI 7765", "ICICI DC 9012"), Reconcile.canonicalizeAccounts(two).map { it.account }.toSet())
        // A card whose bank has no savings account yet is a card of that bank.
        assertEquals(setOf("AXIS DC 5512"), Reconcile.canonicalizeAccounts(listOf(ex("a", "AXIS DC 5512"))).map { it.account }.toSet())
    }

    @Test
    fun anAccountReportingALimitIsACard() {
        val rows = listOf(
            row("a", "2026-10-01", 10.0, "debit", "expense", "Food", account = "ICICI CC 9012", raw = "Rs 10 spent on ICICI Bank Card XX9012. Avl Limit: Rs 96,800.00"),
            row("b", "2026-10-02", 10.0, "debit", "expense", "Food", account = "ICICI 9012", raw = "Rs 10 spent on ICICI Bank Card XX9012."),
        )
        assertEquals(setOf("ICICI CC 9012"), Reconcile.canonicalizeAccounts(rows).map { it.account }.toSet())
    }

    @Test
    fun joinedAccountsCountUnderTheOneYouChose() {
        val rows = listOf(
            row("a", "2026-10-01", 10.0, "debit", "expense", "Food", account = "HDFC 5997"),
            row("b", "2026-10-02", 10.0, "debit", "expense", "Food", account = "HDFC 1208"),
            // The savings-looking label a loan's EMI messages create, which you joined to that loan.
            row("c", "2026-10-05", 900.0, "debit", "expense", "EMI", account = "HDFC 0448"),
        )
        val r = Reconcile.joinAccounts(rows, mapOf("HDFC 1208" to "HDFC 5997", "HDFC 0448" to "HDFC Loan 448"))
        assertEquals("HDFC 5997", r.first { it.id == "b" }.account)
        // A label joined to a loan counts where the money left from: the bank's main account.
        assertEquals("HDFC 5997", r.first { it.id == "c" }.account)
    }

    private fun bill(due: String, amount: Double, account: String = "HDFC", min: Double? = null) =
        Reminder("r", due, amount, min, "HDFC", account, true, "", "AX-HDFCBK-S")

    @Test
    fun aBillPaidFromTheSameBankForTheSameAmountIsPaid() {
        val paid = row("p", "2026-10-01", 1999.0, "debit", "expense", "Bills")
        assertEquals("p", Reconcile.paidBy(bill("2026-10-02", 1999.0), listOf(paid))?.id)
        // A card bill paid at least the minimum due counts too.
        val part = row("q", "2026-10-05", 5000.0, "debit", "transfer", "Card bill")
        assertEquals("q", Reconcile.paidBy(bill("2026-10-06", 12000.0, "HDFC CC 1291", min = 600.0), listOf(part))?.id)
    }

    @Test
    fun aBillIsNotPaidByAnUnrelatedPayment() {
        val due = bill("2026-10-02", 1999.0)
        // Another amount, another bank, too long before, or money coming in: not a match.
        assertEquals(null, Reconcile.paidBy(due, listOf(row("a", "2026-10-01", 2500.0, "debit", "expense", "Bills"))))
        assertEquals(null, Reconcile.paidBy(due, listOf(row("b", "2026-10-01", 1999.0, "debit", "expense", "Bills", account = "SBI 1234"))))
        assertEquals(null, Reconcile.paidBy(due, listOf(row("c", "2026-09-10", 1999.0, "debit", "expense", "Bills"))))
        assertEquals(null, Reconcile.paidBy(due, listOf(row("d", "2026-10-01", 1999.0, "credit", "income", "Income"))))
        // No bank on the bill: never guessed.
        assertEquals(null, Reconcile.paidBy(bill("2026-10-02", 1999.0, ""), listOf(row("e", "2026-10-01", 1999.0, "debit", "expense", "Bills"))))
    }

    @Test
    fun aPaymentAndAnUnrelatedIncomeOfTheSameAmountStayApart() {
        val rent = row("rent", "2026-12-27", 15000.0, "debit", "expense", "Unknown", payee = "landlord.sample@okaxis")
        val pay = row("pay", "2026-12-28", 15000.0, "credit", "income", "Income", account = "SBI 1234", payee = "Acme Designs Pvt Ltd")
        assertEquals(listOf("expense", "income"), Reconcile.detectSelfTransfers(listOf(rent, pay)).map { it.kind.key })
    }

    @Test
    fun twoAccountsOfOneBankWithThreeSameDigitsStayTwo() {
        val a = row("a", "2026-12-28", 100.0, "debit", "expense", "Food", account = "HDFC 1997")
        val b = row("b", "2026-12-28", 200.0, "debit", "expense", "Food", account = "HDFC 5997")
        assertEquals(setOf("HDFC 1997", "HDFC 5997"), Reconcile.canonicalizeAccounts(listOf(a, b, b.copy(id = "b2"))).map { it.account }.toSet())
    }

    @Test
    fun oneWithdrawalToldByTheAtmAndTheAccountCountsOnce() {
        val atm = row("atm", "2026-12-28", 5000.0, "debit", "expense", "ATM / Cash", account = "SBI 1234", payee = "Cash withdrawal",
            raw = "Rs.5000.0 withdrawn at SBI ATM S1NW000000 from A/cX1234 on 28Dec26", source = "VM-SBIATM-S")
        val acct = row("acct", "2026-12-28", 5000.0, "debit", "expense", "ATM / Cash", account = "SBI 1234", payee = "Cash withdrawal",
            raw = "Your A/C XXXXX1234 is debited by Rs.5,000.00 on 28/12/26 towards ATM WDL.", source = "VM-SBIINB-S")
        assertEquals(listOf("acct"), Reconcile.dedupEchoes(listOf(atm, acct)).map { it.id })
        // Two real withdrawals told by the same sender in the same words both stay.
        assertEquals(2, Reconcile.dedupEchoes(listOf(acct, acct.copy(id = "acct2"))).size)
    }

    @Test
    fun shoppingDoesNotPayACardBill() {
        val card = bill("2026-12-30", 14200.0, "HDFC CC 1208", min = 710.0)
        val groceries = row("g", "2026-12-26", 800.0, "debit", "expense", "Groceries", payee = "DMart")
        val onCard = row("c", "2026-12-27", 900.0, "debit", "expense", "Shopping", account = "HDFC CC 1208", payee = "Croma")
        assertEquals(null, Reconcile.paidBy(card, listOf(groceries, onCard)))
        // A ₹199 bill is not paid by something else that cost ₹199.
        val ott = Reminder("o", "2026-12-31", 199.0, null, "Netflix", "HDFC 5997", true, "", "AX-HDFCBK-S")
        assertEquals(false, Reconcile.paysBill(ott, row("x", "2026-12-20", 199.0, "debit", "expense", "Food", payee = "Chai Point")))
        assertEquals(true, Reconcile.paysBill(ott, row("y", "2026-12-20", 199.0, "debit", "expense", "Entertainment", payee = "NETFLIX")))
    }

    @Test
    fun aSalaryToldByTheBankAndThePayrollAppCountsOnce() {
        val bank = row("sal-1", "2026-12-01", 85000.0, "credit", "income", "Income", payee = "Sample Tech Pvt Ltd",
            raw = "Rs.85,000.00 credited to HDFC Bank A/c XX5997 on 01-12-26 by NEFT from SAMPLE TECH PVT LTD SALARY DEC")
        val app = row("sal-2", "2026-12-01", 85000.0, "credit", "income", "Income", source = "VM-PAYRBK-S",
            raw = "Hi, your December salary of Rs.85,000.00 is credited to HDFC Bank a/c ending 5997.")
        assertEquals(listOf("sal-1"), Reconcile.dedupEchoes(listOf(bank, app)).map { it.id })
        // Two salaries from two banks' own messages are both kept.
        val other = row("sal-3", "2026-12-01", 85000.0, "credit", "income", "Income", source = "AX-ICICIB-S", account = "ICICI 5997")
        assertEquals(2, Reconcile.dedupEchoes(listOf(bank, other)).size)
    }
}
