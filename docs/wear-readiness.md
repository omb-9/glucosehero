# Wear OS companion: release readiness

Audit date: 2026-12-13. Scope: the `:wear` module (everything under `wear/`) and the phone side of the bridge (`app/src/main/java/com/omb9/glucosehero/wear/`, the `WearMessageListenerService` manifest entry, `app/src/main/res/values/wear_capabilities.xml`, and the Wear OS section in Settings). This is a read-only assessment; no Android SDK was available, so nothing was built or run. Every finding comes from reading the code and the current Google documentation linked at the end.

## Recommendation in one paragraph

Ship the phone app's first release without the watch app, and follow with the watch app as a separate release on a dedicated Wear OS track once the blockers below are fixed. Google Play treats the watch APK or bundle as a separate artifact with its own form factor opt-in, its own screenshots and its own review, so holding it back costs the phone launch nothing, while shipping it now would put an insulin quick-log that can report success without logging anything in front of reviewers and users. The one thing the phone release does need is a small change so that the phone app stops advertising a watch experience that is not yet on Play (see "Phone release implications").

## What the watch app does

The watch app is a non-standalone companion. It never reads a CGM itself. It shows whatever the phone last pushed and sends quick log entries back to the phone.

1. Watch activity (`ui/WearMainActivity.kt`). One Compose screen showing the latest glucose value in the user's unit, the trend arrow, the unit label, how old the reading is ("Just now", "12 min ago", "3 h ago", "No reading yet"), the last quick entry, and three buttons: water 250 ml, carbs 15 g, insulin bolus 1.0 U. On launch it pings the phone to republish the latest reading.
2. Tile (`tile/QuickEntryTileService.kt`, label "Quick log"). A Material 3 ProtoLayout tile with the value and arrow as title, the same three quick log buttons, and a caption that shows staleness or the last logged entry. While the reading is fresh it emits a two-entry timeline so the caption flips to stale at the 8-minute boundary without waking the process.
3. Complication (`complication/GlucoseComplicationService.kt`, label "Glucose"). Supports SHORT_TEXT, LONG_TEXT and RANGED_VALUE. Long text always includes the reading's age. Each payload carries a valid time range ending at the fresh-to-stale crossing, and `WearFreshnessAlarmReceiver` schedules an inexact alarm at that crossing so a watch face cannot keep showing a bare number after the stream goes quiet. Tapping opens the watch activity. `getPreviewData` is implemented (120 mg/dL, flat).
4. Local cache (`data/WearGlucoseStore.kt`). A Preferences DataStore named `wear_glucose` holding the last snapshot and the last quick entry label, so all three surfaces render without a live round trip.
5. Redraw gating (`data/WearPhoneMessenger.requestVisualUpdates`, `data/WearFreshnessPolicy.kt`). Complication and tile update requests are only sent when a visual signature changes, to protect watch battery.

The freshness thresholds are a copy of the phone's `GlucoseFreshness`, and `GlucoseFreshnessLockstepTest` in `:app` guards that the two stay equal. Unit tests exist for the freshness model, the freshness policy and the complication copy.

## Phone and watch bridge

Both modules use applicationId `com.omb9.glucosehero`, which the Data Layer requires (together with the same signing key, which Play App Signing provides automatically once both artifacts live under the same Play listing).

| Direction | Mechanism | Path | Payload | Sender | Receiver |
|---|---|---|---|---|---|
| Phone to watch | DataClient DataItem (urgent) | `/glucosehero/glucose/latest` | DataMap: `has_reading` Boolean, `glucose_mgdl` Float, `timestamp_millis` Long, `trend` String, `unit` String (MGDL or MMOL), `target_low_mgdl` Float, `target_high_mgdl` Float | `WearDataLayerClient.publishGlucose` via `WearSyncWorker` | `WearDataListenerService` (DATA_CHANGED, `wear://*/glucosehero` prefix) |
| Phone to watch | DataClient delete | `/glucosehero/glucose/latest` | none | `WearDataLayerClient.clearGlucose` when sync is turned off | not handled (see bugs) |
| Watch to phone | MessageClient | `/glucosehero/glucose/request` | empty | `WearPhoneMessenger.requestGlucose` | `WearMessageListenerService` enqueues `WearSyncWorker` |
| Watch to phone | MessageClient | `/glucosehero/entry/quick` | UTF-8 JSON `{"type":"WATER"or"CARBS"or"INSULIN","amount":Double,"timestampMillis":Long}` | `WearPhoneMessenger.sendQuickEntry` | `WearMessageListenerService` decodes and writes a `LogEvent` |

