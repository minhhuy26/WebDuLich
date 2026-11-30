# Hệ Thống Quản Lý Đặt Vé Du Lịch (Web-Du-Lich)
## Travel Ticket Booking & Management Portal (2 Nhóm Phương Tiện: Vé Máy Bay & Vé Tàu Hỏa)

Ứng dụng web quản lý đặt vé du lịch và đăng ký lịch hẹn tư vấn phục vụ **2 nhóm phương tiện vận tải trọng yếu**: **1. Vé máy bay (Air), 2. Vé tàu hỏa (Train)** theo đúng Rubric IV (2/4 Nhóm Phương tiện) trong đề cương đồ án tốt nghiệp của Giảng viên.
Xây dựng trên nền tảng **Java 17, Spring Boot 3.2.5, Spring Web MVC, Spring Security 6, Spring Data JPA, Thymeleaf và Microsoft SQL Server**.

> Hệ thống dùng bốn bảng lõi cho tài khoản, đơn đặt chỗ, vé và giao dịch. Bảng nghiệp vụ bổ sung lưu lịch hẹn độc lập, ca làm việc của tư vấn viên và thông tin phê duyệt.

---

## 1. Thiết Kế Cơ Sở Dữ Liệu 4 Bảng Cốt Lõi Tinh Gọn (SQL Server)

Các bảng lõi có quan hệ sau.

| STT | Bảng | Khóa chính / Khóa ngoại | Chức năng chính trong hệ thống |
| :---: | :--- | :--- | :--- |
| **1** | **`NguoiDung`** | `PK: id` | Tài khoản & Phân quyền RBAC 4 vai trò: `ROLE_TRAVELER`, `ROLE_AGENT`, `ROLE_OPERATOR`, `ROLE_ADMIN`. |
| **2** | **`DonDatCho`** | `PK: id`<br>`FK: nguoi_dung_id -> NguoiDung` | Đơn giữ chỗ tối đa 15 phút, theo dõi trạng thái và dữ liệu tư vấn gắn với đơn vé. |
| **3** | **`Ve`** | `PK: id`<br>`FK: don_dat_cho_id -> DonDatCho` | Kho chỗ ngồi khả dụng & chi tiết vé của từng hành khách, lưu số ghế, giá vé, mã vé điện tử và dữ liệu ảnh QR Code. |
| **4** | **`GiaoDich`** | `PK: id`<br>`FK: don_dat_cho_id -> DonDatCho` | Lưu trạng thái giao dịch, số tiền và mã tham chiếu. |

`LichHenTuVan` lưu lịch hẹn độc lập, `LichLamViecTuVan` lưu ca làm theo ngày, `KhoaLichTuVan` điều phối khi nhiều lượt đặt lịch cùng lúc và `PheDuyetDonDatCho` lưu người duyệt cùng thời điểm duyệt.

---

## 2. Kiến Trúc Hướng Đối Tượng & Mẫu Thiết Kế (Design Patterns)

1. **Mô hình 4 tầng chuẩn Enterprise (4-Tier Architecture):**
   - **Tầng 1 (Presentation Tier):** Thymeleaf SSR + Responsive HTML5/CSS3.
   - **Tầng 2 (Controller Tier):** `DispatcherServlet` & các Controller: `TicketCatalogController`, `ReservationController`, `PaymentController`, `AppointmentController`.
   - **Tầng 3 (Business Logic Tier):** Quản lý giao dịch `@Transactional(rollbackFor = Exception.class)`, State Machine, và **Strategy Pattern** cho 2 loại phương tiện.
   - **Tầng 4 (Persistence Tier):** HikariCP Connection Pool, Spring Data JPA Repositories và Microsoft SQL Server (ACID).

2. **Strategy Pattern (Vé Máy Bay & Tàu Hỏa) - Tuân thủ nguyên lý Open/Closed (OCP):**
   - Interface: `TicketStrategy` + `TicketStrategyFactory`
   - Implementation 1: `AirTicketStrategy` (Máy bay: Thuế phí sân bay 120k, tỉ lệ trẻ em/người lớn, thẩm định CCCD/hộ chiếu, hủy vé theo mốc 24h).
   - Implementation 2: `TrainTicketStrategy` (Tàu hỏa: Bảo hiểm đường sắt 10k, ưu đãi sinh viên -10%, người cao tuổi -15%, trẻ em -25%, chọn ghế toa).

