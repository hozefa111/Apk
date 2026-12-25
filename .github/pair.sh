#!/usr/bin/env bash
set -uo pipefail
R=$PWD; export R
grep -m1 "model name" /proc/cpuinfo | sed 's/^/PAIR cpu /'
adb shell svc power stayon true; adb shell settings put system screen_off_timeout 2147483647; adb shell wm dismiss-keyguard
cd "$R/new/3PattiProNative"
firebase emulators:exec --project demo-three-patti --only auth,firestore,database,functions --config tests/online-backend/firebase.json 'python3 scripts/seed_emulator.py && bash "$R/tools/.github/pair-inner.sh"'
