# Group HTTP service — current-state audit

Source: `debt-balance-createPhoneGroup-master.zip`, `Yin4TheWin/debt-balance-createPhoneGroup`, commit `313b9d9f4a4045cefe027e5dbe99979898138493`, archive date 2023-01-03. All backend line citations refer to `index.js` unless noted. Static inspection only; no server started, credentials used, live endpoints queried, or production data accessed. The frontend snapshot is older and production parity is unknown.

## Runtime and configuration
Node CommonJS, Express, body-parser JSON, dotenv, Firebase Admin. `package.json:1–17` declares Express ^4.17.1, firebase-admin ^9.9.0, firebase-tools ^9.12.1, dotenv ^10.0.0, body-parser ^1.19.0, global ^4.4.0. `npm start` runs `node index.js`. Firebase credentials supplied as JSON string in `FIREBASE_CONFIG`, port `PORT` or 3000 (lines 1–12,24–27). No credential values included in this archive. No tests or deployment descriptors supplied. Admin SDK access is not restricted by Firestore client security rules; service authorization must be considered independently.

## API contract
| Method/path | Input | Response in source | Authentication | Client usage |
|---|---|---|---|---|
| GET `/check` | query `number` | boolean passed to Express `res.send`, client expects text `true` | None in route | Dashboard and Summary |
| POST `/` | JSON `numbers` array | JSON `status: successful` or `error: Group already exists` (default HTTP 200) | None in route | Create Group |
| GET `/leave` | query `number`, `group` | `Invalid fields` if missing; otherwise immediate response from `error` variable, initially the provided number | None in route | No caller found |
| POST `/deleteAccount` | JSON `idToken` | JSON `status: success` or HTTP 400 with error | Firebase ID token verified | No caller found |

Client uses legacy base URL `https://makegroup.herokuapp.com`; availability and association of supplied commit with live deployment unverified. Frontend references: `screens/GroupListScreen.js:87–104,194–209`; `screens/GroupSummary.js:50–65`; Settings has sign-out only (`screens/Settings.js:34–64`).

## Contact discovery (`index.js:12–35`)
- Firestore `Users` snapshot listener appends IDs for added changes, including initial snapshot. No removal handling, deduplication, readiness gate or error callback. Cache is per process and starts empty.
- Lookup prepends `+` to trimmed input only when it does not contain `+`; otherwise input unchanged. Not full phone validation. Frontend interpolates normalized number without URL encoding; typical query decoding can turn a plus into space, which this branch trims and restores. Test against actual Express parser settings.
- Returns exact string membership via `cachedUsers.includes(number)`. No auth or rate limit in source; missing or non-string `number` can cause exception. Logs queried number and entire cached list.

## Group creation (`index.js:109–162`)
1. Read `req.body.numbers`, sort in place, deduplicate via Set.
2. Fetch each `Users/{number}` concurrently; Promise.all preserves input order. Skip absent docs. For present docs construct `members[number] = {name: doc.data().name, balance: 0}` and concatenate IDs to form group ID (`name` variable is ID, not display title).
3. Read `Groups/{id}`. Existing doc -> `{error: "Group already exists"}`. Otherwise set `{members, transactions: []}`.
4. After set completes, loop original request numbers (duplicates possible), fetch each profile again and update its `groups` using arrayUnion. Return `{status: "successful"}` immediately after scheduling those reads/writes. No await for profile updates, no atomic check/create or rollback, no catch on promise chain.

Fictional example: inputs A, B, A with both existing -> group ID AB after sorting (A/B stand for full phone IDs). Reordering does not create another group. Including missing C yields same group ID as A+B. Self-only group not rejected; all missing yields invalid empty group ID. No auth, user consent check, cardinality limit or explicit schema validation. Existing group creation can fail after writing some state; concurrent requests can both pass existence check.

## Leave (`index.js:65–107`)
- Read number and group; missing -> `Invalid fields`. Otherwise initialize response variable to number and start asynchronous user lookup. The response is sent at line 106 before any of the promise handlers execute; later assignments do not change it.
- If user and group docs exist and number is in members: delete member from local map, schedule removal of old ID from departing user; derive new ID via `groupDoc.id.replace(number, "")`; set replacement document with remaining members and original transactions; schedule removal of old and addition of new IDs in remaining profiles; await only these latter profile updates, then delete old group.
- No check of balances, historical obligations, minimum group size, replacement collision or caller identity. Preserves history containing references to departed member. Replacement set can overwrite existing group; departing-user update and replacement write not awaited; nested promise errors not consistently propagated. No direct balance computation or cleanup beyond listed operations. The separate group onDelete function can recreate the old group if its deleted snapshot contains a nonzero balance; zero-balance deletion removes old references. This creates additional cross-service race possibilities. Not a verified working UI flow.

## Account deletion (`index.js:37–63`)
- Verify supplied Firebase ID token; use decoded UID for Auth deletion and phone_number claim for `Users/{phone}` lookup. Does not explicitly request revocation check.
- Read `userDoc?.groups.length`; missing profile yields undefined and passes gate; existing profile with missing/null groups can throw. Truthy group count -> HTTP 400 error including number of projects. Empty count -> delete Auth user, return success JSON. Outer errors -> HTTP 400 generic error.
- Inner deleteUser catch uses undeclared `err`; expected failure response can itself fail. Auth deletion is not atomic with membership read. Stale group references may block deletion. No explicit Firestore profile/token deletion or data retention handling; no Auth deletion trigger in supplied Cloud Functions; other deployed code unknown. Decoded token claims logged; request body interpolated in log (ordinary JSON object stringifies as `[object Object]`).

## Remaining evidence and verification
- Cloud Functions and archived Firestore rules have now been obtained; see [cloud-functions.md](cloud-functions.md). This service does not compute debts or send notifications. No Auth deletion trigger found in the three snapshots; Storage rules still unavailable.
- Determine deployed versions of frontend/backend; newer account-deletion route does not establish a corresponding released UI.
- In a disposable Firebase project, test cache startup/removals, duplicate/missing/invalid/one-person creation, concurrent creates and partial profile failure; leave with balances and replacement collision; account deletion with zero/nonzero/stale groups, absent/malformed profile and deletion failure. Verify no test touches production.
