#!/usr/bin/env bash
# Run from either checkout with both repositories in sibling directories.
set -euo pipefail
cd "$(dirname "$0")/.."
web="${DHANORA_WEB_CHECKOUT:-../Dhanora}"
portable=()
gradle_args=()
live=false
for flag in "$@"; do
  case "$flag" in
    --portable) portable=(--portable); gradle_args=(-PdhanoraPortable=true --no-configuration-cache) ;;
    --live-vision) live=true ;;
    *) echo "Unknown option $flag" >&2; exit 2 ;;
  esac
done
: "${JAVA_HOME:?Set JAVA_HOME to JDK 25}"
test -f "$web/scripts/vision/protocol.mjs" || { echo "Missing matching web checkout at $web" >&2; exit 1; }
if [[ -x "$web/.venv/bin/python" ]]; then
  export PATH="$(cd "$web/.venv/bin" && pwd):$PATH"
fi
export PYTHON="$(python -c 'import sys; print(sys.executable)')"
export NEXT_TELEMETRY_DISABLED=1
node --test scripts/vision-emulator.test.mjs
# Keep the SQLite run separate even when a disposable PostgreSQL host is supplied.
(cd "$web" && unset TEST_DATABASE_URL && npm run verify)
if [[ -n "${TEST_DATABASE_URL:-}" ]]; then
  (cd "$web" && npm run test:postgres)
fi
if [[ -n "${GRADLE_BIN:-}" ]]; then gradle=("$GRADLE_BIN"); else gradle=(sh gradlew); fi
"${gradle[@]}" "${gradle_args[@]}" :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
node scripts/verify-connected.mjs "$web" "${portable[@]}" --protocol
if "$live"; then
  (cd "$web" && unset TEST_DATABASE_URL && node scripts/vision/verify-web.mjs)
  node scripts/verify-connected.mjs "$web" "${portable[@]}" --live-vision
fi
node scripts/verify-connected.mjs "$web" "${portable[@]}"
echo "Passed web, SQLite, Android build, lint, HTTPS review and fixed-response vision checks."
if [[ -z "${TEST_DATABASE_URL:-}" ]]; then echo "Skipped PostgreSQL (TEST_DATABASE_URL unset)."; fi
if ! "$live"; then echo "Skipped live inference (--live-vision omitted)."; fi
if (( ${#portable[@]} )); then echo "Legacy graphics only. Native launch pixel test excluded."; fi
echo "Device tests are separate. No physical device or emulator was changed."
