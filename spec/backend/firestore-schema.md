# Firestore schema

Firestore stores application data in QA and production. Firebase Authentication handles sign-in. The [OpenAPI spec](../../api-spec/openapi.yaml) defines the HTTP contract. The paths below describe the backend’s storage layout.

| Document path | What it stores |
|---|---|
| `users/{userId}` | Name, username, revision, identity lookup key, optional verified phone number and optional image reference. |
| `userKeys/{lookupKey}` | Maps a Firebase issuer and UID, case-insensitive username, or verified phone number to a user UUID. The adapter derives a deterministic document ID for each lookup. |
| `devices/{deviceId}` | Owner user UUID, platform and push token for one app installation. |
| `groups/{groupId}` | Group details, currency, settings, image reference, revision and last activity time. Holds participant records, balances and per-user archive status. Account deletion uses `members`, `accountIds` and `archivedBy`. |
| `groups/{groupId}/transactions/{transactionId}` | An expense or settlement, its revision, dates, amounts, participant IDs, and split or item assignments where applicable. Also holds review markers and an optional receipt image reference. |
| `groups/{groupId}/activity/{activityId}` | A typed activity entry with a timestamp, actor and the details of the change. |
| `invitations/{invitationId}` | Group, participant, inviter, redemption policy, status, expiry and optional transaction to open. Keep a separate lookup per group and participant to enforce one active invitation. |

## Storage rules

- Store money in integer minor units with the applicable currency. Store image bytes in object storage and keep only object references in Firestore.
- Retain participant records when membership ends so transaction history can still show their names. Account deletion preserves the participant ID and balances and changes the participant to a **Deleted User** placeholder. Accepting an invitation transfers the placeholder’s references and balance to the accepting account. Declining keeps the placeholder.
- Use Firestore transactions to update a profile and its unique lookup keys together. Commit transaction changes, group balance updates and activity records together. Clear a member’s archive flag in the same write that makes their balance nonzero.
- Use `accountIds` to find candidate groups, then apply active membership and archive status for group lists. Index invitation lookups by recipient and status. Paginate transactions by occurrence time and ID, and activity by creation time and ID. Define composite indexes to match the repository queries.
- Delete group subcollections when removing a group. Firestore does not cascade deletes to subcollections.
