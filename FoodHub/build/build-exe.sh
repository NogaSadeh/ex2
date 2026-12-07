#!/usr/bin/env bash
# Builds FoodHub.exe in the repository root.
# Needs: a JDK 21+ (from $JAVA_HOME if set, else from PATH), unzip, and Launch4j 3.50.
# Usage: LAUNCH4J_HOME=/path/to/launch4j ./build-exe.sh
set -euo pipefail
cd "$(dirname "$0")"
: "${LAUNCH4J_HOME:?Set LAUNCH4J_HOME to the Launch4j folder (the folder with launch4j.jar).}"
BIN="${JAVA_HOME:+$JAVA_HOME/bin/}"

# 1. Compile the sources (without module-info: the JAR runs on the class path).
rm -rf out && mkdir -p out/classes
"${BIN}javac" --release 21 -encoding UTF-8 -d out/classes -cp "../lib/*" \
    $(find ../src -name '*.java' ! -name module-info.java)

# 2. Put the library classes into the same JAR, so that the EXE is one file.
for lib in ../lib/*.jar; do
    (cd out/classes && unzip -qo "../../$lib" -x 'META-INF/MANIFEST.MF')
done
"${BIN}jar" --create --file out/FoodHub.jar --main-class boundary.FoodHubApp -C out/classes .

# 3. Wrap the JAR in a Windows EXE.
"${BIN}java" -jar "$LAUNCH4J_HOME/launch4j.jar" "$PWD/launch4j.xml"
