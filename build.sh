#!/usr/bin/env bash
# Builds FreeMyTVPhone.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs a JDK (17+) and the Android SDK (build-tools 34+, platform android-34). GitHub Actions runs this same script:
# nothing is ever built on the phone.
#   ./build.sh             desktop build (creates a local keystore once, or signs with FREEMYTV_PHONE_KEYSTORE)
set -euo pipefail
cd "$(dirname "$0")"

# --- Tools
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" /opt/homebrew/share/android-commandlinetools \
           /usr/local/share/android-commandlinetools /usr/lib/android-sdk; do
    if [ -d "$d/build-tools" ]; then SDK="$d"; break; fi
  done
fi
[ -n "$SDK" ] && [ -d "$SDK/build-tools" ] || { echo "Android SDK not found. Install it and set ANDROID_HOME."; exit 1; }
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
AJ="$(ls -d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)"
[ -f "${AJ:-}" ] || { echo "Android platform not found. Run: sdkmanager \"platforms;android-34\""; exit 1; }
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
KEYTOOL="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
command -v "$JAVAC" >/dev/null 2>&1 || { echo "JDK not found. Install JDK 17 and set JAVA_HOME."; exit 1; }

# --- Build
rm -rf out
mkdir -p out/res out/classes out/gen
"$BT/aapt2" compile --dir app/res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I "$AJ" --manifest app/AndroidManifest.xml --java out/gen -A app/assets out/res.zip

CPSEP=:; BAT=; case "$(uname -s 2>/dev/null)" in MINGW*|MSYS*|CYGWIN*) CPSEP=";"; BAT=.bat ;; esac
"$JAVAC" -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$AJ$CPSEP$BT/core-lambda-stubs.jar" -classpath "$AJ" \
  -encoding UTF-8 -d out/classes $(find app/src out/gen -name '*.java')

d8() {
  if [ -n "$BAT" ]; then "${JAVA_HOME:+$JAVA_HOME/bin/}java" -Xmx512M -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 "$@"
  else "$BT/d8" "$@"; fi
}
apksigner() {
  if [ -n "$BAT" ]; then "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$BT/lib/apksigner.jar" "$@"
  else "$BT/apksigner" "$@"; fi
}
d8 --release --min-api 26 --lib "$AJ" --output out $(find out/classes -name '*.class')
if command -v zip >/dev/null; then (cd out && zip -qj base.apk classes.dex)
else "${JAVA_HOME:+$JAVA_HOME/bin/}jar" -u -M -f out/base.apk -C out classes.dex; fi
"$BT/zipalign" -f -p 4 out/base.apk out/aligned.apk

# --- Sign (the phone installs over the old app only with the same key, so CI keeps the project key in its secrets).
if [ -n "${FREEMYTV_PHONE_KEYSTORE:-}" ]; then
  [ -n "${FREEMYTV_PHONE_KEYSTORE_PASS:-}" ] || { echo "FREEMYTV_PHONE_KEYSTORE_PASS is empty"; exit 1; }
  apksigner sign --ks "$FREEMYTV_PHONE_KEYSTORE" --ks-pass env:FREEMYTV_PHONE_KEYSTORE_PASS \
    --key-pass env:FREEMYTV_PHONE_KEYSTORE_PASS --out FreeMyTVPhone.apk out/aligned.apk
else
  if [ ! -f freemytv-phone.keystore ]; then
    "$KEYTOOL" -genkeypair -keystore freemytv-phone.keystore -alias freemytvphone -keyalg RSA -keysize 2048 -validity 20000 \
      -storepass freemytvphone -keypass freemytvphone -dname "CN=Free My TV Phone" >/dev/null 2>&1
  fi
  apksigner sign --ks freemytv-phone.keystore --ks-pass pass:freemytvphone --key-pass pass:freemytvphone \
    --out FreeMyTVPhone.apk out/aligned.apk
fi
echo "Built FreeMyTVPhone.apk ($(du -h FreeMyTVPhone.apk | cut -f1))"
