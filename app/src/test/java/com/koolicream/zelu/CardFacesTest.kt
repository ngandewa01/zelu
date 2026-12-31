package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** Which face a credit card wears: its bank's, never the same twice, and the one you picked for good. Made-up cards only. */
class CardFacesTest {
    private fun card(key: String, vararg more: String) = CreditCard(key, setOf(key) + more, "Card", AccountBook.lastDigits(key), "", 0.0, 0, emptyList(), 0.0, null, null, false, null)
    private fun faces(vararg keys: String, kept: Map<String, String> = emptyMap()) = facesFor(keys.map { card(it) }, kept)
    private fun ids(vararg keys: String, kept: Map<String, String> = emptyMap()) = faces(*keys, kept = kept).values.map { it.face.id }
    private fun saved(f: Map<String, KeptFace>) = f.mapValues { it.value.toString() }

    @Test fun theBankInTheMessagePicksTheFace() {
        assertEquals(listOf("HDFC.navy", "ICICI.ember", "SBI.royal-blue", "ONECARD.black-metal", "NESFB.hot-pink", "PLAIN.ink"), ids("HDFC CC 1291", "ICICI CC 7003", "SBI CC 5544", "ONECARD 2210", "NESFB CC 1100", "CC 9001"))
        // However its account is called.
        for ((name, bank) in listOf("Hdfc Bank CC 11" to "HDFC", "SBICARD 4417" to "SBI", "BOBCARD CC 12" to "BOB", "Bank of India CC 1200" to "BOI", "IDFC FIRST CC 19" to "IDFC")) assertEquals(name, bank, faceBankOf(card(name)).id)
        for (b in listOf("CUB CC 1200", "JKB CC 1200", "SBM CC 1200", "UNITY CC 1200", "CITI CC 1200", "MGB CC 1200")) assertEquals(b, "PLAIN", faceBankOf(card(b)).id)
    }

    @Test fun everyBankWithAFaceIsOneZeluCanRead() {
        // The labels the message reader gives; Scapia's cards are told by the bank behind them, so its name only comes from you.
        val read = IndianBanks.all.map { it.label } + listOf("HDFC", "ICICI", "AXIS", "KOTAK", "UNION", "SBI", "PNB", "BOB", "CANARA", "INDUSIND", "RBL", "AU", "FEDERAL", "IDBI", "IDFC", "YES", "BOI", "IOB", "DBS", "HSBC", "SCB", "AMEX", "ONECARD")
        assertEquals(listOf("SCAPIA"), FACE_BANKS.map { it.id }.filter { it !in read })
    }

    @Test fun twoCardsOfOneBankNeverLookTheSame() {
        assertEquals(listOf("HDFC.navy", "HDFC.sky", "HDFC.cocoa-gold", "HDFC.plum", "PLAIN.ink"), ids("HDFC CC 11", "HDFC CC 12", "HDFC CC 13", "HDFC CC 14", "HDFC CC 15"))
        assertEquals(4, ids("HDFC CC 11", "HDFC CC 12", "CUB CC 11", "JKB CC 11").toSet().size)
        // More cards than faces: then one is worn twice, and none goes without.
        assertEquals(9, ids(*(10..18).map { "DBS CC $it" }.toTypedArray()).size)
    }

    @Test fun aFaceStaysWhateverOtherCardsComeOrGo() {
        val first = saved(faces("HDFC CC 9000"))
        assertEquals(mapOf("HDFC CC 9000" to "given:HDFC:HDFC.navy"), first)
        val two = faces("HDFC CC 1000", "HDFC CC 9000", kept = first)
        assertEquals("HDFC.navy", two["HDFC CC 9000"]!!.face.id); assertEquals("HDFC.sky", two["HDFC CC 1000"]!!.face.id)
        assertEquals("HDFC.sky", faces("HDFC CC 1000", kept = saved(two)).values.single().face.id)
        assertEquals(saved(two), saved(faces("HDFC CC 9000", "HDFC CC 1000", kept = saved(two))))
    }

