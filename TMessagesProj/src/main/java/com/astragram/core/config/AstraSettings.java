package com.astragram.core.config;

import com.astragram.core.AstraBuild;
import com.astragram.core.feature.AstraFeature;
import com.astragram.core.security.PrivacyProfile;
import com.astragram.core.ui.GlassConfig;
import com.astragram.core.ui.GlassProfile;
import com.astragram.core.ui.UiMode;
import com.astragram.core.ui.UiOptions;
import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Typed facade over {@link AstraSettingsStore}. Every write is recorded in a bounded change log
 * (requirement "локальный журнал изменений настроек") and every feature toggle lives under a
 * stable {@code feature.<id>} key.
 */
public final class AstraSettings {

    public static final String STORE_NAME = "astragram_prefs";
    public static final int SCHEMA_VERSION = 1;

    public static final String KEY_SCHEMA = "meta.schema";
    public static final String KEY_CHANGELOG = "meta.changelog";
    public static final String KEY_FEATURE_PREFIX = "feature.";

    // UI
    public static final String KEY_UI_MODE = "ui.mode";
    public static final String KEY_GLASS_BLUR = "ui.glass.blur";
    public static final String KEY_GLASS_REFRACTION = "ui.glass.refraction";
    public static final String KEY_GLASS_OPACITY = "ui.glass.opacity";
    public static final String KEY_GLASS_HIGHLIGHT = "ui.glass.highlight";
    public static final String KEY_GLASS_INTENSITY = "ui.glass.intensity";
    public static final String KEY_GLASS_BORDER = "ui.glass.border";
    public static final String KEY_GLASS_PROFILE = "ui.glass.profile";
    public static final String KEY_GLASS_AUTO_PROFILE = "ui.glass.auto";
    public static final String KEY_M3_SEED = "ui.m3.seed";
    public static final String KEY_M3_CONTRAST = "ui.m3.contrast";
    public static final String KEY_M3_SHAPE = "ui.m3.shape";
    public static final String KEY_M3_DYNAMIC = "ui.m3.dynamic";
    public static final String KEY_DENSITY = "ui.density";
    public static final String KEY_CORNERS = "ui.corners";
    public static final String KEY_SHADOWS = "ui.shadows";
    public static final String KEY_PANELS = "ui.panels";
    public static final String KEY_RESPONSIVE = "ui.responsive";
    public static final String KEY_ICON_ID = "ui.icon.id";
    public static final String KEY_ICON_BG = "ui.icon.bg";
    public static final String KEY_TABLET_FRACTION = "ui.tablet.fraction";

    // Accounts / premium
    public static final String KEY_PREMIUM = "accounts.premium";
    public static final String KEY_PREMIUM_SINCE = "accounts.premium.since";
    public static final String KEY_PREMIUM_BADGE_BIO = "accounts.premium.badge.bio";
    public static final String KEY_PREMIUM_BADGE_NAME = "accounts.premium.badge.name";
    public static final String KEY_PREMIUM_BADGE_HIDDEN = "accounts.premium.badge.hidden";
    public static final String KEY_BOT_LAST_USERNAME = "accounts.bot.username";
    public static final String KEY_ACCOUNTS_UNLIMITED = "accounts.unlimited";

    // AI
    public static final String KEY_TRANSLATE_ENGINE = "ai.translate.engine";
    public static final String KEY_TRANSLATE_TARGET = "ai.translate.target";
    public static final String KEY_TRANSLATE_AUTO = "ai.translate.auto";
    public static final String KEY_SUMMARY_SENTENCES = "ai.summary.sentences";
    public static final String KEY_SUMMARY_ENGINE = "ai.summary.engine";
    public static final String KEY_SEARCH_DIMS = "ai.search.dims";
    public static final String KEY_TONE_THRESHOLD = "ai.tone.threshold";
    public static final String KEY_TONE_ENABLED = "ai.tone.enabled";
    public static final String KEY_TRANSCRIBE_DIARIZATION = "ai.transcribe.diarization";
    public static final String KEY_TRANSCRIBE_MAX_SPEAKERS = "ai.transcribe.max";
    public static final String KEY_TRANSCRIBE_ENGINE = "ai.transcribe.engine";
    public static final String KEY_MODEL_ACTIVE = "ai.model.active";

