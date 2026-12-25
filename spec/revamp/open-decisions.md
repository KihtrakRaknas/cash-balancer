# Open decisions

These were not resolved in discussion and must not be silently treated as final requirements.

### Receipt and accounting
- Who can be listed as a participant (existing group members, phone contacts, registered users, anonymous invitees, or manually entered guests)?
- Who paid the receipt? Single payer versus multiple payers; may the payer also be a participant? Is the creator necessarily the payer?
- How does the receipt's current expense allocation affect the existing group debt ledger (replace prior contribution, derived ledger, immutable adjustment events)? How do guests without a full account appear in balances?
- If a receipt is edited after someone marks it reviewed, does their review reset automatically, and under what conditions?
- May anyone assign or remove someone else's items, change a participant list, edit totals, delete items or delete a receipt? What restrictions apply to the creator and guest?
- Can a resolved receipt be reopened? Should changes be recorded and notified, and can a participant dispute a claim?
- When an item is deleted, how do we reconcile original scanned total versus revised expense total, including OCR duplicates and genuine removed purchases?
- Do quantity-based, unequal amount/percentage or weighted item splits belong in v1? Current agreed default is equal among selected assignees.
- Exact minor-unit rounding tie-break and allocation of item-specific discounts, taxes, fees, tips, refunds, and zero or negative subtotals.
- Whether to use wording “confirmed/unconfirmed” or “resolved/unresolved” in the actual UI.

### Sharing and identity
- Matching invitations to listed participants, claim authorization, link expiry/revocation, and preventing duplicate/spurious guest identities.
- Verify App Clip SMS support. Choose phone-free full-app sign-in, linking to an existing verified identity, phone number recovery and web sign-in.
- Which receipt information is visible to guests, including participants' personal details and any original images.
- Android/web support and link hosting design.

### App-wide revamp
- Existing feature-by-feature keep/improve/remove decisions, beyond the new receipt functionality.
- Navigation, visual design, accessibility, branding, target platforms and minimum OS versions.
- Backend runtime versions, hosting, authentication provider, data model, API contracts, security rules, migration of existing data, rollout and cost estimates.
- Test plan and implementation milestones; none of the audited behavior is yet runtime-verified.

[Back to revamp index](README.md)
