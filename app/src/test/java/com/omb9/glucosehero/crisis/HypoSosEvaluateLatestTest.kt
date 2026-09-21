package com.omb9.glucosehero.crisis

import com.omb9.glucosehero.domain.model.GlucosePointRow
import com.omb9.glucosehero.util.CrisisDetector
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Freshness and confirmation gates for [decideEvaluateLatest] /
 * [HypoSosManager.evaluateLatest]. The window is inclusive:
 * `now - timestamp <= SOS_READING_MAX_AGE_MILLIS` is still fresh.
 */
class HypoSosEvaluateLatestTest {

    private val now = Instant.parse("2026-09-20T16:00:00Z")
    private val nowMs = now.toEpochMilli()
    private val maxAge = CrisisDetector.SOS_READING_MAX_AGE_MILLIS

    @Test
    fun freshnessWindowIsInclusiveAtTheBoundary() {
        assertTrue(CrisisDetector.isSosReadingFresh(nowMs - maxAge, nowMs))
        assertFalse(CrisisDetector.isSosReadingFresh(nowMs - maxAge - 1L, nowMs))
    }

    @Test
    fun staleSevereReadingDoesNotArm() {
        val decision = decide(
            latest = row(ageMs = maxAge + 1L, mgdl = 41.0),
            velocity = FALLING,
        )
        assertEquals(HypoSosEvaluateDecision.SKIP_STALE, decision)
    }

    @Test
    fun readingExactlyAtWindowBoundaryCanArm() {
        val decision = decide(
            latest = row(ageMs = maxAge, mgdl = 41.0),
            velocity = FALLING,
        )
        assertEquals(HypoSosEvaluateDecision.ARM, decision)
    }

    @Test
    fun freshSingleSevereWithRisingVelocityDoesNotArm() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            velocity = RISING,
        )
        assertEquals(HypoSosEvaluateDecision.SKIP_UNCONFIRMED, decision)
    }

    @Test
    fun freshSingleSevereWithFallingVelocityArms() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            velocity = FALLING,
        )
        assertEquals(HypoSosEvaluateDecision.ARM, decision)
    }

    @Test
    fun freshSingleSevereWithZeroVelocityArms() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            velocity = 0.0,
        )
        assertEquals(HypoSosEvaluateDecision.ARM, decision)
    }

    @Test
    fun twoFreshSevereReadingsArm() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 40.0),
            previous = row(ageMs = 6 * 60_000L, mgdl = 48.0),
            velocity = RISING,
        )
        assertEquals(HypoSosEvaluateDecision.ARM, decision)
    }

    @Test
    fun pendingSevereDoesNotDoubleArm() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            previous = row(ageMs = 6 * 60_000L, mgdl = 40.0),
            hasPendingSos = true,
            velocity = FALLING,
        )
        assertEquals(HypoSosEvaluateDecision.NONE, decision)
    }

    @Test
    fun staleRecoveryWhilePendingStillCancels() {
        val decision = decide(
            latest = row(ageMs = maxAge * 4L, mgdl = 80.0),
            hasPendingSos = true,
            velocity = RISING,
        )
        assertEquals(HypoSosEvaluateDecision.CANCEL_RECOVERY, decision)
    }

    @Test
    fun stalePreviousFallsThroughToRisingVelocityAndDoesNotArm() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            previous = row(ageMs = maxAge + 1L, mgdl = 40.0),
            velocity = RISING,
        )
        assertEquals(HypoSosEvaluateDecision.SKIP_UNCONFIRMED, decision)
    }

    @Test
    fun stalePreviousFallsThroughToFallingVelocityAndArms() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            previous = row(ageMs = maxAge + 1L, mgdl = 40.0),
            velocity = FALLING,
        )
        assertEquals(HypoSosEvaluateDecision.ARM, decision)
    }

    @Test
    fun dismissCooldownStillBlocksArm() {
        val decision = decide(
            latest = row(ageMs = 60_000L, mgdl = 41.0),
            velocity = FALLING,
            cooldown = true,
        )
        assertEquals(HypoSosEvaluateDecision.NONE, decision)
    }

    private fun row(ageMs: Long, mgdl: Double) = GlucosePointRow(
        timestamp = nowMs - ageMs,
        glucoseMgdl = mgdl,
    )

    private fun decide(
        latest: GlucosePointRow?,
        previous: GlucosePointRow? = null,
        hasPendingSos: Boolean = false,
        velocity: Double = FALLING,
        cooldown: Boolean = false,
    ): HypoSosEvaluateDecision = decideEvaluateLatest(
        latest = latest,
        previous = previous,
        hasPendingSos = hasPendingSos,
        velocityMgdlPerMin = velocity,
        nowMillis = nowMs,
        inPostDismissCooldown = cooldown,
    )

    companion object {
        private const val FALLING = -0.8
        private const val RISING = 0.8
    }
}
