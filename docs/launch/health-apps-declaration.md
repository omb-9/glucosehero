# Health apps declaration: draft answers

Draft for Play Console > Policy > App content > Health apps. Every app on any track must complete this form. Category names below are the ones on Google's current help page, "Provide information for the Health apps declaration form" (https://support.google.com/googleplay/android-developer/answer/14738291), checked 2026-12-13. Background on the categories: https://support.google.com/googleplay/android-developer/answer/13996367.

## Categories

### Health and fitness

| Category | Select? | Why (source) |
|---|---|---|
| Activity and Fitness | **Yes** | Exercise minutes and intensity logging; Health Connect exercise import and write-back; exercise-fueling alert from heart rate, active calories, and IOB (`exercise/ExerciseFuelingWorker.kt`, `data/health/HealthConnectRepository.kt`). |
| Nutrition and Weight Management | **Yes** | Carbs, protein, fat, and meal logging; barcode lookup via Open Food Facts; food library; meal-photo nutrition estimate; Health Connect nutrition import and write-back (`data/remote/off/`, `ui/foods/`, `data/vision/MealPhotoCapture.kt`). |
| Period Tracking | **Yes, if you keep `READ_MENSTRUATION`** (judgment call) | Health Connect menstruation periods are imported into the log as `#cycle` entries and used for tag impact cards (`HealthConnectMapper.kt`). If this is not a feature you want to defend, remove the permission and the cycle import instead. |
| Sleep Management | **Yes** (judgment call) | Health Connect sleep sessions are imported as `#sleep` entries and correlated with glucose (`HealthConnectMapper.kt`). The app does not manage sleep, but it reads sleep data for a user-facing feature, which is what reviewers look for. |
| Stress Management, Relaxation, Mental Acuity | No | Mood logging exists, but the app offers no stress or relaxation feature. |

### Medical

| Category | Select? | Why (source) |
|---|---|---|
| Diseases and Conditions Management | **Yes** | The core of the app: diabetes logging of glucose, insulin, carbs, CGM ingest from xDrip+, Nightscout, and Health Connect; time in range; eA1c; patterns (`README.md`, `data/cgm/`, `util/Ea1cCalculator.kt`). |
| Medication and Treatment Management | **Yes** | Insulin dose logging, medication entries, insulin-on-board estimate, supplies tracking, dosing profile record (`util/IobCalculator.kt`, `data/repository/SupplyRepositoryImpl.kt`, `res/values/strings.xml` `dosing_profile_intro`). |
| Emergency and First Aid | **Yes** | Hypo SOS texts caregivers with glucose and location after a severe low (`crisis/HypoSosManager.kt`). |
| Clinical Decision Support | **No** (judgment call, see below) | The app shows a glucose projection, IOB, and basal and carb-ratio test results with hints such as "basal may be low" (`forecast/`, `clinical/ClinicalTestModels.kt`). It states it does not recommend doses. Clinical decision support usually means tools for healthcare professionals. |
| Mental and Behavioral Health | No (judgment call) | Mood is logged, and notes matching crisis phrases show the 988 Lifeline card (`ui/components/CrisisSupportCard.kt`), but mental health is not a feature of the app. |
| Disease Prevention and Public Health | No | |
| Healthcare Services and Management | No | No provider booking, records, or telehealth. |
| Medical Reference and Education | No | |
| Physical Therapy and Rehabilitation | No | |
| Reproductive and Sexual Health | No | Cycle import is covered by Period Tracking. |
| Medical Device Apps | **No** (judgment call, see below) | The app is not cleared or registered as a medical device anywhere. |

### Health subjects research

None. The app is not used for research studies, clinical trials, or patient communities.

### Judgment call: medical device status

Answering "not a medical device" is accurate in the regulatory sense only if no regulator would classify the app as one. Several features sit close to that line:

- **Glucose projection** (`forecast/GlucoseForecastEngine.kt`) predicts future glucose from trend, insulin, and carbs.
- **Basal and carb-ratio tests** (`clinical/ClinicalTestEngine.kt`) output hints such as `BASAL_MAY_BE_LOW` and `ICR_MAY_BE_HIGH`.
- **Insulin on board** (`util/IobCalculator.kt`) and the **dosing profile** (ISF, CIR, target).
- **Hypo SOS** acts on a glucose threshold (54 mg/dL).

