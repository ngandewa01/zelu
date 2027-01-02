package com.koolicream.zelu

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Every shop, bank and card network mark in the app's own tiles, today's beside the proposed one, in light and dark.
@RunWith(AndroidJUnit4::class)
class QaMarksTest {
    @get:Rule val compose = createComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val kinds: Map<String, String> = inst.context.assets.open("marks/marks.txt").bufferedReader().readLines()
        .filter { it.isNotBlank() }.associate { it.substringBefore(' ') to it.substringAfter(' ') }
    private val names = kinds.keys.sortedBy { (if (it.startsWith("net_")) "2" else if (it.startsWith("bank_")) "1" else "0") + it }
    private fun res(n: String) = R.drawable::class.java.getField(n).getInt(null)
    private fun after(n: String): Bitmap? = try { inst.context.assets.open("marks/$n.png").use { BitmapFactory.decodeStream(it) } } catch (_: Throwable) { null }

    @Composable private fun After(b: Bitmap, size: Dp, corner: Dp) = Image(b.asImageBitmap(), null, Modifier.size(size).clip(RoundedCornerShape(corner))
        .border(Dp.Hairline, Color(0x141B1C19), RoundedCornerShape(corner)), contentScale = ContentScale.Crop)

    @Composable private fun Cell(n: String) {
        val c = Look.colors; val k = kinds[n] ?: "ok"; val b = remember(n) { after(n) }
        Column(Modifier.width(128.dp).padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.removePrefix("pay_").removePrefix("bank_").removePrefix("net_"), color = c.ink2, style = Look.text(10f), maxLines = 1, modifier = Modifier.weight(1f))
                val (t, col) = when (k) { "shape" -> "FAIL shape" to Color(0xFFD23C2E); "small" -> "FAIL small" to Color(0xFFD9822B); else -> "" to Color.Transparent }
                if (t.isNotEmpty()) Text(t, color = col, style = Look.text(9f, FontWeight.Bold))
            }
            Spacer(Modifier.height(3.dp))
            if (n.startsWith("net_")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // the card front's box, as on a credit card
                Box(Modifier.size(34.dp, 24.dp).background(Color.White, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { Image(androidx.compose.ui.res.painterResource(res(n)), null, Modifier.size(28.dp, 18.dp)) }
                LogoTile(res(n), 44.dp, 14.dp)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    LogoTile(res(n), 56.dp, 18.dp); if (b != null) After(b, 56.dp, 18.dp)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoTile(res(n), 44.dp, 14.dp); if (b != null) After(b, 44.dp, 14.dp)
                    if (n.startsWith("bank_")) { LogoTile(res(n), 24.dp, 7.dp); if (b != null) After(b, 24.dp, 7.dp) }
                }
            }
        }
    }

    private fun run(dark: Boolean) {
        val dir = File(inst.targetContext.getExternalFilesDir(null), "qa/marks").apply { mkdirs() }
        ZTheme.dark = dark
        val per = 18; var page by mutableStateOf(0); val pages = (names.size + per - 1) / per
        compose.setContent {
            val c = Look.colors
            Column(Modifier.fillMaxSize().background(c.page).padding(12.dp)) {
                Text("${if (dark) "Dark" else "Light"} · page ${page + 1} of $pages · left is today, right is proposed", color = c.ink, style = Look.text(12f, FontWeight.Medium))
                Spacer(Modifier.height(8.dp))
                names.drop(page * per).take(per).chunked(3).forEach { r ->
                    Row(Modifier.background(c.card, RoundedCornerShape(14.dp)).padding(8.dp)) { r.forEach { Cell(it) } }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        for (p in 0 until pages) {
            compose.runOnIdle { page = p }; compose.waitForIdle()
            val img = compose.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "${if (dark) "dark" else "light"}-${"%02d".format(p + 1)}.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        ZTheme.dark = false
    }

    @Test fun light() = run(false)
    @Test fun dark() = run(true)
}
