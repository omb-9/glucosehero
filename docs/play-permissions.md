# Google Play restricted permissions

This file lists every restricted or reviewed permission GlucoseHero declares,
the code that uses it, why it is core to the feature, what the user sees
before it is requested, and the Google Play policy that applies. It ends with
declaration text ready to paste into Play Console.

Policy pages were read on 2026-12-12 and 2026-12-13. Re-read them before each
submission; Google changes these pages without notice.

Policy pages checked:

- SMS and Call Log: https://support.google.com/googleplay/android-developer/answer/10208820
- Permissions and APIs that access sensitive information (exact alarms,
  full-screen intent, location): https://support.google.com/googleplay/android-developer/answer/16558241
- Foreground service and full-screen intent requirements (Play Console
  declarations): https://support.google.com/googleplay/android-developer/answer/13392821
- Device and network abuse (foreground service criteria): https://support.google.com/googleplay/android-developer/answer/16559646
- Foreground service types (developer docs): https://developer.android.com/develop/background-work/services/fgs/service-types
- Foreground service timeouts (developer docs): https://developer.android.com/develop/background-work/services/fgs/timeout

## Summary

| Permission | Shipped by default | Feature | Play status |
| --- | --- | --- | --- |
| SEND_SMS | No (build flag) | Hypo SOS automatic caregiver text | Restricted, approval uncertain |
| SCHEDULE_EXACT_ALARM | Yes | Hypo SOS countdown backstop | User-granted special access, no declaration form |
| USE_EXACT_ALARM | Removed | (was the SOS countdown) | Restricted to alarm, timer and calendar apps |
| USE_FULL_SCREEN_INTENT | Yes | Hypo SOS prompt over the lock screen | Declaration required, not granted by default on Android 14+ |
| FOREGROUND_SERVICE_SPECIAL_USE | Yes | HypoSosForegroundService, NightscoutForegroundService | Declaration required per service |
| ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION | Yes | Hypo SOS text includes a map link | Foreground location only, data safety disclosure |

## The Hypo SOS feature

Code lives in `app/src/main/java/com/omb9/glucosehero/crisis/`.

Flow: every new glucose reading (CGM ingest, Health Connect sync, manual log,
`HypoSosMonitorWorker`, boot) calls `HypoSosManager.evaluateLatest()`. When
the feature is on and glucose is below 54 mg/dL (`CrisisDetector`), the
manager stores a pending SOS, schedules an AlarmManager timeout, posts the
prompt notification (`HypoSosNotifier.notifyPrompt`), starts
`HypoSosForegroundService`, and opens `HypoSosPromptActivity` directly when
the app is visible and unlocked. The user has 5 to 10 minutes (their setting)
to tap "I'm OK". If they do not, `HypoSosManager.onTimeout()` runs from either
the foreground service poll or the alarm, and `dispatchLocked()` builds one
message with `sosMessage()`: glucose, trend, and a Google Maps link when a
last known location exists, otherwise "location unavailable".

The feature is off until the user turns it on in Settings > Emergency hypo
SOS (`EmergencySosSettingsScreen`) and adds at least one caregiver number.

### SMS dispatch modes

`HypoSosPolicy.smsDispatchMode()` picks one of two paths:

- `AUTO_SEND`: the build declares SEND_SMS (`BuildConfig.SMS_SOS_AUTO_SEND`)
  and the user granted it. `HypoSosSmsSender.dispatch()` sends the text over
  the radio to each caregiver and waits for the sent result, then
  `HypoSosNotifier.notifyDispatchResult()` reports per caregiver.
- `COMPOSER`: every other case. `HypoSosPolicy.smsComposerUri()` builds
  `smsto:` plus all caregiver numbers, comma separated.
  `HypoSosSmsSender.composerIntent()` wraps it in `Intent.ACTION_SENDTO` with
  `sms_body` set to the same message, location included. The manager opens it
  directly when the app is visible and unlocked (Android blocks background
  activity starts), and `HypoSosNotifier.notifyComposeSms()` always posts a
  high priority notification on the SOS channel whose tap opens the composer.
  Nothing is sent until someone presses send in the messaging app.