    // Security
    public static final String KEY_GHOST_MODE = "security.ghost";
    public static final String KEY_DELETED_CACHE = "security.deleted";
    public static final String KEY_WATERMARK = "security.watermark";
    public static final String KEY_WATERMARK_TEXT = "security.watermark.text";
    public static final String KEY_VAULT_ENABLED = "security.vault";
    public static final String KEY_VAULT_SALT = "security.vault.salt";
    public static final String KEY_VAULT_VERIFIER = "security.vault.verifier";
    public static final String KEY_VAULT_FAILS = "security.vault.fails";
    public static final String KEY_VAULT_WIPE_AFTER = "security.vault.wipe";
    public static final String KEY_HIDE_GALLERY = "security.gallery";
    public static final String KEY_SANDBOX = "security.sandbox";
    public static final String KEY_PANIC = "security.panic";
    public static final String KEY_PANIC_TRIGGER = "security.panic.trigger";
    public static final String KEY_PANIC_WIPE_ACCOUNTS = "security.panic.accounts";
    public static final String KEY_PANIC_WIPE_VAULT = "security.panic.vault";
    public static final String KEY_PRIVACY_PROFILE = "security.profile";
    public static final String KEY_ACCESS_LOG = "security.accesslog";
    public static final String KEY_PERMISSION_AUDIT_AT = "security.audit.at";
    public static final String KEY_SELF_DESTRUCT = "security.selfdestruct.seconds";
    public static final String KEY_PHISHING = "security.phishing";
    public static final String KEY_FILE_SCAN = "security.files";
    public static final String KEY_QUICK_PRIVACY = "security.quickswitch";

    // Automation / notifications
    public static final String KEY_AUTO_REPLY = "auto.replies";
    public static final String KEY_RULES_JSON = "auto.rules";
    public static final String KEY_QUIET = "notify.quiet";
    public static final String KEY_QUIET_START = "notify.quiet.start";
    public static final String KEY_QUIET_END = "notify.quiet.end";
    public static final String KEY_QUIET_EXCEPTIONS = "notify.quiet.exceptions";
    public static final String KEY_QUIET_WORDS = "notify.quiet.words";
    public static final String KEY_DIGEST = "notify.digest";
    public static final String KEY_DIGEST_TIME = "notify.digest.time";
    public static final String KEY_BRIEFING = "notify.briefing";
    public static final String KEY_BRIEFING_TIME = "notify.briefing.time";
    public static final String KEY_ROUTING_JSON = "notify.routing";
    public static final String KEY_URGENCY = "notify.urgency";

    // Tasks
    public static final String KEY_TASKS_ENABLED = "tasks.enabled";
    public static final String KEY_TASKS_REMINDERS = "tasks.reminders";
    public static final String KEY_CALENDAR = "tasks.calendar";
    public static final String KEY_LOCATION_REMINDERS = "tasks.location";
    public static final String KEY_GEOFENCE_RADIUS = "tasks.geofence.radius";
    public static final String KEY_TASKS_JSON = "tasks.data";

    // Analytics / data
    public static final String KEY_STATS_ENABLED = "stats.enabled";
    public static final String KEY_TIMETRACKER = "stats.time";
    public static final String KEY_HEATMAP = "stats.heatmap";
    public static final String KEY_TOXICITY = "stats.toxicity";
    public static final String KEY_SPAM = "stats.spam";
    public static final String KEY_QUARANTINE = "stats.quarantine";
    public static final String KEY_QUARANTINE_DAYS = "stats.quarantine.days";
    public static final String KEY_ANALYTICS_RETENTION = "stats.retention";
    public static final String KEY_AUTODOWNLOAD_WHITELIST = "data.autodownload.whitelist";
    public static final String KEY_CACHE_TTL_DAYS = "data.cache.ttl";
    public static final String KEY_CACHE_MAX_MB = "data.cache.max";
    public static final String KEY_CLEANUP = "data.cleanup";
    public static final String KEY_EXPORT_SCHEDULE = "data.export.schedule";
    public static final String KEY_EXPORT_LAST = "data.export.last";
    public static final String KEY_DEDUP_LAST = "data.dedup.last";
    public static final String KEY_SETTINGS_LOG = "data.settingslog";
    public static final String KEY_CACHE_RULES_JSON = "data.cache.rules";

