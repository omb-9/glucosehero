package com.omb9.glucosehero.ui.settings

/**
 * Definitions for settings terms a non-specialist might not know.
 *
 * The clinical definitions were checked against public sources listed in
 * docs/glossary-sources.md. They still need the project owner's final
 * sign-off (and medical review) before release.
 */
object SettingsGlossary {
    // TODO(owner): the definitions below were checked against the sources in
    // docs/glossary-sources.md and still need the owner's final sign-off
    // before release. Do not change them from memory; update that file too.
    const val GLUCOSE_UNIT = "The measurement standard for your blood sugar readings. The options are milligrams per deciliter (mg/dL) or millimoles per liter (mmol/L)."
    const val TARGET_RANGE = "Your ideal upper and lower blood sugar limits. The app uses these boundaries to calculate your Time in Range (TIR)."
    const val DURATION_OF_INSULIN_ACTION = "How long a dose of rapid-acting insulin remains active in your body. The app uses this to estimate insulin still working (IOB) from the bolus doses you already logged. Basal doses are not counted."
    const val CARB_RATIO = "The number of carbohydrate grams covered by one unit of insulin, as given by your care team. For example, a CIR of 10 g/U means one unit of insulin covers 10 grams of carbs. This is a record only; the app does not calculate a dose from it."
    const val INSULIN_SENSITIVITY_FACTOR = "How much one unit of insulin lowers your blood sugar, as given by your care team. This is also known as your correction factor. This is a record only; the app does not calculate a dose from it."
    const val TARGET_GLUCOSE = "The blood sugar number your care team gave you to aim for. This is a record only; the app does not calculate a correction dose from it."
    const val HEALTH_CONNECT = "Android's on-device hub where health and fitness apps share data. With your permission, GlucoseHero imports glucose, nutrition, exercise, sleep, and menstrual cycle records from Health Connect, and writes the glucose, nutrition, and exercise entries you log in GlucoseHero back to it. Each data type has its own permission. If you also allow heart rate and active calories, the app reads them only for exercise fueling alerts."
    const val AMOLED = "A true dark theme that uses pure black (#000000) backgrounds instead of dark gray. On AMOLED and OLED screens, black pixels are switched off, which can reduce battery use. This is also the theme the app uses when System is selected and your phone is in dark mode."
}
