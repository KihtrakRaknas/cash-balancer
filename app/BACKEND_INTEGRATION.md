# Swapping the Mock Backend for the Real Backend (`../backend/`)

This guide explains how to replace `MockCashBalancerApi` in `app/` with an HTTP client talking to the work-in-progress Spring Boot backend under [`../backend/`](../backend/) (whose authoritative contract is [`../api-spec/openapi.yaml`](../api-spec/openapi.yaml) v0.2.0).

---

## 1. Current State of Both Sides

- **`app/` (Kotlin Multiplatform + Compose Multiplatform)**
  - All screens talk exclusively to `AppStateHolder`.
  - `AppStateHolder` talks exclusively to the `CashBalancerApi` interface (`composeApp/src/commonMain/kotlin/com/cashbalancer/app/data/CashBalancerApi.kt`).
  - Right now, `AppStateHolder` defaults to `MockCashBalancerApi()` (`data/MockRepository.kt`), which is synchronous and in-memory.
- **`../backend/` (Spring Boot 4.2.1 / Java 25, WIP)**
  - **Source of truth:** `../api-spec/openapi.yaml` (base path `/api/v1`, Jackson configured with `fail-on-unknown-properties: true`).
  - **Auth:** Stateless OAuth2 Resource Server expecting `Authorization: Bearer <Firebase ID Token>`. Only `GET /api/v1/users/username-availability` and `/actuator/health` are unauthenticated.
  - **Direct Firebase access is blocked:** `backend/src/component-test/firestore.rules` and `storage.rules` deny all client reads/writes. Clients use Firebase SDKs **only** for Authentication (anonymous or phone sign-in / linking) and FCM push tokens.
  - **Implemented HTTP controllers (9 / 36 OpenAPI operations):**
    - `POST /api/v1/users` (`RegistrationController`)
    - `GET /api/v1/users/username-availability` (`UsernameController`)
    - `GET /api/v1/users/me`, `PATCH /api/v1/users/me`, `PUT /api/v1/users/me/image`, `DELETE /api/v1/users/me/image` (`ProfileController`)
    - `PUT /api/v1/users/me/devices/{deviceId}`, `DELETE /api/v1/users/me/devices/{deviceId}` (`UserController`)
    - `DELETE /api/v1/users/me` (`UserController` — currently returns `501 Not Implemented`)
  - **Not yet implemented as HTTP controllers (27 / 36 operations):**
    - All `/api/v1/groups/**`, `/api/v1/group-invitations/**`, and `/api/v1/exchange-rates` endpoints.
    - Domain models and repository ports exist for groups, transactions, and activity, so you can integrate **users/auth/profile first** while keeping the rest mocked via a hybrid adapter (see §5).

---

## 2. Running the WIP Backend Locally

From the repo root:

```bash
cd backend
./mvnw test                                 # Unit tests
./mvnw spring-boot:run                      # Runs with default profile `local`
```

Key backend notes from `backend/src/main/resources/application.yaml` and `SecurityConfiguration.java`:
- Default Spring profile is `local`; `FirebaseConfiguration` is active only when `!local & !component-emulator`.
- `SecurityConfiguration` rejects bearer tokens with `401 UNAUTHENTICATED` unless a trusted `JwtDecoder` bean is configured for the environment.
- Component tests use Firebase Emulators (`backend/src/component-test/firebase.json`): Firestore on port `8080`, Storage on port `9199`.
- Rate limits (Bucket4j + Caffeine):
  - `GET /api/v1/users/username-availability`: 30 req/min per IP
  - All other `/api/**` routes: 60 req/min per IP
  - Expect `429 RATE_LIMITED` and honor `Retry-After` if returned.

---

## 3. Target Architecture in `app/`

Keep the swap isolated to `data/` and `state/` — **screen composables should stay UI-only**.

```text
Screens (screens/*.kt)
   │  observe State / invoke actions
   ▼
AppStateHolder (state/AppStateHolder.kt)
   │  calls suspend methods returning Result<T>
   ▼
CashBalancerApi (data/CashBalancerApi.kt)
   ├── MockCashBalancerApi        (offline previews, LiveScreenSnapshotTest, unit tests)
   ├── HttpCashBalancerApi        (Ktor client -> /api/v1/**)
   └── HybridCashBalancerApi      (optional bridge while backend finishes /groups/**)
```

