Feature: Non-API security - happy path

  Scenario: A health probe needs no credentials
    When I request "/actuator/health" without credentials
    Then the health check succeeds
