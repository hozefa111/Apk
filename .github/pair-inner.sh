#!/usr/bin/env bash
set -uo pipefail
T=com.hozefa.threepattipro.nativeapp; P=$T.sandbox; O=3PattiProNative/app/build/outputs/apk
one(){
  adb install -r -d -g "$(ls "$R/$1/$O"/sandbox/*.apk | head -1)" >/dev/null && adb install -r -d "$(ls "$R/$1/$O"/androidTest/sandbox/*.apk | head -1)" >/dev/null || echo "PAIR install failed $1"
  adb shell pm clear $P >/dev/null; adb logcat -c
  timeout 8m adb shell am instrument -w -e timeout_msec 240000 -e class $T.FirebaseGatewayEmulatorTest#largeClearRestoreAndInterruptedCommitRecoverAfterRestart,$T.NativeRoundSaveTest,$T.PerformanceAuditTest $P.test/androidx.test.runner.AndroidJUnitRunner > /tmp/i.txt
  adb logcat -d -v threadtime -s TestRunner GatewayTest System.out > /tmp/l.txt
  python3 - "$1" "$2" <<'PY'
import re,sys
from datetime import datetime
v,n=sys.argv[1:3];s={}
for l in open('/tmp/l.txt',errors='replace'):
    m=re.match(r'^(\d\d-\d\d \d\d:\d\d:\d\d\.\d+) .*TestRunner: (started|finished|failed): (\w+)',l)
    if m:
        t=datetime.strptime('2026-'+m[1],'%Y-%m-%d %H:%M:%S.%f')
        if m[2]=='started': s[m[3]]=[t,'ok']
        elif m[3] in s and m[2]=='failed': s[m[3]][1]='FAILED'
        elif m[3] in s: print('PAIR',v,'turn',n,s[m[3]][1],m[3][:46],round((t-s[m[3]][0]).total_seconds(),1))
    k=l.find('NATIVE_PERFORMANCE_AUDIT')
    if k>=0: print('PAIR',v,'turn',n,l[k:].strip()[:3500])
PY
  grep -E "^OK|FAILURES|^[a-zA-Z.]+(Exception|Error)" /tmp/i.txt | sed "s/^/PAIR $1 turn $2 /" | cut -c1-300
}
if [ $((RUN%2)) = 1 ]; then one old 1; one new 1; one new 2; one old 2; else one new 1; one old 1; one old 2; one new 2; fi
