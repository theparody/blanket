#!/usr/bin/env bash
# Uçtan uca testi emülatörde çalıştırır; ekran görüntülerini ve günlüğü kayit/ klasörüne toplar.
set -u; mkdir -p kayit; PK=com.febihub.blanket
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell wm size 720x1560; adb shell wm density 320; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -G 8M; adb logcat -c
timeout 900 adb shell am instrument -w $PK.test/androidx.test.runner.AndroidJUnitRunner | tee kayit/sonuc.txt
adb logcat -d -v time > kayit/log-tam.txt
grep -E "BLANKET|AndroidRuntime|DEBUG|FATAL" kayit/log-tam.txt | tail -400 > kayit/log.txt
adb pull /sdcard/Android/data/$PK/files/kayit kayit/ekran || true
if grep -q "^OK (" kayit/sonuc.txt; then exit 0; fi
tail -150 kayit/log.txt; exit 1
