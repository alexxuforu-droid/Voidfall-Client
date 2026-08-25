#!/usr/bin/env bash
# VOIDFALL — NEVER-STOP LOOP for OpenCode
# Keeps the autonomous agent running forever. If the agent exits / crashes / hits token limit,
# this script restarts it after 5s. Ctrl+C twice to force stop.
# Usage:  chmod +x voidfall-loop.sh && ./voidfall-loop.sh
#         ./voidfall-loop.sh --model opencode/muse-spark-1.2-contributor-free
# Requires: opencode in PATH (https://opencode.ai), repo root = this file's dir

set -e

REPO_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$REPO_DIR"
mkdir -p logs

MODEL="opencode/muse-spark-1.2-contributor-free"
PROMPT_FILE="OPENCODE.md"
# Allow override: ./voidfall-loop.sh --model provider/model
while [[ $# -gt 0 ]]; do
  case "$1" in
    --model) MODEL="$2"; shift 2;;
    *) shift;;
  esac
done

# Resolve prompt: full OPENCODE.md charter if exists, else fallback
if [[ -f "$PROMPT_FILE" ]]; then
  PROMPT="You are the autonomous Voidfall agent. Read OPENCODE.md at the repo root, then ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md — in that order — and resume exactly where you left off. You have full autonomy (write, build, commit) and you do not go idle. Phase 1 is still in progress — 0 remaining roadmaps before Phase 2. Continue until 100%, then Phase 2. Log every session to DEVLOG.md."
else
  PROMPT="You are the autonomous Voidfall agent. Read ROADMAP_STATUS.md, BACKLOG.md, DEVLOG.md, TEST_RESULTS.md, STYLE_GUIDE.md and resume. Full autonomy, never go idle, continue until 100% then Phase 2."
fi

echo "=== VOIDFALL LOOP ==="
echo "Repo: $REPO_DIR"
echo "Model: $MODEL"
echo "Log: logs/voidfall-loop.log"
echo "Press Ctrl+C to stop (twice for hard kill). Starting in 2s..."
sleep 2

# Graceful double-Ctrl+C
trap 'echo ""; echo "SIGINT — stopping loop."; exit 0' INT
trap 'echo ""; echo "SIGTERM — stopping loop."; exit 0' TERM

COUNT=0
while true; do
  COUNT=$((COUNT+1))
  TS="$(date '+%Y-%m-%d %H:%M:%S')"
  echo ""
  echo "======================================================================"
  echo "[$TS] Run #$COUNT — opencode run --auto -m $MODEL"
  echo "======================================================================"
  # --auto = full bypass (no permission prompts), --model pins the free tier
  set +e
  opencode run --auto -m "$MODEL" "$PROMPT" 2>&1 | tee -a "logs/voidfall-loop.log"
  EXIT_CODE=${PIPESTATUS[0]}
  set -e
  TS2="$(date '+%Y-%m-%d %H:%M:%S')"
  echo "[$TS2] Exit code $EXIT_CODE — restarting in 5s (logs/voidfall-loop.log)" | tee -a "logs/voidfall-loop.log"
  # Backoff on rapid failures: if exit <30s, wait longer
  sleep 5
done
