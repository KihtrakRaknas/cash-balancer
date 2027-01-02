# Cash Balancer — Codebase Guide (for Readers New to Kotlin)

This guide helps you find your way around `app/` even if you have never written Kotlin or Compose Multiplatform before.

---

## 1. The 60-Second Overview

`app/` is a **Kotlin Multiplatform + Compose Multiplatform** frontend for Cash Balancer.

- **One shared UI** (`composeApp/src/commonMain/`) runs on Desktop, iOS, and Android.
- **All dependencies are mocked** right now (in-memory database, fake SMS OTP, sample receipts, clipboard/share links, exchange rates) behind a clean `CashBalancerApi` interface so a real backend can drop in later.
- **Desktop is the fastest preview target** — it opens in a phone-sized `398×844` window.

### Run & Test
```bash
cd app

# Launch the interactive Desktop preview app
./gradlew :composeApp:run

# Run domain/OpenAPI tests and render PNG screen snapshots
./gradlew :composeApp:desktopTest
```

---

## 2. Quick Kotlin & Compose Glossary

Only the patterns used heavily in this repo:

| Syntax you'll see | What it means | Familiar equivalent |
| --- | --- | --- |
| `val x = 1` / `var y = 2` | `val` is read-only; `var` can be reassigned. | `const` / `let` (JS), `final` (Java) |
| `data class Foo(val a: Int, val b: String)` | Plain immutable record with free `equals`, `hashCode`, `toString`, and `.copy(a = 2)`. | TS `interface` + spread copy, Python `@dataclass` |
| `sealed class Screen` / `sealed interface Split` | Closed set of subtypes. `when (screen)` forces you to handle every branch. | Discriminated union (TS), `enum` with payloads (Swift/Rust) |
| `enum class FullBillMode { EVEN, RATIO, AMOUNT }` | Fixed list of named constants (can also carry properties). | `enum` |
| `object CBColors { ... }` | Singleton (one global instance). No need to instantiate it. | Static namespace / module |
| `String?`, `?.`, `?:`, `.let { }` | `?` means nullable. `?.` accesses only if non-null. `?:` provides a fallback. `.let` runs a block if non-null. | TS optional chaining / `??` |
| `fun foo(a: Int, b: String = "USD")` | Function with default parameter value. Callers can write `foo(a = 1, b = "EUR")`. | Default & keyword args (Python/Swift) |
| `Button(onClick = { ... }) { Text("Save") }` | Trailing lambda: a function's last lambda argument goes outside `(...)` for clean UI nesting. | JSX children / SwiftUI closures |
| `@Composable fun DashboardScreen(...)` | Function that describes UI from state. Re-runs ("recomposes") automatically when observed state changes. | React function component |
| `var name by remember { mutableStateOf("") }` | Local reactive state surviving recomposition. `by` lets you read/write `name` directly instead of `name.value`. | React `useState` |
| `LaunchedEffect(key) { ... }` | Runs async code (like a delay or animation) when `key` changes, cancels automatically on leave. | React `useEffect` |
| `Result<Group>` | Success value or failure exception without uncaught throws. | `try/catch` wrapper, Rust `Result` |

---

## 3. Directory Map

### Platform Entry Points (Tiny Wrappers)
These just mount the shared `App()` composable on each platform:

- `composeApp/src/desktopMain/kotlin/com/cashbalancer/app/Main.kt` (~17L) — Opens the `398×844` Desktop window.
- `composeApp/src/androidMain/kotlin/com/cashbalancer/app/MainActivity.kt` (~16L) — Android edge-to-edge activity.
- `composeApp/src/iosMain/kotlin/com/cashbalancer/app/MainViewController.kt` (~5L) — Bridge for the SwiftUI shell in `iosApp/`.

### Shared App (`composeApp/src/commonMain/kotlin/com/cashbalancer/app/`)

