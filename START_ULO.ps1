# ULO Startup Script (Windows PowerShell)
# Starts Spring Boot backend (8080) and Vite frontend (5173) in separate terminals.
$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$PidFile = Join-Path $RepoRoot '.ulo-pids.json'

function Assert-Command($Name) {
  if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
    throw "Required tool '$Name' was not found on PATH."
  }
}

Assert-Command 'java'
Assert-Command 'node'
Assert-Command 'npm'

$Mvnw = Join-Path $RepoRoot 'backend\mvnw.cmd'
if (-not (Test-Path $Mvnw)) {
  throw "Maven wrapper not found at $Mvnw"
}

$mysqlUp = Test-NetConnection -ComputerName '127.0.0.1' -Port 3306 -InformationLevel Quiet
if (-not $mysqlUp) {
  throw 'MySQL is not reachable on 127.0.0.1:3306. Start MySQL97 service before running ULO.'
}

$EnvFile = Join-Path $RepoRoot '.env'
if (Test-Path $EnvFile) {
  Get-Content $EnvFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith('#') -and $line.Contains('=')) {
      $idx = $line.IndexOf('=')
      $key = $line.Substring(0, $idx).Trim()
      $val = $line.Substring($idx + 1).Trim().Trim('"').Trim("'")
      if ($key -and -not [Environment]::GetEnvironmentVariable($key, 'Process')) {
        [Environment]::SetEnvironmentVariable($key, $val, 'Process')
      }
    }
  }
}

if (-not $env:JWT_SECRET) {
  $env:JWT_SECRET = 'technova-local-mysql-demo-jwt-secret-key-at-least-64-characters-long'
}
if (-not $env:SPRING_PROFILES_ACTIVE) {
  $env:SPRING_PROFILES_ACTIVE = 'mysql'
}
if (-not $env:CORS_ALLOWED_ORIGINS) {
  $env:CORS_ALLOWED_ORIGINS = 'http://localhost:5173'
}
if (-not $env:DEMO_SEED_ENABLED) {
  $env:DEMO_SEED_ENABLED = 'true'
}
if (-not $env:ULO_CONNECTORS_SIMULATED_MODE) {
  $env:ULO_CONNECTORS_SIMULATED_MODE = 'true'
}

if (-not $env:DEMO_ADMIN_PASSWORD) {
  $secAdmin = Read-Host 'Enter local demo HR_ADMIN password (for orchestrator.hr.demo@gmail.com)' -AsSecureString
  $env:DEMO_ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secAdmin))
}
if (-not $env:DEMO_MANAGER_PASSWORD) {
  $secMgr = Read-Host 'Enter local demo MANAGER password (for orchestrator.manager.demo@gmail.com)' -AsSecureString
  $env:DEMO_MANAGER_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secMgr))
}

$backendProc = Start-Process -FilePath 'powershell.exe' -ArgumentList @(
  '-NoExit',
  '-Command',
  "Set-Location '$RepoRoot\backend'; .\mvnw.cmd spring-boot:run"
) -PassThru

$frontendProc = Start-Process -FilePath 'powershell.exe' -ArgumentList @(
  '-NoExit',
  '-Command',
  "Set-Location '$RepoRoot\frontend'; npm run dev"
) -PassThru

@{
  backendPid = $backendProc.Id
  frontendPid = $frontendProc.Id
  startedAt = (Get-Date).ToString('o')
} | ConvertTo-Json | Set-Content -Path $PidFile -Encoding UTF8

Write-Host 'ULO startup launched:' -ForegroundColor Green
Write-Host '  Backend : http://localhost:8080'
Write-Host '  Frontend: http://localhost:5173/login'
Write-Host "  PIDs saved to $PidFile (use .\STOP_ULO.ps1 to stop)."
