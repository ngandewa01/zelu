#!/bin/bash
# Runs on the emulator: phone set to 360 dp wide (1080 px at density 480), clock at the mock's "today" (Sun 20 Dec 2026,
# 1:10 PM India time), then the screenshot test, then copies the pictures out. Made-up data only.
set -x
mkdir -p qa/out
adb root; sleep 4; adb wait-for-device
adb shell wm size 1080x2400
adb shell wm density 480
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
sleep 3
adb shell wm size; adb shell wm density
adb shell settings put global auto_time 0
adb shell setprop persist.sys.timezone Asia/Kolkata
adb shell date 122013102026.00
adb shell date
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.koolicream.zelu.HomeShots com.koolicream.zelu.debug.test/androidx.test.runner.AndroidJUnitRunner | tee qa/out/instrument.txt
adb pull /sdcard/Android/data/com.koolicream.zelu.debug/files/shots qa/out/ || true
adb exec-out screencap -p > qa/out/last.png
adb logcat -d -t 400 '*:E' > qa/out/errors.txt || true
ls -la qa/out qa/out/shots
exit 0