    @Test fun whatYouPickedHolds() {
        val kept = mapOf("HDFC CC 1000" to "picked:HDFC:HDFC.plum", "HDFC CC 2000" to "given:HDFC:HDFC.navy")
        assertEquals(listOf("HDFC.plum", "HDFC.navy", "HDFC.sky"), listOf("HDFC CC 1000", "HDFC CC 2000", "HDFC CC 3000").let { l -> faces(*l.toTypedArray(), kept = kept).let { f -> l.map { f[it]!!.face.id } } })
        // Two that you made the same stay the same, and a pick for a card without a bank stays when its bank gets known.
        assertEquals(listOf("HDFC.plum", "HDFC.plum"), ids("HDFC CC 11", "HDFC CC 12", kept = mapOf("HDFC CC 11" to "picked:HDFC:HDFC.plum", "HDFC CC 12" to "picked:HDFC:HDFC.plum")))
        val known = card("HDFC CC 1291", "CC 1291")
        assertEquals("PLAIN.slate", facesFor(listOf(known), mapOf("CC 1291" to "picked:PLAIN:PLAIN.slate"))[known.key]!!.face.id)
        assertEquals("HDFC.navy", facesFor(listOf(known), mapOf("CC 1291" to "given:PLAIN:PLAIN.slate"))[known.key]!!.face.id)
        assertEquals("HDFC.plum", facesFor(listOf(known), mapOf("HDFC CC 1291" to "given:HDFC:HDFC.navy", "CC 1291" to "picked:HDFC:HDFC.plum"))[known.key]!!.face.id)
    }

    @Test fun whatCannotBeReadIsAsIfNothingWasKept() {
        for (s in listOf("", "HDFC.navy", "picked:HDFC", "picked:HDFC:HDFC.gone", "other:HDFC:HDFC.sky", ":::")) { assertNull(s, KeptFace.read(s)); assertEquals("HDFC.navy", ids("HDFC CC 11", kept = mapOf("HDFC CC 11" to s)).single()) }
        assertEquals(emptyMap<String, KeptFace>(), facesFor(emptyList(), emptyMap()))
    }

    @Test fun thePickerOffersTheBanksFacesAndTheOneWorn() {
        val c = card("DBS CC 1200"); assertEquals(listOf("DBS.black-and-red", "DBS.red"), faceChoices(c, null).map { it.id })
        assertEquals(listOf("DBS.black-and-red", "DBS.red", "PLAIN.slate"), faceChoices(c, PLAIN_FACES.faces[2]).map { it.id }); assertEquals(2, faceChoices(c, faceBankOf(c).faces[1]).size)
    }

    @Test fun everyFaceIsWhole() {
        val all = (FACE_BANKS + PLAIN_FACES).flatMap { it.faces }; assertEquals(90, all.size); assertEquals(90, all.map { it.id }.toSet().size); assertEquals(29, FACE_BANKS.size)
        for (b in FACE_BANKS + PLAIN_FACES) { assertTrue(b.id, b.faces.size >= 2); assertEquals(b.id, b.faces.size, b.faces.map { it.name }.toSet().size); assertEquals(b.id, b.faces.size, b.faces.map { it.ground }.toSet().size) }
        assertEquals(FACE_BANKS.sumOf { it.names.size }, FACE_BANKS.flatMap { it.names }.toSet().size)
        for (f in all) { assertTrue(f.id, f.ground.size in 2..3 && f.marks.isNotEmpty() && f.id.count { it == '.' } == 1 && ':' !in f.id)
            for (g in f.ground.take(2)) assertTrue(f.id + " words on its ground", contrast(f.ink, dimmed(g, f.calm, f.pale)) >= 4.5)
            assertEquals(f.id, KeptFace(f, true, "X").toString(), KeptFace.read(KeptFace(f, true, "X").toString()).toString()) }
    }

    @Test fun closeAndLateBillsStandOut() {
        fun look(due: String, paid: Boolean = false) = dueLook(CardBill(BillFace(BillLine(Reminder("a", due, 100.0, null, null, "HDFC CC 11", false, "", "S"), if (paid) BillPart.PAID else BillPart.LATER), "HDFC card", null, null, false, null, false, false), 0, paid), "2026-12-20")
        assertEquals(listOf(DueLook.LATE, DueLook.SOON, DueLook.SOON, DueLook.LATER, DueLook.PAID, DueLook.NONE), listOf(look("2026-12-19"), look("2026-12-20"), look("2026-12-23"), look("2026-12-24"), look("2026-12-10", true), dueLook(null, "2026-12-20")))
        assertNotEquals(DueLook.SOON, look("2027-01-05"))
    }

    private fun part(c: Long, shift: Int): Int = ((c shr shift) and 0xFF).toInt()
    private fun dimmed(c: Long, by: Float, pale: Boolean): Long {
        fun ch(shift: Int): Long = (part(c, shift) * (1 - by) + (if (pale) 255 else 0) * by).toLong() shl shift
        return ch(16) or ch(8) or ch(0)
    }
    private fun light(c: Long): Double {
        fun ch(shift: Int): Double { val v = part(c, shift) / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
        return .2126 * ch(16) + .7152 * ch(8) + .0722 * ch(0)
    }
    private fun contrast(a: Long, b: Long): Double { val x = light(a) + .05; val y = light(b) + .05; return maxOf(x, y) / minOf(x, y) }
}
