# -*- coding: utf-8 -*-
"""
Script xuất Cuốn Báo Cáo Đồ Án Môn Học Công Nghệ Java
Tuân thủ đồng thời:
1. File PDF đề tài gốc:
   - Cấu trúc: Trang bìa, Giới thiệu nhóm & đề tài, Mục lục, Chương 1, Chương 2, Chương 3, Chương 4
   - Font chữ: Times New Roman
   - Cỡ chữ nội dung: 13 pt
   - Giãn dòng: 1.5 lines
   - Căn lề: Top 2.5cm, Bottom 2.5cm, Left 3.5cm, Right 2.5cm
   - Paragraph Spacing: Before = 0 pt, After = 0 pt
2. Global Rules (Đơn sắc chuẩn mực hành chính):
   - 100% màu chữ là đen thuần RGBColor(0, 0, 0)
   - CẤM TUYỆT ĐỐI tô màu chữ (xanh, đỏ...), CẤM tô nền (shading/highlight) cho ô bảng/tiêu đề
   - Viền bảng: nét liền mảnh màu đen 000000
   - Không dùng emoji/icon
   - Không sinh ký tự thừa Markdown
   - Văn phong tự nhiên, trực diện, không sáo rỗng, không phóng đại
"""

import os
import docx
from docx.shared import Cm, Pt, RGBColor, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml import parse_xml
from docx.oxml.ns import nsdecls

BLACK = RGBColor(0, 0, 0)

def set_cell_margins(cell, top=100, bottom=100, left=150, right=150):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_mar = parse_xml(f'<w:tcMar {nsdecls("w")}>'
                       f'<w:top w:w="{top}" w:type="dxa"/>'
                       f'<w:bottom w:w="{bottom}" w:type="dxa"/>'
                       f'<w:left w:w="{left}" w:type="dxa"/>'
                       f'<w:right w:w="{right}" w:type="dxa"/>'
                       f'</w:tcMar>')
    tc_pr.append(tc_mar)

def set_table_borders_black(table, sz="4", val="single"):
    tbl_pr = table._tbl.tblPr
    borders = parse_xml(f'<w:tblBorders {nsdecls("w")}>'
                        f'<w:top w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'<w:bottom w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'<w:left w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'<w:right w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'<w:insideH w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'<w:insideV w:val="{val}" w:sz="{sz}" w:space="0" w:color="000000"/>'
                        f'</w:tblBorders>')
    tbl_pr.append(borders)

def format_para(p, before=0, after=0, line_spacing=1.5, align=WD_ALIGN_PARAGRAPH.JUSTIFY):
    p.alignment = align
    p.paragraph_format.space_before = Pt(before)
    p.paragraph_format.space_after = Pt(after)
    p.paragraph_format.line_spacing = line_spacing

def add_p(doc, text="", bold_prefix=None, before=0, after=0, align=WD_ALIGN_PARAGRAPH.JUSTIFY, italic=False):
    p = doc.add_paragraph()
    format_para(p, before=before, after=after, line_spacing=1.5, align=align)
    if bold_prefix:
        r_pre = p.add_run(bold_prefix)
        r_pre.font.name = "Times New Roman"
        r_pre.font.size = Pt(13)
        r_pre.font.bold = True
        r_pre.font.color.rgb = BLACK
    if text:
        r = p.add_run(text)
        r.font.name = "Times New Roman"
        r.font.size = Pt(13)
        r.font.italic = italic
        r.font.color.rgb = BLACK
    return p

def add_bullet(doc, bold_prefix, text, before=0, after=0):
    p = doc.add_paragraph()
    format_para(p, before=before, after=after, line_spacing=1.5, align=WD_ALIGN_PARAGRAPH.JUSTIFY)
    p.paragraph_format.left_indent = Inches(0.25)
    
    r_bullet = p.add_run("- ")
    r_bullet.font.name = "Times New Roman"
    r_bullet.font.size = Pt(13)
    r_bullet.font.bold = True
    r_bullet.font.color.rgb = BLACK

    if bold_prefix:
        r_pre = p.add_run(bold_prefix)
        r_pre.font.name = "Times New Roman"
        r_pre.font.size = Pt(13)
        r_pre.font.bold = True
        r_pre.font.color.rgb = BLACK
        
    r_text = p.add_run(text)
    r_text.font.name = "Times New Roman"
    r_text.font.size = Pt(13)
    r_text.font.color.rgb = BLACK
    return p

def add_h1(doc, text):
    h = doc.add_paragraph()
    format_para(h, before=6, after=2, line_spacing=1.5, align=WD_ALIGN_PARAGRAPH.LEFT)
    h.paragraph_format.keep_with_next = True
    r = h.add_run(text)
    r.font.name = "Times New Roman"
    r.font.size = Pt(15)
    r.font.bold = True
    r.font.color.rgb = BLACK
    return h

def add_h2(doc, text):
    h = doc.add_paragraph()
    format_para(h, before=4, after=2, line_spacing=1.5, align=WD_ALIGN_PARAGRAPH.LEFT)
    h.paragraph_format.keep_with_next = True
    r = h.add_run(text)
    r.font.name = "Times New Roman"
    r.font.size = Pt(13.5)
    r.font.bold = True
    r.font.color.rgb = BLACK
    return h

def add_h3(doc, text):
    h = doc.add_paragraph()
    format_para(h, before=3, after=1, line_spacing=1.5, align=WD_ALIGN_PARAGRAPH.LEFT)
    h.paragraph_format.keep_with_next = True
    r = h.add_run(text)
    r.font.name = "Times New Roman"
    r.font.size = Pt(13)
    r.font.bold = True
    r.font.italic = True
    r.font.color.rgb = BLACK
    return h

def add_table_monochrome(doc, headers, data, col_widths=None):
    table = doc.add_table(rows=len(data) + 1, cols=len(headers))
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders_black(table, sz="4", val="single")
    
    # Tiêu đề bảng: Chữ in đậm, màu đen, nền trắng hoàn toàn (không tô màu)
    hdr_cells = table.rows[0].cells
    for i, header_text in enumerate(headers):
        hdr_cells[i].text = header_text
        set_cell_margins(hdr_cells[i], top=100, bottom=100, left=120, right=120)
        p = hdr_cells[i].paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.15
        for run in p.runs:
            run.font.name = "Times New Roman"
            run.font.size = Pt(11)
            run.font.bold = True
            run.font.color.rgb = BLACK
            
    # Dữ liệu bảng: Nền trắng hoàn toàn, chữ thường màu đen
    for row_idx, row_data in enumerate(data):
        row_cells = table.rows[row_idx + 1].cells
        for col_idx, cell_value in enumerate(row_data):
            row_cells[col_idx].text = str(cell_value)
            set_cell_margins(row_cells[col_idx], top=80, bottom=80, left=100, right=100)
            p = row_cells[col_idx].paragraphs[0]
            p.alignment = WD_ALIGN_PARAGRAPH.LEFT
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.15
            for run in p.runs:
                run.font.name = "Times New Roman"
                run.font.size = Pt(10.5)
                run.font.color.rgb = BLACK
                
    if col_widths:
        for row in table.rows:
            for idx, width in enumerate(col_widths):
                row.cells[idx].width = width

    p_spacer = doc.add_paragraph()
    p_spacer.paragraph_format.space_before = Pt(0)
    p_spacer.paragraph_format.space_after = Pt(0)
    return table

def add_image_figure(doc, img_path, caption_text, width_inches=6.0):
    if os.path.exists(img_path):
        p_img = doc.add_paragraph()
        p_img.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_img.paragraph_format.space_before = Pt(4)
        p_img.paragraph_format.space_after = Pt(2)
        r_img = p_img.add_run()
        r_img.add_picture(img_path, width=Inches(width_inches))
        
        p_cap = doc.add_paragraph()
        p_cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p_cap.paragraph_format.space_before = Pt(0)
        p_cap.paragraph_format.space_after = Pt(4)
        r_cap = p_cap.add_run(caption_text)
        r_cap.font.name = "Times New Roman"
        r_cap.font.size = Pt(11)
        r_cap.font.italic = True
        r_cap.font.bold = True
        r_cap.font.color.rgb = BLACK
    else:
        add_p(doc, f"[Không tìm thấy tệp hình ảnh tại: {img_path}]", italic=True, align=WD_ALIGN_PARAGRAPH.CENTER)

def add_placeholder_box(doc, fig_title, instruction_note):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    
    cell = table.cell(0, 0)
    cell.width = Inches(5.9)
    set_cell_margins(cell, top=180, bottom=180, left=180, right=180)
    
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_borders = parse_xml(f'<w:tcBorders {nsdecls("w")}>'
                           f'<w:top w:val="single" w:sz="6" w:space="0" w:color="000000"/>'
                           f'<w:left w:val="single" w:sz="6" w:space="0" w:color="000000"/>'
                           f'<w:bottom w:val="single" w:sz="6" w:space="0" w:color="000000"/>'
                           f'<w:right w:val="single" w:sz="6" w:space="0" w:color="000000"/>'
                           f'</w:tcBorders>')
    tc_pr.append(tc_borders)
    
    p = cell.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.3
    
    r1 = p.add_run(f"{fig_title}\n")
    r1.font.name = "Times New Roman"
    r1.font.size = Pt(11.5)
    r1.font.bold = True
    r1.font.color.rgb = BLACK
    
    r2 = p.add_run(f"(Khu vực dán ảnh minh chứng: {instruction_note})\n[Chụp màn hình giao diện thực tế và chèn vào đây]")
    r2.font.name = "Times New Roman"
    r2.font.size = Pt(10.5)
    r2.font.italic = True
    r2.font.color.rgb = BLACK
    
    p_cap = doc.add_paragraph()
    p_cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p_cap.paragraph_format.space_before = Pt(2)
    p_cap.paragraph_format.space_after = Pt(4)
    r_cap = p_cap.add_run(fig_title)
    r_cap.font.name = "Times New Roman"
    r_cap.font.size = Pt(11)
    r_cap.font.italic = True
    r_cap.font.bold = True
    r_cap.font.color.rgb = BLACK

