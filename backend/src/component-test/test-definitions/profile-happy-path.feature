Feature: Profile lookup - happy path

  Scenario: The same Firebase user returns with a refreshed ID token
    Given I register the username "Alice"
    When I request my profile with a refreshed token
    Then my username is "Alice"
