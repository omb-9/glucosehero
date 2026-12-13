# Settings glossary sources

This file records where each definition in
`app/src/main/java/com/omb9/glucosehero/ui/settings/SettingsGlossary.kt` was
checked. It is a review aid, not medical advice. Every definition still needs
the project owner's final sign-off before release.

Sources were read on 2026-12-13. "Suggested revision" is given only where the
current text is inaccurate or unclear. Suggested revisions marked "applied"
were made in the Kotlin file because the current text was factually wrong;
the others are left for the owner to decide.

Where the glossary says "This is a record only; the app does not calculate a
dose", that wording is kept in every suggestion.

## GLUCOSE_UNIT

Used in: `GlucoseTargetsSection.kt` (glucose unit picker).

Current text:

> The measurement standard for your blood sugar readings. The options are
> milligrams per deciliter (mg/dL) or millimoles per liter (mmol/L).

Suggested revision (clarity only, not applied):

> The unit used to show your glucose readings: milligrams per deciliter
> (mg/dL) or millimoles per liter (mmol/L). 1 mmol/L is about 18 mg/dL.

Sources:

- https://diabetes.org/about-diabetes/common-terms (ADA glossary: mg/dL and
  mmol/L are units of concentration)
- https://www.niddk.nih.gov/-/media/Files/Strategic-Plans/Diabetes-in-America-3rd-Edition/DIA_Conversions.pdf
  (NIDDK conversion table: mg/dL x 0.0555 = mmol/L, mmol/L is the SI unit)

Note: Accurate. "Measurement standard" is vaguer than "unit"; the conversion
matches `GlucoseUnit.MGDL_PER_MMOL = 18.0182` in `UserSettings.kt`.

## TARGET_RANGE

Used in: `GlucoseTargetsSection.kt` (low and high target sliders).

Current text:

> Your ideal upper and lower blood sugar limits. The app uses these
> boundaries to calculate your Time in Range (TIR).

Suggested revision (clarity only, not applied):

> The lower and upper glucose limits you aim to stay between, as agreed with
> your care team. For most people this is 70 to 180 mg/dL. The app uses these
> limits to calculate your Time in Range (TIR).

Sources:

- https://diabetes.org/about-diabetes/devices-technology/cgm-time-in-range
  (ADA: time in range is time spent in the target range, 70 to 180 mg/dL for
  most people; talk with your doctor about the right levels for you)
- https://www.niddk.nih.gov/health-information/professionals/diabetes-discoveries-practice/clinical-targets-for-continuous-glucose-monitoring-data
  (NIDDK: TIR 70 to 180 mg/dL, more than 70 percent for most people)

Note: Accurate, and the app does use these limits for TIR
(`StatsViewModel.kt`, `timeInRangeCountsSince`). "Ideal" suggests a fixed
value; ADA frames the range as individual and set with a doctor.

## DURATION_OF_INSULIN_ACTION

Used in: `GlucoseTargetsSection.kt` (DIA setting).

Current text (before this change):

> How long a dose of rapid-acting insulin remains active in your body. The
> app uses this to estimate insulin still working (IOB) from doses you
> already logged.

Suggested revision (applied):

> How long a dose of rapid-acting insulin remains active in your body. The
> app uses this to estimate insulin still working (IOB) from the bolus doses
> you already logged. Basal doses are not counted.

Sources:

- https://www.cdc.gov/diabetes/about/how-to-use-insulin.html (CDC: rapid
  acting insulin onset 15 minutes, peak 1 hour, duration 2 to 4 hours)
- https://diabetes.org/health-wellness/medication/insulin-basics (ADA:
  rapid-acting duration about 2 to 4 hours)
- https://pmc.ncbi.nlm.nih.gov/articles/PMC3045234/ (Walsh, Roberts, Bailey,
  J Diabetes Sci Technol 2011, on NIH PubMed Central: an accurate DIA allows
  estimation of bolus insulin on board, also called IOB or active insulin)

Note: The clinical part was accurate and is unchanged. The app part was
wrong: `LogViewModel.kt` builds IOB only from entries with
`insulinBolusUnits`, and `IobCalculator.kt` models a rapid-acting curve, so
logged basal doses never feed IOB. The text now says so.

## CARB_RATIO

