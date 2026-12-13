package com.omb9.glucosehero.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.omb9.glucosehero.R
import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.ui.components.GlucoseHeroCard
import com.omb9.glucosehero.ui.theme.Spacing
import com.omb9.glucosehero.util.Formatters

/** Number of steps in the welcome guide. Kept at four or fewer by design. */
internal const val ONBOARDING_STEP_COUNT = 4

private const val STEP_DISCLAIMER = 0
private const val STEP_UNIT_AND_RANGE = 1
private const val STEP_PRIVACY = 2
private const val STEP_OPTIONAL_SETUP = 3

/** Same bounds as the target range slider in Settings, Glucose & Targets. */
private val TargetRangeBoundsMgdl = 40f..300f

/** Optional destination picked on the last step. Null means "Skip for now". */
enum class OnboardingDestination {
    HEALTH_CONNECT,
    DATA_SOURCES,
    HERO_AI,
}

@Immutable
data class OnboardingResult(
    val unit: GlucoseUnit,
    val targetLowMgdl: Float,
    val targetHighMgdl: Float,
    /** False when the user left the range untouched, so nothing new is written. */
    val targetRangeChanged: Boolean,
    val destination: OnboardingDestination?,
)

/**
 * Full-screen first-run welcome guide, shown on top of the app. Replaces the
 * old blocking glucose unit dialog.
 *
 * 1. Medical disclaimer, acknowledged with "I understand".
 * 2. Glucose unit and target range.
 * 3. Data stays on the device, no account, where to export.
 * 4. Optional setup shortcuts, or "Skip for now".
 *
 * The caller persists [OnboardingResult] and, if a destination was picked,
 * navigates there. Nothing on the last step is required.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingFlow(
    initialUnit: GlucoseUnit,
    initialTargetLowMgdl: Float,
    initialTargetHighMgdl: Float,
    onFinish: (OnboardingResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(STEP_DISCLAIMER) }
    // Keyed on the initial values: the caller derives them from separate
    // settings flows that can settle a frame apart when the guide first
    // appears. Nothing writes these settings until the guide finishes, so the
    // keys do not change under a user's in-progress choice.
    var selectedUnit by rememberSaveable(initialUnit) { mutableStateOf(initialUnit) }
    var targetLow by rememberSaveable(initialTargetLowMgdl) {
        mutableFloatStateOf(initialTargetLowMgdl)
    }
    var targetHigh by rememberSaveable(initialTargetHighMgdl) {
        mutableFloatStateOf(initialTargetHighMgdl)
    }
    var finished by rememberSaveable { mutableStateOf(false) }

    val finish: (OnboardingDestination?) -> Unit = { destination ->
        // Guards a double tap from navigating twice while the flag is written.
        if (!finished) {
            finished = true
            onFinish(
                OnboardingResult(
                    unit = selectedUnit,
                    targetLowMgdl = targetLow,
                    targetHighMgdl = targetHigh,
                    targetRangeChanged = targetLow != initialTargetLowMgdl ||
                        targetHigh != initialTargetHighMgdl,
                    destination = destination,
                ),
            )
        }
    }

    // Back steps through the guide. On the first step it falls through to the
    // activity, matching how the old dialog could not be dismissed into the app.
    BackHandler(enabled = step > STEP_DISCLAIMER) { step -= 1 }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            OnboardingBottomBar(
                step = step,
                onBack = { step -= 1 },
                onNext = { step += 1 },
                onSkip = { finish(null) },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = Spacing.xl),
        ) {
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = stringResource(
                    R.string.onboarding_step_progress,
                    step + 1,
                    ONBOARDING_STEP_COUNT,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / ONBOARDING_STEP_COUNT },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.xl))
            // A fresh scroll position per step, so a long step does not open
            // the next one halfway down.
            key(step) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    when (step) {
                        STEP_DISCLAIMER -> DisclaimerStep()
                        STEP_UNIT_AND_RANGE -> UnitAndRangeStep(
                            unit = selectedUnit,
                            targetLowMgdl = targetLow,
                            targetHighMgdl = targetHigh,
                            onUnitChange = { selectedUnit = it },
                            onTargetRangeChange = { low, high ->
                                targetLow = low
                                targetHigh = high
                            },
                        )
                        STEP_PRIVACY -> PrivacyStep()
                        else -> OptionalSetupStep(onOpen = { finish(it) })
                    }
                    Spacer(Modifier.height(Spacing.xl))
                }
            }
        }
    }
}

@Composable
private fun OnboardingBottomBar(
    step: Int,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        horizontalArrangement = Arrangement.End,
    ) {
        if (step == STEP_DISCLAIMER) {
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.onboarding_disclaimer_accept))
            }
        } else {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.onboarding_back))
            }
            Spacer(Modifier.weight(1f))
            if (step == STEP_OPTIONAL_SETUP) {
                Button(onClick = onSkip) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            } else {
                Button(onClick = onNext) {
                    Text(stringResource(R.string.onboarding_continue))
                }
            }
        }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun StepBody(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DisclaimerStep() {
    StepTitle(stringResource(R.string.onboarding_disclaimer_title))
    StepBody(stringResource(R.string.onboarding_disclaimer_intro))
    Spacer(Modifier.height(Spacing.lg))
    GlucoseHeroCard(modifier = Modifier.fillMaxWidth()) {
        // Same source as the disclaimer in Settings (About and Hero AI).
        Text(
            text = stringResource(R.string.settings_disclaimer),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitAndRangeStep(
    unit: GlucoseUnit,
    targetLowMgdl: Float,
    targetHighMgdl: Float,
    onUnitChange: (GlucoseUnit) -> Unit,
    onTargetRangeChange: (Float, Float) -> Unit,
) {
    StepTitle(stringResource(R.string.onboarding_unit_title))
    StepBody(stringResource(R.string.onboarding_unit_body))
    Spacer(Modifier.height(Spacing.lg))
    Text(
        text = stringResource(R.string.onboarding_unit_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.sm))
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        GlucoseUnit.entries.forEachIndexed { index, glucoseUnit ->
            SegmentedButton(
                selected = unit == glucoseUnit,
                onClick = { onUnitChange(glucoseUnit) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = GlucoseUnit.entries.size,
                ),
            ) {
                Text(glucoseUnit.label)
            }
        }
    }

    Spacer(Modifier.height(Spacing.xl))

    var rangeValue by remember(targetLowMgdl, targetHighMgdl) {
        mutableStateOf(targetLowMgdl..targetHighMgdl)
    }
    Text(
        text = stringResource(
            R.string.onboarding_range_label,
            Formatters.glucose(rangeValue.start.toDouble(), unit),
            Formatters.glucose(rangeValue.endInclusive.toDouble(), unit),
            unit.label,
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RangeSlider(
        value = rangeValue,
        onValueChange = { rangeValue = it },
        onValueChangeFinished = {
            onTargetRangeChange(rangeValue.start, rangeValue.endInclusive)
        },
        valueRange = TargetRangeBoundsMgdl,
    )
    Spacer(Modifier.height(Spacing.sm))
    Text(
        text = stringResource(R.string.onboarding_range_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PrivacyStep() {
    StepTitle(stringResource(R.string.onboarding_privacy_title))
    StepBody(stringResource(R.string.onboarding_privacy_storage))
    Spacer(Modifier.height(Spacing.md))
    StepBody(stringResource(R.string.onboarding_privacy_hero_ai))
    Spacer(Modifier.height(Spacing.md))
    StepBody(stringResource(R.string.onboarding_privacy_export))
}

@Composable
private fun OptionalSetupStep(
    onOpen: (OnboardingDestination) -> Unit,
) {
    StepTitle(stringResource(R.string.onboarding_setup_title))
    StepBody(stringResource(R.string.onboarding_setup_body))
    Spacer(Modifier.height(Spacing.xl))
    SetupButton(
        label = stringResource(R.string.onboarding_setup_health_connect),
        onClick = { onOpen(OnboardingDestination.HEALTH_CONNECT) },
    )
    Spacer(Modifier.height(Spacing.md))
    SetupButton(
        label = stringResource(R.string.onboarding_setup_data_sources),
        onClick = { onOpen(OnboardingDestination.DATA_SOURCES) },
    )
    Spacer(Modifier.height(Spacing.md))
    SetupButton(
        label = stringResource(R.string.onboarding_setup_hero_ai),
        onClick = { onOpen(OnboardingDestination.HERO_AI) },
    )
}

@Composable
private fun SetupButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label)
    }
}
