Feature: Create placeholder - sad path

  Scenario Outline: Reject invalid placeholder details
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    When I add a placeholder with '<details>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | details                        |
      | {}                             |
      | {"name":"  "}                  |
      | {"name":null}                  |
      | {"name":"Sam","active":false}  |