Used in: not referenced outside `SettingsGlossary.kt` at the time of
checking (no `SettingsGlossary.CARB_RATIO` call site found).

Current text:

> The number of carbohydrate grams covered by one unit of insulin, as given
> by your care team. For example, a CIR of 10 g/U means one unit of insulin
> covers 10 grams of carbs. This is a record only; the app does not
> calculate a dose from it.

Suggested revision (clarity only, not applied):

> The number of carbohydrate grams covered by one unit of insulin, as given
> by your care team. For example, a ratio of 10 g/U means one unit of insulin
> covers 10 grams of carbs. This is a record only; the app does not calculate
> a dose from it.

Sources:

- https://professional.diabetes.org/sites/default/files/media/sat_130_and_330_issacs.pdf
  (ADA professional presentation: insulin-to-carb ratio is how many grams of
  carbohydrate will be covered by 1 unit of insulin)
- https://pmc.ncbi.nlm.nih.gov/articles/PMC3045234/ (Walsh et al.: the
  carbohydrate factor measures how many grams of carb one unit of insulin
  covers)

Note: Accurate. The abbreviation "CIR" appears without being introduced;
replacing it with "a ratio" avoids an unexplained acronym.

## INSULIN_SENSITIVITY_FACTOR

Used in: not referenced outside `SettingsGlossary.kt` at the time of
checking.

Current text:

> How much one unit of insulin lowers your blood sugar, as given by your care
> team. This is also known as your correction factor. This is a record only;
> the app does not calculate a dose from it.

Suggested revision: no change suggested.

Sources:

- https://professional.diabetes.org/sites/default/files/media/sat_130_and_330_issacs.pdf
  (ADA professional presentation: ISF is how much 1 unit of insulin is
  expected to lower glucose)
- https://diabetes.org/sites/default/files/2023-10/NDEP-School-Guide-Full-508.pdf
  (NDEP school guide hosted by ADA: "an insulin correction factor (sometimes
  called an insulin sensitivity factor)", individualized by the care team)

Note: Accurate, including the correction factor alias.

## TARGET_GLUCOSE

Used in: not referenced outside `SettingsGlossary.kt` at the time of
checking.

Current text:

> The blood sugar number your care team gave you to aim for. This is a record
> only; the app does not calculate a correction dose from it.

Suggested revision: no change suggested.

Sources:

- https://professional.diabetes.org/sites/default/files/media/sat_130_and_330_issacs.pdf
  (ADA professional presentation: target is the goal glucose level used for
  corrections)
- https://pmc.ncbi.nlm.nih.gov/articles/PMC3045234/ (Walsh et al.: a single
  correction target, distinct from a glucose target range)

Note: Accurate. Clinically this number is mainly used for correction doses,
which the text already disclaims.

## HEALTH_CONNECT (technical term, revised)

Used in: `HealthConnectSection.kt` (screen title glossary icon).

Previous text claimed the app syncs "continuous glucose monitor (CGM)
readings, nutrition, or exercise with your other apps", which did not match
the code. The revised text lists what the app actually does:

- Imports glucose, nutrition, exercise, sleep, and menstrual cycle records
  (`HealthConnectRepository.readPermissions`).
- Writes glucose, nutrition, and exercise entries back, only for record
  types whose write permission is granted, and never echoes records that
  came from Health Connect (`HealthConnectRepository.writeEntry`,
  `writeEntries`).
- Optionally reads heart rate and active calories for exercise fueling
  alerts only (`exerciseFuelingPermissions`).

Source: https://support.google.com/android/answer/12201227?hl=en (Google
Android Help: data is stored locally on the device and apps get access only
when you grant it).

## AMOLED (technical term, revised)

Used in: `AppearanceSection.kt` (theme picker glossary icon).

Previous text described generic "Light, Dark, or System Default" options and
an eye strain claim. The app offers System, Light, and AMOLED
(`ThemeMode` in `UserSettings.kt`); its only dark palette is pure black
`#000000` (`Color.kt`, `Theme.kt`), used for AMOLED and for System when the
phone is in dark mode (`ThemeAppearance.kt`). The revised text describes only
that option and drops the eye strain claim.

Source: https://developer.android.com/develop/ui/views/theming/darktheme
(Android Developers: dark theme "reduces power usage by a significant amount,
depending on the device's screen technology").
