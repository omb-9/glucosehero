# Health Connect permissions

This file lists every Health Connect permission GlucoseHero declares in
`app/src/main/AndroidManifest.xml`, the code that uses it, and a justification
paragraph ready to paste into the Play Console Health Connect declaration
(Policy > App content > Health apps / Health Connect).

All paths below are relative to `app/src/main/java/com/omb9/glucosehero/`.

## How the permissions are requested

`data/health/HealthConnectRepository.kt` defines three sets:

* `readPermissions`: blood glucose, nutrition, exercise, sleep, menstruation,
  read history, read in background. Granting all of these is what Settings
  shows as "connected".
* `exerciseFuelingPermissions`: heart rate and active calories burned. Optional,
  only used by exercise fueling alerts.
* `writePermissions`: blood glucose, nutrition, exercise.

`allPermissions` is the union of the three. `ui/settings/HealthConnectSection.kt`
launches `PermissionController.createRequestPermissionResultContract()` with
`SettingsViewModel.allPermissions`, so every declared permission is requested at
runtime, and the user can grant or refuse each one individually on the Health
Connect screen.

## Review result

All 12 declared Health Connect permissions are requested at runtime and used in
code. None were removed. Two unit tests keep the lists in sync:

* `HealthConnectRepositoryTest` checks that `allPermissions` equals the health
  permissions declared in the manifest.
* `HealthDataPrivacyCopyTest` checks that the in-app Privacy and health data
  screen explains exactly the declared permissions.

## Where Health Connect data goes

* Glucose readings are stored in the local Room table `glucose_samples`.
  Nutrition, exercise, sleep and menstruation records are stored as entries in
  the local Room table `entries` with `source = HEALTH_CONNECT`.
* Heart rate and active calories are read into memory for one evaluation and are
  not stored.
* Records that GlucoseHero itself wrote are skipped on import, and entries that
  came from Health Connect are never written back.
