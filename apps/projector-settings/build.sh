#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/homebrew/share/android-commandlinetools}"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-33/android.jar"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$BT:$PATH"

BUILD="$DIR/build"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/dex" "$BUILD/res_flat"

echo "[1/5] Compiling resources with aapt2..."
aapt2 compile --dir "$DIR/res" -o "$BUILD/res_flat/res.zip"

echo "[2/5] Linking resources & generating R.java..."
aapt2 link \
  -I "$PLATFORM" \
  --manifest "$DIR/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  -o "$BUILD/unsigned-unaligned.apk" \
  "$BUILD/res_flat/res.zip"

echo "[3/5] Compiling Java sources..."
find "$DIR/src" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
javac --release 11 \
  -classpath "$PLATFORM" \
  -d "$BUILD/obj" \
  @"$BUILD/sources.txt"

echo "[4/5] Dexing bytecode with d8..."
find "$BUILD/obj" -name "*.class" > "$BUILD/classes.txt"
d8 --min-api 28 --lib "$PLATFORM" --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "[5/5] Packaging, aligning, and signing APK..."
(cd "$BUILD/dex" && zip -q "$BUILD/unsigned-unaligned.apk" classes.dex)
zipalign -f -p 4 "$BUILD/unsigned-unaligned.apk" "$BUILD/unsigned.apk"

KEYSTORE="$DIR/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -alias haqu -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=HaquSettings, OU=Local, O=Local, L=Local, ST=Local, C=CN" >/dev/null 2>&1
fi

apksigner sign \
  --ks "$KEYSTORE" \
  --ks-key-alias haqu \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$BUILD/projector-settings.apk" \
  "$BUILD/unsigned.apk"

echo "Built APK: $BUILD/projector-settings.apk ($(ls -lh "$BUILD/projector-settings.apk" | awk '{print $5}'))"
