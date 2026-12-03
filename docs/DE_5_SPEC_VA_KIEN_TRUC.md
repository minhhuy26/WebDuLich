# CÔNG NGHỆ JAVA – ĐỒ ÁN CUỐI KỲ

> **Triển khai DB đã chốt 03/12/2026:** 10 bảng; xem [DB10.md](DB10.md). Các tên bảng tiếng Anh trong mô hình tổng quát bên dưới là nhóm nghiệp vụ. Mã hiện hành tách chuyến/chỗ, hành khách và vé lịch sử; gộp phê duyệt vào đơn, dùng chung lịch hẹn. Không dùng bootstrap cũ hoặc reset dữ liệu. Chủ dự án chốt ngày 03/12/2026 tiếp tục dùng thanh toán giả lập cho bước Gateway API trong PDF; không thu tiền thật. Giữ nguyên các mô tả nguồn để đối chiếu, áp dụng lựa chọn này khi triển khai.

> **Phạm vi áp dụng đã được chủ dự án xác nhận ngày 03/12/2026:** mục “2/4 nhóm phương tiện” là **vé máy bay (Air) và vé tàu hỏa (Train)** đang triển khai. Mọi chỉnh sửa, nâng cấp chỉ triển khai nghiệp vụ phương tiện trong phạm vi hai nhóm này, đồng thời tuân thủ các yêu cầu kiến trúc, bảo mật, giao dịch và luồng nghiệp vụ liên quan. Các đoạn mô tả bốn phương tiện bên dưới được giữ để tham chiếu mô hình tổng quát của đề; chúng không bắt buộc triển khai Bus hoặc Boat/Ship. Không tự mở rộng phạm vi sang hai loại đó.
>
> Căn cứ bắt buộc: [PDF gốc](<requirements/DE.5 GUIDE QL DAT VE DU LICH (1).pdf>) và [quy tắc dự án](../AGENTS.md). Khi đối chiếu phần mô tả tổng quát bên dưới, luôn áp dụng lựa chọn Air và Train đã xác nhận này.

## ĐỀ 5: Quản lý đặt vé du lịch - Đăng ký lịch hẹn tư vấn/đặt giữ chỗ VÀ Xử lý nghiệp vụ cho từng loại vé phân loại theo 4 phương tiện đi lại

- **Phạm vi phân loại vé theo phương tiện đi lại:**
  1. Vé máy bay (Air)
  2. Vé tàu hỏa (Train)
  3. Vé xe khách (Bus)
  4. Vé tàu/thuyền (Boat/Ship)
- **Yêu cầu:** Viết ứng dụng WEB (Sử dụng Spring Boot, Spring Web MVC, SQL Server) quản lý Đặt vé du lịch.

---

## TIÊU CHÍ ĐÁNH GIÁ (RUBRIC)

Bảng tiêu chí đánh giá (Rubric) toàn diện cho đồ án Xây dựng Ứng dụng Web Quản lý đặt vé du lịch (Spring Boot, Spring Web MVC, SQL Server, Thymeleaf), Form đăng nhập, theo chuẩn phân tầng kiến trúc và luồng nghiệp vụ. Rubric được thiết kế chi tiết theo thang điểm 100 (tương ứng thang điểm 10 khi chia cho 10), bao phủ toàn bộ 4 giai đoạn từ Kiến trúc, Luồng quy trình, Mã nguồn chi tiết (Database, Backend, Frontend Thymeleaf) cho đến Kiểm thử & Đóng gói.

### TỔNG QUAN PHÂN BỔ TRỌNG SỐ ĐIỂM

