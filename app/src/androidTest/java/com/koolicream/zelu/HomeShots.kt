package com.koolicream.zelu

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Test branch only: puts made-up data matching the approved mock (no real accounts) on the emulator, opens the app in
// each theme and saves screenshots for the picture pairs.
@RunWith(AndroidJUnit4::class)
class HomeShots {
    @get:Rule val rule = createEmptyComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = ins.targetContext
    private val out: File by lazy { File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() } }

    private val days = listOf(2140,980,1460,1720,720,1180,1640,860,1460,1520,940,1180,1260,610,1390,1080,1250,2860,3420,2240,3880,2610,3090,2690)
    private val today = listOf(
        Triple("1:05 PM", "DMart", "Shopping" to 870), Triple("10:58 AM", "Swiggy", "Food" to 384),
        Triple("10:45 AM", "Apollo Pharmacy", "Health" to 420), Triple("10:30 AM", "Sri Sai Vegetables", "Groceries" to 160),
        Triple("10:02 AM", "Blinkit", "Groceries" to 590), Triple("9:20 AM", "Rapido", "Transport" to 96),
        Triple("8:40 AM", "Ramesh auto", "Transport" to 140), Triple("8:10 AM", "Anna Tea Stall", "Food" to 30))

    private fun row(id: String, date: String, rupees: Int, name: String, cat: String, time: String, kind: Kind = Kind.EXPENSE) =
        Row(id, date, rupees * 100L, if (kind == Kind.INCOME) Dir.CREDIT else Dir.DEBIT, name, null,
            "Paid Rs.$rupees to $name at $time", "manual", "Your bank 0000", kind, cat, 0L)

    private fun seed() {
        Storage.clearTransactions(ctx)
        MonthCycle.save(ctx, MonthCycle.Rule(payday = true, fixed = true, day = 27))
        Storage.saveMonthlyBudget(ctx, 60000.0)
        // History back to 27 Oct 2025, so the arrows and longer periods have months to show (made-up amounts).
        var h = "2025-10-27"; var k = 0
        while (h < "2026-11-27") {
            val amt = 1200 + ((k * 7919) % 1500)
            Storage.addManualTxn(ctx, row("h$k", h, amt, "Corner Store", "Groceries", "6:30 PM"), null)
            h = Dates.shiftDays(h, 1); k++
        }
        val start = "2026-11-27"
        days.forEachIndexed { i, amt ->
            val d = Dates.shiftDays(start, i)
            if (i == days.size - 1) {
                var left = amt
                today.forEachIndexed { k, (t, n, ca) -> Storage.addManualTxn(ctx, row("t$k", d, ca.second, n, ca.first, t), null); left -= ca.second }
                Storage.addManualTxn(ctx, row("t9", d, 2400, "Meera K", "Income", "10:12 AM", Kind.INCOME), null)
                if (left > 0) Storage.addManualTxn(ctx, row("tf", d, left, "Corner Store", "Groceries", "7:30 AM"), null)
            } else Storage.addManualTxn(ctx, row("d$i", d, amt, "Corner Store", "Groceries", "6:30 PM"), null)
        }
        val now = System.currentTimeMillis()
        Storage.saveBalances(ctx, mapOf("Your bank 0000" to (312480.0 to now - 2 * 3600_000L), "Salary account 0000" to (148620.0 to now - 26 * 3600_000L),
            "Second bank 0000" to (74329.0 to now - 3 * 3600_000L), "Joint account 0000" to (41250.0 to now - 4 * 86_400_000L)), emptyMap(), replace = true)
        Storage.addManualReminder(ctx, "Rent", 12000.0, "2026-12-22", true)
        Thread.sleep(5)
        Storage.addManualReminder(ctx, "Gym", 2180.0, "2026-12-20", true)
        Storage.setDataVersion(ctx, Storage.PARSER_VERSION)
        Storage.setReadStamp(ctx, System.currentTimeMillis(), 0L)
        Storage.setAccountsConfirmed(ctx)
        ctx.getSharedPreferences("zelu_ui", Context.MODE_PRIVATE).edit().putBoolean("onboarded", true).commit()
        listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS).forEach { ins.uiAutomation.grantRuntimePermission(ctx.packageName, it) }
    }

    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(1200); rule.waitForIdle()
        val b: Bitmap = ins.uiAutomation.takeScreenshot()
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun back(sc: ActivityScenario<MainActivity>) { sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); Thread.sleep(600) }

    private fun look(skin: String, dark: Boolean) =
        ctx.getSharedPreferences("zelu_theme", Context.MODE_PRIVATE).edit().putString("skin", skin).putBoolean("dark", dark).commit()

    @Test fun home() {
        seed()
        File(out, "today.txt").writeText(Dates.today())
        for (skin in listOf("flick", "chit")) for (dark in listOf(false, true)) {
            look(skin, dark)
            val tag = "home_${skin}_${if (dark) "dark" else "light"}"
            ActivityScenario.launch(MainActivity::class.java).use { sc ->
                Thread.sleep(2500)
                shot(tag)
                rule.onRoot().performTouchInput { swipeUp(startY = bottom * .8f, endY = bottom * .2f) }
                shot(tag + "_p2")
                if (skin == "flick" && !dark || skin == "chit" && dark) {
                    rule.onRoot().performTouchInput { swipeDown(startY = bottom * .2f, endY = bottom * .9f) }
                    rule.onNodeWithText("Spent in December", substring = true).performClick(); shot(tag + "_per")
                    back(sc)
                    rule.onNodeWithText("safe till payday", substring = true).performClick(); shot(tag + "_safe")
                    back(sc)
                    rule.onNodeWithContentDescription("Menu").performClick(); shot(tag + "_menu")
                    back(sc)
                }
            }
        }
    }
}
