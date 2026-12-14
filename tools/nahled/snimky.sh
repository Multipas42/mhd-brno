#!/usr/bin/env bash
# Spouští se v emulátoru (GitHub Actions): nainstaluje APK a nafotí obrazovky do snimky/.
set -x
APK=$1; OUT=snimky; mkdir -p $OUT
adb shell settings put global auto_time_zone 0
adb shell service call alarm 3 s16 Europe/Prague || true
adb shell setprop persist.sys.timezone Europe/Prague || true
adb shell settings put system screen_off_timeout 1800000
adb shell settings put global hide_error_dialogs 1 || true
sleep 15
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb install -r -g "$APK"
PKG=cz.mhdbrno.app
shot() { # název, čekání, extra argumenty...
  local nazev=$1 cekej=$2; shift 2
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity "$@"
  sleep $cekej
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
  sleep 1
  adb exec-out screencap -p > $OUT/$nazev.png
}
# první spuštění: stáhne jízdní řád
shot uvod 30 --es lat 49.1985 --es lon 16.6075
shot 1-zastavky 15 --es lat 49.1985 --es lon 16.6075
shot 2-cislenik 15 --es zastavka "Česká" --es lat 49.1985 --es lon 16.6075
shot 3-prijezdy 45 --es zastavka "Česká" --es linky "12,4" --es lat 49.1985 --es lon 16.6075
shot 4-prijezdy-bus 45 --es zastavka 'Hlavní\ nádraží' --es linky "44"
shot 5-jizda 60 --es zastavka "Česká" --es linky "12" --es jizda_cil 5
shot 6-prestup 60 --es zastavka "Česká" --es linky "12" --es jizda_cil 3 --es prestup auto
shot 7-do-prace 50 --es lat 49.1985 --es lon 16.6075 --es cesta 'Česká\;12\;Hlavní\ nádraží\;1\;Mendlovo\ náměstí'
shot 8-mapa 50 --es lat 49.1985 --es lon 16.6075 --es mapa 1 --es cesta 'Česká\;12\;Hlavní\ nádraží\;1\;Mendlovo\ náměstí'
rm -f $OUT/uvod.png
adb logcat -d -s AndroidRuntime:E System.err:W | tail -80 > $OUT/log.txt || true
ls -la $OUT
