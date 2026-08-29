# VOIDFALL LOOP MONITOR v4 - control deck for voidfall-loop.ps1
# Design: Voidfall system pushed hard - frameless chrome, drifting nebula,
#         shimmer sweep, halo status, color-coded live log, technical type.
#
#   * custom frameless window (drag / resize / aero-snap via WindowChrome)
#   * MODEL SWITCHER - instant fallback list, live refresh from `opencode models`
#     in the background (zero startup lag); saved live to logs/loop-control.json
#   * MANUAL PROMPT - Send now interrupts current run -> SAME session via --continue;
#     Queue waits for next natural cycle
#   * WHAT IT BUILT - fed by logs/DONE.log with explicit empty state
#   * LIVE LOG - virtualized, color-coded by line type (errors/kills/interrupts/ok)
# Usage:  powershell -File voidfall-monitor.ps1 [-UnitTest] [-NoAutostart]

param([switch]$UnitTest,
      [switch]$NoAutostart)

$ErrorActionPreference = "Stop"
$Repo = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $Repo
$LoopScript    = Join-Path $Repo "voidfall-loop.ps1"
$LogDir        = Join-Path $Repo "logs"
$LogPath       = Join-Path $LogDir "voidfall-loop.log"
$DonePath      = Join-Path $LogDir "DONE.log"
$ControlPath   = Join-Path $LogDir "loop-control.json"
$QueuePath     = Join-Path $LogDir "prompt-queue.jsonl"
$InterruptPath = Join-Path $LogDir "loop-interrupt.flag"
$TailMax = 60

$FallbackModels = @(
    "opencode/x-preview-f-free",
    "opencode/hy3-free",
    "opencode/mimo-v2.5-free",
    "opencode/muse-spark-1.2-contributor-free",
    "opencode/nemotron-3-ultra-free",
    "opencode/nemotron-3.5-lightning-free",
    "opencode/big-pickle"
)
$DefaultModel = "opencode/x-preview-f-free"
$Variants = @("max", "high", "medium", "low", "")

# ---------- shared helpers ----------

function Clean-AgentLine([string]$s) {
    if (-not $s) { return "" }
    $s = [regex]::Replace($s, "\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)", "")
    $s = [regex]::Replace($s, "\x1b\[[0-9;:<=>?]*[A-Za-z]", "")
    $s = [regex]::Replace($s, "\x1b[@-_]", "")
    $s = [regex]::Replace($s, "[\x00-\x08\x0B-\x1F\x7F]", "")
    return $s.TrimEnd()
}

function Get-StatsFromLines([string[]]$lines) {
    $s = @{ Runs = 0; Cleans = 0; Errors = 0; Kills = 0; Label = "" }
    foreach ($l in $lines) {
        if ($l -notmatch '^\[[^\]]*\]\s*(.*)$') { continue }
        $body = $Matches[1]
        if ($body -match '^START opencode run \((.*)\)\s*$') {
            $s.Runs++; $s.Label = $Matches[1]
        }
        elseif ($body.StartsWith("clean exit")) { $s.Cleans++ }
        elseif ($body.StartsWith("WATCHDOG:")) { $s.Kills++ }
        elseif ($body.StartsWith("INTERRUPT:")) { $s.Kills++ }
        elseif ($body.StartsWith("ERROR:")) { $s.Errors++ }
    }
    return $s
}

function Get-DoneEntries([string[]]$lines) {
    $out = @()
    foreach ($l in $lines) {
        if ($l -match '^\[([^\]]+)\]\s+(.+)$') {
            $out += [pscustomobject]@{ Time = $Matches[1].Trim(); Text = $Matches[2].Trim() }
        }
    }
    return $out
}

function Read-ControlCfg {
    if (Test-Path $ControlPath) {
        try { return Get-Content $ControlPath -Raw | ConvertFrom-Json } catch { }
    }
    return $null
}

function Write-ControlCfg([string]$model, [string]$variant, [int]$stall) {
    @{ model = $model; variant = $variant; stallSecs = [int]$stall } |
        ConvertTo-Json -Compress | Set-Content -Path $ControlPath -Encoding UTF8
}

function Get-QueueCount {
    if (-not (Test-Path $QueuePath)) { return 0 }
    return @(Get-Content $QueuePath -ErrorAction SilentlyContinue | Where-Object { $_ -and $_.Trim() }).Count
}

function Push-Prompt([string]$text) {
    $obj = @{ ts = (Get-Date -Format "yyyy-MM-dd HH:mm"); text = $text } | ConvertTo-Json -Compress
    Add-Content -Path $QueuePath -Value $obj -Encoding UTF8
}

function Pop-Prompt {
    if (-not (Test-Path $QueuePath)) { return $null }
    $lines = @(Get-Content $QueuePath -ErrorAction SilentlyContinue | Where-Object { $_ -and $_.Trim() })
    if ($lines.Count -eq 0) {
        Remove-Item $QueuePath -Force -ErrorAction SilentlyContinue
        return $null
    }
    $first = $lines[0].TrimStart([char]0xFEFF)
    $rest  = @($lines | Select-Object -Skip 1)
    if ($rest.Count -gt 0) { Set-Content -Path $QueuePath -Value $rest -Encoding UTF8 }
    else { Remove-Item $QueuePath -Force -ErrorAction SilentlyContinue }
    try { return [string](($first | ConvertFrom-Json).text) } catch { return $first }
}

function Clear-PromptQueue { Remove-Item $QueuePath -Force -ErrorAction SilentlyContinue }

function Send-Interrupt { Set-Content -Path $InterruptPath -Value "now" -Encoding ASCII }

if ($UnitTest) {
    $sample = @(
        '[2026-08-26 01:00:00] START opencode run (initial prompt)',
        "[2026-08-26 01:05:00] clean exit after 300s -> next: 'continue'",
        "[2026-08-26 01:06:00] START opencode run ('continue')",
        '[2026-08-26 01:07:00] WATCHDOG: no output for 360s -> killing PID 123',
        "[2026-08-26 01:08:00] ERROR: exit 1 after 9s (fail #1) -> retrying with 'continue' in 90s",
        "agent| noise line should be ignored"
    )
    $s = Get-StatsFromLines $sample
    if ($s.Runs -ne 2)   { throw "runs=$($s.Runs)" }
    if ($s.Cleans -ne 1) { throw "cleans=$($s.Cleans)" }
    if ($s.Kills -ne 1)  { throw "kills=$($s.Kills)" }
    if ($s.Errors -ne 1) { throw "errors=$($s.Errors)" }
    if ($s.Label -ne "'continue'") { throw "label=$($s.Label)" }

    $d = @(Get-DoneEntries @('[2026-08-26 02:00:00] Built KillAura module', 'garbage'))
    if ($d.Count -ne 1) { throw "done count=$($d.Count)" }
    if ($d[0].Text -ne 'Built KillAura module') { throw "done text=$($d[0].Text)" }

    $c = Clean-AgentLine "$([char]27)[91m$([char]27)[1mRate limit$([char]27)[0m ok"
    if ($c -ne 'Rate limit ok') { throw "clean1=[$c]" }
    $m = Clean-AgentLine "$([char]27)[<35;1234;567M mouse noise"
    if ($m.Trim() -ne 'mouse noise') { throw "clean2=[$m]" }

    $tmp = Join-Path ([IO.Path]::GetTempPath()) ("vfmon-test-" + [IO.Path]::GetRandomFileName())
    New-Item -ItemType Directory -Force -Path $tmp | Out-Null
    $realQueue = $QueuePath
    $realControl = $ControlPath
    try {
        Set-Variable -Name QueuePath -Value (Join-Path $tmp "q.jsonl") -Scope Script
        if ((Get-QueueCount) -ne 0) { throw "queue should start empty" }
        Push-Prompt "first prompt"
        Push-Prompt "second prompt"
        if ((Get-QueueCount) -ne 2) { throw "queue count=$(Get-QueueCount)" }
        if ((Pop-Prompt) -ne "first prompt") { throw "fifo p1" }
        if ((Pop-Prompt) -ne "second prompt") { throw "fifo p2" }
        if ((Pop-Prompt) -ne $null) { throw "should be empty" }

        Set-Variable -Name ControlPath -Value (Join-Path $tmp "ctl.json") -Scope Script
        Write-ControlCfg "test/model" "max" 123
        $cfg = Read-ControlCfg
        if ($cfg.model -ne "test/model") { throw "cfg model=$($cfg.model)" }
        if ($cfg.stallSecs -ne 123) { throw "cfg stall=$($cfg.stallSecs)" }
    }
    finally {
        Set-Variable -Name QueuePath -Value $realQueue -Scope Script
        Set-Variable -Name ControlPath -Value $realControl -Scope Script
        Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    }
    Write-Host "UNIT TESTS PASS"
    exit 0
}

# ---------- runtime state ----------

if (-not (Test-Path $LogDir)) { New-Item -ItemType Directory -Force -Path $LogDir | Out-Null }

$script:stats = @{ Runs = 0; Cleans = 0; Errors = 0; Kills = 0; Label = "" }
if (Test-Path $LogPath) { $script:stats = Get-StatsFromLines (Get-Content $LogPath) }
$script:logOffset = 0
if (Test-Path $LogPath) { $script:logOffset = (Get-Item $LogPath).Length }
$script:tail = New-Object System.Collections.Generic.List[string]
$script:lastDoneHash = ""
$script:runStart = $null
$script:loopPids = New-Object System.Collections.Generic.List[int]
if ($script:stats.Label) { $script:runStart = Get-Date }
Remove-Item $InterruptPath -Force -ErrorAction SilentlyContinue

