# Cash Balancer — Readability & UI Style Guide

Conventions and lessons distilled from building and refining the Kotlin Multiplatform app under `app/`. Follow these whenever you add a screen, extract a component, or edit existing UI.

---

## 1. File Organization & Code Structure

- **Keep files focused (aim for ~200–700 lines).** Split large files by feature or responsibility before they turn into grab-bags. Previous splits to use as a model:
  - `components/CommonComponents.kt` → `ReceiptSurfaceComponents.kt`, `AvatarAndArtworkComponents.kt`, `FormAndActionComponents.kt`, `NavigationAndSheetComponents.kt`
  - `screens/GroupSummaryScreens.kt` → `GroupSummaryScreen.kt`, `AddExpenseSheet.kt`, `SettleUpAndHistorySheets.kt`
  - `screens/ReceiptFlowScreens.kt` → `ReceiptExtractionScreen.kt`, `ReceiptPeopleScreens.kt`, `ReceiptAssignAndConfirmScreens.kt`
- **Group private helpers near the screen that uses them.** Promote a helper to `components/` only once it is shared by two or more files (or represents a core design-system primitive).
- **Prefer named `data class` types over positional `Pair`/`Triple`** whenever fields carry domain meaning. Example: `BalanceSummary(owedToYouMinor, youOweMinor, currency)` replaced `Triple<Long, Long, String>`, and `SettleUpPrefill` bundles sheet prefill inputs.
- **Keep code easy for Kotlin newcomers to scan:**
  - Use named arguments on calls with more than 2–3 parameters or boolean flags.
  - Give optional parameters sensible defaults (for example `selectedCurrency: String = SupportedCurrency.USD.code`).
  - Use early returns (`val group = state.groupById(groupId) ?: return`) instead of deeply nested `if (x != null)` blocks.
  - Keep pure calculations in `math/` (`AllocationEngine.kt`) rather than inline inside `@Composable` functions.

---

## 2. State & Backend Boundaries

- **Screens never talk to `api` directly.** `AppStateHolder` holds `private val api: CashBalancerApi = MockCashBalancerApi()`. Every read/write goes through a method on `AppStateHolder`.
- **Always call `bump()` after mutating backend state.** Compose observes the `revision` counter so derived views (`profile`, `activeGroups()`, `transactionsForGroup(...)`, etc.) refresh reliably. Missing a `bump()` causes silent stale UI (we previously hit this on phone linking and invitation revocation).
- **Multi-step workflows belong in `AppStateHolder`.** Example: committing a receipt draft lives in `AppStateHolder.commitReceiptDraft()` rather than inside a screen button's `onClick`.
- **Keep domain math in integer minor units (`Long`).** Never use `Double` or `Float` for money totals, splits, or balances. Format and parse through `AllocationEngine`.

---

## 3. Reuse Shared Components First

Before building new UI, check `composeApp/src/commonMain/kotlin/com/cashbalancer/app/components/`:

| File | Key Components | When to use |
| --- | --- | --- |
| `ReceiptSurfaceComponents.kt` | `MintScreenContainer`, `CreamCard`, `SerratedReceiptCard`, `SerratedReceiptShape`, `DashedDivider`, `ZigzagPerforationDivider` | Screen backdrops, receipt cards, dashed/zigzag separators |
| `AvatarAndArtworkComponents.kt` | `BalanceScaleLogo`, `GroupArtworkAvatar`, `GroupArtworkPickerRow`, `StatusPill` (`PillTone`), `PersonAvatar`, `AvatarStack`, `AvatarColorSwatchRow` | Brand mark, group scenes & theme picker, status badges, member avatars & color swatches |
| `FormAndActionComponents.kt` | `CBTextField`, `CBCurrencyField`, `ActionChevronLink`, `InlineReviewedLabel`, `PrimaryButton`, `SecondaryOutlineButton`, `DangerOutlineButton`, `BottomDock`, `InfoBanner`, `SegmentedControl`, `LiquidGlassPill`, `AmountSummaryRow` | Form fields, CTAs, bottom bars, pill links, summary rows |
| `NavigationAndSheetComponents.kt` | `PillBackButton`, `CircleIconButton`, `BottomSheetOverlay`, `SheetHeader`, `StepHeaderBar`, `CenteredNavBar`, `ScreenTitleHeader` | Navigation chrome, headers, modal bottom sheets |
| `CurrencyPicker.kt` | `CurrencyPicker` (`CurrencyPickerStyle.PILL` / `FIELD`) | **Everywhere** a user picks a currency |
| `SplitBuilderComponents.kt` | `PaidBySelectorRow`, `FullBillModeSelector`, `FullBillModeChip`, `FullBillParticipantSharesList`, `ItemAssignmentCard` | Shared `Expense` and `Receipt` split builders (including 1-tap `Everyone` item split) |
| `TransactionRowComponents.kt` | `TransactionSummaryRow` | Shared expense & settlement rows across Dashboard, Activity Feed, and Group Summary |
| `ReceiptPrinterMotion.kt` | `ReceiptPrinterController`, `rememberReceiptPrinterController`, `commitAndRipReceipt`, `ReceiptPrinterSlotBar`, `ReceiptPrinterSlotMouthOverlay` | Thermal printer feed & tear-off animations |

### Specific Reuse Rules
- **Currency selection:** Always use `CurrencyPicker` (defaults to `USD`). Never list all currencies inline or create a one-off currency dropdown.
- **Headers & navigation bars:** Reuse `SheetHeader`, `StepHeaderBar`, `CenteredNavBar`, and `ScreenTitleHeader` instead of hand-coding header `Row`s per screen.
- **Money summary lines:** Reuse `AmountSummaryRow` for tax, tip, and discount lines inside receipt cards.
- **Back buttons:** Use `PillBackButton` on cream/mint screens so back navigation stays clean and consistent.

