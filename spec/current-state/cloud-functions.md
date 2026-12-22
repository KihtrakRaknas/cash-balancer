# Firebase Cloud Functions and Firestore rules

## Scope and configuration
Source: `balanceCloudFunc-master.zip`, commit `1c5158b5116d1ee7b3bb1389fdbb53e8aa0d4170`, archive date 2021-08-25. References in this file are relative to that archive. Static audit only; no production calls, Firebase deployment or emulator execution. `firebase.json:1–23` points at `functions/`, `firestore.rules` and `firestore.indexes.json` and configures Auth (9099), Functions (5001) and Firestore (8080) emulators. `.firebaserc` names project `debt-balance`; index configuration has no custom indexes or field overrides. `functions/package.json:1–25` declares Node 14, Firebase Admin ^9.8.0, Functions ^3.15.4, deep-equal ^2.0.5, Expo server SDK ^3.6.0. No test files supplied. Three Firestore event handlers; no scheduled functions, Auth deletion handler or HTTP endpoints in this archive. Actual deployed version and runtime unknown.

## Trigger inventory
| Export | Event | Observed purpose |
|---|---|---|
| `removeEveryoneFromGroups` | `Groups/{groupID}` onDelete | Restore a deleted nonzero group; otherwise remove group ID from member profiles. |
| `updateNamesEverywhere` | `Users/{userID}` onWrite | Propagate changed profile name into group member maps. |
| `updateBalanceAfterTransaction` | `Groups/{groupID}` onWrite | Identify new/changed transaction objects, issue notifications, update member balances. |

## Transaction detection and balance computation
`functions/index.js:49–111`. The handler compares every after-array object with every before-array object using deep equality, collecting after objects not equal to any previous object. It requires a before document and truthy transaction arrays, but does not guard the after snapshot on deletion. It does not match transactions by stable IDs, compare counts of identical objects, detect removed objects or rebuild balances from history. After scheduling notification work, it reads the current group document and mutates its `members` map with each collected delta. The sign multiplier m is +1 for truthy `active`, −1 otherwise. For amount A:

| Kind | Sender delta | Recipient delta |
|---|---:|---:|
| IOU | −A × m | First recipient only: +A × m |
| Request | +A × m | Each listed recipient: −A × m / recipient count |

This assumes a valid existing sender, nonempty list of existing recipients, and numeric amount. There is no explicit validation in this trigger. The frontend normally submits positive numbers, excludes self and uses one recipient for IOU. No currency conversion or explicit cent rounding. A valid transaction conserves the sum of balances in exact arithmetic; binary floating point can introduce residuals. A request amount is a total, not a per-recipient charge. No settlement graph or minimum-transfer algorithm is present; netting across all group transactions is the simplification. Client displays opposite-sign members' entire net balances, not allocated settlements. See frontend `screens/GroupSummary.js:108–115,265–297`.

### Worked examples (ideal single delivery, sequential processing, existing valid group)
| Event | A | B | C |
|---|---:|---:|---:|
| Initial | 0 | 0 | 0 |
| A IOU $30 to B | −30 | +30 | 0 |
| B IOU $30 to C | −30 | 0 | +30 |
| A requests $60 from B and C | +30 | −30 | 0 |
| B declines the request (entire object inactive) | −30 | 0 | +30 |

A request for $10 from three people subtracts 10/3 from each; no remainder distribution. The current UI displays two decimals, so three displayed shares of $3.33 sum to $9.99. The balances themselves retain fractions of cents. Strict/loose numeric-zero comparisons can disagree with a rounded zero display.

### State transitions and failure modes
- Append active object: apply positive delta. Active-to-inactive change: object differs, apply inverse delta, normally cancelling original contribution. No per-recipient cancellation; other recipients are affected too.
- Remove object from array: no matching after-object to apply, so prior contribution remains. Change amount/recipient/description/timestamp on active record: changed object is applied again, not a replacement of its old contribution. Flip inactive to active: applies positive delta again. This is code behavior, not an approved UI flow.
- New group creation: before missing, no deltas; group service initializes balances and empty transactions. The later group read still occurs even when changes empty.
- Group deletion: after data missing; handler may throw at line 55; independent deletion trigger can still run. Missing user/group references or malformed fields may also cause errors.
- Event delivery replay or out-of-order/concurrent events are not deduplicated. Reads use current members, not event snapshot; entire map is updated, once for each changed object. The inner writes are not returned/awaited. Lost/double balance updates are plausible, not runtime-confirmed. No transaction, version precondition, ledger repair or reconciliation job.

