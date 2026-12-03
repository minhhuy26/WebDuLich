-- Data-preserving migration from the four-table/auxiliary V9 schema.
-- A verified COPY_ONLY backup is required by scripts/db10.ps1 before running this file.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
 IF OBJECT_ID('dbo.Ve','U') IS NULL OR COL_LENGTH('dbo.Ve','don_dat_cho_id') IS NULL
  THROW 51001,'Unsupported source schema for V10 migration.',1;
 SELECT * INTO #OrdersBefore FROM dbo.DonDatCho;
 SELECT (SELECT COUNT(*) FROM dbo.DonDatCho) AS orders,(SELECT COUNT(*) FROM dbo.NguoiDung) AS users,(SELECT COUNT(*) FROM dbo.GiaoDich) AS transactions INTO #Counts;
 IF EXISTS(SELECT 1 FROM dbo.Ve WHERE trang_thai IN ('HELD','ISSUED') AND don_dat_cho_id IS NULL)
  THROW 51002,'An occupied seat has no reservation; reconcile source before migrating.',1;
 IF EXISTS(SELECT 1 FROM dbo.Ve GROUP BY loai_phuong_tien,so_hieu_chuyen,gio_di,diem_di,diem_den HAVING MIN(gio_den)<>MAX(gio_den) OR MIN(ten_phuong_tien)<>MAX(ten_phuong_tien))
  THROW 51003,'Conflicting source trip information; migration does not guess.',1;
 EXEC sys.sp_rename N'dbo.Ve',N'Ve_SourceV9';
 EXEC sys.sp_rename N'dbo.LichHenTuVan',N'LichHenTuVan_SourceV9';
 IF COL_LENGTH('dbo.DonDatCho','nguoi_duyet_id') IS NULL ALTER TABLE dbo.DonDatCho ADD nguoi_duyet_id BIGINT NULL REFERENCES dbo.NguoiDung(id),ngay_duyet DATETIME2 NULL;

GO
IF OBJECT_ID(N'dbo.QuyTacGiaVe',N'U') IS NULL
CREATE TABLE dbo.QuyTacGiaVe(
 loai_phuong_tien VARCHAR(20) PRIMARY KEY CHECK(loai_phuong_tien IN ('AIR','TRAIN')),
 phi_dich_vu DECIMAL(18,2) NOT NULL CHECK(phi_dich_vu>=0),ty_le_huy_som INT NOT NULL,
 ty_le_huy_gan_gio INT NOT NULL,ty_le_huy_sat_gio INT NOT NULL,ty_le_doi INT NOT NULL,
 gio_mo_ban_som INT NOT NULL,so_cho_mo_ban_som INT NOT NULL,
 CHECK(ty_le_huy_som BETWEEN 0 AND 100 AND ty_le_huy_gan_gio BETWEEN ty_le_huy_som AND 100 AND ty_le_huy_sat_gio BETWEEN ty_le_huy_gan_gio AND 100 AND ty_le_doi BETWEEN 0 AND 100),
 CHECK(gio_mo_ban_som>=0 AND so_cho_mo_ban_som>=0));
INSERT dbo.QuyTacGiaVe SELECT 'AIR',120000,10,30,30,10,48,30 WHERE NOT EXISTS(SELECT 1 FROM dbo.QuyTacGiaVe WHERE loai_phuong_tien='AIR');
INSERT dbo.QuyTacGiaVe SELECT 'TRAIN',10000,10,20,30,5,0,0 WHERE NOT EXISTS(SELECT 1 FROM dbo.QuyTacGiaVe WHERE loai_phuong_tien='TRAIN');

