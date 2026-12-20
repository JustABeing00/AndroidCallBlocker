package com.yash.caller.core.lock

/** Outcome of checking an entered PIN against the stored hash. */
sealed interface PinVerification {
    /** The PIN matched; counters were reset. */
    data object Success : PinVerification

    /** App lock has no PIN material stored (should not happen while enabled). */
    data object NotConfigured : PinVerification

    /**
     * The PIN did not match. [attemptsLeft] is how many tries remain before the next cooldown;
     * when [cooldownUntilMs] is in the future the cooldown has just been triggered.
     */
    data class Wrong(val attemptsLeft: Int, val cooldownUntilMs: Long) : PinVerification

    /** Rejected without checking the PIN because a cooldown is still active. */
    data class CoolingDown(val remainingMs: Long) : PinVerification
}
