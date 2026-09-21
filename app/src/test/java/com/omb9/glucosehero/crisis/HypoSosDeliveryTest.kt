package com.omb9.glucosehero.crisis

import android.app.Activity
import com.omb9.glucosehero.util.AppJson
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HypoSosDeliveryTest {

    @Test
    fun deniedSmsAndProcessNotStartedIsNotHandoff() {
        var launched = false
        val status = dispatchWithoutSmsPermission(processStarted = false) {
            launched = true
            true
        }
        assertEquals(SmsSendStatus.NOT_DELIVERABLE, status)
        assertNotEquals(SmsSendStatus.HANDED_TO_MESSAGING_APP, status)
        assertNotEquals(SmsSendStatus.SENT, status)
        assertFalse(launched)
    }

    @Test
    fun deniedSmsAndProcessStartedIsHandoffNotSent() {
        var launched = false
        val status = dispatchWithoutSmsPermission(processStarted = true) {
            launched = true
            true
        }
        assertEquals(SmsSendStatus.HANDED_TO_MESSAGING_APP, status)
        assertNotEquals(SmsSendStatus.SENT, status)
        assertTrue(launched)
    }

    @Test
    fun deniedSmsForegroundLaunchFailureIsFailed() {
        val status = dispatchWithoutSmsPermission(processStarted = true) { false }
        assertEquals(SmsSendStatus.FAILED, status)
        assertNotEquals(SmsSendStatus.HANDED_TO_MESSAGING_APP, status)
    }

    @Test
    fun sentIntentTimeoutIsFailed() {
        assertEquals(SmsSendStatus.FAILED, HypoSosSmsResult.fromSentCode(null))
        assertEquals(SmsSendStatus.FAILED, statusFromMultipartWait(null))
        assertNotEquals(SmsSendStatus.SENT, statusFromMultipartWait(null))
    }

    @Test
    fun multipartOkCodesRemainSent() {
        assertEquals(
            SmsSendStatus.SENT,
            statusFromMultipartWait(listOf(Activity.RESULT_OK, Activity.RESULT_OK)),
        )
    }

    @Test
    fun cooldownDispatchNotifiesSuppression() {
        val now = 1_700_000_000_000L
        val lastSent = now - 60_000L
        var notifiedAt: Long? = null
        val suppressed = notifyCooldownIfSuppressed(
            nowMillis = now,
            lastSentMillis = lastSent,
            cooldownMillis = HypoSosManager.DISPATCH_COOLDOWN_MILLIS,
            notify = { notifiedAt = it },
        )
        assertTrue(suppressed)
        assertEquals(lastSent + HypoSosManager.DISPATCH_COOLDOWN_MILLIS, notifiedAt)
    }

    @Test
    fun cooldownExpiredDoesNotNotify() {
        val now = 1_700_000_000_000L
        val lastSent = now - HypoSosManager.DISPATCH_COOLDOWN_MILLIS
        var notified = false
        val suppressed = notifyCooldownIfSuppressed(
            nowMillis = now,
            lastSentMillis = lastSent,
            cooldownMillis = HypoSosManager.DISPATCH_COOLDOWN_MILLIS,
            notify = { notified = true },
        )
        assertFalse(suppressed)
        assertFalse(notified)
    }

    @Test
    fun neverSentDoesNotSuppress() {
        val now = 1_700_000_000_000L
        var notified = false
        val suppressed = notifyCooldownIfSuppressed(
            nowMillis = now,
            lastSentMillis = null,
            cooldownMillis = HypoSosManager.DISPATCH_COOLDOWN_MILLIS,
            notify = { notified = true },
        )
        assertFalse(suppressed)
        assertFalse(notified)
    }

    @Test
    fun failureNotificationKindIsNotSuccess() {
        val failed = listOf(RecipientSmsResult("Alex", SmsSendStatus.NOT_DELIVERABLE))
        assertEquals(SosDispatchNotifKind.FAILURE, dispatchNotificationKind(failed))
        assertEquals(
            SosDispatchNotifKind.FAILURE,
            dispatchNotificationKind(emptyList()),
        )
        val sent = listOf(RecipientSmsResult("Alex", SmsSendStatus.SENT))
        assertEquals(SosDispatchNotifKind.SUCCESS, dispatchNotificationKind(sent))
        val handoff = listOf(RecipientSmsResult("Alex", SmsSendStatus.HANDED_TO_MESSAGING_APP))
        assertEquals(SosDispatchNotifKind.HANDOFF, dispatchNotificationKind(handoff))
        assertNotEquals(SosDispatchNotifKind.SUCCESS, dispatchNotificationKind(handoff))
    }

    @Test
    fun lastAttemptJsonWithoutNextAllowedDecodes() {
        val json = """{"atMillis":1,"kind":"failed"}"""
        val attempt = AppJson.decodeFromString<SosLastAttempt>(json)
        assertEquals(1L, attempt.atMillis)
        assertEquals(SosLastAttemptKind.FAILED.stored, attempt.kind)
        assertNull(attempt.nextAllowedAtMillis)
        val extra = """{"atMillis":2,"kind":"suppressed","nextAllowedAtMillis":3,"unknown":true}"""
        val decoded = AppJson.decodeFromString<SosLastAttempt>(extra)
        assertEquals(SosLastAttemptKind.SUPPRESSED.stored, decoded.kind)
        assertEquals(3L, decoded.nextAllowedAtMillis)
        assertNotNull(lastAttemptFromDispatch(9L, emptyList()))
        assertEquals(
            SosLastAttemptKind.NO_CONTACTS,
            lastAttemptKind(emptyList()),
        )
    }
}
