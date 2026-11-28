# Portable zip artifact: dist\VoidfallLauncher.exe + loader libs + icon,
# zipped for the no-installer crowd. ASCII only.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$dist = "$root\dist"
$stage = "$dist\portable-stage\Voidfall"

if (Test-Path "$dist\portable-stage") { Remove-Item "$dist\portable-stage" -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$stage\launcher\libs", "$stage\res" | Out-Null

Copy-Item "$dist\VoidfallLauncher.exe" $stage
Copy-Item "$root\launcher\libs\*" "$stage\launcher\libs" -Recurse
Copy-Item "$root\launcher\res\icon.ico" "$stage\res"

Compress-Archive -Path "$dist\portable-stage\Voidfall" -DestinationPath "$dist\Voidfall-4.6.0-portable.zip" -Force
Remove-Item "$dist\portable-stage" -Recurse -Force
Write-Output ("portable zip: " + (Get-Item "$dist\Voidfall-4.6.0-portable.zip").Length + " bytes")
