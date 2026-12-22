#!/bin/bash
# Downloads what test/run.sh needs into RT with Maven: Robolectric and JUnit to lib/, the android-all
# jars to sdk/. Run once; GitHub Actions runs it on each build.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
RT=${RT:-$HOME/.cache/haval/rt}
MVN=${MVN:-mvn}
mkdir -p "$RT/lib" "$RT/sdk"
"$MVN" -q -f "$HERE/pom.xml" dependency:copy-dependencies -DoutputDirectory="$RT/lib" -DincludeScope=runtime
for artifact in org.robolectric:android-all:14-robolectric-10818077 org.robolectric:android-all:9-robolectric-4913185-2; do
    "$MVN" -q -f "$HERE/pom.xml" dependency:copy -Dartifact=$artifact -DoutputDirectory="$RT/sdk"
done
"$MVN" -q -f "$HERE/pom.xml" dependency:copy -Dartifact=androidx.test:monitor:1.6.1:aar -DoutputDirectory="$RT"
(cd "$RT" && unzip -o -q monitor-1.6.1.aar classes.jar && mv classes.jar lib/monitor.jar && rm monitor-1.6.1.aar)
