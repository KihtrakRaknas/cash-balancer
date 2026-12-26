# Backend acceptance tests

Run each case independently with MockMvc, test tokens and seeded data. Each row describes one [API request](endpoints.md) and one assertion.

## Happy paths

### Users

| ID | Request | Expected result |
|---|---|---|
| H01 | Get my profile with a fresh token for the same account | The user UUID is unchanged. |
| H02 | Update my display name | The new name is stored. |
| H03 | Upload a replacement profile image | The new image replaces the old one. |
| H04 | Delete my profile image | My profile has no image. |
| H05 | Register a notification token | The token is stored for that installation. |
| H06 | Replace an installation’s token | Only the new token is active for that installation. |
| H07 | Unregister an installation | Its token is inactive. |
| H08 | Delete an account with no groups | The profile is no longer accessible. |
| H44 | Delete an account that belongs to a group | The participant remains in the group as a placeholder. |
| H45 | Delete an account that belongs to a group | The participant’s group display name becomes `Deleted User`. |
| H51 | Check an unused username without signing in | Returns `{"available":true}`. |
| H52 | Check `ALICE` when `alice` exists | Returns `{"available":false}`. |

### Groups

| ID | Request | Expected result |
|---|---|---|
| H09 | Create a group | The creator is a member. |
| H10 | Rename a group | The new name is stored. |
| H11 | Patch only the group name | The description is unchanged. |
| H12 | Replace a group image | The new image is stored. |
| H13 | Delete a group image | The group has no image. |
| H14 | Archive a group at zero balance | The caller’s membership is marked archived. |
| H15 | Archive a shared group | The other member’s archive status is unchanged. |
| H16 | List groups with `archived=true` | Only the caller’s archived groups are returned. |
| H17 | Unarchive a group at zero balance | The caller’s membership is active. |
| H49 | A transaction changes my balance in an archived group from $0 to +$5 | The group automatically returns to my active list. |
| H50 | A transaction changes my balance in an archived group from $0 to −$5 | The group automatically returns to my active list. |
| H18 | Leave a shared group at zero balance | The caller’s membership is removed. |
| H19 | Leave as the last member at zero balance | The group is deleted. |

### Invitations and placeholders

| ID | Request | Expected result |
|---|---|---|
| H20 | Invite a new participant | A placeholder UUID is added to the group. |
| H21 | Assign an expense to a placeholder | The transaction references the placeholder UUID. |
| H22 | List pending invitations | The response includes invitation details. |
| H23 | Accept an invitation | The user UUID replaces the placeholder in the group. |
| H24 | Accept an invitation with a prior expense | The expense now references the user UUID. |
| H25 | Accept an invitation with a $10 placeholder balance | The user inherits the $10 balance. |
| H26 | Reject an invitation | The invitation leaves the pending list. |
| H27 | Reject an invitation with a $10 placeholder balance | The placeholder retains its $10 balance. |
| H28 | Rename a placeholder | The new name is stored. |
| H29 | Remove a zero-balance placeholder | The member list excludes the placeholder. |
| H30 | Remove a zero-balance placeholder with past expenses | Past expenses retain the placeholder UUID. |
| H31 | Remove a zero-balance placeholder with past expenses | The name remains available for transaction history. |
| H32 | Request an already active transaction invitation | The same invitation ID is returned. |
| H33 | Revoke a transaction invitation | The invitation becomes inactive. |

### Transactions

| ID | Request | Expected result |
|---|---|---|
| H34 | Split $10 equally three ways | The shares are $3.33, $3.33 and $3.34. |
| H46 | Recalculate an unchanged three-way $10 split | The same participant still owes $3.34. |
| H48 | Repeat the same three-way $10 split as a new transaction in the same group | A different participant owes $3.34. |
| H47 | Create a third equal $10 split in the same group after Alice and Bob each owed $3.34 once in the first two splits with Carol | Carol owes $3.34 on the third split. |
| H35 | Assign an item to another participant | The item includes their UUID. |
| H36 | Remove one assignment from a shared item | The other assignment remains. |
| H37 | Mark a transaction reviewed | The caller’s review flag is set. |
| H38 | Repeat a review request | The stored review is unchanged. |
| H39 | Increase an equal two-person expense from $20 to $30 | The payer’s balance increases by $5. |
| H40 | Delete the only expense in a group | All balances return to zero. |
| H41 | List five transactions with `limit=2` | Two transactions are returned. |
| H42 | Request the next page after two of five equal-timestamp records with `limit=2` | The response contains records three and four in the seeded order. |
| H43 | Request the last page | No further cursor is returned. |

## Sad paths

| ID | Request or failure | Expected result |
|---|---|---|
| S01 | Get my profile without a token | Authentication fails. |
| S02 | Get my profile with an invalid token | Authentication fails. |
| S03 | Read balances as a nonmember | Access is denied. |
| S04 | Edit a transaction as a nonmember | Access is denied. |
| S05 | Archive a group with a nonzero balance | The request is rejected. |
| S07 | Leave a group with a nonzero balance | The request is rejected. |
| S08 | Remove a placeholder with a nonzero balance | The request is rejected. |
| S09 | Accept/Reject another user’s invitation | Access is denied. |
| S11 | Accept a revoked invitation | The request is rejected. |
| S12 | Read a transaction through the wrong group | The transaction is not returned. |
| S13 | Edit a transaction through the wrong group | The request is rejected. |
| S14 | Delete a transaction through the wrong group | The request is rejected. |
| S15 | Fail the balance write during transaction creation | The transaction is rolled back. |
| S16 | Check a blank username | Returns 400. |
