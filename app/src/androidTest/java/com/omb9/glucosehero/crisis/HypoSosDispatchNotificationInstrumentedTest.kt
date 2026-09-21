package com.omb9.glucosehero.crisis

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A failed dispatch must leave a visible result notification when
 * POST_NOTIFICATIONS is granted. Empty caregiver list avoids sending SMS.
 */
@RunWith(AndroidJUnit4::class)
class HypoSosDispatchNotificationInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val entryPoint = EntryPointAccessors.fromApplication(
        context.applicationContext,
        HypoSosEntryPoint::class.java,
    )
    private val manager = entryPoint.hypoSosManager()
    private val store = entryPoint.settingsDataStore()

    private var previousEnabled = false
    private var previousContacts = emptyList<CaregiverContact>()
    private var previousPending: String? = null
    private var previousLastSent: Long? = null
    private var previousLastAttempt: SosLastAttempt? = null

    @Before
    fun setUp() = runBlocking {
        previousEnabled = store.hypoSosEnabled.first()
        previousContacts = store.caregiverContactsSnapshot()
        previousPending = store.hypoSosPendingJson.first()
        previousLastSent = store.hypoSosLastSentMillis.first()
        previousLastAttempt = store.hypoSosLastAttempt.first()
        store.setHypoSosEnabled(true)
        store.setCaregiverContacts(emptyList())
        store.setHypoSosLastSentMillis(0L)
        HypoSosManager.testSkipDispatch = false
        HypoSosManager.testSkipForegroundService = true
        manager.cancelPendingForTest()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        HypoSosManager.testOnTimeout = null
        HypoSosManager.testSkipDispatch = false
        HypoSosManager.testSkipForegroundService = false
        manager.cancelPendingForTest()
        store.setCaregiverContacts(previousContacts)
        store.setHypoSosPendingJson(previousPending)
        store.setHypoSosEnabled(previousEnabled)
        previousLastSent?.let { store.setHypoSosLastSentMillis(it) }
        store.setHypoSosLastAttempt(previousLastAttempt)
        context.getSystemService(NotificationManager::class.java)
            .cancel(HypoSosNotifier.RESULT_ID)
    }

    @Test
    fun failedDispatchShowsResultNotification() = runBlocking {
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (!canNotify) return@runBlocking

        val now = System.currentTimeMillis()
        manager.armTimeoutBackstopForTest(now - 1_000L)
        manager.onTimeout()

        val attempt = store.hypoSosLastAttempt.first()
        assertTrue(
            "last attempt should persist a failure, was $attempt",
            attempt != null && (
                attempt.kind == SosLastAttemptKind.NO_CONTACTS.stored ||
                    attempt.kind == SosLastAttemptKind.FAILED.stored
                ),
        )
        val nm = context.getSystemService(NotificationManager::class.java)
        val shown = nm.activeNotifications.any { it.id == HypoSosNotifier.RESULT_ID }
        assertTrue("failed SOS dispatch must post a result notification", shown)
    }
}
