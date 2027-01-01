Feature: Create group - happy path

  Scenario: The creator is the only active member of a new group
    Given I register the username "Alice"
    When I create a group with '{"name":"Trip","currency":"USD"}'
    Then the response status is 201
    And I am the only member of the group

  Scenario: A new group starts with zero balances and no payments
    Given I register the username "Alice"
    When I create a group with '{"name":"Trip","currency":"USD"}'
    Then the group has no outstanding balances or payments

  Scenario: A new group simplifies payments by default
    Given I register the username "Alice"
    When I create a group with '{"name":"Trip","currency":"USD"}'
    Then payment simplification is enabled

  Scenario: The creator can disable payment simplification
    Given I register the username "Alice"
    When I create a group with '{"name":"Trip","currency":"USD","settings":{"simplifyPayments":false}}'
    Then payment simplification is disabled

  Scenario: Group name and description are trimmed
    Given I register the username "Alice"
    When I create a group with '{"name":" Trip ","description":" Summer ","currency":"EUR"}'
    Then the group name is "Trip" and the description is "Summer"