Capabilities: the watch advertises `glucosehero_wear` (`wear/src/main/res/values/wear.xml`) and the phone advertises `glucosehero_phone` (`app/src/main/res/values/wear_capabilities.xml`). Each side queries the other's name.

Agreement check. Both copies of `WearSyncProtocol` define identical capability names, paths, DataMap keys, unit strings and default amounts. DataMap types match on both ends (put/get Float, Long, Boolean, String with matching defaults). The quick entry JSON uses the same `@Serializable` data class shape and the same `Json` configuration (`ignoreUnknownKeys`, `encodeDefaults`, `explicitNulls = false`) on both sides, and the enum constants match. Trend wire names match. The watch only listens for DATA_CHANGED and the phone only for MESSAGE_RECEIVED, which is consistent with the traffic above. Verdict: the wire contract agrees today. The weakness is that it is enforced only by comments; there is no shared module and no lockstep test for the protocol the way there is for freshness, so a future edit to one side can silently break the other.

Phone triggers: `WearGlucosePushController` observes Room invalidation on `entries` and `glucose_samples` (750 ms debounce), `CgmIngestService` calls `notifyGlucoseChanged()` after new samples, and a 15-minute periodic `WearSyncWorker` backs this up. All of it is skipped when the "Sync to Wear OS" toggle is off. The toggle defaults to on.

## Real bugs found

These are listed in order of how much they matter for a diabetes app.

1. Quick log reports success even when nothing was logged (medical record integrity). `WearPhoneMessenger.sendQuickEntry` calls `send()`, then unconditionally stores "Logged 1.0 U bolus" (or water or carbs) and redraws the tile and activity. `send()` returns silently when no phone node is found. Worse, `resolvePhoneNode` falls back to any connected node even when that node does not advertise `glucosehero_phone`, and `MessageClient.sendMessage` succeeds as long as the node is reachable, whether or not the phone app is installed or listening. On the phone, `WearMessageListenerService` drops the entry silently when watch sync is turned off or when JSON decoding fails (everything is wrapped in `runCatching`). In each of these cases the watch says the insulin was logged and the phone has no record. For a user who later looks at insulin on board or history, that is a wrong medical record. Fix direction: only treat the phone as a target if it advertises the capability, have the phone reply with an acknowledgement message (or have the watch confirm via the next DataItem), and show "Sent" or "Not delivered" instead of "Logged" until acknowledged.
2. One tap logs an insulin bolus with no confirmation or undo. Both the tile button "1U" and the activity button "Ins" record 1.0 U immediately. Tiles are easy to brush. Independently of bug 1, an accidental bolus entry is a data integrity problem. Fix direction: a confirmation step for insulin (for example a `launchAction` into a small confirm screen, or a short undo window on the watch before the message is sent). Water and carbs can stay one tap.
3. Possible duplicate quick logs from tile reloads (verify on device). The tile performs the send as a side effect of `tileResponse` whenever `currentState.lastClickableId` matches. Google's interactions guide does not state whether `lastClickableId` is cleared on later tile requests (freshness interval, `requestUpdate` after a DataItem arrives, the user swiping back to the tile). If it persists on any of those, a single tap could log the same insulin twice. Test on Wear OS 4 and 5 hardware before release; a cheap guard is to store the last handled click with a timestamp in tile state and ignore repeats.
4. Watch crash or broken tile when sending fails. `send()` awaits `sendMessage` without catching. A `TARGET_NODE_NOT_CONNECTED` or similar `ApiException` will escape. In `WearMainActivity` the buttons call `sendQuickEntry` inside `rememberCoroutineScope().launch` with no handler, which crashes the app process; in the tile the exception escapes `tileResponse` and the tile fails to render. This fails quality item WO-P2 (no crashes) if a reviewer taps a button while the phone is out of range.
5. Disabling sync on the phone does not clear the watch. The phone deletes the DataItem when sync is turned off, but `WearDataListenerService` only handles `TYPE_CHANGED`, so the watch keeps showing the last reading indefinitely. The stale label ("5 h ago") limits the harm, but the user turned sync off and the watch still shows health data. Handle `TYPE_DELETED` by clearing `WearGlucoseStore`.
6. Phone Settings says "Connected" when the watch app is not installed. `WearAvailability.status` returns READY when the capability query finds nothing but any Wear node is connected. Any user with a paired Wear OS watch will see "Connected. Latest glucose, trend, and quick-entry tiles sync with the watch." even though no GlucoseHero watch app exists on their watch (and none will exist on Play at phone launch if the recommendation is followed). READY should require the `glucosehero_wear` capability; a connected watch without it should get its own status such as "Install GlucoseHero on your watch".
7. Watch backup is broader than the phone's. The watch manifest sets `android:allowBackup="true"` with no backup or data extraction rules, so the `wear_glucose` DataStore (last glucose value, targets, last quick entry) is eligible for cloud backup. The phone explicitly excludes `datastore/` and the database from cloud backup and device transfer. For a privacy-first product the watch should match: either `allowBackup="false"` or the same exclusion rules.

