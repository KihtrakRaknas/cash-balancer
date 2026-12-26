# Verify your number

## Content

The receipt shows the outline, **Verify your number**, the destination phone number and six code boxes. **Resend code** appears below the boxes, followed by **Verify** and **Back**.

## Actions leading here

After **Send verification code** on [Welcome](../welcome/README.md) successfully requests a code, the verification receipt prints from the fixed slot. It pushes Welcome up on the same strip. A dashed zigzag perforation separates the sections. The visible part of Welcome fades and becomes noninteractive.

## Where each action leads

- **Verify** with a valid code opens [Dashboard](../dashboard/README.md) for an existing account or prints [Registration](../registration/README.md) beneath verification for a new number.
- An invalid code keeps the user here and shows an inline error.
- **Resend code** requests another code for the same number without printing another receipt.
- **Back** rips the current receipt off the slot (keeping the slot anchored) and prints a fresh [Welcome](../welcome/README.md) receipt with the entered number preserved so the user can edit it or skip phone setup.
