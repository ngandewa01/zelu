package com.koolicream.zelu

// Settings: the plain page (PlainSettings.kt) with its rows to the deeper pages, which keep the deck's look (knobs, levers,
// the clock). Back closes the top layer first (dialog, sheet), then the page.

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Settings, opened over the app. [AppState.settingsAt] picks the page it opens on (Home's menu opens Bank messages or Backup directly). */
@Composable internal fun SettingsPage(s: AppState, v: Filtered) {
    val ui = remember { DeckUi().apply { page = DeckPage.of(s.settingsAt) } }
    fun close() { s.settingsOpen = false; s.settingsAt = 0 }
    Dialog({ if (!ui.back()) close() }, WholePage) {
        PageWindow(whole = true)
        val still = rememberReduceMotion()
        val scrolls = remember { DeckPage.entries.associateWith { ScrollState(0) } }
        Box(Modifier.fillMaxSize().background(if (ui.page == DeckPage.FACE) plain.page else deck.page)) {
            AnimatedContent(ui.page, transitionSpec = {
                val fwd = targetState.ordinal > initialState.ordinal
                if (still) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                else (slideInHorizontally(tween(320, easing = Look.easeOut)) { w -> if (fwd) w / 4 else -w / 4 } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(tween(200, easing = Look.easeOut)) { w -> if (fwd) -w / 6 else w / 6 } + fadeOut(tween(160)))
            }, label = "deckPage") { p ->
                // Settings itself is the plain page (approved Jan 2); its rows open the deeper pages, drawn as before.
                if (p == DeckPage.FACE) PlainFace(s, v, ui, scrolls.getValue(p), onClose = { close() })
                else DeckFrame(p, scrolls.getValue(p), onBack = { ui.go(DeckPage.FACE) }, eye = p == DeckPage.BUDGET) {
                    when (p) {
                        DeckPage.FACE -> {}
                        DeckPage.ALERTS -> AlertsPage(s, ui)
                        DeckPage.LOOK -> LookPage(s, ui)
                        DeckPage.BACKUP -> BackupPage(s, ui)
                        DeckPage.BANK -> BankPage(s, ui)
                        DeckPage.BUDGET -> BudgetPage(s, ui, scrolls.getValue(p))
                        DeckPage.CATS -> CategoriesPage(s, ui)
                        DeckPage.HELP -> HelpPage(s, ui)
                    }
                }
            }
            DeckSheets(s, ui)
            PlainSheets(s, ui)
            DeckToastHost(ui)
        }
    }
}

/** A page of the deck: the top bar (back arrow, title, the eye on Settings and Budget), then the page scrolling under it. */
@Composable internal fun DeckFrame(p: DeckPage, scroll: ScrollState, onBack: () -> Unit, eye: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = deck
    Column(Modifier.fillMaxSize().background(c.page).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).press(0.92f, label = if (p == DeckPage.FACE) "Back to Home" else "Back to Settings") { onBack() }.testTag("deck-back"),
                contentAlignment = Alignment.Center) { LineIcon(LineIcons.LEFT, c.ink) }
            T(p.title, dt(24f, FontWeight.SemiBold, 108, line = 1.2f, spacing = -0.01f), modifier = Modifier.weight(1f).semantics { heading() }, lines = 1)
            if (eye) {
                val ctx = LocalContext.current
                val hidden = Privacy.hideBalance
                Box(Modifier.size(48.dp).clip(CircleShape).press(0.94f, label = if (hidden) "Show amounts" else "Hide amounts") { Privacy.setBalance(ctx, !hidden) }.testTag("deck-eye"),
                    contentAlignment = Alignment.Center) { EyeIcon(hidden, c.ink, 24.dp) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 40.dp).navigationBarsPadding().testTag("deck-scroll"), content = content)
            // the top bar's soft edge over what scrolls under it
            Box(Modifier.fillMaxWidth().height(12.dp).background(Brush.verticalGradient(listOf(c.page, c.page.copy(alpha = 0f)))))
        }
    }
}

internal const val HELP_ICON = "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18zM9.6 9.4a2.5 2.5 0 1 1 3.4 2.4c-.6.3-1 .8-1 1.5v.4M12 17h.01"

internal fun budgetScale(b: Double): Double = maxOf(100_000.0, Math.ceil(b * 1.25 / 50_000.0) * 50_000.0)

internal fun setBudget(s: AppState, ctx: android.content.Context, v: Double) {
    s.monthlyBudget = v
    s.scope.launch(kotlinx.coroutines.Dispatchers.IO) { Storage.saveMonthlyBudget(ctx, v); try { ZeluWidget.refresh(ctx) } catch (_: Exception) { } }
}

