package com.koolicream.zelu

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Christmas and New Year: the festive look on Home, and the once-a-year planning card. */
internal object NewYear {
    /** Set when the New Year steps finish, so the Fixed plan page shows "Your plan is ready" once. */
    var justPlanned by mutableStateOf(false)

    /** Where you were in the steps and what you picked, kept if you leave and come back. */
    var step = 0
    val ticked = mutableStateMapOf<String, Boolean>()
    val added = mutableStateListOf<Pair<NyStep, FixedItem>>()
    /** Last EMI months you picked, by line; "" means you said you don't know. */
    val ends = mutableStateMapOf<String, String>()
    fun reset() { step = 0; ticked.clear(); added.clear(); ends.clear() }

    private fun md(today: String) = today.substring(5)

    /** 1 for Christmas (20–26 Dec), 2 for New Year (27 Dec – 3 Jan), 0 otherwise. */
    fun festive(today: String): Int = md(today).let { when { it in "12-20".."12-26" -> 1; it >= "12-27" || it <= "01-03" -> 2; else -> 0 } }

    /** The year being planned: next year in December, this year in January. */
    fun planYear(today: String): Int = today.take(4).toInt() + if (today.substring(5, 7) == "12") 1 else 0

    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("zelu_newyear", android.content.Context.MODE_PRIVATE)

    /** The card shows from 26 Dec to 15 Jan. Closed once, it comes back on 1 Jan; closed again, it waits for next year. */
    fun showCard(ctx: android.content.Context, today: String): Boolean {
        val m = md(today)
        if (!(m >= "12-26" || m <= "01-15")) return false
        val y = planYear(today)
        val p = prefs(ctx)
        if (p.getBoolean("done_$y", false)) return false
        val closes = p.getInt("closed_$y", 0)
        val closedOn = p.getString("closedOn_$y", "") ?: ""
        return closes == 0 || (closes == 1 && closedOn.substring(5, 7) == "12" && today.substring(5, 7) == "01")
    }

    fun close(ctx: android.content.Context, today: String) {
        val y = planYear(today)
        val p = prefs(ctx)
        p.edit().putInt("closed_$y", p.getInt("closed_$y", 0) + 1).putString("closedOn_$y", today).apply()
    }

    /** ✕ on the banner: hidden until next year. */
    fun hideYear(ctx: android.content.Context, today: String) { prefs(ctx).edit().putInt("closed_${planYear(today)}", 2).apply() }

    fun finish(ctx: android.content.Context, today: String) { prefs(ctx).edit().putBoolean("done_${planYear(today)}", true).apply() }

    /** Fireworks play on the first open of each day only. */
    fun fireworksToday(ctx: android.content.Context, today: String): Boolean {
        val p = prefs(ctx)
        if (p.getString("fw", "") == today) return false
        p.edit().putString("fw", today).apply()
        return true
    }
}

/** Snow (Christmas) or one short burst of fireworks (New Year) behind the Home card. Nothing with animations off. */
internal fun Modifier.festive(): Modifier = composed {
    val today = Dates.today()
    val mode = NewYear.festive(today)
    if (mode == 0 || noMotion()) return@composed this
    if (mode == 1) {
        val flakes = remember { List(14) { floatArrayOf(Math.random().toFloat(), Math.random().toFloat(), 0.6f + Math.random().toFloat() * 0.8f, 0.5f + Math.random().toFloat() * 0.5f) } }
        val t by rememberInfiniteTransition(label = "snow").animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "fall")
        val col = if (ZTheme.dark) Color.White else Color(0xFF9AA6C8)
        drawBehind {
            flakes.forEach { (x, y0, r, sp) ->
                val y = ((y0 + t * sp) % 1f) * (size.height + 12f) - 6f
                val dx = kotlin.math.sin((t * 6.28f + y0 * 10f)) * 6.dp.toPx()
                drawCircle(col.copy(alpha = 0.55f), r * 2.dp.toPx(), Offset(x * size.width + dx, y))
            }
        }
    } else {
        val ctx = LocalContext.current
        val play = remember { NewYear.fireworksToday(ctx, today) }
        val p = remember { Animatable(if (play) 0f else 2f) }
        LaunchedEffect(Unit) { if (play) p.animateTo(2f, tween(3200, easing = LinearEasing)) }
        val cols = listOf(ZColor.AmberInk, Color(0xFFFF6B6B), ZColor.Accent, Color(0xFF40C057))
        drawBehind {
            if (p.value >= 2f) return@drawBehind
            listOf(0.78f to 0.3f, 0.6f to 0.22f).forEachIndexed { k, (cx, cy) ->
                val f = ((p.value % 1f) - k * 0.3f).coerceIn(0f, 1f)
                if (f <= 0f || f >= 1f) return@forEachIndexed
                val r = 44.dp.toPx() * f
                for (i in 0 until 14) {
                    val a = i / 14f * 6.283f
                    drawCircle(cols[(i + k) % 4].copy(alpha = 1f - f), 2.5.dp.toPx(), Offset(cx * size.width + kotlin.math.cos(a) * r, cy * size.height + kotlin.math.sin(a) * r))
                }
            }
        }
    }
}

/** A little Santa cap for the logo at Christmas, drawn at the logo's top right. */
@Composable internal fun SantaCap(modifier: Modifier) {
    if (NewYear.festive(Dates.today()) != 1) return
    Canvas(modifier.size(22.dp)) {
        val w = size.width; val h = size.height
        val cap = Path().apply { moveTo(w * 0.1f, h * 0.8f); lineTo(w * 0.62f, h * 0.08f); lineTo(w * 0.95f, h * 0.8f); close() }
        drawPath(cap, Color(0xFFD9363E))
        drawRoundRect(Color.White, Offset(0f, h * 0.72f), androidx.compose.ui.geometry.Size(w, h * 0.24f), androidx.compose.ui.geometry.CornerRadius(h * 0.12f))
        drawCircle(Color.White, w * 0.12f, Offset(w * 0.62f, h * 0.1f))
    }
}

