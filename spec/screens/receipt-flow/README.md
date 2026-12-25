# Post-scan receipt flow

Every receipt belongs to a group (no ad hoc standalone receipts). Users with no groups create one inline after reviewing the scanned items.

## Content

1. **Review Extraction (`R02`):** Displays the receipt-style extracted items, prices, tax, and reconciled total. Flagged rows expand to show an inline zoomed crop of the original line. Includes quick tip chips (`$0`, `18%`, `20%`, `Custom`).
2. **Add People / Choose Group (`R03`):**
   - **0 groups:** Opens directly into **Who's splitting this?** — framed around adding everyone on the bill (with an optional split name pre-filled from the merchant), contact/guest entry, and a quiet note that they'll be saved as a group for future splits.
   - **1+ groups:** Shows a picker of existing groups plus **+ New Group** (allowing the creator to uncheck members who were not on this receipt per `REC-03`).
3. **Assign Items (`R04`):** Each item card shows tappable participant chips for equal splitting. Unassigned items remain clearly marked as provisional. Saving partial assignments is allowed (`REC-05`).
4. **Receipt Summary (`R05`):** Displays the receipt total, group name, **Unresolved / Resolved** pill, separate review progress (e.g., `1/3 reviewed`), per-person shares distinguishing explicit vs. provisional amounts, and **View Group** / **Share Link** actions.

## Actions leading here

- **Scan Receipt** on [Dashboard](../dashboard/README.md) (or inside a group summary) opens capture and leads into **Review Extraction (`R02`)**.
- Tapping a **Needs Attention** receipt card on [Dashboard](../dashboard/README.md) opens **Receipt Summary (`R05`)** directly.

## Where each action leads

- **Next: Choose Group** on `R02` opens `R03`.
- **Create Group & Assign** (or selecting an existing group) on `R03` opens `R04`.
- **Save to [Group]** on `R04` saves the receipt under that group's balance and opens `R05`.
- **Edit** on `R05` returns to `R04`.
- **View Group** on `R05` opens the group summary.
- **Share Link** on `R05` opens the share sheet (App Clip on iOS, web fallback on Android/desktop).
