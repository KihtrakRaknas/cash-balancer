# Receipt creation and extraction

### Confirmed requirements

**REC-01.** A creator can scan a receipt on their device. The extraction should identify line items and prices and, where applicable, merchant, date, subtotal, tax, tip, discounts and total. The user can review and correct extraction before saving.

**REC-02.** On-device processing is required. Apple Vision/VisionKit and Apple's on-device Foundation Models framework are candidate tools for OCR and structured interpretation. These are implementation candidates, not mandatory framework selections. If the on-device language model is unavailable, conventional local OCR/parsing and manual correction should remain possible. No receipt image needs to be sent to an external AI service.

**REC-03.** Require the creator to specify the receipt's participants when creating it. Participants are the people eligible to share receipt costs; the payer is not automatically assumed to be every participant.

**REC-04.** Each line item can be assigned to one or more receipt participants. Multiple assignees split that item equally. A line item may also remain unassigned.

**REC-05.** The creator may save an incomplete receipt. No separate receipt-wide finalization/confirmation button is required.

**REC-06.** Allocate shared tax, tip and discounts proportionally to each participant's item subtotal. Use deterministic cent rounding so the sum of allocated amounts equals the receipt total exactly. The exact treatment of item-specific discounts, service charges, mixed tax rates and nonpositive subtotals remains open.

Related: [Allocation and resolution](allocation.md) · [Collaboration](collaboration.md) · [Back to revamp index](README.md)
