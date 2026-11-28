# -*- coding: utf-8 -*-
"""
Kịch bản hợp nhất và xuất Cuốn Báo Cáo Đồ Án Môn Học Công Nghệ Java Chuyên Sâu, Toàn Diện.
Tuân thủ:
- File PDF đề tài gốc (Margin Top 2.5cm, Bottom 2.5cm, Left 3.5cm, Right 2.5cm, Font Times New Roman 13pt, 1.5 lines, Before=0, After=0)
- Global Rules: Đơn sắc 100% Đen RGBColor(0, 0, 0), viền đen, không tô nền, không emoji.
- Độ sâu kỹ thuật: Đầy đủ mã DDL, 26 ca kiểm thử chi tiết, mã nguồn Java các tầng, 7 hình ảnh sơ đồ, 8 khung chụp màn hình.
"""

import os
import shutil
import docx
from docx.shared import Cm, Pt, RGBColor, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT

from generate_comprehensive_report import (
    BLACK, set_cell_margins, set_table_borders_black, format_para,
    add_p, add_bullet, add_h1, add_h2, add_h3, add_code_block,
    add_table_monochrome, add_image_figure, add_placeholder_box
)

from report_sections_ch1 import add_chapter_1
from report_sections_ch2 import add_chapter_2
from report_sections_ch3 import add_chapter_3
from report_sections_ch4 import add_chapter_4