$script:prev = @{ Runs = -1; Cleans = -1; Errors = -1; Kills = -1 }
$initCfg = Read-ControlCfg
$initModel   = if ($initCfg -and $initCfg.model)   { [string]$initCfg.model }   else { $DefaultModel }
$initVariant = if ($null -ne $initCfg -and $null -ne $initCfg.variant) { [string]$initCfg.variant } else { "max" }
$initStall   = if ($initCfg -and $initCfg.stallSecs) { [int]$initCfg.stallSecs } else { 360 }
Write-ControlCfg $initModel $initVariant $initStall

$script:runningCache = $false
$script:lastScan     = (Get-Date).AddYears(-1)
$script:modelPoll    = $null      # async opencode-models job handle

function Find-RunningLoops {
    Get-CimInstance Win32_Process -Filter "Name LIKE 'powershell%'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match 'voidfall-loop\.ps1' } |
        Select-Object -ExpandProperty ProcessId
}

function Test-LoopRunning {
    # throttled scan - CIM queries are too heavy for every tick
    if (((Get-Date) - $script:lastScan).TotalMilliseconds -gt 1800) {
        $script:lastScan = Get-Date
        $script:runningCache = @(Find-RunningLoops).Count -gt 0
    }
    return $script:runningCache
}

function Read-NewLogLines {
    if (-not (Test-Path $LogPath)) { return @() }
    $len = (Get-Item $LogPath).Length
    $reset = $false
    if ($len -lt $script:logOffset) { $script:logOffset = 0; $reset = $true }
    if ($len -eq $script:logOffset) { return @() }
    $bytes = New-Object byte[] ($len - $script:logOffset)
    $fs = [IO.File]::Open($LogPath, 'Open', 'Read', 'ReadWrite')
    try {
        [void]$fs.Seek($script:logOffset, 'Begin')
        [void]$fs.Read($bytes, 0, $bytes.Length)
        $script:logOffset = $len
    } finally { $fs.Close() }
    $text = [Text.Encoding]::UTF8.GetString($bytes)
    $lines = $text -split "`r?`n" | Where-Object { $_.Trim() } | ForEach-Object { Clean-AgentLine $_ } | Where-Object { $_.Trim() }
    if ($reset) { $script:stats = Get-StatsFromLines (Get-Content $LogPath) }
    else {
        foreach ($l in $lines) {
            if ($l -match '^START opencode run') { $script:runStart = Get-Date }
        }
        $u = Get-StatsFromLines $lines
        $script:stats.Runs += $u.Runs; $script:stats.Cleans += $u.Cleans
        $script:stats.Errors += $u.Errors; $script:stats.Kills += $u.Kills
        if ($u.Label) { $script:stats.Label = $u.Label }
    }
    return $lines
}

function Start-Loop {
    foreach ($p in (Find-RunningLoops)) { $script:loopPids.Add([int]$p) }
    if ($script:loopPids.Count -gt 0) { return }
    Remove-Item $InterruptPath -Force -ErrorAction SilentlyContinue
    $pex = Join-Path $env:SystemRoot "System32\WindowsPowerShell\v1.0\powershell.exe"
    $proc = Start-Process -FilePath $pex `
        -ArgumentList ('-NoProfile -ExecutionPolicy Bypass -File "{0}"' -f $LoopScript) `
        -WindowStyle Hidden -PassThru
    $script:loopPids.Add($proc.Id)
    $script:runStart = Get-Date
    $script:lastScan = (Get-Date).AddYears(-1)
}

function Stop-Loop {
    $all = @(Find-RunningLoops) + @($script:loopPids)
    foreach ($p in ($all | Sort-Object -Unique)) {
        & taskkill /PID $p /T /F 2>$null | Out-Null
    }
    $script:loopPids.Clear()
    $script:lastScan = (Get-Date).AddYears(-1)
}

Add-Type -AssemblyName PresentationFramework, PresentationCore, WindowsBase, System.Xaml

