set -u; PK=com.febihub.blanket
adb shell wm size 720x1560; adb shell wm density 320
for tur in 1 2 3 4; do for s in eski yeni; do
  adb uninstall $PK > /dev/null 2>&1; adb uninstall $PK.test > /dev/null 2>&1
  adb install -r -t /tmp/$s.apk > /dev/null; adb install -r -t /tmp/$s-test.apk > /dev/null; adb logcat -c
  timeout 200 adb shell am instrument -w -e class $PK.OlcumTesti $PK.test/androidx.test.runner.AndroidJUnitRunner | grep -E "OK|Error|Exception" 
  echo "SONUC $tur $s $(adb logcat -d -s OLCUM:I | grep -o 'islemci=.*')"
done; done
