# Dashboard

## Content

The dashboard sits on the same pale mint background with a bold **Dashboard** heading on the left and a **Settings** gear button on the right. Warm cream receipt-style cards display the user's state, and a full-width **Scan Receipt** button stays pinned at the bottom.

- **Overall balance card:** Shows the user's net balance with an explicit sign and label (e.g., `+$46.00 owed to you`, `$0.00 All settled`) alongside an `Owed` / `You owe` breakdown separated by a dashed divider.
- **Needs Attention / Recent Activity:**
  - When open/unresolved receipts exist, a serrated-top **Needs Attention** receipt card highlights the top item with an **Unresolved** pill, payer/total summary, separate review progress (e.g., `1/3 reviewed`), and a **Review** link.
  - When nothing needs attention, this slot automatically switches to a **Recent Activity** card showing the latest entries across all groups.
  - Either way, a **See all ›** button sits in the section header and opens the full [Activity Feed](../activity-feed/README.md), which contains both sections.
- **Groups:** Lists active groups in a single cream card separated by dashed dividers, showing overlapping avatars, group name, member/transaction metadata, and explicit signed balances (`+$51.00 owed to you`, `$0.00 settled`, `−$5.00 you owe`), with **+ New Group** in the section header.
  - **Pending invitations (when present):** Appears as a subtle tinted band pinned at the top of the Groups card with **Ignore** and **Join** actions. Hidden when there are no pending invitations.
- **Empty state (no groups):** When the user has no groups yet, a serrated-top receipt card shows **No groups yet**, a short prompt explaining they can create a group or scan a receipt right away, and an outlined **+ Create a group** button. The **Needs Attention / Recent Activity** section and **See all ›** link stay hidden until at least one entry exists.

## Actions leading here

- Completing **Verify** on [Verify your number](../phone-verification/README.md) for an existing account opens the dashboard.
- Completing **Continue** on [Registration](../registration/README.md) for a new account opens the dashboard (empty state if no groups or receipts exist yet).
- Returning from a group summary, receipt flow, or settings returns to the dashboard.

## Where each action leads

- **Settings** (gear icon) opens the settings screen.
- **Review** on a Needs Attention receipt card opens that receipt's summary screen.
- **See all ›** opens the full [Activity Feed](../activity-feed/README.md) containing both Needs Attention and Recent Activity.
- **+ New Group** / **+ Create a group** opens the create group modal.
- Tapping a **Group** row opens that group's summary screen.
- **Scan Receipt** starts on-device receipt capture. If the user has no groups yet, the post-scan flow prompts them to create a group before assigning items.
