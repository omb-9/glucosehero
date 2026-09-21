package com.omb9.glucosehero.crisis

import android.content.Context
import com.omb9.glucosehero.R
import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.util.Formatters
import java.util.Locale

/**
 * Stable SOS trend keys persisted on [HypoSosPending.trendLabel]. Values match
 * the English labels stored by older builds so JSON still decodes.
 */
enum class SosTrendKey(val stored: String) {
    FALLING_FAST("falling fast"),
    FALLING("falling"),
    RISING("rising"),
    STEADY("steady"),
    ;

    companion object {
        fun fromVelocity(velocityMgdlPerMin: Double): SosTrendKey = when {
            velocityMgdlPerMin < -0.5 -> FALLING_FAST
            velocityMgdlPerMin < -0.15 -> FALLING
            velocityMgdlPerMin > 0.15 -> RISING
            else -> STEADY
        }

        fun fromStored(label: String): SosTrendKey =
            entries.firstOrNull { it.stored == label } ?: STEADY
    }
}

/**
 * Localized SMS templates. Production loads these from [R.string]; tests pass
 * the default-locale copies so JVM tests do not need Resources.
 */
data class SosSmsCopy(
    val body: String,
    val nameFallback: String,
    val trendFallingFast: String,
    val trendFalling: String,
    val trendRising: String,
    val trendSteady: String,
    val locationUnavailable: String,
    val locationWithAge: String,
    val ageMinutes: String,
    val ageJustNow: String,
) {
    fun trendText(key: SosTrendKey): String = when (key) {
        SosTrendKey.FALLING_FAST -> trendFallingFast
        SosTrendKey.FALLING -> trendFalling
        SosTrendKey.RISING -> trendRising
        SosTrendKey.STEADY -> trendSteady
    }

    companion object {
        fun fromResources(context: Context): SosSmsCopy = SosSmsCopy(
            body = context.getString(R.string.hypo_sos_sms),
            nameFallback = context.getString(R.string.hypo_sos_sms_name_fallback),
            trendFallingFast = context.getString(R.string.hypo_sos_trend_falling_fast),
            trendFalling = context.getString(R.string.hypo_sos_trend_falling),
            trendRising = context.getString(R.string.hypo_sos_trend_rising),
            trendSteady = context.getString(R.string.hypo_sos_trend_steady),
            locationUnavailable = context.getString(R.string.hypo_sos_location_unavailable),
            locationWithAge = context.getString(R.string.hypo_sos_location_with_age),
            ageMinutes = context.getString(R.string.hypo_sos_location_age_minutes),
            ageJustNow = context.getString(R.string.hypo_sos_location_age_just_now),
        )
    }
}

internal fun sosMapsUrl(location: SosLocationFix): String =
    "https://maps.google.com/?q=${location.latitude},${location.longitude}"

internal fun formatSosLocationAge(
    ageMillis: Long,
    copy: SosSmsCopy,
    locale: Locale,
): String {
    val minutes = ageMillis.coerceAtLeast(0L) / 60_000L
    return if (minutes <= 0L) {
        copy.ageJustNow
    } else {
        String.format(locale, copy.ageMinutes, minutes.toInt())
    }
}

internal fun formatSosLocationClause(
    location: SosLocationFix?,
    nowMillis: Long,
    copy: SosSmsCopy,
    locale: Locale = Locale.getDefault(),
): String {
    if (location == null) return copy.locationUnavailable
    val age = formatSosLocationAge(location.ageMillis(nowMillis), copy, locale)
    return String.format(locale, copy.locationWithAge, sosMapsUrl(location), age)
}

/**
 * Caregiver SOS SMS. Glucose is formatted with [Formatters.glucose] in the
 * stored unit; [GlucoseUnit.label] is appended. Name, trend, automated-alert
 * copy, and location age come from [copy] (string resources). Does not
 * recommend insulin.
 */
internal fun formatSosMessage(
    glucoseMgdl: Double,
    velocityMgdlPerMin: Double,
    location: SosLocationFix?,
    unit: GlucoseUnit,
    patientName: String?,
    nowMillis: Long,
    copy: SosSmsCopy,
    locale: Locale = Locale.getDefault(),
): String {
    val name = patientName?.trim().orEmpty().ifEmpty { copy.nameFallback }
    val glucose = Formatters.glucose(glucoseMgdl, unit)
    val trend = copy.trendText(SosTrendKey.fromVelocity(velocityMgdlPerMin))
    val locationText = formatSosLocationClause(location, nowMillis, copy, locale)
    return String.format(
        locale,
        copy.body,
        name,
        glucose,
        unit.label,
        trend,
        locationText,
    )
}

/**
 * GSM-7 / UCS-2 segment count matching the 3GPP limits
 * [android.telephony.SmsManager.divideMessage] uses. JVM unit tests cannot
 * call SmsManager; this is the documented measurement path.
 */
internal fun estimateSosSmsSegmentCount(body: String): Int {
    val gsm7 = body.all { it in GSM7_CHARS }
    val singleLimit = if (gsm7) 160 else 70
    val concatLimit = if (gsm7) 153 else 67
    if (body.length <= singleLimit) return 1
    return (body.length + concatLimit - 1) / concatLimit
}

private val GSM7_CHARS: Set<Char> = buildSet {
    addAll(" @£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ".toList())
    addAll(" !\"#¤%&'()*+,-./0123456789:;<=>?".toList())
    addAll("¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§".toList())
    addAll("¿abcdefghijklmnopqrstuvwxyzäöñüà".toList())
    addAll("^{}\\[~]|€".toList())
}
