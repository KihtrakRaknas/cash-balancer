Feature: Create group - sad path

  Scenario: An unregistered identity cannot create a group
    When I create a group with '{"name":"Trip","currency":"USD"}'
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: An unsupported group currency fails validation
    Given I register the username "Alice"
    When I create a group with '{"name":"Trip","currency":"ZZZ"}'
    Then the request is rejected with status 422 and code "VALIDATION_ERROR"

  Scenario Outline: Reject invalid group details
    Given I register the username "Alice"
    When I create a group with '<details>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | details                                      |
      | {"name":"  ","currency":"USD"}               |
      | {"name":"\u2003","currency":"USD"}           |
      | {"currency":"USD"}                           |
      | {"name":"Trip"}                              |
      | {"name":"Trip","currency":"usd"}             |
      | {"name":"Trip","currency":"USD","members":[]} |
