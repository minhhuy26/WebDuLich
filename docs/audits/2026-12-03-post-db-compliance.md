# Đối chiếu toàn dự án sau chuyển DB — 03/12/2026

> Trạng thái sau lượt sửa tiếp theo: xem [biên bản sửa lỗi](2026-12-03-post-db-fixes.md). Nội dung bên dưới là bằng chứng tại thời điểm audit, không phải danh sách lỗi còn mở của bản đã sửa. Chủ dự án sau đó chọn tiếp tục thanh toán giả lập; báo cáo Word và nguồn sinh trước DB10 đã chuyển vào kho lịch sử.

## Kết luận

**Chưa thể kết luận dự án đã đáp ứng đầy đủ PDF và AGENTS.md.** Schema 10 bảng, dữ liệu hiện có và các luồng thông thường qua kiểm tra; còn **7 nhóm vấn đề**, gồm một lỗi mất phụ phí khi đổi vé, một yêu cầu gateway chưa triển khai và năm nhóm sai lệch cần xử lý bên dưới.

Lượt này chỉ kiểm tra: không sửa mã ứng dụng, không sửa schema hoặc dữ liệu DB chính. Các phép thử có ghi dữ liệu được thực hiện trong DB `Db10Tests_2fbd3f7dab8b` riêng. Báo cáo này bổ sung các phát hiện sau migration, đặc biệt các nhánh chưa được 86 kiểm thử hiện có bao phủ.

## Căn cứ và phạm vi

- PDF Đề 5 đã lưu trong `docs/requirements`, 11 trang; đã đọc phần chữ, xem rubric, sơ đồ kiến trúc trang 2 và workflow trang 8–11.
- SHA256 PDF vẫn là `D02C1F8B5C89F39E18D397DA034DF1A0995EB7BE11BE5BED07A6E545CA3BCD61`.
- AGENTS.md: Air và Train là hai phương tiện đã chọn; thiết kế 10 bảng đã được chủ dự án duyệt; loại bản tin/tích điểm/SMS và các cam kết ngoài phạm vi; giữ kiến trúc, giao dịch, Strategy, PRG và phân quyền.
- Đã rà các luồng Controller/Service/Repository/Entity, schema và migration, cấu hình Spring/Security/hosting, giao diện, script kiểm tra và tài liệu bàn giao. Không xem việc test xanh hoặc audit cũ là bằng chứng tự động đạt toàn bộ đề.

## Các điểm còn thiếu hoặc lệch

### F01 — CAO — Đổi vé làm mất phụ phí ghế trong vé và tổng đơn

**Căn cứ:** tính nhất quán tiền/vé/giao dịch ở PDF trang 6–7, 10–11; AGENTS yêu cầu giữ đủ hủy/đổi và an toàn giao dịch, đồng bộ mã nguồn với schema mới.

**Tái hiện trên SQL Server riêng:** đặt và thanh toán vé 620.000đ; đổi sang chuyến có giá cơ bản 600.000đ, phí dịch vụ 120.000đ, phụ phí ghế 45.000đ, khách có chọn ghế cụ thể. Báo giá chặng mới đúng là **765.000đ**, phí đổi 62.000đ và thu thêm **207.000đ**. Sau đổi, SQL ghi:

```text
Ve.phu_phi     = 0
Ve.gia_cuoi    = 720000
DonDatCho.tong_tien = 720000
```

**Nguyên nhân:** [ReservationServiceImpl.java:462](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:462) khởi tạo Ticket mới và chỉ chép giá cơ bản từ vị trí mới. Sau đó [applyFare:313](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:313) báo giá từ Ticket này khi phụ phí của nó vẫn bằng 0; bước lập báo giá trước đó lại dùng TripSeat có phụ phí thật.

**Ảnh hưởng:** dữ liệu vé/tổng đơn không khớp báo giá và điều chỉnh thanh toán; các phép hoàn/hủy hoặc thống kê dùng giá đã lưu có thể sai theo. Áp dụng cho chỗ có phụ phí được chọn cụ thể; phép thử xác nhận trên Air. Luồng Train cũng dùng đoạn lập vé mới này.

**Hướng sửa:** lập giá vé mới từ vị trí mới bằng cùng dữ liệu đã dùng để xác nhận báo giá; ghi đủ các thành phần tiền, thêm kiểm thử đổi vé có phụ phí. Đây là lỗi còn sót ở lượt đồng bộ DB trước, chưa được sửa trong lượt audit.

