# Kiểm tra cuối theo PDF và AGENTS.md — 03/12/2026

> Cập nhật sau kiểm tra: F08 và F09 đã được sửa và xác minh trong [biên bản sửa lọc kho và hiển thị tiền](2026-12-03-inventory-money-fixes.md). Nội dung bên dưới giữ làm bằng chứng tình trạng trước khi sửa.

## Kết luận

**Các lỗi đổi vé, giá kho và thanh toán hết hạn vừa sửa không tái diễn trong lần kiểm tra này.** DB chính qua đối chiếu dữ liệu và ràng buộc. Tuy nhiên, chưa chốt toàn dự án hoàn toàn hết lỗi: kiểm tra bổ sung xác nhận **một lỗi lọc kho mức vừa** và **một điểm định dạng tiền mức nhẹ** còn cần xử lý/thống nhất.

Phạm vi theo AGENTS.md: Air/Train, 10 bảng, thanh toán **giả lập theo quyết định của chủ dự án**. PDF trang 10 có bước Gateway API; lựa chọn mô phỏng đã được ghi thành quyết định triển khai, không tính lại việc thiếu gateway thật như một lỗi mới. PDF gốc giữ nguyên SHA256 `D02C1F8B5C89F39E18D397DA034DF1A0995EB7BE11BE5BED07A6E545CA3BCD61`.

Lượt này chỉ kiểm tra và thêm biên bản/bằng chứng, không sửa mã ứng dụng hoặc dữ liệu/schema DB chính. Mọi thao tác ghi phục vụ kiểm thử được tách sang DB riêng.

## Điểm còn lại

### F08 — VỪA — Lọc kho theo phương tiện làm ẩn chỗ đã giữ hoặc đã bán

**Căn cứ liên quan:** PDF trang 3 về quản lý kho/chỗ ngồi của nhân viên; AGENTS yêu cầu giữ đủ quản lý kho, trạng thái và lịch trình Air/Train.

**Đã tái hiện trên trình duyệt:** trang `/admin/tickets` có một dòng Air đã xuất vé do phép thử tạo. Chuyển sang `/admin/tickets?type=AIR` thì chính dòng đó biến mất. Các nút giao diện là “Tất Cả” và bộ lọc phương tiện, không thông báo chỉ hiển thị chỗ AVAILABLE.

**Nguyên nhân:** [TicketOperationsService.java:41](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/TicketOperationsService.java:41) gọi `findByTransportTypeAndStatus(type, AVAILABLE)` khi có loại phương tiện; khi không lọc lại gọi `findAll()`. Như vậy thay bộ lọc loại đồng thời làm thay đổi tập trạng thái, gây thiếu dữ liệu trên màn hình. Cả Air và Train dùng nhánh này; phép thử cụ thể xác nhận trên Air.

**Ảnh hưởng:** nhân viên không nhìn thấy đầy đủ các chỗ cùng phương tiện khi đã giữ/xuất; phần danh sách chuyến để điều chỉnh giờ cũng được lập từ tập kết quả bị lọc. Dữ liệu vẫn còn trong DB và còn thấy ở chế độ Tất Cả, không phải mất dữ liệu hay bán trùng chỗ.

**Hướng sửa:** lọc theo loại phương tiện và giữ nguyên các trạng thái; nếu cần chỉ xem chỗ trống, thêm bộ lọc trạng thái riêng với nhãn rõ ràng. Bổ sung ca kiểm tra một chỗ AVAILABLE, một HELD và một ISSUED trong mỗi phương tiện.

### F09 — NHẸ — Phí cho nhập số lẻ nhưng giá danh mục/kho hiển thị làm tròn

**Căn cứ liên quan:** tính nhất quán giá khi tra cứu/giữ chỗ và quản lý quy tắc, PDF trang 5, 9–10. PDF không quy định phải hỗ trợ phần lẻ của đồng; đây là điểm cần thống nhất giữa đầu vào, lưu trữ và hiển thị, không phải một chức năng mới phải thêm.

**Đã tái hiện bằng thao tác hợp lệ trên DB riêng:** lưu phí Air `120000.25` được chấp nhận và hiển thị lại đúng giá trị ở form quy tắc. Giá thô của VN320 trên danh mục là `1620000.25`, nhưng giá nhìn thấy là `1.620.000`; bảng kho hiện `1,620,000 đ`.

