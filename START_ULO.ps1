<#
.SYNOPSIS
  Starts User Lifecycle Orchestrator (MySQL-backed Spring Boot backend + Vite frontend)
  with port-ownership checks, readiness polling, and process-tree tracking.
#>
param(
  [int]$BackendTimeoutSeconds = 90,
  [int]$FrontendTimeoutSeconds = 30,
  [string]$MysqlHost = '127.0.0.1',
  [int]$MysqlPort = 3306,
  [int]$BackendPort = 8080,
  [int]$FrontendPort = 5173,
  [switch]$NonInteractive
)

$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$PidFile = Join-Path $RepoRoot '.ulo-pids.json'
$LogDir = Join-Path $RepoRoot 'logs'
$BackendLog = Join-Path $LogDir 'ulo-backend.log'
$BackendErrLog = Join-Path $LogDir 'ulo-backend.err.log'
$FrontendLog = Join-Path $LogDir 'ulo-frontend.log'
$FrontendErrLog = Join-Path $LogDir 'ulo-frontend.err.log'

New-Item -ItemType Directory -Force -Path $LogDir | Out-Null

function Assert-Command($Name) {
  if (-not (Get-Command $Name -ErrorAction SilentlyContinue)) {
    throw "Required tool '$Name' was not found on PATH. Install it and retry."
  }
}

function Stop-ProcessTreeSafely([int]$ProcessId) {
  if ($ProcessId -le 0) { return }
  $proc = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
  if ($proc) {
    & taskkill /PID $ProcessId /T /F *> $null
  }
}

function Get-ListeningPid([int]$Port) {
  $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($conn) { return [int]$conn.OwningProcess }
  return $null
}

function Test-UloBackendHealth([int]$Port) {
  try {
    $resp = Invoke-WebRequest -Uri "http://localhost:$Port/api/v1/health" -UseBasicParsing -TimeoutSec 3
    if ($resp.StatusCode -eq 200) {
      $json = $resp.Content | ConvertFrom-Json
      return $json
    }
  } catch {
    return $null
  }
  return $null
}

function Show-SafeLogTail([string[]]$Paths, [int]$Lines = 25) {
  foreach ($p in $Paths) {
    if ($p -and (Test-Path $p)) {
      $content = Get-Content -Path $p -Tail $Lines -ErrorAction SilentlyContinue
      if ($content) {
        Write-Host "--- Last $Lines lines of $p ---" -ForegroundColor Yellow
        $content | ForEach-Object {
          if ($_ -notmatch '(?i)(password|secret|token|authorization)\s*[:=]') {
            Write-Host $_
          }
        }
      }
    }
  }
}

# 1. Tooling checks
Assert-Command 'java'
Assert-Command 'node'
Assert-Command 'npm'

$Mvnw = Join-Path $RepoRoot 'backend\mvnw.cmd'
if (-not (Test-Path $Mvnw)) {
  throw "Maven wrapper not found at $Mvnw"
}

# 2. Check MySQL availability without modifying database contents
$mysqlUp = Test-NetConnection -ComputerName $MysqlHost -Port $MysqlPort -InformationLevel Quiet -WarningAction SilentlyContinue
if (-not $mysqlUp) {
  Write-Host "ERROR: MySQL is not reachable on ${MysqlHost}:${MysqlPort}." -ForegroundColor Red
  Write-Host 'Recovery: Start the MySQL Windows service (e.g. Start-Service MySQL* or MySQL Workbench/CLI) and re-run .\START_ULO.ps1.' -ForegroundColor Yellow
  exit 1
}

# 3. Load .env without overwriting already-set process environment variables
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
$env:SPRING_PROFILES_ACTIVE = 'mysql'
if (-not $env:CORS_ALLOWED_ORIGINS) {
  $env:CORS_ALLOWED_ORIGINS = "http://localhost:$FrontendPort"
}
if (-not $env:DEMO_SEED_ENABLED) {
  $env:DEMO_SEED_ENABLED = 'true'
}
if (-not $env:ULO_CONNECTORS_SIMULATED_MODE) {
  $env:ULO_CONNECTORS_SIMULATED_MODE = 'true'
}

