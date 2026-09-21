package com.omb9.glucosehero.util

/**
 * On-device crisis helpers: journal-text matching plus severe hypoglycemia.
 *
 * Journal matching is a pure Kotlin keyword/phrase check (no Android imports,
 * no network). Chat composer text is gated the same way before any provider
 * call. When journal text is wired into `buildSystemPrompt` (recent-entry
 * notes are), this check MUST run first: a matching journal must never be
 * sent to the AI. Omit the matching free-text field rather than forwarding it.
 *
 * Severe hypo uses the ADA Level 2 threshold of 54 mg/dL. SOS dispatch lives
 * in `com.omb9.glucosehero.crisis`; this object classifies readings and holds
 * the SOS freshness, timeout, and location-filter constants used to decide
 * whether to arm and which map link (if any) to send.
 */
object CrisisDetector {

    /** ADA Level 2 hypoglycemia, canonical mg/dL. */
    const val SEVERE_HYPO_MGDL: Double = 54.0

    /** Recovery threshold used to auto-cancel a pending SOS, canonical mg/dL. */
    const val HYPO_RECOVERY_MGDL: Double = 70.0

    /**
     * Newest glucose row must be no older than this to *arm* a caregiver SOS.
     * Inclusive: age equal to this value is still fresh. Recovery cancel is
     * not gated by this window.
     */
    const val SOS_READING_MAX_AGE_MILLIS: Long = 15L * 60_000L

    /** Default caregiver-dispatch timeout if the user does not dismiss. */
    const val DEFAULT_SOS_TIMEOUT_MINUTES: Int = 5

    const val MIN_SOS_TIMEOUT_MINUTES: Int = 5
    const val MAX_SOS_TIMEOUT_MINUTES: Int = 10

    /**
     * Last-known SOS location older than this is rejected. Inclusive: age
     * equal to this value is still usable. A wrong maps pin is worse than
     * sending "location unavailable".
     */
    const val SOS_LOCATION_MAX_AGE_MILLIS: Long = 5L * 60_000L

    /**
     * Horizontal accuracy worse than this is treated as cell-tower-only and
     * useless for finding a person. Inclusive: accuracy equal to 2000 m is
     * still accepted.
     */
    const val SOS_LOCATION_MAX_ACCURACY_METERS: Float = 2000f

    /**
     * Fresh-fix wait during caregiver dispatch, not during the countdown.
     * Must stay below [MIN_SOS_TIMEOUT_MINUTES] (5 minutes) so this delay
     * cannot eat the dismiss window. 20 seconds is the suggested budget.
     */
    const val SOS_LOCATION_FIX_TIMEOUT_MILLIS: Long = 20_000L

    private val phrases = listOf(
        "kill myself",
        "want to die",
        "don't want to live",
        "end my life",
        "suicide",
        "suicidal",
        "hurt myself",
        "harm myself",
        "self harm",
        "self-harm",
    )

    fun isCrisis(journal: String?): Boolean {
        if (journal.isNullOrBlank()) return false
        val text = journal.lowercase()
        return phrases.any { text.contains(it) }
    }

    /** True when [glucoseMgdl] is a confirmed Level 2 low. Null readings are not crises. */
    fun isSevereHypoglycemia(glucoseMgdl: Double?): Boolean {
        if (glucoseMgdl == null) return false
        if (!glucoseMgdl.isFinite()) return false
        return glucoseMgdl < SEVERE_HYPO_MGDL
    }

    fun isHypoRecovered(glucoseMgdl: Double?): Boolean {
        if (glucoseMgdl == null) return false
        if (!glucoseMgdl.isFinite()) return false
        return glucoseMgdl >= HYPO_RECOVERY_MGDL
    }

    /**
     * True when [nowMillis] minus [readingTimestampMillis] is at most
     * [SOS_READING_MAX_AGE_MILLIS] (inclusive at the boundary).
     */
    fun isSosReadingFresh(readingTimestampMillis: Long, nowMillis: Long): Boolean =
        nowMillis - readingTimestampMillis <= SOS_READING_MAX_AGE_MILLIS

    /**
     * True when [nowMillis] minus [fixTimeMillis] is at most
     * [SOS_LOCATION_MAX_AGE_MILLIS] (inclusive at the boundary).
     */
    fun isSosLocationFresh(fixTimeMillis: Long, nowMillis: Long): Boolean =
        nowMillis - fixTimeMillis <= SOS_LOCATION_MAX_AGE_MILLIS

    /**
     * True when reported horizontal accuracy is finite, non-negative, and at
     * most [SOS_LOCATION_MAX_ACCURACY_METERS] (inclusive at 2 km).
     */
    fun isSosLocationAccurateEnough(accuracyMeters: Float): Boolean =
        accuracyMeters.isFinite() &&
            accuracyMeters >= 0f &&
            accuracyMeters <= SOS_LOCATION_MAX_ACCURACY_METERS

    fun clampSosTimeoutMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_SOS_TIMEOUT_MINUTES, MAX_SOS_TIMEOUT_MINUTES)
}
