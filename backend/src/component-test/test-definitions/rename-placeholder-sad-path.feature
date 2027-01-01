Feature: Rename placeholder - sad path

  Background:
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'

  Scenario: A linked account cannot be renamed as a placeholder
    When I try to rename my linked membership as a placeholder
    Then the request is rejected with status 409 and code "CONFLICT"

  Scenario: A missing placeholder cannot be renamed
    When I try to rename a missing placeholder
    Then the request is rejected with status 404 and code "NOT_FOUND"

  Scenario Outline: Reject invalid placeholder renames
    Given I add a placeholder with '{"name":"Guest"}'
    When I rename the new placeholder with '<patch>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | patch                         |
      | {}                            |
      | {"name":null}                 |
      | {"name":"  "}                 |
      | {"name":"Sam","active":false} |
