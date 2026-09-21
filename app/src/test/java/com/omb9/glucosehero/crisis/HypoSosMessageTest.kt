package com.omb9.glucosehero.crisis

import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.util.AppJson
import com.omb9.glucosehero.util.Formatters
import java.util.Locale
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HypoSosMessageTest {

    private val nowMs = 1_700_000_000_000L
    private val copy = defaultSosSmsCopy()
    private val locale = Locale.US
    private val fix = SosLocationFix(40.7128, -74.0060, 12f, nowMs - 2L * 60_000L)

    @Test
    fun mgdlProfileUsesMgdlValueAndLabel() {
        val body = message(unit = GlucoseUnit.MGDL, name = "Alex")
        val expectedGlucose = Formatters.glucose(40.0, GlucoseUnit.MGDL)
        assertTrue(body.contains("$expectedGlucose ${GlucoseUnit.MGDL.label}"))
        assertFalse(body.contains(GlucoseUnit.MMOL.label))
        assertFalse(body.contains("toInt"))
    }

    @Test
    fun mmolProfileUsesMmolValueAndLabel() {
        val body = message(unit = GlucoseUnit.MMOL, name = "Alex")
        val expectedGlucose = Formatters.glucose(40.0, GlucoseUnit.MMOL)
        assertTrue(body.contains("$expectedGlucose ${GlucoseUnit.MMOL.label}"))
        assertFalse(body.contains("mg/dL"))
        assertEquals("2.2", expectedGlucose)
    }

    @Test
    fun messageUsesStringResourcesNotHardcodedEnglishInComposer() {
        val body = message(unit = GlucoseUnit.MGDL, name = "Alex")
        assertTrue(body.startsWith("GlucoseHero SOS:"))
        assertTrue(body.contains(copy.body.substringBefore("%1\$s")))
        assertTrue(body.contains("Automated alert from GlucoseHero"))
        assertTrue(body.contains("Call them, and call emergency services if no answer"))
        assertTrue(body.contains(copy.trendFalling))
        val managerSource = java.io.File("src/main/java/com/omb9/glucosehero/crisis/HypoSosManager.kt")
            .takeIf { it.isFile }
            ?: java.io.File("app/src/main/java/com/omb9/glucosehero/crisis/HypoSosManager.kt")
        val code = managerSource.readText().lineSequence()
            .filterNot { line ->
                val trimmed = line.trimStart()
                trimmed.startsWith("*") || trimmed.startsWith("/*") || trimmed.startsWith("//")
            }
            .joinToString("\n")
        assertFalse(code.contains("\"mg/dL\""))
        assertFalse(code.contains("location unavailable"))
        assertFalse(code.contains("falling fast"))
        assertFalse(code.contains("severe low glucose"))
        assertFalse(code.contains(".toInt()"))
    }

    @Test
    fun nameFallbackWhenProfileNameBlank() {
        val body = message(unit = GlucoseUnit.MGDL, name = "  ")
        assertTrue(body.contains(copy.nameFallback))
        assertTrue(body.startsWith("GlucoseHero SOS: ${copy.nameFallback} "))
    }

    @Test
    fun locationUnavailableWhenFixIsNull() {
        val body = message(unit = GlucoseUnit.MGDL, name = "Alex", location = null)
        assertTrue(body.contains(copy.locationUnavailable))
        assertFalse(body.contains("maps.google.com"))
    }

    @Test
    fun locationAgeStringWhenFixPresent() {
        val body = message(unit = GlucoseUnit.MGDL, name = "Alex", location = fix)
        val age = formatSosLocationAge(2L * 60_000L, copy, locale)
        assertEquals("2 min ago", age)
        assertTrue(body.contains("maps.google.com"))
        assertTrue(body.contains(age))
        assertFalse(body.contains(copy.locationUnavailable))
    }

    @Test
    fun justNowWhenFixYoungerThanOneMinute() {
        val young = fix.copy(timeMillis = nowMs - 15_000L)
        val clause = formatSosLocationClause(young, nowMs, copy, locale)
        assertTrue(clause.contains(copy.ageJustNow))
        assertFalse(clause.contains("min ago"))
    }

    @Test
    fun oldShapePendingJsonStillDecodes() {
        val json =
            """{"startedAtMillis":1,"timeoutAtMillis":2,"glucoseMgdl":40.0,""" +
                """"velocityMgdlPerMin":-1.0,"trendLabel":"falling"}"""
        val pending = AppJson.decodeFromString<HypoSosPending>(json)
        assertEquals(40.0, pending.glucoseMgdl, 0.0)
        assertEquals("falling", pending.trendLabel)
        val extra =
            """{"startedAtMillis":1,"timeoutAtMillis":2,"glucoseMgdl":40.0,""" +
                """"velocityMgdlPerMin":-1.0,"trendLabel":"rising","unknownFuture":true}"""
        val decoded = AppJson.decodeFromString<HypoSosPending>(extra)
        assertEquals("rising", decoded.trendLabel)
    }

    @Test
    fun smsSegmentCountShortAndLongName() {
        val shortBody = message(unit = GlucoseUnit.MGDL, name = "Alex")
        val longBody = message(
            unit = GlucoseUnit.MGDL,
            name = "Alexandria Catherine Montgomery-Bond",
        )
        val shortSegments = estimateSosSmsSegmentCount(shortBody)
        val longSegments = estimateSosSmsSegmentCount(longBody)
        assertEquals(2, shortSegments)
        assertEquals(2, longSegments)
        assertTrue(shortBody.length > 160)
        assertTrue(longBody.length > shortBody.length)
        println("SOS SMS segments short-name=$shortSegments (${shortBody.length} chars)")
        println("SOS SMS segments long-name=$longSegments (${longBody.length} chars)")
        println("short body: $shortBody")
        println("long body: $longBody")
    }

    private fun message(
        unit: GlucoseUnit,
        name: String?,
        location: SosLocationFix? = fix,
    ): String = formatSosMessage(
        glucoseMgdl = 40.0,
        velocityMgdlPerMin = -0.4,
        location = location,
        unit = unit,
        patientName = name,
        nowMillis = nowMs,
        copy = copy,
        locale = locale,
    )
}