IF OBJECT_ID(N'dbo.ChuyenDi',N'U') IS NULL
CREATE TABLE dbo.ChuyenDi(
 id BIGINT IDENTITY PRIMARY KEY,loai_phuong_tien VARCHAR(20) NOT NULL REFERENCES dbo.QuyTacGiaVe(loai_phuong_tien),
 so_hieu_chuyen NVARCHAR(100) NOT NULL,ten_phuong_tien NVARCHAR(100) NOT NULL,
 diem_di NVARCHAR(100) NOT NULL,diem_den NVARCHAR(100) NOT NULL,
 gio_di DATETIME2 NOT NULL,gio_den DATETIME2 NOT NULL,gio_di_du_kien DATETIME2 NULL,thong_bao_lich NVARCHAR(250) NULL,
 CONSTRAINT UQ_V10_Chuyen UNIQUE(loai_phuong_tien,so_hieu_chuyen,gio_di,diem_di,diem_den),
 CONSTRAINT CK_V10_Chuyen_gio CHECK(gio_den>gio_di),CONSTRAINT CK_V10_Chuyen_tuyen CHECK(diem_di<>diem_den));

IF OBJECT_ID(N'dbo.ChoChuyen',N'U') IS NULL
CREATE TABLE dbo.ChoChuyen(
 id BIGINT IDENTITY PRIMARY KEY,chuyen_di_id BIGINT NOT NULL REFERENCES dbo.ChuyenDi(id),
 so_ghe NVARCHAR(50) NOT NULL,hang_ve NVARCHAR(50) NOT NULL,
 gia_goc DECIMAL(18,2) NOT NULL CHECK(gia_goc>=0),phu_phi DECIMAL(18,2) NOT NULL DEFAULT 0 CHECK(phu_phi>=0),
 ngay_tao DATETIME2 NOT NULL DEFAULT SYSDATETIME(),CONSTRAINT UQ_V10_Cho UNIQUE(chuyen_di_id,so_ghe));

IF OBJECT_ID(N'dbo.HanhKhachDatCho',N'U') IS NULL
CREATE TABLE dbo.HanhKhachDatCho(
 id BIGINT IDENTITY PRIMARY KEY,don_dat_cho_id BIGINT NOT NULL REFERENCES dbo.DonDatCho(id),
 so_thu_tu INT NOT NULL CHECK(so_thu_tu>0),ho_ten NVARCHAR(100) NULL,so_giay_to VARCHAR(30) NULL,
 ngay_sinh DATE NULL,danh_xung VARCHAR(12) NULL,loai_khach VARCHAR(20) NOT NULL,
 CONSTRAINT UQ_V10_HanhKhach UNIQUE(don_dat_cho_id,so_thu_tu),
 CHECK(loai_khach IN ('ADULT','CHILD','INFANT','STUDENT','SENIOR')));

IF OBJECT_ID(N'dbo.Ve',N'U') IS NULL
CREATE TABLE dbo.Ve(
 id BIGINT IDENTITY PRIMARY KEY,cho_chuyen_id BIGINT NOT NULL REFERENCES dbo.ChoChuyen(id),
 hanh_khach_id BIGINT NOT NULL REFERENCES dbo.HanhKhachDatCho(id),chieu_ve BIT NOT NULL DEFAULT 0,
 trang_thai VARCHAR(20) NOT NULL CHECK(trang_thai IN ('HELD','ISSUED','CANCELLED','REPLACED')),
 ma_ve_dien_tu VARCHAR(50) NULL,du_lieu_qr NVARCHAR(MAX) NULL,so_ghe_chon NVARCHAR(50) NULL,
 hanh_ly_kg INT NOT NULL DEFAULT 0 CHECK(hanh_ly_kg IN (0,20,30)),
 gia_goc_ap_dung DECIMAL(18,2) NOT NULL CHECK(gia_goc_ap_dung>=0),phi_dich_vu DECIMAL(18,2) NOT NULL CHECK(phi_dich_vu>=0),
 phu_phi DECIMAL(18,2) NOT NULL CHECK(phu_phi>=0),phi_hanh_ly DECIMAL(18,2) NOT NULL CHECK(phi_hanh_ly>=0),
 gia_cuoi DECIMAL(18,2) NOT NULL CHECK(gia_cuoi>=0),ngay_tao DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
 ve_truoc_id BIGINT NULL REFERENCES dbo.Ve(id),
 CONSTRAINT CK_V10_Ve_tien CHECK(gia_cuoi=gia_goc_ap_dung+phi_dich_vu+phu_phi+phi_hanh_ly));
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Ve') AND name='UQ_V10_Ve_cho_dang_chiem')
 CREATE UNIQUE INDEX UQ_V10_Ve_cho_dang_chiem ON dbo.Ve(cho_chuyen_id) WHERE trang_thai IN ('HELD','ISSUED');
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Ve') AND name='UQ_V10_Ve_hanh_khach_chang')
 CREATE UNIQUE INDEX UQ_V10_Ve_hanh_khach_chang ON dbo.Ve(hanh_khach_id,chieu_ve) WHERE trang_thai IN ('HELD','ISSUED');
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Ve') AND name='UQ_V10_Ve_ma')
 CREATE UNIQUE INDEX UQ_V10_Ve_ma ON dbo.Ve(ma_ve_dien_tu) WHERE ma_ve_dien_tu IS NOT NULL;

