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
    val trendLabel: String,
)

data class GlucoseTrendSnapshot(
    val glucoseMgdl: Double,
    val timestampMillis: Long,
    val velocityMgdlPerMin: Double,
)

/**
 * Last caregiver-SOS outcome, stored separately from [HypoSosPending] so a
 * finished or suppressed attempt remains visible on the Emergency SOS screen
 * after pending state is cleared. [kind] is a [SosLastAttemptKind] stored
 * value; unknown keys must still decode.
 */
@Serializable
data class SosLastAttempt(
    val atMillis: Long,
    val kind: String,
    val nextAllowedAtMillis: Long? = null,
    val recipients: List<SosAttemptRecipient> = emptyList(),
)

@Serializable
data class SosAttemptRecipient(
    val label: String,
    val status: String,
)

enum class SosLastAttemptKind(val stored: String) {
    SENT("sent"),
    HANDED_OFF("handed_off"),
    FAILED("failed"),
    SUPPRESSED("suppressed"),
    NO_SERVICE("no_service"),
    RADIO_OFF("radio_off"),
    NO_CONTACTS("no_contacts"),
    MIXED("mixed"),
}
