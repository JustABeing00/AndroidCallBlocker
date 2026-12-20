package com.yash.caller.core.phone

import com.yash.caller.core.decision.ContactLookup

/**
 * Snapshot-backed index of every phone number saved in the device's contacts.
 *
 * All matching runs against an immutable in-memory snapshot, so screening a call never
 * touches the contacts provider: replacing the snapshot is the only write, and reads are
 * lock-free.
 *
 * Matching strategy for an incoming [isSaved] lookup:
 *  1. Normalize the incoming number to E.164 with the device region (SIM / locale) and look
 *     it up. This resolves country codes, local trunk prefixes ("0"), spacing and dashes, so
 *     "+91 98765 43210", "098765 43210" and "9876543210" all match the same saved contact.
 *  2. If the number cannot be normalized (unknown region, unusual dialing prefixes such as
 *     "00..."), fall back to exact digit comparison against saved numbers.
 *  3. Finally, for long digit strings (>= 10 digits, i.e. a full national significant number
 *     or more), accept a suffix match against saved numbers. A 10+ digit number is specific
 *     enough that this cannot plausibly collide with an unrelated saved contact.
 */
class ContactIndex(
    private val normalizer: PhoneNormalizer,
    private val regionProvider: () -> String?,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ContactLookup {

    private class Snapshot(
        val e164: Set<String>,
        val e164Digits: Set<String>,
        val rawDigits: Set<String>,
        val loadedAtMillis: Long,
        val numberCount: Int,
    )

    @Volatile
    private var snapshot: Snapshot? = null

    /** Atomically replaces the index contents with [rawNumbers]. */
    fun replaceAll(rawNumbers: Collection<String>, nowMillis: Long = clock()) {
        val region = regionProvider()
        val e164 = HashSet<String>(rawNumbers.size * 2)
        val rawDigits = HashSet<String>(rawNumbers.size * 2)
        for (raw in rawNumbers) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val normalized = normalizer.toE164(trimmed, region)
            if (normalized != null) e164.add(normalized)
            val digits = normalizer.digits(trimmed).trimStart('0')
            if (digits.isNotEmpty()) rawDigits.add(digits)
        }
        val e164Digits = HashSet<String>(e164.size * 2)
        for (value in e164) {
            val digits = value.filter { it.isDigit() }
            if (digits.isNotEmpty()) e164Digits.add(digits)
        }
        snapshot = Snapshot(
            e164 = e164,
            e164Digits = e164Digits,
            rawDigits = rawDigits,
            loadedAtMillis = nowMillis,
            numberCount = rawNumbers.size,
        )
    }

    /** Drops the index, e.g. when contact permission is revoked. */
    fun clear() {
        snapshot = null
    }

    fun isLoaded(): Boolean = snapshot != null

    fun isFresh(maxAgeMillis: Long, nowMillis: Long = clock()): Boolean {
        val current = snapshot ?: return false
        return nowMillis - current.loadedAtMillis <= maxAgeMillis
    }

    fun numberCount(): Int = snapshot?.numberCount ?: 0

    /** Returns true when [rawNumber] belongs to a saved contact. */
    override fun isSaved(rawNumber: String): Boolean {
        val current = snapshot ?: return false
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty()) return false

        val normalized = normalizer.toE164(trimmed, regionProvider())
        if (normalized != null && normalized in current.e164) return true

        val digits = normalizer.digits(trimmed).trimStart('0')
        if (digits.isEmpty()) return false
        if (digits in current.rawDigits || digits in current.e164Digits) return true

        if (digits.length >= SUFFIX_MIN_DIGITS) {
            if (current.e164Digits.any { it.endsWith(digits) }) return true
            if (current.rawDigits.any { it.endsWith(digits) }) return true
        }
        return false
    }

    private companion object {
        const val SUFFIX_MIN_DIGITS = 10
    }
}
