package com.yash.caller.core

import com.yash.caller.core.model.ProtectionStatus
import com.yash.caller.core.model.protectionStatusOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionStatusTest {

    @Test
    fun roleHeldAndContactsGranted_isActive() {
        assertEquals(ProtectionStatus.ACTIVE, protectionStatusOf(activated = true, roleHeld = true, contactsGranted = true))
    }

    @Test
    fun roleHeldButContactsMissing_isLimited() {
        assertEquals(ProtectionStatus.LIMITED, protectionStatusOf(activated = true, roleHeld = true, contactsGranted = false))
    }

    @Test
    fun screeningRoleMissing_isInactive_evenWithContacts() {
        assertEquals(ProtectionStatus.INACTIVE, protectionStatusOf(activated = true, roleHeld = false, contactsGranted = true))
        assertEquals(ProtectionStatus.INACTIVE, protectionStatusOf(activated = true, roleHeld = false, contactsGranted = false))
    }

    @Test
    fun notActivated_isInactive() {
        assertEquals(ProtectionStatus.INACTIVE, protectionStatusOf(activated = false, roleHeld = true, contactsGranted = true))
    }
}
