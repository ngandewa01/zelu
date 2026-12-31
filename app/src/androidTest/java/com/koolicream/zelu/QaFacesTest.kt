package com.koolicream.zelu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.pow

// The bank faces of the credit cards, on made-up cards and amounts, on 20 Dec 2026.
@RunWith(AndroidJUnit4::class)
class QaFacesTest {
    private val args = InstrumentationRegistry.getArguments(); private val v = args.getString("v") ?: "faces"; private val part = args.getString("mode") ?: "look"
    private val H = "HDFC CC 1291"; private val H2 = "HDFC CC 4402"; private val I = "ICICI CC 7003"; private val S = "SBI CC 5544"; private val A = "AXIS CC 2290"; private val C = "CUB CC 3107"; private val D = "SBI CC 8816"
    private var n = 0; private lateinit var k: QaKit
    private fun ms(d: String) = Dates.parse(d).timeInMillis + 40_000_000L
    private fun row(date: String, who: String, cat: String, a: Double, acc: String) = Row("qf" + (n++), date, paiseOf(a), Dir.DEBIT, who, null, "Paid by card", "sms", acc, Kind.EXPENSE, cat, ms(date))
    private fun st(acc: String, due: String, a: Double, min: Double) = Reminder("$acc-$due", due, a, min, null, acc, false, "Statement", "S")
    private fun fill(c: android.content.Context, which: String) { n = 0
        val rows = listOf(row("2026-12-02", "Lifestyle", "Shopping", 5240.0, H), row("2026-12-09", "Amazon", "Shopping", 2649.0, H), row("2026-12-11", "Zomato", "Food", 890.0, H), row("2026-12-14", "Uber", "Transport", 680.0, H2), row("2026-12-05", "Myntra", "Shopping", 3400.0, I),
            row("2026-12-12", "Decathlon", "Shopping", 2180.0, S), row("2026-12-04", "Ikea", "Shopping", 900.0, A), row("2026-12-03", "Croma", "Shopping", 1700.0, C), row("2026-11-03", "Dmart", "Groceries", 300.0, D))
        val bills = listOf(st(H2, "2026-12-18", 2150.0, 200.0), st(H, "2026-12-23", 18240.0, 910.0), st(I, "2026-12-27", 4320.0, 200.0), st(S, "2026-12-20", 126400.5, 6320.0), st(C, "2026-12-22", 1700.0, 100.0), st(A, "2026-12-14", 3975.0, 200.0))
        val keep = if (which == "one") setOf(H) else setOf(H, H2, I, S, A, C, D)
        Storage.saveRows(c, rows.filter { it.account in keep }); Storage.saveReminders(c, bills.filter { it.account in keep }); if (which != "one") Storage.setReminderDone(c, "$A-2026-12-14", true)
        Storage.saveLimits(c, mapOf("$H#total" to (100000.0 to ms("2026-12-19")), H to (81760.0 to ms("2026-12-19")))); Storage.confirmShownAccounts(c) }
    private fun ok(what: String, yes: Boolean, more: Any? = "") = k.log((if (yes) "CHECK ok " else "FAILED ") + what + " " + more)
    private fun node(tag: String) = k.nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun deck() = node("card-deck")!!
    private fun said() = deck().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: ""
    private fun worn() = CardFacesKept.of(k.app, CardsFace.last!!.cards.map { it.first }).mapValues { it.value.id }
    private fun saved() = k.prefs("zelu_card_faces").all.toSortedMap().toString()
    private fun fresh(skin: Skin = Skin.FLICKBOOK, dark: Boolean = false, card: String? = null) {
        k.prefs("zelu_theme").edit().putString("colours", skin.label).putBoolean("dark", dark).commit()
        k.ui { BillsUi.off = 0; BillsUi.open = null; BillsUi.message = null; BillsUi.card = card; CardsFace.last = null }; k.launch(); k.settle(900); k.nav(Tab.DUES); k.waitFor(9000) { k.has("card-deck") }; k.settle(1800) }
    private fun next() { val a = deck().config.getOrNull(SemanticsActions.CustomActions)!!.first { it.label == "Next card" }; k.onUi { a.action() }; k.settle(900) }
    private fun held(dx: Float, name: String) { val d = deck(); val W = k.app.resources.displayMetrics.widthPixels; k.swipe(d.positionOnScreen.x + d.size.width * .8f, d.positionOnScreen.x + d.size.width * .8f + dx * W, d.positionOnScreen.y + d.size.height * .6f, true) { k.picture(name) }; k.settle(700) }
    private fun details() { val a = deck().positionOnScreen.y; val b = node("card-spent")!!.positionOnScreen.y
        k.nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && it.positionOnScreen.y in a..b && k.words(it).split(" | ").distinct().joinToString(" ") == "Details" }?.let { x -> k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() } } ?: k.log("FAILED no Details"); k.settle(1600) }
    private fun choice(name: String) = k.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.RadioButton && k.words(it).split(" | ").distinct().joinToString(" ") == name }
    private fun pick(name: String) { choice(name)?.let { x -> k.onUi { x.config[SemanticsActions.OnClick].action?.invoke() } } ?: k.log("FAILED no face '$name'"); k.settle(700) }
    /** Brings the picker whole into view on the page in front, not on Bills behind it. */
    private fun toPicker() { val H = k.app.resources.displayMetrics.heightPixels
        for (i in 0..8) { val p = node("card-faces"); if (p != null && p.positionOnScreen.y >= H * .1f && p.positionOnScreen.y + p.size.height < H * .92f) break
            val f = k.nodes().lastOrNull { n -> n.config.contains(SemanticsActions.ScrollBy) && (n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { it.maxValue() > 0f } ?: false) } ?: break
            k.onUi { f.config[SemanticsActions.ScrollBy].action?.invoke(0f, H * .3f) }; k.settle(500) } }

    // ---- the pictures behind the words ----
    private fun lin(c: Int) = (c / 255.0).let { if (it <= .04045) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }
    private val LIN = DoubleArray(256) { lin(it) }
    private fun light(c: Int) = .2126 * LIN[c shr 16 and 255] + .7152 * LIN[c shr 8 and 255] + .0722 * LIN[c and 255]
    private fun fade(v: Int, at: Int, more: Double, to: Double): Int { val x = (v shr at) and 0xFF; return (x * (1 - more) + to).toInt().shl(at) }
    private fun art() {
        val all = (FACE_BANKS + PLAIN_FACES).flatMap { it.faces }; var low = 99.0; var slow = 0L; var sum = 0L; val worst = ArrayList<Pair<Double, String>>(); val need = sortedMapOf<String, Double>()
        // The card on a usual phone, on a narrow one, and there with large letters. Where its words can stand, in dp from its sides.
        for ((w, h, f) in listOf(Triple(328, 190, 1f), Triple(288, 172, 1f), Triple(288, 172, 1.25f), Triple(380, 221, 1f))) for (dark in listOf(false, true)) for (x in all) { if (dark && !x.pale) continue
            val t = System.nanoTime(); val b = FaceArt.draw(x, dark, w * 3, h * 3); val took = System.nanoTime() - t; slow = maxOf(slow, took); sum += took
            // A block of one dp, as the eye takes it: a hair of a line crossing another is not a ground.
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val ink = light(x.ink.toInt()); val end = w - 20f - 74 * f
            val soft = Array(h) { yy -> IntArray(w) { xx -> var r = 0; var g = 0; var l = 0; for (j in 0..2) for (i in 0..2) { val c = px[(yy * 3 + j) * b.width + xx * 3 + i]; r += c shr 16 and 255; g += c shr 8 and 255; l += c and 255 }; (r / 9 shl 16) or (g / 9 shl 8) or (l / 9) } }
            val boxes = mapOf("name" to listOf(20f, 20f, minOf(20 + 240 * f, w - 66f), 20 + 22 * f), "network" to listOf(w - 20 - 46 * f, 20f, w - 20f, 20 + 20 * f), "due" to listOf(20f, h - 20 - 59 * f, minOf(20 + 130 * f, end), h - 20 - 34 * f), "amount" to listOf(20f, h - 20 - 30 * f, minOf(20 + 210 * f, end), h - 20f), "digits" to listOf(end, h - 20 - 22 * f, w - 20f, h - 20f))
            fun low(box: List<Float>, more: Double): Double { var c = 99.0; val to = if (x.pale) 255 * more else 0.0
                for (yy in box[1].toInt() until box[3].toInt()) for (xx in box[0].toInt() until box[2].toInt()) { val v = soft[yy][xx]; val l = light(fade(v, 16, more, to) or fade(v, 8, more, to) or fade(v, 0, more, to)); c = minOf(c, (maxOf(l, ink) + .05) / (minOf(l, ink) + .05)) }; return c }
            for ((r, box) in boxes) { val c = low(box, 0.0); if (c < 4.5) worst.add(c to "${x.id}${if (dark) " dark" else ""} $r ${w}x$h x$f"); low = minOf(low, c) }
            if (boxes.values.any { low(it, 0.0) < 4.5 }) { var m = 0.0; while (m < .5 && boxes.values.any { low(it, m) < 4.55 }) m += .01; need[x.id] = maxOf(need[x.id] ?: 0.0, x.calm + m * (1 - x.calm)) }
            b.recycle() }
        ok("every word reads on every face", worst.isEmpty(), "lowest %.2f".format(low)); worst.sortedBy { it.first }.take(60).forEach { k.log("LOW %.2f %s".format(it.first, it.second)) }
        need.forEach { (a, b) -> k.log("NEEDS $a %.2f".format(b)) }
        k.log("DRAWING slowest ${slow / 1_000_000} ms, all ${sum / 1_000_000} ms")
        for (dark in listOf(false, true)) { val cols = 6; val rows = (all.size + cols - 1) / cols; val W = 328; val s = Bitmap.createBitmap(cols * (W + 8), rows * 198, Bitmap.Config.ARGB_8888); val c = Canvas(s); c.drawColor(if (dark) 0xFF121311.toInt() else 0xFFEDEDE7.toInt())
            all.forEachIndexed { i, x -> val b = FaceArt.draw(x, dark, W, 190); c.drawBitmap(b, i % cols * (W + 8f), i / cols * 198f, Paint()); b.recycle() }
            java.io.File(k.dir, "sheet_${if (dark) "dark" else "light"}.webp").outputStream().use { s.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) } }
    }

    @Test fun faces() {
        k = QaKit(v); k.log("today ${Dates.today()} ${k.app.resources.displayMetrics} text ${k.app.resources.configuration.fontScale} sdk ${android.os.Build.VERSION.SDK_INT}")
        if (part == "art") { k.step("art") { art() }; k.log("END"); return }
        k.step("seed") { k.seed(emptyList()) { c -> fill(c, "all") } }
        k.step("first") { fresh(); k.log("SAVED " + saved()); k.log("ORDER " + CardsFace.last!!.cards.map { it.first.key }); val f = worn()
            ok("a bank's first card has its first face", setOf(f[H], f[H2]) == setOf("HDFC.navy", "HDFC.sky") && f[I] == "ICICI.ember" && f[A] == "AXIS.midnight-wine", f); ok("no two alike", f.values.toSet().size == f.size); ok("an unknown bank gets a plain one", f[C] == "PLAIN.ink")
            ok("it is written down", f.all { (a, b) -> k.prefs("zelu_card_faces").getString(a, null)?.endsWith(":$b") == true }) }
        for ((skin, dark) in Skin.entries.flatMap { listOf(it to false, it to true) }) { val t = (if (skin == Skin.FLICKBOOK) "flick" else "chit") + "_" + (if (dark) "dark" else "light")
            k.step("deck $t") { fresh(skin, dark); k.shot("top_$t"); held(-.45f, "held_$t"); for (i in 1..6) { next(); k.picture("card${i}_$t"); k.dump("card${i}_$t"); k.log("CARD $i " + said()) } }
            k.step("details $t") { fresh(skin, dark, H); details(); k.shot("details_$t"); toPicker(); k.shot("picker_$t"); k.back() } }
        k.step("pick") { fresh(card = H); val before = worn(); details(); toPicker(); ok("four faces, one is on", listOf("Navy", "Sky", "Cocoa gold", "Plum").all { choice(it) != null } && listOf("Navy", "Sky", "Cocoa gold", "Plum").count { choice(it)?.config?.getOrNull(SemanticsProperties.Selected) == true } == 1)
            pick("Plum"); k.shot("picked"); ok("a press puts it on", choice("Plum")?.config?.getOrNull(SemanticsProperties.Selected) == true && worn()[H] == "HDFC.plum"); k.back(); k.settle(1200); k.shot("picked_deck"); ok("no other card changed", worn().filterKeys { it != H } == before.filterKeys { it != H }, worn()) }
        k.step("stays") { fresh(card = H); ok("your pick is there after a restart", worn()[H] == "HDFC.plum", saved()); k.shot("restart") }
        k.step("newcomer") { Storage.saveRows(k.app, Storage.loadRows(k.app) + row("2026-12-15", "Nykaa", "Shopping", 700.0, "HDFC CC 1003").copy(id = "qfnew")); Storage.confirmShownAccounts(k.app); val before = worn(); fresh(); k.log("ORDER " + CardsFace.last!!.cards.map { it.first.key }); val f = worn(); ok("a new card changes none of yours", before.all { f[it.key] == it.value }, f); ok("and looks like none", f["HDFC CC 1003"] != null && f.values.toSet().size == f.size) }
        k.step("backup") { val had = worn(); val file = Backup.export(k.app); ok("the backup has your faces", file.contains("zelu_card_faces") && file.contains("picked:HDFC:HDFC.plum")); k.prefs("zelu_card_faces").edit().clear().commit(); ok("gone", worn()[H] != "HDFC.plum" || had[H] != "HDFC.plum"); ok("restored", Backup.restore(k.app, file)); fresh(card = H); ok("all faces are back", worn() == had, saved()) }
        k.step("no bill page") { fresh(card = D); k.log("CARD " + said()); details(); toPicker(); k.shot("nobill_page"); ok("a card without a bill has the picker too", node("card-faces") != null); pick("Champagne"); k.back(); k.settle(1200); k.shot("pale_nobill") }
        k.step("pale") { for ((acc, face, name) in listOf(Triple(H, "HDFC.navy", "x"), Triple(S, "SBI.champagne", "pale_soon"), Triple(A, "AXIS.white", "pale_paid"))) { k.ui { val card = CardsFace.last!!.find(acc)!!; CardFacesKept.pick(k.app, card, (FACE_BANKS.flatMap { it.faces }).first { it.id == face }) }; if (name != "x") for (dark in listOf(false, true)) { fresh(dark = dark, card = acc); k.shot(name + (if (dark) "_dark" else "")) } }
            k.ui { CardFacesKept.pick(k.app, CardsFace.last!!.find(H2)!!, PLAIN_FACES.faces[1]) }; fresh(card = H2); k.shot("pale_late"); details(); toPicker(); k.shot("foreign_face") }
        k.step("hidden") { fresh(card = H); k.ui { Privacy.setBalance(k.app, true) }; k.settle(900); k.shot("hidden"); ok("no amount shown while hidden", !Regex("₹[0-9]").containsMatchIn(said())); next(); k.picture("hidden2"); k.ui { Privacy.setBalance(k.app, false) } }
        k.step("theme turns") { fresh(card = H); k.ui { ZTheme.dark = true }; k.settle(1200); k.picture("turned_dark"); k.ui { ZTheme.dark = false }; k.settle(1200); k.picture("turned_light") }
        k.step("one card") { k.seed(emptyList()) { c -> fill(c, "one") }; fresh(); k.shot("one", 2) }
        k.step("messages") { k.seed(listOf(RawSms("AD-HDFCBK-S", "Rs.849.00 spent on HDFC Bank Credit Card ending 1291 at SWIGGY on 2026-12-18:20:11:05. Not you? Call 18002586161", ms("2026-12-18")), RawSms("AX-ICICIT-S", "INR 1,299.00 spent using ICICI Bank Card XX7003 on 17-Dec-26 on AMAZON. Avl Limit: INR 98,701.00. If not you, call 1800 2662", ms("2026-12-17")))) { }; fresh(); k.log("FROM SMS " + worn()); k.shot("from_sms") }
        k.log("left the app: " + k.external.joinToString(" ;; ")); k.log("END")
    }
}
