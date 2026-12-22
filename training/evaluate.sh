#!/usr/bin/env bash
# ORT_JAR points to the desktop onnxruntime 1.22.0 jar. It is not part of the APK.
set -euo pipefail
: "${ORT_JAR:?Please set ORT_JAR to an absolute path}"
here=$(cd "$(dirname "$0")" && pwd)
app="$here/../app/src/main"
dest="$here/bin/benchmark"
mkdir -p "$dest"
javac -J-XX:ActiveProcessorCount=1 -J-XX:TieredStopAtLevel=1 -encoding UTF-8 -cp "$ORT_JAR" -d "$dest" \
    "$app"/java/ru/doska/{Board,LineFinder,Homework,Parser,References,GlyphReader,NumberGroups,LetterModel}.java "$here"/benchmark/{BoardBenchmark,WordBenchmark}.java
if [[ ${1:-} == --words ]];then
    exec java -XX:ActiveProcessorCount=1 -Xmx224m -cp "$dest:$ORT_JAR" ru.doska.WordBenchmark "${MODELS:-$app/assets}" "$2"
fi
java -XX:TieredStopAtLevel=1 -Djava.awt.headless=true -XX:ActiveProcessorCount=1 -Xmx224m -cp "$dest:$ORT_JAR" \
    ru.doska.BoardBenchmark "${MODELS:-$app/assets}" "$@"
