package com.omb9.glucosehero.domain.model

import java.util.UUID

/**
 * A single metric slot an event can carry. Used to derive presence-based UI
 * affordances (status dots, multi-metric subtitles) without a stored `type`
 * discriminator — "what did this event log" is always answered by which
 * columns are non-null, never by a denormalised label that could contradict
 * them.
 */
enum class Metric { GLUCOSE, INSULIN, CARBS, MEDICATION, EXERCISE, NOTE, MOOD }

/**
 * A single logged moment that can carry any combination of glucose, insulin,
 * carbs, exercise and a note under one timestamp. Replaces the old one-
 * category-per-save [Entry]/[EntryDetails] pair: EntryType survives only as a
 * UI-facing enum (category icon selection), never as a persisted column.
 *
 * [glucoseMgdl] is always stored canonically in mg/dL regardless of the
 * display unit, so SQL aggregates (AVG/MIN/MAX, time-in-range) never need
 * conversion.
 *
 * [uuid], [hcRecordId], [endTime], and [source] are system-owned identity
 * columns. User-facing editors must not invent new values for them on save;
 * [com.omb9.glucosehero.data.repository.EntryRepositoryImpl.update] copies
 * them from the stored row. [uuid] defaults to a fresh random value so a
 * newly constructed insert has a stable backup-merge identity; two
 * [LogEvent] instances with identical user-facing fields are therefore not
 * equal unless they share that uuid.
 */
data class LogEvent(
    val id: Long = 0L,
    val timestamp: Long,
    val glucoseMgdl: Double? = null,
    val mealContext: MealContext? = null,
    val insulinBasalUnits: Double? = null,
    val insulinBolusUnits: Double? = null,
    val carbsGrams: Int? = null,
    val proteinGrams: Int? = null,
    val fatGrams: Int? = null,
    val mealDescription: String? = null,
    val exerciseMinutes: Int? = null,
    val exerciseIntensity: ActivityIntensity? = null,
    val note: String? = null,
    val moodScore: Int? = null,
    val moodLabel: String? = null,
    val medicationName: String? = null,
    val medicationDose: String? = null,
    /**
     * Entry-level flag, not medication-only. `null` means not recorded,
     * `false` means explicitly not sick, `true` means feeling sick.
     */
    val feelingSick: Boolean? = null,
    /** Saved-food library row this meal was picked from, if any. */
    val foodId: Long? = null,
    val source: EntrySource = EntrySource.MANUAL,
    /**
     * Stable identity for backup MERGE ([com.omb9.glucosehero.data.local.db.EntryDao.insertIgnoreAll]).
     * Minted once per event; must not change on edit.
     */
    val uuid: String = UUID.randomUUID().toString(),
    /**
     * Health Connect record id when this row was imported. Null for locally
     * authored events. Required so re-imports stay idempotent and HC
     * deletions can find the row.
     */
    val hcRecordId: String? = null,
    /**
     * End of a Health Connect interval (sleep/cycle). Null for instant events.
     * Windowed analytics select on this column being non-null.
     */
    val endTime: Long? = null,
) {
    val isEmpty: Boolean
        get() = glucoseMgdl == null && insulinBasalUnits == null && insulinBolusUnits == null &&
            carbsGrams == null && proteinGrams == null && fatGrams == null &&
            exerciseMinutes == null && mealDescription.isNullOrBlank() && note.isNullOrBlank() &&
            moodScore == null && medicationName.isNullOrBlank()

    /** Which metric slots this event actually carries data for. */
    val presentMetrics: Set<Metric>
        get() = buildSet {
            if (glucoseMgdl != null) add(Metric.GLUCOSE)
            if (insulinBasalUnits != null || insulinBolusUnits != null) add(Metric.INSULIN)
            if (carbsGrams != null || proteinGrams != null || fatGrams != null ||
                !mealDescription.isNullOrBlank()
            ) add(Metric.CARBS)
            if (!medicationName.isNullOrBlank()) add(Metric.MEDICATION)
            if (exerciseMinutes != null) add(Metric.EXERCISE)
            if (!note.isNullOrBlank()) add(Metric.NOTE)
            if (moodScore != null) add(Metric.MOOD)
        }
}
