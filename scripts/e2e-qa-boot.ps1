#!/usr/bin/env pwsh
# P6.1/6.4 (ONE_VOID_PLAN) — the mod-in-a-real-game CI gate.
#
# Arms the mod's auto-QA (qa.autoTestOnLaunch marker), boots the real
# game via the launcher's headless launch path, waits for the
# consolidated qa-report.json, parses the verdict, kills the game clean.
#
# Exit 0 = QA PASS; 1 = FAIL (CI red). Everything the report covers:
# selftest contract checks, moduletest x N modules, AI offline smoke.

$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent $PSScriptRoot
$cfgDir = Join-Path $repo "instances\default\config\voidclient"
$report = Join-Path $cfgDir "qa-report.json"
$armFile = Join-Path $cfgDir "qa.autoTestOnLaunch"

Write-Output "== QA boot gate: arming autoTestOnLaunch =="
New-Item -ItemType Directory -Force -Path $cfgDir | Out-Null
Set-Content -Path $armFile -Value "armed by e2e-qa-boot.ps1"
if (Test-Path $report) { Remove-Item $report -Force }
Write-Output "armed: $armFile"

# Boot the game via the existing e2e launch path (serverless quick boot,
# auto-join a singleplayer world is driven by the mod's QA path on join).
$boot = Join-Path $PSScriptRoot "e2e-launch-full.ps1"
if (Test-Path $boot) {
  Write-Output "== launching the real game (e2e-launch-full) =="
  # The launch script manages its own lifecycle; run it in a job so we
  # can watch for the report without blocking on the game window.
  $job = Start-Job -ScriptBlock {
    param($b, $r)
    & powershell -ExecutionPolicy Bypass -File $b 2>&1 | Out-Null
  } -ArgumentList $boot, $report
} else {
  Write-Output "WARN e2e-launch-full.ps1 not found — assuming a game is already running"
}

# Wait up to 10 minutes for the report (moduletest alone is ~30 modules
# x 5 ticks + boot ~2-4 min on cold gradle).
$deadline = (Get-Date).AddMinutes(10)
Write-Output "== waiting for qa-report.json (max 10 min) =="
while (-not (Test-Path $report) -and (Get-Date) -lt $deadline) {
  Start-Sleep -Seconds 5
  Write-Host -NoNewline "."
}
Write-Output ""

if (-not (Test-Path $report)) {
  Write-Output "QA BOOT FAIL: report never arrived — the mod did not run its self-QA"
  Stop-Job $job -ErrorAction SilentlyContinue
  exit 1
}

# Parse the verdict.
$json = Get-Content $report -Raw | ConvertFrom-Json
Write-Output "== qa-report.json =="
Write-Output ("  selftest:   " + $json.selftest)
Write-Output ("  moduletest: " + $json.moduletest)
Write-Output ("  aiSmoke:    " + $json.aiSmoke)
Write-Output ("  verdict:    " + $json.verdict)
Write-Output ("  elapsed:    " + $json.elapsedMs + "ms")

# Clean shutdown: the launch script handles the game; stop our job.
Stop-Job $job -ErrorAction SilentlyContinue
Remove-Job $job -ErrorAction SilentlyContinue

if ($json.verdict -eq "PASS") {
  Write-Output "QA BOOT GATE PASS"
  exit 0
} else {
  Write-Output "QA BOOT GATE FAIL"
  exit 1
}