$xaml = @'
<Window xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
        xmlns:x="http://schemas.microsoft.com/winfx/2006/xaml"
        xmlns:shell="clr-namespace:System.Windows.Shell;assembly=PresentationFramework"
        Title="VOIDFALL LOOP" Height="810" Width="1060" MinWidth="920" MinHeight="690"
        Background="#070B16" WindowStartupLocation="CenterScreen" UseLayoutRounding="True"
        WindowStyle="None" ResizeMode="CanResize">
  <shell:WindowChrome.WindowChrome>
    <shell:WindowChrome CaptionHeight="46" ResizeBorderThickness="7" GlassFrameThickness="0"
                        CornerRadius="0" UseAeroCaptionButtons="False"/>
  </shell:WindowChrome.WindowChrome>

  <Window.Resources>
    <SolidColorBrush x:Key="PanelBg" Color="#0F1930"/>
    <SolidColorBrush x:Key="PanelStroke" Color="#1E3A52"/>
    <SolidColorBrush x:Key="Accent" Color="#00D4AA"/>

    <!-- dark, quiet item containers for both lists -->
    <Style TargetType="ListBoxItem">
      <Setter Property="Background" Value="Transparent"/>
      <Setter Property="Padding" Value="0"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="ListBoxItem">
            <Border x:Name="Bd" Background="{TemplateBinding Background}" Padding="{TemplateBinding Padding}">
              <ContentPresenter/>
            </Border>
            <ControlTemplate.Triggers>
              <Trigger Property="IsMouseOver" Value="True">
                <Setter TargetName="Bd" Property="Background" Value="#10203A"/>
              </Trigger>
              <Trigger Property="IsSelected" Value="True">
                <Setter TargetName="Bd" Property="Background" Value="#132A46"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>

    <LinearGradientBrush x:Key="AccentGrad" StartPoint="0,0" EndPoint="0,1">
      <GradientStop Color="#2BE8C4" Offset="0"/>
      <GradientStop Color="#00B894" Offset="1"/>
    </LinearGradientBrush>
    <LinearGradientBrush x:Key="GhostGrad" StartPoint="0,0" EndPoint="0,1">
      <GradientStop Color="#14243E" Offset="0"/>
      <GradientStop Color="#0D1830" Offset="1"/>
    </LinearGradientBrush>
    <LinearGradientBrush x:Key="RuleGrad" StartPoint="0,0" EndPoint="1,0">
      <GradientStop Color="#0000D4AA" Offset="0"/>
      <GradientStop Color="#AA00D4AA" Offset="0.35"/>
      <GradientStop Color="#3300D4AA" Offset="1"/>
    </LinearGradientBrush>

    <Style TargetType="ToolTip">
      <Setter Property="Background" Value="#0E1A2C"/>
      <Setter Property="Foreground" Value="#BFD6DA"/>
      <Setter Property="BorderBrush" Value="#274A66"/>
      <Setter Property="FontFamily" Value="Segoe UI"/>
      <Setter Property="FontSize" Value="11.5"/>
      <Setter Property="Padding" Value="10,6"/>
      <Setter Property="HasDropShadow" Value="False"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="ToolTip">
            <Border Background="{TemplateBinding Background}" BorderBrush="{TemplateBinding BorderBrush}"
                    BorderThickness="1" CornerRadius="6" Padding="{TemplateBinding Padding}">
              <Border.Effect><DropShadowEffect BlurRadius="14" ShadowDepth="2" Opacity="0.45"/></Border.Effect>
              <ContentPresenter/>
            </Border>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>

    <Style x:Key="Caption" TargetType="TextBlock">
      <Setter Property="FontFamily" Value="Bahnschrift"/>
      <Setter Property="Foreground" Value="#56718A"/>
      <Setter Property="FontSize" Value="10"/>
      <Setter Property="FontWeight" Value="SemiBold"/>
      <Setter Property="Margin" Value="1,0,0,5"/>
    </Style>

    <!-- titlebar buttons -->
    <Style x:Key="CapBtn" TargetType="Button">
      <Setter Property="Width" Value="42"/><Setter Property="Height" Value="32"/>
      <Setter Property="Background" Value="Transparent"/>
      <Setter Property="Foreground" Value="#6E8CA0"/>
      <Setter Property="FontFamily" Value="Segoe MDL2 Assets"/>
      <Setter Property="FontSize" Value="11"/>
      <Setter Property="Cursor" Value="Hand"/>
      <Setter Property="Focusable" Value="False"/>
      <Setter Property="shell:WindowChrome.IsHitTestVisibleInChrome" Value="True"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="Button">
            <Border x:Name="Bd" Background="{TemplateBinding Background}">
              <ContentPresenter HorizontalAlignment="Center" VerticalAlignment="Center"/>
            </Border>
            <ControlTemplate.Triggers>
              <Trigger Property="IsMouseOver" Value="True">
                <Setter TargetName="Bd" Property="Background" Value="#1A2C48"/>
                <Setter Property="Foreground" Value="#DFEEEA"/>
              </Trigger>
              <Trigger Property="IsPressed" Value="True">
                <Setter TargetName="Bd" Property="Opacity" Value="0.7"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>
    <Style x:Key="CloseBtn" TargetType="Button" BasedOn="{StaticResource CapBtn}">
      <Style.Triggers>
        <Trigger Property="IsMouseOver" Value="True">
          <Setter Property="Foreground" Value="#FF5F57"/>
          <Setter Property="Background" Value="#3A1620"/>
        </Trigger>
      </Style.Triggers>
    </Style>

    <Style x:Key="BtnBase" TargetType="Button">
      <Setter Property="Cursor" Value="Hand"/>
      <Setter Property="FontFamily" Value="Bahnschrift"/>
      <Setter Property="FontSize" Value="12.5"/>
      <Setter Property="Height" Value="34"/>
      <Setter Property="Padding" Value="14,0"/>
      <Setter Property="Foreground" Value="#C7D8DC"/>
      <Setter Property="Background" Value="{StaticResource GhostGrad}"/>
      <Setter Property="BorderBrush" Value="#26486A"/>
      <Setter Property="SnapsToDevicePixels" Value="True"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="Button">
            <Grid>
              <Border x:Name="Glow" CornerRadius="6" Background="Transparent"/>
              <Border x:Name="Bd" CornerRadius="6" Background="{TemplateBinding Background}"
                      BorderBrush="{TemplateBinding BorderBrush}" BorderThickness="1">
                <Border.RenderTransform>
                  <ScaleTransform ScaleX="1" ScaleY="1"/>
                </Border.RenderTransform>
                <ContentPresenter HorizontalAlignment="Center" VerticalAlignment="Center"
                                  Margin="{TemplateBinding Padding}" RecognizesAccessKey="True"/>
              </Border>
            </Grid>
            <ControlTemplate.Triggers>
              <Trigger Property="IsMouseOver" Value="True">
                <Trigger.EnterActions>
                  <BeginStoryboard>
                    <Storyboard>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="Opacity" To="0.92" Duration="0:0:0.1"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleY)" To="1.03" Duration="0:0:0.1"/>
                    </Storyboard>
                  </BeginStoryboard>
                </Trigger.EnterActions>
                <Trigger.ExitActions>
                  <BeginStoryboard>
                    <Storyboard>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="Opacity" To="1" Duration="0:0:0.15"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleY)" To="1" Duration="0:0:0.15"/>
                    </Storyboard>
                  </BeginStoryboard>
                </Trigger.ExitActions>
              </Trigger>
              <Trigger Property="IsPressed" Value="True">
                <Trigger.EnterActions>
                  <BeginStoryboard>
                    <Storyboard>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleX)" To="0.96" Duration="0:0:0.05"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleY)" To="0.96" Duration="0:0:0.05"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="Opacity" To="0.72" Duration="0:0:0.05"/>
                    </Storyboard>
                  </BeginStoryboard>
                </Trigger.EnterActions>
                <Trigger.ExitActions>
                  <BeginStoryboard>
                    <Storyboard>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleX)" To="1" Duration="0:0:0.12"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="(UIElement.RenderTransform).(ScaleTransform.ScaleY)" To="1" Duration="0:0:0.12"/>
                      <DoubleAnimation Storyboard.TargetName="Bd" Storyboard.TargetProperty="Opacity" To="1" Duration="0:0:0.12"/>
                    </Storyboard>
                  </BeginStoryboard>
                </Trigger.ExitActions>
              </Trigger>
              <Trigger Property="IsEnabled" Value="False">
                <Setter TargetName="Bd" Property="Opacity" Value="0.35"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>

    <Style x:Key="BtnAccent" TargetType="Button" BasedOn="{StaticResource BtnBase}">
      <Setter Property="Background" Value="{StaticResource AccentGrad}"/>
      <Setter Property="BorderBrush" Value="#3BEBC8"/>
      <Setter Property="Foreground" Value="#04231D"/>
      <Setter Property="FontWeight" Value="Bold"/>
    </Style>

    <Style x:Key="BtnDanger" TargetType="Button" BasedOn="{StaticResource BtnBase}">
      <Setter Property="Background" Value="{StaticResource GhostGrad}"/>
      <Setter Property="BorderBrush" Value="#46232E"/>
      <Setter Property="Foreground" Value="#FF5F57"/>
    </Style>

    <Style x:Key="Chip" TargetType="Button" BasedOn="{StaticResource BtnBase}">
      <Setter Property="Height" Value="24"/>
      <Setter Property="FontSize" Value="11"/>
      <Setter Property="Padding" Value="10,0"/>
      <Setter Property="Background" Value="{StaticResource GhostGrad}"/>
      <Setter Property="Foreground" Value="#7FA3AD"/>
      <Setter Property="BorderBrush" Value="#20405C"/>
      <Style.Triggers>
        <Trigger Property="IsMouseOver" Value="True">
          <Setter Property="Foreground" Value="#00D4AA"/>
        </Trigger>
      </Style.Triggers>
    </Style>

    <Style x:Key="LinkBtn" TargetType="Button" BasedOn="{StaticResource BtnBase}">
      <Setter Property="Height" Value="20"/>
      <Setter Property="Background" Value="Transparent"/>
      <Setter Property="BorderBrush" Value="Transparent"/>
      <Setter Property="Foreground" Value="#56718A"/>
      <Setter Property="FontSize" Value="10.5"/>
      <Setter Property="Padding" Value="6,0"/>
    </Style>

    <Style x:Key="StatCard" TargetType="Border">
      <Setter Property="CornerRadius" Value="6"/>
      <Setter Property="Background" Value="#0D1728"/>
      <Setter Property="BorderBrush" Value="#1C3145"/>
      <Setter Property="BorderThickness" Value="1"/>
      <Setter Property="Padding" Value="13,9,13,8"/>
      <Setter Property="Margin" Value="0,0,8,0"/>
      <Style.Triggers>
        <Trigger Property="IsMouseOver" Value="True">
          <Setter Property="Background" Value="#10203A"/>
          <Setter Property="BorderBrush" Value="#2A5F6E"/>
        </Trigger>
      </Style.Triggers>
    </Style>

    <Style x:Key="DarkBox" TargetType="TextBox">
      <Setter Property="Background" Value="#081020"/>
      <Setter Property="Foreground" Value="#DFEEEA"/>
      <Setter Property="CaretBrush" Value="#00D4AA"/>
      <Setter Property="SelectionBrush" Value="#00D4AA"/>
      <Setter Property="BorderBrush" Value="#23405C"/>
      <Setter Property="BorderThickness" Value="1"/>
      <Setter Property="Padding" Value="8,6"/>
      <Setter Property="FontSize" Value="12.5"/>
      <Setter Property="VerticalContentAlignment" Value="Center"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="TextBox">
            <Border x:Name="Bd" CornerRadius="6" Background="{TemplateBinding Background}"
                    BorderBrush="{TemplateBinding BorderBrush}" BorderThickness="{TemplateBinding BorderThickness}">
              <ScrollViewer x:Name="PART_ContentHost" Margin="{TemplateBinding Padding}" VerticalAlignment="{TemplateBinding VerticalContentAlignment}"/>
            </Border>
            <ControlTemplate.Triggers>
              <Trigger Property="IsKeyboardFocusWithin" Value="True">
                <Setter TargetName="Bd" Property="BorderBrush" Value="#00D4AA"/>
                <Setter TargetName="Bd" Property="Effect">
                  <Setter.Value>
                    <DropShadowEffect BlurRadius="12" ShadowDepth="0" Color="#00D4AA" Opacity="0.3"/>
                  </Setter.Value>
                </Setter>
              </Trigger>
              <Trigger Property="IsMouseOver" Value="True">
                <Setter TargetName="Bd" Property="Opacity" Value="0.94"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>

    <Style x:Key="ComboItem" TargetType="ComboBoxItem">
      <Setter Property="Foreground" Value="#C7D8DC"/>
      <Setter Property="FontFamily" Value="Consolas"/>
      <Setter Property="FontSize" Value="12"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="ComboBoxItem">
            <Border x:Name="Bd" CornerRadius="4" Margin="5,2" Padding="9,6" Background="Transparent">
              <ContentPresenter/>
            </Border>
            <ControlTemplate.Triggers>
              <Trigger Property="IsMouseOver" Value="True">
                <Setter TargetName="Bd" Property="Background" Value="#14304A"/>
              </Trigger>
              <Trigger Property="IsSelected" Value="True">
                <Setter TargetName="Bd" Property="Background" Value="#0F3A40"/>
                <Setter Property="Foreground" Value="#00D4AA"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>

    <Style x:Key="DarkCombo" TargetType="ComboBox">
      <Setter Property="Foreground" Value="#DFEEEA"/>
      <Setter Property="FontFamily" Value="Consolas"/>
      <Setter Property="FontSize" Value="12"/>
      <Setter Property="Height" Value="32"/>
      <Setter Property="Background" Value="#081020"/>
      <Setter Property="BorderBrush" Value="#23405C"/>
      <Setter Property="Padding" Value="9,0,26,0"/>
      <Setter Property="ItemContainerStyle" Value="{StaticResource ComboItem}"/>
      <Setter Property="SnapsToDevicePixels" Value="True"/>
      <Setter Property="Template">
        <Setter.Value>
          <ControlTemplate TargetType="ComboBox">
            <Grid>
              <ToggleButton x:Name="Toggle" Focusable="False" ClickMode="Press"
                            IsChecked="{Binding IsDropDownOpen, Mode=TwoWay, RelativeSource={RelativeSource TemplatedParent}}">
                <ToggleButton.Template>
                  <ControlTemplate TargetType="ToggleButton">
                    <Border x:Name="TgBd" CornerRadius="6" BorderThickness="1"
                            Background="#081020" BorderBrush="#23405C">
                      <Path Data="M 0 0 L 4.5 4.5 L 9 0" Stroke="#6FA0AD" StrokeThickness="1.6"
                            HorizontalAlignment="Right" VerticalAlignment="Center" Margin="0,0,10,0"/>
                    </Border>
                    <ControlTemplate.Triggers>
                      <Trigger Property="IsMouseOver" Value="True">
                        <Setter TargetName="TgBd" Property="BorderBrush" Value="#33637E"/>
                      </Trigger>
                      <Trigger Property="IsChecked" Value="True">
                        <Setter TargetName="TgBd" Property="BorderBrush" Value="#00D4AA"/>
                      </Trigger>
                    </ControlTemplate.Triggers>
                  </ControlTemplate>
                </ToggleButton.Template>
              </ToggleButton>
              <ContentPresenter x:Name="Site" IsHitTestVisible="False" Visibility="Hidden"
                                Content="{TemplateBinding SelectionBoxItem}"
                                ContentTemplate="{TemplateBinding SelectionBoxItemTemplate}"
                                ContentTemplateSelector="{TemplateBinding ItemTemplateSelector}"
                                Margin="{TemplateBinding Padding}" VerticalAlignment="Center"/>
              <TextBox x:Name="PART_EditableTextBox" Visibility="Collapsed" Background="Transparent"
                       BorderThickness="0" Foreground="{TemplateBinding Foreground}" CaretBrush="#00D4AA"
                       Margin="{TemplateBinding Padding}" VerticalAlignment="Center"
                       VerticalContentAlignment="Center" Focusable="True"/>
              <Popup x:Name="PART_Popup" IsOpen="{TemplateBinding IsDropDownOpen}" Placement="Bottom"
                     AllowsTransparency="True" Focusable="False" PopupAnimation="Fade">
                <Border Background="#0D1930" BorderBrush="#23405C" BorderThickness="1" CornerRadius="7"
                        MinWidth="{TemplateBinding ActualWidth}" MaxHeight="260" Margin="0,4,0,0" SnapsToDevicePixels="True">
                  <Border.Effect><DropShadowEffect BlurRadius="18" ShadowDepth="3" Opacity="0.6"/></Border.Effect>
                  <ScrollViewer VerticalScrollBarVisibility="Auto"><ItemsPresenter/></ScrollViewer>
                </Border>
              </Popup>
            </Grid>
            <ControlTemplate.Triggers>
              <Trigger Property="IsEditable" Value="False">
                <Setter TargetName="Site" Property="Visibility" Value="Visible"/>
              </Trigger>
              <Trigger Property="IsEditable" Value="True">
                <Setter TargetName="PART_EditableTextBox" Property="Visibility" Value="Visible"/>
              </Trigger>
            </ControlTemplate.Triggers>
          </ControlTemplate>
        </Setter.Value>
      </Setter>
    </Style>
  </Window.Resources>

  <!-- ======== atmosphere ======== -->
  <Grid>
    <Rectangle Fill="#070B16"/>
    <Rectangle>
      <Rectangle.Fill>
        <DrawingBrush TileMode="Tile" Viewport="0,0,26,26" ViewportUnits="Absolute">
          <DrawingBrush.Drawing>
            <GeometryDrawing Geometry="M0,0.5 L26,0.5 M0.5,0 L0.5,26">
              <GeometryDrawing.Pen><Pen Brush="#16304C" Thickness="1"/></GeometryDrawing.Pen>
            </GeometryDrawing>
          </DrawingBrush.Drawing>
        </DrawingBrush>
      </Rectangle.Fill>
      <Rectangle.Opacity>0.5</Rectangle.Opacity>
    </Rectangle>
    <Rectangle x:Name="HazeL">
      <Rectangle.Fill>
        <RadialGradientBrush GradientOrigin="0.5,0.5" Center="0.5,0.5" RadiusX="0.5" RadiusY="0.5">
          <GradientStop Color="#2600D4AA" Offset="0"/>
          <GradientStop Color="#0000D4AA" Offset="1"/>
        </RadialGradientBrush>
      </Rectangle.Fill>
    </Rectangle>
    <Rectangle x:Name="HazeR">
      <Rectangle.Fill>
        <RadialGradientBrush GradientOrigin="0.5,0.5" Center="0.5,0.5" RadiusX="0.5" RadiusY="0.5">
          <GradientStop Color="#2010315C" Offset="0"/>
          <GradientStop Color="#0010315C" Offset="1"/>
        </RadialGradientBrush>
      </Rectangle.Fill>
    </Rectangle>

    <!-- ======== chrome ======== -->
    <Grid Margin="1">
      <Grid.RowDefinitions>
        <RowDefinition Height="Auto"/>   <!-- titlebar -->
        <RowDefinition Height="Auto"/>   <!-- hero -->
        <RowDefinition Height="Auto"/>   <!-- toolbar -->
        <RowDefinition Height="Auto"/>   <!-- config -->
        <RowDefinition Height="*"/>      <!-- main -->
        <RowDefinition Height="172"/>    <!-- log -->
        <RowDefinition Height="Auto"/>   <!-- footer -->
      </Grid.RowDefinitions>

      <!-- titlebar -->
      <DockPanel Grid.Row="0" Height="44" Background="#0A1224" LastChildFill="True">
        <Rectangle DockPanel.Dock="Bottom" Height="1" Fill="{StaticResource RuleGrad}"/>
        <StackPanel DockPanel.Dock="Right" Orientation="Horizontal">
          <Button x:Name="MinBtn" Style="{StaticResource CapBtn}" Content="&#xE921;" ToolTip="Minimize"/>
          <Button x:Name="CloseBtn" Style="{StaticResource CloseBtn}" Content="&#xE8BB;" ToolTip="Close (loop keeps running)"/>
        </StackPanel>
        <StackPanel Orientation="Horizontal" Margin="14,0,0,0" VerticalAlignment="Center">
          <TextBlock Text="&#x25C6;" Foreground="#00D4AA" FontSize="10" VerticalAlignment="Center" Margin="0,1,8,0"/>
          <TextBlock Text="VOIDFALL LOOP" FontFamily="Bahnschrift" FontWeight="SemiBold" FontSize="11.5"
                     Foreground="#56718A" VerticalAlignment="Center"/>
          <TextBlock Text="// v4" FontFamily="Consolas" FontSize="10" Foreground="#33475C"
                     VerticalAlignment="Center" Margin="8,1,0,0"/>
        </StackPanel>
      </DockPanel>

      <!-- hero -->
      <Grid Grid.Row="1" Margin="22,14,22,4">
        <Grid.ColumnDefinitions>
          <ColumnDefinition Width="*"/>
          <ColumnDefinition Width="Auto"/>
        </Grid.ColumnDefinitions>
        <StackPanel Grid.Column="0">
          <StackPanel Orientation="Horizontal">
            <TextBlock Text="&#x25C6;" Foreground="#00D4AA" FontSize="20" VerticalAlignment="Center" Margin="0,2,10,2"/>
            <TextBlock x:Name="BrandTitle" FontFamily="Bahnschrift" FontWeight="Bold" FontSize="25" VerticalAlignment="Center">
              <TextBlock.Foreground>
                <LinearGradientBrush StartPoint="0,0" EndPoint="1,0" MappingMode="RelativeToBoundingBox">
                  <LinearGradientBrush.RelativeTransform>
                    <TranslateTransform X="-1.4"/>
                  </LinearGradientBrush.RelativeTransform>
                  <GradientStop Color="#E8F4F2" Offset="0"/>
                  <GradientStop Color="#E8F4F2" Offset="0.42"/>
                  <GradientStop Color="#7CF7E0" Offset="0.5"/>
                  <GradientStop Color="#E8F4F2" Offset="0.58"/>
                  <GradientStop Color="#E8F4F2" Offset="1"/>
                </LinearGradientBrush>
              </TextBlock.Foreground>
              <Run Text="VOIDFALL"/><Run Text=" LOOP" Foreground="#00D4AA"/>
            </TextBlock>
          </StackPanel>
          <TextBlock x:Name="SubText" FontFamily="Consolas" Foreground="#6E8CA0" FontSize="11.5" Margin="2,5,0,0"/>
        </StackPanel>
        <Border x:Name="StatusPill" Grid.Column="1" CornerRadius="12" Background="#26FF5F57" Padding="14,6"
                VerticalAlignment="Top" BorderBrush="#55FF5F57" BorderThickness="1" Margin="0,4,0,0">
          <StackPanel Orientation="Horizontal">
            <Ellipse x:Name="StatusDot" Width="8" Height="8" Fill="#FF5F57" VerticalAlignment="Center" Margin="0,0,8,0"/>
            <TextBlock x:Name="StatusText" Text="STARTING" FontFamily="Bahnschrift" FontSize="12.5" FontWeight="SemiBold" Foreground="#FF5F57"/>
          </StackPanel>
        </Border>
      </Grid>

      <!-- toolbar -->
      <StackPanel x:Name="ToolbarBar" Grid.Row="2" Orientation="Horizontal" Margin="22,10,22,10">
        <Button x:Name="StartBtn" Style="{StaticResource BtnAccent}" Width="118" ToolTip="Launch the autonomous loop in the background">
          <StackPanel Orientation="Horizontal">
            <TextBlock Text="&#xE768;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
            <TextBlock Text="Start loop" VerticalAlignment="Center"/>
          </StackPanel>
        </Button>
        <Button x:Name="StopBtn" Style="{StaticResource BtnDanger}" Width="94" Margin="8,0,0,0" ToolTip="Kill the loop process tree">
          <StackPanel Orientation="Horizontal">
            <TextBlock Text="&#xE71A;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
            <TextBlock Text="Stop" VerticalAlignment="Center"/>
          </StackPanel>
        </Button>
        <Button x:Name="RestartBtn" Style="{StaticResource BtnBase}" Width="104" Margin="8,0,0,0" ToolTip="Restart the loop (applies config immediately)">
          <StackPanel Orientation="Horizontal">
            <TextBlock Text="&#xE72C;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
            <TextBlock Text="Restart" VerticalAlignment="Center"/>
          </StackPanel>
        </Button>
        <Button x:Name="LogsBtn" Style="{StaticResource BtnBase}" Width="126" Margin="8,0,0,0" ToolTip="Open the logs folder in Explorer">
          <StackPanel Orientation="Horizontal">
            <TextBlock Text="&#xE8B7;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
            <TextBlock Text="Logs folder" VerticalAlignment="Center"/>
          </StackPanel>
        </Button>
      </StackPanel>

      <!-- config -->
      <Border x:Name="ConfigCard" Grid.Row="3" Margin="22,0,22,12" CornerRadius="8" Background="{StaticResource PanelBg}"
              BorderBrush="{StaticResource PanelStroke}" BorderThickness="1" Padding="16,10,16,12">
        <StackPanel>
          <DockPanel Margin="0,0,0,8" LastChildFill="False">
            <TextBlock DockPanel.Dock="Left" Text="AGENT CONFIG" Style="{StaticResource Caption}"/>
            <TextBlock DockPanel.Dock="Right" Text="saved live &#x2022; applies next run" FontFamily="Consolas" FontSize="9.5" Foreground="#3F5871"/>
          </DockPanel>
          <StackPanel Orientation="Horizontal">
            <StackPanel Width="380" Margin="0,0,14,0">
              <TextBlock Text="MODEL" Style="{StaticResource Caption}"/>
              <ComboBox x:Name="ModelBox" Style="{StaticResource DarkCombo}" IsEditable="True"
                        ToolTip="Live-refreshed from &#96;opencode models&#96;. Free-form editable - any provider/model id works."/>
            </StackPanel>
            <StackPanel Width="130" Margin="0,0,14,0">
              <TextBlock Text="VARIANT" Style="{StaticResource Caption}"/>
              <ComboBox x:Name="VariantBox" Style="{StaticResource DarkCombo}" IsEditable="True"
                        ToolTip="Provider reasoning effort (empty = default)"/>
            </StackPanel>
            <StackPanel Width="120" Margin="0,0,14,0">
              <TextBlock Text="STALL TIMEOUT" Style="{StaticResource Caption}"/>
              <TextBox x:Name="StallBox" Style="{StaticResource DarkBox}" ToolTip="Seconds of zero meaningful output before the watchdog kills + resumes"/>
            </StackPanel>
            <StackPanel VerticalAlignment="Bottom">
              <TextBlock x:Name="SavedFlash" Text="saved &#x2713;" Foreground="#00E676" FontFamily="Bahnschrift" FontSize="11.5" FontWeight="SemiBold" Opacity="0" Margin="2,0,0,9"/>
              <TextBlock x:Name="ConfigNote" Text="no queued prompts" Foreground="#56718A" FontFamily="Consolas" FontSize="10" Margin="2,0,0,9"/>
            </StackPanel>
          </StackPanel>
          <TextBlock x:Name="ModelLegend" Text="" FontFamily="Consolas" FontSize="10" Foreground="#3F5871" Margin="2,7,0,0"/>
        </StackPanel>
      </Border>

      <!-- main split -->
      <Grid x:Name="MainSplit" Grid.Row="4" Margin="22,0,22,0">
        <Grid.ColumnDefinitions>
          <ColumnDefinition Width="*"/>
          <ColumnDefinition Width="372"/>
        </Grid.ColumnDefinitions>

        <Grid Grid.Column="0" Margin="0,0,12,0">
          <Grid.RowDefinitions>
            <RowDefinition Height="Auto"/>
            <RowDefinition Height="Auto"/>
            <RowDefinition Height="*"/>
          </Grid.RowDefinitions>
          <UniformGrid Grid.Row="0" Columns="5" Margin="0,0,0,10">
            <Border Style="{StaticResource StatCard}">
              <Grid>
                <Rectangle Width="3" HorizontalAlignment="Left" Fill="#00D4AA" RadiusX="1.5" RadiusY="1.5"/>
                <StackPanel Margin="8,0,0,0">
                  <TextBlock x:Name="RunStat" Text="0" FontFamily="Bahnschrift" Foreground="#00D4AA" FontSize="21" FontWeight="Bold"/>
                  <TextBlock Text="RUNS" FontFamily="Bahnschrift" Foreground="#56718A" FontSize="9.5" FontWeight="SemiBold"/>
                </StackPanel>
              </Grid>
            </Border>
            <Border Style="{StaticResource StatCard}">
              <Grid>
                <Rectangle Width="3" HorizontalAlignment="Left" Fill="#00E676" RadiusX="1.5" RadiusY="1.5"/>
                <StackPanel Margin="8,0,0,0">
                  <TextBlock x:Name="CleanStat" Text="0" FontFamily="Bahnschrift" Foreground="#00E676" FontSize="21" FontWeight="Bold"/>
                  <TextBlock Text="CLEAN EXITS" FontFamily="Bahnschrift" Foreground="#56718A" FontSize="9.5" FontWeight="SemiBold"/>
                </StackPanel>
              </Grid>
            </Border>
            <Border Style="{StaticResource StatCard}">
              <Grid>
                <Rectangle Width="3" HorizontalAlignment="Left" Fill="#FF5F57" RadiusX="1.5" RadiusY="1.5"/>
                <StackPanel Margin="8,0,0,0">
                  <TextBlock x:Name="ErrStat" Text="0" FontFamily="Bahnschrift" Foreground="#FF5F57" FontSize="21" FontWeight="Bold"/>
                  <TextBlock Text="ERRORS" FontFamily="Bahnschrift" Foreground="#56718A" FontSize="9.5" FontWeight="SemiBold"/>
                </StackPanel>
              </Grid>
            </Border>
            <Border Style="{StaticResource StatCard}">
              <Grid>
                <Rectangle Width="3" HorizontalAlignment="Left" Fill="#FFB84D" RadiusX="1.5" RadiusY="1.5"/>
                <StackPanel Margin="8,0,0,0">
                  <TextBlock x:Name="KillStat" Text="0" FontFamily="Bahnschrift" Foreground="#FFB84D" FontSize="21" FontWeight="Bold"/>
                  <TextBlock Text="WATCHDOG KILLS" FontFamily="Bahnschrift" Foreground="#56718A" FontSize="9.5" FontWeight="SemiBold"/>
                </StackPanel>
              </Grid>
            </Border>
            <Border Style="{StaticResource StatCard}" Margin="0">
              <Grid>
                <Rectangle Width="3" HorizontalAlignment="Left" Fill="#4DC9FF" RadiusX="1.5" RadiusY="1.5"/>
                <StackPanel Margin="8,0,0,0">
                  <TextBlock x:Name="UpStat" Text="-" FontFamily="Bahnschrift" Foreground="#4DC9FF" FontSize="21" FontWeight="Bold"/>
                  <TextBlock x:Name="UpLabel" Text="RUN UPTIME" FontFamily="Bahnschrift" Foreground="#56718A" FontSize="9.5" FontWeight="SemiBold"/>
                </StackPanel>
              </Grid>
            </Border>
          </UniformGrid>
          <DockPanel Grid.Row="1" Margin="2,0,0,6" LastChildFill="False">
            <TextBlock DockPanel.Dock="Left" Text="WHAT IT BUILT" Style="{StaticResource Caption}"/>
            <TextBlock x:Name="DoneCount" DockPanel.Dock="Right" TextAlignment="Right" Text="0 items" FontFamily="Consolas" Foreground="#56718A" FontSize="10.5"/>
          </DockPanel>
          <Border Grid.Row="2" CornerRadius="8" Background="#0A1322" BorderBrush="{StaticResource PanelStroke}" BorderThickness="1" Padding="4">
            <ListBox x:Name="DoneList" Background="Transparent" BorderThickness="0" Foreground="#C7D8DC"
                     ScrollViewer.HorizontalScrollBarVisibility="Disabled" FontSize="12.5"
                     VirtualizingPanel.ScrollUnit="Pixel"
                     ToolTip="One line per accomplishment, appended by the agent to logs\DONE.log"/>
          </Border>
        </Grid>

        <!-- manual prompt -->
        <Border x:Name="PromptCard" Grid.Column="1" CornerRadius="8" Background="{StaticResource PanelBg}"
                BorderBrush="{StaticResource PanelStroke}" BorderThickness="1" Padding="14,10,14,12">
          <Grid>
            <Grid.RowDefinitions>
              <RowDefinition Height="Auto"/>
              <RowDefinition Height="Auto"/>
              <RowDefinition Height="Auto"/>
              <RowDefinition Height="Auto"/>
              <RowDefinition Height="*"/>
              <RowDefinition Height="Auto"/>
            </Grid.RowDefinitions>
            <DockPanel Grid.Row="0" Margin="0,0,0,5">
              <TextBlock DockPanel.Dock="Left" Text="&#x25C6;" Foreground="#00D4AA" FontSize="8" VerticalAlignment="Center" Margin="1,0,6,2"/>
              <TextBlock Text="MANUAL PROMPT" Style="{StaticResource Caption}"/>
            </DockPanel>
            <Grid Grid.Row="1">
              <TextBox x:Name="PromptBox" Style="{StaticResource DarkBox}" Height="88" AcceptsReturn="True"
                       TextWrapping="Wrap" VerticalContentAlignment="Top" VerticalScrollBarVisibility="Auto"
                       ToolTip="Ctrl+Enter sends immediately. Lands in the SAME session via --continue."/>
              <TextBlock x:Name="PromptPlaceholder" Text="Type an instruction for the agent...&#x0a;&#x0a;e.g. focus on the HUD module next"
                         Foreground="#44586B" FontSize="12.5" Margin="13,10,0,0" IsHitTestVisible="False" TextWrapping="Wrap"/>
            </Grid>
            <DockPanel Grid.Row="2" Margin="2,3,2,0">
              <TextBlock x:Name="CharCount" DockPanel.Dock="Right" Text="0 chars" FontFamily="Consolas" Foreground="#44586B" FontSize="10"/>
              <TextBlock x:Name="ToastLabel" Text="" FontFamily="Bahnschrift" FontSize="10.5" FontWeight="SemiBold"/>
            </DockPanel>
            <WrapPanel Grid.Row="3" Margin="0,7,0,0">
              <Button x:Name="ChipContinue" Style="{StaticResource Chip}" Content="continue working" Margin="0,0,6,6" ToolTip="Fill the box with a generic keep-going nudge"/>
              <Button x:Name="ChipBuild" Style="{StaticResource Chip}" Content="run build + tests" Margin="0,0,6,6" ToolTip="Ask for a gradle build + test pass"/>
              <Button x:Name="ChipCommit" Style="{StaticResource Chip}" Content="commit progress" Margin="0,0,6,6" ToolTip="Ask the agent to commit its work"/>
              <Button x:Name="ChipDevlog" Style="{StaticResource Chip}" Content="update devlog" Margin="0,0,6,6" ToolTip="Ask for a DEVLOG.md session entry"/>
            </WrapPanel>
            <StackPanel Grid.Row="5" Orientation="Horizontal" Margin="0,9,0,0">
              <Button x:Name="SendNowBtn" Style="{StaticResource BtnAccent}" Width="128" ToolTip="Interrupt the current run and inject this prompt now (same session)">
                <StackPanel Orientation="Horizontal">
                  <TextBlock Text="&#xE724;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
                  <TextBlock Text="Send now" VerticalAlignment="Center"/>
                </StackPanel>
              </Button>
              <Button x:Name="QueueBtn" Style="{StaticResource BtnBase}" Width="100" Margin="8,0,0,0" ToolTip="Deliver on the loop's next cycle without interrupting">
                <StackPanel Orientation="Horizontal">
                  <TextBlock Text="&#xE710;" FontFamily="Segoe MDL2 Assets" FontSize="13" VerticalAlignment="Center" Margin="0,1,8,0"/>
                  <TextBlock Text="Queue" VerticalAlignment="Center"/>
                </StackPanel>
              </Button>
              <StackPanel Orientation="Horizontal" VerticalAlignment="Center" Margin="10,0,0,0">
                <TextBlock x:Name="QueueCount" Text="queue: 0" FontFamily="Consolas" Foreground="#6E8CA0" FontSize="11"/>
                <Button x:Name="ClearQueueBtn" Style="{StaticResource LinkBtn}" Content="clear" Margin="6,0,0,0" ToolTip="Drop every queued prompt"/>
              </StackPanel>
            </StackPanel>
          </Grid>
        </Border>
      </Grid>

      <!-- live log -->
      <Border x:Name="LogPanel" Grid.Row="5" Margin="22,12,22,0" CornerRadius="8" Background="#0A1322" BorderBrush="{StaticResource PanelStroke}" BorderThickness="1" Padding="6">
        <Grid>
          <Grid.RowDefinitions>
            <RowDefinition Height="Auto"/>
            <RowDefinition Height="*"/>
          </Grid.RowDefinitions>
          <DockPanel Grid.Row="0" Margin="6,3,6,5" LastChildFill="False">
            <TextBlock DockPanel.Dock="Left" Text="&#x25C6;" Foreground="#00D4AA" FontSize="8" VerticalAlignment="Center" Margin="1,0,6,2"/>
            <TextBlock DockPanel.Dock="Left" Text="LIVE LOG" Style="{StaticResource Caption}"/>
            <StackPanel DockPanel.Dock="Right" Orientation="Horizontal">
              <CheckBox x:Name="AutoScrollChk" Content="autoscroll" IsChecked="True" Foreground="#56718A" FontSize="10.5" VerticalAlignment="Center"/>
              <Button x:Name="ClearViewBtn" Style="{StaticResource LinkBtn}" Content="clear view" Margin="10,0,0,0" ToolTip="Clear only this view (log file is untouched)"/>
            </StackPanel>
          </DockPanel>
          <ListBox x:Name="LogList" Grid.Row="1" Background="Transparent" BorderThickness="0"
                   ScrollViewer.HorizontalScrollBarVisibility="Disabled"
                   VirtualizingPanel.ScrollUnit="Pixel" FontFamily="Cascadia Mono, Consolas" FontSize="11"/>
        </Grid>
      </Border>

      <TextBlock Grid.Row="6" FontFamily="Consolas" FontSize="10" Foreground="#3F5871" Margin="24,7,0,8"
                 Text="closing this window keeps the loop running in the background // prompts land in the same session via --continue"/>
    </Grid>
  </Grid>
