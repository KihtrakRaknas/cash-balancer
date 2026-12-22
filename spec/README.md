# Cash Balancer documentation

## Start here

| Section | Status | Purpose |
|---|---|---|
| [Current-state audit](current-state/README.md) | Source audit v3 | Document what the legacy code does, including limitations and unverified runtime behavior. |
| [Revamp specification](revamp/README.md) | Working draft v0.1 | Record agreed new requirements, proposed designs and open decisions. |

The current-state audit is historical reference material, not a target design. The revamp draft is not yet a complete implementation specification.

## Legacy source repositories

These are the three original repositories used as reference material:

| Component | Repository |
|---|---|
| Frontend | [KihtrakRaknas/debt-balance-app](https://github.com/KihtrakRaknas/debt-balance-app) |
| Group service | [Yin4TheWin/debt-balance-createPhoneGroup](https://github.com/Yin4TheWin/debt-balance-createPhoneGroup) |
| Cloud Functions and Firestore rules | [Yin4TheWin/balanceCloudFunc](https://github.com/Yin4TheWin/balanceCloudFunc) |

If you add these as submodules, keep them outside `docs/` in the repository's `reference/` directory (for example `reference/frontend`, `reference/group-service` and `reference/cloud-functions`).

## Maintaining the documentation

- Use the current-state files to understand existing behavior. Keep source references and evidence qualifications intact.
- Update the relevant revamp topic file when a requirement is agreed; keep stable requirement IDs.
- Put unresolved choices in [open-decisions.md](revamp/open-decisions.md).
- Update [acceptance-tests.md](revamp/acceptance-tests.md) when a requirement changes.
- Do not interpret legacy behavior or proposed requirements as approved target design.

The current-state documents are unchanged from the supplied v3 archive. The revamp v0.1 draft has been reorganized by topic, retaining its content and decision status. No new product decisions are made by this reorganization.
