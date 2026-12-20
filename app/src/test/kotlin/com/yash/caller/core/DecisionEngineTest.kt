package com.yash.caller.core

import com.yash.caller.core.decision.DecisionEngine
import com.yash.caller.core.model.AllowReason
import com.yash.caller.core.model.BlockReason
import com.yash.caller.core.model.CallDirection
import com.yash.caller.core.model.CallerPresentation
import com.yash.caller.core.model.IncomingCall
import com.yash.caller.core.model.NumberVerification
import com.yash.caller.core.model.ProtectionSettings
import com.yash.caller.core.model.ScreeningDecision
import com.yash.caller.core.phone.ContactIndex
import com.yash.caller.core.phone.LibPhoneNumberNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers Caller's blocking policy, including all ten required acceptance cases:
 *  1. saved contact -> allow                6. contacts unavailable -> never guess
 *  2. not saved -> block (rule on)          7. disabled preference respected
 *  3. private caller -> block (rule on)     8. inactive screening -> nothing blocked
 *  4. verification FAILED -> spam rule      9. local/international formats match
 *  5. verification PASSED -> never spam    10. outgoing calls untouched
 */
class DecisionEngineTest {

    private val region = "IN"
    private val index = ContactIndex(LibPhoneNumberNormalizer(), { region }).apply {
        replaceAll(
            listOf(
                "9876543210",            // mobile, national format
                "+91 98765 00001",       // second number saved in international format
                "+1 415 555 0100",       // US number
            ),
        )
    }
    private val engine = DecisionEngine(index)

    private val active = ProtectionSettings(activated = true)

    private fun call(
        number: String?,
        presentation: CallerPresentation = CallerPresentation.ALLOWED,
        verification: NumberVerification = NumberVerification.NOT_VERIFIED,
        direction: CallDirection = CallDirection.INCOMING,
        isEmergency: Boolean = false,
    ) = IncomingCall(direction, number, presentation, verification, isEmergency)

    private fun assertBlocked(reason: BlockReason, decision: ScreeningDecision) {
        assertTrue("expected Block($reason) but was $decision", decision is ScreeningDecision.Block)
        assertEquals(reason, (decision as ScreeningDecision.Block).reason)
    }

    private fun assertAllowed(reason: AllowReason? = null, decision: ScreeningDecision) {
        assertTrue("expected Allow but was $decision", decision is ScreeningDecision.Allow)
        if (reason != null) assertEquals(reason, (decision as ScreeningDecision.Allow).reason)
    }

    // ---- Case 1: incoming number belongs to a saved contact -> allow ----

    @Test
    fun savedContact_localFormat_isAllowed() {
        assertAllowed(AllowReason.SAVED_CONTACT, engine.decide(call("9876543210"), active, contactsAvailable = true))
    }

    @Test
    fun savedContact_internationalFormat_isAllowed() {
        assertAllowed(AllowReason.SAVED_CONTACT, engine.decide(call("+91 98765 43210"), active, contactsAvailable = true))
    }

    @Test
    fun savedContact_anyOfSeveralNumbers_isAllowed() {
        assertAllowed(AllowReason.SAVED_CONTACT, engine.decide(call("98765 00001"), active, contactsAvailable = true))
        assertAllowed(AllowReason.SAVED_CONTACT, engine.decide(call("+91-98765-00001"), active, contactsAvailable = true))
        assertAllowed(AllowReason.SAVED_CONTACT, engine.decide(call("+1 (415) 555-0100"), active, contactsAvailable = true))
    }

    // ---- Case 2: incoming number is not saved -> block when unknown rule is on ----

    @Test
    fun unknownNumber_isBlocked_whenUnknownRuleEnabled() {
        assertBlocked(BlockReason.NOT_IN_CONTACTS, engine.decide(call("9123456780"), active, contactsAvailable = true))
    }

    // ---- Case 3: private / hidden caller -> block when private rule is on ----

    @Test
    fun privateCaller_restrictedAndNoNumber_isBlocked() {
        assertBlocked(
            BlockReason.PRIVATE_NUMBER,
            engine.decide(call(null, presentation = CallerPresentation.RESTRICTED), active, contactsAvailable = true),
        )
    }

