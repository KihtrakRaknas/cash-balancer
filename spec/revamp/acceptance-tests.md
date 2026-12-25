# Acceptance scenarios for agreed behavior

| ID | Scenario | Expected result |
|---|---|---|
| AT-01 | Scan a receipt on a supported device | Extraction runs locally; user can correct fields and items. |
| AT-02 | Create receipt without listing participants | Cannot complete creation until participants are specified. |
| AT-03 | Assign a $12 item to two participants | Each receives a $6 item contribution. |
| AT-04 | Leave a $60 item unassigned with three unreviewed participants | Each is provisionally allocated $20. |
| AT-05 | One of those participants marks reviewed | Other two provisionally receive $30 each; reviewed participant receives $0 for that item. |
| AT-06 | All three mark reviewed but the item remains unassigned | Each is provisionally allocated $20; receipt remains unresolved. |
| AT-07 | Explicitly assign last unassigned item before everyone reviews | Receipt becomes resolved automatically. |
| AT-08 | All participants review but remaining item is explicitly assigned later | Receipt becomes resolved upon saving that assignment. |
| AT-09 | Last unassigned item is deleted | Receipt becomes resolved, provided remaining data passes whatever financial reconciliation rules are approved. |
| AT-10 | Split a receipt with tax, tip and discounts | Allocate proportionally and ensure rounded participant totals equal the receipt total. |
| AT-11 | Share receipt with someone without a Cash Balancer account/app | Include the placeholder in a transaction before acceptance. Verify a phone number and accept in the App Clip. The user UUID replaces the placeholder UUID. After clearing local data, sign in again and see the same balance without creating a second participant. |
| AT-12 | Save partial assignments and return later | Explicit assignments and review states persist and provisional shares are calculated from saved data. |
| AT-13 | Ignore or reject an invitation | The placeholder retains its assignments and balance. |
| AT-14 | Remove a placeholder from a group | Block removal with a nonzero balance. At zero, remove it from the member list. Past transactions still reference the same UUID and display the same name. |

AT-01's precise OCR/model fallback coverage and AT-11's exact launch behavior need technical design and device verification.

Related: [Receipt creation](receipts.md) · [Allocation and resolution](allocation.md) · [Collaboration](collaboration.md) · [Sharing](sharing.md) · [Back to revamp index](README.md)
