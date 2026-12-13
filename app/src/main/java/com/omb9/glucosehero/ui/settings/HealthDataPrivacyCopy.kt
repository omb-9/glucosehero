package com.omb9.glucosehero.ui.settings

/**
 * One Health Connect permission declared in the manifest, with the plain
 * language reason shown on the health data privacy screen.
 */
internal data class HealthPermissionUse(
    /** Full permission name, exactly as declared in AndroidManifest.xml. */
    val permission: String,
    val title: String,
    val explanation: String,
)

/**
 * Copy for [HealthDataPrivacyScreen], the screen Health Connect opens from
 * its privacy policy link.
 *
 * Every claim here is based on the code in data/health/HealthConnectRepository,
 * work/HealthConnectSyncWorker, exercise/ExerciseFuelingWorker and
 * data/repository/EntryRepositoryImpl. When those change, update this copy and
 * docs/health-connect-permissions.md together. HealthDataPrivacyCopyTest fails
 * when a manifest health permission has no entry here, or the other way round.
 */
internal object HealthDataPrivacyCopy {

    const val TITLE = "Privacy and health data"

    const val INTRO =
        "GlucoseHero can connect to Health Connect, the place on your phone where " +
            "health apps share data. This page lists every Health Connect permission " +
            "GlucoseHero asks for, what it does with that data, and how to turn access " +
            "off. You choose which permissions to grant, and you can change your mind " +
            "at any time."

    const val READS_TITLE = "What GlucoseHero reads"

    val reads: List<HealthPermissionUse> = listOf(
        HealthPermissionUse(
            permission = "android.permission.health.READ_BLOOD_GLUCOSE",
            title = "Blood glucose",
            explanation = "Imports glucose readings that other apps, such as a CGM or " +
                "meter app, saved to Health Connect. They appear in your chart and " +
                "statistics and feed features that react to your glucose, such as the " +
                "forecast and the emergency low glucose SOS if you set it up.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_NUTRITION",
            title = "Nutrition",
            explanation = "Imports meals from other apps into your log with their carbs, " +
                "protein, fat and meal name, so they count toward your meal history. " +
                "Calories and meal type are not kept.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_EXERCISE",
            title = "Exercise",
            explanation = "Imports workouts from other apps into your log with their " +
                "length and title. If you turn on exercise fueling alerts, recent " +
                "workouts are also checked against your insulin on board.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_SLEEP",
            title = "Sleep",
            explanation = "Imports sleep sessions (start time, end time and title) into " +
                "your log, tagged as sleep, so Insights can show how sleep lines up " +
                "with your glucose.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_MENSTRUATION",
            title = "Menstruation",
            explanation = "Imports the start and end of each period into your log, " +
                "tagged as cycle, so Insights can show how your cycle lines up with " +
                "your glucose. No other cycle details are read.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_HEART_RATE",
            title = "Heart rate",
            explanation = "Optional. Used only by exercise fueling alerts: the last 20 " +
                "minutes of heart rate help decide whether you are in a hard workout " +
                "while insulin is still active, so the app can suggest fast-acting " +
                "carbs. Heart rate is not saved.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
            title = "Active calories burned",
            explanation = "Optional. Used only by exercise fueling alerts, in the same " +
                "way as heart rate, to judge how hard a recent workout was. Active " +
                "calories are not saved.",
        ),
    )

    const val WRITES_TITLE = "What GlucoseHero writes"

    val writes: List<HealthPermissionUse> = listOf(
        HealthPermissionUse(
            permission = "android.permission.health.WRITE_BLOOD_GLUCOSE",
            title = "Blood glucose",
            explanation = "Saves glucose readings you log in GlucoseHero, with their meal " +
                "timing, to Health Connect so your other health apps can use them.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.WRITE_NUTRITION",
            title = "Nutrition",
            explanation = "Saves meals you log in GlucoseHero (carbs, protein, fat and " +
                "description) to Health Connect.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.WRITE_EXERCISE",
            title = "Exercise",
            explanation = "Saves workouts you log in GlucoseHero (length and note) to " +
                "Health Connect.",
        ),
    )

    const val WRITES_FOOTER =
        "When you edit or delete one of these entries in GlucoseHero, the copy it " +
            "saved in Health Connect is updated or deleted too. GlucoseHero never " +
            "writes back data it imported from another app."

    const val SCOPE_TITLE = "When GlucoseHero reads"

    val scope: List<HealthPermissionUse> = listOf(
        HealthPermissionUse(
            permission = "android.permission.health.READ_HEALTH_DATA_HISTORY",
            title = "Past data",
            explanation = "Lets the first import reach further back than 30 days. You " +
                "pick the range in Health Connect settings inside GlucoseHero: 30 days, " +
                "90 days, or everything.",
        ),
        HealthPermissionUse(
            permission = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND",
            title = "Reading in the background",
            explanation = "Lets GlucoseHero sync with Health Connect about every three " +
                "hours while the app is closed, and lets exercise fueling alerts check " +
                "recent activity if you turn them on.",
        ),
    )

    const val STORAGE_TITLE = "Where your data is kept"

    const val STORAGE_BODY =
        "GlucoseHero has no account and runs no server of its own. Data it reads from " +
            "Health Connect is saved in the app's private storage on this phone and is " +
            "never sent to the developer. Android's automatic cloud backup is set to skip " +
            "the app's database."

    const val SHARING_TITLE = "When data can leave your phone"

    val sharing: List<String> = listOf(
        "Hero AI: when you ask Hero AI a question, a summary of your recent log goes to " +
            "the AI service Hero AI is set up to use. That summary can include imported " +
            "entries and glucose averages. You can turn Hero AI off in Settings.",
        "Backups and exports: files you create, and backups you set up to a folder, " +
            "Google Drive or WebDAV, include your log. Cloud backups are encrypted " +
            "before upload.",
        "Watch: if the GlucoseHero watch app is paired, your latest glucose reading is " +
            "sent straight to your watch.",
    )

    const val REVOKE_TITLE = "How to turn off access"

    const val REVOKE_BODY =
        "Open Health Connect settings and choose GlucoseHero to turn any permission on " +
            "or off. Turning off a read permission stops new imports; entries already " +
            "imported stay in your log until you delete them. In GlucoseHero, Settings " +
            "then Health Connect also lets you stop syncing or clear imported glucose data."

    const val MANAGE_BUTTON = "Open Health Connect settings"

    const val POLICY_TITLE = "Privacy policy"

    const val POLICY_BODY =
        "The full privacy policy covers everything GlucoseHero does with your data, " +
            "including Health Connect."

    const val POLICY_BUTTON = "Read the privacy policy"

    /** Every Health Connect permission explained on the screen. */
    val allPermissions: Set<String>
        get() = (reads + writes + scope).map { it.permission }.toSet()
}