The SOS settings screen states the active mode in one sentence, and the
prompt screen footer matches it, so nobody believes a text goes out on its
own when it does not.

### Build flag: `glucosehero.smsSos`

SEND_SMS is not in `app/src/main/AndroidManifest.xml`. It lives alone in
`app/src/smsSos/AndroidManifest.xml`. In `app/build.gradle.kts` the Gradle
property `glucosehero.smsSos` (default `false`) controls two things:

- When `true`, the overlay is added as the manifest of the `debug` and
  `release` build-type source sets, so the merged manifest declares SEND_SMS.
- Always, `buildConfigField("boolean", "SMS_SOS_AUTO_SEND", ...)` mirrors the
  property in `defaultConfig`.

Enable it per build with `./gradlew assembleRelease -Pglucosehero.smsSos=true`
or by uncommenting `glucosehero.smsSos=true` in `gradle.properties`. There
are no product flavors, so task names do not change. Build types added by the
baseline profile plugin (for example `benchmarkRelease`,
`nonMinifiedRelease`) do not get the overlay; that only matters if you
profile the SMS path.

With the flag off, the SOS settings screen does not request SEND_SMS, its
permission button reads "Grant location and notifications", and the status
line shows "SMS: not used".

Ship the default (flag off) to Play unless the SEND_SMS declaration below has
been approved. A sideloaded or internal build can turn it on.

## SEND_SMS

Code paths:

- `HypoSosManager.hasSmsPermission()` and `smsDispatchMode()`.
- `HypoSosSmsSender.sendViaRadio()` and `sendMultipart()`
  (`SmsManager.sendTextMessage`, `sendMultipartTextMessage`), reached only
  from `HypoSosManager.dispatchLocked()` in `AUTO_SEND`.
- `HypoSosSmsSentReceiver` and `HypoSosSmsSentBroker` collect the radio sent
  result.
- `EmergencySosSettingsScreen` requests it only when
  `HypoSosPolicy.shouldRequestSmsPermission(BuildConfig.SMS_SOS_AUTO_SEND)`.
- `EmergencySosViewModel` shows the grant state.

Why it is core: a person with severe hypoglycemia below 54 mg/dL can lose
consciousness. The SOS exists for the case where the user cannot act, so a
text that waits for someone to press send does not reach the caregiver when
the user is unconscious. That is the only reason to want SEND_SMS.

What the user sees first: the SOS settings screen, which explains that
GlucoseHero can text designated caregivers with glucose trend and location if
glucose falls below 54 mg/dL and the prompt is not dismissed, states the
active behavior, and has a "Grant SMS, location, and notifications" button.
The system dialog appears only after that tap.

Policy: SEND_SMS is in the SMS permission group, which Play restricts to the
default SMS handler or to listed exceptions, and it needs a Permissions
Declaration Form. The exceptions page lists "Physical safety/emergency alerts
to send SMS" ("Apps that send SMS alerts in emergency situations") with
SEND_SMS as the eligible permission. It does not mention caregiver or SOS
apps by name, and it lists "Family or device locator" as an invalid use.
Play grants these exceptions case by case and calls some of them temporary.

Honest assessment: a hypoglycemia caregiver SOS fits the words "SMS alerts in
emergency situations", but approval is uncertain. Reviewers may class it as
a health app feature with a non-SMS alternative (the composer intent, which
needs no permission), and an unapproved declaration can lead to rejection or
removal. That is why the default build ships without SEND_SMS and the composer
path is the fallback. Submit the declaration below only for a build made with
`-Pglucosehero.smsSos=true`, and keep the default build ready to ship if it
is refused.

## SCHEDULE_EXACT_ALARM (and USE_EXACT_ALARM removed)

Code paths:

- `HypoSosManager.scheduleTimeoutAlarm()`: on API 31+ checks
  `AlarmManager.canScheduleExactAlarms()`. If allowed, calls
  `setExactAndAllowWhileIdle(RTC_WAKEUP)`; if not allowed, or if that call
  throws `SecurityException`, falls back to `setAndAllowWhileIdle` (inexact,
  may run several minutes late in Doze). Below API 31 it is always exact.
  The decision is `HypoSosPolicy.useExactAlarm()`.