    // Media / audio
    public static final String KEY_STICKER_TAGS = "media.sticker.tags";
    public static final String KEY_STICKER_PACKS = "media.sticker.packs";
    public static final String KEY_GIF_MAX_MB = "media.gif.max";
    public static final String KEY_SUBTITLE_FORMAT = "media.subtitles.format";
    public static final String KEY_TTS_ENGINE = "audio.tts.engine";
    public static final String KEY_TTS_VOICE = "audio.tts.voice";
    public static final String KEY_TTS_CLONE = "audio.clone.profile";
    public static final String KEY_NOISE_LEVEL = "audio.noise.level";
    public static final String KEY_EQ_PRESET = "audio.eq.preset";
    public static final String KEY_NORMALIZE = "audio.normalize";
    public static final String KEY_NORMALIZE_TARGET = "audio.normalize.target";

    // Network
    public static final String KEY_PROXY_AUTOSWITCH = "net.proxy.autoswitch";
    public static final String KEY_PROXY_RULES_JSON = "net.proxy.rules";
    public static final String KEY_SPLIT_TUNNEL_JSON = "net.split";
    public static final String KEY_DIAG_LAST_JSON = "net.diag.last";
    public static final String KEY_NET_LOG = "net.log";
    public static final String KEY_NET_LOG_MAX = "net.log.max";

    // Tools
    public static final String KEY_NOTES_JSON = "util.notes";
    public static final String KEY_TOTP_ENCRYPTED = "util.totp.enc";
    public static final String KEY_PASS_LENGTH = "util.password.length";
    public static final String KEY_PASS_SYMBOLS = "util.password.symbols";
    public static final String KEY_CURRENCY_RATES = "util.currency.rates";
    public static final String KEY_EXPENSES_JSON = "util.expenses";
    public static final String KEY_PARCELS_JSON = "util.parcels";
    public static final String KEY_LAST_RECEIPT = "util.receipt.last";
    public static final String KEY_OCR_LANG = "util.ocr.lang";

    // About / stats
    public static final String KEY_STATS_URL = "about.stats.url";
    public static final String KEY_STATS_CACHE = "about.stats.cache";
    public static final String KEY_STATS_LAST_TRY = "about.stats.lastTry";
    public static final String KEY_STATS_LAST_OK = "about.stats.lastOk";

    private static final int MAX_LOG_ENTRIES = 80;
    private static final int MAX_LOG_KEY = 96;
    private static final int MAX_LOG_VALUE = 240;
    private static final int MAX_LOG_CHARS = 48 * 1024;

    private final AstraSettingsStore store;

    public AstraSettings(AstraSettingsStore store) {
        this.store = store == null ? AstraSettingsStore.empty() : store;
        if (store.getInt(KEY_SCHEMA, 0) == 0) {
            store.putInt(KEY_SCHEMA, SCHEMA_VERSION);
        }
    }

    public AstraSettingsStore store() {
        return store;
    }

    // ── Features ──────────────────────────────────────────────────────────────────────────────

    public boolean isFeatureEnabled(AstraFeature feature) {
        return store.getBoolean(KEY_FEATURE_PREFIX + feature.id, feature.enabledByDefault);
    }

    public void setFeatureEnabled(AstraFeature feature, boolean enabled) {
        String key = KEY_FEATURE_PREFIX + feature.id;
        boolean old = store.getBoolean(key, feature.enabledByDefault);
        if (old == enabled) {
            return;
        }
        store.putBoolean(key, enabled);
        record(key, Boolean.toString(old), Boolean.toString(enabled));
    }

