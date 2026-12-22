# Screen catalog

Visual descriptions below are derived from JSX and styles, not rendered screenshots. Stable IDs identify user-visible states, not necessarily distinct navigation routes. All screens use portrait orientation (`app.json:6`).

## S00 — Startup splash
**Source:** `app.json:8–12`; `App.js:22–53,76–105`.
- Branding image `assets/debt-balance-splash.png`, cover resize, white background. Splash auto-hide is prevented at startup; explicit hide is scheduled after 500 ms on auth/profile events and dashboard mount.
- Auth state and profile document determine the next screen. A notification's `groupID` can be retained while the main stack is not loaded.
- No explicit network timeout or startup failure interface.

## S01 — Welcome / phone entry
**Source:** `screens/LoginScreen.js:10–42,67–112,140–198`; `App.js:114–117`.
- Headerless screen: blurred branded background, large white “Welcome” on green, instructions, phone field with country selector (default US), gradient blue/gray “Send Verification Code” button.
- Phone entry stores raw and formatted values; phone-input library validates. Button disabled until valid; visual progress is based on raw length / 10 rather than the selected country's required length.
- Submit invokes Firebase phone authentication with visible reCAPTCHA (D01). On success, switches to S02; on failure, red error text. Handler also has an invalid-number alert.
- No explicit loading spinner or resend countdown.

## S02 — Welcome / verification code
**Source:** `screens/LoginScreen.js:44–65,113–138`.
- Same header/background, instructions to enter SMS code, verification field, gradient Verify, Back.
- Verify enabled exactly when string length equals six; no explicit numeric-only filter. Keyboard submit calls confirmation without that length gate.
- Back clears verification ID, returning to phone entry; does not clear code or message. No separate resend action.
- Firebase credential sign-in; errors rendered inline. Successful auth leads to profile-based routing; attempted profile write has a code defect (F01).

## S03 — Set Up
**Source:** `screens/SetUpScreen.js:8–60,63–123`; `App.js:83–99,153–157`.
- Headerless, blurred background; large green-backed “Set Up”; text saying no account is connected to number; Name input; blue Create Account.
- Subscribes to `Users/{phoneNumber}` to populate name. Enter or button writes `{name, groups: []}` with `set`, not merge.
- No explicit nonblank/length validation or submit loading/error handling. Root profile listener switches to main stack after profile exists and has no pending writes.
- No back/sign-out control shown here.

## S04 — Dashboard
**Source:** `App.js:131–139`; `screens/GroupListScreen.js:15–150,218–349`.
- White background, green Dashboard title and left settings gear, vertically scrolling green-gradient rounded group rows, bottom-right plus FAB.
- Row title: other members in sorted phone-key order, appended while current title plus next name length <=30; subtitle is “and N more...” if names omitted, otherwise transaction count. Avatar or face pile (two visible faces); contact images matched using final ten digits. Balance badge red for negative, green otherwise; currency absolute.
- Groups loaded from profile's group IDs and live Firestore document listeners, sorted by descending transaction count (not date). Cancelled transactions count too. Tap group opens S06, passing group ID and faces. Gear -> S09. Plus -> S05.
- Empty list is blank except controls; no explicit loading/error state. Contact and notification permission requests occur here. Notification deep links can open S06 directly.

## S05 — Create Group modal
**Source:** `screens/GroupListScreen.js:24–30,72–115,152–216,288–295,328–349`.
- Slide-in transparent modal with white rounded card at roughly 70% height; searchable multi-select list of contact names with check/radio icons; Create Group button.
- Device contacts queried with phone, image and name. Exclude own number; remote eligibility check retains numbers with response exactly `true`, deduplicated by number. Raw contacts temporarily populate the same list before checks complete.
- Selected labels mapped to the first matching contact name, using its first phone entry. Button sends selected numbers plus own number to group-creation endpoint (B03). No group title, explicit minimum-member validation or duplicate-submit protection.
- Success closes modal; JSON error displays alert, then closes on OK. Network/parse failures lack a catch. Outside touch / system modal close dismiss; selected member state is not explicitly reset. Newly created groups expected to arrive via Firestore listeners; no explicit navigation into new group.

## S06 — Group Summary
**Source:** `App.js:146–151`; `screens/GroupSummary.js:16–152,265–367,369–437`.
- Route `Summary`, requires `groupUid`, optional faces. Header background red when current user's balance negative, green otherwise, white when null. Trash action at right. Default back navigation.
- Large absolute USD balance on curved branded background, red or green depending on sign. Horizontal card with members whose net balance has opposite sign to current user (zero current balance follows nonnegative branch). Member avatar/initials, name, full absolute net balance badge; explanatory lunch text.
- No opposite-sign members -> “Perfectly balanced ⚖”. This is a filtered-list empty message, not proof the entire group is balanced.
- Transaction history is reversed array order (not explicitly timestamp-sorted). Row shows sender, direction arrow, recipient names, description, amount and local date. Inactive rows show red sender and “(CANCELLED)”, always right arrow. Empty history -> “No transactions yet”.
- Eligible request rows have decline icon -> D04. Trash -> D02 or D03. Bottom-right cash FAB opens S07/S08. Contacts queried for local photos; implementation contains undefined helper reference (F03).
- No dedicated transaction detail, group settings, rename, add/remove member or settlement screen. No explicit missing/deleted-group handling. Loading check is based on string formatting, not document readiness (F06).