| Path | Lines | Purpose |
| --- | ---: | --- |
| `App.kt` | ~160 | Root router (`when (screen)`), global modal bottom sheets, alert dialog, and toast pill. |
| `theme/CashBalancerTheme.kt` | ~171 | Brand colors (`CBColors`), camera & thermal tokens, typography, `MonoFamily` / `ReceiptMonoFamily`, and `CashBalancerTheme`. |
| `model/Models.kt` | ~486 | All domain types (`Profile`, `Participant`, `Group`, `Transaction`, `Split`, `ReceiptDraft`, `SupportedCurrency`, `Screen`, etc.). |
| `math/AllocationEngine.kt` | ~518 | Integer minor-unit money parsing/formatting, item + tax/tip allocation, odd-cent rotation, and pairwise vs. simplified debt obligations. |
| `data/CashBalancerApi.kt` | ~245 | Interface contract matching OpenAPI v0.2.0 (including receipt image upload/delete/download), plus `generateClientUuid()` and `normalizePhoneE164()`. |
| `data/MockRepository.kt` | ~1,940 | In-memory `MockCashBalancerApi` + sample receipts, demo accounts, and validated JPEG blob storage. **Tip:** skip reading top-to-bottom at first; search for the method name you care about. |
| `scanner/ReceiptImageSpec.kt` | ~308 | Backend-aligned JPEG validation (`<= 500 KB`, `SOI`/`SOF`/`EOI`), `ImageDimensions`, EXIF orientation parsing, and `APPn`/`COM` metadata stripping. |
| `scanner/ReceiptMediaPlatform.kt` | ~71 | Multiplatform `expect` camera session, live preview surface, gallery/photo picker, and JPEG bitmap decoder (`actual`s in `desktopMain`, `iosMain`, `androidMain`; Desktop splits out `DesktopReceiptImageNormalizer.kt` ~198L and `DesktopCameraBackends.kt` ~346L). |
| `scanner/ReceiptOcrModels.kt` | ~213 | Normalized OCR token (`NormalizedPoint`), scanline, extracted draft, adjustment, repair log, and review metadata types (`Int64` minor units). |
| `scanner/ReceiptOcrPlatform.kt` | ~28 | Multiplatform `expect` on-device OCR (`VNRecognizeTextRequest` on iOS/macOS, ML Kit v2 on Android, `tesseract` fallback) and line crop-strip slicer. |
| `scanner/ReceiptScanlineLayout.kt` | ~381 | Multi-page `K=12` shingle overlap deduplicator, Theil-Sen/RANSAC pitch-fan baseline deskew, and non-overlap scanline clustering. |
| `scanner/ReceiptPreParser.kt` | ~411 | Minor-unit currency tokenizer (tax flags, negative formats, leading-`$` misread & digit confusions), `qty @ price`, trap-zone filter, and `HEADER`/`BODY`/`SUMMARY`/`FOOTER` zoning. |
| `scanner/ReceiptTier2Parser.kt` | ~594 | Zero-LLM deterministic FSM parser (fuzzy Levenshtein keyword lattice, pre-tender protection, 100% comps, indented modifiers, handwritten tip detection). |
| `scanner/ReceiptReconciler.kt` | ~429 | Integer-cent reconciliation solver with Passes 1, 1b, 2, 3, 4a, 4b, and 4 self-healing repairs. |
| `scanner/ReceiptFallbackPipeline.kt` | ~267 | Orchestrates Stages 1–5 (with Tier 3 manual fallback) and maps results to OpenAPI-compatible `ReceiptDraft` fields (fees promoted to line items). |
| `state/AppStateHolder.kt` | ~1,270 | Single state container, navigation back stack, modal flags, receipt draft flow, and wrappers around `CashBalancerApi`. |

### Reusable UI (`composeApp/src/commonMain/kotlin/com/cashbalancer/app/components/`)

