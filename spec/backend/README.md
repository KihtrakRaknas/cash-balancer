# Backend architecture

Cash Balancer uses **Spring Boot** with **hexagonal architecture**, organized by feature.

- HTTP controllers call application services directly.
- The domain owns business rules and stays independent of Spring and Firebase.
- Each feature defines its own repository interfaces.

## Authentication

Clients use Firebase Authentication for anonymous sign-in, phone verification and token refresh. Send the Firebase ID token as a bearer token. Link phone credentials to the existing Firebase user to keep the same account.

Call `GET /api/v1/users/me` after sign-in. A 404 means the client can register with `POST /api/v1/users`. The backend maps the Firebase issuer and UID to an internal UUID.

The `local` profile skips Firebase Admin and rejects bearer tokens unless a test decoder is provided. For `qa` and `prod`, set `FIREBASE_PROJECT_ID` and configure Google Application Default Credentials.

App Clip phone sign-in still needs a physical-device test covering the reCAPTCHA callback. Keep the website available for invitation links.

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
