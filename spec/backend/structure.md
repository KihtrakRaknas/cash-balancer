# Backend code structure

Proposed layout under the application's Java base package.

```text
CashBalancerApplication.java
config/                          Spring Boot wiring
users/
groups/
transactions/
  domain/                        Transaction, SplitCalculator
  application/                   TransactionService
    port/out/                    TransactionReader, TransactionWriter
  adapter/
    in/http/                     TransactionController, request and response types
    out/persistence/             TransactionRepository, TransactionRecord
infrastructure/
  http/                          Security and error handling
  persistence/                   PersistentStore, AtomicStore
  firebase/
    auth/                        FirebaseIdentityResolver
    firestore/                   FirestorePersistentStore
```

Use the same feature layout for users and groups. Keep group invitations and placeholders in `groups`, and item assignments and reviews in `transactions`.

Controllers call application services directly. Repositories implement the feature’s output interfaces and use the shared `PersistentStore`. Keep Firebase SDK types inside `infrastructure/firebase`.

`PersistentStore.transact` passes an `AtomicStore` to the callback. It exposes reads and writes without exposing another `transact` call.

Mirror the package layout under `src/test/java`.
