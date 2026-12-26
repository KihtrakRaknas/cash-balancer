# Post-scan receipt flow

Every receipt belongs to a group (no ad hoc standalone receipts). Users with no groups create one inline after reviewing the scanned items.

## Content

1. **Review Extraction (`01` / `R02`):** Displays the receipt-style extracted items, prices, sales tax, tip (`+ $0.00`), and calculated total. Each editable row shows a subtle pencil icon and inset amount field so editability is obvious without relying on helper text. Flagged rows expand to show a cropped snippet of the original receipt line. A top-right **Reconciled** pill indicates the math checks out.
2. **Add People / Choose Group (`02`, `02b` / `R03`):**
   - **0 groups (`02`):** Opens directly into **Who's splitting this?** — framed around adding everyone on the bill (with an optional split name pre-filled from the merchant), contact/guest entry, and a quiet note that they'll be saved as a group for future splits.
   - **1+ groups (`02b`):** Shows a picker of existing groups plus **+ Add new people instead** (allowing the creator to leave out anyone who wasn't on this bill per `REC-03`).
3. **Assign Items / Full Bill (`03`, `03b` / `R04`):** A segmented toggle switches between **By Item** and **Full Bill** without discarding partial picks until save.
   - **By Item (`03`):** Each item card shows tappable participant chips for equal splitting and a delete icon (`AT-09`). Unassigned items remain clearly marked as provisional. Saving partial assignments is allowed (`REC-05`).
   - **Full Bill (`03b`):** Collapses items into one receipt total card (*Items + Tax + Tip*) with three split modes: **Even** (equal shares), **Ratio** (weighted shares/parts), and **Amount** (exact dollar inputs totaling the bill). Saves straight as **Resolved** (`ALLOC-06`) with deterministic cent rounding (`REC-06`).
4. **Confirmation & Receipt Summary (`04` / `R05`):** Displays a centered emerald **checkmark badge**, **All set!** headline, and balance summary (*Saved to [Group] · +$66.00 owed to you*). The receipt card below shows the **Unresolved / Resolved** pill, per-person shares distinguishing explicit vs. provisional amounts, review progress (e.g., `1/3 reviewed`), and an **Edit** pill, above **Done** and **Share Link** actions.
   - **Checkmark animation:** Plays once when arriving after saving a split — the emerald circle scales in briefly (subtle spring) while the white checkmark stroke draws from left to right (~350–450 ms total), paired with a light success haptic on supported devices. Respects OS **Reduce Motion** by rendering the final checkmark immediately without animation. Do not replay the animation when returning later from the Dashboard.

## Actions leading here

- **Scan Receipt** on [Dashboard](../dashboard/README.md) (or inside a group summary) opens capture and leads into **Review Extraction (`01`)**.
- Tapping a **Needs Attention** receipt card on [Dashboard](../dashboard/README.md) opens **Receipt Summary (`04`)** directly.

## Where each action leads

- **Next: Choose Group** on `01` opens `02` (0 groups) or `02b` (1+ groups).
- **Next: Assign Items** on `02` / `02b` opens `03`.
- **Save to [Group]** on `03` saves the receipt under that group's balance and opens `04` (triggering the checkmark animation).
- **Edit** on `04` returns to `03`.
- **Done** on `04` returns to the Dashboard or group summary.
- **Share Link** on `04` opens the share sheet (App Clip on iOS, web fallback on Android/desktop).
