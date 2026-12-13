package com.omb9.glucosehero.crisis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HypoSosPolicyTest {

    @Test
    fun autoSendNeedsBothTheBuildFlagAndThePermission() {
        assertEquals(
            SmsDispatchMode.AUTO_SEND,
            HypoSosPolicy.smsDispatchMode(autoSendBuilt = true, hasSmsPermission = true),
        )
        assertEquals(
            SmsDispatchMode.COMPOSER,
            HypoSosPolicy.smsDispatchMode(autoSendBuilt = true, hasSmsPermission = false),
        )
        assertEquals(
            SmsDispatchMode.COMPOSER,
            HypoSosPolicy.smsDispatchMode(autoSendBuilt = false, hasSmsPermission = true),
        )
        assertEquals(
            SmsDispatchMode.COMPOSER,
            HypoSosPolicy.smsDispatchMode(autoSendBuilt = false, hasSmsPermission = false),
        )
    }

    @Test
    fun smsPermissionIsOnlyRequestedWhenTheBuildDeclaresIt() {
        assertTrue(HypoSosPolicy.shouldRequestSmsPermission(autoSendBuilt = true))
        assertFalse(HypoSosPolicy.shouldRequestSmsPermission(autoSendBuilt = false))
    }

    @Test
    fun composerUriJoinsNormalizedRecipientsWithCommas() {
        assertEquals(
            "smsto:+18135550100,8135550199",
            HypoSosPolicy.smsComposerUri(listOf("+1 (813) 555-0100", "813.555.0199")),
        )
    }

    @Test
    fun composerUriDropsBlankAndDuplicateNumbers() {
        assertEquals(
            "smsto:8135550100",
            HypoSosPolicy.smsComposerUri(listOf("813-555-0100", "  ", "abc", "(813) 555 0100")),
        )
    }

    @Test
    fun composerUriIsNullWithoutAUsableNumber() {
        assertNull(HypoSosPolicy.smsComposerUri(emptyList()))
        assertNull(HypoSosPolicy.smsComposerUri(listOf("", "n/a")))
    }

    @Test
    fun exactAlarmIsAlwaysUsedBelowApi31() {
        assertTrue(HypoSosPolicy.useExactAlarm(sdkInt = 30, canScheduleExactAlarms = false))
        assertTrue(HypoSosPolicy.useExactAlarm(sdkInt = 26, canScheduleExactAlarms = false))
    }

    @Test
    fun exactAlarmFollowsTheSystemCheckFromApi31() {
        assertTrue(HypoSosPolicy.useExactAlarm(sdkInt = 31, canScheduleExactAlarms = true))
        assertFalse(HypoSosPolicy.useExactAlarm(sdkInt = 31, canScheduleExactAlarms = false))
        assertFalse(HypoSosPolicy.useExactAlarm(sdkInt = 37, canScheduleExactAlarms = false))
    }

    @Test
    fun fullScreenIntentIsAlwaysSetBelowApi34() {
        assertTrue(HypoSosPolicy.shouldSetFullScreenIntent(sdkInt = 33, canUseFullScreenIntent = false))
    }

    @Test
    fun fullScreenIntentFollowsTheSystemCheckFromApi34() {
        assertTrue(HypoSosPolicy.shouldSetFullScreenIntent(sdkInt = 34, canUseFullScreenIntent = true))
        assertFalse(HypoSosPolicy.shouldSetFullScreenIntent(sdkInt = 34, canUseFullScreenIntent = false))
        assertFalse(HypoSosPolicy.shouldSetFullScreenIntent(sdkInt = 37, canUseFullScreenIntent = false))
    }
}
