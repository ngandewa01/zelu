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

/** Home card from 26 Dec to 15 Jan: plan the year in a few steps. */
@Composable internal fun NewYearCard(onStart: () -> Unit) {
    val ctx = LocalContext.current
    val today = Dates.today()
    var shown by remember { mutableStateOf(NewYear.showCard(ctx, today)) }
    if (!shown) return
    val year = NewYear.planYear(today).toString()
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).lift(zRound(20.dp), 1).zCard(zRound(20.dp)).clickable { onStart() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(year, color = ZColor.AmberInk, fontWeight = FontWeight.Bold, fontSize = 15.sp, fontFamily = ZStyle.num,
            modifier = Modifier.background(ZColor.AmberSoft, zRound(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ny_card_title, year), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            MutedText(stringResource(R.string.ny_card_sub), 13)
        }
        Box(Modifier.size(40.dp).clickable { NewYear.close(ctx, today); shown = false }, contentAlignment = Alignment.Center) {
            Text("✕", color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.spoken(stringResource(R.string.ny_close)))
        }
    }
}

private enum class NyStep { EMI, INSURE, HOME, SAVE, BUDGET }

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

/** The New Year steps: loans, insurance, household, savings, then the everyday budget. Ends on the Fixed plan. */
@Composable internal fun NewYearPage(rows: List<Row>, plan: List<FixedItem>, budget: Double,
    onFinish: (List<FixedItem>, Double) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val today = Dates.today()
    val year = NewYear.planYear(today).toString()
    var step by remember { mutableStateOf(0) }
    val steps = NyStep.values()
    val found = remember(rows, plan) { FixedPlan.suggestions(rows, plan, emptySet(), Dates.todayMonth()).map { it.item } }
    val ticked = remember { mutableStateMapOf<String, Boolean>() }
    val added = remember { mutableStateListOf<Pair<NyStep, FixedItem>>() }
    var budgetText by remember { mutableStateOf(if (budget > 0) budget.toLong().toString() else "") }
    BackHandler { if (step > 0) step-- else onBack() }
    val s = steps[step]
    fun finish() {
        val now = System.currentTimeMillis()
        val picked = found.filter { i -> ticked[i.payee + i.name] != false }
            .mapIndexed { k, i -> i.copy(id = "f${now + k}", save = stepOf(i.name, i.payee, false, rows) == NyStep.SAVE) }
        val extra = added.mapIndexed { k, (st, i) -> i.copy(id = "f${now + 100 + k}", save = st == NyStep.SAVE) }
        NewYear.finish(ctx, today)
        NewYear.justPlanned = true
        onFinish(picked + extra, budgetText.toDoubleOrNull() ?: budget)
    }
    Box(Modifier.fillMaxSize().zPage()) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).imePadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 40.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TopIcon(stringResource(R.string.back), onClick = { if (step > 0) step-- else onBack() }) { Text("‹", color = ZColor.Ink, fontSize = 22.sp, modifier = Unspoken) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ny_card_title, year), color = ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        MutedText(stringResource(R.string.ny_step_of, step + 1, steps.size), 12)
                    }
                }
                // Progress: one short bar per step.
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.indices.forEach { k -> Box(Modifier.weight(1f).height(4.dp).background(if (k <= step) ZColor.Accent else ZColor.Line, zRound(2.dp))) }
                }
                Spacer(Modifier.height(24.dp))
                Text(stringResource(when (s) { NyStep.EMI -> R.string.ny_emi_t; NyStep.INSURE -> R.string.ny_ins_t; NyStep.HOME -> R.string.ny_home_t
                    NyStep.SAVE -> R.string.ny_save_t; NyStep.BUDGET -> R.string.ny_budget_t }), color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                MutedText(stringResource(when (s) { NyStep.EMI -> R.string.ny_emi_s; NyStep.INSURE -> R.string.ny_ins_s; NyStep.HOME -> R.string.ny_home_s
                    NyStep.SAVE -> R.string.ny_save_s; NyStep.BUDGET -> R.string.ny_budget_s }), 14)
                Spacer(Modifier.height(16.dp))
            }
            if (s == NyStep.BUDGET) item {
                BasicTextField(value = budgetText, onValueChange = { v -> budgetText = v.filter { it.isDigit() }.take(8) }, singleLine = true,
                    textStyle = TextStyle(color = ZColor.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num), cursorBrush = SolidColor(ZColor.Accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner -> Row(verticalAlignment = Alignment.CenterVertically) { Text("₹ ", color = ZColor.Muted, fontSize = 22.sp); inner() } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).zCard(zRound(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp))
                Spacer(Modifier.height(12.dp))
                val newItems = found.filter { ticked[it.payee + it.name] != false } + added.map { it.second }
                MutedText(stringResource(R.string.ny_budget_note, money(FixedPlan.setAside(plan + newItems))), 13)
            } else {
                val have = plan.filter { stepOf(it.name, it.payee, it.save, rows) == s }
                val offer = found.filter { stepOf(it.name, it.payee, false, rows) == s }
                val mine = added.filter { it.first == s }
                item {
                    Column(Modifier.fillMaxWidth().lift(zRound(20.dp), 1).zCard(zRound(20.dp)).padding(horizontal = 16.dp, vertical = 4.dp)) {
                        var first = true
                        fun sep() { first = false }
                        have.forEach { i ->
                            if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line)); sep()
                            NyRow(i.name, stringResource(R.string.ny_in_plan), i.amount, null) {}
                        }
                        offer.forEach { i ->
                            if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line)); sep()
                            val key = i.payee + i.name
                            NyRow(i.name, everyText(i.every), i.amount, ticked[key] != false) { ticked[key] = ticked[key] == false }
                        }
                        mine.forEach { (_, i) ->
                            if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(ZColor.Line)); sep()
                            NyRow(i.name, everyText(i.every), i.amount, true) { added.removeAll { it.second === i } }
                        }
                        if (first) Box(Modifier.padding(vertical = 14.dp)) { MutedText(stringResource(R.string.ny_none_found), 13) }
                    }
                    Spacer(Modifier.height(12.dp))
                    NyAddForm { added.add(s to it) }
                }
            }
            item {
                Spacer(Modifier.height(24.dp))
                PrimaryButton(stringResource(if (s == NyStep.BUDGET) R.string.ny_finish else R.string.ny_next), enabled = true) {
                    if (s == NyStep.BUDGET) finish() else step++
                }
            }
        }
    }
}