---

## 4. Colors & Typography

All tokens live in `theme/CashBalancerTheme.kt` and align with `../spec/branding/palette.json`:

- **Core palette (`CBColors`):**
  - `Canvas` (`#FDFBF6`) — warm ivory receipt paper
  - `Ink` (`#061D13`) — primary deep forest text
  - `Action` (`#016B3F`) / `OnAction` (`#FFFFFF`) — primary emerald CTA
  - `MintTop` (`#D9F7E6`) → `MintBottom` (`#CEF3DD`) — screen backdrop gradient
  - `Field` (`#FDFDFE`) — text input fill
  - `Gold` (`#EF9C24`) / `Amber*` — warnings, unresolved states, review prompts
  - `Red` / `RedBg` — money you owe, destructive actions
- **Fonts:**
  - Use `MonoFamily` (currently mapped to `FontFamily.Default`, clean sans-serif) for prices and balances so `0` never renders with a slashed zero.
  - Reserve `ReceiptMonoFamily` (`FontFamily.Monospace`) strictly for raw OCR thermal receipt lines and share/invite URLs.

---

## 5. Layout, Alignment & Icon Rules

These come directly from the global UI alignment audit:

- **Center avatar initials tightly:** In `PersonAvatar`, keep `lineHeight == fontSize`, `maxLines = 1`, `softWrap = false`, and `textAlign = TextAlign.Center`.
- **Keep `AvatarStack` initials unclipped:** Use the shared `0.80f` stride with `fontScale = 0.28f` so two-letter initials (`BM`, `JJ`, `MJ`, `SH`) never get clipped by neighboring circles. On dense rows (like `DashboardScreen`), use a compact `28.dp` stack and `6.dp` gap so group names don't truncate prematurely.
- **Center `StatusPill` vertically:** Wrap pill text in `Box(contentAlignment = Alignment.Center)` with `heightIn(min = 22.dp)`, `lineHeight = 12.sp`, `maxLines = 1`, and `softWrap = false`.
- **Align icons beside text with fixed icon slots:** Inside pills like `LiquidGlassPill`, wrap the `Icon` in a fixed `Box(Modifier.size(20.dp), contentAlignment = Alignment.Center)` so different Material icons sit at the same optical center and spacing.
- **Keep nav titles dead-center:** Use `CenteredNavBar` on settings/detail headers (`Members`, `Edit group`, etc.) so unequal left/right buttons never push the title off-center.
- **Avoid orphan word wraps:** Give compact labels, buttons, tabs, and pills `maxLines = 1` and `softWrap = false`, and size icons optically next to text (e.g., `Even` / `Ratio` / `Amount` chips).
- **Use Liquid Glass for floating action pills:** `LiquidGlassPill` gives the translucent iOS-native look for the expandable `+ Add` control on group screens.

---

## 6. Copy & UX Clarity

- **Use plain user language — never spec jargon.** Remove internal terms like `"reconciled"` from visible UI.
- **Frame copy around the user's goal, not the database model:**
  - Prefer *"Who's splitting this?"* over *"Create a group"* during the receipt flow.
  - Explain what the app is and what the user should do next on key entry/review screens (Dashboard, Needs Review).
- **Make editable items obviously editable in place.** Show edit affordances (e.g., pencil icons) directly on editable rows instead of relying only on a caption like *"tap any row to edit"*.
- **Keep receipt summaries uncluttered:**
  - Group **Sales Tax** and **Tip** in the same summary section.
  - Do not add preset tip pill clutter or redundant *"math checks out"* banners.
  - Don't force early payer choices onto screens where changing payer creates confusion later in the flow.

---

## 7. Receipt Printer Animation Rules

All onboarding printer motion lives in `components/ReceiptPrinterMotion.kt`:

- **Reuse `ReceiptPrinterController` and `commitAndRipReceipt(...)`** — never create parallel animation state inside a screen.
- **Forward printing:** Use `ThermalPaperFeedEasing` (`CubicBezierEasing(0.42f, 0.04f, 0.62f, 0.88f)` with 5 subtle stepper micro-pulses) so the paper starts slowly, accelerates modestly, and stays deliberately readable, paired with the sweeping print head and click-stop settle.
- **Rip-out (4-beat sequence):**
  1. Detach lift + emerald dashed cutter flash
  2. Brief hold
  3. Diagonal pull-away (`PaperTearFlightEasing`, slow-to-faster)
  4. Optional printer slot exit (`exitSlot = true` when finishing onboarding, `exitSlot = false` on Back so the slot stays anchored and the previous screen reprints fresh)
- **Prevent 1-frame flashes when changing steps:** On Back/transition, snap all `Animatable` values back to their starting state *before* updating `activeKey` (via `onPrepared`), and guard `graphicsLayer` offsets while `isTransitioningStep` is true.

---

## 8. Verification & Git Hygiene

- **Run tests and snapshots after UI or logic changes:**
  ```bash
  cd app
  ./gradlew :composeApp:desktopTest
  ```
  `LiveScreenSnapshotTest` renders offscreen PNG snapshots of key screens so you can inspect alignment, truncation, and spacing directly.
- **Keep generated files out of git:** `app/.gitignore` ignores `.gradle/`, `.kotlin/`, `build/`, `**/build/`, `local.properties`, and compiled artifacts while keeping `gradle/wrapper/gradle-wrapper.jar`. Do not force-add build outputs.
- **Keep mock data clean:** `data/MockRepository.kt` is intentionally self-contained so it can be replaced later without touching screens; avoid scattering mock fixtures into UI files.