internal enum class NyStep { EMI, INSURE, HOME, SAVE, BUDGET }

/** A payment the steps offer: the plan item, its step, and for card bills the usual range (they start unticked). */
internal class NyFound(val item: FixedItem, val step: NyStep, val card: Boolean = false, val low: Double = 0.0, val high: Double = 0.0, val seen: Int = 0,
    /** For a card EMI found from a higher bill: the purchase behind it (or blank), and month · spent · bill to show how. */
    val from: String = "", val why: List<Triple<String, Double, Double>> = emptyList(), val guessed: Boolean = false, val withoutEmi: Boolean = false) {
    val key get() = item.payee + "|" + item.amount.toLong()
}

/** Which step a payment belongs to, from what its payments are categorised as. */
private fun stepOf(name: String, payee: String, save: Boolean, rows: List<Row>): NyStep {
    if (save) return NyStep.SAVE
    val cats = if (payee.isBlank()) emptyList() else rows.filter { (it.counterparty ?: "").equals(payee, ignoreCase = true) }.map { it.category }
    val cat = cats.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""
    val n = name.lowercase()
    return when {
        cat == "EMI" || Regex("\\b(emi|loan)\\b").containsMatchIn(n) -> NyStep.EMI
        cat == "Insurance" || Regex("insurance|\\blic\\b|policy|\\blife\\b").containsMatchIn(n) -> NyStep.INSURE
        cat == "Investment" || Regex("\\bsip\\b|mutual|groww|zerodha|\\bppf\\b|\\bnps\\b").containsMatchIn(n) -> NyStep.SAVE
        else -> NyStep.HOME
    }
}

private fun median(xs: List<Double>): Double = xs.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }

/**
 * What the New Year steps offer. Wider than the Fixed plan's own suggestions: EMIs are found whatever the "Exclude EMI"
 * switch says, two loans with one lender count as two, and credit-card bills come with their usual amount.
 */
internal fun nyFound(rows: List<Row>, plan: List<FixedItem>, month: String, reminders: List<Reminder> = RowOpen.app?.reminders ?: emptyList()): List<NyFound> {
    val since = Dates.shiftMonth(month, -6)
    val recent = rows.filter { it.direction == Dir.DEBIT && it.date.take(7) > since && it.date.take(7) <= month && !it.counterparty.isNullOrBlank() }
    fun inPlan(payee: String, amt: Double) = plan.any { p ->
        p.payee.isNotBlank() && (p.payee.equals(payee, true) || payee.contains(p.payee, true)) && kotlin.math.abs(p.amount - amt) <= amt * 0.15
    }
    val out = ArrayList<NyFound>()
    // EMIs: each lender's payments split into clusters of like amounts, one loan per cluster seen in 3+ of the last 6 months.
    recent.filter { it.category == "EMI" && " CC " !in " ${it.account} " }.groupBy { it.counterparty!! }.forEach { (payee, rs) ->
        val clusters = ArrayList<MutableList<Row>>()
        rs.sortedBy { it.amount }.forEach { r ->
            val c = clusters.lastOrNull()
            if (c != null && r.amount <= median(c.map { it.amount }) * 1.15) c.add(r) else clusters.add(mutableListOf(r))
        }
        clusters.forEach { c ->
            val months = c.map { it.date.take(7) }.distinct().size
            if (months < 3) return@forEach
            val amt = Math.round(median(c.map { it.amount })).toDouble()
            if (inPlan(payee, amt)) return@forEach
            val day = median(c.map { it.date.substring(8, 10).toDouble() }).toInt()
            out.add(NyFound(FixedItem("", niceName(payee), amt, 1, emptySet(), day, payee), NyStep.EMI, seen = months))
        }
    }
    // Card bills, one per card Zelu knows from your spends ("HDFC CC 1234"): the usual bill is the card's usual month of
    // spending. Paying through Cred hides which card was paid, so the spends are the reliable source.
    val cardSpends = rows.filter { it.direction == Dir.DEBIT && it.kind == Kind.EXPENSE && " CC " in " ${it.account} " &&
        it.date.take(7) > since && it.date.take(7) <= month }
    cardSpends.groupBy { it.account }.forEach { (card, rs) ->
        val last4 = card.filter { it.isDigit() }.takeLast(4)
        val bank = card.substringBefore(" CC").trim()
        // EMIs charged on the card: a repeating "EMI" charge of about the same amount, each its own loan.
        val emiRows = rs.filter { Regex("(?i)\\bemi\\b").containsMatchIn(it.raw) || it.category == "EMI" }
        emiRows.groupBy { Math.round(it.amount / 50.0) }.values
            .filter { g -> g.map { it.date.take(7) }.distinct().size >= 2 }.forEach { g ->
                val amt = Math.round(median(g.map { it.amount })).toDouble()
                if (inPlan(card, amt)) return@forEach
                out.add(NyFound(FixedItem("", "Card EMI ··$last4", amt, 1, emptySet(), median(g.map { it.date.substring(8, 10).toDouble() }).toInt(), card),
                    NyStep.EMI, seen = g.map { it.date.take(7) }.distinct().size))
            }
        // No "EMI" in the messages: compare each month's bill with what was spent on the card the month before. A bill
        // higher by about the same amount month after month is an EMI; a big buy just before it is probably what turned into one.
        var converted: Row? = null
        var emiFound = false
        if (emiRows.isEmpty() && last4.isNotEmpty()) cardEmiFromBills(card, last4, rs, rows, reminders, month)?.let { (e, buy, why) ->
            emiFound = true
            converted = buy?.first
            if (!inPlan(card, e)) out.add(NyFound(FixedItem("", "Card EMI ··$last4", e, 1, emptySet(), 5, card, ends = buy?.second ?: ""),
                NyStep.EMI, seen = why.size, from = buy?.first?.let { b -> niceName(b.counterparty ?: "") + " " + compactMoney(b.amount) + " · " + MONTH_ABBR[b.date.substring(5, 7).toInt() - 1] } ?: "",
                why = why, guessed = buy != null))
        }
        val perMonth = (rs - emiRows.toSet() - listOfNotNull(converted).toSet()).groupBy { it.date.take(7) }.mapValues { (_, v) -> v.sumOf { it.amount } }
        if (perMonth.size < 2) return@forEach
        val amt = Math.round(median(perMonth.values.toList()) / 100.0) * 100.0
        if (amt <= 0 || inPlan(card, amt)) return@forEach
        // The bill usually goes out the month after: use the day you usually pay it, else the 5th.
        val payDays = recent.filter { it.category == "Card bill" && (last4.isNotEmpty() && last4 in it.raw) }.map { it.date.substring(8, 10).toDouble() }
        out.add(NyFound(FixedItem("", (if (bank.isNotBlank()) "$bank card" else "Card") + " ··$last4", amt, 1, emptySet(),
            if (payDays.isEmpty()) 5 else median(payDays).toInt(), card), NyStep.EMI, card = true,
            low = perMonth.values.min(), high = perMonth.values.max(), seen = perMonth.size, withoutEmi = emiFound || emiRows.isNotEmpty()))
    }
    // Everything else the Fixed plan would suggest, put in its step.
    val taken = out.map { it.item.payee.lowercase() }.toSet()
    FixedPlan.suggestions(rows, plan, emptySet(), month).forEach { s ->
        val i = s.item
        if (i.payee.lowercase() in taken) return@forEach
        val st = stepOf(i.name, i.payee, false, rows)
        if (st == NyStep.EMI && rows.any { it.category == "EMI" && it.counterparty == i.payee }) return@forEach
        out.add(NyFound(i, st, seen = s.times))
    }
    return out
}