internal fun savingsPlan(ctx: android.content.Context): Double = Storage.loadPlan(ctx)["sip"]?.replace(",", "")?.toDoubleOrNull() ?: 0.0

internal fun paymentCount(s: AppState) = s.rows.count { it.kind != Kind.IGNORE }

/** The Bank messages lamp and its words. */
internal fun bankState(s: AppState, ui: DeckUi): Pair<Color?, String> {
    val c = deck
    val last = Storage.lastRead(s.context); val newest = Storage.newestBank(s.context)
    return when {
        ui.reading != null || s.loading -> c.ink to "Checking"
        last == 0L || (newest > 0 && System.currentTimeMillis() - newest > 7L * 86_400_000L) -> c.warn to "Check now"
        else -> c.pos to "Up to date"
    }
}

/** The backup lamp and its words. */
internal fun backupState(s: AppState): Pair<Color?, String> {
    val c = deck
    val pw = Backup.hasPassword(s.context); val last = Backup.lastAny(s.context)
    return when {
        !pw -> c.warn to "No password"
        last == 0L -> c.warn to "Not backed up"
        Dates.fmtMs(last) == Dates.today() -> c.pos to "Backed up today"
        System.currentTimeMillis() - last > 8L * 86_400_000L -> c.warn to "Backed up " + dayMonth(Dates.fmtMs(last))
        else -> c.pos to "Backed up " + dayMonth(Dates.fmtMs(last))
    }
}

/** Light or dark-free change of the Home chart's theme: Flickbook or Chit Board. */
internal fun chooseSkin(ctx: android.content.Context, i: Int) {
    val skin = if (i == 1) Skin.CHIT_BOARD else Skin.FLICKBOOK
    val idx = PALETTES.indexOfFirst { it.name == skin.label }.coerceAtLeast(0)
    if (ZTheme.palette == idx) return
    ThemeChange.run(null) {
        ZTheme.palette = idx
        savePalette(ctx.getSharedPreferences("zelu_theme", android.content.Context.MODE_PRIVATE), idx)
    }
}

internal fun Modifier.drawTopLine(color: Color): Modifier = this.drawBehind { drawRect(color, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) }

internal fun setAlert(s: AppState, ui: DeckUi, k: String, on: Boolean) {
    val c = s.context
    when (k) {
        "pay" -> NotifyPrefs.setSpend(c, on)
        "bill" -> { NotifyPrefs.setDuesOn(c, on); DueReminders.schedule(c) }
        "daily" -> NotifyPrefs.setDailyOn(c, on)
        "weekly" -> NotifyPrefs.setWeeklyOn(c, on)
        "monthly" -> NotifyPrefs.setRecapOn(c, on)
    }
    if (on && k in listOf("bill", "daily", "weekly")) ui.selAlert = k
    ui.refresh()
}

