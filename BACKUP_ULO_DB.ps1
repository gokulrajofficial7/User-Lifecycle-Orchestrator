# Safe non-destructive MySQL backup script for ulo_db.
# Never exposes passwords on the command line or commits dumps to Git.
$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$BackupDir = Join-Path $RepoRoot 'backups'
New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null

$Mysqldump = Get-ChildItem 'C:\Program Files\MySQL' -Recurse -Filter 'mysqldump.exe' -ErrorAction SilentlyContinue |
  Select-Object -First 1 -ExpandProperty FullName
if (-not $Mysqldump) {
  throw 'mysqldump.exe not found under C:\Program Files\MySQL.'
}

$DbHost = if ($env:DB_HOST) { $env:DB_HOST } else { '127.0.0.1' }
$DbPort = if ($env:DB_PORT) { $env:DB_PORT } else { '3306' }
$DbName = if ($env:MYSQL_DATABASE) { $env:MYSQL_DATABASE } else { 'ulo_db' }
$DbUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'ulo_user' }
$DbPass = $env:DB_PASSWORD

if (-not $DbPass) {
  $secPass = Read-Host "Enter MySQL password for $DbUser@$DbHost" -AsSecureString
  $DbPass = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secPass))
}

$Timestamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$OutFile = Join-Path $BackupDir "ulo_db_$Timestamp.sql"
$DefaultsFile = [System.IO.Path]::GetTempFileName()

try {
  @(
    '[client]'
    "user=$DbUser"
    "password=$DbPass"
    "host=$DbHost"
    "port=$DbPort"
  ) | Set-Content -Path $DefaultsFile -Encoding ASCII

  & $Mysqldump "--defaults-extra-file=$DefaultsFile" --single-transaction --routines --triggers $DbName |
    Set-Content -Path $OutFile -Encoding UTF8

  if ($LASTEXITCODE -ne 0) {
    throw "mysqldump exited with code $LASTEXITCODE"
  }
  Write-Host "Backup created successfully: $OutFile" -ForegroundColor Green
} finally {
  Remove-Item -Path $DefaultsFile -Force -ErrorAction SilentlyContinue
}