</Window>
'@

$win = [Windows.Markup.XamlReader]::Parse($xaml)
foreach ($n in 'StatusPill','StatusDot','StatusText','SubText','StartBtn','StopBtn','RestartBtn','LogsBtn',
               'ModelBox','VariantBox','StallBox','SavedFlash','ConfigNote','ModelLegend',
               'RunStat','CleanStat','ErrStat','KillStat','UpStat','UpLabel','DoneCount','DoneList',
               'PromptBox','PromptPlaceholder','CharCount','ToastLabel',
               'ChipContinue','ChipBuild','ChipCommit','ChipDevlog',
               'SendNowBtn','QueueBtn','QueueCount','ClearQueueBtn','LogList','AutoScrollChk','ClearViewBtn',
               'ToolbarBar','ConfigCard','MainSplit','LogPanel','HazeL','HazeR','MinBtn','CloseBtn','BrandTitle') {
    Set-Variable -Name $n -Value $win.FindName($n) -Scope Script
}

# window/taskbar icon from the launcher exe
try {
    Add-Type -AssemblyName System.Drawing
    $ico = [System.Drawing.Icon]::ExtractAssociatedIcon((Join-Path $Repo "VoidfallLauncher.exe"))
    if ($ico) {
        $bs = [System.Windows.Interop.Imaging]::CreateBitmapSourceFromHIcon(
            $ico.Handle, [System.Windows.Int32Rect]::Empty,
            [System.Windows.Media.Imaging.BitmapSizeOptions]::FromEmptyOptions())
        $win.Icon = $bs
    }
} catch {}

