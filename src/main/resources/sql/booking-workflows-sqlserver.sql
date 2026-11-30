IF OBJECT_ID(N'dbo.KhoaLichTuVan', N'U') IS NULL
    CREATE TABLE dbo.KhoaLichTuVan (
        id INT NOT NULL PRIMARY KEY
    );

INSERT INTO dbo.KhoaLichTuVan (id)
SELECT 1
WHERE NOT EXISTS (SELECT 1 FROM dbo.KhoaLichTuVan WITH (UPDLOCK, HOLDLOCK) WHERE id = 1);

IF OBJECT_ID(N'dbo.LichLamViecTuVan', N'U') IS NULL
    CREATE TABLE dbo.LichLamViecTuVan (
        id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        nhan_vien_id BIGINT NOT NULL REFERENCES dbo.NguoiDung(id),
        ngay_lam_viec DATE NOT NULL,
        gio_bat_dau TIME NULL,
        gio_ket_thuc TIME NULL,
        CONSTRAINT UQ_LichLamViecTuVan_nhan_vien_ngay UNIQUE (nhan_vien_id, ngay_lam_viec),
        CONSTRAINT CK_LichLamViecTuVan_khung_gio CHECK (
            (gio_bat_dau IS NULL AND gio_ket_thuc IS NULL)
            OR (gio_bat_dau IS NOT NULL AND gio_ket_thuc IS NOT NULL AND gio_bat_dau < gio_ket_thuc)
        )
    );

IF OBJECT_ID(N'dbo.LichHenTuVan', N'U') IS NULL
    CREATE TABLE dbo.LichHenTuVan (
        id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        ma_lich_hen VARCHAR(42) NOT NULL UNIQUE,
        ho_ten NVARCHAR(100) NOT NULL,
        so_dien_thoai VARCHAR(20) NOT NULL,
        email NVARCHAR(100) NULL,
        ngay_hen DATETIME2 NOT NULL,
        loai_phuong_tien VARCHAR(20) NOT NULL,
        ghi_chu NVARCHAR(500) NULL,
        trang_thai VARCHAR(20) NOT NULL,
        nhan_vien_id BIGINT NOT NULL REFERENCES dbo.NguoiDung(id),
        ngay_tao DATETIME2 NOT NULL,
        CONSTRAINT CK_LichHenTuVan_phuong_tien CHECK (loai_phuong_tien IN ('AIR', 'TRAIN')),
        CONSTRAINT CK_LichHenTuVan_trang_thai CHECK (trang_thai IN ('PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED'))
    );

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.LichHenTuVan') AND name = N'IX_LichHenTuVan_ngay_trang_thai')
    CREATE INDEX IX_LichHenTuVan_ngay_trang_thai ON dbo.LichHenTuVan (ngay_hen, trang_thai);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.LichHenTuVan') AND name = N'IX_LichHenTuVan_nhan_vien_ngay')
    CREATE INDEX IX_LichHenTuVan_nhan_vien_ngay ON dbo.LichHenTuVan (nhan_vien_id, ngay_hen);

IF OBJECT_ID(N'dbo.PheDuyetDonDatCho', N'U') IS NULL
    CREATE TABLE dbo.PheDuyetDonDatCho (
        don_dat_cho_id BIGINT NOT NULL PRIMARY KEY REFERENCES dbo.DonDatCho(id),
        nguoi_duyet_id BIGINT NOT NULL REFERENCES dbo.NguoiDung(id),
        ngay_duyet DATETIME2 NOT NULL
    );


IF COL_LENGTH(N'dbo.Ve', N'gio_di_du_kien') IS NULL
    ALTER TABLE dbo.Ve ADD gio_di_du_kien DATETIME2 NULL;
IF COL_LENGTH(N'dbo.Ve', N'thong_bao_lich') IS NULL
    ALTER TABLE dbo.Ve ADD thong_bao_lich NVARCHAR(250) NULL;

IF OBJECT_ID(N'dbo.QuyTacGiaVe', N'U') IS NULL
    CREATE TABLE dbo.QuyTacGiaVe (
    loai_phuong_tien VARCHAR(20) PRIMARY KEY,
    phi_dich_vu DECIMAL(18,2) NOT NULL,
    ty_le_huy_som INT NOT NULL,
    ty_le_huy_gan_gio INT NOT NULL,
    ty_le_huy_sat_gio INT NOT NULL,
    ty_le_doi INT NOT NULL,
    gio_mo_ban_som INT NOT NULL,
    so_cho_mo_ban_som INT NOT NULL
);
