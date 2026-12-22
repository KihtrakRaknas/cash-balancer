# Behavior specification — observed implementation

## B01 — Identity and profile
Firebase phone auth uses formatted phone number and reCAPTCHA; SMS code credential signs in. Profile document keyed by `user.phoneNumber`. Root requires existing profile with no pending writes. Setup overwrites document with `name` and empty `groups`; Settings updates only `name`. Login attempts an additional non-merge write of `{groups: []}` after sign-in, but `db` is not declared/imported in that file (F01). Source: `LoginScreen.js:20–65`; `SetUpScreen.js:11–31`; `Settings.js:12–20,43–45`; `App.js:76–105`.

## B02 — Contact discovery
Request native contact permission; read phone numbers, names, images. Dashboard normalization strips nondigits, adds `+` if more than ten digits, otherwise `+1`; excludes exact self number. Per-number GET to eligibility endpoint; response must be literal `true`. Deduplicate by normalized number. Raw contacts are set before asynchronous filtering. Group creation selector uses names, then resolves first name match. Local avatar match compares last ten digits, independent of country prefix. Summary repeats contact lookup but references undefined `cleanNumber`. Server lookup uses an in-memory array populated only by added User documents; removals are not processed (backend `index.js:12–35`). Source: `GroupListScreen.js:24–30,72–115,163–182,240–257`; `GroupSummary.js:32–69,117–143`.

## B03 — Group creation
POST JSON `{numbers: [...selectedNumbers, currentUserPhone]}` to legacy group service. No name or explicit token in client request; no visible local minimum cardinality or duplicate check. Server response JSON `error` controls alert; otherwise dismiss modal. Verified server behavior: sort and deduplicate submitted numbers, fetch profiles, skip missing profiles, concatenate existing phone numbers as group ID, reject existing ID, initialize members at zero and history empty, then initiate profile membership updates without awaiting completion. No minimum membership or caller authentication enforced. Backend `index.js:109–162`; see [group-service.md](group-service.md). Source: `GroupListScreen.js:194–213,120–150`.

## B04 — Group list and naming
Read `Users/{phone}.groups`, attach document listener for each ID. Existing group documents contribute `members`, `transactions.length`, and group ID. Sort descending count; all history entries count. Names derived from other members' names in sorted member-key order, approximately 30 character cap. Subtitle shows omitted names or transaction count. No custom names or sorting controls in client. Source: `GroupListScreen.js:120–150,218–285`.

## B05 — Transaction submission
On opening Summary, amount starts `$`, mode IOU, description empty, selected recipients empty. One non-self member is automatically selected regardless of mode. For larger groups IOU uses scalar selector; request uses multi-select.
- Validate recipient array nonempty and first element not null, amount `Number(balanceText.substring(1))` truthy and >0, description <=500 chars.
- Regex constrains typed amount to a leading `$`, digits, optional comma group and up to 2 fractional digits. Blank description allowed; no explicit amount ceiling.
- Record fields: description, recipients array, client epoch timestamp in ms, isIOU, active true, sender phone, numeric amount.
- Write by `Groups/{groupUid}.update({transactions: FieldValue.arrayUnion(transaction)})`; close only on success. No direct balance update in client, no explicit unique ID, no server timestamp, no reset of form values.
Source: `GroupSummary.js:17–29,145–262`.

Example (synthetic): A records an IOU to B for $12.50. Payload contains `sender: A`, `recipients: [B]`, `amount: 12.5`, `isIOU: true`, `active: true`. A requests $30 from B and C: `recipients: [B,C]`, `amount: 30`, `isIOU: false`. Cloud Functions confirms the latter is a $30 total: B and C each owe $15; A receives a +$30 balance adjustment (`functions/index.js:95–104`).

## B06 — Decline a request
Only when all client predicates true: transaction active, not IOU, current time strictly less than timestamp + 5 × 24 × 60 × 60 × 1000 milliseconds, current user in recipients. A recipient sees decline icon; confirmation mutates record at original array index to `active=false` then writes whole array. No deletion, individual recipient rejection, undo or reason. One recipient cancels the whole request. No explicit clock-based re-render at expiry. Neither the archived rules nor Cloud Functions enforce the five-day cutoff, recipient identity or cancellation eligibility. The trigger treats the changed inactive transaction as a negative adjustment to the entire original amount (`functions/index.js:55–65,95–104`).
Source: `GroupSummary.js:299–355`, particularly 329–346.

Boundary example: request created at 12:00 on Jan 1; under client time calculation, eligible before 12:00 Jan 6, not eligible exactly at that time. The historical 24-hour marketing claim does not match this code. Time-zone display is irrelevant to elapsed-ms eligibility.

