# Backend

[OpenAPI](../api-spec/openapi.yaml) is the source of truth for the HTTP API. If code, tests or other documentation disagree, follow the spec.

Obtain explicit human approval before editing the OpenAPI spec. After an approved change, regenerate the HTTP interfaces and DTOs and align the implementation and tests.

## Domain folder

Put business concepts, value objects, and the rules that govern them in each feature’s `domain/` folder. For example, `Group` owns membership and balances. Keep domain code independent of application services, adapters, Spring, and generated API types.

Adapters can use application types directly. Keep results assembled for a specific use case in `application/`, such as `GroupSummaryItem`, which combines group data with the requesting user’s pending review count and signed image URLs. Keep HTTP and storage mappings in their respective adapters.

## Code style

Build features incrementally in their intended services and classes. Do not create temporary services or classes to isolate an endpoint or work around unfinished dependencies.

Declare local variables with explicit types. Avoid `var`.

Prefer Lombok’s `@Builder` when a long constructor call makes the purpose of each argument difficult to infer, especially with repeated types or boolean flags. Put each builder field on its own line.

When calling `Map.of()` with multiple entries, put each key-value pair on its own line and the closing parenthesis on a separate line.

Use descriptive method names that state the action and what the method returns or changes. Distinguish related operations, such as `updateProfileText` and `updateProfileImage`. Make important failure behavior clear when it affects the caller, as in `getUserDocumentOrThrow`.

Name injected bean fields and constructor parameters after their declared type in lower camel case, for example `FirestoreUserRepository firestoreUserRepository`.

All interfaces and non-private methods require JavaDoc describing their purpose and behavior. This includes public, protected and package-private methods, both static and instance. Include `@param` for each parameter and type parameter, and `@return` describing the return type and value for every non-void method.

Constructors that only inject dependencies do not require JavaDoc.

Inherited JavaDoc satisfies this requirement. Use explicit `{@inheritDoc}` when overriding methods from generated code so readers know where to find the documentation. For handwritten interfaces, omit standalone `{@inheritDoc}` comments.

Repository ports explicitly declare expected exceptions in method signatures, including unchecked exceptions, and document each failure condition with `@throws`. Adapters translate provider errors into application exceptions and preserve the original cause.

Prefer `Optional<T>` over `null` wherever it can represent an absent value, including in record components and method return types.

### Converters

Use Spring’s `Converter<S, T>` for adapter mappings. Name each class `SourceToTargetConverter`, for example `UserProfileToProfileConverter`. Register it as a `@Component` and inject it through the consumer’s constructor.

When mapping optional fields, prefer explicit `if` blocks over inline `ifPresent` lambdas that modify the target.

Test each converter independently and mock it in the consumer’s unit tests.

## Test style

Every implementation must have unit tests for each public method. Mirror the source package under `src/test/java` and name the test file after the implementation with `Tests` appended, for example `FirestoreUserRepositoryTests.java`.

Group multiple tests for a method in a JUnit `@Nested` class named after the method in PascalCase, for example `FindById`. If a method has only one test, put it directly in the outer test class.

Add a one-line JavaDoc comment above each test method’s annotations explaining what the test verifies.

Call the method under test directly in each test. Helpers may prepare fixtures and inputs, but must not wrap the call being tested.

Declare the class under test and its mocked dependencies as fields on the test class. Annotate each mocked dependency with Mockito’s `@Mock`. Always annotate the class-under-test field with Mockito’s `@InjectMocks`.

Declare fixed, immutable test data as class-level `private static final` constants named in `UPPER_SNAKE_CASE`. Give constants descriptive names that reflect their role in the test. Prefix constants used exclusively as expected results with `EXPECTED_`, for example `EXPECTED_VERSIONED_PROFILE`. Create mutable fixtures separately for each test.