/** ₹1,20,000 → "₹1.2L", ₹45,000 → "₹45k". */
private fun compactMoney(v: Double): String = when {
    v >= 100000 -> "₹" + String.format(java.util.Locale.US, "%.1f", v / 100000).removeSuffix(".0") + "L"
    v >= 1000 -> "₹" + String.format(java.util.Locale.US, "%.0f", v / 1000) + "k"
    else -> money(v)
}

/**
 * A card EMI read from the bills: each month's bill (the card's "payment received", else its statement) less what was spent
 * on the card the month before. Three or more months in a row higher by about the same amount (within 15%) is an EMI of that
 * amount. A single big spend in the month before it began, about that amount times 3–24 months (up to 15% interest), is
 * taken as the purchase that became the EMI, and gives its last month. Returns (EMI, purchase and last month, month · spent · bill).
 */
private fun cardEmiFromBills(card: String, last4: String, spends: List<Row>, rows: List<Row>, reminders: List<Reminder>, month: String):
    Triple<Double, Pair<Row, String>?, List<Triple<String, Double, Double>>>? {
    val months = (6 downTo 0).map { Dates.shiftMonth(month, -it) }
    val paid = rows.filter { it.direction == Dir.CREDIT && it.category == "Card bill" && it.account == card }.groupBy { it.date.take(7) }.mapValues { (_, v) -> v.sumOf { it.amount } }
    val stated = reminders.filter { (it.minAmount != null || " CC " in " ${it.account} ") && it.account.endsWith(last4) }
        .groupBy { it.dueDate.take(7) }.mapValues { (_, v) -> v.maxOf { it.amount } }
    val spent = spends.groupBy { it.date.take(7) }.mapValues { (_, v) -> v.sumOf { it.amount } }
    // month → (spent the month before, bill this month)
    val pairs = months.drop(1).mapNotNull { m ->
        val bill = paid[m] ?: stated[m] ?: return@mapNotNull null
        Triple(m, spent[Dates.shiftMonth(m, -1)] ?: 0.0, bill)
    }
    // The newest run of months, back from the latest, whose extra stays within 15% of its middle value.
    val run = ArrayList<Triple<String, Double, Double>>()
    for (t in pairs.asReversed()) {
        val extra = t.third - t.second
        if (extra < 500) break
        val mid = if (run.isEmpty()) extra else median(run.map { it.third - it.second })
        if (kotlin.math.abs(extra - mid) > mid * 0.15) break
        run.add(0, t)
    }
    if (run.size < 3) return null
    val emi = Math.round(median(run.map { it.third - it.second }) / 10.0) * 10.0
    val start = run.first().first
    // The purchase: the biggest single spend in the two months before the extra began that fits EMI × months.
    val before = setOf(Dates.shiftMonth(start, -1), Dates.shiftMonth(start, -2))
    val buy = spends.filter { it.date.take(7) in before && it.amount >= emi * 2.5 }.sortedByDescending { it.amount }.firstNotNullOfOrNull { b ->
        listOf(3, 6, 9, 12, 18, 24).firstOrNull { n -> emi * n in b.amount * 0.97..b.amount * 1.15 }?.let { n -> b to Dates.shiftMonth(start, n - 1) }
    }
    val shown = (listOfNotNull(Dates.shiftMonth(start, -1).let { pm -> pairs.firstOrNull { it.first == pm } }) + run)
    return Triple(emi, buy, shown.map { (m, sp, bill) -> Triple(m, sp, bill) })
}

