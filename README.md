# Hệ Thống Quản Lý Đặt Vé Du Lịch (Web-Du-Lich)
## Travel Ticket Booking & Management Portal (2 Nhóm Phương Tiện: Vé Máy Bay & Vé Tàu Hỏa)

Ứng dụng web quản lý đặt vé du lịch và đăng ký lịch hẹn tư vấn phục vụ **2 nhóm phương tiện vận tải trọng yếu**: **1. Vé máy bay (Air), 2. Vé tàu hỏa (Train)** theo đúng Rubric IV (2/4 Nhóm Phương tiện) trong đề cương đồ án tốt nghiệp của Giảng viên.
Xây dựng trên nền tảng **Java 17, Spring Boot 3.2.5, Spring Web MVC, Spring Security 6, Spring Data JPA, Thymeleaf và Microsoft SQL Server**.

## 1. Cơ sở dữ liệu 10 bảng (SQL Server)

Thiết kế đã được chủ dự án chấp thuận, theo PDF Đề 5 và `AGENTS.md`:

`NguoiDung`, `ChuyenDi`, `ChoChuyen`, `DonDatCho`, `HanhKhachDatCho`, `Ve`, `GiaoDich`, `LichLamViecTuVan`, `LichHenTuVan`, `QuyTacGiaVe`.

Kho chỗ tách khỏi lịch sử vé; hành khách dùng chung cho hai chiều; lịch hẹn độc lập và gắn đơn dùng chung bảng; phê duyệt nằm trong đơn. Không có chức năng đăng ký bản tin. Xem [giải thích bảng, quan hệ, bản chụp lịch sử và quy trình migration](docs/DB10.md).

Mỗi đơn Air/Train nhận tối đa 9 người lớn hoặc trẻ em và 9 em bé, theo độ tuổi của từng phương tiện. Từ **Đơn vé của tôi → Lịch sử giao dịch**, khách có thể xem thanh toán, hoàn tiền và mã vé trước/sau khi đổi.

Báo cáo hiện hành có [bản HTML/PDF và hướng dẫn tạo lại](docs/REPORTS.md), gồm ERD và đủ mười bảng. Các báo cáo Word bốn bảng được giữ nguyên trong kho lịch sử; các entry point sinh báo cáo cũ đã chuyển sang trình sinh DB10.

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
   - Implementation 2: `TrainTicketStrategy` (Tàu hỏa: Bảo hiểm đường sắt 10k, trẻ em -25%, chọn ghế toa). Đơn mới dùng ba đối tượng người lớn, trẻ em và em bé. Vé cũ giữ đối tượng và chính sách giá đã mua.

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
- `src/main/resources/sql/schema.sql` (Tạo đúng 10 bảng và các ràng buộc).
- `src/main/resources/sql/data.sql` (Tùy chọn tài khoản mẫu khi bảng tài khoản trống), rồi `demo_round_trip.sql` cho chuyến/chỗ mẫu.

Với database cũ, dừng ứng dụng và làm theo [quy trình sao lưu, thử chuyển đổi, đối chiếu và migration](docs/DB10.md). Không khởi động mã mới trên schema cũ. Ứng dụng không tự sửa schema; không dùng các script bootstrap cũ. Các script mẫu mới không xóa dữ liệu hiện có.

Bản ứng dụng yêu cầu schema **10.5**, gồm 10 bảng. Làm theo [quy trình nâng cấp có sao lưu](docs/DB10.md) để lưu ưu đãi khứ hồi và ưu đãi nhóm cho đơn mới. Vé, giá, hành lý và QR đã lưu được giữ nguyên. Mức 75% cho trẻ em máy bay là quy tắc mô phỏng của đồ án.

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

Khi chạy trên một tên miền hoặc dưới một đường dẫn riêng, đặt `APP_PUBLIC_BASE_URL`
thành URL đầy đủ của TobiGo để liên kết tra cứu trong email mở đúng ứng dụng.
Ví dụ `https://tickets.example.com/tobigo`. Máy cục bộ mặc định dùng cổng của Spring.

### Lịch mẫu để báo cáo khứ hồi

