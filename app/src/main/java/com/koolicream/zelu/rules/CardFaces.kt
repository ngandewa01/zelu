package com.koolicream.zelu

// The faces of the credit cards: the colours each bank is known for, with patterns drawn for Zelu (bills/FaceArt.kt). No bank's logo,
// wordmark or card artwork is in them, nor a card network's mark. Which card gets which face is worked out here; plain rules, no screen code.
// The approved picture of all of them is the page "Card faces for Zelu", drawn on a card of 328 by 190.

/** What is drawn on a face. EDGE is a thin band along the top; the rest fade in from the left, so the words stay on calm ground. */
internal enum class FacePattern {
    ARCS, EDGE, PETAL, EMBER, RAIN, AURA, SLATS, LATTICE, SATIN, MIST, DOTS, CONTOUR, BEAM, RELIEF, TIDE, HORIZON,
    SCALES, GUILL, BLOCKS, RAYS, PLAIN, BLOOM, PINS, QUILT, CAPSULE, BRUSH, SPARK, BASKET, WEAVE, HONEY, HILLS, RIDGE;
    operator fun invoke(color: Long, strength: Float) = listOf(FaceMark(this, color, strength))
}
internal class FaceMark(val pattern: FacePattern, val color: Long, val strength: Float)

/**
 * One face. [id] is what is saved ("HDFC.navy") and never changes; [name] is what the picker says. [ground]: its colours from corner to
 * corner. [ink]: every word on it. [calm]: how far it is dimmed so that each word reads at 4.5 to 1 or better at its worst point.
 */
internal class CardFace(val id: String, val name: String, val ground: List<Long>, val marks: List<FaceMark>, val ink: Long, val gold: Boolean, val calm: Float) {
    /** A light face, with dark words. */
    val pale: Boolean get() = ink != WHITE_INK
}
internal class FaceBank(val id: String, val names: List<String>, val faces: List<CardFace>)

private const val WHITE_INK = 0xFFFFFFFF
private class Faces(val bank: String) { val all = ArrayList<CardFace>()
    fun g(vararg c: Long) = c.toList()
    fun f(name: String, ground: List<Long>, marks: List<FaceMark>, ink: Long = WHITE_INK, gold: Boolean = true, calm: Float = 0f) { all += CardFace(bank + "." + name.lowercase().replace(' ', '-'), name, ground, marks, ink, gold, calm) } }
private fun bank(id: String, vararg names: String, faces: Faces.() -> Unit) = FaceBank(id, listOf(id) + names, Faces(id).apply(faces).all)

