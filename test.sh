#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
if [[ -n "${JAVA_HOME:-}" ]]; then JAVAC="$JAVA_HOME/bin/javac"; JAVA="$JAVA_HOME/bin/java"; else JAVAC=javac; JAVA=java; fi
mkdir -p build/test-classes
"$JAVAC" --release 21 -encoding UTF-8 -cp 'lib/*:build/classes' -d build/test-classes src/test/java/antalya/*.java
"$JAVA" -cp 'lib/*:build/classes:build/test-classes' antalya.ServiceTest
