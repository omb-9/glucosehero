# ADR 0001: Severe-hypo SOS delivery path under Google Play policy

- Status: Proposed
- Date: 2026-09-20
- Deciders: human (this record recommends; it does not implement)
- Related PRs: Task 1 [#279](https://github.com/omb-9/glucosehero/pull/279), Task 2 [#280](https://github.com/omb-9/glucosehero/pull/280), Task 3 [#281](https://github.com/omb-9/glucosehero/pull/281), Task 4 [#282](https://github.com/omb-9/glucosehero/pull/282)

This is analysis only. No `SosDeliveryChannel` is implemented. No manifest, settings, or README change ships with this record.

## Context

GlucoseHero can arm a caregiver SOS when a fresh severe-hypoglycemia reading is not dismissed. After a timeout, `HypoSosManager.dispatchLocked` asks `HypoSosSmsSender.dispatch` to text caregivers. That is the only delivery path today. It depends on `SEND_SMS`, which Google Play treats as a restricted permission. The in-app copy promises unattended SMS. After Task 4, a Play build that cannot hold `SEND_SMS` reports failure honestly instead of pretending a messaging-app composer opened. There is still no verified unattended delivery path on a Play-distributed APK.

This record exists so the human chooses a path before the 14-day closed test and before store listing copy is written.

### Current code (Task 4 HEAD `8c6a2d0`)

Unattended radio send exists only when `SEND_SMS` is granted:

```32:47:app/src/main/java/com/omb9/glucosehero/crisis/HypoSosSmsSender.kt
    suspend fun dispatch(
        phone: String,
        body: String,
        hasSmsPermission: Boolean,
        processStarted: Boolean = SosProcessState.isStarted(),
    ): SmsSendStatus {
        val normalized = phone.filter { it.isDigit() || it == '+' }
        if (normalized.isBlank()) return SmsSendStatus.FAILED
        return if (hasSmsPermission) {
            sendViaRadio(normalized, body)
        } else {
            dispatchWithoutSmsPermission(processStarted) {
                handToMessagingApp(normalized, body)
            }
        }
    }
```

Without `SEND_SMS`, `dispatchWithoutSmsPermission` (`SosDispatch.kt`) does not send. If `SosProcessState.isStarted()` is false (typical unattended case: no started Activity, even if `HypoSosForegroundService` is running), it returns `SmsSendStatus.NOT_DELIVERABLE` and does not call `startActivity`. If the process is STARTED, it opens `ACTION_SENDTO` via `handToMessagingApp` and reports `HANDED_TO_MESSAGING_APP`, which is not radio success.

```20:29:app/src/main/java/com/omb9/glucosehero/crisis/SosDispatch.kt
internal fun dispatchWithoutSmsPermission(
    processStarted: Boolean,
    launchMessagingApp: () -> Boolean,
): SmsSendStatus {
    if (!processStarted) return SmsSendStatus.NOT_DELIVERABLE
    return if (launchMessagingApp()) {
        SmsSendStatus.HANDED_TO_MESSAGING_APP
    } else {
        SmsSendStatus.FAILED
    }
}
```

`SosProcessState.isStarted` reads `ProcessLifecycleOwner` `Lifecycle.State.STARTED`. Android 10+ can drop background `startActivity` without throwing; Task 4 stopped treating a non-throw as a successful handoff.

`dispatchLocked` (`HypoSosManager.kt`) still calls `smsSender.dispatch` for every caregiver with a phone. It persists `SosLastAttempt` and posts a failure notification when nothing was delivered. Honest reporting is not a delivery path.

The manifest declares `SEND_SMS` unconditionally (`app/src/main/AndroidManifest.xml`). There are no product flavors. Direct APK / Obtainium and a future Play AAB would currently ship the same permission.

### What the README and UI actually say

The README has no Rescue / caregiver-SOS section. The closest claims are:

> A chat assistant grounded in your logged data… **Not included out of the box.** (`README.md`, Hero AI assistant)

> On-device crisis detection: a note matching a fixed list of phrases shows a local crisis-support card… (`README.md`, Other)

Hero AI and the journal-text crisis card are not caregiver SMS. The README also states there is **no account** and **no backend server owned by this project**.

The overclaim is in the app, not the README:

> If glucose falls below 54 mg/dL and you do not dismiss the prompt, GlucoseHero can text designated caregivers with your glucose trend and GPS coordinates. (`emergency_sos_intro`)

> SOS texts are sent from this phone via SMS. (`emergency_sos_disclaimer`)

> If you do not respond, GlucoseHero will text your caregivers with this reading, trend, and location. (`hypo_sos_prompt_footer`)

Those strings describe unattended SMS. Without `SEND_SMS` they are false for the unconscious user. Task 4 made the last-attempt row and notifications tell the truth after the fact; it did not change this setup copy.

### Play policy evidence (fetched 2026-09-20)

**SMS / Call Log (restricted).** [Use of SMS or Call Log permission groups](https://support.google.com/googleplay/android-developer/answer/10208820) (Play Console Help, fetched 2026-09-20): intended uses are default SMS, Phone, or Assistant handler. Apps that are not a default handler may request a **temporary exception** when the permission enables listed core functionality **and** there is currently no alternative. The table includes **“Physical safety/emergency alerts to send SMS”** with eligible permission `SEND_SMS` only: “Apps that send SMS alerts in emergency situations.” Exceptions are “subject to Google Play review and approval.” GlucoseHero is not a default SMS/Phone/Assistant handler. It is a glucose logger; caregiver SOS is not documented in the README as the app’s main purpose. “Core functionality” in that policy means the app is broken without the feature. A rejected or incomplete declaration can remove the app from Play.

Companion-device SMS is a different exception (watch / car / home that send/receive SMS). A Wear data companion already exists (`WearMessageListenerService`); that is not caregiver SMS.

**14-day closed test.** [App testing requirements for new personal developer accounts](https://support.google.com/googleplay/android-developer/answer/14151465) (fetched 2026-09-20): personal accounts created after 13 November 2023 must run a closed test with at least 12 testers opted in continuously for the preceding 14 days before applying for production. Organization accounts are outside that wording. Restricted-permission declarations apply to closed testing as well as production ([Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291) states closed testing, open testing, and production). A `SEND_SMS` form that is missing or rejected can delay or block the APK that starts the 14-day clock. The clock itself is 14 continuous days of 12 testers; declaration review is extra calendar time on top, not a substitute.

**Other declaration-gated items already in this APK** (independent of SMS; each can delay the same closed test):

| Item in this tree | Where | Play gate |
| --- | --- | --- |
| `SEND_SMS` | `AndroidManifest.xml` | SMS/Call Log declaration ([10208820](https://support.google.com/googleplay/android-developer/answer/10208820)) |
| `USE_EXACT_ALARM` | Manifest SHIP CHECK comment: do not ship until Exact alarms declaration is filed | [Exact alarms](https://support.google.com/googleplay/android-developer/answer/13161072) (policy cited in-tree as alarm/timer or calendar) |
| `USE_FULL_SCREEN_INTENT` | SOS prompt FSI | [FGS and FSI requirements](https://support.google.com/googleplay/android-developer/answer/13392821): declaration from May 31 2024; from Jan 22 2025, default grant on Android 14+ only for calling or alarm core functionality |
| `FOREGROUND_SERVICE_SPECIAL_USE` ×2 | `HypoSosForegroundService`, `NightscoutForegroundService` | Same FGS article; Device and Network Abuse FGS rules ([16559646](https://support.google.com/googleplay/android-developer/answer/16559646)) |
| Health Connect set including `READ_HEALTH_DATA_IN_BACKGROUND` | Manifest health.* permissions | [Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291); [publish Health Connect](https://developer.android.com/health-and-fitness/health-connect/publish) |

**Background location (brief vs code).** The brief mentioned background location. This app does **not** declare `ACCESS_BACKGROUND_LOCATION`. SOS location is `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` at dispatch (`SosLocationSource`). Play’s [background location](https://support.google.com/googleplay/android-developer/answer/9799150) form is triggered by `ACCESS_BACKGROUND_LOCATION` on API 29+. Task 2 still reads last-known and `getCurrentLocation` while a foreground service may be running; that is not the Play background-location permission. Do not file that form unless the permission is added later.

## Decision (recommendation only)

**Not implemented. The human decides.**

Recommendation: **option (d) first** (Play variant without `SEND_SMS`; radio SMS only on the GitHub/Obtainium APK), **then option (a) only if** the human wants unattended Play delivery and is willing to argue the “Physical safety/emergency alerts” exception against a store listing that currently describes a logger.

Reasons, not a product lock-in:

- Unattended delivery on Play requires either Play-approved `SEND_SMS` or a new network/backend channel. Task 4 proved the no-permission path cannot reach caregivers when the user is unconscious.
- Option (d) unblocks the 14-day closed test from the SMS declaration specifically, matches the README’s local-first / no-backend claims, and keeps the only offline unattended path (carrier SMS) for sideload users.
- Option (a) is the only listed option that can work unconscious **and** offline on a Play build. It is also the option most likely to stall closed testing and most likely to lose a review because SOS is not the documented core of GlucoseHero.
- Option (b) needs a backend the README says this project does not own, and it fails without network on both phones.
- Option (c) has no documented third-party Android API that sends an unattended alert to emergency contacts.

## Options

Each option is scored on: requirements, build cost, Play review risk, unconscious user, no network, 14-day closed-test timeline.

“Unconscious” here means: timeout fired, no Activity STARTED, user cannot tap Send.

### (a) File the SEND_SMS declaration and keep radio SMS on Play

**What it requires.** Play Console SMS/Call Log declaration. The only listed exception that matches this feature is “Physical safety/emergency alerts to send SMS” (`SEND_SMS` only). The app must not be a default SMS handler. Store listing and in-app copy must present caregiver SOS as core functionality if that is the justification. Video and reviewer instructions. Privacy policy covering SMS content (glucose, name, maps URL). Exact-alarm, FSI, FGS specialUse, and Health Connect forms still required.

**Build cost.** Small if the current `HypoSosSmsSender.sendViaRadio` path is kept. Larger if review demands a default-handler UX (not recommended: GlucoseHero is not an SMS client). Copy and listing work is mandatory.

**Play review risk.** High. The exception exists on paper (fetched 2026-09-20). Approval is discretionary. A glucose logger whose README does not mention SOS is a weak “core functionality” story. Rejection means removing `SEND_SMS` from every track, including closed test.

**Unconscious.** Yes, if `SEND_SMS` is granted, radio is up, and `sendViaRadio` gets `RESULT_OK`.

**No network.** Yes (cellular SMS, not IP). Airplane / `RADIO_OFF` / `NO_SERVICE` still fail (already distinct statuses).

**14-day timeline.** Declaration review can delay the first closed-test APK. If the account is a personal account created after 2023-11-13, the 14 continuous days cannot start until a policy-acceptable build is on the closed track. Worst case: reject, strip SMS, restart testers.

**README under (a).** Add a Rescue section that states GlucoseHero can send an SMS from this phone if the user grants SMS and does not dismiss the prompt; it is not 911; Play distribution depends on a restricted-permission exception. Hero AI stays a separate BYOK chat feature.

### (b) Drop SMS; paired caregiver companion over FCM

**What it requires.** A second app (or a caregiver mode) on the recipient’s phone, Firebase (or equivalent) push, a project-owned backend to hold device tokens, and an account or pairing model. Conflicts with current README: “There is no account, no backend server owned by this project.” PHI (glucose, location) would leave the device.

**Build cost.** Large: new app or module, auth/pairing, token registry, payload encryption, Play listing for the companion, failure UX when FCM is missing.

**Play review risk.** Lower for SMS (remove `SEND_SMS`). Remaining gates: FSI, FGS, Health Connect, exact alarms. Push itself is normal. Data-safety form grows.

**Unconscious.** Yes only if both devices have network, the caregiver app is installed and has a live token, and FCM delivers. No tap required on the patient phone.

**No network.** No.

**14-day timeline.** Removing `SEND_SMS` avoids that form. Building the companion before closed test would delay the test by months. Closed-testing a Play build *without* SOS while the companion is unfinished is possible but then testers never exercise Rescue.

**README under (b).** Rescue would say caregivers must install a companion and keep network on; SMS is not used. Privacy section must drop “no backend owned by this project” or carve out SOS.

### (c) Platform Emergency SOS / emergency-contact integration

**What it requires.** A public API that lets a third-party app notify the user’s emergency contacts or trigger the system Emergency SOS without `SEND_SMS`. As of this writing, Android’s Emergency SOS / ELS / satellite SOS flows are OEM or user-initiated (power-button). There is no documented app API to fire those unattended to arbitrary caregivers. Contact-contract “ICE” numbers are not a send API.

**Build cost.** Unknown until an API exists; likely not implementable as a replacement for `HypoSosSmsSender`.

**Play review risk.** N/A if unused. Do not declare `SEND_SMS` “just in case.”

**Unconscious.** Not with public APIs today.

**No network.** Not applicable.

**14-day timeline.** Does not provide a Play delivery path. Choosing (c) as the *only* path means Play Rescue does not work.

**README under (c).** Must not promise caregiver text. Could tell the user to set up the phone’s own Emergency SOS; that is not GlucoseHero delivering an alert.

### (d) Product flavor: SMS in direct-APK / Obtainium only; gated out of Play

**What it requires.** A `play` vs `sideload` (or `obtainium`) flavor. Play flavor: no `SEND_SMS` in the merged manifest, SOS settings copy that does not promise unattended SMS (handoff-only or feature hidden). Sideload flavor: keep today’s radio path. Play Console SMS declaration not filed because the permission is absent. Other declarations (exact alarm, FSI, FGS, Health Connect) remain.

**Build cost.** Medium: Gradle flavors, source-set manifest, flavor-specific strings, tests that the Play variant’s merged manifest has no `SEND_SMS`. `SosDeliveryChannel` (below) would let sideload bind radio SMS and Play bind a no-op or composer-only channel.

**Play review risk.** For SMS, low if the Play AAB truly has no `SEND_SMS` (including via libraries). Residual risk from FSI / FGS / Health Connect / exact alarms.

**Unconscious.** Sideload: yes (radio SMS). Play: no (Task 4 `NOT_DELIVERABLE`).

**No network.** Sideload SMS: yes. Play: no unattended path.

**14-day timeline.** Best of the four for unblocking the personal-account closed test from *SMS* review. Testers on Play will not see working unattended SOS; the listing must not claim it. Sideload testers can still exercise radio SMS.

**README under (d).** Split Install: Play build does not send unattended caregiver SMS; GitHub Releases / Obtainium APK can, if the user grants SMS. Stop implying a single behavior.

## Addition (not required by the brief)

### (e) Dual-channel: FCM first, radio SMS second

Attempt a push to a companion, then `SEND_SMS` if push fails. Unconscious coverage is the union of (a) and (b). Play review is the *union of risks*: still need the SMS exception **and** a backend. Timeline is worse than (d). Only worth it if the human has already accepted both a backend and a SEND_SMS fight. Not recommended as the first move.

Wear OS: `WearMessageListenerService` can alert the *wearer*, not a remote caregiver. Useful as a prompt, not as Rescue delivery.

Server-side SMS (Twilio and similar): unattended and network-dependent; PHI on a server; needs an account; still not Play-restricted `SEND_SMS` on device. Conflicts with local-first README. Not recommended unless the project drops that constraint.

## Proposed abstraction (not implemented)

Today every path is `HypoSosSmsSender`. `HypoSosManager.dispatchLocked` should not know about radio vs FCM vs no-op.

Sketch only:

```kotlin
data class SosDeliveryRequest(
    val phone: String,
    val body: String,
    val label: String,
)

interface SosDeliveryChannel {
    val id: String
    suspend fun canAttempt(): Boolean
    suspend fun deliver(request: SosDeliveryRequest): SmsSendStatus
}
```

`dispatchLocked` would walk an ordered list of channels (`canAttempt` then `deliver`) and keep `RecipientSmsResult` / last-attempt persistence from Task 4. Example bindings:

- (a) / sideload (d): `RadioSmsChannel` wrapping today’s `sendViaRadio`
- Play (d): `NoOpOrComposerChannel` returning `NOT_DELIVERABLE` when not STARTED
- (b) / (e): `FcmCaregiverChannel` then optional radio

Do not add this interface until a path is chosen. Task 4 statuses (`SENT`, `HANDED_TO_MESSAGING_APP`, `NOT_DELIVERABLE`, `FAILED`, `NO_SERVICE`, `RADIO_OFF`) should stay the reporting vocabulary.

## Consequences

- Choosing nothing leaves Play Rescue as a listing risk: settings copy promises SMS, Task 4 will show `NOT_DELIVERABLE` in the field, and `SEND_SMS` remains in the Play AAB.
- Choosing (d) requires README and `emergency_sos_*` copy to differ by flavor (out of scope for this ADR).
- Choosing (a) requires treating SOS as core in the Play listing, which is a product positioning change relative to the current README.
- Choosing (b) is a privacy-architecture change (backend + PHI), not a small sender swap.
- Exact-alarm, FSI, FGS specialUse, and Health Connect declarations are not solved by any SMS option. They sit on the same closed-test critical path.

## Open questions for the human

1. Is the Play Console account a **personal** account created after 13 November 2023 (12 testers × 14 continuous days), or an organization account?
2. Is caregiver SOS a **Play headline** (core functionality) or a **sideload extra**? This decides whether (a)’s exception is even arguable.
3. Is a **project-owned backend** and caregiver identity acceptable? The README currently forbids it.
4. Are you willing to **delay or restart** the 14-day closed test to fight a `SEND_SMS` declaration?
5. Should the **Play listing omit Rescue** until a path is approved, even if the sideload APK keeps SMS?
6. Confirm: no `ACCESS_BACKGROUND_LOCATION` will be added for SOS (Task 2 uses foreground/last-known only). If that changes, a separate Play location declaration appears.
7. Who files the already-noted **USE_EXACT_ALARM** SHIP CHECK, FSI, two `specialUse` FGS types, and Health Connect forms? SMS is not the only gate.

## References

- [Use of SMS or Call Log permission groups](https://support.google.com/googleplay/android-developer/answer/10208820), fetched 2026-09-20
- [Permissions and APIs that Access Sensitive Information](https://support.google.com/googleplay/android-developer/answer/16558241), fetched 2026-09-20
- [App testing requirements for new personal developer accounts](https://support.google.com/googleplay/android-developer/answer/14151465), fetched 2026-09-20
- [Understanding foreground service and full-screen intent requirements](https://support.google.com/googleplay/android-developer/answer/13392821), fetched 2026-09-20
- [Device and Network Abuse (FGS)](https://support.google.com/googleplay/android-developer/answer/16559646), fetched 2026-09-20
- [Understanding location in the background](https://support.google.com/googleplay/android-developer/answer/9799150), fetched 2026-09-20
- [Provide information for the Health apps declaration form](https://support.google.com/googleplay/android-developer/answer/14738291), fetched 2026-09-20
- In-tree: `HypoSosSmsSender.dispatch`, `handToMessagingApp`, `dispatchWithoutSmsPermission`, `SosProcessState.isStarted`, `HypoSosManager.dispatchLocked`, `app/src/main/AndroidManifest.xml`, `README.md`, `emergency_sos_intro` / `emergency_sos_disclaimer` / `hypo_sos_prompt_footer`