/** Home banner from 26 Dec to 15 Jan: what Zelu found, Start or Later. */
@Composable internal fun NewYearCard(rows: List<Row>, onStart: () -> Unit) {
    val ctx = LocalContext.current
    val today = Dates.today()
    var shown by remember { mutableStateOf(NewYear.showCard(ctx, today)) }
    if (!shown) return
    val year = NewYear.planYear(today).toString()
    val plan = RowOpen.app?.fixedPlan ?: emptyList()
    val found = remember(rows, plan) { nyFound(rows, plan, Dates.todayMonth()) }
    val emis = found.count { it.step == NyStep.EMI && !it.card }
    val ins = found.count { it.step == NyStep.INSURE }
    val cards = found.count { it.card }
    val navy = Color(0xFF1F2A44); val gold = Color(0xFFF5C76A)
    val sparks = remember { List(18) { floatArrayOf(0.4f + Math.random().toFloat() * 0.58f, Math.random().toFloat() * 0.55f, 0.3f + Math.random().toFloat() * 0.6f) } }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).lift(zRound(24.dp), 2)
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(navy, Color(0xFF2D3F6B))), zRound(24.dp))
        .drawBehind { sparks.forEach { (x, y, a) -> drawCircle(gold.copy(alpha = a), 2.dp.toPx(), Offset(x * size.width, y * size.height)) } }
        .padding(20.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text(year, color = Color(0xFF3A2A08), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, fontFamily = ZStyle.num,
                modifier = Modifier.background(gold, zRound(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.ny_card_title, year), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            val chips = listOfNotNull(
                if (emis > 0) pluralStringResource(R.plurals.ny_found_emi, emis, emis) else null,
                if (ins > 0) pluralStringResource(R.plurals.ny_found_ins, ins, ins) else null,
                if (cards > 0) pluralStringResource(R.plurals.ny_found_card, cards, cards) else null)
            if (chips.isNotEmpty()) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { Text(it, color = Color.White, fontSize = 12.sp, maxLines = 1,
                    modifier = Modifier.background(Color.White.copy(alpha = 0.12f), zRound(999.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(48.dp).zPress().background(Color.White, zRound(24.dp)).clickable { onStart() }, contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.ny_start), color = navy, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.height(48.dp).clip(zRound(24.dp)).clickable { NewYear.close(ctx, today); shown = false }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.ny_later), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(40.dp).clip(zRound(20.dp)).clickable { NewYear.hideYear(ctx, today); shown = false },
            contentAlignment = Alignment.Center) {
            Text("✕", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.spoken(stringResource(R.string.ny_close)))
        }
    }
}

/** The New Year steps: loans and card bills, insurance, household, savings, then the everyday budget. Ends on the Fixed plan. */
@Composable internal fun NewYearPage(rows: List<Row>, plan: List<FixedItem>, budget: Double,
    onFinish: (List<FixedItem>, Double) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val today = Dates.today()
    val year = NewYear.planYear(today).toString()
    val steps = NyStep.values()
    var step by remember { mutableStateOf(NewYear.step) }
    val found = remember(rows, plan) { nyFound(rows, plan, Dates.todayMonth()) }
    val ticked = NewYear.ticked
    val added = NewYear.added
    var budgetText by remember { mutableStateOf(if (budget > 0) budget.toLong().toString() else "") }
    var leaving by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var endFor by remember { mutableStateOf<Pair<String, FixedItem>?>(null) }
    // A loan's last EMI: what you picked here, else what the plan or the Loans page already knows.
    val known = remember(rows) { mutableMapOf<String, String>() }
    fun autoEnd(payee: String): String = if (payee.isBlank()) "" else known.getOrPut(payee) { LoanBook.get(ctx, payee)?.let { LoanBook.endMonth(it) } ?: "" }
    fun endOf(key: String, i: FixedItem): Pair<String, Boolean> = NewYear.ends[key]?.let { it to false } ?: i.ends.ifBlank { autoEnd(i.payee) }.let { it to (i.ends.isBlank() && it.isNotBlank()) }
    fun go(k: Int) { step = k; NewYear.step = k }
    fun on(f: NyFound) = ticked[f.key] ?: !f.card
    BackHandler { if (step > 0) go(step - 1) else leaving = true }
    val s = steps[step]
    fun finish() {
        val now = System.currentTimeMillis()
        val picked = found.filter { on(it) }.mapIndexed { k, f -> f.item.copy(id = "f${now + k}", save = f.step == NyStep.SAVE,
            ends = if (f.step == NyStep.EMI && !f.card) endOf(f.key, f.item).first else "") }
        val extra = added.mapIndexed { k, (st, i) -> i.copy(id = "f${now + 500 + k}", save = st == NyStep.SAVE,
            ends = if (st == NyStep.EMI) endOf("add:" + i.name + i.amount, i).first else "") }
        NewYear.finish(ctx, today)
        NewYear.justPlanned = true
        NewYear.reset()
        onFinish(picked + extra, budgetText.toDoubleOrNull() ?: budget)
    }
    fun stepName(x: NyStep) = when (x) { NyStep.EMI -> R.string.ny_emi_short; NyStep.INSURE -> R.string.ny_ins_t; NyStep.HOME -> R.string.ny_home_t
        NyStep.SAVE -> R.string.ny_save_t; NyStep.BUDGET -> R.string.ny_budget_t }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 180.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TopIcon(stringResource(R.string.back), onClick = { if (step > 0) go(step - 1) else leaving = true }) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ny_card_title, year), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        MutedText(stringResource(R.string.ny_step_of, step + 1, steps.size) + " · " + stringResource(stepName(s)), 12, oneLine = true)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.indices.forEach { k -> Box(Modifier.weight(1f).height(4.dp).background(if (k <= step) ZColor.Accent else ZColor.Line, zRound(2.dp))) }
                }
                Spacer(Modifier.height(24.dp))
                Text(stringResource(when (s) { NyStep.EMI -> R.string.ny_emi_t; NyStep.INSURE -> R.string.ny_ins_t; NyStep.HOME -> R.string.ny_home_t
                    NyStep.SAVE -> R.string.ny_save_t; NyStep.BUDGET -> R.string.ny_budget_t }), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (s != NyStep.EMI) Spacer(Modifier.height(4.dp))
                if (s != NyStep.EMI) MutedText(stringResource(when (s) { NyStep.INSURE -> R.string.ny_ins_s; NyStep.HOME -> R.string.ny_home_s
                    NyStep.SAVE -> R.string.ny_save_s; else -> R.string.ny_budget_s }), 14)
            }
            if (s == NyStep.BUDGET) item {
                Spacer(Modifier.height(16.dp))
                BasicTextField(value = budgetText, onValueChange = { v -> budgetText = v.filter { it.isDigit() }.take(8) }, singleLine = true,
                    textStyle = TextStyle(color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num), cursorBrush = SolidColor(ZColor.Accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { Text("₹ ", color = ZColor.Muted, fontSize = 22.sp); inner() } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).lift(zRound(16.dp), 1).zCard(zRound(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp))
                Spacer(Modifier.height(12.dp))
                val newItems = found.filter { on(it) }.map { it.item } + added.map { it.second }
                MutedText(stringResource(R.string.ny_budget_note, money(FixedPlan.setAside(plan + newItems))), 13)
            } else {
                val have = plan.filter { stepOf(it.name, it.payee, it.save, rows) == s }
                val offer = found.filter { it.step == s && !it.card }
                val cards = found.filter { it.step == s && it.card }
                val mine = added.filter { it.first == s }
                item {
                    if (have.isNotEmpty() || offer.isNotEmpty() || mine.isNotEmpty()) {
                        if (s == NyStep.EMI) NyGroupTitle(stringResource(R.string.ny_group_emi), null)
                        Spacer(Modifier.height(if (s == NyStep.EMI) 0.dp else 16.dp))
                        NyCard {
                            val loans = s == NyStep.EMI
                            have.forEach { i -> NyLine(i.name, i.payee, nyDaySub(i) + " · " + stringResource(R.string.ny_in_plan_lc), i.amount, null, null, inPlan = true) {}
                                if (loans) endOf("plan:" + i.id, i).let { (e, auto) -> NyEndRow(e, if (auto) R.string.ny_from_loans else null) { endFor = ("plan:" + i.id) to i } } }
                            offer.forEach { f -> NyLine(f.item.name, f.item.payee, f.from.ifBlank { nyDaySub(f.item) }, f.item.amount, null, on(f)) { ticked[f.key] = !on(f) }
                                if (loans && on(f)) endOf(f.key, f.item).let { (e, auto) ->
                                    val guessed = f.guessed && NewYear.ends[f.key] == null
                                    NyEndRow(e, if (guessed) R.string.ny_guessed else if (auto) R.string.ny_from_loans else null) { endFor = f.key to f.item } }
                                if (f.why.isNotEmpty() && on(f)) NyWhy(f, onNot = { ticked[f.key] = false }, onEnd = { endFor = f.key to f.item }) }
                            mine.forEach { (_, i) -> NyLine(i.name, "", nyDaySub(i) + " · " + stringResource(R.string.ny_added), i.amount, null, true) { added.removeAll { it.second === i } }
                                if (loans) endOf("add:" + i.name + i.amount, i).let { (e, _) -> NyEndRow(e, null) { endFor = ("add:" + i.name + i.amount) to i } } }
                        }
                    } else {
                        Spacer(Modifier.height(16.dp))
                        NyCard { Box(Modifier.padding(vertical = 16.dp)) { MutedText(stringResource(R.string.ny_none_found), 13) } }
                    }
                    if (cards.isNotEmpty()) {
                        var info by remember { mutableStateOf(false) }
                        Row(Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.ny_group_cards), color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.size(32.dp).clip(zRound(16.dp)).clickable { info = !info }, contentAlignment = Alignment.Center) {
                                Text("ⓘ", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.spoken(stringResource(R.string.ny_cards_info)))
                            }
                        }
                        if (info) Box(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)) { MutedText(stringResource(R.string.ny_cards_note), 12) }
                        NyCard {
                            cards.forEach { f -> NyLine(f.item.name, f.item.payee, stringResource(R.string.fixed_day_n, f.item.day), f.item.amount,
                                if (f.withoutEmi) stringResource(R.string.ny_without_emi) else null, on(f), approx = true) { ticked[f.key] = !on(f) } }
                        }
                    }
                    // Add one Zelu didn't find.
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(zRound(16.dp)).clickable { adding = true }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("＋  " + stringResource(nyAddTitle(s)), color = ZColor.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // Pinned to the bottom so it is always in sight: what this step adds, then Next.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().lift(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), 2)
            .background(ZColor.Card, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            if (s != NyStep.BUDGET) {
                val adds = found.filter { it.step == s && on(it) }.sumOf { FixedPlan.share(it.item) } + added.filter { it.first == s }.sumOf { FixedPlan.share(it.second) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { MutedText(stringResource(R.string.ny_step_adds), 13) }
                    Text(stringResource(R.string.fixed_per_month, money(adds)), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num)
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    Box(Modifier.height(52.dp).clip(zRound(26.dp)).border(1.5.dp, ZColor.Line, zRound(26.dp)).clickable { go(step - 1) }.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.back), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                PrimaryButton(if (s == NyStep.BUDGET) stringResource(R.string.ny_finish) else stringResource(R.string.ny_next_to, stringResource(stepName(steps[step + 1]))),
                    enabled = true, modifier = Modifier.weight(1f)) {
                    if (s == NyStep.BUDGET) finish() else go(step + 1)
                }
            }
        }
    }
    endFor?.let { (key, item) ->
        NyEndSheet(item.name, item.amount, endOf(key, item).first, onDismiss = { endFor = null }) { v ->
            NewYear.ends[key] = v
            // A loan already in the plan is changed right away.
            if (key.startsWith("plan:")) RowOpen.app?.saveFixedItem(item.copy(ends = v))
            endFor = null
        }
    }
    if (adding) NyAddSheet(s, (plan.map { it.name } + found.filter { on(it) }.map { it.item.name } + added.map { it.second.name }).map { it.lowercase() }, onDismiss = { adding = false }) { added.add(s to it); adding = false }
    if (leaving) androidx.compose.material3.AlertDialog(onDismissRequest = { leaving = false }, containerColor = ZColor.Card,
        title = { Text(stringResource(R.string.ny_leave_t), color = ZColor.Ink) },
        text = { Text(stringResource(R.string.ny_leave_s), color = ZColor.InkSoft) },
        confirmButton = { QuietButton(stringResource(R.string.ny_stay), color = ZColor.Accent) { leaving = false } },
        dismissButton = { QuietButton(stringResource(R.string.ny_leave)) { leaving = false; onBack() } })
}

@Composable private fun everyText(every: Int): String = stringResource(when (every) { 1 -> R.string.fixed_every_month; 3 -> R.string.ny_every3; 6 -> R.string.fixed_half_yearly; else -> R.string.ny_yearly })

@Composable private fun nyDaySub(i: FixedItem): String =
    if (i.every <= 1) stringResource(R.string.fixed_day_n, i.day) else i.months.sorted().joinToString(" · ") { MONTH_ABBR[it - 1] }

private fun nyAddTitle(s: NyStep) = when (s) { NyStep.EMI -> R.string.ny_add_emi; NyStep.INSURE -> R.string.ny_add_ins; NyStep.HOME -> R.string.ny_add_home; else -> R.string.ny_add_save }

@Composable private fun NyGroupTitle(t: String, extra: String?) {
    Row(Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp)) {
        Text(t, color = ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (extra != null) Text(" · $extra", color = ZColor.Muted, fontSize = 13.sp)
    }
}

@Composable private fun NyCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().lift(zRound(20.dp), 1).zCard(zRound(20.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
}

/** One payment: logo, name, day, amount (≈ and a range for card bills) and its tick. In-plan ones carry a green tag and can't be unticked. */
@Composable private fun NyLine(name: String, payee: String, sub: String, amount: Double, range: String?, on: Boolean?, inPlan: Boolean = false, approx: Boolean = false, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (on != null) Modifier.clickable { onTap() } else Modifier).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        MerchantTile(payee.ifBlank { name }, "", 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sub, color = ZColor.Muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text((if (approx) "≈ " else "") + money(amount), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num, maxLines = 1)
            if (range != null) Text(range, color = ZColor.Muted, fontSize = 11.sp, fontFamily = ZStyle.num, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        when {
            inPlan -> Box(Modifier.size(24.dp).background(ZColor.IncomeSoft, zRound(12.dp)), contentAlignment = Alignment.Center) {
                Text("✓", color = ZColor.Income, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Unspoken) }
            on == true -> Box(Modifier.size(24.dp).background(ZColor.Accent, zRound(12.dp)), contentAlignment = Alignment.Center) {
                Text("✓", color = ZColor.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Unspoken) }
            else -> Box(Modifier.size(24.dp).border(2.dp, ZColor.Line, zRound(12.dp)))
        }
    }
}

/** The sheet for a payment Zelu didn't find: quick picks, name, a big amount, how often and the day. */
@Composable private fun NyAddSheet(s: NyStep, taken: List<String>, onDismiss: () -> Unit, onAdd: (FixedItem) -> Unit) {
    val gap = rememberBarGap()
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var every by remember { mutableStateOf(if (s == NyStep.INSURE) 12 else 1) }
    var day by remember { mutableStateOf(5) }
    // Common ones for this step: icon, name, how often. Anything you already have is left out.
    val all = androidx.compose.ui.res.stringArrayResource(when (s) { NyStep.EMI -> R.array.ny_picks_emi; NyStep.INSURE -> R.array.ny_picks_ins; NyStep.HOME -> R.array.ny_picks_home; else -> R.array.ny_picks_save })
        .map { it.split("|").let { p -> Triple(p[0], p[1], p[2].toInt()) } }
    val picks = all.filter { (_, n, _) -> taken.none { t -> t.contains(n.lowercase()) || n.lowercase().contains(t) } }
    val hidden = all.size - picks.size
    val still = noMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().measureBarGap(gap).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(shown,
                enter = androidx.compose.animation.slideInVertically(tween(if (still) 0 else 300, easing = ZEaseOut)) { it }) {
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                Column(Modifier.fillMaxWidth().lift(shape, 3).zCard(shape)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
                    .heightIn(max = 760.dp).padding(bottom = gap.value).imePadding()) {
                  // The form scrolls; Cancel and Add stay pinned under it.
                  Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).background(ZColor.Line, zRound(2.dp)))
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(nyAddTitle(s)), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (picks.isNotEmpty()) {
                        SheetLabel(stringResource(R.string.ny_quick))
                        picks.chunked(3).forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                line.forEach { (icon, n, e) ->
                                    val sel = name == n
                                    Column(Modifier.weight(1f).clip(zRound(16.dp)).background(if (sel) ZColor.Accent.copy(alpha = 0.12f) else ZColor.Paper)
                                        .border(2.dp, if (sel) ZColor.Accent else Color.Transparent, zRound(16.dp)).zPress()
                                        .clickable { name = n; every = e }.padding(vertical = 12.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(40.dp).background(ZColor.Card, zRound(20.dp)), contentAlignment = Alignment.Center) { Text(icon, fontSize = 20.sp, modifier = Unspoken) }
                                        Spacer(Modifier.height(6.dp))
                                        Text(n, color = ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Text(everyText(e).lowercase(), color = ZColor.Muted, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (hidden > 0) MutedText(pluralStringResource(R.plurals.ny_hidden, hidden, hidden), 12)
                    }
                    SheetLabel(stringResource(R.string.ny_name))
                    val field = Modifier.fillMaxWidth().heightIn(min = 56.dp).background(ZColor.Paper, zRound(16.dp)).padding(horizontal = 16.dp, vertical = 16.dp)
                    BasicTextField(name, { name = it.take(40) }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(ZColor.Accent), modifier = field,
                        decorationBox = { inner -> Box { if (name.isEmpty()) Text(stringResource(when (s) { NyStep.EMI -> R.string.ny_name_hint; NyStep.INSURE -> R.string.ny_hint_ins; NyStep.HOME -> R.string.ny_hint_home; else -> R.string.ny_hint_save }), color = ZColor.Muted, fontSize = 16.sp); inner() } })
                    SheetLabel(stringResource(R.string.ny_amount))
                    BasicTextField(amount, { v -> amount = v.filter { it.isDigit() }.take(8) }, singleLine = true,
                        textStyle = TextStyle(color = ZColor.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = ZStyle.num),
                        cursorBrush = SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).background(ZColor.Paper, zRound(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                        decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { Text("₹ ", color = ZColor.Muted, fontSize = 22.sp); inner() } })
                    SheetLabel(stringResource(R.string.ny_how_often))
                    // A segmented control: the picked one lifts onto a white pill.
                    Row(Modifier.fillMaxWidth().background(ZColor.Paper, zRound(14.dp)).padding(4.dp)) {
                        listOf(1, 3, 12).forEach { e ->
                            val sel = every == e
                            Box(Modifier.weight(1f).heightIn(min = 44.dp).then(if (sel) Modifier.lift(zRound(10.dp), 1).background(ZColor.Card, zRound(10.dp)) else Modifier)
                                .clip(zRound(10.dp)).clickable { every = e }.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(everyText(e), color = if (sel) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                    SheetLabel(stringResource(R.string.ny_day))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5, 7, 10, 12, 15, 18, 20, 25, 28).forEach { d ->
                            val sel = day == d
                            Box(Modifier.size(44.dp).background(if (sel) ZColor.Accent else ZColor.Paper, zRound(22.dp)).clip(zRound(22.dp)).clickable { day = d },
                                contentAlignment = Alignment.Center) {
                                Text(d.toString(), color = if (sel) ZColor.AccentInk else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                  }
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    val ok = name.isNotBlank() && amt > 0
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        QuietButton(stringResource(R.string.cancel)) { onDismiss() }
                        Spacer(Modifier.width(8.dp))
                        PrimaryButton(if (ok) stringResource(R.string.ny_add_amount, money(amt), everyText(every).lowercase()) else stringResource(R.string.ny_add), enabled = ok, modifier = Modifier.weight(1f)) {
                            val first = (Dates.todayMonth().substring(5, 7).toInt() % 12) + 1
                            onAdd(FixedItem("", name.trim(), amt, every, FixedPlan.monthsFrom(every, first), day))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SheetLabel(t: String) {
    Spacer(Modifier.height(16.dp))
    Text(t, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
}

private fun monthsLeft(end: String): Int = LoanBook.monthsBetween(Dates.todayMonth(), end).coerceAtLeast(0)

@Composable private fun monthYear(m: String): String = MONTH_ABBR[m.substring(5, 7).toInt() - 1] + " " + m.take(4)

/** Under a loan: "Last EMI … May 2027 ›" (with "guessed" or "from Loans" when Zelu filled it), or "Add ›". The whole row opens the picker. */
@Composable private fun NyEndRow(end: String, tag: Int?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(zRound(12.dp)).clickable { onClick() }.padding(start = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.ny_last_emi), color = ZColor.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(if (end.isBlank()) stringResource(R.string.ny_add_end) else monthYear(end) + (tag?.let { " · " + stringResource(it) } ?: ""),
            color = if (end.isBlank()) ZColor.Accent else ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num, maxLines = 1)
        Text("  ›", color = ZColor.Muted, fontSize = 16.sp, modifier = Unspoken)
    }
}

/** "How Zelu found this": the card's bills against its spends, in plain words, with Not an EMI and Change end month. */
@Composable private fun NyWhy(f: NyFound, onNot: () -> Unit, onEnd: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text(stringResource(R.string.ny_how_found) + if (open) " ▴" else " ▾", color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 52.dp).heightIn(min = 40.dp).clip(zRound(8.dp)).clickable { open = !open }.padding(vertical = 10.dp))
    if (!open) return
    Column(Modifier.fillMaxWidth().padding(start = 52.dp, bottom = 12.dp).background(ZColor.Paper, zRound(14.dp)).padding(12.dp)) {
        Row { listOf(f.item.name.replace("Card EMI", "Card"), stringResource(R.string.ny_spent), stringResource(R.string.ny_bill)).forEachIndexed { k, t ->
            Text(t, color = ZColor.Muted, fontSize = 12.sp, modifier = Modifier.weight(if (k == 0) 1.4f else 1f), textAlign = if (k == 0) null else androidx.compose.ui.text.style.TextAlign.End) } }
        val e = f.item.amount
        f.why.forEach { (m, sp, bill) ->
            val high = bill - sp >= e * 0.85
            Row(Modifier.padding(top = 6.dp)) {
                Text(MONTH_ABBR[m.substring(5, 7).toInt() - 1], color = ZColor.Ink, fontSize = 13.sp, modifier = Modifier.weight(1.4f))
                Text(money(sp), color = ZColor.Ink, fontSize = 13.sp, fontFamily = ZStyle.num, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text(money(bill), color = if (high) ZColor.Accent else ZColor.Ink, fontSize = 13.sp, fontWeight = if (high) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = ZStyle.num, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        Spacer(Modifier.height(8.dp))
        val start = f.why.firstOrNull { it.third - it.second >= e * 0.85 }?.first ?: ""
        val startName = if (start.isNotBlank()) MONTH_ABBR[start.substring(5, 7).toInt() - 1] else ""
        MutedText(if (f.from.isNotBlank() && f.item.ends.isNotBlank()) stringResource(R.string.ny_why_buy, money(e), startName, f.from, monthYear(f.item.ends))
            else stringResource(R.string.ny_why_plain, money(e), startName), 12)
        Row {
            QuietButton(stringResource(R.string.ny_not_emi), color = ZColor.Accent) { onNot() }
            QuietButton(stringResource(R.string.ny_change_end), color = ZColor.Accent) { onEnd() }
        }
    }
}

/** The last-EMI picker: year tabs, a month grid (past months greyed), a live line on what is left, Don't know and the pinned button. */
@Composable private fun NyEndSheet(name: String, amount: Double, initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val gap = rememberBarGap()
    val now = Dates.todayMonth()
    val y0 = now.take(4).toInt() + if (now.endsWith("-12")) 1 else 0
    var pick by remember { mutableStateOf(initial) }
    val years = listOf(y0, y0 + 1, y0 + 2)
    var tab by remember { mutableStateOf(initial.takeIf { it.isNotBlank() }?.take(4)?.toInt()?.let { y -> years.indexOf(y).takeIf { it >= 0 } ?: 3 } ?: 0) }
    val still = noMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().measureBarGap(gap).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter) {
            androidx.compose.animation.AnimatedVisibility(shown,
                enter = androidx.compose.animation.slideInVertically(tween(if (still) 0 else 300, easing = ZEaseOut)) { it }) {
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                Column(Modifier.fillMaxWidth().lift(shape, 3).zCard(shape)
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
                    .padding(bottom = gap.value)) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).background(ZColor.Line, zRound(2.dp)))
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.ny_end_q, name), color = ZColor.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth().background(ZColor.Paper, zRound(14.dp)).padding(4.dp)) {
                            (years.map { it.toString() } + stringResource(R.string.ny_later_years)).forEachIndexed { k, t ->
                                val sel = tab == k
                                Box(Modifier.weight(1f).heightIn(min = 40.dp).then(if (sel) Modifier.lift(zRound(10.dp), 1).background(ZColor.Card, zRound(10.dp)) else Modifier)
                                    .clip(zRound(10.dp)).clickable { tab = k }, contentAlignment = Alignment.Center) {
                                    Text(t, color = if (sel) ZColor.Ink else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        // Twelve months of the picked year, or later years (counted to their December).
                        val cells = if (tab < 3) (1..12).map { m -> "${years[tab]}-%02d".format(m) to MONTH_ABBR[m - 1] }
                            else (y0 + 3..y0 + 10).map { y -> "$y-12" to (if (y == y0 + 10) "$y+" else "$y") }
                        cells.chunked(4).forEach { line ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                line.forEach { (v, t) ->
                                    val past = v <= now
                                    val sel = pick == v
                                    Box(Modifier.weight(1f).height(48.dp).graphicsLayer { alpha = if (past) 0.35f else 1f }.zPress()
                                        .background(if (sel) ZColor.Accent else ZColor.Paper, zRound(14.dp)).clip(zRound(14.dp))
                                        .clickable(enabled = !past) { pick = v }, contentAlignment = Alignment.Center) {
                                        Text(t, color = if (sel) ZColor.AccentInk else ZColor.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (pick.isBlank()) stringResource(R.string.ny_end_pick) else stringResource(R.string.ny_end_live, monthsLeft(pick), money(monthsLeft(pick) * amount)),
                            color = ZColor.Ink, fontSize = 13.sp, fontFamily = ZStyle.num,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).background(ZColor.Accent.copy(alpha = 0.1f), zRound(14.dp)).padding(horizontal = 16.dp, vertical = 14.dp))
                        Spacer(Modifier.height(16.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line))
                    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        QuietButton(stringResource(R.string.ny_dont_know)) { onPick("") }
                        Spacer(Modifier.width(8.dp))
                        PrimaryButton(if (pick.isBlank()) stringResource(R.string.ny_choose_month) else stringResource(R.string.ny_last_in, monthYear(pick)),
                            enabled = pick.isNotBlank(), modifier = Modifier.weight(1f)) { onPick(pick) }
                    }
                }
            }
        }
    }
}
