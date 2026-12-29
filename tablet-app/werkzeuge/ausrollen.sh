#!/bin/sh
# Baut und testet die App und legt sie als neue Version auf dem ESP32 ab. Das Tablet bietet sie dann an.
# Vorher versionCode und versionName in app/build.gradle erhöhen.
# Aufruf: werkzeuge/ausrollen.sh [Adresse des ESP32]
set -eu
cd "$(dirname "$0")/.."
ziel="http://${1:-ruder-sensor.local}"
./gradlew -q testDebugUnitTest assembleDebug
apk=app/build/outputs/apk/debug/app-debug.apk
nummer=$(sed -n 's/.*versionCode \([0-9]*\).*/\1/p' app/build.gradle)
name=$(sed -n "s/.*versionName '\(.*\)'.*/\1/p" app/build.gradle)
alt=$(curl -s -m 10 "$ziel/app.txt" | cut -d'|' -f3)
case "$alt" in *[!0-9]*|'') alt=0 ;; esac
[ "$nummer" -gt "$alt" ] || { echo "Version $nummer liegt dort schon (Stand $alt). Bitte versionCode erhöhen." >&2; exit 1; }
stand="mobil-1|io.github.laurenciusmd.ruderapp|$nummer|$name|$(wc -c < $apk | tr -d ' ')|$(shasum -a 256 $apk | cut -d' ' -f1)"
passwort=$(sed -n 's/.*VERWALTER_PASSWORT "\(.*\)".*/\1/p' ../esp-sensor/src/geheim.h)
# Das Passwort geht über die Standardeingabe, damit es nicht in der Prozessliste steht.
printf 'user = "admin:%s"\n' "$passwort" | curl -sS --fail-with-body -m 120 -K - -F "stand=$stand" -F "f=@$apk" "$ziel/app"
echo "Version $name ($nummer) liegt bereit."
