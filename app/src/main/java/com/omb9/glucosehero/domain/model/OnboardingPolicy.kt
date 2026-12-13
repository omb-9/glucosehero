package com.omb9.glucosehero.domain.model

/**
 * Decides whether the first-run welcome guide should be shown.
 *
 * The guide replaces the old blocking glucose unit dialog, so it appears in
 * exactly the state that dialog used to appear in ([FirstRunAction.PROMPT_UNIT]:
 * a fresh install after time seeding, before a unit is confirmed). Installs
 * that already finished first run (unit chosen, grandfathered, or restored from
 * a backup) never stored the onboarding flag and are treated as done.
 *
 * An explicit stored value always wins: true hides the guide for good, and
 * false (written by "Show welcome guide again" in Settings) shows it again.
 */
object OnboardingPolicy {

    fun shouldShow(
        onboardingCompleted: Boolean?,
        firstRunAction: FirstRunAction,
    ): Boolean = when (onboardingCompleted) {
        true -> false
        false -> true
        null -> firstRunAction == FirstRunAction.PROMPT_UNIT
    }
}
