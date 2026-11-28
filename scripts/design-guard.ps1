# Guard: verify every getElementById in app.js exists in index.html,
# and the Phase E6 design contract on app.css. ASCII only.
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

$js = Get-Content "$root\launcher\ui\app.js" -Raw
$html = Get-Content "$root\launcher\ui\index.html" -Raw
$css = Get-Content "$root\launcher\ui\app.css" -Raw

# 1. ID contract: every referenced id exists in the HTML
$ids = [regex]::Matches($js, '\$\("([a-zA-Z0-9_-]+)"\)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
$missing = @()
foreach ($id in $ids) {
  if ($html -notmatch ('id="' + $id + '"')) { $missing += $id }
}
if ($missing.Count) {
  Write-Output "ID CONTRACT FAIL - referenced but missing from HTML:"
  $missing | ForEach-Object { Write-Output ("  " + $_) }
} else {
  Write-Output ("ID contract: OK (" + $ids.Count + " ids referenced, all present)")
}

# 2. E6 guards on app.css
$fails = @()

# no .chamfer
if ($css -match '\.chamfer') { $fails += "chamfer class present" }

# font sizes: count distinct
$fontSizes = [regex]::Matches($css, 'font-size:\s*([\d.]+)px') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
Write-Output ("font sizes used: " + ($fontSizes -join ", "))
if ($fontSizes.Count -gt 8) { $fails += "more than 8 font sizes" }

# hex literals in css (excluding :root token block)
$rootEnd = $css.IndexOf("}", $css.IndexOf(":root"))
$body = $css.Substring($rootEnd)
$hexes = [regex]::Matches($body, '#[0-9a-fA-F]{3,8}\b') | ForEach-Object { $_.Value.ToLower() } | Sort-Object -Unique
Write-Output ("hex literals outside :root: " + $hexes.Count + " -> " + ($hexes -join " "))
if ($hexes.Count -gt 6) { $fails += ("hex literal count " + $hexes.Count + " > 6") }

# letter-spacing walls (>10px would be silly; check none above 0.5em)
$ls = [regex]::Matches($css, 'letter-spacing:\s*([\d.]+)px') | ForEach-Object { [double]$_.Groups[1].Value }
$big = $ls | Where-Object { $_ -gt 10 }
if ($big) { $fails += "letter-spacing above 10px: $big" }

# reduced-motion present
if ($css -notmatch 'prefers-reduced-motion') { $fails += "no prefers-reduced-motion" }

# starfield/animated backgrounds must NOT exist
if ($css -match '\.starfield') { $fails += "starfield class present" }
if ($css -match '@keyframes starfall') { $fails += "starfall animation present" }

# focus-visible count >= interactive elements check (rough)
$focusCount = ([regex]::Matches($css, 'focus-visible')).Count
Write-Output ("focus-visible mentions: " + $focusCount)
if ($focusCount -lt 6) { $fails += "too few focus-visible rules" }

if ($fails.Count) {
  Write-Output "DESIGN CONTRACT FAILS:"
  $fails | ForEach-Object { Write-Output ("  - " + $_) }
  exit 1
}
Write-Output "DESIGN CONTRACT: PASS"
