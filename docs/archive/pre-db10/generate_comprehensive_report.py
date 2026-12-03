# -*- coding: utf-8 -*-
"""
Script xuất Cuốn Báo Cáo Đồ Án Môn Học Công Nghệ Java Chuyên Sâu, Chi Tiết, Toàn Diện.
Tuân thủ nghiêm ngặt:
1. Quy cách định dạng từ file PDF đề tài:
   - Font chữ: Times New Roman
   - Cỡ chữ nội dung: 13 pt
   - Giãn dòng: 1.5 lines
   - Căn lề: Top 2.5cm, Bottom 2.5cm, Left 3.5cm, Right 2.5cm
   - Paragraph Spacing: Before = 0 pt, After = 0 pt
   - Trang bìa theo mẫu trang 2 của PDF (có logo trường, ThS. Lê Tuấn Thu, 3 sinh viên, lớp để trống)
2. Global Rules (Đơn sắc chuẩn mực hành chính):
   - 100% màu chữ là đen thuần RGBColor(0, 0, 0)
   - CẤM TUYỆT ĐỐI tô màu chữ (xanh, đỏ...), CẤM tô nền (shading/highlight) cho ô bảng/tiêu đề
   - Viền bảng: nét liền mảnh màu đen 000000
   - Không dùng emoji/icon
   - Không sinh ký tự thừa Markdown
   - Văn phong kỹ thuật trực diện, tự nhiên, gãy gọn, không sáo rỗng, không phóng đại
3. Độ sâu học thuật:
   - Phân tích chi tiết toàn diện 4 chương
   - Bổ sung bảng 26 ca kiểm thử chi tiết (Test Case Specification)
   - Đầy đủ mã DDL, giải thuật tính giá, ma trận chuyển trạng thái
   - Nhúng toàn bộ 7 hình ảnh sơ đồ kiến trúc, workflow, ERD, SSMS, Class Diagram
   - 8 khung placeholder trang trọng cho ảnh chụp màn hình
"""

import os
import shutil
import docx
from docx.shared import Cm, Pt, RGBColor, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH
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

def add_code_block(doc, code_text):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    
    cell = table.cell(0, 0)
    cell.width = Inches(5.9)
    set_cell_margins(cell, top=100, bottom=100, left=140, right=140)
    
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_borders = parse_xml(f'<w:tcBorders {nsdecls("w")}>'
                           f'<w:top w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                           f'<w:left w:val="single" w:sz="12" w:space="0" w:color="000000"/>'
                           f'<w:bottom w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                           f'<w:right w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                           f'</w:tcBorders>')
    tc_pr.append(tc_borders)
    
    p = cell.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.15
    
    r = p.add_run(code_text.strip())
    r.font.name = "Consolas"
    r.font.size = Pt(9.5)
    r.font.color.rgb = BLACK
    
    p_spacer = doc.add_paragraph()
    p_spacer.paragraph_format.space_before = Pt(0)
    p_spacer.paragraph_format.space_after = Pt(0)

def add_table_monochrome(doc, headers, data, col_widths=None):
    table = doc.add_table(rows=len(data) + 1, cols=len(headers))
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders_black(table, sz="4", val="single")
    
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
                run.font.size = Pt(10)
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

print("generate_comprehensive_report helper functions loaded")