- `HypoSosManager.canScheduleExactAlarms()` feeds the settings screen.
- `EmergencySosSettingsScreen` shows a warning when exact alarms are not
  allowed, with an "Allow exact alarms" button that opens
  `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` for this package (API 31+).
  The screen refreshes on return.
- The foreground service 1-second poll is the main timer while it lives; the
  alarm is the backstop when an OEM kills the service.

Why it is core: the countdown is the user's only chance to cancel before the
caregiver is alerted. If it ends late, help arrives late.

Policy: USE_EXACT_ALARM is restricted to apps whose core, user-facing
function is an alarm, timer, or calendar. GlucoseHero is a diabetes tracker,
so USE_EXACT_ALARM was removed. Play's page tells other apps to evaluate
SCHEDULE_EXACT_ALARM, which "provides the same functionality but access must
be granted by the user". It has no declaration form. On Android 14+ it is
denied by default for new installs of apps targeting API 33+, so the
fallback and the settings warning matter. The manifest no longer limits it
with `maxSdkVersion`.

Known limitation: an SOS countdown that started while exact alarms were off
keeps its inexact alarm even if the user grants access mid-countdown. If the
user revokes access, Android cancels the app's exact alarms (and stops the
app); the foreground service poll does not survive that either. Neither case
is handled yet.

## USE_FULL_SCREEN_INTENT

Code paths:

- `HypoSosNotifier.promptNotification()` calls `setFullScreenIntent()` only
  when `canUseFullScreenIntent()` is true: always below API 34, and on API
  34+ only when `NotificationManager.canUseFullScreenIntent()` is true
  (`HypoSosPolicy.shouldSetFullScreenIntent()`). Otherwise the notification
  stays a high priority heads-up on the IMPORTANCE_HIGH `hypo_sos` channel
  with PRIORITY_MAX and CATEGORY_ALARM.
- The same notification is the foreground notification of
  `HypoSosForegroundService`.
- `HypoSosPromptActivity` is the full-screen target (`showWhenLocked`,
  `turnScreenOn`).
- `EmergencySosSettingsScreen` shows a warning on API 34+ when full-screen
  alerts are off, with an "Allow full-screen alerts" button that opens
  `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` for this package.

Why it is core: a person with severe hypoglycemia may be confused or asleep.
The prompt has to be impossible to miss, including on a locked screen.

Policy: on apps targeting Android 14+, Play grants USE_FULL_SCREEN_INTENT by
default only to apps whose core function is alarms or phone and video calls.
Other apps must file the declaration, must ask the user, and must degrade
gracefully if the user says no. GlucoseHero will not be granted by default,
so the heads-up fallback and the settings shortcut are the graceful path.
The Device and network abuse policy also bans full-screen intents that force
interaction with disruptive ads or notifications; the SOS fires only below
54 mg/dL, only when the user turned the feature on, and has a one-tap
dismiss.

## FOREGROUND_SERVICE_SPECIAL_USE

Both services declare `android:foregroundServiceType="specialUse"` with a
`PROPERTY_SPECIAL_USE_FGS_SUBTYPE` in the manifest and call
`startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` on API 34+.

### HypoSosForegroundService

Code paths: started by `HypoSosManager.startService()` when a countdown
starts, stopped by `stopService()` on dismiss, recovery, or dispatch. It
polls every second and calls `HypoSosManager.onTimeout()` at the deadline.
Its notification is the SOS prompt with an "I'm OK" action.

Why specialUse: no other type fits. `shortService` stops at about 3 minutes
and the countdown is 5 to 10 minutes. `health` is for fitness style sensor
work and needs sensor or activity permissions. `dataSync` is not the use
case. `systemExempted` is for system and device-policy apps.

User perceptible and stoppable: yes. The service exists only while the SOS
prompt notification is showing, and "I'm OK" stops it.

### NightscoutForegroundService

Code paths: `NightscoutPollCoordinator.applyFlags()` starts it when the user
has Nightscout on and also turns on "Keep polling every 5 minutes in the
background" in Nightscout settings (off by default), and stops it when either
is off. It pulls readings every 5 minutes via `CgmIngestService`. Each new
reading also runs the Hypo SOS check.

