Feature: Create placeholder - happy path

  Background:
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'

  Scenario: Create an active placeholder
    When I add a placeholder with '{"name":"Sam"}'
    Then the response status is 201
    And the response contains an active placeholder named "Sam"

  Scenario: A new placeholder starts with a zero balance
    When I add a placeholder with '{"name":"Sam"}'
    Then the new placeholder appears in the group with a zero balance
