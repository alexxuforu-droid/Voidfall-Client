#!/usr/bin/env bash
# VOIDFALL LOOP v2 — watchdog edition (unix twin of voidfall-loop.ps1)
#   * stuck >6min on a tool execution (no output growth) -> kill process tree, send "continue"
#   * agent exits with error                             -> send "continue" (full prompt if nothing accomplished yet)
#   * crash-loop                                         -> exponential backoff up to 5min
#   * every resume uses --continue so it lands in the SAME session
# Usage: ./voidfall-loop.sh [--model provider/model] [--stall 360]

REPO_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$REPO_DIR" || exit 1
mkdir -p logs

MODEL="opencode/x-preview-f-free"
VARIANT="max"  # provider-specific reasoning effort
STALL=360      # 6 minutes without output = stuck tool call
POLL=20

while [[ $# -gt 0 ]]; do
  case "$1" in
    --model) MODEL="$2"; shift 2 ;;
    --variant) VARIANT="$2"; shift 2 ;;
    --stall) STALL="$2"; shift 2 ;;
    *) shift ;;
  esac
done

LOOP_LOG="logs/voidfall-loop.log"
log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*" | tee -a "$LOOP_LOG"; }

# rotate at ~5MB
if [ -f "$LOOP_LOG" ] && [ "$(wc -c <"$LOOP_LOG")" -gt 5000000 ]; then
  tail -n 4000 "$LOOP_LOG" > "${LOOP_LOG}.tmp" && mv "${LOOP_LOG}.tmp" "$LOOP_LOG"
  log "rotated loop log (>5MB)"
fi

command -v opencode >/dev/null 2>&1 || { echo "FATAL: opencode not found in PATH"; exit 1; }

PROMPT="You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md - in that order - and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Continue until everything in the roadmaps is 100%. Never idle. Log every session to DEVLOG.md. REPORTING RULE: whenever you finish any meaningful piece of work (new feature, bug fix, refactor, docs, passing build), append exactly ONE short line to logs/DONE.log in this exact format: [YYYY-MM-DD HH:MM] <one-sentence summary of what you did>. One line per accomplishment. Never rewrite or delete old lines - an external monitor app reads that file."

echo "=== VOIDFALL LOOP v2 ==="
echo "Repo:   $REPO_DIR"
echo "Model:  $MODEL"
echo "Stall:  ${STALL}s (no output -> interrupt + 'continue')"
echo "Log:    $LOOP_LOG"
echo "Ctrl+C to stop."
sleep 2

trap 'log "loop stopped"; exit 0' INT TERM

kill_tree() {
  local pid="$1"
  pkill -TERM -P "$pid" 2>/dev/null
  kill -TERM "$pid" 2>/dev/null
  sleep 3
  pkill -KILL -P "$pid" 2>/dev/null
  kill -KILL "$pid" 2>/dev/null
}

FIRST_RUN=true
FAILS=0
RATE=0        # consecutive rate-limit hits (drives escalating backoff)

while true; do
  OUT="$(mktemp /tmp/vf-out.XXXXXX)"
  ERR="$(mktemp /tmp/vf-err.XXXXXX)"

  EXTRA=()
  [ -n "$VARIANT" ] && EXTRA+=(--variant "$VARIANT")
  if $FIRST_RUN; then MSG="$PROMPT"; LABEL="initial prompt"
  else MSG="continue"; LABEL="'continue'"; EXTRA+=(--continue); fi

  START=$(date +%s)
  log "START opencode run ($LABEL)"
  # shellcheck disable=SC2086
  opencode run --auto -m "$MODEL" "${EXTRA[@]}" "$MSG" >"$OUT" 2>"$ERR" &
  PID=$!

  STALLED=false
  LAST_SIZE=-1
  LAST_CHANGE=$SECONDS   # bash SECONDS, NOT epoch: mixing them breaks idle math
  while kill -0 "$PID" 2>/dev/null; do
    sleep "$POLL"
    SIZE=$(wc -c <"$OUT" 2>/dev/null | tr -d ' ')
    [ -z "$SIZE" ] && SIZE=0
    if [ "$SIZE" != "$LAST_SIZE" ]; then
      LAST_SIZE=$SIZE
      LAST_CHANGE=$SECONDS
      continue
    fi
    IDLE=$(( SECONDS - LAST_CHANGE ))
    if [ "$IDLE" -ge "$STALL" ]; then
      log "WATCHDOG: no output for ${IDLE}s (stuck tool execution?) -> killing PID $PID + tree, will send 'continue'"
      kill_tree "$PID"
      STALLED=true
      break
    fi
  done

  wait "$PID" 2>/dev/null
  EXIT_CODE=$?
  RUNTIME=$(( $(date +%s) - START ))

  # capture tails BEFORE cleanup
  TAIL_TXT="$(tail -c 4000 "$OUT" 2>/dev/null)"
  ERR_FIRST="$(head -n 1 "$ERR" 2>/dev/null)"
  tail -n 12 "$OUT" 2>/dev/null | while IFS= read -r l; do [ -n "$l" ] && log "agent| $l"; done
  [ -n "$ERR_FIRST" ] && log "agent! $ERR_FIRST"
  rm -f "$OUT" "$ERR"

  if $STALLED; then
    FIRST_RUN=false   # session exists mid-work -> always resume with continue
    FAILS=0
    RATE=0
    sleep 5
    continue
  fi

  if [ "$EXIT_CODE" -eq 0 ]; then
    log "clean exit after ${RUNTIME}s -> next: 'continue'"
    FIRST_RUN=false
    FAILS=0
    RATE=0
    sleep 5
    continue
  fi

  # error path (scan BOTH stdout tail and stderr for rate-limit signals)
  if [ "$RUNTIME" -gt 60 ]; then FIRST_RUN=false; fi
  FAILS=$((FAILS+1))
  SCAN="$(printf '%s %s' "${TAIL_TXT:0:2000}" "$ERR_FIRST" | tr '[:upper:]' '[:lower:]')"
  WAIT=5
  case "$SCAN" in
    *rate*limit*|*429*|*quota*|*overloaded*)
      # escalate: 90s, 180s, ... capped at 15min so we stop hammering a spent quota
      RATE=$((RATE+1))
      WAIT=$((90 * RATE))
      [ "$WAIT" -gt 900 ] && WAIT=900
      ;;
    *)
      RATE=0
      if [ "$FAILS" -gt 1 ]; then WAIT=$(( 15 * (2 ** FAILS) )); [ "$WAIT" -gt 300 ] && WAIT=300; fi
      ;;
  esac
  NEXT="continue"; $FIRST_RUN && NEXT="initial prompt"
  log "ERROR: exit $EXIT_CODE after ${RUNTIME}s (fail #$FAILS) -> retrying with $NEXT in ${WAIT}s"
  sleep "$WAIT"
done
