# GlucoseHero Privacy Policy

Effective date: EFFECTIVE_DATE_PLACEHOLDER

GlucoseHero ("the app") is a glucose, insulin, and meal logger for Android. This policy explains what the app stores, what leaves your phone, when, and where it goes. It is written to match what the app's code actually does.

## The short version

- There is no GlucoseHero account and no GlucoseHero server. We (the developer) do not receive your health data, your logs, your notes, or your settings.
- Your log is stored on your phone in an encrypted database.
- Nothing about your health leaves your phone unless you turn on a feature that sends it somewhere you chose: your own AI provider, your own webhook, your own Nightscout site, your own WebDAV server or Google Drive, Health Connect, your own Wear OS watch, or the people you list for the low-glucose SOS.
- There are no ads, no analytics, and no crash-reporting tools in the app.

## 1. What is stored on your phone, and how

Everything you log stays in the app's private storage on your device:

- **Your log.** Glucose readings, insulin doses, carbs, protein, fat, meals, exercise, mood, medication entries, notes, saved foods, supplies, insight cards, Hero AI chat history, and questions waiting to be sent when you are offline. These are kept in a database that is encrypted with SQLCipher (256-bit AES). The database key is generated on your phone and is itself encrypted with a key held in the Android Keystore, which cannot be copied off the device.
- **Your settings and profile.** Display preferences, target range, dosing profile values you record, your optional profile (name, age, diabetes type, height, weight, and who the profile is for), caregiver contacts for the SOS feature, and the addresses you enter for optional services. These are kept in the app's private settings files (Android DataStore). These files are protected by Android's app sandbox but are not encrypted as a whole.
- **Your secrets.** Your AI provider API key, your Nightscout token or API secret, your WebDAV password, and any Google Drive access token are encrypted with an Android Keystore key before they are saved. They are decrypted only in memory when a request is made. On some phones and emulators the Keystore is software-backed rather than inside secure hardware.
- **A daily Markdown summary.** Each night the app writes a plain-text Markdown file of the previous day's entries (including notes) into the app's own folder on your device storage (Android/data/com.omb9.glucosehero/files/Documents). These files are not encrypted. Android removes this folder when you uninstall the app.
- **Safety copies made during a restore.** When you restore a backup file, the app first saves a copy of your current data (up to the two most recent copies) as plain JSON in its private storage, so you can undo the restore.
- **Temporary files.** PDF and CSV reports you create are written to the app's cache so you can share them.

## 2. What leaves your phone, and where it goes

Each of the paths below is the complete list of network connections the app makes. Plain (unencrypted) HTTP is refused for any address that is not on your own local network or your own device.

### Food lookup (Open Food Facts)

When you scan a product barcode, the app sends only the barcode number to Open Food Facts (world.openfoodfacts.org) to get the product's name and nutrition values. Your logs are never sent. The request identifies the app by name, version, and the developer's contact address, as Open Food Facts requires. A product you have looked up before is answered from the copy saved on your phone. Searching foods by name searches only the foods saved on your phone in this version. You can turn barcode lookup off in Settings, under Meal Logging. Barcode scanning itself is done by Google Play services' code scanner, which runs outside the app (see "Google services" below).

Open Food Facts is run by a non-profit and has its own privacy policy.

### Hero AI (your own AI provider)

Hero AI works only after you enter your own API key for Google Gemini, OpenAI, OpenRouter, or another OpenAI-compatible service you name (for example, a model running on your own computer). When you use Hero AI, the app sends a request directly from your phone to that provider. We are not in the middle and never see it.

What is sent with a chat question:

- Your question and up to the last 20 messages of the conversation.
- Your profile details if you filled them in: name, age, diabetes type, height, weight, and whether the profile is for you or for someone you care for.
- Your target range and display unit.
- 7, 14, and 30-day average glucose, 14-day time in range, and how many readings came from a CGM versus manual entries.
- Daily average, minimum, and maximum glucose for the last 14 days.
- Your 30 most recent entries: date, time, glucose, insulin doses, carbs, protein, fat, meal description, exercise minutes, and notes. These can include entries imported from Health Connect.
- An estimate of insulin still active, worked out on your phone from doses you logged.
- Patterns the app found between tagged meals and glucose afterwards.

