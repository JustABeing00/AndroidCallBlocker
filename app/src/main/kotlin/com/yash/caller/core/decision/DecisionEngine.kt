package com.yash.caller.core.decision

import com.yash.caller.core.model.AllowReason
import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.CallDirection
import com.yash.caller.core.model.IncomingCall
import com.yash.caller.core.model.NumberVerification
import com.yash.caller.core.model.ProtectionSettings
import com.yash.caller.core.model.ScreeningDecision

/** Answers whether a raw incoming number belongs to a saved contact. */
fun interface ContactLookup {
    fun isSaved(rawNumber: String): Boolean
}

/**
 * Well-known emergency service numbers. Matching numbers are never blocked, whatever the
 * rules say. This is a static safety floor and does not depend on any permission.
 */
object EmergencyNumbers {
    private val CODES = setOf(
        "112", "911", "999", "000", "08", "110", "111", "113", "117", "118", "119",
        "100", "101", "102", "108", "122", "123", "144", "190", "191", "192", "193",
        "196", "199",
    )

    fun matches(rawNumber: String?): Boolean {
        val digits = rawNumber?.filter { it.isDigit() } ?: return false
        return digits.isNotEmpty() && digits in CODES
    }
}

/**
 * Caller's blocking policy. Pure Kotlin: no Android dependencies and no I/O, so the whole
 * policy is covered by fast JVM unit tests.
 *
 * Precedence (documented in README.md as well):
 *  1. Protection not activated, or the call is not incoming -> allow / ignore.
 *  2. Emergency number or network-identified emergency call -> allow.
 *  3. Hidden identity (non-ALLOWED presentation or missing number) -> block as private
 *     when the private rule is on. A *present but malformed* number is never treated as
 *     private; it is handled by the rules below.
 *  4. Saved contact -> allow. Contacts are always trusted, even when carrier verification
 *     fails: Caller never blocks someone the user saved.
 *  5. Carrier verification FAILED -> block as suspected spam when the spam rule is on.
 *     PASSED / NOT_VERIFIED / UNSUPPORTED are never treated as spam.
 *  6. Not in contacts -> block as not-in-contacts when the unknown rule is on and contact
 *     data is available. Without contact access, Caller does not guess.
 */
class DecisionEngine(private val contacts: ContactLookup) {

    fun decide(
        call: IncomingCall,
        settings: ProtectionSettings,
        contactsAvailable: Boolean,
    ): ScreeningDecision {
        if (!settings.activated) return ScreeningDecision.Allow(AllowReason.NOT_ACTIVATED)
        if (call.direction != CallDirection.INCOMING) {
            return ScreeningDecision.Allow(AllowReason.NOT_INCOMING)
        }
        if (call.isEmergency || EmergencyNumbers.matches(call.number)) {
            return ScreeningDecision.Allow(AllowReason.EMERGENCY)
        }

        val number = call.number?.trim()?.takeIf { it.isNotEmpty() }
        if (call.presentation.isPrivate || number == null) {
            return if (settings.blockPrivate) {
                ScreeningDecision.Block(BlockReason.PRIVATE_NUMBER)
            } else {
                ScreeningDecision.Allow(AllowReason.PRIVATE_RULE_DISABLED)
            }
        }

        if (contactsAvailable && contacts.isSaved(number)) {
            return ScreeningDecision.Allow(AllowReason.SAVED_CONTACT)
        }

        if (call.verification == NumberVerification.FAILED && settings.blockSpam) {
            return ScreeningDecision.Block(BlockReason.SUSPECTED_SPAM)
        }

        if (settings.blockUnknown) {
            return if (contactsAvailable) {
                ScreeningDecision.Block(BlockReason.NOT_IN_CONTACTS)
            } else {
                // Contact permission is missing or the contact index is not ready.
                // Never assume every caller is unknown in that state.
                ScreeningDecision.Allow(AllowReason.CONTACTS_UNAVAILABLE)
            }
        }

        val allowReason = when (call.verification) {
            NumberVerification.FAILED -> AllowReason.SPAM_RULE_DISABLED
            NumberVerification.PASSED -> AllowReason.VERIFICATION_PASSED
            NumberVerification.NOT_VERIFIED -> AllowReason.VERIFICATION_NOT_VERIFIED
            NumberVerification.UNSUPPORTED -> AllowReason.VERIFICATION_UNSUPPORTED
        }
        return ScreeningDecision.Allow(allowReason)
    }
}
