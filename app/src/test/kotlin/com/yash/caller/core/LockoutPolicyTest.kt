package com.yash.caller.core

import com.yash.caller.core.lock.LockoutPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutPolicyTest {

    @Test
    fun firstFourFailures_doNotTriggerCooldown() {
        for (failed in 0..3) {
            val state = LockoutPolicy.onFailure(failed, nowMs = 10_000L)
            assertEquals(failed + 1, state.failedAttempts)
            assertEquals(0L, state.cooldownUntilMs)
        }
    }

    @Test
    fun fifthFailure_triggers30SecondCooldown() {
        val state = LockoutPolicy.onFailure(4, nowMs = 10_000L)
        assertEquals(5, state.failedAttempts)
        assertEquals(10_000L + 30_000L, state.cooldownUntilMs)
    }

    @Test
    fun cooldownDoublesPerBlock() {
        assertEquals(30_000L, LockoutPolicy.cooldownForLevel(1))
        assertEquals(60_000L, LockoutPolicy.cooldownForLevel(2))
        assertEquals(120_000L, LockoutPolicy.cooldownForLevel(3))
        assertEquals(240_000L, LockoutPolicy.cooldownForLevel(4))
        assertEquals(480_000L, LockoutPolicy.cooldownForLevel(5))
    }

    @Test
    fun cooldownIsCappedAt15Minutes() {
        assertEquals(15 * 60_000L, LockoutPolicy.cooldownForLevel(6))
        assertEquals(15 * 60_000L, LockoutPolicy.cooldownForLevel(50))
        // The 30th failure is the 6th cooldown block -> capped at 15 minutes.
        val state = LockoutPolicy.onFailure(29, nowMs = 0L)
        assertEquals(15 * 60_000L, state.cooldownUntilMs)
    }

    @Test
    fun attemptsUntilCooldown_countsDownWithinEachBlock() {
        assertEquals(5, LockoutPolicy.attemptsUntilCooldown(0))
        assertEquals(4, LockoutPolicy.attemptsUntilCooldown(1))
        assertEquals(1, LockoutPolicy.attemptsUntilCooldown(4))
        assertEquals(5, LockoutPolicy.attemptsUntilCooldown(5))
        assertEquals(1, LockoutPolicy.attemptsUntilCooldown(9))
    }

    @Test
    fun isCoolingDown_isTrueOnlyBeforeDeadline() {
        assertTrue(LockoutPolicy.isCoolingDown(cooldownUntilMs = 40_000L, nowMs = 39_999L))
        assertFalse(LockoutPolicy.isCoolingDown(cooldownUntilMs = 40_000L, nowMs = 40_000L))
        assertFalse(LockoutPolicy.isCoolingDown(cooldownUntilMs = 0L, nowMs = 1L))
    }
}
