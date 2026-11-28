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

# SILK_LACQUER Wave 0 (TRUTH): the Gradle daemon must run on JDK 21.
# Gradle 8.14.3's bundled Groovy cannot re-compile build.gradle under
# JDK 25 (class file major version 69) — fail fast with a clear fix
# instead of a cryptic semantic-analysis BUG.
JAVA_VER="$(java -version 2>&1 | head -1)"
echo "==> java: $JAVA_VER"
case "$JAVA_VER" in
  *'"1.8'*|*'"9.'*|*'"10.'*|*'"11.'*|*'"12.'*|*'"13.'*|*'"14.'*|*'"15.'*|*'"16.'*|*'"17.'*|*'"18.'*|*'"19.'*|*'"20.'*|*'"21.'*)
    : # 21 or older — fine
    ;;
  *)
    fail "Gradle daemon would run on an unsupported JDK. Set JAVA_HOME to a JDK 21, e.g.: export JAVA_HOME=/path/to/jdk-21"
    ;;
esac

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
