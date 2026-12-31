Feature: Profile image - sad path

  Scenario: Reject wrong field
    Given I register the username "Alice"
    When I upload "wrong field" as my profile image
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: Reject two images
    Given I register the username "Alice"
    When I upload "two images" as my profile image
    Then the request is rejected with status 400 and code "INVALID_REQUEST"

  Scenario: Reject invalid JPEG
    Given I register the username "Alice"
    When I upload "invalid JPEG" as my profile image
    Then the request is rejected with status 422 and code "VALIDATION_ERROR"

  Scenario: Reject oversized JPEG
    Given I register the username "Alice"
    When I upload "oversized JPEG" as my profile image
    Then the request is rejected with status 413 and code "IMAGE_TOO_LARGE"

  Scenario: Reject large multipart file
    Given I register the username "Alice"
    When I upload "large multipart file" as my profile image
    Then the request is rejected with status 413 and code "IMAGE_TOO_LARGE"

  Scenario: Reject an upload before registration
    When I upload "JPEG" as my profile image
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: Delete a profile image before registration
    When I delete my profile image
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"

  Scenario: Delete a profile image without credentials
    When I delete my profile image without credentials
    Then the request is rejected with status 401 and code "UNAUTHENTICATED"
