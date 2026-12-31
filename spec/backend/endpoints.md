# Proposed endpoints

All paths use the `/api/v1` prefix. Every transaction belongs to exactly one group.

- `{groupId}` — UUID of the group.
- `{transactionId}` — UUID of a transaction in that group.
- `{participantId}` — UUID of a user or placeholder in the group.
- `{invitationId}` — UUID of a group invitation.
- `{deviceId}` — UUID of an app installation.

## User management

| Method | Path | Purpose |
|---|---|---|
| POST | `/users` | Register an account with a name and unique username |
| GET | `/users/username-availability?username=alice` | Check availability before registration, ignoring case |
| GET | `/users/me` | Get my profile, or `403 REGISTRATION_REQUIRED` if the Firebase identity has no account |
| PATCH | `/users/me` | Update either my display name or my username per request |
| DELETE | `/users/me` | Delete my account |
| PUT | `/users/me/image` | Upload or replace my profile image using `multipart/form-data` |
| DELETE | `/users/me/image` | Remove my profile image |
| PUT | `/users/me/devices/{deviceId}` | Register or update a push notification token |
| DELETE | `/users/me/devices/{deviceId}` | Unregister this device from push notifications |

## Groups

An archived group automatically returns to a member’s active list when their balance becomes nonzero.

| Method | Path | Purpose |
|---|---|---|
| POST | `/groups` | Create a group |
| GET | `/groups` | List my active groups |
| GET | `/groups?archived=true` | List my archived groups |
| GET | `/groups/{groupId}` | Get group details and members |
| PATCH | `/groups/{groupId}` | Edit the group name, description and settings (JSON only) |
| PUT | `/groups/{groupId}/image` | Upload or replace the group image using `multipart/form-data` |
| DELETE | `/groups/{groupId}/image` | Remove the group image |
| POST | `/groups/{groupId}/members` | Invite someone and create a placeholder participant |
| PATCH | `/groups/{groupId}/members/{participantId}` | Rename a placeholder participant |
| DELETE | `/groups/{groupId}/members/{participantId}` | Remove only a zero-balance placeholder’s group membership |
| DELETE | `/groups/{groupId}/members/me` | Leave only if your balance is zero. The group is deleted when the last person leaves. |
| PUT | `/groups/{groupId}/members/me/archive` | Archive the group for me only if my balance is zero |
| DELETE | `/groups/{groupId}/members/me/archive` | Unarchive the group for me |
| GET | `/groups/{groupId}/balances` | Get member balances |

## Group invitations

Inviting a new person creates a placeholder UUID that can be used in transactions immediately. The placeholder remains if the invitation is ignored or rejected. Accept and reject use the invitation UUID in the path with no request body. For untargeted links, any signed-in account with the active UUID can respond. Account and phone invitations require the matching recipient.

| Method | Path | Purpose |
|---|---|---|
| GET | `/group-invitations` | List my pending group invitations with their details |
| POST | `/group-invitations/{invitationId}/accept` | Replace the placeholder UUID with my user UUID, preserving transactions and balances |
| POST | `/group-invitations/{invitationId}/reject` | Decline and keep the placeholder unchanged |

## Transactions

| Method | Path | Purpose |
|---|---|---|
| POST | `/groups/{groupId}/transactions` | Create a transaction |
| GET | `/groups/{groupId}/transactions` | List group transactions by page using optional `limit` and `cursor` query parameters. Return `nextCursor` when more results exist. |
| GET | `/groups/{groupId}/transactions/{transactionId}` | Get a transaction and its split |
| PATCH | `/groups/{groupId}/transactions/{transactionId}` | Edit transaction details, splits and item assignments for yourself or others |
| DELETE | `/groups/{groupId}/transactions/{transactionId}` | Delete the transaction and reverse its effects on balances |
| PUT | `/groups/{groupId}/transactions/{transactionId}/my-review` | Mark as reviewed (no manual undo) |
| PUT | `/groups/{groupId}/transactions/{transactionId}/participants/{participantId}/invitation` | Create or return the participant’s single active invitation |
| DELETE | `/groups/{groupId}/transactions/{transactionId}/participants/{participantId}/invitation` | Revoke the transaction invitation |
