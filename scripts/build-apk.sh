#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
SDK="${ANDROID_HOME:-}"
if [[ -z "$SDK" ]]; then
  for candidate in /workspace/yijian-manual-build/sdk /opt/android-sdk /usr/lib/android-sdk /workspace/idroid-fix-work/sdk; do
    if [[ -d "$candidate/platforms" ]] && find "$candidate/platforms" -name android.jar -print -quit | grep -q .; then
      SDK="$candidate"
      break
    fi
  done
fi
[[ -n "$SDK" ]] || { echo "Set ANDROID_HOME to an installed Android SDK." >&2; exit 2; }
PLATFORM="${ANDROID_PLATFORM:-}"
if [[ -z "$PLATFORM" ]]; then
  if [[ -f "$SDK/platforms/android-34/android.jar" ]]; then
    PLATFORM="android-34"
  else
    PLATFORM="$(find "$SDK/platforms" -mindepth 2 -maxdepth 2 -name android.jar -printf '%h\n' | xargs -r -n1 basename | sort -V | tail -1)"
  fi
fi
JAR="$SDK/platforms/$PLATFORM/android.jar"
[[ -f "$JAR" ]] || { echo "Missing platform: $JAR" >&2; exit 2; }
BT="${ANDROID_BUILD_TOOLS:-}"
if [[ -z "$BT" || ! -d "$BT" ]]; then
  if [[ -d "$SDK/build-tools" ]]; then
    BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -1)"
  fi
fi
if [[ -z "$BT" || ! -d "$BT" ]]; then
  BT="/workspace/idroid-fix-work/sdk/build-tools/android-37.0"
fi
AAPT2="${ANDROID_AAPT2:-$BT/aapt2}"
D8="${ANDROID_D8:-$BT/d8}"
ZIPALIGN="${ANDROID_ZIPALIGN:-$BT/zipalign}"
APKSIGNER="${ANDROID_APKSIGNER:-$BT/apksigner}"
if [[ "$(uname -m)" == "aarch64" ]]; then
  [[ -x /usr/bin/aapt2 ]] && AAPT2="${ANDROID_AAPT2:-/usr/bin/aapt2}"
  [[ -x /usr/bin/zipalign ]] && ZIPALIGN="${ANDROID_ZIPALIGN:-/usr/bin/zipalign}"
fi
for tool in "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER"; do
  [[ -x "$tool" ]] || { echo "Missing build tool: $tool" >&2; exit 2; }
done
OUT="$ROOT/build/manual"
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen"
"$AAPT2" compile --dir app/src/main/res -o "$OUT/resources.zip"
"$AAPT2" link --debug-mode --auto-add-overlay -o "$OUT/base.apk" -I "$JAR" \
  --manifest app/src/main/AndroidManifest.xml -R "$OUT/resources.zip" \
  --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 3 --version-name 1.0.2
CP="$JAR"
while IFS= read -r jar; do CP="$CP:$jar"; done < <(find app/libs/runtime -name '*.jar' -type f | sort)
mapfile -t SOURCES < <(find app/src/main/java "$OUT/gen" -name '*.java' -type f | sort)
javac --release 17 -encoding UTF-8 -cp "$CP" -d "$OUT/classes" "${SOURCES[@]}"
find "$OUT/classes" -name '*.class' -type f | sort > "$OUT/dex-args.txt"
while IFS= read -r jar; do printf '%s\n' "$jar" >> "$OUT/dex-args.txt"; done < <(find app/libs/runtime -name '*.jar' -type f | sort)
"$D8" --lib "$JAR" --min-api 26 --output "$OUT/dex" "@$OUT/dex-args.txt"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex)
"$ZIPALIGN" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEYSTORE="$ROOT/build/software-background-debug.keystore"
if [[ ! -f "$KEYSTORE" ]]; then
  mkdir -p "$ROOT/build"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -alias software-background \
    -keypass android -dname "CN=Software Background Local Build" -keyalg RSA -keysize 2048 -validity 10000 -noprompt >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias software-background --out "$ROOT/build/软件后台.apk" "$OUT/aligned.apk"
"$APKSIGNER" verify --verbose "$ROOT/build/软件后台.apk"
echo "APK: $ROOT/build/软件后台.apk"
