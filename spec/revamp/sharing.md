# Receipt sharing and guest participation

**SHARE-01.** A creator can share a receipt link, including via iMessage.

**SHARE-02.** On supported iOS devices, an Apple App Clip is the intended low-friction native entry experience; opening a shared receipt should not require installing the full application. The exact invocation experience and App Clip implementation must be verified during technical design.

**SHARE-03.** App Clip participants sign in with a verified phone number before responding to an invitation. They should be able to view the shared receipt, claim items, review their share and save permitted changes. A shared link must not grant access to unrelated groups, profiles or transactions.

**SHARE-04.** Store balances against a stable user ID. After App Clip data is cleared, signing in again must restore the same identity and permitted balances. The full app also supports signing in without a phone number.

**SHARE-05.** Inviting a new person creates a group placeholder for immediate use in transactions. Acceptance replaces its UUID with the user’s UUID and preserves all assignments and balances. Rejection or no response leaves the placeholder intact.

**SHARE-06.** Group members can remove a placeholder from the member list only when its balance is zero. Delete only the group membership. Keep the placeholder’s UUID and name so past transactions still identify the participant.

**Suggested App Clip copy**

> Verify your phone number so we can show your balance when you come back, even if your App Clip data is cleared. Prefer not to share your number? Download the full app to sign in another way.

**Proposed fallback:** responsive web receipt experience on Android and when an App Clip is unavailable. Exact platform support and scope remain to be approved.

Related: [Collaboration](collaboration.md) · [Open decisions](open-decisions.md) · [Back to revamp index](README.md)