Lesser issues, not blockers: `requestVisualUpdates` uses `runBlocking` to read DataStore, and it is called from inside the tile's suspend `tileResponse` (it works because DataStore runs on its own scope, but it blocks the tile thread); the RANGED_VALUE complication clamps the gauge to the target range, so 250 mg/dL and 181 mg/dL draw the same arc (the text is correct); tile button labels "H2O", "15g", "1U" are hardcoded and have no content descriptions; the mmol formatting uses the default locale, which is fine but untested.

## Release build configuration

| Item | Phone `:app` | Watch `:wear` | Comment |
|---|---|---|---|
| applicationId | `com.omb9.glucosehero` | `com.omb9.glucosehero` | Correct and required (WO-G7, Data Layer pairing). |
| versionCode | 1 | 1 | Play rejects this. Every artifact under one package needs a unique versionCode across all form factors and tracks. |
| versionName | 1.0.0 | 1.0.0 | Fine. |
| minSdk | 26 | 30 | 30 is Wear OS 3, the oldest Wear OS that Play still serves to new apps. Fine. |
| targetSdk / compileSdk | 37 / 37 | 37 / 37 | Meets WO-P1 (new Wear apps must target API 34 or higher since 2025-08-31). |
| Minify / shrink | on / on | off / off | Watch should enable R8 and resource shrinking before release (watch storage and memory are tight). `wear/proguard-rules.pro` already keeps Wearable classes; kotlinx.serialization ships its own consumer rules, but run a release build on a watch to confirm the quick entry JSON still encodes. |
| signingConfig | none in Gradle | none in Gradle | Fine with Play App Signing: both are signed by Play with the same app signing key because they share a listing. The upload key used for both must be the same upload key registered for the app. |
| `wearApp()` embedding | intentionally omitted | n/a | Correct. Embedding is obsolete; the watch artifact is uploaded on its own. |
| 64-bit | n/a | pure Kotlin, no native code | Meets the 2026-09-15 64-bit requirement. |
| uses-feature watch | n/a | `android.hardware.type.watch` declared, required by default | Correct; this is what keeps the watch build off phones. |

