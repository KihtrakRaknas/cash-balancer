Feature: List groups - happy path

  Scenario: A new account has no active groups
    Given I register the username "Alice"
    When I list my groups
    Then the group list is empty

  Scenario: A new account has no archived groups
    Given I register the username "Alice"
    When I list my groups with archived set to "true"
    Then the group list is empty
