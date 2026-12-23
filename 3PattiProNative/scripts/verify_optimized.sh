#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
adb shell svc power stayon true
adb shell wm dismiss-keyguard
adb install -r app/build/outputs/apk/optimized/app-optimized.apk
firebase emulators:exec --project demo-three-patti --only auth,firestore --config tests/emulator/firebase.json \
  'python3 scripts/seed_emulator.py && python3 scripts/optimized_check.py'
