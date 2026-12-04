SET XACT_ABORT ON;
BEGIN TRANSACTION;

DECLARE @version nvarchar(30) = (
    SELECT CAST(value AS nvarchar(30)) FROM sys.extended_properties
    WHERE class=0 AND name=N'WebDuLich.SchemaVersion'
);
IF @version=N'10.3' BEGIN COMMIT; RETURN; END;
IF ISNULL(@version,N'')<>N'10.2'
    THROW 51003, 'Expected schema 10.2 before applying V10.3.', 1;

ALTER TABLE dbo.HanhKhachDatCho ADD so_thu_tu_nguoi_di_kem INT NULL;
EXEC(N'ALTER TABLE dbo.HanhKhachDatCho WITH CHECK ADD
    CONSTRAINT FK_V103_HanhKhach_nguoi_di_kem FOREIGN KEY(don_dat_cho_id,so_thu_tu_nguoi_di_kem)
        REFERENCES dbo.HanhKhachDatCho(don_dat_cho_id,so_thu_tu),
    CONSTRAINT CK_V103_HanhKhach_nguoi_di_kem CHECK(so_thu_tu_nguoi_di_kem<>so_thu_tu);');

EXEC sys.sp_updateextendedproperty @name=N'WebDuLich.SchemaVersion',@value=N'10.3';
COMMIT;
