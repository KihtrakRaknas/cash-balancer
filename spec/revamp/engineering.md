# Engineering guardrails — recommendations pending approval

The existing audit identified unauthenticated legacy group mutations, permissive Firestore transaction writes, non-idempotent balance deltas, floating-point rounding, sensitive logging and possible lost concurrent updates. These are important requirements to address before relying on the new receipt workflow.

- Authorization: receipt/group membership and guest-scoped access must be enforced server-side; do not rely on client-only checks.
- Accounting: represent currency in integer minor units with deterministic allocation of leftovers; keep a reliable relationship between receipt version, contribution and net balances.
- Updates: validate all persisted changes, avoid stale overwrite, and make retry/replay idempotent.
- Privacy: local extraction, minimal shared receipt data and no unnecessary sensitive logging. Whether users can optionally attach or share the original photo is undecided.
- Cost: minimize unnecessary reads, writes, storage and function invocations; evaluate against actual Firebase quotas, billing requirements and estimated usage before choosing backend products.
- Compatibility: validate local OCR and model availability on representative devices; manual input/correction must not depend on model availability.

These are recommendations to carry into the architecture and implementation plan, not an approved decision to keep or replace the existing architecture.

Related: [Legacy architecture](../current-state/architecture.md) · [Legacy audit findings](../current-state/findings.md) · [Back to revamp index](README.md)