What the user sees first: the toggle description says it is off by default,
WorkManager only runs every 15 minutes, and this option shows a persistent
notification and uses extra battery. On Android 13+ the notification
permission is requested when the toggle is turned on. The ongoing
notification names the 5-minute polling and says where to turn it off.

Why specialUse: a CGM user relies on near real-time readings for low alerts,
and WorkManager's 15-minute floor is too slow. `dataSync` would stop after 6
hours in any 24 hours on Android 15+ (foreground service timeout page), which
breaks overnight monitoring, the main reason to turn this on. `health`
requires sensor, heart rate or activity recognition permissions the feature
does not use.

Risk: reviewers may see a network poll as a `dataSync` case. If the
declaration is refused, the fallback is to remove this service and rely on
WorkManager plus the in-process poll while the app is open.

## ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION

Code paths:

- `HypoSosManager.lastKnownLocation()` reads `getLastKnownLocation()` from
  the fused (API 31+), GPS, and network providers, only when one of the two
  permissions is granted, only inside `dispatchLocked()` at SOS time.
- `HypoSosManager.sosMessage()` turns it into a Google Maps link in the SMS
  body (both dispatch modes).
- `EmergencySosSettingsScreen` requests both together (the user may grant
  approximate only), `EmergencySosViewModel` shows the state.

No location is stored, logged, uploaded, or read at any other time.
ACCESS_BACKGROUND_LOCATION is not requested.

Why it is core: a caregiver who gets an SOS needs to know where the person
is. Fine location gives a useful address; coarse is accepted when that is
all the user grants.

What the user sees first: the SOS settings intro, which says the text
includes GPS coordinates, and the disclaimer, which says location lets the
text include your position. The system dialog follows the button tap.

Policy: request the minimum scope and only for features users expect;
foreground location is not on the restricted list and needs no Play Console
declaration form, but must be disclosed in the Data safety form (precise and
approximate location, shared with the user's chosen caregivers by SMS, not
collected by the developer). The background location declaration does not
apply because ACCESS_BACKGROUND_LOCATION is not declared.

Unverified behavior: the SOS often fires from the alarm receiver or the
`specialUse` foreground service while the app is in the background. Without
ACCESS_BACKGROUND_LOCATION and without a `location` type foreground service,
Android may return no fix or a stale fix there. The text then says "location
unavailable". This needs a device test on Android 10+.

## Play Console declaration text

Replace the bracketed video links with unlisted YouTube demos before
submitting. Each video should show: turning on Emergency hypo SOS, adding a
caregiver, granting permissions, a simulated low reading, the prompt, and
either dismissing it or letting the countdown end.

### Foreground service: HypoSosForegroundService (specialUse)

Functionality description:

> GlucoseHero is a diabetes tracker. Emergency hypo SOS is an opt-in safety
> feature. When the user's glucose reading falls below 54 mg/dL (severe
> hypoglycemia), the app shows a prompt and starts a countdown of 5 to 10
> minutes (user setting). If the user does not tap "I'm OK" before it ends,
> the app alerts the caregivers the user listed by text message with the
> glucose value, trend, and location. The foreground service keeps that
> countdown running and keeps the prompt notification visible with its
> "I'm OK" action. It runs only while an SOS countdown is active and stops
> as soon as the user dismisses it, glucose recovers, or the alert is sent.
> No other foreground service type fits: shortService is limited to about
> 3 minutes, and the countdown is a user-facing safety timer, not data
> sync, media, location, or health sensor work.

Impact if deferred:

> If the countdown does not start immediately, the caregiver alert for a
> user who may be unconscious from severe hypoglycemia is delayed by the
> same amount. Delays of minutes during severe hypoglycemia can be
> dangerous.

Impact if interrupted:

> If the service is stopped, the visible prompt and its "I'm OK" action can
> disappear and the countdown loses its main timer. An AlarmManager alarm is
> a backstop, but without the service the user may not see the prompt in
> time to cancel, or the alert may be late.

Video: [link]

### Foreground service: NightscoutForegroundService (specialUse)

Functionality description:

