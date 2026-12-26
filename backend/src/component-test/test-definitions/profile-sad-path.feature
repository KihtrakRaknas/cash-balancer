Feature: Profile lookup - sad path

  Scenario: A signed-in identity has no profile yet
    When I request my profile with a refreshed token
    Then the request is rejected with status 404 and code "NOT_FOUND"

  Scenario: An invalid token does not reveal whether a profile exists
    When I request my profile with an invalid token
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"
