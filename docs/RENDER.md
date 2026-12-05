# Bản demo TobiGo trên Render

Ngày 04/12/2026, chủ dự án xác nhận Render là môi trường demo bổ sung và dùng PostgreSQL qua profile render. Bản nộp Đề 5 vẫn chạy SQL Server theo [quy trình DB10](DB10.md). Cả hai môi trường dùng thanh toán mô phỏng.

## Sao lưu và thử migration

Bản PostgreSQL cũ lưu dữ liệu trong schema public. Migration tạo schema `tobigo` 10.3 và sao chép dữ liệu đã chuyển đổi sang schema mới trong một giao dịch. Với `tobigo` 10.2, script bổ sung liên kết người đi kèm trong bảng hành khách hiện có. Các bảng cũ, gồm cả bảng bản tin, vẫn nằm trong `public`. Ứng dụng chỉ dùng `tobigo` và kiểm tra phiên bản khi khởi động. Nếu migration đã thành công, chạy lại script giữ nguyên dữ liệu.

1. Dùng pg_dump để xuất toàn bộ PostgreSQL cũ thành bản sao lưu định dạng custom. Dùng kết nối ngoài của PostgreSQL và cung cấp thông tin xác thực bằng phương thức của psql hoặc pg_dump. Lưu file sao lưu ngoài Git. [Hướng dẫn sao lưu của Render](https://render.com/docs/postgresql-backups)
2. Phục hồi file bằng pg_restore vào một database thử riêng. Chạy lệnh dưới đây từ thư mục gốc dự án với $trialDb là kết nối đến bản phục hồi. Lệnh cũng dùng được cho database mới rỗng.
3. Kiểm tra số lượng tài khoản, đơn, giao dịch, chỗ và lịch hẹn. Mở vài đơn cũ để đối chiếu ID, giá, trạng thái, mã vé và QR. Nếu script dừng do dữ liệu mâu thuẫn, kiểm tra bản phục hồi trước khi tiếp tục.
4. Tạm dừng ghi trên bản cũ, sao lưu lần cuối và chạy cùng script trên PostgreSQL của Render. Deploy khi migration đã hoàn tất. Giữ schema public và các bản sao lưu để đối chiếu. Nếu đã có giao dịch mới trong tobigo, sao lưu cả giao dịch đó trước khi đổi lại bản ứng dụng.

```powershell
psql --dbname $trialDb --file src/main/resources/sql/postgres/migrate.psql
```

## Cấu hình dịch vụ web

| Biến | Giá trị |
| --- | --- |
| SPRING_PROFILES_ACTIVE | render |
| SPRING_DATASOURCE_URL | URL JDBC PostgreSQL của database đã chạy migration, dạng jdbc:postgresql://HOST:5432/DATABASE |
| SPRING_DATASOURCE_USERNAME | Tài khoản PostgreSQL của dịch vụ |
| SPRING_DATASOURCE_PASSWORD | Mật khẩu PostgreSQL của dịch vụ |

Các biến TOBIGO_JDBC_URL, TOBIGO_DB_USER và TOBIGO_DB_PASSWORD tiếp tục dùng được khi không đặt biến SPRING tương ứng. Giữ các thông tin xác thực trong Render Environment. Dùng kết nối có xác thực TLS khi đi qua mạng công khai.

Để bổ sung lịch demo, chạy `psql --dbname $trialDb --file src/main/resources/sql/postgres/demo_round_trip.psql` trên bản phục hồi trước. Lịch kéo dài 30 ngày từ 14/12/2026 hoặc ngày chạy ở Việt Nam nếu muộn hơn. Script tạo 42 chiều tuyến giữa 7 sân bay và 30 chiều tuyến giữa 6 ga. Mỗi chiều có hai chuyến bay hoặc một chuyến tàu mỗi ngày. VN320-40, VN321-40, SE7-60 và SE8-60 giữ lịch và sơ đồ chỗ mẫu. Kho chỗ chỉ được thêm cho những chuyến mới tạo. Chạy lại để bổ sung ngày mới khi cần.

Sau deploy, mở trang chủ, tìm chuyến Air và Train và kiểm tra một đơn cũ. Thử đặt vé, thanh toán mô phỏng và đặt lịch bằng dữ liệu thử. Danh mục giữ lịch chạy cũ đã có trong PostgreSQL. Chuyến đã khởi hành vẫn xuất hiện trong lịch sử theo trạng thái cũ.
