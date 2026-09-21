package com.omb9.glucosehero.data.repository

import com.omb9.glucosehero.data.health.HealthConnectRepository
import com.omb9.glucosehero.data.local.datastore.SettingsDataStore
import com.omb9.glucosehero.data.local.db.EntryDao
import com.omb9.glucosehero.data.local.entity.EntryEntity
import com.omb9.glucosehero.data.local.entity.toDomain
import com.omb9.glucosehero.data.local.entity.toEntity
import com.omb9.glucosehero.data.remote.WebhookEntryPayload
import com.omb9.glucosehero.domain.model.DailyGlucoseSummary
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.GlucosePointRow
import com.omb9.glucosehero.domain.model.GlucoseStats
import com.omb9.glucosehero.domain.model.LogEvent
import com.omb9.glucosehero.domain.repository.EntryRepository
import com.omb9.glucosehero.util.AppJson
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.omb9.glucosehero.util.StreakCalculator
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

@Singleton
class EntryRepositoryImpl @Inject constructor(
    private val entryDao: EntryDao,
    private val settingsDataStore: SettingsDataStore,
    @Named("webhook") private val webhookClient: OkHttpClient,
    private val healthConnectRepository: HealthConnectRepository? = null,
) : EntryRepository {

    override fun observeEntries(sinceMillis: Long): Flow<List<LogEvent>> =
        entryDao.observeEventsSince(sinceMillis).map { list -> list.map { it.toDomain() } }

    override fun observePagedEntries(): Flow<PagingData<LogEvent>> =
        Pager(
            config = PagingConfig(pageSize = 50, enablePlaceholders = false),
            pagingSourceFactory = { entryDao.pagingSource() },
        ).flow.map { pagingData -> pagingData.map { it.toDomain() } }

    override fun observeGlucose(sinceMillis: Long): Flow<List<LogEvent>> =
        entryDao.observeGlucoseEventsSince(sinceMillis).map { list -> list.map { it.toDomain() } }

    override fun observeGlucoseStats(sinceMillis: Long): Flow<GlucoseStats> =
        entryDao.observeGlucoseStatsSince(sinceMillis)

    override fun observeCurrentStreak(): Flow<Int> =
        entryDao.observeLoggedDays(STREAK_SINCE_MILLIS).map { rows ->
            StreakCalculator.currentStreak(rows.map { it.day })
        }

    override suspend fun distinctLoggedDays(): Set<LocalDate> =
        entryDao.loggedDaysSince(0L)
            .mapNotNull { row -> runCatching { LocalDate.parse(row.day) }.getOrNull() }
            .toSet()

    override suspend fun currentStreak(): Int =
        entryDao.loggedDaysSince(STREAK_SINCE_MILLIS).let { rows ->
            StreakCalculator.currentStreak(rows.map { it.day })
        }

    override fun observeEntry(id: Long): Flow<LogEvent?> =
        entryDao.observeById(id).map { it?.toDomain() }

    override suspend fun add(event: LogEvent): Long {
        val entity = event.toEntity()
        val id = entryDao.insert(entity)
        val entityWithId = entity.copy(id = id)
        healthConnectRepository?.writeEntry(entityWithId, updatedAtMillis = System.currentTimeMillis())
        broadcastWebhook(entityWithId)
        return id
    }

    /**
     * Persists user-editable columns from [event] and keeps the four
     * system-owned columns (`source`, `hcRecordId`, `endTime`, `uuid`) from
     * the stored row, ignoring whatever the incoming [LogEvent] carries for
     * them. A missing row is not inserted.
     */
    override suspend fun update(event: LogEvent) {
        val stored = entryDao.getById(event.id)
        if (stored == null) {
            error("Cannot update entry ${event.id}: row does not exist")
        }
        val entity = event.toEntity().copy(
            id = stored.id,
            source = stored.source,
            hcRecordId = stored.hcRecordId,
            endTime = stored.endTime,
            uuid = stored.uuid,
        )
        entryDao.update(entity)
        healthConnectRepository?.writeEntry(entity, updatedAtMillis = System.currentTimeMillis())
    }

    override suspend fun delete(id: Long) {
        entryDao.deleteById(id)
        healthConnectRepository?.deleteEntry(id)
    }

    override suspend fun timeInRangeSince(
        sinceMillis: Long,
        lowMgdl: Double,
        highMgdl: Double,
    ): Double? = entryDao.timeInRangeSince(sinceMillis, lowMgdl, highMgdl)

    override suspend fun dailySummaries(sinceMillis: Long, limit: Int): List<DailyGlucoseSummary> =
        entryDao.dailySummaries(sinceMillis, limit)

    override suspend fun recentEntries(limit: Int): List<LogEvent> =
        entryDao.recentEntries(limit).map { it.toDomain() }

    override suspend fun entriesSince(sinceMillis: Long): List<LogEvent> =
        entryDao.entriesSince(sinceMillis).map { it.toDomain() }

    override suspend fun latestGlucoseReading(): GlucosePointRow? =
        entryDao.latestGlucoseReading()

    /**
     * Best-effort local-automation broadcast. Fires only for a freshly saved
     * manual glucose entry with a configured URL; failures (bad URL, no
     * connectivity, unreachable endpoint) are swallowed so a log entry is
     * never blocked by an automation target being offline.
     */
    private suspend fun broadcastWebhook(entity: EntryEntity) {
        if (entity.source != EntrySource.MANUAL || entity.glucoseMgdl == null) return

        val url = settingsDataStore.webhookUrlSnapshot().takeIf { it.isNotBlank() } ?: return
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val json = runCatching {
            AppJson.encodeToString(WebhookEntryPayload.serializer(), entity.toWebhookPayload())
        }.getOrNull() ?: return

        val request = Request.Builder()
            .url(httpUrl)
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()

        webhookClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    private companion object {
        const val STREAK_SINCE_MILLIS = 0L
    }
}

private fun EntryEntity.toWebhookPayload() = WebhookEntryPayload(
    id = id,
    timestamp = timestamp,
    glucoseMgdl = glucoseMgdl,
    mealContext = mealContext,
    insulinBasalUnits = insulinBasalUnits,
    insulinBolusUnits = insulinBolusUnits,
    carbsGrams = carbsGrams,
    proteinGrams = proteinGrams,
    fatGrams = fatGrams,
    mealDescription = mealDescription,
    exerciseMinutes = exerciseMinutes,
    exerciseIntensity = exerciseIntensity,
    note = note,
    moodScore = moodScore,
    moodLabel = moodLabel,
    source = source,
)