## Notifications
`functions/index.js:66–90,115–146`. For every collected object it reads the sender profile and formats the full amount with `$` + `amount.toFixed(2)`.
| Event | Destination | Title | Body |
|---|---|---|---|
| Active IOU | Each recipient's tokens | `{senderName} says they owe you {formattedAmount}` | description |
| Active request | Each recipient's tokens | `{senderName} says you owe them {formattedAmount}` | description |
| Inactive object | Sender's tokens | `Transaction CANCELLED` | `Your transaction for {formattedAmount} was cancelled` |

Each payload includes `data: {groupID}` and default sound. Full total is used for every recipient even for split requests. Other recipients are not explicitly notified when one cancels the request. Name and description are included in push payloads, which may be visible on lock screens depending on OS settings. Expo tokens are checked with `Expo.isExpoPushToken`, invalid values logged and skipped; messages chunked and sent asynchronously, ticket results/errors logged. No receipt polling, invalid-token removal, preference filtering or delivery deduplication. Sender/recipient reads and sends are not awaited by the exported handler; completion/delivery cannot be assumed. The app consumes groupID for navigation.

## Group deletion and profile cleanup
`functions/index.js:9–25`: iterate deleted snapshot's members. If any balance `!= 0`, recreate same group ID with members and transactions from deleted snapshot, returning that write immediately. No reference cleanup in this branch. Otherwise issue `arrayRemove(groupID)` to each member's `Users/{phone}` document and return `Promise.all`. This is eventual repair, not an atomic invariant; the group can temporarily disappear, and restore/cleanup can race with group recreation, transaction changes, or the HTTP leave route. No catch or missing-profile handling. Restoration copies only members/transactions. An old nonzero group deleted by `/leave` can be recreated by this function while remaining profiles point at a replacement group. Neither the rules nor this mechanism establish a safe leave flow.

## Name propagation
`functions/index.js:27–47`: on user write, compare old/new names, exit on equality. Read current profile, then read each referenced group, replace member name and update the entire members map. Does not check before/after existence, so creation/deletion can throw. Missing groups/members also unsafe. Inner update promises not returned; concurrent balance writes can be lost. No explicit Auth deletion cleanup in this repository.

## Archived Firestore security rules
`firestore.rules:1–37` (rules version 2). Access uses Firebase token `phone_number`, not Auth UID. The following describes the written predicates, not tested or deployed behavior.
| Path | Operation | Written condition |
|---|---|---|
| `Users/{docID}` | read/write | Token non-null and phone claim equals document ID. Allows owner profile writes without restricting fields. |
| `Groups/{groupName}` | read | Token phone in existing members map. |
| `Groups/{groupName}` | write | Existing membership and diff must not affect `members` top-level key. |
| `Groups/{groupName}` | delete | Existing membership and `groupHasZeroBalance(resource.data)`. |
| Other documents | read/write | Explicit false. |

The `groupHasZeroBalance` body is literally `return docData || true;` with comment indicating function-side balance check. It does not inspect balances; whether this evaluates or errors with a map operand must be tested in emulator. `allow write` overlaps create/update/delete; existing resource and request.resource assumptions may fail on create/delete. Do not assume precise allow/deny behavior without evaluation. Admin SDK group service and functions bypass client rules. No transaction sender authentication relative to caller, valid participant checks, amount/currency/schema validation, immutable history, server deadline, single cancellation transition, or owner profile field restrictions. The UI's five-day decline window is not enforced in either rule source or function. No Storage rules supplied. Actual deployed rules may differ.

## Verification cases
Use synthetic users and an isolated Firebase emulator/test project with Expo calls stubbed. Validate normal IOU and equal splits, fractional-cent behavior, cancellation by each recipient, repeat/replay and concurrent transactions, edited/removed/inactive objects, malformed fields, missing references, name creation/change/deletion, zero and nonzero group deletion, and concurrent leave/recreation. Test archived rules as unauthenticated, authenticated nonmember, member and Admin, covering owner profile edits and group read/create/update/delete; explicitly test the placeholder deletion expression. Verify notification contents, recipients, cancellation and deep links; mock external sends. Compare deployed versions separately. No tests have been executed as part of this static review.
