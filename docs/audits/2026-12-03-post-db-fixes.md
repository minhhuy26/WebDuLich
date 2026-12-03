# Kết quả sửa lỗi sau DB10 — 03/12/2026

Đã sửa các lỗi đổi vé, giá kho, thanh toán hết hạn, tập trung Strategy và đồng bộ nội dung/tài liệu. Giữ nguyên schema **10 bảng**, không chạy migration hoặc seed trên DB chính. Thanh toán tiếp tục **giả lập theo lựa chọn trực tiếp của chủ dự án** trong lượt này; quyết định đã ghi trong AGENTS.md và tài liệu triển khai. PDF nguồn không đổi.

## Đối chiếu từng phát hiện

| Mã audit | Kết quả |
| --- | --- |
| F01 | Đã sửa: vé thay thế được tính từ `TripSeat` mới, ghi đủ giá cơ bản, phí dịch vụ, phụ phí và hành lý. Ca trình duyệt đổi vé Air có phụ phí 45.000đ lưu/hiển thị đúng **765.000đ**, khớp báo giá. Ca SQL kiểm tra cả Air và Train; giữ mã/QR vé cũ và liên kết vé trước. Air phân chỗ tự động tiếp tục không thu phí chọn chỗ. |
| F02 | Chủ dự án chọn **thanh toán giả lập**, không tích hợp gateway trong đợt này. Không coi đây là triển khai Payment Gateway API thật. Các yêu cầu trạng thái, transaction, chống lặp, trả chỗ và QR vẫn được giữ và kiểm tra. |
| F03 | Đã sửa: Service lập giá kho quản trị qua Strategy và quy tắc đang lưu, truyền map giá cho giao diện. Loại getter giá/phí mặc định khỏi TripSeat để tránh dùng lại sai nguồn. Đổi phí Air lên 240.000đ trên DB riêng cho giá **1.740.000đ** ở cả kho và danh mục; giá lịch sử không bị viết lại. |
| F04 | Đã sửa: nhánh hết hạn hủy đơn/trả chỗ và trả kết quả FAILED trong cùng transaction có commit, không ném lỗi làm rollback chính thao tác hủy. Gửi lại yêu cầu trả cùng giao dịch thất bại, không tạo thêm dòng hay QR. Tác vụ quét vẫn là cơ chế dọn bổ sung. |
| F05 | Đã sửa: giờ nhận đặt, kiểm tra hạn mức, phạm vi cần đếm chỗ và chuẩn hóa cấu hình nằm trong Strategy. Train giữ ngưỡng 30 phút; Air giữ hạn mức mở bán hiện có. Service/FareAvailability điều phối theo interface chung; query đếm chỗ nhận loại phương tiện, không tự quyết chính sách Air. Khung tính phí hủy đặc thù được Strategy truyền vào thuật toán chung. Không đổi các tỷ lệ/hạn mức trong DB chính. |
| F06 | Đã bỏ tích điểm/voucher, tự điền CCCD không có triển khai, cam kết Gmail tức thì, kết nối trực tiếp hãng và SSL 256-bit chưa kiểm chứng. Nội dung thay bằng chức năng đang có và ghi rõ không thu tiền thật. |
| F07 | Đã tạo [báo cáo hiện hành HTML/PDF](../REPORTS.md), gồm đủ mười bảng, ERD, ràng buộc, bản chụp lịch sử, luồng và giới hạn. Năm Word bốn bảng cùng nguồn sinh cũ được lưu nguyên vẹn trong `docs/archive/pre-db10`; 18 file được kiểm tra SHA256 trước/sau. Tám entry point sinh báo cáo cũ hiện gọi trình sinh DB10; đã chạy thử cả tám. Không ghi đè nội dung Word lịch sử. |

## Kiểm thử

