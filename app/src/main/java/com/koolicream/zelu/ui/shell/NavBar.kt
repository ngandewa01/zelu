package com.koolicream.zelu.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.koolicream.zelu.ui.kit.Ic
import com.koolicream.zelu.ui.kit.IcLayer
import com.koolicream.zelu.ui.kit.IcLayers
import com.koolicream.zelu.ui.kit.Ico
import com.koolicream.zelu.ui.kit.press
import com.koolicream.zelu.ui.theme.LocalPal
import com.koolicream.zelu.ui.theme.ZText
import com.koolicream.zelu.ui.theme.cssShadow
import com.koolicream.zelu.ui.theme.zStyle

enum class Tab(val label: String) { HOME("Home"), PAYMENTS("Payments"), INSIGHTS("Insights"), BILLS("Bills") }

/** The floating bottom bar: four tabs and the round + in the middle. [badge] counts bills late or due today. */
@Composable
fun NavBar(tab: Tab, badge: Int, onTab: (Tab) -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(36.dp)
    Row(modifier.padding(12.dp).fillMaxWidth().height(72.dp).cssShadow(p.e3, shape).clip(shape).background(p.bar).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        NavItem(Tab.HOME, tab, 0, onTab, Modifier.weight(1f))
        NavItem(Tab.PAYMENTS, tab, 0, onTab, Modifier.weight(1f))
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(60.dp).cssShadow(p.e2, CircleShape).clip(CircleShape).background(p.plus).press(.94f, onClick = onPlus),
                contentAlignment = Alignment.Center) { Ic(Ico.plus, p.onPlus, 28.dp, 2.4f) }
        }
        NavItem(Tab.INSIGHTS, tab, 0, onTab, Modifier.weight(1f))
        NavItem(Tab.BILLS, tab, badge, onTab, Modifier.weight(1f))
    }
}

@Composable
private fun NavItem(t: Tab, cur: Tab, badge: Int, onTab: (Tab) -> Unit, modifier: Modifier) {
    val p = LocalPal.current
    val on = t == cur
    val a by animateFloatAsState(if (on) 1f else 0f, tween(120), label = "nav")
    val c = if (on) p.ink else p.ink3
    Column(modifier.height(64.dp).press(.95f) { onTab(t) }, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(24.dp)) {
            val off = when (t) { Tab.HOME -> Ico.homeOff; Tab.PAYMENTS -> Ico.payOff; Tab.INSIGHTS -> Ico.insOff; Tab.BILLS -> Ico.billsOff }
            Ic(off, c, modifier = Modifier.graphicsLayer { alpha = 1 - a })
            IcLayers(onLayers(t, p.ink, p.bar), modifier = Modifier.graphicsLayer { alpha = a })
            if (badge > 0) Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(x = 13.dp, y = (-8).dp).heightIn(min = 18.dp).widthIn(min = 18.dp)
                .clip(RoundedCornerShape(11.dp)).background(p.bar).padding(2.dp)) {
                Box(Modifier.height(18.dp).widthIn(min = 18.dp).clip(RoundedCornerShape(9.dp)).background(p.acc).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center) {
                    ZText(badge.toString(), zStyle(p.skin, 11f, p.onAcc, 600, lineHeight = 18f, align = TextAlign.Center, tabular = true))
                }
            }
        }
        ZText(t.label, zStyle(p.skin, 12f, c, if (on) 600 else 500), maxLines = 1)
    }
}

/** A tab's "on" icon: filled parts in ink, strokes at 2, and cut lines in the bar's colour. */
private fun onLayers(t: Tab, ink: androidx.compose.ui.graphics.Color, bar: androidx.compose.ui.graphics.Color) = when (t) {
    Tab.HOME -> listOf(IcLayer(Ico.homeWalls, ink, null), IcLayer(Ico.homeRoof, ink, 2f))
    Tab.PAYMENTS -> listOf(IcLayer(Ico.payBody, ink, null), IcLayer(Ico.payLines, bar, 1.8f))
    Tab.INSIGHTS -> listOf(IcLayer(Ico.insPie, ink, null), IcLayer(Ico.insSlice, ink, null))
    Tab.BILLS -> listOf(IcLayer(Ico.billsRings, ink, 2f), IcLayer(Ico.billsTop, ink, null), IcLayer(Ico.billsPage, ink, null), IcLayer(Ico.billsTick, bar, 1.8f))
}
