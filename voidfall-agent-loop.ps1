# Voidfall Agent Loop v1 — simple persistent agent loop
# Runs opencode as an autonomous agent with --continue support
# Usage: .\voidfall-agent-loop.ps1

param()

$ErrorActionPreference = "Stop"
$Repo = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $Repo
mkdir -Force -Path "logs" | Out-Null

$LoopLog = "logs\voidfall-agent.log"
$firstRun = $true

function Write-Log([string]$msg) {
    $line = "[$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')] $msg"
    Add-Content -Path $LoopLog -Value $line
    Write-Host $line
}

function ConvertTo-CliArg([string]$s) {
    if ([string]::IsNullOrEmpty($s)) { return '""' }
    if ($s -notmatch '[\s"]') { return $s }
    $e = $s -replace '(\\+)"', '$1$1\"'
    if ($e.EndsWith("\")) { $e += "\" }
    return '"' + $e + '"'
}

# Charter prompt (first run only)
$InitialPrompt = "You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md - in that order - and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Continue until everything in the roadmaps is 100%. Never idle."

# Find opencode
$opencode = $null
foreach ($name in @("opencode.cmd", "opencode.exe", "opencode")) {
    $cand = Get-Command $name -ErrorAction SilentlyContinue
    if ($cand -and [IO.Path]::GetExtension($cand.Source) -in ".cmd", ".exe", ".bat") {
        $opencode = $cand
        break
    }
}
if (-not $opencode) {
    Write-Log "FATAL: opencode not found in PATH"
    Write-Host "FATAL: opencode not found in PATH" -ForegroundColor Red
    exit 1
}

Write-Host "=== VOIDFALL AGENT LOOP v1 ==="
Write-Host "Press Ctrl+C to stop."
Start-Sleep -Seconds 1

while ($true) {
    # Use initial prompt on first run, "continue" thereafter
    if ($firstRun) {
        $msg = $InitialPrompt
        $label = "initial prompt"
        $firstRun = $false
    } else {
        $msg = "continue"
        $label = "'continue'"
    }

    $outTmp = Join-Path $env:TEMP ("vf-out-{0}.log" -f $PID)
    $errTmp = Join-Path $env:TEMP ("vf-err-{0}.log" -f $PID)
    Remove-Item $outTmp, $errTmp -ErrorAction SilentlyContinue

    $startedAt = Get-Date

    # Start opencode process
    $args = @("run", "--auto", "-m", "current")
    if (-not $firstRun) { $args += "--continue" }
    $args += $msg
    $argLine = ($args | ForEach-Object { ConvertTo-CliArg $_ }) -join " "
    $proc = Start-Process -FilePath $opencode.Source -ArgumentList $argLine `
        -WorkingDirectory $Repo -NoNewWindow -PassThru `
        -RedirectStandardOutput $outTmp -RedirectStandardError $errTmp

    # Wait for process to exit (simple, no complex watchdog)
    while (-not $proc.HasExited) {
        Start-Sleep -Seconds 5
    }

    $runtime = ((Get-Date) - $startedAt).TotalSeconds

    # Read output
    $stdoutTail = if (Test-Path $outTmp) { (Get-Content $outTmp -Tail 12) -join "`n" } else { "" }
    $stderrTail = if (Test-Path $errTmp) { (Get-Content $errTmp -Tail 1) -join "`n" } else { "" }

    foreach ($l in (($stdoutTail -split "`n"))) {
        if ($l.Trim()) { Write-Log ("agent| " + $l.Trim()) }
    }
    $errClean = (($stderrTail -split "`n")[0]) -trim()
    if ($errClean) { Write-Log ("agent! " + $errClean) }

    Remove-Item $outTmp, $errTmp -ErrorAction SilentlyContinue

    # Classify
    if $proc.ExitCode -eq 0 {
        Write-Log ("clean exit after {0:N0}s -> next: 'continue'" -f $runtime)
        Start-Sleep -Seconds 3
        continue
    }

    # Check for rate limits
    $combined = ($stdoutTail + "`n" + $stderrTail).ToLowerInvariant()
    if ($combined -match "rate limit|429|quota|overloaded") {
        Write-Log ("rate limited -> backing off 30s")
        Start-Sleep -Seconds 30
        continue
    }

    # Error path
    Write-Log ("exit $($proc.ExitCode) after {0:N0}s -> retrying with 'continue' in 30s" -f $runtime)
    Start-Sleep -Seconds 30
}