    // ── UI ────────────────────────────────────────────────────────────────────────────────────

    public UiMode getUiMode() {
        return UiMode.fromId(store.getInt(KEY_UI_MODE, UiMode.CLASSIC.id()));
    }

    public void setUiMode(UiMode mode) {
        int old = store.getInt(KEY_UI_MODE, UiMode.CLASSIC.id());
        if (old == mode.id()) {
            return;
        }
        store.putInt(KEY_UI_MODE, mode.id());
        record(KEY_UI_MODE, UiMode.fromId(old).name(), mode.name());
    }

    public GlassConfig getGlassConfig() {
        return new GlassConfig(
                store.getFloat(KEY_GLASS_BLUR, 20f),
                store.getFloat(KEY_GLASS_REFRACTION, 0.55f),
                store.getFloat(KEY_GLASS_OPACITY, 0.60f),
                store.getFloat(KEY_GLASS_HIGHLIGHT, 0.70f),
                store.getFloat(KEY_GLASS_INTENSITY, 0.80f),
                store.getFloat(KEY_GLASS_BORDER, 1f),
                GlassProfile.fromId(store.getInt(KEY_GLASS_PROFILE, GlassProfile.BALANCED.id())));
    }

    public void setGlassConfig(GlassConfig config) {
        putFloatLogged(KEY_GLASS_BLUR, config.blurRadiusDp);
        putFloatLogged(KEY_GLASS_REFRACTION, config.refraction);
        putFloatLogged(KEY_GLASS_OPACITY, config.opacity);
        putFloatLogged(KEY_GLASS_HIGHLIGHT, config.highlight);
        putFloatLogged(KEY_GLASS_INTENSITY, config.intensity);
        putFloatLogged(KEY_GLASS_BORDER, config.borderDp);
        int oldProfile = store.getInt(KEY_GLASS_PROFILE, GlassProfile.BALANCED.id());
        if (oldProfile != config.profile.id()) {
            store.putInt(KEY_GLASS_PROFILE, config.profile.id());
            record(KEY_GLASS_PROFILE, GlassProfile.fromId(oldProfile).name(), config.profile.name());
        }
    }

    public GlassProfile getGlassProfile() {
        return GlassProfile.fromId(store.getInt(KEY_GLASS_PROFILE, GlassProfile.BALANCED.id()));
    }

    public boolean isGlassAutoProfile() {
        return store.getBoolean(KEY_GLASS_AUTO_PROFILE, true);
    }

    public void setGlassAutoProfile(boolean auto) {
        putBooleanLogged(KEY_GLASS_AUTO_PROFILE, auto);
    }

    public String getM3Seed() {
        return store.getString(KEY_M3_SEED, "system");
    }

    public UiOptions.Contrast getM3Contrast() {
        return UiOptions.Contrast.fromId(store.getInt(KEY_M3_CONTRAST, UiOptions.Contrast.STANDARD.id()));
    }

    public UiOptions.ShapeStyle getM3Shape() {
        return UiOptions.ShapeStyle.fromId(store.getInt(KEY_M3_SHAPE, UiOptions.ShapeStyle.ROUNDED.id()));
    }

    public UiOptions.Density getDensity() {
        return UiOptions.Density.fromId(store.getInt(KEY_DENSITY, UiOptions.Density.NORMAL.id()));
    }

    public UiOptions.PanelBehavior getPanelBehavior() {
        return UiOptions.PanelBehavior.fromId(store.getInt(KEY_PANELS, UiOptions.PanelBehavior.AUTO.id()));
    }

    public float getCornersDp() {
        return store.getFloat(KEY_CORNERS, 20f);
    }

    public String getIconId() {
        return store.getString(KEY_ICON_ID, "astra_user_black_light");
    }

    public String getIconBackground() {
        return store.getString(KEY_ICON_BG, "#F7F7F5");
    }

