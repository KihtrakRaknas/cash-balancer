# Firestore schema

Firestore stores application data in QA and production. Firebase Authentication handles sign-in. The [OpenAPI spec](../../api-spec/openapi.yaml) defines the HTTP contract. The paths below describe the backend’s storage layout.

| Document path | What it stores |
|---|---|
| `users/{userId}` | Name, lowercase `username`, `identityIssuer` and `identitySubject` (Firebase UID), optional `verifiedPhone` and optional image reference. |
| `devices/{deviceId}` | Owner user UUID, platform and push token for one app installation. |
| `groups/{groupId}` | Group details, currency, settings, image reference, revision and last activity time. Holds participant records, balances and per-user archive status. |
| `groups/{groupId}/transactions/{transactionId}` | An expense or settlement, its revision, dates, amounts, participant IDs, and split or item assignments where applicable. Also holds review markers and an optional receipt image reference. |
| `groups/{groupId}/activity/{activityId}` | A typed activity entry with a timestamp, actor and the details of the change. |
| `invitations/{invitationId}` | Group, participant, inviter, redemption policy, status, expiry and optional transaction to open. |

## Storage rules

- Store money in integer minor units with the applicable currency. Store image bytes in object storage and store the full object key in Firestore, including the `profiles/`, `groups/` or `transactions/` prefix. The bucket name comes from environment configuration.
- Retain participant records when membership ends so transaction history can still show their names. Account deletion preserves the participant ID and balances and changes the participant to a **Deleted User** placeholder. Accepting an invitation transfers the placeholder’s references and balance to the accepting account. Declining keeps the placeholder.
- Check uniqueness of `username`, `verifiedPhone` and the pair (`identityIssuer`, `identitySubject`) with indexed queries inside the profile write transaction. Check only new or changed values.
- Commit transaction changes, group balance updates and activity records together. Clear a member’s archive flag in the same write that makes their balance nonzero.
- Delete group subcollections when removing a group. Firestore does not cascade deletes to subcollections.

## Indexes

[Firestore index configuration](../../backend/firestore.indexes.json) disables automatic single-field indexes with `*` and enables only the required query fields. Groups use explicit exemptions so Firestore continues indexing membership flags under dynamic participant UUIDs.

| Collection | Indexed lookups |
|---|---|
| Users and devices | Username, verified phone, identity issuer and subject, device owner |
| Groups | Nested `members` fields for membership, archive status and account deletion |
| Transactions | Descending occurrence time, participant and pending-review arrays, allocated expense filters |
| Activity | Descending creation time |
| Invitations | Group, active participant invitation, pending invitations by account or phone |

Map exemptions cover their children, including receipt items and activity changes. Composite indexes remain available even when a field has no single-field index. Update the configuration alongside new queries.

From `backend`, deploy only indexes with `firebase deploy --only firestore:indexes --project <project-id>`. Review any proposed index removals before confirming. The emulator does not enforce production index requirements.

## Document JSON schemas

Each block uses JSON Schema Draft 2020-12. Paths supply the document ID and parent IDs. UUIDs are strings, Firestore timestamps appear as RFC 3339 strings, and absent optional fields are omitted. The schemas describe stored fields. The backend enforces cross-document rules such as uniqueness and balance updates.

### User · `users/{userId}`

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["name", "username", "identityIssuer", "identitySubject"],
  "properties": {
    "name": {"type": "string", "minLength": 1, "maxLength": 50},
    "username": {"type": "string", "minLength": 3, "maxLength": 30, "pattern": "^[a-z0-9_]+$"},
    "identityIssuer": {"type": "string"},
    "identitySubject": {"type": "string"},
    "verifiedPhone": {"type": "string"},
    "imageKey": {"type": "string"}
  }
}
```

### Device · `devices/{deviceId}`

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["userId", "platform", "token"],
  "properties": {
    "userId": {"type": "string", "format": "uuid"},
    "platform": {"type": "string", "minLength": 1},
    "token": {"type": "string", "minLength": 1}
  }
}
```

