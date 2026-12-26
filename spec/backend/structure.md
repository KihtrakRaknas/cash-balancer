# Backend code structure

Proposed Java packages. Each feature follows the layout shown under `transactions` as needed.

```text
CashBalancerApplication.java
config/                          Spring Boot wiring
auth/adapter/out/firebase/       Firebase ID token verification and identity extraction
users/                           Profiles and device registration
  adapter/out/
    firebase/                    FirestoreUserRepository, UserDocuments
    memory/                      InMemoryUserRepository
groups/                          Membership, placeholders, invitations and balances
activity/                        Group activity history
exchange/                        Exchange rate lookups
transactions/                    Expenses, settlements, item assignments and reviews
  domain/                        Transaction, SplitCalculator
  application/                   TransactionService
    port/out/                    TransactionRepository
  adapter/
    in/http/                     TransactionController, TransactionMapper
infrastructure/
  auth/                          IdentityResolver
  http/                          Security and error handling
  storage/                       Image storage
  notifications/                 Push notification delivery
  firebase/                      Shared FirebaseApp and Firestore client
generated/                       Build output
  api/                           Spring HTTP interfaces
  model/                         Request and response DTOs
```

Generate HTTP interfaces and DTOs from [openapi.yaml](../../api-spec/openapi.yaml) during the build. Controllers implement those interfaces, map DTOs to application types and call services directly. Keep generated types in the HTTP adapters.

Define repository interfaces in each feature’s `application/port/out`. Each provider owns its record mappings, queries and transaction handling. Access image storage, push delivery and exchange rate providers through interfaces. Place provider implementations in the owning feature’s `adapter/out/` package. Keep shared Firebase setup in `infrastructure/firebase`.

Each provider must commit transaction changes, balance updates and activity records atomically.

Mirror feature and infrastructure packages under `src/test/java`.

## Firestore user data

- `users/{userId}` stores the profile, revision and identity lookup key. `userKeys` maps unique usernames, verified phone numbers and external identities to user IDs. Profile writes and key reservations commit together.
- Account deletion removes `devices` documents with the matching `userId`. Group documents index linked accounts, including former members, in `accountIds`. Deletion converts `members.{userId}` to a Deleted User placeholder, removes the ID from `accountIds` and `archivedBy`, and advances the group revision. Balances and transaction history retain the participant ID.
