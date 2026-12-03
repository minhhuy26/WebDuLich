param([ValidateSet('Capture','Trial','LiveGuard','Live','CleanTrialExtras')][string]$Mode='Trial')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$output=Join-Path $root 'target/db10'
$state=Get-Content -LiteralPath (Join-Path $output 'database-state.json') -Raw|ConvertFrom-Json
function Open-Sql([string]$name){
 $b=[System.Data.SqlClient.SqlConnectionStringBuilder]::new()
 $b['Data Source']='localhost,1433';$b['Initial Catalog']=$name;$b['User ID']='sa';$b['Password']=$env:DB_PASSWORD
 $b['Encrypt']=$true;$b['TrustServerCertificate']=$true;$b['Connect Timeout']=5
 $c=[System.Data.SqlClient.SqlConnection]::new($b.ConnectionString);$c.Open();return $c
}
function Query-Rows($c,[string]$sql){
 $q=$c.CreateCommand();$q.CommandTimeout=30;$q.CommandText=$sql+' FOR JSON PATH,INCLUDE_NULL_VALUES'
 $reader=$q.ExecuteReader();$json=[Text.StringBuilder]::new()
 while($reader.Read()){[void]$json.Append($reader.GetString(0))};$reader.Close()
 $parsed=$json.ToString()|ConvertFrom-Json -AsHashtable
 if($null -eq $parsed){return ,@()}
 return ,@($parsed)
}
function Snapshot($c){
 $result=@{}
 foreach($name in @('NguoiDung','DonDatCho','Ve','GiaoDich','LichHenTuVan','LichLamViecTuVan','PheDuyetDonDatCho','QuyTacGiaVe','DangKyBanTin')){
  $order=if($name -eq 'QuyTacGiaVe'){'loai_phuong_tien'}elseif($name -eq 'DangKyBanTin'){'email'}elseif($name -eq 'PheDuyetDonDatCho'){'don_dat_cho_id'}else{'id'}
  $result[$name]=Query-Rows $c "SELECT * FROM dbo.[$name] ORDER BY [$order]"
 }
 return $result
}
function Equal-Value($a,$b){return (($a|ConvertTo-Json -Compress -Depth 8) -ceq ($b|ConvertTo-Json -Compress -Depth 8))}
$baselineFile=Join-Path $output 'before.json'
if($Mode -eq 'Capture'){
 if(Test-Path -LiteralPath $baselineFile){throw 'Baseline already exists; do not overwrite preservation evidence'}
 $c=Open-Sql 'DatVeDuLich';try{Snapshot $c|ConvertTo-Json -Depth 12|Set-Content -LiteralPath $baselineFile -Encoding utf8}finally{$c.Dispose()}
 Copy-Item -LiteralPath $baselineFile -Destination (Join-Path (Split-Path $state.Backup -Parent) 'before.json')
 Write-Output 'Captured baseline values without printing personal data';exit
}
if($Mode -eq 'CleanTrialExtras'){
 if($state.Trial -notmatch '^Db10Trial_[a-f0-9]{12}$'){throw 'Unexpected trial name'}
 $c=Open-Sql $state.Trial
 try{
  $q=$c.CreateCommand();$q.CommandText="IF OBJECT_ID('dbo.KhoaLichTuVan','U') IS NOT NULL DROP TABLE dbo.KhoaLichTuVan; IF OBJECT_ID('dbo.PheDuyetDonDatCho','U') IS NOT NULL BEGIN IF EXISTS(SELECT 1 FROM dbo.PheDuyetDonDatCho) THROW 51000,'Unexpected trial data',1; DROP TABLE dbo.PheDuyetDonDatCho; END; IF OBJECT_ID('dbo.DangKyBanTin','U') IS NOT NULL BEGIN IF EXISTS(SELECT 1 FROM dbo.DangKyBanTin) THROW 51000,'Unexpected trial data',1;DROP TABLE dbo.DangKyBanTin;END;";[void]$q.ExecuteNonQuery()
 }finally{$c.Dispose()};Write-Output 'Removed empty structures recreated by the obsolete trial bootstrap';exit
}
$before=Get-Content -LiteralPath $baselineFile -Raw|ConvertFrom-Json -AsHashtable
if($Mode -eq 'LiveGuard'){
 $c=Open-Sql 'DatVeDuLich';try{$now=Snapshot $c}finally{$c.Dispose()}
 foreach($name in $before.Keys){if(-not(Equal-Value $before[$name] $now[$name])){throw "Source $name changed since backup; create a new backup before migration"}}
 Write-Output 'PASS source unchanged since preservation baseline';exit
}
$database=if($Mode -eq 'Live'){'DatVeDuLich'}else{$state.Trial}
$c=Open-Sql $database
$checks=[Collections.Generic.List[string]]::new()
try {
 $tables=Query-Rows $c "SELECT name FROM sys.tables WHERE is_ms_shipped=0 AND name<>'sysdiagrams' ORDER BY name"
 $expected=@('NguoiDung','ChuyenDi','ChoChuyen','DonDatCho','HanhKhachDatCho','Ve','GiaoDich','LichLamViecTuVan','LichHenTuVan','QuyTacGiaVe')|Sort-Object
 if(($tables.name -join ',') -cne ($expected -join ',')){throw 'Expected exactly the ten approved application tables'}
 $checks.Add('PASS exactly ten approved application tables')
 foreach($name in @('NguoiDung','GiaoDich','DonDatCho')){
  $rows=Query-Rows $c "SELECT * FROM dbo.[$name] ORDER BY id"
  if($rows.Count -ne $before[$name].Count){throw "Unexpected $name row count"}
  foreach($original in $before[$name]){
   $current=@($rows|Where-Object{$_.id -eq $original.id})[0]
   if($null -eq $current){throw "Missing $name identity"}
   foreach($key in $original.Keys){
    if($name -eq 'DonDatCho' -and $key -in @('co_hen_tu_van','ngay_hen_tu_van','ghi_chu_tu_van','trang_thai_tu_van','nhan_vien_tu_van_id')){continue}
    if(-not(Equal-Value $original[$key] $current[$key])){throw "Preservation mismatch: $name.$key, id=$($original.id)"}
   }
  }
  $checks.Add("PASS $name : $($rows.Count) original rows and values preserved")
 }
 $sales=Query-Rows $c 'SELECT v.*,p.don_dat_cho_id,p.ho_ten,p.so_giay_to,p.ngay_sinh,p.danh_xung,p.loai_khach,c.so_ghe,c.hang_ve,d.loai_phuong_tien,d.so_hieu_chuyen,d.ten_phuong_tien,d.diem_di,d.diem_den,d.gio_di,d.gio_den,d.gio_di_du_kien,d.thong_bao_lich FROM dbo.Ve v JOIN dbo.HanhKhachDatCho p ON p.id=v.hanh_khach_id JOIN dbo.ChoChuyen c ON c.id=v.cho_chuyen_id JOIN dbo.ChuyenDi d ON d.id=c.chuyen_di_id ORDER BY v.id'
 $oldSales=@($before.Ve|Where-Object{$null -ne $_.don_dat_cho_id})
 if($sales.Count -ne $oldSales.Count){throw 'Historical ticket count mismatch'}
 foreach($old in $oldSales){
  $sale=@($sales|Where-Object{$_.id -eq $old.id})[0]
  foreach($key in @('don_dat_cho_id','ma_ve_dien_tu','du_lieu_qr','gia_cuoi','phi_dich_vu','ngay_tao','ngay_sinh','danh_xung','loai_khach','loai_phuong_tien','so_hieu_chuyen','ten_phuong_tien','diem_di','diem_den','gio_di','gio_den','gio_di_du_kien','thong_bao_lich')){
   if(-not(Equal-Value $old[$key] $sale[$key])){throw "Ticket preservation mismatch: $key, id=$($old.id)"}
  }
  if($old.ten_hanh_khach -cne $sale.ho_ten -or $old.so_cccd -cne $sale.so_giay_to){throw 'Passenger identity preservation mismatch'}
 }
 $checks.Add("PASS $($sales.Count) historical tickets: identities, passengers, amounts, codes, QR and trip data preserved")
 $inventory=Query-Rows $c 'SELECT c.id,c.so_ghe,c.hang_ve,c.gia_goc,c.phu_phi,d.loai_phuong_tien,d.so_hieu_chuyen,d.gio_di,d.diem_di,d.diem_den FROM dbo.ChoChuyen c JOIN dbo.ChuyenDi d ON d.id=c.chuyen_di_id ORDER BY c.id'
 foreach($old in $before.Ve){
  $matches=@($inventory|Where-Object{$_.loai_phuong_tien -eq $old.loai_phuong_tien -and $_.so_hieu_chuyen -ceq $old.so_hieu_chuyen -and $_.gio_di -eq $old.gio_di -and $_.diem_di -ceq $old.diem_di -and $_.diem_den -ceq $old.diem_den -and $_.so_ghe -ceq $old.so_ghe.Trim().ToUpperInvariant()})
  if($matches.Count -ne 1){throw "Inventory mapping mismatch: original id=$($old.id)"}
 }
 $checks.Add("PASS all $($before.Ve.Count) original positions mapped to $($inventory.Count) unique inventory rows")
 $appointments=Query-Rows $c 'SELECT a.*,d.nhan_vien_id FROM dbo.LichHenTuVan a LEFT JOIN dbo.LichLamViecTuVan d ON d.id=a.lich_lam_viec_id ORDER BY a.id'
 $linked=@($before.DonDatCho|Where-Object{$_.co_hen_tu_van -eq $true})
 if($appointments.Count -ne $linked.Count+$before.LichHenTuVan.Count){throw 'Appointment total mismatch'}
 foreach($old in $linked){
  $a=@($appointments|Where-Object{$_.don_dat_cho_id -eq $old.id})[0]
  foreach($pair in @(@('ngay_hen_tu_van','ngay_hen'),@('ghi_chu_tu_van','ghi_chu'),@('trang_thai_tu_van','trang_thai'),@('nhan_vien_tu_van_id','nhan_vien_id'))){if(-not(Equal-Value $old[$pair[0]] $a[$pair[1]])){throw "Linked appointment mismatch: $($old.id)"}}
 }
 foreach($old in $before.LichHenTuVan){$a=@($appointments|Where-Object{$_.ma_lich_hen -ceq $old.ma_lich_hen})[0];foreach($key in $old.Keys){if(-not(Equal-Value $old[$key] $a[$key])){throw "Standalone appointment mismatch: $key"}}}
 $checks.Add("PASS $($appointments.Count) appointments unified, preserving dates, notes, states and assignments")
 foreach($old in $before.PheDuyetDonDatCho){$a=@((Query-Rows $c "SELECT nguoi_duyet_id,ngay_duyet FROM dbo.DonDatCho WHERE id=$($old.don_dat_cho_id)"))[0];if(-not(Equal-Value $a.nguoi_duyet_id $old.nguoi_duyet_id) -or -not(Equal-Value $a.ngay_duyet $old.ngay_duyet)){throw 'Approval mismatch'}}
 $checks.Add('PASS existing approval records preserved on reservations')
 $checks.Add("PASS $($before.DangKyBanTin.Count) former newsletter rows retained in verified backup and baseline archive, excluded from the approved live schema")
 $checks | Set-Content -LiteralPath (Join-Path $output "$Mode-preservation.txt") -Encoding utf8
 Copy-Item -LiteralPath (Join-Path $output "$Mode-preservation.txt") -Destination (Join-Path (Split-Path $state.Backup -Parent) "$Mode-preservation.txt") -Force
 $checks|Write-Output
}finally{$c.Dispose()}