/** A small Home screen: the chart Home draws in the chosen theme, light or dark as the mode says, from this month's spending. */
@Composable internal fun MiniHome(s: AppState, m: MonthMoney, big: Boolean, modifier: Modifier = Modifier, darkOverride: Boolean? = null) {
    val c = deck
    val dk = darkOverride ?: ZTheme.dark
    val bg = if (dk) Color(0xFF121311) else Color(0xFFEDEDE7)
    val ink = if (dk) Color(0xFFE9E9E1) else Color(0xFF1B1C19)
    val fig = if (dk) Color(0xFFF2B544) else Color(0xFF1B1C19)
    val mln = if (dk) Color(0xFFE9E9E1).copy(alpha = 0.2f) else Color(0xFF1B1C19).copy(alpha = 0.18f)
    val amber = if (dk) Color(0xFFF2B544) else Color(0xFFFFB01F)
    val chit = Look.skin == Skin.CHIT_BOARD
    val days = remember(s.rows, m.from, m.to, s.excludeEmi) {
        val counted = LeaveOutEmis.counted(s.rows, s.excludeEmi).filter { it.kind == Kind.EXPENSE }
        val today = Dates.today(); val out = ArrayList<Double>()
        var d = m.from; var guard = 0
        while (d <= today && d <= m.to && guard < 62) { val dd = d; out += counted.filter { it.date == dd }.sumOf { it.amount }; d = Dates.shiftDays(d, 1); guard++ }
        out
    }
    Column(modifier.well(RoundedCornerShape(12.dp), c, fill = bg).padding(if (big) PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp) else PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp))
        .semantics { contentDescription = (if (chit) "Chit Board" else "Flickbook") + " Home chart, " + (if (dk) "dark" else "light") }) {
        if (big) {
            T("Spent in " + Dates.monthLong(MonthCycle.todayMonth()), dt(12f), ink.copy(alpha = 0.75f), Modifier.padding(bottom = 4.dp), lines = 1)
            T(deckMoney(m.spent), dt(20f, FontWeight.SemiBold, 112, line = 1f, spacing = -0.02f, tnum = true), fig, lines = 1)
        }
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f)) {
            val k = size.width / 120f
            if (!chit) {
                val total = days.sum(); val top = maxOf(m.budget, total, 1.0)
                drawLine(mln, Offset(2f * k, 8f * k), Offset(118f * k, 8f * k), 1.2f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * k, 3f * k)))
                val path = Path(); var cum = 0.0
                val n = maxOf(days.size, 2)
                days.forEachIndexed { i, v -> cum += v; val x = (4f + 108f * i / (n - 1)) * k; val y = (50f - 42f * (cum / top).toFloat()) * k; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                if (days.size == 1) path.lineTo(8f * k, (50f - 42f * (cum / top).toFloat()) * k)
                drawPath(path, ink, style = Stroke(2.4f * k, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                if (days.isNotEmpty()) {
                    val x = (4f + 108f * (days.size - 1) / (n - 1)) * k; val y = (50f - 42f * (cum / top).toFloat()) * k
                    if (big) { drawCircle(amber, 3.6f * k, Offset(x, y)); if (!dk) drawCircle(ink, 3.6f * k, Offset(x, y), style = Stroke(1.5f * k)) }
                    else { drawCircle(bg, 3.6f * k, Offset(x, y)); drawCircle(ink, 3.6f * k, Offset(x, y), style = Stroke(2f * k)) }
                }
            } else {
                val last = days.takeLast(22); val mx = maxOf(last.maxOrNull() ?: 0.0, 1.0)
                last.forEachIndexed { i, v ->
                    val h = (34f * 1.4f * (v / mx).toFloat()).coerceAtLeast(1.5f)
                    val todayBar = i == last.size - 1
                    drawRoundRect(if (todayBar) (if (big) amber else ink) else ink.copy(alpha = 0.85f), Offset((3f + i * 5.2f) * k, (56f - h) * k),
                        androidx.compose.ui.geometry.Size(3.4f * k, h * k), androidx.compose.ui.geometry.CornerRadius(1.2f * k))
                }
            }
        }
    }
}

// ============================ reading messages ============================

/** Check, Read older or Read everything again: the Bank lamps show reading until it ends, then a toast says what came in. */
internal fun runCheck(s: AppState, ui: DeckUi, kind: String = "check") {
    if (ui.reading != null || s.loading) return
    if (kind == "again") { s.fullConfirm = true; return }
    ui.reading = kind
    val before = paymentCount(s)
    s.rescan(notify = false, depth = if (kind == "older") 100_000 else 5000)
    s.scope.launch {
        delay(300)
        while (s.loading) delay(150)
        ui.reading = null
        val got = paymentCount(s) - before
        ui.say(when {
            kind == "older" -> if (got > 0) plural(got, "older payment", "older payments") + " found" else "Whole inbox read"
            got > 0 -> plural(got, "new payment", "new payments")
            else -> "No new payments"
        })
        ui.refresh()
    }
}

// ============================ sheets, dialog, toast ============================

@Composable private fun DeckSheets(s: AppState, ui: DeckUi) {
    val open = ui.sheet
    DeckSheet(open == "pw", if (Backup.hasPassword(s.context)) "Change the backup password" else "Set a backup password", { ui.sheet = null }) { PasswordSheet(s, ui) }
    DeckSheet(open == "sender", senderTitle(s), { ui.sheet = null }) { SenderSheet(s, ui) }
    DeckSheet(open == "unread", "Messages Zelu couldn't read", { ui.sheet = null }) { UnreadSheet(s, ui) }
    DeckSheet(open == "addcat", "Add a category", { ui.sheet = null }) { AddCategorySheet(s, ui) }
    DeckSheet(open == "export", "Export to Excel", { ui.sheet = null }) { ExportRangeSheet(s, ui) }
    DeckSheet(open == "report", "Report a problem", { ui.sheet = null }) { ReportSheet(s, ui) }
    DeckDialog(ui.dialog == "erase", { ui.dialog = null }) { EraseConfirm(s, ui) }
}

