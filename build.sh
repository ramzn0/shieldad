#!/usr/bin/env bash
# Builds ShieldAd APK using only Android SDK tools (no Gradle required).
set -euo pipefail
cd "$(dirname "$0")"

SDK=${ANDROID_HOME:-/opt/android-sdk}
BT=$SDK/build-tools/35.0.0
JAR=$SDK/platforms/android-34/android.jar

rm -rf build && mkdir -p build/gen build/classes build/res

"$BT/aapt2" compile --dir res -o build/res/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 21 --target-sdk-version 34 \
  --version-code 1 --version-name 1.0 \
  -A assets --java build/gen -o build/unsigned.apk build/res/res.zip

javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" \
  -d build/classes $(find src build/gen -name '*.java') 2>&1 | grep -v "warning" || true
test -f build/classes/com/shieldad/app/MainActivity.class

"$BT/d8" --min-api 21 --lib "$JAR" --output build $(find build/classes -name '*.class')
(cd build && zip -q unsigned.apk classes.dex)

"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

if [ ! -f release.keystore ]; then
  keytool -genkeypair -keystore release.keystore -storepass shieldad -keypass shieldad \
    -alias shieldad -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=ShieldAd" >/dev/null 2>&1
  KEY_ALIAS=shieldad
  KEY_PASS=shieldad
else
  KEY_ALIAS=kalkan
  KEY_PASS=reklamkalkani
fi
"$BT/apksigner" sign --ks release.keystore --ks-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" --out ShieldAd.apk build/aligned.apk
"$BT/apksigner" verify ShieldAd.apk && echo "OK: $(pwd)/ShieldAd.apk"
