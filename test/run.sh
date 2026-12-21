#!/bin/bash
# Runs one JUnit class under Robolectric with a small heap; the kernel kills this JVM first if memory runs out.
cd ~/.cache/haval/rt; . ../env.sh; echo 1000 > /proc/self/oom_score_adj
O=""; for p in java.lang java.util java.io java.net java.nio java.text java.lang.reflect sun.nio.ch jdk.internal.access; do O="$O --add-opens=java.base/$p=ALL-UNNAMED"; done
exec java -Xmx${HEAP:-330m} -XX:+UseSerialGC -XX:TieredStopAtLevel=1 $O -Djava.io.tmpdir=$PWD/tmp -XX:-UsePerfData -XX:+ExitOnOutOfMemoryError -Drobolectric.offline=true -Drobolectric.dependency.dir=$PWD/sdk -Drobolectric.usePreinstrumentedJars=false -Dshots=$PWD/shots -cp "$HV/build/classes:out:cfg:$(ls lib/*.jar | paste -sd:):sdk/android-all-14-robolectric-10818077.jar" org.junit.runner.JUnitCore "$@"
