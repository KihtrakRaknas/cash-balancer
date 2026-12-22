# Architecture and data contracts

## Client stack
`package.json:1–53`: Expo SDK ~41.0.1, React 16.13.1, React Native Expo SDK 41 archive, Firebase JS 8.2.3, React Navigation 5, React Native Elements/Paper, Expo Contacts/Notifications/Image Picker/Splash/recaptcha. Standard Expo start/android/ios/web/eject scripts. No test script or test files in supplied archive. `app.json:3–33`: Cash Balancer, slug debt-balance, 1.0.0, portrait, iOS tablet supported, iOS bundle `com.kihtrakraknas.debt-balance`, Android package `com.kihtrakraknas.debtbalance`. Configured platforms are not evidence of published Android/web builds.

```mermaid
flowchart LR
  App[React Native / Expo] --> Auth[Firebase Auth: phone]
  App <--> FS[Cloud Firestore]
  App --> API[Legacy group HTTP API]
  App --> Contacts[Native contacts]
  App --> Push[Expo notifications]
  API <--> FS
  FS --> Backend[Cloud Functions: balance updates, names, deletion cleanup]
  Backend --> FS
  Backend --> PushSender[Expo push service]
  Picker[Unused ProfilePicPicker] --> Storage[Firebase Storage]
```

Firebase config initialized in `helpers/firebaseSetUp.js:1–23`; config values deliberately not reproduced. No backend source in the frontend archive. The separately supplied group HTTP service uses the Firebase Admin SDK; see [group-service.md](group-service.md). The Cloud Functions archive supplies Firestore rules, an empty indexes configuration, Firebase configuration and a Node 14 runtime declaration; deployed rules, Storage rules and database export remain unavailable. See [cloud-functions.md](cloud-functions.md). Client directly updates Firestore. `yarn.lock` supplied; no dependency audit or builds executed.

## Firestore shape (observed fields, not exhaustive schema)
| Path / field | Type inferred | Use |
|---|---|---|
| `Users/{phoneNumber}` | document | user profile, keyed by Firebase auth phone |
| `name` | string | profile display name, editable |
| `groups` | array of group IDs | Dashboard group references |
| `tokens` | array of strings | Expo push token registration |
| `Groups/{groupUid}` | document | group |
| `members` | map keyed by phone | names and balances |
| `members[phone].name` | string | member name displayed |
| `members[phone].balance` | number expected | net balance, negative = owes |
| `transactions` | array of objects | history, including inactive records |

Source: `App.js:83–99`; `SetUpScreen.js:13–31`; `Settings.js:14–19,43–54`; `GroupListScreen.js:56,120–150,222–238`; `GroupSummary.js:77–115,145–185,299–355`.

Transaction object:
```json
{
  "description": "Lunch",
  "recipients": ["+12025550102"],
  "timestamp": 1700000000000,
  "isIOU": true,
  "active": true,
  "sender": "+12025550101",
  "amount": 12.50
}
```
Illustrative fictional numbers. All fields written by `GroupSummary.js:175–185`. No transaction ID, currency, split weights, creator UID, separate decline audit or server timestamp visible. USD formatting only, not explicit stored currency. Membership references are denormalized in both Users and Groups. Group creation and attempted leave operations update both non-atomically; deletion cleanup is attempted by `removeEveryoneFromGroups`; nonzero groups are recreated by that trigger.

## External HTTP API
Base URL in source: `https://makegroup.herokuapp.com`. This is an observed legacy endpoint, not a verified running service.

| Method/path | Request | Expected response consumed | Source |
|---|---|---|---|
| GET `/check?number=...` | normalized number in query string | text exactly `true` for eligible contact | GroupListScreen.js:87–104; GroupSummary.js:50–65 |
| POST `/` | JSON `{"numbers":[...]}` | JSON with optional `error` | GroupListScreen.js:194–209 |

No explicit Authorization header or Firebase ID token sent by these calls. No explicit URL encoding of phone parameter. The supplied service does not authenticate either route or validate group cardinality. It also exposes GET `/leave` (unauthenticated) and POST `/deleteAccount` (verifies Firebase ID token); neither is called by the supplied client. See [group-service.md](group-service.md) for implementation and response details. Client sends contact phone numbers to this service, not names/photos in those requests. Do not call it with real numbers during audit.

## Push contract
App adds/removes Expo token in profile; inbound notification content includes title, body, optional `data.groupID`. The `updateBalanceAfterTransaction` trigger sends active transaction notifications to each recipient and cancellation notifications to the sender; the full amount (not the equal share) appears in each push. Client integration (`App.js:43–73`; `GroupListScreen.js:39–70`; `Settings.js:49–60`).

## Storage
Unused component uploads to `profile_pics/{firebase UID}.JPG` and returns download URL (`components/ProfilePicPicker.js:14–67`); no active profile image link. Current avatars derive from local contacts.

## Backend evidence required
All three code archives are now audited. Verify deployed versions and Firestore/Storage rules, actual authorization and runtime behavior using synthetic fixtures and an emulator. Archived rules do not enforce transaction identity, schema, eligibility or rejection cutoff. See [cloud-functions.md](cloud-functions.md).