internal val FACE_BANKS: List<FaceBank> = listOf(
    bank("HDFC", "HDFC BANK") {
        f("Navy", g(0xFF0A2A57, 0xFF0B4A93), FacePattern.ARCS(0xFF4E9BE8, 0.3f) + FacePattern.EDGE(0xFFE5202E, 1f))
        f("Sky", g(0xFF0573B5, 0xFF0668A6), FacePattern.ARCS(0xFFFFFFFF, 0.22f) + FacePattern.EDGE(0xFF0B2F66, 1f), calm = 0.08f)
        f("Cocoa gold", g(0xFF1B110B, 0xFF3A2616), FacePattern.ARCS(0xFFC79435, 0.3f) + FacePattern.EDGE(0xFFD2A146, 1f))
        f("Plum", g(0xFF33182A, 0xFF63375A), FacePattern.ARCS(0xFFE4B2D4, 0.2f) + FacePattern.EDGE(0xFFD9A7C9, 1f), gold = false)
    },
    bank("SBI", "SBICARD", "SBI CARD", "STATE BANK OF INDIA") {
        f("Royal blue", g(0xFF1F5FC4, 0xFF1A4A9E), FacePattern.PETAL(0xFF8FC0FF, 0.34f), gold = false, calm = 0.1f)
        f("Black", g(0xFF0D0E11, 0xFF22242A), FacePattern.PETAL(0xFFD9A77E, 0.34f))
        f("Violet", g(0xFF46248A, 0xFF5C35A6), FacePattern.PETAL(0xFFF5D321, 0.34f), calm = 0.12f)
        f("Rose", g(0xFF6B333B, 0xFF86484F), FacePattern.PETAL(0xFFF2C1BC, 0.28f), calm = 0.1f)
        f("Champagne", g(0xFFF7D9A6, 0xFFE7B66A), FacePattern.PETAL(0xFF8C5A14, 0.26f), ink = 0xFF2A1B07)
    },
    bank("ICICI", "ICICI BANK") {
        f("Ember", g(0xFFC2330B, 0xFF7E1606, 0xFF160605), FacePattern.EMBER(0xFFFF8A3C, 0.55f) + FacePattern.RAIN(0xFFFFB37A, 0.3f))
        f("Ruby", g(0xFF96091A, 0xFF5B0410, 0xFF120305), FacePattern.EMBER(0xFFFF4C5E, 0.42f) + FacePattern.RAIN(0xFFFF9AA5, 0.28f), gold = false)
        f("Sapphire", g(0xFF1F2E9E, 0xFF141C66, 0xFF05060F), FacePattern.EMBER(0xFF5E8BFF, 0.45f) + FacePattern.RAIN(0xFFA9C1FF, 0.28f), gold = false)
        f("Emerald", g(0xFF04704F, 0xFF034735, 0xFF03110D), FacePattern.EMBER(0xFF2FD3A0, 0.38f) + FacePattern.RAIN(0xFF9BEBD0, 0.26f))
        f("Plain black", g(0xFF0A0A0B, 0xFF17181A), FacePattern.RAIN(0xFFF08A3E, 0.42f))
    },
    bank("AXIS", "AXIS BANK") {
        f("Midnight wine", g(0xFF0B0509, 0xFF1C0A15), FacePattern.AURA(0xFFC2186B, 0.85f) + FacePattern.SLATS(0xFFFF6FB0, 0.42f))
        f("Burgundy", g(0xFF6E0F39, 0xFF96164D), FacePattern.SLATS(0xFFFFB3D2, 0.34f))
        f("Coral", g(0xFFC93A24, 0xFFD6442C), FacePattern.SLATS(0xFFFFE0D6, 0.34f), gold = false, calm = 0.18f)
        f("White", g(0xFFFFFFFF, 0xFFEFE9EC), FacePattern.SLATS(0xFF97144D, 0.34f), ink = 0xFF3A0A1F)
    },
    bank("IDFC", "IDFC FIRST", "IDFC FIRST BANK") {
        f("Maroon", g(0xFF5A0F15, 0xFF7B1720), FacePattern.LATTICE(0xFFF0D9C9, 0.26f), gold = false, calm = 0.13f)
        f("Midnight", g(0xFF0D0B26, 0xFF231A4C), FacePattern.LATTICE(0xFFC9B8FF, 0.24f))
        f("Forest gold", g(0xFF0E1707, 0xFF33401B), FacePattern.LATTICE(0xFFDDBF6A, 0.28f), calm = 0.06f)
        f("Dusk rose", g(0xFF8C3A46, 0xFFB05A5C), FacePattern.LATTICE(0xFFFFE4D6, 0.26f), calm = 0.29f)
    },
    bank("KOTAK", "KOTAK BANK", "KOTAK MAHINDRA", "KOTAK MAHINDRA BANK") {
        f("Satin red", g(0xFFC4161F, 0xFF8E0F18), FacePattern.SATIN(0xFFFF7B7B, 0.42f), gold = false)
        f("Pearl", g(0xFFFAFAF8, 0xFFDFE2E3), FacePattern.SATIN(0xFF9AA3A8, 0.42f), ink = 0xFF22262A, gold = false)
        f("Graphite", g(0xFF1C2320, 0xFF36403B), FacePattern.SATIN(0xFFB9CCC3, 0.24f), gold = false)
        f("Navy rose", g(0xFF16143A, 0xFF2C2860), FacePattern.SATIN(0xFFE3A98F, 0.34f))
    },
    bank("RBL", "RBL BANK") {
        f("Aurora", g(0xFF1558A8, 0xFF5A3C9C, 0xFFA23F87), FacePattern.MIST(0xFF7FE3FF, 0.4f) + FacePattern.DOTS(0xFFFFFFFF, 0.26f), gold = false, calm = 0.21f)
        f("Black gold", g(0xFF0A0907, 0xFF241A0E), FacePattern.DOTS(0xFFD9A648, 0.6f), calm = 0.12f)
        f("Charcoal", g(0xFF242425, 0xFF3B3B3D), FacePattern.DOTS(0xFFFFFFFF, 0.24f), gold = false, calm = 0.06f)
    },
    bank("BOB", "BANK OF BARODA", "BOBCARD") {
        f("Teal black", g(0xFF04222D, 0xFF0B4050), FacePattern.CONTOUR(0xFF5CCBE8, 0.34f) + FacePattern.EDGE(0xFFF26A2A, 1f))
        f("Vermilion", g(0xFFB83C10, 0xFFC94A14), FacePattern.CONTOUR(0xFFFFE0CC, 0.32f), gold = false, calm = 0.15f)
        f("Brick", g(0xFF4A140F, 0xFF6E2119), FacePattern.CONTOUR(0xFFF2B9A4, 0.28f) + FacePattern.EDGE(0xFFE0A15A, 1f))
        f("Blue", g(0xFF1F5FA5, 0xFF2B4796), FacePattern.CONTOUR(0xFFBFE0FF, 0.3f), gold = false)
    },
    bank("YES", "YES BANK") {
        f("Bright blue", g(0xFF0A5DB8, 0xFF0A4A96), FacePattern.BEAM(0xFFBBDFFF, 0.34f) + FacePattern.EDGE(0xFFE2322D, 1f), gold = false)
        f("Black", g(0xFF0C0F14, 0xFF1C2530), FacePattern.BEAM(0xFF6FB5F5, 0.32f), gold = false)
    },
    bank("INDUSIND", "INDUSIND BANK") {
        f("Graphite", g(0xFF17191C, 0xFF3A4048), FacePattern.RELIEF(0xFFD7DEE6, 0.28f) + FacePattern.EDGE(0xFF8E2A36, 1f), gold = false)
        f("Orange", g(0xFFB9450A, 0xFFC9520F), FacePattern.RELIEF(0xFFFFE1CC, 0.34f), gold = false, calm = 0.17f)
        f("Indigo", g(0xFF1D1A3E, 0xFF332E68), FacePattern.RELIEF(0xFFFFAE6B, 0.34f))
        f("White", g(0xFFFFFFFF, 0xFFECECEE), FacePattern.RELIEF(0xFF8E2A36, 0.26f), ink = 0xFF33131A, gold = false)
    },
    bank("FEDERAL", "FEDERAL BANK") {
        f("Deep sea", g(0xFF050B18, 0xFF0C2A5C), FacePattern.TIDE(0xFF5AA2FF, 0.42f))
        f("Night violet", g(0xFF191C57, 0xFF33307F), FacePattern.TIDE(0xFFB7B5FF, 0.38f), gold = false)
        f("Teal night", g(0xFF0A2430, 0xFF164A58), FacePattern.TIDE(0xFFF5A84B, 0.4f))
    },
    bank("SCAPIA") {
        f("Coral", g(0xFFC63A22, 0xFFD9452E), FacePattern.HORIZON(0xFFFFE2D8, 0.4f), gold = false, calm = 0.21f)
        f("Charcoal", g(0xFF232324, 0xFF38383A), FacePattern.HORIZON(0xFFFF6A4F, 0.55f), gold = false)
    },
    bank("CANARA", "CANARA BANK") {
        f("Royal blue", g(0xFF0B4BA0, 0xFF0A2550), FacePattern.SCALES(0xFF7CC4FF, 0.28f) + FacePattern.EDGE(0xFFF5B92E, 1f))
        f("Gold", g(0xFFE3BC78, 0xFFC2924A), FacePattern.SCALES(0xFF6B4310, 0.24f), ink = 0xFF2B1B06, gold = false, calm = 0.12f)
        f("Bronze", g(0xFF4A3018, 0xFF7A5528), FacePattern.SCALES(0xFFF2D79A, 0.26f))
    },
    bank("AMEX", "AMERICAN EXPRESS") {
        f("Green", g(0xFF0E5A47, 0xFF0A4335), FacePattern.GUILL(0xFFBFEBDB, 0.3f), gold = false, calm = 0.14f)
        f("Gold", g(0xFFE2C27C, 0xFFBE9548), FacePattern.GUILL(0xFF5C3F0C, 0.28f), ink = 0xFF2A1D06, calm = 0.24f)
        f("Silver", g(0xFFE4E7EA, 0xFFB5BBC1), FacePattern.GUILL(0xFF3E464E, 0.28f), ink = 0xFF1E2328, gold = false, calm = 0.15f)
    },
    bank("AU", "AU BANK", "AU SMALL FINANCE BANK") {
        f("Purple", g(0xFF36204F, 0xFF553379), FacePattern.BLOCKS(0xFFF28A3C, 0.55f))
        f("White", g(0xFFFFFFFF, 0xFFF1ECF4), FacePattern.BLOCKS(0xFF6A3F94, 0.3f), ink = 0xFF2C1A40, gold = false)
        f("Black", g(0xFF0E0C11, 0xFF242029), FacePattern.BLOCKS(0xFFB98BE0, 0.34f), gold = false)
    },
    bank("PNB", "PUNJAB NATIONAL BANK") {
        f("Crimson", g(0xFF7C1130, 0xFF9E1A3E), FacePattern.RAYS(0xFFF6C22B, 0.4f))
        f("Black", g(0xFF0A0908, 0xFF241B15), FacePattern.RAYS(0xFFD09A4B, 0.44f))
        f("Silver", g(0xFFD3D5D8, 0xFFAEB2B7), FacePattern.RAYS(0xFF7C1130, 0.3f), ink = 0xFF24262A, gold = false, calm = 0.15f)
    },
    bank("HSBC", "HSBC BANK") {
        f("Black", g(0xFF141315, 0xFF2B292D), FacePattern.AURA(0xFFD7263A, 0.62f) + FacePattern.TIDE(0xFFFF8A94, 0.22f), gold = false)
        f("Magenta", g(0xFFA5203F, 0xFF6F1A45), FacePattern.AURA(0xFF7FA6E8, 0.45f) + FacePattern.TIDE(0xFFFFFFFF, 0.18f), gold = false)
        f("Teal", g(0xFF2F5E66, 0xFF3F727A), FacePattern.AURA(0xFFBFE3E6, 0.3f) + FacePattern.TIDE(0xFFFFFFFF, 0.2f), gold = false, calm = 0.23f)
        f("Palace gold", g(0xFFE2C68F, 0xFFC6A05C), FacePattern.AURA(0xFFB8323C, 0.42f) + FacePattern.TIDE(0xFF7A2A14, 0.22f), ink = 0xFF2C1D08, calm = 0.16f)
    },
    bank("NESFB", "SLICE") {
        f("Hot pink", g(0xFFC41787, 0xFF9C0C63), FacePattern.BLOOM(0xFFFF8FD6, 0.5f), gold = false, calm = 0.13f)
        f("Violet", g(0xFF4B1A66, 0xFF6E2B8F), FacePattern.BLOOM(0xFFFF6FC8, 0.42f), gold = false)
    },
    bank("SCB", "STANDARD CHARTERED", "STANDARD CHARTERED BANK") {
        f("Deep teal", g(0xFF042F5C, 0xFF07505F), FacePattern.AURA(0xFF1FA38A, 0.55f) + FacePattern.PINS(0xFF7FF0D2, 0.34f), gold = false, calm = 0.1f)
        f("Mint", g(0xFFF2F7F5, 0xFFCFE4DF), FacePattern.AURA(0xFF5FC4B0, 0.4f) + FacePattern.PINS(0xFF0B7A6E, 0.3f), ink = 0xFF0F2F36, gold = false)
        f("Black gold", g(0xFF0C0B0E, 0xFF201D22), FacePattern.AURA(0xFF8A6A2C, 0.42f) + FacePattern.PINS(0xFFE8C987, 0.44f))
    },
    bank("UNION", "UNION BANK", "UNION BANK OF INDIA") {
        f("Bright red", g(0xFFC31A1F, 0xFFA01118), FacePattern.QUILT(0xFFFF8B7E, 0.36f) + FacePattern.EDGE(0xFF1E63B5, 1f))
        f("Bronze", g(0xFF6B4E17, 0xFF8F6C26), FacePattern.QUILT(0xFFFFE9B0, 0.26f), calm = 0.15f)
        f("Sunset", g(0xFF5A143F, 0xFFB0341F), FacePattern.QUILT(0xFFFFB04D, 0.34f))
    },
    bank("UTKARSH", "UTKARSH BANK") {
        f("Electric indigo", g(0xFF4338E0, 0xFF352CB8), FacePattern.CAPSULE(0xFFA9A4FF, 0.36f), gold = false)
        f("Night indigo", g(0xFF15123F, 0xFF2A2470), FacePattern.CAPSULE(0xFF8C85FF, 0.34f), gold = false)
    },
    bank("SIB", "SOUTH INDIAN BANK") {
        f("Black", g(0xFF0C0C10, 0xFF242126), FacePattern.BRUSH(0xFFFFFFFF, 0.2f) + FacePattern.EDGE(0xFFCF2030, 1f), gold = false)
        f("Red", g(0xFFA3151F, 0xFF7C0F18), FacePattern.BRUSH(0xFFFFD0D0, 0.26f), gold = false)
    },
    bank("DBS", "DBS BANK") {
        f("Black and red", g(0xFF0D0C0E, 0xFF2A1013), FacePattern.SPARK(0xFFF0323C, 0.6f), gold = false)
        f("Red", g(0xFFB3131D, 0xFF8B0E17), FacePattern.SPARK(0xFFFFC9C9, 0.36f), gold = false)
    },
    bank("INDIAN", "INDIAN BANK") {
        f("Blue and amber", g(0xFF123E86, 0xFF0E2C60), FacePattern.BASKET(0xFFF7A823, 0.46f))
        f("Black", g(0xFF101114, 0xFF24262C), FacePattern.BASKET(0xFF8FB6F2, 0.32f), gold = false)
    },
    bank("IOB", "INDIAN OVERSEAS BANK") {
        f("Blue", g(0xFF1259AE, 0xFF173F92), FacePattern.WEAVE(0xFFCFE4FF, 0.24f), gold = false)
        f("Navy", g(0xFF0D1B3E, 0xFF1A2F66), FacePattern.WEAVE(0xFFF2C15A, 0.28f))
    },
    bank("CSB", "CSB BANK") {
        f("Coral", g(0xFFC93A47, 0xFFB32C46), FacePattern.HONEY(0xFFFFE3E1, 0.34f), gold = false, calm = 0.09f)
        f("Blue", g(0xFF163F88, 0xFF0F2C63), FacePattern.HONEY(0xFFF59A3E, 0.44f))
    },
    bank("BOI", "BANK OF INDIA") {
        f("Blue and orange", g(0xFF0C4484, 0xFF0A3264), FacePattern.HILLS(0xFFF58A2A, 0.62f))
        f("Black", g(0xFF0E1014, 0xFF20252D), FacePattern.HILLS(0xFF6FB1F2, 0.36f), gold = false)
    },
    bank("IDBI", "IDBI BANK") {
        f("Teal green", g(0xFF066350, 0xFF0B3F3E), FacePattern.RIDGE(0xFF8FE8CE, 0.32f))
        f("Charcoal gold", g(0xFF191A15, 0xFF37332B), FacePattern.RIDGE(0xFFE0B85E, 0.36f))
        f("Silver", g(0xFFDADCDD, 0xFFAEB1B3), FacePattern.RIDGE(0xFF0A5B4B, 0.32f), ink = 0xFF1F2624, gold = false)
    },
    bank("ONECARD", "ONE CARD") {
        f("Black metal", g(0xFF151516, 0xFF2C2C2E), FacePattern.BRUSH(0xFFFFFFFF, 0.24f), gold = false)
        f("Steel", g(0xFF5A5F66, 0xFF3D4147), FacePattern.BRUSH(0xFFFFFFFF, 0.26f), gold = false)
    },
)

