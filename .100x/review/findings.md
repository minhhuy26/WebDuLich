## F1 [major] The consultation form on the ticket offers an invalid start time and an ambiguous date

Where: Paid reservation detail on a phone, consultation form below the ticket QR, booking_detail.html lines 272–273.
Evidence: The paid-ticket capture in .100x/shots/booking-workflows-final/payment-qr-mobile.png shows “08:00 - 17:30 T2-T7” beside a native month-first field. The service accepts starts through 17:00 because each appointment takes 30 minutes. The ticket form also lacks the explicit Vietnamese date shown on the standalone form. A customer can choose the advertised 17:30, or submit a valid date in the wrong month.
Fix: Use the standalone form's start-time guidance and Vietnamese date preview on the ticket form. Check the preview after editing the date in a month-first browser.

## Earlier findings check

Round 1 F1 - fixed, the SQL Server build passed 49 tests including pastDepartureClosesCheckoutAndPreventsTicketIssuanceEvenOnOlderHold.
Round 1 F2 - fixed, I opened the packaged /policies page and it directs customers to VNPAY Sandbox and explains when their ticket appears.
Round 2 F1 - fixed on the reported standalone form, whose edited December 8 field reads “10:30 · ngày 8 tháng 12 năm 2026” below the picker. F1 above covers the second entry point.
Round 2 F2 - fixed, the fresh admin-approved-desktop.png shows a dark title and readable booking codes for six reservations.
Round 2 F3 - fixed, appointment-narrow.png shows all three full navigation labels at 280 px, including “Hẹn Tư Vấn”.

## What is good

- The paid-ticket view brings the passenger, seat, departure, ticket number and QR together. The local browser run recorded a signed redirect, read-only return, verified IPN, and one QR after retry.
- The standalone booking works without a ticket, and the browser checks verified session-based access. Staff see both the approval and the ticket status, and the operator can download the CSV report.
- I opened the running consultation page and policies, examined the 15-size contact sheet and the individual folded, landscape and ultrawide views, then compared them with the latest workflow captures.
- A real provider transaction remains unverified. It needs merchant sandbox credentials and a registered, reachable HTTPS IPN address. The recorded browser payment used a locally signed callback.
- Commercial comparisons, licensing and public deployment fall outside the requested changes to this existing course project.

## Verdict

Ready to ship: no
Would the owner keep going: Yes, after correcting the appointment entry point passengers see beside their paid ticket.
Single most valuable change: Show the valid start-time range and the exact Vietnamese date beside that picker.
What I would cut first: Duplicate appointment guidance and formatting code across the two forms.
