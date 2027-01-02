package com.koolicream.zelu

// 6. Budget: the big knob for the month's total, the payday-to-payday track (days used against money used, cut into the
// deck as two wells) and a fader for each category limit. Under it, Savings and investments.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable internal fun ColumnScope.BudgetPage(s: AppState, ui: DeckUi, scroll: ScrollState) {
    val c = deck
    val ctx = LocalContext.current
    val m = remember(ui.tick, s.rows, s.monthlyBudget, s.excludeEmi) { MonthMoney.of(s) }
    val scale = budgetScale(m.budget)
    var saveY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ui.toSavings, saveY) { if (ui.toSavings && saveY > 0f) { scroll.animateScrollTo((saveY - 8f).roundToInt()); ui.toSavings = false } }
    DeckBody {
        DeckSec(first = true) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Knob(m.budget, m.spent, 200.dp, scale, 0.0, scale, 1000.0, 1f, "Monthly budget", if (m.budget > 0) money(m.budget) + " a month" else "Not set",
                    onChange = { setBudget(s, ctx, it) }, modifier = Modifier.testTag("budget-knob"))
                val fig = if (m.budget > 0) deckMoney(m.budget) else "Not set"
                T(fig, figStyle(if (!Privacy.hideBalance && fig.length > 7) 38f else 44f), modifier = Modifier.padding(top = 16.dp), lines = 1)
                Row(Modifier.padding(top = 8.dp)) {
                    T(deckMoney(m.spent), dt(14f, FontWeight.SemiBold, tnum = true), lines = 1); T(" spent", dt(14f), c.ink2, lines = 1)
                    if (m.budget > 0) { T(", ", dt(14f), c.ink2, lines = 1); T(deckMoney(Math.abs(m.left)), dt(14f, FontWeight.SemiBold, tnum = true), lines = 1); T(if (m.left >= 0) " left this month" else " over this month", dt(14f), c.ink2, lines = 1) }
                    else T(" this month", dt(14f), c.ink2, lines = 1)
                }
            }
        }
        DeckSec {
            LegendRow("Payday to payday", right = resetsText())
            PaceTrack(m, ui.page == DeckPage.BUDGET)
        }
        DeckSec {
            LegendRow("Limits", right = "Slide a cap to change")
            Faders(s, ui, m)
            Row(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(8.dp)).press(0.98f, label = if (s.excludeEmi) "Loan EMIs are left out of spending. Count them" else "Loan EMIs count as spending. Leave them out") {
                s.excludeEmi = !s.excludeEmi; s.reload(); ui.refresh()
                ui.say(if (s.excludeEmi) "Loan EMIs left out of spending" else "Loan EMIs count as spending again", undo = { s.excludeEmi = !s.excludeEmi; s.reload(); ui.refresh() })
            }.testTag("budget-emi")) {
                T(if (s.excludeEmi) "Loan EMIs don't count as spending." else "Loan EMIs count as spending.", dt(13f), c.ink2)
            }
        }
    }
    DeckBody(Modifier.padding(top = 16.dp).onGloballyPositioned { saveY = it.positionInParent().y }.testTag("budget-savings")) {
        DeckSec(first = true, top = 16.dp) {
            LegendRow("Savings and investments", minH = 24.dp)
            val plan = remember(ui.tick) { savingsPlan(ctx) }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    T(deckMoney(plan), dt(15f, FontWeight.SemiBold, line = 1.25f, tnum = true), lines = 1)
                    T("set aside a month, from what's left after SIPs, EMIs and goals", dt(13f), c.ink2, Modifier.padding(top = 2.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepKey("M5 12h14", "₹1,000 less") { setPlan(ctx, (plan - 1000).coerceAtLeast(0.0)); ui.refresh() }
                    StepKey(LineIcons.PLUS, "₹1,000 more") { setPlan(ctx, (plan + 1000).coerceAtMost(10_000_000.0)); ui.refresh() }
                }
            }
            Tray(Modifier.padding(top = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PushKey({ s.settingsOpen = false; s.view = Tab.INVEST; s.daySel = 0 }, Modifier.weight(1f)) { KeyText("EPF") }
                    PushKey({ s.settingsOpen = false; s.view = Tab.INVEST; s.daySel = 0 }, Modifier.weight(1f)) { KeyText("Funds") }
                    PushKey({ s.savingsOpen = true }, Modifier.weight(1f)) { KeyText("SIPs") }
                }
            }
        }
    }
}

private fun setPlan(ctx: android.content.Context, v: Double) {
    val p = Storage.loadPlan(ctx).toMutableMap()
    p["sip"] = if (v <= 0) "" else v.roundToInt().toString()
    Storage.savePlan(ctx, p)
}

