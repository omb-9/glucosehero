# Google Play Data safety form: draft answers

Draft for Play Console > Policy > App content > Data safety. Every answer cites the source file that justifies it. Items marked **JUDGMENT CALL** are places where Google's definitions can reasonably be read two ways; a recommendation is given, but the decision is yours.

Reference: Google's form guidance, "Provide information for Google Play's Data safety section" (https://support.google.com/googleplay/android-developer/answer/10787469), checked 2026-12-13.

## How Google's definitions apply to GlucoseHero

- **"Collect"** means the app transmits data off the device, including through libraries and SDKs. It does not depend on whether the developer receives it.
- **"Share"** means transferring collected data to a third party. Transfers the user starts and reasonably expects, or that follow a prominent in-app disclosure and consent, are not sharing. Transfers to a service provider acting for the developer are not sharing.
- **Exempt from "collect":** data processed only on the device; data sent off-device but processed ephemerally (kept in memory only for the request); and end-to-end encrypted data that nobody but sender and recipient can read.

GlucoseHero has no server. Most of what it does is on-device (Room/SQLCipher, DataStore, WorkManager pattern analysis, IOB, forecast, crisis matching) and needs no declaration. The paths that leave the device all go to a destination the user picked and configured (their AI provider, their webhook, their Nightscout, their WebDAV/Drive, their caregivers by SMS, their watch) or to Google Play services.

## Section 1: Data collection and security

| Question | Draft answer | Justification |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** (recommended). See JUDGMENT CALL A. | BYOK AI sends health data and user content off-device: `data/repository/ChatRepositoryImpl.kt`. Play services code scanner sends diagnostics: `data/vision/PlayServicesMealBarcodeScanner.kt` (ML Kit data disclosure). |
| Is all of the user data collected by your app encrypted in transit? | **Yes**, with a caveat (JUDGMENT CALL F). | Public hosts are HTTPS only; `data/remote/CleartextGuardInterceptor.kt` refuses plain HTTP to non-private hosts and is on every OkHttp client in `di/NetworkModule.kt`. `data/remote/AiEndpointGuard.kt` and `data/remote/WebhookUrlGuard.kt` require HTTPS for public hosts. SMS (Hypo SOS) is carrier transport, not app-encrypted. |
| Do you provide a way for users to request that their data is deleted? | **Yes.** See JUDGMENT CALL E. | No account, no server: the developer holds no copy. Users can delete entries and chat history in-app (`domain/repository/ChatRepository` `clearHistory`, `EntryRepositoryImpl.delete`), and uninstall or clear storage removes everything; the SQLCipher key is lost with the Keystore (`data/local/db/sqlcipher/SqlCipherPassphraseStore.kt`). |
| Independent security review | Optional. Not done. | |

### JUDGMENT CALL A: "Yes" or "No" overall

Arguments for **No**: the developer never receives anything; every destination is one the user configured and triggered. Arguments for **Yes**: Google defines "collect" as the app transmitting data off the device, not the developer receiving it, and the AI path sends a large block of health data automatically with each question. The Play services code scanner (ML Kit) also sends device and app diagnostics to Google regardless of user configuration.

**Recommendation: answer Yes**, declare the types below as collected for App functionality (and Analytics for the ML Kit diagnostics), and declare nothing as shared. A "No" on a diabetes app that talks to OpenAI or Gemini is likely to be challenged in review, and over-declaring carries no penalty.

## Section 2: Data types

"Optional" means the user can use the app without this collection. All collection below is optional. Purposes use Google's labels.

### Health and fitness

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Health info | Yes | No (JUDGMENT CALL B) | No (JUDGMENT CALL C) | Optional | App functionality | Glucose, insulin, carbs, meal descriptions, notes, averages, time in range, IOB, diabetes type sent to the user's AI provider: `ChatRepositoryImpl.assembleSystemPrompt()` and `buildPersonaSection()`. Full manual entry POSTed to user's webhook: `data/repository/EntryRepositoryImpl.kt` `broadcastWebhook()`, `data/remote/WebhookEntryPayload.kt`. Glucose value in SOS SMS: `crisis/HypoSosManager.kt` `sosMessage()`. Latest glucose to the user's watch: `wear/WearDataLayerClient.kt`. |
| Fitness info | Yes | No | No | Optional | App functionality | Exercise minutes in the AI context (`ChatRepositoryImpl`), exercise fields in the webhook payload (`WebhookEntryPayload.kt`). Heart rate and active calories from Health Connect are processed on-device only (`exercise/ExerciseFuelingWorker.kt`, `data/health/HealthConnectRepository.kt`) and need no declaration. |

### Personal info

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Name | Yes | No | No | Optional | App functionality | Optional profile name is in the AI system prompt: `ChatRepositoryImpl.buildPersonaSection()`. Caregiver names stay on device (`data/local/datastore/SettingsDataStore.kt` `CAREGIVER_CONTACTS_JSON`). |
| Other info | Yes | No | No | Optional | App functionality | Optional age, height, weight in the AI system prompt (`buildPersonaSection()`). |
| Phone number | No (JUDGMENT CALL D) | No | | | | Caregiver numbers are used as SMS recipients by the device's SMS stack (`crisis/HypoSosSmsSender.kt`); the app does not transmit them to any server. |
| Email, User IDs, Address, Race and ethnicity, Political or religious beliefs, Sexual orientation | No | No | | | | Not requested anywhere in the code. |

