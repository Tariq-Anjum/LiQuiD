#!/usr/bin/env bash
# Offline SDK-only build. The signing key lives outside the disposable build directory.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
[ -f local.env ] && . ./local.env # Your own JAVA_HOME and ANDROID_HOME, if they are not set already.
export JAVA_HOME="${JAVA_HOME:?set JAVA_HOME to a JDK 17 or newer}" PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
bash test.sh
WORK=$(mktemp -d "$PWD/build/package.XXXXXX")
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/classes" "$WORK/dex"
"$BT/aapt2" compile --dir res -o "$WORK/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java "$WORK/gen" -o "$WORK/base.apk" "$WORK/res.zip"
javac --release 11 -classpath "$JAR" -d "$WORK/classes" "$WORK/gen/local/foyer/R.java" src/local/foyer/*.java
jar cf "$WORK/classes.jar" -C "$WORK/classes" .
"$BT/d8" --release --min-api 28 --lib "$JAR" --output "$WORK/dex" "$WORK/classes.jar"
jar uf "$WORK/base.apk" -C "$WORK/dex" classes.dex
mkdir -p "$WORK/assets"
cp NOTICE.md "$WORK/assets/NOTICE.md"
jar uf "$WORK/base.apk" -C "$WORK" assets
"$BT/zipalign" -f 4 "$WORK/base.apk" "$WORK/aligned.apk"
if [ ! -f release.keystore ]; then
  keytool -genkeypair -keystore release.keystore -storepass android -keypass android -alias foyer \
    -keyalg RSA -validity 3650 -dname CN=Foyer >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks release.keystore --ks-pass pass:android --out "$WORK/LiQuiD.apk" "$WORK/aligned.apk"
"$BT/apksigner" verify "$WORK/LiQuiD.apk"
"$BT/aapt2" dump permissions "$WORK/LiQuiD.apk"
mkdir -p dist
mv "$WORK/LiQuiD.apk" dist/LiQuiD.apk
chmod 644 dist/LiQuiD.apk
(cd dist && sha256sum LiQuiD.apk > SHA256SUMS)
printf 'Built dist/LiQuiD.apk (%s bytes)\n' "$(stat -c %s dist/LiQuiD.apk)"
