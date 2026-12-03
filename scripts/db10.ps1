param([ValidateSet('Prepare','MigrateTrial','MigrateLive','Inspect','CreateTests','SeedTests')][string]$Mode='Inspect')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$output=Join-Path $root 'target/db10'
New-Item -ItemType Directory -Path $output -Force | Out-Null
$stateFile=Join-Path $output 'database-state.json'
function Connect-Db([string]$database) {
 $b=[System.Data.SqlClient.SqlConnectionStringBuilder]::new()
 $b['Data Source']='localhost,1433'; $b['Initial Catalog']=$database
 $b['User ID']='sa'; $b['Password']=$env:DB_PASSWORD
 $b['Encrypt']=$true; $b['TrustServerCertificate']=$true; $b['Connect Timeout']=5
 $c=[System.Data.SqlClient.SqlConnection]::new($b.ConnectionString);$c.Open();return $c
}
function Execute-Sql($c,[string]$sql) {
 try {
  foreach($batch in [regex]::Split($sql,'(?im)^\s*GO\s*$')) {
   if([string]::IsNullOrWhiteSpace($batch)){continue}
   $q=$c.CreateCommand();$q.CommandTimeout=180;$q.CommandText=$batch;[void]$q.ExecuteNonQuery()
  }
 } catch {
  try{$rollback=$c.CreateCommand();$rollback.CommandText='IF XACT_STATE()<>0 ROLLBACK';[void]$rollback.ExecuteNonQuery()}catch{}
  throw
 }
}
function Read-Sql($c,[string]$sql) { $q=$c.CreateCommand();$q.CommandTimeout=180;$q.CommandText=$sql;$t=[System.Data.DataTable]::new();$t.Load($q.ExecuteReader());return ,$t }
function Apply-Migration([string]$database) {
 if($database -ne 'DatVeDuLich' -and $database -notmatch '^Db10Trial_[a-f0-9]{12}$'){throw 'Unexpected migration target'}
 $c=Connect-Db $database
 try {
  $version=Read-Sql $c "SELECT CAST(value AS NVARCHAR(30)) AS version FROM sys.extended_properties WHERE class=0 AND name='WebDuLich.SchemaVersion'"
  if($version.Rows.Count -gt 0 -and $version.Rows[0].version -eq '10.1'){Write-Output "Migration already applied: $database";return}
  if($database -eq 'DatVeDuLich'){ & (Join-Path $PSScriptRoot 'verify-db10.ps1') LiveGuard }
  Execute-Sql $c (Get-Content -LiteralPath (Join-Path $root 'src/main/resources/sql/migrations/V10__normalize_booking.sql') -Raw -Encoding utf8);Write-Output "Migration complete: $database"
 }finally{$c.Dispose()}
}
if($Mode -eq 'Prepare') {
 if(Test-Path -LiteralPath $stateFile){throw 'Backup state exists; inspect it instead of overwriting it'}
 $id=[Guid]::NewGuid().ToString('N').Substring(0,12)
 $archive=Join-Path $root "backups/db10/$id"
 New-Item -ItemType Directory -Path $archive -Force | Out-Null
 $state=@{Source='DatVeDuLich';Trial="Db10Trial_$id";Tests="Db10Tests_$id";Backup=(Join-Path $archive "DatVeDuLich_before_$id.bak")}
 $c=Connect-Db 'master'
 try {
  $path=$state.Backup.Replace("'","''")
  Execute-Sql $c "BACKUP DATABASE [DatVeDuLich] TO DISK=N'$path' WITH COPY_ONLY,CHECKSUM; RESTORE VERIFYONLY FROM DISK=N'$path' WITH CHECKSUM;"
  $files=Read-Sql $c "RESTORE FILELISTONLY FROM DISK=N'$path'"
  $moves=@();foreach($row in $files.Rows){$ext=if($row.Type -eq 'L'){'ldf'}else{'mdf'};$file=(Join-Path $output ($state.Trial+'_'+$row.FileId+'.'+$ext)).Replace("'","''");$logical=$row.LogicalName.Replace("'","''");$moves+="MOVE N'$logical' TO N'$file'"}
  Execute-Sql $c ("RESTORE DATABASE ["+$state.Trial+"] FROM DISK=N'$path' WITH "+($moves -join ',')+',RECOVERY,CHECKSUM;')
  $state|ConvertTo-Json|Set-Content -LiteralPath $stateFile -Encoding utf8
  Copy-Item -LiteralPath $stateFile -Destination (Join-Path $archive 'database-state.json')
  Write-Output "Verified backup: $($state.Backup)";Write-Output "Restored trial database: $($state.Trial)"
 } finally{$c.Dispose()}
 $source=Connect-Db 'DatVeDuLich'
 try {
  $tables=Read-Sql $source "SELECT name FROM sys.tables WHERE is_ms_shipped=0 AND name<>'sysdiagrams' ORDER BY name"
  foreach($row in $tables.Rows){$name=$row.name;if($name -notmatch '^[A-Za-z0-9_]+$'){throw 'Unexpected table name'};$data=Read-Sql $source "SELECT * FROM dbo.[$name]";$data|Export-Clixml -LiteralPath (Join-Path $output "before-$name.clixml")}
  (Read-Sql $source 'SELECT id,trang_thai,co_hen_tu_van FROM dbo.DonDatCho ORDER BY id') | Format-Table -AutoSize
 }finally{$source.Dispose()}
} elseif($Mode -eq 'MigrateTrial') {$state=Get-Content $stateFile -Raw|ConvertFrom-Json;Apply-Migration $state.Trial
} elseif($Mode -eq 'MigrateLive') {
 $state=Get-Content $stateFile -Raw|ConvertFrom-Json
 if(-not (Test-Path -LiteralPath (Join-Path $output 'trial-verified.txt'))){throw 'Verified trial evidence is required before live migration'}
 if(-not(Test-Path -LiteralPath $state.Backup)){throw 'Backup is missing'}
 Apply-Migration 'DatVeDuLich'
} elseif($Mode -eq 'SeedTests') {
 $state=Get-Content $stateFile -Raw|ConvertFrom-Json
 if($state.Tests -notmatch '^Db10Tests_[a-f0-9]{12}$'){throw 'Unexpected test database'}
 $c=Connect-Db $state.Tests
 try{Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/demo_round_trip.sql') -Raw -Encoding utf8)}finally{$c.Dispose()}
 Write-Output 'Seeded normalized inventory in the isolated test database only'
} elseif($Mode -eq 'CreateTests') {
 $state=Get-Content $stateFile -Raw|ConvertFrom-Json;$c=Connect-Db 'master'
 try{if($state.Tests -notmatch '^Db10Tests_[a-f0-9]{12}$'){throw 'Unexpected test DB'};Execute-Sql $c "CREATE DATABASE [$($state.Tests)]"}finally{$c.Dispose()}
 $c=Connect-Db $state.Tests;try{Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/schema.sql') -Raw -Encoding utf8)}finally{$c.Dispose()}
 Write-Output "Created isolated tests: $($state.Tests)"
} else {
 $c=Connect-Db 'DatVeDuLich';try{(Read-Sql $c "SELECT name FROM sys.tables WHERE is_ms_shipped=0 ORDER BY name")|Format-Table -AutoSize}finally{$c.Dispose()}
}
