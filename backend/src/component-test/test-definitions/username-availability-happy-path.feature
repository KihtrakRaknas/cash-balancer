Feature: Username availability - happy path

  Rule: Anyone can check a username before registration

    Scenario: An unused username is available without signing in
      When I check the username "alex"
      Then the username is available

    Scenario: Username matching ignores case
      Given I register the username "Alice"
      When I check the username "ALICE"
      Then the username is taken

    Scenario: Checking a username does not reserve it
      When I check the username "alex"
      Then the username is available
      And I can register the username "Alex"

  Rule: Usernames can contain up to 30 characters

    Scenario: Check a username at the limit
      When I check a username of 30 characters
      Then the username is available