/** A 44 round key with a soft shadow (the mock's .rbtn), for plus and minus. */
@Composable private fun StepKey(icon: String, label: String, onClick: () -> Unit) {
    val c = deck
    Box(Modifier.size(44.dp).raised(CircleShape, c.e1, c.deck).press(0.94f, label = label) { onClick() }, contentAlignment = Alignment.Center) { LineIcon(icon, c.ink) }
}

/** Days used against money used, as two bars in wells with a thin mark for today across both. */
@Composable private fun PaceTrack(m: MonthMoney, shown: Boolean) {
    val c = deck
    val still = rememberReduceMotion()
    val month = MonthCycle.todayMonth()
    val len = MonthCycle.length(month).coerceAtLeast(1)
    val idx = MonthCycle.dayIndex(month, Dates.today()).coerceIn(1, len)
    val dayP = ((idx - 1) + DayClock.now() / 24f) / len
    val mp = if (m.budget > 0) (m.spent / m.budget).toFloat() else 0f
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(shown) { if (shown && !still) { grow.snapTo(0f); grow.animateTo(1f, tween(400, easing = Look.easeOut)) } }
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PaceRow("Days", dayP * grow.value, false, "$idx of $len")
            PaceRow("Money", mp.coerceAtMost(1f) * grow.value, mp > 1f, if (m.budget > 0) "${Math.round(mp * 100)}%" else "No plan")
        }
        // today's mark, across both wells
        BoxWithConstraints(Modifier.matchParentSize()) {
            val track = maxWidth - 56.dp - 64.dp - 24.dp
            Box(Modifier.padding(start = 68.dp + track * dayP - 1.dp).width(2.dp).fillMaxHeight().padding(bottom = 0.dp).clip(RoundedCornerShape(1.dp)).background(c.ink2))
        }
    }
    T(when {
        m.budget <= 0 -> "Turn the knob to set a plan, and the money bar follows it."
        mp > 1f -> "Spending is over the plan."
        mp > dayP + 0.02f -> "Money is ahead of the days. Slow down a little."
        mp < dayP - 0.05f -> "Money is behind the days, so you're under plan."
        else -> "Money and days are in step."
    }, dt(13f), c.ink2, Modifier.padding(top = 4.dp))
}

@Composable private fun PaceRow(name: String, f: Float, over: Boolean, value: String) {
    val c = deck
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(name, dt(13f, FontWeight.SemiBold, 90, print = true), modifier = Modifier.width(56.dp), lines = 1)
        Box(Modifier.weight(1f).height(12.dp).well(RoundedCornerShape(6.dp))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).clip(RoundedCornerShape(6.dp)).background(if (over) c.warn else c.ink.copy(alpha = 0.82f)))
        }
        T(value, dt(13f, FontWeight.SemiBold, tnum = true), c.ink2, Modifier.width(64.dp), lines = 1, align = TextAlign.End)
    }
}