**Vị trí:** [fare_rules.html:24](D:/BT/Web-Du-Lich/src/main/resources/templates/admin/fare_rules.html:24) cho bước `0.01`; [ticket_search.html:343](D:/BT/Web-Du-Lich/src/main/resources/templates/catalog/ticket_search.html:343) dùng `formatInteger`; [manage_tickets.html:187](D:/BT/Web-Du-Lich/src/main/resources/templates/admin/manage_tickets.html:187) định dạng 0 chữ số thập phân.

**Ảnh hưởng:** giá nhìn thấy có thể khác giá trị đang được tính khi phí chứa phần lẻ. Không tái hiện lỗi mất phụ phí hoặc sai tổng đã lưu của F01; các giá nguyên VND đã kiểm tra vẫn khớp.

**Hướng xử lý:** chốt chỉ nhận số nguyên VND và kiểm tra tại UI/Service, hoặc giữ số lẻ và hiển thị nhất quán đủ độ chính xác. Không tự sửa hay làm tròn dữ liệu cũ trong lượt audit.

## DB và dữ liệu hiện có

| Kiểm tra trực tiếp trên DatVeDuLich | Kết quả |
| --- | --- |
| Số bảng nghiệp vụ | **10**, đúng danh sách được duyệt. `sysdiagrams` là bảng công cụ SQL Server. |
| FK/CHECK bị tắt hoặc không được tin cậy | **0**. |
| `DBCC CHECKCONSTRAINTS` | **0** vi phạm. |
| Chỗ bị hai vé HELD/ISSUED chiếm đồng thời | **0**. |
| Đơn CONFIRMED có tổng tiền lệch tổng vé ISSUED | **0**. |
| Chỉ mục duy nhất đã đọc cho chuyến/chỗ/hành khách/vé/lịch hẹn | **13**, gồm chỉ mục có điều kiện cho chỗ đang chiếm và hành khách/chiều hiện hành. |
| Dữ liệu gốc đối chiếu lại | Giữ nguyên **4 tài khoản, 6 đơn, 7 giao dịch, 45 vị trí, 5 vé lịch sử, 2 lịch hẹn** và các giá trị đã chuyển đổi. |

Tách chuyến/chỗ khỏi lịch sử vé, dùng chung hành khách cho khứ hồi, gộp phê duyệt vào đơn và thống nhất lịch hẹn vẫn đúng phương án. Không có thêm bảng bản tin/khóa lịch/phê duyệt riêng. Các bản chụp giá/liên hệ phục vụ lịch sử đã được giải thích trong DB10.md; không đánh đồng chúng với việc lặp lại dữ liệu dùng chung không cần thiết.

Đã kiểm tra chỉ đọc trên DB chính: mở đủ **6 đơn cũ**, hiển thị **5 QR**, truy cập đơn khách cũ và các trang quản trị. Không mua vé thử, không chỉnh phí, không seed hoặc migration trên DB chính. Đối chiếu lại cuối lượt vẫn giữ dữ liệu.

## Các luồng vừa sửa

| Luồng | Kết quả lần kiểm tra cuối |
| --- | --- |
| Đổi vé chọn chỗ có phụ phí | Air/Train qua kiểm thử SQL; trình duyệt xác nhận Air giữ đủ **45.000đ**, vé sau đổi đúng **765.000đ**, khớp báo giá. |
| Air tự phân chỗ | Không tự thu phụ phí chọn chỗ của vị trí mới; giá báo và giá lưu khớp. |
| Giá kho sau đổi quy tắc | Phí Air 240.000đ cho giá **1.740.000đ** ở cả kho và danh mục trên DB riêng. Điểm số lẻ được tách thành F09. |
| Thanh toán hết hạn | Commit CANCELLED, trả chỗ, một giao dịch FAILED, không QR; gửi lại không tạo thêm giao dịch. |
| Thanh toán thành công/thất bại | Trạng thái, QR và trả chỗ đúng các ca mô phỏng; không lấy số tiền tùy ý từ client làm tiền thu. |
| Lịch sử đổi/hủy | Giữ vé/QR cũ; vé thay thế liên kết vé trước; chỗ cũ được giải phóng. |
| An toàn giao dịch | Hai giao dịch tranh chấp cùng chỗ chỉ một bên giữ được; lỗi phát QR rollback thanh toán. |

