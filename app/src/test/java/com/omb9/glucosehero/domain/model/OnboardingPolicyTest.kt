package com.omb9.glucosehero.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingPolicyTest {

    @Test
    fun freshInstallAwaitingUnitShowsGuide() {
        assertTrue(
            OnboardingPolicy.shouldShow(
                onboardingCompleted = null,
                firstRunAction = FirstRunAction.PROMPT_UNIT,
            ),
        )
    }

    @Test
    fun existingUserWhoChoseUnitDoesNotSeeGuide() {
        // completeFirstRun (old unit dialog) or backup restore: first run done,
        // onboarding flag never written.
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingCompleted = null,
                firstRunAction = FirstRunAction.NO_OP,
            ),
        )
    }

    @Test
    fun grandfatheredInstallDoesNotSeeGuide() {
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingCompleted = null,
                firstRunAction = FirstRunAction.GRANDFATHER,
            ),
        )
    }

    @Test
    fun unseededStoreWaitsForSeedingBeforeShowing() {
        // Before seeding runs, an install with Room data but no prefs also
        // reads as SEED_TIME_AND_PROMPT_UNIT. Showing here would flash the
        // guide for a user who is about to be grandfathered.
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingCompleted = null,
                firstRunAction = FirstRunAction.SEED_TIME_AND_PROMPT_UNIT,
            ),
        )
    }

    @Test
    fun completedFlagHidesGuideInEveryState() {
        FirstRunAction.entries.forEach { action ->
            assertFalse(
                "completed flag should hide the guide for $action",
                OnboardingPolicy.shouldShow(
                    onboardingCompleted = true,
                    firstRunAction = action,
                ),
            )
        }
    }

    @Test
    fun explicitResetShowsGuideInEveryState() {
        // "Show welcome guide again" writes false on an install whose first
        // run is long finished.
        FirstRunAction.entries.forEach { action ->
            assertTrue(
                "reset flag should show the guide for $action",
                OnboardingPolicy.shouldShow(
                    onboardingCompleted = false,
                    firstRunAction = action,
                ),
            )
        }
    }
}