    // ── Premium ───────────────────────────────────────────────────────────────────────────────

    public boolean isPremium() {
        return store.getBoolean(KEY_PREMIUM, false);
    }

    public void setPremium(boolean premium) {
        boolean old = isPremium();
        if (old == premium) {
            return;
        }
        store.putBoolean(KEY_PREMIUM, premium);
        store.putLong(KEY_PREMIUM_SINCE, premium ? System.currentTimeMillis() : 0L);
        record(KEY_PREMIUM, Boolean.toString(old), Boolean.toString(premium));
    }

    public long getPremiumSince() {
        return store.getLong(KEY_PREMIUM_SINCE, 0L);
    }

    public boolean isBadgeEnabled() {
        return store.getBoolean(KEY_PREMIUM_BADGE_BIO, true)
                || store.getBoolean(KEY_PREMIUM_BADGE_NAME, false);
    }

    public PrivacyProfile getPrivacyProfile() {
        return PrivacyProfile.fromId(store.getInt(KEY_PRIVACY_PROFILE, PrivacyProfile.PERSONAL.ordinal()));
    }

    public void setPrivacyProfile(PrivacyProfile profile) {
        int old = store.getInt(KEY_PRIVACY_PROFILE, PrivacyProfile.PERSONAL.ordinal());
        if (old == profile.ordinal()) {
            return;
        }
        store.putInt(KEY_PRIVACY_PROFILE, profile.ordinal());
        record(KEY_PRIVACY_PROFILE, PrivacyProfile.fromId(old).name(), profile.name());
    }

    // ── Generic typed access ──────────────────────────────────────────────────────────────────

    public boolean getBoolean(String key, boolean def) {
        return store.getBoolean(key, def);
    }

    public void setBoolean(String key, boolean value) {
        putBooleanLogged(key, value);
    }

    public int getInt(String key, int def) {
        return store.getInt(key, def);
    }

    public void setInt(String key, int value) {
        int old = store.getInt(key, value);
        if (old == value) {
            return;
        }
        store.putInt(key, value);
        record(key, Integer.toString(old), Integer.toString(value));
    }

    public long getLong(String key, long def) {
        return store.getLong(key, def);
    }

    public void setLong(String key, long value) {
        long old = store.getLong(key, value);
        if (old == value) {
            return;
        }
        store.putLong(key, value);
        record(key, Long.toString(old), Long.toString(value));
    }

    public float getFloat(String key, float def) {
        return store.getFloat(key, def);
    }

    public void setFloat(String key, float value) {
        putFloatLogged(key, value);
    }

    public String getString(String key, String def) {
        return store.getString(key, def);
    }

    public void setString(String key, String value) {
        String old = store.getString(key, null);
        if (old != null && old.equals(value)) {
            return;
        }
        store.putString(key, value);
        record(key, old, value);
    }

    public void remove(String key) {
        store.remove(key);
        record(key, null, "<removed>");
    }

    public Set<String> getStringSet(String key, Set<String> def) {
        return store.getStringSet(key, def);
    }

    public void setStringSet(String key, Set<String> value) {
        store.putStringSet(key, value);
        record(key, null, Strings.join(value, ","));
    }

    private void putBooleanLogged(String key, boolean value) {
        boolean old = store.getBoolean(key, !value);
        if (old == value) {
            return;
        }
        store.putBoolean(key, value);
        record(key, Boolean.toString(old), Boolean.toString(value));
    }

    private void putFloatLogged(String key, float value) {
        float old = store.getFloat(key, Float.NaN);
        if (!Float.isNaN(old) && Math.abs(old - value) < 0.0001f) {
            return;
        }
        store.putFloat(key, value);
        record(key, Float.isNaN(old) ? null : Float.toString(old), Float.toString(value));
    }

    // ── Change log ────────────────────────────────────────────────────────────────────────────

