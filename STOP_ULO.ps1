<#
.SYNOPSIS
  Stops only ULO process trees tracked by START_ULO.ps1 in .ulo-pids.json.
#>
$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$PidFile = Join-Path $RepoRoot '.ulo-pids.json'

if (-not (Test-Path $PidFile)) {
  Write-Host 'No .ulo-pids.json found. No tracked ULO processes to stop.'
  exit 0
}

$data = Get-Content -Path $PidFile -Raw | ConvertFrom-Json
$stoppedAny = $false

foreach ($prop in @('backendWrapperPid', 'backendPid', 'frontendWrapperPid', 'frontendPid')) {
  $procId = $data.$prop
  if ($procId -and [int]$procId -gt 0) {
    $proc = Get-Process -Id ([int]$procId) -ErrorAction SilentlyContinue
    if ($proc) {
      $prevErr = $ErrorActionPreference
      $ErrorActionPreference = 'Continue'
      & cmd.exe /c "taskkill /PID $([int]$procId) /T /F >nul 2>&1"
      $ErrorActionPreference = $prevErr
      Write-Host "Stopped $prop tree (PID $procId)."
      $stoppedAny = $true
    } else {
      Write-Host "$prop (PID $procId) is already stopped."
    }
  }
}

Remove-Item -Path $PidFile -Force -ErrorAction SilentlyContinue
if ($stoppedAny) {
  Write-Host 'ULO tracked process trees stopped.'
} else {
  Write-Host 'All tracked ULO processes were already stopped.'
}
