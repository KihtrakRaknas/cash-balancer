# Cash Balancer — Kotlin Multiplatform App

Interactive **Kotlin Multiplatform + Compose Multiplatform** frontend matching both the screen specifications in `../spec/screens/`, the branding palette in `../spec/branding/palette.json`, and the OpenAPI v0.2.0 contract in `../api-spec/openapi.yaml`, with hardware and network services (on-device camera/OCR, SMS verification, contacts, clipboard/share links, and exchange-rate lookups) backed by an in-memory implementation.

## Targets
- **Desktop (`jvm("desktop")`):** Enabled by default for instant preview in a `398×844` phone-sized window, plus headless Skia screenshot verification tests.
- **iOS (`iosX64`, `iosArm64`, `iosSimulatorArm64`):** Static framework `ComposeApp` with SwiftUI wrapper under `iosApp/`.
- **Android (`androidTarget`):** Toggle on with `-PenableAndroid=true`.

## Running
```bash
cd app

# Launch the interactive Desktop app
./gradlew :composeApp:run

# Run domain/OpenAPI acceptance tests and render offscreen UI snapshots
./gradlew :composeApp:desktopTest
```

## Architecture
- `theme/CashBalancerTheme.kt` — Official `palette.json` tokens (`#FDFBF6` ivory receipt paper, `#061D13` ink, `#016B3F` action emerald, `#FDFDFE` input fields, `#077246` logo, `#EF9C24` gold) and clean sans-serif/monospace typography.
- `model/Models.kt` — UUID-keyed OpenAPI v0.2.0 domain types (`Profile`, `Participant`, `Group`, `GroupSettings`, `Balance`, `PaymentObligation`, `Invitation`, `GroupInvitation`, `Transaction.Expense` across `NONE`/`INFORMATIONAL`/`ALLOCATED` modes, `Transaction.Settlement`, `ActivityRecord`, `ExchangeRate`) using `Long` integer minor units and ISO 4217 currencies.
- `math/AllocationEngine.kt` — Multi-currency integer minor-unit formatting/parsing, provisional item & proportional adjustment allocation (`ALLOC-01..06`, `REC-06`), fair odd-cent rotation across group transactions (`H34, H46–H48`), and pairwise vs. simplified payment obligations.
- `data/MockRepository.kt` — `MockCashBalancerApi` implementing phone & phone-free onboarding, profile/username uniqueness, account deletion (`Deleted User` placeholder retention), group archiving & auto-unarchive on nonzero balance, placeholder members & invitation replacement, ETag concurrency, one-way review & edit-reset rules, append-only group activity history, exchange rates, and realistic on-device receipt samples.
- `components/CommonComponents.kt` — Seamless custom `SerratedReceiptShape`, `ZigzagPerforationDivider`, vector `BalanceScaleLogo` and `GroupArtworkAvatar` scenes, native-styled `CBTextField` / `CBCurrencyField`, and translucent `LiquidGlassPill`.
- `screens/` — Continuous receipt-printer strip onboarding (`Welcome` → `Verify your number` → `Set up your profile`), `Dashboard` (populated, pending invitations, archived groups switcher, and 0-groups empty state), 50/50 `Activity Feed`, `Group Summary` (`Expense` & `Settle Up` sheet, history sheet, Liquid Glass `+ Add` menu), `Group Settings` (`Edit group`, `Members` with placeholder management, `Simplify payments`, `Archive`), `Receipt Capture & Processing`, 3-step `Receipt Flow` (`By Item` and `Full Bill` `Even`/`Ratio`/`Amount`, animated checkmark confirmation), reopened `Transaction Detail`, and `Settings`.
