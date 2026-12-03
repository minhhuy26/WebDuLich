"""Generate the current DB10 report; legacy report entry points delegate here."""
from pathlib import Path
import argparse
import html
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs' / 'reports'
TABLES = [
 ('NguoiDung','Tài khoản, mật khẩu băm, vai trò và trạng thái.','PK id; username/email duy nhất.'),
 ('ChuyenDi','Một lịch chạy Air/Train; tuyến, giờ và thông báo trễ/hoãn.','PK id; FK loai_phuong_tien → QuyTacGiaVe.'),
 ('ChoChuyen','Vị trí vật lý và giá niêm yết của một chuyến.','PK id; FK chuyen_di_id; UNIQUE(chuyến, số chỗ).'),
 ('DonDatCho','Mã đơn, người đặt, liên hệ, hạn giữ, trạng thái, tổng tiền, phê duyệt.','PK id; FK nguoi_dung_id, nguoi_duyet_id → NguoiDung.'),
 ('HanhKhachDatCho','Danh tính hành khách trong đơn, dùng chung cho hai chiều.','PK id; FK don_dat_cho_id; UNIQUE(đơn, thứ tự).'),
 ('Ve','Lịch sử giữ/xuất/hủy/đổi: chỗ, hành khách, chiều, giá chốt, mã vé và QR.','PK id; FK cho_chuyen_id, hanh_khach_id, ve_truoc_id.'),
 ('GiaoDich','Các lần thanh toán, thất bại, thu/hoàn điều chỉnh.','PK id; FK don_dat_cho_id; mã giao dịch duy nhất.'),
 ('LichLamViecTuVan','Ca theo nhân viên/ngày; cặp giờ rỗng biểu thị nghỉ.','PK id; FK nhan_vien_id; UNIQUE(nhân viên, ngày).'),
 ('LichHenTuVan','Lịch độc lập hoặc gắn đơn; ca phân công, giờ hẹn và trạng thái.','PK id; FK don_dat_cho_id (có thể rỗng), lich_lam_viec_id.'),
 ('QuyTacGiaVe','Quy tắc phí, hủy/đổi và hạn mức cho mỗi phương tiện.','PK loai_phuong_tien; hai giá trị AIR và TRAIN.'),
]

def table(headers, rows):
    return '<table><thead><tr>'+''.join('<th>'+html.escape(x)+'</th>' for x in headers)+'</tr></thead><tbody>'+''.join('<tr>'+''.join('<td>'+html.escape(str(x))+'</td>' for x in row)+'</tr>' for row in rows)+'</tbody></table>'

def diagram():
    nodes={'NguoiDung':(15,15),'LichLamViecTuVan':(310,15),'QuyTacGiaVe':(605,15),
           'DonDatCho':(15,115),'LichHenTuVan':(310,115),'ChuyenDi':(605,115),
           'HanhKhachDatCho':(15,215),'Ve':(310,215),'ChoChuyen':(605,215),'GiaoDich':(15,320)}
    boxes=''.join(f'<rect x="{x}" y="{y}" width="240" height="48" rx="5"/><text x="{x+120}" y="{y+29}">{n}</text>' for n,(x,y) in nodes.items())
    paths=[('M135 63 V108','1:N',145,91),('M255 39 H303','1:N',280,30),('M430 63 V108','1:N',443,91),('M725 63 V108','1:N',738,91),('M725 163 V208','1:N',738,191),('M605 239 H557','1:N',580,229),('M255 239 H303','1:N',280,229),('M135 163 V208','1:N',145,191),('M255 139 H303','0..1',280,130),('M20 163 L2 185 V306 L120 313','1:N',35,301)]
    edges=''.join(f'<path d="{d}"/><text class="edge-label" x="{x}" y="{y}">{label}</text>' for d,label,x,y in paths)
    return '<svg viewBox="-8 0 875 380" role="img" aria-label="Quan hệ mười bảng DB10"><defs><marker id="arrow" markerWidth="7" markerHeight="7" refX="6" refY="3.5" orient="auto"><polygon points="0 0,7 3.5,0 7" fill="#41627a"/></marker></defs>'+edges+boxes+'</svg>'

