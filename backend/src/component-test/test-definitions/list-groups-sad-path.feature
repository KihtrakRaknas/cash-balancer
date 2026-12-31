Feature: List groups - sad path

  Scenario: A signed-in identity has no account
    When I list my groups
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Invalid archive filter
    Given I register the username "Alice"
    When I list my groups with archived set to "invalid"
    Then the request is rejected with status 400 and code "INVALID_REQUEST"
