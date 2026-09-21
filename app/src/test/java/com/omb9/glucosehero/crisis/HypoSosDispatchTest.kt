package com.omb9.glucosehero.crisis

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import com.omb9.glucosehero.util.AppJson
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HypoSosDispatchTest {

    private val now = 1_700_000_000_000L
    private val snapshot = HypoSosPending(
        startedAtMillis = now - 5L * 60_000L,
        timeoutAtMillis = now,
        glucoseMgdl = 40.0,
        velocityMgdlPerMin = -1.0,
        trendLabel = "falling",
    )
    private val sent = listOf(RecipientSmsResult("Alex", SmsSendStatus.SENT))

    @Test
    fun dispatchInsideCooldownNotifiesSuppressionAndDoesNotSendSms() = runTest {
        val lastSent = now - 60_000L
        val store = FakeStore(live = snapshot, lastSent = lastSent)
        var smsAttempts = 0
        val controller = controller(store) {
            smsAttempts++
            sent
        }
        val mutex = Mutex()
        val outcome = mutex.withLock { controller.dispatchLocked(bypassCooldown = false) }
        val suppressed = outcome as HypoSosDispatchOutcome.Suppressed
        assertEquals(lastSent + HypoSosManager.DISPATCH_COOLDOWN_MILLIS, suppressed.nextAllowedAtMillis)
        assertEquals(0, smsAttempts)
        assertEquals(lastSent, store.lastSentMillis())
        assertNull(store.livePending())
        assertEquals(snapshot, store.manualPending())
        assertEquals(SosLastAttemptKind.SUPPRESSED.stored, store.lastAttempt?.kind)
        assertEquals(suppressed.nextAllowedAtMillis, store.lastAttempt?.nextAllowedAtMillis)
        assertTrue(store.lastAttempt?.recipients.isNullOrEmpty())
    }

    @Test
    fun dispatchOutsideCooldownSendsAndCompletes() = runTest {
        val store = FakeStore(
            live = snapshot,
            lastSent = now - HypoSosManager.DISPATCH_COOLDOWN_MILLIS,
        )
        var smsAttempts = 0
        val controller = controller(store) {
            smsAttempts++
            sent
        }
        val mutex = Mutex()
        val outcome = mutex.withLock { controller.dispatchLocked(bypassCooldown = false) }
        val completed = outcome as HypoSosDispatchOutcome.Completed
        assertEquals(sent, completed.results)
        assertEquals(1, smsAttempts)
        assertEquals(now, store.lastSentMillis())
        assertNull(store.livePending())
        assertNull(store.manualPending())
        assertEquals(SosLastAttemptKind.SENT.stored, store.lastAttempt?.kind)
        assertEquals("Alex", store.lastAttempt?.recipients?.single()?.label)
        assertEquals(SmsSendStatus.SENT.name, store.lastAttempt?.recipients?.single()?.status)
    }

    @Test
    fun neverSentDoesNotSuppress() = runTest {
        val store = FakeStore(live = snapshot, lastSent = null)
        var smsAttempts = 0
        val controller = controller(store) {
            smsAttempts++
            sent
        }
        val mutex = Mutex()
        val outcome = mutex.withLock { controller.dispatchLocked(bypassCooldown = false) }
        assertTrue(outcome is HypoSosDispatchOutcome.Completed)
        assertEquals(1, smsAttempts)
    }

    @Test
    fun manualSendInsideCooldownDispatchesAndUpdatesLastSent() = runTest {
        val lastSent = now - 60_000L
        val store = FakeStore(live = null, manual = snapshot, lastSent = lastSent)
        var smsAttempts = 0
        val controller = controller(store) {
            smsAttempts++
            sent
        }
        val mutex = Mutex()
        val outcome = mutex.withLock { controller.dispatchLocked(bypassCooldown = true) }
        assertTrue(outcome is HypoSosDispatchOutcome.Completed)
        assertEquals(1, smsAttempts)
        assertEquals(now, store.lastSentMillis())
        assertNull(store.manualPending())
        assertEquals(SosLastAttemptKind.SENT.stored, store.lastAttempt?.kind)
    }

    @Test
    fun manualSendDoubleInvokedDispatchesOnce() = runTest {
        val store = FakeStore(live = null, manual = snapshot, lastSent = now - 60_000L)
        var smsAttempts = 0
        val controller = controller(store) {
            smsAttempts++
            delay(50)
            sent
        }
        val mutex = Mutex()
        coroutineScope {
            launch { mutex.withLock { controller.dispatchLocked(bypassCooldown = true) } }
            launch { mutex.withLock { controller.dispatchLocked(bypassCooldown = true) } }
        }
        assertEquals(1, smsAttempts)
        assertEquals(now, store.lastSentMillis())
        assertNull(store.manualPending())
        assertNull(store.livePending())
    }

    @Test
    fun lastAttemptKindMapsSingleAndMixedStatuses() {
        assertEquals(SosLastAttemptKind.NO_CONTACTS, lastAttemptKind(emptyList()))
        assertEquals(
            SosLastAttemptKind.HANDED_OFF,
            lastAttemptKind(listOf(RecipientSmsResult("Alex", SmsSendStatus.HANDED_TO_MESSAGING_APP))),
        )
        assertEquals(
            SosLastAttemptKind.MIXED,
            lastAttemptKind(
                listOf(
                    RecipientSmsResult("Alex", SmsSendStatus.SENT),
                    RecipientSmsResult("Sam", SmsSendStatus.FAILED),
                ),
            ),
        )
    }

    @Test
    fun lastAttemptJsonWithoutRecipientsDecodes() {
        val json = """{"atMillis":1,"kind":"failed"}"""
        val attempt = AppJson.decodeFromString<SosLastAttempt>(json)
        assertEquals(1L, attempt.atMillis)
        assertEquals(SosLastAttemptKind.FAILED.stored, attempt.kind)
        assertEquals(emptyList<SosAttemptRecipient>(), attempt.recipients)
        assertNull(attempt.nextAllowedAtMillis)
        val extra = """{"atMillis":2,"kind":"suppressed","nextAllowedAtMillis":3,"unknown":true}"""
        val decoded = AppJson.decodeFromString<SosLastAttempt>(extra)
        assertEquals(SosLastAttemptKind.SUPPRESSED.stored, decoded.kind)
        assertEquals(3L, decoded.nextAllowedAtMillis)
    }

    private fun controller(
        store: FakeStore,
        send: suspend (HypoSosPending) -> List<RecipientSmsResult>,
    ) = HypoSosDispatchController(
        store = store,
        send = send,
        nowMillis = { now },
    )

    private class FakeStore(
        private var live: HypoSosPending?,
        private var manual: HypoSosPending? = null,
        private var lastSent: Long?,
    ) : HypoSosDispatchStore {
        var lastAttempt: SosLastAttempt? = null
            private set

        override suspend fun lastSentMillis(): Long? = lastSent
        override suspend fun setLastSentMillis(millis: Long) {
            lastSent = millis
        }
        override suspend fun livePending(): HypoSosPending? = live
        override suspend fun setLivePending(pending: HypoSosPending?) {
            live = pending
        }
        override suspend fun manualPending(): HypoSosPending? = manual
        override suspend fun setManualPending(pending: HypoSosPending?) {
            manual = pending
        }
        override suspend fun setLastAttempt(attempt: SosLastAttempt) {
            lastAttempt = attempt
        }
    }
}
