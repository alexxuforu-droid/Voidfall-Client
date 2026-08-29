# VOIDFALL LOOP v3 - watchdog core (Windows PowerShell)
#   * stuck on a tool execution >StallSecs (no MEANINGFUL output) -> kill tree, auto-resume
#   * agent exits with error                                       -> resume with "continue" (full prompt if nothing accomplished)
#   * crash-loop (fast repeated exits)                             -> exponential backoff up to 5min
#   * every resume uses --continue so it lands in the SAME session
#
# NEW in v3 (pairs with voidfall-monitor.ps1 v2):
#   * logs\loop-control.json    -> model / variant / stall timeout, re-read every cycle (live switching)
#   * logs\prompt-queue.jsonl   -> manual prompts from the monitor app, consumed at cycle start
#   * logs\loop-interrupt.flag  -> "send now": interrupts the current run or skips backoff instantly
#   * ANSI/control-char stripping: TUI mouse-report spam no longer pollutes the log NOR
#     fools the watchdog into thinking output is growing
#
# Entry points: voidfall-loop.bat (this box) / voidfall-loop.sh (unix twin)

param(
    [string]$Model = "opencode/nemotron-3-ultra-free",
    [string]$Variant = "max",   # provider-specific reasoning effort: max
    [int]$StallSecs = 360,      # seconds without meaningful output = stuck on a tool call
    [int]$PollSecs = 5,
    [switch]$SelfTest
)

$ErrorActionPreference = "Continue"
$Repo = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $Repo
New-Item -ItemType Directory -Force -Path "logs" | Out-Null
$LoopLog       = Join-Path $Repo "logs\voidfall-loop.log"
$ControlPath   = Join-Path $Repo "logs\loop-control.json"
$QueuePath     = Join-Path $Repo "logs\prompt-queue.jsonl"
$InterruptPath = Join-Path $Repo "logs\loop-interrupt.flag"

function Write-LoopLog([string]$msg) {
    $line = "[{0}] {1}" -f (Get-Date -Format "yyyy-MM-dd HH:mm:ss"), $msg
    Add-Content -Path $LoopLog -Value $line
    Write-Host $line
}

function Clean-AgentText([string]$s) {
    if (-not $s) { return "" }
    $s = [regex]::Replace($s, "\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)", "")  # OSC (title etc.)
    $s = [regex]::Replace($s, "\x1b\[[0-9;:<=>?]*[A-Za-z]", "")          # CSI incl. MOUSE REPORTS
    $s = [regex]::Replace($s, "\x1b[@-_]", "")                           # remaining C1 escapes
    $s = [regex]::Replace($s, "[\x00-\x08\x0B-\x1F\x7F]", "")            # stray control bytes
    return $s
}

function Read-ControlCfg {
    if (Test-Path $ControlPath) {
        try { return Get-Content $ControlPath -Raw | ConvertFrom-Json } catch { }
    }
    return $null
}

function Pop-Prompt {
    if (-not (Test-Path $QueuePath)) { return $null }
    $lines = @(Get-Content $QueuePath -ErrorAction SilentlyContinue | Where-Object { $_ -and $_.Trim() })
    if ($lines.Count -eq 0) {
        Remove-Item $QueuePath -Force -ErrorAction SilentlyContinue
        return $null
    }
    $first = $lines[0].TrimStart([char]0xFEFF)
    $rest  = @($lines | Select-Object -Skip 1)
    if ($rest.Count -gt 0) { Set-Content -Path $QueuePath -Value $rest -Encoding UTF8 }
    else { Remove-Item $QueuePath -Force -ErrorAction SilentlyContinue }
    try { return [string](($first | ConvertFrom-Json).text) } catch { return $first }
}

function Test-AndClearInterrupt {
    if (Test-Path $InterruptPath) {
        Remove-Item $InterruptPath -Force -ErrorAction SilentlyContinue
        return $true
    }
    return $false
}

function Start-InterruptibleSleep([int]$secs) {
    for ($i = 0; $i -lt $secs; $i++) {
        if (Test-AndClearInterrupt) {
            Write-LoopLog "INTERRUPT: skipping wait for queued prompt"
            return
        }
        Start-Sleep -Seconds 1
    }
}