### Suggested Dependencies (`app/gradle/libs.versions.toml` & `composeApp/build.gradle.kts`)
Add multiplatform HTTP & JSON dependencies when you are ready to wire networking:
- `io.ktor:ktor-client-core` + platform engines (`ktor-client-cio` or `ktor-client-okhttp` for Desktop/Android, `ktor-client-darwin` for iOS)
- `io.ktor:ktor-client-content-negotiation` + `io.ktor:ktor-serialization-kotlinx-json`
- `org.jetbrains.kotlinx:kotlinx-serialization-json` (and the `kotlin("plugin.serialization")` plugin)
- `org.jetbrains.kotlinx:kotlinx-datetime` (for RFC 3339 `date-time` and ISO `date` parsing)
- A platform `AuthTokenProvider` abstraction (`expect`/`actual` or injected interface) wrapping Firebase Auth on iOS/Android (and a dev token/mock provider on Desktop) to supply ID tokens and perform anonymous/phone sign-in & phone linking.

Pass the implementation into `App(...)` from each platform entry point:
- `desktopMain/.../Main.kt`
- `androidMain/.../MainActivity.kt`
- `iosMain/.../MainViewController.kt` (or injected from Swift in `iosApp/`)

Keep `App(state = AppStateHolder(api = MockCashBalancerApi()))` as the default for `LiveScreenSnapshotTest` and offline UI previews.

---

## 4. Contract Gaps to Fix Before Going Live

The audit between `app/`, `api-spec/openapi.yaml`, and `backend/` identified specific mismatches that will cause `400`/`404`/`409`/`412` errors against the real server unless adapted inside the HTTP layer or `CashBalancerApi`:

### 4.1 Convert `CashBalancerApi` to Async (`suspend fun`) + `Result<T>`
- Right now every method on `CashBalancerApi` is synchronous and read methods return `Profile?` / `List<T>` directly.
- Change API methods to `suspend fun` and return `Result<T>` on reads too so `AppStateHolder` can distinguish:
  - `401 UNAUTHENTICATED` (token expired/missing → refresh or re-auth)
  - `404 NOT_FOUND` on `GET /users/me` (valid Firebase user who still needs `POST /users` registration!)
  - `403 FORBIDDEN` (not a group member)
  - `412 STALE_VERSION` / `428 PRECONDITION_REQUIRED` (ETag conflict)
  - `429 RATE_LIMITED`
  - Offline / network failures (show retry or read-only banner; never silently swallow errors)
- Add loading/submitting flags in `AppStateHolder` so primary CTAs disable and show progress while requests are in flight.

### 4.2 Auth & Profile (`/users/**`)
| `app/` today | Real backend / OpenAPI v0.2.0 | What to change |
| --- | --- | --- |
| `startPhoneVerification` / `confirmPhoneVerification` on `CashBalancerApi` | Not in backend — handled client-side by **Firebase Auth SDK** (`signInAnonymously`, Phone Auth, `linkWithCredential`) | Move phone verification out of `CashBalancerApi` into an `AuthProvider`. Attach `Authorization: Bearer <idToken>` on every API request. |
| `registerUser(name, username, verifiedPhoneE164, hasPhoto, avatarColorIndex)` | `POST /api/v1/users` with `additionalProperties: false` — accepts **only** `{ "name", "username" }` | Strip phone/photo/color fields. Identity and verified phone come strictly from the Firebase ID token. |
| `updateMyProfile(name, username, notificationsEnabled, hasPhoto, avatarColorIndex)` | `PATCH /api/v1/users/me` (`application/merge-patch+json`, `minProperties: 1`, `maxProperties: 1`) — accepts **only** `{ "name": ... }` **or** `{ "username": ... }` | Already split in `AppStateHolder.saveProfileEdits` for `name` vs `username`. Remove `notificationsEnabled`, `hasPhoto`, and `avatarColorIndex` from the PATCH payload. |
| `Profile.notificationsEnabled` toggle | `PUT /api/v1/users/me/devices/{deviceId}` (`{ "token", "platform" }`) and `DELETE /api/v1/users/me/devices/{deviceId}` | Add `registerDevice` / `unregisterDevice` to `CashBalancerApi` and toggle push registration per installation ID. |
| `hasPhoto` / `avatarColorIndex` / `GroupArtworkPreset` / `hasReceiptImage` | 6 separate multipart JPEG upload/delete endpoints (`PUT/DELETE /users/me/image`, `/groups/{groupId}/image`, `/groups/{groupId}/transactions/{transactionId}/image`, max 500 KB) + 15-min signed `imageUrl` & `imageUrlExpiresAt` fields on responses | Add optional `imageUrl` / `imageUrlExpiresAt` fields to models, keep local visual fallbacks when `imageUrl == null`, and implement multipart upload/delete methods. |
| `DELETE /users/me` | Currently returns `501 Not Implemented` in `UserController` | Wait for backend completion before enabling in production builds; note backend keeps `active` unchanged (`true` for active members) when renaming to `"Deleted User"`. |
| Phone linking after anonymous sign-up | Backend currently only saves `verifiedPhone` at `POST /users` (`RegistrationService`) | Backend will need to persist newly linked `AccountPrincipal.verifiedPhone` after Firebase `linkWithCredential`. |

