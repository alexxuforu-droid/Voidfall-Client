#!/usr/bin/env bash
# GLASS_MARROW Vein 8 (PRISM): pre-commit lint gate.
# Runs the fast checks that catch careless commits:
#   - gradle check WITHOUT tests (compile + spotless-style tasks)
#   - go vet + goimports on the launcher
# Skippable with --no-verify (acceptable: the goal is catching careless
# commits, not enforcing policy).
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "lint: FAIL: $*" >&2; exit 1; }

echo "==> gradle check (compile-level, no tests)"
./gradlew --no-daemon check -x test --console=plain || fail "gradle check failed"

if command -v go >/dev/null 2>&1; then
  echo "==> go vet"
  (cd launcher && go vet ./...) || fail "go vet failed"
  if command -v goimports >/dev/null 2>&1; then
    echo "==> goimports"
    (cd launcher && goimports -l . | grep . && fail "goimports would reformat:" || true)
  else
    echo "    (goimports not installed — skipping)"
  fi
else
  echo "    (go not installed — skipping launcher checks)"
fi

echo "lint: OK"