| File | Lines | What's inside |
| --- | ---: | --- |
| `ReceiptSurfaceComponents.kt` | ~306 | `MintScreenContainer`, `CreamCard`, `SerratedReceiptCard`, `SerratedReceiptShape`, `DashedDivider`, `ZigzagPerforationDivider`, `ReceiptRowCropStrip` |
| `AvatarAndArtworkComponents.kt` | ~610 | `BalanceScaleLogo`, `GroupArtworkAvatar`, `GroupArtworkPickerRow`, `StatusPill`, `PersonAvatar`, `AvatarStack`, `AvatarColorSwatchRow` |
| `FormAndActionComponents.kt` | ~582 | Text/currency inputs, buttons, `BottomDock`, `InfoBanner`, `SegmentedControl`, `LiquidGlassPill`, `AmountSummaryRow` |
| `NavigationAndSheetComponents.kt` | ~322 | `PillBackButton`, `CircleIconButton`, `BottomSheetOverlay`, `SheetHeader`, `StepHeaderBar`, `CenteredNavBar`, `ScreenTitleHeader` |
| `CurrencyPicker.kt` | ~246 | Unified ISO 4217 currency dropdown (`PILL` and `FIELD` styles, defaults to `USD`) |
| `SplitBuilderComponents.kt` | ~555 | Shared payer selector, `Even`/`Ratio`/`Amount` tabs, participant share rows, and item assignment cards |
| `TransactionRowComponents.kt` | ~185 | `TransactionSummaryRow` shared across Dashboard, Activity Feed, and Group Summary |
| `ReceiptPrinterMotion.kt` | ~380 | Shared thermal printer feed & 4-beat rip-off controller and slot visuals |

### Screens & Bottom Sheets (`composeApp/src/commonMain/kotlin/com/cashbalancer/app/screens/`)

