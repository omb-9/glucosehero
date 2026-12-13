# Rescue: emergency medication access (proposal)

Status: proposal only. No app code exists for this yet. Drafted 2026-12-13.

Every legal rule, program detail, price and phone number in this document is marked **to verify**. Nothing here is settled. The owner must check each item against its primary source before any of it ships in the app (see [Content review process](#content-review-process)).

## 1. What Rescue is

Rescue is a small, mostly offline section of GlucoseHero for the moment someone is about to run out of insulin or supplies, or already has. It answers four questions:

1. Where is a pharmacy near me right now?
2. Can a pharmacist give me an emergency supply of insulin without a new prescription in my state (the laws often called Kevin's Law)?
3. Which manufacturer, government and nonprofit programs cap or cover insulin cost?
4. What should I do right now if I am out of insulin or supplies?

Rescue is informational. It does not decide eligibility, it does not tell anyone they qualify for anything, it does not suggest doses or insulin substitutions, and it always points to a pharmacist, the person's care team and emergency services.

### Non-goals

- No in-app pharmacy search, store hours, inventory or price lookup.
- No Places API, GoodRx, or any other third-party pharmacy or pricing API (the README states there is no Places or GoodRx integration, and this plan keeps it that way).
- No eligibility calculator, no application forms, no submitting anything to a manufacturer.
- No coverage outside the US in v1 (see open decisions).
- No dosing, conversion, or "switch to human insulin" instructions.

## 2. How it fits what exists

| Existing piece | Where | How Rescue uses it |
|---|---|---|
| Privacy rules | `README.md`, Privacy section | Rescue adds no new network path from the app. Hand-offs to the maps app, dialer or browser happen only when the user taps. See section 4. |
| Crisis package | `app/src/main/java/com/omb9/glucosehero/crisis/` | Rescue lives next to it as a sibling package, `com.omb9.glucosehero.rescue`, and reuses the same patterns: a Compose screen plus Hilt ViewModel (as in `EmergencySosSettingsScreen` and `EmergencySosViewModel`), DataStore for small user settings, `kotlinx.serialization` models (as in `HypoSosModels.kt`). Rescue does not touch the SOS alarm, SMS or location code. |
| `CrisisSupportCard` | `ui/components/CrisisSupportCard.kt` | Its rule "Do not invent replacements" for hotline numbers is the model for Rescue: every number and URL comes from the reviewed dataset, never from code literals scattered across screens. The 911 action follows the same `ACTION_DIAL` pattern (dialer opens, the user presses call). |
| `CrisisDetector` | `util/CrisisDetector.kt` | Not used. Rescue is not triggered by text or readings in v1. |
| Supplies tracker | `domain/model/Supply.kt`, `util/SupplyCalculator.kt`, `ui/stats/SuppliesSection.kt` | Optional entry point: when an `INSULIN_VIAL` supply is close to its end or expired, the supply card can show a "Running low? Rescue options" link. No new notification in v1. |
| Settings, Clinical tools section | `ui/settings/SettingsScreen.kt` (rows "Basal and carb-ratio tests" and "Emergency hypo SOS") | Primary entry point: a third row, "Rescue: insulin and supplies". |
| Routes | `ui/navigation/GlucoseHeroNavHost.kt`, `Routes` object | New routes such as `rescue`, `rescue/pharmacy`, `rescue/state/{code}`, `rescue/programs`, `rescue/out_of_insulin`, `rescue/sources`. Routes carry primitive IDs only, matching the existing spec comment. |
| Launch destinations | `MainActivity.handleDestination`, `EXTRA_DESTINATION` | Optional phase 2: a `DESTINATION_RESCUE` value for a static launcher shortcut. |
| Bottom bar | `topLevelDestinations` (Log, Stats, Coach, Settings) | Unchanged. No fifth tab. |
| Manifest | `AndroidManifest.xml` | No new permissions. The app already holds location permission for SOS, but Rescue must not read location (see section 4). |
| Backup | `BackupManager.kt`, `backup_rules.xml` | The only user data Rescue creates is the selected state and an optional "My pharmacy" card. Whether those go into JSON export is an open decision. They stay excluded from Google cloud backup like the rest of DataStore. |

## 3. Navigation entry points (no fifth tab)

1. **Settings, Clinical tools**: new row "Rescue: insulin and supplies", placed directly under "Emergency hypo SOS". This is the always-available entry point.
2. **Supplies card (Stats screen)**: an inline text link on an insulin vial supply that is within N days of its end or expired. N is an open decision (suggest 3 days).
3. **Launcher shortcut (phase 2)**: a static app shortcut "Out of insulin" that opens the Rescue hub through `EXTRA_DESTINATION`. Reachable without scrolling Settings when someone is stressed.
4. **Not an entry point in v1**: the Hero chat. Rescue content should not be pulled into AI context, and Hero should not paraphrase laws. If Hero is asked about running out of insulin, a later phase could show a static "Open Rescue" chip, decided by the owner.

## 4. Privacy rules for Rescue

These rules restate the README's Privacy section for this feature and add the specifics. If any of them has to bend, the README must be updated in the same change.

- **No new network calls from the app.** Rescue reads only bundled assets and local DataStore. It adds no OkHttp client, no endpoint, and no entry to the "Network access is opt-in and limited to these paths" list.
- **No API keys.** Nothing in Rescue needs a key, so `local.properties` and the "No API keys are required to build" line stay true.
- **External hand-offs only on tap.** Opening the maps app, the dialer, or a source link in the browser happens only after an explicit tap, and each button says where it goes ("Opens your maps app", "Opens the dialer", "Opens the program's website in your browser"). After the hand-off, that app's own privacy policy applies, and the screen says so once in plain words.
- **No location read by GlucoseHero.** Even though `ACCESS_FINE_LOCATION` is granted for SOS, Rescue never calls `LocationManager` and never passes coordinates to the maps intent. The maps app uses its own location permission. The user picks their state from a list.
- **No reverse geocoding.** Android's `Geocoder` can call a Google backend, which would send coordinates off-device. Rescue does not use it. A later, optional offline state lookup from bundled boundaries is listed in phase 4.
- **Generic search terms.** The maps search query is "pharmacy" or "24 hour pharmacy", never "insulin" or "diabetes", so the hand-off itself does not disclose a health condition to the maps provider.
- **No usage logging.** Rescue visits are not written to Room, not shown in the log, not used for pattern recognition, not sent to the local webhook, and not included in Hero context.
- **Share is the user's choice.** A "Show to pharmacist" view (large text) is on-screen only. A "Share" action, if added, goes through the Android share sheet so the user picks the recipient.

## 5. Proposed screen list

| ID | Screen | Purpose | Data | Network |
|---|---|---|---|---|
| R0 | Rescue hub | Four large cards: Find a pharmacy, Emergency refill rules in your state, Help with insulin cost, Out of insulin or supplies. A red "Call 911" button at the top, and the dataset's "Last reviewed" date at the bottom. | Bundled dataset header | None |
| R1 | Find a pharmacy | Buttons: "Open pharmacies in maps", "Open 24 hour pharmacies in maps". Optional "My pharmacy" card above (name, phone, address the user typed) with "Call" and "Directions". A one-line note that the maps app uses its own location. | Intent only; My pharmacy in DataStore | None from the app; hand-off on tap |
| R2 | My pharmacy (edit) | Simple form: name, phone, optional address. Stored locally. | DataStore | None |
| R3a | Choose your state | Searchable list of 50 states plus DC (and territories if the owner decides). Remembers the choice in DataStore. | Bundled dataset | None |
| R3b | Emergency refill rules: [State] | Plain-language summary written by the owner, then the structured fields (supply allowed, supplies covered, how often, conditions), the statute citation, the effective date, source links, and "Last verified" for that state. If no law was found, it says "We did not find a state law that lets pharmacists give an emergency insulin supply. Ask your pharmacist what they can do." A "Show to pharmacist" button opens R3c. Also shows the state's insulin copay cap, if any. | Bundled dataset | None; source links open the browser on tap |
| R3c | Show to pharmacist | Full-screen, high-contrast, large text: state, statute citation, one-sentence summary, last verified date. Meant to be shown across a counter. | Bundled dataset | None |
| R4 | Help with insulin cost | Grouped list: "If you have commercial insurance", "If you have no insurance", "If you have Medicare", "If you have Medicaid", "Urgent, one-time supply", "Low-cost human insulin". Each program row shows sponsor, name, a short price summary, a "to verify on the program's site" reminder, phone (tap to dial) and website (tap to open). The app filters by the audience the user taps; it never says "you qualify". | Bundled dataset | None; dial and browser on tap |
| R5 | Out of insulin or supplies | Ordered, informational steps (see section 6), each with a single action button. A fixed banner: "This is general information, not medical advice. Your pharmacist and care team can tell you what is safe for you." | Bundled dataset (copy and step list) | None |
| R6 | About this information | Dataset version, last reviewed date, who reviewed it, the list of every source with its URL and accessed date, the staleness warning, and how to report an error (GitHub issues link). | Bundled dataset | None; links open on tap |

## 6. Out of insulin or supplies (R5) content outline

The final wording must be reviewed by the owner and, ideally, by a pharmacist or diabetes educator before shipping (open decision). The outline below is a structure, not final copy.

1. **If you feel very unwell, call 911 or go to the emergency room now.** List of warning signs to be taken from a named clinical source (for example the ADA's DKA page) and verified, not written from memory. Button: Call 911 (opens dialer).
2. **Call or visit a pharmacy.** Ask whether they can give an emergency supply under your state's law. Buttons: My pharmacy (if saved), Open pharmacies in maps, Your state's rules (R3b).
3. **Call your prescriber's office or after-hours line** for a new prescription. No button unless the user saved a number (open decision: add a "My care team" contact alongside My pharmacy).
4. **Ask about urgent or one-time manufacturer supply programs.** Link to the "Urgent, one-time supply" group in R4.
5. **Ask your pharmacist about lower-cost options.** Some human insulins are sold at low cash prices and, in many states, without a prescription (to verify). Fixed caution: "Human insulin acts differently from the insulin you may use now. Do not switch without talking to a pharmacist or your care team." No dosing or conversion is ever shown.
6. **Pump, pen or CGM supplies.** Contact the device maker's support line (numbers not bundled in v1; open decision) and ask your pharmacy whether your state's emergency refill rule covers supplies (shown on R3b when known).
7. **Find help navigating access.** Links to nonprofit navigators such as GetInsulin.org (Beyond Type 1) and the ADA's insulin help page and phone line (to verify).

## 7. Data sources

For each source: whether it needs the network, whether an API key is needed, what leaves the device, licensing or terms concerns, update cadence, and fit with the README privacy rules.

### 7.1 Finding nearby pharmacies

| Option | Network | API key | What leaves the device | Licensing / terms | Update cadence | Privacy fit |
|---|---|---|---|---|---|---|
| **A. `geo:0,0?q=pharmacy` intent (recommended primary)** | None from GlucoseHero. The maps app the user picks does its own lookup. | No | From GlucoseHero: nothing. The intent carries only the word "pharmacy" to a local app. The maps app may send the query and its own location to its provider under its own policy. | Standard Android intent. Android's docs say coordinates are optional and a general term like `geo:0,0?q=restaurants` searches nearby (to verify on current docs: https://developer.android.com/guide/components/google-maps-intents). Works with any app that handles `geo:` (Google Maps, Organic Maps, OsmAnd, and others; to verify per app). | None needed | Fits. No new network path, no key, no location read by the app. |
| **B. `https://www.google.com/maps/search/?api=1&query=pharmacy` (recommended fallback)** | The browser or Maps app makes the request after the tap | No. Google's Maps URLs guide says no API key or Cloud project is needed (to verify: https://developers.google.com/maps/documentation/urls/guide) | The word "pharmacy" plus whatever the browser or Maps sends on its own (cookies, IP, location if the user allows) | Google Maps URLs terms; no key, no quota | None needed | Fits as a user-initiated hand-off, but it names Google. Use only when no app handles `geo:`. |
| **C. My pharmacy card (recommended addition)** | None | No | Nothing until the user taps Call (dialer) or Directions (maps intent with the address they typed) | None | User edits | Fits. Local DataStore only. |
| D. Google Places API (not recommended) | Yes, from the app | Yes, billed key | Device location or search area, request metadata, key | Google Maps Platform terms, billing, attribution, caching limits | Live | Breaks the README promise of no Places integration and no build keys. Rejected. |
| E. OpenStreetMap Overpass or Nominatim (not recommended) | Yes, from the app | No | Search bounding box near the user, which reveals approximate location to the server | ODbL attribution; public instance usage policies discourage app traffic | Live | Adds a network path that sends location. Rejected for v1. |
| F. Bundled offline pharmacy list (not recommended) | None | No | Nothing | Federal registries (for example NPPES NPI data) are public but large, and do not give hours or stock | Monthly | Privacy-perfect but the APK would grow a lot and the data goes stale. Rejected. |

Implementation notes for A and B (for whoever writes the code later): build the intent with `Intent.ACTION_VIEW` and `Uri.parse("geo:0,0?q=" + Uri.encode("pharmacy"))`, do not call `setPackage`, so the user's default maps app opens. Wrap `startActivity` in a catch for `ActivityNotFoundException` and fall back to option B. That avoids adding a `<queries>` entry for the `geo` scheme. If the owner prefers to check availability first with `resolveActivity`, a `<queries>` intent entry for `ACTION_VIEW` with `scheme="geo"` is needed on API 30+.

### 7.2 State emergency insulin refill rules (Kevin's Law and similar)

| Option | Network | API key | What leaves the device | Licensing / terms | Update cadence | Privacy fit |
|---|---|---|---|---|---|---|
| **A. Bundled, dated JSON dataset written by the owner from primary sources (recommended)** | None at runtime | No | Nothing. Source links open in the browser only on tap. | Statutes and regulations themselves are generally not copyrightable in the US, but secondary summaries (T1International, ADA, MOST Policy Initiative, law firm sites, Justia, FindLaw) are copyrighted. Write summaries in the owner's own words, cite the statute, link to the official state code site. Do not copy third-party tables. | Owner review at least every 6 months and before each release that touches the dataset; ad hoc when a known bill passes. Legislative sessions mostly end by early summer, so a July review catches most changes. | Fits. Offline, no key, nothing sent. |
| B. Fetch a signed dataset from GitHub Releases at runtime | Yes | No | IP address and user agent to GitHub; the fact that the app checked | GitHub terms | Could be weekly | Adds a network path that must be listed in the README and made opt-in. Defer to phase 4 at the earliest. |
| C. Third-party legal data API | Yes | Usually | Queries, possibly state | Commercial terms | Live | Rejected: key, cost, network, unclear redistribution rights. |

### 7.3 Manufacturer, government and nonprofit cost programs

| Option | Network | API key | What leaves the device | Licensing / terms | Update cadence | Privacy fit |
|---|---|---|---|---|---|---|
| **A. Bundled dataset entries with link-outs (recommended)** | None at runtime | No | Nothing until the user taps a phone number (dialer) or a website (browser) | Program names are trademarks of their sponsors. Use names as plain text for identification only, with no logos, no implied endorsement, and a line saying GlucoseHero is not affiliated with any sponsor. Summaries in own words. Do not embed or copy savings cards; link to the sponsor's own page. | Owner review at least quarterly (these programs change often and usually on January 1) and before every release that touches the dataset | Fits. |
| B. Scrape sponsor sites at runtime | Yes | No | IP, user agent | Likely against site terms; brittle | Live | Rejected. |
| C. GoodRx or similar price API | Yes | Yes | Drug name, location, request metadata | Commercial terms, attribution | Live | Breaks README promise of no GoodRx integration. Rejected. |

### 7.4 Out-of-insulin guidance (R5)

| Option | Network | API key | What leaves the device | Licensing / terms | Update cadence | Privacy fit |
|---|---|---|---|---|---|---|
| **A. Short, owner-written steps bundled in the dataset, each citing a public source (recommended)** | None | No | Nothing; 911 and other numbers open the dialer only on tap | Own words; cite and link the ADA, Beyond Type 1 and similar pages rather than copying them | Same cycle as the dataset | Fits. |
| B. Hero AI answers | Yes, to the user's provider | User's own key | Prompt text and logged context | Provider terms | n/a | Rejected for this content: unreviewed, could hallucinate laws or doses, and sends data off-device. |

## 8. Bundled dataset

### 8.1 Location and loading

- File: `app/src/main/assets/rescue/rescue_us.json` (one file for v1).
- Parsed with `kotlinx.serialization` (already used through `AppJson`), into `@Serializable` models in `com.omb9.glucosehero.rescue`.
- Read once per process, cached in memory, never written back.
- The dataset is updated only by shipping a new app version. No runtime download in v1.
- A copy of the JSON Schema lives at `docs/rescue/rescue-dataset.schema.json` (to be added with the first data PR), and a unit test validates the asset against it.

### 8.2 Ship rules enforced by tests

- Any record with `verification.status` other than `verified` is **hidden** in release builds and shown with a "Draft, not verified" banner in debug builds.
- A release-only test fails the build if the dataset contains zero verified states or if `reviewedOn` is missing.
- Every URL must be `https://`.
- Every record must have at least one source.
- Phone numbers must match a simple E.164 or US pattern and are dialed with `ACTION_DIAL` only.

### 8.3 Staleness

- `reviewedOn` is shown on R0 and R6.
- If the device date is more than 180 days after `reviewedOn` (threshold is an open decision), every Rescue screen shows: "This information was last reviewed on [date] and may be out of date. Confirm with your pharmacist or the program before relying on it." The content stays visible, because stale information plus a warning is better than nothing in an emergency.
- Each state and program has its own `verification.verifiedOn`, shown on its detail screen.

### 8.4 JSON Schema (draft 2020-12)

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "$id": "https://github.com/omb-9/glucosehero/docs/rescue/rescue-dataset.schema.json",
  "title": "GlucoseHero Rescue dataset",
  "type": "object",
  "additionalProperties": false,
  "required": ["schemaVersion", "datasetVersion", "country", "reviewedOn", "reviewedBy", "disclaimer", "states", "programs", "guidance"],
  "properties": {
    "schemaVersion": { "type": "integer", "const": 1 },
    "datasetVersion": { "type": "string", "pattern": "^\\d{4}\\.\\d{2}\\.\\d{2}(-\\d+)?$" },
    "country": { "type": "string", "const": "US" },
    "reviewedOn": { "type": "string", "format": "date" },
    "reviewedBy": { "type": "string", "minLength": 1 },
    "staleAfterDays": { "type": "integer", "minimum": 30, "default": 180 },
    "disclaimer": { "type": "string", "minLength": 1 },
    "states": { "type": "array", "items": { "$ref": "#/$defs/state" } },
    "programs": { "type": "array", "items": { "$ref": "#/$defs/program" } },
    "guidance": { "type": "array", "items": { "$ref": "#/$defs/guidanceStep" } }
  },
  "$defs": {
    "source": {
      "type": "object",
      "additionalProperties": false,
      "required": ["title", "url", "publisher", "kind", "accessedOn"],
      "properties": {
        "title": { "type": "string" },
        "url": { "type": "string", "pattern": "^https://" },
        "publisher": { "type": "string" },
        "kind": { "enum": ["statute", "regulation", "board_of_pharmacy", "bill_text", "legislative_analysis", "sponsor_official", "government", "nonprofit", "news", "other"] },
        "accessedOn": { "type": "string", "format": "date" }
      }
    },
    "verification": {
      "type": "object",
      "additionalProperties": false,
      "required": ["status", "verifiedOn", "verifiedBy"],
      "properties": {
        "status": { "enum": ["verified", "to_verify", "disputed", "withdrawn"] },
        "verifiedOn": { "type": ["string", "null"], "format": "date" },
        "verifiedBy": { "type": ["string", "null"] },
        "notes": { "type": "string" }
      }
    },
    "triState": { "enum": ["yes", "no", "unknown"] },
    "emergencyRefill": {
      "type": "object",
      "additionalProperties": false,
      "required": ["status", "summary", "sources", "verification"],
      "properties": {
        "status": { "enum": ["law_in_effect", "law_enacted_not_yet_effective", "only_general_emergency_refill", "none_found", "unknown"] },
        "popularName": { "type": "string" },
        "citation": { "type": "string" },
        "effectiveDate": { "type": "string", "format": "date" },
        "insulinAmount": { "type": "string" },
        "suppliesCovered": { "$ref": "#/$defs/triState" },
        "frequencyLimit": { "type": "string" },
        "conditions": { "type": "array", "items": { "type": "string" } },
        "costNote": { "type": "string" },
        "summary": { "type": "string", "minLength": 1, "maxLength": 600 },
        "pharmacistCardText": { "type": "string", "maxLength": 280 },
        "sources": { "type": "array", "minItems": 1, "items": { "$ref": "#/$defs/source" } },
        "verification": { "$ref": "#/$defs/verification" }
      }
    },
    "copayCap": {
      "type": "object",
      "additionalProperties": false,
      "required": ["status", "summary", "sources", "verification"],
      "properties": {
        "status": { "enum": ["cap_in_effect", "cap_enacted_not_yet_effective", "none_found", "unknown"] },
        "insulinCapUsdPer30Days": { "type": ["number", "null"], "minimum": 0 },
        "suppliesCapNote": { "type": "string" },
        "appliesTo": { "type": "string" },
        "summary": { "type": "string", "minLength": 1, "maxLength": 400 },
        "sources": { "type": "array", "minItems": 1, "items": { "$ref": "#/$defs/source" } },
        "verification": { "$ref": "#/$defs/verification" }
      }
    },
    "state": {
      "type": "object",
      "additionalProperties": false,
      "required": ["code", "name", "emergencyRefill"],
      "properties": {
        "code": { "type": "string", "pattern": "^[A-Z]{2}$" },
        "name": { "type": "string" },
        "emergencyRefill": { "$ref": "#/$defs/emergencyRefill" },
        "copayCap": { "$ref": "#/$defs/copayCap" },
        "boardOfPharmacyUrl": { "type": "string", "pattern": "^https://" }
      }
    },
    "audienceRule": { "enum": ["eligible", "excluded", "varies", "unknown"] },
    "program": {
      "type": "object",
      "additionalProperties": false,
      "required": ["id", "sponsor", "sponsorType", "name", "kinds", "audience", "summary", "url", "sources", "verification"],
      "properties": {
        "id": { "type": "string", "pattern": "^[a-z0-9_]+$" },
        "sponsor": { "type": "string" },
        "sponsorType": { "enum": ["manufacturer", "federal", "state", "nonprofit", "retailer"] },
        "name": { "type": "string" },
        "kinds": {
          "type": "array",
          "minItems": 1,
          "items": { "enum": ["cost_cap", "copay_card", "free_patient_assistance", "urgent_one_time_supply", "low_cost_human_insulin", "navigator", "insurance_rule"] }
        },
        "audience": {
          "type": "object",
          "additionalProperties": false,
          "required": ["commercial", "uninsured", "medicare", "medicaid"],
          "properties": {
            "commercial": { "$ref": "#/$defs/audienceRule" },
            "uninsured": { "$ref": "#/$defs/audienceRule" },
            "medicare": { "$ref": "#/$defs/audienceRule" },
            "medicaid": { "$ref": "#/$defs/audienceRule" }
          }
        },
        "products": { "type": "array", "items": { "type": "string" } },
        "priceSummary": { "type": "string", "maxLength": 160 },
        "summary": { "type": "string", "minLength": 1, "maxLength": 500 },
        "howToStart": { "type": "string", "maxLength": 300 },
        "phone": { "type": "string", "pattern": "^\\+?[0-9 ()-]{7,20}$" },
        "url": { "type": "string", "pattern": "^https://" },
        "effectiveFrom": { "type": "string", "format": "date" },
        "effectiveUntil": { "type": ["string", "null"], "format": "date" },
        "sources": { "type": "array", "minItems": 1, "items": { "$ref": "#/$defs/source" } },
        "verification": { "$ref": "#/$defs/verification" }
      }
    },
    "guidanceStep": {
      "type": "object",
      "additionalProperties": false,
      "required": ["id", "order", "title", "body", "sources", "verification"],
      "properties": {
        "id": { "type": "string", "pattern": "^[a-z0-9_]+$" },
        "order": { "type": "integer", "minimum": 1 },
        "title": { "type": "string", "maxLength": 80 },
        "body": { "type": "string", "maxLength": 600 },
        "action": { "enum": ["dial_911", "open_pharmacy_search", "open_my_pharmacy", "open_state_rules", "open_programs_urgent", "open_url", "none"] },
        "actionUrl": { "type": "string", "pattern": "^https://" },
        "sources": { "type": "array", "minItems": 1, "items": { "$ref": "#/$defs/source" } },
        "verification": { "$ref": "#/$defs/verification" }
      }
    }
  }
}
```

### 8.5 Example records (all to verify, not for shipping)

These examples only show the shape. Every value is unverified and the status is `to_verify`, so release builds would hide them.

```json
{
  "schemaVersion": 1,
  "datasetVersion": "2026.12.13-1",
  "country": "US",
  "reviewedOn": "2026-12-13",
  "reviewedBy": "DRAFT, not reviewed",
  "staleAfterDays": 180,
  "disclaimer": "General information only, not medical or legal advice. Confirm with your pharmacist, your care team, or the program.",
  "states": [
    {
      "code": "FL",
      "name": "Florida",
      "emergencyRefill": {
        "status": "law_in_effect",
        "citation": "Fla. Stat. s. 465.0275 (as amended by CS/HB 201, 2024)",
        "effectiveDate": "2024-07-01",
        "insulinAmount": "Enough insulin until a current prescription is obtained (to verify)",
        "suppliesCovered": "yes",
        "frequencyLimit": "Up to three nonconsecutive emergency refills per calendar year (to verify)",
        "conditions": ["Pharmacist cannot readily reach the prescriber for authorization (to verify)"],
        "summary": "DRAFT: Florida pharmacists may give an emergency supply of insulin and related supplies when they cannot reach your prescriber, a limited number of times per year. To verify.",
        "pharmacistCardText": "DRAFT: Fla. Stat. s. 465.0275, emergency refill of insulin and insulin-related supplies.",
        "sources": [
          {
            "title": "CS/HB 201 (2024) final bill analysis",
            "url": "https://www.flsenate.gov/Session/Bill/2024/201/Analyses/h0201z1.HRS.PDF",
            "publisher": "Florida House of Representatives",
            "kind": "legislative_analysis",
            "accessedOn": "2026-12-13"
          }
        ],
        "verification": { "status": "to_verify", "verifiedOn": null, "verifiedBy": null }
      }
    }
  ],
  "programs": [
    {
      "id": "sanofi_insulins_valyou",
      "sponsor": "Sanofi",
      "sponsorType": "manufacturer",
      "name": "Insulins Valyou Savings Program",
      "kinds": ["cost_cap"],
      "audience": { "commercial": "unknown", "uninsured": "eligible", "medicare": "unknown", "medicaid": "unknown" },
      "priceSummary": "DRAFT: $35 for a 30-day supply (to verify)",
      "summary": "DRAFT: Reported in Sept 2025 to expand to all US patients with a prescription from Jan 1, 2026. To verify on Sanofi's own site.",
      "url": "https://www.teamingupfordiabetes.com",
      "sources": [
        {
          "title": "Sanofi Expands $35 Insulin Program To All U.S. Patients",
          "url": "https://www.nasdaq.com/articles/sanofi-expands-35-insulin-program-all-us-patients",
          "publisher": "Nasdaq",
          "kind": "news",
          "accessedOn": "2026-12-13"
        }
      ],
      "verification": { "status": "to_verify", "verifiedOn": null, "verifiedBy": null }
    }
  ],
  "guidance": []
}
```

## 9. Content review process

The owner must verify each law and each program before it ships. Proposed process:

1. **Draft.** Add or change a record with `verification.status = "to_verify"`. Write the summary in your own words. Add at least one source; for state laws, at least one source must be of kind `statute`, `regulation`, `board_of_pharmacy` or `bill_text` (a primary source), not only a nonprofit or news summary.
2. **Verify against the primary source.** For a state: open the official state code site and read the current section text; check the effective date; check for later amendments in the most recent session; check the state board of pharmacy guidance if any. For a program: open the sponsor's own program page and terms; confirm price, audience (commercial, uninsured, Medicare, Medicaid), products, phone number and start or end dates. Call the phone number once to confirm it reaches the program.
3. **Record the verification.** Set `status` to `verified`, fill `verifiedOn` and `verifiedBy`, update each source's `accessedOn`, and add notes for anything ambiguous.
4. **Second look (recommended).** A second person, ideally a pharmacist, reads the state summaries and the R5 steps. This is an open decision.
5. **PR checklist.** Every dataset PR carries a checklist: primary source opened, effective date checked, wording is own words, no dosing language, no "you qualify" language, phone tested, URLs are https and official.
6. **Release gate.** Tests in section 8.2 run in CI; release builds hide anything not verified.
7. **Scheduled re-review.** Programs: every quarter and in early January. State laws: every July (after most sessions end) and whenever a known bill is signed. Bump `reviewedOn` and `datasetVersion` after each full pass.
8. **Error reports.** R6 links to a GitHub issue template "Rescue data correction" (open decision), so users can flag a wrong law or dead number. A confirmed error flips the record to `disputed` (hidden in release) until fixed.

## 10. Phased rollout

**Phase 0: content first (no app code).** Owner builds and verifies the dataset: all states plus DC for emergency refill status, the main manufacturer and federal programs, and the R5 steps. Decide the open questions below. Done when at least the states with known laws and the three insulin manufacturers' main programs are `verified`.

**Phase 1: offline core.** Settings entry point, R0 hub, R1 pharmacy hand-off (geo intent plus Maps URL fallback), R3a and R3b state rules, R5 steps, R6 sources and staleness banner. Schema validation tests. README update: add a short "Rescue" bullet under Features and one line under Privacy stating Rescue makes no network calls and hands off to the maps app, dialer or browser only on tap.

**Phase 2: convenience.** R2 My pharmacy card, R3c Show to pharmacist, R4 cost programs with audience filter, the Supplies card link, and a launcher shortcut. Decide on JSON export of My pharmacy.

**Phase 3: polish and reach.** Accessibility pass (TalkBack labels, large text, high contrast on R3c), Spanish translation of the dataset text (open decision), US territories.

**Phase 4: optional, only if the owner wants it.** Offline state detection from bundled public-domain boundaries (for example US Census cartographic boundary files, to verify licensing) using the location the app already has permission for, computed entirely on-device, opt-in. A signed dataset update from GitHub Releases, opt-in, with a README Privacy entry. Both are new trade-offs and neither is needed for the feature to work.

## 11. Open decisions for the owner

1. **Name.** "Rescue" collides with "rescue glucose" (treating a low). Alternatives: "Insulin access", "Running out", "Get insulin". Pick before copy is written.
2. **Scope outside the US.** US only in v1, or a generic "find a pharmacy and call emergency services" screen for other countries with no law or program content?
3. **Territories.** Include DC only, or also PR, GU, VI, AS, MP?
4. **Clinical review.** Will a pharmacist or diabetes educator review the R5 steps and state summaries before shipping, or is owner review enough?
5. **Staleness threshold.** 180 days for the banner, or shorter for programs (for example 90 days) since they change each January?
6. **Hide or show unverified records in release.** This plan says hide. Alternative: show with a strong "not verified" label.
7. **Maps fallback.** Is the `https://www.google.com/maps/search/` fallback acceptable, or should the fallback be an OpenStreetMap web URL, or just a message saying no maps app was found?
8. **My pharmacy and My care team contacts.** Add both? Include them in JSON export and restore, or keep them out?
9. **Supplies nudge threshold.** How many days before an insulin vial's end should the Supplies card show the Rescue link? Suggest 3.
10. **Launcher shortcut.** Add the "Out of insulin" static shortcut in phase 2?
11. **Device maker numbers.** Bundle pump and CGM maker support numbers in R5, or only tell users to check their device or box? Bundling means more to verify.
12. **Hero integration.** Keep Rescue fully separate from Hero, or let Hero show a static "Open Rescue" chip (no data sent) when the user mentions running out?
13. **Copay caps.** Include state insulin copay caps on R3b in v1, or defer? They depend on the plan type (state-regulated vs self-funded employer plans), which is easy to misread.
14. **Language.** Ship Spanish with v1 or later?
15. **Error reporting.** Add a GitHub issue template for data corrections? The repo has no issue templates yet (README Contributing is a TODO).
16. **License.** The repo has no LICENSE. Decide how the dataset itself is licensed (for example CC BY 4.0 so others can reuse it) separately from the code.

## 12. Research notes: details to verify

Everything below was gathered on 2026-12-13 from secondary sources and is **to verify**. None of it should be copied into the dataset without checking the primary source.

### 12.1 Emergency insulin refill laws

- **Count of states, to verify.** T1International says versions of Kevin's Law have passed in 26 states since 2016. https://t1international.com/kevinslaw
- **State list, to verify.** MOST Policy Initiative (published 2025-12-22) names OH and FL as first in 2016, then AL, AR, AZ, CO, CT, ID, IL, IN, KY, OK, OR, PA, RI, SC, SD, TN, UT, WI, WV, and says later states typically allow at least a 30-day supply. The page itself has an inconsistent count (17 vs 21), and the list does not match T1International's 26. Reconcile state by state against statutes. https://mostpolicyinitiative.org/science-note/emergency-insulin-refills/
- **Missouri, to verify.** Same MOST page: general emergency refill capped at 7 days, which in practice excludes insulin packaging; pending bills HB 2455 (2024), HB 471 and HB 1188 (2025).
- **Temporary orders, to verify.** Same MOST page: MA, NV, NM and DC used temporary COVID-19 orders; not standing law.
- **Ohio, to verify.** Ohio Rev. Code 4729.281; original Kevin's Law (2016) and "Kevin's Law 2.0" (HB 37, 134th General Assembly). https://codes.ohio.gov/ohio-revised-code/section-4729.281 and https://legislature.ohio.gov/legislation/134/hb37 and Ohio Board of Pharmacy guidance https://www.pharmacy.ohio.gov/Documents/Pubs/Special/DangerousDrugs/Dispensing%20of%20an%20Emergency%20Refill%20of%20Medication%20Without%20a%20Prescription.pdf
- **Florida, to verify.** Fla. Stat. s. 465.0275. Before CS/HB 201 (2024): one vial, once a year. After (effective 2024-07-01, per the House analysis): enough insulin until a current prescription is obtained, insulin-related supplies included, up to three nonconsecutive emergency refills per calendar year, still conditioned on the pharmacist being unable to reach the prescriber. https://www.flsenate.gov/Session/Bill/2024/201/Analyses/h0201z1.HRS.PDF and enrolled text https://www.flsenate.gov/Session/Bill/2024/201/BillText/er/PDF
- **Texas, to verify.** HB 1935 (87th Legislature), Occupations Code 562.0541. https://capitol.texas.gov/tlodocs/87R/billtext/html/HB01935F.htm
- **Maine, to verify.** Emergency insulin refill law reported by Maine House Democrats. https://www.maine.gov/housedems/news/tepler-bill-require-emergency-insulin-refills-becomes-law

### 12.2 Cost programs

- **Eli Lilly, to verify.** Lilly Insulin Value Program: $35 per month for all Lilly insulins for commercially insured and uninsured people at retail pharmacies; federal programs including Medicare are excluded from the offer (Medicare Part D has its own $35 cap). Savings card from the sponsor page. https://insulinaffordability.lilly.com/ and https://insulins.lilly.com/lilly-insulin-value-program . ADA lists phone 833-808-1234 and free insulin through Lilly Cares (https://www.lillycares.com). https://diabetes.org/insulinhelp
- **Novo Nordisk, to verify.** MyInsulinRx: "as little as $35" monthly for commercial or uninsured; Patient Assistance Program free for uninsured or Medicare (income limits per ADA: 400% FPL); Immediate Supply: free one-time supply up to 3 vials or 2 pen packs for people at risk of rationing; human insulin as low as $25 per vial at national pharmacy programs. My$99Insulin is still listed on ADA but not on Novo's current cost page, so it may be retired. https://www.novocare.com/diabetes/help-with-costs/help-with-insulin-costs.html , https://www.novocare.com/eligibility/myinsulinrx.html , https://www.novocare.com/eligibility/immediate-supply.html
- **Sanofi, to verify.** Insulins Valyou Savings Program: $35 for a 30-day supply; reported expansion to all US patients with a prescription regardless of insurance, including Medicare, effective 2026-01-01 (Medicare inclusion is unusual for manufacturer programs, so confirm exact terms). Sanofi Patient Connection and a Temporary Access Program one-time 30-day supply, phone 1-888-847-4877 per ADA. https://www.nasdaq.com/articles/sanofi-expands-35-insulin-program-all-us-patients , https://www.teamingupfordiabetes.com , https://www.sanofipatientconnection.com
- **Medicare, to verify.** $35 monthly cap on covered insulin under Part D and under Part B for pump insulin, per ADA. https://diabetes.org/insulinhelp and https://www.medicare.gov
- **State copay caps, to verify.** ADA lists 29 states plus DC with insulin copay caps for state-regulated commercial plans (page meta text says 25, so counts conflict). https://diabetes.org/tools-resources/affordable-insulin/state-insulin-copay-caps
- **ADA help line, to verify.** 1-800-DIABETES (800-342-2383). https://diabetes.org/insulinhelp
- **Navigators, to verify.** GetInsulin.org by Beyond Type 1; Beyond Type 1 urgent insulin support page. https://beyondtype1.org/get-insulin/ and https://beyondtype1.org/get-insulin/urgent-insulin-support/
- **Over-the-counter human insulin, to verify.** Some human insulins can be bought without a prescription federally, but some states require one, and switching insulin types needs clinical guidance. https://kffhealthnews.org/medicaid/you-can-buy-insulin-without-a-prescription-but-should-you/ and https://www.pubmed.gov/30014151/

### 12.3 Pharmacy hand-off

- `geo:` search intent syntax and the note that coordinates are optional. https://developer.android.com/guide/components/google-maps-intents
- Maps URLs search action, no API key needed, searches near the user when no location is given. https://developers.google.com/maps/documentation/urls/guide

## 13. README changes when this ships

- Features: add a "Rescue" bullet describing the offline section and its dated dataset.
- Privacy: add one line, "Rescue makes no network requests. It reads a bundled, dated dataset and opens your maps app, dialer or browser only when you tap." Keep "There is no Places or GoodRx integration in the code" as is.
- Disclaimer: add that Rescue's law and program information is general, may be out of date, and is not legal or medical advice.
- Attributions: list the primary sources only if the dataset license decision requires it; do not reproduce third-party summaries.
