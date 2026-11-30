# Kiểm tra web đồ án trên localhost

Ngày 30/11/2026

**Các luồng demo đã kiểm tra hoạt động trên bản mới.** Trang chạy tại [localhost:8080](http://localhost:8080). Phạm vi kiểm tra gồm máy bay, tàu hỏa, thanh toán mô phỏng, tư vấn và quản trị.

## Lỗi đã sửa

| Tình huống | Kết quả sau khi sửa |
| --- | --- |
| Chuyến được khôi phục về giờ khởi hành sớm hơn lúc giữ chỗ | Đơn dùng hạn sớm nhất giữa thời gian giữ chỗ và giờ khởi hành. Thanh toán ngừng khi chuyến đã đi và tác vụ hết hạn trả lại ghế. |
| Đổi chiều đi sang chuyến dùng tên hiển thị khác của cùng sân bay | Web đối chiếu mã sân bay khi xác định chiều đi và chiều về, giữ đúng hai chặng sau khi đổi. |
| Hủy một đơn thanh toán mô phỏng qua chuyển khoản | Bản ghi hoàn tiền dùng phương thức thanh toán ban đầu và được đánh dấu mô phỏng. |
| Chuyến bay hết hạn mức mở bán sớm hoặc tàu còn dưới 30 phút | Chuyến được lọc khỏi kết quả đặt vé. Biểu mẫu mở từ liên kết đã lưu cũng khóa nút xác nhận khi chuyến hết điều kiện. |
| Trang chính sách ghi mức phí cũ hoặc mô tả vé em bé trên tàu khác biểu mẫu | Mức phí công khai lấy từ quy tắc đang áp dụng. Trang chính sách và biểu mẫu tàu cùng mô tả vé trẻ em có ghế riêng. |
| Liên kết đặt vé thiếu mã hoặc có mã sai định dạng | Web trả HTTP 400 và hướng dẫn quay lại. |

## Kiểm tra đã chạy

- Maven chạy 51 ca trên SQL Server dùng riêng cho kiểm thử và đóng gói thành công. Các ca hồi quy bao gồm giữ chỗ, hết hạn, đổi vé, hoàn tiền, hạn mức bán vé, phân quyền và xuất báo cáo. [Nhật ký Maven](../target/100x-local-qa-verified.log)
- Chromium chạy kiểm tra tìm vé và ngày khứ hồi ở khung 1440 px và 390 px cho cả hai phương tiện. Luồng trình duyệt cũng kiểm tra đổi vé, đặt lịch khi nhân viên có ca làm, báo hết lịch, tải CSV doanh thu và vận hành.
- Sau khi khởi động lại bản trên cổng 8080, trình duyệt mở hai đơn cũ trên màn hình máy tính và điện thoại rồi đối chiếu ảnh QR đang hiển thị với ảnh cấp sau khi đổi vé. [Đơn VN321](http://localhost:8080/reservations/RES-202611-1BA6E7) · [Đơn SE8](http://localhost:8080/reservations/RES-202611-99AD3F)
- Hai lượt rà mã nguồn độc lập phát hiện các lỗi về giờ khởi hành, đổi chặng, hoàn tiền và tính khả dụng của vé. Lượt sau xác nhận các bản sửa chính và phát hiện trường hợp còn lại với liên kết đã lưu. Trường hợp đó đã được bổ sung vào bài kiểm thử và sửa trước khi đóng gói bản cuối.

## Ảnh từ trình duyệt

[Bảng tổng hợp ảnh](audit-shots/contact-sheet.png)

- [Danh mục tàu hỏa trên điện thoại](audit-shots/dates/train-results-390.png)
- [Chọn chiều về trên điện thoại](audit-shots/return/train-390.png)
- [Xác nhận phí đổi vé](audit-shots/xac-nhan-doi-ve.png)
- [Vé mới DEMO-VN321 có QR](audit-shots/DEMO-VN321.png)
- [Vé mới DEMO-SE8 có QR](audit-shots/DEMO-SE8.png)
- [Quản lý đơn và báo cáo](audit-shots/admin-reservations.png)

Kiểm tra tập trung vào các luồng demo với dữ liệu mẫu. Các ca đã chạy không bao quát mọi điều kiện tải đồng thời.

## Sổ kiểm tra 100x

Mười hai mục đã đăng ký trong sổ kiểm tra đều qua các ca mẫu. Lệnh đóng toàn bộ dự án vẫn báo các tệp chưa có quy tắc kiểm tra và thiếu ma trận ảnh có chữ ký của 100x. Kết quả trong báo cáo này áp dụng cho bản demo và các ca đã chạy. [Nhật ký các mục kiểm tra](../target/100x-qa-ledger-offline.log)