/** For a bank without a face of its own, and a card whose bank no message names. */
internal val PLAIN_FACES: FaceBank = bank("PLAIN") {
    f("Ink", g(0xFF1B1C19, 0xFF2E302B), FacePattern.PLAIN(0xFFF3F3EC, 0.16f), gold = false)
    f("Paper", g(0xFFFFFFFF, 0xFFE9E9E2), FacePattern.PLAIN(0xFF1B1C19, 0.12f), ink = 0xFF1B1C19, gold = false)
    f("Slate", g(0xFF38424C, 0xFF505C68), FacePattern.PLAIN(0xFFFFFFFF, 0.16f), gold = false)
}

private val BY_NAME = FACE_BANKS.flatMap { b -> b.names.map { it to b } }.toMap()
private val BY_ID = (FACE_BANKS + PLAIN_FACES).flatMap { it.faces }.associateBy { it.id }

/** The faces of the bank a card's label names: "HDFC CC 1291" has HDFC's. */
internal fun faceBankOf(card: CreditCard): FaceBank = AccountBook.bankOf(card.key)?.trim()?.uppercase()?.let { BY_NAME[it] } ?: PLAIN_FACES

/** A card's face as it is kept: which one, whether you picked it, and the bank it was given for. */
internal class KeptFace(val face: CardFace, val picked: Boolean, val bank: String) {
    override fun toString() = (if (picked) "picked" else "given") + ":" + bank + ":" + face.id
    companion object { fun read(s: String?): KeptFace? = s?.split(":")?.takeIf { it.size == 3 && it[0] in setOf("picked", "given") }?.let { (how, bank, id) -> BY_ID[id]?.let { KeptFace(it, how == "picked", bank) } } }
}

