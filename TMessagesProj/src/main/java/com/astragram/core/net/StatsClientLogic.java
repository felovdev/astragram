package com.astragram.core.net;

import com.astragram.core.util.JsonLite;

import java.util.Map;

/**
 * Pure business rules for the public stats counter: validation, refresh policy and offline
 * fallback. The actual HTTP request lives in the Android layer, never here.
 */
public final class StatsClientLogic {

    private StatsClientLogic() {
    }

    /**
     * Parses the counter payload:
     * {@code {"users":12345,"online":1200,"updated_at":1700000000,"source":"..."}}.
     * {@code updated_at} may be seconds or milliseconds. Returns {@code null} for invalid payloads.
     */
    public static StatsSnapshot parse(String json, long now) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            Map<String, Object> root = JsonLite.parseObject(json);
            Map<String, Object> data = JsonLite.optObject(root, "data");
            Map<String, Object> values = data.isEmpty() ? root : data;

            Long users = readLong(values, "users");
            if (users == null && !values.containsKey("users")) {
                users = readLong(root, "users");
            }
            if (users == null) {
                return null;
            }
            Long online = readLong(values, "online");
            if (online == null) {
                online = readLong(root, "online");
            }

            long updated = readTimestamp(values, "updated_at");
            if (updated <= 0L) {
                updated = readTimestamp(values, "updatedAt");
            }
            if (updated <= 0L) {
                updated = readTimestamp(root, "updated_at");
            }
            if (updated <= 0L) {
                updated = readTimestamp(root, "updatedAt");
            }

            String source = JsonLite.optString(values, "source", "");
            if (source.isEmpty()) {
                source = JsonLite.optString(root, "source", "");
            }
            boolean offline = JsonLite.optBoolean(values, "offline", false)
                    || JsonLite.optBoolean(root, "offline", false);

            long safeUsers = Math.max(0L, users);
            long safeOnline = Math.max(0L, online == null ? 0L : online);
            if (safeOnline > safeUsers) {
                safeOnline = safeUsers;
            }
            return new StatsSnapshot(safeUsers, safeOnline, now, updated, source, offline);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** True when the snapshot is missing, offline, too old, or already stale by server time. */
    public static boolean needsRefresh(StatsSnapshot snapshot, long now, long ttl) {
        if (snapshot == null || snapshot.offline) {
            return true;
        }
        if (ttl <= 0L) {
            return true;
        }
        if (snapshot.fetchedAt <= 0L || snapshot.isStale(now)) {
            return true;
        }
        long age = now - snapshot.fetchedAt;
        return age > ttl || age < -ttl;
    }

    /** Creates an offline copy of the last good snapshot; {@code null} stays {@code null}. */
    public static StatsSnapshot offline(StatsSnapshot cached) {
        if (cached == null) {
            return null;
        }
        return new StatsSnapshot(cached.users, cached.online, cached.fetchedAt, cached.updatedAt,
                cached.source, true);
    }

    /** True when the snapshot can be rendered without further checks. */
    public static boolean isValid(StatsSnapshot snapshot) {
        return snapshot != null && snapshot.users >= 0L && snapshot.online >= 0L
                && snapshot.online <= snapshot.users && snapshot.fetchedAt > 0L;
    }

    /** Milliseconds remaining before a refresh, clamped to {@code [0, ttl]}. */
    public static long millisUntilRefresh(StatsSnapshot snapshot, long now, long ttl) {
        if (snapshot == null || snapshot.offline || ttl <= 0L) {
            return 0L;
        }
        if (snapshot.isStale(now)) {
            return 0L;
        }
        long remaining = ttl - (now - snapshot.fetchedAt);
        return Math.max(0L, Math.min(ttl, remaining));
    }

    private static Long readLong(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return null;
            }
            return (long) d;
        }
        if (value instanceof String) {
            String text = ((String) value).trim().replace(" ", "").replace("\u00A0", "")
                    .replace(",", "").replace("_", "");
            if (text.isEmpty()) {
                return null;
            }
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                try {
                    return (long) Double.parseDouble(text);
                } catch (NumberFormatException ignoredToo) {
                    return null;
                }
            }
        }
        return null;
    }

    private static long readTimestamp(Map<String, Object> map, String key) {
        Long value = readLong(map, key);
        if (value == null || value <= 0L) {
            return 0L;
        }
        long millis = value;
        if (millis < 100_000_000_000L) {
            millis *= 1000L;
        }
        return millis;
    }
}
