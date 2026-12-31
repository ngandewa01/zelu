package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Shapes of bank messages the filters misread, with every name, number, sum and date made up. */
class RealShapesTest {
    private fun read(b: String, from: String = "AX-HDFCBK-S") = Parser.parseSms(b, null, from)

    private val at = 1767240000000L
    private fun late(body: String, minutes: Int, from: String = "VM-HDFCBK-S"): Row = Parser.parseSms(body, at + minutes * 60_000L, from)!!.let { t ->
        val c = Classifier.classify(t, emptyList()); Row(t.id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category, t.ms) }

    @Test fun tollsCountAndFillingTheTagDoesNot() {
        for (t in listOf("Alert! Paid Rs.117.4 toll for KA05MN4321  at HILLVIEW TOLL PLAZA on 2026-01-01 10:12:33. HDFC Bank NETC FASTag balance: Rs.642.6. Not you? Visit: https://hdfcbk.io/HDFCBK/a/abc1",
            "Toll Paid! Rs.117.4 for KA05MN4321  At HILLVIEW TOLL PLAZA On 2026-01-01 10:12:33 Wallet Bal: Rs.555.00 Not you? Visit https://hdfcbk.io/HDFCBK/a/abc2  HDFC Bank",
            "Paid: Rs.117.4  At: HILLVIEW TOLL PLAZA On: 2026-01-01 10:12:33 Vehicle KA05MN4321   Via HDFC Bank NETC FASTag  Bal: Rs 437.5 Reload: https://hdfcbk.io/HDFCBK/a/abc3")) {
            val r = late(t, 0)
            assertEquals(t, listOf(117.4, Kind.EXPENSE, "FASTag", "HDFC FASTag"), listOf(r.amount, r.kind, r.category, r.account))
        }
        val savings = late("Sent Rs.75.00\nFrom HDFC Bank A/C *4321\nTo ASHA STORES\nOn 01/01/26\nRef 600112345678", 5)
        assertEquals("HDFC FASTag", Reconcile.canonicalizeAccounts(listOf(late("Toll Paid! Rs.117.4 for KA05MN4321  At HILLVIEW TOLL PLAZA On 2026-01-01 10:12:33 Wallet Bal: Rs.555.00", 0), savings))[0].account)
        val filled = late("Alert! Rs.471 credited to HDFC Bank NETC FASTag 34161234567890 on 1/1/2026 9:12:33 AM.  Avl Bal:Rs.1135. Enable Auto-Recharge: https://hdfcbk.io/HDFCBK/a/abc4", 2)
        assertEquals(Kind.TRANSFER, filled.kind)
        assertEquals("2026-01-03", late("Alert! Rs.471 credited to HDFC Bank NETC FASTag 34161234567890 on 1/3/2026 9:12:33 AM.  Avl Bal:Rs.1135.", 2 * 24 * 60).date)
        assertEquals(Kind.TRANSFER, late("Sent Rs.471.00\nFrom HDFC Bank A/C *4321\nTo Bharat Connect FASTag Re\nOn 01/01/26\nRef 600112345679", 0).kind)
        val paid = late("Sent Rs.471.00\nFrom HDFC Bank A/C *4321\nTo netcrecharge\nOn 01/01/26\nRef 600112345680", 0)
        assertEquals(listOf(Kind.TRANSFER, Kind.TRANSFER), Reconcile.detectSelfTransfers(listOf(filled, paid)).map { it.kind })
        assertNull(read("Your pre-approved loan of Rs.4,60,000 is ready to be credited to HDFC Bank A/c. Apply: https://hdfcbk.io/HDFCBK/a/abc5", "VM-HDFCBK-S"))
    }

