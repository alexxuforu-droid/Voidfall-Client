# VOIDFRAME Phase A: generate launcher/res/icon.ico (multi-size PNG-in-ICO)
# from the mod's brand icon. Run: powershell -File scripts\make-icon.ps1
param(
    [string]$Src = "src\main\resources\assets\voidclient\icon.png",
    [string]$Out = "launcher\res\icon.ico"
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing

$root = Split-Path $PSScriptRoot -Parent
$srcPath = Join-Path $root $Src
$outPath = Join-Path $root $Out
$outDir = Split-Path $outPath -Parent
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$source = [System.Drawing.Image]::FromFile($srcPath)
$sizes = @(16, 24, 32, 48, 64, 128, 256)
$pngs = New-Object System.Collections.Generic.List[byte[]]

foreach ($s in $sizes) {
    $bmp = New-Object System.Drawing.Bitmap $s, $s
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.DrawImage($source, 0, 0, $s, $s)
    $g.Dispose()
    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $pngs.Add($ms.ToArray())
}
$source.Dispose()

# ICO container: 6-byte header + one 16-byte dir entry per image + PNG data.
# PNG-in-ICO requires Vista+ (fine: we target Win10/11 for WebView2).
$fs = [System.IO.File]::Create($outPath)
$bw = New-Object System.IO.BinaryWriter($fs)
$bw.Write([uint16]0)               # reserved
$bw.Write([uint16]1)               # type = icon
$bw.Write([uint16]$pngs.Count)     # image count

$dataOffset = 6 + 16 * $pngs.Count
for ($i = 0; $i -lt $pngs.Count; $i++) {
    $s = $sizes[$i]
    $sizeByte = if ($s -ge 256) { 0 } else { $s }
    $bw.Write([byte]$sizeByte)     # width
    $bw.Write([byte]$sizeByte)     # height
    $bw.Write([byte]0)             # palette
    $bw.Write([byte]0)             # reserved
    $bw.Write([uint16]1)           # color planes
    $bw.Write([uint16]32)          # bits per pixel
    $bw.Write([uint32]$pngs[$i].Length)
    $bw.Write([uint32]$dataOffset)
    $dataOffset += $pngs[$i].Length
}
foreach ($png in $pngs) { $bw.Write($png) }
$bw.Flush(); $fs.Close()

$size = (Get-Item $outPath).Length
Write-Output "Wrote $outPath ($size bytes, $($sizes.Count) sizes: $($sizes -join ' '))"
