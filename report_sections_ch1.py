# -*- coding: utf-8 -*-
"""
Chương 1: Cơ sở lý thuyết chuyên sâu cho đồ án Web-Du-Lich.
Đơn sắc chuẩn mực hành chính (100% Black RGBColor(0, 0, 0), Times New Roman 13pt, 1.5 line spacing).
"""

from docx.shared import Pt, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH

def add_chapter_1(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_code_block):
    add_h1(doc, "CHƯƠNG 1: CƠ SỞ LÝ THUYẾT")
    
    # -------------------------------------------------------------------------
    # 1.1. KIẾN TRÚC PHÂN TẦNG ỨNG DỤNG DOANH NGHIỆP
    # -------------------------------------------------------------------------
    add_h2(doc, "1.1. Kiến trúc phân tầng ứng dụng doanh nghiệp (4-Tier Enterprise Architecture)")
    add_p(doc, 
          "Kiến trúc phân tầng (Multi-Tier Architecture) là mô hình kinh điển trong phát triển phần mềm doanh nghiệp, "
          "giải quyết bài toán quản lý độ phức tạp khi hệ thống mở rộng về quy mô dữ liệu và quy tắc nghiệp vụ. "
          "Hệ thống Web-Du-Lich triển khai mô hình 4 tầng phân lập rõ ràng theo nguyên lý phân tách mối quan tâm "
          "(Separation of Concerns - SoC) và nguyên lý đơn nhiệm (Single Responsibility Principle - SRP):")
    
    add_bullet(doc, "1. Tầng Trình diễn (Presentation Tier / Client View): ", 
               "Đảm nhận nhiệm vụ tương tác với người dùng qua trình duyệt web. Tầng này thu nhận các thao tác tìm kiếm chuyến đi, "
               "chọn vị trí ghế trên sơ đồ toa tàu, gửi biểu mẫu đặt vé và hiển thị kết quả. Giao diện được dựng bằng công nghệ "
               "Server-Side Rendering (Thymeleaf) phối hợp HTML5 ngữ nghĩa, CSS3 và JavaScript thuần. "
               "Lựa chọn SSR giúp tối ưu tốc độ kết xuất trang đầu tiên, giảm tải xử lý cho thiết bị client và bảo đảm an toàn "
               "cho mã nguồn giao diện trước nguy cơ can thiệp phía trình duyệt.")
    
    add_bullet(doc, "2. Tầng Điều khiển ứng dụng (Application Controller Tier): ", 
               "Được vận hành bởi bộ điều phối trung tâm Spring DispatcherServlet và các Controller chuyên biệt. "
               "Tầng này đóng vai trò cửa ngõ định tuyến (Routing Gateway): tiếp nhận HTTP Request, bóc tách tham số, "
               "kích hoạt cơ chế xác thực danh tính (Authentication) và phân quyền (Authorization) qua Spring Security, "
               "thực thi kiểm tra tính hợp lệ của dữ liệu đầu vào (Bean Validation - JSR-380) và chuyển tiếp dữ liệu đã làm sạch "
               "xuống tầng dịch vụ.")
    
    add_bullet(doc, "3. Tầng Dịch vụ & Xử lý nghiệp vụ (Business Logic / Service Tier): ", 
               "Là trung tâm xử lý các quy tắc nghiệp vụ đặc thù của 2 phân hệ Hàng không và Đường sắt. Tầng này kiểm soát "
               "vòng đời đơn đặt vé thông qua máy trạng thái (Reservation State Machine: CREATED -> CONFIRMED -> CANCELLED/EXPIRED), "
               "thực thi thuật toán tính giá vé theo Strategy Pattern, kiểm soát thời hạn giữ chỗ 15 phút, tính phí hoàn hủy "
               "và kích hoạt thư viện Google ZXing để tạo mã vé điện tử cùng chuỗi ảnh QR Code Base64.")
    
    add_bullet(doc, "4. Tầng Lưu trữ dữ liệu (Data Persistence Tier): ", 
               "Chịu trách nhiệm bảo đảm tính toàn vẹn và lưu trữ bền vững dữ liệu trên hệ quản trị Microsoft SQL Server. "
               "Tầng này sử dụng Spring Data JPA kết hợp Hibernate ORM, quản lý kết nối qua bể kết nối HikariCP Connection Pool "
               "và kiểm soát an toàn giao dịch bằng chú thích @Transactional.")
    
    add_p(doc, "Bảng 1.1 tổng hợp vai trò, công nghệ sử dụng và phạm vi trách nhiệm của từng tầng trong kiến trúc:")
    
    headers_4tier = ["Tầng kiến trúc", "Công nghệ chủ đạo", "Thành phần mã nguồn chính", "Trách nhiệm chính"]
    data_4tier = [
        ["Presentation Tier", "Thymeleaf, HTML5, CSS3, JavaScript", "templates/catalog/, templates/reservation/, templates/admin/", "Hiển thị giao diện, tiếp nhận form, hiển thị thẻ vé điện tử và sơ đồ khoang tàu."],
        ["Controller Tier", "Spring Web MVC, Spring Security 6", "TicketCatalogController, ReservationController, PaymentController...", "Tiếp nhận HTTP Request, binding DTO, validation, điều phối luồng và chuyển hướng PRG."],
        ["Service Tier", "Spring Service, Strategy Pattern, ZXing", "TicketCatalogService, ReservationService, PaymentService, Air/TrainStrategy", "Xử lý logic tính giá, kiểm soát giữ chỗ 15 phút, sinh mã QR, quản lý trạng thái vé."],
        ["Persistence Tier", "Spring Data JPA, Hibernate, HikariCP, SQL Server", "UserRepository, ReservationRepository, TicketRepository, TransDetailRepository", "Thực thi truy vấn SQL, quản lý kết nối CSDL, bảo đảm giao dịch ACID."]
    ]
    add_table_monochrome(doc, headers_4tier, data_4tier, col_widths=[Inches(1.2), Inches(1.5), Inches(1.7), Inches(1.5)])
    
    # -------------------------------------------------------------------------
    # 1.2. MẪU KIẾN TRÚC SPRING WEB MVC VÀ DISPATCHERSERVLET
    # -------------------------------------------------------------------------
    add_h2(doc, "1.2. Mẫu kiến trúc Spring Web MVC và Bộ điều phối DispatcherServlet")
    add_p(doc, 
          "Spring Web MVC được xây dựng dựa trên mẫu kiến trúc Model-View-Controller kết hợp Front Controller Pattern. "
          "Bộ điều phối trung tâm DispatcherServlet đóng vai trò là điểm tiếp nhận duy nhất (Single Point of Contact) "
          "cho mọi yêu cầu HTTP/HTTPS gửi đến cổng 8080 của máy chủ nhúng Tomcat.")
    
    add_p(doc, "Quy trình xử lý tuần tự một yêu cầu (Request Lifecycle) diễn ra qua 7 giai đoạn kỹ thuật:", bold_prefix="Vòng đời yêu cầu: ")
    add_bullet(doc, "Giai đoạn 1 (Request Ingestion): ", "Trình duyệt gửi HTTP Request đến máy chủ. DispatcherServlet tiếp nhận yêu cầu đầu tiên.")
    add_bullet(doc, "Giai đoạn 2 (Handler Mapping): ", "DispatcherServlet chuyển URL cho RequestMappingHandlerMapping để tra cứu Controller và phương thức cụ thể tương ứng.")
    add_bullet(doc, "Giai đoạn 3 (Handler Execution Chain & Interceptors): ", "Hệ thống duyệt qua các HandlerInterceptor để kiểm tra tiền xử lý (pre-handle), bao gồm kiểm tra phiên đăng nhập và ghi nhật ký truy cập.")
    add_bullet(doc, "Giai đoạn 4 (Handler Adapter & Binding): ", "RequestMappingHandlerAdapter kích hoạt phương thức Controller. Bộ chuyển đổi DataBinder bóc tách các tham số từ HTTP Request (Query String, Form Body, Path Variables) ánh xạ vào đối tượng DTO, đồng thời kích hoạt bộ kiểm tra hợp lệ Bean Validation.")
    add_bullet(doc, "Giai đoạn 5 (Service Execution): ", "Controller tiếp nhận dữ liệu DTO đã được làm sạch, gọi các phương thức tương ứng tại Service Layer để thực hiện logic nghiệp vụ và truy xuất cơ sở dữ liệu.")
    add_bullet(doc, "Giai đoạn 6 (Model & View Resolution): ", "Controller đóng gói dữ liệu kết quả vào đối tượng Model và trả về chuỗi tên View logic (ví dụ: 'reservation/booking_detail'). ViewResolver (cụ thể là ThymeleafViewResolver) định vị tệp template .html tương ứng và thực hiện trộn dữ liệu động.")
    add_bullet(doc, "Giai đoạn 7 (HTTP Response): ", "DispatcherServlet kết xuất mã HTML hoàn chỉnh và trả về trình duyệt với mã trạng thái HTTP 200 OK (hoặc 302 Redirect).")
    
    add_p(doc, "Cơ chế kiểm soát tính hợp lệ dữ liệu (Bean Validation) và Xử lý ngoại lệ tập trung:", bold_prefix="Kiểm tra hợp lệ & Xử lý lỗi: ")
    add_p(doc, 
          "Hệ thống áp dụng chuẩn JSR-380 thông qua Hibernate Validator tại tầng Controller. Các trường dữ liệu trong DTO "
          "được gắn các chú thích ràng buộc như @NotBlank, @NotNull, @Size, @Pattern. Khi dữ liệu gửi lên vi phạm, "
          "Spring tự động thu gom các lỗi vào đối tượng BindingResult mà không làm gián đoạn chương trình. "
          "Đồng thời, lớp GlobalExceptionHandler sử dụng chú thích @ControllerAdvice để bắt các ngoại lệ cấp độ nghiệp vụ "
          "(BusinessException, ResourceNotFoundException), ghi log hệ thống và hiển thị thông báo lỗi thân thiện trên giao diện.")
    
    # -------------------------------------------------------------------------
    # 1.3. MÔ HÌNH KIỂM SOÁT TRUY CẬP DỰA TRÊN VAI TRÒ (RBAC)
    # -------------------------------------------------------------------------
    add_h2(doc, "1.3. Mô hình kiểm soát truy cập dựa trên vai trò (Role-Based Access Control - RBAC)")
    add_p(doc, 
          "Mô hình RBAC phân định quyền hạn truy cập của người dùng dựa trên vai trò mà họ nắm giữ trong tổ chức. "
          "Trong Spring Security 6, các yêu cầu truy cập được kiểm soát bởi chuỗi bộ lọc bảo mật SecurityFilterChain "
          "được cấu hình tường minh tại tệp SecurityConfig.java.")
    
    add_p(doc, "Ma trận phân quyền chi tiết cho 4 vai trò trong hệ thống:", bold_prefix="Ma trận phân quyền: ")
    
    headers_rbac_full = ["Vai trò", "Mô tả đối tượng", "Đường dẫn URL kiểm soát", "Quyền hạn chi tiết"]
    data_rbac_full = [
        ["ROLE_TRAVELER", "Hành khách cá nhân", "/reservation/**, /payment/**, /customer/my-bookings, /appointments/schedule", "Tìm kiếm chuyến đi, chọn chỗ ngồi/toa tàu, giữ chỗ 15 phút, thanh toán, xem vé QR Code, tra cứu đơn của mình, đăng ký tư vấn sau đặt vé."],
        ["ROLE_AGENT", "Đại lý bán vé đối tác", "/agent/**, /reservation/**", "Đặt vé đoàn số lượng lớn cho tour du lịch, theo dõi danh sách booking của đại lý, tra cứu công nợ."],
        ["ROLE_OPERATOR", "Nhân viên điều hành", "/admin/appointments/**, /admin/reservations/**", "Tiếp nhận danh sách lịch hẹn tư vấn sau khi khách đặt vé, liên hệ hỗ trợ, kiểm tra tình trạng chỗ ngồi và hỗ trợ đổi chuyến."],
        ["ROLE_ADMIN", "Quản trị viên hệ thống", "/admin/**", "Toàn quyền quản trị: thêm/sửa chuyến bay, cấu hình đoàn tàu và toa xe, quản lý tài khoản người dùng, giám sát báo cáo doanh thu."]
    ]
    add_table_monochrome(doc, headers_rbac_full, data_rbac_full, col_widths=[Inches(1.3), Inches(1.3), Inches(1.5), Inches(1.8)])
    
    add_p(doc, "Các cơ chế bảo mật chuyên sâu:", bold_prefix="Bảo mật chuyên sâu: ")
    add_bullet(doc, "Mã hóa mật khẩu BCrypt: ", 
               "Toàn bộ mật khẩu trong bảng NguoiDung được băm bằng thuật toán BCrypt với hệ số chi phí (cost factor) 10 vòng lặp. "
               "Thuật toán tự động sinh chuỗi muối ngẫu nhiên (salt) 128-bit cho mỗi mật khẩu, ngăn chặn hoàn toàn tấn công Rainbow Table.")
    add_bullet(doc, "Phòng thủ CSRF (Cross-Site Request Forgery): ", 
               "Bắt buộc kiểm tra mã CSRF Token đối với tất cả các biểu mẫu sử dụng phương thức POST, PUT, DELETE.")
    add_bullet(doc, "Bảo vệ dữ liệu đơn hàng (Data Privacy Guard): ", 
               "Phương thức validateBookingAccess() tại Controller ngăn chặn người dùng xem trộm đơn hàng của người khác: "
               "khách hàng bắt buộc phải nhập đúng số điện thoại đã dùng khi đặt vé hoặc đăng nhập đúng tài khoản sở hữu đơn.")
    
    # -------------------------------------------------------------------------
    # 1.4. CÁC MẪU THIẾT KẾ PHẦN MỀM CỐT LÕI (DESIGN PATTERNS)
    # -------------------------------------------------------------------------
    add_h2(doc, "1.4. Các mẫu thiết kế phần mềm cốt lõi (Design Patterns)")
    add_p(doc, 
          "Hệ thống ứng dụng 5 mẫu thiết kế hướng đối tượng kinh điển nhằm bảo đảm tính module hóa và khả năng mở rộng:")
    
    add_bullet(doc, "1. Strategy Pattern (Mẫu Chiến lược) & Nguyên lý Open/Closed (OCP): ", 
               "Giải quyết bài toán khác biệt nghiệp vụ giữa Vé máy bay và Vé tàu hỏa. "
               "Interface TicketStrategy định nghĩa hợp đồng chung gồm 4 phương thức: getTransportType(), calculatePrice(), "
               "validateReservation() và calculateCancellationFee(). Lớp AirTicketStrategy cài đặt quy tắc hàng không "
               "(thuế sân bay 120.000 VNĐ, phụ thu thương gia 80%, thẩm định CCCD 12 số, tỷ lệ em bé <= người lớn). "
               "Lớp TrainTicketStrategy cài đặt quy tắc đường sắt (bảo hiểm 10.000 VNĐ, giảm giá sinh viên 10%, người cao tuổi 15%, trẻ em 25%). "
               "Khi cần bổ sung phương tiện thứ 3 (ví dụ vé xe khách cao tốc), hệ thống chỉ cần thêm BusTicketStrategy mà không sửa đổi mã nguồn sẵn có.")
    
    add_bullet(doc, "2. Factory Pattern (Mẫu Nhà máy): ", 
               "Lớp TicketStrategyFactory sử dụng cơ chế Dependency Injection của Spring để tự động thu thập các triển khai TicketStrategy "
               "vào một Map<TransportType, TicketStrategy>. Phương thức getStrategy(type) cung cấp đối tượng xử lý tại thời điểm chạy với độ phức tạp O(1).")
    
    add_bullet(doc, "3. Post / Redirect / Get (PRG Pattern): ", 
               "Ngăn chặn việc gửi lặp biểu mẫu. Khi người dùng bấm 'Xác nhận đặt vé' hoặc 'Thanh toán' qua HTTP POST, "
               "máy chủ xử lý lưu dữ liệu rồi phản hồi mã HTTP 302 Redirect chuyển hướng sang trang GET /reservation/{code}/payment. "
               "Nếu người dùng nhấn phím F5 để nạp lại trang, trình duyệt chỉ gửi lại yêu cầu GET, triệt tiêu nguy cơ trừ tiền hoặc tạo đơn 2 lần.")
    
    add_bullet(doc, "4. Front Controller Pattern: ", 
               "Cài đặt thông qua DispatcherServlet, đóng vai trò đầu mối điều phối tập trung cho toàn bộ luồng xử lý web.")
    
    add_bullet(doc, "5. Data Transfer Object (DTO Pattern): ", 
               "Phân định ranh giới rõ ràng giữa lớp lưu trữ dữ liệu (JPA Entities) và dữ liệu trao đổi qua mạng (DTOs: "
               "ReservationRequestDto, PassengerDto, PaymentRequestDto). DTO chỉ chứa các thuộc tính cần thiết của biểu mẫu, "
               "ngăn chặn lỗ hổng Mass Assignment khi kẻ tấn công cố tình sửa đổi các trường nhạy cảm như vai_tro hay tong_tien.")
    
    # -------------------------------------------------------------------------
    # 1.5. CƠ CHẾ QUẢN LÝ GIAO DỊCH VÀ TẦNG TRUY XUẤT DỮ LIỆU ORM
    # -------------------------------------------------------------------------
    add_h2(doc, "1.5. Cơ chế quản lý giao dịch và tầng truy xuất dữ liệu ORM")
    add_p(doc, 
          "Các thao tác đặt vé và thanh toán đòi hỏi tính toàn vẹn dữ liệu ở mức độ cao. "
          "Hệ thống triển khai cơ chế quản lý giao dịch khai báo thông qua chú thích @Transactional(rollbackFor = Exception.class) "
          "tại tầng dịch vụ, bảo đảm trọn vẹn 4 đặc tính ACID:")
    
    add_bullet(doc, "Atomicity (Tính nguyên tử): ", 
               "Khi đặt vé cho một nhóm 3 người, thao tác cập nhật trạng thái của 3 ghế sang HELD và tạo đơn DonDatCho "
               "phải cùng thành công trọn vẹn. Nếu xảy ra lỗi ở ghế thứ 3, toàn bộ các thao tác trước đó tự động Rollback về trạng thái ban đầu.")
    add_bullet(doc, "Consistency (Tính nhất quán): ", 
               "Dữ liệu luôn tuân thủ các ràng buộc toàn vẹn khóa ngoại và ràng buộc Check Constraints trong suốt vòng đời giao dịch.")
    add_bullet(doc, "Isolation (Tính cô lập): ", 
               "Mức độ cô lập READ_COMMITTED kết hợp câu lệnh cập nhật có điều kiện giúp ngăn chặn hiện tượng đọc dữ liệu bẩn (Dirty Read) "
               "và xung đột khi hai người dùng cùng bấm giữ một vị trí ghế tại cùng một thời điểm.")
    add_bullet(doc, "Durability (Tính bền vững): ", 
               "Ngay sau khi giao dịch được Commit, toàn bộ dữ liệu đơn vé, lịch sử giao dịch và mã QR Code được ghi cố định "
               "xuống tệp tin cơ sở dữ liệu trên ổ cứng của Microsoft SQL Server.")
    
    add_p(doc, 
          "Tầng truy xuất dữ liệu kết hợp Spring Data JPA và Hibernate ORM giúp ánh xạ các bảng quan hệ sang các đối tượng thực thể Java. "
          "Hạ tầng bể kết nối HikariCP duy trì sẵn tập hợp các kết nối mở đến SQL Server, tái sử dụng hiệu quả tài nguyên mạng "
          "và giảm thiểu thời gian trễ của mỗi truy vấn xuống dưới 50 mili-giây.")

print("Loaded chapter 1 builder")
