# VOIDFRAME Phase B gate: drive the launcher through the play pipeline.
# ASCII ONLY - no em-dashes, no smart quotes (PS 5.1 + encoding safety).
# Usage: powershell -ExecutionPolicy Bypass -File scripts\e2e-play.ps1 [-Launch]
param([switch]$Launch)

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
$lockPath = "$root\launcher-data\launcher.lock"
$javaExe = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { (Get-Command java -ErrorAction SilentlyContinue).Source }
if (-not $javaExe) { Write-Output "FATAL: java not found - set JAVA_HOME or put java on PATH"; exit 1 }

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
    java         = $javaExe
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
$endpoint = "/api/game/launch"
if (-not $Launch) { $endpoint = "/api/game/prepare" }
$body = '{"serverAddr":""}'
try {
    $r2 = Invoke-WebRequest -Uri "$base$endpoint" -Method POST -Body $body -ContentType "application/json" -UseBasicParsing -TimeoutSec 30
    Write-Output "$endpoint POST: HTTP $($r2.StatusCode) -> $($r2.Content)"
} catch { Write-Output "$endpoint POST: $($_.Exception.Message)" }

# 4) poll state for up to 8 minutes
$deadline = (Get-Date).AddMinutes(8)
$last = ""
$sawRunning = $false
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 5
    try {
        $s = (Invoke-WebRequest -Uri "$base/api/state" -UseBasicParsing -TimeoutSec 10).Content
        $j = $s | ConvertFrom-Json
        $line = "$(Get-Date -Format HH:mm:ss) status=$($j.game.status) stage=$($j.game.stage) pid=$($j.game.pid) exit=$($j.game.exit)"
        if ($s -ne $last) { Write-Output $line; $last = $s }
        if ($j.game.status -eq "running") {
            $sawRunning = $true
            Write-Output "GAME RUNNING pid=$($j.game.pid)"
            Start-Sleep -Seconds 30
            $java = Get-Process java -ErrorAction SilentlyContinue
            if ($java) {
                Write-Output "java alive after 30s: $($java.Count) proc, window: [$($java[0].MainWindowTitle)]"
            } else {
                Write-Output "java NOT alive after 30s - check game logs"
            }
            break
        }
        if ($j.game.status -eq "idle" -and $j.game.stage -eq "") {
            Write-Output "PIPELINE SETTLED (idle)"
            break
        }
        if ($j.game.status -eq "idle" -and $j.game.stage -eq "ready") {
            Write-Output "PREPARE COMPLETE (ready)"
            break
        }
    } catch { Write-Output "poll error: $($_.Exception.Message)" }
}
Write-Output "sawRunning=$sawRunning"

# 5) final artifacts check
Write-Output "=== artifacts ==="
Write-Output ("versions dir: " + (Test-Path "$root\versions\1.21.1"))
if (Test-Path "$root\versions\1.21.1") {
    foreach ($f in Get-ChildItem "$root\versions\1.21.1") {
        Write-Output ("  " + $f.Name + " " + $f.Length + " bytes")
    }
}
$libCount = (Get-ChildItem "$root\libraries" -Filter "*.jar" -Recurse -ErrorAction SilentlyContinue | Measure-Object).Count
Write-Output "library jars: $libCount"
$assetCount = (Get-ChildItem "$root\assets" -Recurse -File -ErrorAction SilentlyContinue | Measure-Object).Count
Write-Output "asset files: $assetCount"
$javaCount = (Get-Process java -ErrorAction SilentlyContinue | Measure-Object).Count
Write-Output "game processes: $javaCount"