    @Test fun anRtgsThatReachedSomeoneIsMoneySent() {
        for (s in listOf("~", " =")) {
            val r = late("RTGS Money Deposited${s}INR 3,17,450.00${s}To ASHA KULKARNI${s}Txn No: HDFCR52026010112345678${s}On 01-01-2026 at 11:20:05${s}-HDFC Bank", 0)
            assertEquals(listOf(Dir.DEBIT, Kind.EXPENSE, "ASHA KULKARNI", 317450.0), listOf(r.direction, r.kind, r.counterparty, r.amount))
        }
        assertEquals(Dir.CREDIT, late("Update! INR 3,17,450.00 deposited in HDFC Bank A/c XX4321 on 01-JAN-26 for RTGS Cr-ICIC0001234-ASHA KULKARNI-RAVI RAO-ICICR42026010112345678.Avl bal INR 3,10,000.00.", 0).direction)
    }

    @Test fun cashAskedForIsCountedOnceTheAtmGivesIt() {
        for (t in listOf("Thank you for cash withdrawal request of Rs. 9730. Ref No. XX1234 is valid for 24 hours. Not you?Call HDFC Bank PhoneBanking at 18000000000",
            "Cardless Cash Withdrawal request of Rs. 9730.00 for mobile number 1234 via HDFC Bank has been created successfully on 01-01-26 at 10:15")) assertNull(t, read(t, "VM-HDFCBK-S"))
        assertEquals("Cash withdrawal", read("Cardless cash withdrawal successful: As per your request for Order ID 123456789, Rs. 9730.00 was withdrawn on 01-01-26,10:19 at HDFC Bank ATM", "VM-HDFCBK-S")?.counterparty)
    }

    @Test fun aCardBillPaidThroughAnAppIsNotSpending() {
        fun upi(to: String, min: Int, n: Int = 0) = late("Sent Rs.4210.00\nFrom HDFC Bank A/C *4321\nTo $to\nOn 01/01/26\nRef 60011234569$n", min)
        val got = late("Payment of Rs 4,210.00 has been received on your ICICI Bank Credit Card XX7788 through Bharat Bill Payment System on 01-JAN-26.", 20, "VM-ICICIT-S")
        fun kinds(vararg r: Row, mine: Set<String> = emptySet()) = Reconcile.cardBillsByReceipt(r.toList(), mine).filter { it.direction == Dir.DEBIT }.map { it.category }
        assertEquals(listOf("Card bill"), kinds(got, upi("Axis Bank", 5)))
        assertEquals(listOf("Card bill"), kinds(got, upi("payaxis", 5)))
        assertEquals(listOf("Card bill", "Unknown"), kinds(got, upi("Axis Bank", 12), upi("RAVI RAO", 2, 1)))
        val twice = late("Payment of Rs 4,210.00 has been received on your ICICI Bank Credit Card XX7788 through Bharat Bill Payment System on 01-JAN-26.", 22, "VM-ICICIT-S").copy(id = "second")
        assertEquals("two equal bill payments", listOf("Card bill", "Card bill"), kinds(got, twice, upi("Axis Bank", 12), upi("payaxis", 2, 1)))
        assertEquals("your own choice stays", listOf("Unknown"), upi("Axis Bank", 5).let { kinds(got, it, mine = setOf(it.id)) })
        assertEquals("a person paid hours before", listOf("Unknown"), kinds(got, upi("RAVI RAO", -200)))
        assertEquals("no card said it was paid", listOf("Unknown"), kinds(upi("Axis Bank", 5)))
        assertEquals("the bill's own debit is already there", listOf("Card bill", "Unknown"), kinds(got, late("Sent Rs.4210.00\nFrom HDFC Bank A/C *4321\nTo CRED Club\nOn 01/01/26\nRef 600112345681", 18), upi("RAVI RAO", 10, 1)))
    }

