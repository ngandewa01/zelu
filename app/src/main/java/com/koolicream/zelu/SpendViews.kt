package com.koolicream.zelu

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun BucketsView(
    list: List<Row>, prevByCat: Map<String, Double> = emptyMap(),
    budgets: Map<String, Double> = emptyMap(), onEditBudgets: () -> Unit = {},
    onTrends: (() -> Unit)? = null,
    onCalendar: (() -> Unit)? = null, calActive: Boolean = false,
    dayLabel: String? = null, onClearDay: () -> Unit = {},
    slot: @Composable () -> Unit = {},
    afterSummary: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
    tabs: @Composable () -> Unit = {},
    showSummary: Boolean = true,
    showCategories: Boolean = true,
    prevLabel: String = "last month",
    monthlyBudget: Double = 0.0, onEditMonthly: () -> Unit = {}, onSetBudget: (String) -> Unit = {},
    onOpenCategory: (String) -> Unit = {},
    onDrill: (String, List<Row>) -> Unit,
) {
    val cats = Analytics.byCategory(list)
    val total = cats.sumOf { it.second }.coerceAtLeast(1.0)
    Text(stringResource(R.string.where_it_went), color = ZColor.Ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
    // Three slim, equal buttons the height of the tabs: a bright icon on a round tile, then the word. White, so they
    // read as buttons next to the tabs below.
    @Composable fun RowScope.ToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, light: Long, dark: Long,
                                        on: Boolean, onClick: () -> Unit) {
        val tint = Color(if (ZTheme.dark) dark else light)
        Row(
            Modifier.weight(1f).clip(zRound(22.dp))
                .background(if (on) tint.copy(alpha = if (ZTheme.dark) 0.22f else 0.14f) else ZColor.Tile)
                .border(if (on) 1.5.dp else 1.dp, if (on) tint else ZColor.Line, zRound(22.dp))
                .clickable { onClick() }.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp).zCard(CircleShape), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(7.dp))
            FitText(label, ZColor.Ink, 13f, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
        }
    }
    if (dayLabel != null) {
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.clip(zRound(16.dp)).background(ZColor.OrangeSoft).clickable(onClickLabel = "Show every day") { onClearDay() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.showing, dayLabel), color = ZColor.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            ZGlyph("✕", color = ZColor.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Unspoken)
        }
    }
    tabs()
    slot()
    if (cats.isEmpty()) { Panel { MutedText(stringResource(R.string.no_spending_in_this_view)) }; return }
    fun rowsFor(c: String) = list.filter { it.kind == Kind.EXPENSE && it.category == c }

    // Chart groups: top 6 categories, the rest folded into "Other".
    val topN = cats.take(6)
    val rest = cats.drop(6)
    val groups = topN.map { Triple(it.first, it.second, catColor(it.first)) } +
        (if (rest.isNotEmpty()) listOf(Triple("Other", rest.sumOf { it.second }, ZColor.Muted)) else emptyList())
    fun rowsForGroup(name: String) =
        if (name == "Other") rest.flatMap { rowsFor(it.first) } else rowsFor(name)

    if (showSummary) Panel {
        // The total sits inside the pie; how much and how fast against the budget is on Home.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Donut(groups.map { it.third to (it.second / total).toFloat() }, money(total),
                if (cats.size == 1) "1 category" else "${cats.size} categories", 150.dp, 22.dp) { i ->
                onDrill(groups[i].first, rowsForGroup(groups[i].first))
            }
        }

        // One line on how the month compares, then each category as a chip. The full list, with budgets, is in Categories.
        val prevTotal = prevByCat.values.sum()
        val compare = prevTotal > 0 && dayLabel == null
        val ch = if (compare) ((total - prevTotal) / prevTotal * 100).toInt() else 0
        if (ch != 0) {
            Spacer(Modifier.height(10.dp))
            Text((if (ch > 0) "▲ " else "▼ ") + kotlin.math.abs(ch) + "% vs " + prevLabel, color = if (ch > 0) ZColor.Ink else ZColor.Income,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(12.dp))
        CategoryChips(groups.map { Triple(catName(it.first), it.third, Math.round(it.second / total * 100).toInt()) }) { name -> onDrill(name, rowsForGroup(name)) }
    }

    if (showSummary) afterSummary()
    if (!showCategories) return
    val top = cats.first().second
    var catsAll by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    // The month's budget lives here, next to what was spent, and is set from here.
    @Composable fun budgetLink() = Text(
        if (monthlyBudget > 0) stringResource(R.string.budget_amount, money(monthlyBudget)) else stringResource(R.string.set_monthly_budget),
        color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.clip(zRound(8.dp)).clickable { onEditMonthly() }.padding(horizontal = 6.dp, vertical = 4.dp))
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.by_category), ZColor.Ink)
            FoldArrow(catsAll, Modifier.clip(CircleShape).clickable { catsAll = !catsAll })
            Spacer(Modifier.weight(1f))
            if (dayLabel == null && !bigText) budgetLink()
        }
        // With large text there is no room beside the heading, so the budget link takes its own line under it.
        if (dayLabel == null && bigText) budgetLink()
        // The arrow folds the whole list away (just this heading stays) or opens all of it.
        // Longer lists open on the five biggest, with a button for the rest.
        var catsMore by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        val shownCats = if (!catsAll) emptyList() else if (catsMore || cats.size <= 6) cats else cats.take(5)
        shownCats.forEachIndexed { i, (c, v) ->
            Spacer(Modifier.height(if (i == 0) 10.dp else 16.dp))
            // A day picked on the calendar keeps the short list of that day's payments; otherwise a category is a page of its own.
            Column(Modifier.fillMaxWidth().clip(zRound(10.dp)).clickable { if (dayLabel == null) onOpenCategory(c) else onDrill(c, rowsFor(c)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MerchantTile("", c, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    val prev0 = prevByCat[c]
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (c in CustomCats.names) customLabel(c) else catName(c), color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // A category with nothing in the same days last month gets one small grey tag, on the name's line.
                        if (dayLabel == null && (prev0 == null || prev0 <= 0)) Text(stringResource(R.string.new_label), color = ZColor.Muted, fontSize = 11.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 8.dp).clip(zRound(4.dp)).background(ZColor.Tile).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(v), fontFamily = ZStyle.num, color = ZColor.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        // The change as money against its baseline ("+₹13,600 vs 30 Oct–16 Nov"), or its share when there is none.
                        val d = if (dayLabel == null && prev0 != null && prev0 > 0) v - prev0 else null
                        if (d != null && Math.abs(d) >= 1) Text((if (d > 0) "+" else "−") + money(Math.abs(d)) + " vs " + prevLabel,
                            color = if (d > 0) ZColor.Warn else ZColor.Income, fontSize = 12.sp, maxLines = 1)
                        else Text("${Math.round(v / total * 100)}%", color = ZColor.Muted, fontSize = 12.sp)
                    }
                }
                Row(Modifier.padding(start = 44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val budget = if (dayLabel == null) budgets[c] else null
                    if (budget != null && budget > 0) {
                        if (v > budget) TonePill("Over by " + money(v - budget), ZColor.Warn, ZColor.WarnSoft)
                        else TonePill(money(v) + " of " + money(budget), ZColor.InkSoft, ZColor.Paper)
                    }
                    // A button only where it says something: sort what nothing could, or change a budget already set. A new
                    // budget is set on the category's own page, so "Set budget" isn't repeated on every row.
                    if (dayLabel == null && (c == "Unknown" || (budget != null && budget > 0))) {
                        Spacer(Modifier.weight(1f))
                        val label = if (c == "Unknown") stringResource(R.string.categorise_action) else stringResource(R.string.budget_action)
                        Text(label, color = ZColor.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(zRound(8.dp))
                                .clickable { if (c == "Unknown") onDrill(c, rowsFor(c)) else onSetBudget(c) }
                                .padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                }
                val budget = if (dayLabel == null) budgets[c] else null
                Spacer(Modifier.height(8.dp))
                Box(Modifier.padding(start = 44.dp)) {
                if (budget != null && budget > 0) Meter((v / budget).toFloat().coerceIn(0f, 1f), if (v > budget) ZColor.Warn else ZColor.Income)
                // No budget: a quiet bar for its share, never red, so it can't read as a warning.
                else Meter((v / top).toFloat(), ZColor.Muted.copy(alpha = 0.45f))
                }
            }
        }
        if (catsAll && cats.size > 6) {
            Spacer(Modifier.height(14.dp))
            Text(if (catsMore) stringResource(R.string.show_top_5) else stringResource(R.string.show_all_categories_n, cats.size), color = ZColor.Accent, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(zRound(12.dp)).border(1.dp, ZColor.Line, zRound(12.dp)).clickable { catsMore = !catsMore }.padding(vertical = 14.dp))
        }
        footer()
    }
}
