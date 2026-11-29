#!/usr/bin/env bash
# Static checks for the astraGram integration. No Android SDK needed.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/TMessagesProj/src/main/java"
RES="$ROOT/TMessagesProj/src/main/res-appicons"
FAILED=0

pass() { printf '  [OK] %s\n' "$1"; }
fail() { printf '  [FAIL] %s\n' "$1"; FAILED=$((FAILED + 1)); }
check_file() { [ -f "$2" ] && pass "$1" || fail "$1 ($2 missing)"; }
check_grep() { grep -q -- "$3" "$2" 2>/dev/null && pass "$1" || fail "$1"; }

echo "Branding"
check_grep "applicationId is com.astragram.messenger" "$ROOT/gradle.properties" "APP_PACKAGE=com.astragram.messenger"
check_grep "visible app name is astraGram" "$ROOT/TMessagesProj/src/main/res/values/extera.xml" ">astraGram<"

echo "Settings integration"
check_grep "astraGram row registered under exteraGram" "$SRC/org/telegram/ui/SettingsActivity.java" "astra_settings_icon"
check_grep "astraGram row opens AstraSettingsActivity" "$SRC/org/telegram/ui/SettingsActivity.java" "new AstraSettingsActivity()"
check_grep "account limit raised to 100" "$SRC/org/telegram/messenger/UserConfig.java" "MAX_ACCOUNT_COUNT = 100"

echo "Themes / glass"
check_file "glass tuning bridge" "$SRC/com/astragram/ui/AstraGlassTuning.java"
check_grep "upstream glass honours astra blur" "$SRC/org/telegram/utils/glass/GlassCaptureSourceCanvas.java" "AstraGlassTuning.blurScale()"
check_file "theme controller" "$SRC/com/astragram/ui/AstraThemeController.java"
check_file "Material palette" "$SRC/com/astragram/core/ui/MaterialPalette.java"

echo "Accounts / premium"
check_grep "bot auth TL method" "$SRC/org/telegram/tgnet/TLRPC.java" "TL_auth_importBotAuthorization"
check_grep "bot login screen" "$SRC/com/astragram/ui/AstraBotLoginActivity.java" "auth.importBotAuthorization"
check_file "premium badge protocol" "$SRC/com/astragram/core/premium/PremiumBadge.java"
check_grep "profile shows astraGram badge" "$SRC/org/telegram/ui/ProfileActivity.java" "PremiumBadge.hasMark"

echo "Ghost mode hooks"
check_grep "read receipts suppressed" "$SRC/org/telegram/messenger/MessagesController.java" "AstraRuntime.isGhostMode()"

echo "Automation / analytics hooks"
check_grep "automation service installed" "$SRC/org/telegram/messenger/ApplicationLoader.java" "AstraAutomationService.install()"
check_grep "analytics observers installed" "$SRC/org/telegram/messenger/ApplicationLoader.java" "AstraInsights.install()"

echo "Offline translator"
check_grep "offline provider registered" "$SRC/com/exteragram/messenger/translator/TranslationProviders.kt" "AstraOfflineTranslator.getInstance()"

echo "Icons"
COUNT=$(grep -c "android:name=\"com.astragram.messenger.Astra" "$ROOT/TMessagesProj/src/main/AndroidManifest-astra.xml" 2>/dev/null || true)
[ "${COUNT:-0}" -ge 24 ] && pass "astra icon aliases: $COUNT" || fail "astra icon aliases: ${COUNT:-0} (<24)"
check_file "cat foreground" "$RES/drawable/astra_cat_foreground.xml"
check_file "generated icon registry" "$SRC/com/astragram/appicons/AstraAppIcons.java"

echo "Core purity"
ANDROID_IMPORTS=$(grep -R "^import android\|^import androidx\|^import org.telegram" "$SRC/com/astragram/core" 2>/dev/null | wc -l | tr -d ' ')
[ "$ANDROID_IMPORTS" = "0" ] && pass "core has no Android/Telegram imports" || fail "core has $ANDROID_IMPORTS forbidden imports"

echo
if [ "$FAILED" -ne 0 ]; then
  echo "RESULT: $FAILED check(s) failed"
  exit 1
fi
echo "RESULT: integration checks passed"