### Group · `groups/{groupId}`

Trim surrounding whitespace before storage. Group names require 1 to 50 characters. Descriptions allow up to 500 characters. Omit blank descriptions. Both fields support Unicode, including emoji.

Group lists query `members.{userId}` for `active: true`, `placeholder: false` and the requested `archived` value. Leaving sets `active: false` and retains the participant for history. Archiving sets `members.{userId}.archived` to true without changing membership. It defaults to false and is cleared when the balance becomes nonzero or the account is deleted. Account deletion queries `members.{userId}.placeholder == false` to find both current and former memberships.

Participant UUIDs key both `members` and `balances`. For linked accounts, the key is the user UUID. Store only `active`, `archived` and `placeholder: false` in the group. Load the current name and image from `users/{userId}`, fetching each distinct profile once per request across groups.

Placeholders store their name in the group. Clients generate their avatars. When a participant accepts an invitation, replace the placeholder entry with the linked account’s membership flags under the user UUID.

A positive balance means the participant is owed money.

Store one net obligation per unsettled pair in `obligations`. Sort the two distinct lowercase UUID strings lexicographically and join them with `_`. A positive amount in minor units means the first participant owes the second. A negative amount reverses the direction. Omit settled pairs. For example, if Alice’s UUID sorts first and she owes Bob 10 while Bob owes her 4, store 6 under their shared key.

The application enforces distinct IDs and canonical order. The schema checks the key format and the signed amount.

Update `balances` and `obligations` atomically with each transaction creation, edit or deletion. Calculate simplified payments from `balances` on demand, preserving the stored pairwise obligations.

```json
{
  "type": "object",
  "required": ["name", "currency", "simplifyPayments", "revision", "lastActivityAt",
               "members", "balances", "obligations"],
  "properties": {
    "name": {"type": "string", "minLength": 1, "maxLength": 50, "pattern": "^\\S(?:[\\s\\S]*\\S)?$"},
    "description": {"type": "string", "minLength": 1, "maxLength": 500, "pattern": "^\\S(?:[\\s\\S]*\\S)?$"},
    "currency": {"type": "string", "pattern": "^[A-Z]{3}$"},
    "simplifyPayments": {"type": "boolean"},
    "imageKey": {"type": "string"},
    "revision": {"type": "integer", "minimum": 1},
    "lastActivityAt": {"type": "string", "format": "date-time"},
    "members": {
      "type": "object",
      "propertyNames": {"format": "uuid"},
      "additionalProperties": {
        "type": "object",
        "required": ["placeholder", "active", "archived"],
        "properties": {
          "placeholder": {"type": "boolean"},
          "active": {"type": "boolean"},
          "archived": {"type": "boolean", "default": false}
        },
        "if": {"properties": {"placeholder": {"const": true}}},
        "then": {
          "required": ["name"],
          "properties": {
            "name": {"type": "string", "minLength": 1}
          }
        },
        "unevaluatedProperties": false
      }
    },
    "balances": {
      "type": "object",
      "propertyNames": {"format": "uuid"},
      "additionalProperties": {"type": "integer"}
    },
    "obligations": {
      "type": "object",
      "description": "One signed net amount per pair of distinct participant UUIDs in ascending string order.",
      "propertyNames": {
        "pattern": "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
      },
      "additionalProperties": {
        "type": "integer",
        "minimum": -9223372036854775807,
        "maximum": 9223372036854775807,
        "not": {"const": 0}
      }
    }
  }
}
```

### Transaction · `groups/{groupId}/transactions/{transactionId}`

Expenses use participant UUIDs for amounts and weights, and item UUIDs for `items`. Allocated expenses split each item separately. An empty item ratio map means the item is unassigned.

Only allocated expenses store `pendingReviewBy`. On creation or review reset, copy `participantIds` into it. Remove each participant's UUID when they review. For allocated expenses, derive the API's `reviewedBy` by subtracting `pendingReviewBy` from `participantIds`. Other expense modes return an empty `reviewedBy` array.

