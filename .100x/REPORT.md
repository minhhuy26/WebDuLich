# Hoàn thiện thanh toán, tư vấn và quản trị

Khách giữ chỗ, thanh toán sandbox hoặc đặt tư vấn trực tiếp. Nhân viên duyệt đơn và xuất báo cáo.

Verdict: fine. Ba luồng đã có bằng chứng trên SQL Server và Chromium. Giao dịch đi qua cổng VNPAY từ xa cần khóa sandbox và IPN HTTPS.

The moment: Khách nhìn thấy vé điện tử sau khi VNPAY xác nhận thanh toán

Run: `.\mvnw.cmd spring-boot:run`, then open http://localhost:8080/appointments/schedule

Try first:

1. Giữ một ghế và mở bước thanh toán VNPAY Sandbox.
2. Mở Hẹn Tư Vấn và gửi một lịch khi chưa có mã đơn.
3. Đăng nhập Operator, duyệt đơn và tải báo cáo CSV.

## Checks

- Screen sizes: 0 broken, 67 weak across 15 sizes and 15 states, 3070 elements looked at, pictures in .100x/shots/final
- Must not break: properties passed (8 kiểm tra theo sổ đạt. 5 kiểm tra mới bao gồm vòng đời thanh toán, chữ ký và số tiền, trùng lịch tư vấn, hạn duyệt đơn và doanh thu)
- Review (gpt-6.2-astra): 6 flagged, 6 fixed. Ba vòng đánh giá đã ghi sáu phát hiện. Tất cả sửa xong và được chạy lại trên bản đóng gói
- Polish passes: 2 of 3
- Ship: no preview deploy, Chạy cục bộ trên SQL Server và Chromium. Giao dịch VNPAY từ xa cần merchant sandbox và IPN HTTPS. Không tạo được nhánh hoặc commit vì Git chỉ đọc và hai lượt xét duyệt tự động hết thời gian

## Asks

5 of 5 closed.

- done. 1. Tích hợp VNPAY Sandbox, xác minh IPN và xử lý thành công, thất bại, phản hồi lặp. (evidence: src/test/java/com/dulich/ticketmanagement/controller/RoundTripBookingTest.java và PaymentServiceTest.java)
- done. 2. Đặt tư vấn độc lập và kiểm tra khung giờ, sức chứa, ca làm. (evidence: AppointmentServiceTest.java và .100x/shots/booking-workflows-final/appointment-confirmation-mobile.png)
- done. 3. Operator/Admin duyệt đơn và xuất CSV doanh thu, vận hành theo khoảng ngày. (evidence: AdminOperationsIntegrationTest.java và .100x/shots/booking-workflows-final/admin-approved-desktop.png)
- done. 4. Đóng gói và chạy ba luồng trên Chromium với SQL Server thử nghiệm. (evidence: 49 bài test, target/booking-review-browser-final.log và .100x/shots/final/matrix.md)
- done. 5. Ghi cách cấu hình sandbox, đăng ký IPN và tạo bảng bổ sung. (evidence: README.md)

## Trail

18 decisions in `.100x/decisions.tsv`. Last 10 below.

- ship. Giữ bản chạy thử trong workspace (local)
- resume. Tiếp tục kiểm thử và rà soát (ok)
- review. Đã xử lý hai phát hiện từ vòng mã nguồn (done)
- polish. Mở rộng vùng chạm và bỏ yêu cầu font trùng (keep)
- polish. Đưa lối tắt thanh toán lên thông báo giữ chỗ (keep)
- review. Đã xử lý nhận xét giao diện (done)
- must-not-break. Tất cả kiểm tra trong sổ theo dõi đều đạt (done)
- review. Đã xử lý phát hiện cuối (done)
- verify. Chạy lại 49 bài test và đóng gói (done)
- handoff. Đã bàn giao ba thay đổi trong workspace (done)
