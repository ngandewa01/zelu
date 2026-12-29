package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Presses every button it can find, two steps deep, from one starting place (argument area), and writes down what each did.
// If the app closes itself, the shell starts this again and it carries on with the next button.
@RunWith(AndroidJUnit4::class)
class QaCrawlTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val area = InstrumentationRegistry.getArguments().getString("area") ?: "home"
    private val minutes = InstrumentationRegistry.getArguments().getString("min")?.toLong() ?: 18L

    private fun sig(k: QaKit, n: SemanticsNode): String {
        val w = k.words(n).replace(Regex("[0-9][0-9,.:]*"), "#").take(46)
        return (n.config.getOrNull(SemanticsProperties.TestTag) ?: "") + "~" + w
    }
    private fun buttons(k: QaKit) = k.nodes().filter { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) && it.size.width > 0 }
    /** The buttons worth pressing on this screen: rows that look alike count twice at most. */
    private fun pick(k: QaKit): List<Pair<String, Int>> {
        val seen = HashMap<String, Int>(); val shape = HashMap<String, Int>(); val out = ArrayList<Pair<String, Int>>()
        for (n in buttons(k)) {
            val s = sig(k, n); val nth = seen[s] ?: 0; seen[s] = nth + 1
            if (nth > 0) continue
            val g = "${n.positionOnScreen.x.toInt() / 12}-${n.size.width / 12}-${n.size.height / 12}"
            val c = shape[g] ?: 0; shape[g] = c + 1
            val wide = n.size.width > k.app.resources.displayMetrics.widthPixels * 0.6
            if (wide && c >= 8) continue
            if (s.startsWith("nav-") && area != "home") continue
            out.add(s to 0)
        }
        return out
    }
    private fun press(k: QaKit, s: String): Boolean { val n = buttons(k).firstOrNull { sig(k, it) == s } ?: return false; compose.runOnUiThread { n.config[SemanticsActions.OnClick].action?.invoke() }; k.settle(650); return true }

    private fun open(k: QaKit) {
        k.launch(); val s = k.s
        k.ui { when (area) { "home" -> s.view = Tab.LEDGER; "payments" -> s.view = Tab.PAYEES; "insights" -> s.view = Tab.SPEND; "bills" -> s.view = Tab.DUES
            "menu" -> s.menuOpen = true; "add" -> s.addNew = true; "payment" -> s.detailRow = s.rows.newestFirst().first { it.kind == Kind.EXPENSE && it.category == "Food" }
            "category" -> s.open(Page.Category("Food")); "payee" -> s.open(Page.Payee("SWIGGY")); "account" -> s.open(Page.Account(s.rows.first { it.account.startsWith("HDFC") && !it.account.contains("CC") }.account)); "card" -> s.open(Page.Card(s.rows.first { it.account.contains("CC") }.account))
            "event" -> s.open(Page.Event("Goa trip")); "accounts" -> s.stage = Stage.ACCOUNTS; "budgets" -> s.budgetsOpen = true } }
        k.settle(700)
    }

    @Test fun crawl() {
        val k = QaKit(compose, "crawl-$area")
        val done = File(k.dir, "done.txt"); val res = File(k.dir, "result.txt"); val end = System.currentTimeMillis() + minutes * 60_000
        val tried = if (done.exists()) done.readLines().toHashSet() else HashSet()
        // The line of a press that never finished: the app closed itself there.
        val open = File(k.dir, "open.txt"); if (open.exists() && open.readText().isNotBlank()) { res.appendText("CRASH\t${open.readText()}\n"); open.writeText("") }
        if (!File(k.dir, "seeded").exists()) {
            k.seed(QaData.rich()) { c -> Storage.saveMonthlyBudget(c, 60000.0); Storage.setBudget(c, "Food", 6000.0)
                Storage.loadRows(c).filter { it.kind == Kind.EXPENSE }.take(9).forEach { Storage.setEvent(c, it.id, "Goa trip") }; Storage.addManualReminder(c, "Gym", 1500.0, Dates.today(), true) }
            File(k.dir, "seeded").writeText("1")
        }
        val screens = HashSet<String>(File(k.dir, "screens.txt").let { if (it.exists()) it.readLines() else emptyList() })
        fun look() = k.nodes().joinToString("/") { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") + (it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } ?: "") + (it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "") + (it.config.getOrNull(SemanticsProperties.EditableText)?.text ?: "") + it.positionOnScreen.y.toInt() / 8 + (it.config.getOrNull(SemanticsProperties.Selected) ?: "") + (it.config.getOrNull(SemanticsProperties.ToggleableState) ?: "") }
        fun shape(t: String) = t.replace(Regex("[0-9][0-9,.:]*"), "#").hashCode().toString()
        var id = res.let { if (it.exists()) it.readLines().size else 0 }
        fun go(path: List<String>): Pair<String, Boolean> {   // presses path from the start; true when the screen changed on the last press
            open(k); var before = ""
            for (p in path) { before = look(); if (!press(k, p)) return "" to false }
            val after = look(); return after to (after != before)
        }
        open(k); val first = pick(k); k.shot("start", 3)
        k.log("buttons on the first screen: ${first.size}")
        val queue = ArrayDeque<List<String>>(); first.forEach { queue.add(listOf(it.first)) }
        while (queue.isNotEmpty() && System.currentTimeMillis() < end) {
            val path = queue.removeFirst(); val key = path.joinToString(" >> ").replace("\n", " ").replace("\t", " ")
            val old = key in tried
            if (old && path.size >= 2) continue
            if (!old) { open.writeText(key); done.appendText(key + "\n"); tried.add(key) } else if (File(k.dir, "crashed.txt").let { it.exists() && key in it.readLines() }) continue
            k.external.clear()
            val (after, changed) = try { go(path) } catch (t: Throwable) { res.appendText("ERR\t$key\t${t.toString().take(300).replace("\n", " ")}\n"); open.writeText(""); continue }
            id++
            val out = k.external.joinToString(";").take(200)
            if (after.isEmpty()) res.appendText("GONE\t$key\n")
            else {
                val sh = shape(k.allText().take(600)); val fresh = changed && screens.add(sh)
                if (!old) res.appendText((if (changed) "OK" else if (out.isNotEmpty()) "OUT" else "SAME") + "\t$key\t$out\t" + (if (fresh) "s$id" else "") + "\t" + k.allText().take(260).replace("\n", " ") + "\n")
                if (fresh) { File(k.dir, "screens.txt").appendText(sh + "\n"); k.shot("s$id") }
                if ((fresh || old) && path.size < 2 && changed) pick(k).take(40).forEach { if (it.first != path.last()) queue.add(path + it.first) }
            }
            open.writeText("")
        }
        k.log("END left ${queue.size}"); File(k.dir, "finished").writeText("1")
    }
}
