Feature: Account registration - happy path

  Scenario: Register without a phone number
    When I try to register "Alice" without a phone number
    Then the account is created with username "alice"

  Scenario: Register after verifying a phone number
    When I try to register "Alice" after verifying my phone number
    Then the profile includes the verified phone number

  Scenario: Both fields are at their maximum length
    When I register with a username of 30 characters and a display name of 50 characters
    Then the account is created

  Scenario: A minimum-length username can mix letters, digits and underscores
    When I try to register "A_1" without a phone number
    Then the account is created with username "a_1"