Trên cơ sở dữ liệu mẫu đã có bảng, chạy `src/main/resources/sql/demo_round_trip.sql` để bổ sung lịch tương lai. Script chỉ thêm chuyến mô phỏng và kho chỗ cho các chuyến mới. Mỗi máy bay mẫu trong bảng có 2 ghế Hạng nhất, 8 ghế Thương gia và 30 ghế Phổ thông. Mỗi tàu mẫu trong bảng có 24 ghế cứng, 16 ghế mềm, 12 giường khoang 6 và 8 giường khoang 4. Hai toa giường gồm hai khoang mỗi toa, giá cơ bản thay đổi theo tầng. Các chuyến bổ sung có 12 ghế máy bay hoặc 22 chỗ tàu hỏa và vẫn có các hạng vé tương ứng. Mở **Chọn hạng vé** để xem giá và số chỗ theo hạng. Vé Thương gia mẫu gồm 20 kg ký gửi mỗi khách có chỗ riêng. Hạng có nhiều mức giá cơ bản hiển thị giá thấp nhất và yêu cầu chọn vị trí cụ thể để chốt giá.

Ngày khởi hành sớm nhất là **14/12/2026** cho cả hai phương tiện và mọi hạng vé. Script bổ sung lịch mẫu trong 30 ngày từ mốc đó hoặc ngày chạy ở Việt Nam nếu muộn hơn. Có 42 chiều tuyến giữa 7 sân bay và 30 chiều tuyến giữa 6 ga. Mỗi chiều có hai chuyến bay hoặc một chuyến tàu mỗi ngày. Chọn ngày khởi hành trong khoảng này để tìm chuyến chính xác. Khi tìm khứ hồi, chọn ngày về sau khi chuyến đi đến nơi. Ví dụ cho buổi báo cáo, chọn chiều đi 14/12 và chiều về 17/12.

| Phương tiện | Chiều đi | Chiều về |
| --- | --- | --- |
| Máy bay | VN320-40 Hà Nội → TP. Hồ Chí Minh, 09:00 | VN321-40 TP. Hồ Chí Minh → Hà Nội, 16:00 |
| Tàu hỏa | SE7-60 Hà Nội → Đà Nẵng, 08:00 | SE8-60 Đà Nẵng → Hà Nội, 14:00 |

Tại trang chủ chọn **Khứ hồi**, nhập ngày đi và ngày về, chọn chuyến cho từng chiều rồi điền thông tin và chọn vị trí cho từng khách. Đặt mới yêu cầu đăng nhập tài khoản Khách hàng hoặc Đại lý. Sau khi giữ chỗ, chọn phương thức và bấm **Mô phỏng thanh toán**. Mở **Đơn của tôi** để xem hoặc đổi vé đã đặt bằng tài khoản. Các đơn khách vãng lai có từ phiên bản cũ vẫn được tra cứu bằng mã đơn và số điện thoại.

Danh sách chuyến bay hiển thị giá Phổ thông khi chuyến có hạng này. Mở **Chọn hạng vé** để xem giá từng hạng. Khách Phổ thông đi một mình được phân ghế ngẫu nhiên với phí chọn ghế 0 đ. Nhóm Phổ thông và khách Thương gia hoặc Hạng nhất chọn ghế trong hạng đã chọn trên từng chặng. Phí ghế cửa sổ A/F cộng thêm 40.000 đ vào phí chọn ghế của vị trí.

Danh sách chuyến tàu hiển thị giá Ghế cứng khi chuyến có hạng này. **Chọn hạng vé** mở giá từng loại chỗ trên chuyến, gồm giá từng tầng của toa giường. Mỗi khách chọn vị trí cụ thể trong cùng hạng vé của nhóm trên từng chặng.

Ở bước điền thông tin, dùng số điện thoại 10 chữ số bắt đầu bằng `0`. Chọn ngày sinh phù hợp với đối tượng của cả hai chặng. Trẻ đi chung chọn người từ đủ 18 tuổi, không giữ thêm vị trí. Gói hành lý mua thêm 20 kg và 30 kg giá 200.000 đ và 350.000 đ chỉ áp dụng cho hành khách máy bay có chỗ riêng, tính từng chặng. Đồng hồ đếm ngược bắt đầu sau khi hệ thống giữ chỗ và mở bước thanh toán.

