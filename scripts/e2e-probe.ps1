# VOIDFRAME Phase B: probe the launcher's API endpoints to isolate which
# one hangs. Usage: powershell -ExecutionPolicy Bypass -File scripts\e2e-probe.ps1
$root = Split-Path -Parent $PSScriptRoot
$lockPath = "$root\launcher-data\launcher.lock"
Remove-Item $lockPath -Force -ErrorAction SilentlyContinue
Get-Process VoidfallLauncher -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep 1

$p = Start-Process "$root\VoidfallLauncher.exe" -WorkingDirectory $root -PassThru
Start-Sleep -Seconds 5
$lock = Get-Content $lockPath -Raw
$port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
Write-Output "port: $port"
$base = "http://127.0.0.1:$port"

function Probe($name, $method, $path, $body) {
    try {
        $params = @{ Uri = "$base$path"; Method = $method; UseBasicParsing = $true; TimeoutSec = 8 }
        if ($body) { $params.Body = $body; $params.ContentType = "application/json" }
        $r = Invoke-WebRequest @params
        Write-Output "$name -> HTTP $($r.StatusCode) ($($r.Content.Length) bytes)"
    } catch {
        $msg = $_.Exception.Message
        if ($msg -match "timed out") { Write-Output "$name -> TIMEOUT" }
        else { Write-Output "$name -> $msg" }
    }
}

Probe "GET  /api/state"        "GET"  "/api/state"  $null
Probe "POST /api/settings"     "POST" "/api/settings" '{}'
Probe "POST /api/settings again" "POST" "/api/settings" '{"ramMB":4096}'
Probe "GET  /api/logs"          "GET"  "/api/logs"    $null
Probe "POST /api/prepare"       "POST" "/api/prepare" '{}'
Start-Sleep 3
Probe "GET  /api/state (after prepare)" "GET" "/api/state" $null
