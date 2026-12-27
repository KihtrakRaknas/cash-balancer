Feature: Device registration - sad path

  Scenario: Register a device without credentials
    When I register my device without credentials
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Register a device before creating an account
    When I register my device with '{"token":"original","platform":"ios"}'
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario Outline: Reject an invalid installation UUID
    Given I register the username "Alice"
    When I register a device with installation ID "<deviceId>"
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | deviceId   |
      | not-a-uuid |
      | 1-2-3-4-5  |

  Scenario Outline: Reject invalid registration details
    Given I register the username "Alice"
    When I register my device with '<registration>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | registration                                         |
      | {"platform":"ios"}                                   |
      | {"token":"original"}                                 |
      | {"token":"","platform":"ios"}                        |
      | {"token":"original","platform":""}                   |
      | {"token":123,"platform":"ios"}                       |
      | {"token":"original","platform":"ios","userId":"Bob"} |
