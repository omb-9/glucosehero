package com.omb9.glucosehero.domain.repository

import com.omb9.glucosehero.domain.model.AccentColor
import com.omb9.glucosehero.domain.model.AiConfig
import com.omb9.glucosehero.domain.model.AiProvider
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
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<UserSettings>
    val needsGlucoseUnitChoice: Flow<Boolean>

    /** True while the first-run welcome guide should cover the app. */
    val needsOnboarding: Flow<Boolean>
    val aiConfig: Flow<AiConfig>
    val profile: Flow<UserProfile>
    val bolusSettings: Flow<BolusSettings>
    val dosingProfile: Flow<DosingProfileLoad>

    suspend fun profileSnapshot(): UserProfile

    /** Reads the latest config from DataStore without decrypting the API key. */
    suspend fun aiConfigSnapshot(): AiConfig

    /** Insulin-dosing parameters (DIA, CIR, ISF, target glucose). Convenience only. */
    suspend fun bolusSettingsSnapshot(): BolusSettings

    /**
     * Stored time-of-day profile. Dosing paths must resolve from this and
     * refuse when [DosingProfileLoad.Invalid].
     *
     * FEATURE: dosing-profiles
     */
    suspend fun dosingProfileSnapshot(): DosingProfileLoad

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAccent(accent: AccentColor)
    suspend fun setUnit(unit: GlucoseUnit)
    suspend fun setUse24HourTime(enabled: Boolean)

    /**
     * First-run only: seed 24-hour time from the system formatter and, for new
     * installs, leave [needsGlucoseUnitChoice] true until [completeFirstRun].
     * Existing users are not modified.
     */
    suspend fun seedFirstRunDefaultsIfNeeded(use24HourTime: Boolean)

    /** Persists the explicit first-run glucose unit and closes the prompt. */
    suspend fun completeFirstRun(unit: GlucoseUnit)

    /**
     * Finishes the welcome guide: persists the confirmed glucose unit, closes
     * first run, and hides the guide until [resetOnboarding].
     */
    suspend fun completeOnboarding(unit: GlucoseUnit)

    /** Shows the welcome guide again (Settings, "Show welcome guide again"). */
    suspend fun resetOnboarding()

    suspend fun setIsHeroAiEnabled(enabled: Boolean)
    suspend fun setShowAdvancedMacros(enabled: Boolean)
    suspend fun setPostMealRemindersEnabled(enabled: Boolean)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setSendMealPhotosToHeroAi(enabled: Boolean)

    suspend fun setReasoningEffort(effort: ReasoningEffort)

    suspend fun setProfileTarget(target: ProfileTarget)
    suspend fun setProfileName(name: String)
    suspend fun setProfileAge(age: Int?)
    suspend fun setProfileDiabetesType(type: String?)
    suspend fun setProfileHeightCm(heightCm: Float?)
    suspend fun setProfileWeightKg(weightKg: Float?)

    suspend fun setTargetRange(lowMgdl: Float, highMgdl: Float)

    suspend fun setDiaHours(diaHours: Float)
    suspend fun setCirRatio(ratio: Float)
    suspend fun setIsfMgdl(isf: Float)
    suspend fun setTargetGlucoseMgdl(target: Float)
    suspend fun setDosingProfile(profile: DosingProfile)

    suspend fun setAiProvider(provider: AiProvider)
    suspend fun setAiBaseUrl(url: String)
    suspend fun setAiModel(model: String)

    /** Encrypts via Android KeyStore before persisting. Blank clears the key. */
    suspend fun setApiKey(plainKey: String)

    /**
     * Reads the latest config from DataStore and decrypts the key in memory.
     * Called per-request so provider switches apply immediately.
     * @throws com.omb9.glucosehero.domain.model.ApiKeyMissingException
     */
    suspend fun resolveAiConfig(): ResolvedAiConfig
}
