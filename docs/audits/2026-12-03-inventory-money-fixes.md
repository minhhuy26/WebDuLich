# Sửa lọc kho Air/Train và hiển thị tiền — 03/12/2026

## Yêu cầu và phạm vi

Theo yêu cầu chủ dự án: sửa F08/F09 đã xác nhận ở lần rà soát cuối, bám PDF và AGENTS.md, giữ thiết kế 10 bảng và dữ liệu hiện có. Đối chiếu quản lý kho/phân quyền (PDF trang 3), giá và giữ chỗ (trang 5, 9), thanh toán/QR (trang 10–11). Giữ thanh toán giả lập theo quyết định đã ghi trong AGENTS.md.

Không thay schema, migration, trạng thái nghiệp vụ, công thức tính giá hay chính sách hủy/đổi. PDF gốc được giữ nguyên.

## F08 — Đã sửa

Trước đây `/admin/tickets?type=AIR` hoặc `TRAIN` đồng thời ép trạng thái AVAILABLE, làm ẩn chỗ HELD/ISSUED. Repository hiện truy vấn kho theo phương tiện, không giới hạn trạng thái; service dùng chung truy vấn cho chế độ tất cả và từng loại. Danh sách chuyến để quản lý giờ cũng nhận đầy đủ tập kho.

Danh mục khách hàng vẫn chỉ bán chỗ khả dụng. Không mở bán chỗ đang giữ/đã xuất vé. Kiểm thử SQL Server cho từng phương tiện tạo ba trạng thái và một phương tiện đối chứng, kiểm tra chính xác ID, trạng thái, loại và danh sách chuyến.

## F09 — Đã sửa

Giữ số lẻ vì form và DB hiện có đã cho phép; không sửa hoặc làm tròn dữ liệu cũ. `MoneyFormatter` dùng `BigDecimal` và định dạng `vi-VN`, giữ đủ phần lẻ có nghĩa: `1620000.25` thành `1.620.000,25`, số nguyên thành `1.620.000`. Không chuyển qua `double`; mỗi lần gọi có formatter riêng.

Áp dụng cho danh mục, kho quản trị, chọn chuyến về, chi tiết đơn/thanh toán, đơn của tôi, danh sách đơn quản trị, doanh thu, báo giá đổi vé, chính sách và email giữ chỗ. Dữ liệu giá thô và công thức Strategy giữ nguyên.

## Kiểm tra mã nguồn và SQL Server riêng

- Trước sửa: hai ca lọc kho Air/Train và một ca giá lẻ thất bại đúng lỗi đã báo.
- Sau sửa: Maven `package` thành công; **98/98 kiểm thử đạt, 0 lỗi, 0 bỏ qua**, có kiểm thử tích hợp SQL Server trên DB riêng. Bao gồm hồi quy đặt/đổi vé, phụ phí chỗ, thanh toán hết hạn/thất bại, rollback, tranh chấp chỗ, khứ hồi, lịch hẹn, phân quyền và PRG.
- Bổ sung kiểm thử formatter cho số nguyên, số lẻ, số âm, số rất lớn, null và hậu tố tiền; email dùng JavaMailSender giả để xác minh không mất phần lẻ.
- Kiểm tra tám Controller không phụ thuộc trực tiếp repository/JDBC/JPA; `git diff --check` đạt.

## Kiểm tra trình duyệt trên DB riêng

- Giữ chỗ, thanh toán giả lập thành công/thất bại, QR, đổi/hủy Air/Train; lịch sử vé được giữ, thất bại trả chỗ. Đổi Air chọn chỗ giữ phụ phí 45.000đ, vé sau đổi đúng 765.000đ.
- Đổi phí Air 240.000đ cho giá 1.740.000đ thống nhất ở danh mục và kho; phục hồi cấu hình sau phép thử.
- Phí Air `120000.25`, Train `10000.25`: kiểm tra giá thô/báo giá JavaScript, danh mục, thanh toán, giá vé đã lưu, QR, báo giá và xác nhận đổi vé, đơn của tôi, danh sách đơn, dashboard và chính sách. Giá nhìn thấy giữ `,25`; giá sau đổi bằng đúng báo giá. Phụ phí riêng của ghế Air 12C vẫn được tính riêng.
- Với cả Air/Train, ID trong kho lọc loại khớp chính xác các ID cùng loại ở chế độ tất cả; đủ AVAILABLE/HELD/ISSUED. Lần chạy đạt có 15 vị trí Air và 14 Train, gồm dữ liệu thử từ các ca trước đó; không phải số dòng DB chính.
- Luồng lịch hẹn độc lập/gắn đơn, thông báo nhân viên, CSV, bốn vai trò và CSRF đạt. Ngày một chiều/khứ hồi, màn hình 1440/390 px đạt; đã xem ảnh tiền lẻ Air/Train, không tràn ngang, không lỗi JavaScript.

## Bảo toàn DB chính và giới hạn

Đối chiếu SQL trực tiếp xác nhận đúng 10 bảng nghiệp vụ, giữ nguyên 4 tài khoản, 6 đơn, 7 giao dịch, 45 vị trí, 5 vé lịch sử (danh tính, hành khách, tiền, mã vé/QR, chuyến) và 2 lịch hẹn so với baseline. Bản tin cũ vẫn nằm trong backup/baseline đã lưu, không thêm lại vào DB đang chạy.

Trình duyệt DB chính mở đủ 6 đơn gốc, 5 QR, tra cứu khách cũ và các trang quản trị; đối chiếu baseline sau phép thử vẫn đạt. Không có FK/CHECK bị tắt/không tin cậy; `DBCC CHECKCONSTRAINTS` không có vi phạm.

Kiểm tra DB chính chỉ đọc; không seed, mua vé thử, sửa phí hoặc chạy migration trên DB chính. SMTP thật, gateway thật, hosting từ xa và tải lớn không thuộc lượt xác minh này; không tuyên bố đã kiểm tra chúng.

Đã dừng hai máy chủ kiểm tra do lượt sửa tạo, dọn đúng DB thử riêng `Db10Tests_2fbd3f7dab8b`; không còn máy chủ kiểm tra nghe cổng 8097. DB chính và backup được giữ nguyên.

## Bằng chứng

Log build 98 kiểm thử, phép thử trước sửa, trình duyệt, ảnh, kiểm tra dữ liệu và PDF SHA256 được lưu nội bộ tại `backups/audits/2026-12-03-inventory-money-fixes/`. Script hồi quy bổ sung: `verify/inventory-money.cjs`; script này yêu cầu `DB10_ISOLATED_TESTS=true` và chỉ chạy khi ứng dụng trỏ tới DB thử riêng. Không dùng cờ môi trường này để bảo vệ một ứng dụng trỏ nhầm DB thật.