    @Test
    fun privateCaller_eachHiddenPresentation_isBlocked() {
        for (presentation in listOf(
            CallerPresentation.RESTRICTED,
            CallerPresentation.UNKNOWN,
            CallerPresentation.UNAVAILABLE,
            CallerPresentation.PAYPHONE,
        )) {
            assertBlocked(
                BlockReason.PRIVATE_NUMBER,
                engine.decide(call("9876543210", presentation = presentation), active, contactsAvailable = true),
            )
        }
    }

    @Test
    fun privateCaller_missingNumberWithAllowedPresentation_isTreatedAsPrivate() {
        assertBlocked(
            BlockReason.PRIVATE_NUMBER,
            engine.decide(call(null, presentation = CallerPresentation.ALLOWED), active, contactsAvailable = true),
        )
    }

    @Test
    fun malformedButPresentNumber_isNeverClassifiedAsPrivate() {
        val decision = engine.decide(call("12ab34", presentation = CallerPresentation.ALLOWED), active, contactsAvailable = true)
        assertBlocked(BlockReason.NOT_IN_CONTACTS, decision)
    }

    @Test
    fun privateCaller_isAllowed_whenPrivateRuleDisabled() {
        assertAllowed(
            AllowReason.PRIVATE_RULE_DISABLED,
            engine.decide(
                call(null, presentation = CallerPresentation.RESTRICTED),
                active.copy(blockPrivate = false),
                contactsAvailable = true,
            ),
        )
    }

    // ---- Case 4: failed carrier verification -> apply the spam rule ----

    @Test
    fun failedVerification_isBlockedAsSuspectedSpam_whenSpamRuleOn() {
        val decision = engine.decide(
            call("9123456780", verification = NumberVerification.FAILED),
            active.copy(blockUnknown = false),
            contactsAvailable = true,
        )
        assertBlocked(BlockReason.SUSPECTED_SPAM, decision)
    }

    @Test
    fun failedVerification_takesPrecedenceOverUnknownReason() {
        val decision = engine.decide(
            call("9123456780", verification = NumberVerification.FAILED),
            active,
            contactsAvailable = true,
        )
        assertBlocked(BlockReason.SUSPECTED_SPAM, decision)
    }

    @Test
    fun failedVerification_respectsDisabledSpamRule() {
        // Spam rule off, unknown rule on -> still blocked, but as an unknown number, not spam.
        val decision = engine.decide(
            call("9123456780", verification = NumberVerification.FAILED),
            active.copy(blockSpam = false),
            contactsAvailable = true,
        )
        assertBlocked(BlockReason.NOT_IN_CONTACTS, decision)

        // Both rules off -> allowed.
        assertAllowed(
            AllowReason.SPAM_RULE_DISABLED,
            engine.decide(
                call("9123456780", verification = NumberVerification.FAILED),
                active.copy(blockSpam = false, blockUnknown = false),
                contactsAvailable = true,
            ),
        )
    }

    // ---- Case 5: passed (or absent) verification is never spam ----

    @Test
    fun passedVerification_isNeverClassifiedAsSpam() {
        val decision = engine.decide(
            call("9123456780", verification = NumberVerification.PASSED),
            active.copy(blockUnknown = false),
            contactsAvailable = true,
        )
        assertAllowed(AllowReason.VERIFICATION_PASSED, decision)
    }

    @Test
    fun passedVerification_unknownNumber_stillFollowsUnknownRule() {
        val decision = engine.decide(
            call("9123456780", verification = NumberVerification.PASSED),
            active,
            contactsAvailable = true,
        )
        assertBlocked(BlockReason.NOT_IN_CONTACTS, decision)
    }

    @Test
    fun notVerifiedAndUnsupported_areNeverClassifiedAsSpam() {
        for (verification in listOf(NumberVerification.NOT_VERIFIED, NumberVerification.UNSUPPORTED)) {
            assertAllowed(
                AllowReason.VERIFICATION_NOT_VERIFIED.takeIf { verification == NumberVerification.NOT_VERIFIED }
                    ?: AllowReason.VERIFICATION_UNSUPPORTED,
                engine.decide(
                    call("9123456780", verification = verification),
                    active.copy(blockUnknown = false),
                    contactsAvailable = true,
                ),
            )
        }
    }

