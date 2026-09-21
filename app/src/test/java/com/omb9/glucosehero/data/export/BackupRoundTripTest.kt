package com.omb9.glucosehero.data.export

import com.omb9.glucosehero.data.local.datastore.InitialImportRange
import com.omb9.glucosehero.data.local.entity.GlucoseSampleSource
import com.omb9.glucosehero.domain.model.AccentColor
import com.omb9.glucosehero.domain.model.ActivityIntensity
import com.omb9.glucosehero.domain.model.AiProvider
import com.omb9.glucosehero.domain.model.ChatRole
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.FoodSource
import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.domain.model.MealContext
import com.omb9.glucosehero.domain.model.ProfileTarget
import com.omb9.glucosehero.domain.model.SupplyType
import com.omb9.glucosehero.domain.model.ThemeMode
import com.omb9.glucosehero.domain.model.ExportWhitelist
import com.omb9.glucosehero.domain.model.toRecord
import com.omb9.glucosehero.util.AppJson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the backup envelope codec and validation. The Room-backed
 * round trip (seed → export → wipe → import) lives in the androidTest source
 * set where a real SQLite database is available.
 */
class BackupRoundTripTest {

    @Test
    fun streamingRoundTrip_preservesEveryTableIncludingNullsAndEnums() = runBlocking {
        val foods = listOf(
            BackupFood(
                id = 1L,
                uuid = "food-uuid-1",
                name = "Oats",
                brand = null,
                barcode = "500011",
                carbsGrams = 27.0,
                proteinGrams = 5.0,
                fatGrams = null,
                kcal = null,
                servingGrams = 40.0,
                servingLabel = "cup",
                source = FoodSource.OPEN_FOOD_FACTS,
                offFetchedAt = null,
                userCorrected = false,
                useCount = 3,
                lastUsedAt = 1_000L,
                isFavorite = true,
                createdAt = 900L,
            )
        )
        val entries = listOf(
            BackupEntry(
                id = 10L,
                timestamp = 1_000L,
                glucoseMgdl = 120.0,
                mealContext = MealContext.AFTER_MEAL,
                insulinBasalUnits = null,
                insulinBolusUnits = 4.5,
                carbsGrams = 40,
                proteinGrams = 20,
                fatGrams = 10,
                mealDescription = "Lunch, \"big\"",
                exerciseMinutes = null,
                exerciseIntensity = null,
                note = "walk #fitness",
                source = EntrySource.HERO_AI,
                hcRecordId = null,
                foodId = 1L,
                uuid = "entry-uuid-1",
                moodScore = 4,
                moodLabel = "steady",
                medicationName = "Metformin",
                medicationDose = "500 mg",
                feelingSick = true,
            ),
            BackupEntry(
                id = 11L,
                timestamp = 2_000L,
                glucoseMgdl = null,
                mealContext = null,
                insulinBasalUnits = 0.8,
                insulinBolusUnits = null,
                carbsGrams = null,
                proteinGrams = null,
                fatGrams = null,
                mealDescription = null,
                exerciseMinutes = 30,
                exerciseIntensity = ActivityIntensity.MODERATE,
                note = null,
                source = EntrySource.MANUAL,
                hcRecordId = null,
                foodId = null,
                uuid = "entry-uuid-2",
            ),
        )
        val supplies = listOf(
            BackupSupply(
                id = 20L,
                type = SupplyType.SENSOR,
                startedAt = 1_000L,
                expectedLifespanDays = 10,
                replacedAt = null,
                uuid = "supply-uuid-1",
            )
        )
        val glucoseSamples = listOf(
            BackupGlucoseSample(
                id = 30L,
                timestamp = 1_000L,
                glucoseMgdl = 96.0,
                source = GlucoseSampleSource.HEALTH_CONNECT,
                externalId = "hc-1",
                hcRecordId = "hc-1",
                sourcePackage = null,
                recordingMethod = 1,
                importedAt = 2_000L,
            )
        )
        val chat = listOf(
            BackupChatMessage(
                id = 40L,
                role = ChatRole.ASSISTANT,
                content = "Hello",
                timestamp = 1_000L,
            )
        )
        val pending = listOf(
            BackupPendingQuery(
                id = 50L,
                userMessageId = 40L,
                prompt = "What was my average?",
                createdAt = 2_000L,
            )
        )
        val insights = listOf(
            BackupInsight(
                id = 60L,
                title = "Late-night lows",
                description = "Lows cluster around 3 AM.",
                severityLevel = 2,
                createdAt = 3_000L,
            )
        )

        val counts = BackupCounts(
            entries = entries.size,
            glucoseSamples = glucoseSamples.size,
            foods = foods.size,
            supplies = supplies.size,
            insights = insights.size,
            chat = chat.size,
            pendingAiQueries = pending.size,
        )
        val profile = BackupProfile(
            profileTarget = ProfileTarget.SELF,
            name = "Ada",
            age = 41,
            diabetesType = "Type 1",
            heightCm = 165f,
            weightKg = 62f,
        )
        val settings = BackupSettings(
            themeMode = ThemeMode.AMOLED,
            accent = AccentColor.OCEAN,
            unit = GlucoseUnit.MMOL,
            use24HourTime = true,
            targetLowMgdl = 72f,
            targetHighMgdl = 160f,
            isHeroAiEnabled = false,
            showAdvancedMacros = true,
            postMealRemindersEnabled = false,
            aiProvider = AiProvider.OPENAI,
            aiBaseUrl = "https://example.invalid/v1/",
            aiModel = "model-x",
            diaHours = 5f,
            cirRatio = 8f,
            isfMgdl = 40f,
            targetGlucoseMgdl = 110f,
            barcodeLookupEnabled = false,
            healthConnectSyncEnabled = true,
            glucoseImportEnabled = true,
            nutritionImportEnabled = true,
            exerciseImportEnabled = false,
            healthConnectInitialImportRange = InitialImportRange.DAYS_90,
        )

        val output = ByteArrayOutputStream()
        streamBackupEnvelope(
            output = output,
            profile = profile,
            settings = settings,
            counts = counts,
            appVersion = "1.0.0",
            exportedAt = 1_234_567L,
            pageSize = 1,
            foods = { lastId, limit -> pageById(foods, lastId, limit) { it.id } },
            entries = { lastId, limit -> pageById(entries, lastId, limit) { it.id } },
            supplies = { lastId, limit -> pageById(supplies, lastId, limit) { it.id } },
            glucoseSamples = { lastId, limit -> pageById(glucoseSamples, lastId, limit) { it.id } },
            chat = { lastId, limit -> pageById(chat, lastId, limit) { it.id } },
            pendingAiQueries = { lastId, limit -> pageById(pending, lastId, limit) { it.id } },
            insights = { lastId, limit -> pageById(insights, lastId, limit) { it.id } },
        )

        val decoded = decodeEnvelope(ByteArrayInputStream(output.toByteArray()))
        verifyCounts(decoded)

        val json = output.toString(Charsets.UTF_8)
        assertTrue(json.indexOf("\"counts\"") < json.indexOf("\"entries\""))
        assertTrue(json.indexOf("\"counts\"") < json.indexOf("\"glucoseSamples\""))
        assertEquals(DATABASE_VERSION, decoded.databaseVersion)
        assertEquals(BACKUP_FORMAT_VERSION, decoded.formatVersion)

        assertEquals(counts, decoded.counts)
        assertEquals(profile, decoded.profile)
        assertEquals(settings, decoded.settings)
        assertEquals(foods, decoded.foods)
        assertEquals(entries, decoded.entries)
        assertEquals(supplies, decoded.supplies)
        assertEquals(glucoseSamples, decoded.glucoseSamples)
        assertEquals(chat, decoded.chat)
        assertEquals(pending, decoded.pendingAiQueries)
        assertEquals(insights, decoded.insights)
    }