# ---------- micro-interactions ----------

function Format-Uptime([TimeSpan]$t) {
    if ($t.TotalHours -ge 1) { return ("{0}h {1:D2}m" -f [int]$t.TotalHours, $t.Minutes) }
    if ($t.TotalMinutes -ge 1) { return ("{0}m {1:D2}s" -f [int]$t.Minutes, $t.Seconds) }
    return ("{0}s" -f [int]$t.Seconds)
}

function Flash-Value($tb, [string]$hex) {
    try {
        $c = [Windows.Media.ColorConverter]::ConvertFromString($hex)
        $br = New-Object Windows.Media.SolidColorBrush $c
        $tb.Foreground = $br
        $anim = New-Object System.Windows.Media.Animation.ColorAnimation
        $anim.From = [Windows.Media.Colors]::White
        $anim.To = $c
        $anim.Duration = [TimeSpan]::FromMilliseconds(650)
        $br.BeginAnimation([Windows.Media.SolidColorBrush]::ColorProperty, $anim)
    } catch {}
}

function Show-Toast([string]$msg, [string]$color = "#00E676") {
    try {
        $ToastLabel.Text = $msg
        $c = [Windows.Media.ColorConverter]::ConvertFromString($color)
        $ToastLabel.Foreground = New-Object Windows.Media.SolidColorBrush $c
        $ToastLabel.Opacity = 1
        $fade = New-Object Windows.Media.Animation.DoubleAnimation
        $fade.From = 1; $fade.To = 0
        $fade.BeginTime = [TimeSpan]::FromSeconds(2)
        $fade.Duration = [TimeSpan]::FromMilliseconds(700)
        $ToastLabel.BeginAnimation([Windows.UIElement]::OpacityProperty, $fade)
    } catch {}
}

