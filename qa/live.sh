#!/bin/bash
# Checks driven from outside the app: messages arriving while it is closed, a restart, clock alarms, the lock.
P=com.koolicream.zelu.debug; R=$P.test/androidx.test.runner.AndroidJUnitRunner; O=out/live; mkdir -p $O
say() { echo "$*" | tee -a $O/live.txt; }
t() { timeout 300 adb shell am instrument -w -e class com.koolicream.zelu.QaLiveTest#$1 -e from "$(echo "${2:-x}" | tr ' ' '_')" $R 2>&1 | grep -E "OK|FAIL|Error|crash" | head -5; adb shell cat /sdcard/Android/data/$P/files/qa/live/log.txt | tail -1 | tee -a $O/live.txt; }
shot() { adb exec-out screencap -p > $O/$1.png; }
alerts() { say "ALERTS $1: $(adb shell dumpsys notification --noredact | tr -d '\r' | grep -A60 "pkg=$P " | grep -E 'android.title=|android.text=' | sed 's/^ *//' | tr '\n' ' ' | cut -c1-900)"; }
CP=; paths() { CP=$(adb shell pm path $P | tr -d '\r' | sed 's/package://' | tr '\n' ':')$(adb shell pm path $P.test | tr -d '\r' | sed 's/package://' | head -1); }
sms() { [ -z "$CP" ] && paths; S=$(python3 qa/pdu.py "$1" "$2" $(adb shell date +%Y%m%d%H%M%S | tr -d '\r')); r=$(adb shell "CLASSPATH=$CP app_process / com.koolicream.zelu.QaInject $S" 2>&1 | tr -d '\r' | tail -2 | tr '\n' ' '); say "SENT $1: $(echo "$2" | cut -c1-70) -> $r"; sleep ${3:-7}; say "   phone inbox now: $(adb shell content query --uri content://sms/inbox --projection address | grep -c Row)  app running: $(adb shell pidof $P)"; }
closed() { adb shell input keyevent HOME; sleep 2; adb shell am kill $P; sleep 1; say "running after closing: $(adb shell pidof $P)"; }
shade() { adb shell cmd statusbar expand-notifications; sleep 2; shot $1; adb shell cmd statusbar collapse; sleep 1; }
openapp() { adb shell am start -W -n $P/com.koolicream.zelu.MainActivity | grep -E "TotalTime|Status" | tr '\n' ' '; sleep ${1:-6}; }

t prep; openapp 8
say "== opening Payments"; sz=$(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${sz%x*}; H=${sz#*x}; shot crash_1_before; adb shell input tap $((W*32/100)) $((H-160)); sleep 4; shot crash_2_after; say "running after the tap: $(adb shell pidof $P)"; openapp 7; shot crash_3_reopened; adb shell input keyevent 4; sleep 2; shot app_open; say "inbox: $(adb shell content query --uri content://sms/inbox --projection address:date | wc -l)"; closed; adb shell cmd notification clear_all 2>/dev/null; adb shell service call notification 1 >/dev/null
sms AX-HDFCBK-S 'Sent Rs.349.00\nFrom HDFC Bank A/C *5997\nTo SWIGGY\nOn 29/12/26\nRef 636300000001\nNot You?\nCall 18002586161'; alerts "app closed, one payment"; shade shade_closed; t dump "app closed"
closed; sms AX-HDFCBK-S 'Sent Rs.349.00\nFrom HDFC Bank A/C *5997\nTo SWIGGY\nOn 29/12/26\nRef 636300000001\nNot You?\nCall 18002586161'; t dump "same message again"
closed; sms AD-HDFCBK-S 'Congratulations! Rs.3,50,000 credited to your HDFC Bank A/c in 10 seconds. Click to accept your loan at loans.example.com/pl'; alerts "app closed, loan advert"; shade shade_advert; t dump "loan advert"
closed; for i in 1 2 3 4 5 6; do sms AX-HDFCBK-S "Sent Rs.1$i.00\nFrom HDFC Bank A/C *5997\nTo CHAI POINT\nOn 29/12/26\nRef 63630000010$i" 0.5; done; sleep 8; alerts "six quick payments"; shade shade_six; t dump "six quick payments"

say "== restart"; adb reboot; sleep 20; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 25; adb root >/dev/null 2>&1; sleep 3; adb wait-for-device; adb shell input keyevent 82; adb shell wm dismiss-keyguard; adb shell settings put global auto_time 0; adb shell date $DATE >/dev/null; sleep 4
say "running after restart: $(adb shell pidof $P)"; sms AX-HDFCBK-S 'Sent Rs.555.00\nFrom HDFC Bank A/C *5997\nTo BLINKIT\nOn 29/12/26\nRef 636300000201' 12; alerts "after a restart, app never opened"; shade shade_restart; t dump "after a restart"

say "== clock"; openapp 5; closed; adb shell cmd notification clear_all 2>/dev/null
adb shell date 123008582026.30 >/dev/null; sleep 2; say "alarms: $(adb shell dumpsys alarm | grep -A3 "$P" | grep -E 'when=|origWhen' | head -4 | tr '\n' ' ' | cut -c1-300)"; sleep 20; adb shell date 123010052026.00 >/dev/null; sleep 60; alerts "9:00, bills"; shade shade_nine
adb shell date 123021582026.30 >/dev/null; sleep 20; adb shell date 123023052026.00 >/dev/null; sleep 60; alerts "22:00, the day's summary"; shade shade_ten
adb shell date 010310582027.30 >/dev/null; sleep 20; adb shell date 010312052027.00 >/dev/null; sleep 60; alerts "Sunday 11:00, the week's summary"; shade shade_sunday

say "== lock"; adb shell date $DATE >/dev/null; adb shell locksettings set-pin 1234; t lockOn; openapp 5; shot lock_1; adb shell input text 1234; adb shell input keyevent 66; sleep 4; shot lock_2_after_pin
adb shell input keyevent HOME; sleep 3; openapp 3; shot lock_3_back_soon; adb shell input keyevent HOME; sleep 36; openapp 4; shot lock_4_back_later; adb shell input keyevent 4; sleep 2; shot lock_5_cancelled
adb shell input keyevent HOME; adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; shot lock_6_recents; adb shell input keyevent HOME
sms AX-HDFCBK-S 'Sent Rs.777.00\nFrom HDFC Bank A/C *5997\nTo ZEPTO\nOn 29/12/26\nRef 636300000301' 8; shade lock_7_shade; adb shell input keyevent 26; sleep 2; adb shell input keyevent 26; sleep 3; shot lock_8_lockscreen
adb shell locksettings clear --old 1234; t lockOff
for f in $O/*.png; do [ -s $f ] && convert $f -quality 75 ${f%.png}.webp 2>/dev/null && rm $f; done; ls $O
