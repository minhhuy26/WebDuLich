## F1 [major] The appointment picker can reverse the apparent month and day
Where: Public appointment form, 390 px, default time on an English-format browser.
Evidence: The running /appointments/schedule returns preferredDate=2026-12-01T09:00. D:/BT/Web-Du-Lich/.100x/review/appointment-mobile.png shows “12/01/2026 09:00 AM” with no written month or date preview. A Vietnamese visitor can read that as 12 January. The confirmation uses day-first dates.
Fix: Show the selected day in Vietnamese with a written month under the native picker, including before the first interaction. A preview is already present in the latest source. Recheck the packaged page and its initial and edited values.

## F2 [minor] Staff headings and reservation identifiers fade into white
Where: Operator reservation list, dashboard headings and linked booking codes, 1440 px.
Evidence: D:/BT/Web-Du-Lich/.100x/review/admin-approved-desktop.png shows pale text in the page title and first table column. The mint foreground #8dd3bb has 1.73:1 contrast on white. A staff member comparing several similar codes has to read the lowest-contrast column.
Fix: Use the existing dark text or a dark green for headings and identifiers in all three staff views. Keep the lighter mint on borders and fills.

## F3 [minor] The narrowest phone clips the current navigation label
Where: Public appointment form, 280 × 653, initial state.
Evidence: D:/BT/Web-Du-Lich/.100x/review/fold-narrow-280x653-3x__initial.png shows only “Hẹn” at the right edge. The other two navigation labels fit and there is no visible indication that the row scrolls.
Fix: Allow the links to wrap or abbreviate their labels at this width so the full active destination can be read.

## Earlier findings check

Round 1 F1 - fixed, the saved executable PaymentServiceTest result contains a passing pastDepartureClosesCheckoutAndPreventsTicketIssuanceEvenOnOlderHold case. This UI review did not rerun the SQL suite.
Round 1 F2 - fixed, the live /policies returned 200 and contains “Tiếp tục đến VNPAY”. The final payment screenshot also names VNPAY Sandbox in the footer.

## What is good

- A held order now has a payment shortcut within the first phone screen. After confirmation, the seat, ticket number and QR appear together.
- The standalone consultation confirmation shows the reference, requested time, named consultant and next contact method.
- Operations staff can distinguish ticket issue from approval and see who approved an order. The two report downloads explain which date each uses.
- Reviewed the fifteen-size appointment contact sheet, individual narrow, landscape and ultrawide captures, and both sets of payment, consultation and administration workflow images. Offline recovery, motion, screen-reader output, and external gateway behavior were outside the evidence available in this round.

## Verdict

Ready to ship: no
Would the owner keep going: Yes, after verifying the selected appointment date is unambiguous on the packaged site.
Single most valuable change: Tell the customer the exact Vietnamese date and time before the booking is submitted.
What I would cut first: The customer newsletter panel on internal staff screens.
