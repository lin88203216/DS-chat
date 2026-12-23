#!/data/data/com.dsharnessmobile.shell/files/usr/bin/bash
set -uo pipefail
cd "$(dirname "$0")/.."
fail=0
for t in tests/dom*.js; do
  echo "== $t"
  node "$t" assets/ui.html || fail=1
done
exit $fail
