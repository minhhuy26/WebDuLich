# Tài liệu chuẩn của dự án

Được chủ dự án chỉ định ngày **03/12/2026** làm căn cứ bắt buộc cho mọi chỉnh sửa, nâng cấp. Quy tắc áp dụng toàn dự án nằm ở [AGENTS.md](../../AGENTS.md).

**Phạm vi đã xác nhận cùng ngày:** 2/4 phương tiện là **máy bay (Air) và tàu hỏa (Train)** đang triển khai. Áp dụng đầy đủ yêu cầu liên quan của PDF cho hai phương tiện này. Bus và Boat/Ship trong mô tả tổng quát của PDF nằm ngoài phạm vi đã chọn; không tự mở rộng sang chúng và không cần hỏi lại về lựa chọn hai phương tiện.

**Yêu cầu tinh gọn đã xác nhận:** loại các chức năng không cần thiết ngoài PDF khỏi thiết kế đích, gồm đăng ký nhận bản tin/`DangKyBanTin`. Không lấy việc chức năng đã tồn tại làm lý do bắt buộc giữ. Các bảng hỗ trợ vẫn được đề xuất nếu cần cho luồng hoặc ràng buộc của PDF và phải giải thích được lý do tồn tại. Việc ghi nhận phạm vi đích không đồng nghĩa mã nguồn và CSDL hiện tại đã được chuyển đổi; phương án thiết kế đang được trình bày trước khi sửa.

## Nguồn và tính toàn vẹn

- Bản gốc lưu trong dự án: [DE.5 GUIDE QL DAT VE DU LICH (1).pdf](<DE.5 GUIDE QL DAT VE DU LICH (1).pdf>).
- Nguồn được người dùng cung cấp: `C:\Users\Admin\Downloads\DE.5 GUIDE QL DAT VE DU LICH (1).pdf`.
- Số trang: **11**. Kích thước: **594091 byte**.
- SHA-256 của cả bản nguồn và bản lưu: `D02C1F8B5C89F39E18D397DA034DF1A0995EB7BE11BE5BED07A6E545CA3BCD61`.
- [DE_5_GUIDE_EXTRACTED.txt](DE_5_GUIDE_EXTRACTED.txt) là văn bản trích xuất UTF-8 theo trang để tìm kiếm. Sơ đồ ảnh ở trang 2 và bố cục bảng phải xem trong PDF; văn bản trích xuất không đủ để tái hiện chúng.

Giữ nguyên PDF, kể cả các chỗ không nhất quán. Tài liệu tóm tắt và mã hiện tại không thay thế nguồn này. Chỉ cập nhật nguồn chuẩn khi có yêu cầu rõ ràng của chủ dự án.

## Tra cứu theo trang

| Trang | Nội dung |
| --- | --- |
| 1 | Đề bài, công nghệ bắt buộc, rubric 100 điểm và các chú thích gốc |
| 2 | Sơ đồ kiến trúc bốn tầng, mô tả Presentation và Controller |
| 3-6 | Vai trò, chức năng, Controller/Service, Strategy, dữ liệu và giao dịch |
| 6-7 | PRG HTTP 303, RBAC, Strategy, State Machine, ACID |
| 7-8 | Tương tác giữa các tầng, DTO và trách nhiệm Controller |
| 8-9 | Luồng đặt chỗ và chuyển sang bước thanh toán |
| 9-10 | Thẩm định nghiệp vụ Air, Train, Bus, Boat/Ship |
| 10-11 | Thanh toán, vòng đời, hoàn ghế, E-Ticket/QR |
| 11 | Đặt hẹn, kiểm tra lịch/khả dụng, thông báo xác nhận |

## Các điểm cần giữ rõ khi áp dụng

Lựa chọn 2/4 phương tiện đã được chủ dự án xác nhận là Air và Train, như ghi ở đầu tài liệu. Các điểm còn cần đối chiếu trong PDF là một số cụm về đăng kiểm/nhà ở không khớp chủ đề và cách diễn đạt khác nhau giữa phần vòng đời khái quát với luồng chi tiết. Các điểm còn lại này đã được ghi trong AGENTS.md để không tự suy diễn khi sửa; nếu thay đổi phụ thuộc vào cách hiểu chưa được xác nhận thì cần quyết định của chủ dự án trước khi thực hiện phần đó.

Phạm vi lần lưu này: lưu nguyên bản, trích xuất phục vụ tra cứu, thiết lập quy tắc bắt buộc. Chưa thực hiện đánh giá mức tuân thủ của toàn bộ mã nguồn.
