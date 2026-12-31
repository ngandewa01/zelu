package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The loans' account cards in Bills, on made-up messages, on 20 Dec 2026.
@RunWith(AndroidJUnit4::class)
class QaLoansTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "loans"; private lateinit var k: QaKit
    private val H = "AX-HDFCBK-S"; private val U = "VA-UNIONB-S"
    private fun at(d: String, h: Int) = Dates.parse(d).timeInMillis + h * 3_600_000L
    private fun dm(d: String) = d.substring(8) + "-" + d.substring(5, 7) + "-" + d.take(4)
    private val home = listOf("2026-10-06", "2026-11-06", "2026-12-06").flatMap { d -> listOf(
        RawSms(H, "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on ${dm(d)}. Info: ACH D- UNION BANK OF INDIA-UBIN0000455${d.substring(5, 7)}2277. Avl bal:INR 84,120.00", at(d, 14)),
        RawSms(H, "PAYMENT ALERT! INR 31200.00 deducted from HDFC Bank A/C No 0001 towards UNION BANK OF INDIA UMRN: HDFC7021408260011223", at(d, 16)),
        RawSms(U, "Your Loan A/c *0455 Credited for Rs:31200.00 on ${dm(d)} 14:42:30 by BRANCH Avl Bal Rs:12855.00. -Union Bank of India", at(d, 15))) }
    private val saison = listOf("2026-10-05", "2026-11-05", "2026-12-05").flatMap { d -> listOf(
        RawSms("VM-SAISON-S", "Your Payment of Loan EMI for Rs. 7450 for Loan Account XXXXXX1234 has been received. Team Asha Saison", at(d, 11)),
        RawSms(H, "PAYMENT ALERT! INR 7450.00 deducted from HDFC Bank A/C No 0001 towards ASHA SAISON FINANCE INDIA P UMRN: HDFC7021408260099887", at(d, 14))) }
    private val soon = listOf("2026-10-22", "2026-11-22").map { d -> RawSms(H, "UPDATE: INR 12,450.00 debited from HDFC Bank XX0001 on ${dm(d)}. Info: ACH D- BAJAJ FINANCE LTD-BF00001122${d.substring(5, 7)}. Avl bal:INR 54,120.00", at(d, 9)) }
    private val late = listOf("2026-10-14", "2026-11-14").map { d -> RawSms(H, "UPDATE: INR 5,300.00 debited from HDFC Bank XX0001 on ${dm(d)}. Info: ACH D- KAVERI FINCORP-KF00001122${d.substring(5, 7)}. Avl bal:INR 54,120.00", at(d, 9)) }
    private val interest = listOf("2026-10-30", "2026-11-30").map { d -> RawSms("VM-SBIINB-S", "Your Loan A/c *4481 Debited for Rs:9990.00 on ${dm(d)} 23:10:11 by INT Avl Bal Rs:12855.00 -SBI", at(d, 23)) }
    private val food = listOf(RawSms(H, "Sent Rs.480.00 From HDFC Bank A/C *0001 To ZOMATO On 18/12/26 Ref 636200000111 Not You? Call 18002586161", at("2026-12-18", 20)), RawSms(H, "Txn Rs.166.96 On HDFC Bank Card 4821 At Burge by UPI 635212345679 On 19-12 Not You? Call 18000000000", at("2026-12-19", 20)),
        RawSms(H, "Txn Rs.1744.55 On HDFC Bank Card 4821 At Kaluram by UPI 635212345680 On 19-12 Not You? Call 18000000000", at("2026-12-19", 21)))
    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "CHECK ok " else "FAILED ") + what + " " + more)
    private fun cards() = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "loan-card" }.map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "" }
    private fun fresh(msgs: List<RawSms>, dark: Boolean = false, out: Boolean = false, hide: Boolean = false) {
        k.seed(msgs, dark); k.ui { BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null; CardsFace.last = null; LoansFace.last = null }
        k.launch(); k.settle(900); k.onUi { k.s.excludeEmi = out }; if (hide) k.tap("Hide amounts"); k.nav(Tab.DUES); k.waitFor(9000) { k.has("bills") }; k.settle(1800); k.scrollHome() }
    private fun next() { k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "loan-row" }?.let { n -> val y = n.positionOnScreen.y + n.size.height / 2; val W = k.app.resources.displayMetrics.widthPixels; k.swipe(W * .85f, W * .2f, y, false) }; k.settle(900) }
    private fun emis() = Storage.loadRows(k.app).filter { it.category == "EMI" && it.kind == Kind.EXPENSE && it.date.startsWith("2026-12") }

    @Test fun loans() { k = QaKit(v)
        k.step("one") { fresh(home + food); ok("one card", cards().size == 1, cards()); ok("one EMI in December", emis().size == 1, emis().map { "${it.counterparty} ${it.amount} ${it.account}" }); k.shot("one", 2) }
        k.step("one dark") { fresh(home + food, dark = true); k.shot("one_dark") }
        k.step("page") { k.tapTag("loan-card"); k.settle(1600); ok("the loan's page opens", k.has("bill-page")); k.shot("page", 2); k.back(); k.settle(900); ok("and closes", !k.has("bill-page")) }
        k.step("many") { fresh(home + saison + soon + late + interest + food); k.log("LOANS " + LoansFace.last?.loans?.joinToString(" ; ") { "${it.name} / ${it.sub} / ${it.emi} / ${it.now} / ${it.due} / ${it.seen}" })
            ok("five loans", LoansFace.last?.loans?.size == 5); ok("two EMIs in December", emis().size == 2, emis().map { "${it.counterparty} ${it.amount}" }); k.shot("many"); for (i in 2..5) { next(); k.shot("many_$i") } }
        k.step("many dark") { fresh(home + saison + soon + late + food, dark = true, out = true); k.shot("many_dark"); next(); k.shot("many_dark_2") }
        k.step("hidden") { fresh(home + saison + food, hide = true); ok("no EMI shows", cards().none { it.contains("₹") && Regex("₹[0-9]").containsMatchIn(it) }, cards()); k.shot("hidden") }
        k.step("no bill") { fresh(interest + food); ok("a loan known by its interest", cards().size == 1, cards()); k.tapTag("loan-card"); k.settle(1600); k.shot("nobill"); ok("its page opens", k.has("bill-page")); k.back(); k.settle(700) }
        k.step("closed") { fresh(late + food); ok("late", cards().singleOrNull()?.contains("Late") == true, cards()); k.tapTag("loan-card"); k.settle(1600); k.shot("late_page", 2); k.tap("This loan is paid off"); k.settle(2500); ok("it leaves", cards().isEmpty(), cards()); k.shot("closed"); k.tap("Undo"); k.settle(2500); ok("and Undo brings it back", cards().size == 1, cards()) }
        k.step("none") { fresh(food); ok("no section without a loan", !k.has("loans")); k.shot("none"); k.nav(Tab.PAYEES); k.settle(1200); k.shot("ask") }
        k.log("END") }
}
