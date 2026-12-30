#!/usr/bin/env bash
# Uçtan uca testi emülatörde çalıştırır; ekran görüntülerini ve günlüğü kayit/ klasörüne toplar.
set -u; mkdir -p kayit; PK=com.febihub.blanket
# Önce yayınlanan (küçültülmüş) sürüm: açılıyor mu, oda kurup ortak sunucuya bağlanıyor mu?
adb install -r app/build/outputs/apk/release/app-release.apk
for i in CAMERA RECORD_AUDIO POST_NOTIFICATIONS; do adb shell pm grant $PK android.permission.$i 2>/dev/null; done
adb shell settings put global animator_duration_scale 0 # ekran okuyucu, sürekli hareket varken bekler
adb logcat -c; adb shell am start -W -n $PK/.AnaEkran; YAYIN=1
ara() { adb shell uiautomator dump /sdcard/e.xml 2>&1 | grep -i error; adb shell cat /sdcard/e.xml | tr '>' '\n' | grep -m1 "$1"; }
for i in $(seq 20); do
  B=$(ara 'text="Oda aç"' | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' '); set -- $B
  [ $# = 4 ] && adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 3
  if ara 'Uçtan uca' > /dev/null; then YAYIN=0; break; fi
done
adb exec-out screencap -p > kayit/yayin-surumu.png; adb logcat -d | grep -E "BLANKET|AndroidRuntime: (FATAL|java|.*at )|E AndroidRuntime|F libc|F DEBUG" | tail -60
[ $YAYIN = 0 ] && echo "yayın sürümü: tamam" || { echo "OLMADI: yayın sürümü"; adb shell uiautomator dump /sdcard/e.xml; adb shell cat /sdcard/e.xml | grep -oE '(text|content-desc)="[^"]+"' | head -40; adb shell dumpsys window | grep -E "mCurrentFocus"; exit 1; }
adb uninstall $PK; adb shell settings put global animator_duration_scale 1
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell wm size 720x1560; adb shell wm density 320; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put secure show_ime_with_hard_keyboard 1
adb logcat -G 8M; adb logcat -c
timeout 900 adb shell am instrument -w $PK.test/androidx.test.runner.AndroidJUnitRunner | tee kayit/sonuc.txt
adb logcat -d -v time > kayit/log-tam.txt
grep -E "BLANKET|AndroidRuntime|DEBUG|FATAL" kayit/log-tam.txt | tail -400 > kayit/log.txt
adb pull /sdcard/Android/data/$PK/files/kayit kayit/ekran || true
grep -E "boyu|tam boy|dokunuş|kamera hızı" kayit/log.txt; cat kayit/ekran/olcum.txt
if grep -q "^OK (" kayit/sonuc.txt; then exit 0; fi
tail -150 kayit/log.txt; exit 1
