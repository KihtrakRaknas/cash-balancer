Feature: List groups - happy path

  Scenario: A new account has no active groups
    Given I register the username "Alice"
    When I list my groups
    Then the group list is empty

  Scenario: A new account has no archived groups
    Given I register the username "Alice"
    When I list my groups with archived set to "true"
    Then the group list is empty

  Scenario: A newly created group appears in the active group list
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    When I list my groups
    Then my group list contains only "Trip"
