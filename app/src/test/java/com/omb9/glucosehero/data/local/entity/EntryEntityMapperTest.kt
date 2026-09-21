package com.omb9.glucosehero.data.local.entity

import com.omb9.glucosehero.domain.model.ActivityIntensity
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.LogEvent
import com.omb9.glucosehero.domain.model.MealContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Field-by-field mapper contract for [EntryEntity] ↔ [LogEvent]. A single
 * `assertEquals(entity, roundTripped)` would keep passing if a new column were
 * added to only one side; asserting each column fails loudly instead.
 */
class EntryEntityMapperTest {

    @Test
    fun toDomain_and_toEntity_roundTripEveryColumn() {
        val entity = EntryEntity(
            id = 42L,
            timestamp = 1_700_000_000_000L,
            glucoseMgdl = 118.5,
            mealContext = MealContext.AFTER_MEAL,
            insulinBasalUnits = 8.0,
            insulinBolusUnits = 2.5,
            carbsGrams = 45,
            proteinGrams = 12,
            fatGrams = 8,
            mealDescription = "oats",
            exerciseMinutes = 30,
            exerciseIntensity = ActivityIntensity.INTENSE,
            note = "walk",
            source = EntrySource.HEALTH_CONNECT,
            hcRecordId = "hc-record-9",
            endTime = 1_700_000_360_000L,
            foodId = 7L,
            uuid = "stable-uuid-42",
            moodScore = 4,
            moodLabel = "ok",
            medicationName = "Metformin",
            medicationDose = "500 mg",
            feelingSick = true,
        )

        val domain = entity.toDomain()
        assertEquals(entity.id, domain.id)
        assertEquals(entity.timestamp, domain.timestamp)
        assertEquals(entity.glucoseMgdl, domain.glucoseMgdl)
        assertEquals(entity.mealContext, domain.mealContext)
        assertEquals(entity.insulinBasalUnits, domain.insulinBasalUnits)
        assertEquals(entity.insulinBolusUnits, domain.insulinBolusUnits)
        assertEquals(entity.carbsGrams, domain.carbsGrams)
        assertEquals(entity.proteinGrams, domain.proteinGrams)
        assertEquals(entity.fatGrams, domain.fatGrams)
        assertEquals(entity.mealDescription, domain.mealDescription)
        assertEquals(entity.exerciseMinutes, domain.exerciseMinutes)
        assertEquals(entity.exerciseIntensity, domain.exerciseIntensity)
        assertEquals(entity.note, domain.note)
        assertEquals(entity.source, domain.source)
        assertEquals(entity.hcRecordId, domain.hcRecordId)
        assertEquals(entity.endTime, domain.endTime)
        assertEquals(entity.foodId, domain.foodId)
        assertEquals(entity.uuid, domain.uuid)
        assertEquals(entity.moodScore, domain.moodScore)
        assertEquals(entity.moodLabel, domain.moodLabel)
        assertEquals(entity.medicationName, domain.medicationName)
        assertEquals(entity.medicationDose, domain.medicationDose)
        assertEquals(entity.feelingSick, domain.feelingSick)

        val roundTripped = domain.toEntity()
        assertEquals(entity.id, roundTripped.id)
        assertEquals(entity.timestamp, roundTripped.timestamp)
        assertEquals(entity.glucoseMgdl, roundTripped.glucoseMgdl)
        assertEquals(entity.mealContext, roundTripped.mealContext)
        assertEquals(entity.insulinBasalUnits, roundTripped.insulinBasalUnits)
        assertEquals(entity.insulinBolusUnits, roundTripped.insulinBolusUnits)
        assertEquals(entity.carbsGrams, roundTripped.carbsGrams)
        assertEquals(entity.proteinGrams, roundTripped.proteinGrams)
        assertEquals(entity.fatGrams, roundTripped.fatGrams)
        assertEquals(entity.mealDescription, roundTripped.mealDescription)
        assertEquals(entity.exerciseMinutes, roundTripped.exerciseMinutes)
        assertEquals(entity.exerciseIntensity, roundTripped.exerciseIntensity)
        assertEquals(entity.note, roundTripped.note)
        assertEquals(entity.source, roundTripped.source)
        assertEquals(entity.hcRecordId, roundTripped.hcRecordId)
        assertEquals(entity.endTime, roundTripped.endTime)
        assertEquals(entity.foodId, roundTripped.foodId)
        assertEquals(entity.uuid, roundTripped.uuid)
        assertEquals(entity.moodScore, roundTripped.moodScore)
        assertEquals(entity.moodLabel, roundTripped.moodLabel)
        assertEquals(entity.medicationName, roundTripped.medicationName)
        assertEquals(entity.medicationDose, roundTripped.medicationDose)
        assertEquals(entity.feelingSick, roundTripped.feelingSick)
    }

    @Test
    fun toEntity_reusesUuidSoASecondInsertOfTheSameEventWouldCollide() {
        val event = LogEvent(
            timestamp = 1_000L,
            note = "once",
            uuid = "fixed-uuid",
        )
        val first = event.toEntity()
        val second = event.toEntity()
        assertEquals("fixed-uuid", first.uuid)
        assertEquals(first.uuid, second.uuid)
    }

    @Test
    fun toEntity_preservesHealthConnectSourceForWriteEntryShortCircuit() {
        val event = LogEvent(
            timestamp = 1_000L,
            glucoseMgdl = 110.0,
            source = EntrySource.HEALTH_CONNECT,
            hcRecordId = "hc-1",
            uuid = "uuid-hc-1",
        )
        val entity = event.toEntity()
        assertEquals(EntrySource.HEALTH_CONNECT, entity.source)
        assertEquals("hc-1", entity.hcRecordId)
        assertEquals("uuid-hc-1", entity.uuid)
    }

    @Test
    fun defaultUuidMakesStructurallySimilarLogEventsUnequal() {
        val a = LogEvent(timestamp = 1L, glucoseMgdl = 100.0)
        val b = LogEvent(timestamp = 1L, glucoseMgdl = 100.0)
        assertNotEquals(a.uuid, b.uuid)
        assertNotEquals(a, b)
        assertTrue(a.uuid.isNotBlank())
        assertTrue(b.uuid.isNotBlank())
    }
}