| File | Lines | Screens / Sheets |
| --- | ---: | --- |
| `OnboardingScreens.kt` | ~1,008 | `OnboardingPrinterScreen` (continuous receipt strip: Welcome → Verify → Set up profile) |
| `DashboardScreen.kt` | ~687 | `DashboardScreen` (balance card, pending invites, needs attention, groups list, archive toggle, empty state) |
| `ActivityFeedScreen.kt` | ~280 | `ActivityFeedScreen` (50/50 Needs Attention + Recent Activity feed) |
| `GroupSummaryScreen.kt` | ~626 | `GroupSummaryScreen` (group balance, members, transactions, Liquid Glass `+ Add` menu) |
| `AddExpenseSheet.kt` | ~637 | `AddExpenseSheet` (combined `Full Bill` / `By Item` expense modal) |
| `SettleUpAndHistorySheets.kt` | ~416 | `SettleUpSheet`, `GroupActivityHistorySheet` |
| `GroupSettingsScreens.kt` | ~747 | `GroupSettingsScreen`, `EditGroupDetailsScreen`, `GroupMembersScreen`, `InvitationLinkSheet` |
| `AppSettingsAndCreateGroup.kt` | ~502 | `AppSettingsScreen`, `CreateGroupModal`, `EditProfileSheet`, `LinkPhoneSheet` |
| `ReceiptCaptureScreens.kt` | ~617 | `ReceiptCaptureScreen` (live camera capture + gallery import + sample fallback) |
| `ReceiptProcessingScreen.kt` | ~248 | `ReceiptProcessingScreen` (on-device OCR & reconciliation progress stages) |
| `ReceiptExtractionScreen.kt` | ~644 | `ReceiptExtractionReviewScreen` (step 1: verify parsed items, tax, tip) |
| `ReceiptPeopleScreens.kt` | ~557 | `ReceiptCreateGroupScreen`, `ReceiptChooseGroupScreen`, `EditParticipantsSheet` (step 2: pick who's splitting) |
| `ReceiptAssignAndConfirmScreens.kt` | ~545 | `ReceiptAssignScreen`, `ReceiptConfirmationScreen` (step 3: assign/split + animated checkmark confirmation) |
| `ReceiptDetailScreens.kt` | ~675 | `TransactionDetailScreen` (itemized receipts, simple expenses, and settlements) |
| `ReceiptDetailSheets.kt` | ~542 | `AssignItemSheet`, `ShareReceiptSheet`, `EditReceiptItemSheet` |
| `ReceiptPhotoPreviewSheet.kt` | ~203 | `ReceiptPhotoPreviewSheet` (attached JPEG photo viewer with thermal fallback) |

### Tests
- `composeApp/src/commonTest/kotlin/com/cashbalancer/app/AllocationEngineTest.kt` — Math, odd-cent rotation, simplify payments, archiving, review rules, invitations, mock Alice account assertions, and onboarding tear state tests.
- `composeApp/src/desktopTest/kotlin/com/cashbalancer/app/LiveScreenSnapshotTest.kt` — Renders key screens offscreen to PNG via Skia so layout changes can be checked visually.

---

## 4. Recommended 30-Minute Reading Order

If you want to understand the whole app quickly, read in this order:

1. **`desktopMain/.../Main.kt`** — See where the app starts (17 lines).
2. **`App.kt`** — See every screen and modal sheet wired together in one place.
3. **`theme/CashBalancerTheme.kt`** — Learn the color and typography vocabulary (`CBColors.*`).
4. **`model/Models.kt`** — Skim `Group`, `Transaction`, `ReceiptDraft`, and `Screen`.
5. **`data/CashBalancerApi.kt`** — Read the backend contract (much shorter and clearer than `MockRepository.kt`).
6. **`state/AppStateHolder.kt`** (top ~200 lines) — Notice `currentScreen`, `revision`, `bump()`, and the nullable sheet flags.
7. **A small screen, then a medium screen** — Start with `screens/ActivityFeedScreen.kt` (~280L), then read `screens/ReceiptExtractionScreen.kt` (~492L) to see how state, components, and receipt UI fit together.

---

## 5. How Data & Navigation Flow

```mermaid
flowchart LR
    UI["Screen or Sheet"] -->|"calls action (e.g. createExpense)"| State["AppStateHolder"]
    State -->|"calls interface method"| Api["CashBalancerApi (MockCashBalancerApi)"]
    Api -->|"returns Result<T>"| State
    State -->|"updates screen/sheet flag & calls bump()"| Rev["revision counter changes"]
    Rev -->|"Compose recomposes"| App["App() + active Screen"]
```

- **Navigation:** There is no third-party navigation library. `state.currentScreen` holds a value from `sealed class Screen`, and `backStack` tracks history.
  - Special case: in `App.kt`, `AnimatedContent` maps every `Screen.Onboarding` step to the same key (`"onboarding_printer"`), keeping `OnboardingPrinterScreen` mounted so the receipt paper stays continuous across steps.
- **Bottom Sheets:** Each modal sheet is mounted globally in `App.kt` and watches a nullable state property (for example `state.showAddExpenseForGroupId`). Setting it non-null opens the sheet; setting it `null` closes it.
- **Reactivity:** Because `MockCashBalancerApi` stores plain in-memory collections, `AppStateHolder` reads `revision` inside getter/query methods and increments `revision` via `bump()` after every mutation so Compose knows to redraw.

---

## 6. "Where Do I Go to Change…?"

| Task | File(s) to open |
| --- | --- |
| A color, border, or font | `theme/CashBalancerTheme.kt` |
| A screen's layout or copy | Matching file in `screens/` (see table above) |
| A button, card, pill, or header style | `components/FormAndActionComponents.kt`, `ReceiptSurfaceComponents.kt`, or `NavigationAndSheetComponents.kt` |
| The currency dropdown | `components/CurrencyPicker.kt` (and `SupportedCurrency` in `model/Models.kt`) |
| Split math, tax/tip proration, or debt simplification | `math/AllocationEngine.kt` + `AllocationEngineTest.kt` |
| Onboarding printer speed or rip-off animation | `components/ReceiptPrinterMotion.kt` + `screens/OnboardingScreens.kt` |
| Demo accounts (e.g., Alice's groups/receipts) or sample OCR receipts | `data/MockRepository.kt` (search for the account or receipt title) |
| Adding a new screen | Add a subtype to `Screen` in `model/Models.kt`, create the composable in `screens/`, add a branch in `App.kt` |
| Visual/alignment conventions | [STYLE_GUIDE.md](./STYLE_GUIDE.md) |

---

## 7. Swapping in a Real Backend Later

Because screens only talk to `AppStateHolder`, and `AppStateHolder` only talks to `CashBalancerApi`:

1. Create a new class implementing `CashBalancerApi` (for example using Ktor against `../api-spec/openapi.yaml`).
2. Pass it into `AppStateHolder(api = RealCashBalancerApi())` in `App.kt` (or via dependency injection).
3. Keep `MockCashBalancerApi` for previews, tests, and offline UI snapshots.

No screen files need to change.

For the full migration checklist against the WIP Spring Boot backend in `../backend/`, see [BACKEND_INTEGRATION.md](./BACKEND_INTEGRATION.md).
