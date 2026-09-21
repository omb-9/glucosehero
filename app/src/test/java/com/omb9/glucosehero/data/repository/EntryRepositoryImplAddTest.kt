package com.omb9.glucosehero.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.paging.PagingSource
import com.omb9.glucosehero.data.local.datastore.SettingsDataStore
import com.omb9.glucosehero.data.local.db.EntryDao
import com.omb9.glucosehero.data.local.db.HourlyGlucoseAverageRow
import com.omb9.glucosehero.data.local.db.HourlyGlucoseVarianceRow
import com.omb9.glucosehero.data.local.db.LoggedDayRow
import com.omb9.glucosehero.data.local.db.RecentMedicationRow
import com.omb9.glucosehero.data.local.db.TagAnalyticsRow
import com.omb9.glucosehero.data.local.db.TimeInRangeCounts
import com.omb9.glucosehero.data.local.entity.EntryEntity
import com.omb9.glucosehero.domain.model.DailyGlucoseSummary
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.GlucosePointRow
import com.omb9.glucosehero.domain.model.GlucoseStats
import com.omb9.glucosehero.domain.model.LogEvent
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Unit-level add/update contract for [EntryRepositoryImpl] without Room.
 * The in-memory Room round trip lives in androidTest.
 */
class EntryRepositoryImplAddTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun add_sameLogEventTwice_throwsAndKeepsOneRow() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val dao = UniqueUuidEntryDao()
        val repository = repository(scope, dao)
        val event = LogEvent(timestamp = 1_000L, note = "once", uuid = "dup-uuid")

        repository.add(event)
        try {
            repository.add(event)
            fail("second insert of the same uuid must fail")
        } catch (_: SQLiteConstraintException) {
        }
        assertEquals(1, dao.rows.size)
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun update_takesSystemOwnedColumnsFromStoredRow() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val dao = UniqueUuidEntryDao()
        val repository = repository(scope, dao)
        val id = repository.add(
            LogEvent(
                timestamp = 1_000L,
                glucoseMgdl = 140.0,
                note = "imported",
                source = EntrySource.HEALTH_CONNECT,
                uuid = "hc-uuid",
                hcRecordId = "hc-1",
                endTime = 2_000L,
            ),
        )

        repository.update(
            LogEvent(
                id = id,
                timestamp = 1_000L,
                glucoseMgdl = 140.0,
                note = "edited",
                source = EntrySource.MANUAL,
                uuid = "forged-uuid",
                hcRecordId = null,
                endTime = null,
            ),
        )

        val stored = dao.rows.single()
        assertEquals("edited", stored.note)
        assertEquals(EntrySource.HEALTH_CONNECT, stored.source)
        assertEquals("hc-1", stored.hcRecordId)
        assertEquals(2_000L, stored.endTime)
        assertEquals("hc-uuid", stored.uuid)
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun update_missingRow_doesNotInsert() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
        val dao = UniqueUuidEntryDao()
        val repository = repository(scope, dao)
        try {
            repository.update(LogEvent(id = 99L, timestamp = 1L, note = "ghost"))
            fail("missing row must not be updated silently")
        } catch (_: IllegalStateException) {
        }
        assertEquals(0, dao.rows.size)
        assertNull(dao.lastUpdated)
        scope.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun repository(scope: CoroutineScope, dao: UniqueUuidEntryDao): EntryRepositoryImpl {
        val settingsFile = tempFolder.newFile("settings-${scope.hashCode()}.preferences_pb")
        val runtimeFile = tempFolder.newFile("runtime-${scope.hashCode()}.preferences_pb")
        return EntryRepositoryImpl(
            entryDao = dao,
            settingsDataStore = SettingsDataStore(
                clock = Clock.systemUTC(),
                settingsStore = PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { settingsFile },
                ),
                runtimeStore = PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { runtimeFile },
                ),
            ),
            webhookClient = OkHttpClient(),
            healthConnectRepository = null,
        )
    }
}

private class UniqueUuidEntryDao : EntryDao {
    val rows = mutableListOf<EntryEntity>()
    var lastUpdated: EntryEntity? = null

    override suspend fun insert(entity: EntryEntity): Long {
        if (entity.uuid.isNotEmpty() && rows.any { it.uuid == entity.uuid }) {
            throw SQLiteConstraintException("UNIQUE constraint failed: index_entries_uuid")
        }
        val id = (rows.maxOfOrNull { it.id } ?: 0L) + 1L
        rows.add(entity.copy(id = id))
        return id
    }

    override suspend fun getById(id: Long): EntryEntity? = rows.find { it.id == id }

