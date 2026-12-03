param([ValidateSet('Prepare','Trial','VerifyTrial','CreateTests','SeedPreview','MigrateLive','VerifyLive')][string]$Mode='Prepare')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$folder=Join-Path $root 'backups/booking-flow-10.2'
$manifest=Join-Path $folder 'state.json'
function Connect-Db([string]$database) {
 $b=[System.Data.SqlClient.SqlConnectionStringBuilder]::new()
 $b['Data Source']='localhost,1433';$b['Initial Catalog']=$database;$b['User ID']='sa';$b['Password']=$env:DB_PASSWORD
 $b['Encrypt']=$true;$b['TrustServerCertificate']=$true;$b['Connect Timeout']=5
 $c=[System.Data.SqlClient.SqlConnection]::new($b.ConnectionString);$c.Open();return $c
}
function Execute-Sql($c,[string]$sql) {
 $q=$c.CreateCommand();$q.CommandTimeout=180
 foreach($batch in [regex]::Split($sql,'(?im)^\s*GO\s*$')) {if(-not [string]::IsNullOrWhiteSpace($batch)){$q.CommandText=$batch;[void]$q.ExecuteNonQuery()}}
}
function Rows($c,[string]$sql) {
 $q=$c.CreateCommand();$q.CommandText=$sql;$q.CommandTimeout=60
 $t=[System.Data.DataTable]::new();$t.Load($q.ExecuteReader());return ,$t
}
function Json-Rows($c,[string]$sql) {
 $q=$c.CreateCommand();$q.CommandText=$sql;$q.CommandTimeout=60;$reader=$q.ExecuteReader()
 try{$text=[System.Text.StringBuilder]::new();while($reader.Read()){[void]$text.Append($reader.GetString(0))};return $text.ToString()}finally{$reader.Dispose()}
}
function Capture($c) {
 $snapshot=@{}
 foreach($row in (Rows $c "SELECT name FROM sys.tables WHERE is_ms_shipped=0 AND name<>'sysdiagrams' ORDER BY name").Rows) {
  $name=$row.name;if($name -notmatch '^[A-Za-z0-9_]+$'){throw 'Unexpected table'}
  $columns=@((Rows $c "SELECT name FROM sys.columns WHERE object_id=OBJECT_ID('dbo.$name') ORDER BY column_id").Rows|ForEach-Object{'['+$_.name+']'}) -join ','
  $key=if($name -eq 'QuyTacGiaVe'){'loai_phuong_tien'}else{'id'}
  $snapshot[$name]=@{Columns=$columns;Key=$key;Json=(Json-Rows $c "SELECT $columns FROM dbo.[$name] ORDER BY [$key] FOR JSON PATH,INCLUDE_NULL_VALUES")}
 }
 return $snapshot
}
function Verify($c,$snapshot) {
 foreach($name in $snapshot.Keys) {
  $item=$snapshot[$name];$actual=Json-Rows $c "SELECT $($item.Columns) FROM dbo.[$name] ORDER BY [$($item.Key)] FOR JSON PATH,INCLUDE_NULL_VALUES"
  if($actual -cne $item.Json){throw "Existing data changed in $name; migration stopped"}
 }
 $tables=Rows $c "SELECT name FROM sys.tables WHERE is_ms_shipped=0 AND name<>'sysdiagrams'"
 if($tables.Rows.Count -ne 10){throw 'Expected exactly ten application tables'}
 if((Rows $c 'DBCC CHECKCONSTRAINTS WITH ALL_CONSTRAINTS').Rows.Count -ne 0){throw 'Constraint violation'}
 Write-Output 'PASS all original columns, identities, values, ticket QR and transactions unchanged; ten tables; constraints valid'
}
if($Mode -eq 'Prepare') {
 if(Test-Path -LiteralPath $manifest){throw 'Existing run: reuse its manifest instead of overwriting the backup'}
 New-Item -ItemType Directory -Path $folder -Force | Out-Null
 $id=[Guid]::NewGuid().ToString('N').Substring(0,12)
 $state=@{Trial="BookingTrial_$id";Tests="Db10Tests_$id";Backup=(Join-Path $folder "DatVeDuLich_before_$id.bak")}
 $c=Connect-Db 'master'
 try {
  $path=$state.Backup.Replace("'","''")
  Execute-Sql $c "BACKUP DATABASE [DatVeDuLich] TO DISK=N'$path' WITH COPY_ONLY,CHECKSUM; RESTORE VERIFYONLY FROM DISK=N'$path' WITH CHECKSUM;"
  $files=Rows $c "RESTORE FILELISTONLY FROM DISK=N'$path'";$moves=@()
  foreach($row in $files.Rows){$ext=if($row.Type -eq 'L'){'ldf'}else{'mdf'};$file=(Join-Path $folder ($state.Trial+'_'+$row.FileId+'.'+$ext)).Replace("'","''");$logical=$row.LogicalName.Replace("'","''");$moves+="MOVE N'$logical' TO N'$file'"}
  Execute-Sql $c ("RESTORE DATABASE ["+$state.Trial+"] FROM DISK=N'$path' WITH "+($moves -join ',')+',RECOVERY,CHECKSUM;')
 }finally{$c.Dispose()}
 $c=Connect-Db $state.Trial;try{Capture $c | Export-Clixml -LiteralPath (Join-Path $folder 'baseline.clixml')}finally{$c.Dispose()}
 $state|ConvertTo-Json|Set-Content -LiteralPath $manifest -Encoding utf8
 Write-Output 'PASS checksum backup, RESTORE VERIFYONLY, isolated restore and baseline snapshot'
} else {
 $state=Get-Content -LiteralPath $manifest -Raw|ConvertFrom-Json
 if($state.Trial -notmatch '^BookingTrial_[a-f0-9]{12}$' -or $state.Tests -notmatch '^Db10Tests_[a-f0-9]{12}$'){throw 'Unexpected isolated database name'}
 $snapshot=Import-Clixml -LiteralPath (Join-Path $folder 'baseline.clixml')
 if($Mode -eq 'SeedPreview') {
  $c=Connect-Db $state.Tests
  try {
   Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/data.sql') -Raw -Encoding utf8)
   Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/demo_round_trip.sql') -Raw -Encoding utf8)
  }finally{$c.Dispose()}
  Write-Output 'PASS demo fixtures added to isolated test database only'
 } elseif($Mode -eq 'CreateTests') {
  $c=Connect-Db 'master';try{Execute-Sql $c "CREATE DATABASE [$($state.Tests)]"}finally{$c.Dispose()}
  $c=Connect-Db $state.Tests;try{Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/schema.sql') -Raw -Encoding utf8)}finally{$c.Dispose()}
  Write-Output 'PASS isolated fresh test database created'
 } else {
  $target=if($Mode -in @('MigrateLive','VerifyLive')){'DatVeDuLich'}else{$state.Trial}
  $c=Connect-Db $target
  try {
   if($Mode -in @('Trial','MigrateLive')) {
    Verify $c $snapshot
    if($Mode -eq 'MigrateLive') {
     if(-not(Test-Path -LiteralPath (Join-Path $folder 'trial-verified.txt'))){throw 'Trial test and browser evidence required'}
     if(-not(Test-Path -LiteralPath $state.Backup)){throw 'Backup missing'}
    }
    Execute-Sql $c (Get-Content (Join-Path $root 'src/main/resources/sql/migrations/V10_2__booking_party_and_request.sql') -Raw -Encoding utf8)
   }
   Verify $c $snapshot
   Write-Output "PASS $target verified"
  }finally{$c.Dispose()}
 }
}
