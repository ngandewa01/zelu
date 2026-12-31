#!/bin/bash
# Performance tester: the shrunk build as it goes to Google Play (signed with the throwaway key), made-up data only.
# perf.sh start|jank|inbox|a11y  -> numbers in out/perf-*.txt
P=com.koolicream.zelu.debug; O=com.koolicream.zelu; R=$P.test/androidx.test.runner.AndroidJUnitRunner; A=$O/com.koolicream.zelu.MainActivity
mkdir -p out; what=$1
adb root >/dev/null 2>&1; sleep 2; adb wait-for-device
adb shell setprop persist.sys.timezone Asia/Kolkata; adb shell settings put global hide_error_dialogs 1
[ -n "$SIZE" ] && adb shell wm size $SIZE && adb shell wm density $DEN
[ -n "$DATE" ] && adb shell settings put global auto_time 0 && adb shell date $DATE
for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done
ins() { timeout ${T:-900} adb shell am instrument -w -r "$@" $R 2>&1 | grep -E "ZQA|OK|FAIL|Exception" | tail -5; }
W=${SIZE%x*}; H=${SIZE#*x}; Y=$((H-160))
tab() { adb shell input tap $((W*$1/100)) $Y; sleep 3; }
copy() { U=$(adb shell stat -c %u /data/data/$O | tr -d '\r'); for d in databases shared_prefs files; do adb shell "rm -rf /data/data/$O/$d; cp -r /data/data/$P/$d /data/data/$O/$d 2>/dev/null"; done; adb shell "chown -R $U:$U /data/data/$O; restorecon -R /data/data/$O"; }
fresh() { adb uninstall $O >/dev/null 2>&1; adb uninstall $P.test >/dev/null 2>&1; adb uninstall $P >/dev/null 2>&1
  adb install -g apk/app-debug.apk | tail -1; adb install -g apk/app-debug-androidTest.apk | tail -1; adb install -g apk/release.apk | tail -1; }
starts() { f=$1; echo "## $2" >> $f
  for i in $(seq 1 10); do adb shell am force-stop $O; sleep 2; adb shell am start -W -n $A | grep -E "TotalTime|WaitTime" | tr '\n' ' ' >> $f; echo " cold$i" >> $f; sleep 4; done
  for i in $(seq 1 10); do adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $A | grep -E "TotalTime|WaitTime" | tr '\n' ' ' >> $f; echo " warm$i" >> $f; sleep 2; done; }
gfx() { adb shell dumpsys gfxinfo $O | grep -E "Total frames rendered|Janky frames|percentile|Number (Missed Vsync|High input latency|Slow UI thread|Slow bitmap uploads|Slow issue draw commands|Frame deadline missed)|Total GPU memory" | sed "s/^/$1: /" >> out/perf-jank.txt; }
case $what in
 start)
  fresh; ins -e class com.koolicream.zelu.QaUpTest#fill -e name perf; adb shell am force-stop $P; copy
  adb shell dumpsys package $O | grep -E "versionName" | head -1 > out/perf-start.txt
  adb shell cmd package compile -m verify -f $O | tail -1; starts out/perf-start.txt "release, first install (no profile compiled, like a fresh Play install without cloud profile)"
  adb shell cmd package compile -m speed-profile -f $O | tail -1; starts out/perf-start.txt "release, speed-profile (what the app's own baseline profile gives)"
  adb shell cmd package compile -m speed -f $O | tail -1; starts out/perf-start.txt "release, fully compiled (ceiling a full baseline profile could approach)"
  adb logcat -d -v time | grep -E "Choreographer.*Skipped|Displayed $O" | tail -40 > out/perf-skipped.txt
  adb shell am force-stop $O; adb shell am start -W -n $A >/dev/null; sleep 8; adb shell dumpsys meminfo $O | grep -E "TOTAL|Java Heap|Native Heap|Graphics|Code:|Stack:|Private Other|System:" > out/perf-mem-home.txt
  for x in 31 74 88 13; do tab $x; sleep 2; done; for x in 31 74 88 13; do tab $x; done; sleep 4
  adb shell dumpsys meminfo $O | grep -E "TOTAL|Java Heap|Native Heap|Graphics|Code:|Stack:" > out/perf-mem-tour.txt
  adb exec-out screencap -p > out/perf-home.png ;;
 jank)
  fresh; ins -e class com.koolicream.zelu.QaUpTest#fill -e name perf; adb shell am force-stop $P; copy; adb shell cmd package compile -m speed-profile -f $O >/dev/null
  adb shell am start -W -n $A >/dev/null; sleep 6; : > out/perf-jank.txt
  sc() { for i in $(seq 1 $1); do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 250; sleep 0.6; done; for i in $(seq 1 $1); do adb shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 250; sleep 0.6; done; }
  adb shell dumpsys gfxinfo $O reset >/dev/null; sc 6; gfx "home-scroll"
  tab 31; adb shell dumpsys gfxinfo $O reset >/dev/null; sc 8; gfx "payments-scroll"; adb exec-out screencap -p > out/perf-payments.png
  tab 74; adb shell dumpsys gfxinfo $O reset >/dev/null; sc 6; gfx "bills-scroll"; adb exec-out screencap -p > out/perf-bills.png
  tab 88; sleep 3; adb shell dumpsys gfxinfo $O reset >/dev/null; sc 8; gfx "insights-scroll"; adb exec-out screencap -p > out/perf-insights.png
  tab 13; adb shell dumpsys gfxinfo $O reset >/dev/null; for r in 1 2 3; do for x in 31 74 88 13; do adb shell input tap $((W*x/100)) $Y; sleep 1.5; done; done; gfx "tab-switching"
  adb shell dumpsys gfxinfo $O reset >/dev/null; for r in 1 2 3 4 5; do adb shell input tap $((W/2)) $Y; sleep 1.5; adb shell input keyevent BACK; sleep 1.5; done; gfx "add-sheet open-close"
  adb shell dumpsys gfxinfo $O reset >/dev/null; for r in 1 2 3 4 5; do adb shell input tap $((W*90/100)) 170; sleep 1.5; adb shell input keyevent BACK; sleep 1.5; done; gfx "menu-sheet open-close"
  tab 31; adb shell uiautomator dump /sdcard/p.xml >/dev/null; adb pull /sdcard/p.xml out/perf-payments.xml >/dev/null
  adb shell dumpsys gfxinfo $O reset >/dev/null; for r in 1 2 3 4; do adb shell input tap $((W/2)) $((H*45/100)); sleep 2; adb exec-out screencap -p > out/perf-paypage$r.png; adb shell input keyevent BACK; sleep 2; done; gfx "payment-page open-back"
  adb logcat -d -v time | grep -E "Choreographer.*Skipped|FATAL|ANR in" | tail -40 > out/perf-jank-log.txt ;;
 inbox)
  : > out/perf-inbox.txt; for N in big; do
  fresh; adb shell appops set $P WRITE_SMS allow; T=1200 ins -e class com.koolicream.zelu.QaUpTest#big; ins -e class com.koolicream.zelu.QaUpTest#begin; adb shell am force-stop $P; copy
  adb shell content query --uri content://sms/inbox --projection _id | wc -l | sed 's/^/inbox rows: /' >> out/perf-inbox.txt
  adb shell cmd package compile -m speed-profile -f $O >/dev/null; adb logcat -c
  t0=$(date +%s.%N); adb shell am start -W -n $A | grep -E "TotalTime" >> out/perf-inbox.txt; first=""
  for i in $(seq 1 90); do sleep 1; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml > /tmp/u.xml 2>/dev/null
    t=$(awk "BEGIN{printf \"%.1f\", $(date +%s.%N)-$t0}"); if [ -z "$first" ] && grep -qE "FreshMart|Zomato|Metro Cabs|Meera Stores|BOOK CORNER" /tmp/u.xml; then first=$t; echo "first shop row visible after ${t}s" >> out/perf-inbox.txt; adb exec-out screencap -p > out/perf-inbox-first.png; fi
    case $i in 3|10|20|40|60) adb exec-out screencap -p > out/perf-inbox-$i.png; adb shell top -b -n1 | grep -E "$O" | head -1 | sed "s/^/top@${i}s: /" >> out/perf-inbox.txt;; esac; done
  [ -z "$first" ] && echo "no shop row seen in 90 s" >> out/perf-inbox.txt
  adb shell dumpsys meminfo $O | grep -E "TOTAL|Java Heap|Native Heap" | sed 's/^/mem after read: /' >> out/perf-inbox.txt
  adb logcat -d -v time | grep -E "Choreographer.*Skipped|ANR in|FATAL|GC freed" | tail -30 >> out/perf-inbox.txt; done ;;
 a11y)
  fresh; ins -e class com.koolicream.zelu.QaUpTest#fill -e name perf; adb shell am force-stop $P; copy; adb shell am start -W -n $A >/dev/null; sleep 6
  n=0; for x in 13 31 74 88; do tab $x; sleep 2; n=$((n+1)); adb shell uiautomator dump /sdcard/a.xml >/dev/null; adb pull /sdcard/a.xml out/a11y-tab$n.xml >/dev/null; adb exec-out screencap -p > out/a11y-tab$n.png; done
  tab 13; adb shell input tap $((W/2)) $Y; sleep 2; adb shell uiautomator dump /sdcard/a.xml >/dev/null; adb pull /sdcard/a.xml out/a11y-add.xml >/dev/null; adb exec-out screencap -p > out/a11y-add.png; adb shell input keyevent BACK; sleep 1
  adb shell input tap $((W*90/100)) 170; sleep 2; adb shell uiautomator dump /sdcard/a.xml >/dev/null; adb pull /sdcard/a.xml out/a11y-menu.xml >/dev/null; adb exec-out screencap -p > out/a11y-menu.png; adb shell input keyevent BACK
  adb shell settings put system font_scale 2.0; sleep 2; adb shell am force-stop $O; adb shell am start -W -n $A >/dev/null; sleep 6
  n=0; for x in 13 31 74 88; do tab $x; sleep 2; n=$((n+1)); adb exec-out screencap -p > out/a11y-font2-tab$n.png; adb shell uiautomator dump /sdcard/a.xml >/dev/null; adb pull /sdcard/a.xml out/a11y-font2-tab$n.xml >/dev/null; done
  adb shell settings put system font_scale 1.0 ;;
esac
ls out | head -80; exit 0
