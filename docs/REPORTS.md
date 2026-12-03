# Báo cáo hiện hành và tài liệu lịch sử

Báo cáo chuẩn của bản đang chạy: [HTML](reports/DB10_Report.html) và [PDF](reports/DB10_Report.pdf). Nội dung gồm đủ 10 bảng, khóa/quan hệ, ERD, bản chụp lịch sử, transaction, Strategy, đặt/đổi/hủy, thanh toán giả lập và phạm vi kiểm chứng. Giữ nguyên PDF đề bài trong `requirements/`.

Tạo lại báo cáo từ mã nguồn:

```powershell
python scripts/generate_db10_report.py
```

Trình sinh dùng Python chuẩn để tạo HTML; xuất PDF cần Node.js và Playwright (cùng thư viện dùng trong các script kiểm tra trình duyệt). Dùng `--html-only` nếu chỉ cần HTML. Trình sinh cũ ở thư mục gốc và `docs/` đã chuyển sang gọi trình sinh chuẩn này, không tạo lại mô hình cũ.

Năm file Word mô tả bốn bảng và nguồn sinh báo cáo cũ đã chuyển nguyên vẹn vào [kho lịch sử](archive/pre-db10/README.md). `manifest.json` tại đó ghi đường dẫn cũ, đường dẫn lưu và SHA256. Các tài liệu này chỉ để đối chiếu lịch sử; báo cáo mới không ghi đè nội dung cũ.

Chỉ bản HTML/PDF nêu trên là hồ sơ mô tả ứng dụng DB10 hiện hành. Các DOCX còn lại trong dự án là tài liệu tham khảo/đầu vào, không tự được xem là báo cáo DB10.

Quyết định thanh toán ngày 03/12/2026: chủ dự án chọn **giả lập**. Báo cáo mô tả rõ lựa chọn này đối với bước Gateway API của đề, không quảng bá kết nối gateway hay thu tiền thật. Kết quả kiểm tra sau sửa mã nằm ở [biên bản sửa lỗi](audits/2026-12-03-post-db-fixes.md).
