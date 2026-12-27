package io.github.maltsoup.calcvault.vault

/**
 * Brute-force throttle for PIN entry at the calculator keyboard.
 *
 * After [maxAttempts] consecutive wrong PINs the vault refuses further attempts for
 * [cooldownMs]. The throttle is deliberately pure (injectable clock, no Android types)
 * so its behaviour is unit-tested. Callers persist [snapshot] so a restart does not
 * reset the cooldown.
 */
class PinThrottle(
    private val maxAttempts: Int = MAX_ATTEMPTS,
    private val cooldownMs: Long = COOLDOWN_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var failedAttempts: Int = 0
    private var lockedUntil: Long = 0L

    sealed interface Status {
        data object Ready : Status
        data class WrongPin(val attemptsLeft: Int) : Status
        data class LockedOut(val millisRemaining: Long) : Status
    }

    /** Current state without consuming an attempt. */
    fun status(): Status {
        val remaining = lockedUntil - now()
        if (remaining > 0L) return Status.LockedOut(remaining)
        if (lockedUntil != 0L) {
            // Cooldown elapsed: start a fresh cycle.
            lockedUntil = 0L
            failedAttempts = 0
        }
        return Status.Ready
    }

    /** Call before checking a PIN. Returns false when the caller must refuse the attempt. */
    fun canAttempt(): Boolean = status() is Status.Ready

    /** Records a wrong PIN and returns the resulting state. */
    fun registerFailure(): Status {
        val current = status()
        if (current is Status.LockedOut) return current
        failedAttempts++
        if (failedAttempts >= maxAttempts) {
            failedAttempts = 0
            lockedUntil = now() + cooldownMs
            return Status.LockedOut(cooldownMs)
        }
        return Status.WrongPin(maxAttempts - failedAttempts)
    }

    /** Records a correct PIN. */
    fun registerSuccess() {
        failedAttempts = 0
        lockedUntil = 0L
    }

    /** Restores persisted counters. A stale lockout in the past is ignored by [status]. */
    fun restore(failedAttempts: Int, lockedUntil: Long) {
        this.failedAttempts = failedAttempts.coerceIn(0, maxAttempts - 1)
        this.lockedUntil = lockedUntil.coerceAtLeast(0L)
        if (lockedUntil > 0L && status() is Status.Ready) {
            this.lockedUntil = 0L
            this.failedAttempts = 0
        }
    }

    fun snapshot(): Snapshot = Snapshot(failedAttempts, lockedUntil)

    data class Snapshot(val failedAttempts: Int, val lockedUntil: Long)

    companion object {
        const val MAX_ATTEMPTS = 5
        const val COOLDOWN_MS = 30_000L
    }
}
