#!/usr/bin/env bash
set -uo pipefail
P=com.hozefa.threepattipro.nativeapp.sandbox
adb shell wm size $1; adb shell wm density $2; adb shell settings put system font_scale $3; sleep 5
O=3PattiProNative/app/build/outputs/apk; adb install -r -g $(ls $O/sandbox/*.apk | head -1); adb install -r $(ls $O/androidTest/sandbox/*.apk | head -1); adb logcat -c
timeout 14m adb shell am instrument -w -e class com.hozefa.threepattipro.nativeapp.UiTourTest $P.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s System.out AndroidRuntime | grep -E "TOUR FAILED|FATAL|Caused" | head -20
adb exec-out run-as $P tar cf - -C files tour > tour.tar; ls -la tour.tar; tar tf tour.tar | wc -l
echo "TOURBEGIN"; base64 -w 4000 tour.tar | sed 's/^/TOUR:/'; echo "TOUREND"
