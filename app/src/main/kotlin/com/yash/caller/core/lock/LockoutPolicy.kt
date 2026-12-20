package com.yash.caller.core.lock

/**
 * Pure brute-force dampening for the app PIN.
 *
 * Every [ATTEMPTS_PER_COOLDOWN] consecutive wrong attempts trigger a cooldown that starts at
 * [BASE_COOLDOWN_MS] and doubles for each further block, capped at [MAX_COOLDOWN_MS].
 * Callers persist [State.failedAttempts] and [State.cooldownUntilMs] so killing the app does
 * not reset the wait.
 */
object LockoutPolicy {
    const val ATTEMPTS_PER_COOLDOWN = 5
    const val BASE_COOLDOWN_MS = 30_000L
    const val MAX_COOLDOWN_MS = 15 * 60_000L

    data class State(val failedAttempts: Int, val cooldownUntilMs: Long)

    /** Records one more wrong attempt at [nowMs] and reports the resulting state. */
    fun onFailure(failedAttempts: Int, nowMs: Long): State {
        val next = failedAttempts + 1
        val cooldownUntil = if (next % ATTEMPTS_PER_COOLDOWN == 0) {
            nowMs + cooldownForLevel(next / ATTEMPTS_PER_COOLDOWN)
        } else {
            0L
        }
        return State(failedAttempts = next, cooldownUntilMs = cooldownUntil)
    }

    /** 30 s for the first block, doubling per block, never above [MAX_COOLDOWN_MS]. */
    fun cooldownForLevel(level: Int): Long {
        if (level <= 1) return BASE_COOLDOWN_MS
        var duration = BASE_COOLDOWN_MS
        repeat(level - 1) {
            duration *= 2
            if (duration >= MAX_COOLDOWN_MS) return MAX_COOLDOWN_MS
        }
        return duration
    }

    /** How many wrong attempts remain before the next cooldown starts. */
    fun attemptsUntilCooldown(failedAttempts: Int): Int =
        ATTEMPTS_PER_COOLDOWN - (failedAttempts % ATTEMPTS_PER_COOLDOWN)

    fun isCoolingDown(cooldownUntilMs: Long, nowMs: Long): Boolean = nowMs < cooldownUntilMs
}
