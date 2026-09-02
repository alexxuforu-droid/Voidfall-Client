# VOIDFRAME Phase B gate: drive the launcher through the play pipeline.
# Starts the exe, configures Java, triggers prepare, polls state.
# Usage: powershell -ExecutionPolicy Bypass -File scripts\e2e-play.ps1 [-Launch]
param([switch]$Launch)

$ErrorActionPreference = "Continue"
$root = "Z:\Roblox HACKER\Void client"
$lockPath = "$root\launcher-data\launcher.lock"

Remove-Item $lockPath -Force -ErrorAction SilentlyContinue
$p = Start-Process "$root\VoidfallLauncher.exe" -WorkingDirectory $root -PassThru
Start-Sleep -Seconds 5

$lock = Get-Content $lockPath -Raw
$port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
Write-Output "port: $port  pid: $($p.Id)"
if (-not $port) { Write-Output "FATAL: no lock"; exit 1 }
$base = "http://127.0.0.1:$port"

# 1) configure settings (java path)
$settings = @{
    java         = "C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe"
    ramMB        = 4096
    extraJvmArgs = ""
} | ConvertTo-Json
try {
    $r = Invoke-WebRequest -Uri "$base/api/settings" -Method POST -Body $settings -ContentType "application/json" -UseBasicParsing -TimeoutSec 10
    Write-Output "settings POST: HTTP $($r.StatusCode)"
} catch { Write-Output "settings POST FAILED: $($_.Exception.Message)"; exit 1 }

# 2) state before
$state = (Invoke-WebRequest -Uri "$base/api/state" -UseBasicParsing -TimeoutSec 10).Content
Write-Output "state-before: $state"

# 3) trigger the prepare/launch pipeline
$endpoint = if ($Launch) { "/api/game/launch" } else { "/api/game/prepare" }
$body = '{"serverAddr":""}'
try {
    $r2 = Invoke-WebRequest -Uri "$base$endpoint" -Method POST -Body $body -ContentType "application/json" -UseBasicParsing -TimeoutSec 30
    Write-Output "$endpoint POST: HTTP $($r2.StatusCode) -> $($r2.Content)"
} catch { Write-Output "$endpoint POST: $($_.Exception.Message)" }

# 4) poll state for up to 8 minutes (first run downloads everything)
$deadline = (Get-Date).AddMinutes(8)
$last = ""
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 10
    try {
        $s = (Invoke-WebRequest -Uri "$base/api/state" -UseBasicParsing -TimeoutSec 10).Content
        if ($s -ne $last) { Write-Output "$(Get-Date -Format HH:mm:ss) $s"; $last = $s }
        $j = $s | ConvertFrom-Json
        if ($j.game.status -eq "idle" -and $j.game.stage -eq "") { Write-Output "PIPELINE SETTLED (idle)"; break }
        if ($j.game.status -eq "running") { Write-Output "GAME RUNNING (pid $($j.game.pid))"; break }
    } catch { Write-Output "poll error: $($_.Exception.Message)" }
}

# 5) final artifacts check
Write-Output "=== artifacts ==="
Write-Output ("versions dir: " + (Test-Path "$root\versions\1.21.1"))
if (Test-Path "$root\versions\1.21.1") {
    Get-ChildItem "$root\versions\1.21.1" | ForEach-Object { Write-Output ("  $($_.Name) ($($_.Length) bytes)") }
}
$libCount = (Get-ChildItem "$root\libraries" -Filter "*.jar" -Recurse -ErrorAction SilentlyContinue | Measure-Object).Count
Write-Output "library jars: $libCount"
$assetCount = (Get-ChildItem "$root\assets" -Recurse -File -ErrorAction SilentlyContinue | Measure-Object).Count
Write-Output "asset files: $assetCount"
Write-Output ("game processes: " + (Get-Process java -ErrorAction SilentlyContinue).Count)
