Feature: Update group - happy path

  Background:
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","description":"Summer","currency":"USD"}'

  Scenario: Renaming a group preserves its description
    When I update the newly created group with '{"name":" Travel "}'
    And I retrieve the updated group
    Then the group name is "Travel" and the description is "Summer"

  Scenario: Change the name and description together
    When I update the newly created group with '{"name":"Travel","description":" Winter "}'
    Then the response status is 200
    And the group name is "Travel" and the description is "Winter"

  Scenario Outline: Clear the group description
    When I update the newly created group with '{"description":<value>}'
    And I retrieve the updated group
    Then the group has no description

    Examples:
      | value |
      | null  |
      | "  "  |

  Scenario: Disable payment simplification
    When I update the newly created group with '{"settings":{"simplifyPayments":false}}'
    And I retrieve the updated group
    Then payment simplification is disabled