Count pending reviews with Firestore's `count()` and `array-contains` on `pendingReviewBy`, regardless of resolution.

```json
{
  "type": "object",
  "required": ["type", "revision", "createdAt", "updatedAt", "occurredAt", "totalMinor"],
  "unevaluatedProperties": false,
  "properties": {
    "revision": {"type": "integer", "minimum": 1},
    "createdAt": {"type": "string", "format": "date-time"},
    "updatedAt": {"type": "string", "format": "date-time"},
    "occurredAt": {"type": "string", "format": "date-time"},
    "totalMinor": {"type": "integer"},
    "originalCurrencyAmount": {
      "type": "object",
      "required": ["currency", "amountMinor"],
      "properties": {
        "currency": {"type": "string", "pattern": "^[A-Z]{3}$"},
        "amountMinor": {"type": "integer"}
      }
    }
  },
  "oneOf": [
    {
      "required": ["fromParticipantId", "toParticipantId", "paymentMethod"],
      "properties": {
        "type": {"const": "settlement"},
        "fromParticipantId": {"type": "string", "format": "uuid"},
        "toParticipantId": {"type": "string", "format": "uuid"},
        "paymentMethod": {"type": "string"}
      }
    },
    {
      "required": ["title", "payers", "participantIds", "sharesMinor", "itemizationMode", "resolved"],
      "properties": {
        "type": {"const": "expense"},
        "title": {"type": "string"},
        "payers": {"$ref": "#/$defs/values"},
        "participantIds": {"$ref": "#/$defs/ids"},
        "sharesMinor": {"$ref": "#/$defs/values"},
        "imageKey": {"type": "string"},
        "resolved": {"type": "boolean"}
      },
      "oneOf": [
        {
          "properties": {"itemizationMode": {"const": "none"}},
          "$ref": "#/$defs/wholeExpenseSplit"
        },
        {
          "properties": {
            "itemizationMode": {"const": "informational"},
            "items": {"$ref": "#/$defs/items", "additionalProperties": {"not": {"required": ["ratios"]}}},
            "adjustments": {"$ref": "#/$defs/adjustments"}
          },
          "required": ["items"],
          "$ref": "#/$defs/wholeExpenseSplit"
        },
        {
          "properties": {
            "itemizationMode": {"const": "allocated"},
            "pendingReviewBy": {"$ref": "#/$defs/ids"},
            "items": {
              "$ref": "#/$defs/items",
              "additionalProperties": {"$ref": "#/$defs/itemSplit"}
            },
            "adjustments": {"$ref": "#/$defs/adjustments"}
          },
          "required": ["items", "pendingReviewBy"]
        }
      ]
    }
  ],
  "$defs": {
    "ids": {"type": "array", "uniqueItems": true, "items": {"type": "string", "format": "uuid"}},
    "values": {"type": "object", "propertyNames": {"format": "uuid"}, "additionalProperties": {"type": "integer"}},
    "wholeExpenseSplit": {
      "oneOf": [
        {"required": ["ratios"], "properties": {"ratios": {"$ref": "#/$defs/values"}}},
        {"required": ["amountsMinor"], "properties": {"amountsMinor": {"$ref": "#/$defs/values"}}}
      ]
    },
    "itemSplit": {
      "type": "object",
      "required": ["ratios"],
      "properties": {"ratios": {"$ref": "#/$defs/values"}}
    },
    "items": {
      "type": "object",
      "propertyNames": {"format": "uuid"},
      "additionalProperties": {
        "type": "object",
        "required": ["title", "amountMinor"],
        "properties": {
          "title": {"type": "string"},
          "amountMinor": {"type": "integer"}
        }
      }
    },
    "adjustments": {
      "type": "object",
      "properties": {
        "taxMinor": {"type": "integer"},
        "tipMinor": {"type": "integer"},
        "discountMinor": {"type": "integer"}
      }
    }
  }
}
```

### Activity · `groups/{groupId}/activity/{activityId}`

