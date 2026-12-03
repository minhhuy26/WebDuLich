# Sửa bốn phần ưu tiên trong luồng đặt vé

Phạm vi được chủ dự án giao ngày 03/12/2026: tuổi theo Air/Train, trẻ không chiếm chỗ riêng, hành lý theo phương tiện và chống tạo đơn trùng. Thanh toán vẫn giả lập. Giữ Spring MVC, Service/Strategy, JPA/SQL Server và 10 bảng đã duyệt.

## Căn cứ và quy tắc áp dụng

Đối chiếu PDF Đề 5: sơ đồ bốn tầng trang 2; DTO, Service, Strategy và giao dịch trang 4, 7–10; giữ chỗ/PRG trang 8–9; thanh toán, trả chỗ và QR trang 10–11. Không sửa PDF, thêm phương tiện hay mở thêm nhánh chuyển trạng thái.

- Air: em bé từ 7 ngày đến dưới 2 tuổi đi cùng người từ đủ 18 tuổi, không có ghế riêng; tối đa một em bé đi chung mỗi người lớn. Trẻ em từ 2 đến dưới 12; từ 12 tuổi tính giá người lớn. Trẻ dưới 14 cần người từ đủ 18 tuổi trong đơn. Số giấy tờ bắt buộc từ 14 tuổi; trẻ nhỏ khai ngày sinh và mang giấy tờ hợp lệ khi đi. Không triển khai dịch vụ em bé mua ghế riêng hay trẻ đi một mình.
- Train: dưới 6 tuổi đi chung được miễn giá và phí; có thể chọn chỗ riêng theo giá trẻ em. Từ 6 đến dưới 10 giảm 25% giá cơ bản; từ 10 tuổi tính giá người lớn. Trẻ dưới 10 cần người từ đủ 18 tuổi. Luồng mô phỏng giới hạn tối đa hai trẻ đi chung mỗi người lớn. Sinh viên và người cao tuổi giữ quy tắc giảm giá hiện tại; phải có giấy tờ chứng minh phù hợp.
- Tuổi tính theo ngày khởi hành. Nếu loại hành khách thay đổi giữa hai chiều do sinh nhật, ứng dụng thông báo đặt từng chiều riêng; chưa hỗ trợ đổi loại/giá tự động giữa hai chiều. Điều này là giới hạn của mô hình đồ án, không phải khẳng định chính sách chung của hãng.
- Giữ mức giá mô phỏng hiện có: Air trẻ em 75%, em bé 10%; đây không phải bảng giá của Vietnam Airlines hay mọi hãng. Phí dịch vụ vẫn lấy từ `QuyTacGiaVe`. Chỉ áp dụng tính lại khi tạo/đổi vé; không viết lại vé cũ.
- Air mô phỏng chưa gồm ký gửi; gói mua thêm 20/30 kg, giá 200.000/350.000 đ, từng hành khách có chỗ, từng chặng. Trẻ đi chung không mua gói riêng. Train không bán các gói này, gửi hành lý riêng làm thủ tục tại ga. Gói/giá hành lý cũ giữ nguyên trên vé gốc.

