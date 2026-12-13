package com.omb9.glucosehero.data.repository

import com.omb9.glucosehero.data.local.datastore.SettingsDataStore
import com.omb9.glucosehero.data.local.db.EntryDao
import com.omb9.glucosehero.data.local.db.GlucoseSampleDao
import com.omb9.glucosehero.data.security.KeystoreManager
import com.omb9.glucosehero.domain.model.AccentColor
import com.omb9.glucosehero.domain.model.AiConfig
import com.omb9.glucosehero.domain.model.AiProvider
import com.omb9.glucosehero.domain.model.ApiKeyMissingException
import com.omb9.glucosehero.domain.model.BolusSettings
import com.omb9.glucosehero.domain.model.DosingProfile
import com.omb9.glucosehero.domain.model.DosingProfileLoad
import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.domain.model.ProfileTarget
import com.omb9.glucosehero.domain.model.ReasoningEffort
import com.omb9.glucosehero.domain.model.ResolvedAiConfig
import com.omb9.glucosehero.domain.model.ThemeMode
import com.omb9.glucosehero.domain.model.UserProfile
import com.omb9.glucosehero.domain.model.UserSettings
import com.omb9.glucosehero.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: SettingsDataStore,
    private val keystoreManager: KeystoreManager,
    private val entryDao: EntryDao,
    private val glucoseSampleDao: GlucoseSampleDao,
) : SettingsRepository {

    override val settings: Flow<UserSettings> = dataStore.settings
    override val needsGlucoseUnitChoice: Flow<Boolean> = dataStore.needsGlucoseUnitChoice
    override val needsOnboarding: Flow<Boolean> = dataStore.needsOnboarding
    override val aiConfig: Flow<AiConfig> = dataStore.aiConfig
    override val profile: Flow<UserProfile> = dataStore.profile
    override val bolusSettings: Flow<BolusSettings> = dataStore.bolusSettings
    override val dosingProfile: Flow<DosingProfileLoad> = dataStore.dosingProfile

    override suspend fun profileSnapshot(): UserProfile = dataStore.profileSnapshot()

    override suspend fun aiConfigSnapshot(): AiConfig = dataStore.aiConfigSnapshot()

    override suspend fun bolusSettingsSnapshot(): BolusSettings = dataStore.bolusSettingsSnapshot()

    override suspend fun dosingProfileSnapshot(): DosingProfileLoad =
        dataStore.dosingProfileSnapshot()

    override suspend fun setThemeMode(mode: ThemeMode) = dataStore.setThemeMode(mode)
    override suspend fun setAccent(accent: AccentColor) = dataStore.setAccent(accent)
    override suspend fun setUnit(unit: GlucoseUnit) = dataStore.setUnit(unit)
    override suspend fun setUse24HourTime(enabled: Boolean) = dataStore.setUse24HourTime(enabled)

    override suspend fun seedFirstRunDefaultsIfNeeded(use24HourTime: Boolean) {
        val hasExistingUserData = entryDao.countAll() > 0 || glucoseSampleDao.count() > 0
        dataStore.seedFirstRunDefaults(use24HourTime, hasExistingUserData)
    }

    override suspend fun completeFirstRun(unit: GlucoseUnit) = dataStore.completeFirstRun(unit)
    override suspend fun completeOnboarding(unit: GlucoseUnit) = dataStore.completeOnboarding(unit)
    override suspend fun resetOnboarding() = dataStore.resetOnboarding()
    override suspend fun setIsHeroAiEnabled(enabled: Boolean) = dataStore.setIsHeroAiEnabled(enabled)
    override suspend fun setShowAdvancedMacros(enabled: Boolean) = dataStore.setShowAdvancedMacros(enabled)
    override suspend fun setPostMealRemindersEnabled(enabled: Boolean) =
        dataStore.setPostMealRemindersEnabled(enabled)

    override suspend fun setNotificationsEnabled(enabled: Boolean) =
        dataStore.setNotificationsEnabled(enabled)

    override suspend fun setSendMealPhotosToHeroAi(enabled: Boolean) =
        dataStore.setSendMealPhotosToHeroAi(enabled)

    override suspend fun setReasoningEffort(effort: ReasoningEffort) =
        dataStore.setReasoningEffort(effort)

    override suspend fun setProfileTarget(target: ProfileTarget) =
        dataStore.setProfileTarget(target)

    override suspend fun setProfileName(name: String) = dataStore.setProfileName(name)

    override suspend fun setProfileAge(age: Int?) = dataStore.setProfileAge(age)

    override suspend fun setProfileDiabetesType(type: String?) =
        dataStore.setProfileDiabetesType(type)

    override suspend fun setProfileHeightCm(heightCm: Float?) =
        dataStore.setProfileHeightCm(heightCm)

    override suspend fun setProfileWeightKg(weightKg: Float?) =
        dataStore.setProfileWeightKg(weightKg)

    override suspend fun setTargetRange(lowMgdl: Float, highMgdl: Float) =
        dataStore.setTargetRange(lowMgdl, highMgdl)

    override suspend fun setDiaHours(diaHours: Float) = dataStore.setDiaHours(diaHours)
    override suspend fun setCirRatio(ratio: Float) = dataStore.setCirRatio(ratio)
    override suspend fun setIsfMgdl(isf: Float) = dataStore.setIsfMgdl(isf)
    override suspend fun setTargetGlucoseMgdl(target: Float) = dataStore.setTargetGlucoseMgdl(target)
    override suspend fun setDosingProfile(profile: DosingProfile) = dataStore.setDosingProfile(profile)

    override suspend fun setAiProvider(provider: AiProvider) = dataStore.setAiProvider(provider)
    override suspend fun setAiBaseUrl(url: String) = dataStore.setAiBaseUrl(url)
    override suspend fun setAiModel(model: String) = dataStore.setAiModel(model)

    override suspend fun setApiKey(plainKey: String) {
        val trimmed = plainKey.trim()
        val encrypted = if (trimmed.isEmpty()) {
            null
        } else {
            // Keystore generate/encrypt can block; never hold Main across it.
            withContext(Dispatchers.IO) { keystoreManager.encrypt(trimmed) }
        }
        dataStore.setEncryptedApiKey(encrypted)
    }

    override suspend fun resolveAiConfig(): ResolvedAiConfig {
        val config = dataStore.aiConfigSnapshot()
        val encrypted = dataStore.encryptedApiKey()
        val key = when {
            // Decrypt failures (corrupt blob, invalidated KeyStore key) are
            // translated into ApiKeyMissingException: it is IOException-typed,
            // so it can safely cross the OkHttp interceptor boundary, and the
            // remedy — re-entering the key in Settings — is the same.
            encrypted != null -> try {
                withContext(Dispatchers.IO) { keystoreManager.decrypt(encrypted) }
            } catch (e: GeneralSecurityException) {
                throw ApiKeyMissingException(
                    "Stored API key could not be decrypted. " +
                        "Re-enter it in Settings → Hero AI → Use your own API key."
                )
            } catch (e: IllegalArgumentException) {
                throw ApiKeyMissingException(
                    "Stored API key is corrupt. Re-enter it in Settings → Hero AI → Use your own API key."
                )
            }
            // Self-hosted endpoints (Ollama, llama.cpp) typically need no key.
            config.provider == AiProvider.CUSTOM -> ""
            else -> throw ApiKeyMissingException()
        }
        return ResolvedAiConfig(
            baseUrl = config.baseUrl,
            model = config.model,
            apiKey = key,
        )
    }
}
