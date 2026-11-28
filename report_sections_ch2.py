# -*- coding: utf-8 -*-
"""
Chương 2: Kiến trúc tổng thể, các chức năng và workflow cho đồ án Web-Du-Lich.
Đơn sắc chuẩn mực hành chính (100% Black RGBColor(0, 0, 0), Times New Roman 13pt, 1.5 line spacing).
"""

import os
from docx.shared import Pt, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH

def add_chapter_2(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_image_figure, add_code_block):
    add_h1(doc, "CHƯƠNG 2: KIẾN TRÚC TỔNG THỂ, CÁC CHỨC NĂNG VÀ SƠ ĐỒ DÒNG CHẢY CÔNG VIỆC (WORKFLOW)")
    
    # -------------------------------------------------------------------------
    # 2.1. SƠ ĐỒ KIẾN TRÚC TỔNG THỂ 4 TẦNG
    # -------------------------------------------------------------------------
    add_h2(doc, "2.1. Sơ đồ kiến trúc tổng thể 4 tầng (4-Tier Architecture)")
    add_p(doc, 
          "Hình 2.1 mô tả sơ đồ kiến trúc đa tầng tổng thể của hệ thống Web-Du-Lich. "
          "Kiến trúc biểu diễn mối quan hệ tương tác giữa 4 nhóm tác nhân, tầng giao diện trình duyệt, "
          "máy chủ ứng dụng Spring Boot và máy chủ cơ sở dữ liệu Microsoft SQL Server:")
    
    arch_img = os.path.join("docs", "system_architecture.png")
    add_image_figure(doc, arch_img, "Hình 2.1: Sơ đồ kiến trúc đa tầng tổng thể hệ thống Web-Du-Lich", width_inches=6.0)
    
    add_p(doc, "Mô tả chi tiết các khối thành phần kỹ thuật trong sơ đồ kiến trúc:", bold_prefix="Phân tích thành phần: ")
    add_bullet(doc, "Khối Trình duyệt Khách hàng (Client Tier): ", 
               "Người dùng gửi yêu cầu HTTP/HTTPS qua trình duyệt web trên máy tính để bàn hoặc thiết bị di động. "
               "Giao diện tương thích chuẩn Responsive Design, sử dụng HTML5 ngữ nghĩa và CSS thuần, kết xuất mã giao diện từ máy chủ.")
    add_bullet(doc, "Máy chủ nhúng Apache Tomcat (Cổng 8080): ", 
               "Là máy chủ ứng dụng nhúng sẵn trong Spring Boot, hoạt động theo mô hình Non-blocking I/O đa luồng, "
               "đóng vai trò tiếp nhận kết nối mạng từ client và điều phối vào Spring Context.")
    add_bullet(doc, "Bộ lọc Bảo mật Spring Security 6: ", 
               "Chặn trước DispatcherServlet để kiểm tra tính hợp lệ của phiên làm việc (Session), xác thực tài khoản qua "
               "UserDetailsServiceImpl, thẩm tra vai trò người dùng theo ma trận RBAC và kiểm tra chữ ký mã CSRF Token.")
    add_bullet(doc, "Bộ điều phối DispatcherServlet & Controllers: ", 
               "Tiếp nhận yêu cầu đã qua bộ lọc bảo mật, tra cứu HandlerMapping để định tuyến đến các lớp điều khiển chuyên trách: "
               "TicketCatalogController (tìm kiếm vé), ReservationController (đặt chỗ và giữ chỗ), PaymentController (thanh toán giao dịch), "
               "AppointmentController (đăng ký tư vấn) và AdminController (báo cáo quản trị).")
    add_bullet(doc, "Tầng Dịch vụ & Động cơ Chiến lược (Service Tier & Strategy Engine): ", 
               "Hiện thực hóa logic nghiệp vụ thông qua TicketStrategyFactory và 2 bộ quy tắc AirTicketStrategy, TrainTicketStrategy. "
               "Tích hợp thêm module QrCodeService (sử dụng thư viện ZXing) để sinh mã QR Code vé điện tử dạng Base64 và EmailService gửi thông báo.")
    add_bullet(doc, "Tầng Truy xuất JPA & Bể kết nối HikariCP: ", 
               "Giao tiếp với hệ quản trị CSDL qua giao thức JDBC trên cổng TCP 1433, quản lý vòng đời kết nối và tối ưu hóa truy vấn thông qua các Repository.")
    add_bullet(doc, "Máy chủ Cơ sở dữ liệu Microsoft SQL Server: ", 
               "Lưu trữ dữ liệu bền vững trên cơ sở dữ liệu DatVeDuLich gồm 4 bảng cốt lõi (NguoiDung, DonDatCho, Ve, GiaoDich) với đầy đủ các chỉ mục tối ưu.")
    
    # -------------------------------------------------------------------------
    # 2.2. DANH MỤC PHÂN HỆ CHỨC NĂNG
    # -------------------------------------------------------------------------
    add_h2(doc, "2.2. Danh mục phân hệ chức năng người dùng & quản trị")
    add_p(doc, 
          "Hệ thống cung cấp 8 phân hệ chức năng hoàn chỉnh, phục vụ đồng bộ cho khách vãng lai, khách hàng thành viên, "
          "đại lý bán vé, nhân viên phòng vé và quản trị viên hệ thống:")
    
    headers_funcs_full = ["Mã PH", "Tên phân hệ chức năng", "Tác nhân (Actor)", "Điều kiện tiên quyết", "Mô tả nghiệp vụ chính", "Kết quả đầu ra"]
    data_funcs_full = [
        ["PH01", "Tra cứu vé đa phương tiện", "Khách vãng lai, Thành viên, Đại lý", "Không yêu cầu đăng nhập", "Tìm kiếm chuyến bay (3 hãng) và tàu hỏa (SE1, SE3, SE5 qua 11 ga); lọc theo ngày đi, ga đi/đến, hạng vé và mức giá.", "Danh sách chuyến đi mở bán kèm giá vé."],
        ["PH02", "Sơ đồ chọn toa & ghế tàu", "Hành khách, Đại lý", "Chọn chuyến tàu cụ thể", "Render trực quan sơ đồ khoang tàu (ngồi mềm 64 chỗ, K6 42 chỗ, K4 28 chỗ); chọn ghế; tự động kiểm tra ghế trống thời gian thực.", "Vị trí ghế được chọn trên giao diện."],
        ["PH03", "Đặt giữ chỗ thời gian thực", "Hành khách, Đại lý", "Đã chọn chuyến và vị trí ghế", "Khóa giữ chỗ 15 phút (máy bay) hoặc 10 phút (tàu hỏa); kiểm tra số CCCD 12 số của người lớn; kiểm soát tỷ lệ em bé; tự động hủy khi hết hạn.", "Đơn DonDatCho trạng thái CREATED."],
        ["PH04", "Thanh toán đa kênh", "Hành khách, Đại lý", "Đơn vé còn trong hạn giữ chỗ", "Thanh toán qua VNPAY-QR, Thẻ ngân hàng, Chuyển khoản, Tiền mặt; ghi nhận đối soát tài chính vào bảng GiaoDich.", "Giao dịch SUCCESS, đơn chuyển CONFIRMED."],
        ["PH05", "Phát hành vé điện tử & QR", "Hành khách", "Thanh toán thành công", "Sinh mã vé điện tử ETK-AIR / ETK-TRN; tạo ảnh QR Code Base64 bằng thư viện ZXing; kết xuất thẻ lên phương tiện (Boarding Pass).", "Thẻ vé điện tử có mã QR Code."],
        ["PH06", "Đăng ký tư vấn sau đặt vé", "Hành khách đã có đơn vé", "Có mã đơn CREATED hoặc CONFIRMED", "Đăng ký tư vấn dịch vụ gia tăng (hành lý, nâng hạng, hóa đơn VAT đoàn); lưu trực tiếp vào DonDatCho; điều phối cho Operator.", "Cập nhật co_hen_tu_van = 1 trong đơn."],
        ["PH07", "Tra cứu đơn đặt vé cá nhân", "Hành khách, Đại lý", "Có mã đơn hoặc đăng nhập", "Khách có tài khoản xem trong trang cá nhân; khách vãng lai tra cứu nhanh và bảo mật bằng Số điện thoại + Mã đặt chỗ.", "Hiển thị chi tiết đơn vé và trạng thái."],
        ["PH08", "Quản trị hệ thống (Admin)", "Quản trị viên (ROLE_ADMIN)", "Đăng nhập quyền ADMIN", "Thống kê doanh thu theo phương tiện; số vé mở bán; tỷ lệ lấp đầy ghế (Occupancy Rate); quản lý tài khoản và phân quyền.", "Dashboard báo cáo số liệu toàn diện."]
    ]
    add_table_monochrome(doc, headers_funcs_full, data_funcs_full, col_widths=[Inches(0.5), Inches(1.3), Inches(1.1), Inches(1.1), Inches(1.4), Inches(1.1)])
    
    # -------------------------------------------------------------------------
    # 2.3. SƠ ĐỒ DÒNG CHẢY CÔNG VIỆC CHI TIẾT
    # -------------------------------------------------------------------------
    add_h2(doc, "2.3. Sơ đồ dòng chảy công việc chi tiết (System Workflows)")
    
    # 2.3.1. WORKFLOW 1
    add_h3(doc, "2.3.1. Workflow 1: Tìm kiếm chuyến bay và Giữ chỗ vé máy bay (Air Ticket Booking & Hold)")
    add_p(doc, 
          "Quy trình đặt vé máy bay đòi hỏi kiểm tra nghiêm ngặt về thông tin giấy tờ tùy thân và cơ chế giữ chỗ có thời hạn. "
          "Hình 2.2 mô tả dòng chảy công việc từ khi tìm kiếm đến khi khóa giữ chỗ thành công:")
    
    wf1_img = os.path.join("docs", "workflow_flight_booking.png")
    add_image_figure(doc, wf1_img, "Hình 2.2: Sơ đồ dòng chảy công việc đặt vé máy bay và giữ chỗ 15 phút (Workflow 1)", width_inches=6.0)
    
    add_p(doc, "Các giai đoạn xử lý chi tiết trong luồng đặt vé máy bay:")
    add_bullet(doc, "Bước 1 - Tìm kiếm chuyến bay: ", "Người dùng chọn sân bay đi, sân bay đến, ngày bay và số lượng hành khách trên thanh tìm kiếm. Hệ thống truy vấn các bản ghi Ve có loai_phuong_tien = 'AIR' và trang_thai = 'AVAILABLE'.")
    add_bullet(doc, "Bước 2 - Lựa chọn Hạng vé: ", "Người dùng chọn chuyến bay và hạng vé (Phổ thông hoặc Thương gia). Hạng Thương gia tự động áp dụng phụ thu +80% giá cơ bản theo đúng chiến lược AirTicketStrategy.")
    add_bullet(doc, "Bước 3 - Nhập thông tin hành khách: ", "Người dùng điền họ tên, loại hành khách (Người lớn, Trẻ em, Em bé) và số CCCD/Hộ chiếu.")
    add_bullet(doc, "Bước 4 - Thẩm định điều kiện (Validation): ", 
               "Lớp AirTicketStrategy thực hiện kiểm tra: (1) Bắt buộc phải có ít nhất 1 người lớn đi kèm; "
               "(2) Số lượng em bé dưới 2 tuổi không được vượt quá số lượng người lớn (quy chuẩn an toàn hàng không); "
               "(3) Số giấy tờ của người lớn bắt buộc đúng định dạng CCCD 12 chữ số hoặc Hộ chiếu (1 chữ cái kèm 7-8 chữ số). "
               "Nếu vi phạm, hệ thống ném BusinessException và yêu cầu người dùng chỉnh sửa.")
    add_bullet(doc, "Bước 5 - Tính toán tổng tiền: ", 
               "Công thức tính giá vé máy bay cho từng hành khách: "
               "GiaCuoi = (GiaGoc * HeSoKhach) + ThueSanBay (120.000 VNĐ) + PhuThuThuongGia. "
               "Trong đó: Người lớn có HeSoKhach = 1.0; Trẻ em = 0.75; Em bé = 0.10 (miễn phí thuế sân bay cho em bé).")
    add_bullet(doc, "Bước 6 - Khóa chỗ 15 phút & Chuyển hướng PRG: ", 
               "Hệ thống chuyển trạng thái các vé sang HELD, tạo đơn DonDatCho trạng thái CREATED với han_giu_cho = now() + 15 phút. "
               "Sau đó trả về mã chuyển hướng HTTP 302 Redirect sang trang thanh toán.")
    
    # 2.3.2. WORKFLOW 2
    add_h3(doc, "2.3.2. Workflow 2: Chọn vị trí toa/ghế tàu hỏa & Chống xung đột chỗ ngồi (Train Seat Selection)")
    add_p(doc, 
          "Đặc thù ngành đường sắt cho phép hành khách chọn trực tiếp vị trí ghế hoặc giường nằm trên sơ đồ toa tàu. "
          "Hình 2.3 mô tả chi tiết quy trình chọn ghế trực quan và thuật toán giải quyết tranh chấp chỗ ngồi:")
    
    wf2_img = os.path.join("docs", "workflow_train_seat_overlap.png")
    add_image_figure(doc, wf2_img, "Hình 2.3: Sơ đồ chọn vị trí ghế tàu hỏa và cơ chế chống xung đột tranh chấp chỗ (Workflow 2)", width_inches=6.0)
    
    add_p(doc, "Thuật toán xử lý và quy tắc nghiệp vụ vé tàu hỏa:")
    add_bullet(doc, "Cấu trúc Toa xe: ", "Đoàn tàu SE được mô hình hóa thành 3 loại toa: Toa ngồi mềm điều hòa (64 ghế), Toa giường nằm khoang 6 (K6 - 42 giường), Toa giường nằm VIP khoang 4 (K4 - 28 giường). Trạng thái ghế hiển thị bằng màu sắc trực quan (Trống, Đang giữ chỗ, Đã bán).")
    add_bullet(doc, "Kiểm soát tranh chấp chỗ ngồi đồng thời (Concurrency Control): ", 
               "Khi người dùng click chọn ghế số 15 toa 2, hệ thống thực thi câu lệnh kiểm tra điều kiện ngay tại tầng CSDL: "
               "SELECT id FROM Ve WHERE so_hieu_chuyen = ? AND so_ghe = ? AND trang_thai = 'AVAILABLE'. "
               "Nếu ghế còn trống, hệ thống cập nhật sang HELD. Nếu ghế đã bị người khác chọn trước đó dù chỉ 1 mili-giây, "
               "hệ thống từ chối yêu cầu và thông báo vị trí này đã có người đặt, bảo đảm không bao giờ xảy ra tình trạng bán trùng ghế.")
    add_bullet(doc, "Thuật toán tính giá vé tàu hỏa theo đối tượng: ", 
               "GiaCuoi = (GiaGoc * (1 - TiLeGiamGia)) + PhiBaoHiemDuongSat (10.000 VNĐ). "
               "Trong đó: Trẻ em giảm 25%, Học sinh/Sinh viên giảm 10%, Người cao tuổi (>= 60 tuổi) giảm 15%.")
    add_bullet(doc, "Thời hạn giữ chỗ: ", "Vé tàu hỏa được khóa giữ chỗ trong thời gian 10 phút để người dùng hoàn tất thanh toán.")
    
    # 2.3.3. WORKFLOW 3
    add_h3(doc, "2.3.3. Workflow 3: Thanh toán an toàn đa kênh & Tự động phát hành vé điện tử mã QR Code")
    add_p(doc, 
          "Workflow 3 đảm nhận khâu xử lý giao dịch thanh toán tài chính và phát hành vé điện tử có mã QR:")
    add_bullet(doc, "1. Lựa chọn cổng thanh toán: ", "Người dùng chọn 1 trong 4 hình thức: VNPAY-QR (quét mã VietQR trên ứng dụng ngân hàng), Thẻ quốc tế/nội địa, Chuyển khoản ngân hàng trực tiếp, hoặc Tiền mặt tại phòng vé.")
    add_bullet(doc, "2. Kiểm tra tính hợp lệ của hạn giữ chỗ: ", "Trước khi thực hiện giao dịch, PaymentService so sánh thời gian hiện tại với han_giu_cho. Nếu đã quá 15 phút, hệ thống từ chối thanh toán, cập nhật DonDatCho sang EXPIRED và trả lại vé về trạng thái AVAILABLE.")
    add_bullet(doc, "3. Ghi nhận giao dịch tài chính (GiaoDich): ", "Tạo một bản ghi mới trong bảng GiaoDich với mã giao dịch duy nhất (TXN-...), số tiền, phương thức và trạng thái SUCCESS. Đồng thời cập nhật DonDatCho sang CONFIRMED.")
    add_bullet(doc, "4. Tự động phát hành Vé điện tử (E-Ticket): ", "Cập nhật tất cả các bản ghi Ve thuộc đơn sang trạng thái ISSUED, sinh mã vé điện tử chính thức theo quy chuẩn: ETK-AIR-[Mã số] hoặc ETK-TRN-[Mã số].")
    add_bullet(doc, "5. Sinh mã QR Code offline (ZXing Engine): ", "QrCodeService mã hóa chuỗi thông tin vé (Mã vé, Chuyến bay/Tàu, Tên khách, Số ghế, Ngày giờ khởi hành) thành ảnh mã vạch hai chiều QR Code (300x300 pixel), chuyển đổi thành chuỗi Base64 (data:image/png;base64,...) lưu cố định vào cột du_lieu_qr của bảng Ve.")
    add_bullet(doc, "6. Kết xuất Thẻ lên tàu/máy bay (Boarding Pass) & Gửi Email: ", "Hệ thống hiển thị giao diện thẻ vé điện tử hoàn chỉnh và kích hoạt EmailService gửi thư điện tử xác nhận kèm mã vé về hòm thư khách hàng.")
    
    # 2.3.4. WORKFLOW 4
    add_h3(doc, "2.3.4. Workflow 4: Đăng ký lịch hẹn tư vấn chuyến đi sau khi đặt vé (Post-Booking Consultation)")
    add_p(doc, 
          "Hình 2.4 mô tả quy trình tiếp nhận và xử lý yêu cầu tư vấn sau khi khách hàng đã đặt vé thành công theo mô hình PRG:")
    
    wf4_img = os.path.join("docs", "workflow_consultation_prg.png")
    add_image_figure(doc, wf4_img, "Hình 2.4: Sơ đồ quy trình đăng ký lịch hẹn tư vấn sau khi đặt vé theo mô hình PRG (Workflow 4)", width_inches=6.0)
    
    add_p(doc, "Chi tiết quy trình tích hợp tư vấn sau đặt vé:")
    add_bullet(doc, "1. Điều kiện kích hoạt: ", "Khách hàng phải có mã đơn đặt vé hợp lệ (trạng thái CREATED hoặc CONFIRMED). Hệ thống không mở tiếp nhận tư vấn tự do nhằm tập trung phục vụ khách hàng thực tế.")
    add_bullet(doc, "2. Nhập biểu mẫu tư vấn: ", "Khách hàng chọn thời gian hẹn mong muốn và nhập ghi chú yêu cầu hỗ trợ (mua thêm hành lý ký gửi, đặt suất ăn đặc biệt trên tàu, hỗ trợ đón tiễn, xuất hóa đơn VAT doanh nghiệp).")
    add_bullet(doc, "3. Cập nhật trực tiếp vào DonDatCho: ", "Yêu cầu POST gửi đến /appointments/schedule. Controller tiếp nhận, cập nhật trực tiếp vào các cột: co_hen_tu_van = 1, ngay_hen_tu_van, ghi_chu_tu_van và trang_thai_tu_van = 'PENDING' của bản ghi DonDatCho tương ứng, sau đó phản hồi HTTP Redirect sang /appointments/success.")
    add_bullet(doc, "4. Xử lý tại phòng vé: ", "Nhân viên phòng vé (ROLE_OPERATOR) theo dõi danh sách lịch hẹn trên Dashboard, tiếp nhận cuộc hẹn (gán nhan_vien_tu_van_id), liên hệ khách hàng và chuyển trạng thái sang CONFIRMED hoặc COMPLETED.")

print("Loaded chapter 2 builder")
