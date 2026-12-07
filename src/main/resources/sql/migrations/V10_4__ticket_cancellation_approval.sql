-- Run on a verified restore before upgrading the application database.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @version NVARCHAR(30) = (
    SELECT CAST(value AS NVARCHAR(30)) FROM sys.extended_properties
    WHERE class=0 AND name=N'WebDuLich.SchemaVersion'
);
IF @version=N'10.4' BEGIN COMMIT; RETURN; END;
IF COALESCE(@version,N'')<>N'10.3'
    THROW 51004, 'Expected schema 10.3 before applying V10.4.', 1;

ALTER TABLE dbo.Ve ADD
    ma_yeu_cau_huy VARCHAR(36) NULL,
    trang_thai_duyet_huy VARCHAR(12) NULL,
    ly_do_yeu_cau_huy NVARCHAR(255) NULL,
    thoi_gian_yeu_cau_huy DATETIME2 NULL,
    so_tien_hoan_du_kien DECIMAL(18,2) NULL,
    nguoi_duyet_huy_id BIGINT NULL REFERENCES dbo.NguoiDung(id),
    thoi_gian_duyet_huy DATETIME2 NULL;
EXEC(N'ALTER TABLE dbo.Ve ADD
    CONSTRAINT CK_V104_Ve_duyet_huy CHECK(
   (ma_yeu_cau_huy IS NULL AND trang_thai_duyet_huy IS NULL AND thoi_gian_yeu_cau_huy IS NULL
    AND ly_do_yeu_cau_huy IS NULL AND so_tien_hoan_du_kien IS NULL AND nguoi_duyet_huy_id IS NULL AND thoi_gian_duyet_huy IS NULL)
   OR (ma_yeu_cau_huy IS NOT NULL AND trang_thai_duyet_huy IS NOT NULL AND thoi_gian_yeu_cau_huy IS NOT NULL
    AND ly_do_yeu_cau_huy IS NOT NULL AND so_tien_hoan_du_kien IS NOT NULL AND so_tien_hoan_du_kien BETWEEN 0 AND gia_cuoi
    AND ((trang_thai_duyet_huy = ''PENDING'' AND trang_thai = ''ISSUED'' AND nguoi_duyet_huy_id IS NULL AND thoi_gian_duyet_huy IS NULL)
      OR (trang_thai_duyet_huy IN (''APPROVED'',''REJECTED'') AND nguoi_duyet_huy_id IS NOT NULL AND thoi_gian_duyet_huy IS NOT NULL
          AND (trang_thai_duyet_huy = ''REJECTED'' OR trang_thai = ''CANCELLED'')))))');
EXEC sys.sp_updateextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.4';
COMMIT;