    override suspend fun update(entity: EntryEntity) {
        lastUpdated = entity
        val index = rows.indexOfFirst { it.id == entity.id }
        if (index >= 0) rows[index] = entity
    }

    override suspend fun countAll(): Int = rows.size
    override suspend fun getAll(): List<EntryEntity> = rows

    override fun observeEventsSince(since: Long): Flow<List<EntryEntity>> = unsupported()
    override fun observeEntriesBetween(startMillis: Long, endMillis: Long): Flow<List<EntryEntity>> =
        unsupported()
    override fun pagingSource(): PagingSource<Int, EntryEntity> = unsupported()
    override fun observeGlucoseEventsSince(since: Long): Flow<List<EntryEntity>> = unsupported()
    override fun observeGlucoseReadingsPoints(since: Long): Flow<List<GlucosePointRow>> = unsupported()
    override fun observeGlucoseReadingsMaxTimestamp(): Flow<Long?> = unsupported()
    override fun observeById(id: Long): Flow<EntryEntity?> = unsupported()
    override suspend fun searchEntries(query: String): List<EntryEntity> = emptyList()
    override suspend fun recentMedications(): List<RecentMedicationRow> = emptyList()
    override suspend fun deleteById(id: Long) {}
    override suspend fun delete(entity: EntryEntity) {}
    override suspend fun averageGlucoseReadingsSince(since: Long): Double? = null
    override fun observeGlucoseStatsSince(since: Long): Flow<GlucoseStats> = unsupported()
    override suspend fun cgmReadingCountSince(since: Long): Int = 0
    override fun observeGlucosePointCount(): Flow<Int> = unsupported()
    override suspend fun manualReadingCountSince(since: Long): Int = 0
    override fun observeLoggedDays(since: Long): Flow<List<LoggedDayRow>> = unsupported()
    override suspend fun loggedDaysSince(since: Long): List<LoggedDayRow> = emptyList()
    override suspend fun timeInRangeSince(since: Long, low: Double, high: Double): Double? = null
    override suspend fun timeInRangeCountsSince(since: Long, low: Double, high: Double): TimeInRangeCounts =
        TimeInRangeCounts(0, 0, 0, 0, 0)
    override suspend fun averageGlucoseReadingsBetween(startMillis: Long, endMillis: Long): Double? = null
    override suspend fun dailySummaries(since: Long, limit: Int): List<DailyGlucoseSummary> = emptyList()
    override suspend fun recentEntries(limit: Int): List<EntryEntity> = emptyList()
    override suspend fun entriesSince(since: Long): List<EntryEntity> = emptyList()
    override suspend fun latestGlucoseReading(): GlucosePointRow? = null
    override suspend fun taggedEntries(): List<EntryEntity> = emptyList()
    override suspend fun tagAnalyticsRows(
        since: Long,
        windowStart: Long,
        windowEnd: Long,
        target: Long,
    ): List<TagAnalyticsRow> = emptyList()
    override suspend fun windowedEntriesSince(since: Long): List<EntryEntity> = emptyList()
    override suspend fun glucoseReadingPointsBetween(
        startMillis: Long,
        endMillis: Long,
    ): List<GlucosePointRow> = emptyList()
    override suspend fun glucoseReadingPointsSince(since: Long): List<GlucosePointRow> = emptyList()
    override suspend fun hourlyAveragesSince(since: Long): List<HourlyGlucoseAverageRow> = emptyList()
    override suspend fun hourlyVarianceSince(since: Long): List<HourlyGlucoseVarianceRow> = emptyList()
    override suspend fun pageForExport(lastId: Long, limit: Int): List<EntryEntity> = emptyList()
    override suspend fun pageByTimestampForExport(
        lastTimestamp: Long,
        lastId: Long,
        limit: Int,
    ): List<EntryEntity> = emptyList()
    override suspend fun pageSinceByTimestampForExport(
        since: Long,
        lastTimestamp: Long,
        lastId: Long,
        limit: Int,
    ): List<EntryEntity> = emptyList()
    override suspend fun allUuids(): List<String> = rows.map { it.uuid }
    override suspend fun clear() {
        rows.clear()
        lastUpdated = null
    }
    override suspend fun insertAll(entities: List<EntryEntity>): List<Long> = entities.map { insert(it) }
    override suspend fun insertIgnoreAll(entities: List<EntryEntity>): List<Long> = emptyList()
    override suspend fun upsertAll(entities: List<EntryEntity>): List<Long> = emptyList()
    override suspend fun deleteByHcRecordId(hcRecordId: String) {}

    private fun unsupported(): Nothing = throw UnsupportedOperationException()
}
