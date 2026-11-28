# Build both distribution artifacts into dist\:
#   1. VoidfallLauncher.exe (the raw binary, also the installer payload)
#   2. VoidfallSetup-<ver>.exe (Inno Setup per-user installer)
# Portable zip is built by CI or on demand. ASCII only.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$dist = "$root\dist"
New-Item -ItemType Directory -Force -Path $dist | Out-Null

Write-Output "==> building launcher (release flags)"
Push-Location "$root\launcher"
go build -trimpath -ldflags="-s -w -H windowsgui" -o "$dist\VoidfallLauncher.exe" .
if ($LASTEXITCODE -ne 0) { throw "go build failed" }
Pop-Location

$exe = Get-Item "$dist\VoidfallLauncher.exe"
Write-Output ("    binary: " + $exe.Length + " bytes")
if ($exe.Length -gt 26214400) { throw "size budget exceeded (25MB)" }

Write-Output "==> building installer"
$iscc = "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe"
if (-not (Test-Path $iscc)) { $iscc = "C:\Program Files (x86)\Inno Setup 6\ISCC.exe" }
if (-not (Test-Path $iscc)) { throw "Inno Setup 6 not found" }
& $iscc "$root\installer.iss" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "ISCC failed" }

Get-ChildItem $dist | ForEach-Object { Write-Output ("    " + $_.Name + "  " + $_.Length + " bytes") }
Write-Output "OK"