@Composable private fun everyText(every: Int): String = stringResource(when (every) { 1 -> R.string.fixed_every_month; 3 -> R.string.fixed_quarterly; 6 -> R.string.fixed_half_yearly; else -> R.string.fixed_yearly })

/** One payment in a step: name, how often, amount, and a tick (null when it is already in the plan). */
@Composable private fun NyRow(name: String, sub: String, amount: Double, on: Boolean?, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (on != null) Modifier.clickable { onTap() } else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            MutedText(sub, 12)
        }
        Text(money(amount), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = ZStyle.num)
        Spacer(Modifier.width(12.dp))
        val bg = when (on) { true -> ZColor.Accent; false -> Color.Transparent; null -> ZColor.Line }
        Box(Modifier.size(24.dp).background(bg, zRound(12.dp)).then(if (on == false) Modifier.background(ZColor.Line.copy(alpha = 0.6f), zRound(12.dp)) else Modifier),
            contentAlignment = Alignment.Center) {
            if (on != false) Text("✓", color = if (on == true) ZColor.AccentInk else ZColor.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Unspoken)
        }
    }
}

/** "Add another": name, amount and how often, folded away until tapped. */
@Composable private fun NyAddForm(onAdd: (FixedItem) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (!open) { QuietButton(stringResource(R.string.ny_add_another), color = ZColor.Accent) { open = true }; return }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var every by remember { mutableStateOf(1) }
    val field = Modifier.fillMaxWidth().heightIn(min = 52.dp).zCard(zRound(16.dp)).padding(horizontal = 16.dp, vertical = 15.dp)
    val style = TextStyle(color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = 4.dp, bottom = 4.dp)) { MutedText(stringResource(R.string.ny_name), 12) }
        BasicTextField(name, { name = it.take(40) }, singleLine = true, textStyle = style, cursorBrush = SolidColor(ZColor.Accent), modifier = field)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(start = 4.dp, bottom = 4.dp)) { MutedText(stringResource(R.string.ny_amount), 12) }
        BasicTextField(amount, { v -> amount = v.filter { it.isDigit() }.take(8) }, singleLine = true, textStyle = style.copy(fontFamily = ZStyle.num),
            cursorBrush = SolidColor(ZColor.Accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = field)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 12).forEach { e -> Chip(everyText(e), every == e) { every = e } }
        }
        Spacer(Modifier.height(16.dp))
        val amt = amount.toDoubleOrNull() ?: 0.0
        val ok = name.isNotBlank() && amt > 0
        PrimaryButton(stringResource(R.string.ny_add), enabled = ok) {
            val next = (Dates.todayMonth().substring(5, 7).toInt() % 12) + 1
            onAdd(FixedItem("", name.trim(), amt, every, FixedPlan.monthsFrom(every, next), 5))
            name = ""; amount = ""; every = 1; open = false
        }
    }
}
