#!/bin/bash
# Runs one set of checks on the emulator: run.sh tour|crawl name [options]
P=com.koolicream.zelu.debug; R=$P.test/androidx.test.runner.AndroidJUnitRunner; mkdir -p out; what=$1; shift
adb root >/dev/null 2>&1; sleep 2; adb wait-for-device
adb shell setprop persist.sys.timezone Asia/Kolkata; adb shell cmd alarm set-timezone Asia/Kolkata >/dev/null 2>&1
adb shell settings put global hide_error_dialogs 1; adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; adb shell settings put global hidden_api_policy 1 >/dev/null; adb shell settings put secure show_ime_with_hard_keyboard 0
adb install -r -g apk/app-debug.apk | tail -1; adb install -r -g apk/app-debug-androidTest.apk | tail -1
[ -n "$SIZE" ] && adb shell wm size $SIZE && adb shell wm density $DEN
[ -n "$FONT" ] && adb shell settings put system font_scale $FONT
[ -n "$NOSMS" ] && adb shell pm revoke $P android.permission.READ_SMS && adb shell pm revoke $P android.permission.RECEIVE_SMS
# With animations off the first screen can stay on the logo for ever, so they are on where the first questions show.
[ -n "$NOSMS" ] && adb shell settings put global animator_duration_scale 1
[ -n "$DATE" ] && adb shell settings put global auto_time 0 && adb shell date $DATE
sleep 3; adb shell am force-stop com.google.android.apps.nexuslauncher; adb shell date
adb logcat -c; adb logcat -v time ActivityManager:I AndroidRuntime:E ZQA:I ZeluCrash:W StrictMode:W '*:S' > out/logcat-$1.txt & L=$!
ins() { timeout ${T:-1500} adb shell am instrument -w -r "$@" $R 2>&1 | grep -vE 'INSTRUMENTATION_STATUS: (id|numtests|current|stream|test|class)' | tail -40; }
Q=/sdcard/Android/data/$P/files/qa
# Runs a test again after every time the app closes itself, until it has gone through all its steps. rep <folder> <times> <instrument args>
rep() { d=$1; m=$2; shift 2; for i in $(seq 1 $m); do T=${TT:-1500} ins "$@"; adb shell ls $Q/$d/finished 2>/dev/null | grep -q finished && break; echo "== started again ($i)"; sleep 1; done; }
case $what in
 tour) n=$1; shift; rep $n 40 -e class com.koolicream.zelu.QaTourTest#tour -e v $n "$@" | tee out/tour-$n.txt; ;;
 first) n=$1; shift; rep $n-first 10 -e class com.koolicream.zelu.QaTourTest#firstRun -e v $n "$@" | tee out/first-$n.txt; ;;
 home) for m in $1; do
   if [ $m != new ] && [ $m != hand ]; then adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; else adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; fi
   adb shell date $DATE; rep $m 25 -e class com.koolicream.zelu.QaHomeTest#home -e v $m -e mode $m ${2:+-e look $2} | tee out/home-$m.txt; done ;;
 keys) adb shell settings put secure show_ime_with_hard_keyboard 1; adb shell date $DATE; rep keys 10 -e class com.koolicream.zelu.QaKeysTest#keys -e v keys | tee out/keys.txt; adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; rep bank 6 -e class com.koolicream.zelu.QaKeysTest#keys -e v bank -e mode hand | tee out/bank.txt; adb exec-out screencap -p > out/last.png ;;
 strip) adb shell settings put secure show_ime_with_hard_keyboard 1; adb shell date $DATE; TT=2400 rep strip 25 -e class com.koolicream.zelu.QaStripTest#strip -e v strip | tee out/strip.txt ;;
 bills) for m in $1; do
   [ $m = bars ] && adb shell settings put secure show_ime_with_hard_keyboard 1
   [ $m = motion ] && for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done
   if [ $m != new ] && [ $m != hand ]; then adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; else adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; fi
   adb shell date $DATE; rep $m 25 -e class com.koolicream.zelu.QaBillsTest#bills -e v $m -e mode $m | tee out/bills-$m.txt; done ;;
 pay) adb shell am force-stop com.google.android.apps.nexuslauncher; n=$1; m=$2; s=$3; pt=$4
   if [ $m = sms ]; then adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; else adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; fi
   [ "$pt" = move ] && adb shell settings put global animator_duration_scale 1 && adb shell settings put global transition_animation_scale 1 && adb shell settings put global window_animation_scale 1
   [ "$pt" = keys ] && adb shell settings put secure show_ime_with_hard_keyboard 1
   adb shell date $DATE; TT=2400 rep $n 25 -e class com.koolicream.zelu.QaPaymentsTest#pay -e v $n -e mode $m -e skin $s -e part $pt | tee out/pay-$n.txt ;;
 insights) part=$1; shift; [ $part = strip ] && adb shell settings put global animator_duration_scale 1; [ $part = move ] && adb shell settings put global animator_duration_scale ${SLOW:-12}; [ $part = film ] && adb shell settings put global animator_duration_scale 1 && (adb shell screenrecord --time-limit 170 --bit-rate 12000000 /sdcard/m.mp4 &); for m in $1; do
   if [ $m = sms -o $m = new ]; then adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; else adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; fi
   adb shell date $DATE; rep $part-$m 12 -e class com.koolicream.zelu.QaInsightsTest#insights -e v $part-$m -e mode $m -e part $part | tee out/$part-$m.txt; done; [ $part = film ] && adb shell pkill -INT screenrecord; sleep 3; [ $part = film ] && adb pull /sdcard/m.mp4 out/film.mp4 ;;
 all) adb shell settings put secure show_ime_with_hard_keyboard 0; for m in $1; do
   if [ $m = sms ]; then adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; else adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; fi
   adb shell appwidget grantbind --package $P --user 0; adb shell date $DATE; [ $2 = back ] && adb shell settings put secure show_ime_with_hard_keyboard 1; rep $2-$m 15 -e class com.koolicream.zelu.QaAllTest#all -e v $2-$m -e mode $m -e part $2 | tee out/all-$2-$m.txt; done ;;
 fix) adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell date $DATE; TT=2400 rep fix 25 -e class com.koolicream.zelu.QaFixTest#fix -e v fix | tee out/fix.txt ;;
 changes) adb shell date $DATE; TT=2400 rep changes 25 -e class com.koolicream.zelu.QaStripTest#strip -e v changes -e part changes | tee out/changes.txt ;;
 motion) adb shell settings put global animator_duration_scale 1; adb shell settings put global transition_animation_scale 1; adb shell settings put global window_animation_scale 1
   adb shell date $DATE; ins -e class com.koolicream.zelu.QaMotionTest#ready | tail -3
   (adb shell screenrecord --time-limit 60 --bit-rate 12000000 /sdcard/m.mp4 &) ; sleep 1; T=120 ins -e class com.koolicream.zelu.QaMotionTest#play | tee out/motion.txt; sleep 3; adb shell pkill -INT screenrecord; sleep 3; adb pull /sdcard/m.mp4 out/motion.mp4 ;;
 look) n=$1; shift; TT=2700 rep $n 40 -e class com.koolicream.zelu.QaLookTest#look -e v $n "$@" | tee out/look-$n.txt ;;
 empty) n=$1; shift; rep $n 20 -e class com.koolicream.zelu.QaLookTest#empty -e v $n "$@" | tee out/empty-$n.txt ;;
 more) m=$1; n=$2; shift 2; [ $m = inside ] && adb install -r -g apk/bypass.apk | tail -1 && [ -n "$NOSMS" ] && adb shell pm revoke $P android.permission.READ_SMS && adb shell pm revoke $P android.permission.RECEIVE_SMS
  TT=2700 rep $n 30 -e class com.koolicream.zelu.QaMoreTest#$m -e v $n "$@" | tee out/more-$n.txt ;;
 check|pages) n=$1; shift; rep $n 20 -e class com.koolicream.zelu.QaCheckTest#$what -e v $n "$@" | tee out/$what-$n.txt ;;
 crawl) for i in $(seq 1 14); do T=1500 ins -e class com.koolicream.zelu.QaCrawlTest#crawl -e area $1 -e min 20 | tee -a out/crawl-$1.txt; adb shell ls $Q/crawl-$1/finished 2>/dev/null | grep -q finished && break; adb shell "cat $Q/crawl-$1/press.txt >> $Q/crawl-$1/crashed.txt; echo >> $Q/crawl-$1/crashed.txt"; done ;;
 live) bash qa/live.sh 2>&1 | tail -80 ;;
 up) adb uninstall $P.test; adb uninstall $P; adb install -g apk/${OLD:-old}.apk | tail -1; adb install -r -g apk/${OLD:-old}-test.apk | tail -1; adb shell dumpsys package $P | grep versionName
  ins -e class com.koolicream.zelu.QaUpTest#fill -e name before | tail -4; adb shell am start -W -n $P/com.koolicream.zelu.MainActivity | grep -E "Status|TotalTime"; sleep 8; adb exec-out screencap -p > out/up_old.png; adb shell input keyevent HOME; sleep 2; ins -e class com.koolicream.zelu.QaUpTest#write -e name before | tail -4
  adb install -r -g apk/app-debug.apk 2>&1 | tail -1 | tee out/up_install.txt; adb install -r -g apk/app-debug-androidTest.apk 2>&1 | tail -1 | tee -a out/up_install.txt; adb shell dumpsys package $P | grep versionName | tee -a out/up_install.txt
  ins -e class com.koolicream.zelu.QaUpTest#write -e name after | tail -4; adb shell am start -W -n $P/com.koolicream.zelu.MainActivity | grep -E "Status|TotalTime"; sleep 12; adb exec-out screencap -p > out/up_new.png; adb shell input keyevent HOME; sleep 2
  ins -e class com.koolicream.zelu.QaUpTest#write -e name opened | tail -4; rep after 6 -e class com.koolicream.zelu.QaLiveTest#after ;;
 rel) O=com.koolicream.zelu; ins -e class com.koolicream.zelu.QaUpTest#fill -e name before | tail -4; adb shell am force-stop $P; adb install -g apk/release.apk 2>&1 | tail -1; adb shell dumpsys package $O | grep versionName
  # The made-up data of the test build, copied into the build that goes to Google Play.
  U=$(adb shell stat -c %u /data/data/$O | tr -d '\r'); for d in databases shared_prefs files; do adb shell "rm -rf /data/data/$O/$d; cp -r /data/data/$P/$d /data/data/$O/$d"; done; adb shell "chown -R $U:$U /data/data/$O; restorecon -R /data/data/$O"
  adb shell am start -W -n $O/com.koolicream.zelu.MainActivity | grep -E "Status|TotalTime"; sleep 15; adb exec-out screencap -p > out/rel_home.png
  W=${SIZE%x*}; H=${SIZE#*x}; Y=$((H-160)); n=0
  for x in 31 74 88 13; do n=$((n+1)); adb shell input tap $((W*x/100)) $Y; sleep 6; adb exec-out screencap -p > out/rel_tab$n.png; done
  adb shell input tap $((W/2)) $Y; sleep 4; adb exec-out screencap -p > out/rel_add.png; adb shell input keyevent BACK; sleep 2; adb shell input tap $((W*90/100)) 170; sleep 4; adb exec-out screencap -p > out/rel_menu.png
  adb logcat -d -v time | grep -E "FATAL|AndroidRuntime|has died" | head -40 | tee out/rel_crash.txt; adb shell pidof $O | tee out/rel_pid.txt ;;
 stack) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a $1; done
   timeout 900 adb shell am instrument -w -r -e class com.koolicream.zelu.CardStackTest $R > out/stack.txt 2>&1; grep -E "^INSTRUMENTATION_STATUS: test=|STATUS_CODE: -|AssertionError|Exception:|^OK|Failures" out/stack.txt | head -40 ;;
 cards) for m in $1; do for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS
   adb shell date $DATE; TT=2400 rep $m 15 -e class com.koolicream.zelu.QaCardsTest#cards -e v $m -e mode $m | tee out/cards-$m.txt; done ;;
 account) for m in $1; do for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS
   adb shell date $DATE; TT=2400 rep $m 15 -e class com.koolicream.zelu.QaAccountTest#account -e v $m -e mode $m | tee out/account-$m.txt; done ;;
 flows) adb shell settings put global animator_duration_scale 1; timeout 900 adb shell am instrument -w -r -e class com.koolicream.zelu.AppFlowsTest $R 2>&1 | grep -E "INSTRUMENTATION_STATUS: test=|STATUS_CODE|^Tests|^OK|FAIL|Exception|AssertionError|Not seen|crash|Process|shortMsg|longMsg" | awk '!s[$0]++ || /STATUS_CODE/' | head -90 | tee out/flows.txt; adb logcat -d -v time | grep -A14 "FATAL EXCEPTION" | head -40 | tee out/flows_crash.txt ;;

 team) n=$1; sc=$2; shift 2; [ -n "$ANIM" ] && for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a $ANIM; done
   if [ -n "$NOSMS" ]; then adb shell pm revoke $P android.permission.READ_SMS; adb shell pm revoke $P android.permission.RECEIVE_SMS; adb shell pm revoke $P android.permission.POST_NOTIFICATIONS; fi
   adb shell date $DATE; TT=2700 rep $n 20 -e class com.koolicream.zelu.QaTeamTest#run -e v $n -e script $sc "$@" | tee out/team-$n.txt ;;
 teamfirst) way=$1; for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell date $DATE
   # Made-up bank messages in the phone's own inbox, then the very first launch, pressed through as a person would.
   python3 qa/inbox.py | while read -r l; do echo "$l"; done > /tmp/ins.sh; adb push /tmp/ins.sh /data/local/tmp/ins.sh >/dev/null; adb shell sh /data/local/tmp/ins.sh 2>&1 | tail -2; adb shell content query --uri content://sms/inbox --projection _id | wc -l; adb unroot >/dev/null 2>&1; sleep 3; adb wait-for-device
   adb uninstall $P.test >/dev/null; adb uninstall $P >/dev/null; adb install apk/app-debug.apk | tail -1
   n=0; pic() { n=$((n+1)); f=$(printf 'f%02d_%s' $n $1); adb exec-out screencap -p > out/$f.png; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > out/$f.xml; echo "$(cut -d' ' -f1 /proc/uptime) $f: $(grep -oE '(text|content-desc)="[^"]+"' out/$f.xml | cut -d'"' -f2 | tr '\n' '|' | cut -c1-600)" | tee -a out/steps.txt; }
   tapt() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml; xy=$(python3 qa/at.py "$1" < /tmp/u.xml); echo "TAP $1 at $xy" | tee -a out/steps.txt; [ -n "$xy" ] && adb shell input tap $xy; }
   adb shell "screenrecord --time-limit 175 --bit-rate 12000000 /sdcard/f.mp4" & S=$!; sleep 2
   adb shell am start -W -n $P/com.koolicream.zelu.MainActivity; sleep 9; pic name; tapt "Your name"; sleep 1; adb shell input text Asha; sleep 1; pic typed; adb shell input keyevent BACK; sleep 1; tapt Continue; sleep 3; pic month; tapt Continue; sleep 4; pic sms
   tapt "Allow SMS access"; sleep 3; pic asked
   if [ $way = no ]; then tapt "Don.t allow"; sleep 3; pic refused; tapt "Open Settings"; sleep 4; pic settings; adb shell input keyevent BACK; sleep 3; pic back; tapt "I.ll add them myself"; sleep 5; pic after; sleep 4; pic after2
   else tapt "Allow"; sleep 1; pic allowed; sleep 3; pic next; tapt "Turn on|Allow notif|Allow|Continue|Remind"; sleep 3; pic notif; tapt "Allow"; for i in 1 2 3 4 5 6; do adb exec-out screencap -p > out/scan_$i.png; done; sleep 3; pic scan; sleep 6; pic later; tapt "Continue|Done|Looks right|Open Zelu|Save"; sleep 5; pic then; sleep 3; tapt "Done|Continue|Not now"; sleep 5; pic home; fi
   adb shell pkill -INT screenrecord; wait $S; sleep 1; adb pull /sdcard/f.mp4 out/f.mp4 >/dev/null; command -v ffmpeg >/dev/null || (sudo apt-get update -qq; sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1); (cd out; ffmpeg -v error -y -i f.mp4 -c:v libx264 -crf 26 -preset fast -vf "scale=720:-2" -fps_mode passthrough x.mp4 && mv x.mp4 f.mp4) ;;
 teamfilm) sp=$1; for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell date $DATE
   ins -e class com.koolicream.zelu.QaTeamTest#run -e v seed -e script seedonly | tail -2
   film() { adb shell "screenrecord --time-limit 170 --bit-rate 16000000 /sdcard/$1.mp4" & S=$!; sleep 2; }
   cut_() { sleep 1; adb shell pkill -INT screenrecord; wait $S; sleep 1; adb pull /sdcard/$1.mp4 out/$1.mp4 >/dev/null; }
   for a in animator_duration_scale; do adb shell settings put global $a $sp; done
   adb shell am force-stop $P; film cold; adb shell am start -W -n $P/com.koolicream.zelu.MainActivity; sleep 9; cut_ cold
   adb shell am force-stop $P; film play; adb shell cat /proc/uptime | tee out/film_start.txt; T=170 ins -e class com.koolicream.zelu.QaTeamTest#run -e v film -e script motionplay -e ax 0 | tail -3; cut_ play
   adb shell pm clear $P; adb shell pm revoke $P android.permission.READ_SMS; film first; adb shell am start -W -n $P/com.koolicream.zelu.MainActivity; sleep 14; cut_ first
   command -v ffmpeg >/dev/null || (sudo apt-get update -qq; sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1); ls -la out; (cd out; for f in *.mp4; do ffmpeg -v error -y -i $f -c:v libx264 -crf 26 -preset fast -vf "scale=720:-2" -fps_mode passthrough x_$f && mv x_$f $f; done); ls -la out ;;
 teamperf) O=com.koolicream.zelu; for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell date $DATE
   ls -la apk/ | tee out/perf.txt; ins -e class com.koolicream.zelu.QaTeamTest#run -e v seed -e script $1 | tail -2; adb shell am force-stop $P; adb install -g apk/release.apk 2>&1 | tail -1
   U=$(adb shell stat -c %u /data/data/$O | tr -d '\r'); for d in databases shared_prefs files; do adb shell "rm -rf /data/data/$O/$d; cp -r /data/data/$P/$d /data/data/$O/$d"; done; adb shell "chown -R $U:$U /data/data/$O; restorecon -R /data/data/$O"
   W=${SIZE%x*}; H=${SIZE#*x}; Y=$((H-160)); say() { echo "## $*" | tee -a out/perf.txt; }
   starts() { say "$1 cold starts"; for i in 1 2 3 4 5 6 7 8; do adb shell am force-stop $O; sleep 2; adb shell am start -W -n $O/com.koolicream.zelu.MainActivity | grep -E "LaunchState|TotalTime" | tr '\n' ' ' | tee -a out/perf.txt; echo >> out/perf.txt; sleep 4; done; }
   gi() { say "gfx $1"; adb shell dumpsys gfxinfo $2 | grep -E "Total frames|Janky frames|percentile|Number|Slow" | grep -v gpu | tee -a out/perf.txt; adb shell dumpsys gfxinfo $2 framestats > out/fs_$1.txt; }
   rs() { adb shell dumpsys gfxinfo $1 reset >/dev/null; }
   starts first; adb exec-out screencap -p > out/perf_home.png
   say "warm starts"; for i in 1 2 3 4 5; do adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $O/com.koolicream.zelu.MainActivity | grep -E "LaunchState|TotalTime" | tr '\n' ' ' | tee -a out/perf.txt; echo >> out/perf.txt; sleep 2; done
   adb shell am force-stop $O; adb logcat -c; adb shell am start -W -n $O/com.koolicream.zelu.MainActivity >/dev/null; sleep 10; adb logcat -d -v time | grep -E "Displayed|Fully drawn|Choreographer|Davey" | tee -a out/perf.txt
   fling() { for q in 1 2 3; do adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 180; sleep 1; done; for q in 1 2 3; do adb shell input swipe $((W/2)) $((H*3/10)) $((W/2)) $((H*7/10)) 180; sleep 1; done; }
   i=0; for x in 13 31 74 88; do i=$((i+1)); n=$(echo home payments insights bills | cut -d' ' -f$i); rs $O; adb shell input tap $((W*x/100)) $Y; sleep 3; gi open_$n $O; rs $O; fling; gi scroll_$n $O; adb exec-out screencap -p > out/perf_$n.png; done
   for k in 1 2; do rs $O; for x in 13 31 74 88 13; do adb shell input tap $((W*x/100)) $Y; sleep 1; done; gi tabs_$k $O; done
   rs $O; adb shell input tap $((W/2)) $Y; sleep 2; gi add_open $O; adb exec-out screencap -p > out/perf_add.png; adb shell input keyevent BACK; sleep 1
   rs $O; adb shell input tap $((W*90/100)) 170; sleep 2; gi menu_open $O; adb shell input keyevent BACK; sleep 1; say memory; adb shell dumpsys meminfo $O | grep -E "TOTAL|Java Heap|Native Heap|Graphics" | tee -a out/perf.txt
   say "idle on home, 10 s"; rs $O; sleep 10; gi idle $O; adb logcat -d -v time | grep -E "Choreographer|Davey|ANR" | tail -60 | tee -a out/perf.txt
   adb shell cmd package compile -m speed -f $O | tee -a out/perf.txt; starts "after full compile"
   say "yardstick: Android Settings on the same emulator"; for i in 1 2 3 4 5; do adb shell am force-stop com.android.settings; sleep 2; adb shell am start -W -a android.settings.SETTINGS | grep -E "LaunchState|TotalTime" | tr '\n' ' ' | tee -a out/perf.txt; echo >> out/perf.txt; sleep 2; done
   rs com.android.settings; fling; gi yard_settings com.android.settings
   say "tap right after start"; adb shell am force-stop $O; adb shell am start -W -n $O/com.koolicream.zelu.MainActivity > /dev/null; rs $O; adb shell input tap $((W*74/100)) $Y; for t in 1 2 3 4 5 6; do adb exec-out screencap -p > out/early_$t.png; done; gi early $O ;;
 five) for m in $1; do for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS
   [ -n "$SIDE" ] && adb shell settings put system accelerometer_rotation 0 && adb shell settings put system user_rotation 1
   adb shell date $DATE; TT=2400 rep $m 15 -e class com.koolicream.zelu.QaFiveTest#five -e v $m -e mode $m | tee out/five-$m.txt; done ;;
 rest) for m in $1; do for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS
   [ -n "$SIDE" ] && adb shell settings put system accelerometer_rotation 0 && adb shell settings put system user_rotation 1
   adb shell date $DATE; TT=2400 rep $m 15 -e class com.koolicream.zelu.QaRestTest#rest -e v $m -e mode $m ${2:+-e look $2} | tee out/rest-$m.txt; done ;;
 days) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 0; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell date $DATE
   [ -n "$SIDE" ] && adb shell settings put system accelerometer_rotation 0 && adb shell settings put system user_rotation 1
   TT=1200 rep days 6 -e class com.koolicream.zelu.QaRestTest#days -e v days -e mode days ${1:+-e look $1} | tee out/days.txt ;;
 months) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 0; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell date $DATE
   TT=1200 rep months 3 -e class com.koolicream.zelu.QaRestTest#months -e v months -e mode months ${1:+-e look $1} | tee out/months.txt ;;
 settings) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   adb shell date $DATE; TT=2400 rep settings 15 -e class com.koolicream.zelu.QaSettingsTest#settings -e v settings | tee out/settings.txt ;;
 oldzelu) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   adb shell date $DATE; TT=2400 rep oldzelu 15 -e class com.koolicream.zelu.QaOldZeluTest#oldzelu -e v oldzelu | tee out/oldzelu.txt ;;
 people) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   adb shell date $DATE; TT=2400 rep people 15 -e class com.koolicream.zelu.QaPeopleTest#people -e v people | tee out/people.txt ;;
 perf) UPONLY=${UPONLY:-}; O=com.koolicream.zelu; A=$O/com.koolicream.zelu.MainActivity; mkdir -p out/perf; S=out/perf/summary.txt
   # TEST BRANCH ONLY (test/rebuild-perf-qa): cold starts of the shrunk build with made-up data, timing marks (ZPERF) and main-thread samples.
   for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done
   adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell date $DATE
   say() { echo "## $*" | tee -a $S; }
   copy() { U=$(adb shell stat -c %u /data/data/$O | tr -d '\r'); for d in databases shared_prefs files; do adb shell "rm -rf /data/data/$O/$d; cp -r /data/data/$P/$d /data/data/$O/$d"; done; adb shell "chown -R $U:$U /data/data/$O; restorecon -R /data/data/$O"
     for g in READ_SMS RECEIVE_SMS POST_NOTIFICATIONS; do adb shell pm grant $O android.permission.$g 2>/dev/null; done; }
   run1() { adb shell am force-stop $O; sleep 2; adb logcat -c; adb shell am start -W -n $A > /tmp/w.txt; sleep ${WAIT:-14}
     { cat /tmp/w.txt; adb logcat -d -v time -s ZPERF:I ActivityTaskManager:I Choreographer:I; } > out/perf/$1.txt
     echo "$1 $(grep -E 'TotalTime' /tmp/w.txt | tr -d '\r') $(grep -oE 'MARK (homeFirstFrame|openingDone|openingDone\(timeout\)|firstFrame|loadAll.rowsSet|billBookReady|rescan.ioDone[^@]*|rescan.noReload|accountBook.fromLoad|rescan.loadAllDone) @[0-9]+' out/perf/$1.txt | sed 's/MARK //' | tr '\n' ' ')" | tee -a $S; }
   upd() { adb install -r apk/release.apk 2>&1 | tail -1; for g in READ_SMS RECEIVE_SMS POST_NOTIFICATIONS; do adb shell pm grant $O android.permission.$g 2>/dev/null; done; }
   resume() { adb shell am force-stop $O; adb shell am start -W -n $A >/dev/null; sleep 75; adb shell input keyevent HOME; sleep 3; adb shell dumpsys gfxinfo $O reset >/dev/null; adb logcat -c
     adb shell am start -W -n $A | grep -E "LaunchState|TotalTime" | tr '\n' ' ' | tee -a $S; echo | tee -a $S; sleep 4; W=${SIZE%x*}; H=${SIZE#*x}; for q in 1 2 3; do adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 150; sleep 0.3; done; sleep 4
     { adb logcat -d -v time -s ZPERF:I Choreographer:I; adb shell dumpsys gfxinfo $O | grep -E "Total frames|Janky|percentile|Slow UI"; } > out/perf/$1.txt; grep -E "BURST|rescan|Janky|90th" out/perf/$1.txt | head -12 | sed "s/^/$1 /" | tee -a $S; }
   scen() { n=$1
     adb shell cmd package compile -m speed-profile -f $O | tail -1
     say "$n: first start after the data came in (the whole inbox is read: version differs), speed-profile"; run1 $n-first
     say "$n: cold starts, speed-profile"; for i in 1 2 3 4 5 6; do run1 $n-cold-$i; done
     say "$n: start right after an update (adb install -r), no ahead-of-time compile"; for i in 1 2 3; do upd; run1 $n-upd-verify-$i; run1 $n-upd-verify-$i-next; done
     say "$n: start right after an update, speed-profile compiled"; for i in 1 2; do upd; adb shell cmd package compile -m speed-profile -f $O | tail -1; run1 $n-upd-prof-$i; done
     say "$n: cold starts, fully compiled (speed)"; adb shell cmd package compile -m speed -f $O | tail -1; for i in 1 2 3; do run1 $n-speed-$i; done
     adb shell cmd package compile -m speed-profile -f $O | tail -1; say "$n: back to the app after 75 s away (the return Play's update sheet also causes)"; resume $n-resume; }
   adb push qa/qapref.sh /data/local/tmp/qapref.sh >/dev/null
   adb install -g apk/release.apk 2>&1 | tail -1; adb shell dumpsys package $O | grep -m1 versionName | tee -a $S
   ins -e class com.koolicream.zelu.QaUpTest#fill -e name perf | tail -2; adb shell am force-stop $P; copy
   adb shell content query --uri content://sms/inbox --projection _id | wc -l | sed 's/^/inbox rows: /' | tee -a $S
   [ -z "$UPONLY" ] && scen rich
   [ -z "$UPONLY" ] && { adb shell appops set $P WRITE_SMS allow; T=2400 ins -e class com.koolicream.zelu.QaPerfTest#big | tail -3; adb logcat -d -s ZQA:I | grep BIG | tail -1 | tee -a $S; adb shell am force-stop $P; copy
   adb shell content query --uri content://sms/inbox --projection _id | wc -l | sed 's/^/inbox rows: /' | tee -a $S
   scen big; }
   [ -n "$UPONLY" ] && adb shell am force-stop $O
   [ -z "$UPONLY" ] && { say "big: a reader change (a whole rebuild), left after 6 s, then started again: it carries on"
     adb shell am force-stop $O; adb shell sh /data/local/tmp/qapref.sh $O zelu_prefs int data_version 1; sleep 1; adb logcat -c; adb shell am start -W -n $A >/dev/null; sleep 6
     adb logcat -d -v time -s ZPERF:I | grep -E "rebuild\.|rescan\." | sed 's/^/left: /' | tee -a $S; adb shell am force-stop $O; sleep 2; adb logcat -c; adb shell am start -W -n $A >/dev/null; sleep 20
     adb logcat -d -v time -s ZPERF:I | grep -E "rebuild\.|rescan\.(ioDone|ingest|loadAllDone)|openingDone" | sed 's/^/again: /' | tee -a $S
     adb shell content query --uri content://sms/inbox --projection _id | wc -l | sed 's/^/inbox rows: /' | tee -a $S; }
   say "fake in-app update (Play's FakeAppUpdateManager): Update on Bills, then every tab while it downloads and once it is in, then Restart"
   U=$(adb shell stat -c %u /data/data/$O | tr -d '\r'); adb shell "echo offer > /data/data/$O/files/qa_fake_update; chown $U:$U /data/data/$O/files/qa_fake_update; restorecon /data/data/$O/files/qa_fake_update"
   adb shell am force-stop $O; adb logcat -c; adb shell am start -W -n $A >/dev/null; sleep 8
   dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > /tmp/u.xml; }
   shot() { adb exec-out screencap -p > out/perf/up_$1.png; dump; cp /tmp/u.xml out/perf/up_$1.xml; echo "$1 $(grep -oE '(text|content-desc)="[^"]*(update|Update|Downloading|restart|Restart|version)[^"]*"' /tmp/u.xml | tr '\n' '|')" | tee -a $S; }
   tapt() { dump; xy=$(python3 qa/at.py "$1" < /tmp/u.xml); echo "TAP $1 at $xy" | tee -a $S; [ -n "$xy" ] && adb shell input tap $xy; }
   tapt "Continue"; sleep 3; shot home0; tapt "Bills.*"; sleep 3; shot bills0; adb shell dumpsys gfxinfo $O reset >/dev/null; tapt "Update"; sleep 2; shot bills_dl1; W=${SIZE%x*}; H=${SIZE#*x}; for q in 1 2 3; do adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 200; sleep 0.4; adb shell input swipe $((W/2)) $((H*3/10)) $((W/2)) $((H*7/10)) 200; sleep 0.4; done; echo "bills scroll while downloading:" | tee -a $S; adb shell dumpsys gfxinfo $O | grep -E "Total frames|Janky|90th|99th" | tee -a $S
   tapt "Home"; sleep 1; shot home_dl; tapt "Payments"; sleep 1; shot pay_dl; tapt "Insights"; sleep 1; shot ins_dl
   adb shell dumpsys gfxinfo $O reset >/dev/null; tapt "Bills.*"; sleep 0.4; shot bills_back; sleep 2; shot bills_back2; adb shell dumpsys gfxinfo $O | grep -E "Total frames|Janky|90th" | tee -a $S
   sleep 7; shot bills_end; tapt "Home"; sleep 1.5; shot home_end; tapt "Payments"; sleep 1.5; shot pay_end; tapt "Insights"; sleep 1.5; shot ins_end
   say "back from a while away (the return from Play's sheet): no reload"; adb logcat -c; adb shell input keyevent HOME; sleep 65; adb shell am start -W -n $A | grep -E "LaunchState|TotalTime" | tr '\n' ' ' | tee -a $S; echo | tee -a $S; sleep 5
   adb logcat -d -v time -s ZPERF:I | grep -E "rescan\.|loadAll\.|updateNotice" | head -12 | tee -a $S; shot home_return
   tapt "Restart"; sleep 3; adb logcat -d -v time -s ZPERF:I | grep -E "updateNotice.state" | tail -3 | sed 's/^/after Restart: /' | tee -a $S
   adb logcat -d -v time -s ZPERF:I > out/perf/fakeupdate.txt; grep -cE "billsNotice.composed" out/perf/fakeupdate.txt | sed 's/^/billsNotice compositions: /' | tee -a $S; grep -cE "billsScreen.composed" out/perf/fakeupdate.txt | sed 's/^/billsScreen compositions: /' | tee -a $S
   say "pictures of the update line on every tab, light and dark, downloading and ready"; mkdir -p out/perf/pics
   for th in false true; do for md in dl ready; do echo "theme dark=$th"
     adb shell am force-stop $O; adb shell "echo $md > /data/data/$O/files/qa_fake_update"; adb shell sh /data/local/tmp/qapref.sh $O zelu_theme boolean dark $th | tail -c 300 | tee -a $S
     adb shell am start -W -n $A >/dev/null; sleep 7; n=$([ $th = true ] && echo dark || echo light)
     for t in Home Payments Insights "Bills.*"; do tapt "$t"; sleep 1.5; f=$(echo $t | tr -d '.*' | tr A-Z a-z); adb exec-out screencap -p > out/perf/pics/${n}_${md}_$f.png; dump; echo "pic ${n}_${md}_$f $(grep -oE 'text="[^"]*(Downloading|Update ready|Restart)[^"]*"' /tmp/u.xml | tr '\n' '|')" | tee -a $S; done
   done; done
   grep -E "updateNotice\.(listen|disposed|updateTapped|startFailed)|fake.fail" out/perf/fakeupdate.txt | tee -a $S ;;
 contacts) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   # Made-up contacts on the phone, one in capitals and one that is also a person you split with; the app starts without the contacts allowed.
   adb shell pm revoke $P android.permission.READ_CONTACTS
   for nm in "Anil Kumar" "ZOYA KHAN" "Meera K" "Deepa Nair" "Farhan Ali" "Vikram Joshi" "bhavna shah" "Rohit Verma" "Neha Gupta" "Arjun Mehta" "Chetan Rao" "Ishaan Bose" "Gauri Patil" "Harsh Vora" "Amit Menon" "Amit Shetty"; do
     adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
     id=$(adb shell content query --uri content://com.android.contacts/raw_contacts --projection _id | tr -d '\r' | tail -1 | sed 's/.*_id=\([0-9]*\).*/\1/')
     adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'$nm'"
   done; adb shell content query --uri content://com.android.contacts/contacts --projection display_name | head -20
   adb shell date $DATE; TT=2400 rep contacts 15 -e class com.koolicream.zelu.QaContactsTest#contacts -e v contacts | tee out/contacts.txt ;;
 oldsplit) adb shell date $DATE; TT=1500 rep oldsplit 8 -e class com.koolicream.zelu.QaOldSplitTest#oldsplit -e v oldsplit | tee out/oldsplit.txt ;;
 finish) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   adb shell date $DATE; TT=2700 rep finish 15 -e class com.koolicream.zelu.QaFinishTest#finish -e v finish | tee out/finish.txt ;;
 roundsb) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-0}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   adb shell date $DATE; TT=2400 rep roundsb 15 -e class com.koolicream.zelu.QaRoundsBTest#roundsb -e v roundsb | tee out/roundsb.txt ;;
 roundsa) adb shell svc power stayon true; adb shell settings put system screen_off_timeout 1800000; adb shell input keyevent WAKEUP; for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a ${ANIM:-1}; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
   # Parts one after another (comma between); "xmas" runs on 24 Dec 2026 for the Christmas logo.
   for part in ${1//,/ }; do if [ $part = xmas ]; then adb shell date 122410002026.00; else adb shell date $DATE; fi
     TT=2400 rep ra-$part 15 -e class com.koolicream.zelu.QaRoundsATest#run -e v ra-$part -e part $part | tee out/ra-$part.txt; done ;;
 marks) timeout 900 adb shell am instrument -w -r -e class com.koolicream.zelu.QaMarksTest $R 2>&1 | grep -E "STATUS_CODE|^OK|FAIL|Exception|Error" | head -30 | tee out/marks.txt ;;
 reads) for a in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $a 1; done; adb shell pm grant $P android.permission.READ_SMS; adb shell pm grant $P android.permission.RECEIVE_SMS; adb shell date $DATE
   adb root >/dev/null 2>&1; sleep 3; adb wait-for-device; adb shell appops set com.android.shell WRITE_SMS allow; python3 qa/inbox.py > /tmp/ins.sh; adb push /tmp/ins.sh /data/local/tmp/ins.sh >/dev/null; adb shell sh /data/local/tmp/ins.sh 2>&1 | tail -2; adb shell content query --uri content://sms/inbox --projection _id | wc -l; adb unroot >/dev/null 2>&1; sleep 3; adb wait-for-device
   TT=1500 rep reads 12 -e class com.koolicream.zelu.QaReadTest#reads -e v reads | tee out/reads.txt ;;
esac
adb pull /sdcard/Android/data/$P/files/qa out/ >/dev/null 2>&1; kill $L; ls out out/qa 2>/dev/null | head -40; exit 0
