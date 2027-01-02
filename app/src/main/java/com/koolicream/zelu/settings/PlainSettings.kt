package com.koolicream.zelu

// Settings as the approved plain mock draws it (Jan 2, "Build it"): you and your month, the budget figure (tap to change),
// the five alerts with their switches and times, then plain rows to the deeper pages, Erase everything and the version.
// The mock's own colours, light and dark; every figure, name, time and count is read from the app as it is now.

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The mock's colours (60% page, 30% ink and cards, 10% amber for the one thing that needs you and Save). */
internal class PlainColors(val page: Color, val card: Color, val chip: Color, val ink: Color, val ink2: Color, val line: Color, val acc: Color, val need: Color,
                           val warn: Color, val fig: Color, val onInk: Color, val scrim: Color, val dark: Boolean)
private val PLAIN_LIGHT = PlainColors(Color(0xFFEDEDE7), Color(0xFFFFFFFF), Color(0xFFE5E5DE), Color(0xFF1B1C19), Color(0xFF585B54), Color(0xFF1B1C19).copy(alpha = 0.11f),
    Color(0xFFFFB01F), Color(0xFF8A5D00), Color(0xFFA8400D), Color(0xFF1B1C19), Color(0xFFEDEDE7), Color(0xFF1B1C19).copy(alpha = 0.36f), false)
private val PLAIN_DARK = PlainColors(Color(0xFF121311), Color(0xFF1C1D1A), Color(0xFF2A2B27), Color(0xFFE9E9E1), Color(0xFFA6A99F), Color(0xFFE9E9E1).copy(alpha = 0.11f),
    Color(0xFFF2B544), Color(0xFFF2B544), Color(0xFFEE9A6C), Color(0xFFF2B544), Color(0xFF121311), Color.Black.copy(alpha = 0.55f), true)
internal val plain: PlainColors get() = if (ZTheme.dark) PLAIN_DARK else PLAIN_LIGHT

private fun pt(size: Float, weight: FontWeight = FontWeight.Normal, spacing: Float = 0f): TextStyle = Look.text(size, weight, line = 1.35.em, spacing = spacing.em)

// The mock's icons, in its 24 by 24 units.
private const val IC_EDIT = "M4 20h4L19 9l-4-4L4 16v4z"
private const val IC_SMS = "M4 5h16v11H9l-5 4z"
private const val IC_TAG = "M3 12V4h8l10 10-8 8zM9.5 8a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0z"
private const val IC_CARD = "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM3 10h18"
private const val IC_LOCK = "M7 11h10a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2zM8 11V8a4 4 0 0 1 8 0v3"
private const val IC_HELP = "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18zM9.5 9.5a2.5 2.5 0 0 1 5 0c0 1.5-2.5 2-2.5 3.5M12 17h.01"
private const val IC_BELL = "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 20a2 2 0 0 0 4 0"
private const val IC_LOOK = "look"

/** The mock's "Look" icon: a ring with its right half filled. */
@Composable private fun PlainIcon(icon: String, tint: Color, size: androidx.compose.ui.unit.Dp = 24.dp) {
    if (icon != IC_LOOK) { LineIcon(icon, tint, size = size); return }
    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f; val o = Offset(12 * u, 12 * u)
        drawCircle(tint, 8 * u, o, style = Stroke(1.75f * u))
        drawArc(tint, -90f, 180f, true, Offset(4 * u, 4 * u), Size(16 * u, 16 * u))
    }
}

/** A card: white (or the dark card colour), 20 round, the mock's soft shadow in light. */
private fun Modifier.plainCard(c: PlainColors): Modifier =
    (if (c.dark) this else this.shadow(3.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x1A1B1C19), spotColor = Color(0x1A1B1C19)))
        .clip(RoundedCornerShape(20.dp)).background(c.card)

/** "Month starts on the 2nd last working day", in the mock's words. */
internal fun monthStartWords(r: MonthCycle.Rule): String = "Month starts on the " + when {
    !r.payday -> "1st"
    r.fixed -> MonthCycle.ord(r.day)
    r.fromEnd -> (if (r.n == 1) "last" else MonthCycle.ord(r.n) + " last") + " working day"
    else -> MonthCycle.ord(r.n) + " working day"
}