> GlucoseHero can read continuous glucose monitor (CGM) data from the user's
> own Nightscout server. By default it syncs every 15 minutes with
> WorkManager. In Nightscout settings the user can turn on an optional,
> off-by-default switch, "Keep polling every 5 minutes in the background".
> Only then does this foreground service run, showing a persistent
> notification that explains the 5-minute polling, its battery use, and
> where to turn it off. Each reading is checked for severe hypoglycemia,
> which drives the app's opt-in caregiver SOS. CGM readings arrive every 5
> minutes, and a 15-minute delay can mean missing a dangerous low. The
> polling must continue overnight, which the 6-hour daily limit on dataSync
> services would cut off. The user can stop it at any time from the switch
> or by turning Nightscout off.

Impact if deferred:

> Glucose readings, and any severe low alert based on them, are delayed
> until the next 15-minute WorkManager run.

Impact if interrupted:

> Readings stop arriving until the user opens the app or the next
> WorkManager run, so a severe low during that gap may not trigger the
> caregiver SOS in time.

Video: [link]

### Location (ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)

Use in the Data safety form and, if asked, in review notes:

> Location is used only by the opt-in Emergency hypo SOS feature. When the
> user's glucose is below 54 mg/dL and they do not dismiss the on-screen
> prompt within their chosen 5 to 10 minutes, the app reads the device's
> last known location once and adds a map link to the emergency text sent
> to the caregivers the user listed. Location is not stored, logged,
> uploaded to any server, shared with the developer, or used for any other
> purpose. Background location is not requested. Approximate location is
> accepted when that is all the user grants.

### USE_FULL_SCREEN_INTENT

> GlucoseHero is a diabetes tracker with an opt-in Emergency hypo SOS
> feature. When the user's glucose falls below 54 mg/dL (severe
> hypoglycemia, which can cause confusion or loss of consciousness), the
> app shows a full-screen prompt over the lock screen asking the user to
> confirm they are OK. If they do not respond within 5 to 10 minutes, their
> chosen caregivers are alerted. The full-screen prompt is shown only for
> this event, only when the user has turned the feature on, and it has a
> one-tap "I'm OK" dismiss. It never shows ads or non-urgent content. If
> the user does not allow full-screen intents, the app shows a high
> priority heads-up notification instead and explains in settings how to
> allow full-screen alerts.

Note: this is not one of the default-granted categories (alarm or calling),
so expect the permission to be off on Android 14+ installs from Play until
the user allows it.

### SEND_SMS (only for a build made with `-Pglucosehero.smsSos=true`)

Core functionality: Physical safety / emergency alerts to send SMS.

> GlucoseHero is a diabetes tracker. Its opt-in Emergency hypo SOS feature
> sends an emergency text to caregivers the user chose when the user's
> glucose falls below 54 mg/dL (severe hypoglycemia) and the user does not
> dismiss the on-screen prompt within 5 to 10 minutes. Severe hypoglycemia
> can cause confusion, seizures, or loss of consciousness, so the alert must
> go out without the user pressing send. Opening the messaging app instead
> (the app's fallback when SEND_SMS is not granted) does not reach the
> caregiver if the user is unconscious. The text contains only the glucose
> value, the trend, and a map link to the device's location. SEND_SMS is
> used for nothing else: the app does not read, receive, or store SMS, does
> not act as an SMS handler, and sends no texts except this emergency alert,
> at most once every 15 minutes, to numbers the user entered.

Be ready for refusal. The exception list names emergency alerts but not
caregiver or health SOS apps, and the composer path shows that a
no-permission alternative exists. If refused, ship the default build (flag
off) and remove the declaration.

## Pre-submission checklist

- Default build: confirm the merged manifest has no SEND_SMS and no
  USE_EXACT_ALARM (`app/build/intermediates/merged_manifest/release/`).
- Data safety: location (precise and approximate) shared with caregivers by
  SMS at the user's request, not collected by the developer.
- Foreground service declarations filed for both services, with videos.
- Full-screen intent declaration filed.
- SEND_SMS declaration filed only for a `-Pglucosehero.smsSos=true` build.
- Device test on Android 14+: exact alarms off shows the settings warning and
  the countdown still ends (late); full-screen intents off gives a heads-up
  prompt; composer mode opens the messaging app with every caregiver and the
  message prefilled, both with the app open and from the notification.
