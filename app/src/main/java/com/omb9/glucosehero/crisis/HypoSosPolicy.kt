package com.omb9.glucosehero.crisis

/**
 * How the caregiver SOS text leaves the phone when the countdown ends.
 *
 * [AUTO_SEND]: the build includes SEND_SMS (Gradle property
 * `glucosehero.smsSos=true`) and the user granted it, so
 * [HypoSosSmsSender] sends over the radio with no user action.
 *
 * [COMPOSER]: the system SMS composer opens with every caregiver and the
 * SOS text prefilled. Nothing is sent until someone presses send.
 */
enum class SmsDispatchMode {
    AUTO_SEND,
    COMPOSER,
}

/**
 * Pure decisions for the hypo SOS flow, kept free of Android types so they
 * can be unit tested on the JVM.
 */
internal object HypoSosPolicy {

    /** API 31 (Android 12), where AlarmManager.canScheduleExactAlarms() appears. */
    const val API_EXACT_ALARM_CHECK: Int = 31

    /** API 34 (Android 14), where NotificationManager.canUseFullScreenIntent() appears. */
    const val API_FULL_SCREEN_INTENT_CHECK: Int = 34

    fun smsDispatchMode(autoSendBuilt: Boolean, hasSmsPermission: Boolean): SmsDispatchMode =
        if (autoSendBuilt && hasSmsPermission) SmsDispatchMode.AUTO_SEND else SmsDispatchMode.COMPOSER

    /**
     * True when the SEND_SMS runtime permission should be part of the SOS
     * permission request. Builds without the smsSos overlay do not declare
     * SEND_SMS, so asking for it would only show a dead dialog.
     */
    fun shouldRequestSmsPermission(autoSendBuilt: Boolean): Boolean = autoSendBuilt

    /** Keeps only digits and plus signs, as SmsManager and smsto: URIs expect. */
    fun normalizePhone(phone: String): String = phone.filter { it.isDigit() || it == '+' }

    /**
     * `smsto:` URI string for [android.content.Intent.ACTION_SENDTO] with
     * every caregiver number, comma separated. Blank and duplicate numbers are
     * dropped. Returns null when no usable number is left.
     */
    fun smsComposerUri(phones: List<String>): String? {
        val recipients = phones
            .map(::normalizePhone)
            .filter { it.isNotBlank() }
            .distinct()
        if (recipients.isEmpty()) return null
        return "smsto:" + recipients.joinToString(",")
    }

    /**
     * Exact alarms need no check below API 31. From API 31 the caller passes
     * AlarmManager.canScheduleExactAlarms(); when that is false the timeout
     * falls back to inexact setAndAllowWhileIdle.
     */
    fun useExactAlarm(sdkInt: Int, canScheduleExactAlarms: Boolean): Boolean =
        sdkInt < API_EXACT_ALARM_CHECK || canScheduleExactAlarms

    /**
     * Below API 34 USE_FULL_SCREEN_INTENT is granted at install. From API 34
     * the caller passes NotificationManager.canUseFullScreenIntent(); when
     * that is false the prompt stays a high priority heads-up notification.
     */
    fun shouldSetFullScreenIntent(sdkInt: Int, canUseFullScreenIntent: Boolean): Boolean =
        sdkInt < API_FULL_SCREEN_INTENT_CHECK || canUseFullScreenIntent
}