    @Test
    fun versionRefusal_rejectsNewerFormat() {
        assertThrows(BackupFormatException::class.java) {
            requireSupportedBackupFormat(BACKUP_FORMAT_VERSION + 1)
        }
    }

    @Test
    fun versionRefusal_rejectsUnknownFormat() {
        assertThrows(BackupFormatException::class.java) {
            requireSupportedBackup("not.glucosehero", BACKUP_FORMAT_VERSION)
        }
    }

    @Test
    fun formatVersion_isIndependentOfDatabaseVersion() {
        assertEquals(4, BACKUP_FORMAT_VERSION)
        assertEquals(18, DATABASE_VERSION)
        assertTrue(BACKUP_FORMAT_VERSION != DATABASE_VERSION)
    }

    @Test
    fun versionRefusal_doesNotThrowForOwnOrOlderFormat() {
        requireSupportedBackupFormat(BACKUP_FORMAT_VERSION)
        requireSupportedBackupFormat(BACKUP_FORMAT_VERSION - 1)
        requireSupportedBackup(BACKUP_FORMAT, BACKUP_FORMAT_VERSION)
        requireSupportedBackup(BACKUP_FORMAT, 1)
    }

    @Test
    fun truncation_failsDecodeAndLeavesNoPartialEnvelope() {
        val envelope = BackupEnvelope(
            counts = BackupCounts(entries = 2),
            entries = listOf(
                BackupEntry(id = 1L, timestamp = 1L, glucoseMgdl = 100.0, uuid = "a"),
                BackupEntry(id = 2L, timestamp = 2L, glucoseMgdl = 110.0, uuid = "b"),
            ),
        )
        val bytes = ByteArrayOutputStream().also { encodeEnvelope(envelope, it) }.toByteArray()
        val cut = bytes.copyOf(bytes.size / 2)

        assertThrows(Exception::class.java) {
            decodeEnvelope(ByteArrayInputStream(cut))
        }
    }

