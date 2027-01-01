Feature: Remove placeholder - happy path

  Scenario: Remove a placeholder with no outstanding payments
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    And I add a placeholder with '{"name":"Guest"}'
    When I remove the new placeholder
    Then the response status is 204
    And the response body is empty
