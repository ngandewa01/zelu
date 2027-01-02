package com.koolicream.zelu

import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Reads a list of plain steps from assets/team/<script>.txt, does them in the running app, and takes pictures. Made-up data only.
@RunWith(AndroidJUnit4::class)
class QaTeamTest {
    private val args = InstrumentationRegistry.getArguments()

    /** What Android tells a screen reader about the window in front, in reading order. */
    private fun ax(k: QaKit, name: String) { val out = JSONArray()
        fun go(n: android.view.accessibility.AccessibilityNodeInfo?, d: Int) { if (n == null) return; val r = android.graphics.Rect(); n.getBoundsInScreen(r)
            if (n.isVisibleToUser) out.put(JSONObject().put("d", d).put("t", n.text ?: "").put("cd", n.contentDescription ?: "").put("cls", (n.className ?: "").toString().substringAfterLast('.')).put("click", n.isClickable).put("foc", n.isFocusable)
                .put("srf", if (android.os.Build.VERSION.SDK_INT >= 28) n.isScreenReaderFocusable else false).put("head", if (android.os.Build.VERSION.SDK_INT >= 28) n.isHeading else false).put("sel", n.isSelected).put("chk", if (n.isCheckable) n.isChecked.toString() else "")
                .put("state", if (android.os.Build.VERSION.SDK_INT >= 30) (n.stateDescription ?: "") else "").put("pane", if (android.os.Build.VERSION.SDK_INT >= 28) (n.paneTitle ?: "") else "").put("en", n.isEnabled)
                .put("acts", n.actionList.mapNotNull { it.label?.toString() }.joinToString("/")).put("role", n.extras?.getCharSequence("AccessibilityNodeInfo.roleDescription") ?: "").put("b", JSONArray(listOf(r.left, r.top, r.width(), r.height()))))
            for (i in 0 until n.childCount) go(n.getChild(i), d + 1) }
        try { go(k.inst.uiAutomation.rootInActiveWindow, 0) } catch (t: Throwable) { k.log("AX FAILED $t") }
        File(k.dir, "${name}_ax.json").writeText(out.toString()) }

    @Test fun run() {
        val v = args.getString("v") ?: "team"; val script = args.getString("script")!!; val k = QaKit(v); k.png = args.getString("webp") != "1"
        val steps = LinkedHashMap<String, ArrayList<String>>(); var cur = ""
        k.inst.context.assets.open("team/$script.txt").bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { if (it.startsWith("== ")) { cur = it.drop(3); steps[cur] = ArrayList() } else steps.getOrPut(cur) { ArrayList() }.add(it) }
        k.log("today ${Dates.today()} sdk ${android.os.Build.VERSION.SDK_INT} ${k.app.resources.displayMetrics} font ${k.app.resources.configuration.fontScale}")
        val withAx = args.getString("ax") != "0"
        fun shot(n: String, pages: Int) { k.shot(n, pages); if (withAx) ax(k, n) }
        fun big(w: String) { val a = SemanticsActions.OnClick; val n = k.nodes().filter { it.config.contains(a) && k.words(it).contains(w) }.maxByOrNull { it.size.width * it.size.height } ?: run { k.log("NOTHING BIG $w"); return }; k.onUi { n.config[a].action?.invoke() }; k.settle() }
        val tabs = mapOf("home" to Tab.LEDGER, "payments" to Tab.PAYEES, "insights" to Tab.SPEND, "bills" to Tab.DUES)
        for ((name, lines) in steps) k.step(name) { for (line in lines) { val c = line.substringBefore(' '); val x = line.substringAfter(' ', ""); val p = x.split(' ')
            if (c != "wait") k.log("AT ${android.os.SystemClock.uptimeMillis()} $line")
            when (c) {
                "seed" -> when (p[0]) { "mock" -> QaInsightsTest().seedFor(k)
                    "rich" -> k.seed(QaData.rich()) { c2 -> Storage.saveMonthlyBudget(c2, 60000.0); Storage.addManualReminder(c2, "House help", 3000.0, Dates.shiftDays(Dates.today(), 8), true) }
                    "hard" -> k.seed(QaData.hard(), name = "Venkatanarasimharajuvaripeta Subramaniam") { c2 -> Storage.saveMonthlyBudget(c2, 99999999.0); Storage.addManualReminder(c2, "Annual maintenance charges for the co-operative housing society", 9999999.0, Dates.shiftDays(Dates.today(), 3), true) }
                    "clean" -> k.wipe() }
                "open" -> { k.prefs("zelu_theme").edit().putString("colours", (if (p[0] == "chit") Skin.CHIT_BOARD else Skin.FLICKBOOK).label).putBoolean("dark", p[1] == "dark").commit(); PayNav.clear(); k.launch(); k.settle(2500); k.ui { k.s.showOnHome(HomePeriod()); k.s.view = Tab.LEDGER }; k.settle(1500) }
                "start" -> k.launch()
                "first" -> k.launch { k.roots().isNotEmpty() }
                "period" -> { k.ui { k.s.showOnHome(when (p[0]) { "last" -> HomePeriod("m", 1); "this" -> HomePeriod(); else -> HomePeriod(p[0]) }) }; k.settle(2000) }
                "nav" -> { k.nav(tabs[p[0]]!!); if (p[0] == "insights") k.waitFor(15_000) { k.has("insights") }; k.settle(1500) }
                "tap" -> { k.tap(x); k.settle(800) }
                "big" -> { big(x); k.settle(1200) }
                "touch" -> { if (!k.touch(x)) k.log("NOT TOUCHED $x"); k.settle(500) }
                "tag" -> { k.tapTagAny(x); k.settle(800) }
                "reveal" -> k.reveal(x)
                "scroll" -> { k.scroll(p[0].toFloat() * k.app.resources.displayMetrics.density); k.settle(500) }
                "top" -> k.relaunchTop()
                "swipe" -> { val m = k.app.resources.displayMetrics; k.swipe(m.widthPixels * p[0].toFloat(), m.widthPixels * p[1].toFloat(), m.heightPixels * p[2].toFloat(), false); k.settle(900) }
                "drag" -> { val m = k.app.resources.displayMetrics; k.drag(m.widthPixels * p[0].toFloat(), m.heightPixels * p[1].toFloat(), m.heightPixels * p[2].toFloat()); k.settle(900) }
                "type" -> k.type(x.substringBefore('|'), x.substringAfter('|'))
                "back" -> { k.back(); k.settle(900) }
                "wait" -> k.settle(p[0].toLong())
                "shot" -> shot(p[0], p.getOrNull(1)?.toInt() ?: 1)
                "pic" -> k.picture(p[0])
                "burst" -> k.burst(p[0], p[1].toInt())
                "stage" -> { k.ui { RowOpen.app?.stage = Stage.valueOf(p[0]) }; k.settle(2500) }
                "set" -> k.ui { val s = k.s; when (p[0]) { "settings" -> s.settingsOpen = true; "menu" -> { s.settingsAt = 0; s.settingsOpen = true }; "category" -> s.open(Page.Category(x.drop(9))); "payee" -> s.open(Page.Payee(x.drop(6))); "loans" -> s.open(Page.Loans); "event" -> s.eventsOpen = true
                    "account" -> s.open(Page.Account(x.drop(8))); "card" -> s.open(Page.Card(x.drop(5))); "voice" -> s.voiceOpen = true } }
                "say" -> k.log("SAYS " + k.allText().take(1500).replace("\n", " "))
                "mark" -> {}
                else -> k.log("UNKNOWN $line") } } }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
