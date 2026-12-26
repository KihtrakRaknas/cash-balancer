# Group summary

## Content

Displays a single group's net balance, member breakdown, and unified activity list (both itemized receipts and simple IOU/request transactions) on the pale mint background with cream receipt cards.

- **Owed to you (`01`) / You owe (`02`):** Top bar shows a pill chevron **Dashboard** back button and a **Delete group** trash icon (guarded by zero-balance check). The serrated-top receipt card shows the explicit signed net balance (`+$51.00 owed to you` or `−$5.00 you owe`) and each member's balance. The **Activity** card mixes itemized receipts (with **Unresolved / Resolved** pill and review count) and simple IOUs/requests (with a subtle decline `×` control on eligible requests).
- **Floating Add pill (`03`):** A bottom-right **Liquid Glass** tinted emerald **+ Add** pill stays pinned above the home indicator (native SwiftUI `glassEffect` on iOS 26+, with translucent fallback on older OS / Material 3). Tapping it softly blurs the background and expands into three frosted Liquid Glass pill choices: **Scan Receipt**, **Add Expense**, and **Settle Up**, with a translucent glass `×` close button.
- **Add Expense sheet (`04` Full Bill, `05` By Item):** A cream bottom sheet reusing the receipt flow's **`Full Bill | By Item`** segmented tabs and **`Paid by · You ▾`** dock directly above **Save Expense**:
  - **Full Bill (`04`):** Integer minor-unit **Amount** field with currency selector pill (e.g., `USD`), **What was it for?** field, and reused **Even / Ratio / Amount** split modes with live per-person shares.
  - **By Item (`05`):** Manual line items with tappable member chips, unclaimed warning border, **+ Add item**, and an editable **Tax / Tip · Total** bar.
- **Settle Up sheet (`06`):** Dedicated payment recording sheet with **Amount** (`USD`), **Who paid?**, **Paid to**, **Payment method** (`Venmo`, `Zelle`, `Cash`, `PayPal`), live balance-impact preview, and **Record Payment** CTA.

## Actions leading here

- Tapping a group row on [Dashboard](../dashboard/README.md) opens **Group summary** (`01` or `02`).
- Tapping **Done** on [Receipt summary](../receipt-flow/README.md) returns to the group or Dashboard.

## Where each action leads

- **Dashboard** returns to [Dashboard](../dashboard/README.md).
- **Trash icon** checks for zero balances and prompts delete confirmation (or explains why the group cannot be deleted).
- Tapping a **Receipt** row opens [Receipt summary](../receipt-flow/README.md).
- **+ Add → Scan Receipt** starts the [Post-scan receipt flow](../receipt-flow/README.md) pre-bound to this group.
- **+ Add → Add Expense** opens the **Add Expense** sheet (`04` / `05`).
- **+ Add → Settle Up** opens the **Settle Up** sheet (`06`).
- **Save Expense / Record Payment** saves via an idempotent transactional write and updates the group summary.
