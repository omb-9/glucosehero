package com.omb9.glucosehero.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchIntentRoutesTest {

    @Test
    fun `pre Android 14 rationale action opens the health data privacy screen`() {
        assertEquals(
            Routes.HEALTH_DATA_PRIVACY,
            LaunchIntentRoutes.routeForAction("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"),
        )
    }

    @Test
    fun `Android 14 view permission usage action opens the health data privacy screen`() {
        assertEquals(
            Routes.HEALTH_DATA_PRIVACY,
            LaunchIntentRoutes.routeForAction("android.intent.action.VIEW_PERMISSION_USAGE"),
        )
    }

    @Test
    fun `launcher and unknown actions have no dedicated route`() {
        assertNull(LaunchIntentRoutes.routeForAction("android.intent.action.MAIN"))
        assertNull(LaunchIntentRoutes.routeForAction("android.intent.action.VIEW"))
        assertNull(LaunchIntentRoutes.routeForAction(""))
        assertNull(LaunchIntentRoutes.routeForAction(null))
    }

    @Test
    fun `start route falls back to home`() {
        assertEquals(Routes.HOME, LaunchIntentRoutes.startRouteForAction(null))
        assertEquals(Routes.HOME, LaunchIntentRoutes.startRouteForAction("android.intent.action.MAIN"))
        assertEquals(
            Routes.HEALTH_DATA_PRIVACY,
            LaunchIntentRoutes.startRouteForAction(LaunchIntentRoutes.ACTION_VIEW_PERMISSION_USAGE),
        )
        assertEquals(
            Routes.HEALTH_DATA_PRIVACY,
            LaunchIntentRoutes.startRouteForAction(LaunchIntentRoutes.ACTION_SHOW_PERMISSIONS_RATIONALE),
        )
    }
}
