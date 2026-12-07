-- Preserve the original amounts on every existing order and ticket.
SET XACT_ABORT ON;
BEGIN TRANSACTION;
DECLARE @version NVARCHAR(30) = (
    SELECT CAST(value AS NVARCHAR(30)) FROM sys.extended_properties
    WHERE class=0 AND name=N'WebDuLich.SchemaVersion'
);
IF @version=N'10.5' BEGIN COMMIT; RETURN; END;
IF COALESCE(@version,N'')<>N'10.4'
    THROW 51005, 'Expected schema 10.4 before applying V10.5.', 1;

ALTER TABLE dbo.DonDatCho ADD ty_le_giam_gia INT NOT NULL CONSTRAINT DF_V105_DonDatCho_ty_le_giam DEFAULT 0;
ALTER TABLE dbo.Ve ADD giam_gia DECIMAL(18,2) NOT NULL CONSTRAINT DF_V105_Ve_giam_gia DEFAULT 0;
ALTER TABLE dbo.Ve DROP CONSTRAINT CK_V10_Ve_tien;
EXEC(N'ALTER TABLE dbo.DonDatCho ADD CONSTRAINT CK_V105_DonDatCho_ty_le_giam CHECK(ty_le_giam_gia BETWEEN 0 AND 100);
ALTER TABLE dbo.Ve ADD CONSTRAINT CK_V105_Ve_tien CHECK(giam_gia BETWEEN 0 AND gia_goc_ap_dung
    AND gia_cuoi=gia_goc_ap_dung-giam_gia+phi_dich_vu+phu_phi+phi_hanh_ly);');
EXEC sys.sp_updateextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.5';
COMMIT;
