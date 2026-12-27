package io.github.maltsoup.calcvault.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinThrottleTest {

    private var clock = 1_000_000L

    private fun throttle() = PinThrottle(maxAttempts = 5, cooldownMs = 30_000L, now = { clock })

    @Test
    fun locksOutOnFifthWrongPinForTheCooldownWindow() {
        val t = throttle()
        assertTrue(t.canAttempt())
        assertEquals(PinThrottle.Status.WrongPin(4), t.registerFailure())
        assertEquals(PinThrottle.Status.WrongPin(3), t.registerFailure())
        assertEquals(PinThrottle.Status.WrongPin(2), t.registerFailure())
        assertEquals(PinThrottle.Status.WrongPin(1), t.registerFailure())
        val locked = t.registerFailure()
        assertTrue(locked is PinThrottle.Status.LockedOut)
        assertEquals(30_000L, (locked as PinThrottle.Status.LockedOut).millisRemaining)
        assertFalse(t.canAttempt())
        // Even a correct PIN cannot be checked while locked out.
        assertEquals(locked, t.registerFailure())
    }

    @Test
    fun cooldownExpiryRestoresAttempts() {
        val t = throttle()
        repeat(5) { t.registerFailure() }
        assertFalse(t.canAttempt())
        clock += 29_999L
        assertFalse(t.canAttempt())
        clock += 1L
        assertTrue(t.canAttempt())
        assertEquals(PinThrottle.Status.WrongPin(4), t.registerFailure())
    }

    @Test
    fun successResetsTheCounter() {
        val t = throttle()
        repeat(3) { t.registerFailure() }
        t.registerSuccess()
        assertEquals(PinThrottle.Status.WrongPin(4), t.registerFailure())
        assertTrue(t.canAttempt())
    }

    @Test
    fun persistedSnapshotKeepsLockoutAcrossRestart() {
        val t = throttle()
        repeat(5) { t.registerFailure() }
        val snap = t.snapshot()
        clock += 10_000L
        val restarted = throttle().apply { restore(snap.failedAttempts, snap.lockedUntil) }
        val status = restarted.status()
        assertTrue(status is PinThrottle.Status.LockedOut)
        assertEquals(20_000L, (status as PinThrottle.Status.LockedOut).millisRemaining)
    }

    @Test
    fun staleSnapshotIsDiscarded() {
        val t = throttle()
        repeat(3) { t.registerFailure() }
        val snap = t.snapshot()
        clock += 5_000L
        val restarted = throttle().apply { restore(snap.failedAttempts, snap.lockedUntil) }
        assertTrue(restarted.canAttempt())
        assertEquals(PinThrottle.Status.WrongPin(1), restarted.registerFailure())
    }
}
