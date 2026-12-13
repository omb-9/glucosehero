package com.omb9.glucosehero.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** External privacy links shown in Settings and on the health data privacy screen. */
object PrivacyLinks {
    /**
     * PLACEHOLDER: the owner must confirm this URL once the privacy policy is
     * published. It has to be the same policy that is entered in the Play
     * Console, because Health Connect sends users here from its privacy
     * policy link.
     */
    const val PRIVACY_POLICY_URL = "https://glucosehero.com/privacy"
}

/** Opens [PrivacyLinks.PRIVACY_POLICY_URL] in the browser. Does nothing if no browser is installed. */
internal fun openPrivacyPolicy(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PrivacyLinks.PRIVACY_POLICY_URL))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No app can open web links on this device.
    }
}
