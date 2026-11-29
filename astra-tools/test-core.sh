#!/usr/bin/env bash
# Compiles the pure-Java astraGram core and runs every pack's test suite.
# Works without Android SDK; requires JDK 17 (bundled in tools/jdk or JAVA_HOME).
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CORE="$ROOT/TMessagesProj/src/main/java/com/astragram/core"
TESTS="$ROOT/tests/astra/src"
OUT="$ROOT/build/core-tests"

find_jdk() {
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    echo "$JAVA_HOME/bin"
    return 0
  fi
  for candidate in "$ROOT"/tools/jdk/jdk-*/Contents/Home/bin "$ROOT"/tools/jdk/jdk-*/bin \
      "$ROOT"/../tools/jdk/jdk-*/Contents/Home/bin "$ROOT"/../tools/jdk/jdk-*/bin; do
    if [ -x "$candidate/javac" ]; then
      echo "$candidate"
      return 0
    fi
  done
  for candidate in /opt/homebrew/opt/openjdk@17/bin /opt/homebrew/opt/openjdk/bin; do
    if [ -x "$candidate/javac" ]; then
      echo "$candidate"
      return 0
    fi
  done
  if command -v javac >/dev/null 2>&1 && javac -version 2>&1 | grep -q "17\."; then
    dirname "$(command -v javac)"
    return 0
  fi
  return 1
}

JDK_BIN="$(find_jdk)" || {
  echo "ERROR: JDK 17 not found. Set JAVA_HOME or put a JDK into tools/jdk/." >&2
  exit 2
}

"$JDK_BIN/javac" -version
rm -rf "$OUT"
mkdir -p "$OUT"

echo "Compiling core + tests..."
if ! "$JDK_BIN/javac" --release 8 -encoding UTF-8 -Xlint:all -d "$OUT" \
    $(find "$CORE" -name '*.java') \
    $(find "$TESTS" -name '*.java'); then
  echo "COMPILE FAILED" >&2
  exit 1
fi

FAILED=0
for pack in text ai security tasks automation analytics media net util; do
  MAIN="com.astragram.tests.$pack.PackTests"
  if [ ! -f "$TESTS/com/astragram/tests/$pack/PackTests.java" ]; then
    continue
  fi
  echo
  echo "=== $pack ==="
  if ! "$JDK_BIN/java" -cp "$OUT" "$MAIN"; then
    FAILED=$((FAILED + 1))
  fi
done

echo
if [ "$FAILED" -ne 0 ]; then
  echo "RESULT: $FAILED pack(s) failed"
  exit 1
fi
echo "RESULT: all core tests passed"
