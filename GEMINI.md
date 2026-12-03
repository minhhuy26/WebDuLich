# Quy chuẩn & Đặc tả Dự án: ĐỀ 5 – Quản lý Đặt vé Du lịch

> **Triển khai DB đã chốt 03/12/2026:** 10 bảng; xem [docs/DB10.md](docs/DB10.md). Các tên bảng tiếng Anh trong mô hình tổng quát bên dưới là nhóm nghiệp vụ. Mã hiện hành tách chuyến/chỗ, hành khách và vé lịch sử; gộp phê duyệt vào đơn, dùng chung lịch hẹn. Không dùng bootstrap cũ hoặc reset dữ liệu. Chủ dự án chốt ngày 03/12/2026 tiếp tục dùng thanh toán giả lập cho bước Gateway API trong PDF; không thu tiền thật. Giữ nguyên các mô tả nguồn để đối chiếu, áp dụng lựa chọn này khi triển khai.

> **Xác nhận của chủ dự án ngày 03/12/2026:** 2/4 phương tiện trong rubric là **máy bay (Air) và tàu hỏa (Train)** đang triển khai. Mọi chỉnh sửa tuân thủ [AGENTS.md](AGENTS.md) và [PDF gốc](<docs/requirements/DE.5 GUIDE QL DAT VE DU LICH (1).pdf>) trong phạm vi hai phương tiện này. Không tự thêm Bus hoặc Boat/Ship từ mô tả tổng quát của PDF.

> **RÀNG BUỘC BẮT BUỘC (KHÔNG ĐƯỢC VI PHẠM):**
> Mọi thao tác thiết kế, viết/sửa mã nguồn, cấu hình CSDL, kiểm thử và viết báo cáo trong dự án `d:\BT\Web-Du-Lich` **tuyệt đối không được vi phạm** các quy chuẩn dưới đây và tài liệu đặc tả đầy đủ tại [DE_5_SPEC_VA_KIEN_TRUC.md](docs/DE_5_SPEC_VA_KIEN_TRUC.md). Trước khi thay đổi bất kỳ thành phần nào, phải đối chiếu để đảm bảo tuân thủ:
> - **Không** đặt logic tính toán nghiệp vụ trong tầng Controller; Controller chỉ binding Form/JSON sang DTO và gọi Service.
> - **Không** bỏ qua `@Transactional(rollbackFor = Exception.class)` ở các luồng đa bước (`ReservationService`, `PaymentService`, `AppointmentService`).
> - **Không** cho phép chuyển đổi trạng thái đặt chỗ trái quy tắc một chiều của State Machine (`CREATED` → `CONFIRMED` hoặc `CANCELLED`).
> - **Không** trộn logic đặc thù của 2 phương tiện (`Air`, `Train`) bằng `if/else` rải rác; phải đi qua interface Strategy chung (`AirTicketStrategy`, `TrainTicketStrategy`).
> - **Không** bỏ qua mô hình PRG (HTTP 303 Redirect sau `POST` đặt vé/thanh toán) hoặc bỏ qua phân quyền RBAC (`ROLE_TRAVELER`, `ROLE_AGENT`, `ROLE_OPERATOR`, `ADMIN`).
> - **Không** thay đổi stack cốt lõi (Spring Boot, Spring Web MVC, Spring Security, Spring Data JPA/Hibernate, Microsoft SQL Server + HikariCP, Thymeleaf).

Tài liệu đặc tả đầy đủ nằm tại [DE_5_SPEC_VA_KIEN_TRUC.md](docs/DE_5_SPEC_VA_KIEN_TRUC.md). Mọi thiết kế, mã nguồn, kiểm thử và báo cáo trong dự án này phải tuân thủ các yêu cầu sau:

## 1. Phạm vi & Công nghệ Cốt lõi
- **Đề tài (Đề 5):** Quản lý đặt vé du lịch - Đăng ký lịch hẹn tư vấn/đặt giữ chỗ VÀ Xử lý nghiệp vụ cho **2/4 phương tiện đã chọn**:
  1. Vé máy bay (`Air`)
  2. Vé tàu hỏa (`Train`)
- **Stack bắt buộc:** Spring Boot, Spring Web MVC, Spring Security (RBAC), Spring Data JPA / Hibernate, Microsoft SQL Server (HikariCP Connection Pool), Thymeleaf + HTML5/CSS3/JS Responsive.

