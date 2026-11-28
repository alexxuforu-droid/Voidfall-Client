# Downloads the pinned Paper build used by the local Mineflayer QA harness.
# The URL and SHA-256 come from qa/paper/builds.json; the jar itself is not
# in the repo (it is a 47 MB download).
$ErrorActionPreference = 'Stop'
$meta = Get-Content (Join-Path $PSScriptRoot 'paper\builds.json') -Raw | ConvertFrom-Json
$fixture = Join-Path $PSScriptRoot "paper\$($meta.minecraftVersion)"
$jar = Join-Path $fixture $meta.jar

if (Test-Path -LiteralPath $jar) {
    $hash = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($hash -eq $meta.sha256) {
        Write-Output "paper fixture present: $jar"
        exit 0
    }
    Remove-Item -LiteralPath $jar -Force
}

New-Item -ItemType Directory -Force -Path $fixture | Out-Null
Write-Output "downloading $($meta.jar) ..."
& curl.exe -L --fail --silent --show-error --output $jar $meta.url
if ($LASTEXITCODE -ne 0) { throw "paper download failed (curl exit $LASTEXITCODE)" }

$hash = (Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash.ToLowerInvariant()
if ($hash -ne $meta.sha256) {
    Remove-Item -LiteralPath $jar -Force
    throw "sha256 mismatch: got $hash, expected $($meta.sha256)"
}
Write-Output "verified: $jar"
