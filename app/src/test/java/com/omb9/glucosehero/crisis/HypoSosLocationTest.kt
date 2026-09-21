package com.omb9.glucosehero.crisis

import com.omb9.glucosehero.util.CrisisDetector
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Age and accuracy filters for caregiver SOS location. Window and 2 km
 * accuracy are inclusive at the boundary. Selection is most accurate, then
 * freshest, not first provider in the list.
 */
class HypoSosLocationTest {

    private val nowMs = 1_700_000_000_000L
    private val maxAge = CrisisDetector.SOS_LOCATION_MAX_AGE_MILLIS
    private val maxAccuracy = CrisisDetector.SOS_LOCATION_MAX_ACCURACY_METERS

    @Test
    fun ageWindowIsInclusiveAtTheBoundary() {
        assertTrue(CrisisDetector.isSosLocationFresh(nowMs - maxAge, nowMs))
        assertFalse(CrisisDetector.isSosLocationFresh(nowMs - maxAge - 1L, nowMs))
    }

    @Test
    fun accuracyThresholdIsInclusiveAtTwoKm() {
        assertTrue(CrisisDetector.isSosLocationAccurateEnough(maxAccuracy))
        assertFalse(CrisisDetector.isSosLocationAccurateEnough(maxAccuracy + 0.1f))
    }

    @Test
    fun freshAccurateFixIsUsed() {
        val candidate = candidate(ageMs = 30_000L, accuracyM = 12f)
        val fix = selectSosLocation(listOf(candidate), nowMs)
        assertNotNull(fix)
        assertEquals(candidate.latitude, fix!!.latitude, 0.0)
        assertEquals(candidate.longitude, fix.longitude, 0.0)
        assertEquals(12f, fix.accuracyMeters, 0f)
    }

    @Test
    fun staleFixIsRejected() {
        val stale = candidate(ageMs = maxAge + 1L, accuracyM = 8f)
        assertNull(selectSosLocation(listOf(stale), nowMs))
    }

    @Test
    fun lowAccuracyFixIsRejected() {
        val coarse = candidate(ageMs = 10_000L, accuracyM = maxAccuracy + 1f)
        assertNull(selectSosLocation(listOf(coarse), nowMs))
    }

    @Test
    fun moreAccurateCandidateIsChosenOverListOrder() {
        val gpsFirst = candidate(
            ageMs = 5_000L,
            accuracyM = 80f,
            lat = 40.0,
            lng = -74.0,
        )
        val networkBetter = candidate(
            ageMs = 20_000L,
            accuracyM = 15f,
            lat = 40.1,
            lng = -74.1,
        )
        val fix = selectSosLocation(listOf(gpsFirst, networkBetter), nowMs)
        assertNotNull(fix)
        assertEquals(40.1, fix!!.latitude, 0.0)
        assertEquals(15f, fix.accuracyMeters, 0f)
    }

    @Test
    fun equalAccuracyPrefersFresher() {
        val older = candidate(ageMs = 60_000L, accuracyM = 10f, lat = 1.0)
        val newer = candidate(ageMs = 5_000L, accuracyM = 10f, lat = 2.0)
        val fix = selectSosLocation(listOf(older, newer), nowMs)
        assertEquals(2.0, fix!!.latitude, 0.0)
    }

    @Test
    fun missingAccuracyIsRejected() {
        val unknown = SosLocationCandidate(
            latitude = 40.0,
            longitude = -74.0,
            accuracyMeters = null,
            timeMillis = nowMs - 1_000L,
            hasAccuracy = false,
        )
        assertNull(selectSosLocation(listOf(unknown), nowMs))
    }

    @Test
    fun noCandidatesYieldsUnavailableNotMapsLink() {
        assertNull(selectSosLocation(emptyList(), nowMs))
        val copy = defaultSosSmsCopy()
        val body = formatSosMessage(
            glucoseMgdl = 40.0,
            velocityMgdlPerMin = -1.0,
            location = null,
            unit = com.omb9.glucosehero.domain.model.GlucoseUnit.MGDL,
            patientName = "Alex",
            nowMillis = nowMs,
            copy = copy,
        )
        assertTrue(body.contains(copy.locationUnavailable))
        assertFalse(body.contains("maps.google.com"))
    }

    @Test
    fun usableFixEmbedsMapsLink() {
        val fix = SosLocationFix(40.0, -74.0, 10f, nowMs)
        val clause = formatSosLocationClause(fix, nowMs, defaultSosSmsCopy())
        assertTrue(clause.contains("maps.google.com"))
        assertTrue(clause.contains("40.0"))
        assertFalse(clause.contains(defaultSosSmsCopy().locationUnavailable))
    }

    @Test
    fun timeoutPathReturnsRatherThanHanging() = runTest {
        val hanging = object : SosLocationSource {
            override suspend fun requestCurrentFix(): SosLocationCandidate? {
                delay(60_000L)
                return null
            }

            override fun lastKnownFixes(): List<SosLocationCandidate> = emptyList()
        }
        val fix = resolveSosLocation(
            source = hanging,
            nowMillis = nowMs,
            timeoutMillis = CrisisDetector.SOS_LOCATION_FIX_TIMEOUT_MILLIS,
        )
        assertNull(fix)
    }

    @Test
    fun timeoutStillUsesFreshLastKnown() = runTest {
        val lastKnown = candidate(ageMs = 20_000L, accuracyM = 18f, lat = 41.0)
        val hanging = object : SosLocationSource {
            override suspend fun requestCurrentFix(): SosLocationCandidate? {
                delay(60_000L)
                return null
            }

            override fun lastKnownFixes(): List<SosLocationCandidate> = listOf(lastKnown)
        }
        val fix = resolveSosLocation(
            source = hanging,
            nowMillis = nowMs,
            timeoutMillis = 20_000L,
        )
        assertNotNull(fix)
        assertEquals(41.0, fix!!.latitude, 0.0)
    }

    @Test
    fun timeoutDoesNotFallBackToStaleLastKnown() = runTest {
        val stale = candidate(ageMs = maxAge + 5_000L, accuracyM = 8f)
        val hanging = object : SosLocationSource {
            override suspend fun requestCurrentFix(): SosLocationCandidate? {
                delay(60_000L)
                return null
            }

            override fun lastKnownFixes(): List<SosLocationCandidate> = listOf(stale)
        }
        val fix = resolveSosLocation(hanging, nowMs, timeoutMillis = 5_000L)
        assertNull(fix)
        assertFalse(
            formatSosLocationClause(null, nowMs, defaultSosSmsCopy()).contains("maps.google.com"),
        )
    }

    @Test
    fun readingExactlyAtAgeBoundaryIsUsable() {
        val atBoundary = candidate(ageMs = maxAge, accuracyM = 20f)
        assertNotNull(selectSosLocation(listOf(atBoundary), nowMs))
    }

    private fun candidate(
        ageMs: Long,
        accuracyM: Float,
        lat: Double = 40.7128,
        lng: Double = -74.0060,
    ) = SosLocationCandidate(
        latitude = lat,
        longitude = lng,
        accuracyMeters = accuracyM,
        timeMillis = nowMs - ageMs,
        hasAccuracy = true,
    )
}
