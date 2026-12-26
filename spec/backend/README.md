# Backend architecture

Cash Balancer uses **Spring Boot** with **hexagonal architecture**, organized by feature.

- HTTP controllers call application services directly.
- The domain owns business rules and stays independent of Spring and Firebase.
- Each feature defines its own repository interfaces. Firestore and in-memory adapters implement them.

## More
- [Code structure](structure.md)
- [Endpoints](endpoints.md)
- [Acceptance tests](acceptance-tests.md)