### F02 — CAO — Chưa triển khai bước gọi Payment Gateway API của PDF

**Căn cứ:** PDF trang 10, Workflow 3 bước (3); trang 11 mô tả xử lý kết quả, giao dịch và xuất vé.

[PaymentServiceImpl.java:44](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/PaymentServiceImpl.java:44) chọn SUCCESS/FAILED từ `simulateFailure` do form gửi. Mã tham chiếu là `SIM-...`; chưa có nhánh gateway thực tế, callback/IPN được xác thực hoặc đối soát với nhà cung cấp.

Các nhánh mô phỏng đang có trạng thái, transaction, idempotency và QR; chúng phục vụ demo nhưng chưa thực hiện bước gateway trong PDF. Các nhãn VNPAY/ATM/Visa trên giao diện không chứng minh đã tích hợp những dịch vụ đó.

**Hướng sửa:** tích hợp gateway/sandbox có xác thực kết quả và đối soát, kiểm thử callback sai chữ ký, sai số tiền, gửi lại và đến muộn. Không coi việc đổi nhãn nút là hoàn thành yêu cầu này.

### F03 — VỪA — Giá trong kho quản trị không theo quy tắc phí đang lưu

**Căn cứ:** PDF trang 3, 5, 7, 9–10 về quản lý kho và quy tắc giá Air/Train.

[TripSeat.java:93](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/entity/TripSeat.java:93) tính phí bằng `FarePolicy.defaults(...)`. [manage_tickets.html:187](D:/BT/Web-Du-Lich/src/main/resources/templates/admin/manage_tickets.html:187) hiển thị `t.finalPrice`, nên bỏ qua phí được nhân viên sửa trong `QuyTacGiaVe`.

**Đã xác nhận:** khi phí Air đổi từ 120.000đ lên 240.000đ, chuyến VN320 vẫn hiện **1.620.000đ** trong kho quản trị, trong khi danh mục khách báo đúng **1.740.000đ**. Phép thử Service với giá cơ bản 500.000đ cũng cho 620.000đ ở thuộc tính hiển thị và 740.000đ ở Strategy.

**Hướng sửa:** dùng giá từ Strategy/quy tắc hiện hành khi lập model kho quản trị. Giá lịch sử trên vé đã bán tiếp tục được giữ nguyên.

### F04 — VỪA — Thanh toán đơn hết hạn chưa tự hủy/trả chỗ ngay trong nhánh xử lý

**Căn cứ:** PDF trang 10–11, nhánh thanh toán thất bại hoặc hết hạn → CANCELLED → trả ghế.

[requirePayableHold:290](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:290) ném BusinessException khi đã hết hạn. Cả giao dịch thanh toán rollback; đơn và vé chưa được chuyển sang trạng thái hủy trong lời gọi đó.

**Đã tái hiện:** sau POST xử lý thanh toán tương đương tại Service, đơn hết hạn vẫn `CREATED`, vé vẫn `HELD`. Khi chạy tác vụ giải phóng hết hạn mới thành `CANCELLED`. Tác vụ hiện chạy theo chu kỳ **60 giây** tại [ReservationServiceImpl.java:580](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:580).

Không có chuyện đơn hết hạn được thanh toán thành công trong phép thử. Điểm lệch là việc hủy/trả chỗ phụ thuộc lượt quét tiếp theo, thay vì hoàn tất trong nhánh hết hạn của workflow thanh toán.

**Hướng sửa:** thiết kế kết quả hết hạn có commit hủy/trả chỗ; tránh cập nhật rồi ném lỗi khiến chính thay đổi đó bị rollback. Giữ tác vụ định kỳ làm cơ chế dọn bổ sung.

### F05 — VỪA — Quy tắc phương tiện còn phân tán ngoài Strategy

**Căn cứ:** PDF trang 5, 7–10; AGENTS yêu cầu nghiệp vụ riêng Air/Train qua interface Strategy chung, hạn chế phân nhánh rải rác.

Đã có hai Strategy và factory, nhưng các quyết định nghiệp vụ còn ở:

- [ReservationServiceImpl.java:139](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:139): kiểm tra đặt trước 30 phút cho chiều về Train.
- [ReservationServiceImpl.java:190](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/impl/ReservationServiceImpl.java:190): riêng Air mới kiểm tra hạn mức mở bán sớm.
- [FareAvailability.java:31](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/FareAvailability.java:31): nhiều nhánh riêng Air để xét hạn mức khi tìm chuyến.
- [TicketOperationsService.java:130](D:/BT/Web-Du-Lich/src/main/java/com/dulich/ticketmanagement/service/TicketOperationsService.java:130): chuẩn hóa cấu hình theo Air/Train bằng biểu thức điều kiện riêng.