3. **Mô hình POST / Redirect / GET (PRG Pattern):**
   - Sau khi giữ chỗ, HTTP 303 đưa trình duyệt sang màn hình thanh toán. Tải lại màn hình này không gửi lại form giữ chỗ.

4. **Vé Điện Tử & Mã QR Code (ZXing Offline Engine):**
   - Tự động sinh mã vé điện tử chuẩn (`ETK-AIR-...`, `ETK-TRN-...`).
   - Tự động kết xuất ảnh mã QR Code dạng Base64 hiển thị trực tiếp trên thẻ vé lên phương tiện.

---

## 3. Tài Khoản Đăng Nhập Mẫu (RBAC 4 Vai Trò)

| Tài khoản | Mật khẩu | Họ tên | Vai trò (Spring Security) | Quyền hạn chính |
| :--- | :--- | :--- | :--- | :--- |
| **`admin`** | `admin123` | Quản Trị Viên Hệ Thống | `ROLE_ADMIN` | Toàn quyền cấu hình, phân quyền người dùng, báo cáo doanh thu. |
| **`operator_mai`** | `operator123` | Nguyễn Thị Mai | `ROLE_OPERATOR` | Điều phối lịch hẹn tư vấn, quản lý kho vé, kiểm soát đơn đặt chỗ. |
| **`agent_saigontour`** | `agent123` | Đại Lý Sài Gòn | `ROLE_AGENT` | Đặt vé đại lý, giữ chỗ theo nhóm số lượng lớn. |
| **`traveler_an`** | `traveler123` | Trần Văn An | `ROLE_TRAVELER` | Đặt vé cá nhân, xem và in vé điện tử, tra cứu đơn của mình. |

---

## 4. Hướng Dẫn Chạy Project & Nạp CSDL

### Bước 1: Tạo Database trong SQL Server
Với database mới, mở **SQL Server Management Studio (SSMS)**, tạo database `DatVeDuLich` rồi chạy:
- `src/main/resources/sql/schema.sql` (Tạo bốn bảng lõi và các ràng buộc).
- `src/main/resources/sql/data.sql` (Nạp dữ liệu mẫu 2 phương tiện và tài khoản).

Với database đang dùng, khởi động ứng dụng để chạy `booking-workflows-sqlserver.sql`, tạo các bảng bổ sung và giữ dữ liệu. `schema.sql` và `data.sql` là script đặt lại dữ liệu mẫu.

### Bước 2: Thiết lập mật khẩu SQL Server
- Trên **PowerShell**:
  ```powershell
  $env:DB_PASSWORD = "mat_khau_sql_cua_ban"
  ```
- Hoặc trên **CMD**:
  ```cmd
  set DB_PASSWORD=mat_khau_sql_cua_ban
  ```

### Bước 3: Chạy ứng dụng Spring Boot
```powershell
.\mvnw.cmd spring-boot:run
```

### Lịch mẫu để báo cáo khứ hồi

Trên cơ sở dữ liệu đã có bảng, chạy `src/main/resources/sql/demo_round_trip.sql` để bổ sung lịch tương lai. Script có thể chạy lại trong cùng ngày và giữ nguyên các đơn, vé và ghế đã bán. Hai hành trình mẫu có tối đa 5 ghế mỗi chiều.

| Phương tiện | Chiều đi, sau ngày chạy 2 ngày | Chiều về, sau ngày chạy 5 ngày |
| --- | --- | --- |
| Máy bay | VN320 Hà Nội → TP. Hồ Chí Minh, 09:00 | VN321 TP. Hồ Chí Minh → Hà Nội, 16:00 |
| Tàu hỏa | SE7 Hà Nội → Đà Nẵng, 08:00 | SE8 Đà Nẵng → Hà Nội, 14:00 |

Đăng nhập bằng tài khoản Khách hàng hoặc Đại lý. Tại trang chủ chọn **Khứ hồi**, nhập ngày đi và ngày về, chọn chuyến cho từng chiều rồi chọn ghế cho từng khách. Sau khi giữ chỗ, chọn phương thức và bấm **Mô phỏng thanh toán**. Mở **Đơn của tôi** để xem hoặc đổi vé. Đơn vãng lai cũ vẫn tra cứu bằng mã đơn và số điện thoại.

