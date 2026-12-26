# Receipt detail & editing

## Content

- **Reopened receipt detail (`01`):** Shown when reopening an already-saved receipt (no **All set!** checkmark animation). Displays the **Unresolved / Resolved** pill, item-by-item claim list, proportional tax/tip, per-person owed summary, **Mark as reviewed** toggle, **Edit Items**, and **Share Link**.
- **Share receipt sheet (`02`):** Displays a receipt-scoped link, QR code, **Copy Link**, and **iMessage** share action. Guests view and claim items on the web without an account; access is strictly scoped to this one receipt (`SHARE-01..03`).
- **Edit item sheet (`03`):** Opened by tapping a row on [Review Extraction](../receipt-flow/README.md). Shows the cropped thermal-paper snippet, editable name and price, **Unroll qty** helper, and **Delete** action (`AT-09`).

## Actions leading here

- Tapping a receipt on [Dashboard](../dashboard/README.md), [Activity Feed](../activity-feed/README.md), or [Group summary](../group-summary/README.md) opens `01`.
- **Share Link** on `01` or [Confirmation](../receipt-flow/README.md) opens `02`.
- Tapping any item row on [Review Extraction](../receipt-flow/README.md) opens `03`.

## Where each action leads

- **Edit Items** on `01` opens [Assign items](../receipt-flow/README.md).
- **Share Link** on `01` opens `02`.