/**
 * The face of every card, by its key. What you picked always holds. A face once given stays too, whatever other cards come or go, until
 * its card turns out to be another bank's. A new card gets its bank's first face that none of your cards has: two cards of one bank never
 * look the same while there are faces left, the plain ones included. [cards] in the order they are shown; [kept]: what was saved, by label.
 */
internal fun facesFor(cards: List<CreditCard>, kept: Map<String, String>): Map<String, KeptFace> {
    val out = LinkedHashMap<String, KeptFace>()
    for (c in cards) { val bank = faceBankOf(c).id
        val had = (listOf(c.key) + c.keys.sorted()).distinct().mapNotNull { KeptFace.read(kept[it]) }
        (had.firstOrNull { it.picked } ?: had.firstOrNull { it.bank == bank })?.let { out[c.key] = it }
    }
    for (c in cards) if (c.key !in out) { val bank = faceBankOf(c); val worn = out.values.groupingBy { it.face.id }.eachCount()
        val all = (bank.faces + PLAIN_FACES.faces).distinct()
        out[c.key] = KeptFace(all.firstOrNull { it.id !in worn } ?: bank.faces.minBy { worn[it.id] ?: 0 }, false, bank.id)
    }
    return out
}

/** What the picker offers for a card: its bank's faces, and the one it wears if that is another. */
internal fun faceChoices(card: CreditCard, now: CardFace?): List<CardFace> = faceBankOf(card).faces.let { if (now == null || now in it) it else it + now }

/** How a card's bill stands, for the label on its face. SOON is the next 3 days, as in the list of bills. */
internal enum class DueLook { NONE, PAID, LATER, SOON, LATE }
internal fun dueLook(b: CardBill?, today: String): DueLook = when {
    b == null -> DueLook.NONE
    b.paid -> DueLook.PAID
    else -> Dates.daysBetween(today, b.face.bill.dueDate).let { if (it < 0) DueLook.LATE else if (it <= 3) DueLook.SOON else DueLook.LATER }
}