Đây là phần kiến trúc còn chưa tập trung đúng quy tắc đã đặt ra, dù các ca hiện có chạy được. **Hướng sửa:** đưa điều kiện thời gian, hạn mức và chuẩn hóa cấu hình vào các hành vi Strategy; Service giữ vai trò điều phối/transaction và dùng hành vi chung.

### F06 — VỪA — Giao diện còn quảng bá chức năng ngoài phạm vi hoặc chưa có bằng chứng

**Căn cứ:** quyết định tinh gọn trong AGENTS; rubric giao diện trang 1 và chức năng đã chọn.

- [login.html:49](D:/BT/Web-Du-Lich/src/main/resources/templates/auth/login.html:49) và [register.html:49](D:/BT/Web-Du-Lich/src/main/resources/templates/auth/register.html:49) vẫn quảng bá tích điểm đổi voucher/coupon. Không có nghiệp vụ tích điểm tương ứng; chủ dự án đã yêu cầu bỏ phần ngoài đề. Đã thấy nội dung này trên trang đăng nhập đang chạy.
- [footer.html:24](D:/BT/Web-Du-Lich/src/main/resources/templates/fragments/footer.html:24) ghi kết nối trực tiếp hàng không/đường sắt; mã ứng dụng hiện quản lý kho nội bộ, chưa có tích hợp kho hãng được kiểm chứng.
- [login.html:96](D:/BT/Web-Du-Lich/src/main/resources/templates/auth/login.html:96) và [footer.html:151](D:/BT/Web-Du-Lich/src/main/resources/templates/fragments/footer.html:151) ghi SSL 256-bit; phiên kiểm tra chạy HTTP localhost, cấu hình SSL/hosting thật chưa được xác minh.

**Hướng sửa:** bỏ nội dung tích điểm và điều chỉnh các tuyên bố theo khả năng thực tế. Không bổ sung hệ thống hội viên/SMS chỉ để khớp lời quảng bá cũ.

### F07 — VỪA — Báo cáo Word và trình sinh báo cáo còn mô hình DB cũ

**Căn cứ:** AGENTS áp dụng cho tài liệu/báo cáo; thiết kế 10 bảng đã chốt và yêu cầu đối chiếu SQL Server/ORM trong rubric.

Quét phần chữ của **11 DOCX ở thư mục gốc**, có **5 tài liệu ghi rõ mô hình 4 bảng**; chưa phải các báo cáo đã được tái xuất theo schema hiện hành. Các trình sinh vẫn có nội dung cũ, ví dụ:

- [create_full_project_report.py:403](D:/BT/Web-Du-Lich/create_full_project_report.py:403) mô tả SQL Server lưu bốn bảng cốt lõi; phần mô hình/ERD ở dòng 492 trở đi vẫn theo mô hình cũ.
- [build_comprehensive_final_report.py:169](D:/BT/Web-Du-Lich/build_comprehensive_final_report.py:169) còn mô tả tích hợp tư vấn vào đơn trong mô hình bốn bảng.
- Tài liệu `Bao_Cao_Thiet_Ke_CSDL_Va_Thiet_Ke_Cac_Lop_Dich_Vu_Web_Du_Lich_Final.docx` cũng có mô tả mô hình bốn bảng.

README và DB10.md đã ghi đây là tài liệu lịch sử, giúp tránh nhầm trong vận hành; khi dùng làm hồ sơ nộp thầy, nội dung/ERD vẫn cần cập nhật. Không suy ra mọi DOCX đều sai chỉ vì không có tên bảng mới.

**Hướng sửa:** chọn báo cáo chuẩn để cập nhật ERD, bảng/khóa/quan hệ, luồng và ảnh DB; đồng bộ trình sinh báo cáo để lần chạy sau không sinh lại nội dung cũ. Giữ phụ bản lịch sử có nhãn rõ ràng.

## Phần đã qua kiểm tra

