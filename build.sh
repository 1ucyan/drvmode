#!/bin/bash
# Builds and signs DrvMode-F7.apk without Gradle or the Android SDK.
# TOOLS: folder with jdk, jadx (its jar carries D8) and the unpacked Ubuntu packages aapt, zipalign, apksigner.
# FRAMEWORK: Robolectric's android-all jar for Android 9 (classes and resources of the platform).
set -euo pipefail
cd "$(dirname "$0")"
TOOLS=${TOOLS:-$HOME/.cache/haval/tools}
FRAMEWORK=${FRAMEWORK:-$HOME/.cache/haval/dl/android-all-9.jar}
OUT=${OUT:-$HOME/.cache/haval/build}

JAVA=$TOOLS/jdk/bin
SDK=$TOOLS/deb/usr/lib/android-sdk/build-tools/debian
LIBS=$(find "$TOOLS/deb/usr/lib" -name '*.so*' -printf '%h\n' | sort -u | paste -sd:)
sdk() { local tool=$1; shift; LD_LIBRARY_PATH=$LIBS "$SDK/$tool" "$@"; }

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes"
sdk aapt2 compile --dir res -o "$OUT/res.zip"
sdk aapt2 link -I "$FRAMEWORK" --manifest AndroidManifest.xml --java "$OUT/gen" \
    --min-sdk-version 28 --target-sdk-version 28 -o "$OUT/app.apk" "$OUT/res.zip"
"$JAVA/javac" -J-Xmx200m --release 8 -Xlint:all,-options,-classfile -cp "$FRAMEWORK" -d "$OUT/classes" \
    $(find src "$OUT/gen" -name '*.java')
if [ -n "${BEFORE_DEX:-}" ]; then eval "$BEFORE_DEX"; fi
"$JAVA/java" -Xmx300m -XX:+UseSerialGC -cp "$TOOLS"/jadx/lib/jadx-*-all.jar com.android.tools.r8.D8 \
    --release --min-api 28 --lib "$FRAMEWORK" --output "$OUT" $(find "$OUT/classes" -name '*.class')
(cd "$OUT" && sdk aapt add app.apk classes.dex > /dev/null)
sdk zipalign -f -p 4 "$OUT/app.apk" "$OUT/aligned.apk"

# Updates install over the old version only when signed with the same key, so keep modebar.jks.
if [ ! -f modebar.jks ]; then
    "$JAVA/keytool" -genkeypair -keystore modebar.jks -storepass modebar -alias modebar \
        -keyalg RSA -keysize 2048 -validity 10000 -dname CN=ModeBar
fi
"$JAVA/java" -Xmx200m -jar "$SDK/apksigner.jar" sign --ks modebar.jks --ks-pass pass:modebar \
    --min-sdk-version 28 --out DrvMode-F7.apk "$OUT/aligned.apk"
rm -f DrvMode-F7.apk.idsig
"$JAVA/java" -Xmx200m -jar "$SDK/apksigner.jar" verify --min-sdk-version 28 DrvMode-F7.apk
ls -l DrvMode-F7.apk