/** A sheet rising from the bottom inside the page: a scrim, the handle, a title with a close key, then [content]. */
@Composable internal fun DeckSheet(visible: Boolean, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = deck
    val still = rememberReduceMotion()
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(if (still) 200 else 280, easing = Look.easeOut)), exit = fadeOut(tween(if (still) 200 else 240))) {
            Box(Modifier.fillMaxSize().background(c.scrim).clickable(remember { MutableInteractionSource() }, null) { onClose() })
        }
        AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter),
            enter = if (still) fadeIn(tween(200)) else slideInVertically(tween(400, easing = Look.easeDrawer)) { it },
            exit = if (still) fadeOut(tween(200)) else slideOutVertically(tween(240, easing = androidx.compose.animation.core.CubicBezierEasing(.55f, 0f, 1f, .45f))) { it }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f, ).wrapContentHeight(Alignment.Bottom)
                .raised(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), c.e4, c.sheet)
                .clickable(remember { MutableInteractionSource() }, null) { }
                .imePadding().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp).testTag("deck-sheet")) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.line2))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    T(title, dt(20f, FontWeight.SemiBold, 108, line = 1.2f), modifier = Modifier.weight(1f).semantics { heading() })
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.chip).press(0.92f, label = "Close") { onClose() }, contentAlignment = Alignment.Center) { LineIcon(LineIcons.CLOSE, c.ink) }
                }
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            }
        }
    }
}

/** A centred dialog (.dlg): fades and grows a little in, faster out. */
@Composable internal fun DeckDialog(visible: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = deck
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(280)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(c.scrim).clickable(remember { MutableInteractionSource() }, null) { onClose() })
        }
        AnimatedVisibility(visible, Modifier.align(Alignment.Center), enter = fadeIn(tween(220, easing = Look.easeOut)) + scaleIn(tween(260, easing = Look.easeOut), 0.96f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), 0.96f)) {
            Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth().raised(RoundedCornerShape(24.dp), c.e4, c.sheet).padding(24.dp).testTag("deck-dialog"), content = content)
        }
    }
}

/** The toast: an ink bar near the bottom, with Undo when there is something to undo. */
@Composable private fun DeckToastHost(ui: DeckUi) {
    val c = deck
    val msg = ui.toast
    var shown by remember { mutableStateOf<DeckToastMsg?>(null) }
    LaunchedEffect(msg?.id) { if (msg != null) { shown = msg; delay(if (msg.undo != null) 4000 else 2400); if (ui.toast?.id == msg.id) ui.toast = null } }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(msg != null, enter = fadeIn(tween(240, easing = Look.easeOut)) + slideInVertically(tween(240, easing = Look.easeOut)) { 12 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { 12 }) {
            val m = shown ?: return@AnimatedVisibility
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (c.dark) c.key else c.ink).padding(start = 16.dp, end = 8.dp).testTag("deck-toast"),
                verticalAlignment = Alignment.CenterVertically) {
                T(m.text, dt(14f, FontWeight.Medium), if (c.dark) c.ink else c.onInk, Modifier.weight(1f).padding(vertical = 12.dp))
                if (m.undo != null) Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { ui.toast = null; m.undo.invoke() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    T("Undo", dt(14f, FontWeight.Bold), c.acc)
                }
            }
        }
    }
}

/** A labelled text box (.fld): 48 tall, in a small well on the sheet. */
@Composable internal fun DeckField(label: String, value: String, onChange: (String) -> Unit, password: Boolean = false, placeholder: String? = null, words: Boolean = false,
                                   tall: Boolean = false, tag: String? = null) {
    val c = deck
    Column(Modifier.fillMaxWidth()) {
        T(label, dt(13f, FontWeight.SemiBold), c.ink2, Modifier.padding(bottom = 8.dp))
        BasicTextField(value, onChange, Modifier.fillMaxWidth().height(if (tall) 88.dp else 48.dp).then(if (tag != null) Modifier.testTag(tag) else Modifier),
            singleLine = !tall, textStyle = dt(16f, line = 1.4f).copy(color = c.ink), cursorBrush = SolidColor(c.ink),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(capitalization = if (words) KeyboardCapitalization.Words else KeyboardCapitalization.Sentences,
                keyboardType = if (password) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize().well(RoundedCornerShape(12.dp), c, fill = c.deck)
                    .padding(horizontal = 16.dp, vertical = if (tall) 12.dp else 0.dp), contentAlignment = if (tall) Alignment.TopStart else Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder != null) T(placeholder, dt(16f), c.ink2.copy(alpha = 0.7f))
                    inner()
                }
            })
    }
}

