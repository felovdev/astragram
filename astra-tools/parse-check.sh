#!/usr/bin/env bash
# Syntax-only parse of all astraGram sources and the modified upstream files.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JDK="${JAVA_HOME:-}"
for candidate in "$ROOT"/tools/jdk/jdk-*/Contents/Home "$ROOT"/../tools/jdk/jdk-*/Contents/Home; do
  [ -x "$candidate/bin/javac" ] && JDK="$candidate" && break
done
[ -z "$JDK" ] && JDK="$(dirname "$(dirname "$(command -v javac)")")"
OUT="$ROOT/build/parse-check"
rm -rf "$OUT" && mkdir -p "$OUT"
"$JDK/bin/javac" -d "$OUT" "$ROOT/astra-tools/ParseCheck.java" || exit 1
"$JDK/bin/java" -cp "$OUT" ParseCheck \
  "$ROOT/TMessagesProj/src/main/java/com/astragram" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/messenger/UserConfig.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/tgnet/TLRPC.java" \
  "$ROOT/TMessagesProj/src/main/java/org/telegram/utils/glass/GlassCaptureSourceCanvas.java" \
  "$ROOT/TMessagesProj/src/main/java/com/exteragram/messenger/appicons/AppIconController.java" \
  "$ROOT/TMessagesProj/src/main/java/com/exteragram/messenger/translator/providers/AstraOfflineTranslator.java"
