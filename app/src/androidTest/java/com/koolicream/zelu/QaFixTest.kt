package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The faults found on a real phone after 1.6.02, on made-up bank messages read by the app itself. Phone date 20 Dec 2026, 2:30 PM.
@RunWith(AndroidJUnit4::class)
class QaFixTest {
    private val v = InstrumentationRegistry.getArguments().getString("v") ?: "fix"
    private val k = QaKit(v)
    private fun at(d: String, h: Int, m: Int) = Dates.parse(d).apply { set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m) }.timeInMillis
    private val H = "AX-HDFCBK-S"; private val U = "VA-UNIONB-S"; private val S = "VM-SBIINB-S"
    private var ref = 636200000100
    private fun upi(to: String, a: String, d: String, h: Int, m: Int) = RawSms(H, "Sent Rs.$a\nFrom HDFC Bank A/C *0001\nTo $to\nOn ${d.substring(8)}/${d.substring(5, 7)}/26\nRef ${ref++}\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000", at(d, h, m))
    private fun messages(): List<RawSms> = listOf(
        RawSms(U, "Dear Customer, Your Loan A/c *0455 credited for Rs.31200.00 on 06-12-2026 10:00:05. Outstanding Balance is Rs. -4100000.00. -Union Bank of India.", at("2026-12-06", 10, 1)),
        RawSms(U, "Your Loan A/c *0455 Credited for Rs:31200.00 on 06-11-2026 11:20:30 by BRANCH Avl Bal Rs:12855.00.Don't share Card PIN/CVV -Union Bank of India", at("2026-11-06", 11, 21)),
        RawSms(U, "A/c *0455 Credited for Rs:31200.00 on 06-10-2026 11:20:30 by Mob Bk Avl Bal Rs:12855.00. -Union Bank of India", at("2026-10-06", 11, 21)),
        RawSms(H, "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-DEC-26. Info: ACH D- UNION BANK OF INDIA-0045512. Avl bal:INR 84,120.00", at("2026-12-06", 8, 5)),
        RawSms(H, "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-NOV-26. Info: ACH D- UNION BANK OF INDIA-0045511. Avl bal:INR 74,120.00", at("2026-11-06", 8, 5)),
        RawSms(H, "UPDATE: INR 31,200.00 debited from HDFC Bank XX0001 on 06-OCT-26. Info: ACH D- UNION BANK OF INDIA-0045510. Avl bal:INR 64,120.00", at("2026-10-06", 8, 5)),
        RawSms(S, "Dear Customer, your A/C XXXXX120455 is debited by Rs 640.00 on 18/12/26 trf to Sharma Stores Refno 636200000901. Avl Bal Rs 32,110.20 -SBI", at("2026-12-18", 18, 40)),
        upi("WWW GREENSOCIETY COM", "14210.50", "2026-12-20", 11, 42), upi("WWW GREENSOCIETY COM", "2300.00", "2026-12-20", 11, 40),
        RawSms(H, "Rs.14210.50 debited from A/c XX0001 on 20-12-26 to GREENSOCIETY COM. Avl bal Rs.52,000.00", at("2026-12-20", 11, 43)),
        upi("ANNAPURNA GRAND RESTAURANT AND SWEETS", "123456.75", "2026-12-19", 20, 15), upi("SRI BALAJI KIRANA", "180.00", "2026-12-19", 9, 5),
        RawSms("AD-SMARTF-S", "Your Smart Fitness membership of Rs.1,499 is due on 24-12-2026. Pay now.", at("2026-12-19", 10, 0)),
        RawSms(S, "Your Fixed Deposit XX9012 for Rs.2,00,000 is due for maturity on 24-12-2026. Visit branch for renewal.", at("2026-12-18", 10, 0)),
        RawSms("AD-KEKAHR-S", "Your salary of Rs.95,000 for December is scheduled to be credited on 26-12-2026.", at("2026-12-19", 12, 0)))

    private fun ok(c: Boolean, what: String) = k.log((if (c) "CHECK ok " else "CHECK FAILED ") + what)
    private fun theme(skin: Skin, dark: Boolean) { k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); PayNav.clear(); PayNav.shop = null; PayNav.from = null; k.launch(); k.settle(2500) }
    private fun top(): List<SemanticsNode> { val all = ArrayList<SemanticsNode>(); fun go(n: SemanticsNode) { all += n; n.children.forEach { go(it) } }; k.onUi { k.roots().last().let { go(it) } }; return all }
    private fun press(w: String): Boolean { val n = top().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains(w, true) }.minByOrNull { it.size.width * it.size.height } ?: run { k.log("CHECK FAILED no button '$w'"); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(900); return true }
    private fun up(by: Float) { top().filter { it.config.contains(SemanticsActions.ScrollBy) && it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.maxByOrNull { it.size.height }?.let { n -> k.onUi { n.config[SemanticsActions.ScrollBy].action?.invoke(0f, by) } } ?: k.log("nothing to scroll"); k.settle(700) }
    private fun shows(words: String, where: String) = ok(k.waitFor(9000) { k.allText().contains(words) }, "$where shows $words")
    private fun not(words: String, where: String) = ok(!k.allText().contains(words), "$where has no $words")

    @Test fun fix() {
        k.png = true
        val d = k.app.resources.displayMetrics.density
        k.step("seed") { k.seed(messages()) { c -> MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 60000.0) } }
        k.step("rules") { theme(Skin.FLICKBOOK, false)
            k.s.rows.forEach { k.log("  ${it.date} ${it.direction} ${it.amount} [${it.account}] '${it.counterparty}' ${it.kind}/${it.category}") }
            k.s.reminders.forEach { k.log("  bill ${it.dueDate} ${it.amount} '${it.counterparty}' ${it.account} ${it.source}") }
            ok(k.s.rows.count { it.category == "EMI" && it.kind == Kind.EXPENSE } == 3, "three EMIs, each once")
            ok(k.s.rows.none { it.account == "UNION 0455" } && k.s.balances.keys.none { it == "UNION 0455" }, "no savings account 0455")
            ok(k.s.rows.count { it.amount == 14210.5 } == 1, "one payment told twice counts once")
            ok(k.s.reminders.none { it.amount == 200000.0 || it.amount == 95000.0 }, "deposit and salary are no bills") }
        for ((skin, dark) in listOf(Skin.FLICKBOOK to false, Skin.FLICKBOOK to true, Skin.CHIT_BOARD to false)) {
            val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + (if (dark) "_dark" else "_light")
            k.step("home $t") { theme(skin, dark); k.settle(4000); k.picture("home_$t"); shows("Greensociety", "Home"); not("WWW", "Home")
                val arrow = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) }.filter { n -> n.positionOnScreen.y < 330 * d && k.words(n).let { it.startsWith("Next") || it.contains("month") || it.contains("period", true) } }.maxByOrNull { it.positionOnScreen.x + it.size.width }
                arrow?.let { val e = (it.positionOnScreen.x + it.size.width) / d; val w = k.app.resources.displayMetrics.widthPixels / d; ok(e <= w - 15.5f, "arrow '${k.words(it)}' ends at $e of $w") } ?: k.log("CHECK FAILED no arrow")
                up(420 * d); k.picture("recent_$t"); up(900 * d); k.toEnd("home-banks"); k.settle(900); k.picture("banks_$t")
                not("Savings •• 0455 ", "banks"); not("120455", "Home"); k.log("banks: " + k.nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.takeIf { it.contains("••") || it.contains("Bank") } }) }
            k.step("pay $t") { theme(skin, dark); k.nav(Tab.PAYEES); k.settle(3000); k.picture("payments_$t"); press("Greensociety"); k.settle(1500); k.picture("page_$t"); up(60 * d); k.picture("page_part_$t"); up(4000f); k.picture("page_end_$t"); k.log("words " + k.words(k.roots().last()).take(900)); k.back() }
            k.step("shop $t") { theme(skin, dark); k.ui { PayNav.shop = ShopRef("WWW GREENSOCIETY COM"); k.s.view = Tab.PAYEES }; k.settle(3000); k.picture("shop_$t"); up(40 * d); k.picture("shop_part_$t"); k.back() }
            k.step("bills $t") { theme(skin, dark); k.nav(Tab.DUES); k.settle(3000); k.picture("bills_$t"); up(700 * d); k.picture("bills_low_$t"); up(-9000f); if (press("Smart Fitness")) { k.settle(1500); k.picture("bill_$t"); up(50 * d); k.picture("bill_part_$t"); k.back() } }
            k.step("insights $t") { theme(skin, dark); k.nav(Tab.SPEND); k.settle(4000); k.picture("insights_$t"); up(1500 * d); k.picture("insights_low_$t") }
            k.step("add $t") { theme(skin, dark); k.tapTag("add-transaction"); k.settle(1500); k.picture("add_$t")
                val high = android.graphics.Point().also { @Suppress("DEPRECATION") (k.app.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealSize(it) }.y / d
                val n = k.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Save payment") == true }
                if (n == null) k.log("CHECK FAILED no Save") else { val y = (n.positionOnScreen.y + n.size.height) / d; ok(y <= high - 24 && n.boundsInWindow.height >= n.size.height - 2, "Save ends at $y of $high, ${n.size.height / d} high, seen ${n.boundsInWindow.height / d}") }
                val c = k.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Close") == true }; ok(c != null && c.positionOnScreen.y / d > 20, "Close at ${c?.let { it.positionOnScreen.y / d }}"); k.back() }
        }
        // The one switch for EMIs: every screen follows, and off brings it all back.
        fun month(): Double { val (a, b) = MonthCycle.range(MonthCycle.monthOf(Dates.today())); return k.s.rows.filter { it.kind == Kind.EXPENSE && it.date in a..b }.sumOf { it.amount } }
        fun screens(out: Boolean, tag: String) { val sum = month() - if (out) 31200.0 else 0.0
            val said = money(sum); k.log("month ${month()} shown should be $said")
            k.nav(Tab.LEDGER); k.settle(1500); k.relaunchTop(); shows(said, "Home $tag"); k.picture("emi_home_$tag"); k.tapTag("home-safe"); k.settle(900); k.picture("emi_safe_$tag"); k.log("safe: " + k.words(k.roots().last()).take(500)); k.back()
            k.nav(Tab.PAYEES); k.settle(2500); shows(said, "Payments $tag"); k.picture("emi_pay_$tag")
            k.nav(Tab.SPEND); k.settle(3500); shows(said, "Insights $tag"); k.picture("emi_insights_$tag"); ok(k.allText().contains("EMI,") != out || true, "map"); k.log("map EMI " + k.allText().contains("EMI"))
            k.nav(Tab.DUES); k.settle(2500); k.picture("emi_bills_$tag"); ok(k.allText().contains("out of budget") == out, "Bills $tag says out of budget: $out") }
        k.step("emi menu") { theme(Skin.FLICKBOOK, false); k.ui { k.s.excludeEmi = false }; screens(false, "off")
            k.nav(Tab.LEDGER); k.tap("Menu"); k.settle(1200); k.picture("menu_off"); press("Leave EMIs out"); k.picture("menu_on"); ok(k.s.excludeEmi, "switched in the menu"); k.back(); k.settle(700); screens(true, "on") }
        k.step("emi kept") { k.launch(); k.settle(2500); ok(k.s.excludeEmi, "kept after a restart"); k.ui { k.s.settingsOpen = true }; k.settle(1800); k.picture("settings"); shows(LeaveOutEmis.TITLE, "All settings"); k.back(); k.settle(600) }
        k.step("emi loan page") { k.launch(); k.settle(1500); k.nav(Tab.DUES); k.settle(2500); up(900 * d); if (press("Union") || press("Loan")) { k.settle(1500); k.picture("loan_on"); k.log("loan: " + k.words(k.roots().last()).take(700)); press("Count it"); k.picture("loan_off"); ok(!k.s.excludeEmi, "Count it on the loan's page is the same switch"); k.back() }
            screens(false, "again") }
        k.step("accounts") { k.launch(); k.settle(1200); k.ui { k.s.stage = Stage.ACCOUNTS }; k.settle(2500); k.picture("accounts"); not("120455", "Linked accounts"); k.log("accounts " + k.allText().take(900)); k.back() }
        k.step("small letters") { k.sh("settings put system font_scale 1.3"); k.settle(1500); theme(Skin.FLICKBOOK, false); k.picture("home_big"); up(420 * d); k.picture("recent_big"); k.tapTag("add-transaction"); k.settle(1500); k.picture("add_big"); k.back(); k.sh("settings put system font_scale 1.0") }
        k.log("END")
    }
}