Tham khảo mốc tuổi và trẻ đi chung: [Vietnam Airlines](https://www.vietnamairlines.com/vn/vi/travel-information/special-services/infants-children), [Đường sắt Việt Nam](https://giavere.dsvn.vn/dsvn/quydinh/dieukiensudunghethong). Website đồ án không kết nối hãng và không thu tiền thật.

## Dữ liệu và chống trùng

Schema `10.2` thêm các cột nullable, không thêm bảng:

- `DonDatCho.ma_yeu_cau`, `bam_yeu_cau`: UUID của lượt đặt và SHA-256 nội dung. Khóa transaction `sp_getapplock` theo tài khoản + UUID, kèm unique index. Cùng tài khoản/yêu cầu/nội dung trả lại đơn cũ, kể cả đơn đã hủy; cùng UUID nhưng nội dung khác bị từ chối. Lượt đặt mới cần mở form mới. Không lưu nội dung cá nhân vào tên khóa hoặc log digest.
- `Ve.ve_nguoi_di_kem_id`: liên kết vé trẻ đi chung với vé người lớn cùng chỗ/cùng chiều. Trẻ vẫn có bản ghi hành khách, giá chốt và mã vé/QR riêng sau thanh toán, nhưng không chiếm thêm vị trí. Unique index chỗ đang chiếm chỉ tính vé không đi chung. FK, kiểm tra không tự tham chiếu, kiểm tra người lớn/đơn/giới hạn ở Service bảo vệ dữ liệu.
- Vé cũ có liên kết người đi kèm `NULL`: không tự chuyển trẻ trong lịch sử thành đi chung, không sửa số ghế, giá, thông tin hành khách hay QR cũ. Đổi vé giữ nguyên chứng từ cũ bằng trạng thái `REPLACED`, liên kết vé mới theo người đi cùng; lịch sử hành lý giữ ở vé gốc.
- Tìm chuyến chỉ yêu cầu tối thiểu một chỗ còn bán vì chưa có ngày sinh tại bước tìm kiếm. Form và Service kiểm tra số chỗ riêng thực sự trước giữ chỗ; đủ số hành khách không đồng nghĩa cần cùng số ghế. Vẫn giới hạn 1–5 hành khách/đơn, PRG 303, phân quyền sở hữu và CSRF.

## Migration và phục hồi

Runner: `scripts/booking-flow-db.ps1`; migration: `src/main/resources/sql/migrations/V10_2__booking_party_and_request.sql`.

1. `Prepare`: backup COPY_ONLY/CHECKSUM, RESTORE VERIFYONLY, phục hồi DB trial riêng và lưu baseline tất cả giá trị/cột cũ. Không ghi đè đợt backup đã tồn tại.
2. `Trial`, `VerifyTrial`: thử migration transactional và đối chiếu từng cột cũ, kiểm tra đúng 10 bảng và DBCC CHECKCONSTRAINTS.
3. `CreateTests`: tạo DB `Db10Tests_*` riêng, nạp schema mới, không seed/reset DB chính.
4. Chạy kiểm thử đầy đủ và thử trình duyệt trên DB riêng. Lưu bằng chứng `trial-verified.txt` cạnh manifest.
5. Dừng web cũ. `MigrateLive` kiểm tra baseline DB chính chưa thay đổi, có backup và bằng chứng rồi mới chạy migration. `VerifyLive` đối chiếu lại dữ liệu cũ. Khởi động bản mới.

Backup/manifest/baseline riêng tư ở `backups/booking-flow-10.2/`, ngoài `target/` và được Git bỏ qua. Nếu cần phục hồi, dừng ứng dụng và sao lưu mọi dữ liệu phát sinh mới trước; phục hồi `.bak` theo manifest và chạy đúng bản ứng dụng cũ. Không tự reset hay phục hồi đè DB.

## Bằng chứng kiểm tra

- Build tách khỏi output IDE: **122/122 kiểm thử đạt, không bỏ qua**, gồm SQL Server thực trên DB `Db10Tests_70ab1e56612f`. Kiểm tra hai yêu cầu đồng thời cùng UUID chỉ tạo một đơn/một chỗ; hai yêu cầu khác cạnh tranh một vị trí; UUID cũ kèm nội dung khác bị chặn; trẻ đi chung, trẻ tàu mua chỗ riêng, tuổi 6/10/12/60 và tối thiểu 7 ngày; rollback khi lỗi QR; thanh toán lặp, thất bại, hết hạn; hủy và đổi giữ lịch sử.
- Chromium trên DB kiểm thử: Air người lớn + em bé + gói 20 kg báo/ghi nhận 1.970.000 đ, thanh toán mô phỏng xuất hai QR với một chỗ riêng; Train người lớn + trẻ dưới 6 đi chung báo/ghi nhận 590.000 đ, chọn mua chỗ riêng thay đổi báo giá, không chọn trùng ghế, thất bại hủy/trả chỗ; không có lỗi JavaScript trong các bước đã xem. Đã xem ảnh bố cục form.
- Bản phục hồi: mở đủ **7 đơn cũ, 6 QR**; quản trị đọc được lịch sử. Sau migration thử và sau migration chính, đối chiếu chính xác mọi giá trị/cột cũ trong cả 10 bảng, DBCC CHECKCONSTRAINTS đạt. Không tạo đơn kiểm thử trong DB chính.
- Đã cập nhật DB chính sang `10.2` sau khi dừng đúng web cũ; không chạy reset/seed trên DB chính. Backup kiểm chứng: `backups/booking-flow-10.2/DatVeDuLich_before_70ab1e56612f.bak`. Manifest và baseline nằm cùng thư mục. Log build: `target/booking-flow-clean-build.log`; bằng chứng trial được lưu cạnh manifest.
- SHA-256 PDF gốc vẫn `D02C1F8B5C89F39E18D397DA034DF1A0995EB7BE11BE5BED07A6E545CA3BCD61`. `git diff --check` đạt trước cập nhật.
- Sau khởi động bản mới trên 8080: trang chủ, danh mục Air/Train, đăng nhập và chính sách trả HTTP 200; kiểm tra JavaScript mới đã được phục vụ. Đối chiếu DB chính lần nữa vẫn đạt. Đã dừng hai server kiểm tra 8096/8097; DB thử giữ riêng để có thể kiểm tra lại, không phục vụ web chính.

Kiểm thử thanh toán dùng giả lập, SMTP thật không gửi thử. Chưa kiểm tra đầy đủ mọi thiết bị/kích thước màn hình. Không đánh giá tuân thủ toàn bộ các phần ngoài bốn thay đổi được giao. Giới hạn sinh nhật giữa hai chiều và dịch vụ đặc biệt nêu ở phần quy tắc vẫn áp dụng.
