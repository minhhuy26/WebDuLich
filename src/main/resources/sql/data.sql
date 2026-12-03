-- Optional demo accounts for a NEW EMPTY database only. Never resets existing users.
IF NOT EXISTS(SELECT 1 FROM dbo.NguoiDung)
BEGIN
SET IDENTITY_INSERT dbo.NguoiDung ON;
INSERT INTO dbo.NguoiDung (id, ten_dang_nhap, mat_khau, ho_ten, email, so_dien_thoai, vai_tro, trang_thai, ngay_tao)
VALUES
(1, 'admin', '$2a$10$6cmGlTKrQWyzEGgNky/4VeTzJwXNapAHF4zUgYVlrW4XgUiSsutRy', N'Quản Trị Viên Hệ Thống', 'admin@dulich.vn', '0901000001', 'ROLE_ADMIN', 1, GETDATE()),
(2, 'operator_mai', '$2a$10$UZHylGdYv7oQf0XvjHV/8eZxQ8UZPU4AwgOTmND0TCm72kNq0Eu42', N'Nguyễn Thị Mai (Điều hành vé)', 'mai.operator@dulich.vn', '0902000002', 'ROLE_OPERATOR', 1, GETDATE()),
(3, 'agent_saigontour', '$2a$10$Xe0a/RzLD.Lujld9jwFYOeZLV4H6pX9pP42sV/.WYt4ykc.XXBzz.', N'Đại Lý Du Lịch Sài Gòn', 'contact@saigontour.vn', '0903000003', 'ROLE_AGENT', 1, GETDATE()),
(4, 'traveler_an', '$2a$10$13iuAPqzfVKeyXbSlJgewOMkUO21XbxDtRp1u2SX7zFeC9tJEcXhm', N'Trần Văn An (Du khách)', 'an.tran@gmail.com', '0912345678', 'ROLE_TRAVELER', 1, GETDATE());
SET IDENTITY_INSERT dbo.NguoiDung OFF;
END;
-- Add sample inventory separately with demo_round_trip.sql.