IF OBJECT_ID(N'dbo.LichLamViecTuVan',N'U') IS NULL
CREATE TABLE dbo.LichLamViecTuVan(
 id BIGINT IDENTITY PRIMARY KEY,nhan_vien_id BIGINT NOT NULL REFERENCES dbo.NguoiDung(id),
 ngay_lam_viec DATE NOT NULL,gio_bat_dau TIME NULL,gio_ket_thuc TIME NULL,
 CONSTRAINT UQ_V10_Ca UNIQUE(nhan_vien_id,ngay_lam_viec),
 CHECK((gio_bat_dau IS NULL AND gio_ket_thuc IS NULL) OR (gio_bat_dau IS NOT NULL AND gio_ket_thuc IS NOT NULL AND gio_bat_dau<gio_ket_thuc)));

IF OBJECT_ID(N'dbo.LichHenTuVan',N'U') IS NULL
CREATE TABLE dbo.LichHenTuVan(
 id BIGINT IDENTITY PRIMARY KEY,ma_lich_hen VARCHAR(42) NOT NULL UNIQUE,
 don_dat_cho_id BIGINT NULL REFERENCES dbo.DonDatCho(id),lich_lam_viec_id BIGINT NULL REFERENCES dbo.LichLamViecTuVan(id),
 ho_ten NVARCHAR(100) NOT NULL,so_dien_thoai VARCHAR(20) NOT NULL,email NVARCHAR(100) NULL,
 ngay_hen DATETIME2 NOT NULL,loai_phuong_tien VARCHAR(20) NOT NULL CHECK(loai_phuong_tien IN ('AIR','TRAIN')),
 ghi_chu NVARCHAR(500) NULL,trang_thai VARCHAR(20) NOT NULL CHECK(trang_thai IN ('NONE','PENDING','CONFIRMED','COMPLETED','CANCELLED')),
 ngay_tao DATETIME2 NOT NULL DEFAULT SYSDATETIME());
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.LichHenTuVan') AND name='UQ_V10_Hen_don')
 CREATE UNIQUE INDEX UQ_V10_Hen_don ON dbo.LichHenTuVan(don_dat_cho_id) WHERE don_dat_cho_id IS NOT NULL;
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.LichHenTuVan') AND name='IX_V10_Hen_ca_gio')
 CREATE INDEX IX_V10_Hen_ca_gio ON dbo.LichHenTuVan(lich_lam_viec_id,ngay_hen,trang_thai);

