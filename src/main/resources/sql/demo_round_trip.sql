-- Bổ sung lịch khứ hồi cho buổi báo cáo. Có thể chạy lại mà không đặt lại kho vé.
USE DatVeDuLich;
SET XACT_ABORT ON;
BEGIN TRANSACTION;

DECLARE @today datetime2 = CONVERT(date, GETDATE());

WITH trips AS (
    SELECT * FROM (VALUES
        ('AIR', 'VN320', N'Vietnam Airlines', N'Hà Nội (HAN)', N'TP. Hồ Chí Minh (SGN)', 2, 9, 2, 'ECONOMY', 1500000, 120000),
        ('AIR', 'VN321', N'Vietnam Airlines', N'TP. Hồ Chí Minh (SGN)', N'Hà Nội (HAN)', 5, 16, 2, 'ECONOMY', 1450000, 120000),
        ('TRAIN', 'SE7', N'Tàu Thống Nhất SE7', N'Ga Hà Nội', N'Ga Đà Nẵng', 2, 8, 16, 'SOFT_SEAT', 580000, 10000),
        ('TRAIN', 'SE8', N'Tàu Thống Nhất SE8', N'Ga Đà Nẵng', N'Ga Hà Nội', 5, 14, 16, 'SOFT_SEAT', 560000, 10000)
    ) AS t(kind, code, vehicle, origin, destination, days_ahead, hour_of_day, duration, fare_class, base, fee)
), inventory AS (
    SELECT trips.*, DATEADD(hour, hour_of_day, DATEADD(day, days_ahead, @today)) AS departure,
           CASE WHEN kind = 'AIR' THEN CONCAT('12', CHAR(64 + n)) ELSE CONCAT(N'Toa 2 - Ghế ', n) END AS seat
    FROM trips CROSS JOIN (VALUES (1), (2), (3), (4), (5)) AS seats(n)
)
INSERT dbo.Ve (loai_phuong_tien, so_hieu_chuyen, ten_phuong_tien, tuyen_duong, diem_di, diem_den,
               gio_di, gio_den, so_ghe, hang_ve, loai_khach, gia_goc, phi_dich_vu, phu_phi, gia_cuoi, trang_thai)
SELECT kind, code, vehicle, CONCAT(origin, N' ➔ ', destination), origin, destination,
       departure, DATEADD(hour, duration, departure), seat, fare_class, 'ADULT', base, fee, 0, base + fee, 'AVAILABLE'
FROM inventory i
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.Ve v WITH (UPDLOCK, HOLDLOCK)
    WHERE v.loai_phuong_tien = i.kind AND v.so_hieu_chuyen = i.code AND v.gio_di = i.departure AND v.so_ghe = i.seat
);
COMMIT;
