#!/usr/bin/env bash
set -uo pipefail
( while true; do q=$(pgrep -f qemu-system | head -1); echo "HOST $(date -u +%H:%M:%S) load $(cut -d' ' -f1-3 /proc/loadavg) free $(free -m | awk '/Mem:/{print $7}')MB qemu-files $(sudo ls /proc/$q/fd 2>/dev/null | wc -l) connections $(ss -tnH state established 2>/dev/null | wc -l) java $(ps -C java -o rss= | awk '{s+=$1}END{print int(s/1024)}')MB"; sleep 10; done ) > /tmp/host.txt 2>&1 & S=$!
bash app/3PattiProNative/scripts/verify_online_android.sh; R=$?
kill $S; exit $R
