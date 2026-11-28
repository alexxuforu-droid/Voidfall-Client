# VOIDFRAME Phase B: fetch the Fabric loader 0.16.5 launch profile (the
# same metadata the official Fabric installer uses), which lists the
# runtime library coordinates our launcher/libs is missing (asm, mixin, etc).
$ErrorActionPreference = "Stop"
$profileUrl = "https://meta.fabricmc.net/v2/versions/loader/1.21.1/0.16.5/profile"
$out = Join-Path (Split-Path -Parent $PSScriptRoot) "launcher-data\fabric-profile.json"
Invoke-WebRequest -Uri $profileUrl -OutFile $out -UseBasicParsing -TimeoutSec 30
Write-Output "profile downloaded: $((Get-Item $out).Length) bytes"

$json = Get-Content $out -Raw | ConvertFrom-Json
Write-Output ("id: " + $json.id)
Write-Output "=== libraries ==="
foreach ($lib in $json.libraries) {
    Write-Output $lib.name
}
