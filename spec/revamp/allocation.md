# Provisional allocation and receipt resolution

### Data concepts

- **Participant:** a person listed on the receipt by its creator.
- **Explicitly assigned item:** an item with one or more selected participant assignees.
- **Unassigned item:** an item with no explicit assignees. It receives a provisional allocation, but remains unresolved.
- **Reviewed participant:** a participant who has indicated they have reviewed the receipt.
- **Unreviewed participant:** a participant who has not yet indicated review.
- **Resolved receipt:** every remaining item is explicitly assigned. A deleted item no longer counts toward resolution, subject to the receipt's financial reconciliation rules.
- **Unresolved receipt:** one or more remaining items are unassigned, even if all participants have reviewed.

### Confirmed allocation rules

**ALLOC-01.** For an explicitly assigned item, split its price equally across its explicit assignees, independent of participant review status.

**ALLOC-02.** For an unassigned item, split its price equally among all currently unreviewed receipt participants.

**ALLOC-03.** If all receipt participants have reviewed and an unassigned item remains, provisionally split it equally among **all** receipt participants.

**ALLOC-04.** Provisional allocations are included in the receipt's calculated shares; they are not equivalent to explicit item assignments. Review status changes can move provisional liability between participants. The full receipt total is accounted for.

**ALLOC-05.** Recalculate the item allocations and proportional tax/tip/discount shares whenever assignments or review status change. The proposed interpretation is that these shares contribute to current balances after a successful save; the exact transaction-ledger integration is still to be specified. Do not require a separate global confirmation before recalculating.

**ALLOC-06.** Receipt resolution is independent of the number of reviewed participants. Reviewing every participant does not resolve an unassigned item. The receipt is resolved only when all remaining items are explicitly assigned (or the unresolved items have been deleted). Conversely, all items explicitly assigned is sufficient for resolution even when some participants have not marked their review complete.

### Worked example

Alice, Bob and Carol are the three listed participants. Alice paid. There are no taxes, tips or discounts in this example. The receipt has a \$30 item assigned to Alice, and an unassigned \$60 item.

| State | Alice share | Bob share | Carol share | Receipt status |
|---|---:|---:|---:|---|
| Nobody has reviewed | $50 | $20 | $20 | Unresolved |
| Alice marks reviewed | $30 | $30 | $30 | Unresolved |
| Bob marks reviewed as well | $30 | $0 | $60 | Unresolved |
| Carol marks reviewed; item still unassigned | $50 | $20 | $20 | Unresolved |
| Bob and Carol explicitly claim the $60 item | $30 | $30 | $30 | Resolved |

If the \$90 bill has a \$9 additional shared tax, the last row becomes \$33 for each participant, assuming the same proportional allocation for the tax. The rounding procedure must guarantee the total is exactly \$99.

Example illustrates shares of expense, not net debt balances. To convert a share into debt, the app must account for who actually paid, and avoid counting a receipt twice.

Related: [Receipt creation](receipts.md) · [Participant review](collaboration.md) · [Acceptance tests](acceptance-tests.md) · [Back to revamp index](README.md)
