package com.koolicream.zelu

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// What one day of the desk calendar cost: its payments, then the bills that fall on it. Built only from parts other screens have.

/** @param rows that day's payments, from [InsightsData.onDay] */
@Composable internal fun DaySheet(d: DeskDay, rows: List<Row>, onPayment: (Row) -> Unit, onBill: (DeskBill) -> Unit, onDismiss: () -> Unit) {
    val hidden = Privacy.hideBalance; val c = Look.colors
    val sub = if (d.day.spent > 0) (if (hidden) HOME_MASK else money(d.day.spent)) + " spent, " + plural(d.day.payments, "payment", "payments") else plural(d.bills.size, "bill", "bills")
    LookSheet(dayName(d.day), sub, onDismiss = onDismiss) {
        val go = sheetGo(onDismiss)
        if (rows.isNotEmpty()) RowCard { rows.forEachIndexed { i, r -> PayRow(r, TxnTime.label(r), topLine = i > 0, bottomLine = i < rows.lastIndex, order = i) { go { onPayment(r) } } } }
        if (d.bills.isNotEmpty()) RowCard(if (rows.isEmpty()) Modifier else Modifier.padding(top = 12.dp)) {
            d.bills.forEachIndexed { i, b ->
                val state = when (b.state) { BillMarkState.PAID -> "Paid"; BillMarkState.LATE -> "Not paid"; BillMarkState.DUE -> "To pay" }
                LineRow(i > 0, b.icon, b.name, state, b.name + ", " + state + ", " + (if (hidden) "amount hidden" else money(b.amount)), { go { onBill(b) } }) {
                    EyeText(rows.size + i, money(b.amount), c.ink, Look.text(16f, FontWeight.SemiBold, even = true))
                }
            }
        }
    }
}