- Đã thêm điều kiện hồi quy trước khi sửa: bốn lượt kiểm tra thất bại đúng ở phụ phí Air, phụ phí Train, giá quản trị và trạng thái đơn hết hạn.
- Bản cuối chạy **88/88 kiểm thử đạt, 0 lỗi, 0 bỏ qua**, gồm SQL Server thật trên DB riêng. Hai ca mới là Controller hết hạn/chống lặp và ca commit hết hạn qua nhiều transaction; các ca đổi vé và quy tắc giá hiện có được mở rộng để kiểm tra phụ phí/giá lưu.
- Ca đổi vé kiểm tra đủ phụ phí, tổng vé, tổng đơn, chỗ được trả, QR mới, QR cũ và liên kết vé trước. Ca thanh toán hết hạn kiểm tra CANCELLED, chỗ AVAILABLE, lịch sử vé CANCELLED, một giao dịch FAILED và không xuất QR. Ca lỗi QR vẫn rollback toàn bộ thanh toán; hai giao dịch tranh chấp một chỗ vẫn chỉ có một bên giữ được.
- Chromium kiểm tra giữ chỗ, thanh toán thành công/thất bại, đổi/hủy, QR và lịch sử cho Air/Train. Giá báo chặng mới khớp giá trị vé sau đổi; xác nhận riêng trường hợp Air **765.000đ** có phụ phí **45.000đ**. Các nhánh Air tự phân chỗ và Train chọn chỗ đều được chạy.
- Kiểm tra thay phí rồi xem kho/danh mục; lịch hẹn độc lập/gắn đơn, thông báo nhân viên, CSV, bốn vai trò và CSRF. Các trang công khai và quản trị ở 1440/390 px không tràn trang; không có lỗi JavaScript trong bộ luồng. Kiểm tra ngày một chiều/khứ hồi Air/Train đạt.
- Tám Controller không phụ thuộc trực tiếp repository/JDBC/JPA; Maven package và `git diff --check` đạt. PDF báo cáo mới được render và xem đủ **4 trang**. PDF đề bài giữ nguyên SHA256.

## Giữ dữ liệu và thiết kế

DB chính `DatVeDuLich` vẫn đúng 10 bảng nghiệp vụ, cộng bảng công cụ `sysdiagrams`. Sau sửa, đã mở đủ 6 đơn cũ, hiển thị 5 QR, kiểm tra trang quản trị và truy cập đơn khách cũ bằng thao tác chỉ đọc, không tạo đơn thử trong DB chính.

Đối chiếu lại giữ nguyên: **4 tài khoản, 6 đơn, 7 giao dịch, 45 vị trí, 5 vé lịch sử và 2 lịch hẹn**, cùng các giá trị danh tính, giá tiền, mã vé/QR và dữ liệu liên quan đã chuyển từ nguồn. Không tự sửa các giao dịch cũ hoặc tính lại giá đã bán. Chính sách hủy sau xác nhận giữ như bản trước, không tự quyết lại điểm diễn đạt khác nhau trong PDF.

Server và DB riêng dùng cho kiểm thử đã được dọn khi bàn giao. Backup trước migration vẫn ở `backups/db10/2fbd3f7dab8b/`. Log hồi quy, bản build, trình duyệt và kiểm tra dữ liệu được lưu bền tại `backups/audits/2026-12-03-post-db-fixes/`, ngoài thư mục build và được Git bỏ qua.

## Tài liệu hiện hành và giới hạn

Xem [REPORTS.md](../REPORTS.md) để mở báo cáo hoặc tạo lại bằng `python scripts/generate_db10_report.py`. HTML/PDF là hồ sơ DB10 hiện hành; các Word cũ được giữ để đối chiếu lịch sử. Báo cáo và entry point cũ không còn được dùng để sinh lại mô hình bốn bảng.

Thanh toán chỉ là giả lập theo quyết định mới của chủ dự án. SMTP thật, hosting từ xa và tải lớn chưa được thử trong lượt này. Kết quả xác nhận các luồng đã kiểm tra và phạm vi đã chốt, không phải cam kết đạt mọi tiêu chí của PDF ở mọi môi trường.
