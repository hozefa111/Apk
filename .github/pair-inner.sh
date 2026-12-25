#!/usr/bin/env bash
# Runs one test in turns on two versions of the app and prints why it failed. Never merged.
set -uo pipefail
T=com.hozefa.threepattipro.nativeapp; P=$T.sandbox; O=3PattiProNative/app/build/outputs/apk
one(){
  adb install -r -d -g "$(ls "$R/$1/$O"/sandbox/*.apk | head -1)" >/dev/null && adb install -r -d "$(ls "$R/$1/$O"/androidTest/sandbox/*.apk | head -1)" >/dev/null || echo "PAIR install failed $1"
  adb shell pm clear $P >/dev/null; adb logcat -c; local begin=$SECONDS
  timeout 5m adb shell am instrument -w -e timeout_msec 180000 -e kaliOnlineBackend true -e writePerformance true -e class $T.FirebaseGatewayEmulatorTest#measuredWriteDeletePipelinePreservesExactData $P.test/androidx.test.runner.AndroidJUnitRunner > /tmp/i.txt 2>&1
  if grep -qE "^OK" /tmp/i.txt; then echo "PAIR $1 turn $2 OK after $((SECONDS-begin)) s $(adb logcat -d | grep -oE 'WRITE_LATENCY.*' | tail -1 | cut -c1-330)"
  else
    echo "PAIR $1 turn $2 FAILED after $((SECONDS-begin)) s"
    grep -vE "^\s*$" /tmp/i.txt | head -16 | cut -c1-300 | sed "s/^/PAIR $1 turn $2 WHY /"
    adb logcat -d -v threadtime | grep -E "AndroidRuntime|FATAL|GatewayTest|TestRunner|am_kill|has died|Killing" | tail -22 | cut -c1-250 | sed "s/^/PAIR $1 turn $2 LOG /"
  fi
}
if [ $((RUN%2)) = 1 ]; then one old 1; one new 1; one new 2; one old 2; else one new 1; one old 1; one old 2; one new 2; fi