function Flash-Saved {
    try {
        $SavedFlash.Opacity = 1
        $fade = New-Object Windows.Media.Animation.DoubleAnimation
        $fade.From = 1; $fade.To = 0
        $fade.BeginTime = [TimeSpan]::FromSeconds(1.4)
        $fade.Duration = [TimeSpan]::FromMilliseconds(600)
        $SavedFlash.BeginAnimation([Windows.UIElement]::OpacityProperty, $fade)
    } catch {}
}

function Update-QueueBadge {
    $n = Get-QueueCount
    $QueueCount.Text = "queue: $n"
    $ClearQueueBtn.IsEnabled = ($n -gt 0)
    if ($n -gt 0) { $ConfigNote.Text = "[$n] prompt(s) waiting for next run" }
    else { $ConfigNote.Text = "no queued prompts" }
}

function Update-PromptUiState {
    $hasText = $PromptBox.Text.Trim().Length -gt 0
    $SendNowBtn.IsEnabled = $hasText
    $QueueBtn.IsEnabled = $hasText
    $CharCount.Text = ("{0} chars" -f $PromptBox.Text.Length)
    $empty = $PromptBox.Text.Length -eq 0 -and -not $PromptBox.IsKeyboardFocused
    $PromptPlaceholder.Visibility = $(if ($empty) { [Windows.Visibility]::Visible } else { [Windows.Visibility]::Hidden })
}

