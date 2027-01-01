Feature: Group image - happy path

  Background:
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'

  Scenario: Upload a group image
    When I upload "JPEG" as the group image
    Then the response status is 204
    And the response body is empty
    When I retrieve the group after uploading its image
    Then the group includes a temporary image URL

  Scenario: Replace a group image
    When I upload "JPEG" as the group image
    Then the response status is 204
    When I upload "JPEG" as the group image
    Then the response status is 204
    And the response body is empty

  Scenario: Delete an uploaded group image
    When I upload "JPEG" as the group image
    Then the response status is 204
    When I delete the group image
    Then the response status is 204
    And the response body is empty

  Scenario: Delete a group image when none exists
    When I delete the group image
    Then the response status is 204
    And the response body is empty
