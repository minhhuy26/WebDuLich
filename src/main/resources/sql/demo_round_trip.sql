-- Optional non-destructive inventory for a demo database; no existing records are deleted.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @today DATE = CONVERT(DATE, SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time');
DECLARE @firstDay DATETIME2 = CASE WHEN @today < '20261214' THEN CONVERT(DATE, '20261214') ELSE @today END;
DECLARE @routes TABLE(kind VARCHAR(20),code VARCHAR(50),vehicle NVARCHAR(100),origin NVARCHAR(100),destination NVARCHAR(100),hour_of_day INT,duration INT,fare_class VARCHAR(50),base DECIMAL(18,2));
INSERT @routes VALUES
('AIR','VN320',N'Vietnam Airlines',N'Hà Nội (HAN)',N'TP. Hồ Chí Minh (SGN)',9,2,'ECONOMY',1500000),
('AIR','VN321',N'Vietnam Airlines',N'TP. Hồ Chí Minh (SGN)',N'Hà Nội (HAN)',16,2,'ECONOMY',1450000),
('TRAIN','SE7',N'Tàu Thống Nhất SE7',N'Ga Hà Nội',N'Ga Đà Nẵng',8,16,'SOFT_SEAT',580000),
('TRAIN','SE8',N'Tàu Thống Nhất SE8',N'Ga Đà Nẵng',N'Ga Hà Nội',14,16,'SOFT_SEAT',560000);
SELECT r.*, DATEADD(HOUR,r.hour_of_day,DATEADD(DAY,days.n,@firstDay)) AS departure
INTO #reportTrips FROM @routes r CROSS JOIN (VALUES(0),(1),(2),(3),(4),(5),(6)) days(n);
INSERT dbo.ChuyenDi(loai_phuong_tien,so_hieu_chuyen,ten_phuong_tien,diem_di,diem_den,gio_di,gio_den)
SELECT kind,code,vehicle,origin,destination,t.departure,DATEADD(HOUR,duration,t.departure)
FROM #reportTrips t WHERE NOT EXISTS(SELECT 1 FROM dbo.ChuyenDi d WHERE d.loai_phuong_tien=t.kind AND d.so_hieu_chuyen=t.code AND d.gio_di=t.departure AND d.diem_di=t.origin AND d.diem_den=t.destination);
INSERT dbo.ChoChuyen(chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi)
SELECT d.id,pos.number,t.fare_class,t.base,0
FROM #reportTrips t JOIN dbo.ChuyenDi d ON d.loai_phuong_tien=t.kind AND d.so_hieu_chuyen=t.code AND d.gio_di=t.departure AND d.diem_di=t.origin AND d.diem_den=t.destination
CROSS JOIN(VALUES(1),(2),(3),(4),(5),(6),(7),(8),(9),(10),(11),(12),(13),(14),(15),(16),(17),(18),(19),(20)) numbers(n)
CROSS JOIN(VALUES(1),(2)) carriages(carriage)
CROSS APPLY(SELECT CONCAT(N'Toa ',carriage,N' - Ghế ',n) AS number) pos
WHERE d.ten_phuong_tien=t.vehicle
  AND t.kind='TRAIN'
  AND NOT EXISTS(SELECT 1 FROM dbo.ChoChuyen c WHERE c.chuyen_di_id=d.id AND c.so_ghe=pos.number);

-- A complete 3–3 demo cabin also applies to the existing sample exchange flight.
DECLARE @airCabins TABLE(trip_id BIGINT PRIMARY KEY, fare_class VARCHAR(50), base DECIMAL(18,2));
INSERT @airCabins
SELECT d.id,t.fare_class,t.base
FROM #reportTrips t JOIN dbo.ChuyenDi d ON d.loai_phuong_tien=t.kind AND d.so_hieu_chuyen=t.code
    AND d.gio_di=t.departure
    AND d.diem_di=t.origin AND d.diem_den=t.destination AND d.ten_phuong_tien=t.vehicle
WHERE t.kind='AIR';
INSERT @airCabins
SELECT d.id,c.hang_ve,c.gia_goc
FROM dbo.ChuyenDi d JOIN dbo.ChoChuyen c ON c.chuyen_di_id=d.id AND c.so_ghe='12A' AND c.hang_ve='ECONOMY'
WHERE d.loai_phuong_tien='AIR' AND d.so_hieu_chuyen='DEMO-VN321'
    AND d.ten_phuong_tien=N'Demo đổi vé · Vietnam Airlines'
    AND d.diem_di=N'TP. Hồ Chí Minh (SGN)' AND d.diem_den=N'Hà Nội (HAN)'
    AND COALESCE(d.gio_di_du_kien,d.gio_di)>=@firstDay
    AND COALESCE(d.gio_di_du_kien,d.gio_di)>SYSDATETIME();

INSERT dbo.ChoChuyen(chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi)
SELECT t.trip_id,pos.number,t.fare_class,t.base,CASE WHEN pos.number='12C' THEN 45000 ELSE 0 END
FROM @airCabins t
CROSS JOIN(VALUES(12),(13),(14),(15),(16),(17),(18),(19),(20),(21),(22),(23)) cabin(row_number)
CROSS JOIN(VALUES('A'),('B'),('C'),('D'),('E'),('F')) letters(letter)
CROSS APPLY(SELECT CONCAT(cabin.row_number,letters.letter) AS number) pos
WHERE NOT EXISTS(SELECT 1 FROM dbo.ChoChuyen c WHERE c.chuyen_di_id=t.trip_id AND c.so_ghe=pos.number);

-- Optional additional fare classes on the same named demo trips.
INSERT dbo.ChoChuyen(chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi)
SELECT t.trip_id,CONCAT(cabin.row_number,letters.letter),'BUSINESS',t.base+900000,0
FROM @airCabins t
CROSS JOIN(VALUES(1),(2)) cabin(row_number)
CROSS JOIN(VALUES('A'),('C'),('D'),('F')) letters(letter)
WHERE NOT EXISTS(SELECT 1 FROM dbo.ChoChuyen c
    WHERE c.chuyen_di_id=t.trip_id AND c.so_ghe=CONCAT(cabin.row_number,letters.letter));

INSERT dbo.ChoChuyen(chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi)
SELECT d.id,CONCAT(N'Toa 3 - Giường ',n),'SLEEPER_4',t.base+300000,0
FROM #reportTrips t JOIN dbo.ChuyenDi d ON d.loai_phuong_tien=t.kind AND d.so_hieu_chuyen=t.code
    AND d.gio_di=t.departure
    AND d.diem_di=t.origin AND d.diem_den=t.destination AND d.ten_phuong_tien=t.vehicle
CROSS JOIN(VALUES(1),(2),(3),(4),(5),(6),(7),(8),(9),(10),(11),(12),(13),(14),(15),(16)) berths(n)
WHERE t.kind='TRAIN' AND NOT EXISTS(SELECT 1 FROM dbo.ChoChuyen c
    WHERE c.chuyen_di_id=d.id AND c.so_ghe=CONCAT(N'Toa 3 - Giường ',n));
DROP TABLE #reportTrips;
COMMIT;
