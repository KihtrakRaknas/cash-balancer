# Backend architecture

Cash Balancer uses **Spring Boot** with **hexagonal architecture**, organized by feature.

- HTTP controllers call application services directly.
- The domain owns business rules and stays independent of Spring and Firebase.
- Each feature defines its own repository interfaces.

## Spring profiles

| Profile | Environment | Storage |
|---|---|---|
| `local` (default) | Local development and tests | In memory. Data resets on restart. |
| `qa` | Quality assurance | Firebase |
| `prod` | Production | Firebase |

Set `SPRING_PROFILES_ACTIVE` to one profile, for example `SPRING_PROFILES_ACTIVE=qa`. Only `local` can start until the Firestore repository is implemented.

## More
- [Code structure](structure.md)
- [Endpoints](endpoints.md)
- [Acceptance tests](acceptance-tests.md)
