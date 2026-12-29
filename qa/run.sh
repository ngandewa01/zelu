#!/bin/bash
# Runs one set of checks on the emulator: run.sh tour|crawl name [options]
P=com.koolicream.zelu.debug; R=$P.test/androidx.test.runner.AndroidJUnitRunner; mkdir -p out; what=$1; shift
adb root >/dev/null 2>&1; sleep 2; adb wait-for-device
adb shell setprop persist.sys.timezone Asia/Kolkata; adb shell service call alarm 3 s16 Asia/Kolkata >/dev/null 2>&1
adb shell settings put global hidden_api_policy 1 >/dev/null; adb shell settings put secure show_ime_with_hard_keyboard 0
adb install -r -g apk/app-debug.apk | tail -1; adb install -r -g apk/app-debug-androidTest.apk | tail -1
[ -n "$SIZE" ] && adb shell wm size $SIZE && adb shell wm density $DEN
[ -n "$FONT" ] && adb shell settings put system font_scale $FONT
[ -n "$NOSMS" ] && adb shell pm revoke $P android.permission.READ_SMS && adb shell pm revoke $P android.permission.RECEIVE_SMS
[ -n "$DATE" ] && adb shell settings put global auto_time 0 && adb shell date $DATE
sleep 3; adb shell date
adb logcat -c; adb logcat -v time ActivityManager:I AndroidRuntime:E ZQA:I ZeluCrash:W StrictMode:W '*:S' > out/logcat-$1.txt & L=$!
ins() { timeout ${T:-1500} adb shell am instrument -w -r "$@" $R 2>&1 | grep -vE 'INSTRUMENTATION_STATUS: (id|numtests|current|stream|test|class)' | tail -40; }
case $what in
 tour) n=$1; shift; ins -e class com.koolicream.zelu.QaTourTest#tour -e v $n "$@" | tee out/tour-$n.txt; ;;
 first) n=$1; shift; ins -e class com.koolicream.zelu.QaTourTest#firstRun -e v $n "$@" | tee out/first-$n.txt; ;;
 look) n=$1; shift; T=3000 ins -e class com.koolicream.zelu.QaLookTest#look -e v $n "$@" | tee out/look-$n.txt ;;
 empty) n=$1; shift; ins -e class com.koolicream.zelu.QaLookTest#empty -e v $n "$@" | tee out/empty-$n.txt ;;
 crawl) for i in $(seq 1 14); do T=1500 ins -e class com.koolicream.zelu.QaCrawlTest#crawl -e area $1 -e min 20 | tee -a out/crawl-$1.txt; adb shell ls /sdcard/Android/data/$P/files/qa/crawl-$1/finished 2>/dev/null | grep -q finished && break; adb shell "cat /sdcard/Android/data/$P/files/qa/crawl-$1/open.txt >> /sdcard/Android/data/$P/files/qa/crawl-$1/crashed.txt; echo >> /sdcard/Android/data/$P/files/qa/crawl-$1/crashed.txt"; done ;;
 only) c=$1; shift; ins -e class com.koolicream.zelu.$c "$@" | tee out/only-$c.txt ;;
esac
adb pull /sdcard/Android/data/$P/files/qa out/ >/dev/null 2>&1; kill $L; ls out out/qa 2>/dev/null | head -40; exit 0
