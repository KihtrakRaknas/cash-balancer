# Backend code structure

Proposed Java packages. Each feature follows the layout shown under `transactions` as needed.

```text
CashBalancerApplication.java
config/                          Spring Boot wiring
users/                           Profiles and device registration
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
  memory/                        InMemoryTransactionRepository
  firebase/
    auth/                        FirebaseIdentityExtractor and Firebase Admin ID token verification
    firestore/                   FirestoreTransactionRepository
    messaging/                   Firebase push delivery
generated/                       Build output
  api/                           Spring HTTP interfaces
  model/                         Request and response DTOs
```

Generate HTTP interfaces and DTOs from [openapi.yaml](../../api-spec/openapi.yaml) during the build. Controllers implement those interfaces, map DTOs to application types and call services directly. Keep generated types in the HTTP adapters.

Define repository interfaces in each feature’s `application/port/out`. Each provider owns its record mappings, queries and transaction handling. Access image storage, push delivery and exchange rate providers through interfaces. Keep Firebase SDK types inside `infrastructure/firebase`.

Each provider must commit transaction changes, balance updates and activity records atomically.

Mirror feature and infrastructure packages under `src/test/java`.
