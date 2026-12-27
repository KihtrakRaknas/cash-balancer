Feature: Account registration - sad path

  Scenario Outline: Reject invalid username length or characters
    When I try to register "<username>" without a phone number
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | username |
      | ab       |
      | a.b      |
      | a b      |
      | álice    |


  Scenario: Usernames are unique regardless of case
    Given I register the username "Alice"
    When another user tries to register "ALICE"
    Then the request is rejected with status 409 and code "CONFLICT"

  Scenario: Missing registration credential
    When I try to register without credentials
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Invalid registration credential
    When I try to register "Alice" with an invalid credential
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario: Blank username
    When I try to register "  " without a phone number
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: A phone number cannot be supplied in the request body
    When I try to register with a self-reported phone number
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: Username exceeds 30 characters
    When I register with a username of 31 characters and a display name of 10 characters
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: Display name exceeds 50 characters
    When I register with a username of 10 characters and a display name of 51 characters
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: A refreshed token cannot create a second account
    Given I register the username "Alice"
    When I try to register again as "Bob" with a refreshed token
    Then the request is rejected with status 409 and code "CONFLICT"

  Scenario: A session cookie cannot authenticate registration
    When I try to register with only a session cookie
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"