| Hạng mục | Kết quả hiện tại |
| --- | --- |
| Phạm vi và stack | Air/Train; Spring Boot MVC, Security, JPA/Hibernate, HikariCP, SQL Server và Thymeleaf. Cấu hình Render đã chuyển sang SQL Server. |
| Schema | Đúng 10 bảng nghiệp vụ; `sysdiagrams` là bảng công cụ SQL Server. Không còn bảng bản tin/khóa lịch/phê duyệt riêng trong DB chính. |
| Toàn vẹn SQL | Không có FK/CHECK bị tắt hoặc không được tin cậy; `DBCC CHECKCONSTRAINTS` không báo vi phạm. |
| Dữ liệu cũ | 4 tài khoản, 6 đơn, 7 giao dịch, 45 chỗ, 5 vé lịch sử, 2 lịch hẹn được đối chiếu lại và giữ nguyên. Không có lệch tổng đơn so với tổng vé ISSUED của các đơn CONFIRMED hiện có. |
| Phân tầng | Kiểm tra 8 Controller không phụ thuộc trực tiếp repository/JDBC/JPA; các form cốt lõi dùng DTO. Điểm chưa tập trung Strategy được ghi riêng ở F05. |
| Giao dịch | Ba Service cốt lõi có rollbackFor; ca tranh chấp cùng chỗ, ràng buộc chỗ đang chiếm và rollback khi lỗi QR đạt. |
| Luồng thường | Đặt/giữ chỗ, thanh toán mô phỏng thành công/thất bại, QR, hủy, đổi không phụ phí, lịch hẹn độc lập/gắn đơn, thông báo nhân viên, CSV và bốn vai trò chạy được trên DB riêng. |
| PRG và quyền | Booking/payment/cancel trả 303; CSRF và kiểm soát truy cập theo vai trò/đơn được kiểm tra. Đơn khách cũ vẫn tra cứu được; đặt mới yêu cầu Traveler/Agent. |
| Giao diện/ngày | Kiểm tra 1440/390 px, ngày một chiều/khứ hồi Air/Train, không có lỗi JavaScript ở bộ luồng trình duyệt. |
| Kiểm thử sẵn có | Chạy lại **86/86 đạt, 0 bỏ qua** trên SQL Server riêng. Các phép thử chẩn đoán bổ sung xác nhận F01, F03 và F04; chúng chưa phải ca hồi quy được thêm vào bộ 86. |

Đã phân biệt chỉ số dashboard “Giá trị đơn đã xuất vé” với tiền thu/hoàn trong CSV; không đánh dấu việc hai giá trị khác nhau sau hủy là lỗi doanh thu chỉ dựa vào tên biến `totalRevenue`.

## Điểm chưa chốt hoặc chưa kiểm chứng

- Trang 5 mô tả vòng đời có xác nhận rồi hủy, còn trang 7 mô tả các nhánh CREATED → CONFIRMED/CANCELLED. Mã hiện tại vẫn cho hủy đơn đã xác nhận theo quy tắc phí cũ. Đây là điểm nguồn cần thống nhất trước khi sửa chính sách; chưa kết luận tự động rằng phải bỏ tính năng hủy vé đã thanh toán.
- Workflow lịch hẹn trang 11 cho xác nhận bằng email/mã hẹn trên UI. Mã xác nhận và thông báo nhân viên đã kiểm tra; SMTP thật chưa gửi thử. Thiếu phép thử SMTP không đồng nghĩa thiếu toàn bộ workflow lịch hẹn.
- Chưa kiểm thử cổng thanh toán bên ngoài hoặc hosting từ xa; chưa đo tải lớn hay chứng minh mọi tổ hợp tranh chấp. Gateway đang thiếu được ghi ở F02.
- Bus/Boat không nằm trong phạm vi đã chọn. Newsletter, SMS và tích điểm không phải chức năng cần bổ sung để đạt đề.

## Bằng chứng và trạng thái bàn giao

Log kiểm thử, phép thử tái hiện bằng Service thật + SQL Server, kết quả trình duyệt, kiểm tra giá quản trị và quét Word được lưu tại:

`D:\BT\Web-Du-Lich\backups\audits\2026-12-03-post-db\`

Thư mục này được Git bỏ qua. Bản tạm nằm trong `target/post-db-audit`. Server và DB kiểm thử riêng đã được dọn sau kiểm tra; DB chính chỉ được đọc/kiểm tra, không ghi đơn thử. Dữ liệu DB chính được đối chiếu lại cuối lượt.

Ưu tiên xử lý lỗi F01 trước, sau đó F03/F04; hoàn thiện gateway để đáp ứng luồng PDF, tập trung Strategy và đồng bộ giao diện/tài liệu. Chưa sửa các phát hiện này trong lượt kiểm tra.
