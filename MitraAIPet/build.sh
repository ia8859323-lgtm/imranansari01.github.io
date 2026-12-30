#!/usr/bin/env bash
set -euo pipefail

PROJ_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK_DIR="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK_DIR/build-tools/35.0.0"
PLATFORM="$SDK_DIR/platforms/android-35/android.jar"
BUILD="$PROJ_DIR/build"
OUT_APK="$PROJ_DIR/MitraAIPet-v1.0.apk"
KEYSTORE="$HOME/.android/debug.keystore"

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled_res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$BUILD/apk"

echo "1. Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$PROJ_DIR/res" -o "$BUILD/compiled_res/res.zip"

echo "2. Linking resources & generating R.java..."
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$PROJ_DIR/AndroidManifest.xml" \
  -A "$PROJ_DIR/assets" \
  --java "$BUILD/gen" \
  -o "$BUILD/apk/unsigned.apk" \
  --auto-add-overlay \
  "$BUILD/compiled_res/res.zip"

echo "3. Compiling Java sources..."
javac -source 11 -target 11 \
  -classpath "$PLATFORM" \
  -d "$BUILD/classes" \
  "$BUILD/gen/com/imran/mitra/R.java" \
  "$PROJ_DIR/src/com/imran/mitra/MainActivity.java"

echo "4. Converting classes to classes.dex with d8..."
mapfile -t CLASS_FILES < <(find "$BUILD/classes" -name "*.class")
"$BT/d8" --min-api 26 --lib "$PLATFORM" --output "$BUILD/dex" "${CLASS_FILES[@]}"

echo "5. Adding classes.dex into APK..."
cp "$BUILD/apk/unsigned.apk" "$BUILD/apk/with_dex.apk"
(cd "$BUILD/dex" && zip -q "$BUILD/apk/with_dex.apk" classes.dex)

echo "6. Aligning APK..."
"$BT/zipalign" -f 4 "$BUILD/apk/with_dex.apk" "$BUILD/apk/aligned.apk"

echo "7. Signing APK (v1 + v2 + v3)..."
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$HOME/.android"
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android \
    -alias androiddebugkey -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/apk/aligned.apk"

echo "8. Verifying APK..."
"$BT/apksigner" verify --print-certs "$OUT_APK"
"$BT/aapt2" dump badging "$OUT_APK" | head -n 12
ls -lh "$OUT_APK"