### Bước 4: Truy cập ứng dụng
- Trang chủ người dùng: [http://localhost:8080](http://localhost:8080)
- Tra cứu danh mục vé Máy Bay & Tàu Hỏa: [http://localhost:8080/catalog](http://localhost:8080/catalog)
- Đăng ký lịch hẹn tư vấn: [http://localhost:8080/appointments/schedule](http://localhost:8080/appointments/schedule)
- Trang quản trị điều hành (Admin & Operator): [http://localhost:8080/admin](http://localhost:8080/admin)

## 5. Demo thanh toán, tư vấn và quản trị

### Thanh toán mô phỏng trên localhost

Khởi động bằng `.\mvnw.cmd spring-boot:run`. Đăng nhập với vai trò Khách hàng hoặc Đại lý trên [localhost](http://localhost:8080), đặt giữ chỗ rồi chọn một phương thức thanh toán trên trang chi tiết đơn.

| Nút demo | Kết quả trên web |
| --- | --- |
| **Mô phỏng thanh toán** | Giao dịch **Thành công**, đơn chuyển sang **Đã thanh toán** và xuất vé QR. |
| **Mô phỏng thanh toán thất bại** | Giao dịch **Thất bại**, đơn chuyển sang **Đã hủy**, ghế của mọi chặng được trả về kho ngay và số tiền ghi nhận thu là **0 đ**. Vé QR chỉ xuất ở nhánh thành công. |

Sau nhánh thất bại, mở lại đúng chuyến và chọn lại ghế vừa giữ để chứng minh ghế đã được trả. Dùng đơn mới khi trình bày nhánh thành công. Các phương thức hiện trên màn hình đều dùng cho mô phỏng của đồ án.

### Đổi vé, thay đổi lịch và quy tắc giá

- Với cơ sở dữ liệu mới đã nạp `data.sql` và `demo_round_trip.sql`, dùng chuyến bay **VN321 → VN211** (TP. Hồ Chí Minh → Hà Nội) hoặc chuyến tàu **SE8 → SE4** (Đà Nẵng → Hà Nội). Tìm VN321 hoặc SE8 theo ngày cách ngày chạy script 5 ngày, đặt vé một chiều và thanh toán mô phỏng thành công.
- Trong chi tiết đơn đã xuất vé, lưu mã vé hoặc xem QR trước, chọn **Đổi vé**, chọn chuyến thay thế trong danh sách cùng tuyến rồi xem phí và chênh lệch trước khi xác nhận. Kiểm tra mã vé và QR mới trên cùng mã đặt chỗ. Với đơn khứ hồi, có thể đổi từng chiều. Hệ thống xếp ghế mới, trả ghế cũ và ghi thu hoặc hoàn chênh lệch mô phỏng.
- Trong **Quản trị → Kho vé**, nhân viên điều hành và quản trị viên có thể ghi giờ mới và lý do trễ chuyến bay hoặc hoãn tàu. Giờ dự kiến xuất hiện trong danh mục và trên vé. Việc cập nhật giờ không gia hạn thời gian giữ chỗ đã thông báo.
- Trong **Kho vé → Chỉnh quy tắc giá và phí**, có thể đặt phí dịch vụ, tỷ lệ hủy, phí đổi và hạn mức mở bán sớm cho máy bay. Đề không quy định các con số, nên bản demo đặt mặc định phí đổi máy bay 10%, tàu hỏa 5%, tối đa 30 ghế mỗi chuyến trong đợt sớm khi còn ít nhất 48 giờ.

### Lịch tư vấn và quản trị

- Mở `/appointments/schedule` để gửi yêu cầu hẹn. Mã hẹn xuất hiện ở màn hình xác nhận. Giờ tư vấn tính theo giờ Việt Nam.
- Đăng nhập bằng Operator hoặc Admin để xử lý lịch ở `/admin/appointments`, duyệt đơn ở `/admin/reservations` và tải báo cáo CSV theo khoảng ngày từ bảng điều khiển.
