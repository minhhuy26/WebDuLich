IF OBJECT_ID('dbo.DangKyBanTin', 'U') IS NULL
    CREATE TABLE dbo.DangKyBanTin (
        email NVARCHAR(254) PRIMARY KEY,
        ngay_dang_ky DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
    );
