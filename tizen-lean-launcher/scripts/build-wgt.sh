#!/usr/bin/env bash
# Build, sign and (optionally) install Lean Launcher with the Tizen Studio CLI.
#
#   ./scripts/build-wgt.sh                     # build + sign -> dist/LeanLauncher.wgt
#   TV_IP=192.168.1.50 ./scripts/build-wgt.sh  # ...and install it on the TV
#
# Needs: Tizen Studio with the "TV Extensions" + "Samsung Certificate Extension",
# and a Samsung certificate profile (Tizen Studio > Tools > Certificate Manager).
# Set CERT_PROFILE to that profile's name (default: "lean").
set -euo pipefail

HERE="$(cd "$(dirname "$0")/.." && pwd)"
TIZEN="${TIZEN:-$HOME/tizen-studio/tools/ide/bin/tizen}"
SDB="${SDB:-$HOME/tizen-studio/tools/sdb}"
PROFILE="${CERT_PROFILE:-lean}"
OUT="$HERE/dist"

command -v "$TIZEN" >/dev/null || { echo "tizen CLI not found at $TIZEN (set TIZEN=...)"; exit 1; }

rm -rf "$OUT" && mkdir -p "$OUT/src"
cp -r "$HERE/index.html" "$HERE/config.xml" "$HERE/icon.png" "$HERE/css" "$HERE/js" "$OUT/src/"

"$TIZEN" package -t wgt -s "$PROFILE" -- "$OUT/src"
mv "$OUT/src/"*.wgt "$OUT/LeanLauncher.wgt"
echo "Built $OUT/LeanLauncher.wgt"

if [ -n "${TV_IP:-}" ]; then
  "$SDB" connect "$TV_IP"
  SERIAL="$("$SDB" devices | awk -v ip="$TV_IP" '$1 ~ ip {print $3; exit}')"
  "$TIZEN" install -n LeanLauncher.wgt -t "${SERIAL:-$TV_IP}" -- "$OUT"
  "$TIZEN" run -p LeanLnchr.LeanLauncher -t "${SERIAL:-$TV_IP}" || true
fi