if (-not $NonInteractive) {
  if (-not $env:DEMO_ADMIN_PASSWORD) {
    $secAdmin = Read-Host 'Enter local demo HR_ADMIN password (for orchestrator.hr.demo@gmail.com, or press Enter if already seeded)' -AsSecureString
    $env:DEMO_ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secAdmin))
  }
  if (-not $env:DEMO_MANAGER_PASSWORD) {
    $secMgr = Read-Host 'Enter local demo MANAGER password (for orchestrator.manager.demo@gmail.com, or press Enter if already seeded)' -AsSecureString
    $env:DEMO_MANAGER_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secMgr))
  }
}

# 4. Check Backend Port Ownership & Reuse Healthy ULO Backend
$backendWrapperPid = $null
$backendListenPid = Get-ListeningPid -Port $BackendPort
if ($backendListenPid) {
  $health = Test-UloBackendHealth -Port $BackendPort
  if ($health -and $health.ready -eq $true -and ($health.profile -match 'mysql')) {
    Write-Host "Reusing healthy ULO backend already running on port $BackendPort (PID $backendListenPid, profile=$($health.profile))." -ForegroundColor Cyan
  } else {
    $procInfo = Get-CimInstance Win32_Process -Filter "ProcessId=$backendListenPid" -ErrorAction SilentlyContinue
    $procName = if ($procInfo) { $procInfo.Name } else { 'unknown' }
    Write-Host "ERROR: Port $BackendPort is already occupied by PID $backendListenPid ($procName), which is not a healthy ULO mysql backend." -ForegroundColor Red
    Write-Host "Recovery: Inspect or stop PID $backendListenPid if safe (Stop-Process -Id $backendListenPid), or free port $BackendPort and retry." -ForegroundColor Yellow
    exit 1
  }
} else {
  Write-Host "Starting ULO backend on port $BackendPort with profile 'mysql'..." -ForegroundColor Cyan
  Remove-Item -Path $BackendLog, $BackendErrLog -Force -ErrorAction SilentlyContinue

  $backendProc = Start-Process -FilePath 'cmd.exe' `
    -ArgumentList @('/c', "`"$Mvnw`" spring-boot:run -Dspring-boot.run.arguments=--server.port=$BackendPort") `
    -WorkingDirectory (Join-Path $RepoRoot 'backend') `
    -RedirectStandardOutput $BackendLog `
    -RedirectStandardError $BackendErrLog `
    -WindowStyle Hidden `
    -PassThru
  $backendWrapperPid = $backendProc.Id

  $deadline = (Get-Date).AddSeconds($BackendTimeoutSeconds)
  $readyHealth = $null
  while ((Get-Date) -lt $deadline) {
    if ($backendProc.HasExited) {
      Write-Host "ERROR: ULO backend exited prematurely with code $($backendProc.ExitCode)." -ForegroundColor Red
      Show-SafeLogTail -Paths @($BackendLog, $BackendErrLog)
      Write-Host "Recovery: Check $BackendLog and verify MySQL credentials/schema before retrying." -ForegroundColor Yellow
      exit 1
    }
    $health = Test-UloBackendHealth -Port $BackendPort
    if ($health -and $health.ready -eq $true) {
      $readyHealth = $health
      break
    }
    Start-Sleep -Seconds 1
  }

  if (-not $readyHealth) {
    Write-Host "ERROR: ULO backend did not become ready within $BackendTimeoutSeconds seconds." -ForegroundColor Red
    Stop-ProcessTreeSafely -ProcessId $backendWrapperPid
    Show-SafeLogTail -Paths @($BackendLog, $BackendErrLog)
    Write-Host "Recovery: Inspect $BackendLog and $BackendErrLog, ensure MySQL is responsive, and retry." -ForegroundColor Yellow
    exit 1
  }

  $backendListenPid = Get-ListeningPid -Port $BackendPort
  Write-Host "Backend ready on http://localhost:$BackendPort (PID $backendListenPid, profile=$($readyHealth.profile), db=$($readyHealth.database))." -ForegroundColor Green
}

