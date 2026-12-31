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
}