The group path identifies the group. Only `groupUpdated` and `transactionUpdated` carry `changes`. Include only modified fields. Each change requires both `old` and `new`. Use `null` for a missing value when adding or removing a field or item. For maps, record changes per participant or item UUID. These shapes follow the [OpenAPI activity definitions](../../api-spec/openapi.yaml).

```json
{
  "type": "object",
  "required": ["action", "actorId", "createdAt"],
  "properties": {
    "actorId": {"type": "string", "format": "uuid"},
    "createdAt": {"type": "string", "format": "date-time"},
    "participantId": {"type": "string", "format": "uuid"},
    "replacementId": {"type": "string", "format": "uuid"},
    "transactionId": {"type": "string", "format": "uuid"},
    "invitationId": {"type": "string", "format": "uuid"},
    "totalMinor": {"type": "integer"}
  },
  "unevaluatedProperties": false,
  "oneOf": [
    {"properties": {"action": {"const": "groupCreated"}, "name": {"type": "string", "minLength": 1, "maxLength": 50, "pattern": "^\\S(?:[\\s\\S]*\\S)?$"}}, "required": ["name"]},
    {
      "properties": {
        "action": {"const": "groupUpdated"},
        "changes": {"$ref": "#/$defs/groupChanges"}
      },
      "required": ["changes"]
    },
    {"properties": {"action": {"enum": ["groupImageUpdated", "groupImageRemoved"]}}},
    {
      "properties": {"action": {"enum": ["participantAdded", "participantRemoved", "participantLeft"]}, "name": {"type": "string"}},
      "required": ["participantId", "name"]
    },
    {
      "required": ["participantId", "name"],
      "properties": {
        "action": {"const": "participantRenamed"},
        "name": {
          "type": "object",
          "required": ["old", "new"],
          "properties": {"old": {"type": "string"}, "new": {"type": "string"}}
        }
      }
    },
    {"properties": {"action": {"const": "participantReplaced"}}, "required": ["participantId", "replacementId"]},
    {
      "properties": {"action": {"enum": ["transactionCreated", "transactionDeleted"]}},
      "required": ["transactionId", "totalMinor"]
    },
    {
      "properties": {
        "action": {"const": "transactionUpdated"},
        "changes": {"$ref": "#/$defs/transactionChanges"}
      },
      "required": ["transactionId", "changes"]
    },
    {
      "properties": {"action": {"enum": ["transactionReviewed", "transactionImageUpdated", "transactionImageRemoved"]}},
      "required": ["transactionId"]
    },
    {
      "properties": {"action": {"enum": ["invitationIssued", "invitationRevoked", "invitationAccepted", "invitationRejected"]}},
      "required": ["invitationId"]
    }
  ],
  "$defs": {
    "groupChanges": {
      "type": "object",
      "minProperties": 1,
      "additionalProperties": false,
      "properties": {
        "name": {
          "$ref": "#/$defs/change",
          "additionalProperties": {"type": ["string", "null"], "maxLength": 50, "pattern": "[\\s\\S]*\\S[\\s\\S]*"}
        },
        "description": {
          "$ref": "#/$defs/change",
          "additionalProperties": {"type": ["string", "null"], "maxLength": 500, "pattern": "[\\s\\S]*\\S[\\s\\S]*"}
        },
        "simplifyPayments": {"$ref": "#/$defs/change", "additionalProperties": {"type": ["boolean", "null"]}}
      }
    },
    "transactionChanges": {
      "type": "object",
      "minProperties": 1,
      "additionalProperties": false,
      "properties": {
        "title": {"$ref": "#/$defs/textChange"},
        "totalMinor": {"$ref": "#/$defs/amountChange"},
        "occurredAt": {"$ref": "#/$defs/change", "additionalProperties": {"type": ["string", "null"], "format": "date-time"}},
        "originalCurrency": {"$ref": "#/$defs/textChange"},
        "originalTotalMinor": {"$ref": "#/$defs/amountChange"},
        "payers": {"$ref": "#/$defs/participantAmountChanges"},
        "participantIds": {
          "$ref": "#/$defs/change",
          "additionalProperties": {"type": ["array", "null"], "uniqueItems": true, "items": {"type": "string", "format": "uuid"}}
        },
        "itemizationMode": {
          "$ref": "#/$defs/change",
          "additionalProperties": {"enum": ["none", "informational", "allocated", null]}
        },
        "items": {
          "type": "object",
          "propertyNames": {"format": "uuid"},
          "additionalProperties": {"$ref": "#/$defs/change", "additionalProperties": {"$ref": "#/$defs/itemOrNull"}}
        },
        "adjustments": {"$ref": "#/$defs/change", "additionalProperties": {"$ref": "#/$defs/adjustmentsOrNull"}},
        "ratios": {"$ref": "#/$defs/participantAmountChanges"},
        "amountsMinor": {"$ref": "#/$defs/participantAmountChanges"},
        "fromParticipantId": {"$ref": "#/$defs/participantChange"},
        "toParticipantId": {"$ref": "#/$defs/participantChange"},
        "paymentMethod": {"$ref": "#/$defs/textChange"}
      }
    },
    "change": {
      "type": "object",
      "required": ["old", "new"],
      "propertyNames": {"enum": ["old", "new"]}
    },
    "textChange": {"$ref": "#/$defs/change", "additionalProperties": {"type": ["string", "null"]}},
    "amountChange": {"$ref": "#/$defs/change", "additionalProperties": {"type": ["integer", "null"]}},
    "participantChange": {"$ref": "#/$defs/change", "additionalProperties": {"type": ["string", "null"], "format": "uuid"}},
    "participantAmountChanges": {
      "type": "object",
      "propertyNames": {"format": "uuid"},
      "additionalProperties": {"$ref": "#/$defs/amountChange"}
    },
    "itemOrNull": {
      "type": ["object", "null"],
      "additionalProperties": false,
      "required": ["title", "amountMinor"],
      "properties": {
        "title": {"type": "string"},
        "amountMinor": {"type": "integer"},
        "ratios": {"type": "object", "propertyNames": {"format": "uuid"}, "additionalProperties": {"type": "integer"}}
      }
    },
    "adjustmentsOrNull": {
      "type": ["object", "null"],
      "minProperties": 1,
      "additionalProperties": false,
      "properties": {
        "taxMinor": {"type": "integer", "minimum": 0},
        "tipMinor": {"type": "integer", "minimum": 0},
        "discountMinor": {"type": "integer", "minimum": 0}
      }
    }
  }
}
```