# 5. Check Frontend Port Ownership & Start Vite Only After Backend Readiness
$frontendWrapperPid = $null
$frontendListenPid = Get-ListeningPid -Port $FrontendPort
if ($frontendListenPid) {
  try {
    $feResp = Invoke-WebRequest -Uri "http://localhost:$FrontendPort" -UseBasicParsing -TimeoutSec 3
    if ($feResp.StatusCode -eq 200) {
      Write-Host "Reusing ULO frontend already running on port $FrontendPort (PID $frontendListenPid)." -ForegroundColor Cyan
    }
  } catch {
    $procInfo = Get-CimInstance Win32_Process -Filter "ProcessId=$frontendListenPid" -ErrorAction SilentlyContinue
    $procName = if ($procInfo) { $procInfo.Name } else { 'unknown' }
    Write-Host "ERROR: Port $FrontendPort is occupied by PID $frontendListenPid ($procName) and is not responding as ULO frontend." -ForegroundColor Red
    Write-Host "Recovery: Free port $FrontendPort and re-run .\START_ULO.ps1." -ForegroundColor Yellow
    exit 1
  }
} else {
  Write-Host "Starting ULO frontend on port $FrontendPort..." -ForegroundColor Cyan
  Remove-Item -Path $FrontendLog, $FrontendErrLog -Force -ErrorAction SilentlyContinue

  $frontendProc = Start-Process -FilePath 'cmd.exe' `
    -ArgumentList @('/c', "npm run dev -- --port $FrontendPort --strictPort") `
    -WorkingDirectory (Join-Path $RepoRoot 'frontend') `
    -RedirectStandardOutput $FrontendLog `
    -RedirectStandardError $FrontendErrLog `
    -WindowStyle Hidden `
    -PassThru
  $frontendWrapperPid = $frontendProc.Id

  $feDeadline = (Get-Date).AddSeconds($FrontendTimeoutSeconds)
  $feReady = $false
  while ((Get-Date) -lt $feDeadline) {
    if ($frontendProc.HasExited) {
      Write-Host "ERROR: ULO frontend exited prematurely with code $($frontendProc.ExitCode)." -ForegroundColor Red
      Show-SafeLogTail -Paths @($FrontendLog, $FrontendErrLog)
      exit 1
    }
    try {
      $feResp = Invoke-WebRequest -Uri "http://localhost:$FrontendPort" -UseBasicParsing -TimeoutSec 2
      if ($feResp.StatusCode -eq 200) {
        $feReady = $true
        break
      }
    } catch {
      # keep waiting
    }
    Start-Sleep -Seconds 1
  }

  if (-not $feReady) {
    Write-Host "ERROR: ULO frontend did not become ready within $FrontendTimeoutSeconds seconds." -ForegroundColor Red
    Stop-ProcessTreeSafely -ProcessId $frontendWrapperPid
    Show-SafeLogTail -Paths @($FrontendLog, $FrontendErrLog)
    exit 1
  }

  $frontendListenPid = Get-ListeningPid -Port $FrontendPort
  Write-Host "Frontend ready on http://localhost:$FrontendPort (PID $frontendListenPid)." -ForegroundColor Green
}

# 6. Persist PIDs safely for STOP_ULO.ps1
@{
  backendWrapperPid  = $backendWrapperPid
  backendPid         = $backendListenPid
  frontendWrapperPid = $frontendWrapperPid
  frontendPid        = $frontendListenPid
  backendPort        = $BackendPort
  frontendPort       = $FrontendPort
  profile            = 'mysql'
  backendLog         = $BackendLog
  frontendLog        = $FrontendLog
  startedAt          = (Get-Date).ToString('o')
} | ConvertTo-Json | Set-Content -Path $PidFile -Encoding UTF8

Write-Host ''
Write-Host 'ULO startup verified and ready:' -ForegroundColor Green
Write-Host "  Frontend : http://localhost:$FrontendPort/login (PID $frontendListenPid)"
Write-Host "  Backend  : http://localhost:$BackendPort (PID $backendListenPid, profile=mysql)"
Write-Host "  Health   : http://localhost:$BackendPort/api/v1/health"
Write-Host "  Logs     : $BackendLog | $FrontendLog"
Write-Host "  Stop     : .\STOP_ULO.ps1"
