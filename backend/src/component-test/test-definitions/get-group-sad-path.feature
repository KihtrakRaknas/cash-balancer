Feature: Get group - sad path

  Scenario: A registered user requests a missing group
    Given I register the username "Alice"
    When I request group "831b24d9-637c-4f77-9085-317219a63dcc"
    Then the request is rejected with status 404 and code "NOT_FOUND"

  Scenario: An unregistered identity cannot look up a group
    When I request group "831b24d9-637c-4f77-9085-317219a63dcc"
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: Invalid group identifier
    Given I register the username "Alice"
    When I request group "invalid"
    Then the request is rejected with status 400 and code "INVALID_REQUEST"
