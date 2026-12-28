#!/bin/sh
# Builds android/build/imprimer.apk without Gradle. Needs a JDK and the Android SDK.
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-30/android.jar"
KEY="${KEYSTORE:-$HOME/.android/imprimer.keystore}"

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen build/res.zip
javac -source 8 -target 8 -Xlint:-options -cp "$JAR" -d build/classes \
  $(find src build/gen -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 24 --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass android -keypass android \
  -alias imprimer -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Imprimer"
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --out build/imprimer.apk build/aligned.apk
echo "OK: $(pwd)/build/imprimer.apk"
