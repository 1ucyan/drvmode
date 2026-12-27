#!/bin/bash
# Builds and signs DrvMode-F7-<version>.apk without Gradle; the version is in AndroidManifest.xml.
# By default without the Android SDK too:
#   TOOLS: folder with jdk, jadx (its jar carries D8) and the unpacked Ubuntu packages aapt, zipalign, apksigner.
#   FRAMEWORK: Robolectric's android-all jar for Android 9 (classes and resources of the platform).
# With the SDK (GitHub Actions): BUILD_TOOLS=<sdk>/build-tools/<version>, FRAMEWORK=<sdk>/platforms/android-28/android.jar,
#   JAVA=<folder with java, javac, keytool>.
# The key: modebar.jks next to this script, password KS_PASS (modebar by default). Without one a new key is made,
#   and a phone or head unit then refuses to update an installed DrvMode F7 signed with the old one.
set -euo pipefail
cd "$(dirname "$0")"
APK=DrvMode-F7-$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml).apk
TOOLS=${TOOLS:-$HOME/.cache/haval/tools}
FRAMEWORK=${FRAMEWORK:-$HOME/.cache/haval/dl/android-all-9.jar}
OUT=${OUT:-$HOME/.cache/haval/build}

export KS_PASS=${KS_PASS:-modebar}
if [ -n "${BUILD_TOOLS:-}" ]; then
    JAVA=${JAVA:-$(dirname "$(command -v javac)")}
    SDK=$BUILD_TOOLS
    LIBS=""
    D8_JAR=$BUILD_TOOLS/lib/d8.jar
    SIGNER_JAR=$BUILD_TOOLS/lib/apksigner.jar
else
    JAVA=$TOOLS/jdk/bin
    SDK=$TOOLS/deb/usr/lib/android-sdk/build-tools/debian
    LIBS=$(find "$TOOLS/deb/usr/lib" -name '*.so*' -printf '%h\n' | sort -u | paste -sd:)
    D8_JAR=$(ls "$TOOLS"/jadx/lib/jadx-*-all.jar)
    SIGNER_JAR=$SDK/apksigner.jar
fi
sdk() { local tool=$1; shift; LD_LIBRARY_PATH=$LIBS "$SDK/$tool" "$@"; }

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes"
sdk aapt2 compile --dir res -o "$OUT/res.zip"
sdk aapt2 link -I "$FRAMEWORK" --manifest AndroidManifest.xml --java "$OUT/gen" \
    --min-sdk-version 28 --target-sdk-version 28 -o "$OUT/app.apk" "$OUT/res.zip"
"$JAVA/javac" -J-Xmx200m --release 8 -Xlint:all,-options,-classfile -cp "$FRAMEWORK" -d "$OUT/classes" \
    $(find src "$OUT/gen" -name '*.java')
if [ -n "${BEFORE_DEX:-}" ]; then eval "$BEFORE_DEX"; fi
"$JAVA/java" -Xmx300m -XX:+UseSerialGC -cp "$D8_JAR" com.android.tools.r8.D8 \
    --release --min-api 28 --lib "$FRAMEWORK" --output "$OUT" $(find "$OUT/classes" -name '*.class')
(cd "$OUT" && sdk aapt add app.apk classes.dex > /dev/null)
sdk zipalign -f -p 4 "$OUT/app.apk" "$OUT/aligned.apk"

# Updates install over the old version only when signed with the same key, so keep modebar.jks.
if [ ! -f modebar.jks ]; then
    "$JAVA/keytool" -genkeypair -keystore modebar.jks -storepass "$KS_PASS" -alias modebar \
        -keyalg RSA -keysize 2048 -validity 10000 -dname CN=ModeBar
fi
"$JAVA/java" -Xmx200m -jar "$SIGNER_JAR" sign --ks modebar.jks --ks-pass env:KS_PASS \
    --min-sdk-version 28 --out "$APK" "$OUT/aligned.apk"
rm -f "$APK.idsig"
"$JAVA/java" -Xmx200m -jar "$SIGNER_JAR" verify --min-sdk-version 28 "$APK"
ls -l "$APK"