/** A bill reminder's, the daily and the weekly summary's time, as the chip under its name says it. */
internal fun alertTimeWords(k: String, a: AlertsNow): String = when (k) {
    "pay" -> "As it happens"
    "bill" -> leadShort(a.lead) + ", " + DayClock.fmt(a.billH)
    "daily" -> DayClock.fmt(a.dailyH)
    "weekly" -> DECK_DAYS[(a.weeklyDay - 1).coerceIn(0, 6)].removeSuffix("s") + ", " + DayClock.fmt(a.weeklyH)
    else -> "First day of the month"
}

/** The Settings page itself. */
@Composable internal fun PlainFace(s: AppState, v: Filtered, ui: DeckUi, scroll: ScrollState, onClose: () -> Unit) {
    val c = plain; val ctx = LocalContext.current; val tick = ui.tick
    val alerts = remember(tick) { AlertsNow.read(s.context) }
    val money = remember(tick, s.rows, s.monthlyBudget, s.excludeEmi) { MonthMoney.of(s) }
    Column(Modifier.fillMaxSize().background(c.page).statusBarsPadding().testTag("deck-face")) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onClose() }.semantics { contentDescription = "Back to Home" }.testTag("deck-back"), contentAlignment = Alignment.Center) {
                LineIcon(LineIcons.LEFT, c.ink) }
            Text("Settings", color = c.ink, style = pt(24f, FontWeight.Bold), maxLines = 1, modifier = Modifier.weight(1f).semantics { heading() })
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 32.dp).navigationBarsPadding().testTag("deck-scroll")) {
            // You and your month
            val name = Profile.name(ctx).trim()
            Column(Modifier.fillMaxWidth().plainCard(c)) {
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { ui.sheet = "p-me" }.padding(16.dp).testTag("plain-me"), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(c.chip), contentAlignment = Alignment.Center) {
                        Text((name.firstOrNull { it.isLetter() } ?: 'Y').uppercaseChar().toString(), color = c.ink, style = pt(18f, FontWeight.Bold))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name.ifEmpty { "You" }, color = c.ink, style = pt(17f, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(monthStartWords(MonthCycle.rule), color = c.ink2, style = pt(13f), maxLines = 2)
                    }
                    Spacer(Modifier.width(12.dp))
                    LineIcon(LineIcons.RIGHT, c.ink2, size = 16.dp)
                }
            }
            // Budget
            PlainLabel("Budget")
            Column(Modifier.fillMaxWidth().plainCard(c)) {
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { ui.sheet = "p-budget" }.padding(16.dp).testTag("plain-budget")) {
                    Text("Each month", color = c.ink2, style = pt(13f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (money.budget > 0) deckMoney(money.budget) else "Not set", color = c.fig, style = pt(40f, FontWeight.Bold, spacing = -0.0125f).copy(lineHeight = 1.2.em), maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        LineIcon(IC_EDIT, c.ink2, size = 20.dp)
                    }
                    Text(when { money.budget <= 0 -> "Tap to set one"; money.left >= 0 -> deckMoney(money.left) + " left this month"; else -> deckMoney(-money.left) + " over this month" },
                        color = c.ink2, style = pt(14f), modifier = Modifier.padding(top = 2.dp))
                }
            }
            // Alerts
            PlainLabel("Alerts")
            val items = listOf("pay" to ("Every payment" to alerts.pay), "bill" to ("Bill reminders" to alerts.bill), "daily" to ("Daily summary" to alerts.daily),
                "weekly" to ("Weekly summary" to alerts.weekly), "monthly" to ("Monthly recap" to alerts.recap))
            Column(Modifier.fillMaxWidth().plainCard(c)) {
                items.forEachIndexed { j, (k, p) ->
                    val (title, on) = p
                    PlainRow(j > 0) {
                        PlainIcon(IC_BELL, c.ink)
                        Column(Modifier.weight(1f)) {
                            Text(title, color = c.ink, style = pt(15f, FontWeight.Medium))
                            val words = alertTimeWords(k, alerts)
                            if (k == "pay") Text(words, color = c.ink2, style = pt(13f))
                            else Box(Modifier.padding(top = 4.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).background(c.chip)
                                .clickable(role = Role.Button) { if (k == "monthly") { ui.selAlert = k; ui.go(DeckPage.ALERTS) } else ui.sheet = "p-time-$k" }.padding(horizontal = 10.dp).testTag("plain-time-$k").semantics { contentDescription = "$title, $words. Change" },
                                contentAlignment = Alignment.CenterStart) { Text(words, color = c.ink2, style = pt(13f, FontWeight.SemiBold), maxLines = 1) }
                        }
                        PlainSwitch(on, title, Modifier.testTag("plain-sw-$k")) { setAlert(s, ui, k, it); ui.say(title + if (it) " on" else " off") }
                    }
                }
            }
            // More: the deeper pages, each with what it holds now.
            PlainLabel("More")
            val cats = remember(tick, s.rows, s.catOff) { spendCategories(s).size + incomeCategories(s).size }
            val pw = Backup.hasPassword(s.context)
            val rows = listOf(
                PlainMore(IC_CARD, "Accounts and cards", v.accounts.size.toString(), "plain-accounts") { onClose(); s.stage = Stage.ACCOUNTS },
                PlainMore(IC_SMS, "Bank messages", bankState(s, ui).second, "plain-bank") { ui.go(DeckPage.BANK) },
                PlainMore(IC_TAG, "Categories", cats.toString(), "plain-cats") { ui.go(DeckPage.CATS) },
                PlainMore(IC_LOOK, "Look", if (Look.skin == Skin.CHIT_BOARD) "Chit Board" else "Flickbook", "plain-look") { ui.go(DeckPage.LOOK) },
                PlainMore(IC_LOCK, "Backup and privacy", if (!pw) "No password" else backupState(s).second, "plain-backup", need = !pw) { ui.go(DeckPage.BACKUP) },
                PlainMore(IC_HELP, "Help", "", "plain-help") { ui.go(DeckPage.HELP) })
            Column(Modifier.fillMaxWidth().plainCard(c)) {
                rows.forEachIndexed { j, r ->
                    PlainRow(j > 0, Modifier.clickable(role = Role.Button) { r.go() }.testTag(r.tag).semantics { contentDescription = r.title + (if (r.value.isNotEmpty()) ", " + r.value else "") }) {
                        PlainIcon(r.icon, c.ink)
                        Text(r.title, color = c.ink, style = pt(15f, FontWeight.Medium), modifier = Modifier.weight(1f))
                        if (r.value.isNotEmpty()) Text(r.value, color = if (r.need) c.need else c.ink2, style = pt(14f, if (r.need) FontWeight.SemiBold else FontWeight.Normal), maxLines = 1)
                        LineIcon(LineIcons.RIGHT, c.ink2, size = 16.dp)
                    }
                }
            }
            Column(Modifier.padding(top = 16.dp).fillMaxWidth().plainCard(c)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { ui.dialog = "erase" }.testTag("plain-erase"), contentAlignment = Alignment.Center) {
                    Text("Erase everything", color = c.warn, style = pt(14f, FontWeight.SemiBold))
                }
            }
            Text("Zelu " + BuildConfig.VERSION_NAME.removeSuffix("-debug"), color = c.ink2, style = pt(13f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
        }
    }
}

