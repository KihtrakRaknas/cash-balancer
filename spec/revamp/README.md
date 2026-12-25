# Cash Balancer 2.0 — Revamp specification

**Status:** Working draft v0.1 — product decisions discussed through December 22, 2026. Not yet a complete implementation specification.

## Scope and goals

Cash Balancer 2.0 is a revamp of the existing group debt-tracking application. The current-state audit is maintained separately in [current-state/README.md](../current-state/README.md). The three existing components (mobile frontend, group HTTP service, Firebase Cloud Functions and archived Firestore rules) have been documented through static source inspection. Live UI screenshots, deployed-version parity and runtime behavior remain unverified.

The principal new feature agreed so far is collaborative, itemized receipt splitting, including participation through an App Clip without installing the full app. The application should retain low operating costs at small scale; the backend plan targets Firestore for initial storage. Full navigation remains a proposal.

### Design constraints agreed

- Use Spring Boot with hexagonal architecture (ports and adapters) for the backend.
- Prefer Firebase's free-tier economics while usage is small; paying for infrastructure is acceptable if the app grows. This is a cost objective, not a guarantee that all Firebase products or workloads are free.
- Receipt extraction should run on the device, with no paid server-side AI dependency or per-scan cloud inference costs.
- Support item-level splits, including shared items.
- Allow asynchronous receipt collaboration; no live multiplayer editor is required.
- Require phone verification for App Clip participation. Offer a phone-free sign-in option in the full app.
- Preserve a distinction between a participant reviewing a receipt and the receipt actually being fully resolved.

## Reading order

| File | Contents |
|---|---|
| [receipts.md](receipts.md) | Receipt capture, extraction, participants and item assignments |
| [allocation.md](allocation.md) | Explicit and provisional splits, proportional charges, resolution rules and worked example |
| [collaboration.md](collaboration.md) | Participant review and asynchronous editing |
| [sharing.md](sharing.md) | Shared links, App Clips, guest participation and proposed web fallback |
| [screens.md](screens.md) | Proposed screen inventory and UI states |
| [engineering.md](engineering.md) | Engineering recommendations pending approval |
| [Backend overview](../backend/README.md) | Spring Boot and hexagonal architecture |
| [acceptance-tests.md](acceptance-tests.md) | Acceptance scenarios for agreed behavior |
| [open-decisions.md](open-decisions.md) | Unresolved product and engineering decisions |

Confirmed requirements retain their original IDs. Proposed requirements, open decisions and candidate designs are not final implementation instructions.

## Remaining specification work

1. Resolve receipt identity, review invalidation and editing permissions.
2. Decide receipt-to-ledger behavior and settlement UX.
3. Discuss existing app functionality and any further additions.
4. Approve product scope, navigation and detailed screen specifications.
5. Validate on-device extraction, App Clip/fallback feasibility, backend costs, correctness and migration.
6. Finalize acceptance tests, deployment and implementation plan.

Keep this draft distinct from the historical current-state audit. Update requirements as decisions are made, and mark proposals/open questions explicitly rather than converting them into implementation assumptions.
