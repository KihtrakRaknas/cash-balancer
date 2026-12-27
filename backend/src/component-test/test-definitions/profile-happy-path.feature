Feature: Profile - happy path

  Scenario: The same Firebase user returns with a refreshed ID token
    Given I register the username "Alice"
    When I request my profile with a refreshed token
    Then my username is "alice"

  Scenario: Change the username and read it back
    Given I register the username "Alice"
    When I patch my profile with '{"username":"New_Name42"}'
    Then my profile has name "Name" and username "new_name42"
    When I request my profile with a refreshed token
    Then my username is "new_name42"

  Scenario: Change only the display name
    Given I register the username "Alice"
    When I patch my profile with '{"name":"Alice Smith"}'
    Then my profile has name "Alice Smith" and username "alice"

  Scenario: Use a username made entirely of digits
    Given I register the username "Alice"
    When I patch my profile with '{"username":"123"}'
    Then my username is "123"
