# Cash Balancer — current-state audit

Scope: static audit of `debt-balance-app-main.zip`, supplied by the owner; archive root `debt-balance-app-main/`, GitHub repository `KihtrakRaknas/debt-balance-app`. This is not a redesign proposal. The source snapshot declares app version 1.0.0 (`app.json:3–6`), but its equivalence to the currently distributed build is unverified. No frontend commit hash is available from the ZIP. The frontend archive timestamps are 2021-08-26. Also audited: `debt-balance-createPhoneGroup-master.zip`, repository `Yin4TheWin/debt-balance-createPhoneGroup`, commit `313b9d9f4a4045cefe027e5dbe99979898138493` (archive timestamps 2023-01-03). Also audited: `balanceCloudFunc-master.zip`, commit `1c5158b5116d1ee7b3bb1389fdbb53e8aa0d4170` (2021-08-25), including `functions/index.js`, Firestore rules and emulator configuration. These snapshots are not contemporaneous; deployment equivalence is unverified.

## Product
Phone-authenticated group debt tracking: create groups from registered contacts, record obligations and requests, view net balances and transaction history, decline eligible requests, delete fully balanced groups. No payment execution appears in this client. The Cloud Functions backend incrementally updates net balances; requests split their total equally among recipients. The client displays those balances, not a computed settlement plan.

## Reading order
- [Screen catalog](screens.md): every reachable app screen, mode, modal and dialog.
- [Navigation](navigation.md): route gates, transitions and notification entry points.
- [Behavior](behavior.md): rules, data writes and examples.
- [Data and architecture](architecture.md): observed client contracts, dependencies and data flows.
- [Group HTTP backend](group-service.md): implementation of all four endpoints and consistency/security observations.
- [Cloud Functions and rules](cloud-functions.md): complete trigger, balance, notification and security-rule audit.
- [Audit findings](findings.md): defects, uncertainties and verification checklist.

## Evidence conventions
References are paths and one-based line ranges in the supplied archive. “Implemented” means visible in code, not tested on a running device. “Expected” means a reasonable reading of UI labels or client contracts, not verified backend logic. “Unknown” means the evidence is absent. Source and historical store description can differ; the archive takes precedence for this audit. No live services were called, no production records accessed, no credentials reproduced. No screenshots from the live app were supplied or created.

## Completeness
Five registered navigation screens (`LoginScreen`, `SetUpScreen`, `Dashboard`, `Settings`, `Summary`); two login states; two embedded modals (transaction modal has two modes); native alerts, reCAPTCHA, notification banners and OS prompts. `ProfilePicPicker` exists but is not imported by any reachable screen. All three supplied code repositories and archived Firestore rules audited. Live-device screenshots, actual deployed revisions, Storage rules and runtime verification remain outstanding. The two additional backend endpoints have no reachable controls in the supplied frontend.