GO
 -- Preserve original IDs for inventory links and already-issued ticket codes.
 SET IDENTITY_INSERT dbo.ChuyenDi ON;
 INSERT dbo.ChuyenDi(id,loai_phuong_tien,so_hieu_chuyen,ten_phuong_tien,diem_di,diem_den,gio_di,gio_den,gio_di_du_kien,thong_bao_lich)
 SELECT MIN(id),loai_phuong_tien,so_hieu_chuyen,MAX(ten_phuong_tien),diem_di,diem_den,gio_di,MAX(gio_den),MAX(gio_di_du_kien),MAX(thong_bao_lich)
 FROM dbo.Ve_SourceV9 GROUP BY loai_phuong_tien,so_hieu_chuyen,gio_di,diem_di,diem_den;
 SET IDENTITY_INSERT dbo.ChuyenDi OFF;
 SELECT v.id AS old_id,c.id AS trip_id,
 FIRST_VALUE(v.id) OVER(PARTITION BY c.id,UPPER(LTRIM(RTRIM(v.so_ghe))) ORDER BY CASE WHEN v.trang_thai IN ('HELD','ISSUED') THEN 0 ELSE 1 END,v.id) AS seat_id
 INTO #SeatMap FROM dbo.Ve_SourceV9 v JOIN dbo.ChuyenDi c ON c.loai_phuong_tien=v.loai_phuong_tien AND c.so_hieu_chuyen=v.so_hieu_chuyen AND c.gio_di=v.gio_di AND c.diem_di=v.diem_di AND c.diem_den=v.diem_den;
 SET IDENTITY_INSERT dbo.ChoChuyen ON;
 INSERT dbo.ChoChuyen(id,chuyen_di_id,so_ghe,hang_ve,gia_goc,phu_phi,ngay_tao)
 SELECT v.id,m.trip_id,UPPER(LTRIM(RTRIM(v.so_ghe))),v.hang_ve,v.gia_goc,v.phu_phi,v.ngay_tao
 FROM dbo.Ve_SourceV9 v JOIN #SeatMap m ON m.old_id=v.id AND m.seat_id=v.id;
 SET IDENTITY_INSERT dbo.ChoChuyen OFF;

 SELECT v.*,CASE WHEN r.la_khu_hoi=1 AND (
 (v.diem_di=r.diem_den AND v.diem_den=r.diem_di) OR
 (v.loai_phuong_tien='AIR' AND CHARINDEX('(',v.diem_di)>0 AND CHARINDEX('(',r.diem_den)>0
 AND SUBSTRING(v.diem_di,CHARINDEX('(',v.diem_di)+1,3)=SUBSTRING(r.diem_den,CHARINDEX('(',r.diem_den)+1,3)
 AND SUBSTRING(v.diem_den,CHARINDEX('(',v.diem_den)+1,3)=SUBSTRING(r.diem_di,CHARINDEX('(',r.diem_di)+1,3))) THEN 1 ELSE 0 END AS returning
 INTO #Sales FROM dbo.Ve_SourceV9 v JOIN dbo.DonDatCho r ON r.id=v.don_dat_cho_id;
 SELECT *,ROW_NUMBER() OVER(PARTITION BY don_dat_cho_id,ten_hanh_khach,so_cccd,ngay_sinh,danh_xung,loai_khach,returning ORDER BY id) AS same_person_ordinal INTO #SalesRanked FROM #Sales;
 SELECT *,DENSE_RANK() OVER(PARTITION BY don_dat_cho_id ORDER BY ten_hanh_khach,so_cccd,ngay_sinh,danh_xung,loai_khach,same_person_ordinal) AS person_seq INTO #SalesPeople FROM #SalesRanked;
 INSERT dbo.HanhKhachDatCho(don_dat_cho_id,so_thu_tu,ho_ten,so_giay_to,ngay_sinh,danh_xung,loai_khach)
 SELECT don_dat_cho_id,person_seq,MAX(ten_hanh_khach),MAX(so_cccd),MAX(ngay_sinh),MAX(danh_xung),MAX(loai_khach)
 FROM #SalesPeople GROUP BY don_dat_cho_id,person_seq;
 SET IDENTITY_INSERT dbo.Ve ON;
 INSERT dbo.Ve(id,cho_chuyen_id,hanh_khach_id,chieu_ve,trang_thai,ma_ve_dien_tu,du_lieu_qr,so_ghe_chon,hanh_ly_kg,gia_goc_ap_dung,phi_dich_vu,phu_phi,phi_hanh_ly,gia_cuoi,ngay_tao)
 SELECT v.id,m.seat_id,p.id,v.returning,CASE WHEN v.trang_thai IN ('HELD','ISSUED') THEN v.trang_thai ELSE 'CANCELLED' END,
 v.ma_ve_dien_tu,v.du_lieu_qr,v.so_ghe_chon,COALESCE(v.hanh_ly_kg,0),v.gia_cuoi-v.phi_dich_vu-fee.seat_fee-fee.baggage_fee,
 v.phi_dich_vu,fee.seat_fee,fee.baggage_fee,v.gia_cuoi,v.ngay_tao
 FROM #SalesPeople v JOIN #SeatMap m ON m.old_id=v.id JOIN dbo.HanhKhachDatCho p ON p.don_dat_cho_id=v.don_dat_cho_id AND p.so_thu_tu=v.person_seq
 CROSS APPLY(SELECT CASE WHEN v.ngay_sinh IS NOT NULL AND v.so_ghe_chon IS NULL THEN 0 ELSE v.phu_phi END AS seat_fee,
 CASE COALESCE(v.hanh_ly_kg,0) WHEN 20 THEN 200000 WHEN 30 THEN 350000 ELSE 0 END AS baggage_fee) fee;
 SET IDENTITY_INSERT dbo.Ve OFF;
 IF (SELECT COUNT(*) FROM dbo.Ve)<>(SELECT COUNT(*) FROM dbo.Ve_SourceV9 WHERE don_dat_cho_id IS NOT NULL)
  THROW 51004,'Ticket history row count mismatch.',1;
 IF EXISTS(SELECT 1 FROM dbo.Ve_SourceV9 old JOIN dbo.Ve v ON v.id=old.id WHERE old.gia_cuoi<>v.gia_cuoi OR COALESCE(old.ma_ve_dien_tu,'')<>COALESCE(v.ma_ve_dien_tu,'') OR COALESCE(old.du_lieu_qr,'')<>COALESCE(v.du_lieu_qr,''))
  THROW 51005,'Ticket price/code/QR preservation mismatch.',1;

 -- Existing working schedules remain unchanged. Legacy appointments inherit the old default office hours only when no override exists.
 INSERT dbo.LichLamViecTuVan(nhan_vien_id,ngay_lam_viec,gio_bat_dau,gio_ket_thuc)
 SELECT DISTINCT x.staff,x.day,CAST('08:00' AS TIME),CAST('17:30' AS TIME) FROM (
 SELECT nhan_vien_id AS staff,CAST(ngay_hen AS DATE) AS day FROM dbo.LichHenTuVan_SourceV9
 UNION SELECT nhan_vien_tu_van_id,CAST(ngay_hen_tu_van AS DATE) FROM #OrdersBefore WHERE co_hen_tu_van=1) x
 WHERE x.staff IS NOT NULL AND x.day IS NOT NULL AND NOT EXISTS(SELECT 1 FROM dbo.LichLamViecTuVan d WHERE d.nhan_vien_id=x.staff AND d.ngay_lam_viec=x.day);
 SET IDENTITY_INSERT dbo.LichHenTuVan ON;
 INSERT dbo.LichHenTuVan(id,ma_lich_hen,lich_lam_viec_id,ho_ten,so_dien_thoai,email,ngay_hen,loai_phuong_tien,ghi_chu,trang_thai,ngay_tao)
 SELECT a.id,a.ma_lich_hen,d.id,a.ho_ten,a.so_dien_thoai,a.email,a.ngay_hen,a.loai_phuong_tien,a.ghi_chu,a.trang_thai,a.ngay_tao
 FROM dbo.LichHenTuVan_SourceV9 a LEFT JOIN dbo.LichLamViecTuVan d ON d.nhan_vien_id=a.nhan_vien_id AND d.ngay_lam_viec=CAST(a.ngay_hen AS DATE);
 SET IDENTITY_INSERT dbo.LichHenTuVan OFF;
 INSERT dbo.LichHenTuVan(ma_lich_hen,don_dat_cho_id,lich_lam_viec_id,ho_ten,so_dien_thoai,email,ngay_hen,loai_phuong_tien,ghi_chu,trang_thai,ngay_tao)
 SELECT 'APPT-LEGACY-'+CAST(r.id AS VARCHAR(20)),r.id,d.id,r.ten_khach_hang,r.so_dien_thoai,r.email,r.ngay_hen_tu_van,r.loai_phuong_tien,r.ghi_chu_tu_van,r.trang_thai_tu_van,r.ngay_tao
 FROM #OrdersBefore r LEFT JOIN dbo.LichLamViecTuVan d ON d.nhan_vien_id=r.nhan_vien_tu_van_id AND d.ngay_lam_viec=CAST(r.ngay_hen_tu_van AS DATE) WHERE r.co_hen_tu_van=1;
 IF (SELECT COUNT(*) FROM dbo.LichHenTuVan)<>(SELECT COUNT(*) FROM dbo.LichHenTuVan_SourceV9)+(SELECT COUNT(*) FROM #OrdersBefore WHERE co_hen_tu_van=1)
 THROW 51006,'Appointment preservation mismatch.',1;
 EXEC(N'UPDATE r SET nguoi_duyet_id=a.nguoi_duyet_id,ngay_duyet=a.ngay_duyet FROM dbo.DonDatCho r JOIN dbo.PheDuyetDonDatCho a ON a.don_dat_cho_id=r.id');

 -- All original tables are in the verified backup; remove only structures now superseded.
 DROP TABLE dbo.Ve_SourceV9;
 DROP TABLE dbo.LichHenTuVan_SourceV9;
 DROP TABLE dbo.PheDuyetDonDatCho;
 DROP TABLE dbo.KhoaLichTuVan;
 IF OBJECT_ID('dbo.DangKyBanTin','U') IS NOT NULL DROP TABLE dbo.DangKyBanTin;
 DECLARE @drop NVARCHAR(MAX)=N'';
 SELECT @drop=@drop+N'ALTER TABLE dbo.DonDatCho DROP CONSTRAINT '+QUOTENAME(name)+N';' FROM sys.default_constraints WHERE parent_object_id=OBJECT_ID('dbo.DonDatCho') AND parent_column_id IN (SELECT column_id FROM sys.columns WHERE object_id=OBJECT_ID('dbo.DonDatCho') AND name IN ('co_hen_tu_van','ngay_hen_tu_van','ghi_chu_tu_van','trang_thai_tu_van','nhan_vien_tu_van_id'));
 SELECT @drop=@drop+N'ALTER TABLE dbo.DonDatCho DROP CONSTRAINT '+QUOTENAME(name)+N';' FROM sys.check_constraints WHERE parent_object_id=OBJECT_ID('dbo.DonDatCho') AND definition LIKE '%trang_thai_tu_van%';
 EXEC sys.sp_executesql @drop;
 IF EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.DonDatCho') AND name='IX_DonDatCho_tu_van') DROP INDEX IX_DonDatCho_tu_van ON dbo.DonDatCho;
 ALTER TABLE dbo.DonDatCho DROP COLUMN co_hen_tu_van,ngay_hen_tu_van,ghi_chu_tu_van,trang_thai_tu_van,nhan_vien_tu_van_id;
 DECLARE @orders INT=(SELECT orders FROM #Counts),@users INT=(SELECT users FROM #Counts),@transactions INT=(SELECT transactions FROM #Counts);
 IF @orders<>(SELECT COUNT(*) FROM dbo.DonDatCho) OR @users<>(SELECT COUNT(*) FROM dbo.NguoiDung) OR @transactions<>(SELECT COUNT(*) FROM dbo.GiaoDich)
  THROW 51007,'Core row preservation mismatch.',1;
 IF (SELECT COUNT(*) FROM sys.tables WHERE is_ms_shipped=0 AND name<>'sysdiagrams')<>10
  THROW 51008,'Expected exactly ten application tables. Unexpected source tables require review.',1;
 EXEC sys.sp_addextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.1';
 COMMIT;