private class PlainMore(val icon: String, val title: String, val value: String, val tag: String, val need: Boolean = false, val go: () -> Unit)

@Composable private fun PlainLabel(t: String) =
    Text(t, color = plain.ink2, style = pt(13f, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp).semantics { heading() })

/** A row of a card: 60 tall at least, 16 between its parts, a line over it from after the icon when it is not the first. */
@Composable private fun PlainRow(line: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = plain
    Row(Modifier.fillMaxWidth().drawBehind { if (line) drawRect(c.line, Offset(56.dp.toPx(), 0f), Size(size.width - 72.dp.toPx(), 1.dp.toPx())) }.then(modifier)
        .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

/** The mock's switch: 52 by 32, ink when on, with its knob sliding across. */
@Composable internal fun PlainSwitch(on: Boolean, label: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val c = plain; val still = rememberReduceMotion()
    val x by animateDpAsState(if (on) 20.dp else 0.dp, tween(if (still) 0 else 250, easing = Look.easeOut), label = "knob")
    Box(modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(if (on) c.ink else c.chip)
        .clickable(role = Role.Switch) { onChange(!on) }.semantics { contentDescription = label; stateDescription = if (on) "On" else "Off" }) {
        Box(Modifier.padding(start = 4.dp + x, top = 4.dp).size(24.dp).shadow(1.dp, CircleShape).clip(CircleShape).background(if (on) c.page else c.card))
    }
}

// ============================ the sheets ============================

/** The plain sheets: the budget, an alert's time, and you and your month. */
@Composable internal fun PlainSheets(s: AppState, ui: DeckUi) {
    val open = ui.sheet
    PlainSheet(open == "p-budget", "Monthly budget", { ui.sheet = null }) { BudgetSheetBody(s, ui) }
    for (k in listOf("bill", "daily", "weekly")) PlainSheet(open == "p-time-$k", when (k) { "bill" -> "Bill reminders"; "daily" -> "Daily summary"; else -> "Weekly summary" }, { ui.sheet = null }) { TimeSheetBody(s, ui, k) }
    PlainSheet(open == "p-me", "You and your month", { ui.sheet = null }) { MeSheetBody(s, ui) }
}

/** The mock's sheet: on the page colour, 28 round at the top, a handle, the title, then [content]. */
@Composable private fun PlainSheet(visible: Boolean, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = plain; val still = rememberReduceMotion()
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(c.scrim).clickable(remember { MutableInteractionSource() }, null) { onClose() })
        }
        AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter),
            enter = if (still) fadeIn(tween(200)) else slideInVertically(tween(350, easing = Look.easeDrawer)) { it },
            exit = if (still) fadeOut(tween(200)) else slideOutVertically(tween(240)) { it }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).wrapContentHeight(Alignment.Bottom).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.page)
                .clickable(remember { MutableInteractionSource() }, null) { }.imePadding().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp).testTag("plain-sheet")) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.ink2.copy(alpha = 0.4f)))
                Text(title, color = c.ink, style = pt(18f, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
                content()
            }
        }
    }
}

