# Review brief. Hoàn thiện thanh toán, tư vấn và quản trị
Round 1 of 3. Lens: the code and how it behaves.

Another AI model built this and thinks it is good. Its owner is about to decide whether to publish it and put their name on it, for the people it is meant for. Your question: is this ready to ship? Be brutal. Do not soften, balance or praise to be polite. Shipping may mean a paid product, a free tool, an open-source or MIT-licensed project or a skill other people install. Never count the lack of a price, payments, a business model or a sales route against it unless the asks name one. Every flaw you miss comes back as a bug report, a bad review or a lost user. If you would not use it or recommend it to the person it is for, say that first. You see differently from the model that built it. Use that.

## This round

Round 1 of 3. Judge the code and how it behaves and stay on it. A problem from another lens counts only when it is a blocker. A later round covers the rest.

## Ground rules

- Run it. Reading code is not a review.
- When the product has a screen, judge with your eyes. Open the contact sheet, then the single full-size screenshots: the smallest phone, the landscape phone and the widest desktop. Never judge a screen from its code, and never from counts alone. If you cannot see images, say so as your first finding with severity blocker.
- Write only D:\BT\Web-Du-Lich\.100x\review\findings.md, plus screenshots under D:\BT\Web-Du-Lich\.100x\review. Do not edit source, install packages, commit, deploy or push.
- Never play sound on this machine. Keep audio muted in every browser you drive.
- Run at most one dev server, with the command below. Stop it when you finish.
- Do not start subagents.
- Do not ask the owner questions. Decide, and write the assumption into the findings file.
- You have 90 minutes. Write a first findings.md within 15 minutes and keep it current, so a timeout loses nothing.

## What was asked

Sửa giúp tôi cả 3 phần đó trong web cho đúng đề, ưu tiên thanh toán sandbox trước rồi đến đặt lịch tư vấn và chức năng quản trị.
Sử dụng skill [$100x](C:\Users\Admin\AppData\Roaming\npm\node_modules\100x-engineer-skill\skills\100x\SKILL.md)

Goal. Hoàn thiện thanh toán sandbox, đặt hẹn tư vấn và thao tác quản trị trên web đặt vé máy bay và tàu hỏa.

Asks ledger.
- [ ] 1. Tạo yêu cầu VNPAY Sandbox có chữ ký và xác minh IPN trước khi xác nhận. Kiểm thử SQL Server kiểm tra thành công, thất bại, lặp và nhả ghế.
- [ ] 2. Đặt lịch tư vấn không cần mã đơn, kiểm tra giờ làm, giới hạn văn phòng và lịch nhân viên. Kiểm thử tạo, xung đột và hiển thị mã hẹn.
- [ ] 3. Cho Operator/Admin phê duyệt đơn độc lập và xuất CSV doanh thu, vận hành theo khoảng ngày. Kiểm tra quyền và dữ liệu CSV.
- [ ] 4. Kiểm tra đóng gói và thao tác chính trên trình duyệt, ghi rõ phạm vi đã chạy.
- [ ] 5. Cập nhật README về cấu hình sandbox, URL IPN và các bảng bổ sung.

Assumptions the builder made instead of asking.
- VNPAY Sandbox dùng phương thức lựa chọn đã có. Vận hành thực tế cần mã website, khóa ký và địa chỉ HTTPS nhận IPN.
- Giờ lịch hẹn theo giờ Việt Nam. Lịch văn phòng mặc định và lịch riêng theo ngày được cấu hình bởi nhân viên có quyền.
- Báo cáo xuất CSV UTF-8. Phê duyệt chỉ là nghiệp vụ nội bộ.

## What matters most for this product

Moment. Khách nhìn thấy vé điện tử sau khi VNPAY xác nhận thanh toán.
Must not break. properties. Vé và QR chỉ phát hành một lần với IPN thành công hợp lệ và ghế còn giữ. Kiểm thử hồi quy với cả hai loại vé.
The builder's focus. - IPN có phát hành sai vé khi phản hồi đến muộn, bị lặp hoặc sai số tiền không?
- Hai lượt hẹn trùng giờ có thể được giao cùng nhân viên không?
- Nhân viên chỉ duyệt hồ sơ và CSV phản ánh đúng trạng thái thanh toán thực tế không?
The builder's own rules. Check that the product keeps them.
- Thực hiện tích hợp VNPAY Sandbox trước, sau đó mở rộng tư vấn và quản trị.
- Phát hành vé sau khi đã xác minh kết quả của cổng và đơn còn đủ điều kiện giữ ghế.
- Giữ quyền xem đơn theo phiên đặt vé hoặc vai trò đang có.
- Giữ khả năng đọc lịch tư vấn đã lưu theo đơn cũ.
- Tách phê duyệt của nhân viên khỏi xác nhận thanh toán và lưu người duyệt, thời điểm duyệt.
Out of scope, and what the product says it cannot do. Do not ask for these, and check it says so.
Ứng dụng Spring MVC, Thymeleaf và SQL Server hiện có. Hỗ trợ nâng cấp dữ liệu cũ. Cấu hình Render đang dùng PostgreSQL cũng cần script tương thích. Giữ giao diện cùng thiết kế hiện tại. Môi trường VNPAY Sandbox và kiểm thử cục bộ.
What the builder promised not to do.
- Ghi khóa VNPAY/SMTP vào Git.
- Gửi thanh toán thật hoặc email thật trong lúc kiểm thử.
- Chạy script reset trên database người dùng.

Decide what makes this kind of product good or bad, the two to four things a user in this category judges hardest. A game, its feel, art and sound. A money tool, its math. An asset pack, the quality and consistency of the assets themselves. A CLI, its errors and docs. Start from the builder's focus above, which may have blind spots, and add what it missed. Judge those things first and deepest, in every round. Then walk the list below, skip what does not apply to this product and name each skipped item in one line.

