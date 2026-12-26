# Backend

[OpenAPI](../api-spec/openapi.yaml) is the source of truth for the HTTP API. If code, tests or other documentation disagree, follow the spec.

Obtain explicit human approval before editing the OpenAPI spec. After an approved change, regenerate the HTTP interfaces and DTOs and align the implementation and tests.

## Code style

All interfaces and public methods require JavaDoc describing their purpose and behavior. Include `@param` for each parameter and type parameter, and `@return` describing the return type and value for every non-void method.

Constructors that only inject dependencies do not require JavaDoc.

Inherited JavaDoc satisfies this requirement. Use explicit `{@inheritDoc}` when overriding methods from generated code so readers know where to find the documentation. For handwritten interfaces, omit standalone `{@inheritDoc}` comments.

Repository ports explicitly declare expected exceptions in method signatures, including unchecked exceptions, and document each failure condition with `@throws`. Adapters translate provider errors into application exceptions and preserve the original cause.

Prefer `Optional<T>` over `null` wherever it can represent an absent value, including in record components and method return types.

## Test style

Every implementation must have unit tests for each public method. Mirror the source package under `src/test/java` and name the test file after the implementation with `Tests` appended, for example `FirestoreUserRepositoryTests.java`.

Group multiple tests for a method in a JUnit `@Nested` class named after the method in PascalCase, for example `FindById`. If a method has only one test, put it directly in the outer test class.

Declare the class under test and its mocked dependencies as fields on the test class. Annotate each mocked dependency with Mockito’s `@Mock`. Use `@InjectMocks` when Mockito can supply all dependencies, or initialize the subject in `@BeforeEach` when it needs explicit setup.

Declare fixed, immutable test data as class-level `private static final` constants named in `UPPER_SNAKE_CASE`. Create mutable fixtures separately for each test.