    @Test fun aTransferToldTwiceByTheBankIsOne() {
        val taken = late("Amt Deducted! Rs.61390 from your HDFC Bank A/c **4321 for IMPS txn via HDFC Bank Online Banking Not you?Call 18000000000/SMS BLOCK OB to 7000000000", 0)
        val sent = late("IMPS INR 61,390.00 sent from HDFC Bank A/c XX4321 on 01-01-26 To A/c xxxxxxxx9876 Ref-600112345678 Not you?Call 18000000000/SMS BLOCK OB to 7000000000", 1)
        val info = late("UPDATE: INR 61,390.00 debited from HDFC Bank XX4321 on 01-JAN-26. Info: IMPS-600112345678-Asha Kulkarni-HDFC-xxxxxxxxxx9876-Rent. Avl bal:INR 1,18,350.00", 1)
        assertEquals(listOf(sent.id), Reconcile.dedupEchoes(listOf(taken, sent)).map { it.id })
        assertEquals(listOf(info.id), Reconcile.dedupEchoes(listOf(sent, info)).map { it.id })
        assertEquals(listOf(info.id), Reconcile.dedupEchoes(listOf(taken, sent, info)).map { it.id })
        val neft = late("Amt Deducted! Rs.61390 from your HDFC Bank A/c **4321 for NEFT txn via HDFC Bank Online Banking Not you?Call 18000000000/SMS BLOCK OB to 7000000000", 2)
        assertEquals("another way of sending is another transfer", 2, Reconcile.dedupEchoes(listOf(neft, sent)).size)
        val again = late("Amt Deducted! Rs.61390 from your HDFC Bank A/c **4321 for IMPS txn via HDFC Bank Online Banking. Not you?Call 18000000000", 3)
        assertEquals("two taken, one told", 2, Reconcile.dedupEchoes(listOf(taken, again, sent)).size)
    }

    @Test fun anNpsTransferAndItsUnitsAreOne() {
        val day = 24 * 60
        val sent = late("HDFC Bank : NEFT money transfer Txn No HDFCH00123456789 for Rs INR 18,350.00 has been credited to NPS TIER1 on 01-01-2026 at 10:15:20 ", 0)
        fun units(d: Int, a: String = "18,350.00") = late("PRAN XX4321: Units for Voluntary contribution of Rs.$a credited with NAV of 0${1 + d}/01/26 -Protean", d * day, "VM-PTNNPS-S")
        assertEquals("NPS", sent.counterparty)
        for (d in listOf(0, 1, 3)) assertEquals("$d", listOf(sent.id), Reconcile.dedupBillers(listOf(units(d), sent)).map { it.id })
        assertEquals("another sum", 2, Reconcile.dedupBillers(listOf(units(3, "4,870.00"), sent)).size)
        assertEquals("units nobody's bank told of", 1, Reconcile.dedupBillers(listOf(units(3))).size)
    }

    @Test fun twoEqualPurchasesAreToldApartByTheLimitLeft() {
        fun spent(left: String, min: Int) = late("Rs 12,499.00 spent on ICICI Bank Card XX7788 on 01-Jan-26 at AMAZON PAY IN E. Avl Lmt: Rs $left. To dispute, call 18000000/SMS BLOCK 7788 to 9000000000.", min, "VM-ICICIT-S")
        assertEquals(2, Reconcile.dedupBillers(listOf(spent("2,10,000.00", 0), spent("1,97,501.00", 5))).size)
        assertEquals(1, Reconcile.dedupBillers(listOf(spent("2,10,000.00", 0), spent("2,10,000.00", 5).copy(id = "again"))).size)
    }

    @Test fun namesTheBankWritesItsOwnWayAreRead() {
        val want = mapOf("Harbour Music 03/01/26" to "Harbour Music", "THE GREEN STORE On 03/01/26" to "GREEN STORE", "M/S.DR.RAO'S EYE CLINIC On 03/01/26" to "DR.RAO'S EYE CLINIC",
            "7TH LANE On 03/01/26" to "7TH LANE", "HILL_VIEW_ On 03/01/26" to "HILL VIEW", "ASHA KULKARNI On 03/01/26" to "ASHA KULKARNI")
        assertEquals(want, want.keys.associateWith { k -> read((if (k.contains(" On ")) "Sent Rs.207.35\nFrom HDFC Bank A/C *4321\nTo $k\n" else "UPI Mandate: Sent Rs.207.35\nfrom HDFC Bank A/c 4321\nTo $k\n") + "Ref 600112345678\nNot You? Call 18000000000/SMS BLOCK UPI to 7000000000", "VM-HDFCBK-S")?.counterparty })
        assertEquals("HILLVIEW TOLL PLAZA", read("Paid: Rs.117.4  At: HILLVIEW TOLL PLAZA On: 2026-01-01 10:12:33 Vehicle KA05MN4321   Via HDFC Bank NETC FASTag  Bal: Rs 437.5", "VM-HDFCBK-S")?.counterparty)
    }