    @Test
    fun savedContact_isTrusted_evenWhenVerificationFailed() {
        assertAllowed(
            AllowReason.SAVED_CONTACT,
            engine.decide(
                call("9876543210", verification = NumberVerification.FAILED),
                active,
                contactsAvailable = true,
            ),
        )
    }

    @Test
    fun savedContact_isTrusted_evenWhenSpamRuleEnabledAndUnknownRuleDisabled() {
        assertAllowed(
            AllowReason.SAVED_CONTACT,
            engine.decide(
                call("9876543210", verification = NumberVerification.FAILED),
                active.copy(blockUnknown = false),
                contactsAvailable = true,
            ),
        )
    }

    // ---- Case 6: contact permission unavailable -> never assume every caller is unknown ----

    @Test
    fun contactsUnavailable_unknownNumberIsNotBlocked() {
        assertAllowed(
            AllowReason.CONTACTS_UNAVAILABLE,
            engine.decide(call("9123456780"), active, contactsAvailable = false),
        )
    }

    @Test
    fun contactsUnavailable_privateAndSpamRulesStillApply() {
        assertBlocked(
            BlockReason.PRIVATE_NUMBER,
            engine.decide(call(null, presentation = CallerPresentation.RESTRICTED), active, contactsAvailable = false),
        )
        assertBlocked(
            BlockReason.SUSPECTED_SPAM,
            engine.decide(
                call("9123456780", verification = NumberVerification.FAILED),
                active.copy(blockUnknown = false),
                contactsAvailable = false,
            ),
        )
    }

    // ---- Case 7: disabled preferences are respected ----

    @Test
    fun disabledUnknownRule_allowsUnknownNumber() {
        assertAllowed(
            AllowReason.VERIFICATION_NOT_VERIFIED,
            engine.decide(call("9123456780"), active.copy(blockUnknown = false), contactsAvailable = true),
        )
    }

    // ---- Case 8: protection not activated -> nothing is blocked ----

    @Test
    fun notActivated_blocksNothing() {
        val inactive = ProtectionSettings(activated = false)
        assertAllowed(AllowReason.NOT_ACTIVATED, engine.decide(call("9123456780"), inactive, contactsAvailable = true))
        assertAllowed(
            AllowReason.NOT_ACTIVATED,
            engine.decide(call(null, presentation = CallerPresentation.RESTRICTED), inactive, contactsAvailable = true),
        )
    }

    // ---- Case 9: different local/international formats match the saved contact ----

    @Test
    fun savedContact_matchesAcrossDialingFormats() {
        val formats = listOf(
            "9876543210",
            "98765 43210",
            "98765-43210",
            "09876543210",
            "+91 98765 43210",
            "+91-98765-43210",
            "+91 (98765) 43210",
            "0091 98765 43210",
            "919876543210",
        )
        for (format in formats) {
            assertAllowed(
                AllowReason.SAVED_CONTACT,
                engine.decide(call(format), active, contactsAvailable = true),
            )
        }
    }

    // ---- Case 10: outgoing calls are never interfered with ----

    @Test
    fun outgoingAndUnknownDirection_areNeverBlocked() {
        for (direction in listOf(CallDirection.OUTGOING, CallDirection.UNKNOWN)) {
            assertAllowed(
                AllowReason.NOT_INCOMING,
                engine.decide(call("9123456780", direction = direction), active, contactsAvailable = true),
            )
            assertAllowed(
                AllowReason.NOT_INCOMING,
                engine.decide(
                    call(null, presentation = CallerPresentation.RESTRICTED, direction = direction),
                    active,
                    contactsAvailable = true,
                ),
            )
        }
    }

    // ---- Safety floor ----

    @Test
    fun emergencyNumbers_areAlwaysAllowed() {
        for (code in listOf("112", "911", "100", "101", "102", "108", "999", "000")) {
            assertAllowed(AllowReason.EMERGENCY, engine.decide(call(code), active, contactsAvailable = true))
        }
        assertAllowed(
            AllowReason.EMERGENCY,
            engine.decide(call("5551234", isEmergency = true), active, contactsAvailable = true),
        )
    }
}
