#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [ -z "${ANDROID_JAR:-}" ]; then
  for j in "$HOME/sdk/android-34.jar" "/opt/aplat/android-34.jar" "$HOME/sdk/android-33.jar"; do
    if [ -f "$j" ]; then ANDROID_JAR="$j"; break; fi
  done
  : "${ANDROID_JAR:=$HOME/sdk/android-33.jar}"
fi
D8_JAR="${D8_JAR:-$HOME/tools/r8.jar}"
KEYSTORE="${KEYSTORE:-}"
KS_ALIAS="${KS_ALIAS:-keyflow}"
KS_PASS="${KS_PASS:-}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
OUT="${OUT:-build}"

if [ -n "$JAVA_HOME" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
  export PATH
fi

for bin in aapt2 zipalign apksigner javac python3; do
  command -v "$bin" >/dev/null 2>&1 || { echo "missing: $bin"; exit 1; }
done
[ -f "$ANDROID_JAR" ] || { echo "ANDROID_JAR not found: $ANDROID_JAR"; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT/classes"

aapt2 compile --dir res -o "$OUT/res.zip"
aapt2 link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 \
  "$OUT/res.zip"

find src -name '*.java' > "$OUT/sources.txt"
LIBS=""
for jar in libs/*.jar; do
  [ -f "$jar" ] || continue
  if [ -z "$LIBS" ]; then LIBS="$jar"; else LIBS="$LIBS:$jar"; fi
done
javac -nowarn -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -classpath "$ANDROID_JAR${LIBS:+:$LIBS}" \
  -d "$OUT/classes" @"$OUT/sources.txt"

if command -v d8 >/dev/null 2>&1; then
  d8 --min-api 26 --lib "$ANDROID_JAR" --output "$OUT" \
    $(find "$OUT/classes" -name '*.class') libs/*.jar
else
  [ -f "$D8_JAR" ] || { echo "d8 not found and D8_JAR missing"; exit 1; }
  java -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$ANDROID_JAR" \
    --output "$OUT" $(find "$OUT/classes" -name '*.class') libs/*.jar
fi

python3 tools/inject_dex.py "$OUT/unsigned.apk" "$OUT/classes.dex" "$OUT/withdex.apk"
zipalign -f 4 "$OUT/withdex.apk" "$OUT/aligned.apk"

if [ -n "$KEYSTORE" ]; then
  [ -n "$KS_PASS" ] || { echo "KS_PASS is required when KEYSTORE is set"; exit 1; }
  apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" \
    --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
    --out "$OUT/keyflow.apk" "$OUT/aligned.apk"
  apksigner verify "$OUT/keyflow.apk"
  echo "OK: $OUT/keyflow.apk"
else
  cp "$OUT/aligned.apk" "$OUT/keyflow-unsigned.apk"
  echo "OK (unsigned): $OUT/keyflow-unsigned.apk"
fi
