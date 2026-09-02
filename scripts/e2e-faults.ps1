# Phase B fault injection harness. Five scenarios from the roadmap:
#   1. assets dir renamed      -> prepare must re-download
#   2. java path invalid       -> /api/java must report not found, plain error
#   3. corrupt library jar     -> prepare must sha1-catch and re-download
#   4. mod jar missing         -> launch must block with a plain error
#   5. kill launcher mid-run   -> game cleaned up; restart shows truthful idle
# ASCII only. Each scenario: setup -> exercise -> assert -> restore.
# Usage: powershell -File scripts\e2e-faults.ps1 [scenario]
param([string]$Only = "")

$ErrorActionPreference = "Continue"
$root = "Z:\Roblox HACKER\Void client"
$lockPath = "$root\launcher-data\launcher.lock"
$javaReal = "C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe"

function Start-Launcher {
    Remove-Item $lockPath -Force -ErrorAction SilentlyContinue
    $p = Start-Process "$root\VoidfallLauncher.exe" -WorkingDirectory $root -PassThru
    Start-Sleep -Seconds 5
    $lock = Get-Content $lockPath -Raw
    $port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
    if (-not $port) { throw "no lock/port" }
    Write-Output ("launcher pid=" + $p.Id + " port=" + $port)
    return @{ proc = $p; base = "http://127.0.0.1:$port" }
}