/** The fader desk: a channel for each category limit, and a channel to add one while there are fewer than four. */
@Composable private fun Faders(s: AppState, ui: DeckUi, m: MonthMoney) {
    val ctx = LocalContext.current
    val limits = s.budgets.entries.sortedByDescending { m.byCat[it.key] ?: 0.0 }.map { it.key to it.value }
    val top = maxOf(12_000.0, Math.ceil((limits.maxOfOrNull { maxOf(it.second, m.byCat[it.first] ?: 0.0) } ?: 0.0) * 1.25 / 1000.0) * 1000.0)
    fun save(cat: String, v: Double) {
        s.budgets = if (v <= 0) s.budgets - cat else s.budgets + (cat to v)
        s.scope.launch(Dispatchers.IO) { Storage.setBudget(ctx, cat, v) }
    }
    val cells = limits.size + (if (limits.size < 4) 1 else 0)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        (0 until cells).chunked(4).forEach { rowIdx ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowIdx.forEach { i ->
                    if (i < limits.size) { val (cat, lim) = limits[i]; Fader(cat, lim, m.byCat[cat] ?: 0.0, top, Modifier.weight(1f)) { v ->
                        save(cat, v)
                        if (v <= 0) ui.say(catName(cat) + " limit removed", undo = { save(cat, lim) })
                    } }
                    else AddFader(Modifier.weight(1f)) {
                        val pick = m.byCat.entries.filter { it.key !in s.budgets && it.key != "Unknown" }.maxByOrNull { it.value }
                        if (pick == null) ui.say("No spending yet to set a limit on")
                        else { val v = maxOf(1000.0, Math.ceil(pick.value * 1.2 / 500.0) * 500.0); save(pick.key, v); ui.say(catName(pick.key) + " limit added at " + money(v)) }
                    }
                }
                repeat(4 - rowIdx.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable private fun Fader(cat: String, lim: Double, spent: Double, top: Double, modifier: Modifier, onSet: (Double) -> Unit) {
    val c = deck
    var v by remember(cat, lim) { mutableDoubleStateOf(lim) }
    val r = if (v > 0) spent / v else 2.0
    val near = r in 0.85..1.0; val over = r > 1.0
    val H = 168.dp
    val capY by animateFloatAsState((1f - (v / top).toFloat().coerceIn(0f, 1f)), tween(if (true) 0 else 200), label = "fcap")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(if (v > 0) deckMoney(v) else "Off", dt(13f, FontWeight.SemiBold, tnum = true), lines = 1)
        Box(Modifier.size(44.dp, H)
            .semantics {
                contentDescription = catName(cat) + " limit"; stateDescription = if (v > 0) money(v) + ", " + money(Math.abs(v - spent)) + (if (v >= spent) " left" else " over") else "Off"
                progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), 0f..top.toFloat(), (top / 500).toInt() - 1)
                setProgress { t -> val x = ((t / 500f).roundToInt() * 500.0).coerceIn(0.0, top); v = x; onSet(x); true }
            }
            .pointerInput(top) {
                val h = size.height.toFloat()
                fun at(y: Float) = (((h - y) / h * top) / 500.0).roundToInt() * 500.0
                detectTapGestures { o -> v = at(o.y).coerceIn(0.0, top); onSet(v) }
            }
            .pointerInput(top) {
                val h = size.height.toFloat(); var y0 = 0f; var v0 = 0.0
                detectDragGestures(onDragStart = { o ->
                    val cy = (1f - (v / top).toFloat()) * h
                    if (Math.abs(o.y - cy) > 18.dp.toPx()) v = ((((h - o.y) / h * top) / 500.0).roundToInt() * 500.0).coerceIn(0.0, top)
                    y0 = o.y; v0 = v
                }, onDragEnd = { onSet(v) }, onDragCancel = { onSet(v) }) { ch, _ ->
                    val x = ((v0 + (y0 - ch.position.y) / h * top) / 500.0).roundToInt() * 500.0
                    v = x.coerceIn(0.0, top)
                }
            }) {
            Canvas(Modifier.fillMaxSize()) {
                val u = density; val hh = size.height
                for (j in 0..6) drawRect(c.line2, Offset(0f, hh * j / 6f - 0.75f * u), Size(8f * u, 1.5f * u))
                val tx = 16f * u; val tw = 12f * u
                drawRoundRect(c.well, Offset(tx, 0f), Size(tw, hh), CornerRadius(6f * u))
                val fh = (spent / top).toFloat().coerceIn(0f, 1f) * hh
                if (fh > 0f) drawRoundRect(if (over) c.warn else if (near) c.acc else c.ink.copy(alpha = 0.82f), Offset(tx, hh - fh), Size(tw, fh), CornerRadius(6f * u))
                val cy = capY * hh
                capRect(Offset(4f * u, cy - 10f * u), Size(36f * u, 20f * u), 6f * u, c.key, c.cap)
                drawRect(c.ink, Offset(10f * u, cy - 1f * u), Size(24f * u, 2f * u))
            }
        }
        T(catName(cat), dt(13f, FontWeight.SemiBold, 90, print = true), lines = 1)
        val left = v - spent
        Row(Modifier.offset(y = (-4).dp)) {
            T(deckMoney(Math.abs(left)), dt(12f, if (near) FontWeight.SemiBold else FontWeight.Normal, tnum = true), if (near) c.am else c.ink2, lines = 1)
            T(if (left >= 0) " left" else " over", dt(12f, if (near) FontWeight.SemiBold else FontWeight.Normal), if (near) c.am else c.ink2, lines = 1)
        }
    }
}

@Composable private fun AddFader(modifier: Modifier, onAdd: () -> Unit) {
    val c = deck
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("New", dt(13f, FontWeight.SemiBold), c.ink2, lines = 1)
        Box(Modifier.size(44.dp, 168.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val u = density
                drawRoundRect(c.line2, Offset(16f * u + 0.75f * u, 0.75f * u), Size(12f * u - 1.5f * u, size.height - 1.5f * u), CornerRadius(6f * u),
                    style = Stroke(1.5f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * u, 4f * u))))
            }
            Box(Modifier.padding(top = 62.dp).size(44.dp).raised(CircleShape, c.e1, c.key).press(0.92f, label = "Add a limit") { onAdd() }.testTag("budget-add"),
                contentAlignment = Alignment.Center) { LineIcon(LineIcons.PLUS, c.ink) }
        }
        T("Add a limit", dt(13f, FontWeight.SemiBold, 90, print = true), lines = 1)
        T(" ", dt(12f), c.ink2, Modifier.offset(y = (-4).dp), lines = 1)
    }
}
