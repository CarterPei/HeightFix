#!/usr/bin/env bash
# 纯逻辑测试：只编译不依赖 Minecraft 运行时的判据类，不启动游戏。
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
JDK="${JDK:-/d/.minecraft/runtime/java-runtime-delta}"
CP_JAR="$PROJ/build/tools/mc-remapped.jar"
OUT="$PROJ/build/test-classes"

[ -x "$JDK/bin/javac" ] || { echo "JDK not found: $JDK/bin/javac"; exit 1; }
[ -f "$CP_JAR" ] || { echo "缺少 $CP_JAR，请先运行一次 ./build.sh"; exit 1; }

mkdir -p "$OUT"
CP_JAR_W="$(cygpath -w "$CP_JAR")"
OUT_W="$(cygpath -w "$OUT")"

"$JDK/bin/javac" -encoding UTF-8 -cp "$CP_JAR_W" -d "$OUT_W" \
    "$PROJ/src/main/java/com/kuayueheightfix/compat/TrackFamily.java" \
    "$PROJ/src/test/java/com/kuayueheightfix/compat/TrackFamilyTest.java"
"$JDK/bin/java" -cp "$CP_JAR_W;$OUT_W" com.kuayueheightfix.compat.TrackFamilyTest
