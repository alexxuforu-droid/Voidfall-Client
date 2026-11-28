# VOIDFRAME Phase B: fetch the last N game-log lines from the running launcher.
$root = Split-Path -Parent $PSScriptRoot
$lock = Get-Content "$root\launcher-data\launcher.log" -Raw -ErrorAction SilentlyContinue
# find the freshest launcher.lock port (process may be dead; logs are on disk too)
$lockPath = "$root\launcher-data\launcher.lock"
if (-not (Test-Path $lockPath)) { Write-Output "NO LOCK - launcher not running"; exit 0 }
$port = ((Get-Content $lockPath -Raw) | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
Write-Output "port: $port"
try {
    $logs = (Invoke-WebRequest -Uri "http://127.0.0.1:$port/api/logs" -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
    $total = $logs.Count
    Write-Output "total log lines: $total"
    $start = [Math]::Max(0, $total - 30)
    for ($i = $start; $i -lt $total; $i++) { Write-Output $logs[$i] }
} catch {
    Write-Output "API probe failed - reading launcher.log tail instead"
    Get-Content "$root\launcher-data\launcher.log" -Tail 30
}