function Fill-Prompt([string]$text) {
    if ($PromptBox.Text.Trim().Length -gt 0) { $PromptBox.AppendText("`n" + $text) }
    else { $PromptBox.Text = $text }
    $PromptBox.Focus()
    $PromptBox.CaretIndex = $PromptBox.Text.Length
    Update-PromptUiState
}

function Submit-Prompt([bool]$interruptNow) {
    $text = $PromptBox.Text.Trim()
    if (-not $text) { return }
    Push-Prompt $text
    $PromptBox.Clear()
    Update-PromptUiState
    Update-QueueBadge
    if ($interruptNow -and (Test-LoopRunning)) {
        Send-Interrupt
        Show-Toast ("sent {0} run interrupted, injecting..." -f [string][char]0x26A1) "#FFB84D"
    }
    elseif ($interruptNow) {
        Show-Toast ("queued {0} (loop not running yet)" -f [string][char]0x2713) "#4DC9FF"
    }
    else {
        Show-Toast ("queued {0}" -f [string][char]0x2713)
    }
}

function Save-Config {
    try {
        $m = $ModelBox.Text.Trim()
        $v = $VariantBox.Text.Trim()
        $s = 360
        try { $s = [Math]::Max(30, [int]($StallBox.Text.Trim())) } catch {}
        if (-not $m) { return }
        Write-ControlCfg $m $v $s
        Flash-Saved
        Update-QueueBadge
    } catch {}
}

# wire events
$MinBtn.Add_Click({ $win.WindowState = [Windows.WindowState]::Minimized })
$CloseBtn.Add_Click({ $win.Close() })

$StartBtn.Add_Click({ try { Start-Loop; Show-Toast "loop started" } catch {} })
$StopBtn.Add_Click({
    Stop-Loop
    Remove-Item $InterruptPath -Force -ErrorAction SilentlyContinue
    Show-Toast "loop stopped" "#FF5F57"
})
$RestartBtn.Add_Click({
    try {
        Stop-Loop
        Start-Sleep -Milliseconds 400
        Start-Loop
        Show-Toast ("restarted {0}" -f [string][char]0x2713)
    } catch {}
})
$LogsBtn.Add_Click({
    if (-not (Test-Path $LogDir)) { New-Item -ItemType Directory -Path $LogDir | Out-Null }
    Start-Process explorer.exe $LogDir
})

$ModelBox.Add_LostFocus({ Save-Config })
$ModelBox.Add_SelectionChanged({ Save-Config })
$VariantBox.Add_LostFocus({ Save-Config })
$VariantBox.Add_SelectionChanged({ Save-Config })
$StallBox.Add_LostFocus({ Save-Config })

$PromptBox.Add_TextChanged({ Update-PromptUiState })
$PromptBox.Add_GotKeyboardFocus({ Update-PromptUiState })
$PromptBox.Add_LostKeyboardFocus({ Update-PromptUiState })
$PromptBox.Add_PreviewKeyDown({
    param($sender, $e)
    if ($e.Key -eq [Windows.Input.Key]::Enter -and ([Windows.Input.Keyboard]::Modifiers -band [Windows.Input.ModifierKeys]::Control)) {
        Submit-Prompt $true
        $e.Handled = $true
    }
})
$SendNowBtn.Add_Click({ Submit-Prompt $true })
$QueueBtn.Add_Click({ Submit-Prompt $false })
$ClearQueueBtn.Add_Click({
    Clear-PromptQueue
    Update-QueueBadge
    Show-Toast "queue cleared" "#FF5F57"
})

$ChipContinue.Add_Click({ Fill-Prompt "Keep going. Resume exactly where you left off and do not idle." })
$ChipBuild.Add_Click({ Fill-Prompt "Run a full build and the test suite now. Fix anything that fails before moving on." })
$ChipCommit.Add_Click({ Fill-Prompt "Commit all current progress with a clear conventional-commit message, then continue." })
$ChipDevlog.Add_Click({ Fill-Prompt "Append a short session entry to DEVLOG.md summarizing what changed since the last entry." })

$ClearViewBtn.Add_Click({
    $script:tail.Clear()
    $LogList.Items.Clear()
})

function Update-DoneList {
    if (-not (Test-Path $DonePath)) {
        if ($script:lastDoneHash -eq "EMPTY") { return }
        $script:lastDoneHash = "EMPTY"
        $DoneList.Items.Clear()
        $hint = New-Object Windows.Controls.ListBoxItem
        $htb = New-Object System.Windows.Controls.TextBlock
        $htb.Text = "nothing logged yet // the agent appends one line per accomplishment to logs\DONE.log"
        $htb.FontStyle = 'Italic'
        $htb.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0x44,0x58,0x6B))
        $htb.Padding = '8,6'
        $hint.Content = $htb
        [void]$DoneList.Items.Add($hint)
        $DoneCount.Text = "0 items"
        return
    }
    $lines = @(Get-Content $DonePath -Tail 400 -ErrorAction SilentlyContinue)
    $h = ($lines -join "`n").GetHashCode()
    if ($h -eq $script:lastDoneHash) { return }
    $script:lastDoneHash = $h
    $entries = @(Get-DoneEntries $lines)
    [array]::Reverse($entries)
    $DoneList.Items.Clear()
    foreach ($e in $entries) {
        $tb = New-Object System.Windows.Controls.TextBlock
        $tb.TextWrapping = 'Wrap'
        $run1 = New-Object Windows.Documents.Run ($e.Time + "   ")
        $run1.FontFamily = New-Object Windows.Media.FontFamily("Consolas")
        $run1.FontSize = 11
        $run1.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0x4E,0x6E,0x82))
        $run2 = New-Object Windows.Documents.Run (Clean-AgentLine $e.Text)
        $run2.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0xC7,0xD8,0xDC))
        [void]$tb.Inlines.Add($run1); [void]$tb.Inlines.Add($run2)
        $it = New-Object Windows.Controls.ListBoxItem
        $it.Content = $tb; $it.Padding = '8,4'; $it.Background = [Windows.Media.Brushes]::Transparent
        $it.BorderThickness = '0'
        [void]$DoneList.Items.Add($it)
    }
    if ($entries.Count -eq 0) {
        $it = New-Object Windows.Controls.ListBoxItem
        $tb = New-Object System.Windows.Controls.TextBlock
        $tb.Text = "DONE.log exists but has no entries yet"
        $tb.FontStyle = 'Italic'
        $tb.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0x44,0x58,0x6B))
        $tb.Padding = '8,6'
        $it.Content = $tb
        [void]$DoneList.Items.Add($it)
    }
    $DoneCount.Text = ("{0} item{1}" -f $entries.Count, $(if ($entries.Count -eq 1) { "" } else { "s" }))
}

# ---- log line rendering (color-coded) ----
function Add-LogLine([string]$l) {
    $color = '#7FA0AC'
    if ($l.StartsWith('ERROR') -or $l.Contains('[rate limited]')) { $color = '#FF5F57' }
    elseif ($l.StartsWith('WATCHDOG'))                             { $color = '#FFB84D' }
    elseif ($l.StartsWith('INTERRUPT') -or $l.StartsWith('QUEUE') -or $l.StartsWith('CONFIG')) { $color = '#00D4AA' }
    elseif ($l.Contains('clean exit') -or $l.Contains('treating as completed')) { $color = '#00E676' }
    elseif ($l.StartsWith('START'))                                { $color = '#DFEEEA' }
    elseif ($l.StartsWith('agent|'))                               { $color = '#5E7A8C' }

    $tb = New-Object System.Windows.Controls.TextBlock
    $tb.Text = $l
    $tb.FontFamily = New-Object Windows.Media.FontFamily("Cascadia Mono, Consolas")
    $tb.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.ColorConverter]::ConvertFromString($color))
    $tb.Padding = '8,1'
    $it = New-Object Windows.Controls.ListBoxItem
    $it.Content = $tb
    $it.Background = [Windows.Media.Brushes]::Transparent
    $it.BorderThickness = '0'
    [void]$LogList.Items.Add($it)
    while ($LogList.Items.Count -gt $TailMax) { $LogList.Items.RemoveAt(0) }
    if ($AutoScrollChk.IsChecked) { $LogList.ScrollIntoView($it) }
}

# populate combos INSTANTLY with fallback (window paints fast), live-refresh later
foreach ($m in $FallbackModels) { [void]$ModelBox.Items.Add($m) }
foreach ($v in $Variants) { [void]$VariantBox.Items.Add($v) }
$ModelBox.Text = $initModel
$VariantBox.Text = $initVariant
$StallBox.Text = [string]$initStall
$ModelLegend.Text = "model list refreshing from 'opencode models'..."

