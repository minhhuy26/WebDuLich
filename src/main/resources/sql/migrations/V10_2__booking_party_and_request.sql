-- Additive migration. Back up, restore to a trial DB, and verify before applying live.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @version NVARCHAR(30)=(SELECT CAST(value AS NVARCHAR(30)) FROM sys.extended_properties WHERE class=0 AND name='WebDuLich.SchemaVersion');
IF @version='10.2' BEGIN COMMIT; RETURN; END;
IF @version IS NULL OR @version<>'10.1' THROW 51002,'Expected schema 10.1. No data has been changed.',1;
ALTER TABLE dbo.DonDatCho ADD ma_yeu_cau VARCHAR(36) NULL,bam_yeu_cau VARCHAR(64) NULL;
EXEC(N'ALTER TABLE dbo.DonDatCho ADD CONSTRAINT CK_V102_Request CHECK(
 (ma_yeu_cau IS NULL AND bam_yeu_cau IS NULL) OR
 (ma_yeu_cau IS NOT NULL AND bam_yeu_cau IS NOT NULL AND nguoi_dung_id IS NOT NULL))');
EXEC(N'CREATE UNIQUE INDEX UQ_V102_Request ON dbo.DonDatCho(nguoi_dung_id,ma_yeu_cau) WHERE ma_yeu_cau IS NOT NULL');
ALTER TABLE dbo.Ve ADD ve_nguoi_di_kem_id BIGINT NULL;
CREATE UNIQUE INDEX UQ_V102_Ve_parent ON dbo.Ve(id,cho_chuyen_id,chieu_ve);
EXEC(N'ALTER TABLE dbo.Ve ADD CONSTRAINT FK_V102_Ve_companion FOREIGN KEY(ve_nguoi_di_kem_id,cho_chuyen_id,chieu_ve) REFERENCES dbo.Ve(id,cho_chuyen_id,chieu_ve)');
EXEC(N'ALTER TABLE dbo.Ve ADD CONSTRAINT CK_V102_Ve_companion CHECK(ve_nguoi_di_kem_id IS NULL OR ve_nguoi_di_kem_id<>id)');
DROP INDEX UQ_V10_Ve_cho_dang_chiem ON dbo.Ve;
EXEC(N'CREATE UNIQUE INDEX UQ_V10_Ve_cho_dang_chiem ON dbo.Ve(cho_chuyen_id) WHERE ve_nguoi_di_kem_id IS NULL AND trang_thai IN (''HELD'',''ISSUED'')');
EXEC sys.sp_updateextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.2';
COMMIT;
