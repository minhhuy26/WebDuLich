-- Optional demo departures with the 40-seat cabin and four-carriage train.
-- Create positions only for newly inserted demo trips. Existing trips and tickets are preserved.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF NOT EXISTS (
    SELECT 1 FROM sys.extended_properties
    WHERE class=0 AND name='WebDuLich.SchemaVersion' AND CAST(value AS nvarchar(30)) IN ('10.2','10.3')
)
    THROW 50001, 'Expected TobiGo SQL Server schema 10.2 or 10.3.', 1;

BEGIN TRANSACTION;
DECLARE @lockResult int;
EXEC @lockResult = sys.sp_getapplock @Resource='tobigo:catalog-sample-inventory', @LockMode='Exclusive', @LockTimeout=10000;
IF @lockResult < 0
    THROW 50002, 'Could not lock the demo inventory.', 1;

DECLARE @today date = CONVERT(date, SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time');
DECLARE @firstDay datetime2 = CASE WHEN @today < '20261214' THEN CONVERT(date,'20261214') ELSE @today END;
DECLARE @routes TABLE(kind varchar(20), code nvarchar(100) PRIMARY KEY, vehicle nvarchar(100),
    origin nvarchar(100), destination nvarchar(100), hour_of_day int, duration int, base_fare int);
INSERT @routes VALUES
('AIR','DEMO-VN320-40',N'Vietnam Airlines · 40 ghế',N'Hà Nội (HAN)',N'TP. Hồ Chí Minh (SGN)',9,2,1500000),
('AIR','DEMO-VN321-40',N'Vietnam Airlines · 40 ghế',N'TP. Hồ Chí Minh (SGN)',N'Hà Nội (HAN)',16,2,1450000),
('TRAIN','DEMO-SE7-60',N'Tàu Thống Nhất SE7 · 4 toa',N'Ga Hà Nội',N'Ga Đà Nẵng',8,16,0),
('TRAIN','DEMO-SE8-60',N'Tàu Thống Nhất SE8 · 4 toa',N'Ga Đà Nẵng',N'Ga Hà Nội',14,16,0);

DECLARE @newTrips TABLE(id bigint, code nvarchar(100));
INSERT dbo.ChuyenDi(loai_phuong_tien,so_hieu_chuyen,ten_phuong_tien,diem_di,diem_den,gio_di,gio_den)
OUTPUT inserted.id,inserted.so_hieu_chuyen INTO @newTrips
SELECT r.kind,r.code,r.vehicle,r.origin,r.destination,t.departure,DATEADD(HOUR,r.duration,t.departure)
FROM @routes r CROSS JOIN (VALUES(0),(1),(2),(3),(4),(5),(6)) days(n)
CROSS APPLY (VALUES(DATEADD(HOUR,r.hour_of_day,DATEADD(DAY,days.n,@firstDay)))) t(departure)
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.ChuyenDi d WHERE d.loai_phuong_tien=r.kind AND d.so_hieu_chuyen=r.code
        AND d.gio_di=t.departure AND d.diem_di=r.origin AND d.diem_den=r.destination
);

WITH numbers(n) AS (
    SELECT n FROM (VALUES(1),(2),(3),(4),(5),(6),(7),(8),(9),(10),(11),(12),
                         (13),(14),(15),(16),(17),(18),(19),(20),(21),(22),(23),(24)) x(n)
), positions(kind, seat, fare_class, fare_amount, seat_fee) AS (
    SELECT 'AIR', CONCAT(n,letter),
        CASE WHEN n=1 THEN 'FIRST' WHEN n<=3 THEN 'BUSINESS' ELSE 'ECONOMY' END,
        CASE WHEN n=1 THEN 1800000 WHEN n<=3 THEN 900000 ELSE 0 END,
        CASE WHEN n=4 THEN 90000 WHEN n>=5 THEN 40000 ELSE 0 END
    FROM numbers CROSS JOIN (VALUES('A'),('B'),('C'),('D'),('E'),('F')) letters(letter)
    WHERE (n=1 AND letter IN ('A','F'))
        OR (n BETWEEN 2 AND 3 AND letter IN ('A','C','D','F'))
        OR n BETWEEN 4 AND 8
    UNION ALL
    SELECT 'TRAIN', CONCAT(N'Toa ',carriage,N' - Ghế ',n), fare_class, price, 0
    FROM numbers
    CROSS JOIN (VALUES(1,'HARD_SEAT',24,450000),(2,'SOFT_SEAT',16,650000)) coaches(carriage,fare_class,capacity,price)
    WHERE n<=capacity
    UNION ALL
    SELECT 'TRAIN', CONCAT(N'Toa ',carriage,N' - Giường ',n), fare_class,
        CASE ((n-1)/2)%tiers WHEN 0 THEN lower_price WHEN 1 THEN middle_price ELSE upper_price END, 0
    FROM numbers
    CROSS JOIN (VALUES(3,'SLEEPER_6',3,950000,880000,800000),
                      (4,'SLEEPER_4',2,1250000,1150000,1150000)) coaches(carriage,fare_class,tiers,lower_price,middle_price,upper_price)
    WHERE n<=tiers*4
)
INSERT dbo.ChoChuyen(chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi)
SELECT t.id,p.seat,p.fare_class,r.base_fare+p.fare_amount,p.seat_fee
FROM @newTrips t JOIN @routes r ON r.code=t.code JOIN positions p ON p.kind=r.kind;

COMMIT;
