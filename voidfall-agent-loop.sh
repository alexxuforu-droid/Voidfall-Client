#!/usr/bin/env bash
# VOIDFALL AGENT LOOP v1 — simple persistent agent for Git Bash
#   * First run: charter prompt
#   * Subsequent runs: --continue to resume same session
#   * Model: opencode/nemotron-3-ultra-free
# Usage: ./voidfall-agent-loop.sh

set -euo pipefail

REPO_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$REPO_DIR" || exit 1
mkdir -p logs

LOOP_LOG="logs/voidfall-agent.log"
log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*" | tee -a "$LOOP_LOG"; }

# Rotate log at ~5MB
if [ -f "$LOOP_LOG" ] && [ "$(wc -c <"$LOOP_LOG")" -gt 5000000 ]; then
  tail -n 4000 "$LOOP_LOG" > "${LOOP_LOG}.tmp" && mv "${LOOP_LOG}.tmp" "$LOOP_LOG"
  log "rotated loop log (>5MB)"
fi

command -v opencode >/dev/null 2>&1 || { echo "FATAL: opencode not found in PATH"; exit 1; }

# Charter prompt (first run only)
PROMPT="You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md - in that order - and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Continue until everything in the roadmaps is 100%. Never idle."

echo "=== VOIDFALL AGENT LOOP v1 ==="
echo "Repo:   $REPO_DIR"
echo "Log:    $LOOP_LOG"
echo "Ctrl+C to stop."
sleep 1

trap 'log "loop stopped"; exit 0' INT TERM

FIRST_RUN=true
FAILS=0
RATE=0

while true; do
  EXTRA=()
  if $FIRST_RUN; then
    MSG="$PROMPT"
    LABEL="initial prompt"
    FIRST_RUN=false
  else
    MSG="continue"
    LABEL="'continue'"
    EXTRA+=(--continue)
  fi

  START=$(date +%s)
  log "START opencode run ($LABEL)"

  # Run opencode SYNCHRONOUSLY (blocking) - no background &, no watchdog needed
  # opencode run --auto blocks until done
  opencode run --auto -m opencode/nemotron-3-ultra-free "${EXTRA[@]}" "$MSG" 2>&1 | while IFS= read -r line; do
    log "agent| $line"
  done
  EXIT_CODE=${PIPESTATUS[0]}
  RUNTIME=$(( $(date +%s) - START ))

  if [ "$EXIT_CODE" -eq 0 ]; then
    log "clean exit after ${RUNTIME}s -> next: 'continue'"
    FAILS=0
    RATE=0
    sleep 3
    continue
  fi

  if [ "$RUNTIME" -gt 60 ]; then FIRST_RUN=false; fi
  FAILS=$((FAILS+1))
  WAIT=5
  case "$FAILS" in
    *rate*limit*|*429*|*quota*|*overloaded*)
      RATE=$((RATE+1))
      WAIT=$((90 * RATE))
      [ "$WAIT" -gt 900 ] && WAIT=900
      ;;
    *)
      RATE=0
      if [ "$FAILS" -gt 1 ]; then WAIT=$(( 15 * (2 ** FAILS) )); [ "$WAIT" -gt 300 ] && WAIT=300; fi
      ;;
  esac
  log "ERROR: exit $EXIT_CODE after ${RUNTIME}s (fail #$FAILS) -> retrying in ${WAIT}s"
  sleep "$WAIT"
done