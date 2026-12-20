package com.yash.caller.core

import com.yash.caller.core.lock.PinHasher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    private val salt = ByteArray(16) { it.toByte() }

    @Test
    fun hash_isDeterministicForSamePinSaltAndIterations() {
        val a = PinHasher.hash("1234", salt, iterations = 1_000)
        val b = PinHasher.hash("1234", salt, iterations = 1_000)
        assertArrayEquals(a, b)
    }

    @Test
    fun defaultIterations_derivesA256BitKey() {
        assertEquals(32, PinHasher.hash("123456", salt).size)
    }

    @Test
    fun verify_acceptsCorrectPin_andRejectsWrongPin() {
        val hash = PinHasher.hash("482913", salt, iterations = 1_000)
        assertTrue(PinHasher.verify("482913", salt, hash, iterations = 1_000))
        assertFalse(PinHasher.verify("482914", salt, hash, iterations = 1_000))
        assertFalse(PinHasher.verify("48291", salt, hash, iterations = 1_000))
        assertFalse(PinHasher.verify("", salt, hash, iterations = 1_000))
    }

    @Test
    fun samePinWithDifferentSalts_producesDifferentHashes() {
        val otherSalt = ByteArray(16) { (it + 1).toByte() }
        val a = PinHasher.hash("1234", salt, iterations = 1_000)
        val b = PinHasher.hash("1234", otherSalt, iterations = 1_000)
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun differentPinsWithSameSalt_produceDifferentHashes() {
        val a = PinHasher.hash("1234", salt, iterations = 1_000)
        val b = PinHasher.hash("1235", salt, iterations = 1_000)
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun newSalt_isRandomAnd16Bytes() {
        val salts = List(20) { PinHasher.newSalt() }
        assertTrue(salts.all { it.size == 16 })
        assertEquals(20, salts.map { it.toList() }.toSet().size)
    }
}
