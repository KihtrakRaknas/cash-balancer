Feature: Device registration - sad path

  Scenario: Register a device without credentials
    When I register my device without credentials
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Register a device before creating an account
    When I register my device with '{"token":"original","platform":"ios"}'
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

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

  Scenario: Unregister a device without credentials
    When I unregister my device without credentials
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Unregister a device before creating an account
    When I unregister my device
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: Unregister a device with an invalid installation UUID
    Given I register the username "Alice"
    When I unregister a device with installation ID "1-2-3-4-5"
    Then the request is rejected with status 400 and code "INVALID_REQUEST"