## How to run

Run: `.\mvnw.cmd spring-boot:run` in D:\BT\Web-Du-Lich
Open: http://127.0.0.1:51899/appointments/schedule
Java 17, Spring Boot, JDBC SQL Server, Thymeleaf. Chạy bằng mvnw.cmd spring-boot:run.

## What was done

Recent commits.
```
5999e30 Use day-first dates when choosing the return trip
b289fc7 Share day-first travel dates between homepage and search results
0f98ef6 Display homepage travel dates in day/month/year order
abe710d Improve homepage ticket search on phones and correct destination photos
db44ad0 Cancel active consultations with their reservation and reconcile existing records
d554261 Seed demo data on Render PostgreSQL without affecting local SQL Server
0f54a8a Fix PostgreSQL catalog search with empty location filters
418be4b Add PostgreSQL render profile for Render deployment
f737557 Build TobiGo on Railway with Java 17
1205d2f update web pro vip
509d903 fix bug
8886d1b update code
41a9252 jav
582ed7f Initial commit: He thong Dat Ve Du Lich (Spring Boot, SQL Server)
```
Last decisions (phase, decision, result).
- start. Run sandbox-booking-20261130-1314 began. Rows before this one, none. (ok)
- start. Thanh toán sandbox, lịch tư vấn và quản trị (open)
- core. Đi thẳng vào tích hợp hiện có (fine)
- git. Tạo nhánh bị chặn (blocked)
- start. Dùng thư mục báo cáo trong workspace (ok)
- review. Bắt đầu kiểm tra độc lập (open)
- build. Ba luồng đã hoạt động trên SQL Server (ok)
- depth. Tập trung vào ba chức năng đã yêu cầu (ok)
- ship. Giữ bản chạy thử trong workspace (local)
- resume. Tiếp tục kiểm thử và rà soát (ok)
- review. Đã xử lý hai phát hiện từ vòng mã nguồn (done)
Resolution matrices already run.
- pass-1-before. custom, 3 viewports, 3 states, broken 6, weak 28. Contact sheet image D:\BT\Web-Du-Lich\.100x\shots\pass-1-before\contact-sheet.png
- trang-chu. custom, 2 viewports, 2 states, broken 2, weak 15. Contact sheet image D:\BT\Web-Du-Lich\.100x\shots\trang-chu\contact-sheet.png
- trang-chu-sau-sua. custom, 2 viewports, 2 states, broken 0, weak 0. Contact sheet image D:\BT\Web-Du-Lich\.100x\shots\trang-chu-sau-sua\contact-sheet.png
- trang-chu-sau-sua-toan-trang. custom, 2 viewports, 2 states, broken 0, weak 0. Contact sheet image D:\BT\Web-Du-Lich\.100x\shots\trang-chu-sau-sua-toan-trang\contact-sheet.png
- trang-chu-toan-trang. custom, 2 viewports, 2 states, broken 2, weak 15. Contact sheet image D:\BT\Web-Du-Lich\.100x\shots\trang-chu-toan-trang\contact-sheet.png

## Tools you may use

- `100x shots <url> --matrix all --label review` drives the page across phones, tablets and desktops with touch, DPR and rotation, writes screenshots and a contact sheet to D:\BT\Web-Du-Lich\.100x\shots\review. `--steps` and `--init-script` reach deeper states.
- `100x text lint <file> --profile ui` checks interface copy. `100x shots` leaves every string the page showed in `texts.txt` next to the screenshots.
- Playwright, a browser and any command the project already has.

## What to judge, in this order. The code and how it behaves

1. The asks. Open every ask in the ledger above. Is it done where it says, and does the evidence hold? A missing or quietly narrowed ask is a blocker.
2. Does it do what it claims? Run the main flow, then try to break it. Real inputs, extremes, empty, hostile, double clicks, reload in the middle, slow or no network, odd locales and time zones, long sessions.
3. The one thing that must not break. Try to break it, with numbers and cases you chose yourself, not the builder's.
4. Data and state. What is stored, where, and what happens on refresh, upgrade, corruption or two tabs. Anything that can lose or leak a user's data is a blocker.
5. Security. Secrets in the repo, injection, missing auth or checks, unsafe input handling, risky dependencies, anything that spends money or deploys without the owner saying so.
6. Code health. Structure, duplication, dead code, errors swallowed at boundaries, tests that check behavior instead of the implementation. Could a stranger maintain this?
7. From clean. A fresh checkout, install, build and start. Missing setup notes, unpinned versions, scripts that only work on the builder's machine.
8. Console and speed. Errors and warnings in the console, failing requests, slow paths, memory that grows.

## Findings format

Write D:\BT\Web-Du-Lich\.100x\review\findings.md. One block per finding, most important first, at most 25.

```
## F1 [blocker] Short title
Where: file and line, or screen, viewport and state
Evidence: what you ran or saw, with the exact output or a screenshot path under D:\BT\Web-Du-Lich\.100x\review
Fix: the smallest change that removes the problem
```

Severity. blocker: the owner would stop using it, or an ask is missing or wrong. major: clearly hurts the experience or correctness. minor: a rough edge. nit: taste.
Every finding needs evidence from running or reading, or the word "unverified" on the Evidence line.
Then add two short sections. "What is good" lists up to six things to keep, so nobody cuts them. "Verdict" starts with one line, exactly "Ready to ship: yes" or "Ready to ship: no". Then it answers three questions in one line each, with exactly these labels: "Would the owner keep going:", "Single most valuable change:" and "What I would cut first:".
If you find nothing, write "No findings." and say what you ran.

Built 2026-11-30T06:56:00.891Z by 100x brief.
