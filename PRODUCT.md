# Product

## Phạm vi

TobiGo là ứng dụng đồ án quản lý đặt vé máy bay và tàu hỏa theo PDF Đề 5, `AGENTS.md` và thiết kế [10 bảng](docs/DB10.md) đã được chủ dự án chấp thuận. Giữ Spring Boot MVC, Thymeleaf, Spring Security, JPA/Hibernate và SQL Server.

## Người dùng và chức năng

- Traveler và Agent tìm chuyến, chọn chỗ, đặt một chiều/khứ hồi, thanh toán, nhận vé QR, xem đơn của mình và đặt lịch tư vấn.
- Operator xử lý đơn, kho chỗ/chuyến, lịch hẹn và ca làm. Admin có thêm quản lý tài khoản, quy tắc và báo cáo theo phân quyền hiện hành.
- Khách chưa đăng nhập có thể xem danh mục, đăng ký tài khoản và đặt lịch hẹn. Đặt vé mới yêu cầu đăng nhập; giữ khả năng tra cứu đơn khách cũ bằng mã đơn và điện thoại.

Kho chỗ tách khỏi lịch sử bán. Hủy/đổi không xóa chứng từ cũ. Giá và liên hệ trên chứng từ là dữ liệu tại thời điểm nghiệp vụ. Hệ thống kiểm tra giá, giới hạn, chỗ và ca tư vấn trong Service; ghi nhiều bước bằng transaction, trả HTTP 303 theo PRG.

## Giới hạn hiện tại

Thanh toán hiện là mô phỏng đồ án. Email cần cấu hình SMTP. Không có đồng bộ tồn kho hãng vận tải, newsletter, SMS, tích điểm hoặc cam kết tư vấn 24/7. Thông số phí/giữ chỗ là cấu hình triển khai hiện có, không phải con số do PDF bắt buộc.

## Giao diện

Tiếng Việt, dùng được trên máy tính và điện thoại; thể hiện rõ tuyến, thời gian, số chỗ và giá trước khi giữ chỗ, trạng thái đơn, lịch hẹn và kết quả vé điện tử. Không quảng bá các khả năng chưa triển khai.