The app is careful not to calculate a dose, and its strings say so (`clinical_test_disclaimer`, `forecast_disclaimer`, `dosing_profile_record_caption`). Under US FDA policy, software that analyzes patient-specific data to suggest treatment changes can fall under device oversight, and under EU MDR (Rule 11) software that provides information used for treatment decisions is usually at least Class IIa. If you distribute in the EEA or Northern Ireland and a regulator considered the app a device, Play would require the MDR registration details (SRN, UDI-DI, eIFU link, and so on). This is a question for a regulatory adviser, not something these docs can settle. Options: keep the current features with the disclaimer and answer "not a medical device"; remove or soften the clinical test hints; or limit distribution while you get advice.

## Health Connect

The Health Connect permission declaration is a separate part of Play Console (App content > Health Connect). Each permission needs a specific, user-facing justification. Play gives reproductive health data heightened scrutiny and expects background and history access to be justified. See https://support.google.com/googleplay/android-developer/answer/12991134.

The permission list is in `app/src/main/AndroidManifest.xml`; the runtime sets are in `data/health/HealthConnectRepository.kt` (`readPermissions`, `exerciseFuelingPermissions`, `writePermissions`). Draft justifications:

| Permission | Draft justification |
|---|---|
| `READ_BLOOD_GLUCOSE` | Import glucose readings from CGM and meter apps into the user's on-device diabetes log, charts, time in range, and eA1c. |
| `WRITE_BLOOD_GLUCOSE` | Write glucose readings the user logs by hand so their other health apps can see them. |
| `READ_NUTRITION` | Import meals and carbs logged in other apps so the diabetes log shows carbs next to glucose. |
| `WRITE_NUTRITION` | Write meals and carbs the user logs by hand to Health Connect. |
| `READ_EXERCISE` | Import workouts so the log shows exercise next to glucose, and detect activity for the low-glucose exercise alert. |
| `WRITE_EXERCISE` | Write exercise the user logs by hand to Health Connect. |
| `READ_HEART_RATE` | Optional. Detect high-intensity activity while insulin on board is high, to warn the user of a possible low. Read on demand, not stored. |
| `READ_ACTIVE_CALORIES_BURNED` | Optional. Same exercise alert as heart rate. Read on demand, not stored. |
| `READ_SLEEP` | Import sleep sessions so the user can see how sleep relates to glucose. |
| `READ_MENSTRUATION` | Import cycle periods so the user can see how their cycle relates to glucose, a known effect in diabetes management. |
| `READ_HEALTH_DATA_HISTORY` | Let the user choose an initial import range longer than 30 days so their charts and eA1c include history. |
| `READ_HEALTH_DATA_IN_BACKGROUND` | Keep the log, widget, and low-glucose alerts current from CGM data in Health Connect while the app is closed (`work/HealthConnectSyncWorker.kt`). |

Before you submit:

1. **Rationale screen.** Health Connect requires the permissions rationale activity to show your privacy policy. The manifest TODO says `ACTION_SHOW_PERMISSIONS_RATIONALE` and `VIEW_PERMISSION_USAGE` currently land on the app's normal start screen. Add a screen that shows or links the published policy.
2. **Third-party transfer.** Health Connect data can reach the user's AI provider through Hero AI (imported entries are in the prompt built by `ChatRepositoryImpl`, including `#sleep` and `#cycle` markers). Either disclose and justify that in the declaration as a user-initiated transfer to a provider the user chose, or exclude Health Connect-sourced rows from the AI prompt. Excluding them is the safer path.
3. **Trim what you cannot defend.** If menstruation or sleep import is not important, removing those permissions makes approval easier.

## Medical disclaimer for the store description

The in-app disclaimer is the `settings_disclaimer` string in `app/src/main/res/values/strings.xml`. It is shown in `ui/settings/AboutSettingsScreen.kt`, `ui/settings/AiSettingsScreen.kt`, and `ui/chat/ChatScreen.kt` (not in `SettingsScreen.kt`, despite what README.md says). Its exact text:

> GlucoseHero logs what you enter and can project glucose from that log. It does not advise on dosing. Hero's answers are informational. Always confirm treatment decisions with your care team.

Suggested store description paragraph, which repeats that text and adds the "not a medical device" wording already used in the app's `forecast_disclaimer` and `clinical_test_disclaimer` strings:

```
Important: GlucoseHero logs what you enter and can project glucose from that log. It does not advise on dosing. Hero's answers are informational. Always confirm treatment decisions with your care team. GlucoseHero is a logging tool, not a medical device, and is not a substitute for professional medical advice or emergency services.
```

If you change the in-app string, change this paragraph to match.