## Rà soát phần còn lại

- Maven **package thành công**, chạy lại **88/88 kiểm thử đạt, 0 bỏ qua**, gồm SQL Server riêng. Hai kiểm tra UI bổ sung ngoài bộ 88 xác nhận F08 và F09; việc bộ 88 xanh không chứng minh hai nhánh này đã được bao phủ.
- Chromium kiểm tra giữ chỗ, thanh toán, QR, đổi/hủy Air/Train, lịch hẹn độc lập/gắn đơn, thông báo nhân viên, CSV, bốn vai trò và CSRF; không có lỗi JavaScript trong bộ luồng. Kiểm tra 1440/390 px và ngày một chiều/khứ hồi đạt.
- Stack hiện hành vẫn là Spring Boot MVC, Thymeleaf, Spring Security, JPA/Hibernate, HikariCP và SQL Server; các profile hosting không còn đổi sang PostgreSQL. Hosting thực tế chưa được chạy thử.
- Tám Controller không phụ thuộc trực tiếp repository/JDBC/JPA; các luồng cốt lõi nhận DTO. Ba Service cốt lõi giữ `@Transactional(rollbackFor = Exception.class)`. Điều kiện nhận đặt/hạn mức/cấu hình phí được chuyển qua Strategy.
- Đặt mới yêu cầu Traveler/Agent; kiểm tra chủ đơn, CSRF, quyền quản trị và báo cáo vẫn có. Tra cứu khách cũ là phần tương thích dữ liệu đã giữ, không mở lại đặt mới không đăng nhập.
- Giao diện hiện hành không còn nội dung tích điểm/dặm thưởng, SSL 256-bit hoặc kết nối trực tiếp hãng đã bị loại. Không tính Bus/Boat, newsletter hay SMS là chức năng còn thiếu.
- Báo cáo hiện hành và ERD là HTML/PDF mười bảng, có chỉ dẫn tạo lại. Word/nguồn sinh cũ đã lưu lịch sử; kiểm tra lại **18 SHA256** không thay đổi. Không coi nội dung cũ trong archive là đặc tả bản đang chạy.
- `git diff --check` đạt; PDF nguồn có dấu kiểm toàn vẹn đúng bản đã lưu.

## Quyết định và phần chưa xác minh

1. Thanh toán mô phỏng là lựa chọn đã được chủ dự án chốt và ghi trong AGENTS.md, thay cho bước Gateway API thật của PDF trang 10. Không tuyên bố đã tích hợp gateway.
2. Chính sách hủy sau xác nhận vẫn giữ như bản trước. PDF trang 5 và trang 7 có cách mô tả vòng đời khác nhau; cần thống nhất cách hiểu với giảng viên trước khi thay đổi chính sách. Không tự kết luận phải bỏ hủy vé đã trả tiền.
3. SMTP thật, hosting từ xa, kiểm thử tải lớn và mọi tổ hợp tranh chấp chưa được xác minh. Mã hẹn trên UI và thông báo nhân viên đã kiểm tra, phù hợp nhánh xác nhận email/mã hẹn ở trang 11.

Không phát hiện thêm lỗi nghiêm trọng gây mất/trùng dữ liệu hoặc tái diễn lỗi giá/đổi vé/hết hạn trong phạm vi kiểm tra. Cần xử lý F08 và thống nhất F09 trước khi chốt hồ sơ vận hành; chưa sửa hai điểm này trong lượt kiểm tra.

## Bằng chứng

Log build 88 tests, kiểm tra trình duyệt, JSON hai nhánh bổ sung, kết quả SQL/ràng buộc và đối chiếu dữ liệu lưu tại:

`D:\BT\Web-Du-Lich\backups\audits\2026-12-03-final-compliance\`

Bản tạm nằm ở `target/final-audit`. Server/DB riêng được tạo cho kiểm tra đã được dọn, DB chính và backup dữ liệu được giữ nguyên.
