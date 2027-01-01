Feature: Group image - sad path

  Scenario Outline: Reject invalid group image uploads
    Given I register the username "Alice"
    And I create a group with '{"name":"Trip","currency":"USD"}'
    When I upload "<file>" as the group image
    Then the request is rejected with status <status> and code "<code>"

    Examples:
      | file           | status | code             |
      | wrong field    | 400    | INVALID_REQUEST  |
      | two images     | 400    | INVALID_REQUEST  |
      | oversized JPEG | 413    | IMAGE_TOO_LARGE  |
      | invalid JPEG   | 422    | VALIDATION_ERROR |

  Scenario: Delete the image of a missing group
    Given I register the username "Alice"
    When I delete the image for group "831b24d9-637c-4f77-9085-317219a63dcc"
    Then the request is rejected with status 404 and code "NOT_FOUND"

  Scenario: Delete a group image before registration
    When I delete the image for group "831b24d9-637c-4f77-9085-317219a63dcc"
    Then the request is rejected with status 403 and code "REGISTRATION_REQUIRED"
