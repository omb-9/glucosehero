package com.omb9.glucosehero.ui.navigation

/**
 * Maps the action of the intent that launched [com.omb9.glucosehero.MainActivity]
 * to the route the app should open on.
 *
 * Health Connect opens the app's privacy screen when the user taps the privacy
 * policy link on its permissions screen. Android 13 and lower (the Health
 * Connect app) sends [ACTION_SHOW_PERMISSIONS_RATIONALE] to MainActivity.
 * Android 14 and higher (the platform module) sends [ACTION_VIEW_PERMISSION_USAGE]
 * to the ViewPermissionUsageActivity alias, which also targets MainActivity.
 * Both open [Routes.HEALTH_DATA_PRIVACY].
 *
 * Pure function on a plain String so it can be unit tested without an
 * Android Intent.
 */
object LaunchIntentRoutes {
    const val ACTION_SHOW_PERMISSIONS_RATIONALE = "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"
    const val ACTION_VIEW_PERMISSION_USAGE = "android.intent.action.VIEW_PERMISSION_USAGE"

    /** The route to open for [action], or null when the action has no dedicated screen. */
    fun routeForAction(action: String?): String? = when (action) {
        ACTION_SHOW_PERMISSIONS_RATIONALE,
        ACTION_VIEW_PERMISSION_USAGE,
        -> Routes.HEALTH_DATA_PRIVACY
        else -> null
    }

    /** The NavHost start destination for a launch with [action]. */
    fun startRouteForAction(action: String?): String = routeForAction(action) ?: Routes.HOME
}
