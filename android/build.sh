#!/bin/bash
set -e
cd "$(dirname "$0")"
BT=~/android-sdk/build-tools/android-14
AJ=~/android-sdk/platforms/android-34/android.jar
export JAVA_HOME=~/jdk17
export PATH="$JAVA_HOME/bin:$PATH"
OUT=Innocencer_v0.5.1_Android.apk
rm -rf classes dex app-unsigned.apk app-aligned.apk "$OUT" "$OUT.idsig"
mkdir -p classes dex
$JAVA_HOME/bin/javac -encoding UTF-8 -source 8 -target 8 -cp "$AJ" -d classes $(find src -name '*.java')
$BT/d8 --lib "$AJ" --output dex $(find classes -name '*.class')
$BT/aapt package -f -M AndroidManifest.xml -S res -I "$AJ" -F app-unsigned.apk
cp dex/classes.dex .
$BT/aapt add app-unsigned.apk classes.dex > /dev/null
rm classes.dex
$BT/zipalign -f -p 4 app-unsigned.apk app-aligned.apk
if [ ! -f debug.keystore ]; then
  $JAVA_HOME/bin/keytool -genkeypair -keystore debug.keystore -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Innocencer,O=Personal,C=JP"
fi
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out "$OUT" app-aligned.apk
$BT/apksigner verify --print-certs "$OUT" | head -3
$BT/aapt dump badging "$OUT" | head -5
ls -la "$OUT"
