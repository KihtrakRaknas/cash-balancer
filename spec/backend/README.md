# Backend architecture

Cash Balancer uses **Spring Boot** with **hexagonal architecture**, organized by feature.

- HTTP controllers call application services directly.
- The domain owns business rules and stays independent of Spring and Firebase.
- Each feature defines its own repository interfaces.

## Authentication

Clients use Firebase Authentication for anonymous sign-in, phone verification and token refresh. Send the Firebase ID token as a bearer token. Link phone credentials to the existing Firebase user to keep the same account.

Call `GET /api/v1/users/me` after sign-in. A `403 REGISTRATION_REQUIRED` response means the client can register with `POST /api/v1/users`. The backend maps the Firebase issuer and UID to an internal UUID.

The `local` profile skips Firebase Admin and rejects bearer tokens unless a test decoder is provided. For `qa` and `prod`, set `FIREBASE_PROJECT_ID` and configure Google Application Default Credentials.

App Clip phone sign-in still needs a physical-device test covering the reCAPTCHA callback. Keep the website available for invitation links.

## Spring profiles

| Profile | Environment | Storage |
|---|---|---|
| `local` (default) | Local development and tests | In memory. Data resets on restart. |
| `qa` | Quality assurance | Firebase |
| `prod` | Production | Firebase |

Set `SPRING_PROFILES_ACTIVE` to one profile, for example `SPRING_PROFILES_ACTIVE=qa`. Firestore stores user profiles in `qa` and `prod`.

## Image storage

For QA and production, set `FIREBASE_STORAGE_BUCKET` to the private bucket name without `gs://`. The credentials must support object creation, reading, deletion and V4 URL signing. Download links expire after 15 minutes.

## Component tests

Run from `backend`. Both modes use test JWTs and reset state between scenarios.

**In memory** (default)

```sh
./mvnw test -Dtest=CucumberTestSuite
```

**Firestore and Storage emulators** (requires the Firebase CLI)

```sh
firebase emulators:exec --config src/component-test/firebase.json --only firestore,storage --project demo-cash-balancer \
  './mvnw test -Dtest=CucumberTestSuite -Dcomponent.store=emulator'
```

The CLI starts and stops both emulators. To reuse running emulators, set `FIRESTORE_EMULATOR_HOST` and `FIREBASE_STORAGE_EMULATOR_HOST` to their respective `host:port` values and run the inner Maven command. Emulator mode requires both services and uses a separate demo project and bucket per scenario.

## Storage tests

Run `FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199 ./mvnw verify` from `backend` with the Firebase Storage emulator running. Each run uses a dedicated emulator bucket without credentials, verifies stored bytes and metadata, and clears the bucket after the suite. The test client uses resumable uploads because the emulator rejects the Java SDK’s multipart headers.

An unset or unreachable emulator falls back to Mockito. URL signing and provider failures always use Mockito.

## Firestore tests

Run `./mvnw verify` from `backend` to use Mockito. To use the Firestore emulator, run `FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 ./mvnw verify` with the emulator’s address. Tests use an isolated emulator project per test and fall back to Mockito if the emulator is unreachable at startup. Provider failure tests always use Mockito.

## More
- [Code structure](structure.md)
- [Firestore schema](firestore-schema.md)
- [Endpoints](endpoints.md)
- [Acceptance tests](acceptance-tests.md)
