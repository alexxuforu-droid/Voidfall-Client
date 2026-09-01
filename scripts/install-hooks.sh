#!/usr/bin/env bash
# GLASS_MARROW Vein 8 (PRISM): install the pre-commit hook that runs
# scripts/lint.sh. Idempotent; backs up any existing hook once.
set -euo pipefail
cd "$(dirname "$0")/.."

HOOK=".git/hooks/pre-commit"

if [ -f "$HOOK" ] && ! grep -q "lint.sh" "$HOOK"; then
  cp "$HOOK" "$HOOK.bak.$(date +%s)"
  echo "backed up existing hook"
fi

cat > "$HOOK" <<'EOF'
#!/usr/bin/env bash
exec "$(git rev-parse --show-toplevel)/scripts/lint.sh"
EOF
chmod +x "$HOOK"
echo "installed: $HOOK -> scripts/lint.sh (bypass with --no-verify)"
