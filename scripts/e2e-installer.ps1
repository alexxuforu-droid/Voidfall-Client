# E2E the installer: silent install -> shortcut + installed launcher works
# -> silent uninstall -> everything removed. ASCII only.
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
$setup = "$root\dist\VoidfallSetup-4.6.0.exe"
$installDir = "$env:LOCALAPPDATA\Voidfall"

if (Test-Path $installDir) {
  Write-Output "pre-existing install found - uninstalling first"
  Start-Process $setup -ArgumentList "/VERYSILENT /SUPPRESSMSGBOXES" -Wait
}

Write-Output "=== install (silent) ==="
$p = Start-Process $setup -ArgumentList "/VERYSILENT /SUPPRESSMSGBOXES /NORESTART" -PassThru -Wait
Write-Output ("exit code: " + $p.ExitCode)

$exe = "$installDir\VoidfallLauncher.exe"
$haveExe = Test-Path $exe
$haveLibs = Test-Path "$installDir\launcher\libs\fabric-loader-0.16.5.jar"
Write-Output ("installed exe: " + $haveExe + "  loader libs: " + $haveLibs)

$startMenu = "$env:APPDATA\Microsoft\Windows\Start Menu\Programs\Voidfall"
$shortcut = Get-ChildItem $startMenu -Filter "*.lnk" -ErrorAction SilentlyContinue | Select-Object -First 1
Write-Output ("start menu shortcut: " + ($null -ne $shortcut))

$desktop = Get-ChildItem "$env:USERPROFILE\Desktop" -Filter "Voidfall.lnk" -ErrorAction SilentlyContinue
$desktopOk = ($null -ne $desktop)
Write-Output ("desktop shortcut: " + $desktopOk)

Write-Output "=== installed launcher boots ==="
Remove-Item "$installDir\launcher-data\launcher.lock" -Force -ErrorAction SilentlyContinue
$proc = Start-Process $exe -WorkingDirectory $installDir -PassThru
Start-Sleep -Seconds 6
$lock = Get-Content "$installDir\launcher-data\launcher.lock" -Raw -ErrorAction SilentlyContinue
$port = ""
if ($lock) { $port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1' }
if ($port) {
  Write-Output ("installed launcher serving on " + $port)
  try {
    $r = Invoke-WebRequest -Uri ("http://127.0.0.1:" + $port + "/api/state") -UseBasicParsing -TimeoutSec 10
    Write-Output ("api/state: HTTP " + $r.StatusCode)
  } catch { Write-Output ("api/state FAILED: " + $_.Exception.Message) }
} else {
  Write-Output "FAIL: installed launcher did not serve"
}
Stop-Process $proc.Id -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 2
Get-Process VoidfallLauncher -ErrorAction SilentlyContinue | Stop-Process -Force

Write-Output "=== uninstall (silent) ==="
$unin = Get-ChildItem $installDir -Filter "unins*.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($unin) {
  $pu = Start-Process $unin.FullName -ArgumentList "/VERYSILENT /SUPPRESSMSGBOXES /NORESTART" -PassThru -Wait
  Write-Output ("uninstall exit code: " + $pu.ExitCode)
} else { Write-Output "FAIL: no uninstaller exe found" }

Start-Sleep -Seconds 3
$dirGone = -not (Test-Path $installDir)
$menuGone = -not (Test-Path $startMenu)
Write-Output ("install dir removed: " + $dirGone + "  start menu removed: " + $menuGone)

$ok = $haveExe -and $haveLibs -and ($null -ne $shortcut) -and $desktopOk -and $port -and $dirGone -and $menuGone
Write-Output ("VERDICT: " + $(if ($ok) {"PASS"} else {"FAIL"}))
if (-not $ok) { exit 1 }
