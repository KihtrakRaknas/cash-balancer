Feature: Profile image - happy path

  Scenario: Upload a profile image
    Given I register the username "Alice"
    When I upload "JPEG" as my profile image
    Then the response status is 204
    And the response body is empty

  Scenario: Replace an existing image
    Given I register the username "Alice"
    When I upload "JPEG" as my profile image
    Then the response status is 204
    And the response body is empty
    When I upload "JPEG" as my profile image
    Then the response status is 204
    And the response body is empty

  Scenario: Delete an uploaded profile image
    Given I register the username "Alice"
    When I upload "JPEG" as my profile image
    Then the response status is 204
    And the response body is empty
    When I delete my profile image
    Then the response status is 204
    And the response body is empty

  Scenario: Delete a profile image when none exists
    Given I register the username "Alice"
    When I delete my profile image
    Then the response status is 204
    And the response body is empty
