package com.koolicream.zelu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Add a person: each person is always the same animal, names read in normal case, the people you pay stay on top, and a typed name
// can be added when no one has it (the contacts may be off).
class PeopleFacesTest {
    private fun row(who: String, raw: String, dir: Dir = Dir.DEBIT, kind: Kind = Kind.EXPENSE) =
        Row("r" + who.hashCode() + raw.hashCode(), "2027-01-02", paiseOf(100.0), dir, who, null, raw, "HDFCBK", "HDFC 0000", kind, "Food", 0)

    @Test fun samePersonSameAnimal() {
        assertEquals(animalOf("Meera K"), animalOf("MEERA  K"))
        assertEquals(animalOf("Meera K"), animalOf(" meera k "))
        // Over many names every animal is used, so faces side by side mostly differ.
        val used = (1..200).map { animalOf("Person $it") }.toSet()
        assertEquals(Animal.entries.toSet(), used)
    }

    @Test fun namesInNormalCase() {
        assertEquals("Shital Puru", displayName("SHITAL PURU"))
        assertEquals("Abhimanyu Kawatakwar", displayName("abhimanyu kawatakwar"))
        assertEquals("Abhilash VNIT", displayName("Abhilash VNIT"))
    }

    @Test fun knownPeopleFirstAndNotTwice() {
        val o = peopleOffer("", listOf("RAHUL", "Meera K"), listOf("Anil", "rahul", "Zoya", "9876 Office"))
        assertEquals(listOf("Rahul", "Meera K"), o.known)
        assertEquals(listOf('A' to listOf("Anil"), 'Z' to listOf("Zoya"), '#' to listOf("9876 Office")), o.contacts)
        assertNull(o.typed)
    }

    @Test fun searchAndTypedName() {
        val o = peopleOffer("ra", listOf("Rahul", "Sunil"), listOf("Priya Raman", "Anil"))
        assertEquals(listOf("Rahul"), o.known)
        assertEquals(listOf('P' to listOf("Priya Raman")), o.contacts)
        assertEquals("Ra", o.typed)
        assertNull("a name already offered is not offered again as typed", peopleOffer("rahul", listOf("Rahul"), emptyList()).typed)
        assertNull("you are already in the split", peopleOffer("you", emptyList(), emptyList()).typed)
        assertEquals("a name typed with the contacts off", "Kiran Rao", peopleOffer("KIRAN RAO", emptyList(), emptyList()).typed)
    }

    @Test fun peoplePaidByUpiNotShops() {
        val rows = listOf(
            row("RAHUL SHARMA", "Rs.100 debited via UPI to RAHUL SHARMA"), row("Rahul Sharma", "Rs.50 debited via UPI to Rahul Sharma"),
            row("Kiran", "Rs.20 paid by UPI to Kiran"),
            row("Swiggy", "Rs.300 debited via UPI to Swiggy"),
            row("Acme Technologies", "Rs.900 debited via UPI to Acme Technologies"),
            row("Card Shop 24", "Rs.10 debited via UPI to Card Shop 24"),
            row("Meera K", "Rs.70 debited from A/c to Meera K on card"),
            row("Anil", "Rs.40 credited via UPI from Anil", Dir.CREDIT, Kind.INCOME),
        )
        assertEquals(listOf("RAHUL SHARMA", "Kiran"), upiPeople(rows) { it == "Swiggy" })
        assertTrue(personLikeName("Priya S."))
    }
}
