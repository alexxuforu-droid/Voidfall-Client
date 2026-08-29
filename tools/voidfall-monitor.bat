@echo off
REM VOIDFALL LOOP MONITOR - dark dashboard + one-click loop control
REM Opens the monitor; it auto-starts the loop if none is already running.
setlocal
cd /d "%~dp0"
start "" powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "%~dp0voidfall-monitor.ps1" %*
endlocal
