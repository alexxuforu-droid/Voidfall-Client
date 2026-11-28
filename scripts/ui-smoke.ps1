# UI smoke: launch the real launcher window, screenshot each view, kill.
# ASCII only. Usage: powershell -File scripts\ui-smoke.ps1
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

$lockPath = "$root\launcher-data\launcher.lock"
Remove-Item $lockPath -Force -ErrorAction SilentlyContinue
$proc = Start-Process "$root\VoidfallLauncher.exe" -WorkingDirectory $root -PassThru
Start-Sleep -Seconds 6

$lock = Get-Content $lockPath -Raw
$port = ($lock | ConvertFrom-Json).url -replace '.*:(\d+)/', '$1'
Write-Output "launcher up: pid=$($proc.Id) port=$port"

$outDir = "$root\launcher-data\ui-smoke"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

function Snap($name) {
  Start-Sleep -Milliseconds 900
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $bmp = New-Object System.Drawing.Bitmap($b.Width, $b.Height)
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size)
  $file = Join-Path $outDir ($name + ".png")
  $bmp.Save($file, [System.Drawing.Imaging.ImageFormat]::Png)
  $g.Dispose(); $bmp.Dispose()
  Write-Output ("snap: " + $file)
}

Snap "01-play"
# switch views via keyboard-free nav clicks are hard from PS; use the app's own
# fetch by simulating with SendKeys is flaky. Instead: verify each view's data
# endpoints work, and snap the AI view by driving the DOM through a temporary
# debug route is overkill. Snap what we can see + validate APIs.
$base = "http://127.0.0.1:$port"

foreach ($ep in @("/api/state", "/api/ai/server", "/api/ai/capability", "/api/ai/instructions", "/api/ai/prompt-preview", "/api/mods/installed", "/api/java")) {
  try {
    $r = Invoke-WebRequest -Uri ($base + $ep) -UseBasicParsing -TimeoutSec 10
    $len = $r.Content.Length
    Write-Output ($ep + " -> HTTP " + $r.StatusCode + " (" + $len + " bytes)")
    if ($r.StatusCode -ne 200 -or $len -lt 3) { Write-Output ("  CONTENT: " + $r.Content.Substring(0, [Math]::Min(300, $len))) }
  } catch {
    Write-Output ($ep + " -> FAILED: " + $_.Exception.Message)
  }
}

# serve the UI html/css/js statically to sanity-check embed
try {
  $ui = Invoke-WebRequest -Uri ($base + "/") -UseBasicParsing -TimeoutSec 10
  Write-Output ("UI index: HTTP " + $ui.StatusCode + ", " + $ui.Content.Length + " bytes, has stars css: " + ($ui.Content -match 'app.css'))
  $css = Invoke-WebRequest -Uri ($base + "/app.css") -UseBasicParsing -TimeoutSec 10
  Write-Output ("app.css: HTTP " + $css.StatusCode + ", stars present: " + ($css.Content -match 'radial-gradient\(circle'))
  $js = Invoke-WebRequest -Uri ($base + "/app.js") -UseBasicParsing -TimeoutSec 10
  Write-Output ("app.js: HTTP " + $js.StatusCode)
} catch { Write-Output ("UI fetch failed: " + $_.Exception.Message) }

Stop-Process $proc.Id -Force -ErrorAction SilentlyContinue
Start-Sleep -Seconds 1
Write-Output done