| STT | Khối Hạng Mục Đánh Giá | Trọng số |
| :--- | :--- | :--- |
| I | Thiết kế Khung Kiến trúc Hệ thống & Luồng Nghiệp vụ (Framework & Workflow) | 15 điểm |
| II | Thiết kế & Cấu hình Cơ sở Dữ liệu SQL Server (Database Schema & ORM) | 15 điểm |
| III | Phân hệ Xác thực, Form Đăng nhập & Phân quyền Đa vai trò (Security & RBAC) | 15 điểm |
| IV | Tầng Nghiệp vụ (Service Layer) & Quy chuẩn 2/4 Nhóm Phương tiện (*) | 20 điểm |
| V | Trạm Điều phối (Controller), Tiếp nhận Form & Mô hình PRG | 15 điểm |
| VI | Thiết kế Giao diện Người dùng (Thymeleaf, HTML5 Responsive) & Trả kết quả/Tem số | 20 điểm |
| **TỔNG** | **Toàn bộ Dự án** | **100 điểm** |

---

## KIẾN TRÚC HỆ THỐNG QUẢN LÝ ĐẶT VÉ DU LỊCH (TRAVEL TICKET BOOKING & MANAGEMENT PORTAL)

### I. CẤU TRÚC HỆ THỐNG (STRUCTURE)

Hệ thống được thiết kế theo mô hình kiến trúc phân tầng chuẩn doanh nghiệp (**4-Tier Enterprise Architecture**) trên nền tảng Spring Boot và Microsoft SQL Server, xử lý bài toán đặt vé trên 4 loại hình phương tiện vận tải (Hàng không, Tàu hỏa, Xe khách, Tàu thủy):

1. **Tầng 1 - Presentation Tier (User & Admin Interface):**
   - Giao diện tương tác người dùng gồm hai phân hệ: Khách hàng/Đại lý bên ngoài (*End Users*) và Nhân viên quản trị nội bộ (*Internal Staff*).
   - Công nghệ giao diện: **HTML5, CSS3, JavaScript (React / Angular / Thymeleaf)** kết hợp với **Spring Web MVC**.
2. **Tầng 2 - Application Controller Tier (Spring Web MVC & Security):**
   - Chạy trên máy chủ nhúng **Embedded Apache Tomcat Server (Port 8080)**.
   - Định tuyến request từ giao diện thông qua bộ điều phối trung tâm `DispatcherServlet`, kiểm soát bảo mật và phân quyền truy cập thông qua **Spring Security (RBAC)**.
3. **Tầng 3 - Business Logic & Service Tier (Spring Boot & Spring Core):**
   - Tầng xử lý logic nghiệp vụ trung tâm.
   - Bao gồm: cơ chế quản lý giao dịch dữ liệu an toàn (**Transaction Management**), quản lý vòng đời vé qua máy trạng thái (**Workflow & State Machine**), hệ thống dịch vụ lõi (`AppointmentService`, `ReservationService`, `PaymentService`) và bộ quy tắc thẩm định nghiệp vụ vận tải đa hình (**Strategy Pattern** áp dụng cho 4 loại hình vé).
4. **Tầng 4 - Data Access & Persistence Tier (SQL Server Database):**
   - Tầng truy xuất và lưu trữ dữ liệu bền vững.
   - Sử dụng **Spring Data JPA / Hibernate (ORM)** để ánh xạ thực thể, thư viện tối ưu kết nối **HikariCP Connection Pooling**, và hệ quản trị cơ sở dữ liệu quan hệ **Microsoft SQL Server** tuân thủ trọn vẹn chuẩn giao dịch ACID.

---

### II. VAI TRÒ & CHỨC NĂNG CỦA TỪNG THÀNH PHẦN (ROLE & FUNCTION)

