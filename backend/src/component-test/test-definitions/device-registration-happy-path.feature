Feature: Device registration - happy path

  Scenario: Register an installation for push notifications
    Given I register the username "Alice"
    When I register my device with '{"token":"original","platform":"ios"}'
    Then the response status is 204
    And the response body is empty

  Scenario: Replace the token for the same installation
    Given I register the username "Alice"
    When I register my device with '{"token":"original","platform":"android"}'
    Then the response status is 204
    When I register my device with '{"token":"replacement","platform":"android"}'
    Then the response status is 204
    And the response body is empty

  Scenario: Unregister an installation
    Given I register the username "Alice"
    When I register my device with '{"token":"original","platform":"ios"}'
    Then the response status is 204
    When I unregister my device
    Then the response status is 204
    And the response body is empty

  Scenario: Unregister an installation with no registration
    Given I register the username "Alice"
    When I unregister my device
    Then the response status is 204
    And the response body is empty
