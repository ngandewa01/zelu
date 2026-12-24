package com.koolicream.zelu

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat

private val FUNCS = setOf("sin(", "cos(", "tan(", "log(", "ln(", "√(")

// Reads a sum the way a calculator does: brackets first, then ^, then × and ÷, then + and −. Functions (sin, cos, tan
// in degrees; log, ln; √) take their argument from the brackets that follow.
private class SumReader(val t: List<String>) {
    var i = 0
    fun peek(): String? = t.getOrNull(i)
    fun expr(): Double? {
        var v = term() ?: return null
        while (true) when (peek()) {
            "+" -> { i++; v += term() ?: return null }
            "-" -> { i++; v -= term() ?: return null }
            else -> return v
        }
    }
    fun term(): Double? {
        var v = power() ?: return null
        while (true) when (peek()) {
            "×" -> { i++; v *= power() ?: return null }
            "÷" -> { i++; val d = power() ?: return null; if (d == 0.0) return null; v /= d }
            else -> return v
        }
    }
    fun power(): Double? {
        val b = unary() ?: return null
        if (peek() == "^") { i++; val e = power() ?: return null; return Math.pow(b, e) }
        return b
    }
    fun unary(): Double? {
        if (peek() == "-") { i++; return unary()?.let { -it } }
        return primary()
    }
    fun primary(): Double? {
        val tok = peek() ?: return null
        i++
        return when {
            tok == "(" -> { val v = expr() ?: return null; if (peek() == ")") i++; v }
            tok in FUNCS -> {
                val v = expr() ?: return null
                if (peek() == ")") i++
                when (tok) {
                    "sin(" -> Math.sin(Math.toRadians(v))
                    "cos(" -> Math.cos(Math.toRadians(v))
                    "tan(" -> Math.tan(Math.toRadians(v))
                    "log(" -> Math.log10(v)
                    "ln(" -> Math.log(v)
                    else -> Math.sqrt(v)
                }
            }
            else -> tok.toDoubleOrNull()
        }
    }
}

private fun evalSum(t: List<String>): Double? {
    if (t.isEmpty()) return null
    val r = SumReader(t)
    val v = r.expr() ?: return null
    return if (r.i == t.size) v else null
}