if ($SelfTest) {
    $tmp = Join-Path ([IO.Path]::GetTempPath()) ("vfloop-test-" + [IO.Path]::GetRandomFileName())
    New-Item -ItemType Directory -Force -Path $tmp | Out-Null
    $realQueue = $QueuePath; $realCtl = $ControlPath; $realInt = $InterruptPath
    try {
        Set-Variable -Name QueuePath -Value (Join-Path $tmp "q.jsonl") -Scope Script
        Set-Variable -Name ControlPath -Value (Join-Path $tmp "ctl.json") -Scope Script
        Set-Variable -Name InterruptPath -Value (Join-Path $tmp "flag") -Scope Script

        if ((Pop-Prompt) -ne $null) { throw "queue should start empty" }
        @{ ts = "t"; text = "hello world" } | ConvertTo-Json -Compress | Set-Content $QueuePath -Encoding UTF8
        Add-Content $QueuePath -Value (@{ ts = "t2"; text = "second" } | ConvertTo-Json -Compress) -Encoding UTF8
        if ((Pop-Prompt) -ne "hello world") { throw "fifo first" }
        if ((Pop-Prompt) -ne "second") { throw "fifo second" }
        if ((Pop-Prompt) -ne $null) { throw "fifo empty" }

        @{ model = "m/1"; variant = "max"; stallSecs = 42 } | ConvertTo-Json -Compress | Set-Content $ControlPath -Encoding UTF8
        $c = Read-ControlCfg
        if ($c.model -ne "m/1" -or $c.stallSecs -ne 42) { throw "control cfg readback" }

        Set-Content $InterruptPath -Value "now" -Encoding ASCII
        if (-not (Test-AndClearInterrupt)) { throw "interrupt flag should exist" }
        if (Test-AndClearInterrupt) { throw "interrupt flag should be consumed" }

        $junk = "$([char]27)[<35;1234;567M$([char]27)[91mRate limit$([char]27)[0m"
        $clean = (Clean-AgentText $junk).Trim()
        if ($clean -ne "Rate limit") { throw "ansi clean=[$clean]" }

        Write-Host "SELF TEST PASS"
    }
    finally {
        Set-Variable -Name QueuePath -Value $realQueue -Scope Script
        Set-Variable -Name ControlPath -Value $realCtl -Scope Script
        Set-Variable -Name InterruptPath -Value $realInt -Scope Script
        Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    }
    exit 0
}

# Rotate: keep the log under ~5MB
if ((Test-Path $LoopLog) -and ((Get-Item $LoopLog).Length -gt 5MB)) {
    $tail = Get-Content $LoopLog -Tail 4000
    Set-Content -Path $LoopLog -Value $tail
    Write-LoopLog "rotated loop log (>5MB)"
}

# Initial charter prompt (same wording as v2, ASCII-safe)
$Prompt = "You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md - in that order - and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Continue until everything in the roadmaps is 100%. Never idle. Log every session to DEVLOG.md. REPORTING RULE: whenever you finish any meaningful piece of work (new feature, bug fix, refactor, docs, passing build), append exactly ONE short line to logs/DONE.log in this exact format: [YYYY-MM-DD HH:MM] <one-sentence summary of what you did>. One line per accomplishment. Never rewrite or delete old lines - an external monitor app reads that file."

$opencode = $null
foreach ($name in @("opencode.cmd", "opencode.exe", "opencode")) {
    $cand = Get-Command $name -ErrorAction SilentlyContinue
    # skip npm's extensionless bash shims - Start-Process can't run them on Windows
    if ($cand -and [IO.Path]::GetExtension($cand.Source) -in ".cmd", ".exe", ".bat") {
        $opencode = $cand
        break
    }
}
if (-not $opencode) {
    Write-Host "FATAL: opencode not found in PATH" -ForegroundColor Red
    exit 1
}

Write-Host "=== VOIDFALL LOOP v3 ==="
Write-Host "Repo:     $Repo"
Write-Host "Model:    $Model@$Variant"
Write-Host "Stall:    ${StallSecs}s (no meaningful output -> interrupt + resume)"
Write-Host "Control:  logs\loop-control.json (monitor app can switch model live)"
Write-Host "Prompts:  logs\prompt-queue.jsonl + interrupt flag"
Write-Host "Log:      logs\voidfall-loop.log"
Write-Host "Ctrl+C to stop."
Start-Sleep -Seconds 2

function Read-Tail([string]$path, [int]$n = 12) {
    if ((Test-Path $path) -and ((Get-Item $path).Length -gt 0)) {
        return ((Get-Content $path -Tail $n) -join "`n")
    }
    return ""
}

