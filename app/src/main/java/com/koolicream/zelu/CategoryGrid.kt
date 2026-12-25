package com.koolicream.zelu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Which categories you pick most, so the picker can show them first. */
internal object CatUse {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("zelu_catuse", android.content.Context.MODE_PRIVATE)
    fun add(ctx: android.content.Context, c: String) { val p = prefs(ctx); p.edit().putInt(c, p.getInt(c, 0) + 1).apply() }
    fun top(ctx: android.content.Context, from: List<String>, n: Int): List<String> {
        val p = prefs(ctx); return from.filter { p.getInt(it, 0) > 0 }.sortedByDescending { p.getInt(it, 0) }.take(n)
    }
}

/**
 * The category grid: a search box, the four you use most, every category four to a row, then what a payment can be other
 * than spending (money in, transfer, card bill, lent, borrowed, ignore). The current one is filled. Tap picks it.
 */
@Composable internal fun CategoryGrid(current: String?, onPick: (Kind, String) -> Unit, onNew: () -> Unit, scroll: Boolean = true) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val cats = Classifier.CATEGORIES.keys.toList() + CustomCats.names
    fun kindOf(c: String) = if (c == "Investment") Kind.INVEST else Kind.EXPENSE
    fun choose(k: Kind, c: String) { CatUse.add(ctx, c); onPick(k, c) }
    val catTiles = cats.map { c -> catPick(c, c == current) { choose(kindOf(c), c) } }
    val others = listOf(
        kindPick("income", stringResource(R.string.money_in), current == "Income") { choose(Kind.INCOME, "Income") },
        kindPick("transfer", "Transfer", current == "Transfer") { choose(Kind.TRANSFER, "Transfer") },
        kindPick("cardbill", "Card bill", current == "Card bill") { choose(Kind.TRANSFER, "Card bill") },
        kindPick("lent", stringResource(R.string.lent), current == "Lent") { choose(Kind.LENT, "Lent") },
        kindPick("borrowed", stringResource(R.string.borrowed), current == "Borrowed") { choose(Kind.BORROWED, "Borrowed") },
        kindPick("ignore", stringResource(R.string.ignore), current == "Ignore") { choose(Kind.IGNORE, "Ignore") },
    )
    val newTile = kindPick("new", "New category", false) { onNew() }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).border(1.dp, ZColor.Line, zRound(24.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = ZColor.Muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Box(Modifier.weight(1f)) {
                if (q.isEmpty()) Text("Search categories", color = ZColor.Muted, fontSize = 15.sp)
                BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = ZColor.Ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(ZColor.Accent), modifier = Modifier.fillMaxWidth())
            }
        }
        Column(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
            val f = q.trim().lowercase()
            if (f.isNotEmpty()) {
                val m = (catTiles + others).filter { it.label.lowercase().contains(f) }
                GridHead(if (m.isEmpty()) "No match" else "Matches"); Tiles(m + if (m.isEmpty()) listOf(newTile) else emptyList())
            } else {
                val top = CatUse.top(ctx, cats, 4)
                if (top.isNotEmpty()) { GridHead("Most used"); Tiles(top.map { c -> catTiles[cats.indexOf(c)] }) }
                GridHead("Spending"); Tiles(catTiles + newTile)
                GridHead("Not spending"); Tiles(others)
            }
        }
    }
}

@Composable private fun GridHead(t: String) {
    Text(t, color = ZColor.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 4.dp))
}

@Composable private fun Tiles(list: List<Pick>) {
    list.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { p ->
                Column(Modifier.weight(1f).heightIn(min = 84.dp).clip16().clickable { p.onClick() }.padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(48.dp).background(if (p.selected) ZColor.Accent else ZColor.Tile, zRound(16.dp)), contentAlignment = Alignment.Center) {
                        Icon(p.icon, null, tint = if (p.selected) ZColor.AccentInk else p.tint, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(p.label, color = if (p.selected) ZColor.Accent else ZColor.Ink, fontSize = 12.sp, lineHeight = 15.sp,
                        fontWeight = if (p.selected) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center,
                        // A long single word ("Entertainment") is drawn a touch tighter so it never breaks mid-word.
                        letterSpacing = if (p.label.length > 11 && !p.label.contains(' ')) (-0.4).sp else 0.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun Modifier.clip16() = this.clip(zRound(16.dp))