private fun showNum(v: Double): String = when {
    v.isNaN() || v.isInfinite() -> "Error"
    v == Math.floor(v) && Math.abs(v) < 1e12 -> v.toLong().toString()
    else -> String.format(java.util.Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
}

// A calculator sheet that slides up over the screen: it shows the sum as it is typed, keeps a history, and tapping a
// past result brings it back for the next calculation. The scientific keys open from a button above the basic keys.
@Composable internal fun CalculatorDialog(onDismiss: () -> Unit) {
    var tokens by remember { mutableStateOf(listOf<String>()) }   // the sum so far, e.g. 16, +, 32
    var entry by remember { mutableStateOf("") }                  // the number being typed
    var done by remember { mutableStateOf(false) }                // true right after = (entry holds the result)
    var doneLine by remember { mutableStateOf("") }               // the sum that gave the result, shown after =
    var sci by remember { mutableStateOf(false) }                 // scientific keys open
    val history = remember { mutableStateListOf<Pair<String, String>>() }   // (sum, result), newest first

    fun startFresh() { if (done) { tokens = emptyList(); entry = ""; done = false } }
    fun commit() { if (entry.isNotEmpty()) { tokens = tokens + entry; entry = "" } }
    fun digit(d: String) {
        startFresh()
        if (entry.length >= 15) return
        entry = if (entry == "0" || entry.isEmpty()) d else entry + d
    }
    fun dot() {
        startFresh()
        if (!entry.contains('.')) entry = if (entry.isEmpty()) "0." else "$entry."
    }
    fun op(o: String) {
        if (done) { tokens = listOf(entry); entry = ""; done = false }
        if (entry.isNotEmpty()) { tokens = tokens + entry; entry = "" }
        else if (tokens.isEmpty()) return
        else if (tokens.last().toDoubleOrNull() == null && tokens.last() != ")") { tokens = tokens.dropLast(1) + o; return }
        tokens = tokens + o
    }
    fun open(f: String) {
        if (done) { tokens = emptyList(); entry = ""; done = false }
        if (entry.isNotEmpty()) { tokens = tokens + entry + "×"; entry = "" }
        tokens = tokens + f
    }
    fun close() {
        if (done) return
        commit()
        if (tokens.isNotEmpty()) tokens = tokens + ")"
    }
    // Keys that change the number being typed right away: x², 1/x, n!, %, ±, π, e, abs.
    fun change(f: (Double) -> Double?) {
        val cur = if (done) entry else entry.ifEmpty { tokens.lastOrNull()?.takeIf { it.toDoubleOrNull() != null } ?: "0" }
        val v = cur.toDoubleOrNull() ?: return
        val r = f(v) ?: return
        if (entry.isEmpty() && !done && tokens.isNotEmpty() && tokens.last().toDoubleOrNull() != null) tokens = tokens.dropLast(1)
        entry = showNum(r)
        done = false
    }
    fun equals() {
        var full = if (entry.isNotEmpty()) tokens + entry else tokens.dropLastWhile { it.toDoubleOrNull() == null && it != ")" }
        val openCount = full.count { it == "(" || it in FUNCS } - full.count { it == ")" }
        if (openCount > 0) full = full + List(openCount) { ")" }
        val r = evalSum(full) ?: return
        val text = full.joinToString(" ")
        history.add(0, text to showNum(r))
        doneLine = "$text ="
        entry = showNum(r)
        tokens = emptyList()
        done = true
    }
    fun clear() { tokens = emptyList(); entry = ""; done = false; doneLine = "" }
    fun back() {
        if (done) return
        if (entry.isNotEmpty()) entry = entry.dropLast(1)
        else if (tokens.isNotEmpty()) tokens = tokens.dropLast(1)
    }
    fun pressKey(k: String) {
        when (k) {
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9" -> digit(k)
            "." -> dot()
            "+", "-", "×", "÷", "^" -> op(k)
            "=" -> equals()
            "C" -> clear()
            "⌫" -> back()
            "sin" -> open("sin(")
            "cos" -> open("cos(")
            "tan" -> open("tan(")
            "log" -> open("log(")
            "ln" -> open("ln(")
            "√" -> open("√(")
            "(" -> open("(")
            ")" -> close()
            "x²" -> change { it * it }
            "1/x" -> change { if (it == 0.0) null else 1 / it }
            "n!" -> change { v -> if (v < 0 || v != Math.floor(v) || v > 20) null else (1..v.toInt()).fold(1.0) { a, b -> a * b } }
            "%" -> change { it / 100 }
            "±" -> change { -it }
            "abs" -> change { Math.abs(it) }
            "π" -> { startFresh(); entry = showNum(Math.PI) }
            "e" -> { startFresh(); entry = showNum(Math.E) }
        }
    }

    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0.06f) }
    val shown = if (done) entry else entry.ifEmpty { if (tokens.isEmpty()) "0" else "" }
    val line = if (done) doneLine else tokens.joinToString(" ")
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { visible.targetState = true }

    val density = LocalDensity.current.density
    var opacity by rememberSaveable { mutableFloatStateOf(1f) }
    // The card's place and size in dp, from the top-left of the screen. -1 until it is first shown, then centred.
    var cx by rememberSaveable { mutableFloatStateOf(-1f) }
    var cy by rememberSaveable { mutableFloatStateOf(-1f) }
    var cw by rememberSaveable { mutableFloatStateOf(-1f) }
    var ch by rememberSaveable { mutableFloatStateOf(-1f) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The system bars are see-through, so the calculator's own colour runs behind them.
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.setDecorFitsSystemWindows(w, false)
                w.statusBarColor = android.graphics.Color.TRANSPARENT
                w.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).statusBarsPadding().padBarGap()
            .clickable { onDismiss() }) {
            val screenW = maxWidth.value
            val screenH = maxHeight.value
            val minW = minOf(260f, screenW); val minH = minOf(480f, screenH)
            if (cw < 0f) { cw = screenW * 0.94f; ch = minOf(740f, screenH * 0.9f); cx = (screenW - cw) / 2; cy = (screenH - ch) / 2 }
            // Keeps the card on screen and at least a usable size.
            fun place(x: Float, y: Float, w: Float, h: Float) {
                cw = w.coerceIn(minW, screenW); ch = h.coerceIn(minH, screenH)
                cx = x.coerceIn(0f, screenW - cw); cy = y.coerceIn(0f, screenH - ch)
            }
            AnimatedVisibility(visibleState = visible, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
                Box(Modifier.offset(cx.dp, cy.dp).size(cw.dp, ch.dp)) {
                    Column(Modifier.fillMaxSize()
                        .lift(zRound(28.dp), 3)
                        .clip(zRound(28.dp))
                        .background(ZColor.Card.copy(alpha = opacity))
                        .clickable(enabled = false) { }
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
                        // Drag the top of the calculator to move it.
                        Column(Modifier.fillMaxWidth().pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                place(cx + drag.x / density, cy + drag.y / density, cw, ch)
                            }
                        }) {
                            Box(Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(zRound(2.dp)).background(ZColor.Line))
                            }
                            // Title, then three small controls: scientific keys, how see-through, and close.
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.calculator), color = ZColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                CalcPill("f(x)", sci, stringResource(R.string.scientific_keys)) { sci = !sci }
                                val level = SEE_LEVELS.indexOfFirst { it == opacity }.coerceAtLeast(0)
                                CalcPill("◐ " + stringResource(SEE_NAMES[level]), level > 0, stringResource(R.string.see_through)) {
                                    opacity = SEE_LEVELS[(level + 1) % SEE_LEVELS.size]
                                }
                                Box(Modifier.size(36.dp).clip(CircleShape).background(ZColor.Paper).clickable { onDismiss() }.buttonLabel(stringResource(R.string.close)),
                                    contentAlignment = Alignment.Center) { ZGlyph("✕", color = ZColor.Muted, fontSize = 14.sp, modifier = Unspoken) }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Spacer(Modifier.height(4.dp))
                    Spacer(Modifier.height(8.dp))
                    // Past results as chips; tap one to carry on from it.
                    if (history.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(history.size) { i ->
                                val (sum, result) = history[i]
                                Row(Modifier.clip(zRound(14.dp)).background(ZColor.Paper)
                                    .clickable { entry = result; tokens = emptyList(); done = false; doneLine = "" }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text("$sum = ", color = ZColor.Muted, fontSize = 12.sp, maxLines = 1)
                                    Text(result, color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                    // The sum above, the number large below it, right-aligned, with no box around it.
                    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp), horizontalAlignment = Alignment.End) {
                        Text(line.ifEmpty { " " }, color = ZColor.Muted, fontSize = 16.sp, maxLines = 1, fontFamily = ZStyle.num)
                        FitText(shown.ifEmpty { "0" }, ZColor.Ink, 48f, FontWeight.SemiBold)
                    }
                    if (sci) {
                        Spacer(Modifier.height(8.dp))
                        KeyRows(listOf(
                            listOf("sin", "cos", "tan", "log", "ln"),
                            listOf("x²", "^", "√", "(", ")"),
                            listOf("π", "e", "n!", "1/x", "abs"),
                        ), sci = true, onKey = ::pressKey, modifier = Modifier.weight(3f))
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyRows(listOf(
                        listOf("C", "⌫", "%", "÷"),
                        listOf("7", "8", "9", "×"),
                        listOf("4", "5", "6", "-"),
                        listOf("1", "2", "3", "+"),
                        listOf("±", "0", ".", "="),
                    ), sci = false, onKey = ::pressKey, modifier = Modifier.weight(5f))
                        }
                    }
                    // Grips on every edge and corner: drag one to resize from that side.
                    val g = 18.dp; val c = 32.dp
                    ResizeGrip(Modifier.align(Alignment.TopStart).size(c)) { dx, dy -> place(cx + dx, cy + dy, cw - dx, ch - dy) }
                    ResizeGrip(Modifier.align(Alignment.TopEnd).size(c)) { dx, dy -> place(cx, cy + dy, cw + dx, ch - dy) }
                    ResizeGrip(Modifier.align(Alignment.BottomStart).size(c)) { dx, dy -> place(cx + dx, cy, cw - dx, ch + dy) }
                    ResizeGrip(Modifier.align(Alignment.BottomEnd).size(c)) { dx, dy -> place(cx, cy, cw + dx, ch + dy) }
                    ResizeGrip(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = c).height(g)) { _, dy -> place(cx, cy + dy, cw, ch - dy) }
                    ResizeGrip(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = c).height(g)) { _, dy -> place(cx, cy, cw, ch + dy) }
                    ResizeGrip(Modifier.align(Alignment.CenterStart).fillMaxHeight().padding(vertical = c).width(g)) { dx, _ -> place(cx + dx, cy, cw - dx, ch) }
                    ResizeGrip(Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = c).width(g)) { dx, _ -> place(cx, cy, cw + dx, ch) }
                }
            }
        }
    }
}

