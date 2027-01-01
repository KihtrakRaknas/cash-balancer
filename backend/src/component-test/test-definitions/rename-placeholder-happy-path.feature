Feature: Rename placeholder - happy path

  Scenario: Renaming preserves the placeholder's identity
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    And I add a placeholder with '{"name":"Guest"}'
    When I rename the new placeholder with '{"name":"Sam"}'
    Then the response status is 200
    And the same placeholder is returned with the name "Sam"
