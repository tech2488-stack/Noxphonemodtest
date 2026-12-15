#!/usr/bin/env bash
# Fast development loop for the relay on this machine (WSL + Windows JDK 21), without Gradle:
# compiles relay/src/main and relay/src/checks with javac and runs RelayChecks with assertions on.
# CI and releases use gradlew :relay:check :relay:jar instead.
set -euo pipefail
cd "$(dirname "$0")"
J="${JDK21_BIN:-/mnt/c/Program Files/Eclipse Adoptium/jdk-21.0.10.7-hotspot/bin}"
GSON=/mnt/c/Users/celes/.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/2.11.0/527175ca6d81050b53bdd4c457a6d6e017626b0e/gson-2.11.0.jar
OUT="build/dev-$$"
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/main" "$OUT/checks"
gson="$(wslpath -w "$GSON")"
find src/main/java -name '*.java' > "$OUT/main.txt"
"$J/javac.exe" --release 21 -encoding UTF-8 -Xlint:-options -cp "$gson" -d "$OUT/main" "@$OUT/main.txt"
if [ -d src/main/resources ]; then cp -r src/main/resources/. "$OUT/main/"; fi
find src/checks/java -name '*.java' > "$OUT/checks.txt"
"$J/javac.exe" --release 21 -encoding UTF-8 -Xlint:-options -cp "$gson;$OUT/main" -d "$OUT/checks" "@$OUT/checks.txt"
"$J/java.exe" -ea -cp "$gson;$OUT/main;$OUT/checks" dev.phonemod.relay.RelayChecks "$@"
