#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if command -v python3 >/dev/null 2>&1; then
    exec python3 install.py "$@"
elif command -v python >/dev/null 2>&1; then
    exec python install.py "$@"
else
    echo "ERROR: Python 3 is required. Install it via Homebrew (brew install python3) or your package manager."
    exit 1
fi
