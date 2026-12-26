Feature: Non-API security - sad path

  Scenario: Other management endpoints are blocked
    When I request "/actuator/info" without credentials
    Then access is forbidden without an HTTP Basic challenge