def generate_report():
    doc = docx.Document()
    
    # Thiết lập Lề trang theo đúng file PDF gốc (trang 4):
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
    # 1. TRANG BÌA (Theo đúng mẫu trang 2 file PDF)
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
    r_gv.font.color.rgb = BLACK
    
    r_sv_hdr = p_info.add_run("Sinh viên thực hiện:\n")
    r_sv_hdr.font.name = "Times New Roman"
    r_sv_hdr.font.size = Pt(13.5)
    r_sv_hdr.font.bold = True
    r_sv_hdr.font.color.rgb = BLACK
    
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
    r_class.font.color.rgb = BLACK
    
    r_batch = p_info.add_run("Khóa: 2022 - 2026")
    r_batch.font.name = "Times New Roman"
    r_batch.font.size = Pt(14)
    r_batch.font.bold = True
    r_batch.font.color.rgb = BLACK
    
    p_loc = doc.add_paragraph()
    format_para(p_loc, before=36, after=0, line_spacing=1.2, align=WD_ALIGN_PARAGRAPH.CENTER)
    r_loc = p_loc.add_run("TP. Hồ Chí Minh, tháng 11 năm 2026")
    r_loc.font.name = "Times New Roman"
    r_loc.font.size = Pt(13)
    r_loc.font.bold = True
    r_loc.font.color.rgb = BLACK
    
    doc.add_page_break()
    
    # =========================================================================
    # 2. GIỚI THIỆU NHÓM VÀ ĐỀ TÀI
    # =========================================================================
    add_h1(doc, "2. GIỚI THIỆU NHÓM VÀ ĐỀ TÀI")
    
    add_h2(doc, "2.1. Danh sách thành viên")
    add_p(doc, "Bảng danh sách thành viên thực hiện đồ án và phân công nhiệm vụ:")
    
    headers_member = ["STT", "Họ và tên", "Mã số sinh viên", "Vai trò trong dự án", "Tỷ lệ đóng góp"]
    data_member = [
        ["1", "Bùi Quốc Tiến", "1350080285", "Trưởng nhóm, thiết kế kiến trúc hệ thống, xây dựng CSDL 4 bảng, lập trình Strategy Pattern và tầng dịch vụ Backend", "......... %"],
        ["2", "Huỳnh Diệu Phong", "1350080204", "Lập trình giao diện Thymeleaf, thiết kế sơ đồ chọn vị trí toa và chỗ ngồi tàu hỏa, kiểm thử hiển thị", "......... %"],
        ["3", "Nguyễn Minh Huy", "1350080095", "Lập trình phân hệ thanh toán, tích hợp mã QR vé điện tử bằng thư viện ZXing, viết kiểm thử tự động Unit Test", "......... %"],
        ["4", "................................", "....................", "....................................................................................................................", "......... %"]
    ]
    add_table_monochrome(doc, headers_member, data_member, col_widths=[Inches(0.4), Inches(1.4), Inches(1.0), Inches(2.3), Inches(0.8)])
    
    add_h2(doc, "2.2. Tổng quan đề tài")
    add_bullet(doc, "Tên đề tài: ", "Hệ thống Quản lý Đặt vé Du lịch (Vé Máy Bay & Vé Tàu Hỏa).")
    add_bullet(doc, "Mục tiêu đề tài: ", 
               "Xây dựng ứng dụng web quản lý đặt vé du lịch trực tuyến phục vụ 2 nhóm phương tiện vận tải: "
               "vé máy bay nội địa và vé tàu hỏa Thống Nhất Bắc - Nam. Ứng dụng triển khai kiến trúc 4 tầng trên nền tảng "
               "Java 17, Spring Boot 3.2.5, Spring Web MVC, Spring Security 6, Spring Data JPA, Hibernate, Thymeleaf và Microsoft SQL Server. "
               "Hệ thống áp dụng Strategy Pattern để xử lý thuế phí, chiết khấu và quy tắc hoàn hủy vé riêng cho từng phương tiện; "
               "sử dụng Front Controller và PRG Pattern để chống trùng lặp dữ liệu; "
               "chuẩn hóa CSDL 4 bảng cốt lõi (tích hợp thông tin tư vấn vào đơn đặt vé); "
               "phát hành vé điện tử mã QR đọc offline qua ZXing và phân quyền 4 vai trò người dùng.")
    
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
        ("        1.2. Mẫu kiến trúc Spring Web MVC và Bộ điều phối DispatcherServlet", "5"),
        ("        1.3. Mô hình kiểm soát truy cập dựa trên vai trò (Role-Based Access Control - RBAC)", "6"),
        ("        1.4. Các mẫu thiết kế phần mềm cốt lõi (Design Patterns)", "7"),
        ("        1.5. Cơ chế quản lý giao dịch và tầng truy xuất dữ liệu ORM", "8"),
        ("    Chương 2: Kiến trúc tổng thể, các chức năng và sơ đồ dòng chảy công việc (workflow)", "10"),
        ("        2.1. Sơ đồ kiến trúc tổng thể 4 tầng (4-Tier Architecture)", "10"),
        ("        2.2. Danh mục phân hệ chức năng người dùng & quản trị", "12"),
        ("        2.3. Sơ đồ dòng chảy công việc chi tiết (System Workflows)", "13"),
        ("            2.3.1. Workflow 1: Tìm kiếm chuyến bay và Giữ chỗ vé máy bay", "13"),
        ("            2.3.2. Workflow 2: Chọn vị trí toa/ghế tàu hỏa & Chống xung đột chỗ ngồi", "15"),
        ("            2.3.3. Workflow 3: Thanh toán an toàn đa kênh & Tự động phát hành vé điện tử QR Code", "16"),
        ("            2.3.4. Workflow 4: Đăng ký lịch hẹn tư vấn chuyến đi sau khi đặt vé", "18"),
        ("    Chương 3: Cài đặt chương trình", "19"),
        ("        3.1. Thiết kế cơ sở dữ liệu quan hệ (Microsoft SQL Server Schema)", "19"),
        ("            3.1.1. Mô hình 4 bảng cốt lõi tinh gọn & Tối ưu hóa quan hệ", "19"),
        ("            3.1.2. Phân tích chuẩn hóa 3NF và Ràng buộc toàn vẹn", "21"),
        ("            3.1.3. Từ điển dữ liệu chi tiết các bảng CSDL", "22"),
        ("            3.1.4. Kịch bản mã nguồn DDL tạo bảng và Index tối ưu truy vấn", "25"),
        ("        3.2. Cài đặt các phân tầng mã nguồn cốt lõi (Backend & Frontend)", "27"),
        ("            3.2.1. Sơ đồ lớp dịch vụ (Service Class Diagram)", "27"),
        ("            3.2.2. Tầng Thực thể (Entity) & Đối tượng truyền tải dữ liệu (DTO)", "28"),
        ("            3.2.3. Tầng Truy xuất dữ liệu (Data Access Layer - Spring Data JPA Repositories)", "30"),
        ("            3.2.4. Tầng Dịch vụ (Service Layer) & Hiện thực Strategy Pattern đa phương tiện", "31"),
        ("            3.2.5. Tầng Điều khiển (Application Controller Tier) & Mô hình PRG", "33"),
        ("            3.2.6. Tầng Giao diện người dùng (Presentation Tier - Thymeleaf & Responsive UI)", "35"),
        ("    Chương 4: Kiểm thử và đánh giá chương trình", "36"),
        ("        4.1. Chiến lược kiểm thử tự động (Unit Test & Integration Test)", "36"),
        ("            4.1.1. Phương pháp & Công cụ kiểm thử", "36"),
        ("            4.1.2. Kịch bản & Kết quả kiểm thử các tầng cốt lõi (26/26 Test Cases Passed)", "37"),
        ("            4.1.3. Bảng tổng hợp số liệu kiểm thử tự động", "39"),
        ("        4.2. Đánh giá chất lượng phần mềm theo khung chuẩn Rubric", "40"),
        ("            4.2.1. Bảng đối chiếu các tiêu chí Rubric đánh giá đồ án", "40"),
        ("            4.2.2. Đánh giá mức độ hoàn thiện các tiêu chí kỹ thuật", "42"),
        ("        4.3. Chụp màn hình kết quả các chức năng chính (Khung mẫu & Placeholder)", "43")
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
    # 4. NỘI DUNG BÁO CÁO
    # =========================================================================
    add_h1(doc, "4. NỘI DUNG BÁO CÁO")
    
    # -------------------------------------------------------------------------
    # CHƯƠNG 1: CƠ SỞ LÝ THUYẾT
    # -------------------------------------------------------------------------
    add_h1(doc, "CHƯƠNG 1: CƠ SỞ LÝ THUYẾT")
    
    add_h2(doc, "1.1. Kiến trúc phân tầng ứng dụng doanh nghiệp (4-Tier Enterprise Architecture)")
    add_p(doc, 
          "Hệ thống Web-Du-Lich được xây dựng theo mô hình kiến trúc 4 tầng nhằm phân tách rõ ràng trách nhiệm giữa giao diện, "
          "lớp điều phối, logic nghiệp vụ và lưu trữ dữ liệu. Kiến trúc gồm 4 tầng cụ thể như sau:")
    
    add_bullet(doc, "1. Tầng Trình diễn (Presentation Tier): ", 
               "Giao diện người dùng sử dụng Thymeleaf Template Engine kết hợp HTML5, CSS3 và JavaScript thuần. "
               "Tầng này chỉ đảm nhận việc thu thập dữ liệu nhập từ người dùng, gửi yêu cầu HTTP/HTTPS về máy chủ và hiển thị kết quả. "
               "Tầng trình diễn không chứa mã xử lý nghiệp vụ.")
    
    add_bullet(doc, "2. Tầng Điều khiển ứng dụng (Application Controller Tier): ", 
               "Hoạt động thông qua bộ điều phối trung tâm Spring DispatcherServlet và các Controller chuyên biệt. "
               "Nhiệm vụ của tầng này là tiếp nhận yêu cầu, phân tích tham số, kiểm tra tính hợp lệ của dữ liệu đầu vào "
               "thông qua Bean Validation (JSR-380), đóng gói dữ liệu vào DTO và gọi phương thức xử lý tại tầng dịch vụ.")
    
    add_bullet(doc, "3. Tầng Nghiệp vụ (Business Logic / Service Tier): ", 
               "Nơi hiện thực hóa toàn bộ quy tắc nghiệp vụ: quản lý vòng đời đơn đặt vé (CREATED, CONFIRMED, CANCELLED), "
               "cơ chế khóa giữ chỗ 15 phút, tính toán giá vé theo Strategy Pattern, xử lý phí hủy vé theo mốc thời gian "
               "và sinh mã vé điện tử QR Code bằng thư viện ZXing.")
    
    add_bullet(doc, "4. Tầng Lưu trữ dữ liệu (Data Persistence Tier): ", 
               "Lưu trữ dữ liệu vào hệ quản trị Microsoft SQL Server thông qua Spring Data JPA và Hibernate ORM. "
               "Tầng này sử dụng bể kết nối HikariCP để quản lý kết nối CSDL và áp dụng giao dịch khai báo @Transactional "
               "để đảm bảo tính toàn vẹn dữ liệu.")
    
    add_p(doc, 
          "Việc tổ chức theo 4 tầng giúp mã nguồn có tính độc lập cao, dễ bảo trì, dễ mở rộng thêm các loại phương tiện mới "
          "và thuận tiện cho việc viết các ca kiểm thử tự động (Unit Test) cho từng tầng riêng biệt.")
    
    add_h2(doc, "1.2. Mẫu kiến trúc Spring Web MVC và Bộ điều phối DispatcherServlet")
    add_p(doc, 
          "Spring Web MVC hoạt động theo mẫu thiết kế Front Controller. Bộ điều phối trung tâm DispatcherServlet "
          "tiếp nhận mọi yêu cầu HTTP từ client gửi đến cổng 8080 và xử lý theo các bước:")
    
    add_bullet(doc, "Bước 1: ", "DispatcherServlet nhận HTTP Request từ trình duyệt.")
    add_bullet(doc, "Bước 2: ", "Tra cứu HandlerMapping để tìm Controller và phương thức tương ứng với đường dẫn URL.")
    add_bullet(doc, "Bước 3: ", "HandlerAdapter kích hoạt phương thức Controller, tự động chuyển đổi tham số HTTP thành đối tượng Java DTO và thực hiện kiểm tra hợp lệ bằng @Valid.")
    add_bullet(doc, "Bước 4: ", "Controller gọi các phương thức tương ứng tại tầng Service để thực hiện nghiệp vụ.")
    add_bullet(doc, "Bước 5: ", "Controller nhận kết quả, nạp dữ liệu vào Model và trả về tên định danh của View.")
    add_bullet(doc, "Bước 6: ", "ThymeleafViewResolver tìm kiếm file HTML tương ứng trong thư mục templates và trộn dữ liệu từ Model vào giao diện.")
    add_bullet(doc, "Bước 7: ", "DispatcherServlet gửi mã HTML hoàn chỉnh về cho trình duyệt hiển thị.")
    
    add_p(doc, 
          "Hệ thống cũng cài đặt lớp GlobalExceptionHandler sử dụng chú thích @ControllerAdvice để bắt các ngoại lệ "
          "như BusinessException và ResourceNotFoundException, sau đó chuyển hướng người dùng về trang thông báo lỗi "
          "thay vì hiển thị lỗi hệ thống.")
    
    add_h2(doc, "1.3. Mô hình kiểm soát truy cập dựa trên vai trò (Role-Based Access Control - RBAC)")
    add_p(doc, 
          "Hệ thống phân quyền người dùng thông qua Spring Security 6 với 4 vai trò cụ thể:")
    
    headers_rbac = ["Vai trò (Spring Security)", "Nhóm người dùng", "Quyền hạn trong hệ thống"]
    data_rbac = [
        ["ROLE_TRAVELER", "Khách hàng cá nhân", "Tra cứu chuyến đi, chọn chỗ, đặt giữ chỗ 15 phút, thanh toán, xem mã vé QR Code, tra cứu đơn của mình, đăng ký tư vấn sau khi đặt vé."],
        ["ROLE_AGENT", "Đại lý bán vé", "Đặt vé số lượng lớn cho đoàn khách, theo dõi lịch sử đơn hàng của đại lý."],
        ["ROLE_OPERATOR", "Nhân viên điều hành", "Quản lý danh sách lịch hẹn tư vấn của khách hàng, liên hệ hỗ trợ hành khách, kiểm tra trạng thái vé và xử lý đổi vé."],
        ["ROLE_ADMIN", "Quản trị viên", "Quản lý danh mục chuyến bay, đoàn tàu, quản lý người dùng, xem báo cáo thống kê doanh thu và tỷ lệ lấp đầy chỗ."]
    ]
    add_table_monochrome(doc, headers_rbac, data_rbac, col_widths=[Inches(1.6), Inches(1.5), Inches(2.8)])
    
    add_p(doc, 
          "Các biện pháp bảo mật đi kèm bao gồm: mã hóa mật khẩu người dùng bằng thuật toán BCryptPasswordEncoder; "
          "kích hoạt mã kiểm tra CSRF Token trên toàn bộ các biểu mẫu gửi dữ liệu; và kiểm tra quyền truy cập đơn vé "
          "(chỉ cho phép xem chi tiết vé khi đăng nhập đúng tài khoản hoặc nhập đúng số điện thoại đặt vé).")
    
    add_h2(doc, "1.4. Các mẫu thiết kế phần mềm cốt lõi (Design Patterns)")
    add_p(doc, "Mã nguồn dự án áp dụng 5 mẫu thiết kế phần mềm:")
    
    add_bullet(doc, "1. Strategy Pattern: ", 
               "Định nghĩa interface TicketStrategy với các phương thức: calculatePrice(), validateReservation() "
               "và calculateCancellationFee(). Hai lớp cài đặt cụ thể là AirTicketStrategy (vé máy bay) và TrainTicketStrategy "
               "(vé tàu hỏa). Khi cần hỗ trợ thêm phương tiện mới (ví dụ vé xe khách), hệ thống chỉ cần thêm lớp cài đặt mới "
               "mà không phải sửa đổi mã nguồn của các lớp dịch vụ hiện có, tuân thủ đúng nguyên lý Open/Closed (OCP).")
    
    add_bullet(doc, "2. Factory Pattern: ", 
               "Lớp TicketStrategyFactory sử dụng Map injection của Spring để tự động thu thập các bean Strategy "
               "và cung cấp đúng đối tượng xử lý tại thời điểm chạy dựa trên mã loại phương tiện (AIR hoặc TRAIN).")
    
    add_bullet(doc, "3. Post / Redirect / Get (PRG Pattern): ", 
               "Sau khi người dùng gửi form đặt vé hoặc thanh toán qua phương thức POST, hệ thống phản hồi bằng mã chuyển hướng "
               "HTTP 302 sang phương thức GET (trang chi tiết đơn). Quy trình này ngăn việc người dùng nhấn F5 làm gửi lại form "
               "và tạo trùng đơn vé.")
    
    add_bullet(doc, "4. Front Controller Pattern: ", 
               "Cài đặt thông qua DispatcherServlet, đóng vai trò đầu mối tiếp nhận và điều phối mọi yêu cầu trong ứng dụng.")
    
    add_bullet(doc, "5. Data Transfer Object (DTO Pattern): ", 
               "Sử dụng các lớp DTO như ReservationRequestDto, PassengerDto, PaymentRequestDto để nhận dữ liệu từ biểu mẫu, "
               "tách biệt với các Entity cơ sở dữ liệu để phòng tránh lỗi Mass Assignment.")
    
    add_h2(doc, "1.5. Cơ chế quản lý giao dịch và tầng truy xuất dữ liệu ORM")
    add_p(doc, 
          "Hệ thống sử dụng chú thích @Transactional(rollbackFor = Exception.class) tại tầng dịch vụ để quản lý các giao dịch dữ liệu. "
          "Điều này bảo đảm 4 tính chất ACID:")
    add_bullet(doc, "Atomicity (Tính nguyên tử): ", "Các thao tác cập nhật trạng thái vé sang HELD và tạo bản ghi DonDatCho phải cùng thành công. Nếu một thao tác phát sinh lỗi, toàn bộ giao dịch sẽ tự động Rollback.")
    add_bullet(doc, "Consistency (Tính nhất quán): ", "Dữ liệu luôn tuân thủ các ràng buộc khóa chính, khóa ngoại và ràng buộc Check Constraint sau mỗi giao dịch.")
    add_bullet(doc, "Isolation (Tính cô lập): ", "Khi nhiều người cùng đặt chỗ tại một thời điểm, hệ thống kiểm tra trạng thái khả dụng của ghế để bảo đảm chỉ có một người đặt thành công.")
    add_bullet(doc, "Durability (Tính bền vững): ", "Dữ liệu sau khi đã Commit sẽ được lưu cố định vào ổ cứng của Microsoft SQL Server.")
    
    add_p(doc, 
          "Tầng truy xuất dữ liệu dùng Spring Data JPA kết hợp Hibernate để ánh xạ trực tiếp các bảng quan hệ sang đối tượng Java. "
          "Bể kết nối HikariCP quản lý sẵn các kết nối mở đến CSDL để tái sử dụng, giúp giảm thời gian phản hồi của các câu truy vấn.")
    
    doc.add_page_break()
    
    # -------------------------------------------------------------------------
    # CHƯƠNG 2: KIẾN TRÚC TỔNG THỂ, CÁC CHỨC NĂNG VÀ WORKFLOW
    # -------------------------------------------------------------------------
    add_h1(doc, "CHƯƠNG 2: KIẾN TRÚC TỔNG THỂ, CÁC CHỨC NĂNG VÀ SƠ ĐỒ DÒNG CHẢY CÔNG VIỆC (WORKFLOW)")
    
    add_h2(doc, "2.1. Sơ đồ kiến trúc tổng thể 4 tầng (4-Tier Architecture)")
    add_p(doc, 
          "Hình 2.1 biểu diễn cấu trúc kiến trúc 4 tầng của hệ thống Web-Du-Lich, thể hiện luồng tương tác giữa trình duyệt, "
          "máy chủ ứng dụng Spring Boot và máy chủ CSDL Microsoft SQL Server:")
    
    arch_img_path = os.path.join("docs", "system_architecture.png")
    add_image_figure(doc, arch_img_path, "Hình 2.1: Sơ đồ kiến trúc 4 tầng hệ thống Web-Du-Lich", width_inches=6.0)
    
    add_p(doc, "Mô tả vai trò của các khối thành phần trong sơ đồ:")
    add_bullet(doc, "Trình duyệt (Client Browser): ", "Gửi yêu cầu HTTP và nhận kết quả hiển thị từ mã HTML/CSS/JS do máy chủ kết xuất.")
    add_bullet(doc, "Máy chủ nhúng Tomcat (Port 8080): ", "Tiếp nhận các kết nối mạng đồng thời và chuyển tiếp vào Spring Context.")
    add_bullet(doc, "Spring Security 6: ", "Bộ lọc bảo mật thực hiện xác thực người dùng, kiểm tra vai trò RBAC và xác minh CSRF Token.")
    add_bullet(doc, "Spring Web MVC Controllers: ", "Tiếp nhận tham số, gọi tầng Service và chuyển kết quả đến Thymeleaf Template Engine.")
    add_bullet(doc, "Tầng Dịch vụ (Service Tier): ", "Thực thi logic nghiệp vụ, phối hợp với TicketStrategyFactory để tính giá và quy định vé.")
    add_bullet(doc, "Module Hỗ trợ: ", "Thư viện ZXing tạo ảnh mã QR offline và JavaMailSender gửi email xác nhận đặt vé.")
    add_bullet(doc, "Spring Data JPA & HikariCP: ", "Quản lý kết nối và thực hiện các thao tác đọc/ghi vào CSDL SQL Server.")
    add_bullet(doc, "Hệ quản trị CSDL SQL Server: ", "Lưu trữ 4 bảng dữ liệu: NguoiDung, DonDatCho, Ve, GiaoDich.")
    
    add_h2(doc, "2.2. Danh mục phân hệ chức năng người dùng & quản trị")
    add_p(doc, "Danh mục các phân hệ chức năng chính được cài đặt trong hệ thống:")
    
    headers_funcs = ["STT", "Phân hệ chức năng", "Người sử dụng", "Mô tả chi tiết tính năng"]
    data_funcs = [
        ["1", "Tra cứu vé máy bay và tàu hỏa", "Mọi người dùng", "Tìm kiếm chuyến bay (3 hãng) và tàu hỏa (SE1, SE3, SE5 qua 11 ga); lọc theo ngày, tuyến đi, hạng vé và mức giá."],
        ["2", "Sơ đồ chọn toa và chỗ ngồi tàu hỏa", "Hành khách, Đại lý", "Hiển thị sơ đồ toa tàu (ngồi mềm 64 ghế, giường nằm K6 42 chỗ, giường nằm K4 28 chỗ); chọn chỗ trực tiếp."],
        ["3", "Đặt giữ chỗ thời gian thực", "Hành khách, Đại lý", "Khóa giữ chỗ 15 phút (máy bay) hoặc 10 phút (tàu hỏa); kiểm tra tính hợp lệ của số CCCD/Hộ chiếu người lớn."],
        ["4", "Thanh toán đa kênh", "Hành khách, Đại lý", "Thanh toán qua VNPAY-QR, thẻ ngân hàng, chuyển khoản hoặc tiền mặt; lưu vết giao dịch vào bảng GiaoDich."],
        ["5", "Phát hành vé điện tử mã QR", "Hành khách", "Sinh mã vé điện tử định dạng ETK-AIR / ETK-TRN; tạo ảnh mã QR Base64 hiển thị trên thẻ lên tàu/máy bay."],
        ["6", "Đăng ký tư vấn sau khi đặt vé", "Hành khách, Operator", "Hỗ trợ khách đăng ký tư vấn dịch vụ gia tăng sau khi đã có đơn đặt vé; lưu dữ liệu vào DonDatCho."],
        ["7", "Tra cứu đơn đặt vé", "Hành khách, Đại lý", "Khách hàng có tài khoản xem đơn cá nhân; khách vãng lai tra cứu bằng Số điện thoại + Mã đặt chỗ."],
        ["8", "Quản trị hệ thống (Admin Dashboard)", "Quản trị viên", "Thống kê tổng doanh thu, số vé mở bán, tỷ lệ lấp đầy ghế, quản lý tài khoản người dùng và điều phối lịch hẹn."]
    ]
    add_table_monochrome(doc, headers_funcs, data_funcs, col_widths=[Inches(0.4), Inches(1.5), Inches(1.2), Inches(2.8)])
    
    add_h2(doc, "2.3. Sơ đồ dòng chảy công việc chi tiết (System Workflows)")
    
    add_h3(doc, "2.3.1. Workflow 1: Tìm kiếm chuyến bay và Giữ chỗ vé máy bay (Air Ticket Booking & Hold Workflow)")
    add_p(doc, 
          "Hình 2.2 mô tả quy trình từ bước tìm kiếm chuyến bay, nhập thông tin hành khách đến khi hệ thống khóa giữ chỗ 15 phút:")
    
    wf1_img_path = os.path.join("docs", "workflow_flight_booking.png")
    add_image_figure(doc, wf1_img_path, "Hình 2.2: Sơ đồ dòng chảy công việc đặt vé máy bay và giữ chỗ 15 phút (Workflow 1)", width_inches=6.0)
    
    add_p(doc, "Các bước xử lý cụ thể:")
    add_bullet(doc, "Bước 1: ", "Người dùng chọn điểm đi, điểm đến, ngày khởi hành và số lượng hành khách trên giao diện tìm kiếm.")
    add_bullet(doc, "Bước 2: ", "Hệ thống truy vấn các chuyến bay mở bán, hiển thị danh sách chuyến kèm giá vé và thuế phí sân bay 120.000 VNĐ.")
    add_bullet(doc, "Bước 3: ", "Người dùng chọn chuyến bay và hạng vé (Phổ thông hoặc Thương gia phụ thu 80%).")
    add_bullet(doc, "Bước 4: ", "Người dùng nhập họ tên, loại khách (Người lớn, Trẻ em, Em bé) và số CCCD/Hộ chiếu.")
    add_bullet(doc, "Bước 5: ", "AirTicketStrategy kiểm tra điều kiện: bắt buộc có ít nhất 1 người lớn, số em bé không vượt quá số người lớn, số CCCD phải đúng định dạng 12 chữ số. Nếu sai, hệ thống báo lỗi.")
    add_bullet(doc, "Bước 6: ", "Nếu dữ liệu hợp lệ, hệ thống chuyển trạng thái các vé sang HELD, tạo đơn DonDatCho trạng thái CREATED với hạn giữ chỗ là 15 phút, sau đó chuyển sang trang thanh toán.")
    
    add_h3(doc, "2.3.2. Workflow 2: Chọn vị trí toa/ghế tàu hỏa & Chống xung đột chỗ ngồi (Train Seat Selection & Overlap Prevention)")
    add_p(doc, 
          "Hình 2.3 mô tả quy trình chọn vị trí ghế trên sơ đồ toa tàu hỏa và cơ chế ngăn chặn việc đặt trùng ghế:")
    
    wf2_img_path = os.path.join("docs", "workflow_train_seat_overlap.png")
    add_image_figure(doc, wf2_img_path, "Hình 2.3: Sơ đồ chọn vị trí chỗ ngồi tàu hỏa và xử lý xung đột (Workflow 2)", width_inches=6.0)
    
    add_p(doc, "Cơ chế xử lý:")
    add_bullet(doc, "Hiển thị sơ đồ khoang: ", "Hệ thống render sơ đồ toa tàu SE theo từng loại toa. Ghế trống hiển thị màu xanh, ghế đang giữ chỗ hiển thị màu vàng và ghế đã bán hiển thị màu đỏ.")
    add_bullet(doc, "Kiểm tra xung đột ghế: ", "Khi khách bấm chọn ghế, hệ thống kiểm tra trạng thái ghế trong CSDL. Nếu ghế còn ở trạng thái AVAILABLE, ghế được chuyển sang HELD. Nếu ghế đã bị người khác chọn trước đó, hệ thống từ chối yêu cầu và thông báo chọn ghế khác.")
    add_bullet(doc, "Áp dụng giảm giá: ", "TrainTicketStrategy tự động giảm giá vé: Trẻ em giảm 25%, Học sinh/Sinh viên giảm 10%, Người cao tuổi giảm 15%, đồng thời cộng 10.000 VNĐ phí bảo hiểm đường sắt.")
    add_bullet(doc, "Khóa ghế: ", "Ghế được giữ chỗ trong thời gian 10 phút để người dùng thanh toán.")
    
    add_h3(doc, "2.3.3. Workflow 3: Thanh toán an toàn đa kênh & Tự động phát hành vé điện tử mã QR Code (Payment & E-Ticket QR Issuance)")
    add_p(doc, "Quy trình thanh toán và phát hành vé điện tử diễn ra qua các bước:")
    add_bullet(doc, "Bước 1: ", "Người dùng chọn phương thức thanh toán: VNPAY-QR, Thẻ ngân hàng, Chuyển khoản hoặc Tiền mặt.")
    add_bullet(doc, "Bước 2: ", "PaymentService kiểm tra thời gian hiện tại so với thời hạn giữ chỗ han_giu_cho. Nếu đã quá hạn, hệ thống đổi trạng thái đơn sang EXPIRED và trả lại ghế về AVAILABLE.")
    add_bullet(doc, "Bước 3: ", "Nếu còn trong hạn giữ chỗ, hệ thống ghi bản ghi thanh toán vào bảng GiaoDich với trạng thái SUCCESS.")
    add_bullet(doc, "Bước 4: ", "Cập nhật DonDatCho sang CONFIRMED và cập nhật trạng thái các vé sang ISSUED.")
    add_bullet(doc, "Bước 5: ", "Sinh mã vé điện tử ETK-AIR-... hoặc ETK-TRN-..., sau đó thư viện ZXing sinh ảnh mã QR chứa thông tin vé chuyển thành chuỗi Base64 lưu vào trường du_lieu_qr.")
    add_bullet(doc, "Bước 6: ", "Hiển thị giao diện thẻ lên tàu/máy bay có mã QR và gửi email xác nhận đặt vé đến hộp thư khách hàng.")
    
    add_h3(doc, "2.3.4. Workflow 4: Đăng ký lịch hẹn tư vấn chuyến đi sau khi đặt vé (Post-Booking Consultation Workflow)")
    add_p(doc, 
          "Hình 2.4 mô tả quy trình tiếp nhận yêu cầu tư vấn sau khi khách hàng đã đặt vé:")
    
    wf4_img_path = os.path.join("docs", "workflow_consultation_prg.png")
    add_image_figure(doc, wf4_img_path, "Hình 2.4: Sơ đồ đăng ký lịch hẹn tư vấn sau khi đặt vé (Workflow 4)", width_inches=6.0)
    
    add_p(doc, "Quy trình xử lý theo mô hình PRG:")
    add_bullet(doc, "Điều kiện: ", "Khách hàng phải có mã đặt chỗ hợp lệ đã tồn tại trong hệ thống.")
    add_bullet(doc, "Gửi thông tin: ", "Khách hàng chọn thời gian hẹn mong muốn và nhập ghi chú yêu cầu (hành lý ký gửi, nâng hạng ghế, hóa đơn đoàn).")
    add_bullet(doc, "Cập nhật đơn: ", "Yêu cầu POST gửi đến /appointments/schedule cập nhật trực tiếp vào các cột co_hen_tu_van = 1, ngay_hen_tu_van, ghi_chu_tu_van và trang_thai_tu_van = 'PENDING' của bảng DonDatCho.")
    add_bullet(doc, "Chuyển hướng: ", "Controller thực hiện Redirect sang trang thông báo thành công /appointments/success.")
    add_bullet(doc, "Xử lý nội bộ: ", "Nhân viên phòng vé xem danh sách lịch hẹn trên Dashboard, liên hệ tư vấn và chuyển trạng thái sang CONFIRMED hoặc COMPLETED.")
    
    doc.add_page_break()
    
    # -------------------------------------------------------------------------
    # CHƯƠNG 3: CÀI ĐẶT CHƯƠNG TRÌNH
    # -------------------------------------------------------------------------
    add_h1(doc, "CHƯƠNG 3: CÀI ĐẶT CHƯƠNG TRÌNH")
    
    add_h2(doc, "3.1. Thiết kế cơ sở dữ liệu quan hệ (Microsoft SQL Server Schema)")
    
    add_h3(doc, "3.1.1. Mô hình 4 bảng cốt lõi tinh gọn & Tối ưu hóa quan hệ")
    add_p(doc, 
          "Theo nghiệp vụ thực tế, khách chỉ đăng ký tư vấn sau khi đã đặt vé. Việc duy trì một bảng LichHen riêng biệt "
          "sẽ làm lặp lại các thông tin họ tên, email, số điện thoại của khách hàng. Do đó, hệ thống tích hợp trực tiếp "
          "các trường thông tin tư vấn vào bảng DonDatCho, gom toàn bộ dữ liệu vào đúng 4 bảng quan hệ:")
    
    headers_4tbl = ["STT", "Tên bảng CSDL", "Khóa chính / Khóa ngoại", "Chức năng trong hệ thống"]
    data_4tbl = [
        ["1", "NguoiDung", "PK: id", "Lưu tài khoản, mật khẩu băm BCrypt, thông tin liên hệ và vai trò RBAC (TRAVELER, AGENT, OPERATOR, ADMIN)."],
        ["2", "DonDatCho", "PK: id\nFK: nguoi_dung_id -> NguoiDung\nFK: nhan_vien_tu_van_id -> NguoiDung", "Lưu đơn giữ chỗ vé máy bay và tàu hỏa, tổng tiền, hạn giữ chỗ 15 phút, trạng thái đơn và thông tin lịch hẹn tư vấn sau khi đặt vé."],
        ["3", "Ve", "PK: id\nFK: don_dat_cho_id -> DonDatCho", "Kho chỗ ngồi mở bán và chi tiết vé hành khách, số ghế, giá vé, mã vé điện tử và chuỗi ảnh QR Code Base64."],
        ["4", "GiaoDich", "PK: id\nFK: don_dat_cho_id -> DonDatCho", "Lưu lịch sử các giao dịch thanh toán (VNPAY, thẻ, chuyển khoản, tiền mặt) phục vụ đối soát."]
    ]
    add_table_monochrome(doc, headers_4tbl, data_4tbl, col_widths=[Inches(0.4), Inches(1.2), Inches(1.8), Inches(2.5)])
    
    erd_img_path = os.path.join("docs", "erd_database_diagram_vn.png")
    add_image_figure(doc, erd_img_path, "Hình 3.1: Sơ đồ thực thể quan hệ (ERD) 4 bảng chuẩn hóa tiếng Việt", width_inches=6.0)
    
    ssms_img_path = os.path.join("docs", "ssms_database_diagram.png")
    add_image_figure(doc, ssms_img_path, "Hình 3.2: Sơ đồ cơ sở dữ liệu thực tế trong SQL Server Management Studio (SSMS)", width_inches=5.5)
    
    add_p(doc, "Lược đồ quan hệ chuẩn (Relational Schema):")
    add_bullet(doc, "NguoiDung: ", "(id [PK], ten_dang_nhap, mat_khau, ho_ten, email, so_dien_thoai, vai_tro, trang_thai, ngay_tao)")
    add_bullet(doc, "DonDatCho: ", "(id [PK], ma_dat_cho, nguoi_dung_id [FK], ten_khach_hang, so_dien_thoai, email, loai_phuong_tien, diem_di, diem_den, ngay_di, ngay_ve, la_khu_hoi, so_luong_khach, tong_tien, trang_thai, han_giu_cho, ly_do_huy, co_hen_tu_van, ngay_hen_tu_van, ghi_chu_tu_van, trang_thai_tu_van, nhan_vien_tu_van_id [FK], ngay_tao, ngay_cap_nhat)")
    add_bullet(doc, "Ve: ", "(id [PK], don_dat_cho_id [FK], loai_phuong_tien, so_hieu_chuyen, ten_phuong_tien, tuyen_duong, diem_di, diem_den, gio_di, gio_den, so_ghe, hang_ve, ten_hanh_khach, so_cccd, loai_khach, gia_goc, phi_dich_vu, phu_phi, gia_cuoi, ma_ve_dien_tu, du_lieu_qr, trang_thai, ngay_tao)")
    add_bullet(doc, "GiaoDich: ", "(id [PK], don_dat_cho_id [FK], ma_giao_dich, so_tien, phuong_thuc, trang_thai, ma_tham_chieu, ghi_chu, thoi_gian_giao_dich)")
    
    add_h3(doc, "3.1.2. Phân tích chuẩn hóa 3NF và Ràng buộc toàn vẹn")
    add_bullet(doc, "Dạng chuẩn 1 (1NF): ", "Tất cả các cột trong 4 bảng đều chứa giá trị nguyên tử, không có thuộc tính đa trị.")
    add_bullet(doc, "Dạng chuẩn 2 (2NF): ", "Mỗi bảng đều có khóa chính đơn (id tự tăng), các cột không khóa đều phụ thuộc vào toàn bộ khóa chính.")
    add_bullet(doc, "Dạng chuẩn 3 (3NF): ", "Không có sự phụ thuộc hàm bắc cầu giữa các cột không khóa. Các trường giá (phi_dich_vu, phu_phi, gia_cuoi) trong bảng Ve được lưu cố định tại thời điểm tạo vé để lưu vết lịch sử giao dịch kế toán.")
    
    add_p(doc, "Ràng buộc kiểm tra (Check Constraints):")
    add_bullet(doc, "Bảng NguoiDung: ", "vai_tro thuộc các giá trị: ROLE_TRAVELER, ROLE_AGENT, ROLE_OPERATOR, ROLE_ADMIN.")
    add_bullet(doc, "Bảng DonDatCho: ", "loai_phuong_tien IN ('AIR', 'TRAIN'); trang_thai IN ('CREATED', 'CONFIRMED', 'CANCELLED', 'EXPIRED'); trang_thai_tu_van IN ('NONE', 'PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED').")
    add_bullet(doc, "Bảng Ve: ", "loai_phuong_tien IN ('AIR', 'TRAIN'); loai_khach IN ('ADULT', 'CHILD', 'INFANT', 'SENIOR', 'STUDENT'); trang_thai IN ('AVAILABLE', 'HELD', 'ISSUED', 'CANCELLED').")
    add_bullet(doc, "Bảng GiaoDich: ", "phuong_thuc IN ('VNPAY', 'BANK_TRANSFER', 'CREDIT_CARD', 'CASH'); trang_thai IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED').")
    
    add_h3(doc, "3.1.3. Từ điển dữ liệu chi tiết các bảng CSDL")
    
    add_p(doc, "Bảng 3.1: Từ điển dữ liệu bảng NguoiDung", bold_prefix="Bảng NguoiDung: ")
    headers_nd = ["Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_nd = [
        ["id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh người dùng"],
        ["ten_dang_nhap", "VARCHAR(50)", "No", "UNIQUE", "Tên đăng nhập (admin, traveler_an...)"],
        ["mat_khau", "VARCHAR(255)", "No", "-", "Mật khẩu băm BCrypt"],
        ["ho_ten", "NVARCHAR(100)", "No", "-", "Họ và tên người dùng"],
        ["email", "VARCHAR(100)", "No", "UNIQUE", "Địa chỉ email liên hệ"],
        ["so_dien_thoai", "VARCHAR(20)", "Yes", "-", "Số điện thoại dùng để tra cứu vé"],
        ["vai_tro", "VARCHAR(30)", "No", "DEFAULT 'ROLE_TRAVELER'", "Vai trò phân quyền RBAC"],
        ["trang_thai", "BIT", "No", "DEFAULT 1", "Trạng thái (1: hoạt động, 0: khóa)"],
        ["ngay_tao", "DATETIME2", "No", "DEFAULT GETDATE()", "Ngày giờ tạo tài khoản"]
    ]
    add_table_monochrome(doc, headers_nd, data_nd, col_widths=[Inches(1.1), Inches(1.1), Inches(0.4), Inches(1.4), Inches(1.9)])
    
    add_p(doc, "Bảng 3.2: Từ điển dữ liệu bảng DonDatCho", bold_prefix="Bảng DonDatCho: ")
    headers_ddc = ["Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_ddc = [
        ["id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh đơn đặt chỗ"],
        ["ma_dat_cho", "VARCHAR(30)", "No", "UNIQUE", "Mã hiển thị cho khách (RES-202611-...)"],
        ["nguoi_dung_id", "BIGINT", "Yes", "FK -> NguoiDung(id)", "ID tài khoản đặt vé (NULL nếu khách vãng lai)"],
        ["ten_khach_hang", "NVARCHAR(100)", "No", "-", "Họ tên người liên hệ"],
        ["so_dien_thoai", "VARCHAR(20)", "No", "INDEX", "SĐT nhận vé và tra cứu đơn"],
        ["email", "VARCHAR(100)", "No", "-", "Email nhận thông báo vé"],
        ["loai_phuong_tien", "VARCHAR(20)", "No", "CK: AIR / TRAIN", "Loại phương tiện đặt vé"],
        ["diem_di", "NVARCHAR(100)", "No", "-", "Sân bay cất cánh hoặc Ga khởi hành"],
        ["diem_den", "NVARCHAR(100)", "No", "-", "Sân bay hạ cánh hoặc Ga đến"],
        ["ngay_di", "DATETIME2", "No", "-", "Thời gian khởi hành"],
        ["ngay_ve", "DATETIME2", "Yes", "-", "Thời gian về (nếu là vé khứ hồi)"],
        ["la_khu_hoi", "BIT", "No", "DEFAULT 0", "1: Khứ hồi, 0: Một chiều"],
        ["so_luong_khach", "INT", "No", "DEFAULT 1", "Số lượng hành khách trong đơn"],
        ["tong_tien", "DECIMAL(18,2)", "No", "DEFAULT 0", "Tổng số tiền cần thanh toán"],
        ["trang_thai", "VARCHAR(20)", "No", "DEFAULT 'CREATED'", "CREATED, CONFIRMED, CANCELLED, EXPIRED"],
        ["han_giu_cho", "DATETIME2", "No", "-", "Thời điểm hết hạn giữ chỗ (15 phút)"],
        ["ly_do_huy", "NVARCHAR(255)", "Yes", "-", "Lý do hủy đơn"],
        ["co_hen_tu_van", "BIT", "No", "DEFAULT 0", "Cờ đánh dấu có yêu cầu tư vấn"],
        ["ngay_hen_tu_van", "DATETIME2", "Yes", "-", "Ngày giờ khách hẹn tư vấn"],
        ["ghi_chu_tu_van", "NVARCHAR(500)", "Yes", "-", "Nội dung yêu cầu hỗ trợ"],
        ["trang_thai_tu_van", "VARCHAR(20)", "No", "DEFAULT 'NONE'", "NONE, PENDING, CONFIRMED, COMPLETED"],
        ["nhan_vien_tu_van_id", "BIGINT", "Yes", "FK -> NguoiDung(id)", "ID nhân viên phòng vé phụ trách"],
        ["ngay_tao", "DATETIME2", "No", "DEFAULT GETDATE()", "Ngày giờ tạo đơn"]
    ]
    add_table_monochrome(doc, headers_ddc, data_ddc, col_widths=[Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.9)])
    
    add_p(doc, "Bảng 3.3: Từ điển dữ liệu bảng Ve", bold_prefix="Bảng Ve: ")
    headers_ve = ["Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_ve = [
        ["id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh vé"],
        ["don_dat_cho_id", "BIGINT", "Yes", "FK -> DonDatCho(id)", "ID đơn đặt vé (NULL nếu vé còn trong kho)"],
        ["loai_phuong_tien", "VARCHAR(20)", "No", "CK: AIR / TRAIN", "Loại hình vé"],
        ["so_hieu_chuyen", "VARCHAR(50)", "No", "-", "Số hiệu chuyến: VN210, VJ134, SE1..."],
        ["ten_phuong_tien", "NVARCHAR(100)", "No", "-", "Tên hãng bay hoặc đoàn tàu"],
        ["so_ghe", "NVARCHAR(50)", "No", "-", "Số ghế hoặc vị trí giường nằm"],
        ["hang_ve", "VARCHAR(50)", "No", "-", "Hạng phổ thông, thương gia, ngồi mềm, K6, K4"],
        ["ten_hanh_khach", "NVARCHAR(100)", "Yes", "-", "Họ tên hành khách đi trên vé"],
        ["so_cccd", "VARCHAR(30)", "Yes", "-", "Số CCCD hoặc Hộ chiếu"],
        ["loai_khach", "VARCHAR(20)", "No", "DEFAULT 'ADULT'", "ADULT, CHILD, INFANT, SENIOR, STUDENT"],
        ["gia_goc", "DECIMAL(18,2)", "No", "DEFAULT 0", "Giá cơ bản của vé"],
        ["phi_dich_vu", "DECIMAL(18,2)", "No", "DEFAULT 0", "Thuế sân bay (120k) hoặc bảo hiểm tàu (10k)"],
        ["phu_phi", "DECIMAL(18,2)", "No", "DEFAULT 0", "Phụ thu hoặc giảm giá theo đối tượng"],
        ["gia_cuoi", "DECIMAL(18,2)", "No", "DEFAULT 0", "Giá thanh toán cuối cùng của vé"],
        ["ma_ve_dien_tu", "VARCHAR(50)", "Yes", "INDEX", "Mã vé điện tử: ETK-AIR-..., ETK-TRN-..."],
        ["du_lieu_qr", "NVARCHAR(MAX)", "Yes", "-", "Chuỗi Base64 ảnh QR Code"],
        ["trang_thai", "VARCHAR(20)", "No", "DEFAULT 'AVAILABLE'", "AVAILABLE, HELD, ISSUED, CANCELLED"]
    ]
    add_table_monochrome(doc, headers_ve, data_ve, col_widths=[Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.9)])
    
    add_p(doc, "Bảng 3.4: Từ điển dữ liệu bảng GiaoDich", bold_prefix="Bảng GiaoDich: ")
    headers_gd = ["Tên cột", "Kiểu dữ liệu", "Null", "Khóa / Mặc định", "Mô tả nghiệp vụ"]
    data_gd = [
        ["id", "BIGINT", "No", "PK, IDENTITY(1,1)", "Mã định danh giao dịch"],
        ["don_dat_cho_id", "BIGINT", "No", "FK -> DonDatCho(id)", "ID đơn đặt vé được thanh toán"],
        ["ma_giao_dich", "VARCHAR(50)", "No", "UNIQUE", "Mã giao dịch tài chính (TXN-...)"],
        ["so_tien", "DECIMAL(18,2)", "No", "-", "Số tiền giao dịch thực tế"],
        ["phuong_thuc", "VARCHAR(30)", "No", "CK: VNPAY, CARD...", "Kênh thanh toán"],
        ["trang_thai", "VARCHAR(20)", "No", "DEFAULT 'SUCCESS'", "PENDING, SUCCESS, FAILED, REFUNDED"],
        ["ma_tham_chieu", "VARCHAR(100)", "Yes", "-", "Mã tham chiếu từ cổng thanh toán"],
        ["thoi_gian_giao_dich", "DATETIME2", "No", "DEFAULT GETDATE()", "Thời điểm giao dịch"]
    ]
    add_table_monochrome(doc, headers_gd, data_gd, col_widths=[Inches(1.2), Inches(1.0), Inches(0.4), Inches(1.4), Inches(1.9)])
    
    add_h3(doc, "3.1.4. Kịch bản mã nguồn DDL tạo bảng và Index tối ưu truy vấn")
    add_p(doc, "Các chỉ mục (Index) được tạo để tối ưu hóa tốc độ truy vấn:")
    add_bullet(doc, "IX_DonDatCho_ma_dat_cho: ", "Tìm kiếm đơn vé theo mã booking.")
    add_bullet(doc, "IX_DonDatCho_so_dien_thoai: ", "Tra cứu đơn hàng bằng số điện thoại khách hàng.")
    add_bullet(doc, "IX_DonDatCho_tu_van: ", "Composite Index (co_hen_tu_van, trang_thai_tu_van) phục vụ lọc lịch hẹn tư vấn.")
    add_bullet(doc, "IX_Ve_tim_kiem: ", "Composite Index (loai_phuong_tien, diem_di, diem_den, gio_di, trang_thai) tăng tốc lọc chuyến bay/tàu còn trống.")
    add_bullet(doc, "IX_Ve_ma_ve_dien_tu: ", "Kiểm tra vé điện tử khi quét mã QR.")
    
    add_h2(doc, "3.2. Cài đặt các phân tầng mã nguồn cốt lõi (Backend & Frontend)")
    
    add_h3(doc, "3.2.1. Sơ đồ lớp dịch vụ (Service Class Diagram)")
    add_p(doc, 
          "Hình 3.3 mô tả quan hệ giữa các lớp trong tầng dịch vụ và việc áp dụng Strategy Pattern:")
    
    service_img_path = os.path.join("docs", "service_class_diagram.png")
    add_image_figure(doc, service_img_path, "Hình 3.3: Sơ đồ lớp dịch vụ tầng Service và Strategy Pattern", width_inches=6.0)
    
    add_h3(doc, "3.2.2. Tầng Thực thể (Entity) & Đối tượng truyền tải dữ liệu (DTO)")
    add_p(doc, 
          "Mô hình dữ liệu phía Java gồm 4 Entity chính: User, Reservation, Ticket, TransDetail. "
          "Lớp Appointment được dùng làm DTO để nhận thông tin từ form hẹn tư vấn và lưu vào Reservation. "
          "Các DTO khác gồm: ReservationRequestDto (nhận thông tin đặt vé), PassengerDto (thông tin từng hành khách), "
          "PaymentRequestDto (chọn phương thức thanh toán) và TicketSearchDto (tiêu chí tìm kiếm).")
    
    add_h3(doc, "3.2.3. Tầng Truy xuất dữ liệu (Data Access Layer - Spring Data JPA Repositories)")
    add_p(doc, 
          "Bốn Interface Repository kế thừa JpaRepository gồm: UserRepository, ReservationRepository, "
          "TicketRepository và TransDetailRepository. Các phương thức truy vấn được xây dựng theo chuẩn derived query method "
          "kết hợp các câu truy vấn có tham số hóa.")
    
    add_h3(doc, "3.2.4. Tầng Dịch vụ (Service Layer) & Hiện thực Strategy Pattern đa phương tiện")
    add_p(doc, "Chi tiết triển khai 2 chiến lược nghiệp vụ:")
    add_bullet(doc, "AirTicketStrategy: ", 
               "Thuế phí an ninh và quản trị sân bay là 120.000 VNĐ/vé (miễn cho em bé dưới 2 tuổi). "
               "Hệ số giá vé: Người lớn 100%, Trẻ em 75%, Em bé 10%. Bắt buộc nhập CCCD 12 số đối với người lớn. "
               "Hủy vé trước 24h chịu phí 10%, trong 24h chịu phí 30%, sau khi cất cánh không hoàn tiền.")
    
    add_bullet(doc, "TrainTicketStrategy: ", 
               "Phí bảo hiểm đường sắt là 10.000 VNĐ/vé. Giảm giá đối tượng: Trẻ em giảm 25%, Sinh viên giảm 10%, "
               "Người cao tuổi giảm 15%. Ga đi và ga đến không được trùng nhau. Vé phải đặt trước giờ khởi hành tối thiểu 30 phút. "
               "Hủy vé trước 24h chịu phí 10%, từ 4h đến 24h chịu phí 20%, dưới 4h chịu phí 30%, sau giờ chạy không hoàn tiền.")
    
    add_bullet(doc, "TicketStrategyFactory: ", 
               "Tiêm danh sách các Strategy vào một Map, cung cấp phương thức getStrategy(TransportType) với độ phức tạp O(1).")
    
    add_bullet(doc, "QrCodeService: ", 
               "Sử dụng thư viện ZXing để tạo ảnh mã QR (kích thước 300x300 pixel) chứa thông tin vé, "
               "sau đó chuyển sang chuỗi Base64 để hiển thị trực tiếp trên giao diện vé điện tử mà không cần internet.")
    
    add_h3(doc, "3.2.5. Tầng Điều khiển (Application Controller Tier) & Mô hình PRG")
    add_p(doc, 
          "Các Controller gồm TicketCatalogController, ReservationController, PaymentController, AppointmentController "
          "và AdminController. Các thao tác ghi dữ liệu đều dùng PRG Pattern để tránh gửi lặp form: "
          "sau khi xử lý POST thành công, Controller trả về câu lệnh redirect chuyển hướng sang trang GET.")
    
    add_h3(doc, "3.2.6. Tầng Giao diện người dùng (Presentation Tier - Thymeleaf & Responsive UI)")
    add_p(doc, 
          "Giao diện sử dụng Thymeleaf chia thành các fragment: header.html, footer.html. "
          "Giao diện được thiết kế tương thích với cả máy tính và điện thoại di động, "
          "sử dụng cấu trúc thẻ ngữ nghĩa của HTML5 và định dạng CSS thuần giúp trang tải nhanh.")
    
    doc.add_page_break()
    
    # -------------------------------------------------------------------------
    # CHƯƠNG 4: KIỂM THỬ VÀ ĐÁNH GIÁ CHƯƠNG TRÌNH
    # -------------------------------------------------------------------------
    add_h1(doc, "CHƯƠNG 4: KIỂM THỬ VÀ ĐÁNH GIÁ CHƯƠNG TRÌNH")
    
    add_h2(doc, "4.1. Chiến lược kiểm thử tự động (Unit Test & Integration Test)")
    
    add_h3(doc, "4.1.1. Phương pháp & Công cụ kiểm thử")
    add_p(doc, 
          "Hệ thống thực hiện kiểm thử tự động bằng JUnit 5, Mockito Framework và Spring Boot Test Starter "
          "để kiểm tra độc lập từng lớp dịch vụ và bộ điều khiển.")
    
    add_h3(doc, "4.1.2. Kịch bản & Kết quả kiểm thử các tầng cốt lõi (26/26 Test Cases Passed)")
    add_p(doc, "Dự án đã xây dựng 7 bộ kiểm thử bao phủ các luồng nghiệp vụ chính:")
    add_bullet(doc, "TicketStrategyTest (6 ca kiểm thử): ", "Kiểm tra tính giá vé máy bay (người lớn, trẻ em, em bé, thuế sân bay); kiểm tra giá vé tàu (giảm giá sinh viên, người cao tuổi, bảo hiểm); kiểm tra validation CCCD 12 số; kiểm tra tính phí hủy vé máy bay và tàu hỏa theo các mốc thời gian.")
    add_bullet(doc, "ReservationServiceTest (4 ca kiểm thử): ", "Kiểm tra tạo đơn giữ chỗ thành công; kiểm tra tính tổng tiền; kiểm tra hủy đơn và tính tiền hoàn trả theo Strategy.")
    add_bullet(doc, "PaymentServiceTest (4 ca kiểm thử): ", "Kiểm tra thanh toán thành công; kiểm tra từ chối thanh toán khi đơn hết hạn giữ chỗ 15 phút; kiểm tra chặn thanh toán 2 lần trên cùng một đơn.")
    add_bullet(doc, "TicketCatalogServiceTest (5 ca kiểm thử): ", "Kiểm tra tìm kiếm chuyến bay theo ga đi/đến; kiểm tra tìm kiếm chuyến tàu; kiểm tra lấy danh sách ghế khả dụng.")
    add_bullet(doc, "QrCodeServiceTest (2 ca kiểm thử): ", "Kiểm tra sinh mã vé điện tử duy nhất và tạo chuỗi Base64 ảnh QR hợp lệ.")
    add_bullet(doc, "AppointmentServiceTest (1 ca kiểm thử): ", "Kiểm tra cập nhật thông tin lịch hẹn tư vấn vào đơn DonDatCho.")
    add_bullet(doc, "AuthControllerTest (4 ca kiểm thử): ", "Kiểm tra đăng ký tài khoản mới; kiểm tra trùng username/email; kiểm tra đăng nhập.")
    
    add_h3(doc, "4.1.3. Bảng tổng hợp số liệu kiểm thử tự động")
    add_p(doc, "Kết quả chạy lệnh kiểm thử tự động (.\\mvnw.cmd test):")
    
    headers_tests = ["STT", "Lớp kiểm thử (Test Suite)", "Số ca kiểm thử", "Thành công", "Thất bại", "Lỗi", "Tỷ lệ Đạt"]
    data_tests = [
        ["1", "TicketStrategyTest", "6", "6", "0", "0", "100%"],
        ["2", "ReservationServiceTest", "4", "4", "0", "0", "100%"],
        ["3", "PaymentServiceTest", "4", "4", "0", "0", "100%"],
        ["4", "TicketCatalogServiceTest", "5", "5", "0", "0", "100%"],
        ["5", "QrCodeServiceTest", "2", "2", "0", "0", "100%"],
        ["6", "AppointmentServiceTest", "1", "1", "0", "0", "100%"],
        ["7", "AuthControllerTest", "4", "4", "0", "0", "100%"],
        ["TỔNG", "Toàn bộ hệ thống (7 Suites)", "26", "26", "0", "0", "100%"]
    ]
    add_table_monochrome(doc, headers_tests, data_tests, col_widths=[Inches(0.4), Inches(2.2), Inches(0.8), Inches(0.9), Inches(0.8), Inches(0.5), Inches(0.8)])
    
    add_h2(doc, "4.2. Đánh giá chất lượng phần mềm theo khung chuẩn Rubric")
    
    add_h3(doc, "4.2.1. Bảng đối chiếu các tiêu chí Rubric đánh giá đồ án")
    add_p(doc, "Đối chiếu với khung chuẩn Rubric đánh giá đồ án môn học Công nghệ Java:")
    
    headers_rubric = ["Tiêu chí Rubric", "Yêu cầu", "Mức độ hiện thực trong dự án", "Đánh giá"]
    data_rubric = [
        ["Rubric I: Kiến trúc & Mẫu thiết kế", "Kiến trúc đa tầng; áp dụng mẫu thiết kế (Strategy, Factory, PRG, Front Controller).", "Đạt chuẩn kiến trúc 4 tầng; hiện thực Strategy Pattern tính giá vé cho 2 phương tiện theo OCP; dùng PRG ngăn gửi lặp form.", "Đạt"],
        ["Rubric II: Thiết kế Cơ sở dữ liệu", "CSDL chuẩn hóa 3NF; toàn vẹn khóa ngoại; có chỉ mục tối ưu.", "CSDL 4 bảng chuẩn 3NF (tích hợp tư vấn vào đơn vé); đầy đủ Foreign Key, Check Constraint và Index.", "Đạt"],
        ["Rubric III: Bảo mật & Phân quyền", "Xác thực danh tính; phân quyền RBAC; mã hóa mật khẩu; chống tấn công web.", "Spring Security 6 phân quyền 4 vai trò (Traveler, Agent, Operator, Admin); mật khẩu băm BCrypt 10 rounds; chống CSRF.", "Đạt"],
        ["Rubric IV: Nghiệp vụ đa phương tiện", "Hỗ trợ từ 2 nhóm phương tiện trở lên; xử lý nghiệp vụ đặc thù; kiểm soát chỗ ngồi thời gian thực.", "Hiện thực 2 nhóm: vé máy bay nội địa và vé tàu hỏa Thống Nhất Bắc - Nam; sơ đồ chọn toa/ghế trực quan; giữ chỗ 15 phút.", "Đạt"],
        ["Rubric V: Chất lượng mã & Kiểm thử", "Clean code chuẩn Java; kiểm thử tự động Unit Test.", "Mã nguồn phân tầng rõ ràng; 26/26 ca kiểm thử tự động thành công (0 lỗi, 0 cảnh báo).", "Đạt"],
        ["Rubric VI: Giao diện & Trải nghiệm", "Giao diện thân thiện, tương thích nhiều thiết bị; hỗ trợ vé điện tử.", "Giao diện Thymeleaf Responsive; sinh vé điện tử có mã QR Base64 đọc offline bằng ZXing.", "Đạt"]
    ]
    add_table_monochrome(doc, headers_rubric, data_rubric, col_widths=[Inches(1.4), Inches(1.8), Inches(2.3), Inches(0.8)])
    
    add_h3(doc, "4.2.2. Đánh giá mức độ hoàn thiện các tiêu chí kỹ thuật")
    add_p(doc, 
          "Dự án đã hoàn thành các mục tiêu kỹ thuật đề ra. Toàn bộ mã nguồn backend, frontend, "
          "cơ sở dữ liệu và các ca kiểm thử tự động hoạt động ổn định và đáp ứng đúng yêu cầu của đề tài.")
    
    # -------------------------------------------------------------------------
    # 4.3. CHỤP MÀN HÌNH KẾT QUẢ CÁC CHỨC NĂNG CHÍNH
    # -------------------------------------------------------------------------
    add_h2(doc, "4.3. Chụp màn hình kết quả các chức năng chính và dán vào đây")
    add_p(doc, 
          "Phần này cung cấp sẵn các khung tiêu chuẩn để chèn hình ảnh chụp màn hình khi chạy ứng dụng thực tế:")
    
    add_placeholder_box(
        doc, 
        "Hình 4.1: Giao diện Trang chủ Hệ thống VietTravel Hub và Khung tìm kiếm Đa phương tiện",
        "Mở trình duyệt truy cập http://localhost:8080. Chụp màn hình trang chủ gồm banner và thanh tìm kiếm chuyến bay, tàu hỏa."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.2: Giao diện Tra cứu danh mục và Lọc chuyến bay Hàng không",
        "Truy cập http://localhost:8080/catalog?type=AIR. Chụp danh sách các chuyến bay kèm giờ bay, hãng bay và giá vé."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.3: Giao diện Sơ đồ chọn toa xe và Vị trí ghế ngồi / Giường nằm Tàu hỏa Bắc - Nam",
        "Truy cập http://localhost:8080/catalog?type=TRAIN. Chụp sơ đồ khoang ghế ngồi hoặc giường nằm của đoàn tàu SE."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.4: Biểu mẫu Nhập thông tin hành khách & Khóa giữ chỗ 15 phút",
        "Thực hiện chọn vé và chuyển sang bước điền thông tin. Chụp màn hình nhập họ tên, số CCCD và thời gian giữ chỗ."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.5: Giao diện Cổng thanh toán và Chi tiết Đơn vé kèm Vé điện tử Mã QR Code",
        "Thực hiện thanh toán thành công. Chụp trang chi tiết đơn hàng hiển thị mã đặt chỗ và mã QR Code của vé."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.6: Biểu mẫu Đăng ký Lịch hẹn tư vấn chuyến đi sau khi đặt vé",
        "Sau khi đặt vé, truy cập /appointments/schedule. Chụp màn hình nhập ngày giờ hẹn và nội dung cần tư vấn."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.7: Bảng điều khiển Quản trị hệ thống (Admin Dashboard) & Quản lý Kho vé",
        "Đăng nhập tài khoản admin/admin123, truy cập http://localhost:8080/admin. Chụp màn hình thống kê doanh thu và quản trị đơn vé."
    )
    
    add_placeholder_box(
        doc,
        "Hình 4.8: Kết quả Chạy kiểm thử tự động 26/26 Test Cases Thành công (JUnit 5 & Maven Test)",
        "Chạy lệnh .\\mvnw.cmd test trên Terminal và chụp màn hình thông báo BUILD SUCCESS với 26 ca kiểm thử thành công."
    )
    
    output_filename = "Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java_ChuanMuc.docx"
    doc.save(output_filename)
    print(f"Đã xuất thành công file Word đơn sắc chuẩn mực: {output_filename}")
    
    # Thử ghi đè file gốc nếu không bị khóa mở bởi Word
    try:
        primary_filename = "Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java.docx"
        doc.save(primary_filename)
        print(f"Đã cập nhật đồng thời file chính: {primary_filename}")
    except PermissionError:
        print("File Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java.docx đang được mở trong Word bởi người dùng, đã lưu vào bản chuẩn mực: Bao_Cao_Do_An_Mon_Hoc_Cong_Nghe_Java_ChuanMuc.docx")
        
    return output_filename

if __name__ == "__main__":
    generate_report()