* The app has no account and no backend. Android cloud backup excludes the
  database (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
* Data can leave the device only through features the user uses: Hero AI (a
  summary of the recent log and glucose averages is sent to the configured AI
  provider when the user asks a question), backups and exports the user creates
  or schedules (folder, Google Drive or WebDAV; cloud backups are encrypted),
  and the paired Wear OS watch app (latest glucose reading). The local webhook in
  Advanced settings only fires for manually logged glucose entries, never for
  Health Connect data.

Make sure the Play Console Data safety form and the published privacy policy
describe the Hero AI and backup flows above, since they can include data that
originally came from Health Connect.

## Permissions and justifications

### android.permission.health.READ_BLOOD_GLUCOSE

Used in: `data/health/HealthConnectRepository.kt` (`importGlucose`,
`handleUpsertion`, `syncChanges`), called by `work/HealthConnectSyncWorker.kt`.
Mapping in `data/health/HealthConnectMapper.kt` (`BloodGlucoseRecord.toSample`).

> GlucoseHero is a diabetes logbook. It reads blood glucose records that the
> user's CGM or meter app saved to Health Connect and stores them on the device,
> so the user sees all of their readings in one chart and in their time in range,
> average glucose and estimated A1c statistics. The same readings feed the
> on-device glucose forecast and, if the user sets it up, the emergency low
> glucose SOS alert. Readings are not sent to the developer.

### android.permission.health.READ_NUTRITION

Used in: `data/health/HealthConnectRepository.kt` (`importNutrition`,
`handleUpsertion`). Mapping in `HealthConnectMapper.kt` (`NutritionRecord.toEntry`).

> GlucoseHero reads meals that other apps saved to Health Connect and adds them
> to the user's on-device log with their carbohydrate, protein and fat amounts
> and meal name. People with diabetes dose insulin based on carbohydrates, so
> meals logged in a food tracking app need to appear next to their glucose
> readings for the log, the meal impact insights and the insulin on board
> calculations to be complete. Calories and meal type are not stored.

### android.permission.health.READ_EXERCISE

Used in: `data/health/HealthConnectRepository.kt` (`importExercise`,
`handleUpsertion`, `readRecentExerciseSessions`). Callers:
`work/HealthConnectSyncWorker.kt` and `exercise/ExerciseFuelingWorker.kt`.

> GlucoseHero reads workout sessions from Health Connect and adds them to the
> user's on-device log with their duration and title, because exercise lowers
> blood glucose and users need to see workouts alongside their readings. If the
> user turns on exercise fueling alerts, the app also checks for a workout in the
> last 20 minutes while insulin is still active, and shows a local notification
> suggesting fast-acting carbohydrates to help prevent a low.

### android.permission.health.READ_SLEEP

Used in: `data/health/HealthConnectRepository.kt` (`importSleep`,
`handleUpsertion`). Mapping in `HealthConnectMapper.kt`
(`SleepSessionRecord.toEntry`). Analysis in `data/repository/AnalyticsRepository.kt`
(SLEEP tag).

> GlucoseHero reads sleep sessions (start time, end time and title) from Health
> Connect and stores them in the user's on-device log, tagged as sleep. The
> Insights screen compares glucose during sleep with glucose before it, so users
> can see how their sleep relates to overnight glucose, which is a common cause
> of lows and highs in people with diabetes.

### android.permission.health.READ_MENSTRUATION

Used in: `data/health/HealthConnectRepository.kt` (`importCycle`,
`handleUpsertion`). Mapping in `HealthConnectMapper.kt`
(`MenstruationPeriodRecord.toEntry`). Analysis in
`data/repository/AnalyticsRepository.kt` (CYCLE tag).

> GlucoseHero reads only the start and end time of menstruation periods from
> Health Connect and stores them in the user's on-device log, tagged as cycle.
> Hormonal changes during the menstrual cycle are known to change insulin
> sensitivity, so the Insights screen compares average glucose during a period
> with the week before it. No other cycle or reproductive data is read.

### android.permission.health.READ_HEART_RATE

Used in: `data/health/HealthConnectRepository.kt` (`readRecentHeartRate`),
called only by `exercise/ExerciseFuelingWorker.kt`. Requested as part of
`exerciseFuelingPermissions`.

> Optional. GlucoseHero reads the last 20 minutes of heart rate only for
> exercise fueling alerts, a feature the user turns on. Together with recent
> workouts and the insulin the user has logged, heart rate helps the app decide
> whether the user is in a hard workout while insulin is still active, which can
> cause a dangerous low, and if so it shows a local notification suggesting
> fast-acting carbohydrates. Heart rate is evaluated in memory and not stored.

### android.permission.health.READ_ACTIVE_CALORIES_BURNED

Used in: `data/health/HealthConnectRepository.kt` (`readRecentActiveCalories`),
called only by `exercise/ExerciseFuelingWorker.kt`. Requested as part of
`exerciseFuelingPermissions`.

> Optional. GlucoseHero reads active calories burned in the last 20 minutes only
> for exercise fueling alerts, a feature the user turns on, to judge how
> intense recent activity was. If intense activity overlaps with active insulin,
> the app shows a local notification suggesting fast-acting carbohydrates to
> help prevent a low. Active calories are evaluated in memory and not stored.

### android.permission.health.READ_HEALTH_DATA_HISTORY

Used in: `data/health/HealthConnectRepository.kt` (`PERMISSION_READ_HEALTH_DATA_HISTORY`
in `readPermissions`; `initialImportFilter` and `timeRangeFilterFor` with the
90 day and "All" ranges from `InitialImportRange`). Range picker in
`ui/settings/HealthConnectSection.kt`.

> When the user first connects Health Connect, GlucoseHero imports past glucose,
> meal, exercise, sleep and cycle records so their history, statistics and
> estimated A1c are meaningful from day one. Estimated A1c reflects about three
> months of glucose, so 30 days of history is not enough. The user chooses the import range (30
> days, 90 days or all) in the app's Health Connect settings; this permission is
> needed for anything older than 30 days.

### android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND

Used in: `work/HealthConnectSyncWorker.kt` (periodic WorkManager sync every 3
hours, scheduled from `GlucoseHeroApp.kt` and `SettingsViewModel.kt`) and
`exercise/ExerciseFuelingWorker.kt` (periodic background check).

> GlucoseHero syncs with Health Connect about every three hours in the
> background so that new glucose readings from the user's CGM or meter app are
> in the log, the forecast and the emergency low glucose check even when the app
> has not been opened. If the user turns on exercise fueling alerts, a background
> check also reads recent workouts, heart rate and active calories so it can warn
> about a possible low during exercise. Sync stops if the user turns it off or
> revokes access.

### android.permission.health.WRITE_BLOOD_GLUCOSE

Used in: `data/health/HealthConnectRepository.kt` (`writeEntry`, `writeEntries`,
`writeBack`, `deleteEntry`), called by `data/repository/EntryRepositoryImpl.kt`
(`add`, `update`, `delete`) and `work/HealthConnectSyncWorker.kt` (`writeBack`).
Mapping in `HealthConnectMapper.kt` (`EntryEntity.toBloodGlucoseRecord`).

> GlucoseHero writes glucose readings that the user logs in the app, with their
> relation to meals, to Health Connect so the user's other health apps can see
> them. Edits update the same record and deleting an entry in
> GlucoseHero deletes the record it wrote. Data imported from other apps is never
> written back.

### android.permission.health.WRITE_NUTRITION

Used in: same functions as WRITE_BLOOD_GLUCOSE. Mapping in
`HealthConnectMapper.kt` (`EntryEntity.toNutritionRecord`).

> GlucoseHero writes meals that the user logs in the app (carbohydrates,
> protein, fat and description) to Health Connect so food tracking and other
> health apps stay in sync with the user's diabetes log. Edits update the same
> record and deleting an entry deletes the record it wrote. Data imported from
> other apps is never written back.

### android.permission.health.WRITE_EXERCISE

Used in: same functions as WRITE_BLOOD_GLUCOSE. Mapping in
`HealthConnectMapper.kt` (`EntryEntity.toExerciseRecord`).

> GlucoseHero writes workouts that the user logs in the app (duration and note,
> as an "other workout" session) to Health Connect so fitness apps see the same
> activity. Edits update the same record and deleting an entry deletes the record
> it wrote. Data imported from other apps is never written back.

## Rationale screen

Health Connect opens the app's rationale screen from the privacy policy link on
its permissions screen:

* Android 13 and lower: `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` on
  `MainActivity`.
* Android 14 and higher: `android.intent.action.VIEW_PERMISSION_USAGE` with
  category `HEALTH_PERMISSIONS` on the `ViewPermissionUsageActivity` alias,
  which targets `MainActivity`.

`ui/navigation/LaunchIntentRoutes.kt` maps both actions to the
`health_data_privacy` route, and `MainActivity` uses it as the start
destination, so the Privacy and health data screen
(`ui/settings/HealthDataPrivacyScreen.kt`, copy in
`ui/settings/HealthDataPrivacyCopy.kt`) opens directly, including on a cold
start. The same screen is reachable from Settings > Privacy.

## Open items for the owner

* `ui/settings/PrivacyLinks.kt` holds `PRIVACY_POLICY_URL`
  (`https://glucosehero.com/privacy`) as a placeholder. Confirm it once the
  policy is published. Google requires the rationale to show the same privacy
  policy that is entered in the Play Console.
* The published policy should cover every point on the in-app screen,
  including the Hero AI, backup and watch flows.
* Not verified on a device: there is no Android SDK in the environment where
  this was written, so the build, unit tests and the cold start route from the
  Health Connect permissions screen were not run.
