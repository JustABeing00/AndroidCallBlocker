package com.yash.caller.core

import com.yash.caller.core.phone.ContactIndex
import com.yash.caller.core.phone.LibPhoneNumberNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactIndexTest {

    private val normalizer = LibPhoneNumberNormalizer()

    private fun index(region: String?, vararg saved: String): ContactIndex =
        ContactIndex(normalizer, { region }).apply { replaceAll(saved.toList(), nowMillis = 1_000L) }

    @Test
    fun emptyIndex_isNotLoaded_andMatchesNothing() {
        val empty = ContactIndex(normalizer, { "IN" })
        assertFalse(empty.isLoaded())
        assertFalse(empty.isSaved("9876543210"))
    }

    @Test
    fun loadedIndexWithNoContacts_matchesNothing() {
        val none = ContactIndex(normalizer, { "IN" }).apply { replaceAll(emptyList(), 1_000L) }
        assertTrue(none.isLoaded())
        assertFalse(none.isSaved("9876543210"))
    }

    @Test
    fun indianNumber_matchesAcrossCommonFormats() {
        val idx = index("IN", "9876543210")
        val variants = listOf(
            "9876543210",
            "98765 43210",
            "98765-43210",
            "09876543210",
            "+91 98765 43210",
            "+919876543210",
            "+91-98765-43210",
            "+91 (98765) 43210",
            "0091 98765 43210",
            "919876543210",
            "00 91 98765 43210",
        )
        for (variant in variants) {
            assertTrue("expected match for $variant", idx.isSaved(variant))
        }
    }

    @Test
    fun savedInternationalNumber_matchesNationalCallerId() {
        val idx = index("IN", "+91 98765 43210")
        assertTrue(idx.isSaved("9876543210"))
        assertTrue(idx.isSaved("09876543210"))
        assertTrue(idx.isSaved("+91 98765 43210"))
    }

    @Test
    fun usNumber_matchesAcrossFormats() {
        val idx = index("US", "(415) 555-0100")
        for (variant in listOf("4155550100", "415-555-0100", "415.555.0100", "+1 415 555 0100", "1-415-555-0100")) {
            assertTrue("expected match for $variant", idx.isSaved(variant))
        }
        assertFalse(idx.isSaved("4155550101"))
    }

    @Test
    fun ukNumber_matchesAcrossFormats() {
        val idx = index("GB", "07700 900123")
        for (variant in listOf("07700900123", "+44 7700 900123", "7700900123", "+447700900123")) {
            assertTrue("expected match for $variant", idx.isSaved(variant))
        }
    }

    @Test
    fun multipleNumbersOnOneContact_allMatch() {
        val idx = index("IN", "9876543210", "022 1234 5678", "9865000001")
        assertTrue(idx.isSaved("9876543210"))
        assertTrue(idx.isSaved("+91 22 1234 5678"))
        assertTrue(idx.isSaved("022-1234-5678"))
        assertTrue(idx.isSaved("+919865000001"))
    }

    @Test
    fun similarButDifferentNumber_doesNotMatch() {
        val idx = index("IN", "9876543210")
        assertFalse(idx.isSaved("9876543211"))
        assertFalse(idx.isSaved("9876543200"))
        assertFalse(idx.isSaved("9123456780"))
    }

    @Test
    fun shortPrefix_isNotTreatedAsSuffixMatch() {
        val idx = index("IN", "+91 98765 43210")
        // 9 digits: shorter than the 10-digit suffix threshold, so it must not match.
        assertFalse(idx.isSaved("987654321"))
    }

    @Test
    fun withoutRegion_longNationalNumberStillMatchesBySuffix() {
        val idx = index(null, "+91 98765 43210")
        assertTrue(idx.isSaved("+91 98765 43210"))
        assertTrue(idx.isSaved("9876543210"))
        assertFalse(idx.isSaved("9876543211"))
    }

    @Test
    fun garbageSavedNumbers_doNotCrash() {
        val idx = index("IN", "abc", "", "   ", "12ab34")
        assertFalse(idx.isSaved("9876543210"))
        assertTrue(idx.isSaved("1234"))
    }

    @Test
    fun freshness_usesInjectedClock() {
        val idx = ContactIndex(normalizer, { "IN" }, clock = { 5_000L })
        assertFalse(idx.isFresh(30_000L))
        idx.replaceAll(listOf("9876543210"))
        assertTrue(idx.isFresh(30_000L))
        assertFalse(idx.isFresh(1_000L, nowMillis = 6_500L))
    }

    @Test
    fun replaceAndClear_swapTheWholeSnapshot() {
        val idx = index("IN", "9876543210")
        assertTrue(idx.isSaved("9876543210"))
        idx.replaceAll(listOf("9000000000"), 2_000L)
        assertFalse(idx.isSaved("9876543210"))
        assertTrue(idx.isSaved("9000000000"))
        assertEquals(1, idx.numberCount())
        idx.clear()
        assertFalse(idx.isLoaded())
        assertFalse(idx.isSaved("9000000000"))
    }
}