### Bước 4: Truy cập ứng dụng
- Trang chủ người dùng: [http://localhost:8080](http://localhost:8080)
- Tra cứu danh mục vé Máy Bay & Tàu Hỏa: [http://localhost:8080/catalog](http://localhost:8080/catalog)
- Đăng ký lịch hẹn tư vấn: [http://localhost:8080/appointments/schedule](http://localhost:8080/appointments/schedule)
- Trang quản trị điều hành (Admin & Operator): [http://localhost:8080/admin](http://localhost:8080/admin)

Bản demo ngoài Đề 5 dùng [profile PostgreSQL riêng cho Render](docs/RENDER.md).

## 5. Demo thanh toán, tư vấn và quản trị

### Thanh toán mô phỏng trên localhost

Chủ dự án chốt tiếp tục dùng giả lập ngày 03/12/2026. Đây là lựa chọn triển khai cho bước Gateway API trong PDF; ứng dụng không thu tiền thật và không yêu cầu tài khoản Sandbox.

Khởi động bằng `.\mvnw.cmd spring-boot:run`. Đăng nhập với vai trò Khách hàng hoặc Đại lý trên [localhost](http://localhost:8080), đặt giữ chỗ rồi chọn một phương thức thanh toán trên trang chi tiết đơn.

| Nút demo | Kết quả trên web |
| --- | --- |
| **Mô phỏng thanh toán** | Giao dịch **Thành công**, đơn chuyển sang **Đã thanh toán**. Mỗi hành khách có vé điện tử và mã QR riêng cho từng chiều. Có thể in từng vé hoặc in toàn bộ đơn. |
| **Mô phỏng thanh toán thất bại** | Giao dịch **Thất bại**, đơn chuyển sang **Đã hủy**, ghế của mọi chặng được trả về kho ngay và số tiền ghi nhận thu là **0 đ**. Vé QR chỉ xuất ở nhánh thành công. |

Sau nhánh thất bại, mở lại đúng chuyến và chọn lại ghế vừa giữ để chứng minh ghế đã được trả. Dùng đơn mới khi trình bày nhánh thành công. Các phương thức hiện trên màn hình đều dùng cho mô phỏng của đồ án.

### Đổi vé, thay đổi lịch và quy tắc giá

- Chọn **Hủy giữ chỗ** hoặc **Yêu cầu hủy vé** rồi chọn vé của đúng hành khách. Hủy chiều đi trong đơn khứ hồi sẽ liệt kê cả vé chiều về còn hiệu lực của hành khách đó để xác nhận. Khách có thể chọn **Đổi chuyến chiều đi** ở bước này. Với đơn đang giữ, việc đổi không phát hành QR, ghi giao dịch hoặc gia hạn giữ chỗ. Nếu còn trẻ đi kèm, hãy xử lý vé của trẻ trước khi hủy vé người đi kèm.
- Vé đang giữ trả chỗ ngay khi xác nhận hủy. Với vé đã thanh toán, mở **Quản lý đơn vé → Duyệt hủy vé** bằng tài khoản Admin. Duyệt sẽ trả ghế riêng và ghi tiền hoàn mô phỏng theo báo giá lúc gửi. Từ chối giữ quyền sử dụng vé. Đơn chỉ chuyển sang **Đã hủy** khi hết vé còn hiệu lực.
- Để trình bày đổi vé, đặt và thanh toán chuyến ban đầu rồi chọn chuyến mẫu khác còn chỗ trên cùng tuyến trong khoảng ngày cho phép đổi.
- Trong chi tiết đơn đã xuất vé, lưu mã vé hoặc xem QR trước, chọn **Đổi vé**, chọn chuyến thay thế trong danh sách cùng tuyến rồi xem phí và chênh lệch trước khi xác nhận. Kiểm tra mã vé và QR mới trên cùng mã đặt chỗ. Với đơn khứ hồi, có thể đổi từng chiều. Hệ thống xếp ghế mới, trả ghế cũ và ghi thu hoặc hoàn chênh lệch mô phỏng.
- Trong **Quản trị → Kho vé**, nhân viên điều hành và quản trị viên có thể ghi giờ mới và lý do trễ chuyến bay hoặc hoãn tàu. Giờ dự kiến xuất hiện trong danh mục và trên vé. Việc cập nhật giờ không gia hạn thời gian giữ chỗ đã thông báo.
- Trong **Kho vé → Chỉnh quy tắc giá và phí**, có thể đặt phí dịch vụ, tỷ lệ hủy, phí đổi và hạn mức mở bán sớm cho máy bay. Đề không quy định các con số, nên bản demo đặt mặc định phí đổi máy bay 10%, tàu hỏa 5%, tối đa 30 ghế mỗi chuyến trong đợt sớm khi còn ít nhất 48 giờ.

### Lịch tư vấn và quản trị

- Mở `/appointments/schedule` để gửi yêu cầu hẹn. Mã hẹn xuất hiện ở màn hình xác nhận. Giờ tư vấn tính theo giờ Việt Nam.
- Đăng nhập bằng Operator hoặc Admin để xử lý lịch ở `/admin/appointments`, duyệt đơn ở `/admin/reservations` và tải báo cáo CSV theo khoảng ngày từ bảng điều khiển.