What is not sent: medication names and doses, and whether you marked yourself as feeling sick. A message or note that matches the app's list of crisis phrases is not sent to the AI; the app shows crisis support information on your phone instead.

Other Hero AI features:

- **Meal photos.** If you turn on "send meal photos to Hero AI" (off by default) and take a meal photo, the photo is sent to your AI provider for a nutrition estimate. The photo is held in memory only and is not saved by the app.
- **Quick log by text or voice.** If you type or speak a sentence such as "40 grams of oatmeal and 3 units," that sentence is sent to your AI provider to fill in the entry form. If no AI is set up, the app parses it on your phone instead. Voice input uses your phone's speech recognition service (often provided by Google), which runs as a separate app; GlucoseHero does not record audio itself and does not have the microphone permission.
- **Offline questions.** A question asked without a connection is saved on your phone and sent when you are back online. Queued questions older than 30 minutes are not sent.

For OpenRouter, the app asks OpenRouter to route only to providers that do not collect prompts for training. Each provider handles your data under its own privacy policy and terms, so please read the policy of the provider you choose. You can turn Hero AI off in Settings.

### Local webhook (optional, off by default)

If you enter a webhook address in Advanced settings, each time you save a manual glucose entry the app sends that entry to your address as JSON. The entry includes the glucose value, time, meal context, insulin doses, carbs, protein, fat, meal description, exercise, mood, and note. The address must use HTTPS unless it is on your own local network.

### Nightscout (optional, off by default)

If you connect your Nightscout site, the app downloads your CGM readings from it every 5 minutes. It sends your access token or API secret to your site to sign in, and nothing else. It does not upload glucose, notes, or any other data to Nightscout. A foreground notification is shown while this runs.

### xDrip+ and AndroidAPS (optional, off by default)

If you turn this on, the app listens for glucose readings that xDrip+ or AndroidAPS broadcast on your phone. This does not use the internet. On Android 13 and below, Android does not tell the app which app sent a broadcast, so another app on your phone could send it a reading while xDrip+ or AndroidAPS is installed.

### Encrypted cloud backup to WebDAV or Google Drive (optional, off by default)

If you set up a WebDAV server or provide a Google Drive access token, the app can upload a backup of your data to it, by hand or after each automatic backup. The backup is encrypted on your phone with AES-256 before it is uploaded, using a key held in your phone's Android Keystore. Your server or Google Drive receives only unreadable data. Because the key never leaves your phone, these backups can be restored only on the same installation of the app; they cannot be opened on a new phone or after a reinstall.

### Google Play Billing

The app connects to Google Play's billing service on your phone to check whether you have a GlucoseHero Pro subscription. If you buy one, the purchase is handled entirely by Google Play using your Google account; we do not receive your payment details. Google's privacy policy applies.

### Google services

- **Barcode scanning** uses Google Play services' code scanner. Google states that its ML Kit libraries send Google diagnostic and usage information (such as device model, OS version, app package name and version, and performance metrics) and do not send the scanned image to the app developer. See Google's ML Kit terms and privacy information.
- **Wear OS** uses Google Play services' Wearable Data Layer (see below).

## 3. Health Connect

If you connect Health Connect, you choose which data types the app may access in Health Connect's own permission screen. You can change this at any time in Health Connect.

The app can read:

- Blood glucose
- Nutrition
- Exercise sessions
- Sleep sessions
- Menstruation periods
- Heart rate and active calories burned (optional, used only for the exercise alert described below)
- Past data (older than 30 days) and data in the background, so imports can include history and keep running when the app is closed

The app can write:

- Blood glucose, nutrition, and exercise entries you log by hand, so other health apps can see them. If you delete such an entry in the app, the app deletes the copy it wrote to Health Connect.