## S07 — Send an IOU
**Source:** `screens/GroupSummary.js:17–29,145–262,359–366`.
- One transaction modal, initially IOU mode. Teal card, slide transition; toggle `I O U` / `U O Me`, title “Send an IOU”, amount field initialized `$`, recipient dropdown when more than one other member, optional description (500 characters), Send button.
- One recipient only; automatically choose the only other member in a two-person group. Dropdown labels are member name and number.
- Amount regex requires leading `$`, digits, optional one comma-thousands group and at most two decimal places; validation uses Number after stripping `$`, requiring positive amount. Comma values can pass regex but fail numeric validation.
- Disabled Send when invalid. On success append transaction via Firestore arrayUnion and close. No explicit submission error, pending indicator or state reset.
- Outside tap / system close dismiss. Tapping inner card dismisses keyboard. Toggle to S08 without resetting amount, description or recipient state.

## S08 — Request Money
**Source:** `screens/GroupSummary.js:145–262`.
- Same modal as S07, toggle `U O Me`, title “Request Money”, amount requested label; multi-select dropdown when more than one other member, minimum selection 1. One other member -> automatically selected.
- Same amount and description validation. Writes transaction with `isIOU: false` and recipients array. Whether amount is per recipient or total split is not defined by frontend.
- Same send/dismiss behavior as S07. Recipient can later decline while eligible, which marks entire record inactive.

## S09 — Settings
**Source:** `App.js:140–145`; `screens/Settings.js:9–65,68–127`.
- Back header with no title; pale green gradient screen, large “Settings” title, editable Name, separator, pink Sign Out button.
- Live profile snapshot fills name. Keyboard Done updates `{name}`; no separate Save button, explicit success UI or validation.
- Sign Out obtains Expo push token, removes that token from profile `tokens`, then invokes Firebase sign-out. Token update rejection shows failure alert; token retrieval error only logged. Sign-out promise not explicitly awaited.
- No account deletion, profile photo editor, notification settings, privacy screen or currency preferences in this client. The newer group-service snapshot has a token-verified account deletion endpoint, but no caller in this frontend.

## Dialogs, prompts and overlays
| ID | Trigger | Content / actions | Source |
|---|---|---|---|
| D01 | Send verification code | Firebase visible reCAPTCHA modal; provider handles challenge | LoginScreen.js:29–35,103–107 |
| D02 | Trash when all balances zero | “Delete this group?” / delete for everyone; Delete or Cancel. Delete calls group document delete then back | GroupSummary.js:83–104 |
| D03 | Trash with any nonzero balance | “Cannot Delete Group”; explains non-zero balance restriction | GroupSummary.js:84–90 |
| D04 | Eligible request's close icon | “Decline transaction”; Decline or Cancel; sets whole transaction inactive | GroupSummary.js:329–349 |
| D05 | Invalid phone handler | “Invalid Phone Number!” (normally disabled button prevents it) | LoginScreen.js:20–25 |
| D06 | Group creation server error | Server's JSON `error`; OK closes modal | GroupListScreen.js:203–209 |
| D07 | Group deletion failure | “Something went wrong when deleting this group” | GroupSummary.js:96–98 |
| D08 | Token removal failure at sign-out | “Sign out failed. Try again when you have a better internet connection” | Settings.js:49–60 |
| D09 | Dashboard on nonphysical device | “Must use physical device for Push Notifications” | GroupListScreen.js:39–59 |
| D10 | Contact access | Native permission dialog on Dashboard and Summary if needed | GroupListScreen.js:72–78; GroupSummary.js:34–41 |
| D11 | Notification access | Native prompt if permission not already granted on physical device | GroupListScreen.js:39–68 |
| D12 | Foreground push | Top info flash message with title/body; tap opens Summary | App.js:55–68,160 |

Login and verification errors are inline, not separate routes. Platform keyboards, country selector, contact-list search and recipient dropdown are subordinate controls.

## U01 — Unused ProfilePicPicker
**Source:** `components/ProfilePicPicker.js:9–96`; no imports in reachable screens.
- Optional 150×150 preview; pick/change image button, native photo library, editing with 4:3 aspect, all media types, quality 1; progress bar on upload.
- Imperative `uploadImage()` returns null if no change, otherwise uploads selected blob to Firebase Storage `profile_pics/{uid}.JPG`, resolves download URL.
- No caller in this archive, no profile URL write or active route. Do not count as shipped accessible functionality based on this source alone.

## Screenshot capture checklist
Capture S00–S09 with representative synthetic data, including phone and code errors, setup, zero/positive/negative balances, empty dashboard/history, two-person and larger groups, each modal mode, cancelled and eligible/ineligible requests, confirmations and settings. Do not include real phone numbers, SMS codes, notification tokens or private transaction history in shared documentation. Record device/OS/build and permission state.
