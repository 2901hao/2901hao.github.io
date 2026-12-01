#!/bin/sh
# 在电脑上测试不依赖 Android 的部分。需要 JDK 和 org.json（Ubuntu: libandroid-json-org-java）
set -e
cd "$(dirname "$0")"
JSON_JAR=${JSON_JAR:-/usr/share/java/json.jar}
OUT=build/test; rm -rf $OUT; mkdir -p $OUT
S=src/com/ssy2901/hao
javac -encoding utf-8 -nowarn -classpath "$JSON_JAR" -d $OUT $S/ServerSelector.java $S/Net.java $S/Inbox.java $S/Offline.java test/CoreTest.java
java -classpath "$OUT:$JSON_JAR" com.ssy2901.hao.CoreTest "$@"
