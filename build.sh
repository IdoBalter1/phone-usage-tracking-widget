#!/bin/bash
# Builds and signs daylens.apk. Needs the Android SDK (platform 36, build tools 35.0.0) and a JDK.
# The signing key (daylens.keystore) and its password (keystore.pass) are not in git. Put your own copies here:
# an update must be signed with the same key. With no key, this script makes a new one from the password.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/android-sdk}; BT=$SDK/build-tools/35.0.0; JAR=$SDK/platforms/android-36/android.jar
[ -f keystore.pass ] || { echo "Put the signing password in keystore.pass first." >&2; exit 1; }
rm -rf build && mkdir -p build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -I "$JAR" --manifest AndroidManifest.xml --java build/gen --auto-add-overlay -o build/base.apk build/res.zip
javac -nowarn -proc:none -source 17 -target 17 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java')
$BT/d8 --release --min-api 34 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -qj ../base.apk classes.dex)
$BT/zipalign -f 4 build/base.apk build/aligned.apk
[ -f daylens.keystore ] || keytool -genkeypair -keystore daylens.keystore -storepass:file keystore.pass \
    -alias daylens -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Daylens"
$BT/apksigner sign --ks daylens.keystore --ks-pass file:keystore.pass --out daylens.apk build/aligned.apk
$BT/apksigner verify --verbose daylens.apk | head -4
