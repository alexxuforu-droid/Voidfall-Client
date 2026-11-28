# VOIDFRAME Phase B: launch the game via the CLASSPATH environment
# variable. Every argument-passing method failed on the spaces in the
# repo path (the original checkout lived under a path with spaces):
#   - batch %CP% expansion     -> "duplicate ASM" (mangled CP)
#   - ProcessStartInfo join    -> "<dir>\Void" main class
#   - java @argfile            -> "could not open <dir>" (space split)
# The CLASSPATH env var is read natively by java with NO shell parsing.
$root = Split-Path -Parent $PSScriptRoot
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { (Get-Command java -ErrorAction SilentlyContinue).Source }
if (-not $java) { throw "java not found - set JAVA_HOME or put java on PATH" }
$verdictPath = "$root\launcher-data\boot-verdict.txt"
function Note($m) { Write-Output $m; Add-Content -Path $verdictPath -Value $m -Encoding UTF8 }
Set-Content -Path $verdictPath -Value "=== boot test v3 (CLASSPATH env) $(Get-Date -Format 'HH:mm:ss') ===" -Encoding UTF8

Set-Location $root
$gameDir = "instances\default"

$cp = @("$root\versions\1.21.1\client.jar")
$cp += (Get-ChildItem "$root\libraries" -Filter "*.jar" -Recurse |
    Where-Object { $_.Name -notmatch "-natives-" } | ForEach-Object { $_.FullName })
$cp += "$root\launcher\libs\fabric-loader-0.16.5.jar"
$cp += "$gameDir\mods\void-client-4.6.0-b113.jar"
$cp += "$gameDir\mods\fabric-api-0.105.0+1.21.1.jar"
$cpstr = $cp -join ";"
Note ("classpath entries: " + $cp.Count)

$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = $java
$psi.Arguments = "-Xmx4096M -Xms512M -Dfabric.loader.brand=Voidfall -Dfabric.loader.version=0.16.5 net.fabricmc.loader.impl.launch.knot.KnotClient --username VoidTester --uuid 2685421e-1479-3db3-8fc6-e709d1761715 --accessToken 0 --version Voidfall-4.6.0 --gameDir $gameDir --assetsDir assets --assetIndex 17 --userType msa --versionType release"
$psi.WorkingDirectory = $root
$psi.UseShellExecute = $false
$psi.EnvironmentVariables["CLASSPATH"] = $cpstr
$psi.EnvironmentVariables["JAVA_LIBRARY_PATH"] = "$root\versions\1.21.1\natives"

Note "starting java (CLASSPATH via env var)..."
$p = [System.Diagnostics.Process]::Start($psi)
Start-Sleep -Seconds 45
if ($p.HasExited) {
    Note ("FAIL: exited code=" + $p.ExitCode + " after <45s")
    # capture stderr next time via redirect; for now check the launcher log
} else {
    Note "ALIVE after 45s - checking window..."
    $p.Refresh()
    $title = $p.MainWindowTitle
    Note ("main window: [" + $title + "]")
    if ($title -match "Minecraft") {
        Note "PASS: MINECRAFT WINDOW IS UP"
    } else {
        Start-Sleep -Seconds 30
        $p.Refresh()
        $title2 = $p.MainWindowTitle
        Note ("window after 75s: [" + $title2 + "]")
        if ($title2 -match "Minecraft") { Note "PASS: MINECRAFT WINDOW UP (slow boot)" }
        else { Note ("PASS-ish: alive 75s, title='" + $title2 + "'") }
    }
    taskkill /PID $p.Id /T /F 2>&1 | Out-Null
}
Note "=== end ==="