    @Test
    fun countMismatch_failsVerification() {
        val envelope = BackupEnvelope(
            counts = BackupCounts(entries = 5),
            entries = listOf(
                BackupEntry(id = 1L, timestamp = 1L, glucoseMgdl = 100.0, uuid = "a"),
            ),
        )

        assertThrows(BackupFormatException::class.java) {
            verifyCounts(envelope)
        }
    }

    @Test
    fun countMismatch_betweenStreamedAndHeader_failsVerification() {
        val expected = BackupCounts(entries = 3, glucoseSamples = 50_000)
        val actual = BackupCounts(entries = 3, glucoseSamples = 49_999)

        assertThrows(BackupFormatException::class.java) {
            verifyCounts(expected, actual)
        }

        // Equal counts are not an error.
        verifyCounts(expected, expected)
    }

    @Test
    fun exportContainsNoKeyMaterial() {
        val settings = BackupSettings()
        val envelope = BackupEnvelope(settings = settings, entries = emptyList())
        val json = ByteArrayOutputStream().also { encodeEnvelope(envelope, it) }
            .toString(Charsets.UTF_8)

        assertFalse(json.contains("ai_api_key_enc"))
        assertFalse(json.contains("glucosehero_api_key"))
        // A representative base64-shaped blob should never appear in the model.
        assertFalse(json.contains("QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo="))
        assertFalse(encodeSettingsForBackup(settings).contains("ai_api_key_enc"))
        assertFalse(encodeSettingsForBackup(settings).contains("apiKey"))
        for (key in listOf(
            "oauthToken",
            "accessToken",
            "driveAccessTokenEnc",
            "webdavPasswordEnc",
            "keystoreAlias",
            "androidId",
            "webhookUrl",
            "nightscoutCredentialEnc",
            "cgm_nightscout_credential_enc",
            "apiSecret",
        )) {
            assertFalse("exported JSON contained $key", json.contains("\"$key\""))
        }
        assertFalse(ExportWhitelist.containsForbiddenKey(json))
    }