# kick off live model lookup in a background runspace (never blocks startup)
try {
    $script:modelPs = [powershell]::Create()
    [void]$script:modelPs.AddScript("& opencode models 2>`$null")
    $script:modelPoll = $script:modelPs.BeginInvoke()
} catch { $script:modelPoll = $null }

# status dot + halo pulses
$pulse = New-Object Windows.Media.Animation.DoubleAnimation
$pulse.From = 1.0; $pulse.To = 0.3
$pulse.AutoReverse = $true
$pulse.Duration = [TimeSpan]::FromMilliseconds(850)
$pulse.RepeatBehavior = [Windows.Media.Animation.RepeatBehavior]::Forever

$halo = New-Object Windows.Media.Animation.DoubleAnimation
$halo.From = 0.65; $halo.To = 0.15
$halo.AutoReverse = $true
$halo.Duration = [TimeSpan]::FromMilliseconds(1100)
$halo.RepeatBehavior = [Windows.Media.Animation.RepeatBehavior]::Forever

# entrance choreography + nebula drift + autostart
function Animate-In($el, [double]$delayMs) {
    try {
        if (-not $el) { return }
        $tt = New-Object Windows.Media.TranslateTransform
        $el.RenderTransform = $tt
        $el.Opacity = 0
        $ease = New-Object Windows.Media.Animation.CubicEase
        $ease.EasingMode = [Windows.Media.Animation.EasingMode]::EaseOut
        $ao = New-Object Windows.Media.Animation.DoubleAnimation
        $ao.From = 0; $ao.To = 1
        $ao.Duration = [TimeSpan]::FromMilliseconds(400)
        $ao.BeginTime = [TimeSpan]::FromMilliseconds($delayMs)
        $ao.EasingFunction = $ease
        $ay = New-Object Windows.Media.Animation.DoubleAnimation
        $ay.From = 14; $ay.To = 0
        $ay.Duration = [TimeSpan]::FromMilliseconds(420)
        $ay.BeginTime = [TimeSpan]::FromMilliseconds($delayMs)
        $ay.EasingFunction = $ease
        $el.BeginAnimation([Windows.UIElement]::OpacityProperty, $ao)
        $tt.BeginAnimation([Windows.Media.TranslateTransform]::YProperty, $ay)
    } catch {}
}

function Start-Nebula($el, [double]$dx, [double]$dy, [double]$secs) {
    try {
        if (-not $el) { return }
        $tt = New-Object Windows.Media.TranslateTransform
        $el.RenderTransform = $tt
        $ax = New-Object Windows.Media.Animation.DoubleAnimation
        $ax.From = 0; $ax.To = $dx
        $ax.AutoReverse = $true
        $ax.Duration = [TimeSpan]::FromSeconds($secs)
        $ax.RepeatBehavior = [Windows.Media.Animation.RepeatBehavior]::Forever
        $ay = New-Object Windows.Media.Animation.DoubleAnimation
        $ay.From = 0; $ay.To = $dy
        $ay.AutoReverse = $true
        $ay.Duration = [TimeSpan]::FromSeconds($secs * 1.35)
        $ay.RepeatBehavior = [Windows.Media.Animation.RepeatBehavior]::Forever
        $tt.BeginAnimation([Windows.Media.TranslateTransform]::XProperty, $ax)
        $tt.BeginAnimation([Windows.Media.TranslateTransform]::YProperty, $ay)
    } catch {}
}

$timer = New-Object Windows.Threading.DispatcherTimer
$timer.Interval = [TimeSpan]::FromMilliseconds(1000)

$win.Add_Loaded({
    # shimmer sweep across the title once
    try {
        $fg = $BrandTitle.Foreground
        $st = $fg.RelativeTransform
        $sh = New-Object Windows.Media.Animation.DoubleAnimation
        $sh.From = -1.4; $sh.To = 1.6
        $sh.BeginTime = [TimeSpan]::FromMilliseconds(450)
        $sh.Duration = [TimeSpan]::FromMilliseconds(1150)
        $st.BeginAnimation([Windows.Media.TranslateTransform]::XProperty, $sh)
    } catch {}
    # preload recent log history so the panel is never empty on open
    try {
        if (Test-Path $LogPath) {
            $hist = Get-Content $LogPath -Tail ($TailMax - 10) -ErrorAction SilentlyContinue
            foreach ($hl in $hist) {
                $cl = Clean-AgentLine $hl
                if ($cl.Trim()) { Add-LogLine $cl }
            }
        }
    } catch {}
    Animate-In $ToolbarBar 60
    Animate-In $ConfigCard 130
    Animate-In $MainSplit 200
    Animate-In $LogPanel 270
    Start-Nebula $HazeL -46 26 31
    Start-Nebula $HazeR 54 -34 39
    if (-not $NoAutostart) { Start-Loop }
    $timer.Start()
})

$timer.Add_Tick({
    try {
        # collect async model lookup
        if ($script:modelPoll -and $script:modelPoll.IsCompleted) {
            try {
                $raw = $script:modelPs.EndInvoke($script:modelPoll)
                $live = @($raw | Where-Object { "$_".Trim() } | ForEach-Object { "$_".Trim() } | Select-Object -Unique)
                if ($live.Count -gt 0) {
                    $current = $ModelBox.Text
                    $ModelBox.Items.Clear()
                    foreach ($mm in $live) { [void]$ModelBox.Items.Add($mm) }
                    $ModelBox.Text = $current
                    $ModelLegend.Text = "{0} models found via 'opencode models'" -f $live.Count
                } else {
                    $ModelLegend.Text = "could not reach 'opencode models' // using built-in list"
                }
            } catch {}
            $script:modelPs.Dispose(); $script:modelPs = $null
            $script:modelPoll = $null
        }

        $running = Test-LoopRunning
        $newLines = @(Read-NewLogLines)
        foreach ($l in $newLines) { Add-LogLine $l }

        if ($script:prev.Runs   -ne $script:stats.Runs)   { $RunStat.Text = [string]$script:stats.Runs;     Flash-Value $RunStat "#00D4AA";   $script:prev.Runs = $script:stats.Runs }
        if ($script:prev.Cleans -ne $script:stats.Cleans) { $CleanStat.Text = [string]$script:stats.Cleans; Flash-Value $CleanStat "#00E676"; $script:prev.Cleans = $script:stats.Cleans }
        if ($script:prev.Errors -ne $script:stats.Errors) { $ErrStat.Text = [string]$script:stats.Errors;   Flash-Value $ErrStat "#FF5F57";   $script:prev.Errors = $script:stats.Errors }
        if ($script:prev.Kills  -ne $script:stats.Kills)  { $KillStat.Text = [string]$script:stats.Kills;   Flash-Value $KillStat "#FFB84D";  $script:prev.Kills = $script:stats.Kills }

        $StartBtn.IsEnabled = -not $running
        $StopBtn.IsEnabled = $running
        $RestartBtn.IsEnabled = $running

        if ($running) {
            $StatusPill.Background = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromArgb(0x26,0x00,0xE6,0x76))
            $StatusPill.BorderBrush = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromArgb(0x55,0x00,0xD4,0xAA))
            $StatusDot.Fill = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0x00,0xE6,0x76))
            $StatusText.Text = "RUNNING"
            $StatusText.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0x00,0xE6,0x76))
            if ($StatusDot.Opacity -eq 1) { $StatusDot.BeginAnimation([Windows.UIElement]::OpacityProperty, $pulse) }
            if (-not $StatusPill.Effect) {
                $fx = New-Object Windows.Media.Effects.DropShadowEffect
                $fx.Color = [Windows.Media.Color]::FromRgb(0x00,0xD4,0xAA)
                $fx.BlurRadius = 20; $fx.ShadowDepth = 0; $fx.Opacity = 0.4
                $StatusPill.Effect = $fx
                $fx.BeginAnimation([Windows.Media.Effects.DropShadowEffect]::OpacityProperty, $halo)
            }
        } else {
            $StatusPill.Background = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromArgb(0x26,0xFF,0x5F,0x57))
            $StatusPill.BorderBrush = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromArgb(0x55,0xFF,0x5F,0x57))
            $StatusDot.Fill = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0xFF,0x5F,0x57))
            $StatusText.Text = "STOPPED"
            $StatusText.Foreground = New-Object Windows.Media.SolidColorBrush ([Windows.Media.Color]::FromRgb(0xFF,0x5F,0x57))
            $StatusDot.BeginAnimation([Windows.UIElement]::OpacityProperty, $null)
            $StatusDot.Opacity = 1
            $StatusPill.Effect = $null
        }

        $modelNow = $ModelBox.Text.Trim(); if (-not $modelNow) { $modelNow = "?" }
        $variantNow = $VariantBox.Text.Trim()
        $label = $script:stats.Label; if (-not $label) { $label = "idle" }
        $SubText.Text = "{0}{1}  |  stall {2}s  |  last action: {3}" -f $modelNow, $(if ($variantNow) { " @$variantNow" } else { "" }), $StallBox.Text, $label

        if ($running -and $script:runStart) {
            $UpStat.Text = Format-Uptime ((Get-Date) - $script:runStart)
            $UpLabel.Text = "RUN UPTIME"
        } else {
            $UpStat.Text = "-"
            $UpLabel.Text = "IDLE / STOPPED"
            $script:runStart = $null
        }

        Update-QueueBadge
        Update-DoneList
    } catch {}
})

Update-PromptUiState
Update-QueueBadge
Update-DoneList

[void]$win.ShowDialog()

