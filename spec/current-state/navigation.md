# Navigation and user flows

Source: `App.js:22–161`; modal and button handlers in respective screen files.

```mermaid
flowchart TD
  Start[S00 Splash] --> Auth{Authenticated?}
  Auth -->|No| Phone[S01 Phone entry]
  Phone --> Captcha[D01 reCAPTCHA]
  Captcha --> Code[S02 SMS code]
  Code -->|Back| Phone
  Code -->|Auth succeeds| Profile{Profile document exists?}
  Auth -->|Yes| Profile
  Profile -->|No| Setup[S03 Set Up]
  Setup -->|Profile committed| Dash[S04 Dashboard]
  Profile -->|Yes, no pending writes| Dash
  Dash --> Settings[S09 Settings]
  Settings -->|Sign out succeeds| Phone
  Dash --> Create[S05 Create Group modal]
  Create -->|Close| Dash
  Dash --> Summary[S06 Group Summary]
  Summary -->|Back or successful deletion| Dash
  Summary --> IOU[S07 Send an IOU]
  IOU <--> Request[S08 Request Money]
  IOU -->|Close or successful send| Summary
  Request -->|Close or successful send| Summary
  Summary --> Delete[D02 Delete confirmation]
  Summary --> Decline[D04 Decline confirmation]
  Decline --> Summary
  Delete -->|Cancel| Summary
  Delete -->|Success| Dash
```

## Route contract
| React Navigation route | Component | Params | Gate |
|---|---|---|---|
| LoginScreen | LoginScreen.js | none | not signed in (also initial null) |
| SetUpScreen | SetUpScreen.js | none | authenticated, profile not confirmed |
| Dashboard | GroupListScreen.js | none | authenticated, profile confirmed |
| Settings | Settings.js | none | main stack |
| Summary | GroupSummary.js | groupUid required, faces optional | main stack |

S02 is conditional JSX within LoginScreen; S05 and S07/S08 are React Native Modal components, not stack routes. `userAccountSetUp` initially null and isn't reset explicitly on sign-out, so transitional routing can differ from conceptual diagram. The root does not await authentication before rendering the login stack beneath splash.

## Notification entry points
`App.js:28–73`, `GroupListScreen.js:32–36`: tapping system notification reads `content.data.groupID`; if main stack not loaded it stores ID, and Dashboard consumes it on mount; if loaded it navigates immediately. Foreground notification displays a flash message with tap handler that navigates to Summary. No validation of group ID or explicit membership check here; archived rules require group membership for group reads; deployed rules unverified. No separate notification inbox. Cold-start notification behavior needs runtime validation.

## Main journeys
- Returning user: auth/profile -> Dashboard -> Summary -> transaction modal -> send -> Summary updates via snapshot.
- New user: phone -> reCAPTCHA -> SMS -> setup -> Dashboard -> contact permission -> create group -> Dashboard listener update. Login defect and backend availability can prevent this in practice.
- Dispute: Summary -> eligible request close icon -> confirmation -> array update -> cancellation reflected by snapshot.
- Delete: Summary trash -> zero-balance validation -> confirm -> delete -> back.
- Sign out: Settings -> remove current device push token -> auth sign-out -> Login.
