#!/usr/bin/env bash
set -uo pipefail
T=com.hozefa.threepattipro.nativeapp; P=$T.sandbox; O=$R/3PattiProNative/app/build/outputs/apk
adb install -r -g "$(ls $O/sandbox/*.apk | head -1)" >/dev/null; adb install -r "$(ls $O/androidTest/sandbox/*.apk | head -1)" >/dev/null
for n in 1 2; do
  adb shell pm clear $P >/dev/null; adb logcat -c
  timeout 8m adb shell am instrument -w -e timeout_msec 180000 -e simulateStall $STALL -e class $T.NativeNavigationTest#fullRoundFormSaveAndSharePreview,$T.NativeQuotaTest#quotaScreenReplacesEndlessLoadingAndKeepsCachedTableReadable,$T.NativeVoiceTest $P.test/androidx.test.runner.AndroidJUnitRunner > /tmp/i.txt
  adb logcat -d -v threadtime -s TestRunner System.out | grep -E "TestRunner: (started|failed)|VOICESTATE" | sed -E "s/^\S+ (\S+) +\S+ +\S+ . /PAIR stall=$STALL turn $n \1 /" | cut -c1-900
  grep -E "^OK|FAILURES|^[0-9]+\) |^[a-zA-Z.]+(Exception|Error)" /tmp/i.txt | sed "s/^/PAIR stall=$STALL turn $n RESULT /" | cut -c1-260
done
