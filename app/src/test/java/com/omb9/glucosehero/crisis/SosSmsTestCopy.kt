package com.omb9.glucosehero.crisis

import java.io.File

internal fun defaultSosSmsCopy(): SosSmsCopy {
    val strings = loadDefaultStringResources()
    return SosSmsCopy(
        body = strings.getValue("hypo_sos_sms"),
        nameFallback = strings.getValue("hypo_sos_sms_name_fallback"),
        trendFallingFast = strings.getValue("hypo_sos_trend_falling_fast"),
        trendFalling = strings.getValue("hypo_sos_trend_falling"),
        trendRising = strings.getValue("hypo_sos_trend_rising"),
        trendSteady = strings.getValue("hypo_sos_trend_steady"),
        locationUnavailable = strings.getValue("hypo_sos_location_unavailable"),
        locationWithAge = strings.getValue("hypo_sos_location_with_age"),
        ageMinutes = strings.getValue("hypo_sos_location_age_minutes"),
        ageJustNow = strings.getValue("hypo_sos_location_age_just_now"),
    )
}

private fun loadDefaultStringResources(): Map<String, String> {
    val file = listOf(
        File("src/main/res/values/strings.xml"),
        File("app/src/main/res/values/strings.xml"),
    ).first { it.isFile }
    val xml = file.readText()
    val regex = """<string name="([^"]+)">([\s\S]*?)</string>""".toRegex()
    return regex.findAll(xml).associate { match ->
        val name = match.groupValues[1]
        val raw = match.groupValues[2]
            .replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
        name to raw
    }
}