Imported glucose, nutrition, exercise, sleep, and cycle records are saved in the app's encrypted database. Heart rate and active calories are read only to decide whether to show an exercise alert when you may be active with a lot of insulin on board; they are not saved. Health Connect data is used only to provide the app's features to you. It is not used for advertising, is not sold, and is not sent to us. Imported entries, including the sleep and menstrual cycle markers the app adds to your log for them, can appear in the Hero AI context described above if you use Hero AI with your own provider.

## 4. Camera

The camera is used only when you tap the meal photo button, which appears only when meal photos are turned on. The photo is taken with your phone's camera app, kept in memory, and sent to your AI provider for a nutrition estimate. Barcode scanning is handled by Google Play services and does not use the app's camera permission.

## 5. Location and SMS (Hypo SOS)

Hypo SOS is off by default. If you turn it on and add caregiver contacts:

1. When your latest glucose reading is below 54 mg/dL (3.0 mmol/L), the app shows an alert and starts a countdown (5 minutes by default).
2. If you do not dismiss the alert in time, the app sends a text message from your phone, through your mobile carrier, to each caregiver phone number you added.
3. The message says that GlucoseHero detected a severe low, gives the glucose value and whether it is falling or rising, and includes a Google Maps link with your phone's last known location if you granted location permission. Without location permission, the message says "location unavailable."

Location is read only at that moment, using the last location your phone already knows. The app does not track your location over time and does not use location for anything else. If you do not grant the SMS permission, the app instead opens your messaging app with the text filled in, and you send it. Standard text message charges from your carrier may apply. Caregiver names and phone numbers are stored only in the app's settings on your phone. Hypo SOS is not a substitute for emergency services.

## 6. Notifications

The app can show notifications for post-meal reminders (on by default, silent), new insights, exercise alerts, Nightscout sync status, and Hypo SOS. Notifications are created on your phone. Some include glucose values, which may be visible on your lock screen depending on your phone's lock-screen settings.

## 7. Wear OS watch and home-screen widget

If you use the GlucoseHero watch app, your phone sends your latest glucose reading, its trend, your display unit, and your target range to your paired watch using Google Play services' Wearable Data Layer. Quick entries you make on the watch (water, carbs, or insulin) are sent back to your phone and saved in your log. This happens only between devices signed in to your Google account. Watch sync is on by default when a paired watch has the app; you can turn it off in Settings. The home-screen widget shows your latest reading on your home screen.

## 8. Backups and exports

- **Android backup.** Android's automatic backup to your Google account is enabled for the app, but the app's encrypted database and its settings files are excluded from both cloud backup and device-to-device transfer. Other app files, such as the daily Markdown summaries and any restore safety copies described in section 1, are not excluded and may be included in Android's backup if backup is turned on for your phone.
- **Exports you make.** From Settings you can export a full JSON backup, Markdown files by month, or (from the Stats screen) a PDF or CSV report. JSON backups can be saved encrypted or unencrypted. An unencrypted export is a readable copy of your health data; where you save it or who you share it with is up to you. API keys and service passwords are never included in exports.
- **Automatic backup folder.** If you turn on automatic backup and pick a folder, the app writes a JSON backup into that folder once a day while your phone is charging and idle, keeping the five most recent. These files are not encrypted. If you also set up WebDAV or Google Drive, an encrypted copy is uploaded there too.

## 9. Deleting your data

- **In the app.** You can delete individual entries, clear the Hero AI chat history, remove caregiver contacts, and clear stored cloud backup credentials. Restoring a backup with "Replace everything" deletes all existing data on the phone first.
- **Everything at once.** Uninstalling the app, or using Android Settings > Apps > GlucoseHero > Storage > Clear storage, deletes the database, settings, and the app's files on your phone. Because the database key is tied to the Android Keystore, the database cannot be recovered after uninstall.
- **Copies outside the app are not deleted automatically.** This includes files you exported or saved to a backup folder, encrypted backups on your WebDAV server or Google Drive, entries the app wrote to Health Connect (delete them in Health Connect), anything already sent to your AI provider or webhook (governed by that service), and Android's own cloud backup of the app (managed in your Google account).