## B07 — Balances and debt simplification
Client reads `members[phone].balance`; negative means user owes money, nonnegative is shown green. Currency display uses absolute value in USD (`displayMoney.js:3–15`); no explicit minus sign. Summary filters other members (and potentially zero-user case) based on opposite sign: current user negative -> all positive members; otherwise -> all negative members. Each badge is the other member's full net balance, not an allocated payment amount. No computed settlement graph. Sorting comparator lacks return (F04). Balances are updated via Firestore snapshots. The Cloud Functions trigger compares transaction objects by deep equality against the prior array; each unmatched new object is applied with multiplier +1 if active, −1 otherwise. IOUs subtract full amount from sender and add to first recipient; requests add full amount to sender and subtract amount divided by recipient count from each recipient. No rounding to cents, explicit settlement graph, replay protection or full-ledger reconciliation. A normal active-to-inactive change reverses the original contribution; deletion of an entry does not reverse it. See [cloud-functions.md](cloud-functions.md). Source: `GroupSummary.js:71–115,265–297`; `GroupListScreen.js:238,282`.

Example: A has -$20, B +$15, C +$5. A sees both B and C. If A has $0 and C has negative balance, A can still see C because nonnegative branch includes all negative members. UI does not guarantee displayed amounts are debts directly payable between the viewer and that member.

## B08 — Delete a group
Client scans member balances using loose `!= 0` comparison. Any nonzero -> alert. All zero -> destructive confirmation “delete ... for everyone”. Confirmation deletes entire group document and navigates back on success. Archived Firestore rules restrict deletion to group members but the balance helper is a placeholder `docData || true` (actual evaluation needs an emulator); the deletion trigger checks the removed snapshot and recreates nonzero groups, otherwise removes group references from profiles. This is asynchronous repair, not atomic prevention. See [cloud-functions.md](cloud-functions.md). Source: `GroupSummary.js:80–106`.

## B09 — Notifications and sign-out
Dashboard requests push permissions on physical devices, obtains Expo token and adds it to user profile with arrayUnion. Android default channel created with MAX importance, specified vibration and light. Foreground notification shows info banner; notification taps route by data.groupID. Cloud Functions sends active-transaction pushes to all listed recipients, and inactive-transaction pushes to the sender, with the full amount and group ID. No notification preference or delivery guarantee. Settings retrieves current token, removes it from array, then invokes auth sign-out. Token failure can block sign-out; no notification preference setting. Source: `GroupListScreen.js:39–70`; `App.js:43–73`; `Settings.js:49–64`.

## B10 — Updates and offline behavior
Firestore snapshots drive profiles, groups and settings. ArrayUnion is used for new transactions/tokens; cancellation replaces full array. SDK offline shim is imported, but explicit `enablePersistence()` is commented out, and no offline UX or sync conflict policy is provided. Do not assume durable offline operation. Source: `helpers/firebaseSetUp.js:1–2,14–23`; `App.js:83–99`; `GroupListScreen.js:120–150`; `GroupSummary.js:71–75,185,337–340`.

## B11 — Leave group (backend-only in supplied snapshots)
`GET /leave` attempts membership removal by rewriting the group under an ID with the departing phone removed, preserving history and remaining member objects, updating profile references and deleting the old group. No balance or authorization check; HTTP response is sent before asynchronous work completes. No caller in supplied frontend. Backend `index.js:65–107`; see group-service.md.

## B12 — Delete account (backend-only in supplied snapshots)
`POST /deleteAccount` verifies an ID token, reads the profile using its phone claim, rejects if groups length is truthy and otherwise deletes the auth UID. Missing profile passes the group-count gate. No explicit profile or data deletion; the supplied Cloud Functions also contain no Auth deletion trigger. Other deployed cleanup remains unverified. No caller in supplied frontend. Backend `index.js:37–63`.

## B13 — Name propagation
The User document onWrite trigger compares before/after names and, when changed, reads the user's group references and updates each group member's name. The update promises are not returned from the nested callbacks and the entire members map is rewritten. User creation/deletion lacks existence guards; concurrent balance changes can be overwritten. Source: `functions/index.js:27–47`.

## B14 — Backend consistency model
Group transaction processing is asynchronous and incremental. A well-formed active request or IOU changes net balances; cancellation normally reverses that contribution. Delivery retries, concurrent edits, arbitrary transaction modifications and deletions can diverge the stored balances from transaction history. No transaction IDs or idempotency markers are used. Source: `functions/index.js:49–111`; [cloud-functions.md](cloud-functions.md).