Version code plan. Another branch proposes wear versionCode `2000001`. That works: it is unique, it stays above the phone's sequence for as long as the phone versionCode is below two million, and with a dedicated Wear OS track the relative ordering of phone and watch codes no longer matters for delivery. Two cautions. First, version codes can never go down, so pick the scheme once; the scheme Google now suggests puts the target SDK first (their example `361520203`), which would make the watch code roughly 37xxxxxxx and would also work, but switching later from 2000001 to that is allowed only because it goes up. Second, the phone code must never be bumped into the watch's range; a comment in `app/build.gradle.kts` pointing at the watch scheme would prevent that.

## Standalone metadata

`com.google.android.wearable.standalone` is set to `false`. That is the honest value: without the phone the watch has no data source and quick entries have nowhere to go. Google's packaging guide confirms a `false` app is still downloadable from the Play Store but requires its companion app to be usable. The old quality items that made the standalone flag mandatory (WO-P4, WO-P9) were removed in August 2023, so leaving it `false` does not fail review. The costs are that non-standalone apps are not eligible for top charts or curated collections, and quality item WO-P5 still applies: the companion must connect and let the user use the watch app as expected. Today, if the phone app is missing, the watch shows "No reading yet" forever with no hint. Add a "Install GlucoseHero on your phone" state (Wear's `RemoteActivityHelper` can open the Play listing on the phone) for when no node advertises `glucosehero_phone`.

## Missing pieces before submission

1. Launcher icon. The manifest uses `@drawable/ic_tile_preview` as the app icon, which is a 192dp square vector of a red drop on a black square. There is no `mipmap` launcher icon. WO-V6 requires the icon and name to appear correctly in the launcher, and WO-V15 expects the splash icon (48dp on black) to match the launcher icon. Add a proper watch launcher icon (round-safe artwork) and point both the application and the tile `android:icon` at it.
2. Tile preview. `androidx.wear.tiles.PREVIEW` points at the same drop drawable. Google's preview checklist asks for an image that reflects the real tile design, uses a static theme, includes the app icon at the top and shows a loaded state, at a recommended 400 by 400 px. WO-V10 requires a preview. Render the actual tile (for example with the tiles tooling preview) and export it. Also add `android:description` to the tile service, which the tile picker shows.
3. Complication preview. Covered in code by `getPreviewData`. Nothing else needed beyond checking it renders in the watch face editor.
4. Play listing screenshots. At least one 1:1 Wear OS screenshot of the current app on a watch, app UI only, no device frame, no extra text or transparency (WO-G5). Google recommends including the tile. Capture the activity, the tile and a watch face with the complication.
5. Listing copy. The shared listing description must mention Wear OS (not "Android Wear"), and should mention the tile and the complication (WO-G2). Missing this is listed as a common rejection reason.
6. Round screen layout check. The activity is a fixed `Column` with no `ScreenScaffold` or scrolling list. On the small round 192dp emulator, and at the largest system font size (WO-V1), the three-button row at the bottom is likely to be clipped at the curved edges (WO-V16). Verify on the 1.2 inch and 1.39 inch round emulators; moving to `ScreenScaffold` plus `TransformingLazyColumn` with a scroll indicator (WO-V8) would make it safe.
7. Companion-missing state, as described under standalone metadata.
8. Protocol lockstep test, so the two `WearSyncProtocol` copies cannot drift.

## Current Google Play requirements for a Wear OS app

Summarised from the pages linked at the end, as of this audit.

