package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The faults found on a real phone after 1.6.02, each told again here in made-up messages. */
class Fixes163Test {
    private val today = "2026-12-31"
    private val bank = "AX-HDFCBK-S"; private val union = "VA-UNIONB-S"

    private fun at(d: String, minute: Int = 0) = Dates.parse(d).timeInMillis + 60_000_000L + minute * 60_000L
    private fun read(d: String, from: String, text: String, minute: Int = 0): Row? {
        val t = Parser.parseSms(text, at(d, minute), from) ?: return null
        val c = Classifier.classify(t, emptyList())
        return Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, at(d, minute))
    }
    private fun bill(d: String, from: String, text: String): Reminder? = Parser.parseReminder(text, at(d), from)
    /** The steps Storage takes, on what the messages gave. */
    private fun book(vararg rows: Row?, yours: Set<String> = emptySet(), kept: Set<String> = emptySet()): List<Row> {
        val named = LoanAccounts.label(Reconcile.canonicalizeAccounts(rows.filterNotNull()), emptyList(), yours)
        return Reconcile.dedupEchoes(Reconcile.dedupBillers(LoanAccounts.joinHalves(Reconcile.inferEmiSeries(named, yours), yours, kept)))
    }
    private fun cards(rows: List<Row>, balances: Map<String, Pair<Double, Long>> = emptyMap()) = bankCards(balances, emptySet(), emptyMap(), emptySet(), rows, "Cash", today)

    // ---- a loan is not a savings account ----

    private fun loanNew(d: String) = read(d, union, "Dear Customer, Your Loan A/c *0455 credited for Rs.31200.00 on ${dmy(d)} 10:00:05. Outstanding Balance is Rs. -4100000.00. -Union Bank of India.")
    private fun loanOld(d: String) = read(d, union, "Your Loan A/c *0455 Credited for Rs:31200.00 on ${dmy(d)} 11:20:30 by BRANCH Avl Bal Rs:12855.00.Don't share Card PIN/CVV -Union Bank of India")
    private fun noWord(d: String) = read(d, union, "A/c *0455 Credited for Rs:31200.00 on ${dmy(d)} 11:20:30 by Mob Bk Avl Bal Rs:12855.00. -Union Bank of India")
    private fun paid(d: String, amount: String = "31,200.00") = read(d, bank, "UPDATE: INR $amount debited from HDFC Bank XX0001 on ${dmy(d)}. Info: ACH D- UNION BANK OF INDIA-0045512. Avl bal:INR 1,00,000.00")
    private fun dmy(d: String) = d.substring(8, 10) + "-" + d.substring(5, 7) + "-" + d.take(4)

    @Test fun aLoanInEitherWordingIsNeverABankCard() {
        for (rows in listOf(book(loanNew("2026-12-06")), book(loanOld("2026-11-06")), book(loanNew("2026-12-06"), loanOld("2026-11-06"), noWord("2026-10-06")))) {
            assertEquals(setOf("UNION Loan 0455"), rows.map { it.account }.toSet())
            assertEquals(emptyList<BankCard>(), cards(rows))
            assertTrue(rows.all { it.category == "EMI" && it.kind == Kind.EXPENSE && it.direction == Dir.DEBIT })
            assertEquals(setOf("UNION Loan 0455"), loansIn(rows, emptyMap()).keys)
        }
    }

    @Test fun rowsAndBalancesSavedByAnOlderVersionFollow() {
        val old = loanNew("2026-12-06")!!.copy(account = "UNION 0455")
        val rows = book(old)
        assertEquals("UNION Loan 0455", rows.single().account)
        assertEquals(emptyList<BankCard>(), cards(rows, mapOf("UNION 0455" to (12855.0 to at("2026-11-06")))))
    }

    @Test fun aSavingsAccountWithTheSameEndingThatPaysPeopleStays() {
        val shop = read("2026-12-05", union, "A/c *0455 Debited for Rs:640.00 on 05-12-2026 10:22:13 by UPI to Sharma Stores ref no 636200000999 Avl Bal Rs:9000.00 -Union Bank of India")!!.copy(counterparty = "Sharma Stores")
        val rows = book(loanNew("2026-12-06"), shop)
        assertEquals(setOf("UNION Loan 0455", "UNION 0455"), rows.map { it.account }.toSet())
        assertEquals(listOf("Savings •• 0455"), cards(rows).map { it.sub })
    }

    @Test fun anEmiToldByBothBanksCountsOnceFromTheOneThatPaid() {
        val rows = book(loanNew("2026-12-06"), paid("2026-12-06"), loanOld("2026-11-06"), paid("2026-11-07"), paid("2026-10-06"))
        assertEquals(3, rows.size); assertEquals(3 * 31200.0, rows.sumOf { it.amount }, 0.0)
        assertEquals(setOf("HDFC 0001"), rows.map { it.account }.toSet())
        assertEquals("one loan, also in the month its own bank said nothing", mapOf("UNION Loan 0455" to 3), loansIn(rows, emptyMap()).mapValues { it.value.size })
    }

    @Test fun anEmiPaidFromABankZeluDoesNotReadStillCounts() {
        val rows = book(loanNew("2026-12-06")); assertEquals(31200.0, rows.single().amount, 0.0)
        assertEquals("nothing is known of who paid", null, paidFrom(Reminder("x", "2027-01-06", 31200.0, null, "UNION Loan 0455", "UNION 0455", false, "", ""),
            BillData(emptyList(), rows, emptyMap(), today, emptyList(), emptyList(), emptySet(), loansIn(rows, emptyMap())), rows.single()))
    }

    @Test fun twoLoansWithTheSameEmiStayTwo() {
        val other = loanNew("2026-12-06")!!.let { it.copy(id = "b", account = "UNION Loan 0777", counterparty = "UNION Loan 0777", raw = it.raw.replace("0455", "0777")) }
        val rows = book(loanNew("2026-12-06"), other, paid("2026-12-06"), paid("2026-12-06", "31,200.00")?.copy(id = "second", raw = "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001. Info: ACH D- UNION BANK OF INDIA-0077712"))
        assertEquals(setOf("UNION Loan 0455", "UNION Loan 0777"), rows.map { it.counterparty }.toSet()); assertEquals(2, rows.size)
    }

    @Test fun interestAddedToALoanIsNotSpending() {
        val rows = book(loanNew("2026-12-06"), read("2026-11-30", union, "Your Loan A/c *0455 Debited for Rs:28100.00 on 30-11-2026 23:59:57 by INT Avl Bal Rs:22855.00.Don't share Card PIN/CVV -Union Bank of India"))
        assertEquals(31200.0, rows.filter { it.kind == Kind.EXPENSE }.sumOf { it.amount }, 0.0)
    }

    @Test fun aNameOrChoiceOfYoursOnAnEmiStays() {
        val p = paid("2026-12-06")!!
        assertEquals("Our house", book(loanNew("2026-12-06"), p.copy(counterparty = "Our house")).single().counterparty)
        assertEquals("Union Bank Of India", book(loanNew("2026-12-06"), p, kept = setOf("Union Bank Of India")).single().counterparty)
        assertEquals(Kind.TRANSFER, book(loanNew("2026-12-06"), p.copy(kind = Kind.TRANSFER, category = "Transfer"), yours = setOf(p.id)).single().kind)
    }

    @Test fun anotherPaymentOfTheSameAmountIsNotTheEmi() {
        val shop = read("2026-12-07", bank, "Sent Rs.31200.00 From HDFC Bank A/C *0001 To CROMA On 07/12/26 Ref 636200000321 Not You? Call 18002586161")!!.copy(category = "Shopping")
        assertEquals(2, book(loanNew("2026-12-06"), shop).size)
    }

    // ---- "Leave EMIs out of budget" ----

    @Test fun leavingEmisOutTakesThemFromSpendingAndTheShortfallAndBack() {
        val rows = book(loanNew("2026-12-06"), paid("2026-12-06")) + Row("s", "2026-12-31", 500_00, Dir.DEBIT, "Croma", null, "", "", "HDFC 0001", Kind.EXPENSE, "Shopping")
        assertEquals(500.0, LeaveOutEmis.counted(rows, true).sumOf { it.amount }, 0.0)
        assertEquals(31700.0, LeaveOutEmis.counted(rows, false).sumOf { it.amount }, 0.0)
        val due = scheduledDues(emptyList(), rows, today, emptyList(), emptySet(), impliedDues(emptyList(), emptyList(), loansIn(rows, emptyMap()), today))
        val m = billsBetween(BillData(due, rows, emptyMap(), today, emptyList(), emptyList(), emptySet(), loansIn(rows, emptyMap())), "2026-12-30", "2027-01-27")
        val counted = safeToSpend(20000.0, 500.0, m, rows, "2026-12-30", "2027-01-27", today)!!
        val out = safeToSpend(20000.0, 500.0, m, rows, "2026-12-30", "2027-01-27", today, leaveOutEmis = true)!!
        assertEquals(31200.0, counted.bills, 0.0); assertTrue(counted.short)
        assertEquals(0.0, out.bills, 0.0); assertFalse(out.short)
        assertTrue("Bills still lists the loan", m.all.any { dueType(it.bill) == DueType.EMI })
    }

    // ---- messages that were read as bills ----

    @Test fun messagesThatAskForNoMoneyAreNotBills() {
        for ((from, text) in listOf(
            "VM-SBIINB-S" to "Your Fixed Deposit XX9012 for Rs.2,00,000 is due for maturity on 10-01-2027. Visit branch for renewal.",
            "AD-KEKAHR-S" to "Your salary of Rs.95,000 for January is scheduled to be credited on 27-01-2027.",
            "AD-BAJAJF-S" to "Foreclosure amount for your loan 4567 is Rs.3,10,000 if paid by 15-01-2027.")) assertNull(text, bill("2026-12-30", from, text))
        assertNotNull("a real bill still is one", bill("2026-12-30", "VM-SBIINB-S", "Your electricity bill of Rs.1,240 is due on 10-01-2027. Pay now."))
    }

    @Test fun aBillThatAlsoSpeaksOfADepositOrClosingIsStillABill() {
        for ((text, want) in listOf(
            "Your EMI of Rs.4,500 is due on 05-01-27. Kindly deposit the amount to avoid penal interest." to (4500.0 to "2027-01-05"),
            "Total due Rs.12,000 on card XX4821 payable by 05-01-27. Purchases can be converted to EMI." to (12000.0 to "2027-01-05"),
            "EMI of Rs.5,200 is due on 02-01-27. For foreclosure visit the app." to (5200.0 to "2027-01-02"),
            "Dear customer, please deposit premium of Rs.1,450 before 02-01-27 to renew your policy." to (1450.0 to "2027-01-02"),
            "Your EMI of Rs 7,450 is due on 03-01-27. For foreclosure call us." to (7450.0 to "2027-01-03"),
            "Loan A/c XX0455: EMI Rs.31,200 due on 06-01-27. Deposit funds in your account to avoid interest and charges." to (31200.0 to "2027-01-06"),
            "Your EMI of Rs.6,000 is overdue. Pay by 04-01-27. Pre-closure charges are 4%." to (6000.0 to "2027-01-04"),
            "Premium of Rs.22,500 for policy 00012345 is due on 12-01-27. Maturity date 12-01-2040." to (22500.0 to "2027-01-12"),
            "Your credit card bill of Rs.9,870 is due on 08-01-27. Total amount due can be converted to EMI." to (9870.0 to "2027-01-08"),
            "RD instalment of Rs.5,000 is due on 05-01-27. Maturity date 05-01-29." to (5000.0 to "2027-01-05"),
        )) { val b = bill("2026-12-30", "AD-ASHAFN-S", text); assertNotNull(text, b); assertEquals(text, want, b!!.amount to b.dueDate) }
    }

    @Test fun depositsAdvertsAndClosedLoansStayNoBills() {
        for (text in listOf(
            "Your FD XX9012 of Rs.50,000 will mature on 05-01-27. Interest of Rs.3,400 will be paid on 05-01-27. Pay now to renew.",
            "Deposit Rs.50,000 by 05-01-27 and get 8% interest on our premium FD. Pay now!",
            "Book a premium fixed deposit of Rs.1,00,000 before 05-01-27. Interest is payable on 05-01-27.",
            "Term deposit XX77 of Rs.75,000 is due on 07-01-27. It renews with interest unless you tell us.",
            "Your purchase of Rs.12,000 is converted to 6 EMIs. First EMI of Rs.2,100 is due on 05-01-27.",
            "Your loan 4567 is foreclosed. No further EMI is due on 05-01-27. Rs.3,10,000 received.",
            "Foreclosure amount for loan 4567 is Rs.3,10,000 payable by 15-01-27. EMI is due on 05-01-27.",
            "Pre-closure amount of Rs.2,20,000 is payable by 15-01-27.",
            "Total amount due for foreclosure is Rs.3,10,000 payable by 15-01-27.",
            "Maturity amount of Rs.2,00,000 for policy 00012345 is payable on 10-01-27. Last premium was due on 10-12-26.",
            "Convert now! Your total due of Rs.12,000 can be converted to EMI. Pay now or reply YES.",
            "Interest on your deposit of Rs.1,250 is payable on 01-01-27.",
        )) assertNull(text, bill("2026-12-30", "AD-ASHAFN-S", text))
    }

    @Test fun aPremiumIsTheBillNotTheCover() {
        val b = bill("2026-12-20", "AD-HDFCLF-S", "Your term plan with cover of Rs.1,00,00,000 is active. Premium of Rs.22,500 is due on 12-01-2027. Policy 00012345.")!!
        assertEquals(22500.0, b.amount, 0.0); assertEquals("2027-01-12", b.dueDate)
    }

    @Test fun cardBillsToldByOthersAreLeftOutOfSafeToSpend() {
        fun r(who: String?, raw: String) = Reminder("x", "2027-01-05", 100.0, null, who, "", false, raw, "")
        assertTrue(saysCardBill(r("CRED", ""))); assertTrue(saysCardBill(r(null, "Your OneCard bill of Rs. 9,870 is due"))); assertTrue(saysCardBill(r("Credit card", "")))
        assertFalse(saysCardBill(r("Tata Power", "Your bill is due. Pay by card or UPI"))); assertFalse(saysCardBill(r("Gym", "")))
    }

    // ---- one payment told twice ----

    @Test fun theBanksSecondWordingIsNotASecondPayment() {
        val a = read("2026-12-30", bank, "Sent Rs.4210.50 From HDFC Bank A/C *0001 To GREENSOCIETY COM On 30/12/26 Ref 636200000555 Not You? Call 18002586161")
        val b = read("2026-12-30", bank, "Rs.4210.50 debited from A/c XX0001 on 30-12-26 to WWW GREENSOCIETY COM. Avl bal Rs.50,000", minute = 2)
        assertEquals(1, book(a, b).size)
        val c = read("2026-12-30", bank, "Sent Rs.4210.50 From HDFC Bank A/C *0001 To GREENSOCIETY COM On 30/12/26 Ref 636200000556 Not You? Call 18002586161", minute = 3)
        assertEquals("another reference is another payment", 2, book(a, c).size)
    }

    // ---- names and numbers as shown ----

    @Test fun webAddressesReadAsNames() {
        for ((bank, said) in listOf("WWW GREENSOCIETY COM" to "Greensociety", "GREENSOCIETY.COM" to "Greensociety", "www.amazon.in" to "Amazon", "https://www.greensociety.com/pay" to "Greensociety"))
            assertEquals(bank, said, niceName(bank))
        for (same in listOf("Booking.com", "Ravi Com", "Our society")) assertEquals(same, niceName(same))
        assertFalse("two sites stay two", niceName("WWW GREENSOCIETY COM") == niceName("WWW BLUESOCIETY COM"))
    }

    @Test fun onlyTheLastFourDigitsAreShown() {
        val rows = listOf(Row("a", today, 100_00, Dir.DEBIT, "Croma", null, "", "", "SBI 120455", Kind.EXPENSE, "Shopping"))
        assertEquals("Savings •• 0455", cards(rows).single().sub)
        assertEquals("SBI 0455", accountSaid("SBI 120455")); assertEquals("SBI, Savings •• 0455", payAccountFull("SBI 120455")); assertEquals("SBI 0455", AccountBook.displayName("SBI 120455"))
        assertEquals("SBI, Savings •• 0455", PayAccounts(listOf("SBI 120455")).full("SBI 120455")); assertEquals("SBI ••0455", accountLabel("SBI 120455"))
        assertEquals("Account ending 0455", AccountBook.displayName("120455")); assertEquals("Account ending 76", AccountBook.displayName("76"))
        assertEquals("the whole number still tells accounts apart", "120455", AccountBook.numberOf("SBI 120455"))
        assertEquals("Union Bank loan, •• 0455", PayAccounts(listOf("UNION Loan 0455")).full("UNION Loan 0455")); assertEquals("Union Bank, Loan •• 0455", payAccountFull("UNION Loan 0455"))
    }

    @Test fun aBrokerIsNoLenderAndInitialsAreNoWebAddress() {
        for (n in listOf("Motilal Oswal Financial Services", "Anand Rathi Financial", "Asha Broking Finance")) assertFalse(n, namesLender(n))
        for (n in listOf("Asha Finance India", "Mahindra Financial Services", "Kaveri Fincorp")) assertTrue(n, namesLender(n))
        for (n in listOf("S.S.STORE", "M.K.SHOP")) assertEquals(null, webName(n))
        assertEquals("Greensociety", webName("GREENSOCIETY.COM")); assertEquals("Greensociety", webName("WWW GREENSOCIETY COM")); assertEquals("Hm", webName("WWW HM COM")); assertEquals("Hm", webName("HM.COM"))
    }
}
