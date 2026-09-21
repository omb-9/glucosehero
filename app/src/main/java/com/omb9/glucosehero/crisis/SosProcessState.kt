package com.omb9.glucosehero.crisis

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * Shared process-foreground signal for SOS UI and SMS handoff.
 *
 * Android 10+ silently drops [android.content.Context.startActivity] from a
 * background process: it does not throw. [HypoSosManager] already used this
 * STARTED check before opening the prompt; SMS fallback must use the same
 * signal so a blocked composer is not recorded as a successful handoff.
 */
object SosProcessState {
    fun isStarted(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(Lifecycle.State.STARTED)
}
