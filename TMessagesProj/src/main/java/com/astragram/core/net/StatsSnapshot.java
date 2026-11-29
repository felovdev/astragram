package com.astragram.core.net;

import com.astragram.core.AstraBuild;

import java.util.Locale;

/**
 * Public counter snapshot shown on the welcome screen. Values stay plain longs; formatting and
 * freshness rules live here so the UI layer has nothing to compute.
 */
public final class StatsSnapshot {

    public long users;
    public long online;
    /** Local time (ms) when the payload was received. */
    public long fetchedAt;
    /** Server-side last update (ms). */
    public long updatedAt;
    public String source;
    public boolean offline;

    public StatsSnapshot() {
        this.source = "";
    }

    public StatsSnapshot(long users, long online, long fetchedAt, long updatedAt, String source,
                         boolean offline) {
        this.users = Math.max(0L, users);
        this.online = Math.max(0L, online);
        this.fetchedAt = fetchedAt;
        this.updatedAt = updatedAt;
        this.source = source == null ? "" : source;
        this.offline = offline;
    }

    /**
     * A snapshot is stale when its server timestamp is missing, older than
     * {@link AstraBuild#STATS_TTL_MS}, or implausibly far in the future.
     */
    public boolean isStale(long now) {
        if (updatedAt <= 0L) {
            return true;
        }
        long age = now - updatedAt;
        long ttl = AstraBuild.STATS_TTL_MS;
        return age > ttl || age < -ttl;
    }

    /** {@code 12 300} -&gt; {@code "12,3 тыс."} (RU) or {@code "12.3K"} (EN). */
    public String formatUsers(boolean ru) {
        long value = Math.max(0L, users);
        if (value < 1000L) {
            return Long.toString(value);
        }
        long[] divisors = {1_000_000_000L, 1_000_000L, 1_000L};
        String[] ruSuffixes = {" млрд", " млн", " тыс."};
        String[] enSuffixes = {"B", "M", "K"};
        int unit = 0;
        if (value < 1_000_000_000L) {
            unit = value < 1_000_000L ? 2 : 1;
        }
        long divisor = divisors[unit];
        double scaled = (double) value / (double) divisor;
        String[] suffixes = ru ? ruSuffixes : enSuffixes;
        // Rounding can push 999_950 to 1000.0; promote to the next unit when possible.
        if (Math.round(scaled * 10.0) >= 1000L * 10L && unit > 0) {
            unit--;
            divisor = divisors[unit];
            scaled = (double) value / (double) divisor;
        }
        String number = String.format(Locale.US, "%.1f", scaled);
        if (number.endsWith(".0")) {
            number = number.substring(0, number.length() - 2);
        }
        if (ru) {
            number = number.replace('.', ',');
        }
        return number + suffixes[unit];
    }

    /** Shortage/diagnostic label used by the UI. */
    public String formatOnline(boolean ru) {
        String count = formatUsers(ru);
        return ru ? "онлайн: " + count : "online: " + count;
    }

    @Override
    public String toString() {
        return "StatsSnapshot{users=" + users + ", online=" + online + ", offline=" + offline
                + ", updatedAt=" + updatedAt + '}';
    }
}
