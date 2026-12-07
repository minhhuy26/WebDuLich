-- Fresh SQL Server database only. Existing databases must use the versioned migrations.
SET XACT_ABORT ON;
IF OBJECT_ID('dbo.Ve','U') IS NOT NULL AND COL_LENGTH('dbo.Ve','cho_chuyen_id') IS NULL
 THROW 51000,'Existing V9 database: run scripts/db10.ps1 migration; never reset existing data.',1;
IF OBJECT_ID(N'dbo.DonDatCho',N'U') IS NOT NULL AND COL_LENGTH('dbo.HanhKhachDatCho','so_thu_tu_nguoi_di_kem') IS NULL
 THROW 51002,'Existing database: use the backed-up versioned migrations; do not bootstrap.',1;
IF OBJECT_ID(N'dbo.Ve',N'U') IS NOT NULL AND COL_LENGTH('dbo.Ve','giam_gia') IS NULL
 THROW 51005,'Existing database: apply the versioned migrations through 10.5 on a verified restore.',1;
IF OBJECT_ID(N'dbo.NguoiDung',N'U') IS NULL
CREATE TABLE dbo.NguoiDung (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    ten_dang_nhap VARCHAR(50) NOT NULL UNIQUE,
    mat_khau VARCHAR(255) NOT NULL,
    ho_ten NVARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    so_dien_thoai VARCHAR(20) NULL,
    vai_tro VARCHAR(30) NOT NULL CONSTRAINT DF_NguoiDung_vai_tro DEFAULT 'ROLE_TRAVELER',
    trang_thai BIT NOT NULL CONSTRAINT DF_NguoiDung_trang_thai DEFAULT 1,
    ngay_tao DATETIME2 NOT NULL CONSTRAINT DF_NguoiDung_ngay_tao DEFAULT GETDATE(),

    CONSTRAINT CK_NguoiDung_vai_tro CHECK (vai_tro IN ('ROLE_TRAVELER', 'ROLE_AGENT', 'ROLE_OPERATOR', 'ROLE_ADMIN'))
);
IF OBJECT_ID(N'dbo.DonDatCho',N'U') IS NULL
CREATE TABLE dbo.DonDatCho (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    ma_dat_cho VARCHAR(30) NOT NULL UNIQUE,
    ma_yeu_cau VARCHAR(36) NULL,bam_yeu_cau VARCHAR(64) NULL,
    nguoi_dung_id BIGINT NULL,
    ten_khach_hang NVARCHAR(100) NOT NULL,
    so_dien_thoai VARCHAR(20) NOT NULL,
    email VARCHAR(100) NOT NULL,
    loai_phuong_tien VARCHAR(20) NOT NULL,
    diem_di NVARCHAR(100) NOT NULL,
    diem_den NVARCHAR(100) NOT NULL,
    ngay_di DATETIME2 NOT NULL,
    ngay_ve DATETIME2 NULL,
    la_khu_hoi BIT NOT NULL CONSTRAINT DF_DonDatCho_khu_hoi DEFAULT 0,
    so_luong_khach INT NOT NULL CONSTRAINT DF_DonDatCho_so_khach DEFAULT 1,
    tong_tien DECIMAL(18,2) NOT NULL CONSTRAINT DF_DonDatCho_tong_tien DEFAULT 0,
    ty_le_giam_gia INT NOT NULL CONSTRAINT DF_V105_DonDatCho_ty_le_giam DEFAULT 0
        CONSTRAINT CK_V105_DonDatCho_ty_le_giam CHECK(ty_le_giam_gia BETWEEN 0 AND 100),
    trang_thai VARCHAR(20) NOT NULL CONSTRAINT DF_DonDatCho_trang_thai DEFAULT 'CREATED',
    han_giu_cho DATETIME2 NOT NULL,
    ly_do_huy NVARCHAR(255) NULL,

    nguoi_duyet_id BIGINT NULL REFERENCES dbo.NguoiDung(id),
    ngay_duyet DATETIME2 NULL,
    ngay_tao DATETIME2 NOT NULL CONSTRAINT DF_DonDatCho_ngay_tao DEFAULT GETDATE(),
    ngay_cap_nhat DATETIME2 NULL,

    CONSTRAINT FK_DonDatCho_NguoiDung FOREIGN KEY (nguoi_dung_id) REFERENCES dbo.NguoiDung(id),
    CONSTRAINT CK_DonDatCho_phuong_tien CHECK (loai_phuong_tien IN ('AIR', 'TRAIN')),
    CONSTRAINT CK_DonDatCho_trang_thai CHECK (trang_thai IN ('CREATED', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT CK_DonDatCho_so_khach CHECK (so_luong_khach >= 1)
);
IF OBJECT_ID(N'dbo.GiaoDich',N'U') IS NULL
CREATE TABLE dbo.GiaoDich (
    id BIGINT IDENTITY(1,1) PRIMARY KEY,
    don_dat_cho_id BIGINT NOT NULL,
    ma_giao_dich VARCHAR(50) NOT NULL UNIQUE,
    so_tien DECIMAL(18,2) NOT NULL,
    phuong_thuc VARCHAR(30) NOT NULL,
    trang_thai VARCHAR(20) NOT NULL CONSTRAINT DF_GiaoDich_trang_thai DEFAULT 'SUCCESS',
    ma_tham_chieu VARCHAR(100) NULL,
    ghi_chu NVARCHAR(255) NULL,
    thoi_gian_giao_dich DATETIME2 NOT NULL CONSTRAINT DF_GiaoDich_thoi_gian DEFAULT GETDATE(),

    CONSTRAINT FK_GiaoDich_DonDatCho FOREIGN KEY (don_dat_cho_id) REFERENCES dbo.DonDatCho(id) ON DELETE CASCADE,
    CONSTRAINT CK_GiaoDich_phuong_thuc CHECK (phuong_thuc IN ('VNPAY', 'BANK_TRANSFER', 'CREDIT_CARD', 'CASH')),
    CONSTRAINT CK_GiaoDich_trang_thai CHECK (trang_thai IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'))
);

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
 so_thu_tu_nguoi_di_kem INT NULL,
 CONSTRAINT UQ_V10_HanhKhach UNIQUE(don_dat_cho_id,so_thu_tu),
 CONSTRAINT FK_V103_HanhKhach_nguoi_di_kem FOREIGN KEY(don_dat_cho_id,so_thu_tu_nguoi_di_kem) REFERENCES dbo.HanhKhachDatCho(don_dat_cho_id,so_thu_tu),
 CONSTRAINT CK_V103_HanhKhach_nguoi_di_kem CHECK(so_thu_tu_nguoi_di_kem<>so_thu_tu),
 CHECK(loai_khach IN ('ADULT','CHILD','INFANT','STUDENT','SENIOR')));

IF OBJECT_ID(N'dbo.Ve',N'U') IS NULL
CREATE TABLE dbo.Ve(
 id BIGINT IDENTITY PRIMARY KEY,cho_chuyen_id BIGINT NOT NULL REFERENCES dbo.ChoChuyen(id),
 hanh_khach_id BIGINT NOT NULL REFERENCES dbo.HanhKhachDatCho(id),chieu_ve BIT NOT NULL DEFAULT 0,
 trang_thai VARCHAR(20) NOT NULL CHECK(trang_thai IN ('HELD','ISSUED','CANCELLED','REPLACED')),
 ma_ve_dien_tu VARCHAR(50) NULL,du_lieu_qr NVARCHAR(MAX) NULL,so_ghe_chon NVARCHAR(50) NULL,
 hanh_ly_kg INT NOT NULL DEFAULT 0 CHECK(hanh_ly_kg IN (0,20,30)),
 gia_goc_ap_dung DECIMAL(18,2) NOT NULL CHECK(gia_goc_ap_dung>=0),phi_dich_vu DECIMAL(18,2) NOT NULL CHECK(phi_dich_vu>=0),
 giam_gia DECIMAL(18,2) NOT NULL CONSTRAINT DF_V105_Ve_giam_gia DEFAULT 0,
 phu_phi DECIMAL(18,2) NOT NULL CHECK(phu_phi>=0),phi_hanh_ly DECIMAL(18,2) NOT NULL CHECK(phi_hanh_ly>=0),
 gia_cuoi DECIMAL(18,2) NOT NULL CHECK(gia_cuoi>=0),ngay_tao DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
 ve_truoc_id BIGINT NULL REFERENCES dbo.Ve(id),
 ve_nguoi_di_kem_id BIGINT NULL,
 ma_yeu_cau_huy VARCHAR(36) NULL,
 trang_thai_duyet_huy VARCHAR(12) NULL,
 ly_do_yeu_cau_huy NVARCHAR(255) NULL,
 thoi_gian_yeu_cau_huy DATETIME2 NULL,
 so_tien_hoan_du_kien DECIMAL(18,2) NULL,
 nguoi_duyet_huy_id BIGINT NULL REFERENCES dbo.NguoiDung(id),
 thoi_gian_duyet_huy DATETIME2 NULL,
 CONSTRAINT CK_V104_Ve_duyet_huy CHECK(
   (ma_yeu_cau_huy IS NULL AND trang_thai_duyet_huy IS NULL AND thoi_gian_yeu_cau_huy IS NULL
    AND ly_do_yeu_cau_huy IS NULL AND so_tien_hoan_du_kien IS NULL AND nguoi_duyet_huy_id IS NULL AND thoi_gian_duyet_huy IS NULL)
   OR (ma_yeu_cau_huy IS NOT NULL AND trang_thai_duyet_huy IS NOT NULL AND thoi_gian_yeu_cau_huy IS NOT NULL
    AND ly_do_yeu_cau_huy IS NOT NULL AND so_tien_hoan_du_kien IS NOT NULL AND so_tien_hoan_du_kien BETWEEN 0 AND gia_cuoi
    AND ((trang_thai_duyet_huy = 'PENDING' AND trang_thai = 'ISSUED' AND nguoi_duyet_huy_id IS NULL AND thoi_gian_duyet_huy IS NULL)
      OR (trang_thai_duyet_huy IN ('APPROVED','REJECTED') AND nguoi_duyet_huy_id IS NOT NULL AND thoi_gian_duyet_huy IS NOT NULL
          AND (trang_thai_duyet_huy = 'REJECTED' OR trang_thai = 'CANCELLED'))))),
 CONSTRAINT CK_V105_Ve_tien CHECK(giam_gia BETWEEN 0 AND gia_goc_ap_dung
     AND gia_cuoi=gia_goc_ap_dung-giam_gia+phi_dich_vu+phu_phi+phi_hanh_ly));
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Ve') AND name='UQ_V10_Ve_cho_dang_chiem')
 CREATE UNIQUE INDEX UQ_V10_Ve_cho_dang_chiem ON dbo.Ve(cho_chuyen_id) WHERE ve_nguoi_di_kem_id IS NULL AND trang_thai IN ('HELD','ISSUED');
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

IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.DonDatCho') AND name='UQ_V102_Request')
 CREATE UNIQUE INDEX UQ_V102_Request ON dbo.DonDatCho(nguoi_dung_id,ma_yeu_cau) WHERE ma_yeu_cau IS NOT NULL;
IF OBJECT_ID('dbo.CK_V102_Request','C') IS NULL
 ALTER TABLE dbo.DonDatCho ADD CONSTRAINT CK_V102_Request CHECK((ma_yeu_cau IS NULL AND bam_yeu_cau IS NULL) OR (ma_yeu_cau IS NOT NULL AND bam_yeu_cau IS NOT NULL AND nguoi_dung_id IS NOT NULL));
IF NOT EXISTS(SELECT 1 FROM sys.indexes WHERE object_id=OBJECT_ID('dbo.Ve') AND name='UQ_V102_Ve_parent')
 CREATE UNIQUE INDEX UQ_V102_Ve_parent ON dbo.Ve(id,cho_chuyen_id,chieu_ve);
IF OBJECT_ID('dbo.FK_V102_Ve_companion','F') IS NULL
 ALTER TABLE dbo.Ve ADD CONSTRAINT FK_V102_Ve_companion FOREIGN KEY(ve_nguoi_di_kem_id,cho_chuyen_id,chieu_ve) REFERENCES dbo.Ve(id,cho_chuyen_id,chieu_ve);
IF OBJECT_ID('dbo.CK_V102_Ve_companion','C') IS NULL
 ALTER TABLE dbo.Ve ADD CONSTRAINT CK_V102_Ve_companion CHECK(ve_nguoi_di_kem_id IS NULL OR ve_nguoi_di_kem_id<>id);
IF NOT EXISTS(SELECT 1 FROM sys.extended_properties WHERE class=0 AND name='WebDuLich.SchemaVersion')
 EXEC sys.sp_addextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.5';
