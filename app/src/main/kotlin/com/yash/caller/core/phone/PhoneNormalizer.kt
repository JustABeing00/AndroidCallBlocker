package com.yash.caller.core.phone

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

/**
 * Normalizes phone numbers so numbers written in different formats compare reliably.
 * Implementations must be safe to call from any thread.
 */
interface PhoneNormalizer {
    /**
     * Parses [raw] (national or international format) using [defaultRegion] (ISO-3166 alpha-2,
     * e.g. "IN", "US") when the number has no leading "+", and returns its E.164 form.
     * Returns `null` when the input cannot be parsed at all.
     */
    fun toE164(raw: String, defaultRegion: String?): String?

    /** Returns only the digits contained in [raw]. */
    fun digits(raw: String): String
}

/**
 * [PhoneNormalizer] backed by Google's libphonenumber. Pure JVM; no Android dependencies.
 */
class LibPhoneNumberNormalizer : PhoneNormalizer {

    private val util: PhoneNumberUtil = PhoneNumberUtil.getInstance()

    override fun toE164(raw: String, defaultRegion: String?): String? {
        val input = raw.trim()
        if (input.isEmpty() || input.none { it.isDigit() }) return null
        return try {
            val region = defaultRegion
                ?.uppercase(Locale.ROOT)
                ?.takeIf { it in util.supportedRegions }
                ?: REGION_UNKNOWN
            val parsed = util.parse(input, region)
            util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
        } catch (_: NumberParseException) {
            null
        }
    }

    override fun digits(raw: String): String = raw.filter { it.isDigit() }

    private companion object {
        /** libphonenumber's region code for "unknown": accepts only numbers with an explicit "+". */
        const val REGION_UNKNOWN = "ZZ"
    }
}