| Tầng kiến trúc | Thành phần cụ thể | Vai trò & Chức năng chi tiết |
| :--- | :--- | :--- |
| **1. Presentation Tier** | **End Users** (Travelers/Customers/Agents) | Tra cứu thông tin vé (*Lookup Tickets*), đặt lịch hẹn tư vấn (*Book Appointments*), đăng ký giữ chỗ đặt vé (*Register Reservations*), thực hiện thanh toán trực tuyến (*Make Payment*). |
| | **Internal Staff** (Agents, Admins, Operators) | Quản lý kho vé và chỗ ngồi (*Inventory Management*), phê duyệt hồ sơ/đơn đặt chỗ (*Approve Reservations*), thực thi quy tắc nghiệp vụ theo loại hình (*Process Business Rules*), xuất báo cáo doanh thu & vận hành (*Reports*). |
| **2. Controller Tier** | **DispatcherServlet** | Đóng vai trò Front Controller (bộ điều phối trung tâm tiếp nhận tất cả các HTTP/REST request đến, phân phối chính xác về các Controller phụ trách). |
| | **Spring Security (RBAC)** | Phân quyền truy cập theo vai trò: `ROLE_TRAVELER`, `ROLE_AGENT`, `ROLE_OPERATOR`, `ADMIN`. |
| | **AppointmentController** | Tiếp nhận và điều phối các yêu cầu liên quan đến đặt lịch hẹn tư vấn (*Handle consultation bookings*). |
| | **ReservationController** | Xử lý việc tiếp nhận, tạo mới và theo dõi đặt chỗ vé du lịch (*Handle ticket reservations*). |
| | **TicketCatalogController** | Cung cấp danh mục vé còn khả dụng theo tuyến, ngày giờ, loại phương tiện (*Display available tickets*). |
| | **PaymentController** | Tiếp nhận và xử lý luồng thanh toán giao dịch đặt vé (*Process payments*). |
| **3. Business Logic Tier** | **Transaction Management** | Quản lý an toàn giao dịch bằng `@Transactional(rollbackFor = Exception.class)`, bảo đảm tính toàn vẹn dữ liệu khi có lỗi phát sinh trong luồng xử lý đa bước. |
| | **Workflow & State Machine** | Quản lý máy trạng thái vòng đời của một lượt đặt chỗ: Khởi tạo → Đã xác nhận → Đã hủy (*Manage Reservation Lifecycle: Created, Confirmed, Cancelled...*). |
| | **Core Services** | `AppointmentService` (nghiệp vụ lịch hẹn), `ReservationService` (nghiệp vụ đặt chỗ), `PaymentService` (nghiệp vụ thanh toán và đối soát). |
| | **Strategy Pattern (4 Transport Types)** | Hiện thực hóa các thuật toán nghiệp vụ đặc thù cho từng phương tiện vận chuyển:<br>• `AirTicketStrategy`: Quy định giá vé/hạng vé (*Fare rules*), chính sách trễ/delay chuyến bay, phí hủy đổi vé đặc thù, giới hạn đặt chỗ (*booking limits*).<br>• `TrainTicketStrategy`: Lựa chọn toa/vị trí ghế ngồi (*Seat selection*), chỉnh sửa vé, chính sách hoãn chuyến đường sắt.<br>• `BusTicketStrategy`: Quản lý tuyến đường nội tỉnh/liên tỉnh (*Routes*), điều kiện vận chuyển hành khách cụ thể.<br>• `BoatShipTicketStrategy`: Quy định bến cảng (*Port rules*), phân loại tàu/du thuyền (*Vessel type*), quản lý điều kiện khởi hành theo thời tiết (*Weather management*). |
| **4. Data Persistence Tier** | **HikariCP Connection Pool** | Quản lý và tái sử dụng kết nối cơ sở dữ liệu hiệu năng cao, tối ưu hóa xử lý tranh chấp khi có lưu lượng truy cập đặt chỗ đồng thời lớn (*Concurrency Optimization*). |
| | **Spring Data JPA Repositories** | Cung cấp tầng trừu tượng truy cập dữ liệu (sử dụng Generic CRUD, Derived Queries, JPQL và Native SQL). Ánh xạ các thực thể: `Tickets`, `Reservations`, `Users`, `TransDetails`. |
| | **Microsoft SQL Server** | Cơ sở dữ liệu quan hệ đảm bảo tuân thủ nghiêm ngặt chuẩn **ACID** (*Atomicity, Consistency, Isolation, Durability*), bảo vệ tính nhất quán của giao dịch tài chính và trạng thái kho vé. |

