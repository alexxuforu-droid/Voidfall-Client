@echo off
REM VOIDFALL — NEVER-STOP LOOP for OpenCode (Windows)
REM Usage: voidfall-loop.bat
REM Keeps opencode running forever. Ctrl+C to stop.
setlocal enabledelayedexpansion
cd /d "%~dp0"
if not exist logs mkdir logs
set MODEL=opencode/muse-spark-1.2-contributor-free
set PROMPT=You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md — in that order — and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Phase 1 is still in progress — 0 remaining roadmaps before Phase 2. Continue until 100%%, then Phase 2. Log every session to DEVLOG.md.
echo === VOIDFALL LOOP (Windows) ===
echo Repo: %CD%
echo Model: %MODEL%
echo Log: logs\voidfall-loop.log
echo Press Ctrl+C to stop. Starting in 2s...
timeout /t 2 /nobreak >nul
:loop
for /f "tokens=1-4 delims=/ " %%a in ('date /t') do set TS=%%a %%b %%c %%d
for /f "tokens=1-2 delims=: " %%a in ('time /t') do set TM=%%a:%%b
echo ======================================================================
echo [%TS% %TM%] opencode run --auto -m %MODEL%
echo ======================================================================
call opencode run --auto -m %MODEL% "%PROMPT%" 2>&1 >> logs\voidfall-loop.log
echo [%date% %time%] Exit code %ERRORLEVEL% — restarting in 5s >> logs\voidfall-loop.log
echo Exit code %ERRORLEVEL% — restarting in 5s...
timeout /t 5 /nobreak >nul
goto loop
