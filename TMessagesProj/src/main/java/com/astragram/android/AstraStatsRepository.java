package com.astragram.android;

import com.astragram.core.AstraBuild;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Public user counter for the astraGram "About" screen.
 *
 * <p>The request is a plain GET with no identifiers; only the aggregated number is fetched. The
 * last successful payload is cached so the screen works offline and honestly says when the value
 * is stale. The endpoint is user-configurable and defaults to {@link AstraBuild#DEFAULT_STATS_URL}.</p>
 */
public final class AstraStatsRepository {

    private static final String CACHE = "about.stats.cache";

    private AstraStatsRepository() {
    }

    public interface Callback {
        void onResult(Snapshot snapshot);
    }

    public static final class Snapshot {
        public long users = -1;
        public long online = -1;
        public long updatedAt;
        public long fetchedAt;
        public String source = "";
        public String error;
        public boolean offline;
        public boolean estimate;

        public boolean hasValue() {
            return users >= 0;
        }

        public boolean isStale(long now) {
            return fetchedAt <= 0 || now - fetchedAt > AstraBuild.STATS_TTL_MS;
        }

        public String formatUsers() {
            if (users < 0) {
                return "—";
            }
            if (users < 10000) {
                return String.valueOf(users);
            }
            java.text.NumberFormat format = java.text.NumberFormat.getIntegerInstance();
            format.setGroupingUsed(true);
            return format.format(users);
        }
    }

    public static String endpoint() {
        String configured = AstraPreferences.settings().getString(AstraSettings.KEY_STATS_URL,
                AstraBuild.DEFAULT_STATS_URL);
        return Strings.isBlank(configured) ? AstraBuild.DEFAULT_STATS_URL : configured.trim();
    }

    public static Snapshot cached() {
        String raw = AstraPreferences.settings().getString(CACHE, null);
        Snapshot snapshot = new Snapshot();
        if (Strings.isBlank(raw)) {
            return snapshot;
        }
        try {
            Map<String, Object> map = JsonLite.parseObject(raw);
            snapshot.users = JsonLite.optLong(map, "users", -1);
            snapshot.online = JsonLite.optLong(map, "online", -1);
            snapshot.updatedAt = JsonLite.optLong(map, "updated_at", 0);
            snapshot.fetchedAt = JsonLite.optLong(map, "fetched_at", 0);
            snapshot.source = JsonLite.optString(map, "source", "");
            snapshot.offline = true;
            snapshot.estimate = JsonLite.optBoolean(map, "estimate", false);
            if (snapshot.source != null && snapshot.source.contains("Telegram-канал")) {
                // Legacy fake channel estimate must never be shown as the user counter.
                snapshot.users = -1;
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return snapshot;
    }

    /**
     * Fetches the HTTPS counter and, when it is unavailable, falls back to the public participant
     * count of the official @astra_gram channel. The fallback is an estimate of the audience, not a
     * device telemetry counter, and is labelled as such in the UI.
     */
    public static void refreshWithFallback(Callback callback) {
        refresh(snapshot -> {
            if (snapshot.hasValue()) {
                callback.onResult(snapshot);
            } else {
                fetchGitHubFallback(snapshot, callback);
            }
        });
    }

    /** Real, public download count from GitHub (not the channel participant estimate). */
    private static void fetchGitHubFallback(Snapshot failure, Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            java.net.HttpURLConnection connection = null;
            try {
                java.net.URL url = new java.net.URL(
                        "https://api.github.com/repos/felovdev/astragram/releases?per_page=100");
                connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", AstraBuild.CLIENT_NAME);
                if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) {
                    post(callback, failure);
                    return;
                }
                StringBuilder body = new StringBuilder();
                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null && body.length() < 512 * 1024) {
                        body.append(line);
                    }
                }
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("\"download_count\"\\s*:\\s*(\\d+)").matcher(body);
                long downloads = 0;
                while (matcher.find()) {
                    try {
                        downloads += Long.parseLong(matcher.group(1));
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (downloads <= 0) {
                    post(callback, failure);
                    return;
                }
                Snapshot snapshot = new Snapshot();
                snapshot.users = downloads;
                snapshot.online = -1;
                snapshot.fetchedAt = System.currentTimeMillis();
                snapshot.updatedAt = snapshot.fetchedAt;
                snapshot.source = "GitHub · скачивания APK";
                snapshot.estimate = true;
                snapshot.offline = false;
                save(snapshot);
                post(callback, snapshot);
            } catch (Throwable t) {
                FileLog.e(t);
                post(callback, failure);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static void fetchChannelFallback(Snapshot failure, Callback callback) {
        final int account = org.telegram.messenger.UserConfig.selectedAccount;
        if (!org.telegram.messenger.UserConfig.getInstance(account).isClientActivated()) {
            post(callback, failure);
            return;
        }
        try {
            org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername resolve =
                    new org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername();
            resolve.username = AstraBuild.CHANNEL_USERNAME;
            org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(resolve,
                    (response, error) -> {
                        if (!(response instanceof org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer)) {
                            post(callback, failure);
                            return;
                        }
                        org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer resolved =
                                (org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer) response;
                        if (resolved.chats.isEmpty()) {
                            post(callback, failure);
                            return;
                        }
                        final org.telegram.tgnet.TLRPC.Chat chat = resolved.chats.get(0);
                        org.telegram.tgnet.TLRPC.TL_channels_getFullChannel fullRequest =
                                new org.telegram.tgnet.TLRPC.TL_channels_getFullChannel();
                        fullRequest.channel = org.telegram.messenger.MessagesController
                                .getInstance(account).getInputChannel(chat);
                        org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(
                                fullRequest, (fullResponse, fullError) -> {
                                    if (fullResponse instanceof org.telegram.tgnet.TLRPC.TL_messages_chatFull) {
                                        org.telegram.tgnet.TLRPC.TL_messages_chatFull full =
                                                (org.telegram.tgnet.TLRPC.TL_messages_chatFull) fullResponse;
                                        if (full.full_chat != null && full.full_chat.participants_count > 0) {
                                            Snapshot snapshot = new Snapshot();
                                            snapshot.users = full.full_chat.participants_count;
                                            snapshot.online = -1;
                                            snapshot.fetchedAt = System.currentTimeMillis();
                                            snapshot.updatedAt = snapshot.fetchedAt;
                                            snapshot.source = "Telegram-канал @" + AstraBuild.CHANNEL_USERNAME;
                                            snapshot.estimate = true;
                                            snapshot.offline = false;
                                            save(snapshot);
                                            post(callback, snapshot);
                                            return;
                                        }
                                    }
                                    post(callback, failure);
                                });
                    });
        } catch (Throwable t) {
            FileLog.e(t);
            post(callback, failure);
        }
    }

    public static void refresh(Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            final Snapshot result;
            try {
                result = fetch();
            } catch (Throwable t) {
                FileLog.e(t);
                Snapshot failure = cached();
                failure.offline = true;
                failure.error = describe(t);
                post(callback, failure);
                return;
            }
            post(callback, result);
        });
    }

    private static void post(Callback callback, Snapshot snapshot) {
        AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                callback.onResult(snapshot);
            }
        });
    }

    private static Snapshot fetch() throws Exception {
        String endpoint = endpoint();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", AstraBuild.CLIENT_NAME + "/"
                    + AstraBuild.CLIENT_VERSION_NAME);
            connection.setInstanceFollowRedirects(true);
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            StringBuilder body = new StringBuilder();
            try (InputStream input = connection.getInputStream();
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(input, "UTF-8"))) {
                String line;
                int limit = 64 * 1024;
                while ((line = reader.readLine()) != null && body.length() < limit) {
                    body.append(line);
                }
            }
            Map<String, Object> map = JsonLite.parseObject(body.toString());
            long users = JsonLite.optLong(map, "users", -1);
            if (users < 0) {
                throw new IllegalStateException("no users field");
            }
            Snapshot snapshot = new Snapshot();
            snapshot.users = users;
            snapshot.online = JsonLite.optLong(map, "online", -1);
            snapshot.updatedAt = normalizeTimestamp(JsonLite.optLong(map, "updated_at", 0));
            snapshot.fetchedAt = System.currentTimeMillis();
            snapshot.source = JsonLite.optString(map, "source", endpoint);
            snapshot.offline = false;
            save(snapshot);
            return snapshot;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static long normalizeTimestamp(long value) {
        if (value > 0 && value < 100000000000L) {
            return value * 1000L;
        }
        return value;
    }

    private static void save(Snapshot snapshot) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("users", snapshot.users);
        map.put("online", snapshot.online);
        map.put("updated_at", snapshot.updatedAt);
        map.put("fetched_at", snapshot.fetchedAt);
        map.put("source", snapshot.source);
        map.put("estimate", snapshot.estimate);
        AstraPreferences.settings().setString(CACHE, JsonLite.stringify(map));
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "неизвестная ошибка";
        }
        String message = t.getMessage();
        if (message == null || message.isEmpty()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }

    public static String lastUpdatedAgo(Snapshot snapshot) {
        if (snapshot == null || snapshot.fetchedAt <= 0) {
            return "ещё не обновлялось";
        }
        long delta = Math.max(0, System.currentTimeMillis() - snapshot.fetchedAt);
        long minutes = delta / 60000L;
        if (minutes < 1) {
            return "только что";
        }
        if (minutes < 60) {
            return minutes + " мин назад";
        }
        long hours = minutes / 60L;
        if (hours < 24) {
            return hours + " ч назад";
        }
        return (hours / 24L) + " дн назад";
    }

    public static String defaultSourceHint() {
        return AstraBuild.DEFAULT_STATS_URL;
    }

    public static void ensureApplicationContext() {
        if (ApplicationLoader.applicationContext == null) {
            throw new IllegalStateException("astraGram stats requested before ApplicationLoader init");
        }
    }
}
