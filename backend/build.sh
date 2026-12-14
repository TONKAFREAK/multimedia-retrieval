#!/usr/bin/env sh
# Builds mmr.jar using only the JDK (Java 17 or newer). No Maven or internet needed.
set -e
cd "$(dirname "$0")"
rm -rf build
mkdir -p build/classes
find src/main/java -name '*.java' > build/sources.txt
javac --release 17 -encoding UTF-8 -d build/classes @build/sources.txt
cp -r src/main/resources/. build/classes/
jar --create --file mmr.jar --main-class mmr.Main -C build/classes .
echo "Built mmr.jar"