function Stop-Launcher($l) {
    if ($l.proc) { Stop-Process $l.proc.Id -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 1
}

function Post-JSON($base, $path, $body) {
    Invoke-WebRequest -Uri ($base + $path) -Method POST -Body $body -ContentType "application/json" -UseBasicParsing -TimeoutSec 30
}

$results = @{}

# ---------- Scenario 1: assets dir renamed -> prepare re-downloads ----------
if ($Only -eq "" -or $Only -eq "1") {
    Write-Output "`n=== SCENARIO 1: assets dir renamed ==="
    try {
        Rename-Item "$root\assets\objects" "$root\assets\objects-bak" -ErrorAction Stop
        $l = Start-Launcher
        Post-JSON $l.base "/api/settings" '{"javaPath":"C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe","ramMB":4096}' | Out-Null
        Post-JSON $l.base "/api/game/prepare" '{}' | Out-Null
        $deadline = (Get-Date).AddMinutes(6)
        $ok = $false
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 10
            $j = (Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
            Write-Output ("  " + (Get-Date -Format HH:mm:ss) + " status=" + $j.game.status + " stage=" + $j.game.stage + " err=" + $j.game.error)
            if ($j.game.status -eq "idle" -and $j.game.stage -eq "ready") { $ok = $true; break }
            if ($j.game.status -eq "idle" -and $j.game.error -ne "") { break }
        }
        $repaired = Test-Path "$root\assets\objects"
        if ($ok -and $repaired) {
            Write-Output "PASS: prepare re-downloaded missing assets"
            $results["1-assets-renamed"] = "PASS"
        } else {
            Write-Output "FAIL: ok=$ok repaired=$repaired"
            $results["1-assets-renamed"] = "FAIL"
        }
        Stop-Launcher $l
    } catch {
        Write-Output ("FAIL: " + $_.Exception.Message)
        $results["1-assets-renamed"] = "FAIL"
    } finally {
        if (Test-Path "$root\assets\objects-bak") {
            if (-not (Test-Path "$root\assets\objects")) { Rename-Item "$root\assets\objects-bak" "$root\assets\objects" }
            else { Remove-Item "$root\assets\objects-bak" -Recurse -Force }
        }
    }
}

# ---------- Scenario 2: invalid java path -> plain error, not a wedge ----------
if ($Only -eq "" -or $Only -eq "2") {
    Write-Output "`n=== SCENARIO 2: invalid java path ==="
    try {
        $l = Start-Launcher
        $bad = '{"javaPath":"C:/not-a-real-dir/java.exe","ramMB":4096}'
        $r = Post-JSON $l.base "/api/settings" $bad
        $j = (Invoke-WebRequest -Uri ($l.base + "/api/java") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
        Write-Output ("  /api/java -> ok=" + $j.ok)
        $r2 = $null
        $errText = ""
        try { $r2 = Post-JSON $l.base "/api/game/launch" '{"serverAddr":""}' } catch { $errText = $_.Exception.Message }
        # launch runs async; poll state for the plain error
        $deadline = (Get-Date).AddSeconds(90)
        $plainErr = ""
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 5
            $st = (Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
            if ($st.game.error -ne "") { $plainErr = $st.game.error; break }
        }
        Write-Output ("  launch error: " + $plainErr)
        if ($j.fallback -eq "true" -and $plainErr -match "configured java not found") {
            Write-Output "PASS: plain error surfaced with find-java guidance"
            $results["2-java-invalid"] = "PASS"
        } else {
            Write-Output "FAIL"
            $results["2-java-invalid"] = "FAIL"
        }
        Stop-Launcher $l
    } catch {
        Write-Output ("FAIL: " + $_.Exception.Message)
        $results["2-java-invalid"] = "FAIL"
    }
}

# ---------- Scenario 3: corrupt library jar -> sha1 catch + re-download ----------
if ($Only -eq "" -or $Only -eq "3") {
    Write-Output "`n=== SCENARIO 3: corrupt library jar ==="
    $libPath = "$root\libraries\org\joml\joml\1.10.5\joml-1.10.5.jar"
    $bak = "$libPath.corrupt-bak"
    try {
        Copy-Item $libPath $bak -Force
        "corruption" | Out-File $libPath -Encoding ascii
        $l = Start-Launcher
        Post-JSON $l.base "/api/settings" '{"javaPath":"C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe","ramMB":4096}' | Out-Null
        Post-JSON $l.base "/api/game/prepare" '{}' | Out-Null
        $deadline = (Get-Date).AddMinutes(6)
        $ok = $false
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 10
            $j = (Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
            Write-Output ("  " + (Get-Date -Format HH:mm:ss) + " status=" + $j.game.status + " stage=" + $j.game.stage + " err=" + $j.game.error)
            if ($j.game.status -eq "idle" -and $j.game.stage -eq "ready") { $ok = $true; break }
            if ($j.game.status -eq "idle" -and $j.game.error -ne "") { break }
        }
        $fixed = $false
        if ((Test-Path $libPath) -and (Get-Item $libPath).Length -eq 712082) { $fixed = $true }
        if ($ok -and $fixed) {
            Write-Output "PASS: sha1 caught corruption and re-downloaded"
            $results["3-corrupt-lib"] = "PASS"
        } else {
            Write-Output "FAIL: ok=$ok fixed=$fixed"
            $results["3-corrupt-lib"] = "FAIL"
        }
        Stop-Launcher $l
    } catch {
        Write-Output ("FAIL: " + $_.Exception.Message)
        $results["3-corrupt-lib"] = "FAIL"
    } finally {
        if (Test-Path $bak) {
            if ((Get-Item $libPath).Length -ne 712082) { Move-Item $bak $libPath -Force }
            else { Remove-Item $bak -Force }
        }
    }
}

# ---------- Scenario 4: mod jar missing -> launch blocked with plain error ----------
if ($Only -eq "" -or $Only -eq "4") {
    Write-Output "`n=== SCENARIO 4: mod jar missing ==="
    $libsDir = "$root\build\libs"
    $bakDir = "$root\build\libs-fault-bak"
    try {
        Move-Item $libsDir $bakDir
        $l = Start-Launcher
        Post-JSON $l.base "/api/settings" '{"javaPath":"C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe","ramMB":4096}' | Out-Null
        Post-JSON $l.base "/api/game/launch" '{"serverAddr":""}' | Out-Null
        $deadline = (Get-Date).AddMinutes(2)
        $plainErr = ""
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 5
            $st = (Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
            if ($st.game.error -ne "") { $plainErr = $st.game.error; break }
            if ($st.game.status -eq "running") { break }
        }
        $stillIdle = ((Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json).game.status -ne "running"
        Write-Output ("  error: " + $plainErr)
        if ($stillIdle -and $plainErr -match "gradlew build") {
            Write-Output "PASS: launch blocked with build-the-mod guidance"
            $results["4-mod-missing"] = "PASS"
        } else {
            Write-Output "FAIL"
            $results["4-mod-missing"] = "FAIL"
        }
        Stop-Launcher $l
    } catch {
        Write-Output ("FAIL: " + $_.Exception.Message)
        $results["4-mod-missing"] = "FAIL"
    } finally {
        if (Test-Path $bakDir) {
            if (Test-Path $libsDir) { Remove-Item $libsDir -Recurse -Force }
            Move-Item $bakDir $libsDir
        }
    }
}

# ---------- Scenario 5: launcher killed mid-run -> game must die with it ----------
if ($Only -eq "" -or $Only -eq "5") {
    Write-Output "`n=== SCENARIO 5: kill launcher while game runs ==="
    try {
        $l = Start-Launcher
        Post-JSON $l.base "/api/settings" '{"javaPath":"C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin/java.exe","ramMB":4096}' | Out-Null
        Post-JSON $l.base "/api/game/launch" '{"serverAddr":""}' | Out-Null
        $deadline = (Get-Date).AddMinutes(4)
        $running = $false
        while ((Get-Date) -lt $deadline) {
            Start-Sleep -Seconds 10
            $j = (Invoke-WebRequest -Uri ($l.base + "/api/state") -UseBasicParsing -TimeoutSec 10).Content | ConvertFrom-Json
            if ($j.game.status -eq "running" -and $j.game.stage -eq "in game") { $running = $true; break }
        }
        if (-not $running) { throw "game never booted for scenario 5" }
        Write-Output "  game running, killing launcher pid=$($l.proc.Id)"
        Stop-Process $l.proc.Id -Force
        Start-Sleep -Seconds 5
        $java = Get-Process java -ErrorAction SilentlyContinue
        if ($java) {
            Write-Output "FAIL: java survived launcher kill"
            $java | Stop-Process -Force
            $results["5-launcher-kill"] = "FAIL"
        } else {
            Write-Output "PASS: game died with the launcher"
            $results["5-launcher-kill"] = "PASS"
        }
    } catch {
        Write-Output ("FAIL: " + $_.Exception.Message)
        $results["5-launcher-kill"] = "FAIL"
        Get-Process java -ErrorAction SilentlyContinue | Stop-Process -Force
    }
}

Write-Output "`n=== FAULT MATRIX ==="
foreach ($k in ($results.Keys | Sort-Object)) { Write-Output ($k + ": " + $results[$k]) }
$failed = ($results.Values | Where-Object { $_ -eq "FAIL" } | Measure-Object).Count
Write-Output ("SCENARIOS FAILED: " + $failed)
if ($failed -gt 0) { exit 1 }
