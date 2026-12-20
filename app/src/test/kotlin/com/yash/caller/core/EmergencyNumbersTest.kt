package com.yash.caller.core

import com.yash.caller.core.decision.EmergencyNumbers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyNumbersTest {

    @Test
    fun wellKnownEmergencyCodesMatch() {
        for (code in listOf("112", "911", "999", "000", "100", "101", "102", "108", "110", "119", "190", "193")) {
            assertTrue("expected $code to be protected", EmergencyNumbers.matches(code))
        }
    }

    @Test
    fun ordinaryNumbersDoNotMatch() {
        assertFalse(EmergencyNumbers.matches("9876543210"))
        assertFalse(EmergencyNumbers.matches("+91 98765 43210"))
        assertFalse(EmergencyNumbers.matches(""))
        assertFalse(EmergencyNumbers.matches(null))
        assertFalse(EmergencyNumbers.matches("555-1234"))
    }
}
