package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The credit cards on top of Bills, on made-up cards and amounts, on 20 Dec 2026.
@RunWith(AndroidJUnit4::class)
class QaCardsTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "cards"; private val part = args.getString("mode") ?: "look"
    private val H = "HDFC CC 1291"; private val S = "SBI CC 5544"; private val I = "ICICI CC 7003"; private val A = "AXIS CC 4455"; private val B = "HDFC 8352"
    private fun ms(d: String) = Dates.parse(d).timeInMillis + 40_000_000L
    private var n = 0
    private fun row(date: String, who: String, cat: String, a: Double, acc: String, kind: Kind = Kind.EXPENSE, dir: Dir = Dir.DEBIT) = Row("qc" + (n++), date, paiseOf(a), dir, who, null, "Paid by card", "sms", acc, kind, cat, ms(date))
    private fun st(acc: String, due: String, a: Double, min: Double) = Reminder("$acc-$due", due, a, min, null, acc, false, "Statement", "S")

    private fun fill(c: android.content.Context, which: String) {
        n = 0; val now = ms("2026-12-19")
        val h = listOf(row("2026-12-02", "Lifestyle", "Shopping", 5240.0, H), row("2026-12-09", "Amazon", "Shopping", 2649.0, H), row("2026-12-11", "Zomato", "Food", 890.0, H), row("2026-12-13", "Swiggy", "Food", 1460.0, H), row("2026-12-14", "Uber", "Transport", 680.0, H),
            row("2026-12-15", "Apollo", "Health", 1120.0, H), row("2026-12-16", "Netflix", "Subscriptions", 649.0, H), row("2026-12-17", "BookMyShow", "Entertainment", 751.0, H), row("2026-11-10", "Croma", "Shopping", 17000.0, H), row("2026-10-10", "Croma", "Shopping", 19000.0, H))
        val sb = listOf(row("2026-12-12", "Decathlon", "Shopping", 2180.0, S), row("2026-12-17", "Petrol pump", "Fuel", 1460.0, S)); val ic = listOf(row("2026-12-05", "Myntra", "Shopping", 3400.0, I), row("2026-12-06", "Dominos", "Food", 1890.0, I))
        val ax = listOf(row("2026-11-20", "Ikea", "Shopping", 900.0, A)); val bank = listOf(row("2026-12-01", "Rent", "Bills", 15000.0, B), row("2026-12-03", "Milk", "Groceries", 600.0, B), row("2026-11-30", "Salary", "Salary", 90000.0, B, Kind.INCOME, Dir.CREDIT))
        Storage.addManualReminder(c, "Gym membership", 1500.0, "2026-12-24", true); Thread.sleep(3); Storage.addManualReminder(c, "House help", 4000.0, "2026-12-28", true)
        when (which) {
            "none" -> Storage.saveRows(c, bank)
            "one" -> { Storage.saveRows(c, bank + ic); Storage.saveReminders(c, listOf(st(I, "2026-12-27", 4320.0, 200.0))) }
            else -> { Storage.saveRows(c, bank + h + sb + ic + ax); Storage.saveReminders(c, listOf(st(H, "2026-12-23", 18240.0, 910.0), st(I, "2026-12-27", 4320.0, 200.0), st(S, "2027-01-05", 3980.0, 200.0)))
                Storage.saveLimits(c, mapOf("$H#total" to (100000.0 to now), H to (81760.0 to now), I to (123456.0 to now))) }
        }
        Storage.saveBalances(c, emptyMap(), mapOf(B to (62480.0 to now))); Storage.confirmShownAccounts(c)
    }

    private lateinit var k: QaKit
    private val den get() = k.app.resources.displayMetrics.density
    private fun node(tag: String) = k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun hit(w: String): Boolean { val n = k.nodes().lastOrNull { it.config.contains(SemanticsActions.OnClick) && k.words(it).split(" | ").distinct().joinToString(" ").equals(w, true) } ?: run { k.log("FAILED nothing called '$w': " + k.nodes().filter { it.config.contains(SemanticsActions.OnClick) }.map { k.words(it).take(30) }.takeLast(18)); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(250); return true }
    /** A round button under the cards: the bills below have a "Paid" of their own. */
    private fun round(w: String): Boolean { val a = deck().positionOnScreen.y; val b = node("card-spent")!!.positionOnScreen.y
        val n = k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.positionOnScreen.y in a..b && k.words(it).split(" | ").distinct().joinToString(" ") == w } ?: run { k.log("FAILED no round button '$w'"); return false }
        k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(250); return true }
    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "CHECK ok " else "FAILED ") + what + " " + more)
    private fun deck() = node("card-deck")!!
    private fun said() = deck().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: ""
    private fun front(want: String, what: String) { k.waitFor(4000) { said().contains(want) }; k.settle(700); ok(what, said().contains(want), said() + " / " + deck().config.getOrNull(SemanticsProperties.StateDescription)) }
    private fun at(): Float = k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }.filter { it.maxValue() > 0 }.maxOfOrNull { it.value() } ?: 0f
    /** One finger on the deck, moved by (dx, dy) parts of the screen. */
    private fun finger(dx: Float, dy: Float, stop: Boolean = false, held: () -> Unit = {}) { val d = deck(); val W = k.app.resources.displayMetrics.widthPixels
        val x = d.positionOnScreen.x + d.size.width * (if (dx < 0) 0.8f else if (dx > 0) 0.2f else 0.5f); val y = d.positionOnScreen.y + d.size.height * 0.6f
        val t0 = android.os.SystemClock.uptimeMillis(); fun send(a: Int, px: Float, py: Float) { val e = android.view.MotionEvent.obtain(t0, android.os.SystemClock.uptimeMillis(), a, px, py, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }; k.inst.uiAutomation.injectInputEvent(e, true); e.recycle() }
        send(0, x, y); for (i in 1..14) { Thread.sleep(16); send(2, x + dx * W * i / 14, y + dy * W * i / 14) }
        if (stop) { Thread.sleep(350); send(2, x + dx * W, y + dy * W); held(); Thread.sleep(60) }; send(1, x + dx * W, y + dy * W) }
    private fun panel() = node("card-spent")?.let { k.words(it) } ?: "no panel"
    private fun left() = k.nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text } }.filter { it.contains("bills left") || it.contains("bill left") || it.startsWith("Left to pay") }.toString()
    private fun page(name: String, pages: Int) = k.shot(name, pages)

    @Test fun cards() {
        k = QaKit(v); k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} text ${k.app.resources.configuration.fontScale} sdk ${android.os.Build.VERSION.SDK_INT}")
        fun seed(which: String) { k.seed(emptyList()) { c -> fill(c, which) } }
        fun fresh(skin: Skin = Skin.FLICKBOOK, dark: Boolean = false, card: String? = null, keep: Boolean = false) {
            k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit(); if (!keep) k.prefs("zelu_card_limits").edit().clear().commit()
            k.ui { BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null; BillsUi.card = card; CardsFace.last = null }; k.launch(); k.settle(900); k.nav(Tab.DUES); k.waitFor(8000) { k.has("bills") }; k.settle(1600) }
        k.step("seed") { seed("all") }
        if (part == "look") {
            for ((skin, dark) in Skin.entries.flatMap { listOf(it to false, it to true) }) { val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
                k.step("bills $t") { fresh(skin, dark); k.log("DECK " + said()); k.log("PANEL " + panel()); page("top_$t", 5) }
                k.step("held $t") { fresh(skin, dark); finger(-0.42f, 0f, true) { k.picture("held_$t") }; front("ICICI", "swiped on"); page("second_$t", 2); k.relaunchTop(); finger(0.42f, 0f, true) { k.picture("heldback_$t") }; front("HDFC", "swiped back") }
                k.step("limit $t") { fresh(skin, dark); round("Set limit"); k.settle(900); k.shot("sheet_$t"); hit("Save limit"); k.settle(1500); k.shot("limited_$t"); k.settle(4000); k.scroll(260 * den); k.settle(500); k.shot("limited2_$t"); k.log("PANEL " + panel()) }
                k.step("no bill $t") { fresh(skin, dark, A); front("Axis", "a card without a bill"); page("nobill_$t", 2); k.relaunchTop(); round("Details"); k.settle(1500); k.shot("nobill_page_$t"); k.back() }
                k.step("details $t") { fresh(skin, dark); round("Details"); k.settle(1500); k.shot("details_$t"); k.back(); k.settle(900); front("HDFC", "back from the page") }
            }
            k.step("next month's bill") { fresh(card = S); front("SBI", "January's bill"); page("january_bill", 1); round("Details"); k.settle(1500); k.shot("january_page"); k.log("PAGE " + k.allText().take(300)); k.back() }
            k.step("hidden") { fresh(); k.ui { Privacy.setBalance(k.app, true) }; k.settle(900); page("hidden", 3); val t = k.allText(); ok("no amount shown while hidden", !Regex("₹[0-9]").containsMatchIn(panel() + said()), panel()); round("Details"); k.settle(1200); k.shot("hidden_page"); k.back(); k.ui { Privacy.setBalance(k.app, false) } }
            k.step("other months") { fresh(); k.tap("Next month"); k.settle(2500); page("in_january", 3); front("HDFC", "cards stay in January"); ok("still December's spending", panel().contains("Spent in December"), panel().take(60)) }
            k.step("seed one") { seed("one") }; k.step("one") { fresh(); page("one", 3); finger(-0.5f, 0f); k.settle(800); front("ICICI", "one card stays"); ok("no dots, one card", !k.words(node("cards")!!).contains("Credit cards")) }
            k.step("seed none") { seed("none") }; k.step("none") { fresh(); ok("no cards, no section", node("cards") == null && node("card-deck") == null); page("none", 2) }
        }
        if (part == "open") {
            val names = listOf("HDFC", "ICICI", "SBI", "Axis"); val ids = listOf("$H-2026-12-23", "$I-2026-12-27", "$S-2027-01-05", CARD_PAGE + A)
            fun touchAt(fromTop: Float) { val d = deck(); k.press(d.positionOnScreen.x + d.size.width / 2f, d.positionOnScreen.y + (if (fromTop < 0) d.size.height / 2f else fromTop * den)) }
            fun opened(what: String, i: Int, pic: Boolean = false) { k.settle(1500); val o = BillsUi.open?.id; ok(what, o == ids[i], "opened $o, wanted ${ids[i]}"); if (pic) k.shot("open_" + names[i]); k.back(); k.settle(1000); if (BillsUi.open != null) { k.ui { BillsUi.open = null }; k.settle(600) } }
            k.step("swiped and tapped") { fresh(); for (i in 0..3) { if (i > 0) { finger(-0.5f, 0f); front(names[i], "swiped on") }; touchAt(-1f); opened("tap on ${names[i]}", i, true); round("Details"); opened("Details of ${names[i]}", i) }
                finger(0.5f, 0f); front("SBI", "swiped back"); touchAt(-1f); opened("tap after swiping back", 2) }
            k.step("edges") { fresh(); k.shot("edges"); touchAt(15f); opened("the edge right behind", 1); front("ICICI", "it is in front now"); touchAt(5f); opened("the furthest edge", 3); k.shot("edges_after") }
            k.step("reader opens") { fresh(); for (i in 1..3) { k.onUi { deck().config[SemanticsActions.CustomActions].first { it.label == "Next card" }.action() }; k.settle(700); k.onUi { deck().config[SemanticsActions.OnClick].action?.invoke() }; opened("TalkBack opens ${names[i]}", i) } }
            k.step("limit on its own card") { fresh(); finger(-0.5f, 0f); front("ICICI", "swiped"); round("Set limit"); k.settle(900); hit("Save limit"); k.settle(1200); ok("only ICICI has a limit", k.prefs("zelu_card_limits").all.keys == setOf(I), k.prefs("zelu_card_limits").all) }
            k.step("paid on its own card") { fresh(); finger(-0.5f, 0f); front("ICICI", "swiped"); round("Paid"); k.settle(3500); val st = Storage.loadReminderState(k.app); ok("only ICICI is paid", st["${ids[1]}"] == true && st[ids[0]] != true && st[ids[2]] != true, st); k.shot("paid_icici") }
            k.step("reminder on its own card") { fresh(); finger(-0.5f, 0f); finger(-0.5f, 0f); front("SBI", "swiped twice"); val b = BillNotes.load(k.app).remind; round("Reminder"); k.settle(900); val now = BillNotes.load(k.app).remind; ok("only SBI's reminder", (now.entries - b.entries).map { it.key }.let { it.size == 1 && it[0].contains("5544") }, "$b to $now") }
        }
        if (part == "acts") {
            k.step("short pull") { fresh(); finger(-0.12f, 0f, true); front("HDFC", "a short pull goes back"); finger(0.12f, 0f, true); front("HDFC", "a short pull right goes back") }
            k.step("flick") { fresh(); finger(-0.3f, 0f); front("ICICI", "a flick goes on"); finger(-0.5f, 0f); front("SBI", "and on"); finger(-0.5f, 0f); front("Axis", "and on"); finger(-0.5f, 0f); front("HDFC", "round to the first"); finger(0.5f, 0f); front("Axis", "back round to the last") }
            k.step("page scrolls") { fresh(); val a = at(); finger(0f, -0.5f, true); k.settle(700); val b = at(); ok("a finger on the cards scrolls the page", b > a + 100, "$a to $b"); ok("and turns no card", said().contains("HDFC")); k.relaunchTop(); val c = at(); finger(-0.1f, -0.5f, true); k.settle(700); ok("a slanted one scrolls too", at() > c + 60, "$c to ${at()}"); ok("and turns no card", said().contains("HDFC")); k.relaunchTop() }
            k.step("two quick ones") { fresh(); finger(-0.5f, 0f); finger(-0.5f, 0f); k.settle(1500); ok("two quick ones", said().contains("SBI"), said()); k.shot("two_quick"); for (i in 1..5) { finger(-0.5f, 0f); finger(0.5f, 0f); k.settle(1500); ok("there and back $i", said().contains("SBI"), said()) }; k.shot("there_back") }
            k.step("reader") { fresh(); fun act(w: String) { val a = deck().config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == w } ?: run { k.log("FAILED no action $w"); return }; k.onUi { a.action() } }; act("Next card"); front("ICICI", "TalkBack's Next card"); act("Previous card"); front("HDFC", "TalkBack's Previous card") }
            k.step("tap") { fresh(); val d = deck(); k.press(d.positionOnScreen.x + d.size.width / 2f, d.positionOnScreen.y + d.size.height / 2f); k.settle(1600); k.shot("tapped"); ok("a tap opens the card's page", BillsUi.open != null, BillsUi.open?.id); k.back(); k.settle(900) }
            k.step("paid") { fresh(); k.log("BEFORE " + left()); round("Paid"); for (i in 1..6) k.picture("paying_%02d".format(i), 540); k.settle(2500); k.log("PAID " + left() + " " + said()); front("HDFC", "the card stays in front once paid"); ok("and says so", said().contains("paid"), said()); ok("the bill is marked paid", Storage.loadReminderState(k.app)["$H-2026-12-23"] == true, k.s.reminderState); k.shot("paid", 4); k.relaunchTop() }
            k.step("paid stays") { fresh(card = H); k.log("AGAIN " + said() + left()); ok("Paid is gone from its buttons", k.nodes().none { it.config.contains(SemanticsActions.OnClick) && k.words(it).split(" | ").distinct().joinToString(" ") == "Paid" && it.positionOnScreen.y > deck().positionOnScreen.y && it.positionOnScreen.y < node("card-spent")!!.positionOnScreen.y }); k.ui { k.s.markReminder("$H-2026-12-23", false) }; k.settle(900) }
            k.step("paid undone") { fresh(); val b = left(); round("Paid"); k.settle(700); val y0 = at(); k.tap("Undo"); k.settle(2000); ok("the page stays at the card", kotlin.math.abs(at() - y0) < 20f, "$y0 to ${at()}"); ok("Undo brings the bill back", Storage.loadReminderState(k.app)["$H-2026-12-23"] != true && said().contains("18,240") && left() == b, said() + left()) }
            k.step("next month paid") { fresh(card = S); k.log("BEFORE " + left()); round("Paid"); k.settle(1500); k.shot("january_paid"); k.log("AFTER " + said() + left()); ok("the card says January's is paid", said().contains("SBI") && said().contains("3,980 paid"), said()); ok("January's bill is marked", Storage.loadReminderState(k.app)["$S-2027-01-05"] == true); k.tap("Undo"); k.settle(1800); ok("and unmarked", Storage.loadReminderState(k.app)["$S-2027-01-05"] != true, said()) }
            k.step("remind") { fresh(); fun on() = WalletPrefs.get(k.app, H).remind
                k.log("REMIND starts ${on()}"); round("Reminder"); k.settle(900); k.shot("remind_off"); ok("reminder off", !on()); round("Remind me"); k.settle(900); k.shot("remind_on"); ok("reminder on", on()) }
            k.step("limit") { fresh(); k.nav(Tab.LEDGER); k.settle(1500); fun home() = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == "home" }.joinToString { k.words(it) }.take(400)
                val before = home(); k.log("HOME " + before.take(200)); k.nav(Tab.DUES); k.settle(1500)
                round("Set limit"); k.settle(900); val s = node("limit-slider")!!; val y = s.positionOnScreen.y + s.size.height / 2f; k.log("SUM " + node("limit-sum")?.let { k.words(it) }); k.swipe(s.positionOnScreen.x + s.size.width * 0.5f, s.positionOnScreen.x + s.size.width * 0.2f, y, false); k.settle(600); k.log("SUM after a slide " + node("limit-sum")?.let { k.words(it) }); k.shot("slid")
                val chips = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).startsWith("₹") && it.positionOnScreen.y > y }.map { k.words(it) }; k.log("CHIPS $chips"); chips.firstOrNull()?.let { hit(it.split(" | ").distinct().joinToString(" ")) }; k.settle(500); k.shot("chip"); hit("Save limit"); k.settle(1600); k.shot("over"); k.log("PANEL " + panel())
                k.tap("Undo"); k.settle(900); ok("Undo takes the limit off", !panel().contains("Your limit"), panel().take(80)); round("Set limit"); k.settle(700); hit("Save limit"); k.settle(900); ok("a limit shows", panel().contains("Your limit"), panel()); fresh(keep = true); ok("and stays after a restart", panel().contains("Your limit"))
                k.nav(Tab.LEDGER); k.settle(1500); ok("Home is unchanged by it", home() == before, home().take(200)); k.nav(Tab.DUES); k.settle(1500); round("Limit"); k.settle(900); k.shot("sheet_again"); hit("Remove limit"); k.settle(900); ok("Remove takes it off", !panel().contains("Your limit"), panel().take(80)) }
            k.step("more") { fresh(); k.scroll(300 * den); k.settle(500); k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.config[SemanticsActions.OnClick].label == "Show them" }?.let { n -> k.onUi { n.config[SemanticsActions.OnClick].action?.invoke() } } ?: k.log("FAILED no more row"); k.settle(700); k.shot("more"); hit("Show less"); k.settle(500) }
            k.step("back again") { fresh(); finger(-0.5f, 0f); front("ICICI", "on"); k.nav(Tab.LEDGER); k.settle(1000); k.nav(Tab.DUES); k.settle(1200); front("ICICI", "the same card is in front when you come back") }
            k.step("still") { k.sh("settings put global animator_duration_scale 0"); k.settle(500); fresh(); finger(-0.5f, 0f); k.settle(250); k.shot("still"); front("ICICI", "with motion off the card just changes"); k.sh("settings put global animator_duration_scale 1"); k.settle(500) }
            k.step("moves") { fresh(); k.sh("settings put global animator_duration_scale 5"); k.settle(400); finger(-0.5f, 0f); k.burst("move", 14); k.sh("settings put global animator_duration_scale 1"); k.settle(1500) }
        }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