// An invisible touch area that reports how far a finger moved, in dp.
@Composable private fun ResizeGrip(modifier: Modifier, onDrag: (Float, Float) -> Unit) {
    val density = LocalDensity.current.density
    val now by rememberUpdatedState(onDrag)
    Box(modifier.pointerInput(Unit) {
        detectDragGestures { change, drag -> change.consume(); now(drag.x / density, drag.y / density) }
    })
}

private val SEE_LEVELS = listOf(1f, 0.85f, 0.65f)
private val SEE_NAMES = listOf(R.string.see_solid, R.string.see_light, R.string.see_clear)

@Composable private fun CalcPill(text: String, on: Boolean, label: String, onClick: () -> Unit) {
    Box(Modifier.height(36.dp).clip(zRound(18.dp)).background(if (on) ZColor.Tile else ZColor.Paper).clickable { onClick() }
        .buttonLabel(label).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) ZColor.Accent else ZColor.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Unspoken)
    }
}

// Numbers on grey; C, ⌫, % and ± in muted text; operators on a light tint with coloured signs; only = is solid.
// Every key shrinks a little while pressed.
@Composable private fun KeyRows(rows: List<List<String>>, sci: Boolean, onKey: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (sci) 8.dp else 10.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (sci) 8.dp else 10.dp)) {
                row.forEach { k ->
                    val eq = k == "="
                    val isOp = k in listOf("÷", "×", "-", "+", "^")
                    val fn = k in listOf("C", "⌫", "%", "±")
                    val shape = zRound(if (sci) 14.dp else 20.dp)
                    Box(Modifier.weight(1f).fillMaxHeight().zPress().then(if (eq) Modifier.lift(shape, 2) else Modifier).clip(shape)
                        .background(when { eq -> ZColor.Accent; isOp -> ZColor.Tile; else -> ZColor.Paper }).clickable { onKey(k) },
                        contentAlignment = Alignment.Center) {
                        Text(when (k) { "^" -> "xʸ"; "-" -> "−"; else -> k },
                            color = when { eq -> ZColor.AccentInk; isOp -> ZColor.Accent; fn || sci -> ZColor.Muted; else -> ZColor.Ink },
                            fontSize = when { sci -> 14.sp; isOp || eq -> 24.sp; fn -> 18.sp; else -> 22.sp }, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
