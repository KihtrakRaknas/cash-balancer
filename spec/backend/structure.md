# Backend code structure

Proposed Java packages. Each feature follows the layout shown under `transactions` as needed.

```text
CashBalancerApplication.java
config/                          Spring Boot wiring
auth/adapter/out/firebase/       Firebase ID token verification and identity extraction
users/                           Profiles and device registration
  adapter/out/
    firebase/                    FirestoreUserRepository, FirestoreDeviceRepository and converters
    memory/                      InMemoryUserRepository and InMemoryDeviceRepository
groups/                          Membership, placeholders, invitations and balances
activity/                        Group activity history
exchange/                        Exchange rate lookups
transactions/                    Expenses, settlements, item assignments and reviews
  domain/                        Transaction, SplitCalculator
  application/                   TransactionService
    port/out/                    TransactionRepository
  adapter/
    in/http/                     TransactionController, TransactionMapper
shared/
  application/                   ImageService, ImageDownload and ImageType
    port/out/                    ImageStorage and AtomicExecutor
  adapter/out/firebase/          CloudImageStorage
  adapter/out/memory/            InMemoryImageStorage
infrastructure/
  auth/                          IdentityResolver
  http/                          Security and error handling
  notifications/                 Push notification delivery
  firebase/                      Firebase clients, FirestoreRepository and FirestoreAtomicExecutor
  memory/                        InMemoryRepository and InMemoryAtomicExecutor
generated/                       Build output
  api/                           Spring HTTP interfaces
  model/                         Request and response DTOs
```

Generate HTTP interfaces and DTOs from [openapi.yaml](../../api-spec/openapi.yaml) during the build. Controllers implement those interfaces, map DTOs to application types and call services directly. Keep generated types in the HTTP adapters.

Define repository interfaces in each feature’s `application/port/out`. Each provider owns its record mappings, queries and transaction handling. Access image storage, push delivery and exchange rate providers through interfaces. Place provider implementations in the owning feature’s `adapter/out/` package. Keep shared Firebase setup in `infrastructure/firebase`.

Application services use `AtomicExecutor.executeAtomically` to commit related repository writes together. For example, `GroupService` writes the group through `GroupRepository` and its history entry through `ActivityRepository`.

Firestore repositories share a Spring-managed `FirestoreAtomicExecutor`. Its `ScopedValue` binds the current transaction for one callback attempt and clears it when the callback exits. Firestore may retry the callback. Prepare IDs and timestamps beforehand, finish reads before writes and keep external effects such as image uploads outside the callback. Local repositories synchronize access to their maps and restore them on failure.

Mirror feature and infrastructure packages under `src/test/java`.

## Firestore user data

- The user repository checks unique identifiers with indexed queries inside the profile write transaction. See the [Firestore schema](firestore-schema.md).
- Account deletion removes `devices` documents with the matching `userId`. Group documents index linked accounts, including former members, in `accountIds`. Deletion converts `members.{userId}` to a Deleted User placeholder, removes the ID from `accountIds` and `archivedBy`, and advances the group revision. Balances and transaction history retain the participant ID.
