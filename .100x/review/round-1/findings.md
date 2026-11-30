## F1 [major] A late payment can issue a ticket after the flight leaves
Where: src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:103 and src/main/java/com/dulich/ticketmanagement/service/impl/PaymentServiceImpl.java:109
Evidence: A flight leaving at 10:00 passes the fare and air-strategy checks at 09:59. The hold then lasts until 10:14. A signed success received at 10:02 reaches `issueVnpayTickets`, whose eligibility check at line 180 tests only the hold deadline and ticket states. The customer receives an unusable ticket. This is a code-path finding.
Fix: Cap the hold and gateway expiry at departure. Enforce the earlier of departure and hold expiry for existing reservations at checkout and IPN. Record late collections for reconciliation without issuing tickets. Check this boundary with an AIR reservation regression.

## F2 [minor] Customer instructions still promise the removed simulated-payment action
Where: src/main/resources/templates/policy/policies.html:52 and src/main/resources/templates/fragments/footer.html:138
Evidence: The payment policy instructs customers to select a method and click “Mô phỏng thanh toán” to issue tickets. The current booking screen offers a VNPAY Sandbox redirect and states that tickets are issued after gateway confirmation. The old instruction remains linked from the footer.
Fix: Update the policy and footer labels to describe sandbox checkout and confirmation.

## What is good

- The observed local schedule route returned HTTP 200. The current booking screenshot showed the issued e-ticket and QR, and the operator dashboard screenshot showed two distinct CSV exports.
- The shared consultation schedule lock serializes overlapping assignments across both booking paths. During review the linked consultation status path was updated to prohibit premature completion and the third-party agent view was restricted for standalone consultations.
- Signed callback verification, amount verification and a database reservation lock precede issuance. An independently verified on-provider transaction was outside this review because merchant credentials were unavailable. The parent ran the SQL Server suite.
- A separate clean installation, landscape visual checks, load testing and console profiling were outside this code round. The local server and screenshots were shared with the parent.

## Verdict
Ready to ship: no
Would the owner keep going: Yes, after a departure-boundary check is added.
Single most valuable change: Reconcile gateway collections received after departure without issuing an unusable ticket.
What I would cut first: The obsolete simulated-payment instructions.
