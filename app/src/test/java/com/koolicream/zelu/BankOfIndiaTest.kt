package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Bank of India's loan EMI, as two messages from VM-BOIIND-T, and its quarterly SMS fee.
class BankOfIndiaTest {
    private val src = "VM-BOIIND-T"
    private val day = 1793750400000L   // early November 2026

    private val emiOut = "BOI -  Rs 25535.00 Debited(TRF) Loan Rec/1375110000081/MIRJA A in your Ac XX9223 on 02-11-2026. .Avl BalRs 10968.52."
    private val emiIn = "BOI -  Rs 25535.00 Credited(TRF)Loan Coll. From431310110019223 in your Ac XX0081 on 02-11-2026. .Avl Bal-1738533.00."
    private val smsFee = "BOI -  Rs 23.60 Debited(TRF) SMSChrgsOCT-DEC25 GST 101 CUST in your Ac XX9223 on 04-11-2026. .Avl BalRs 911.52."

    private fun read(body: String): Pair<Txn, Classifier.Result> {
        val t = Parser.parseSms(body, day, src)
        assertNotNull("Should be read: $body", t)
        return t!! to Classifier.classify(t, emptyList())
    }

    @Test fun theEmiLeavingSavingsIsNamedAfterTheLoan() {
        val (t, c) = read(emiOut)
        assertEquals(Dir.DEBIT, t.direction)
        assertEquals(25535.0, t.amount, 0.001)
        assertEquals("BOI 9223", t.account)
        assertEquals("BOI Loan 0081", t.counterparty)
        assertEquals(Kind.EXPENSE to "EMI", c.kind to c.category)
        assertEquals(10968.52, Parser.balanceFromTxn(emiOut)!!, 0.001)
    }

    @Test fun theLoanAccountCollectingTheEmiIsNotIncome() {
        // Once read as ₹25,535 of income, and its "Bal-1738533.00" (what is left of the loan) as ₹17 lakh in an account.
        val (t, c) = read(emiIn)
        assertEquals(Dir.DEBIT, t.direction)
        assertEquals("BOI Loan 0081", t.account)
        assertEquals("BOI Loan 0081", t.counterparty)
        assertEquals("EMI", c.category)
        assertTrue("its balance is the loan's, never an account's", Parser.isLoanAccountText(emiIn))
    }

    @Test fun bothMessagesAreOneEmiOnTheSavingsAccount() {
        fun row(body: String, id: String): Row {
            val (t, c) = read(body)
            return Row(id, t.date, t.paise, t.direction, t.counterparty, t.ref, t.raw, t.source, t.account, c.kind, c.category)
        }
        // Whichever arrives first, the EMI counts once, on the account the money left.
        for (order in listOf(listOf(row(emiIn, "in"), row(emiOut, "out")), listOf(row(emiOut, "out"), row(emiIn, "in")))) {
            val kept = Reconcile.dedupBillers(order)
            assertEquals(listOf("out"), kept.map { it.id })
        }
    }

    @Test fun theQuarterlySmsFeeIsABankCharge() {
        val (t, c) = read(smsFee)
        assertEquals(23.6, t.amount, 0.001)
        assertEquals("BOI 9223", t.account)
        assertEquals("SMS charges", t.counterparty)
        assertEquals(Kind.EXPENSE to "Bank charges", c.kind to c.category)
    }
}
