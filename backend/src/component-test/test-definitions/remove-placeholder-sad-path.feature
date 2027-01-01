Feature: Remove placeholder - sad path

  Background:
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'

  Scenario: A registered member cannot be removed as a placeholder
    When I try to remove my linked membership as a placeholder
    Then the request is rejected with status 409 and code "CONFLICT"

  Scenario: A missing placeholder cannot be removed
    When I try to remove a missing placeholder
    Then the request is rejected with status 404 and code "NOT_FOUND"
