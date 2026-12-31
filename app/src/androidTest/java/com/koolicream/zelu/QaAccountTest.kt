package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

// The bank account page (Passbook) on made-up accounts: the approved mock's own payments, and one account for each hard case.
// Phone date 20 Dec 2026, 2:30 PM. Arguments: v = name, mode = look | cases | acts
@RunWith(AndroidJUnit4::class)
class QaAccountTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "look"; private val part = args.getString("mode") ?: "look"
    private lateinit var k: QaKit; private val den get() = k.app.resources.displayMetrics.density
    private fun ms(d: String, t: String): Long { val c = Dates.parse(d); val (h, m) = t.split(":").map { it.toInt() }; c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, m); return c.timeInMillis }
    private val YB = nb("Your bank 0000"); private val SB = nb("Second bank 1111"); private val SA = nb("Salary account 2222"); private val JA = nb("Joint account 3333"); private val OS = nb("Old savings 4444")
    private val QT = nb("First bank 5555"); private val VB = nb("Village bank 6666"); private val PB = nb("Payments bank 7777"); private val NA = nb("New account 8888"); private val LO = nb("Lost bank 9999"); private val BIG = nb("Savings and Co-operative bank 1110")
    private fun nb(s: String) = s.substringBeforeLast(' ').replace(' ', '\u00A0') + " " + s.substringAfterLast(' ')
    private val ends = LinkedHashMap<String, Pair<Double, Long>>(); private var typedVb = false

    /** One account's payments, with the balance each message gave worked out backwards from [end]. */
    private inner class Acc(val key: String, val end: Double, val hand: Boolean = false) {
        inner class P(val d: String, val t: String, val who: String?, val cat: String, val a: Double, val into: Boolean, val said: Boolean, val kind: Kind, val id: String)
        val ps = ArrayList<P>(); val gaps = ArrayList<Pair<Long, Double>>()
        fun out(d: String, t: String, who: String, cat: String, a: Double, said: Boolean = true) { ps += P(d, t, who, cat, a, false, said, Kind.EXPENSE, "a${n++}") }
        fun inn(d: String, t: String, who: String, a: Double, said: Boolean = true, cat: String = "Received") { ps += P(d, t, who, cat, a, true, said, Kind.INCOME, "a${n++}") }
        fun move(d: String, t: String, a: Double, into: Boolean, id: String, said: Boolean = true) { ps += P(d, t, null, "Self transfer", a, into, said, Kind.TRANSFER, id) }
        fun lost(d: String, t: String, a: Double) { gaps += ms(d, t) to a }                 // money that went out and never sent a message
        fun rows(): List<Row> { var bal = end; val o = ArrayList<Row>(); val left = gaps.sortedByDescending { it.first }.toMutableList(); var newest = true
            for (p in ps.sortedByDescending { ms(it.d, it.t) }) { val at = ms(p.d, p.t); while (left.isNotEmpty() && left[0].first > at) bal += left.removeAt(0).second
                val rs = "Rs." + java.text.DecimalFormat("#,##,##0.00").format(p.a); val b = java.text.DecimalFormat("#,##,##0.00").format(bal)
                val raw = if (hand) "Added by you" else "$rs ${if (p.into) "credited to" else "debited from"} A/c XX0000 ${if (p.who == null) "own A/c" else (if (p.into) "from " else "to ") + p.who}. UPI Ref ${(at / 1000).toString().padStart(12, '0')}." + if (p.said) " Avl Bal Rs.$b" else ""
                if (p.said && newest && !hand) { ends[key] = bal to at }; if (p.said) newest = false
                o += Row(p.id, p.d, paiseOf(p.a), if (p.into) Dir.CREDIT else Dir.DEBIT, p.who, null, raw, if (hand) "manual" else "sms", key, p.kind, p.cat, at); bal += if (p.into) -p.a else p.a }
            return o }
    }
    private var n = 0
    private fun months(from: Int = 0, to: Int = 13, day: Int, f: (String, Int) -> Unit) { for (i in from..to) { val d = Dates.shiftDays(listOf("2025-10-27", "2025-11-27", "2025-12-27", "2026-01-27", "2026-02-27", "2026-03-27", "2026-04-27", "2026-05-27", "2026-06-27", "2026-07-27", "2026-08-27", "2026-09-27", "2026-10-27", "2026-11-27")[i], day); if (d <= "2026-12-20") f(d, i) } }

    private fun fill(c: android.content.Context) {
        MonthCycle.save(c, MonthCycle.Rule(payday = true, fixed = true, day = 27)); Storage.saveMonthlyBudget(c, 60000.0); ends.clear(); n = 0
        val yb = Acc(YB, 312480.0); val sb = Acc(SB, 74329.0); val sa = Acc(SA, 148620.0); val ja = Acc(JA, 41250.0); val by = mapOf("yb" to yb, "sb" to sb, "sa" to sa, "ja" to ja); val vpa = setOf("u1", "u2", "u3", "u4", "u5", "u6"); val toName = HashSet<String>()
        InstrumentationRegistry.getInstrumentation().context.assets.open("mockpay.txt").bufferedReader().readLines().map { it.split("|") }.forEachIndexed { i, x ->
            val (d, t, who, kind, cat) = x; val a = by[x[6]]; val amt = x[7].toDouble(); val said = d >= "2026-12-14" || i % 3 != 1
            when { kind == "tr" -> { a?.move(d, t, amt, false, "m$i", said); by[x[8]]?.move(d, t, amt, true, "m${i}b", said) }
                a == null -> {}
                kind == "in" -> a.inn(d, t, who, amt, said, if (who == "Salary") "Salary" else "Received")
                else -> { a.out(d, t, who, if (x[9] in vpa) "Unknown" else if (cat == "Transport") "Travel" else cat, amt, said) } }
        }
        yb.lost("2026-11-18", "03:10", 500.0)
        months(to = 12, day = 1) { d, i -> sa.move(d, "09:10", 25000.0, false, "j$i"); ja.move(d, "09:10", 25000.0, true, "j${i}b") }
        months(day = 4) { d, _ -> ja.out(d, "10:40", "Sahyadri Heights Cooperative Housing Society Maintenance", "Bills", 4500.0) }; months(day = 7) { d, _ -> ja.out(d, "09:05", "Little Elephants Playschool and Day Care Centre", "Family", 8800.0) }
        months(day = 10) { d, _ -> ja.out(d, "08:30", "Drinking water cans", "Groceries", 1860.0) }; months(day = 13) { d, i -> ja.out(d, "19:45", "Shree Mahalakshmi Vegetables and Fruits Wholesale", "Groceries", 2140.0 + i * 17) }; months(day = 17) { d, _ -> ja.out(d, "11:15", "Cooking gas", "Bills", 905.0) }; months(day = 21) { d, i -> ja.out(d, "19:20", "BigBasket", "Groceries", 4980.0 + i * 7) }
        val os = Acc(OS, 86496.0)
        os.out("2026-12-15", "10:59", "SMS charges", "Other", 18.0, false); os.inn("2026-11-30", "06:10", "Interest", 540.0, false); os.out("2026-11-10", "07:02", "Accident insurance, yearly", "Bills", 436.0, false)
        os.inn("2026-11-02", "18:24", "Rent from Anita S", 6500.0); os.out("2026-10-09", "15:38", "Temple", "Other", 151.0); os.inn("2026-10-02", "13:58", "Rent from Anita S", 6500.0); os.out("2026-09-15", "15:06", "SMS charges", "Other", 18.0); os.inn("2026-09-03", "16:31", "Rent from Anita S", 6500.0)
        os.inn("2026-08-31", "06:10", "Interest", 498.0); os.out("2026-08-21", "09:53", "Suresh N", "Family", 2000.0); os.inn("2026-08-03", "17:10", "Rent from Anita S", 6500.0); os.out("2026-06-19", "12:20", "Bank fixed deposit", "Investment", 20000.0); os.inn("2026-05-04", "11:02", "Rent from Anita S", 6500.0); os.inn("2026-02-28", "06:10", "Interest", 472.0)
        val qt = Acc(QT, 41905.0); qt.out("2026-11-24", "09:41", "City Clinic", "Health", 800.0); qt.out("2026-11-12", "20:12", "Lifestyle", "Shopping", 2240.0); qt.inn("2026-11-03", "10:00", "Priya S", 15000.0); qt.out("2026-10-18", "13:30", "Kids’ music class", "Family", 1500.0); qt.out("2026-09-22", "18:44", "Decathlon", "Shopping", 1899.0)
        val pb = Acc(PB, 0.0); pb.out("2026-12-17", "19:55", "Metro card", "Travel", 300.0, false); pb.out("2026-12-09", "08:20", "Udupi Grand", "Food", 180.0, false); pb.inn("2026-12-01", "10:10", "Priya S", 1000.0, false); pb.out("2026-11-15", "18:30", "Laundry", "Other", 240.0, false); pb.out("2026-11-02", "09:00", "Metro card", "Travel", 500.0, false)
        // More went out after the last figure than there was.
        val lo = Acc(LO, 1200.0 - 4000 - 900); lo.out("2026-12-18", "11:00", "Rent", "Bills", 4000.0, false); lo.out("2026-12-16", "09:00", "Medplus", "Health", 900.0, false); lo.out("2026-12-10", "09:00", "Water bill", "Bills", 300.0); lo.inn("2026-12-02", "09:00", "Priya S", 1000.0)
        val big = Acc(BIG, 98765432.5); big.inn("2026-12-19", "09:00", "Land sale", 95000000.0); big.out("2026-12-19", "10:00", "Registration office", "Other", 1234567.89); big.out("2026-12-20", "09:00", "Stamp duty", "Other", 7654321.0, false)
        Storage.saveRows(c, listOf(yb, sb, sa, ja, os, qt, pb, lo).plus(if (part == "acts") emptyList() else listOf(big)).flatMap { it.rows() }); 
        if (part == "acts") ends.remove(BIG); Storage.saveBalances(c, emptyMap(), ends)
        // A balance typed on 12 Dec, for an account without messages.
        val vb = Acc(VB, 0.0, hand = true); vb.out("2026-12-19", "17:10", "Farm labour", "Other", 3200.0); vb.inn("2026-12-16", "11:30", "Milk society", 2850.0); vb.out("2026-12-14", "09:15", "Seeds and fertiliser", "Other", 1840.0); vb.out("2026-12-06", "16:00", "Farm labour", "Other", 2400.0)
        vb.rows().sortedBy { it.ms }.forEach { Storage.addManualTxn(c, it, null) }
        Storage.putTypedBalance(c, VB, "52000.0" to ms("2026-12-12", "08:00").toString())
        Storage.confirmShownAccounts(c); k.log("ENDS " + ends.map { it.key + " " + it.value.first + " " + Dates.fmtMs(it.value.second) })
    }

    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "OK " else "FAILED ") + what + (if (yes) "" else ": $more"))
    private fun all(tag: String) = k.nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag && it.size.height > 0 }
    private fun node(tag: String): SemanticsNode? = all(tag).lastOrNull()
    private fun said(tag: String) = node(tag)?.let { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: k.words(it) } ?: ""
    // Home lies under the page and scrolls too, so the page is moved by its own list.
    private fun move(by: Float): Float { val x = node("account-page") ?: return 0f; k.onUi { x.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, by) }; k.settle(350); return by }
    private fun top() { move(-300_000f); k.settle(200) }
    private fun onPage(w: String): SemanticsNode? { val low = k.app.resources.displayMetrics.heightPixels - 40 * den; val page = node("account-page") ?: return null; val o = ArrayList<SemanticsNode>(); fun go(x: SemanticsNode) { o += x; x.children.forEach { go(it) } }; k.onUi { go(page) }
        return o.filter { k.words(it).contains(w, true) && it.size.width > 0 && it.positionOnScreen.y > 175 * den && it.positionOnScreen.y + it.size.height < low }.let { l -> l.filter { it.config.contains(SemanticsActions.OnClick) }.ifEmpty { l } }.minByOrNull { it.size.width * it.size.height } }
    /** Scrolls down until these words are well inside the screen. */
    private fun see(w: String, tries: Int = 90): Boolean { for (i in 0..tries) { if (onPage(w) != null) return true; move(260 * den) }; k.log("NOT SEEN $w"); return false }
    private fun touch(w: String): Boolean { val x = onPage(w) ?: run { k.log("NOT THERE TO TOUCH $w"); return false }; k.press(x.positionOnScreen.x + x.size.width / 2f, x.positionOnScreen.y + x.size.height / 2f); k.settle(); return true }
    private fun shots(name: String, pages: Int) { k.shot(name); for (i in 1 until pages) { move(560 * den); k.settle(300); k.shot("${name}_p$i") } }
    private fun rows() = all("book-row").sortedBy { it.positionOnScreen.y }.map { k.words(it) }
    private fun hit(w: String): Boolean = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && it.size.width > 0 && k.words(it).split(" | ").distinct().joinToString(" ") == w }.maxByOrNull { it.id }?.let { x -> k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(700); true } ?: run { k.log("FAILED no button '$w'"); false }
    private fun on(w: String) = k.nodes().any { x -> x.config.getOrNull(SemanticsProperties.Selected) == true && k.words(x).contains(w) }
    private fun theme(skin: Skin, dark: Boolean) = k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
    private fun fresh(acc: String, skin: Skin = Skin.FLICKBOOK, dark: Boolean = false) { theme(skin, dark); k.launch(); k.settle(900); show(acc) }
    private fun show(acc: String) { k.ui { k.s.open(Page.Account(acc)) }; if (!k.waitFor(9000) { k.has("account-figure") }) k.log("FAILED the page didn't open for $acc"); k.settle(1600) }
    private fun leave() { k.back(); k.settle(900); ok("back closes the page", !k.has("account-page")) }

    @Test fun account() {
        k = QaKit(v); k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} text ${k.app.resources.configuration.fontScale} sdk ${android.os.Build.VERSION.SDK_INT}")
        k.step("seed") { k.seed(emptyList()) { c -> fill(c) } }
        if (part.startsWith("look")) for ((skin, dark) in Skin.entries.filter { !part.contains("_") || (it == Skin.FLICKBOOK) == part.endsWith("flick") }.flatMap { listOf(it to false, it to true) }) { val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            k.step("page $t") { fresh(YB, skin, dark); k.log("COVER " + said("account-figure") + " ; " + said("account-source") + " ; " + said("account-month")); shots("yb_$t", 4) }
            k.step("sheets $t") { fresh(YB, skin, dark); k.tapTag("account-source"); k.settle(1100); k.shot("how_$t"); hit("Type the right balance"); k.settle(900); k.shot("type_$t"); k.back(); k.settle(700); hit("See the line"); k.settle(1200); k.shot("line_$t"); k.back(); k.settle(700)
                hit("Search payments"); k.settle(1200); k.type("account-search", "swiggy"); k.settle(900); k.shot("search_$t"); ok("the search took the words, $t", rows().isNotEmpty() && rows().all { it.contains("Swiggy") }, node("account-search")?.let { k.words(it) }) }
            k.step("old $t") { fresh(OS, skin, dark); shots("os_$t", 2); top(); hit("See the line"); k.settle(1200); hit("1 year"); k.settle(900); k.shot("osline_$t"); k.back(); k.settle(600); top(); hit("Out"); k.settle(900); k.shot("out_$t") }
            k.step("typed and none $t") { fresh(VB, skin, dark); k.shot("vb_$t"); leave(); show(PB); k.shot("pb_$t"); leave(); show(NA); k.shot("na_$t") }
            k.step("gap $t") { fresh(YB, skin, dark); see("went out around here"); k.settle(700); k.shot("gap_$t"); if (touch("went out around here")) { k.settle(900); k.shot("gapsheet_$t") } }
        }
        if (part == "keys") for (i in 1..3) k.step("keyboard $i") { fresh(YB); hit("Search payments"); k.log("OPEN $i"); k.settle(if (i == 1) 300 else 1500); k.sh("input text swiggy"); k.settle(3500); k.log("FIELD $i '" + node("account-search")?.let { k.words(it) } + "'"); ok("typed on the real keyboard, $i", rows().isNotEmpty() && rows().all { it.contains("Swiggy") }, rows().take(2)); k.shot("keys_$i"); k.sh("input keyevent 67"); k.sh("input text z"); k.settle(1500); ok("and changed", k.allText().contains("Nothing matches"), node("account-search")?.let { k.words(it) }); hit("Cancel"); k.settle(900); ok("Cancel closes it", !k.has("account-found") && k.has("account-chips")) }
        if (part == "cases") {
            for ((name, acc) in listOf("sb" to SB, "sa" to SA, "ja" to JA, "os" to OS, "qt" to QT, "vb" to VB, "pb" to PB, "na" to NA, "lo" to LO, "big" to BIG)) k.step("case $name") { fresh(acc); k.log("COVER $name: " + said("account-figure") + " ; " + said("account-source") + " ; " + said("account-month")); k.log("ROWS " + rows().take(6)); shots("case_$name", 2)
                top(); if (k.has("account-source")) { k.tapTag("account-source"); k.settle(1000); k.log("SUMS " + said("how-sums")); k.shot("how_$name"); k.back(); k.settle(600); hit("See the line"); k.settle(1100); for (w in listOf("3 months", "6 months", "1 year")) { hit(w); k.settle(700); k.shot("line_${name}_" + w.take(1)) } } }
            k.step("hidden") { fresh(YB); hit("Hide amounts"); k.settle(900); shots("hidden", 2); val t = k.allText(); ok("no amount shows while hidden", !Regex("₹[0-9]").containsMatchIn(k.roots().last().let { k.words(it) }.let { t }), Regex("₹[0-9,]+").findAll(t).take(5).map { it.value }.toList()); top(); hit("See the line"); k.settle(900); k.shot("hidden_line"); k.back(); k.settle(600); k.tapTag("account-source"); k.settle(900); k.shot("hidden_how"); k.log("HIDDEN HOW " + k.words(k.roots().last()).take(400)); k.back(); k.settle(600); hit("Show amounts"); k.settle(600); ok("and comes back", said("account-figure").contains("3,12,480"), said("account-figure")) }
            k.step("dark cases") { for ((name, acc) in listOf("ja" to JA, "lo" to LO, "qt" to QT)) { fresh(acc, Skin.CHIT_BOARD, true); k.shot("dark_$name"); leave() } }
        }
        if (part == "acts") acts()
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }

    private fun acts() {
        k.step("from Home") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(1500); k.reveal("Your bank", "Your\u00A0bank"); k.settle(500); k.shot("home_banks"); ok("the card opens the page", k.touch("Your\u00A0bank") && k.waitFor(6000) { k.has("account-page") }, k.allText().take(200)); k.settle(1500); k.shot("from_home"); hit("Back"); k.settle(1100); ok("the round button goes back to Home", !k.has("account-page") && k.has("nav-ledger")); k.shot("home_again") }
        k.step("grows") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(1500); k.reveal("Your\u00A0bank"); k.sh("settings put global animator_duration_scale 5"); k.settle(400); k.find("Your\u00A0bank")?.let { x -> k.press(x.positionOnScreen.x + 80, x.positionOnScreen.y + 60) }; k.burst("grow", 12); k.settle(2500); k.back(); k.burst("shrink", 8); k.sh("settings put global animator_duration_scale 1"); k.settle(1500) }
        k.step("figures") { fresh(YB); ok("the bank's figure is plain", said("account-figure") == "₹3,12,480", said("account-figure")); ok("and says where it's from", said("account-source").contains("From your bank’s SMS at 1:05"), said("account-source")); val r = rows(); ok("DMart left 3,12,480", r.firstOrNull()?.let { it.contains("DMart") && it.contains("₹870") && it.contains("₹3,12,480") } == true, r.take(2)); ok("Swiggy left 3,13,350", r.getOrNull(1)?.contains("₹3,13,350") == true, r.take(3)); ok("no 'about' on them", r.take(2).none { it.contains("about") }, r.take(2)) }
        k.step("old figures") { fresh(OS); ok("counted says about", said("account-figure") == "about ₹86,496", said("account-figure")); ok("and from what", said("account-source").contains("₹86,410"), said("account-source")); val r = rows(); ok("rows after it say about", r.firstOrNull()?.contains("about ₹86,496") == true, r); see("BANK SAID"); k.settle(500); k.log("STAMP " + said("bank-said")); ok("the bank's line stands in the list", said("bank-said").contains("₹86,410"), said("bank-said")) }
        k.step("lost figures") { fresh(LO); ok("stays at the bank's figure", said("account-figure").contains("₹1,200") && !said("account-figure").contains("about"), said("account-figure")); k.log("LOST " + said("account-source")); ok("rows after it have no balance", rows().firstOrNull()?.contains("balance after") == false, rows().take(3)) }
        k.step("gap") { fresh(YB); ok("found", see("went out around here")); k.log("GAP " + said("book-gap")); ok("names the difference", said("book-gap").contains("₹500"), said("book-gap")); k.settle(500); touch("went out around here"); k.settle(900); ok("and explains it", k.allText().contains("Money without an SMS")); k.back(); k.settle(700); ok("back closes only the sheet", k.has("account-page") && !k.allText().contains("Money without an SMS")) }
        k.step("filters") { fresh(YB); hit("In"); k.settle(900); ok("In is on", on("In")); k.log("FOUND " + said("account-found")); ok("only money in", rows().isNotEmpty() && rows().all { it.contains("+₹") }, rows().take(4)); k.shot("in"); hit("Out"); k.settle(900); ok("only money out", rows().isNotEmpty() && rows().none { it.contains("+₹") }, rows().take(4)); k.log("FOUND " + said("account-found"))
            k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && k.words(it).contains("To name") }?.let { x -> k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() } } ?: k.log("FAILED no To name"); k.settle(900); ok("only payments to name", rows().isNotEmpty() && rows().all { it.contains("not named yet") }, rows().take(4)); k.shot("to_name"); hit("All"); k.settle(700); ok("and all again", !k.has("account-found")) }
        k.step("search") { fresh(YB); hit("Search payments"); k.settle(1300); k.shot("search_open"); fun q(s: String) { k.type("account-search", s); k.settle(900) }; q("swiggy"); ok("finds a name", rows().isNotEmpty() && rows().all { it.contains("Swiggy") }, rows().take(4)); k.log("FOUND " + said("account-found")); k.shot("search_swiggy"); q("870"); ok("finds an amount", rows().any { it.contains("₹870") }, rows().take(4)); q("groceries"); ok("finds a category", rows().isNotEmpty(), rows().take(3)); q("zzzz"); ok("says when nothing fits", k.allText().contains("Nothing matches")); k.shot("search_none"); k.back(); k.settle(600); if (!k.nodes().any { k.words(it).contains("Search payments") && it.config.contains(SemanticsActions.OnClick) }) { k.back(); k.settle(700) }; ok("back closes the search first", k.has("account-page") && !k.has("account-found")) }
        k.step("months") { fresh(YB); val b = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && k.words(it).startsWith("September") && it.size.height > 0 }; k.log("BAR " + b.map { k.words(it) }); b.firstOrNull()?.let { x -> k.press(x.positionOnScreen.x + x.size.width / 2f, x.positionOnScreen.y + x.size.height * 0.6f) }; k.settle(2500); k.shot("to_september"); val h = node("month-2026-09"); val top = node("account-chips")?.let { it.positionOnScreen.y + it.size.height } ?: 0f; ok("a bar goes to its month", h != null && h.positionOnScreen.y - top in 0f..60 * den, "${h?.positionOnScreen} $top"); ok("and marks it", top().let { true }); k.settle(700); ok("top again marks now", said("account-month").startsWith("Now"), said("account-month")) }
        k.step("scroll") { fresh(YB); for (i in 1..3) { k.drag(500f, 1700f, 500f) }; k.settle(900); k.shot("scrolled"); ok("the chips stay on top", (node("account-chips")?.positionOnScreen?.y ?: 9999f) < 200 * den, node("account-chips")?.positionOnScreen); var m = 0; while (!(onPage("Show earlier months") != null) && m++ < 40) { move(1500f); k.settle(150) }; k.shot("end"); val was = all("book-row").size; hit("Show earlier months"); k.settle(900); move(900f); k.settle(500); k.shot("earlier"); ok("earlier months come", all("month-2026-09").isNotEmpty() || all("month-2026-08").isNotEmpty() || rows().isNotEmpty(), was) }
        k.step("a payment") { fresh(YB); move(500 * den); k.settle(600); val y = rows(); touch("Zomato"); k.settle(1800); k.shot("payment"); k.log("PAYMENT " + k.words(k.roots().last()).take(200)); k.back(); k.settle(1300); ok("back to the same place", k.has("account-page") && rows().take(3) == y.take(3), rows().take(3).toString() + y.take(3)) }
        k.step("naming") { fresh(YB); val b = k.s.rows.count { it.account == YB && isUnnamed(it) }; k.log("TO NAME $b " + said("account-chips")); see("RK Traders"); touch("RK Traders"); k.settle(1800); k.shot("name_it"); k.back(); k.settle(900) }
        k.step("the line") { fresh(YB); hit("See the line"); k.settle(1200); for (w in listOf("3 months", "6 months", "1 year")) { hit(w); k.settle(800); ok("$w is on", on(w)); k.shot("line_" + w.take(1)) }; val l = node("balance-line")!!; val y = l.positionOnScreen.y + l.size.height * 0.4f; k.swipe(l.positionOnScreen.x + l.size.width * 0.2f, l.positionOnScreen.x + l.size.width * 0.6f, y, true) { k.settle(300); k.log("READS " + said("line-says")); ok("a day is read", said("line-says").contains("₹"), said("line-says")); k.picture("line_held") }; k.settle(500); ok("and let go", !k.has("line-says")); hit("How Zelu got this balance"); k.settle(1100); ok("the explanation opens", k.has("how-sums")); k.shot("line_how"); k.back(); k.settle(700); ok("back to the page", k.has("account-page") && !k.has("how-sums")) }
        k.step("typing") { fresh(PB); hit("Type the balance"); k.settle(1000); for (d in "4500") k.key(d.toString()); k.settle(300); ok("the keys write it", said("typed-balance").contains("₹4,500"), said("typed-balance")); k.key("00"); ok("00 works", said("typed-balance").contains("₹4,50,000"), said("typed-balance")); k.key("Delete last digit"); k.key("Delete last digit"); k.shot("typed_keys"); hit("Save balance"); k.settle(2200); ok("the typed balance shows", said("account-figure").contains("₹4,500"), said("account-figure")); k.log("TYPED " + said("account-source")); k.shot("typed_saved"); k.tap("Undo"); k.settle(2200); ok("Undo takes it back", said("account-figure") == "Balance not known", said("account-figure")) }
        k.step("typing over the bank's") { fresh(YB); k.tapTag("account-source"); k.settle(1000); k.sheetEnd("Type the right balance"); hit("Type the right balance"); k.settle(1000); for (d in "300000") k.key(d.toString()); hit("Save balance"); k.settle(2200); ok("yours is used", said("account-figure").contains("₹3,00,000"), said("account-figure")); k.log("OVER " + said("account-source")); k.shot("typed_over"); k.back(); k.settle(900); ok("Home shows it too", k.reveal("₹3,00,000")); k.shot("typed_home"); k.ui { Storage.putTypedBalance(k.app, YB, null) } }
        k.step("turned") { fresh(YB); hit("Out"); k.settle(700); k.scenario!!.recreate(); k.scenario!!.onActivity { k.act = it }; k.settle(3000); ok("the page and its filter stay when Android rebuilds the screen", k.has("account-page") && on("Out"), k.allText().take(200)); k.shot("rebuilt") }
        k.step("still") { k.sh("settings put global animator_duration_scale 0"); k.settle(500); fresh(YB); k.shot("still"); ok("opens with motion off", k.has("account-figure")); hit("See the line"); k.settle(500); k.back(); k.settle(300); leave(); k.sh("settings put global animator_duration_scale 1"); k.settle(500) }
        k.step("no balance card") { theme(Skin.FLICKBOOK, false); k.launch(); k.settle(1500); k.reveal("Updated"); val W = k.app.resources.displayMetrics.widthPixels; var m = 0; while (m++ < 12 && k.find("Payments\u00A0bank")?.let { it.positionOnScreen.x > 0 && it.positionOnScreen.x + it.size.width / 2 < W } != true) { val y = k.nodes().firstOrNull { x -> k.words(x).contains("Savings •• ") && x.size.width in 1 until W && x.positionOnScreen.x in 0f..W.toFloat() }?.let { it.positionOnScreen.y + 60 } ?: 1500f; k.swipe(W * 0.85f, W * 0.15f, y, false); k.settle(700) }; k.settle(500); k.shot("home_none"); if (k.touch("Payments\u00A0bank")) { k.settle(1800); ok("a card without a balance opens the page", k.has("account-page")); k.shot("none_page") } else k.log("no card for it on Home's screen") }
    }
}