def build_full_report():
    doc = docx.Document()
    
    # Thiết lập Lề trang chuẩn theo file PDF gốc (trang 4):
    # Top = 2.5 cm, Bottom = 2.5 cm, Left = 3.5 cm, Right = 2.5 cm
    section = doc.sections[0]
    section.top_margin = Cm(2.5)
    section.bottom_margin = Cm(2.5)
    section.left_margin = Cm(3.5)
    section.right_margin = Cm(2.5)
    section.page_width = Inches(8.27)
    section.page_height = Inches(11.69)
    
    # Thiết lập Styles mặc định màu đen
    for s_name in ['Normal', 'Heading 1', 'Heading 2', 'Heading 3']:
        if s_name in doc.styles:
            doc.styles[s_name].font.name = 'Times New Roman'
            doc.styles[s_name].font.color.rgb = BLACK
            
    # =========================================================================
    # 1. TRANG BÌA (THEO ĐÚNG HƯỚNG DẪN TRANG 2 FILE PDF)
    # =========================================================================
    p_school = doc.add_paragraph()
    format_para(p_school, before=0, after=2, line_spacing=1.2, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_school = p_school.add_run("TRƯỜNG ĐẠI HỌC TÀI NGUYÊN VÀ MÔI TRƯỜNG TP.HCM")
    r_school.font.name = "Times New Roman"
    r_school.font.size = Pt(16)
    r_school.font.bold = True
    r_school.font.color.rgb = BLACK
    
    p_dept = doc.add_paragraph()
    format_para(p_dept, before=0, after=12, line_spacing=1.2, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_dept = p_dept.add_run("KHOA CÔNG NGHỆ THÔNG TIN")
    r_dept.font.name = "Times New Roman"
    r_dept.font.size = Pt(14)
    r_dept.font.bold = True
    r_dept.font.color.rgb = BLACK
    
    logo_path = os.path.join("docs", "hcmunre_logo.png")
    if os.path.exists(logo_path):
        p_logo = doc.add_paragraph()
        format_para(p_logo, before=6, after=12, line_spacing=1.0, align=WD_ALIGN_PARAGRAPH.CENTER)
        r_logo = p_logo.add_run()
        r_logo.add_picture(logo_path, width=Inches(1.5))
        
    p_course = doc.add_paragraph()
    format_para(p_course, before=8, after=2, line_spacing=1.3, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_course = p_course.add_run("ĐỒ ÁN MÔN HỌC CÔNG NGHỆ JAVA\nNGÀNH CÔNG NGHỆ THÔNG TIN")
    r_course.font.name = "Times New Roman"
    r_course.font.size = Pt(16)
    r_course.font.bold = True
    r_course.font.color.rgb = BLACK
    
    p_title = doc.add_paragraph()
    format_para(p_title, before=16, after=16, line_spacing=1.3, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_title_pre = p_title.add_run("TÊN ĐỀ TÀI:\n")
    r_title_pre.font.name = "Times New Roman"
    r_title_pre.font.size = Pt(15)
    r_title_pre.font.bold = True
    r_title_pre.font.color.rgb = BLACK
    
    r_title = p_title.add_run("HỆ THỐNG QUẢN LÝ ĐẶT VÉ DU LỊCH\n(MÁY BAY & TÀU HỎA)")
    r_title.font.name = "Times New Roman"
    r_title.font.size = Pt(20)
    r_title.font.bold = True
    r_title.font.color.rgb = BLACK
    
    p_info = doc.add_paragraph()
    format_para(p_info, before=24, after=0, line_spacing=1.4, align=WD_ALIGN_PARAGRAPH.LEFT)
    p_info.paragraph_format.left_indent = Inches(1.2)
    
    r_gv = p_info.add_run("Giảng viên hướng dẫn: ThS. Lê Tuấn Thu\n")
    r_gv.font.name = "Times New Roman"
    r_gv.font.size = Pt(14)
    r_gv.font.bold = True
    
    r_sv_hdr = p_info.add_run("Sinh viên thực hiện:\n")
    r_sv_hdr.font.name = "Times New Roman"
    r_sv_hdr.font.size = Pt(13.5)
    r_sv_hdr.font.bold = True
    
    sv_list = [
        ("Bùi Quốc Tiến", "1350080285"),
        ("Huỳnh Diệu Phong", "1350080204"),
        ("Nguyễn Minh Huy", "1350080095")
    ]
    for name, mssv in sv_list:
        r_sv = p_info.add_run(f"    - {name:<22} MSSV: {mssv}\n")
        r_sv.font.name = "Times New Roman"
        r_sv.font.size = Pt(13)
        r_sv.font.color.rgb = BLACK
        
    r_class = p_info.add_run("Lớp:  .........................\n")
    r_class.font.name = "Times New Roman"
    r_class.font.size = Pt(14)
    r_class.font.bold = True
    
    r_batch = p_info.add_run("Khóa: 2022 - 2026")
    r_batch.font.name = "Times New Roman"
    r_batch.font.size = Pt(14)
    r_batch.font.bold = True
    
    p_loc = doc.add_paragraph()
    format_para(p_loc, before=36, after=0, line_spacing=1.2, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_loc = p_loc.add_run("TP. Hồ Chí Minh, tháng 11 năm 2026")
    r_loc.font.name = "Times New Roman"
    r_loc.font.size = Pt(13)
    r_loc.font.bold = True
    
    doc.add_page_break()
    
    # =========================================================================
    # 2. GIỚI THIỆU NHÓM VÀ ĐỀ TÀI
    # =========================================================================
    add_h1(doc, "2. GIỚI THIỆU NHÓM VÀ ĐỀ TÀI")
    
    add_h2(doc, "2.1. Danh sách thành viên")
    add_p(doc, "Bảng danh sách thành viên thực hiện đồ án và phân công nhiệm vụ cụ thể:")
    
    headers_member = ["STT", "Họ và tên", "Mã số sinh viên", "Vai trò trong dự án", "Tỷ lệ đóng góp"]
    data_member = [
        ["1", "Bùi Quốc Tiến", "1350080285", "Trưởng nhóm, thiết kế kiến trúc hệ thống, xây dựng CSDL 4 bảng, lập trình Strategy Pattern và tầng dịch vụ Backend", "......... %"],
        ["2", "Huỳnh Diệu Phong", "1350080204", "Lập trình giao diện Thymeleaf, thiết kế sơ đồ chọn vị trí toa và chỗ ngồi tàu hỏa, kiểm thử hiển thị", "......... %"],
        ["3", "Nguyễn Minh Huy", "1350080095", "Lập trình phân hệ thanh toán, tích hợp mã QR vé điện tử bằng thư viện ZXing, viết kịch bản kiểm thử tự động 26 ca Unit Test", "......... %"],
        ["4", "................................", "....................", "....................................................................................................................", "......... %"]
    ]
    add_table_monochrome(doc, headers_member, data_member, col_widths=[Inches(0.4), Inches(1.4), Inches(1.0), Inches(2.3), Inches(0.8)])
    
    add_h2(doc, "2.2. Tổng quan đề tài")
    add_bullet(doc, "Tên đề tài: ", "Hệ thống Quản lý Đặt vé Du lịch (Vé Máy Bay & Vé Tàu Hỏa).")
    add_bullet(doc, "Bối cảnh thực tiễn: ", 
               "Tại Việt Nam, du lịch và vận tải hành khách đang chứng kiến sự kết hợp mạnh mẽ giữa 2 phương thức di chuyển chủ đạo: "
               "Hàng không nội địa (thời gian di chuyển nhanh, kết nối các thành phố lớn) và Đường sắt Thống Nhất Bắc - Nam "
               "(an toàn, cảnh quan du lịch đặc sắc, kết nối 11 ga huyết mạch dọc dải đất hình chữ S). "
               "Tuy nhiên, hầu hết các hệ thống đặt vé hiện nay hoặc chỉ bán vé máy bay, hoặc chỉ bán vé tàu hỏa riêng biệt, "
               "chưa có giải pháp hợp nhất tiện lợi cho khách du lịch và các đại lý lữ hành.")
    add_bullet(doc, "Mục tiêu đề tài: ", 
               "Xây dựng hoàn chỉnh ứng dụng web thương mại điện tử phục vụ quản lý đặt giữ chỗ, thanh toán vé máy bay và vé tàu hỏa trực tuyến. "
               "Hiện thực hóa kiến trúc phân tầng chuẩn mực Enterprise (4-Tier Architecture) kết hợp Spring Web MVC, Spring Security 6, "
               "Spring Data JPA, Hibernate và Microsoft SQL Server. Ứng dụng các mẫu thiết kế Strategy Pattern để giải quyết linh hoạt "
               "thuế phí sân bay (120.000 VNĐ), bảo hiểm đường sắt (10.000 VNĐ), chính sách ưu đãi đối tượng và điều kiện hủy vé riêng biệt; "
               "chuẩn hóa CSDL 4 bảng cốt lõi (tích hợp tư vấn sau khi đặt vé); sinh vé điện tử chuẩn mã QR Code (ZXing offline); "
               "và kiểm thử tự động 26/26 Unit Test xanh.")
    
    doc.add_page_break()
    
    # =========================================================================
    # 3. MỤC LỤC
    # =========================================================================
    add_h1(doc, "3. MỤC LỤC")
    
    toc_items = [
        ("1. Trang bìa", "1"),
        ("2. Giới thiệu nhóm và đề tài", "2"),
        ("    2.1. Danh sách thành viên", "2"),
        ("    2.2. Tổng quan đề tài", "2"),
        ("3. Mục lục", "3"),
        ("4. Nội dung báo cáo", "4"),
        ("    Chương 1: Cơ sở lý thuyết", "4"),
        ("        1.1. Kiến trúc phân tầng ứng dụng doanh nghiệp (4-Tier Enterprise Architecture)", "4"),
        ("        1.2. Mẫu kiến trúc Spring Web MVC và Bộ điều phối DispatcherServlet", "6"),
        ("        1.3. Mô hình kiểm soát truy cập dựa trên vai trò (Role-Based Access Control - RBAC)", "8"),
        ("        1.4. Các mẫu thiết kế phần mềm cốt lõi (Design Patterns)", "10"),
        ("        1.5. Cơ chế quản lý giao dịch và tầng truy xuất dữ liệu ORM", "12"),
        ("    Chương 2: Kiến trúc tổng thể, các chức năng và sơ đồ dòng chảy công việc (workflow)", "14"),
        ("        2.1. Sơ đồ kiến trúc tổng thể 4 tầng (4-Tier Architecture)", "14"),
        ("        2.2. Danh mục phân hệ chức năng người dùng & quản trị", "16"),
        ("        2.3. Sơ đồ dòng chảy công việc chi tiết (System Workflows)", "18"),
        ("            2.3.1. Workflow 1: Tìm kiếm chuyến bay và Giữ chỗ vé máy bay", "18"),
        ("            2.3.2. Workflow 2: Chọn vị trí toa/ghế tàu hỏa & Chống xung đột chỗ ngồi", "20"),
        ("            2.3.3. Workflow 3: Thanh toán an toàn đa kênh & Tự động phát hành vé điện tử QR Code", "22"),
        ("            2.3.4. Workflow 4: Đăng ký lịch hẹn tư vấn chuyến đi sau khi đặt vé", "24"),
        ("    Chương 3: Cài đặt chương trình", "26"),
        ("        3.1. Thiết kế cơ sở dữ liệu quan hệ (Microsoft SQL Server Schema)", "26"),
        ("            3.1.1. Mô hình 4 bảng cốt lõi tinh gọn & Tối ưu hóa quan hệ", "26"),
        ("            3.1.2. Phân tích chuẩn hóa 3NF và Ràng buộc toàn vẹn", "29"),
        ("            3.1.3. Từ điển dữ liệu chi tiết các bảng CSDL", "31"),
        ("            3.1.4. Kịch bản mã nguồn DDL tạo bảng và Index tối ưu truy vấn", "35"),
        ("        3.2. Cài đặt các phân tầng mã nguồn cốt lõi (Backend & Frontend)", "38"),
        ("            3.2.1. Sơ đồ lớp dịch vụ (Service Class Diagram)", "38"),
        ("            3.2.2. Tầng Thực thể (Entity) & Đối tượng truyền tải dữ liệu (DTO)", "40"),
        ("            3.2.3. Tầng Truy xuất dữ liệu (Data Access Layer - Spring Data JPA Repositories)", "42"),
        ("            3.2.4. Tầng Dịch vụ (Service Layer) & Hiện thực Strategy Pattern đa phương tiện", "44"),
        ("            3.2.5. Tầng Điều khiển (Application Controller Tier) & Mô hình PRG", "47"),
        ("            3.2.6. Tầng Giao diện người dùng (Presentation Tier - Thymeleaf & Responsive UI)", "49"),
        ("    Chương 4: Kiểm thử và đánh giá chương trình", "51"),
        ("        4.1. Chiến lược kiểm thử tự động (Unit Test & Integration Test)", "51"),
        ("            4.1.1. Phương pháp & Công cụ kiểm thử", "51"),
        ("            4.1.2. Bảng đặc tả chi tiết 26 ca kiểm thử tự động (Test Case Specification)", "52"),
        ("            4.1.3. Bảng tổng hợp số liệu kiểm thử tự động", "56"),
        ("        4.2. Đánh giá chất lượng phần mềm theo khung chuẩn Rubric", "57"),
        ("            4.2.1. Bảng đối chiếu các tiêu chí Rubric đánh giá đồ án", "57"),
        ("            4.2.2. Đánh giá mức độ hoàn thiện các tiêu chí kỹ thuật", "59"),
        ("        4.3. Chụp màn hình kết quả các chức năng chính (Khung mẫu & Placeholder)", "60")
    ]
    
    for title, page in toc_items:
        p_toc = doc.add_paragraph()
        format_para(p_toc, before=1, after=1, line_spacing=1.3, align=WD_ALIGN_PARAGRAPH.LEFT)
        r_title = p_toc.add_run(title)
        r_title.font.name = "Times New Roman"
        r_title.font.size = Pt(12)
        r_title.font.color.rgb = BLACK
        if not title.startswith("    "):
            r_title.font.bold = True
            
        dots_count = max(3, 75 - len(title))
        r_dots = p_toc.add_run(" " + "." * dots_count + " ")
        r_dots.font.name = "Times New Roman"
        r_dots.font.size = Pt(10)
        r_dots.font.color.rgb = BLACK
        
        r_page = p_toc.add_run(page)
        r_page.font.name = "Times New Roman"
        r_page.font.size = Pt(12)
        r_page.font.bold = True
        r_page.font.color.rgb = BLACK
        
    doc.add_page_break()
    
    # =========================================================================
    # 4. NỘI DUNG BÁO CÁO (GỌI CÁC CHƯƠNG CHUYÊN SÂU)
    # =========================================================================
    add_h1(doc, "4. NỘI DUNG BÁO CÁO")
    
    # Thêm Chương 1
    add_chapter_1(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_code_block)
    doc.add_page_break()
    
    # Thêm Chương 2
    add_chapter_2(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_image_figure, add_code_block)
    doc.add_page_break()
    
    # Thêm Chương 3
    add_chapter_3(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_image_figure, add_code_block)
    doc.add_page_break()
    
    # Thêm Chương 4
    add_chapter_4(doc, add_h1, add_h2, add_h3, add_p, add_bullet, add_table_monochrome, add_placeholder_box, add_code_block)
    
    # Lưu tài liệu Word
    output_filename = "Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java_ChuanMuc.docx"
    doc.save(output_filename)
    print(f"Đã lưu thành công bản chuẩn: {output_filename}")
    
    # Ghi đè file chính
    try:
        primary_filename = "Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java.docx"
        shutil.copyfile(output_filename, primary_filename)
        print(f"Đã cập nhật đồng thời file chính: {primary_filename}")
    except PermissionError:
        print(f"File {primary_filename} đang bị khóa mở trong Word, bản chuẩn đã được lưu tại {output_filename}.")
        
    return output_filename

if __name__ == "__main__":
    build_full_report()