### 4.3 Groups, Members & Invitations (`/groups/**`, `/group-invitations/**`)
- **Multi-step group creation:** `POST /api/v1/groups` accepts only `{ name, currency, description?, settings? }` and creates the group with **only the caller**. In `HttpCashBalancerApi.createGroup` (or `AppStateHolder`), issue follow-up `POST /api/v1/groups/{groupId}/members` calls for each added placeholder.
- **No user directory endpoint:** `directoryContactsForPicker()` does not exist in OpenAPI/`backend/`. Replace it with OS contacts lookup or manual name / `@username` / E.164 phone entry.
- **No `GET .../invitation` endpoint:** `getActiveInvitationForParticipant()` does not exist in OpenAPI. Track newly issued invitations locally in memory after `PUT .../invitation` or show `"Invite link"` generically on placeholders.
- **Exact `204 No Content` responses:**
  - `POST /group-invitations/{invitationId}/accept` → refetch `GET /groups/{groupId}` after `204`.
  - `PUT/DELETE /groups/{groupId}/members/me/archive` → refetch group or update local flag after `204`.
  - `PUT /groups/{groupId}/transactions/{transactionId}/my-review` → takes no body/reviewerId, returns `204` + new `ETag` header; refetch `GET .../transactions/{transactionId}` for updated shares.
- **`GroupSummary` vs `Group`:** `GET /groups` omits `description`, `settings`, `balances`, and `paymentObligations`; keep `GET /groups/{groupId}` as the source of truth when entering `GroupSummary` or `GroupSettings`. Also note `pendingReviewCount` is `int64` (`Long`) on the wire.
- **`GroupInvitation` fields:** Wire payload returns `invitationId`, `groupId`, `groupName`, `participantId`, `invitedBy`, optional `transactionId`, and `expiresAt` — **no** `memberCount` or `previewMembers`. Make those nullable/optional in the UI card on `DashboardScreen`.
- **Sharing receipts:** Call `PUT /groups/{groupId}/members/{participantId}/invitation` with `transactionId` and display the server-returned `Invitation.shareUrl` (UUIDv4 secret) rather than constructing `cashbalancer.app/r/<hash>` locally.
- **Error codes & conflict rules:**
  - Validation failures return `400 INVALID_REQUEST` (not `422 VALIDATION_ERROR`).
  - `PUT .../invitation` returns `409` if an active invitation exists with different parameters (call `DELETE` first to rotate).
  - Accepting an invitation when already a member merges identities unless a transaction references both (`409`).
- **Deep-link claim screen:** Add platform deep-link handling for `cashbalancer.app/i/{invitationId}` plus a preview/Accept/Decline modal for untargeted links.

