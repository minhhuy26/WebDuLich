# -*- coding: utf-8 -*-
"""
Chương 3: Cài đặt chương trình chuyên sâu cho đồ án Web-Du-Lich.
Đơn sắc chuẩn mực hành chính (100% Black RGBColor(0, 0, 0), Times New Roman 13pt, 1.5 line spacing).
"""

import os
from docx.shared import Pt, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH

def add_chapter_3(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_image_figure, add_code_block):
    add_h1(doc, "CHƯƠNG 3: CÀI ĐẶT CHƯƠNG TRÌNH")
    
    # -------------------------------------------------------------------------
    # 3.1. THIẾT KẾ CƠ SỞ DỮ LIỆU QUAN HỆ
    # -------------------------------------------------------------------------
    add_h2(doc, "3.1. Thiết kế cơ sở dữ liệu quan hệ (Microsoft SQL Server Schema)")
    
    add_h3(doc, "3.1.1. Mô hình 4 bảng cốt lõi tinh gọn & Tối ưu hóa quan hệ")
    add_p(doc, 
          "Trong thiết kế ban đầu của nhiều hệ thống đặt vé, chức năng tư vấn khách hàng thường được tách thành bảng LichHen độc lập. "
          "Tuy nhiên, qua phân tích thực tế, khách hàng chỉ phát sinh nhu cầu tư vấn sau khi đã hoàn tất đặt vé hoặc mua vé "
          "(để được hỗ trợ các dịch vụ gia tăng như mua thêm hành lý ký gửi, đặt suất ăn đặc biệt trên tàu/máy bay, hỗ trợ check-in sớm, "
          "hoặc xuất hóa đơn VAT cho đoàn). Việc duy trì một bảng LichHen riêng lẻ dẫn đến tình trạng dư thừa dữ liệu "
          "(lặp lại các cột ho_ten, so_dien_thoai, email khách hàng) và đòi hỏi thêm các phép JOIN phức tạp khi truy vấn. "
          "Do đó, hệ thống đã chuẩn hóa CSDL xuống đúng 4 BẢNG CỐT LÕI bằng cách tích hợp trực tiếp các thuộc tính tư vấn vào bảng DonDatCho:")
    
    headers_4tbl_full = ["STT", "Tên bảng CSDL", "Khóa chính (PK) / Khóa ngoại (FK)", "Chức năng và Vai trò nghiệp vụ trong hệ thống"]
    data_4tbl_full = [
        ["1", "NguoiDung", "PK: id", "Lưu trữ tài khoản đăng nhập, mật khẩu băm BCrypt, thông tin liên hệ và phân quyền theo 4 vai trò RBAC (ROLE_TRAVELER, ROLE_AGENT, ROLE_OPERATOR, ROLE_ADMIN)."],
        ["2", "DonDatCho", "PK: id\nFK: nguoi_dung_id -> NguoiDung(id)\nFK: nhan_vien_tu_van_id -> NguoiDung(id)", "Quản lý đơn giữ chỗ 15 phút cho vé máy bay và vé tàu hỏa, tổng tiền, trạng thái đơn; TÍCH HỢP trực tiếp các trường thông tin lịch hẹn tư vấn sau khi đặt vé."],
        ["3", "Ve", "PK: id\nFK: don_dat_cho_id -> DonDatCho(id)", "Vừa làm kho chỗ ngồi mở bán, vừa lưu chi tiết vé của từng hành khách, số ghế, giá vé sau chiết khấu, mã vé điện tử và chuỗi ảnh QR Code Base64."],
        ["4", "GiaoDich", "PK: id\nFK: don_dat_cho_id -> DonDatCho(id)", "Lưu nhật ký các lần thanh toán qua VNPAY, thẻ ngân hàng, chuyển khoản hoặc tiền mặt, đồng thời ghi nhận các khoản hoàn tiền khi khách hủy vé phục vụ đối soát."]
    ]
    add_table_monochrome(doc, headers_4tbl_full, data_4tbl_full, col_widths=[Inches(0.4), Inches(1.2), Inches(1.8), Inches(2.5)])
    
    erd_img = os.path.join("docs", "erd_database_diagram_vn.png")
    add_image_figure(doc, erd_img, "Hình 3.1: Sơ đồ thực thể quan hệ (ERD) 4 bảng cốt lõi chuẩn hóa tiếng Việt", width_inches=6.0)
    
    ssms_img = os.path.join("docs", "ssms_database_diagram.png")
    add_image_figure(doc, ssms_img, "Hình 3.2: Sơ đồ cơ sở dữ liệu thực tế trong Microsoft SQL Server Management Studio (SSMS)", width_inches=5.5)
    
    add_p(doc, "Lược đồ quan hệ hình thức (Relational Schema Notation) biểu diễn bằng văn bản:")
    add_bullet(doc, "NguoiDung: ", "(id [PK], ten_dang_nhap, mat_khau, ho_ten, email, so_dien_thoai, vai_tro, trang_thai, ngay_tao)")
    add_bullet(doc, "DonDatCho: ", "(id [PK], ma_dat_cho, nguoi_dung_id [FK], ten_khach_hang, so_dien_thoai, email, loai_phuong_tien, diem_di, diem_den, ngay_di, ngay_ve, la_khu_hoi, so_luong_khach, tong_tien, trang_thai, han_giu_cho, ly_do_huy, co_hen_tu_van, ngay_hen_tu_van, ghi_chu_tu_van, trang_thai_tu_van, nhan_vien_tu_van_id [FK], ngay_tao, ngay_cap_nhat)")
    add_bullet(doc, "Ve: ", "(id [PK], don_dat_cho_id [FK], loai_phuong_tien, so_hieu_chuyen, ten_phuong_tien, tuyen_duong, diem_di, diem_den, gio_di, gio_den, so_ghe, hang_ve, ten_hanh_khach, so_cccd, loai_khach, gia_goc, phi_dich_vu, phu_phi, gia_cuoi, ma_ve_dien_tu, du_lieu_qr, trang_thai, ngay_tao)")
    add_bullet(doc, "GiaoDich: ", "(id [PK], don_dat_cho_id [FK], ma_giao_dich, so_tien, phuong_thuc, trang_thai, ma_tham_chieu, ghi_chu, thoi_gian_giao_dich)")
    
    add_h3(doc, "3.1.2. Phân tích chuẩn hóa 3NF và Ràng buộc toàn vẹn")
    add_p(doc, 
          "Cơ sở dữ liệu được chứng minh đạt chuẩn Dạng chuẩn 3 (Third Normal Form - 3NF):")
    add_bullet(doc, "Dạng chuẩn 1 (1NF): ", "Mọi thuộc tính trong cả 4 bảng đều mang tính nguyên tử (Atomic values), không có thuộc tính đa trị hay mảng lặp lại.")
    add_bullet(doc, "Dạng chuẩn 2 (2NF): ", "Tất cả các bảng đều sử dụng Khóa chính đơn (Surrogate Key: id BIGINT IDENTITY(1,1)), do đó mọi thuộc tính không khóa đều phụ thuộc đầy đủ vào toàn bộ khóa chính, không tồn tại phụ thuộc bộ phận.")
    add_bullet(doc, "Dạng chuẩn 3 (3NF): ", "Không có phụ thuộc hàm bắc cầu giữa các thuộc tính không khóa. Các thuộc tính tính giá (phi_dich_vu, phu_phi, gia_cuoi) trong bảng Ve được lưu cố định tại thời điểm chốt vé nhằm bảo toàn tính bất biến của chứng từ tài chính trong kế toán doanh nghiệp.")
    
    add_p(doc, "Bảng các ràng buộc toàn vẹn tham chiếu và kiểm tra giá trị (Check Constraints):", bold_prefix="Ràng buộc toàn vẹn: ")
    
    headers_ck = ["Tên bảng", "Tên ràng buộc", "Loại ràng buộc", "Quy tắc kiểm tra / Hành động"]
    data_ck = [
        ["NguoiDung", "CK_NguoiDung_vai_tro", "CHECK", "vai_tro IN ('ROLE_TRAVELER', 'ROLE_AGENT', 'ROLE_OPERATOR', 'ROLE_ADMIN')"],
        ["DonDatCho", "CK_DonDatCho_phuong_tien", "CHECK", "loai_phuong_tien IN ('AIR', 'TRAIN')"],
        ["DonDatCho", "CK_DonDatCho_trang_thai", "CHECK", "trang_thai IN ('CREATED', 'CONFIRMED', 'CANCELLED', 'EXPIRED')"],
        ["DonDatCho", "CK_DonDatCho_tt_tu_van", "CHECK", "trang_thai_tu_van IN ('NONE', 'PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED')"],
        ["DonDatCho", "FK_DonDatCho_NguoiDung", "FOREIGN KEY", "nguoi_dung_id -> NguoiDung(id) ON DELETE NO ACTION"],
        ["Ve", "CK_Ve_loai_khach", "CHECK", "loai_khach IN ('ADULT', 'CHILD', 'INFANT', 'SENIOR', 'STUDENT')"],
        ["Ve", "CK_Ve_trang_thai", "CHECK", "trang_thai IN ('AVAILABLE', 'HELD', 'ISSUED', 'CANCELLED')"],
        ["Ve", "FK_Ve_DonDatCho", "FOREIGN KEY", "don_dat_cho_id -> DonDatCho(id) ON DELETE SET NULL"],
        ["GiaoDich", "CK_GiaoDich_phuong_thuc", "CHECK", "phuong_thuc IN ('VNPAY', 'BANK_TRANSFER', 'CREDIT_CARD', 'CASH')"],
        ["GiaoDich", "CK_GiaoDich_trang_thai", "CHECK", "trang_thai IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED')"],
        ["GiaoDich", "FK_GiaoDich_DonDatCho", "FOREIGN KEY", "don_dat_cho_id -> DonDatCho(id) ON DELETE CASCADE"]
    ]
    add_table_monochrome(doc, headers_ck, data_ck, col_widths=[Inches(1.1), Inches(1.8), Inches(1.0), Inches(2.0)])
    
    add_h3(doc, "3.1.3. Từ điển dữ liệu chi tiết các bảng CSDL")
    
    # Bảng NguoiDung
    add_p(doc, "Bảng 3.1: Từ điển dữ liệu bảng NguoiDung", bold_prefix="1. Bảng NguoiDung: ")
    headers_nd = ["STT", "Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_nd = [
        ["1", "id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh duy nhất của người dùng"],
        ["2", "ten_dang_nhap", "VARCHAR(50)", "No", "UNIQUE", "Tên đăng nhập hệ thống (admin, traveler_an...)"],
        ["3", "mat_khau", "VARCHAR(255)", "No", "-", "Mật khẩu băm BCrypt (60 ký tự băm)"],
        ["4", "ho_ten", "NVARCHAR(100)", "No", "-", "Họ và tên đầy đủ của người dùng"],
        ["5", "email", "VARCHAR(100)", "No", "UNIQUE", "Địa chỉ email chính xác để nhận vé và biên nhận"],
        ["6", "so_dien_thoai", "VARCHAR(20)", "Yes", "-", "Số điện thoại liên hệ dùng để tra cứu đơn"],
        ["7", "vai_tro", "VARCHAR(30)", "No", "DEFAULT 'ROLE_TRAVELER'", "Vai trò phân quyền hệ thống (RBAC)"],
        ["8", "trang_thai", "BIT", "No", "DEFAULT 1", "Trạng thái tài khoản (1: Hoạt động, 0: Bị khóa)"],
        ["9", "ngay_tao", "DATETIME2", "No", "DEFAULT GETDATE()", "Thời điểm tạo tài khoản"]
    ]
    add_table_monochrome(doc, headers_nd, data_nd, col_widths=[Inches(0.4), Inches(1.1), Inches(1.1), Inches(0.4), Inches(1.4), Inches(1.5)])
    
    # Bảng DonDatCho
    add_p(doc, "Bảng 3.2: Từ điển dữ liệu bảng DonDatCho (Tích hợp Tư vấn sau đặt vé)", bold_prefix="2. Bảng DonDatCho: ")
    headers_ddc = ["STT", "Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_ddc = [
        ["1", "id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh duy nhất của đơn đặt chỗ"],
        ["2", "ma_dat_cho", "VARCHAR(30)", "No", "UNIQUE, INDEX", "Mã đặt chỗ hiển thị cho khách (RES-202611-...)"],
        ["3", "nguoi_dung_id", "BIGINT", "Yes", "FK -> NguoiDung(id)", "ID tài khoản đặt vé (NULL nếu khách vãng lai)"],
        ["4", "ten_khach_hang", "NVARCHAR(100)", "No", "-", "Họ tên người liên hệ đặt vé"],
        ["5", "so_dien_thoai", "VARCHAR(20)", "No", "INDEX", "SĐT nhận thông báo và tra cứu đơn"],
        ["6", "email", "VARCHAR(100)", "No", "-", "Email nhận vé điện tử"],
        ["7", "loai_phuong_tien", "VARCHAR(20)", "No", "CK: AIR / TRAIN", "Loại phương tiện đặt vé"],
        ["8", "diem_di", "NVARCHAR(100)", "No", "-", "Sân bay cất cánh hoặc Ga khởi hành"],
        ["9", "diem_den", "NVARCHAR(100)", "No", "-", "Sân bay hạ cánh hoặc Ga đến"],
        ["10", "ngay_di", "DATETIME2", "No", "-", "Thời gian khởi hành"],
        ["11", "ngay_ve", "DATETIME2", "Yes", "-", "Thời gian về (nếu là vé khứ hồi)"],
        ["12", "la_khu_hoi", "BIT", "No", "DEFAULT 0", "1: Vé khứ hồi, 0: Vé một chiều"],
        ["13", "so_luong_khach", "INT", "No", "DEFAULT 1", "Tổng số lượng vé/hành khách trong đơn"],
        ["14", "tong_tien", "DECIMAL(18,2)", "No", "DEFAULT 0", "Tổng tiền thanh toán sau thuế phí và giảm giá"],
        ["15", "trang_thai", "VARCHAR(20)", "No", "DEFAULT 'CREATED'", "CREATED (giữ chỗ) -> CONFIRMED -> CANCELLED"],
        ["16", "han_giu_cho", "DATETIME2", "No", "-", "Thời hạn hết hạn giữ chỗ (15 phút)"],
        ["17", "ly_do_huy", "NVARCHAR(255)", "Yes", "-", "Lý do hủy đơn nếu có phát sinh hoàn hủy"],
        ["18", "co_hen_tu_van", "BIT", "No", "DEFAULT 0", "Cờ đánh dấu có yêu cầu tư vấn sau đặt vé"],
        ["19", "ngay_hen_tu_van", "DATETIME2", "Yes", "-", "Ngày giờ khách mong muốn nhân viên liên hệ"],
        ["20", "ghi_chu_tu_van", "NVARCHAR(500)", "Yes", "-", "Yêu cầu chi tiết: hành lý, nâng hạng, hóa đơn"],
        ["21", "trang_thai_tu_van", "VARCHAR(20)", "No", "DEFAULT 'NONE'", "NONE, PENDING, CONFIRMED, COMPLETED"],
        ["22", "nhan_vien_tu_van_id", "BIGINT", "Yes", "FK -> NguoiDung(id)", "ID nhân viên điều hành tiếp nhận tư vấn"],
        ["23", "ngay_tao", "DATETIME2", "No", "DEFAULT GETDATE()", "Thời điểm tạo đơn"],
        ["24", "ngay_cap_nhat", "DATETIME2", "Yes", "-", "Thời điểm cập nhật trạng thái đơn gần nhất"]
    ]
    add_table_monochrome(doc, headers_ddc, data_ddc, col_widths=[Inches(0.4), Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.5)])
    
    # Bảng Ve
    add_p(doc, "Bảng 3.3: Từ điển dữ liệu bảng Ve", bold_prefix="3. Bảng Ve: ")
    headers_ve = ["STT", "Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_ve = [
        ["1", "id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh duy nhất của vé"],
        ["2", "don_dat_cho_id", "BIGINT", "Yes", "FK -> DonDatCho(id)", "Đơn đặt chỗ sở hữu vé (NULL nếu vé còn trong kho)"],
        ["3", "loai_phuong_tien", "VARCHAR(20)", "No", "CK: AIR / TRAIN", "Loại hình vé (Hàng không / Đường sắt)"],
        ["4", "so_hieu_chuyen", "VARCHAR(50)", "No", "-", "Số hiệu chuyến: VN210, VJ134, SE1, SE3..."],
        ["5", "ten_phuong_tien", "NVARCHAR(100)", "No", "-", "Tên hãng bay (Vietnam Airlines) hoặc Tàu SE"],
        ["6", "tuyen_duong", "NVARCHAR(200)", "No", "-", "Tên tuyến: Hà Nội - Sài Gòn, Đà Nẵng..."],
        ["7", "diem_di", "NVARCHAR(100)", "No", "-", "Sân bay hoặc Ga xuất phát"],
        ["8", "diem_den", "NVARCHAR(100)", "No", "-", "Sân bay hoặc Ga đến"],
        ["9", "gio_di", "DATETIME2", "No", "-", "Giờ khởi hành"],
        ["10", "gio_den", "DATETIME2", "No", "-", "Giờ hạ cánh hoặc đến ga"],
        ["11", "so_ghe", "NVARCHAR(50)", "No", "-", "Số ghế máy bay (12A) hoặc vị trí toa/ghế tàu"],
        ["12", "hang_ve", "VARCHAR(50)", "No", "-", "Hạng phổ thông, Thương gia, Toa ngồi mềm, K6, K4"],
        ["13", "ten_hanh_khach", "NVARCHAR(100)", "Yes", "-", "Họ và tên hành khách đi trên vé"],
        ["14", "so_cccd", "VARCHAR(30)", "Yes", "-", "Số CCCD hoặc Hộ chiếu của hành khách"],
        ["15", "loai_khach", "VARCHAR(20)", "No", "DEFAULT 'ADULT'", "ADULT, CHILD, INFANT, SENIOR, STUDENT"],
        ["16", "gia_goc", "DECIMAL(18,2)", "No", "DEFAULT 0", "Giá niêm yết cơ bản của chỗ ngồi"],
        ["17", "phi_dich_vu", "DECIMAL(18,2)", "No", "DEFAULT 0", "Thuế phí sân bay (120k) hoặc bảo hiểm tàu (10k)"],
        ["18", "phu_phi", "DECIMAL(18,2)", "No", "DEFAULT 0", "Phụ thu hạng Thương gia (+80%) hoặc giảm giá"],
        ["19", "gia_cuoi", "DECIMAL(18,2)", "No", "DEFAULT 0", "Số tiền thanh toán cuối cùng của vé này"],
        ["20", "ma_ve_dien_tu", "VARCHAR(50)", "Yes", "INDEX", "Mã vé điện tử chính thức: ETK-AIR-..., ETK-TRN-..."],
        ["21", "du_lieu_qr", "NVARCHAR(MAX)", "Yes", "-", "Chuỗi Base64 ảnh QR Code hiển thị trên thẻ vé"],
        ["22", "trang_thai", "VARCHAR(20)", "No", "DEFAULT 'AVAILABLE'", "AVAILABLE, HELD, ISSUED, CANCELLED"],
        ["23", "ngay_tao", "DATETIME2", "No", "DEFAULT GETDATE()", "Thời điểm tạo bản ghi vé"]
    ]
    add_table_monochrome(doc, headers_ve, data_ve, col_widths=[Inches(0.4), Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.5)])
    
    # Bảng GiaoDich
    add_p(doc, "Bảng 3.4: Từ điển dữ liệu bảng GiaoDich", bold_prefix="4. Bảng GiaoDich: ")
    headers_gd = ["STT", "Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_gd = [
        ["1", "id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh duy nhất của giao dịch"],
        ["2", "don_dat_cho_id", "BIGINT", "No", "FK -> DonDatCho(id)", "Đơn đặt chỗ được thanh toán (CASCADE delete)"],
        ["3", "ma_giao_dich", "VARCHAR(50)", "No", "UNIQUE, INDEX", "Mã giao dịch tài chính (TXN-202611-...)"],
        ["4", "so_tien", "DECIMAL(18,2)", "No", "-", "Số tiền thực tế đã giao dịch thành công"],
        ["5", "phuong_thuc", "VARCHAR(30)", "No", "CK: VNPAY, CARD...", "Kênh thanh toán (VNPAY, Thẻ, Chuyển khoản, Tiền mặt)"],
        ["6", "trang_thai", "VARCHAR(20)", "No", "DEFAULT 'SUCCESS'", "PENDING, SUCCESS, FAILED, REFUNDED"],
        ["7", "ma_tham_chieu", "VARCHAR(100)", "Yes", "-", "Mã phản hồi từ cổng thanh toán đối tác"],
        ["8", "ghi_chu", "NVARCHAR(255)", "Yes", "-", "Ghi chú giao dịch"],
        ["9", "thoi_gian_giao_dich", "DATETIME2", "No", "DEFAULT GETDATE()", "Thời điểm phát sinh giao dịch"]
    ]
    add_table_monochrome(doc, headers_gd, data_gd, col_widths=[Inches(0.4), Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.5)])
    
    add_h3(doc, "3.1.4. Kịch bản mã nguồn DDL tạo bảng và Index tối ưu truy vấn")
    add_p(doc, "Trích đoạn mã lệnh SQL DDL chính thức khởi tạo cấu trúc CSDL trong SQL Server:")
    
    ddl_code = """-- TẠO CƠ SỞ DỮ LIỆU CHUẨN 4 BẢNG CỐT LÕI (MICROSOFT SQL SERVER)
CREATE TABLE dbo.NguoiDung (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    ten_dang_nhap VARCHAR(50) NOT NULL UNIQUE,
    mat_khau VARCHAR(255) NOT NULL,
    ho_ten NVARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    so_dien_thoai VARCHAR(20) NULL,
    vai_tro VARCHAR(30) NOT NULL CONSTRAINT DF_NguoiDung_vai_tro DEFAULT 'ROLE_TRAVELER',
    trang_thai BIT NOT NULL CONSTRAINT DF_NguoiDung_trang_thai DEFAULT 1,
    ngay_tao DATETIME2 NOT NULL CONSTRAINT DF_NguoiDung_ngay_tao DEFAULT GETDATE(),
    CONSTRAINT CK_NguoiDung_vai_tro CHECK (vai_tro IN ('ROLE_TRAVELER', 'ROLE_AGENT', 'ROLE_OPERATOR', 'ROLE_ADMIN'))
);

CREATE TABLE dbo.DonDatCho (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    ma_dat_cho VARCHAR(30) NOT NULL UNIQUE,
    nguoi_dung_id BIGINT NULL,
    ten_khach_hang NVARCHAR(100) NOT NULL,
    so_dien_thoai VARCHAR(20) NOT NULL,
    email VARCHAR(100) NOT NULL,
    loai_phuong_tien VARCHAR(20) NOT NULL,
    diem_di NVARCHAR(100) NOT NULL,
    diem_den NVARCHAR(100) NOT NULL,
    ngay_di DATETIME2 NOT NULL,
    ngay_ve DATETIME2 NULL,
    la_khu_hoi BIT NOT NULL CONSTRAINT DF_DonDatCho_khu_hoi DEFAULT 0,
    so_luong_khach INT NOT NULL CONSTRAINT DF_DonDatCho_so_khach DEFAULT 1,
    tong_tien DECIMAL(18,2) NOT NULL CONSTRAINT DF_DonDatCho_tong_tien DEFAULT 0,
    trang_thai VARCHAR(20) NOT NULL CONSTRAINT DF_DonDatCho_trang_thai DEFAULT 'CREATED',
    han_giu_cho DATETIME2 NOT NULL,
    ly_do_huy NVARCHAR(255) NULL,
    co_hen_tu_van BIT NOT NULL CONSTRAINT DF_DonDatCho_co_hen DEFAULT 0,
    ngay_hen_tu_van DATETIME2 NULL,
    ghi_chu_tu_van NVARCHAR(500) NULL,
    trang_thai_tu_van VARCHAR(20) NOT NULL CONSTRAINT DF_DonDatCho_tt_tu_van DEFAULT 'NONE',
    nhan_vien_tu_van_id BIGINT NULL,
    ngay_tao DATETIME2 NOT NULL CONSTRAINT DF_DonDatCho_ngay_tao DEFAULT GETDATE(),
    ngay_cap_nhat DATETIME2 NULL,
    CONSTRAINT FK_DonDatCho_NguoiDung FOREIGN KEY (nguoi_dung_id) REFERENCES dbo.NguoiDung(id),
    CONSTRAINT CK_DonDatCho_phuong_tien CHECK (loai_phuong_tien IN ('AIR', 'TRAIN')),
    CONSTRAINT CK_DonDatCho_trang_thai CHECK (trang_thai IN ('CREATED', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT CK_DonDatCho_trang_thai_tu_van CHECK (trang_thai_tu_van IN ('NONE', 'PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED'))
);

CREATE TABLE dbo.Ve (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    don_dat_cho_id BIGINT NULL,
    loai_phuong_tien VARCHAR(20) NOT NULL,
    so_hieu_chuyen VARCHAR(50) NOT NULL,
    ten_phuong_tien NVARCHAR(100) NOT NULL,
    tuyen_duong NVARCHAR(200) NOT NULL,
    diem_di NVARCHAR(100) NOT NULL,
    diem_den NVARCHAR(100) NOT NULL,
    gio_di DATETIME2 NOT NULL,
    gio_den DATETIME2 NOT NULL,
    so_ghe NVARCHAR(50) NOT NULL,
    hang_ve VARCHAR(50) NOT NULL,
    ten_hanh_khach NVARCHAR(100) NULL,
    so_cccd VARCHAR(30) NULL,
    loai_khach VARCHAR(20) NOT NULL CONSTRAINT DF_Ve_loai_khach DEFAULT 'ADULT',
    gia_goc DECIMAL(18,2) NOT NULL DEFAULT 0,
    phi_dich_vu DECIMAL(18,2) NOT NULL DEFAULT 0,
    phu_phi DECIMAL(18,2) NOT NULL DEFAULT 0,
    gia_cuoi DECIMAL(18,2) NOT NULL DEFAULT 0,
    ma_ve_dien_tu VARCHAR(50) NULL,
    du_lieu_qr NVARCHAR(MAX) NULL,
    trang_thai VARCHAR(20) NOT NULL CONSTRAINT DF_Ve_trang_thai DEFAULT 'AVAILABLE',
    ngay_tao DATETIME2 NOT NULL CONSTRAINT DF_Ve_ngay_tao DEFAULT GETDATE(),
    CONSTRAINT FK_Ve_DonDatCho FOREIGN KEY (don_dat_cho_id) REFERENCES dbo.DonDatCho(id) ON DELETE SET NULL,
    CONSTRAINT CK_Ve_phuong_tien CHECK (loai_phuong_tien IN ('AIR', 'TRAIN')),
    CONSTRAINT CK_Ve_loai_khach CHECK (loai_khach IN ('ADULT', 'CHILD', 'INFANT', 'SENIOR', 'STUDENT')),
    CONSTRAINT CK_Ve_trang_thai CHECK (trang_thai IN ('AVAILABLE', 'HELD', 'ISSUED', 'CANCELLED'))
);

CREATE TABLE dbo.GiaoDich (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    don_dat_cho_id BIGINT NOT NULL,
    ma_giao_dich VARCHAR(50) NOT NULL UNIQUE,
    so_tien DECIMAL(18,2) NOT NULL,
    phuong_thuc VARCHAR(30) NOT NULL,
    trang_thai VARCHAR(20) NOT NULL CONSTRAINT DF_GiaoDich_trang_thai DEFAULT 'SUCCESS',
    ma_tham_chieu VARCHAR(100) NULL,
    ghi_chu NVARCHAR(255) NULL,
    thoi_gian_giao_dich DATETIME2 NOT NULL CONSTRAINT DF_GiaoDich_thoi_gian DEFAULT GETDATE(),
    CONSTRAINT FK_GiaoDich_DonDatCho FOREIGN KEY (don_dat_cho_id) REFERENCES dbo.DonDatCho(id) ON DELETE CASCADE,
    CONSTRAINT CK_GiaoDich_phuong_thuc CHECK (phuong_thuc IN ('VNPAY', 'BANK_TRANSFER', 'CREDIT_CARD', 'CASH')),
    CONSTRAINT CK_GiaoDich_trang_thai CHECK (trang_thai IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'))
);

-- TẠO CÁC CHỈ MỤC INDEX TỐI ƯU TRUY VẤN
CREATE INDEX IX_DonDatCho_ma_dat_cho ON dbo.DonDatCho(ma_dat_cho);
CREATE INDEX IX_DonDatCho_so_dien_thoai ON dbo.DonDatCho(so_dien_thoai);
CREATE INDEX IX_DonDatCho_tu_van ON dbo.DonDatCho(co_hen_tu_van, trang_thai_tu_van);
CREATE INDEX IX_Ve_tim_kiem ON dbo.Ve(loai_phuong_tien, diem_di, diem_den, gio_di, trang_thai);
CREATE INDEX IX_Ve_ma_ve_dien_tu ON dbo.Ve(ma_ve_dien_tu);"""
    add_code_block(doc, ddl_code)
    
    # -------------------------------------------------------------------------
    # 3.2. CÀI ĐẶT CÁC PHÂN TẦNG MÃ NGUỒN CỐT LÕI
    # -------------------------------------------------------------------------
    add_h2(doc, "3.2. Cài đặt các phân tầng mã nguồn cốt lõi (Backend & Frontend)")
    
    add_h3(doc, "3.2.1. Sơ đồ lớp dịch vụ (Service Class Diagram)")
    add_p(doc, 
          "Hình 3.3 mô tả chi tiết sơ đồ thiết kế hướng đối tượng (UML Class Diagram) của tầng dịch vụ, "
          "thể hiện mối quan hệ giữa các Interface dịch vụ, lớp cài đặt, Factory và Strategy Pattern:")
    
    svc_img = os.path.join("docs", "service_class_diagram.png")
    add_image_figure(doc, svc_img, "Hình 3.3: Sơ đồ thiết kế hướng đối tượng tầng Dịch vụ và Strategy Pattern (Service Class Diagram)", width_inches=6.0)
    
    add_h3(doc, "3.2.2. Tầng Thực thể (Entity) & Đối tượng truyền tải dữ liệu (DTO)")
    add_p(doc, 
          "Các lớp Entity ánh xạ bảng SQL Server sang Java: User.java, Reservation.java, Ticket.java, TransDetail.java. "
          "Lớp Appointment.java đóng vai trò là DTO biểu mẫu tiếp nhận đăng ký lịch hẹn và đồng bộ trực tiếp vào Reservation. "
          "Trích đoạn mã nguồn lớp Reservation.java:")
    
    res_code = """@Entity
@Table(name = "DonDatCho")
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ma_dat_cho", nullable = false, unique = true, length = 30)
    private String bookingCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nguoi_dung_id")
    private User user;

    @Column(name = "ten_khach_hang", nullable = false, length = 100)
    private String customerName;

    @Column(name = "so_dien_thoai", nullable = false, length = 20)
    private String phone;

    @Column(name = "email", nullable = false, length = 100)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "loai_phuong_tien", nullable = false, length = 20)
    private TransportType transportType;

    @Column(name = "tong_tien", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "trang_thai", nullable = false, length = 20)
    private ReservationStatus status = ReservationStatus.CREATED;

    @Column(name = "han_giu_cho", nullable = false)
    private LocalDateTime holdExpiresAt;

    // Thuộc tính tích hợp tư vấn sau khi đặt vé
    @Column(name = "co_hen_tu_van", nullable = false)
    private Boolean hasConsultation = false;

    @Column(name = "ngay_hen_tu_van")
    private LocalDateTime consultationDate;

    @Column(name = "ghi_chu_tu_van", length = 500)
    private String consultationNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "trang_thai_tu_van", nullable = false, length = 20)
    private AppointmentStatus consultationStatus = AppointmentStatus.NONE;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Ticket> tickets = new ArrayList<>();
    // Getters, Setters, Constructors...
}"""
    add_code_block(doc, res_code)
    
    add_h3(doc, "3.2.3. Tầng Truy xuất dữ liệu (Data Access Layer - Spring Data JPA Repositories)")
    add_p(doc, 
          "Bốn Interface Repository kế thừa JpaRepository<T, ID> cung cấp các phương thức CRUD và truy vấn tối ưu. "
          "Trích đoạn mã nguồn TicketRepository.java:")
    
    repo_code = """@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {
    
    @Query("SELECT t FROM Ticket t WHERE t.transportType = :type " +
           "AND t.departurePlace = :from AND t.arrivalPlace = :to " +
           "AND t.departureTime >= :dateStart AND t.departureTime < :dateEnd " +
           "AND t.status = 'AVAILABLE' ORDER BY t.departureTime ASC")
    List<Ticket> findAvailableTickets(@Param("type") TransportType type,
                                      @Param("from") String from,
                                      @Param("to") String to,
                                      @Param("dateStart") LocalDateTime dateStart,
                                      @Param("dateEnd") LocalDateTime dateEnd);

    List<Ticket> findByReservationId(Long reservationId);
    Optional<Ticket> findByTicketCode(String ticketCode);
}"""
    add_code_block(doc, repo_code)
    
    add_h3(doc, "3.2.4. Tầng Dịch vụ (Service Layer) & Hiện thực Strategy Pattern đa phương tiện")
    add_p(doc, 
          "Strategy Pattern là mẫu thiết kế trọng tâm của đồ án, tách biệt hoàn toàn thuật toán tính giá vé và thẩm định điều kiện "
          "giữa 2 phương tiện Hàng không và Đường sắt:")
    
    strat_code = """// 1. INTERFACE CHIẾN LƯỢC CHUNG
public interface TicketStrategy {
    TransportType getTransportType();
    BigDecimal calculatePrice(Ticket ticket, PassengerType passengerType, BigDecimal extraFee);
    void validateReservation(Reservation reservation, List<Ticket> tickets);
    BigDecimal calculateCancellationFee(Reservation reservation);
    String getPolicyDescription();
}

// 2. CHIẾN LƯỢC VÉ MÁY BAY (AirTicketStrategy)
@Component
public class AirTicketStrategy implements TicketStrategy {
    public static final BigDecimal AIRPORT_TAX_FEE = new BigDecimal("120000");

    @Override
    public TransportType getTransportType() { return TransportType.AIR; }

    @Override
    public BigDecimal calculatePrice(Ticket ticket, PassengerType passengerType, BigDecimal extraFee) {
        BigDecimal base = ticket.getBasePrice() != null ? ticket.getBasePrice() : BigDecimal.ZERO;
        BigDecimal multiplier = BigDecimal.ONE;
        if (passengerType == PassengerType.CHILD) multiplier = new BigDecimal("0.75");
        else if (passengerType == PassengerType.INFANT) multiplier = new BigDecimal("0.10");

        BigDecimal calculatedBase = base.multiply(multiplier).setScale(0, RoundingMode.HALF_UP);
        BigDecimal serviceFee = (passengerType == PassengerType.INFANT) ? BigDecimal.ZERO : AIRPORT_TAX_FEE;
        BigDecimal extra = extraFee != null ? extraFee : BigDecimal.ZERO;
        return calculatedBase.add(serviceFee).add(extra);
    }

    @Override
    public void validateReservation(Reservation reservation, List<Ticket> tickets) {
        int adultCount = 0, infantCount = 0;
        for (Ticket t : tickets) {
            if (t.getPassengerType() == PassengerType.ADULT) {
                adultCount++;
                if (t.getIdCard() == null || !t.getIdCard().matches("^[0-9]{12}$")) {
                    throw new BusinessException("Hành khách người lớn (" + t.getPassengerName() + ") phải nhập CCCD đúng 12 chữ số!");
                }
            } else if (t.getPassengerType() == PassengerType.INFANT) infantCount++;
        }
        if (adultCount == 0) throw new BusinessException("Chuyến bay yêu cầu phải có ít nhất 1 người lớn đi cùng!");
        if (infantCount > adultCount) throw new BusinessException("Mỗi người lớn chỉ được kèm tối đa 1 em bé dưới 2 tuổi!");
    }

    @Override
    public BigDecimal calculateCancellationFee(Reservation reservation) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime departure = reservation.getDepartureDate();
        if (departure.isBefore(now)) throw new BusinessException("Chuyến bay đã cất cánh, không được phép hoàn hủy vé!");
        long hoursBefore = Duration.between(now, departure).toHours();
        BigDecimal total = reservation.getTotalAmount();
        return hoursBefore >= 24 ? total.multiply(new BigDecimal("0.10")) : total.multiply(new BigDecimal("0.30"));
    }
}

// 3. FACTORY TỰ ĐỘNG ĐỊNH TUYẾN (TicketStrategyFactory)
@Component
public class TicketStrategyFactory {
    private final Map<TransportType, TicketStrategy> strategies = new EnumMap<>(TransportType.class);

    @Autowired
    public TicketStrategyFactory(List<TicketStrategy> strategyList) {
        for (TicketStrategy s : strategyList) strategies.put(s.getTransportType(), s);
    }

    public TicketStrategy getStrategy(TransportType type) {
        TicketStrategy s = strategies.get(type);
        if (s == null) throw new BusinessException("Chưa hỗ trợ chiến lược cho phương tiện: " + type);
        return s;
    }
}"""
    add_code_block(doc, strat_code)
    
    add_p(doc, 
          "Dịch vụ sinh mã QR Code vé điện tử (QrCodeService) sử dụng thư viện Google ZXing tạo ảnh ma trận điểm 300x300, "
          "sau đó mã hóa thành chuỗi Base64 nhúng trực tiếp vào thẻ lên phương tiện:")
    
    qr_code_snippet = """@Service
public class QrCodeService {
    public String generateQrCodeBase64(String content, int width, int height) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);

            BitMatrix bitMatrix = qrCodeWriter.encode(content, BarcodeFormat.QR_CODE, width, height, hints);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(outputStream.toByteArray());
        } catch (Exception e) {
            throw new BusinessException("Lỗi sinh ảnh mã QR: " + e.getMessage());
        }
    }
}"""
    add_code_block(doc, qr_code_snippet)
    
    add_h3(doc, "3.2.5. Tầng Điều khiển (Application Controller Tier) & Mô hình PRG")
    add_p(doc, 
          "Tầng điều khiển áp dụng mô hình PRG (Post / Redirect / Get) nhằm ngăn chặn việc gửi lặp biểu mẫu. "
          "Trích đoạn mã nguồn lớp ReservationController.java:")
    
    ctrl_code = """@Controller
@RequestMapping("/reservation")
public class ReservationController {
    @Autowired private ReservationService reservationService;

    @PostMapping("/book")
    public String processBooking(@Valid @ModelAttribute("bookingRequest") ReservationRequestDto dto,
                                 BindingResult bindingResult,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) return "reservation/booking_form";
        try {
            Reservation reservation = reservationService.createReservation(dto);
            // PRG Pattern: Redirect 302 sang phương thức GET thanh toán
            return "redirect:/reservation/" + reservation.getBookingCode() + "/payment";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/catalog";
        }
    }

    @GetMapping("/{code}/payment")
    public String showPaymentPage(@PathVariable("code") String code, Model model) {
        Reservation reservation = reservationService.getReservationByCode(code);
        model.addAttribute("reservation", reservation);
        return "reservation/payment_form";
    }
}"""
    add_code_block(doc, ctrl_code)
    
    add_h3(doc, "3.2.6. Tầng Giao diện người dùng (Presentation Tier - Thymeleaf & Responsive UI)")
    add_p(doc, 
          "Giao diện sử dụng Thymeleaf chia nhỏ thành các tệp fragment dùng chung (fragments/header.html, fragments/footer.html). "
          "Thiết kế tuân thủ tiêu chuẩn Responsive Design, hỗ trợ hiển thị tối ưu trên máy tính để bàn, máy tính bảng và điện thoại. "
          "Mã HTML5 ngữ nghĩa kết hợp CSS thuần giúp trang tải nhanh và tiết kiệm băng thông.")

print("Loaded chapter 3 builder")
