---
name: Golobe Travel Agency Design System
description: Modern Travel Agency Website UI based on the Figma Golobe Community Design Kit (Figma #1182308758714734501)
colors:
  primary-mint: "#8dd3bb"
  primary-mint-hover: "#7bc4ac"
  primary-mint-active: "#68b59d"
  primary-mint-light: "#e8f8f3"
  primary-mint-subtle: "#effaf6"
  dark-charcoal: "#112211"
  dark-charcoal-hover: "#1f381f"
  accent-coral: "#ff8682"
  accent-coral-hover: "#eb7470"
  accent-coral-light: "#fff0ef"
  train-amber: "#b45309"
  train-subtle: "#fffbeb"
  surface: "#ffffff"
  surface-subtle: "#fafafa"
  surface-alt: "#f5f7f9"
  text-primary: "#112211"
  text-secondary: "#495560"
  text-muted: "#79747e"
  border-subtle: "#e6e8ec"
  border-strong: "#d1d5db"
  border-focus: "#8dd3bb"
  success: "#059669"
  warning: "#f59e0b"
  danger: "#dc2626"
typography:
  display:
    fontFamily: "Montserrat, system-ui, sans-serif"
    fontSize: "2.75rem"
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: "-0.02em"
  heading:
    fontFamily: "Montserrat, system-ui, sans-serif"
    fontSize: "1.75rem"
    fontWeight: 700
    lineHeight: 1.25
    letterSpacing: "-0.01em"
  body:
    fontFamily: "Montserrat, system-ui, sans-serif"
    fontSize: "0.9375rem"
    fontWeight: 400
    lineHeight: 1.6
  mono:
    fontFamily: "JetBrains Mono, monospace"
    fontSize: "0.875rem"
    fontWeight: 600
rounded:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "24px"
  full: "9999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "16px"
  lg: "24px"
  xl: "36px"
  xxl: "48px"
components:
  button-primary:
    backgroundColor: "{colors.primary-mint}"
    textColor: "{colors.dark-charcoal}"
    rounded: "{rounded.sm}"
    padding: "12px 24px"
    fontWeight: 600
  button-cta:
    backgroundColor: "{colors.dark-charcoal}"
    textColor: "#ffffff"
    rounded: "{rounded.sm}"
    padding: "12px 24px"
    fontWeight: 600
---

# Golobe Travel Agency Design System

## Overview

Thiết kế giao diện được chuẩn hóa theo bộ UI Kit **Golobe - Travel Agency Website** (Figma Community File `1182308758714734501`), kết hợp giải pháp kiến trúc phục vụ 2 nhóm phương tiện trọng yếu: Vé Máy Bay và Vé Tàu Hỏa Bắc - Nam cùng Đăng ký Lịch Hẹn Tư Vấn.

Đặc trưng cốt lõi của Golobe:
- **Màu sắc thương hiệu đặc trưng (Signature Mint & Charcoal):** Sắc xanh bạc hà tươi mới (`#8DD3BB`) phối hợp cùng màu than đen sẫm cao cấp (`#112211`) và điểm nhấn hồng cam san hô (`#FF8682`).
- **Phông chữ hình học hiện đại (Geometric Montserrat):** Sử dụng `Montserrat` chuẩn quốc tế và hỗ trợ hoàn hảo tiếng Việt có dấu.
- **Khung tìm kiếm nổi trung tâm (Search Cockpit):** Khối tìm kiếm nổi trên nền hero với các tab Hàng không, Đường sắt và Tư vấn; các ô nhập liệu dạng viền mảnh tinh gọn (Outlined Input) kèm nút đảo chiều linh hoạt.
- **Khối quảng bá kép ("Fall into travel"):** Hai banner song song dành riêng cho Vé máy bay (Flights) và Vé tàu hỏa (Trains).
- **Thẻ kết quả vé chuẩn Boarding Pass:** Định dạng hiển thị chuyến bay/chuyến tàu dạng vé lên tàu/máy bay trực quan với logo hãng, thang thời gian tuyến đường, đánh giá sao và nút chọn vé mint green.
- **Hộp đăng ký nhận tin độc quyền (Golobe Newsletter):** Khối đăng ký nổi bật ngay trước chân trang.

## Colors & Design Tokens

- **Primary Mint (Thương hiệu chính):** `#8DD3BB` (Hover: `#7BC4AC`, Active: `#68B59D`, Subtle: `#EFFFA6` / `#E8F8F3`) - Nút bấm hành động chính, active indicator, huy hiệu nổi bật.
- **Dark Charcoal (Văn bản & Nút tối):** `#112211` - Tiêu đề chính, thanh điều hướng, nút nhấn mạnh tương phản cao.
- **Accent Coral / Salmon:** `#FF8682` (Hover: `#EB7470`, Light: `#FFF0EF`) - Huy hiệu ưu đãi, giảm giá, giá vé nổi bật, trái tim yêu thích.
- **Heritage Railway Accent:** `#B45309` (Subtle: `#FFFBEB`) - Nhận diện riêng cho phân hệ đường sắt.
- **Neutral Canvas:**
  - Nền trang (Canvas): `#FAFAFA`
  - Thẻ & Bề mặt (Surface): `#FFFFFF`
  - Bề mặt phụ (Surface Alt): `#F5F7F9`
  - Viền mảnh (Border subtle): `#E6E8EC`
  - Viền ô nhập liệu (Border input): `#D1D5DB` (Focus: `#8DD3BB`)
- **Typography Colors:**
  - Chữ chính: `#112211` (Độ tương phản cao)
  - Chữ phụ: `#495560`
  - Chữ mờ / Ghi chú: `#79747E`

## Typography

- **Phông chính:** `Montserrat` (400, 500, 600, 700)
- **Phông mã & số liệu:** `JetBrains Mono` (dành cho mã đơn vé, mã máy bay/tàu, đồng hồ đếm ngược, mã QR Code)
- **Quy tắc hiển thị số tiền:** Bật `font-variant-numeric: tabular-nums` cho toàn bộ giá vé và thời gian.

## Layout & Components

1. **Thanh điều hướng (Navbar):**
   - Trái: Nút liên kết trực tiếp "Vé Máy Bay" (Find Flight) và "Vé Tàu Hỏa" (Find Trains) với icon chuyên biệt.
   - Giữa: Biểu tượng logo Golobe Travel tinh gọn.
   - Phải: Nút Tra cứu đơn, Đăng nhập (Ghost button) và Đăng ký (Solid dark/mint button).

2. **Banner Hero & Khung tìm kiếm (Search Cockpit):**
   - Nền ảnh phong cảnh du lịch độ nét cao, phủ lớp gradient tối nhẹ.
   - Tiêu đề Golobe đặc trưng: "Helping Others Live & Travel" / "Khám Phá Mọi Hành Trình Cùng Golobe Travel".
   - Khung tìm kiếm bo góc `16px`, nổi nhẹ với bóng đổ phân lớp, chứa 2 tab chuyển đổi vé mượt mà và nút tìm kiếm màu bạc hà (`#8DD3BB`) kèm icon máy bay giấy.

3. **Lưới địa điểm thịnh hành ("Plan your perfect trip"):**
   - Hiển thị danh sách các thành phố du lịch hàng đầu Việt Nam (Hà Nội, Sài Gòn, Đà Nẵng, Nha Trang, Phú Quốc, Huế, Hải Phòng...).
   - Thẻ hình ảnh kết hợp tên chặng, phân loại phương tiện và mức giá khởi điểm.

4. **Khối quảng bá kép ("Fall into travel"):**
   - Banner 1 (Vé Máy Bay): Hình ảnh bến cảng hàng không, tiêu đề "Chuyến Bay", nút "Xem Chuyến Bay".
   - Banner 2 (Vé Tàu Hỏa): Hình ảnh tàu hỏa qua đèo Hải Vân, tiêu đề "Chuyến Tàu", nút "Xem Chuyến Tàu".

5. **Đánh giá từ khách hàng ("What people say about Golobe"):**
   - Khối thẻ nhận xét chân thực từ hành khách, chấm điểm 5 sao, ảnh đại diện và lộ trình đã đi.

6. **Khối nhận bản tin du lịch (Golobe Newsletter):**
   - Hộp nổi phía trên footer với tiêu đề "Subscribe Newsletter", mô tả khuyến mãi và ô nhập email.
