Feature: Profile - sad path

  Scenario: A signed-in identity has no profile yet
    When I request my profile with a refreshed token
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: An invalid token does not reveal whether a profile exists
    When I request my profile with an invalid token
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"

  Scenario Outline: Reject an invalid profile patch
    Given I register the username "Alice"
    When I patch my profile with '<patch>'
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

    Examples:
      | patch                                  |
      | {}                                     |
      | {"name":"Alex","username":"new_name"}  |
      | {"username":"ab"}                      |
      | {"username":123}                       |
      | {"name":1.25}                          |
      | {"name":true}                          |
      | {"name":"  "}                          |
      | {"name":null,"username":"new_name"}    |
      | {"username":null,"name":"New Name"}    |
      | {"phoneNumber":"+12025550123"}         |

  Scenario: A username belongs to another account
    Given I register the username "Alice"
    When another user tries to register "Bob"
    Then the account is created
    When I patch my profile with '{"username":"BOB"}'
    Then the request is rejected with status 409 and code "CONFLICT"

  Scenario: A signed-in identity has no profile to edit
    When I patch my profile with '{"name":"Alice"}'
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: Registration, profile reads and edits share one request limit
    Given I register the username "Alice"
    When I request my profile with a refreshed token
    Then my username is "alice"
    When I patch my profile with '{"name":"Alice Smith"}'
    Then my profile has name "Alice Smith" and username "alice"
    When I request my profile with a refreshed token
    Then my username is "alice"
    When I request my profile with a refreshed token
    Then the request is rejected with status 429 and code "RATE_LIMITED"
    And the retry time is within one minute