---

### III. CƠ CHẾ HOẠT ĐỘNG (MECHANISM)

- **Cơ chế truyền thông tin & Chống lặp giao dịch (RESTful & PRG Pattern):**
  Hệ thống giao tiếp bằng HTTP/REST API. Đối với các biểu mẫu giao dịch đặt chỗ, hệ thống áp dụng cơ chế **POST/Redirect/GET (PRG)**: sau khi client gửi phương thức `POST` để đặt vé/thanh toán, server phản hồi mã Redirect **HTTP 303** sang endpoint `GET` kết quả. Cơ chế này ngăn chặn việc khách hàng vô tình bấm Refresh (F5) khiến lệnh trừ tiền hoặc đặt vé bị nhân đôi.
- **Cơ chế kiểm soát truy cập dựa trên vai trò (RBAC):**
  Mọi request trước khi tới Controller đều phải đi qua bộ lọc bảo mật của Spring Security. Tùy vào định danh người dùng, hệ thống cấp quyền tương ứng (`ROLE_TRAVELER` chỉ được xem/đặt vé của mình; `ROLE_OPERATOR` hay `ADMIN` mới có quyền xem báo cáo, đổi quy tắc nghiệp vụ vé).
- **Cơ chế linh hoạt mở rộng nghiệp vụ vận tải (Strategy Pattern):**
  Tầng Service định nghĩa một interface chung cho việc tính phí, giữ chỗ và thẩm định vé. Khi có yêu cầu, Service Context dựa trên mã loại phương tiện (Hàng không, Tàu hỏa, Xe khách, Tàu thủy) để kích hoạt chính xác implementation tương ứng (`AirTicketStrategy`, `TrainTicketStrategy`, ...). Điều này giúp hệ thống dễ dàng mở rộng loại hình phương tiện mới mà không làm sửa đổi logic cũ (tuân thủ nguyên lý **Open/Closed Principle**).
- **Cơ chế quản lý trạng thái đơn hàng (State Machine):**
  Đảm bảo vé chuyển trạng thái theo một chiều chặt chẽ: `CREATED` (Khởi tạo/Chờ thanh toán) → `CONFIRMED` (Đã thanh toán/Thành công) hoặc `CANCELLED` (Hết hạn giữ chỗ/Hủy bởi khách). Không thể chuyển đổi trạng thái trái quy tắc nghiệp vụ.
- **Cơ chế bảo toàn giao dịch ACID & Tối ưu đồng thời:**
  Khi khách hàng xác nhận giữ chỗ và thanh toán, nhiều bảng (`Reservations`, `Tickets`, `TransDetails`) phải được cập nhật cùng lúc. Cơ chế `@Transactional(rollbackFor = Exception.class)` đảm bảo nếu quá trình trừ chỗ hoặc ghi nhận thanh toán gặp sự cố, hệ thống sẽ tự động rollback toàn bộ về trạng thái trước đó, kết hợp HikariCP điều tiết hàng nghìn kết nối đồng thời tránh tình trạng Race Condition.

---

### IV. SỰ TƯƠNG TÁC GIỮA CÁC THÀNH PHẦN (INTERACTIONS)

Dữ liệu luân chuyển liên tục qua 4 tầng theo chu trình khép kín:

