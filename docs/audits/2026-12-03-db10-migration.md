# Biên bản chuyển đổi DB 10 bảng — 03/12/2026

Đã chuyển **DB chính `DatVeDuLich`** sang schema `10.1`, đồng bộ mã nguồn và kiểm tra lại. Phạm vi Air/Train, căn cứ PDF Đề 5 và AGENTS.md. PDF gốc giữ nguyên SHA256 `D02C1F8B5C89F39E18D397DA034DF1A0995EB7BE11BE5BED07A6E545CA3BCD61`.

## Dữ liệu sau migration

| Bảng nghiệp vụ | Số dòng |
| --- | ---: |
| NguoiDung | 4 |
| ChuyenDi | 19 |
| ChoChuyen | 45 |
| DonDatCho | 6 |
| HanhKhachDatCho | 5 |
| Ve | 5 |
| GiaoDich | 7 |
| LichLamViecTuVan | 1 |
| LichHenTuVan | 2 |
| QuyTacGiaVe | 2 |

Có đúng 10 bảng nghiệp vụ. `sysdiagrams` được giữ nguyên, là bảng phục vụ công cụ sơ đồ SQL Server.

Đối chiếu trước/sau bằng giá trị từng dòng: giữ nguyên 4 tài khoản, mật khẩu băm, vai trò và trạng thái; 6 đơn; 7 giao dịch; danh tính, số tiền, mã vé và QR của 5 vé cũ; ánh xạ đủ 45 vị trí. Hai lịch tư vấn gắn đơn đã chuyển sang bảng lịch hẹn chung, giữ thời gian, ghi chú, trạng thái và phân công. Dữ liệu phê duyệt cũ được chuyển vào đơn; hai dòng quy tắc mặc định được thêm vì nguồn chưa có quy tắc.

Đơn hủy cũ vốn không còn dòng vé/hành khách được giữ nguyên tóm tắt; không tạo dữ liệu giả để lấp thiếu. Một dòng đăng ký bản tin được lưu trong backup và bản đối chiếu riêng tư; chức năng và bảng bản tin đã loại khỏi DB đang dùng theo quyết định của chủ dự án.

## Thay đổi chính

- Tách chuyến và kho vị trí khỏi lịch sử vé. Hủy giữ chứng từ; đổi tạo vé mới nối vé trước, giữ mã/QR cũ trong lịch sử. Khứ hồi dùng chung hành khách cho hai chiều.
- Gộp lịch hẹn độc lập và gắn đơn, phân công qua ca làm; gộp phê duyệt vào đơn. Thay bảng khóa lịch bằng khóa giao dịch SQL Server.
- Bổ sung ràng buộc duy nhất cho một chỗ đang được giữ/xuất và một vé hiện hành trên mỗi hành khách/chiều; giữ khóa dòng và transaction cho cập nhật nhiều bước.
- Đồng bộ repository, Service, DTO/Controller, Thymeleaf, cấu hình SQL Server và script dữ liệu mẫu. Đặt vé mới yêu cầu Traveler/Agent; đơn khách vãng lai cũ vẫn tra cứu được.
- Giữ PRG 303 cho giữ chỗ/thanh toán và sửa hủy sang 303. QR cũ dạng nội dung được dựng ảnh qua thuộc tính tạm để không ghi đè dữ liệu lịch sử.
- Bỏ newsletter, bootstrap schema cũ và cấu hình PostgreSQL; tắt tự sửa schema khi khởi động. Cập nhật README, PRODUCT, GEMINI, AGENTS và tài liệu DB.

Chi tiết bảng và quan hệ: [DB10.md](../DB10.md).

## Kiểm chứng

- Backup `COPY_ONLY` có checksum, `RESTORE VERIFYONLY` đạt; phục hồi bản riêng và thử migration trước DB chính.
- **86/86 kiểm thử đạt, không bỏ qua ca nào**, gồm kiểm thử trên SQL Server: khứ hồi, giá/chọn chỗ, thanh toán, hủy/đổi, hết hạn, phân quyền/phê duyệt, lịch hẹn/ca làm; hai giao dịch cạnh tranh một chỗ; lỗi QR rollback toàn bộ thanh toán; giữ payload QR lịch sử.
- Kiểm tra Chromium trên DB riêng: Air/Train giữ chỗ → thanh toán thành công + QR; đổi và hủy giữ lịch sử; thanh toán thất bại trả chỗ; lịch hẹn độc lập/gắn đơn; thông báo nhân viên, báo cáo CSV, bốn vai trò và CSRF. Không có lỗi JavaScript.
- Trang công khai và quản trị được kiểm tra ở 1440/390 px; kiểm tra ngày một chiều/khứ hồi cho Air/Train, gồm định dạng và liên kết quay lại. Đã xem ảnh chụp vé và quản trị trên điện thoại.
- Sau migration, mở đủ **6 đơn cũ, hiển thị 5 QR**, kiểm tra tra cứu khách cũ và các trang quản trị trên DB chính. Chỉ đăng nhập và đọc giao diện, không tạo đơn thử trong DB chính. Đối chiếu dữ liệu lại sau bước này vẫn đạt.
- Gọi lại migration báo đã áp dụng; không chạy lại các phép chuyển dữ liệu. Kiểm tra 8 Controller không phụ thuộc trực tiếp repository/JDBC/JPA và `git diff --check` đạt.

Các server do phiên kiểm tra khởi chạy đã dừng; hai DB tạm `Db10Trial_2fbd3f7dab8b` và `Db10Tests_2fbd3f7dab8b` đã được dọn. Ứng dụng mặc định vẫn trỏ vào `DatVeDuLich`; dữ liệu thử không được đưa vào DB chính.

## Backup và bằng chứng lưu bền

Backup đã sao chép ra ngoài thư mục build, đối chiếu SHA256 trùng và chạy lại `RESTORE VERIFYONLY` thành công:

`D:\BT\Web-Du-Lich\backups\db10\2fbd3f7dab8b\DatVeDuLich_before_2fbd3f7dab8b.bak`

Cùng thư mục có manifest, baseline JSON riêng tư, kết quả đối chiếu trước/sau, số dòng, log build 86 tests và log trình duyệt. Thư mục `backups/` được Git bỏ qua, không công khai dữ liệu khách hàng. Đây là bản sao trước chuyển đổi, không bao gồm giao dịch phát sinh về sau. Quy trình phục hồi xem [DB10.md](../DB10.md).

## Phần chưa xác minh hoặc chưa hoàn thành theo PDF

Thanh toán vẫn là mô phỏng, chưa tích hợp Gateway API thật như trang 10–11 PDF. SMTP thật không được gửi thử trong phiên này; kiểm tra dùng mail giả lập và xác nhận qua mã hẹn/giao diện. Không triển khai hay kiểm tra môi trường hosting từ xa.

Giữ chính sách hủy đơn đã xác nhận của mã cũ; chưa tự quyết lại điểm diễn đạt khác nhau giữa các trang PDF. Các báo cáo Word và script sinh báo cáo cũ chưa được tái xuất theo schema mới. Vì vậy kết quả này xác nhận việc chuyển DB, bảo toàn dữ liệu và các luồng đã kiểm tra; không phải tuyên bố toàn dự án đã đạt đủ mọi tiêu chí PDF.

Biên bản này cập nhật các phát hiện DB, DTO, PRG, xác thực đặt mới và cấu hình SQL Server trong bản audit trước đó. Các giới hạn Gateway/SMTP và báo cáo Word vẫn còn như ghi trên.
