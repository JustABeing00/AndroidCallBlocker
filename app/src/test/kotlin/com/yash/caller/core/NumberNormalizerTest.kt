package com.yash.caller.core

import com.yash.caller.core.phone.LibPhoneNumberNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberNormalizerTest {

    private val normalizer = LibPhoneNumberNormalizer()

    @Test
    fun internationalNumbers_parseWithoutRegion() {
        assertEquals("+919876543210", normalizer.toE164("+91 98765 43210", null))
        assertEquals("+14155550100", normalizer.toE164("+1 (415) 555-0100", "IN"))
        assertEquals("+447700900123", normalizer.toE164("+44 7700 900123", null))
    }

    @Test
    fun nationalNumbers_useTheDeviceRegion() {
        assertEquals("+919876543210", normalizer.toE164("9876543210", "IN"))
        assertEquals("+919876543210", normalizer.toE164("098765 43210", "IN"))
        assertEquals("+14155550100", normalizer.toE164("(415) 555-0100", "US"))
        assertEquals("+447700900123", normalizer.toE164("07700 900123", "GB"))
    }

    @Test
    fun nationalNumberWithoutRegion_cannotBeNormalized() {
        assertNull(normalizer.toE164("9876543210", null))
        assertNull(normalizer.toE164("9876543210", "ZZ"))
        assertNull(normalizer.toE164("9876543210", "NOT-A-REGION"))
    }

    @Test
    fun garbageInput_returnsNull() {
        assertNull(normalizer.toE164("", "IN"))
        assertNull(normalizer.toE164("   ", "IN"))
        assertNull(normalizer.toE164("hello", "IN"))
        assertNull(normalizer.toE164("+", "IN"))
    }

    @Test
    fun digits_stripsEverythingButDigits() {
        assertEquals("919876543210", normalizer.digits("+91 (98765)-43210"))
        assertEquals("", normalizer.digits("no digits here"))
    }
}
