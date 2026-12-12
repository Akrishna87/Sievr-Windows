#!/usr/bin/env bash
# Refreshes the vendored screening engine (core/) from Akrishna87/Sievr.
# Usage: scripts/sync-core.sh [path-to-sievr-checkout]   (clones it when no path is given)
set -euo pipefail
cd "$(dirname "$0")/.."
src="${1:-}"
if [ -z "$src" ]; then
  src="$(mktemp -d)"
  git clone --depth 1 https://github.com/Akrishna87/Sievr "$src"
fi
rm -rf core/src/main
cp -r "$src/core/src/main" core/src/main
# Tests that need Android-free PDF libs stay out; the rest are copied.
find "$src/core/src/test" -name '*.kt' ! -name 'CasPdfTest.kt' | while read -r f; do
  dest="core/src/test/${f#$src/core/src/test/}"; mkdir -p "$(dirname "$dest")"; cp "$f" "$dest"
done
echo "core/ synced. Review the diff, run ./gradlew :core:test :desktop:test, then commit."