    @Test fun aReturnedNeftUndoesTheTransfer() {
        val out = late("Amount Deducted! Rs.41270 from your HDFC Bank A/c XX4321 for NEFT transaction via HDFC Bank Online Banking. Not you?Call 18000000000", 0)
        val back = late("Update! INR 41,270.00 deposited in HDFC Bank A/c XX4321 on 01-JAN-26 for NEFT RETURN-ASHA KULKARNI-rent-1234567890123456.Avl bal INR 90,000.00. Cheque deposits in A/C are subject to clearing", 60)
        assertEquals(Kind.REFUND, back.kind)
        val p = Reconcile.pairRefunds(listOf(out, back), emptyMap())
        assertEquals(0, p.suggestions.size); assertEquals(out.category, p.rows.first { it.id == back.id }.category)
        val shop = late("Sent Rs.41270.00\nFrom HDFC Bank A/C *4321\nTo HILL VIEW TRAVELS\nOn 01/01/26\nRef 600112345678", 0)
        assertEquals("a shop paid the same sum is another payment", "Refund", Reconcile.pairRefunds(listOf(shop, back), emptyMap()).rows.first { it.id == back.id }.category)
    }

    @Test fun payTotalDueIsABill() {
        val t = "Pay Total Due of Rs 4,210.00 or Minimum Due Rs 223.15 by 05-Jan-26 for ICICI Bank Credit Card XX7788. Delayed/No payments are reported to Credit Bureaus."
        assertNull(read(t, "VM-ICICIT-S"))
        val b = Parser.parseReminder(t, at, "VM-ICICIT-S")
        assertEquals(listOf(4210.0, "2026-01-05", "ICICI CC 7788"), listOf(b?.amount, b?.dueDate, b?.account))
    }

    @Test fun aMoveIsFoundByTheNumberBothBanksGive() {
        val out = late("Union Bank of India A/c*9876 Dr Rs15370.00 on 01-01-26 10:15 by MB 600112345678 Fv. ASHA, Bal Rs42610.00 Not U?Call 18000000/SMS BLOCK 9876 to 9000000000", 0, "VM-UNIONB-S")
        fun back(ref: String) = late("Credit Alert!\nRs.15370.00 credited to HDFC Bank A/c XX4321 on 01-01-26 from VPA asha-1@example (UPI $ref)", 1)
        assertEquals(listOf(Kind.TRANSFER, Kind.TRANSFER), Reconcile.detectSelfTransfers(listOf(out, back("600112345678"))).map { it.kind })
        assertEquals(listOf(Kind.EXPENSE, Kind.INCOME), Reconcile.detectSelfTransfers(listOf(out, back("600112345699"))).map { it.kind })
    }

    @Test fun unionBanksCutNamesFindTheShop() {
        fun paid(n: String) = late("Union Bank of India A/c*9876 Dr Rs317.65 on 01-01-26 10:15 by MB 600112345678 Fv. $n, Bal Rs42610.00 Not U?Call 18000000/SMS BLOCK 9876 to 9000000000", 0, "VM-UNIONB-S")
        assertEquals(listOf("Zomato", "Food"), paid("Zoma").let { listOf(it.counterparty, it.category) })
        assertEquals("a person's name stays as the bank gave it", listOf("ASHAK", "Unknown"), paid("ASHAK").let { listOf(it.counterparty, it.category) })
    }

