package com.yash.caller.core.model

/** Direction of a call as reported by Android Telecom. */
enum class CallDirection { INCOMING, OUTGOING, UNKNOWN }

/**
 * How the caller's number is presented by the network / platform.
 * Any presentation other than [ALLOWED] means the caller's identity is hidden.
 */
enum class CallerPresentation(val isPrivate: Boolean) {
    ALLOWED(false),
    RESTRICTED(true),
    UNKNOWN(true),
    UNAVAILABLE(true),
    PAYPHONE(true),
}

/**
 * STIR/SHAKEN style caller-number verification as exposed by Android 11+ (API 30).
 * [UNSUPPORTED] is used on older platform versions where the signal does not exist.
 */
enum class NumberVerification { NOT_VERIFIED, PASSED, FAILED, UNSUPPORTED }

/** Why a call was blocked. Stored with every blocked-call record. */
enum class BlockReason {
    NOT_IN_CONTACTS,
    PRIVATE_NUMBER,
    SUSPECTED_SPAM,
}

/** Why a call was allowed through. Used for diagnostics only; nothing is recorded. */
enum class AllowReason {
    NOT_ACTIVATED,
    NOT_INCOMING,
    EMERGENCY,
    PRIVATE_RULE_DISABLED,
    SAVED_CONTACT,
    SPAM_RULE_DISABLED,
    CONTACTS_UNAVAILABLE,
    VERIFICATION_PASSED,
    VERIFICATION_NOT_VERIFIED,
    VERIFICATION_UNSUPPORTED,
    UNKNOWN_RULE_DISABLED,
    FAIL_OPEN,
}

/** Immutable snapshot of everything the decision engine needs to know about one call. */
data class IncomingCall(
    val direction: CallDirection,
    /** Raw caller number exactly as delivered by Telecom, or `null` when unavailable/private. */
    val number: String?,
    val presentation: CallerPresentation,
    val verification: NumberVerification,
    /** True when the network itself flagged this as an emergency call. */
    val isEmergency: Boolean = false,
)

/** User-controlled protection preferences. Toggles default to enabled; nothing blocks until [activated]. */
data class ProtectionSettings(
    val activated: Boolean = false,
    val blockUnknown: Boolean = true,
    val blockPrivate: Boolean = true,
    val blockSpam: Boolean = true,
)

sealed interface ScreeningDecision {
    data class Allow(val reason: AllowReason) : ScreeningDecision
    data class Block(val reason: BlockReason) : ScreeningDecision
}

/** A call that Caller actually blocked, as stored on the device. */
data class BlockedCall(
    val id: Long,
    val timestamp: Long,
    val number: String?,
    val reason: BlockReason,
)

/** Overall protection state shown in the UI. Never claims protection that isn't real. */
enum class ProtectionStatus { ACTIVE, LIMITED, INACTIVE }

/**
 * Single source of truth for the status shown on the dashboard and in settings.
 * - Missing screening role  -> INACTIVE (Android isn't sending calls to Caller at all).
 * - Role held, no contacts  -> LIMITED (private/spam rules work, unknown-number blocking cannot).
 * - Role held + contacts    -> ACTIVE.
 */
fun protectionStatusOf(activated: Boolean, roleHeld: Boolean, contactsGranted: Boolean): ProtectionStatus = when {
    !activated -> ProtectionStatus.INACTIVE
    !roleHeld -> ProtectionStatus.INACTIVE
    !contactsGranted -> ProtectionStatus.LIMITED
    else -> ProtectionStatus.ACTIVE
}