def build():
    OUT.mkdir(parents=True,exist_ok=True)
    pages=[]
    pages.append('''<h1>Thiết kế DB và luồng đặt vé</h1><p class="subtitle">TobiGo, schema 10.1, cập nhật ngày 03/12/2026</p>
    <p>Báo cáo hiện hành cho phạm vi máy bay và tàu hỏa, theo PDF Đề 5 và AGENTS.md. Chủ dự án chốt thiết kế 10 bảng và giữ thanh toán giả lập. Các bảng Users/Reservations/Tickets/TransDetails trong sơ đồ đề là nhóm nghiệp vụ; mô hình vật lý được tách để quản lý chuyến, chỗ và lịch sử rõ ràng.</p>
    <h2>1. Mười bảng nghiệp vụ</h2>'''+table(['Bảng','Trách nhiệm','Khóa và liên kết'],TABLES)+'''
    <p><code>sysdiagrams</code> là bảng công cụ sơ đồ SQL Server, không thuộc mười bảng nghiệp vụ. Không có bảng bản tin, bảng khóa lịch hay bảng phê duyệt riêng.</p>
    <h2>Kiến trúc triển khai</h2><p>Thymeleaf/HTML/CSS/JS → Controller và Spring Security → Service/Strategy và transaction → Spring Data JPA/Hibernate → HikariCP → SQL Server. Các form chính bind DTO; Controller chuyển dữ liệu và điều phối phản hồi.</p>''')
    pages.append('''<h1>Quan hệ và toàn vẹn dữ liệu</h1><h2>2. Sơ đồ quan hệ</h2>'''+diagram()+'''
    <p class="caption">Mũi tên từ bản ghi cha đến bản ghi tham chiếu. DonDatCho có tối đa một lịch hẹn gắn đơn; lịch hẹn độc lập không có FK đơn. Ve.ve_truoc_id tự tham chiếu vé đã thay thế; người duyệt đơn tham chiếu NguoiDung.</p>
    <h2>Ràng buộc</h2><ul><li>Chuyến và vị trí có khóa duy nhất; mã đơn, vé, giao dịch và hẹn không được trùng.</li><li>Chỉ mục có điều kiện ngăn hai vé HELD/ISSUED chiếm cùng chỗ; mỗi hành khách có tối đa một vé hiện hành cho mỗi chiều.</li><li>Giá vé chốt bằng giá cơ bản áp dụng + phí dịch vụ + phụ phí chọn chỗ + hành lý. CHECK bảo vệ tổng các thành phần.</li><li>Giữ chỗ khóa dòng vị trí. Khóa ứng dụng SQL Server theo giao dịch điều phối lịch hẹn và tạo chuyến; không thêm bảng kỹ thuật.</li></ul>
    <h2>Dữ liệu dùng chung và bản chụp lịch sử</h2><p>Chuyến/lịch chạy tập trung ở ChuyenDi; hành khách trong đơn tập trung ở HanhKhachDatCho, dùng chung cho khứ hồi. Vé lưu giá đã chốt và mã/QR tại lần xuất. DonDatCho giữ tóm tắt nghiệp vụ và liên hệ của lần đặt; các giá trị lịch sử cần giữ được phân biệt với dữ liệu dùng chung.</p>
    <p>Hủy không xóa vé. Đổi đánh dấu vé trước REPLACED và tạo vé mới liên kết vé trước. Đơn hủy cũ vốn không còn chi tiết trong nguồn vẫn giữ tóm tắt, không tạo danh tính hay QR giả để bù dữ liệu.</p>''')
    pages.append('''<h1>Luồng nghiệp vụ sau sửa lỗi</h1><h2>3. Đặt chỗ, thanh toán, đổi và hủy</h2>
    <p><b>Đặt chỗ:</b> Traveler/Agent đăng nhập → DTO → Service khóa chỗ, kiểm tra Strategy và giá → tạo CREATED cùng vé HELD → HTTP 303 đến GET payment-step. Hạn giữ là 15 phút, bị giới hạn bởi giờ khởi hành.</p>
    <p><b>Thanh toán giả lập:</b> thành công → CONFIRMED, giao dịch SUCCESS, vé ISSUED và QR. Thất bại hoặc hết hạn → CANCELLED, vé CANCELLED và trả chỗ; ghi một giao dịch FAILED, số tiền thực thu bằng 0. Gửi lại yêu cầu không tạo thêm giao dịch hoặc xuất QR lần nữa. Lỗi phát QR rollback toàn bộ thanh toán.</p>
    <p><b>Đổi vé:</b> kiểm tra cùng tuyến, thời gian, tuổi, chỗ và báo giá; kết thúc hiệu lực vé cũ rồi tạo vé mới trong cùng transaction. Tính giá từ vị trí mới với đủ phí, không dùng mặc định của Ticket vừa tạo. Giữ nguyên mã/QR lịch sử, cấp mã/QR mới và ghi phần thu/hoàn điều chỉnh.</p>
    <p><b>Hủy:</b> giữ chính sách hiện có và phí theo Strategy; giữ lịch sử vé/giao dịch, giải phóng chỗ. Không tự thay chính sách hủy sau xác nhận khi các trang của PDF còn mô tả khác nhau.</p>
    <h2>4. Lịch tư vấn và quản trị</h2><p>Kiểm tra ca và lượt hẹn khả dụng → phân công chuyên viên → lưu trong transaction → trả mã xác nhận và hiện thông báo nhân viên. Operator/Admin quản lý kho, đơn, phê duyệt, lịch, quy tắc và báo cáo theo quyền; chỉ Admin quản lý tài khoản.</p>
    <h2>Các điểm đã sửa</h2>'''+table(['Vấn đề','Kết quả yêu cầu'],[
      ('Phụ phí khi đổi vé','Giá báo và giá vé/tổng đơn lưu khớp nhau; phụ phí ghế 45.000đ không bị mất.'),
      ('Giá kho quản trị','Lấy giá từ Strategy và QuyTacGiaVe đang lưu; đổi phí cập nhật cả kho và danh mục.'),
      ('Thanh toán hết hạn','Hủy/trả chỗ được commit trong nhánh xử lý, không chờ tác vụ quét.'),
      ('Quy tắc Air/Train','Strategy kiểm soát giờ nhận đặt, hạn mức và cấu hình phí; Service điều phối chung.')])+'''
    <p>Việc đổi quy tắc giá không ghi lại giá trên các vé đã bán. Các luồng nhiều bước giữ @Transactional(rollbackFor = Exception.class).</p>''')
    pages.append('''<h1>Kiểm chứng và phạm vi vận hành</h1><h2>5. Kiểm thử và dữ liệu hiện có</h2>
    <p>Bộ kiểm thử được chạy trên SQL Server riêng. Có các ca đổi vé có phụ phí cho Air/Train, thay quy tắc giá rồi xem kho quản trị, thanh toán hết hạn qua Controller và commit thực qua nhiều giao dịch, gửi lại yêu cầu, giữ lịch sử QR, tranh chấp cùng chỗ và rollback khi phát QR lỗi.</p>
    <p>Trình duyệt kiểm tra trang công khai/quản trị, giữ chỗ, thanh toán mô phỏng thành công/thất bại, QR, hủy/đổi, lịch hẹn, báo cáo CSV, phân quyền và chiều rộng máy tính/điện thoại. Số ca và kết quả cuối được ghi trong biên bản sửa lỗi của dự án; báo cáo không tự gán điểm rubric.</p>
    <h2>Dữ liệu trước đợt sửa mã</h2>'''+table(['Nghiệp vụ giữ nguyên','Số bản ghi'],[('Tài khoản',4),('Đơn đặt chỗ',6),('Giao dịch',7),('Vị trí kho',45),('Vé lịch sử',5),('Lịch hẹn',2)])+'''
    <p>Không chạy migration hoặc seed trên DB chính trong đợt sửa này. Thiết kế 10 bảng giữ nguyên. Backup trước chuyển DB nằm ngoài target trong backups/db10; dữ liệu thử được tách khỏi DatVeDuLich.</p>
    <h2>Quyết định và giới hạn</h2><p>Ngày 03/12/2026, chủ dự án chọn tiếp tục thanh toán giả lập cho bước Gateway API mà PDF trang 10 mô tả. Giao diện ghi rõ mô phỏng; không có tuyên bố đã gọi gateway, đồng bộ kho hãng hay tích điểm. Email cần cấu hình SMTP; xác nhận lịch hẹn bằng mã trên UI đã có. Chưa xác minh SMTP thật, hosting từ xa hoặc tải lớn.</p>
    <h2>Nguồn đối chiếu</h2><p>PDF Đề 5, trang 1–11 (giữ nguyên bản gốc và SHA256); AGENTS.md và quyết định chủ dự án ngày 03/12/2026; docs/DB10.md; src/main/resources/sql/schema.sql; mã Service/Strategy và kiểm thử hiện hành. Báo cáo Word và trình sinh trước DB10 được lưu ở docs/archive/pre-db10, không phải hồ sơ mô tả bản hiện tại.</p>''')
    css='''@page{size:A4;margin:15mm 17mm}*{box-sizing:border-box}body{font:10.4pt/1.42 Arial,sans-serif;color:#182e3d;margin:0}h1{font-size:21pt;line-height:1.18;margin:0 0 12pt;color:#173e56}h2{font-size:13pt;margin:13pt 0 6pt;color:#173e56}p{margin:0 0 8pt}ul{margin:5pt 0 9pt;padding-left:18pt}li{margin-bottom:5pt}.page{break-after:page}.page:last-child{break-after:auto}.subtitle{color:#50606d}table{border-collapse:collapse;table-layout:fixed;width:100%;margin:7pt 0 9pt;font-size:9.6pt}th,td{border:1px solid #d2dce2;padding:6pt 7pt;vertical-align:top;overflow-wrap:anywhere}th{background:#eaf0f4;text-align:left;color:#173e56}tr{break-inside:avoid}table th:first-child{width:25%}.caption{font-size:9pt;color:#4b5c69}svg{width:100%;height:auto;margin:8pt 0}svg rect{fill:#f4f8fa;stroke:#41627a;stroke-width:1.5}svg path{fill:none;stroke:#41627a;stroke-width:1.5;marker-end:url(#arrow)}svg text{text-anchor:middle;font:17px Arial;fill:#18394d}svg .edge-label{font-size:13px;fill:#41627a}.foot{font-size:8pt;color:#657680;margin-top:12pt;border-top:1px solid #d2dce2;padding-top:5pt}@media screen{body{background:#e9eef2}.page{background:white;max-width:210mm;margin:20px auto;padding:15mm 17mm;box-shadow:0 2px 12px #cdd5dc}}'''
    content='<!doctype html><html lang="vi"><head><meta charset="utf-8"><title>Báo cáo DB10 hiện hành</title><style>'+css+'</style></head><body>'+''.join('<section class="page">'+p+f'<div class="foot">TobiGo, báo cáo hiện hành DB10 — Trang {i+1}/4</div></section>' for i,p in enumerate(pages))+'</body></html>'
    dest=OUT/'DB10_Report.html';dest.write_text(content,encoding='utf-8');print(dest)
    return dest

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--html-only',action='store_true');args=parser.parse_args();build()
    if not args.html_only:
        node=shutil.which('node')
        if not node:raise SystemExit('HTML đã tạo; cần Node + Playwright để xuất PDF. Chạy --html-only nếu chỉ cần HTML.')
        subprocess.run([node,str(ROOT/'scripts/print_db10_report.cjs')],cwd=ROOT,check=True)
