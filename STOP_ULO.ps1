# Stops only ULO processes started by START_ULO.ps1.
$ErrorActionPreference = 'Stop'
$RepoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$PidFile = Join-Path $RepoRoot '.ulo-pids.json'

if (-not (Test-Path $PidFile)) {
  Write-Host 'No .ulo-pids.json found. No tracked ULO terminals to stop.'
  exit 0
}

$data = Get-Content -Path $PidFile -Raw | ConvertFrom-Json
foreach ($prop in @('backendPid', 'frontendPid')) {
  $procId = $data.$prop
  if ($procId) {
    $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
    if ($proc) {
      Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
      Write-Host "Stopped $prop (PID $procId)."
    } else {
      Write-Host "$prop (PID $procId) is already stopped."
    }
  }
}

Remove-Item -Path $PidFile -Force -ErrorAction SilentlyContinue
Write-Host 'ULO tracked processes stopped.'
