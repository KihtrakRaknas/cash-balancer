Feature: Username availability - sad path

  Scenario Outline: Reject invalid username length or characters
    When I check the username "<username>"
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | username |
      | ab       |
      | a.b      |
      | a b      |
      | álice    |


  Rule: A username is required

    Scenario: Missing username
      When I check availability without a username
      Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Scenario: Blank username
      When I check the username "  "
      Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Rule: Usernames can contain up to 30 characters

    Scenario: Check a username over the limit
      When I check a username of 31 characters
      Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Rule: The limit applies per address across usernames

    Scenario: Changing the username after reaching the limit
      Given I have used my allowance checking "alice"
      When I check the username "bob"
      Then the request is rejected with status 429 and code "RATE_LIMITED"
      And the retry time is within one minute
