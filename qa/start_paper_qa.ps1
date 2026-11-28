$ErrorActionPreference = 'Stop'
$fixture = Join-Path $PSScriptRoot 'paper\1.21.1'
$jar = Join-Path $fixture 'paper-1.21.1-133.jar'
$eula = Join-Path $fixture 'eula.txt'

if (!(Test-Path -LiteralPath $jar)) {
    & (Join-Path $PSScriptRoot 'download_paper.ps1')
}
if (!(Test-Path -LiteralPath $eula) -or !(Select-String -LiteralPath $eula -Pattern '^eula=true\s*$' -Quiet)) {
    throw "EULA not accepted. Review the EULA, then create $eula with eula=true."
}

Push-Location $fixture
try {
    & java -Xms512M -Xmx2G -jar $jar --nogui
} finally {
    Pop-Location
}
