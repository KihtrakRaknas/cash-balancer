Feature: Get group - happy path

  Scenario: The creator can retrieve the newly created group
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    When I request the newly created group
    Then the retrieved group matches the created group
