# Group summary

## Content

Displays a single group's net balance, member breakdown, and unified activity list (both itemized receipts and simple IOU/request transactions) on the pale mint background with cream receipt cards.

- **Owed to you (`01`) / You owe (`02`):** Top bar shows a pill chevron **Dashboard** back button and a **Delete group** trash icon (guarded by zero-balance check). The serrated-top receipt card shows the explicit signed net balance (`+$51.00 owed to you` or `−$5.00 you owe`) and each member's balance. The **Activity** card mixes itemized receipts (with **Unresolved / Resolved** pill and review count) and simple IOUs/requests (with a subtle decline `×` control on eligible requests).
- **Floating Add pill (`03`):** A bottom-right **Liquid Glass** tinted emerald **+ Add** pill stays pinned above the home indicator (native SwiftUI `glassEffect` on iOS 26+, with translucent fallback on older OS / Material 3). Tapping it softly blurs the background and expands into two frosted Liquid Glass pill choices: **Scan Receipt** and **Add Transaction**, with a translucent glass `×` close button.
- **Add Transaction sheet (`04`):** A cream bottom sheet replacing the legacy modal with a clean **I Owe / Request** segmented toggle, integer-cent **Amount** field, **Recipient** picker (no raw phone number clutter), optional **Note**, and **Send IOU** / **Send Request** CTA.

## Actions leading here

- Tapping a group row on [Dashboard](../dashboard/README.md) opens **Group summary** (`01` or `02`).
- Tapping **Done** on [Receipt summary](../receipt-flow/README.md) returns to the group or Dashboard.

## Where each action leads

- **Dashboard** returns to [Dashboard](../dashboard/README.md).
- **Trash icon** checks for zero balances and prompts delete confirmation (or explains why the group cannot be deleted).
- Tapping a **Receipt** row opens [Receipt summary](../receipt-flow/README.md).
- **+ Add → Scan Receipt** starts the [Post-scan receipt flow](../receipt-flow/README.md) pre-bound to this group.
- **+ Add → Add Transaction** opens the **Add Transaction** sheet (`04`).
- **Send IOU / Request** saves via an idempotent transactional write and updates the group summary.