### Location

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Precise location | Yes (JUDGMENT CALL D) | No | No | Optional | App functionality | Last known location (fused, GPS, or network provider) as a Google Maps link in the Hypo SOS SMS to user-chosen caregivers: `crisis/HypoSosManager.kt` `lastKnownLocation()`, `sosMessage()`. Manifest: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`. |
| Approximate location | Yes (JUDGMENT CALL D) | No | No | Optional | App functionality | Same; coarse-only grants yield an approximate fix. |

### Messages

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| SMS or MMS | No (JUDGMENT CALL D) | No | | | | The app sends an SMS it composed (`HypoSosSmsSender.kt`); it never reads the user's messages. The content is already declared as Health info and Location. |
| Other in-app messages | Yes | No | No | Optional | App functionality | Hero AI chat messages (last 20 turns) sent to the user's AI provider: `ChatRepositoryImpl.buildApiMessages()`. |

### Photos and videos

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Photos | Yes | No | Yes, on the app side (JUDGMENT CALL C) | Optional | App functionality | Meal photo sent as a base64 data URI to the user's AI provider only when "send meal photos to Hero AI" is on (default off): `data/vision/MealPhotoCapture.kt`, `ui/components/AddEntrySheet.kt`, `SettingsDataStore` `SEND_MEAL_PHOTOS_TO_HERO_AI`. Never written to disk by the app. |
| Videos | No | No | | | | |

### Audio

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Voice or sound recordings | No | No | | | | No `RECORD_AUDIO` permission. Speech goes through the platform `RecognizerIntent` (`AddEntrySheet.kt` `launchSpeechRecognizer`), handled by a separate recognizer app. Only the transcribed text returns, and it is declared under App activity. |

### App activity

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Other user-generated content | Yes | No | No | Optional | App functionality | Free-text notes and meal descriptions in the AI context and webhook payload; quick-log sentences sent to the AI for parsing: `ChatRepositoryImpl.parseQuickLog()`, `data/nlp/QuickLogNlp.kt`. |
| In-app search history | No | No | | | | Food and log search are local (`ui/log/LogViewModel.kt` uses `FoodDao.search`, `EntryDao.searchEntries`). A barcode number sent to Open Food Facts is a product identifier, not search history (JUDGMENT CALL G). |
| App interactions | Yes, by Google SDK | No | | Optional | Analytics | ML Kit code scanner usage events (see App info and performance). Only if you decide the ML Kit rows apply (JUDGMENT CALL H). |
| Installed apps | No | No | | | | `XdripInstalledAppsCache` and manifest `<queries>` check for xDrip+/AAPS locally; nothing is transmitted. |

### App info and performance

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Diagnostics | Yes (JUDGMENT CALL H) | No | No | Optional | Analytics | ML Kit code scanner sends performance metrics, API configuration, error codes, and (with auto-zoom on, which `PlayServicesMealBarcodeScanner.kt` enables) scan-session zoom events to Google, per Google's ML Kit data disclosure page. |
| Crash logs, Other performance data | No | No | | | | No crash or analytics SDK in `gradle/libs.versions.toml` or `app/build.gradle.kts`. |

### Device or other IDs

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Device or other IDs | Yes (JUDGMENT CALL H) | No | No | Optional | Analytics | ML Kit sends a per-installation identifier and device model and OS version for diagnostics, per Google's ML Kit data disclosure page. The app itself reads no advertising ID or device ID. |

### Financial info

| Data type | Collected | Shared | Ephemeral | Required or optional | Purposes | Justification |
|---|---|---|---|---|---|---|
| Purchase history | No (JUDGMENT CALL I) | No | | | | `data/billing/BillingRepository.kt` uses Play Billing Library on-device; purchases are handled by Google Play, and the app sends nothing to any developer server. |
| User payment info, Credit score, Other | No | No | | | | |

### Not collected at all

Contacts, calendar, files and docs (exports go only where the user saves them), web browsing, emails.

## Paths that need no declaration, and why

| Path | Why exempt | Source |
|---|---|---|
| Open Food Facts barcode lookup | Sends only a product barcode, which is not user data about the person (JUDGMENT CALL G). | `data/remote/off/OpenFoodFactsApi.kt`, `data/remote/off/OffBarcodeLookup.kt` |
| Nightscout | Download only; the app sends the user's own token to the user's own server to read their data. No user data is uploaded. | `data/cgm/NightscoutCgmSource.kt`, `NetworkModule.provideNightscoutOkHttpClient()` |
| xDrip+/AAPS broadcasts | On-device inter-app broadcast, no network. | `data/cgm/xdrip/XdripBroadcastHandler.kt` |
| Encrypted WebDAV / Google Drive backup | AES-256-GCM envelope; the wrapping key is a non-exportable Keystore key, so only this install can read it. Fits the end-to-end encryption exemption. | `data/backup/EncryptedBackupCipher.kt`, `data/backup/EncryptedCloudBackupManager.kt`, `data/security/KeystoreManager.kt` |
| Health Connect reads and writes | On-device platform store; not a transmission off the device. | `data/health/HealthConnectRepository.kt` |
| User exports (JSON, Markdown, PDF, CSV) and auto-backup folder | User-initiated save or share through the Storage Access Framework or the share sheet. | `data/export/BackupManager.kt`, `data/export/ExportManager.kt`, `work/AutoBackupWorker.kt` |
| Android Auto Backup | System backup by Google under the user's Google account. The database and DataStore are excluded; see the owner notes in `privacy-policy.md` for files that are not. | `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` |

## Judgment calls

**A. Overall Yes or No.** Covered above. Recommendation: Yes.

**B. Is the BYOK AI provider "sharing"?** The provider (Gemini, OpenAI, OpenRouter, or a custom host) is a third party and not your service provider, because the user holds the account and key. But each transfer is started by the user sending a question, to a provider they chose, after the disclosure in Settings > Hero AI (`ui/settings/HeroAiSettingsCopy.kt` `DATA_USE_DESCRIPTION`) and, for custom hosts, an explicit confirmation dialog (`ai_endpoint_ack_body` in `res/values/strings.xml`). Google's user-initiated exemption therefore fits. **Recommendation: not shared**, but only after fixing the in-app copy, which currently says a built-in GlucoseHero model is used without a key (false) and does not mention that profile details are sent. If you do not fix the copy, declare Health info, Name, Other info, Photos, Other in-app messages, and Other user-generated content as **shared** too.

**C. Ephemeral?** The app does not keep the AI request after it is sent, but you cannot promise the provider processes it ephemerally (OpenAI, Gemini, and OpenRouter have their own retention). Google's ephemeral test is about the data's handling overall. **Recommendation: do not mark AI data as ephemeral**, except optionally Photos, which the app keeps only in memory. Leaving Photos non-ephemeral is the safer choice.

**D. Hypo SOS SMS and location.** The SMS goes from the phone to phone numbers the user entered, by carrier, and only after a countdown the user can cancel. That is a user-configured transfer, arguably not "collection" by the app in Google's server-centric sense. But it does transmit precise location and a glucose value off the device. **Recommendation: declare Location (precise and approximate) and Health info as collected for App functionality, not shared** (user-initiated, prominently disclosed in `res/values/strings.xml` `emergency_sos_disclaimer`). Do not declare "SMS or MMS" (that type means the user's messages) or "Phone number" (caregiver numbers are not transmitted except as the SMS destination).

**E. Deletion.** There is no account and no developer-held data, so the question is about data you collect. Answering **Yes** is reasonable because all app-held data is deletable in-app or by uninstall/clear storage, and data at the user's own AI provider or server is controlled by the user. Some reviewers expect a web deletion link only for apps with accounts; GlucoseHero has none. If Play asks for a deletion URL, point to the "Deleting your data" section of the published privacy policy.

**F. Encrypted in transit.** All public-internet traffic is HTTPS. Plain HTTP is allowed only to loopback, RFC1918, link-local, or `.local` hosts the user configured (self-hosted Ollama, a LAN webhook, LAN Nightscout), enforced by `CleartextGuardInterceptor.kt`; `res/xml/network_security_config.xml` permits cleartext app-wide on purpose so that interceptor can make the call. SMS is not app-encrypted. **Recommendation: answer Yes**, since the LAN-only HTTP and the SMS path are both user-configured, and Google's question is about data you collect.

**G. Open Food Facts.** A barcode number identifies a product, not a person, and no log data is attached (`OpenFoodFactsApi.product()` sends only the code and a fixed field list; the User-Agent carries the app name, version, and the developer's contact email). **Recommendation: not declared.** If you add online name search later (`OpenFoodFactsApi.search()` exists but is unused), consider declaring "In-app search history" as collected.

**H. ML Kit code scanner diagnostics.** Google's ML Kit Android data disclosure page (https://developers.google.com/ml-kit/android-data-disclosure) says ML Kit sends device information, app package and version, per-installation identifiers, and performance metrics to Google for "diagnostics and usage analytics," encrypted with HTTPS and not transferred to third parties, and that the developer is responsible for the form. Because the scanner runs inside Google Play services rather than in your APK, some developers argue it is Google's own collection. **Recommendation: declare Diagnostics and Device or other IDs as collected for Analytics, not shared.** It costs little and matches Google's own guidance.

**I. Play Billing and Wear Data Layer.** Both are Google Play services components. Google Play processes purchases under the user's Google account, and the Wear Data Layer moves the latest reading between the user's own paired devices (it can relay through Google when not directly connected). **Recommendation: no extra declaration** beyond Health info, which already covers the glucose value sent to the watch. Check the current Play Billing Library data disclosure before submitting in case Google now asks for Purchase history.

## Store listing note

The form shows "No data shared with third parties" and the collected types. Make the privacy policy URL in the form the same one linked in the app.