```text
[Client / Browser (React/Angular/Thymeleaf)]
       │                               ▲
       │                               │ HTTP Request / Response (RESTful / PRG Pattern)
       ▼                               │
[DispatcherServlet (Front Controller)]
       │
       ├──► [Spring Security (RBAC: Kiểm tra vai trò & Token)]
       ▼
[Controllers: Appointment / Reservation / TicketCatalog / Payment]
       │                               ▲
       │                               │ Java Method Calls (Data Transfer Objects - DTO)
       ▼                               │
[Business Logic & Service Tier]
       ├─► [Workflow & State Machine] (Kiểm tra & Cập nhật State)
       ├─► [Strategy Pattern (Air / Train / Bus / Boat)] (Tính toán quy tắc riêng)
       └─► [Transaction Boundary (@Transactional)]
       │                               ▲
       │                               │ Spring Data JPA / Hibernate (Entity ORM Mapping)
       ▼                               │
[Spring Data JPA Repositories (Tickets, Reservations, Users, TransDetails)]
       │                               ▲
       ▼                               │ Connection Acquisition & Release
[HikariCP Connection Pool]
       │                               ▲
       ▼                               │ SQL Queries (ACID Compliance)
[Microsoft SQL Server Database]
```

1. **Giao tiếp Client → Controller:** Người dùng thao tác trên trình duyệt (Thymeleaf/React), gửi yêu cầu HTTP. `DispatcherServlet` chặn request, chuyển qua Spring Security để xác thực quyền. Khi hợp lệ, request được chuyển về đúng phương thức của Controller tương ứng.
2. **Giao tiếp Controller → Service:** Controller chuyển đổi dữ liệu HTTP Form/JSON thành các đối tượng truyền tải dữ liệu (**DTO**) và gọi xuống tầng Service bằng các lời gọi hàm thuần túy Java (**Java Method Calls**). Tầng Controller hoàn toàn không chứa nghiệp vụ tính toán.
3. **Xử lý nội bộ tại Service:** Service nhận DTO, kiểm tra vòng đời vé qua `Workflow & State Machine`, sau đó gọi Strategy tương ứng để áp dụng quy định riêng của phương tiện đó.
4. **Giao tiếp Service → Persistence → Database:** Service gọi Repository. Spring Data JPA/Hibernate chuyển đổi các thao tác Entity thành câu lệnh SQL, mượn kết nối từ HikariCP Connection Pooling để ghi/đọc dữ liệu vào bảng vật lý của Microsoft SQL Server.
5. **Phản hồi ngược lên:** Dữ liệu Entity từ database được nạp vào Service, đóng gói ngược lại thành DTO hoặc Model, chuyển lên Controller để render view hoặc trả về JSON cho client.

---

### V. PHÂN TÍCH VÀ SƠ ĐỒ WORKFLOW CỦA HỆ THỐNG

#### 1. Workflow Đặt vé tổng thể (End-to-End Ticket Reservation & PRG Workflow)

1. `[Khách hàng (Traveler)]` gửi `POST /reservations/book` (Dữ liệu chuyến, vị trí ghế, thông tin khách).
2. `[DispatcherServlet]` → `[Spring Security: Kiểm tra quyền ROLE_TRAVELER]` → Binding dữ liệu vào `ReservationRequestDTO` → `[ReservationController]`.
3. `[ReservationController]` gọi Java Method Call truyền DTO xuống `[ReservationService]` (bọc trong `@Transactional`).
4. `[Workflow & State Machine]`: Tạo trạng thái khởi tạo `Status = "CREATED"`.
5. Phân loại Strategy tương ứng:
   - `Air`: Kiểm tra quy định giá, hạng ghế, delay, booking limit.
   - `Train`: Kiểm tra tính khả dụng ghế toa tàu, quy định hoãn.
   - `Bus`: Kiểm tra chặng tuyến đường, điều kiện hành lý.
   - `Boat/Ship`: Kiểm tra điều kiện thời tiết tại cảng, quy tắc tàu.
6. Lưu thông tin giữ chỗ & trừ số lượng ghế khả dụng qua `[Spring Data JPA Repositories]` → `[HikariCP]` → `[Microsoft SQL Server]`.
7. Trả về kết quả thành công kèm Mã Đặt Chỗ (Reservation ID) về `[ReservationController]`.
8. `[ReservationController]` trả về **HTTP 303 Redirect**: `/reservations/{id}/payment-step`.
9. `[Trình duyệt Khách hàng]` gửi `GET /reservations/{id}/payment-step` (Chống F5 gây duplicate booking) → `[Payment Page]` hiển thị hóa đơn tạm tính & lựa chọn cổng thanh toán.