/** The amber Save of a sheet (the 10%). */
@Composable private fun PlainSave(text: String = "Save", tag: String = "plain-save", onClick: () -> Unit) {
    val c = plain
    Box(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(c.acc).clickable(role = Role.Button) { onClick() }.testTag(tag),
        contentAlignment = Alignment.Center) { Text(text, color = Color(0xFF1B1C19), style = pt(16f, FontWeight.Bold)) }
}

/** Chips in a row that wraps: the picked one in ink. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PlainChips(options: List<String>, picked: Int, column: Boolean = false, onPick: (Int) -> Unit) {
    val c = plain
    @Composable fun chip(i: Int, m: Modifier) {
        val on = i == picked
        Box(m.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.ink else c.chip).clickable(role = Role.Button) { onPick(i) }
            .padding(horizontal = 14.dp).semantics { stateDescription = if (on) "Picked" else "" }, contentAlignment = if (column) Alignment.CenterStart else Alignment.Center) {
            Text(options[i], color = if (on) c.onInk else c.ink, style = pt(14f, FontWeight.SemiBold), maxLines = 1)
        }
    }
    if (column) Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { options.indices.forEach { chip(it, Modifier.fillMaxWidth()) } }
    else FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { options.indices.forEach { chip(it, Modifier) } }
}

@Composable private fun BudgetSheetBody(s: AppState, ui: DeckUi) {
    val c = plain; val ctx = LocalContext.current
    val now = s.monthlyBudget
    var v by remember(ui.sheet) { mutableStateOf(if (now > 0) now else 50_000.0) }
    val top = maxOf(150_000.0, Math.ceil(now / 50_000.0) * 50_000.0)
    Text(money(v), color = c.ink, style = pt(44f, FontWeight.Bold).copy(lineHeight = 1.2.em), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp).testTag("plain-budget-figure"))
    Slider(v.toFloat(), { v = Math.round(it / 1000f) * 1000.0 }, valueRange = 10_000f..top.toFloat(), modifier = Modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = "Monthly budget" },
        colors = SliderDefaults.colors(thumbColor = c.ink, activeTrackColor = c.ink, inactiveTrackColor = c.chip, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent))
    val picks = listOf(40_000.0, 50_000.0, 60_000.0, 75_000.0)
    PlainChips(picks.map { money(it) }, picks.indexOf(v)) { v = picks[it] }
    PlainSave { setBudget(s, ctx, v); ui.sheet = null; ui.refresh(); ui.say("Budget saved") }
    // The limits for categories and the savings plan stay on the Budget page.
    Box(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { ui.sheet = null; ui.go(DeckPage.BUDGET) }.testTag("plain-budget-more"), contentAlignment = Alignment.Center) {
        Text("Limits and savings", color = c.ink, style = pt(15f, FontWeight.SemiBold))
    }
}

@Composable private fun TimeSheetBody(s: AppState, ui: DeckUi, k: String) {
    val c = plain; val ctx = s.context
    val a = remember(ui.tick, ui.sheet) { AlertsNow.read(ctx) }
    if (k == "bill") {
        val opts = NotifyPrefs.LEAD_PRESETS.indices.map { leadShort(it) }
        TimeGrid(opts, a.lead) { i -> NotifyPrefs.setLeadIndex(ctx, i); DueReminders.schedule(ctx); ui.sheet = null; ui.refresh(); ui.say("Bill reminders " + opts[i].lowercase() + ", " + DayClock.fmt(a.billH)) }
    } else {
        val hours = listOf(19, 20, 21, 22); val cur = if (k == "daily") a.dailyH else a.weeklyH
        TimeGrid(hours.map { DayClock.fmt(it.toFloat()) }, hours.indexOfFirst { Math.abs(it - cur) < 0.01f }) { i ->
            val m = hours[i] * 60; if (k == "daily") NotifyPrefs.setDailyAt(ctx, m) else NotifyPrefs.setWeeklyAt(ctx, m)
            ui.sheet = null; ui.refresh(); ui.say((if (k == "daily") "Daily summary" else "Weekly summary") + " at " + DayClock.fmt(hours[i].toFloat()))
        }
    }
    // Any other time, the day of the weekly summary and the rest stay on the Alerts page.
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { ui.sheet = null; ui.selAlert = k; ui.go(DeckPage.ALERTS) }.testTag("plain-time-more"), contentAlignment = Alignment.Center) {
        Text("Another time", color = c.ink, style = pt(15f, FontWeight.SemiBold))
    }
}

/** The mock's grid of times: four across, 44 tall, the chosen one in ink. */
@Composable private fun TimeGrid(opts: List<String>, picked: Int, onPick: (Int) -> Unit) {
    val c = plain
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.chunked(4).forEachIndexed { r, line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEachIndexed { j, o -> val i = r * 4 + j; val on = i == picked
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.ink else c.chip).clickable(role = Role.Button) { onPick(i) }
                        .padding(horizontal = 4.dp).testTag("plain-opt-$i"), contentAlignment = Alignment.Center) {
                        Text(o, color = if (on) c.onInk else c.ink, style = pt(14f, FontWeight.SemiBold), textAlign = TextAlign.Center)
                    }
                }
                repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable private fun MeSheetBody(s: AppState, ui: DeckUi) {
    val c = plain; val ctx = LocalContext.current
    var name by remember(ui.sheet) { mutableStateOf(Profile.name(ctx)) }
    val rules = remember(ui.sheet) { monthRules(MonthCycle.rule) }
    var pick by remember(ui.sheet) { mutableStateOf(rules.indexOfFirst { same(it, MonthCycle.rule) }.coerceAtLeast(0)) }
    BasicTextField(name, { name = it.take(40) }, Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).testTag("you-name"), singleLine = true,
        textStyle = pt(16f).copy(color = c.ink), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        decorationBox = { inner -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(c.chip).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (name.isEmpty()) Text("Your name", color = c.ink2, style = pt(16f)); inner() } })
    Text("Month starts on", color = c.ink2, style = pt(13f, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp))
    PlainChips(rules.map { r -> ruleName(r).let { if (it == "1st of the month") "Calendar month (1st)" else it } }, pick, column = true) { pick = it }
    PlainSave {
        Profile.save(ctx, name.trim())
        val r = rules[pick]
        if (!same(r, MonthCycle.rule)) { MonthCycle.save(ctx, r); s.month = Dates.todayMonth(); s.daySel = 0; s.reload() }
        ui.sheet = null; ui.refresh(); ui.say("Saved. Month starts " + dayLong(nextMonthStart()))
    }
}
