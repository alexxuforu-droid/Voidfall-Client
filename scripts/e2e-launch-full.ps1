# E2E gate 5: launch the game through the REAL launcher, wait for boot
# evidence, capture logs, kill the process tree, verify tasklist clean.
# ASCII only. Usage: powershell -File scripts\e2e-launch-full.ps1
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
$lockPath = "$root\launcher-data\launcher.lock"
$javaExe = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { (Get-Command java -ErrorAction SilentlyContinue).Source }
if (-not $javaExe) { Write-Output "FATAL: java not found - set JAVA_HOME or put java on PATH"; exit 1 }

Remove-Item $lockPath -Force -ErrorAction SilentlyContinue
$proc = Start-Process "$root\VoidfallLauncher.exe" -WorkingDirectory $root -PassThru
Start-Sleep -Seconds 5

$lock = Get-Content $lockPath -Raw
$port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
if (-not $port) { Write-Output "FATAL: no lock/port"; Stop-Process $proc.Id -Force; exit 1 }
$base = "http://127.0.0.1:$port"
Write-Output "launcher pid: $($proc.Id)  port: $port"

# configure java + ram
$settings = @{
    java = $javaExe
    ramMB = 4096
} | ConvertTo-Json
$r = Invoke-WebRequest -Uri "$base/api/settings" -Method POST -Body $settings -ContentType "application/json" -UseBasicParsing -TimeoutSec 10
Write-Output "settings: HTTP $($r.StatusCode)"

# launch with the default offline account
$body = '{"serverAddr":""}'
$r2 = Invoke-WebRequest -Uri "$base/api/game/launch" -Method POST -Body $body -ContentType "application/json" -UseBasicParsing -TimeoutSec 30
Write-Output "launch: HTTP $($r2.StatusCode) -> $($r2.Content)"

# poll for running + boot markers, hard deadline 6 min
$deadline = (Get-Date).AddMinutes(6)
$last = ""
$booted = $false
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 10
    try {
        $s = (Invoke-WebRequest -Uri "$base/api/state" -UseBasicParsing -TimeoutSec 10).Content
        $j = $s | ConvertFrom-Json
        Write-Output ("poll " + (Get-Date -Format HH:mm:ss) + " status=" + $j.game.status + " stage=" + $j.game.stage + " pid=" + $j.game.pid + " exit=" + $j.game.exit)
        if ($j.game.status -eq "running" -and $j.game.stage -eq "in game") { $booted = $true; break }
        if ($j.game.status -eq "idle" -and $j.game.exit -ne "") {
            Write-Output "GAME EXITED EARLY: $($j.game.exit)"
            break
        }
    } catch { Write-Output "poll error" }
}

if ($booted) {
    Write-Output "BOOT VERIFIED: status=running stage=in game"
    Start-Sleep -Seconds 20
    $java = Get-Process java -ErrorAction SilentlyContinue
    if ($java) {
        Write-Output "java alive 20s after boot: $($java.Count) proc, window: [$($java[0].MainWindowTitle)]"
    }
    # kill via launcher API so we also test the kill path
    try {
        $r3 = Invoke-WebRequest -Uri "$base/api/game/stop" -Method POST -UseBasicParsing -TimeoutSec 10
        Write-Output "stop API: HTTP $($r3.StatusCode) -> $($r3.Content)"
    } catch {
        Write-Output "stop API FAILED: $($_.Exception.Message)"
        Stop-Process -Name java -Force -ErrorAction SilentlyContinue
    }
    Start-Sleep -Seconds 6
} else {
    Write-Output "BOOT FAILED - grabbing last log lines"
    try {
        $logs = (Invoke-WebRequest -Uri "$base/api/logs" -UseBasicParsing -TimeoutSec 10).Content
        $lines = ($logs | ConvertFrom-Json).logs
        $tail = $lines | Select-Object -Last 40
        foreach ($l in $tail) { Write-Output $l }
    } catch { Write-Output "log fetch failed: $($_.Exception.Message)" }
}

# launcher shutdown + clean process tree check
Stop-Process $proc.Id -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 2
$leftover = Get-Process java,VoidfallLauncher -ErrorAction SilentlyContinue
if ($leftover) {
    Write-Output "LEFTOVER PROCESSES (FAIL): $($leftover.Name -join ', ')"
    $leftover | Stop-Process -Force
    exit 1
}
Write-Output "PROCESS TREE CLEAN"
Write-Output ("VERDICT: " + $(if ($booted) {"PASS"} else {"FAIL"}))
if (-not $booted) { exit 1 }
