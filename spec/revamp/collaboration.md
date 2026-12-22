# Receipt collaboration and review

**COLLAB-01.** The receipt creator can assign some items and leave others unassigned.

**COLLAB-02.** Other participants can open a saved receipt and assign/claim items after it is created. Editing is asynchronous; simultaneous interactive presence is not required.

**COLLAB-03.** Each participant can indicate they have reviewed the receipt. Review state and overall resolution must be shown separately, including who has not reviewed and which items remain provisional.

**COLLAB-04.** The UI must clearly distinguish an explicit assignment from the provisional fallback, so a participant can understand why an unclaimed item's cost appears in their share.

**Proposed safety requirements, not yet explicitly approved:** prevent stale or conflicting saves from silently discarding another participant's changes; recalculate from the persisted receipt state; ensure one logical save cannot apply debt changes twice. Show participants the revised allocations after edits.

Related: [Allocation and resolution](allocation.md) · [Guest participation](sharing.md) · [Back to revamp index](README.md)
