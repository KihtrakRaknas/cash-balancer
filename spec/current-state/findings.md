# Static audit findings and verification queue

These are observations and potential defects, not results of live tests. Priorities are audit priorities, not a redesign plan.

| ID | Finding | Evidence / consequence |
|---|---|---|
| F01 | Login references undeclared `db` | `LoginScreen.js:50–64`: after successful auth, `db.collection` throws unless external runtime provides binding. May show error despite signed-in state. If that reference is fixed naively, non-merge `{groups:[]}` can overwrite an existing profile. Verify actual released behavior before changing. |
| F02 | Five-day decline window differs from historical 24-hour claim | `GroupSummary.js:329`. Code predicate is five elapsed days, not one. No enforcement in archived Firestore rules or supplied function. |
| F03 | Summary contact discovery references undefined `cleanNumber` | `GroupSummary.js:50`; helper only defined inside Dashboard (`GroupListScreen.js:26–30`). Async task can fail when processing a phone contact. |
| F04 | Opposite-balance member sort comparator does not return value | `GroupSummary.js:114`. Intended sorting expression ineffective; don't claim sorted by amount. |
| F05 | Declining replaces entire transaction array | `GroupSummary.js:337–340`. Concurrent writes or stale indices may lose transactions; no transaction/precondition visible. Any recipient cancels whole multi-recipient request. |
| F06 | Loading/empty states conflate data availability and balances | `GroupSummary.js:267–268,296,355`; `displayMoney.js:3–15`. `Number(undefined)` -> NaN, formatted string check not reliable; loading can display misleading empty labels. Dashboard blank before/without data. |
| F07 | Contact matching and eligibility race | `GroupListScreen.js:80–104,163–182`. Raw contacts temporarily selectable; duplicate names mapped to first match; normalization assumes US for <=10 digits; last-ten-digit image match can collide. |
| F08 | Group creation and transaction writes lack failure/loading handling | `GroupListScreen.js:194–209`; `GroupSummary.js:169–186`. No rejection catch or submit-in-flight guard; selection/form not reset explicitly. |
| F09 | Sign-out depends on push-token access/update | `Settings.js:49–60`. Token retrieval failure logs only; update failure shows alert; auth sign-out not awaited. |
| F10 | Profile/group listener lifecycle | `App.js:76–105`; `SetUpScreen.js:15–19`; `Settings.js:16–20`; `GroupListScreen.js:123–149`. Some subscriptions not cleaned up; Dashboard may attach duplicates on profile changes; account setup flag not reset on sign-out. |
| F11 | Group deletion is based on client snapshot | `GroupSummary.js:83–104`. No atomic check-and-delete visible, missing group can break iteration; the onDelete trigger attempts cleanup or restoration, but is asynchronous (F34). Dashboard missing-doc branch only logs. |
| F12 | Sensitive identifiers and content logged | `LoginScreen.js:94–98,119–126`; `SetUpScreen.js:21–30,49–51`; `GroupListScreen.js:54–56,87–98`; `GroupSummary.js:184`; `App.js:55–58`. Phone numbers, verification code, names, tokens, transactions and notifications may appear in logs. Production log behavior unverified. |
| F13 | UI-level checks not evidence of security | Direct Firestore writes, client timestamp, unauthenticated-looking HTTP requests; archived server rules now available. `GroupListScreen.js:90,197–201`; `GroupSummary.js:175–185,329–340`. Group HTTP service now audited: see F19–F28 for specific server issues. Archived Firestore rules restrict members-map edits but not transaction schema or authorization; see F29. Deployment and actual rule evaluation unverified. |
| F14 | Money validation/formatting mismatch | `GroupSummary.js:154–167,215–225`; `displayMoney.js:3–15`. Comma regex accepts some values Number rejects; binary floating-point amounts; backend divides without cent rounding (F33); sign encoded in color/arrows rather than amount. |
| F15 | Profile creation / rename has no input validation | `SetUpScreen.js:21–31,45–59`; `Settings.js:34–47`. Name may be blank/undefined; group titles/initials assume string. Setup uses overwrite. |
| F16 | No explicit account deletion or group member edits | Active navigation in `App.js:114–157`; controls in all five screens. Profile photo component unused. Backend has leave and account-delete routes; no caller in the supplied client. See F23–F26. No conclusion about external support processes. |
| F17 | Notification deep-link and expired-window behavior | `App.js:43–68`; `GroupListScreen.js:32–36`; `GroupSummary.js:329`. Group ID not validated by navigation handler; expiry not driven by timer; cold-start behavior requires testing. |
| F18 | Historical deployment mismatch possible | `app.json:3–6` says 1.0.0; ZIP lacks commit/version evidence. Live build may differ; backend endpoints not tested. |