# Quote one arg Windows-style. Start-Process -ArgumentList with an ARRAY joins
# elements WITHOUT quoting on Windows PowerShell 5.1, which shatters the
# multi-word charter prompt into dozens of bogus CLI args. So we pass ONE
# pre-quoted command-line string instead.
function ConvertTo-CliArg([string]$s) {
    if ([string]::IsNullOrEmpty($s)) { return '""' }
    if ($s -notmatch '[\s"]') { return $s }
    $e = $s -replace '(\\+)"', '$1$1\"'   # double backslashes preceding a quote, escape the quote
    if ($e.EndsWith("\")) { $e += "\" }   # double trailing backslash (it would escape our closing quote)
    return '"' + $e + '"'
}

$script:firstRun = $true     # true until a run produces real work
$script:hasSession = $false  # true once a session exists worth --continue-ing
$script:fails = 0
$script:rateFails = 0        # consecutive rate-limit hits (drives escalating backoff)

try {
while ($true) {
    # ---- live config from monitor app ----
    $ctl = Read-ControlCfg
    if ($ctl) {
        try {
            if ($ctl.model) {
                if ([string]$ctl.model -ne $Model) { Write-LoopLog ("CONFIG: model {0} -> {1}" -f $Model, $ctl.model) }
                $Model = [string]$ctl.model
            }
            if ($null -ne $ctl.variant) { $Variant = [string]$ctl.variant }
            if ($ctl.stallSecs) {
                $newStall = [int]$ctl.stallSecs
                if ($newStall -ge 30 -and $newStall -ne $StallSecs) { $StallSecs = $newStall }
            }
        } catch {}
    }

    # ---- manual prompt queue ----
    $manual = Pop-Prompt
    if ($manual) {
        $manual = Clean-AgentText $manual
        Write-LoopLog ("QUEUE: manual prompt received ({0} chars)" -f $manual.Length)
    }

    $outTmp = Join-Path $env:TEMP ("vf-out-{0}.log" -f $PID)
    $errTmp = Join-Path $env:TEMP ("vf-err-{0}.log" -f $PID)
    Remove-Item $outTmp, $errTmp -ErrorAction SilentlyContinue

    if ($manual) {
        $msg = $manual; $label = "manual prompt"
    } elseif ($script:firstRun) {
        $msg = $Prompt; $label = "initial prompt"
    } else {
        $msg = "continue"; $label = "'continue'"
    }

    $args_ = @("run", "--auto")
    if ($script:hasSession) { $args_ += "--continue" }
    $args_ += @("-m", $Model)
    if ($Variant) { $args_ += @("--variant", $Variant) }
    $args_ += $msg

    $startedAt = Get-Date
    Write-LoopLog ("START opencode run ({0}) model={1}{2}" -f $label, $Model, $(if ($Variant) { "@$Variant" } else { "" }))
    $argLine = ($args_ | ForEach-Object { ConvertTo-CliArg $_ }) -join " "
    $proc = Start-Process -FilePath $opencode.Source -ArgumentList $argLine `
        -WorkingDirectory $Repo -NoNewWindow -PassThru `
        -RedirectStandardOutput $outTmp -RedirectStandardError $errTmp

    # ---- watchdog ----
    $stalled = $false
    $userStopped = $false
    $scanOffset = 0
    $idleSecs = 0.0
    while (-not $proc.HasExited) {
        Start-Sleep -Seconds $PollSecs

        # manual "send now": interrupt current run, next cycle picks up queued prompt
        if (Test-AndClearInterrupt) {
            Write-LoopLog ("INTERRUPT: manual send -> stopping PID {0} + tree, injecting queued prompt" -f $proc.Id)
            & taskkill /PID $proc.Id /T /F 2>$null | Out-Null
            Start-Sleep -Seconds 3
            if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
            $userStopped = $true
            break
        }

        # measure MEANINGFUL output growth (ANSI/mouse noise stripped), not raw byte size
        $len = 0
        if (Test-Path $outTmp) { $len = (Get-Item $outTmp).Length }
        if ($len -gt $scanOffset) {
            $delta = $len - $scanOffset
            $meaningful = 1
            if ($delta -lt 256KB) {
                try {
                    $fs = [IO.File]::Open($outTmp, 'Open', 'Read', 'ReadWrite')
                    try {
                        [void]$fs.Seek($scanOffset, 'Begin')
                        $buf = New-Object byte[] $delta
                        [void]$fs.Read($buf, 0, $delta)
                        $txt = Clean-AgentText ([Text.Encoding]::UTF8.GetString($buf))
                        $txt = $txt.Replace([string][char]0xFFFD, "")   # split-multibyte artifacts
                        $meaningful = ($txt -replace '\s', '').Length
                    } finally { $fs.Close() }
                } catch { $meaningful = 1 }
            }
            $scanOffset = $len
            if ($meaningful -gt 0) { $idleSecs = 0 } else { $idleSecs += $PollSecs }
        } else {
            $idleSecs += $PollSecs
        }

        if ($idleSecs -ge $StallSecs) {
            Write-LoopLog ("WATCHDOG: no meaningful output for {0:N0}s (stuck tool execution?) -> killing PID {1} + tree, will resume" -f $idleSecs, $proc.Id)
            & taskkill /PID $proc.Id /T /F 2>$null | Out-Null
            Start-Sleep -Seconds 3
            if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
            $stalled = $true
            break
        }
    }

    $runtime = ((Get-Date) - $startedAt).TotalSeconds
    # NOTE: Start-Process with redirected stdout/stderr returns a NULL ExitCode
    # (verified quirk) - so classify unknown exits by runtime + output volume.
    $exitCode = $null
    try { if ($null -ne $proc.ExitCode) { $exitCode = [int]$proc.ExitCode } } catch {}

    $stdoutTail = Read-Tail $outTmp
    $stderrTail = Read-Tail $errTmp
    foreach ($l in (($stdoutTail -split "`n"))) {
        $cl = (Clean-AgentText $l).Trim()
        if ($cl) { Write-LoopLog ("agent| " + $cl) }
    }
    $errClean = (Clean-AgentText (($stderrTail -split "`n")[0])).Trim()
    if ($errClean) { Write-LoopLog ("agent! " + $errClean) }

    Remove-Item $outTmp, $errTmp -ErrorAction SilentlyContinue

    # session exists now? (so future runs land back in it via --continue)
    if ($runtime -gt 15 -or $stdoutTail.Length -gt 4000 -or $exitCode -eq 0 -or $stalled -or $userStopped) {
        $script:hasSession = $true
        $script:firstRun = $false
    }

    # ---- classify ----
    if ($userStopped) {
        $script:fails = 0
        $script:rateFails = 0
        continue   # no sleep - inject queued prompt immediately
    }

    if ($stalled) {
        $script:fails = 0
        $script:rateFails = 0
        Start-InterruptibleSleep 3
        continue
    }

    $combined = (Clean-AgentText ($stdoutTail + "`n" + $stderrTail)).ToLowerInvariant()
    $rateLimited = $combined.Contains("rate limit") -or $combined.Contains("429") -or
                   $combined.Contains("quota") -or $combined.Contains("overloaded")

    if ($rateLimited) {
        # escalate: 90s, 180s, ... capped at 15min so we stop hammering a spent quota
        $script:fails++
        $script:rateFails++
        $wait = [Math]::Min(900, 90 * $script:rateFails)
        Write-LoopLog ("ERROR: rate limited after {0:N0}s (fail #{1}) -> backing off {2}s" -f $runtime, $script:fails, [int]$wait)
        Start-InterruptibleSleep ([int]$wait)
        continue
    }

    if ($exitCode -eq 0) {
        Write-LoopLog ("clean exit after {0:N0}s -> next: 'continue'" -f $runtime)
        $script:fails = 0
        $script:rateFails = 0
        Start-InterruptibleSleep 4
        continue
    }

    if ($null -eq $exitCode) {
        # unknown exit code (redirected-process quirk): did real work?
        if ($runtime -ge 20 -or $stdoutTail.Length -gt 4000) {
            Write-LoopLog ("run ended after {0:N0}s (exit code unavailable) -> treating as completed, next: 'continue'" -f $runtime)
            $script:fails = 0
            $script:rateFails = 0
            Start-InterruptibleSleep 4
            continue
        }
        # fell through to crash-loop handling below (fast fail, tiny output)
        $exitCode = -1
    }

    # error path (known non-zero exit, or fast-fail crash)
    $script:fails++
    $wait = 5
    $script:rateFails = 0
    if ($script:fails -gt 1) { $wait = [Math]::Min(300, 15 * [Math]::Pow(2, $script:fails)) }
    $nextMsg = "initial prompt"
    if (-not $script:firstRun) { $nextMsg = "'continue'" }
    Write-LoopLog ("ERROR: exit {0} after {1:N0}s (fail #{2}) -> retrying with {3} in {4}s" -f `
        $exitCode, $runtime, $script:fails, $nextMsg, [int]$wait)
    Start-InterruptibleSleep ([int]$wait)
}
}
finally {
    Write-LoopLog "loop stopped"
}

