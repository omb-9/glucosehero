package com.omb9.glucosehero.crisis

/**
 * Honest SOS dispatch helpers. Kept pure so JVM tests can cover the
 * background-handoff lie, sentIntent timeout, and cooldown suppression
 * without Android or mockk.
 */

internal enum class SosDispatchNotifKind {
    SUCCESS,
    HANDOFF,
    FAILURE,
}

/**
 * Without [android.Manifest.permission.SEND_SMS], the only path is opening
 * the user's messaging app. That launch is skipped unless the process is
 * at least STARTED; otherwise Android 10+ drops it without throwing.
 */
internal fun dispatchWithoutSmsPermission(
    processStarted: Boolean,
    launchMessagingApp: () -> Boolean,
): SmsSendStatus {
    if (!processStarted) return SmsSendStatus.NOT_DELIVERABLE
    return if (launchMessagingApp()) {
        SmsSendStatus.HANDED_TO_MESSAGING_APP
    } else {
        SmsSendStatus.FAILED
    }
}

/**
 * Multipart sentIntent wait: a null list means [kotlinx.coroutines.withTimeoutOrNull]
 * elapsed and no codes arrived. That is failure, not success.
 */
internal fun statusFromMultipartWait(codes: List<Int>?): SmsSendStatus =
    if (codes == null) SmsSendStatus.FAILED else HypoSosSmsResult.combinePartCodes(codes)

/**
 * If [nowMillis] is still inside the cooldown that started at [lastSentMillis],
 * returns the earliest next-send time and invokes [notify]. Returns true when
 * dispatch must stop (the notifier was called).
 */
internal fun notifyCooldownIfSuppressed(
    nowMillis: Long,
    lastSentMillis: Long?,
    cooldownMillis: Long,
    notify: (nextAllowedAtMillis: Long) -> Unit,
): Boolean {
    val last = lastSentMillis ?: 0L
    if (nowMillis - last >= cooldownMillis) return false
    notify(last + cooldownMillis)
    return true
}

internal fun dispatchNotificationKind(
    results: List<RecipientSmsResult>,
): SosDispatchNotifKind {
    if (results.isEmpty()) return SosDispatchNotifKind.FAILURE
    val statuses = results.map { it.status }
    if (statuses.any { it.isDeliveryFailure() }) return SosDispatchNotifKind.FAILURE
    if (statuses.all { it == SmsSendStatus.SENT }) return SosDispatchNotifKind.SUCCESS
    return SosDispatchNotifKind.HANDOFF
}

internal fun lastAttemptFromDispatch(
    nowMillis: Long,
    results: List<RecipientSmsResult>,
): SosLastAttempt = SosLastAttempt(
    atMillis = nowMillis,
    kind = lastAttemptKind(results).stored,
)

internal fun lastAttemptKind(results: List<RecipientSmsResult>): SosLastAttemptKind {
    if (results.isEmpty()) return SosLastAttemptKind.NO_CONTACTS
    val statuses = results.map { it.status }.toSet()
    if (statuses.size == 1) {
        return when (statuses.first()) {
            SmsSendStatus.SENT -> SosLastAttemptKind.SENT
            SmsSendStatus.HANDED_TO_MESSAGING_APP -> SosLastAttemptKind.HANDED_OFF
            SmsSendStatus.NOT_DELIVERABLE -> SosLastAttemptKind.NOT_DELIVERABLE
            SmsSendStatus.NO_SERVICE -> SosLastAttemptKind.NO_SERVICE
            SmsSendStatus.RADIO_OFF -> SosLastAttemptKind.RADIO_OFF
            SmsSendStatus.FAILED -> SosLastAttemptKind.FAILED
        }
    }
    return SosLastAttemptKind.MIXED
}

private fun SmsSendStatus.isDeliveryFailure(): Boolean = when (this) {
    SmsSendStatus.FAILED,
    SmsSendStatus.NOT_DELIVERABLE,
    SmsSendStatus.NO_SERVICE,
    SmsSendStatus.RADIO_OFF,
    -> true
    SmsSendStatus.SENT,
    SmsSendStatus.HANDED_TO_MESSAGING_APP,
    -> false
}
