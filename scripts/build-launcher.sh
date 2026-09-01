#!/usr/bin/env bash
# GLASS_MARROW Vein 8 (PRISM): launcher release build with the binary
# size budget. -trimpath strips local paths; -s -w strip the symbol
# table + DWARF (we don't ship a debugger). Budget: 25MB per the plan.
set -euo pipefail
cd "$(dirname "$0")/../launcher"

OUT="${1:-../build/launcher/voidfall-launcher.exe}"
MAX=$((25 * 1024 * 1024))

echo "==> building $OUT (trimpath, -s -w)"
go build -trimpath -ldflags="-s -w" -o "$OUT" .

SIZE=$(stat -c%s "$OUT" 2>/dev/null || wc -c < "$OUT")
echo "    size: $SIZE bytes"
if [ "$SIZE" -gt "$MAX" ]; then
  echo "size budget EXCEEDED: $SIZE > $MAX bytes (25MB)" >&2
  exit 1
fi
echo "==> within budget ($(( (MAX - SIZE) / 1024 )) KB headroom)"
