@echo off
REM VOIDFALL LOOP v2 (Windows) — watchdog edition
REM   * stuck >6min on a tool execution -> kill + auto-send "continue"
REM   * agent error -> retry with "continue" (full prompt if nothing accomplished yet)
REM Implementation lives in voidfall-loop.ps1 (batch can't do watchdogs sanely).
REM Usage:  voidfall-loop.bat  [-Model opencode/x-preview-f-free] [-Variant max] [-StallSecs 360]
REM Defaults: model x-preview-f-free @ max reasoning, 6-min stall watchdog
setlocal
cd /d "%~dp0"
where opencode >nul 2>nul || (
  echo FATAL: opencode not found in PATH
  pause
  exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0voidfall-loop.ps1" %*
endlocal
