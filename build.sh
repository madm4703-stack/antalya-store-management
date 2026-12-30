#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${JAVA_HOME:-}" ]]; then JAVAC="$JAVA_HOME/bin/javac"; JAR="$JAVA_HOME/bin/jar"; else JAVAC=javac; JAR=jar; fi
mkdir -p build/classes dist
"$JAVAC" --release 21 -encoding UTF-8 -cp 'lib/*' -d build/classes src/main/java/antalya/*.java
"$JAR" --create --file dist/ANTALYA.jar --manifest manifest.mf -C build/classes .
echo 'Built dist/ANTALYA.jar. Start with ./run.sh'
