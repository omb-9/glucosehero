package com.omb9.glucosehero.crisis

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class CaregiverContact(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String,
)

@Serializable
data class HypoSosPending(
    val startedAtMillis: Long,
    val timeoutAtMillis: Long,
    val glucoseMgdl: Double,
    val velocityMgdlPerMin: Double,
    /**
     * Stable stored key: `falling fast`, `falling`, `rising`, or `steady`.
     * English values are kept so JSON from older builds still decodes.
     * Caregiver SMS resolves this via string resources from velocity.
     */
    val trendLabel: String,
)

data class GlucoseTrendSnapshot(
    val glucoseMgdl: Double,
    val timestampMillis: Long,
    val velocityMgdlPerMin: Double,
)

/**
 * Caregiver SOS location after age and accuracy filters. Not persisted on
 * [HypoSosPending]; composed at dispatch so Task 3 can print age without a
 * datastore upgrade path.
 */
data class SosLocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timeMillis: Long,
) {
    fun ageMillis(nowMillis: Long): Long = nowMillis - timeMillis
}

/**
 * Raw platform candidate before SOS age/accuracy filters. Android types stay
 * in [AndroidSosLocationSource]; tests construct this directly.
 */
data class SosLocationCandidate(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timeMillis: Long,
    val hasAccuracy: Boolean,
)