### 4.4 Transactions, Activity & Exchange Rates
- **Client-generated `transactionId`:** Generate a UUIDv4 before calling `POST /api/v1/groups/{groupId}/transactions` and send it in the body. If a retry returns `409 CONFLICT`, fetch `GET .../transactions/{transactionId}` to verify whether the original write succeeded.
- **Separate `TransactionSummary` vs full `Transaction`:**
  - `GET /groups/{groupId}/transactions` returns cursor-paginated `TransactionPage { transactions: [TransactionSummary], nextCursor? }` (`limit` 1..100, default 20).
  - `TransactionSummary` omits `items`, `shares`, `participantIds`, `reviewedBy`, `adjustments`, `originalCurrency`, `ETag`, and image URLs. Update list screens/rows to read summary fields (`myBalanceChangeMinor`, `myShareMinor`, `resolved`, `reviewedByMe`) and fetch `GET .../transactions/{transactionId}` when opening `TransactionDetailScreen`.
- **No cross-group feed endpoint:** `listAllVisibleTransactions()` has no single backend route; compose Dashboard/Activity feeds by fetching `GET /groups` then querying `GET /groups/{groupId}/transactions` per active group (in parallel via `async`/`awaitAll`).
- **Wire DTO mapping (DTOs separate from domain models):**
  - `type`: lowercase `"expense"` or `"settlement"`.
  - `itemizationMode`: lowercase `"none"`, `"informational"`, or `"allocated"`.
  - `items`: JSON **object/map keyed by item UUID** (not an array). Informational `Item` allows only `{ title, amountMinor }`; `AllocatedItem` wraps ratios inside `split: { ratios: { "<participantUuid>": <long> } }`.
  - `adjustments`: omit entirely on `SimpleExpense` (`"none"`) and omit when all fields are `0` (`minProperties: 1`).
  - Strip client-only OCR fields (`quantity`, `rawOcrLine`, `rawOcrPrice`, `needsCheck`) before sending.
- **RFC 7396 JSON Merge Patch for edits (`PATCH .../transactions/{transactionId}`):**
  - Always send `Content-Type: application/merge-patch+json` and `If-Match: "<etag>"` (expect `428` if missing, `412` if stale).
  - Pass the **previous** `Transaction` snapshot (or a patch DTO) into `updateExpense` / `updateSettlement` so the HTTP layer can emit:
    - `"items": { "<removedItemId>": null }` for deleted items
    - `"split": { "ratios": null, "amountsMinor": { ... } }` when switching split type
    - `"split": null` when switching to `"allocated"`
    - `"originalCurrency": null, "originalTotalMinor": null` when clearing foreign currency
    - Minimal patches like `{"items": {"<itemId>": {"split": {"ratios": ...}}}}` for single-item claims
  - Include `occurredAt` when edited.
- **ETag / `412 STALE_VERSION` conflict handling:**
  - Read `ETag` strictly from HTTP response headers (never JSON bodies).
  - On `412`, refetch the transaction, compare touched fields against the pre-edit snapshot (ignoring ETag bumps caused purely by refreshed signed image URLs), auto-retry non-overlapping changes if still valid, and show a conflict resolution dialog when edits overlap.
- **Creator review behavior:** OpenAPI initializes `reviewedBy = []` on new `ALLOCATED` expenses; if you want the creator auto-reviewed in the UX, call `PUT .../my-review` immediately after creation (using the returned `ETag`).
- **Timestamps:** All API timestamps are UTC RFC 3339 `date-time` strings (and `ExchangeRate.effectiveDate` is `YYYY-MM-DD`). Format them for display in the UI and update `AppStateHolder.occurredAtRank` to sort by parsed `Instant`.
- **Structured `ActivityPage`:** `GET /groups/{groupId}/activity` returns cursor-paginated structured diff records across 19 `action` variants — map each `action` to human-readable `summary`/`detail` strings inside the HTTP adapter's converter.
- **Exchange rates & rounding:**
  - `AllocationEngine.convertMinor` already handles decimal-digit differences (e.g., `JPY` 0 decimals vs `USD` 2 decimals). Expand `SupportedCurrency` (or look up ISO 4217 metadata dynamically) before allowing currencies beyond `USD`, `EUR`, `GBP`, `CAD`, `AUD`, `JPY`, including 3-decimal currencies (`KWD`, `BHD`, `JOD`).
  - Surface an explicit error/retry state instead of silently falling back to `1.0` if `GET /exchange-rates` fails.
  - Use server-returned `tx.shares` as authoritative on `TransactionDetailScreen` (`rotationSlot` is not on the wire).

