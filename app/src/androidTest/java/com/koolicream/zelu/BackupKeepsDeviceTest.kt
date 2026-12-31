package com.koolicream.zelu

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

// What you set about a card or said about a bill comes back with a backup, on a phone that had something else or nothing.
@RunWith(AndroidJUnit4::class)
class BackupKeepsDeviceTest {
    private val c: Context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val card = CreditCard("HDFC CC 1291", setOf("HDFC CC 1291"), "HDFC card", "1291", "", 0.0, 0, emptyList(), 0.0, null, null, false, null)
    private val other = CreditCard("SBI CC 5544", setOf("SBI CC 5544"), "SBI card", "5544", "", 0.0, 0, emptyList(), 0.0, null, null, false, null)

    @Before @After fun empty() = Storage.eraseAll(c)

    @Test fun aCardsLimitIsSavedAndPutBack() {
        CardLimits.set(c, card, 20000.0)
        val saved = Backup.export(c)
        Storage.eraseAll(c); assertNull(CardLimits.of(c, card))
        val before = CardLimits.version
        assertTrue(Backup.restore(c, saved))
        assertEquals(20000.0, CardLimits.of(c, card)!!, 0.0)
        assertTrue("an open screen reads it again", CardLimits.version > before)
    }

    @Test fun aLimitSetSinceTheBackupGoes() {
        CardLimits.set(c, card, 20000.0)
        val saved = Backup.export(c)
        CardLimits.set(c, card, 35000.0); CardLimits.set(c, other, 5000.0)
        assertTrue(Backup.restore(c, saved))
        assertEquals(20000.0, CardLimits.of(c, card)!!, 0.0); assertNull(CardLimits.of(c, other))
    }

    @Test fun yourWordOnABillAndACardsReminderAndFaceComeBack() {
        BillNotes.setEmi(c, "Asha Finance India", false); BillNotes.setGone(c, "gym", "Gym", true)
        WalletPrefs.set(c, card.key, WalletPrefs.get(c, card.key).copy(remind = false))
        c.getSharedPreferences("zelu_card_faces", 0).edit().putString(card.key, "kept").commit()
        val saved = Backup.export(c)
        Storage.eraseAll(c); assertTrue(WalletPrefs.remind(c, card.key))
        assertTrue(Backup.restore(c, saved))
        val said = BillNotes.load(c)
        assertEquals(false, said.emi["asha finance india"]); assertTrue("gym" in said.gone)
        assertFalse(WalletPrefs.remind(c, card.key))
        assertEquals("kept", c.getSharedPreferences("zelu_card_faces", 0).getString(card.key, null))
    }

    /** A backup made before these were in it still opens, and leaves what it doesn't know alone. */
    @Test fun anOlderBackupLeavesTheLimitAsItIs() {
        val o = org.json.JSONObject(Backup.export(c)); o.getJSONObject("prefs").remove("zelu_card_limits")
        CardLimits.set(c, card, 20000.0)
        assertTrue(Backup.restore(c, o.toString())); assertEquals(20000.0, CardLimits.of(c, card)!!, 0.0)
    }
}