## 2. Kiến trúc 4 Tầng (4-Tier Enterprise Architecture)
1. **Presentation Tier:** End Users (Travelers/Customers/Agents) & Internal Staff (Agents, Admins, Operators) dùng Thymeleaf / HTML5 / CSS3 / JS.
2. **Application Controller Tier:** Embedded Tomcat (Port 8080), `DispatcherServlet`, Spring Security (RBAC), và các Controller:
   - `AppointmentController`
   - `ReservationController`
   - `TicketCatalogController`
   - `PaymentController`
   - Controller chỉ chuyển đổi Form/JSON sang DTO và gọi Service; **không** chứa logic tính toán nghiệp vụ.
3. **Business Logic & Service Tier:**
   - Core Services: `AppointmentService`, `ReservationService`, `PaymentService`.
   - **Transaction Management:** Bọc `@Transactional(rollbackFor = Exception.class)` cho các luồng đa bước.
   - **Workflow & State Machine:** Quản lý vòng đời đặt chỗ một chiều chặt chẽ: `CREATED` → `CONFIRMED` hoặc `CANCELLED`.
   - **Strategy Pattern (2 Transport Types):** Interface chung cho tính phí, giữ chỗ, thẩm định vé với 2 implementation: `AirTicketStrategy`, `TrainTicketStrategy` (tuân thủ Open/Closed Principle).
4. **Data Access & Persistence Tier:** Spring Data JPA Repositories (`Tickets`, `Reservations`, `Users`, `TransDetails`), HikariCP Connection Pool, Microsoft SQL Server (tuân thủ ACID).

## 3. Phân quyền & Cơ chế An toàn
- **Spring Security (RBAC):** `ROLE_TRAVELER`, `ROLE_AGENT`, `ROLE_OPERATOR`, `ADMIN`.
- **Mô hình PRG (POST/Redirect/GET):** Các form đặt vé/thanh toán `POST` xong phải trả về HTTP 303 Redirect sang endpoint `GET` kết quả để chống F5 gửi trùng giao dịch.

## 4. 4 Luồng Nghiệp vụ Chính (Workflows)
1. **Đặt vé tổng thể & PRG:** `POST /reservations/book` → kiểm tra `ROLE_TRAVELER` → `ReservationService` (`@Transactional`, `Status = CREATED`, gọi Strategy theo phương tiện, trừ ghế) → HTTP 303 Redirect `/reservations/{id}/payment-step` → `GET` trang thanh toán.
2. **Thẩm định đa hình 2 phương tiện đã chọn:**
   - `AirTicketStrategy`: Fare rules, phí hủy/đổi, booking limits, cảnh báo delay.
   - `TrainTicketStrategy`: Cấu hình toa tàu, khóa ghế đã chọn, chính sách hoãn chuyến.
3. **Thanh toán & State Machine:** `POST /payments/process` → `PaymentService` (`@Transactional(rollbackFor = Exception.class)`). Thành công: `CREATED` → `CONFIRMED`, ghi `TransDetails`, cập nhật `Reservations`, đánh dấu ghế `Tickets` thành `"ĐÃ XUẤT VÉ"`, xuất E-Ticket / QR Code. Thất bại/hết hạn: `Status = CANCELLED`, trả ghế trống về `Tickets`.
4. **Đặt lịch hẹn tư vấn:** `POST /appointments/schedule` → `AppointmentService` kiểm tra lịch làm việc cán bộ/tư vấn viên và lượt hẹn khả dụng → lưu `@Transactional` → thông báo cho Internal Staff & xác nhận qua email/mã hẹn cho End User.

## 5. Tiêu chí Đánh giá (Rubric - 100 điểm)
1. Khung Kiến trúc Hệ thống & Luồng Nghiệp vụ (15đ)
2. Thiết kế & Cấu hình CSDL SQL Server - Schema & ORM (15đ)
3. Xác thực, Form Đăng nhập & Phân quyền Đa vai trò RBAC (15đ)
4. Tầng Nghiệp vụ Service Layer & Quy chuẩn phương tiện (20đ)
5. Trạm Điều phối Controller, Tiếp nhận Form & PRG (15đ)
6. Giao diện Người dùng Thymeleaf Responsive & Trả kết quả/Tem số (20đ)
