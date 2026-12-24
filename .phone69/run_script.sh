#!/usr/bin/env bash
# Inside the virtual phone: copies the sample folder, installs the app, runs the chosen script, saves the crash log.
set -u
adb shell settings put global hide_error_dialogs 0 < /dev/null
adb shell settings put secure show_ime_with_hard_keyboard 0 < /dev/null
for t in 1 2 3 4 5 6 7 8 9 10; do
  adb shell mkdir -p /sdcard/Test69 < /dev/null 2> /dev/null && adb shell ls /sdcard < /dev/null 2>/dev/null | grep -q Test69 && break
  sleep 12
done
tar cf /tmp/test69.tar -C samples Test69
adb push /tmp/test69.tar /data/local/tmp/ < /dev/null | tail -1
adb shell "cd /sdcard && tar xf /data/local/tmp/test69.tar --no-same-owner 2>&1 | tail -3; rm -f /data/local/tmp/test69.tar; mkdir -p Test69/Empty; find Test69 -type f | wc -l; ls Test69" < /dev/null
adb shell "content call --method scan_volume --uri content://media --arg external_primary" < /dev/null > /dev/null 2>&1
python3 -c "import uiautomator2 as u; d=u.connect(); print(d.info.get('displayWidth'))" < /dev/null
AAPT=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)aapt
apk=$(ls apks/*.apk | head -1)
pkg=$("$AAPT" dump badging "$apk" 2>/dev/null | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
out="$PWD/out69"; mkdir -p "$out/crawl"
echo "$apk $pkg" | tee "$out/app.txt"
[ -z "$apk" ] && { echo "no app found, wrong name?"; exit 1; }
adb install -r -g "$apk" 2>&1 | tee "$out/install.txt"
adb shell appops set "$pkg" MANAGE_EXTERNAL_STORAGE allow < /dev/null
adb shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow < /dev/null
adb shell appops set "$pkg" REQUEST_INSTALL_PACKAGES allow < /dev/null
adb logcat -G 8M < /dev/null; adb logcat -c < /dev/null
python3 ".phone69/$SCRIPT.py" "$out/crawl" "$pkg" "${MINUTES:-50}" < /dev/null > "$out/script_log.txt" 2>&1
tail -5 "$out/script_log.txt"
timeout 90 adb logcat -d -t 60000 > /tmp/logcat.txt 2>&1
grep -n -A40 "FATAL EXCEPTION\|ANR in $pkg" /tmp/logcat.txt > "$out/crashes.txt" 2>/dev/null || echo "no crashes" > "$out/crashes.txt"
grep -i "mod69\|$pkg" /tmp/logcat.txt | tail -c 1500000 > "$out/logcat_app.txt" 2>/dev/null
exit 0
