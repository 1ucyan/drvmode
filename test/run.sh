#!/bin/bash
# Compiles the tests in this folder and runs JUnit classes under Robolectric, each in its own small JVM.
#   test/run.sh                  all classes but the pictures (…ShotTest, ScreensTest)
#   test/run.sh NavTest ShotTest the classes named
# build.sh must have run first: the tests use its classes and resources (OUT).
# RT: folder with lib/*.jar (Robolectric 4.11.1, JUnit 4.13.2, androidx.test monitor) and sdk/ (android-all
# jars of Robolectric); test/fetch.sh fills it. ShotTest also draws the head unit's own status bar icons,
# which are not in the repository; it saves pictures to $RT/shots.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(dirname "$HERE")
RT=${RT:-$HOME/.cache/haval/rt}
OUT=${OUT:-$HOME/.cache/haval/build}
TOOLS=${TOOLS:-$HOME/.cache/haval/tools}
JAVA=${JAVA:-$TOOLS/jdk/bin}
mkdir -p "$RT/out" "$RT/tmp" "$RT/shots" "$RT/cfg/com/android/tools"
cat > "$RT/cfg/com/android/tools/test_config.properties" <<CFG
android_resource_apk=$OUT/app.apk
android_merged_manifest=$REPO/AndroidManifest.xml
android_custom_package=com.haval.modebar
CFG
CP="$OUT/classes:$RT/out:$RT/cfg:$(ls "$RT"/lib/*.jar | paste -sd:):$RT/sdk/android-all-14-robolectric-10818077.jar"
"$JAVA/javac" -J-Xmx250m -nowarn -cp "$CP" -d "$RT/out" "$HERE"/com/haval/modebar/*.java

O=""
for p in java.lang java.util java.io java.net java.nio java.text java.lang.reflect sun.nio.ch jdk.internal.access; do
    O="$O --add-opens=java.base/$p=ALL-UNNAMED"
done
classes=("$@")
if [ ${#classes[@]} -eq 0 ]; then classes=(UpdateTest V22Test V27Test V29Test V210Test V211Test V217Test SteerTest FloatTest RadioTest HomeTest WiperTest OrderTest ModeBarTest NavTest WheelTest PermissionTest WideTest DebugTest V227Test V228Test V229Test V230Test FromOlderTest); fi
failed=0
cd "$RT"
for c in "${classes[@]}"; do
    # On a small machine the kernel kills this JVM first if memory runs out.
    (echo 1000 > /proc/self/oom_score_adj; exec "$JAVA/java" -Xmx${HEAP:-330m} -XX:+UseSerialGC \
        -XX:TieredStopAtLevel=1 $O -Djava.io.tmpdir="$RT/tmp" -XX:-UsePerfData -XX:+ExitOnOutOfMemoryError \
        -Drobolectric.offline=true -Drobolectric.dependency.dir="$RT/sdk" \
        -Drobolectric.usePreinstrumentedJars=false -Dshots="$RT/shots" \
        -cp "$CP" org.junit.runner.JUnitCore "com.haval.modebar.$c") || failed=1
    rm -f "$RT"/tmp/key?*
done
exit $failed
