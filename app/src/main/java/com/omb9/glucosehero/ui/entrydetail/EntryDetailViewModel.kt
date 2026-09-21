package com.omb9.glucosehero.ui.entrydetail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omb9.glucosehero.domain.model.ActivityIntensity
import com.omb9.glucosehero.domain.model.EntrySource
import com.omb9.glucosehero.domain.model.EntryType
import com.omb9.glucosehero.domain.model.LogEvent
import com.omb9.glucosehero.domain.model.MealContext
import com.omb9.glucosehero.domain.model.UserSettings
import com.omb9.glucosehero.domain.repository.EntryRepository
import com.omb9.glucosehero.domain.repository.SettingsRepository
import com.omb9.glucosehero.ui.glance.WidgetRefresher
import com.omb9.glucosehero.ui.log.DraftEventState
import com.omb9.glucosehero.ui.log.toLogEvent
import com.omb9.glucosehero.util.CrisisDetector
import com.omb9.glucosehero.util.Formatters
import com.omb9.glucosehero.work.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Editable form state for the log-detail screen.
 *
 * [activeCategories] is the source of truth for which sub-categories the user
 * wants on this entry (Glucose, Insulin, Meal, Activity). Note is not a
 * removable sub-category — it is a free-form field that is always editable.
 */
@Immutable
data class EntryDetailFormState(
    val isSeeded: Boolean = false,
    val loadFailed: Boolean = false,
    val isEditing: Boolean = false,
    val timestamp: Long = 0L,
    val activeCategories: ImmutableSet<EntryType> = persistentSetOf(),
    val glucose: String = "",
    val mealContext: MealContext = MealContext.NONE,
    val insulinBasal: String = "",
    val insulinBolus: String = "",
    val carbs: String = "",
    val protein: String = "",
    val fat: String = "",
    val mealDescription: String = "",
    val exerciseMinutes: String = "",
    val exerciseIntensity: ActivityIntensity = ActivityIntensity.MODERATE,
    val note: String = "",
    val moodScore: Int? = null,
    val moodLabel: String? = null,
    val medicationName: String = "",
    val medicationDose: String = "",
    val feelingSick: Boolean? = null,
    val isSaving: Boolean = false,
)