1. Separate artifact, same package. Wear OS APKs or bundles are uploaded and updated independently from the phone build, under the same package name, the same app signing key and the same store listing (so reviews and ratings are shared).
2. Form factor opt-in. In Play Console: Test and release, Advanced settings, Form factors tab, Add form factor, Wear OS. Add Wear OS screenshots to the listing, upload a Wear build to a test track, then come back to Advanced settings, opt in to Wear OS and accept the review policy.
3. Dedicated track. Wear OS releases go on dedicated Wear OS tracks (Google states this is required for Wear apps; Android TV and XR tracks are optional). The Wear track has its own testers and its own rollout, and new Wear builds can no longer be released on the phone track. This is what makes "phone first, watch later" painless.
4. Test first. Google recommends releasing to closed testing first, which produces a pre-launch report for the Wear build (stability, accessibility, security, and performance on physical devices).
5. Wear OS review. Separate from the phone review. Status appears under Wear OS on the Pricing and distribution page as Pending, Approved or Not approved; a rejection comes with an email listing issues, and you re-opt-in after fixing them. Common rejections: listing does not mention Wear OS, basic functionality broken or screenshots not matching the app, no Wear screenshot, layouts broken on round screens.
6. Target API. New Wear OS apps must target API 34 or higher (since 2025-08-31). 64-bit support required since 2026-09-15.
7. Quality guidelines. The items most relevant here are WO-P1 (target API), WO-P2 (no crashes), WO-P5 (non-standalone companion must work), WO-G2 (listing text), WO-G3 (icon spec), WO-G5 (screenshots), WO-G7 (same package and key), WO-V1, WO-V2, WO-V6, WO-V8, WO-V10, WO-V13, WO-V15, WO-V16.

## Phone release implications if the watch follows later

Shipping the phone alone is safe from Play's point of view (the phone build is unaffected by the absence of a Wear form factor), but three phone behaviours should be adjusted so the first release does not promise something that is not installable yet:

1. Hide the "Sync to Wear OS" section in Settings until the watch app is live, or at minimum fix bug 6 so it never says "Connected" without the `glucosehero_wear` capability.
2. Consider defaulting the sync toggle to off (or gating the periodic worker on the watch capability), so phones without the watch app do not run a 15-minute Wear worker for nothing.
3. Keep `WearMessageListenerService` and the capability file as they are; they are harmless without a watch app and mean the watch release later needs no phone update to start working, as long as the protocol is unchanged.

## Checklist

Before the phone's first release:
- [ ] Hide or gate the Settings "Sync to Wear OS" section, and make READY require the `glucosehero_wear` capability.
- [ ] Decide the sync toggle default (off, or worker gated on capability).
- [ ] Record the version code scheme (phone sequential, watch `2000001` and up, or the target-SDK prefix scheme) in both build files.

Before the watch release:
- [ ] Fix false "Logged" confirmation: capability-only targeting, phone acknowledgement, honest status text.
- [ ] Add confirmation or undo for the insulin quick log on tile and activity.
- [ ] Verify tile click handling cannot double-log; add a repeat guard.
- [ ] Catch send failures in the activity and tile.
- [ ] Handle DataItem deletion on the watch.
- [ ] Match the phone's backup exclusions or disable backup on the watch.
- [ ] Add a companion-missing state with a link to install the phone app.
- [ ] Set wear versionCode to the chosen scheme (unique, above every phone code).
- [ ] Enable minify and resource shrinking for `:wear`; smoke test a release build on a watch.
- [ ] Add a real launcher icon and use it for the app and the tile.
- [ ] Replace the tile preview with a 400 by 400 render of the real tile; add a tile description.
- [ ] Check layout on small and large round emulators at the largest font size.
- [ ] Add a protocol lockstep test between `:app` and `:wear`.
- [ ] Capture 1:1 Wear OS screenshots (activity, tile, complication on a watch face).
- [ ] Update the shared listing text to mention Wear OS, the tile and the complication.
- [ ] Play Console: add the Wear OS form factor, enable the dedicated Wear OS track, upload to closed testing, review the pre-launch report, opt in, roll out.

## Sources

- Package and distribute Wear OS apps: https://developer.android.com/training/wearables/packaging
- Wear OS app quality: https://developer.android.com/docs/quality-guidelines/wear-app-quality
- Manage form factor releases on dedicated tracks: https://support.google.com/googleplay/android-developer/answer/13295490
- Get started with tiles (manifest and preview checklist): https://developer.android.com/training/wearables/tiles/get_started
- Interact with tiles (click handling): https://developer.android.com/training/wearables/tiles/interactions
