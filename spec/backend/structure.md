# Backend code structure

Proposed Java packages. Each feature follows the layout shown under `transactions` as needed.

```text
CashBalancerApplication.java
config/                          Spring Boot wiring
auth/                            Phone verification and authentication
users/                           Profiles and device registration
groups/                          Membership, placeholders, invitations and balances
activity/                        Group activity history
exchange/                        Exchange rate lookups
transactions/                    Expenses, settlements, item assignments and reviews
  domain/                        Transaction, SplitCalculator
  application/                   TransactionService
    port/out/                    TransactionReader, TransactionWriter
  adapter/
    in/http/                     TransactionController, TransactionMapper
    out/persistence/             TransactionRepository, TransactionRecord
infrastructure/
  http/                          Security and error handling
  persistence/                   PersistentStore, AtomicStore
  storage/                       Image storage
  notifications/                 Push notification delivery
  firebase/
    auth/                        FirebaseIdentityResolver
    firestore/                   FirestorePersistentStore
    messaging/                   Firebase push delivery
generated/                       Build output
  api/                           Spring HTTP interfaces
  model/                         Request and response DTOs
```

Generate HTTP interfaces and DTOs from [openapi.yaml](../../api-spec/openapi.yaml) during the build. Controllers implement those interfaces, map DTOs to application types and call services directly. Keep generated types in the HTTP adapters.

Repositories implement feature output ports using the shared `PersistentStore`. Access image storage, push delivery and exchange rate providers through interfaces. Keep Firebase SDK types inside `infrastructure/firebase`.

Commit transaction changes, balance updates and activity records together. `PersistentStore.transact` passes an `AtomicStore` to the callback for reads and writes without nested transactions.

Mirror feature and infrastructure packages under `src/test/java`.
