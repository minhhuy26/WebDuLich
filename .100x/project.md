# Hoàn thiện luồng đặt vé

## Brief
Sửa giúp tôi cả 3 phần đó trong web cho đúng đề, ưu tiên thanh toán sandbox trước rồi đến đặt lịch tư vấn và chức năng quản trị.
Sử dụng skill [$100x](C:\Users\Admin\AppData\Roaming\npm\node_modules\100x-engineer-skill\skills\100x\SKILL.md)

## Goal
Hoàn thiện thanh toán sandbox, đặt hẹn tư vấn và thao tác quản trị trên web đặt vé máy bay và tàu hỏa.

## Read first
- Đề 5, trang 3 và 8–11. Vai trò nội bộ, chuyển hướng sau giữ chỗ, kết quả thanh toán, lịch tư vấn trực tiếp.
- README.md và cấu hình SQL Server. Quy trình khởi động và nơi cấu hình kết nối.
- PaymentServiceImpl.java, ReservationServiceImpl.java, AppointmentController.java và AdminController.java. Các luồng đang hoạt động và điểm cần mở rộng.
- https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html. Chữ ký, tham chiếu giao dịch, IPN và Return URL.
- C:/Users/Admin/.100x/profile.md. Kiểm chứng phần quan trọng, trình bày ngắn, chạy trình duyệt im lặng.

## Rules
- Thực hiện tích hợp VNPAY Sandbox trước, sau đó mở rộng tư vấn và quản trị.
- Phát hành vé sau khi đã xác minh kết quả của cổng và đơn còn đủ điều kiện giữ ghế.
- Giữ quyền xem đơn theo phiên đặt vé hoặc vai trò đang có.
- Giữ khả năng đọc lịch tư vấn đã lưu theo đơn cũ.
- Tách phê duyệt của nhân viên khỏi xác nhận thanh toán và lưu người duyệt, thời điểm duyệt.

## Riskiest unknown
Có thể xử lý IPN hợp lệ, sai số tiền, gửi lặp và thanh toán đến sau khi đã nhả ghế mà vẫn giữ kho vé nhất quán không?
Có thể kiểm chứng đến đâu khi chưa có tài khoản sandbox được cấu hình?

## Asks
- [x] 1. Tích hợp VNPAY Sandbox, xác minh IPN và xử lý thành công, thất bại, phản hồi lặp. (evidence: src/test/java/com/dulich/ticketmanagement/controller/RoundTripBookingTest.java và PaymentServiceTest.java)
- [x] 2. Đặt tư vấn độc lập và kiểm tra khung giờ, sức chứa, ca làm. (evidence: AppointmentServiceTest.java và .100x/shots/booking-workflows-final/appointment-confirmation-mobile.png)
- [x] 3. Operator/Admin duyệt đơn và xuất CSV doanh thu, vận hành theo khoảng ngày. (evidence: AdminOperationsIntegrationTest.java và .100x/shots/booking-workflows-final/admin-approved-desktop.png)
- [x] 4. Đóng gói và chạy ba luồng trên Chromium với SQL Server thử nghiệm. (evidence: 49 bài test, target/booking-review-browser-final.log và .100x/shots/final/matrix.md)
- [x] 5. Ghi cách cấu hình sandbox, đăng ký IPN và tạo bảng bổ sung. (evidence: README.md)

## Scope
Ứng dụng Spring MVC, Thymeleaf và SQL Server hiện có. Hỗ trợ nâng cấp dữ liệu cũ. Cấu hình Render đang dùng PostgreSQL cũng cần script tương thích. Giữ giao diện cùng thiết kế hiện tại. Môi trường VNPAY Sandbox và kiểm thử cục bộ.

## Test material
- Các fixture không chứa dữ liệu cá nhân thật trong RoundTripBookingTest và test mới cho tư vấn, quản trị.
- Thử SQL Server bằng DB riêng và giữ ảnh chạy trình duyệt trong .100x.
- Kiểm thử chữ ký bằng thông tin giả lập cục bộ và phản hồi có trạng thái chính thức.

## Do not
- Ghi khóa VNPAY/SMTP vào Git.
- Gửi thanh toán thật hoặc email thật trong lúc kiểm thử.
- Chạy script reset trên database người dùng.

## Assumptions
- VNPAY Sandbox dùng phương thức lựa chọn đã có. Vận hành thực tế cần mã website, khóa ký và địa chỉ HTTPS nhận IPN.
- Giờ lịch hẹn theo giờ Việt Nam. Lịch văn phòng mặc định và lịch riêng theo ngày được cấu hình bởi nhân viên có quyền.
- Báo cáo xuất CSV UTF-8. Phê duyệt chỉ là nghiệp vụ nội bộ.

## Must not break
properties. Vé và QR chỉ phát hành một lần với IPN thành công hợp lệ và ghế còn giữ. Kiểm thử hồi quy với cả hai loại vé.

## Properties
- State. Giao dịch chỉ ở các trạng thái chờ, thành công, thất bại hoặc các trạng thái đối soát đã định nghĩa.
- Transition. IPN thành công hợp lệ chuyển đơn chờ sang xác nhận và ghế giữ sang đã xuất.
- Precondition. Yêu cầu IPN có chữ ký, mã đơn, mã website và số tiền khớp.
- Postcondition. Kết quả thất bại cuối cùng trả ghế và không phát hành vé.
- Invariant. Phản hồi lặp không nhân bản số giao dịch thành công hay mã vé.
- Liveness. Khi quá hạn, công việc định kỳ trả ghế nếu IPN thành công chưa xác nhận đơn.

## Moment
Một khách giữ ghế, thanh toán trên cổng sandbox và thấy vé điện tử sau khi cổng xác nhận.

## Judge focus
- IPN có phát hành sai vé khi phản hồi đến muộn, bị lặp hoặc sai số tiền không?
- Hai lượt hẹn trùng giờ có thể được giao cùng nhân viên không?
- Nhân viên chỉ duyệt hồ sơ và CSV phản ánh đúng trạng thái thanh toán thực tế không?

## Stack and run
Java 17, Spring Boot, JDBC SQL Server, Thymeleaf. Chạy bằng mvnw.cmd spring-boot:run.

## Modifiers
Không chỉ định số phiên bản, số vòng, thời gian hay số trợ lý.

## Pre-flight
**Mục tiêu** Hoàn thiện ba luồng trên web hiện có.
**Kiểm tra** Thanh toán sandbox, lịch tư vấn và duyệt đơn/xuất CSV.
**Demo** Từ giữ chỗ đến vé điện tử sau khi VNPAY xác nhận.
**Điểm cần kiểm tra kỹ** Phản hồi thanh toán lặp hoặc đến sau khi hết hạn giữ ghế.
**Điều phải đúng** Chữ ký, số tiền và trạng thái khớp trước khi xuất vé.
**Phạm vi** Một phiên bản, theo cấu hình kiểm tra hiện có.
**Giả định** VNPAY Sandbox, lịch tư vấn theo giờ Việt Nam.

