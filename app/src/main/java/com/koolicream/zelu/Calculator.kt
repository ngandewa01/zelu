package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

// A plain calculator for working out a payment or a split. Numbers are kept as text until a sum is worked out.
@Composable internal fun CalculatorDialog(onDismiss: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    var acc by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf<Char?>(null) }
    var fresh by remember { mutableStateOf(true) }

    fun apply(a: Double, o: Char, b: Double): Double = when (o) {
        '+' -> a + b
        '-' -> a - b
        '×' -> a * b
        else -> if (b == 0.0) Double.NaN else a / b
    }
    fun show(v: Double): String = when {
        v.isNaN() || v.isInfinite() -> "Error"
        v == Math.floor(v) && Math.abs(v) < 1e12 -> v.toLong().toString()
        else -> String.format(java.util.Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }
    fun press(k: String) {
        when (k) {
            in "0123456789" -> { display = if (fresh || display == "0") k else display + k; fresh = false }
            "." -> { if (fresh) { display = "0."; fresh = false } else if (!display.contains('.')) display += "." }
            "C" -> { display = "0"; acc = null; op = null; fresh = true }
            "⌫" -> { display = if (fresh) display else if (display.length > 1) display.dropLast(1) else "0" }
            "=" -> {
                val o = op
                if (o != null && acc != null) display = show(apply(acc!!, o, display.toDoubleOrNull() ?: 0.0))
                acc = null; op = null; fresh = true
            }
            else -> {   // + − × ÷
                val cur = display.toDoubleOrNull() ?: 0.0
                val a = acc
                val o = op
                val next = if (a != null && o != null && !fresh) apply(a, o, cur) else cur
                acc = next; op = k[0]; display = show(next); fresh = true
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(ZColor.Card).padding(16.dp)) {
            Text(stringResource(R.string.calculator), color = ZColor.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ZColor.Tile).padding(horizontal = 14.dp, vertical = 16.dp),
                contentAlignment = Alignment.CenterEnd) {
                Text(display, color = ZColor.Ink, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
                            .background(if (isOp) ZColor.Accent else ZColor.Tile).clickable { press(if (k == "-") "-" else k) },
                            contentAlignment = Alignment.Center) {
                            Text(k, color = if (isOp) ZColor.AccentInk else ZColor.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.close), color = ZColor.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.End).clickable { onDismiss() }.padding(8.dp))
        }
    }
}
