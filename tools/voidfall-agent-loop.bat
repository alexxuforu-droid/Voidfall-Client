@echo off
REM Voidfall Agent Loop v1 — simple persistent agent loop
REM Based on voidfall-loop.bat design: opencode run --auto with --continue
REM Usage: voidfall-agent-loop.bat
REM   Runs opencode as an autonomous agent on first run, then --continue

setlocal
cd /d "%~dp0"
where opencode >nul 2>nul || (
  echo FATAL: opencode not found in PATH
  pause
  exit /b 1
)

:loop_start
REM Build args: first run uses full prompt, subsequent runs use --continue
if defined first_run (
  set "PROMPT=You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md - in that order - and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Continue until everything in the roadmaps is 100%. Never idle."
  set "LABEL=initial"
  set first_run=
) else (
  set "PROMPT=continue"
  set "ARGS=--continue"
  set "LABEL=continue"
)

echo.
echo === VOIDFALL AGENT LOOP ===
echo Model: current session
echo Label: %LABEL%
echo.

REM Run opencode with output capture
set "OUTLOG=logs\_vf-out-%TIME:.=-%.log"
set "ERRLOG=logs\_vf-err-%TIME:.=-%.log"
mkdir logs 2>nul
opencode run --auto %ARGS% "%PROMPT%" >"%OUTLOG%" 2>"%ERRLOG%"
set EXIT_CODE=%ERRORLEVEL%

REM Simple classification
if %EXIT_CODE% equ 0 (
  echo.
  echo clean exit -> next: 'continue'
  echo.
  timeout /t 3 >nul
  goto :loop_start
)

REM Check for rate-limit signals
findstr /i "rate limit 429 quota overloaded" "%ERRLOG%" >nul 2>&1
if %ERRORLEVEL% equ 0 (
  echo ERROR: rate limited -> retrying
  timeout /t 5 >nul
  goto :loop_start
)

REM Error path - retry
echo ERROR: exit %EXIT_CODE% -> retrying with 'continue' in 30s
timeout /t 30 /nobreak >nul
goto :loop_start