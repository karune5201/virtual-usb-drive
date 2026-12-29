#!/usr/bin/env bash
# 不依赖 Gradle：aapt2 compile/link → javac → d8 → zip → zipalign → apksigner
# 用法：./build-apk.sh
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
app="$here/app/src/main"
build="$here/build"
out="$here/out"

NATIVE_BT="${NATIVE_BT:-/usr/lib/android-sdk/build-tools/debian}"
JAVA_BT="${JAVA_BT:-/opt/andsdk/build-tools/35.0.0}"

# 这套 arm64 的 aapt2 (2.19) 读不了新版 platform jar（如 API 36）的 resources.arsc
# （报 Entry offset ... points outside the Type's boundaries），
# 所以优先使用 API 34 的 platform jar（实测可被该 aapt2 正常加载）。
ANDROID_JAR="${ANDROID_JAR:-}"
if [[ -z "$ANDROID_JAR" ]]; then
  for c in /root/dsh-apk/p34/android-34/android.jar \
           /opt/andsdk/platform29/android-10/android.jar \
           /opt/andsdk/platforms/android-36/android.jar; do
    [[ -f "$c" ]] && { ANDROID_JAR="$c"; break; }
  done
fi
AAPT2="${AAPT2:-$NATIVE_BT/aapt2}"
ZIPALIGN="${ZIPALIGN:-$NATIVE_BT/zipalign}"
D8="${D8:-$JAVA_BT/d8}"
APKSIGNER="${APKSIGNER:-$(command -v apksigner || echo /usr/bin/apksigner)}"

for f in "$ANDROID_JAR" "$AAPT2" "$ZIPALIGN" "$D8" "$APKSIGNER"; do
  [[ -e "$f" ]] || { echo "缺少构建工具：$f" >&2; exit 1; }
done
command -v keytool >/dev/null || { echo "缺少 keytool" >&2; exit 1; }

MIN_SDK=26
TARGET_SDK=28
VERSION_CODE=9
VERSION_NAME="1.7"
PKG="com.vud.standalone"

rm -rf "$build" && mkdir -p "$build/res" "$build/gen" "$build/classes" "$build/dex" "$build/stage" "$out"

echo "==> aapt2 compile"
"$AAPT2" compile --dir "$app/res" -o "$build/res/resources.zip"

MANIFEST="$build/AndroidManifest.xml"
sed "0,/^<manifest /s|^<manifest \(.*\)>\$|<manifest \\1 package=\"$PKG\">|" \
  "$app/AndroidManifest.xml" > "$MANIFEST"
grep -q "package=\"$PKG\"" "$MANIFEST" || { echo "无法向清单注入 package 属性" >&2; exit 1; }

echo "==> aapt2 link"
"$AAPT2" link \
  -o "$build/stage/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$MANIFEST" \
  -R "$build/res/resources.zip" \
  -A "$app/assets" \
  --java "$build/gen" \
  --auto-add-overlay \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME"

echo "==> javac"
javac -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options \
  -bootclasspath "$ANDROID_JAR" \
  -d "$build/classes" \
  $(find "$app/java" "$build/gen" -name '*.java')

echo "==> d8"
"$D8" --release --min-api "$MIN_SDK" --lib "$ANDROID_JAR" \
  --output "$build/dex" $(find "$build/classes" -name '*.class')

echo "==> package"
cp "$build/stage/base.apk" "$build/stage/app.apk"
cp "$build/dex/classes.dex" "$build/stage/classes.dex"
pushd "$build/stage" >/dev/null
zip -q -X -0 app.apk classes.dex
popd >/dev/null

echo "==> zipalign"
"$ZIPALIGN" -f -p 4 "$build/stage/app.apk" "$build/stage/app-aligned.apk"

echo "==> sign"
KS="$here/debug.keystore"
if [[ ! -f "$KS" ]]; then
  keytool -genkeypair -v \
    -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$APKSIGNER" sign \
  --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "$out/VirtualUsb.apk" \
  "$build/stage/app-aligned.apk"

echo "==> verify"
"$APKSIGNER" verify --print-certs "$out/VirtualUsb.apk" | head -5
rm -f "$out"/*.idsig
ls -lh "$out/VirtualUsb.apk"
echo "==> 完成：$out/VirtualUsb.apk"