#### 2. Workflow Thẩm định nghiệp vụ đa hình theo 4 loại phương tiện (Transport Appraisal Strategy Workflow)

- `[ReservationService Context]` nhận diện loại phương tiện (`Transport Type`) và phân nhánh:
  - **`AirTicketStrategy`**: Tra cứu Fare Rules; Tính phí hủy/đổi; Kiểm tra hạn mức đặt chỗ theo đợt; Kiểm tra cảnh báo điều kiện delay chuyến bay cho phép.
  - **`TrainTicketStrategy`**: Xác định cấu hình toa tàu; Khóa vị trí ghế đã chọn; Áp dụng chính sách hoãn lịch trình tàu.
  - **`BusTicketStrategy`**: Kiểm tra tuyến đi; Điều kiện cụ thể về điểm đón/trả liên tỉnh.
  - **`BoatShipTicketStrategy`**: Kiểm tra bến cảng (*Port rules*); Xác định phân loại tàu (*Vessel type*); Kiểm tra thời tiết.
- Kết quả thẩm định hợp lệ (*Validation Passed*) → `[State Machine: Xác nhận tính hợp lệ]` → Ghi nhận dữ liệu vào bảng `TransDetails` & `Tickets`.

#### 3. Workflow Xử lý Thanh toán & Cập nhật trạng thái vòng đời vé (Payment & State Machine Lifecycle)

1. `[Khách hàng (Traveler)]` xác nhận thanh toán: `POST /payments/process` (Mã đặt chỗ + Thông tin thẻ/Ví).
2. `[DispatcherServlet]` → `[PaymentController]` truyền `PaymentRequestDTO` xuống `[PaymentService]`.
3. `[PaymentService]` bắt đầu phiên giao dịch: `@Transactional(rollbackFor = Exception.class)` và gọi cổng thanh toán (*Payment Gateway API*).
4. **Nếu thanh toán THẤT BẠI hoặc HẾT HẠN:**
   - `[State Machine]`: Cập nhật `Status = "CANCELLED"`.
   - `[Inventory Service]`: Trả lại ghế trống về bảng `Tickets`.
5. **Nếu thanh toán THÀNH CÔNG:**
   - `[State Machine]`: Chuyển trạng thái `"CREATED"` → `"CONFIRMED"`.
   - `[JPA Repositories]`:
     - Tạo bản ghi thanh toán mới trong bảng `TransDetails`.
     - Cập nhật cờ thanh toán và trạng thái tại bảng `Reservations`.
     - Đánh dấu ghế tại bảng `Tickets` sang `"ĐÃ XUẤT VÉ"`.
   - Commit xuống Microsoft SQL Server thông qua HikariCP.
   - Gửi thông báo & Xuất mã vé điện tử (*E-Ticket / QR Code*) về giao diện.

#### 4. Workflow Đặt lịch hẹn tư vấn trực tiếp (Appointment Booking Workflow)

1. `[Khách hàng / Đại lý (End User)]` gửi form đặt hẹn: `POST /appointments/schedule`.
2. `[DispatcherServlet]` → `[AppointmentController]` gọi `AppointmentBookingDTO` xuống `[AppointmentService]`.
3. `[AppointmentService]` kiểm tra lịch làm việc của Cán bộ / Tư vấn viên theo ngày & kiểm tra số lượng lượt hẹn khả dụng tại văn phòng.
4. Lưu lịch hẹn mới (`@Transactional`) qua `[Spring Data JPA (Appointment Repository)]` → `[HikariCP]` → `[SQL Server]`.
5. Phản hồi xác nhận:
   - `[Internal Staff (Operator / Agent)]`: Nhận thông báo lịch hẹn trên trang quản trị nội bộ.
   - `[End User]`: Nhận email/mã số hẹn xác nhận qua giao diện Thymeleaf/Web UI.