Because we do not have an account system or a server, we hold no copy of your data to delete.

## 10. Ads, analytics, and selling data

The app has no advertising, no analytics, and no crash reporting. We do not sell or rent your data, and we do not use it to build profiles.

## 11. Security

Your log is encrypted at rest with SQLCipher. Secrets are encrypted with Android Keystore keys. Network connections to public internet services use HTTPS, and plain HTTP is allowed only to addresses on your own local network. Your AI key is attached only to the AI provider address you set, and custom AI addresses must be confirmed by you before anything is sent. No system is perfectly secure; keeping your phone locked and up to date helps protect your data.

## 12. Children

GlucoseHero is not directed at children under 13, and we do not knowingly collect personal information from children. A parent or caregiver may use the app to keep a log for a child; that log stays on the caregiver's phone under the caregiver's control, and we do not receive it.

## 13. Not medical advice

GlucoseHero logs what you enter and can project glucose from that log. It does not advise on dosing. Hero's answers are informational. Always confirm treatment decisions with your care team.

## 14. Changes to this policy

If we change this policy, we will update the effective date above and publish the new version at the same address. If a change affects what leaves your phone, we will also describe it in the app's release notes.

## 15. Contact

Questions about this policy or your privacy: CONTACT_EMAIL_PLACEHOLDER

---

## Notes for the owner (delete before publishing)

These are things the code does that README.md does not mention, places where README.md or in-app text disagree with the code, and items I was unsure about. Some of them may be worth fixing in code before launch rather than disclosing.

