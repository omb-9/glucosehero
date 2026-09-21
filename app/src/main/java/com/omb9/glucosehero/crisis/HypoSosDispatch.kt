package com.omb9.glucosehero.crisis

/**
 * Cooldown gate, last-attempt persistence, and SMS send orchestration for
 * caregiver SOS. [HypoSosManager] calls [dispatchLocked] inside the existing
 * SOS mutex. [HypoSosNotifier] is invoked by the manager *after* the lock,
 * matching [HypoSosManager.dismissPrompt], because posting a notification
 * is binder IPC.
 *
 * Automatic timeout uses [bypassCooldown] false. The suppression
 * notification's Send anyway action uses true so a human can still reach
 * caregivers during the 15-minute anti-spam window.
 */
internal sealed class HypoSosDispatchOutcome {
    data class Suppressed(val nextAllowedAtMillis: Long) : HypoSosDispatchOutcome()
    data class Completed(val results: List<RecipientSmsResult>) : HypoSosDispatchOutcome()
}

internal interface HypoSosDispatchStore {
    suspend fun lastSentMillis(): Long?
    suspend fun setLastSentMillis(millis: Long)
    suspend fun livePending(): HypoSosPending?
    suspend fun setLivePending(pending: HypoSosPending?)
    suspend fun manualPending(): HypoSosPending?
    suspend fun setManualPending(pending: HypoSosPending?)
    suspend fun setLastAttempt(attempt: SosLastAttempt)
}

internal class HypoSosDispatchController(
    private val store: HypoSosDispatchStore,
    private val send: suspend (HypoSosPending) -> List<RecipientSmsResult>,
    private val nowMillis: () -> Long,
    private val cooldownMillis: Long = HypoSosManager.DISPATCH_COOLDOWN_MILLIS,
) {
    /**
     * Must run inside the SOS mutex. Returns null when there is no live
     * countdown and no stored manual-send snapshot (double-tap, or a stale
     * alarm after cancel).
     */
    suspend fun dispatchLocked(bypassCooldown: Boolean): HypoSosDispatchOutcome? {
        val live = store.livePending()
        val storedManual = if (bypassCooldown) store.manualPending() else null
        val target = live ?: storedManual ?: return null
        val now = nowMillis()
        val nextAllowed = cooldownNextAllowedAt(
            nowMillis = now,
            lastSentMillis = store.lastSentMillis(),
            cooldownMillis = cooldownMillis,
            bypassCooldown = bypassCooldown,
        )
        if (nextAllowed != null) {
            store.setManualPending(target)
            store.setLastAttempt(
                SosLastAttempt(
                    atMillis = now,
                    kind = SosLastAttemptKind.SUPPRESSED.stored,
                    nextAllowedAtMillis = nextAllowed,
                ),
            )
            store.setLivePending(null)
            return HypoSosDispatchOutcome.Suppressed(nextAllowed)
        }
        val results = send(target)
        val finishedAt = nowMillis()
        store.setLastSentMillis(finishedAt)
        store.setLastAttempt(lastAttemptFromDispatch(finishedAt, results))
        store.setManualPending(null)
        store.setLivePending(null)
        return HypoSosDispatchOutcome.Completed(results)
    }
}

/**
 * Earliest automatic-send time when [nowMillis] is still inside the cooldown
 * that started at [lastSentMillis]. Null means dispatch may proceed.
 * A null [lastSentMillis] is treated as never sent (same as the previous
 * `?: 0L` read), which does not suppress on a modern clock.
 */
internal fun cooldownNextAllowedAt(
    nowMillis: Long,
    lastSentMillis: Long?,
    cooldownMillis: Long,
    bypassCooldown: Boolean,
): Long? {
    if (bypassCooldown) return null
    val last = lastSentMillis ?: 0L
    if (nowMillis - last >= cooldownMillis) return null
    return last + cooldownMillis
}

internal fun lastAttemptFromDispatch(
    nowMillis: Long,
    results: List<RecipientSmsResult>,
): SosLastAttempt = SosLastAttempt(
    atMillis = nowMillis,
    kind = lastAttemptKind(results).stored,
    recipients = results.map { result ->
        SosAttemptRecipient(label = result.label, status = result.status.name)
    },
)

internal fun lastAttemptKind(results: List<RecipientSmsResult>): SosLastAttemptKind {
    if (results.isEmpty()) return SosLastAttemptKind.NO_CONTACTS
    val statuses = results.map { it.status }.toSet()
    if (statuses.size == 1) {
        return when (statuses.first()) {
            SmsSendStatus.SENT -> SosLastAttemptKind.SENT
            SmsSendStatus.HANDED_TO_MESSAGING_APP -> SosLastAttemptKind.HANDED_OFF
            SmsSendStatus.NO_SERVICE -> SosLastAttemptKind.NO_SERVICE
            SmsSendStatus.RADIO_OFF -> SosLastAttemptKind.RADIO_OFF
            SmsSendStatus.FAILED -> SosLastAttemptKind.FAILED
        }
    }
    return SosLastAttemptKind.MIXED
}
