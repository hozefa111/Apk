#!/usr/bin/env bash
set -uo pipefail
P=com.hozefa.threepattipro.nativeapp.sandbox
adb root; sleep 4; adb wait-for-device
( last=; while true; do sleep 20
  now=$(adb logcat -d -s TestRunner | grep -E 'started: ' | tail -1)
  if [ -n "$now" ] && [ "$now" = "$last" ]; then
    echo "=== STUCK >20s in: $now"; pid=$(adb shell pidof $P | tr -d '\r')
    adb shell debuggerd -j $pid 2>/dev/null | awk '/^"(main|Instr: |Time-limited test)/{p=1} p{print} /^$/{p=0}' | head -70
    adb shell top -b -n 1 -m 6 | tail -7
  fi; last=$now; done ) & W=$!
timeout 14m gradle -p app/3PattiProNative -Pandroid.testInstrumentationRunnerArguments.timeout_msec=120000 -Pandroid.testInstrumentationRunnerArguments.class=com.hozefa.threepattipro.nativeapp.OnlineGameTest connectedSandboxAndroidTest; R=$?
kill $W
python3 - <<'PY'
import glob,xml.etree.ElementTree as E
for f in glob.glob('app/3PattiProNative/app/build/outputs/androidTest-results/**/*.xml',recursive=True):
    for t in E.parse(f).iter('testcase'):
        bad=t.find('failure');k='SKIP' if t.find('skipped') is not None else 'FAIL' if bad is not None else 'ok'
        print('RESULT',k,t.get('time'),t.get('name'))
        if bad is not None: print((bad.text or '')[:2500])
PY
exit $R