    @Test fun aWordInsideALongerNameDoesNotDecide() {
        val want = mapOf("BLUE TIDE CHURCHGATE" to "Unknown", "ST MARYS CHURCH" to "Donation", "ASHA KALAMANDIR SAREES" to "Shopping", "HANUMAN MANDIR TRUST" to "Donation", "SUNIL AAKASH" to "Unknown", "KIRAN AKSHAY" to "Unknown", "MC DONALDS" to "Food", "Red Bus" to "Travel",
            "AAKASH INSTITUTE" to "Education", "POLICYBAZAAR COM" to "Insurance", "BIG BAZAAR" to "Groceries", "Airtel Payments Bank Limited" to "Bills", "AIRTEL" to "Bills")
        assertEquals(want, want.keys.associateWith { n -> late("Sent Rs.471.00\nFrom HDFC Bank A/C *4321\nTo $n\nOn 01/01/26\nRef 600112345678", 0).category })
    }

    @Test fun moneyPutIntoJarIsSavings() {
        fun paid(n: String) = late("Sent Rs.37.00\nFrom HDFC Bank A/C *4321\nTo $n\nOn 01/01/26\nRef 600112345678", 0)
        assertEquals(listOf(Kind.INVEST, "Investment"), paid("Jar Save daily").let { listOf(it.kind, it.category) })
        assertEquals("a shop with the word in its name", Kind.EXPENSE, paid("ASHA JAR AND POTS").kind)
    }

    @Test fun anAppPaidByNameIsABillUnlessACardWasPaid() {
        fun paid(n: String, min: Int = 0, ref: Int = 78) = late("Sent Rs.2318.00\nFrom HDFC Bank A/C *4321\nTo $n\nOn 01/01/26\nRef 6001123456$ref", min)
        for (n in listOf("PhonePe", "Google India Digital Serv", "Airtel Payments Bank Limited")) assertEquals(n, "Bills", paid(n).category)
        assertEquals("a person paid through it", "Unknown", paid("RAVI RAO").category)
        fun got(min: Int, id: String) = late("Payment of Rs 2,318.00 has been received on your ICICI Bank Credit Card XX7788 through Bharat Bill Payment System on 01-JAN-26.", min, "VM-ICICIT-S").copy(id = id)
        fun kinds(vararg r: Row) = Reconcile.cardBillsByReceipt(r.toList()).filter { it.direction == Dir.DEBIT }.map { it.category }
        assertEquals(listOf("Card bill"), kinds(got(15, "a"), paid("PhonePe")))
        assertEquals(listOf("Card bill"), kinds(got(15, "a"), paid("Google India Digital Serv")))
        // Two the same day with one receipt, and one three days later with its own.
        assertEquals(listOf("Card bill", "Bills", "Card bill"), kinds(got(4335, "b"), paid("PhonePe", 4320, 79), got(5, "a"), paid("PhonePe", 0, 77), paid("PhonePe", 1)).sortedBy { it != "Card bill" }.let { listOf(it[0], it[2], it[1]) })
    }

    @Test fun amazonPayIsAskedAboutEachTime() {
        fun paid(n: String) = late("Sent Rs.894.00\nFrom HDFC Bank A/C *4321\nTo $n\nOn 01/01/26\nRef 600112345678", 0).let { listOf(it.counterparty, it.category) }
        assertEquals(listOf("Amazon Pay", "Unknown"), paid("AMAZON PAY"))
        assertEquals(listOf("Amazon", "Shopping"), paid("Amazon India"))
        assertEquals(true, Classifier.askedEachTime("AMAZON PAY"))
        assertEquals(false, Classifier.askedEachTime("Amazon"))
    }

    @Test fun aChoiceForATransferWithNoNameFollowsThatAccount() {
        fun to(end: String, day: String) = MessageShape.key("Rs. 17350.00 debited from HDFC Bank A/c **4321 on $day to A/c **$end (UPI Ref No 600112345678). Not You? Call 18000000000", "VM-HDFCBK-S")
        assertEquals(to("9876", "05-01"), to("9876", "05-02"))
        assertEquals(false, to("9876", "05-01") == to("6543", "05-01"))
        val net = "Amt Deducted! Rs.61390 from your HDFC Bank A/c XX4321 for Money Transfer via HDFC Bank Online Banking. Not you?Call 18000000000"
        assertNull("says nothing of who got it", MessageShape.key(net, "VM-HDFCBK-S"))
        assertEquals("a choice saved by an older version still holds", true, MessageShape.olderKey(net, "VM-HDFCBK-S")!!.startsWith(MessageShape.PREFIX))
    }