| F19 | Unauthenticated contact discovery, group creation and leave | Backend `index.js:29–35,65–107,109–162`: no token or membership authorization checks on these routes; Admin SDK writes bypass client security rules. Risk conditional on deployed service matching snapshot and being reachable. |
| F20 | Cache can be stale or initially incomplete | Backend `index.js:12–27`: only added changes processed; no readiness gate; deleted profiles can remain eligible; no listener error handler. |
| F21 | Group creation input and membership validation absent | Backend `index.js:109–138`: no body/type/cardinality validation, missing profiles silently skipped, self-only group possible, all-invalid list yields empty ID. Errors not consistently handled. |
| F22 | Group creation non-atomic | Backend `index.js:138–159`: read then set without transaction, concurrent creates can overwrite; response sent before profile writes complete. |
| F23 | Leave response is premature | Backend `index.js:65–107`: response is sent synchronously before promises complete; later mutations may occur even though returned text is not success. |
| F24 | Leave can overwrite an existing group and orphan references | Backend `index.js:76–96`: replacement ID not checked, writes not fully awaited, no balance or minimum-size check, history retained even for removed member. |
| F25 | Account deletion incomplete in this service | Backend `index.js:37–63`: deletes Auth user only; profile cleanup/retention depends on external code if any; missing profile passes gate; membership check not atomic with deletion. |
| F26 | Account deletion failure handler references undefined `err` | Backend `index.js:50–54`: catch callback lacks error argument and may throw, leaving request without expected response. |
| F27 | Backend logs sensitive data | Backend `index.js:33,38–41,70–80,113–137`: logs queried phone, cached phone list, decoded identity claims, numbers and profile snapshot objects; actual production log configuration unknown. |
| F28 | Missing explicit HTTP rate limit and input/error controls | Backend `index.js:24–35,109–162`: no application-level throttling or uniform validation; malformed queries/bodies may throw; async group creation failures not caught. Infrastructure controls unknown. |

| F29 | Transaction authorization and validation missing in archived rules | `firestore.rules:8–15,26–29`: members can write non-members fields, including full transaction array. No sender identity, recipient membership, schema, amount or expiry checks; rule behavior and deployment unverified. |
| F30 | Incremental balance processing is not idempotent or a ledger reconciliation | `functions/index.js:55–65,92–110`: repeated delivery can reapply a delta; deletions ignored; arbitrary edited records applied as new deltas; identical objects not counted as distinct occurrences. |
| F31 | Non-atomic read/modify/write and unawaited balance writes | `functions/index.js:92–110`: whole members map overwritten without transaction/precondition; writes inside forEach not returned. Concurrent writes or retries can lose or duplicate adjustments. |
| F32 | Missing group/user snapshot existence guards | `functions/index.js:30,55,93`: name handler dereferences absent before/after on creation/deletion; group transaction handler dereferences missing after on deletion if before has transactions, and can fail on missing current document. |
| F33 | Fractional cents and strict zero | `functions/index.js:98–103`, `14`; client `GroupSummary.js:85–86`: division uses JS numbers, no cent allocation, floating residual can prevent group deletion despite display of $0.00. |
| F34 | Deletion balance rule is a placeholder; restoration is asynchronous | `firestore.rules:18–19,27`; `functions/index.js:9–25`: `docData || true` does not check balances; possible type/evaluation issue requires emulator. Trigger recreates nonzero group using only members and transactions; zero groups have references removed asynchronously. Races with leave/recreate possible. |
| F35 | Name updates can overwrite balances and are not awaited | `functions/index.js:27–47`: reads group members then updates entire map; inner update promise not returned, no transaction or existence checks. |
| F36 | Push delivery work not awaited; full request amount sent to each recipient | `functions/index.js:66–90,119–145`: notification work may not complete before invocation ends; no receipt checking, token cleanup or deduplication. For $30 split between three, each message claims $30, not $10. |
| F37 | Owner profile and member transaction edits are broad | `firestore.rules:22–29`: own profile permits arbitrary field changes/deletion; group writes constrain only members. No schema or ownership of group references enforced. Admin routes bypass these rules. |
| F38 | No auth deletion cleanup trigger in supplied sources | `functions/index.js:9–111`; HTTP service `index.js:37–63`: deleting Auth user does not itself delete Firestore profile or tokens. External deployed cleanup unverified. |

## Verification plan (current behavior only)
Use an emulator or test Firebase project, synthetic accounts and fixture groups. Avoid production mutations.
- Confirm actual app build corresponds to archive and capture all screens/dialogs in `screens.md`.
- Test fresh phone auth, existing profile login, setup, name edit, sign-out with push granted/denied/unavailable.
- Test denied contacts, duplicate contact names, multiple phone numbers, international numbers, discovery failure, empty/one-person selection, existing group creation behavior.
- Verify group sort/title, zero/positive/negative balances, two-person vs larger groups, empty history, cancelled records, missing group and stale profile references.
- Record IOU and request with one and multiple recipients; verify amounts, blank description, decimal boundaries, repeat submissions, failures and reopening modal.
- Test decline as sender, recipient and nonrecipient; IOU vs request; multiple recipients; before/exactly/after five-day boundary; concurrent submission and decline.
- Verify zero-balance group delete, nonzero rejection, concurrent updates and cleanup.
- Exercise archived rules and trigger behavior in the Firebase emulator: authorization, rounding, per-recipient semantics, cancellation, retry and concurrent writes, notification mocks, group restoration and profile deletion. Verify deployed rules separately.
- Compare live screenshots and behavior against source; mark differences by build, backend version and reproduction steps.

## Open questions for source owners
1. Which revisions of all three repositories are deployed? Is there any additional backend code?
2. Should equal splits be rounded to cents and a settlement plan added? Current implementation divides the total without explicit rounding or a settlement graph; defer design decisions until revamp phase.
3. Does released app use this exact client revision? What server-side policies are actually enforced?
4. Is five days intentional? Does any recipient cancel all participants by design?
5. Are archived name propagation and deletion cleanup triggers actually working in production?
6. Does a newer client expose account deletion or leave? No Auth deletion trigger in supplied code; is external cleanup or data export supported?