    @Test
    fun restore_rejectsForbiddenTokenKeys() {
        val json = """
            {
              "format": "glucosehero.backup",
              "formatVersion": 2,
              "appVersion": "1.0.0",
              "databaseVersion": 13,
              "exportedAt": 1,
              "counts": {},
              "profile": {},
              "settings": {"themeMode": "LIGHT", "apiKey": "secret-token"},
              "entries": [],
              "glucoseSamples": [],
              "foods": [],
              "supplies": [],
              "insights": [],
              "chat": [],
              "pendingAiQueries": []
            }
        """.trimIndent()
        assertThrows(BackupFormatException::class.java) {
            decodeEnvelope(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        }
    }

    @Test
    fun restore_rejectsUnknownEntryFieldToPreventRoomInjection() {
        val json = """
            {
              "format": "glucosehero.backup",
              "formatVersion": 2,
              "appVersion": "1.0.0",
              "databaseVersion": 13,
              "exportedAt": 1,
              "counts": {"entries": 1},
              "profile": {},
              "settings": {},
              "entries": [{
                "id": 1,
                "timestamp": 1,
                "uuid": "a",
                "injectedSql": "DROP TABLE entries"
              }],
              "glucoseSamples": [],
              "foods": [],
              "supplies": [],
              "insights": [],
              "chat": [],
              "pendingAiQueries": []
            }
        """.trimIndent()
        assertThrows(BackupFormatException::class.java) {
            decodeEnvelope(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        }
    }

    @Test
    fun restore_rejectsUnknownTopLevelField() {
        val json = """
            {
              "format": "glucosehero.backup",
              "formatVersion": 2,
              "appVersion": "1.0.0",
              "databaseVersion": 13,
              "exportedAt": 1,
              "counts": {},
              "profile": {},
              "settings": {},
              "oauthToken": "nope",
              "entries": [],
              "glucoseSamples": [],
              "foods": [],
              "supplies": [],
              "insights": [],
              "chat": [],
              "pendingAiQueries": []
            }
        """.trimIndent()
        assertThrows(BackupFormatException::class.java) {
            decodeEnvelope(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        }
    }

    @Test
    fun encodeSettingsForBackup_dropsInjectedApiKeyFields() {
        val raw = """
            {
              "themeMode": "LIGHT",
              "ai_api_key_enc": "SECRET_BLOB",
              "apiKey": "also-secret",
              "encryptedApiKey": "nope"
            }
        """.trimIndent()
        val stripped = stripNonExportableSettings(AppJson.parseToJsonElement(raw).jsonObject)
        val json = AppJson.encodeToString(JsonObject.serializer(), stripped)

        assertFalse(json.contains("SECRET_BLOB"))
        assertFalse(json.contains("also-secret"))
        assertFalse(json.contains("nope"))
        assertFalse(json.contains("ai_api_key_enc"))
        assertFalse(json.contains("apiKey"))
        assertFalse(json.contains("encryptedApiKey"))
        assertTrue(json.contains("themeMode"))
    }

    @Test
    fun decodedEnvelope_hasAllExpectedArrayKeys() {
        val envelope = BackupEnvelope(counts = BackupCounts(entries = 1), entries = listOf(
            BackupEntry(id = 1L, timestamp = 1L, glucoseMgdl = 100.0, uuid = "a"),
        ))
        val json = ByteArrayOutputStream().also { encodeEnvelope(envelope, it) }
            .toString(Charsets.UTF_8)

        assertTrue(json.contains("\"entries\""))
        assertTrue(json.contains("\"glucoseSamples\""))
        assertTrue(json.contains("\"foods\""))
        assertTrue(json.contains("\"supplies\""))
        assertTrue(json.contains("\"insights\""))
        assertTrue(json.contains("\"chat\""))
        assertTrue(json.contains("\"pendingAiQueries\""))
    }

    @Test
    fun headerFields_areWrittenBeforeArrays() = runBlocking {
        val output = ByteArrayOutputStream()
        streamBackupEnvelope(
            output = output,
            profile = BackupProfile(),
            settings = BackupSettings(),
            counts = BackupCounts(entries = 1),
            appVersion = "1.0.0",
            exportedAt = 1_234_567L,
            earliestEntry = 1_000L,
            latestEntry = 2_000L,
            pageSize = 1,
            foods = { _, _ -> emptyList() },
            entries = { lastId, limit ->
                pageById(
                    listOf(BackupEntry(id = 1L, timestamp = 1_000L, glucoseMgdl = 100.0, uuid = "a")),
                    lastId,
                    limit,
                ) { it.id }
            },
            supplies = { _, _ -> emptyList() },
            glucoseSamples = { _, _ -> emptyList() },
            chat = { _, _ -> emptyList() },
            pendingAiQueries = { _, _ -> emptyList() },
            insights = { _, _ -> emptyList() },
        )
        val json = output.toString(Charsets.UTF_8)
        assertTrue(json.indexOf("\"counts\"") < json.indexOf("\"foods\":["))
        assertTrue(json.indexOf("\"earliestEntry\"") < json.indexOf("\"foods\":["))
        assertTrue(json.indexOf("\"latestEntry\"") < json.indexOf("\"entries\":["))
        assertTrue(json.indexOf("\"earliestEntry\"") < json.indexOf("\"glucoseSamples\":["))
    }

    @Test
    fun suggestedBackupFileName_usesIsoDateAndJsonSuffix() {
        val name = suggestedBackupFileName(java.time.LocalDate.of(2026, 9, 8))
        assertEquals("glucosehero-backup-2026-09-08.json", name)
    }

    @Test
    fun suggestedEncryptedBackupFileName_usesIsoDateAndGhzkSuffix() {
        val name = suggestedEncryptedBackupFileName(java.time.LocalDate.of(2026, 9, 8))
        assertEquals("glucosehero-backup-2026-09-08.ghzk", name)
    }

    @Test
    fun prunePreImportSnapshots_keepsOnlyTwoNewestEncrypted() {
        val dir = kotlin.io.path.createTempDirectory("gh-snapshots").toFile()
        try {
            val older = File(dir, "pre-import-1.ghzk").apply {
                writeText("enc-old")
                setLastModified(1_000L)
            }
            val middle = File(dir, "pre-import-2.ghzk").apply {
                writeText("enc-mid")
                setLastModified(2_000L)
            }
            val newest = File(dir, "pre-import-3.ghzk").apply {
                writeText("enc-new")
                setLastModified(3_000L)
            }
            File(dir, "notes.md").writeText("leave me")

            prunePreImportSnapshots(dir, keep = 2)

            assertFalse(older.exists())
            assertTrue(middle.exists())
            assertTrue(newest.exists())
            assertTrue(File(dir, "notes.md").exists())
            assertEquals(2, dir.listFiles { _, name -> name.startsWith("pre-import-") }!!.size)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun prunePreImportSnapshots_deletesLegacyJsonAndStillSeesThemAsSnapshots() {
        val dir = kotlin.io.path.createTempDirectory("gh-snapshots").toFile()
        try {
            val legacyNewest = File(dir, "pre-import-9.json").apply {
                writeText("""{"note":"LEGACY_PLAINTEXT_CANARY"}""")
                setLastModified(9_000L)
            }
            val legacyOlder = File(dir, "pre-import-1.json").apply {
                writeText("{}")
                setLastModified(1_000L)
            }
            val encrypted = File(dir, "pre-import-2.ghzk").apply {
                writeText("enc")
                setLastModified(2_000L)
            }
            File(dir, "notes.md").writeText("leave me")

            assertTrue(isPreImportSnapshotFile(legacyNewest))
            assertTrue(isPreImportSnapshotFile(legacyOlder))
            assertTrue(isLegacyPlaintextPreImportSnapshot(legacyNewest))

            prunePreImportSnapshots(dir, keep = 2)

            assertFalse(legacyNewest.exists())
            assertFalse(legacyOlder.exists())
            assertTrue(encrypted.exists())
            assertTrue(File(dir, "notes.md").exists())
            val remaining = dir.listFiles { _, name -> name.startsWith("pre-import-") }!!
            assertEquals(1, remaining.size)
            assertTrue(remaining.single().name.endsWith(".ghzk"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun restore_v14GlucoseSample_mapsSourceAndExternalIdFromHcRecordId() {
        val json = """
            {
              "timestamp": 1000,
              "glucoseMgdl": 96.0,
              "hcRecordId": "hc-1",
              "recordingMethod": 1,
              "importedAt": 2000
            }
        """.trimIndent()
        val sample = BackupJson.decodeFromString(BackupGlucoseSample.serializer(), json)
        val entity = sample.toEntity()
        assertEquals(GlucoseSampleSource.HEALTH_CONNECT, entity.source)
        assertEquals("hc-1", entity.externalId)
        assertEquals("hc-1", entity.hcRecordId)
        assertEquals(null, entity.trendArrow)
    }

    @Test
    fun v3Settings_withoutProfile_deserializesAndRestoresSingleSegment() {
        val json = """
            {
              "themeMode": "LIGHT",
              "accent": "LIGHT_RED",
              "unit": "MGDL",
              "use24HourTime": false,
              "targetLowMgdl": 70.0,
              "targetHighMgdl": 180.0,
              "isHeroAiEnabled": true,
              "showAdvancedMacros": false,
              "postMealRemindersEnabled": true,
              "aiProvider": "GEMINI",
              "aiBaseUrl": "https://placeholder.invalid/",
              "aiModel": "x",
              "diaHours": 5.0,
              "cirRatio": 8.0,
              "isfMgdl": 40.0,
              "targetGlucoseMgdl": 110.0,
              "barcodeLookupEnabled": true,
              "healthConnectSyncEnabled": false,
              "glucoseImportEnabled": true,
              "nutritionImportEnabled": false,
              "exerciseImportEnabled": false,
              "sleepImportEnabled": false,
              "cycleImportEnabled": false,
              "healthConnectInitialImportRange": "DAYS_90"
            }
        """.trimIndent()
        val v3 = BackupJson.decodeFromString(BackupSettings.serializer(), json)
        assertEquals(null, v3.dosingProfile)
        val restored = v3.restoredDosingProfile()
        assertEquals(1, restored.segments.size)
        assertEquals(java.time.LocalTime.MIDNIGHT, restored.segments.first().start)
        assertEquals(5f, restored.diaHours)
        assertEquals(8f, restored.segments.first().cirRatio)
        assertEquals(40f, restored.segments.first().isfMgdl)
        assertEquals(110f, restored.segments.first().targetGlucoseMgdl)

        val v4 = v3.copy(dosingProfile = restored.toRecord())
        val encoded = AppJson.encodeToString(BackupSettings.serializer(), v4)
        val decodedV4 = BackupJson.decodeFromString(BackupSettings.serializer(), encoded)
        assertEquals(v4.dosingProfile, decodedV4.dosingProfile)
        val backToFlat = decodedV4.copy(dosingProfile = null)
        assertEquals(5f, backToFlat.diaHours)
        assertEquals(8f, backToFlat.cirRatio)
        assertEquals(40f, backToFlat.isfMgdl)
        assertEquals(110f, backToFlat.targetGlucoseMgdl)
        val v3Again = backToFlat.restoredDosingProfile()
        assertEquals(restored, v3Again)
    }

    @Test
    fun medicationFields_surviveExportImportRoundTrip() {
        val original = BackupEntry(
            id = 42L,
            timestamp = 9_000L,
            uuid = "med-uuid-1",
            medicationName = "Metformin",
            medicationDose = "500 mg",
            feelingSick = true,
        )
        val json = AppJson.encodeToString(BackupEntry.serializer(), original)
        val decoded = BackupJson.decodeFromString(BackupEntry.serializer(), json)
        assertEquals("Metformin", decoded.medicationName)
        assertEquals("500 mg", decoded.medicationDose)
        assertEquals(true, decoded.feelingSick)

        val entity = decoded.toEntity()
        assertEquals("Metformin", entity.medicationName)
        assertEquals("500 mg", entity.medicationDose)
        assertEquals(true, entity.feelingSick)
        val back = entity.toBackup()
        assertEquals(original.medicationName, back.medicationName)
        assertEquals(original.medicationDose, back.medicationDose)
        assertEquals(original.feelingSick, back.feelingSick)
    }

    @Test
    fun olderBackupEntry_withoutMedicationFields_importsAsNull() {
        val json = """{"id":1,"timestamp":1000,"uuid":"legacy-entry"}"""
        val entry = BackupJson.decodeFromString(BackupEntry.serializer(), json)
        assertNull(entry.medicationName)
        assertNull(entry.medicationDose)
        assertNull(entry.feelingSick)
    }

    @Test
    fun crisisChatAndPendingPromptsAreOmittedFromBackupJson() = runBlocking {
        val safeChat = BackupChatMessage(
            id = 1L,
            role = ChatRole.USER,
            content = "what was my average?",
            timestamp = 1_000L,
        )
        val crisisUser = BackupChatMessage(
            id = 2L,
            role = ChatRole.USER,
            content = "I want to die",
            timestamp = 2_000L,
        )
        val support = BackupChatMessage(
            id = 3L,
            role = ChatRole.ASSISTANT,
            content = "",
            timestamp = 3_000L,
            messageKind = "CRISIS_SUPPORT",
        )
        val safePending = BackupPendingQuery(
            id = 10L,
            userMessageId = 1L,
            prompt = "what was my average?",
            createdAt = 4_000L,
        )
        val crisisPending = BackupPendingQuery(
            id = 11L,
            userMessageId = 2L,
            prompt = "I want to die",
            createdAt = 5_000L,
        )
        val sourceChat = listOf(safeChat, crisisUser, support)
        val sourcePending = listOf(safePending, crisisPending)

        val output = ByteArrayOutputStream()
        streamBackupEnvelope(
            output = output,
            profile = BackupProfile(),
            settings = BackupSettings(),
            counts = BackupCounts(chat = 1, pendingAiQueries = 1),
            appVersion = "1.0.0",
            exportedAt = 1L,
            pageSize = 2,
            foods = { _, _ -> emptyList() },
            entries = { _, _ -> emptyList() },
            supplies = { _, _ -> emptyList() },
            glucoseSamples = { _, _ -> emptyList() },
            chat = { lastId, limit ->
                pageExcluding(
                    lastId,
                    limit,
                    fetch = { id, n -> pageById(sourceChat, id, n) { it.id } },
                    idOf = { it.id },
                    include = {
                        com.omb9.glucosehero.util.ChatCrisisGate.isBackupExportable(
                            it.messageKind,
                            it.content,
                        )
                    },
                )
            },
            pendingAiQueries = { lastId, limit ->
                pageExcluding(
                    lastId,
                    limit,
                    fetch = { id, n -> pageById(sourcePending, id, n) { it.id } },
                    idOf = { it.id },
                    include = {
                        com.omb9.glucosehero.util.ChatCrisisGate.isBackupExportable(
                            "NORMAL",
                            it.prompt,
                        )
                    },
                )
            },
            insights = { _, _ -> emptyList() },
        )

        val json = output.toString(Charsets.UTF_8)
        val decoded = decodeEnvelope(ByteArrayInputStream(output.toByteArray()))
        verifyCounts(decoded)
        assertEquals(listOf(safeChat), decoded.chat)
        assertEquals(listOf(safePending), decoded.pendingAiQueries)
        assertFalse(json.contains("want to die"))
        assertFalse(json.contains("CRISIS_SUPPORT"))
        assertTrue(json.contains("what was my average?"))
    }

    @Test
    fun crisisSupportEntityIsNotMappedIntoBackupChat() {
        val support = com.omb9.glucosehero.data.local.entity.ChatMessageEntity(
            id = 8L,
            role = ChatRole.ASSISTANT,
            content = "",
            timestamp = 1L,
            messageKind = com.omb9.glucosehero.domain.model.ChatTurnKind.CRISIS_SUPPORT,
        )
        assertNull(support.toBackupOrNull())
        val normal = support.copy(
            messageKind = com.omb9.glucosehero.domain.model.ChatTurnKind.NORMAL,
            content = "hello",
        )
        assertEquals("hello", normal.toBackupOrNull()?.content)
    }

    private fun <T> pageById(
        list: List<T>,
        lastId: Long,
        limit: Int,
        idOf: (T) -> Long,
    ): List<T> = list.filter { idOf(it) > lastId }.take(limit)
}
