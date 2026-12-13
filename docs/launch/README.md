# Launch checklist

Remaining owner steps to get GlucoseHero onto Google Play. The drafts in this folder are:

- `privacy-policy.md`: the public privacy policy, with owner notes at the end to delete before publishing.
- `data-safety.md`: draft answers for the Data safety form, with judgment calls flagged.
- `health-apps-declaration.md`: draft Health apps declaration, Health Connect justifications, and the store disclaimer.

## 1. Fix or decide before publishing the policy

Read "Notes for the owner" at the end of `privacy-policy.md`. The ones most likely to matter in review:

- [ ] Daily Markdown export runs for everyone, unencrypted, and is not excluded from Android backup (note 1). Restore safety copies have the same backup gap (note 2).
- [ ] Hero AI in-app text claims a built-in model and omits profile details (note 7). This text is your prominent disclosure for the AI data flow.
- [ ] No privacy policy link inside the app, and no Health Connect rationale screen (note 11).
- [ ] Health Connect data, including cycle and sleep markers, can reach the AI provider (note 10).
- [ ] Do not create Pro subscription products until the managed AI tier works (note 8).

## 2. Publish the privacy policy

- [ ] Replace `EFFECTIVE_DATE_PLACEHOLDER` and `CONTACT_EMAIL_PLACEHOLDER`, add your developer name if you want it shown, and delete the owner notes section.
- [ ] Host it at a public, active URL that is not a PDF, not geofenced, and not editable by others (for example a page on glucosehero.app or omb9.com).
- [ ] Put the URL in Play Console (App content > Privacy policy) and link it inside the app.

Source: User Data policy, https://support.google.com/googleplay/android-developer/answer/10144311 (checked 2026-12-13).

## 3. Fill the Play Console forms (Policy > App content)

- [ ] Data safety, from `data-safety.md`.
- [ ] Health apps declaration, from `health-apps-declaration.md`.
- [ ] Health Connect permissions declaration, using the justification table in `health-apps-declaration.md`.
- [ ] Permissions Declaration Form for `SEND_SMS`. SMS is a restricted permission group; the "Emergency alerts" exception ("Apps that send SMS alerts in emergency situations") is the one that fits Hypo SOS. Approval is not guaranteed; if denied, remove `SEND_SMS` and rely on the existing hand-off to the messaging app (`HypoSosSmsSender.handToMessagingApp`). Source: https://support.google.com/googleplay/android-developer/answer/10208820.
- [ ] Exact alarm declaration for `USE_EXACT_ALARM` (the manifest carries a SHIP CHECK comment for this).
- [ ] Full-screen intent and foreground service (`specialUse`, used by Hypo SOS and the Nightscout poller) declarations, if Play Console asks for them. I did not verify these two against the current help pages.
- [ ] Ads: none. Target audience: adults, not directed at children under 13. Content rating questionnaire.
- [ ] Store listing: add the medical disclaimer paragraph from `health-apps-declaration.md`.

## 4. Closed test (personal developer accounts)

For a personal developer account created after November 13, 2023, Google requires a closed test with **at least 12 testers who have been opted in continuously for at least 14 days** before you can apply for production access. The 14 days must be consecutive; a tester who opts out and back in restarts their count.

Source: "App testing requirements for new personal developer accounts," https://support.google.com/googleplay/android-developer/answer/14151465 (checked 2026-12-13).

- [ ] Upload a signed release to a closed testing track and add at least 12 testers (an email list or Google Group).
- [ ] Keep them opted in for 14 straight days, and ask them to actually use the app and send feedback, since the production application asks about the test.
- [ ] Then, on the Play Console Dashboard, choose "Apply for production" and answer the three sections (about your closed test, about your app, about your production readiness).

## 5. After approval

- [ ] Roll out to production.
- [ ] Fill in the Play Store link and the release signing certificate SHA-256 in the main `README.md` (both are `TODO(owner)` there).
- [ ] Update the policy and the Data safety form whenever a new network path or data type is added.
