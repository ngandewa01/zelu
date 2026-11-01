package com.koolicream.zelu

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayeeMatchTest {
    @Test fun typoAndEndings() {
        assertTrue(PayeeMatch.close("Pranaam Hospitals Priavte", "Pranaam Hospitals Private"))
        assertTrue(PayeeMatch.close("Pranaam Hospital 1", "Pranaam Hospitals Private"))
        assertTrue(PayeeMatch.close("SHOBHARANI GANESH MODI", "Shobharani Ganesh Modi Ji"))
    }
    @Test fun differentPlaces() {
        assertFalse(PayeeMatch.close("Apollo Pharmacy", "Apollo Hospitals"))
        assertFalse(PayeeMatch.close("Shobharani Ganesh Modi", "Shobharani Arunrao Gandewar"))
        assertFalse(PayeeMatch.close("Sri Sai Tiffins", "Sri Ram Stores"))
    }
}
