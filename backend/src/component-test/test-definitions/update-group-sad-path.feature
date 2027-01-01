Feature: Update group - sad path

  Scenario Outline: Reject invalid group edits
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    When I update the newly created group with '<patch>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | patch                                 |
      | {}                                    |
      | {"name":null}                         |
      | {"name":" "}                          |
      | {"currency":"EUR"}                    |
      | {"settings":{}}                       |
      | {"settings":null}                     |
      | {"settings":{"simplifyPayments":null}} |