1. **Daily Markdown export runs for everyone, unencrypted.** `GlucoseHeroApp.scheduleDailyMarkdownExport()` schedules `DailyMarkdownWorker` unconditionally. `MarkdownExporter.exportDayToLocalStorage()` writes the previous day's entries, notes included, to `getExternalFilesDir(DIRECTORY_DOCUMENTS)` every night with no setting and no pruning. README does not mention this. App-specific external files are included in Android Auto Backup by default, and `backup_rules.xml` / `data_extraction_rules.xml` exclude only `datastore/` and the database. The policy discloses it as written; consider gating it behind a setting and excluding `domain="external"` from backup.
2. **Restore safety copies are plaintext and not excluded from backup.** `BackupManager.writePreImportSnapshot()` writes full plaintext JSON to `filesDir/backups/pre-import-*.json` (keeps 2). `filesDir` is not excluded in the backup rules, so these can go to Google cloud backup. README says raw log data is not copied to Google backup. Consider excluding `domain="file" path="backups/"`.
3. **README calls the database a "Room SQLite database."** It is SQLCipher-encrypted (`DatabaseModule.kt`, `SqlCipherRoomFactory`). README should say so.
4. **README says food-name search goes to Open Food Facts.** It does not in this build. `OpenFoodFactsApi.search()` exists but nothing calls it; `LogViewModel` searches only the local `FoodDao` ("Version 1 never hits the Open Food Facts search endpoint"). The policy describes barcode-only. `FoodLibraryViewModel` also calls Open Food Facts when you refresh a saved food that has a barcode.
5. **WebDAV and Google Drive encrypted cloud backup is not in README.** `EncryptedCloudBackupManager`, `WebDavCloudBackupStore`, `GoogleDriveCloudBackupStore`, wired in `BackupSection.kt` and `AutoBackupWorker`. The Drive path needs a user-pasted OAuth access token, which is unusual and will expire in about an hour; you may want to hide Drive until there is a real sign-in flow. Note that these encrypted blobs cannot be restored on a new phone or after reinstall, which users may not expect from a "backup."
6. **The "local webhook" is not limited to local addresses.** `WebhookUrlGuard` accepts any HTTPS URL, and the payload is the whole entry (insulin, carbs, meal, note, mood), not just glucose. README says "a saved manual glucose entry." The policy describes the full payload.
7. **In-app Hero AI copy is inaccurate.** `HeroAiSettingsCopy.DATA_USE_DESCRIPTION` says "GlucoseHero's model is used unless you add your own API key," but there is no managed key: `SettingsRepositoryImpl.resolveAiConfig()` throws `ApiKeyMissingException` for OpenRouter without a key. The same copy omits that profile details (name, age, diabetes type, height, weight, caregiver relationship) are sent (`ChatRepositoryImpl.buildPersonaSection`). Fix the copy so it matches this policy, since Play treats that screen as your prominent disclosure.
8. **Pro subscription with nothing behind it.** `BillingRepository` connects and queries purchases at startup, but no UI calls `purchaseMonthly()`/`purchaseYearly()` and the managed AI tier cannot work without a key. Do not create the Play subscription products until the managed tier exists, or Play may treat it as selling a non-functional feature.
9. **Heart rate and active calories.** README lists Health Connect imports as glucose, nutrition, exercise, sleep, and cycle. The app also requests `READ_HEART_RATE` and `READ_ACTIVE_CALORIES_BURNED` for `ExerciseFuelingWorker`. I read them as used in memory only and not stored; please confirm.
10. **Health Connect data reaches a third party via Hero AI.** HC-imported nutrition and exercise entries are in the "30 most recent entries" block, and HC glucose samples feed the averages. Imported sleep and menstruation records become log entries whose note is a `#sleep` or `#cycle` tag (`HealthConnectMapper.toEntry()`), and notes are included in the prompt, so menstruation data can reach the AI provider. Play gives reproductive health data heightened scrutiny. Health Connect policy restricts transferring HC data to third parties. The transfer is user-initiated to a provider the user chose, but you will need to justify it in the Health Connect declaration, or exclude `source = HEALTH_CONNECT` rows from the AI prompt.
11. **No in-app privacy policy link, and no Health Connect rationale screen.** I found no privacy policy link anywhere in the app. Play requires one in-app. The manifest TODO says both Health Connect rationale routes land on the normal start screen; Health Connect requires that route to show your privacy policy.
12. **Hypo SOS message always uses mg/dL** (`HypoSosManager.sosMessage`), even for mmol/L users. The caregiver may misread it. Not a privacy issue, but worth a fix.
13. **"My Patient" profile target** (`ProfileTarget.PATIENT`) suggests clinicians could log patient data. That raises professional-use questions (for example HIPAA if a US provider uses it). The policy only addresses caregivers. Consider removing that option or adding terms of use.
14. **Disclaimer location.** README says the disclaimer is in `SettingsScreen.kt`; it is actually the `settings_disclaimer` string in `res/values/strings.xml`, shown in `AboutSettingsScreen.kt`, `AiSettingsScreen.kt`, and `ChatScreen.kt`.
15. **Wear sync defaults on.** `WearSyncSettingsStore.syncEnabled` defaults to `true` (toggle in `WearOsSettingsSection.kt`). README does not mention Wear OS at all. The Wearable Data Layer can relay through Google's servers when the phone and watch are not directly connected; I describe it as "between devices signed in to your Google account." I did not audit the `:wear` module beyond its manifest.
16. **Developer identity.** Play requires the policy to name the developer entity shown on the store listing or the app. The policy names the app; add your legal or trade name (for example OMB9 or Chromagrid) if you want it shown. The Open Food Facts User-Agent hardcodes `outreach@chromagrid.com`; make sure that mailbox is fine being public.
17. **Hypo SOS is not in README.** README never mentions the SMS, location, exact-alarm, full-screen-intent, or foreground-service use in `crisis/`. Play treats `SEND_SMS` as a restricted permission (see `docs/launch/README.md`).
18. **Notifications on the lock screen.** No notifier sets `setVisibility`, so glucose values follow the system lock-screen setting. Consider `VISIBILITY_PRIVATE` with a public version for the SOS and insight notifications.