---

## 5. Recommended Incremental Rollout Plan

Because the backend already implements user/profile endpoints while groups/transactions are still WIP:

1. **Step 1 — Async API & DTO Layer (no behavior change yet):**
   - Introduce `data/dto/` (`@Serializable` OpenAPI DTOs) + mappers keeping `model/Models.kt` clean.
   - Change `CashBalancerApi` methods to `suspend fun` returning `Result<T>` and update `MockCashBalancerApi` + `AppStateHolder` (launching calls from a coroutine scope).
2. **Step 2 — Firebase Auth + `HttpUsersApi` (`HybridCashBalancerApi`):**
   - Wire `AuthProvider` (anonymous + phone sign-in) and Ktor client pointing at your local/staging backend.
   - Implement the 9 ready endpoints (`registerUser`, `checkUsernameAvailability`, `getMyProfile`, `updateMyProfile`, `put/deleteProfileImage`, `register/unregisterDevice`) while delegating `/groups/**` and `/exchange-rates` to `MockCashBalancerApi`.
3. **Step 3 — Groups, Invitations & Exchange Rates:**
   - Once the corresponding Spring controllers land in `../backend/`, implement them in `HttpCashBalancerApi`, remove `directoryContactsForPicker`, and add deep-link redemption for `/i/{invitationId}`.
4. **Step 4 — Transactions, Activity, Merge-Patch & `412` Conflict UI:**
   - Wire client-generated `transactionId`, `TransactionPage` / `ActivityPage` cursor pagination, `application/merge-patch+json` diffs, `If-Match` / `ETag` tracking, and multipart receipt image uploads.
5. **Step 5 — Final Cutover & Verification:**
   - Inject `HttpCashBalancerApi` from `Main.kt`, `MainActivity.kt`, and `MainViewController.kt`.
   - Keep `MockCashBalancerApi` exclusively for `LiveScreenSnapshotTest`, Compose previews, and offline tests.
   - Gate demo autofill pills (`Demo: fill Alice's number`, `Demo: tap to fill 482190`) behind a debug/mock build flag so they never appear in production.
   - Run `./gradlew :composeApp:desktopTest` in `app/` and component tests in `backend/` end-to-end against the local server.

---

## 6. Quick Reference

| Topic | Path |
| --- | --- |
| Authoritative HTTP contract (v0.2.0) | [`../api-spec/openapi.yaml`](../api-spec/openapi.yaml) |
| Backend conventions & style | [`../backend/AGENTS.md`](../backend/AGENTS.md) |
| Backend config & rate limits | [`../backend/src/main/resources/application.yaml`](../backend/src/main/resources/application.yaml) |
| Backend security & JWT setup | [`../backend/src/main/java/com/kihtrak/cashbalancer/config/SecurityConfiguration.java`](../backend/src/main/java/com/kihtrak/cashbalancer/config/SecurityConfiguration.java) |
| App backend interface | [`composeApp/src/commonMain/kotlin/com/cashbalancer/app/data/CashBalancerApi.kt`](composeApp/src/commonMain/kotlin/com/cashbalancer/app/data/CashBalancerApi.kt) |
| App mock implementation | [`composeApp/src/commonMain/kotlin/com/cashbalancer/app/data/MockRepository.kt`](composeApp/src/commonMain/kotlin/com/cashbalancer/app/data/MockRepository.kt) |
| App state container | [`composeApp/src/commonMain/kotlin/com/cashbalancer/app/state/AppStateHolder.kt`](composeApp/src/commonMain/kotlin/com/cashbalancer/app/state/AppStateHolder.kt) |
| App architecture overview | [`CODEBASE_GUIDE.md`](CODEBASE_GUIDE.md) |
| App UI style guide | [`STYLE_GUIDE.md`](STYLE_GUIDE.md) |