### Invitation · `invitations/{invitationId}`

Each participant can have one active invitation per group. In the same Firestore transaction that issues an invitation, query `invitations` for the same `groupId` and `participantId` with `status == "pending"` and `expiresAt > now`. Return the existing invitation if its redemption policy and transaction ID match. Reject conflicting requests. Create a new invitation only when the query returns no matches.

Exactly one of `userId`, `phone` or `link: true` identifies the redemption policy. For untargeted links, the document ID is a cryptographically random UUIDv4. Any signed-in account with that active UUID can accept or reject the invitation. Reuse it when resending, and generate a new UUID when rotating the link. Redact active link IDs from logs.

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["groupId", "participantId", "invitedBy", "status", "expiresAt"],
  "properties": {
    "groupId": {"type": "string", "format": "uuid"},
    "participantId": {"type": "string", "format": "uuid"},
    "invitedBy": {"type": "string", "format": "uuid"},
    "transactionId": {"type": "string", "format": "uuid"},
    "status": {"enum": ["pending", "accepted", "rejected", "revoked"]},
    "expiresAt": {"type": "string", "format": "date-time"},
    "userId": {"type": "string", "format": "uuid"},
    "phone": {"type": "string"},
    "link": {"const": true}
  },
  "oneOf": [
    {"required": ["userId"]},
    {"required": ["phone"]},
    {"required": ["link"]}
  ]
}
```
