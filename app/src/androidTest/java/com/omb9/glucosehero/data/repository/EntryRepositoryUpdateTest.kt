package com.omb9.glucosehero.data.repository

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.omb9.glucosehero.data.local.datastore.SettingsDataStore
import com.omb9.glucosehero.data.local.db.GlucoseHeroDatabase
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.LogEvent
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Guards the lossless [LogEvent] ↔ [EntryEntity] write path: editing a note
 * must not clobber source, hc_record_id, end_time, or uuid.
 *
 * Uses a real in-memory Room database, since `room-testing` is
 * `androidTestImplementation` only (issue 70).
 */
class EntryRepositoryUpdateTest {

    private lateinit var context: Context
    private lateinit var db: GlucoseHeroDatabase
    private lateinit var repository: EntryRepositoryImpl

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, GlucoseHeroDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val stamp = System.nanoTime()
        val settings = SettingsDataStore(
            settingsStore = PreferenceDataStoreFactory.create(
                produceFile = { File(context.cacheDir, "entry-repo-settings-$stamp.preferences_pb") },
            ),
            runtimeStore = PreferenceDataStoreFactory.create(
                produceFile = { File(context.cacheDir, "entry-repo-runtime-$stamp.preferences_pb") },
            ),
        )
        repository = EntryRepositoryImpl(
            entryDao = db.entryDao(),
            settingsDataStore = settings,
            webhookClient = OkHttpClient(),
            healthConnectRepository = null,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun update_noteOnly_preservesHealthConnectIdentityColumns() = runBlocking {
        val original = LogEvent(
            timestamp = 1_700_000_000_000L,
            glucoseMgdl = 142.0,
            note = "imported",
            source = EntrySource.HEALTH_CONNECT,
            uuid = "hc-uuid-1",
            hcRecordId = "hc-record-1",
            endTime = 1_700_000_180_000L,
        )
        val id = repository.add(original)
        val loaded = repository.observeEntry(id).first()!!

        assertEquals(EntrySource.HEALTH_CONNECT, loaded.source)
        assertEquals("hc-record-1", loaded.hcRecordId)
        assertEquals(1_700_000_180_000L, loaded.endTime)
        assertEquals("hc-uuid-1", loaded.uuid)

        repository.update(
            loaded.copy(
                note = "edited note",
                source = EntrySource.MANUAL,
                uuid = "fresh-uuid",
                hcRecordId = null,
                endTime = null,
            ),
        )
        val reloaded = repository.observeEntry(id).first()!!

        assertEquals("edited note", reloaded.note)
        assertEquals(142.0, reloaded.glucoseMgdl!!, 0.0)
        assertEquals(EntrySource.HEALTH_CONNECT, reloaded.source)
        assertEquals("hc-record-1", reloaded.hcRecordId)
        assertEquals(1_700_000_180_000L, reloaded.endTime)
        assertEquals("hc-uuid-1", reloaded.uuid)
    }

    @Test
    fun update_noteOnly_keepsManualUuidStable() = runBlocking {
        val original = LogEvent(
            timestamp = 1_700_000_000_100L,
            glucoseMgdl = 105.0,
            note = "manual",
            source = EntrySource.MANUAL,
            uuid = "manual-uuid-1",
        )
        val id = repository.add(original)
        val loaded = repository.observeEntry(id).first()!!

        repository.update(loaded.copy(note = "edited", uuid = "should-not-stick"))
        val reloaded = repository.observeEntry(id).first()!!

        assertEquals("edited", reloaded.note)
        assertEquals("manual-uuid-1", reloaded.uuid)
        assertEquals(EntrySource.MANUAL, reloaded.source)
        assertNull(reloaded.hcRecordId)
    }

    @Test
    fun update_healthConnectGlucose_doesNotAppearInGlucoseReadingsView() = runBlocking {
        assertEquals(0, countGlucoseReadings())

        val id = repository.add(
            LogEvent(
                timestamp = 1_700_000_000_200L,
                glucoseMgdl = 130.0,
                note = "from hc",
                source = EntrySource.HEALTH_CONNECT,
                uuid = "hc-glucose-uuid",
                hcRecordId = "hc-glucose-1",
            ),
        )
        assertEquals(
            "HC glucose must stay out of glucose_readings while hc_record_id is set",
            0,
            countGlucoseReadings(),
        )

        val loaded = repository.observeEntry(id).first()!!
        repository.update(loaded.copy(note = "still from hc", hcRecordId = null))
        assertEquals(
            "editing must not drop hc_record_id and double-count the reading",
            0,
            countGlucoseReadings(),
        )
        assertEquals("hc-glucose-1", repository.observeEntry(id).first()!!.hcRecordId)
    }

    @Test
    fun update_keepsWindowedEntryVisible() = runBlocking {
        val id = repository.add(
            LogEvent(
                timestamp = 1_700_000_000_300L,
                note = "sleep",
                source = EntrySource.HEALTH_CONNECT,
                uuid = "sleep-uuid",
                hcRecordId = "hc-sleep-1",
                endTime = 1_700_000_000_300L + 8L * 60L * 60L * 1000L,
            ),
        )
        assertEquals(1, db.entryDao().windowedEntriesSince(0L).size)

        val loaded = repository.observeEntry(id).first()!!
        repository.update(loaded.copy(note = "sleep edited", endTime = null))

        val windowed = db.entryDao().windowedEntriesSince(0L)
        assertEquals(1, windowed.size)
        assertEquals(id, windowed.single().id)
        assertEquals(loaded.endTime, windowed.single().endTime)
    }

    @Test
    fun add_sameLogEventTwice_throwsConstraintAndDoesNotDuplicate() = runBlocking {
        val event = LogEvent(
            timestamp = 1_700_000_000_400L,
            note = "once",
            uuid = "duplicate-uuid",
        )
        repository.add(event)
        try {
            repository.add(event)
            fail("second insert of the same uuid must fail")
        } catch (e: android.database.sqlite.SQLiteConstraintException) {
            // LogViewModel.saveDraft catches Exception (not CancellationException)
            // and emits to _saveErrors, so this is a save error rather than a crash.
        }
        assertEquals(1, db.entryDao().countAll())
    }

    @Test
    fun add_healthConnectSource_persistsSoWriteEntryCanShortCircuit() = runBlocking {
        val id = repository.add(
            LogEvent(
                timestamp = 1_700_000_000_500L,
                glucoseMgdl = 99.0,
                source = EntrySource.HEALTH_CONNECT,
                uuid = "hc-add-uuid",
                hcRecordId = "hc-add-1",
            ),
        )
        val stored = db.entryDao().getById(id)!!
        assertEquals(EntrySource.HEALTH_CONNECT, stored.source)
        assertEquals("hc-add-1", stored.hcRecordId)
    }

    @Test
    fun update_missingRow_throwsAndDoesNotInsert() = runBlocking {
        val ghost = LogEvent(
            id = 99L,
            timestamp = 1L,
            note = "ghost",
            uuid = "ghost-uuid",
        )
        try {
            repository.update(ghost)
            fail("missing row must not be updated silently")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("99"))
        }
        assertEquals(0, db.entryDao().countAll())
    }

    private fun countGlucoseReadings(): Int {
        db.query("SELECT COUNT(*) FROM glucose_readings", null).use { cursor ->
            check(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }
}