@HiltViewModel
class EntryDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val entryRepository: EntryRepository,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val widgetRefresher: WidgetRefresher,
) : ViewModel() {

    private val entryId: Long = checkNotNull(savedStateHandle["entryId"])

    val entry: StateFlow<LogEvent?> = entryRepository.observeEntry(entryId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Persisted settings, or `null` until the first DataStore value arrives.
     *
     * Deliberately *not* seeded with a fabricated [UserSettings]: seeding the form
     * against a default unit formatted a stored 110 mg/dL as "110" for an mmol/L
     * user, and because the form is never re-seeded a later save re-parsed "110"
     * as mmol/L and wrote back ~1982 mg/dL.
     */
    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _form = MutableStateFlow(EntryDetailFormState())
    val form: StateFlow<EntryDetailFormState> = _form.asStateFlow()

    /** Snapshot of the freshly seeded form, used as the "loaded entry" baseline for dirty tracking. */
    private var seededForm: EntryDetailFormState = EntryDetailFormState()

    val canSave: StateFlow<Boolean> = combine(_form, entry, settings) { form, current, settings ->
        current != null &&
            settings != null &&
            current.source != EntrySource.HEALTH_CONNECT &&
            form.isSeeded &&
            form.toDraft().toLogEvent(settings, form.timestamp) != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * True when the current form differs from the loaded entry in any way that
     * would change the persisted [LogEvent]. This compares the editable fields
     * (and timestamp) against the freshly seeded snapshot rather than tracking
     * keystrokes, so typing a character and deleting it is never "dirty".
     *
     * Health Connect entries are gated elsewhere ([onEditToggle]) and never
     * become dirty because their fields are disabled.
     */
    val isDirty: StateFlow<Boolean> = combine(_form, entry, settings) { form, current, settings ->
        current != null &&
            settings != null &&
            current.source != EntrySource.HEALTH_CONNECT &&
            form.isSeeded &&
            form.changedFrom(seededForm, settings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _saveErrors = MutableSharedFlow<Throwable>(extraBufferCapacity = 1)
    /** One-shot save failures surfaced to the UI. */
    val saveErrors: SharedFlow<Throwable> = _saveErrors.asSharedFlow()

    private val _showCrisisSupport = MutableStateFlow(false)
    /** True when the last saved journal text matched [CrisisDetector]. */
    val showCrisisSupport: StateFlow<Boolean> = _showCrisisSupport.asStateFlow()

    fun dismissCrisisSupport() {
        _showCrisisSupport.value = false
    }

    init {
        // Seed the editable form exactly once, and only once BOTH the entry and
        // the real settings have loaded. Seeding with a fabricated default unit
        // would format a stored value in the wrong unit — and, because the form
        // is never re-seeded, a later save would re-parse that string against the
        // real (different) unit and persist a corrupted glucose value. The VM
        // survives recomposition/rotation, so the user never loses in-progress
        // edits when the screen is rebuilt.
        viewModelScope.launch {
            val seeded = awaitEntryAndSettings(entry, settingsRepository.settings, 5_000L)
            if (seeded == null) {
                _form.update { it.copy(loadFailed = true) }
            } else {
                seededForm = seeded
                _form.value = seeded
            }
        }
    }

    fun onEditToggle() {
        if (entry.value?.source == EntrySource.HEALTH_CONNECT) return
        _form.update { it.copy(isEditing = !it.isEditing) }
    }

    fun onTimestampChange(timestamp: Long) {
        _form.update { it.copy(timestamp = timestamp) }
    }

    fun onAddCategory(type: EntryType) {
        _form.update { it.copy(activeCategories = (it.activeCategories + type).toImmutableSet()) }
    }

    fun onRemoveCategory(type: EntryType) {
        _form.update { state ->
            state.copy(
                activeCategories = (state.activeCategories - type).toImmutableSet(),
                glucose = if (type == EntryType.GLUCOSE) "" else state.glucose,
                mealContext = if (type == EntryType.GLUCOSE) MealContext.NONE else state.mealContext,
                insulinBasal = if (type == EntryType.INSULIN) "" else state.insulinBasal,
                insulinBolus = if (type == EntryType.INSULIN) "" else state.insulinBolus,
                carbs = if (type == EntryType.MEAL) "" else state.carbs,
                protein = if (type == EntryType.MEAL) "" else state.protein,
                fat = if (type == EntryType.MEAL) "" else state.fat,
                mealDescription = if (type == EntryType.MEAL) "" else state.mealDescription,
                exerciseMinutes = if (type == EntryType.ACTIVITY) "" else state.exerciseMinutes,
                exerciseIntensity = if (type == EntryType.ACTIVITY) {
                    ActivityIntensity.MODERATE
                } else {
                    state.exerciseIntensity
                },
                medicationName = if (type == EntryType.MEDICATION) "" else state.medicationName,
                medicationDose = if (type == EntryType.MEDICATION) "" else state.medicationDose,
            )
        }
    }

    fun onGlucoseChange(value: String) { _form.update { it.copy(glucose = value) } }
    fun onMealContextChange(value: MealContext) { _form.update { it.copy(mealContext = value) } }
    fun onInsulinBasalChange(value: String) { _form.update { it.copy(insulinBasal = value) } }
    fun onInsulinBolusChange(value: String) { _form.update { it.copy(insulinBolus = value) } }
    fun onCarbsChange(value: String) { _form.update { it.copy(carbs = value) } }
    fun onProteinChange(value: String) { _form.update { it.copy(protein = value) } }
    fun onFatChange(value: String) { _form.update { it.copy(fat = value) } }
    fun onMealDescriptionChange(value: String) { _form.update { it.copy(mealDescription = value) } }
    fun onExerciseMinutesChange(value: String) { _form.update { it.copy(exerciseMinutes = value) } }
    fun onExerciseIntensityChange(value: ActivityIntensity) {
        _form.update { it.copy(exerciseIntensity = value) }
    }
    fun onNoteChange(value: String) { _form.update { it.copy(note = value) } }

    fun onMoodScoreChange(value: Int?) {
        _form.update {
            it.copy(
                moodScore = value,
                moodLabel = if (value == null) null else it.moodLabel,
            )
        }
    }

    fun onMoodLabelChange(value: String?) {
        _form.update { it.copy(moodLabel = value) }
    }

    fun onMedicationNameChange(value: String) {
        _form.update { it.copy(medicationName = value) }
    }

    fun onMedicationDoseChange(value: String) {
        _form.update { it.copy(medicationDose = value) }
    }

    fun setFeelingSick(feelingSick: Boolean) {
        _form.update { it.copy(feelingSick = if (feelingSick) true else null) }
    }

    /**
     * Builds the domain event this form would persist, or null when the form
     * is not seed yet, the underlying entity is missing, or a typed value is
     * unparsable. This is the same validator [com.omb9.glucosehero.ui.log.toLogEvent]
     * used by the new-entry sheet, so detail edits and new entries can never
     * disagree about what is savable.
     */
    fun buildUpdatedEvent(): LogEvent? {
        val current = entry.value ?: return null
        val settings = settings.value ?: return null
        if (!_form.value.isSeeded) return null
        return _form.value.toDraft().toLogEvent(settings, _form.value.timestamp)
            ?.copy(id = current.id)
            ?.withSystemOwnedColumnsFrom(current)
    }

    fun save(onDone: () -> Unit) {
        val current = entry.value ?: return
        val settings = settings.value ?: return
        val formState = _form.value
        if (current.source == EntrySource.HEALTH_CONNECT) return
        if (formState.isSaving || !formState.isSeeded) return

        val updated = formState.toDraft()
            .toLogEvent(settings, formState.timestamp)
            ?.copy(id = current.id)
            ?.withSystemOwnedColumnsFrom(current)
            ?: return

        val isCrisis = CrisisDetector.isCrisis(updated.note)
        _form.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            var saved = false
            try {
                entryRepository.update(updated)
                if (updated.glucoseMgdl != null) {
                    reminderScheduler.cancelPostMealCheck()
                }
                reminderScheduler.schedulePostMealCheck(updated)
                saved = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _saveErrors.emit(e)
            } finally {
                _form.update { it.copy(isSaving = false) }
            }
            if (saved) {
                widgetRefresher.refresh()
                if (isCrisis) {
                    _showCrisisSupport.value = true
                } else {
                    onDone()
                }
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                entry.value?.let { reminderScheduler.cancelIfTriggering(it) }
                entryRepository.delete(entryId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _saveErrors.emit(e)
                return@launch
            }
            widgetRefresher.refresh()
            onDone()
        }
    }

    /**
     * Compares an editable form against the freshly seeded baseline to decide
     * whether the user has made a real change. Compares the *parsed* [LogEvent]
     * the form would persist, so a cosmetic edit like "120" → "0120" (same
     * glucose) still counts as unchanged.
     *
     * System-owned columns (`uuid`, `hcRecordId`, `endTime`, `source`) are
     * stripped before comparison: each [com.omb9.glucosehero.ui.log.toLogEvent]
     * call mints a new uuid, and the form never edits those fields.
     */
    private fun EntryDetailFormState.changedFrom(
        baseline: EntryDetailFormState,
        settings: UserSettings,
    ): Boolean {
        val currentEvent = this.toDraft().toLogEvent(settings, this.timestamp)
        val baselineEvent = baseline.toDraft().toLogEvent(settings, baseline.timestamp)
        return userEditableFieldsDiffer(currentEvent, baselineEvent)
    }
}

/** Copies identity columns that the detail form does not edit. */
internal fun LogEvent.withSystemOwnedColumnsFrom(stored: LogEvent): LogEvent = copy(
    source = stored.source,
    uuid = stored.uuid,
    hcRecordId = stored.hcRecordId,
    endTime = stored.endTime,
)

/**
 * True when two parsed events differ on user-editable columns. Ignores
 * `uuid` / `hcRecordId` / `endTime` / `source` so a freshly minted uuid does
 * not make an unchanged form look dirty.
 */
internal fun userEditableFieldsDiffer(current: LogEvent?, baseline: LogEvent?): Boolean {
    fun LogEvent?.normalized(): LogEvent? = this?.copy(
        uuid = "",
        hcRecordId = null,
        endTime = null,
        source = EntrySource.MANUAL,
    )
    return current.normalized() != baseline.normalized()
}

/**
 * Builds the freshly seeded detail form for [event] using the *real* [settings].
 * Pure and Android-free so the seeding rule can be unit-tested without standing
 * up the ViewModel's Context-bound collaborators.
 */
internal fun seedEntryDetailForm(event: LogEvent, settings: UserSettings): EntryDetailFormState =
    EntryDetailFormState(
        isSeeded = true,
        timestamp = event.timestamp,
        activeCategories = event.presentCategories(),
        glucose = event.glucoseMgdl?.let { Formatters.glucose(it, settings.unit) } ?: "",
        mealContext = event.mealContext ?: MealContext.NONE,
        insulinBasal = event.insulinBasalUnits?.let(::trimDouble) ?: "",
        insulinBolus = event.insulinBolusUnits?.let(::trimDouble) ?: "",
        carbs = event.carbsGrams?.toString() ?: "",
        protein = event.proteinGrams?.toString() ?: "",
        fat = event.fatGrams?.toString() ?: "",
        mealDescription = event.mealDescription.orEmpty(),
        exerciseMinutes = event.exerciseMinutes?.toString() ?: "",
        exerciseIntensity = event.exerciseIntensity ?: ActivityIntensity.MODERATE,
        note = event.note.orEmpty(),
        moodScore = event.moodScore,
        moodLabel = event.moodLabel,
        medicationName = event.medicationName.orEmpty(),
        medicationDose = event.medicationDose.orEmpty(),
        feelingSick = event.feelingSick,
    )

/**
 * Awaits BOTH the entry and the persisted settings before seeding.
 *
 * Seeding from the entry alone — or with a fabricated default [UserSettings] —
 * formats a stored glucose in the wrong unit and never re-seeds, so a later save
 * re-parses it against the real unit and persists a corrupted value. Returns
 * null on timeout so the caller can surface its load-failed state.
 */
internal suspend fun awaitEntryAndSettings(
    entryFlow: Flow<LogEvent?>,
    settingsFlow: Flow<UserSettings>,
    timeoutMillis: Long,
): EntryDetailFormState? {
    val loaded = withTimeoutOrNull(timeoutMillis) {
        combine(entryFlow.filterNotNull(), settingsFlow) { event, settings -> event to settings }
            .first()
    } ?: return null
    val (event, settings) = loaded
    return seedEntryDetailForm(event, settings)
}

/** Collapses the editable form into the shared draft shape the savable mapper consumes. */
internal fun EntryDetailFormState.toDraft(): DraftEventState = DraftEventState(
    activeCategory = EntryType.GLUCOSE,
    glucose = if (EntryType.GLUCOSE in activeCategories) glucose else "",
    mealContext = mealContext,
    insulinBasal = if (EntryType.INSULIN in activeCategories) insulinBasal else "",
    insulinBolus = if (EntryType.INSULIN in activeCategories) insulinBolus else "",
    carbsGrams = if (EntryType.MEAL in activeCategories) carbs else "",
    proteinGrams = if (EntryType.MEAL in activeCategories) protein else "",
    fatGrams = if (EntryType.MEAL in activeCategories) fat else "",
    mealDescription = if (EntryType.MEAL in activeCategories) mealDescription else "",
    exerciseMinutes = if (EntryType.ACTIVITY in activeCategories) exerciseMinutes else "",
    exerciseIntensity = exerciseIntensity,
    note = note,
    moodScore = moodScore,
    moodLabel = moodLabel,
    medicationName = if (EntryType.MEDICATION in activeCategories) medicationName else "",
    medicationDose = if (EntryType.MEDICATION in activeCategories) medicationDose else "",
    feelingSick = feelingSick,
)

/** Which removable sub-categories this event currently carries data for. */
private fun LogEvent.presentCategories(): ImmutableSet<EntryType> = buildSet {
    if (glucoseMgdl != null) add(EntryType.GLUCOSE)
    if (insulinBasalUnits != null || insulinBolusUnits != null) add(EntryType.INSULIN)
    if (carbsGrams != null || proteinGrams != null || fatGrams != null ||
        !mealDescription.isNullOrBlank()
    ) add(EntryType.MEAL)
    if (!medicationName.isNullOrBlank()) add(EntryType.MEDICATION)
    if (exerciseMinutes != null) add(EntryType.ACTIVITY)
}.toImmutableSet()

private fun trimDouble(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
