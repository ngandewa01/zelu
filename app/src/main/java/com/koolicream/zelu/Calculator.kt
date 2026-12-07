package com.koolicream.zelu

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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

// Works out a sum the way a calculator does: × and ÷ before + and −, with the whole sum shown while you type.
private fun evalSum(t: List<String>): Double? {
    if (t.isEmpty() || t.size % 2 == 0) return null
    val vals = ArrayList<Double>()
    val ops = ArrayList<Char>()
    var cur = t[0].toDoubleOrNull() ?: return null
    var i = 1
    while (i < t.size) {
        val op = t[i].firstOrNull() ?: return null
        val rhs = t[i + 1].toDoubleOrNull() ?: return null
        when (op) {
            '×' -> cur *= rhs
            '÷' -> { if (rhs == 0.0) return null; cur /= rhs }
            else -> { vals.add(cur); ops.add(op); cur = rhs }
        }
        i += 2
    }
    vals.add(cur)
    var total = vals[0]
    for (j in ops.indices) total = if (ops[j] == '+') total + vals[j + 1] else total - vals[j + 1]
    return total
}

private fun showNum(v: Double): String = when {
    v.isNaN() || v.isInfinite() -> "Error"
    v == Math.floor(v) && Math.abs(v) < 1e12 -> v.toLong().toString()
    else -> String.format(java.util.Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
}

// A calculator sheet that slides up over the screen: it shows the sum as it is typed, keeps a history, and tapping a
// past result brings it back for the next calculation.
@Composable internal fun CalculatorDialog(onDismiss: () -> Unit) {
    var tokens by remember { mutableStateOf(listOf<String>()) }   // the sum so far, e.g. 16, +, 32
    var entry by remember { mutableStateOf("") }                  // the number being typed
    var done by remember { mutableStateOf(false) }                // true right after = (entry holds the result)
    var doneLine by remember { mutableStateOf("") }               // the sum that gave the result, shown after =
    val history = remember { mutableStateListOf<Pair<String, String>>() }   // (sum, result), newest first

    fun digit(d: String) {
        if (done) { entry = ""; tokens = emptyList(); done = false }
        if (entry.length >= 15) return
        entry = if (entry == "0" || entry.isEmpty()) d else entry + d
    }
    fun dot() {
        if (done) { entry = "0"; tokens = emptyList(); done = false }
        if (!entry.contains('.')) entry = if (entry.isEmpty()) "0." else "$entry."
    }
    fun op(o: String) {
        if (done) { tokens = listOf(entry); entry = ""; done = false }
        if (entry.isNotEmpty()) { tokens = tokens + entry; entry = "" }
        else if (tokens.isEmpty()) return
        else if (tokens.last().toDoubleOrNull() == null) { tokens = tokens.dropLast(1) + o; return }
        tokens = tokens + o
    }
    fun equals() {
        val full = if (entry.isNotEmpty()) tokens + entry else tokens.dropLastWhile { it.toDoubleOrNull() == null }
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
            in listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9") -> digit(k)
            "." -> dot()
            "+", "-", "×", "÷" -> op(k)
            "=" -> equals()
            "C" -> clear()
            "⌫" -> back()
        }
    }

    val view = LocalView.current
    SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0.06f) }
    val shown = if (done) entry else entry.ifEmpty { if (tokens.isEmpty()) "0" else "" }
    val line = if (done) doneLine else tokens.joinToString(" ")
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { visible.targetState = true }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable { onDismiss() }, contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(visibleState = visible, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                Column(Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .background(ZColor.Card.copy(alpha = 0.93f))
                    .clickable(enabled = false) { }
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 22.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.calculator), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(stringResource(R.string.close), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onDismiss() }.padding(6.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    if (history.isNotEmpty()) {
                        Text(stringResource(R.string.history), color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 130.dp)) {
                            items(history.size) { i ->
                                val (sum, result) = history[i]
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { entry = result; tokens = emptyList(); done = false; doneLine = "" }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(sum, color = ZColor.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text("= $result", color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterEnd) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(line.ifEmpty { " " }, color = ZColor.Muted, fontSize = 15.sp, maxLines = 1)
                            Text(shown.ifEmpty { "0" }, color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val rows = listOf(
                        listOf("C", "⌫", "÷", "×"),
                        listOf("7", "8", "9", "-"),
                        listOf("4", "5", "6", "+"),
                        listOf("1", "2", "3", "="),
                        listOf("0", "."),
                    )
                    rows.forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { k ->
                                val isOp = k in listOf("÷", "×", "-", "+", "=")
                                val wide = row.size == 2 && k == "0"
                                Box(Modifier.weight(if (wide) 2f else 1f).height(54.dp).clip(RoundedCornerShape(14.dp))
                                    .background(if (isOp) ZColor.Accent else ZColor.Tile).clickable { pressKey(k) },
                                    contentAlignment = Alignment.Center) {
                                    Text(k, color = if (isOp) ZColor.AccentInk else ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