    @Test fun aPublicBodyThatPaysYouIsIncome() {
        fun from(n: String) = late("Dear Customer, INR 13,725.00 credited to your A/c No XX4321 on 01/01/2026 through NEFT with UTR KKBKH00123456789 by $n, INFO: BATCHID:0012 $n-SBI", 0, "VM-SBIINB-S").let { listOf(it.counterparty, it.kind) }
        assertEquals(listOf("GREEN HILL ZILLA PARISHAD", Kind.INCOME), from("GREEN HILL ZILLA PARISHAD"))
        assertEquals("a person's money is a transfer", listOf("ASHA KULKARNI", Kind.TRANSFER), from("ASHA KULKARNI"))
    }

    @Test fun hdfcsNoticeOfTomorrowsAutopayIsAnUpcomingBill() {
        fun notice(day: String, minutes: Int = 0) = Parser.parseMandate("HDFC Bank: Upcoming mandate set for $day 12:00 AM ,your account will be debited with Rs 186.00towards Example Music for Autopay.kindly maintain sufficient Balance", at + minutes * 60_000L, "VM-HDFCBK-S")
        assertEquals(listOf("2026-01-02", 186.0, "Example Music", "scheduled"), notice("01/02/26").let { listOf(it?.nextDate, it?.amount, it?.merchant, it?.status) })
        assertEquals("2026-01-23", notice("01/23/26", 21 * 24 * 60)?.nextDate)
        val sbi = Parser.parseMandate("Dear UPI User, UPI AutoPay for Example Music debit of Rs.186.00 is scheduled on .02/01/26, 60ab12cd34ef56@example. Please ensure sufficient balance in your account. -SBI", at, "VM-SBIUPI-S")
        assertEquals(listOf("2026-01-02", 186.0, "Example Music"), listOf(sbi?.nextDate, sbi?.amount, sbi?.merchant))
    }

    @Test fun moreNamesTheBankWritesInItsOwnWay() {
        assertEquals("HILLVIEW ELECTRONIC", late("Spent Rs.7310 From HDFC Bank Card x4321 At ..HILLVIEW ELECTRONIC_ On 2026-01-01:17:32:47 Bal Rs.5120.4 Not You? Call 18000000000/SMS BLOCK DC 4321 to 7000000000", 0).counterparty)
        assertEquals("2ND 3RD LANE", late("Rs.312.45 spent on HDFC Bank Card x4321 at 2ND 3RD LANE,6-3-12A, on 2026-01-01:17:24:21 Avl bal: 5120.4.Not You? Call 18000000000 / SMS BLOCK DC 4321 to 7000000000", 0).counterparty)
        assertEquals("EXAMPLE PAYMENTS INDIA PRIVA", late("Received! INR 1.00 in HDFC Bank A/c xx4321 On 01-01-26 For IMPS -EXAMPLE PAYMENTS INDIA PRIVA- 600112345678 Avl bal INR 5,120.40", 0).counterparty)
        fun paid(n: String) = late("Sent Rs.471.00\nFrom HDFC Bank A/C *4321\nTo $n\nOn 01/01/26\nRef 600112345678", 0)
        assertEquals(listOf("Go Digit General Insuranc", "Insurance"), paid("Go Digit General Insuranc").let { listOf(it.counterparty, it.category) })
        assertEquals(listOf("Groceries", "Food", "Donation", "Groceries"), listOf("Geddit Convenience Private limited", "ANNA KI BANDI", "SRI KANYAKAPARAMESHWARI", "KANYAKAPARAMESHWARI KIRANA").map { paid(it).category })
    }

    @Test fun oneCardBillInAnAppDoesNotMakeAllOfThemOne() {
        assertEquals(true, Classifier.onlyThisOne("PhonePe", "Card bill"))
        assertEquals(false, Classifier.onlyThisOne("Google Pay", "Insurance"))
        assertEquals("a person you send money to follows", false, Classifier.onlyThisOne("ASHA KULKARNI", "Transfer"))
    }
}
