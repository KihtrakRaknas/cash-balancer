# Receipt detail & editing

## Content

- **Reopened receipt detail — Waiting state (`01`):** Shown when reopening an already-saved receipt you’ve already reviewed (no **All set!** checkmark animation). Back button returns to the actual source screen (**Dashboard**, **Activity**, or **Group**), uses consistent **You paid** wording when you’re the payer, and adds a 1-line next-step callout (*“1 item unclaimed. Share the link so Bob & Jordan can claim it, or tap Assign to pick for them.”*). Unclaimed items show who currently holds the temporary split and an **Assign** pill. **Current Shares** shows each person’s breakdown, review state (`Reviewed ✓` / `Pending`), and `owes you` tag, with **Edit Items** and **Remind & Share** pinned in the bottom dock.
- **Receipt detail — Needs your review (`01b`):** Participant view when the caller has not reviewed yet. Displays an amber action-needed banner, **Claim** pills on items, **Your share / You owe** headline in **Current Shares**, and **Mark Reviewed** as the primary bottom-dock button.
- **Share receipt sheet (`02`):** Displays a receipt-scoped link, QR code, **Copy Link**, and **iMessage** share action. Guests view and claim items on the web without an account; access is strictly scoped to this one receipt (`SHARE-01..03`).
- **Edit item sheet (`03`):** Opened by tapping a row on [Review Extraction](../receipt-flow/README.md). Shows the cropped thermal-paper snippet, editable name and price, **Unroll qty** helper, and **Delete** action (`AT-09`).

## Actions leading here

- Tapping a receipt on [Dashboard](../dashboard/README.md), [Activity Feed](../activity-feed/README.md), or [Group summary](../group-summary/README.md) opens `01`.
- **Share Link** on `01` or [Confirmation](../receipt-flow/README.md) opens `02`.
- Tapping any item row on [Review Extraction](../receipt-flow/README.md) opens `03`.

## Where each action leads

- **Edit Items** on `01` opens [Assign items](../receipt-flow/README.md).
- **Share Link** on `01` opens `02`.