    public void record(String key, String oldValue, String newValue) {
        if (key == null || key.isEmpty()) {
            return;
        }
        // Never let a huge preference value (templates, JSON, etc.) become a changelog entry.
        // The previous unbounded StringBuilder was the source of an OutOfMemoryError.
        String safeKey = trimLog(key, MAX_LOG_KEY);
        String safeOld = trimLog(oldValue, MAX_LOG_VALUE);
        String safeNew = trimLog(newValue, MAX_LOG_VALUE);
        List<Entry> entries = loadLog();
        entries.add(new Entry(System.currentTimeMillis(), safeKey, safeOld, safeNew));
        while (entries.size() > MAX_LOG_ENTRIES) {
            entries.remove(0);
        }
        String encoded = encodeLog(entries);
        while (encoded.length() > MAX_LOG_CHARS && !entries.isEmpty()) {
            entries.remove(0);
            encoded = encodeLog(entries);
        }
        store.putString(KEY_CHANGELOG, encoded);
    }

    private static String trimLog(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    public List<Entry> getChangeLog() {
        return Collections.unmodifiableList(loadLog());
    }

    public void clearChangeLog() {
        store.remove(KEY_CHANGELOG);
    }

    private List<Entry> loadLog() {
        String raw = store.getString(KEY_CHANGELOG, "");
        List<Entry> result = new ArrayList<>();
        if (Strings.isBlank(raw)) {
            return result;
        }
        try {
            Object parsed = JsonLite.parse(raw);
            if (parsed instanceof List) {
                for (Object item : (List<?>) parsed) {
                    if (item instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> map = (Map<String, Object>) item;
                        result.add(new Entry(
                                JsonLite.optLong(map, "t", 0L),
                                JsonLite.optString(map, "k", ""),
                                JsonLite.optString(map, "o", null),
                                JsonLite.optString(map, "n", null)));
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // A broken log must never break the app; it is simply reset.
            store.remove(KEY_CHANGELOG);
        }
        return result;
    }

    private String encodeLog(List<Entry> entries) {
        List<Object> out = new ArrayList<>();
        for (Entry entry : entries) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("t", entry.timestamp);
            map.put("k", entry.key);
            map.put("o", entry.oldValue);
            map.put("n", entry.newValue);
            out.add(map);
        }
        return JsonLite.stringify(out);
    }

    // ── Export / import ──────────────────────────────────────────────────────────────────────

    public Map<String, Object> exportToMap() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", SCHEMA_VERSION);
        root.put("client", AstraBuild.CLIENT_NAME);
        root.put("version", AstraBuild.CLIENT_VERSION_NAME);
        root.put("exported_at", System.currentTimeMillis());
        Map<String, Object> values = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : store.getAll().entrySet()) {
            values.put(entry.getKey(), entry.getValue());
        }
        root.put("values", values);
        return root;
    }

    public String exportJson() {
        return JsonLite.stringify(exportToMap());
    }

    public int importJson(String json, boolean wipeExisting) {
        Map<String, Object> root = JsonLite.parseObject(json);
        Map<String, Object> values = JsonLite.optObject(root, "values");
        if (values.isEmpty()) {
            return 0;
        }
        if (wipeExisting) {
            store.clear();
        }
        Map<String, String> flat = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (entry.getValue() != null) {
                flat.put(entry.getKey(), String.valueOf(entry.getValue()));
            }
        }
        store.putAll(flat);
        record("meta.import", null, flat.size() + " keys");
        return flat.size();
    }

    public void resetAll() {
        store.clear();
        store.putInt(KEY_SCHEMA, SCHEMA_VERSION);
        record("meta.reset", null, "all");
    }

    public List<String> keys() {
        return new ArrayList<>(new LinkedHashSet<>(store.keys()));
    }

    /** A single settings change. */
    public static final class Entry {
        public final long timestamp;
        public final String key;
        public final String oldValue;
        public final String newValue;

        public Entry(long timestamp, String key, String oldValue, String newValue) {
            this.timestamp = timestamp;
            this.key = key;
            this.oldValue = oldValue;
            this.newValue = newValue;
        }

        public String describe() {
            return key + ": " + oldValue + " → " + newValue;
        }
    }
}
