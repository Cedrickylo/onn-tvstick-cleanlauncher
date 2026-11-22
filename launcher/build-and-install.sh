#!/usr/bin/env bash
# Build TV Home from source and optionally install safely onto your TV via install.py.
#   launcher/build-and-install.sh            build + safe Wi-Fi ADB install
#   launcher/build-and-install.sh --build    build APK only (launcher/build/tvhome.apk)
set -euo pipefail
cd "$(dirname "$0")/.."
PY="python3"
command -v python3 >/dev/null 2>&1 || PY="python"

if [ "${1:-}" = "--build" ]; then
    exec "$PY" launcher/build.py
else
    exec "$PY" install.py --build "$@"
fi
