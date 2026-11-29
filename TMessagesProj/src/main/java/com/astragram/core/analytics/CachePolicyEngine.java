package com.astragram.core.analytics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Cache retention rules: TTL-based expiry, starred-item protection and oldest-first size
 * eviction, plus the auto-download decision used before fetching media.
 *
 * <p>{@link #evict(List, Policy, long)} only returns the identifiers to delete — the caller owns
 * the actual file system.</p>
 */
public final class CachePolicyEngine {

    public static final long MB = 1024L * 1024L;

    private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

    private CachePolicyEngine() {
    }

    /** Retention configuration. */
    public static final class Policy {
        /** Items untouched for longer than this are expired; {@code <= 0} disables the TTL. */
        public int ttlDays;
        /** Target cache size in megabytes; {@code <= 0} disables size-based eviction. */
        public int maxMb;
        /** When {@code true}, starred items are never evicted. */
        public boolean keepStarred;

        public Policy() {
        }

        public Policy(int ttlDays, int maxMb, boolean keepStarred) {
            this.ttlDays = ttlDays;
            this.maxMb = maxMb;
            this.keepStarred = keepStarred;
        }
    }

    /** One cache entry. */
    public static final class Item {
        public String id;
        public long sizeBytes;
        public long lastAccess;
        public boolean starred;

        public Item() {
        }

        public Item(String id, long sizeBytes, long lastAccess, boolean starred) {
            this.id = id;
            this.sizeBytes = sizeBytes;
            this.lastAccess = lastAccess;
            this.starred = starred;
        }
    }

    /**
     * Computes the eviction list. Expired items go first (least recently used first), then the
     * oldest remaining items are removed until the cache fits {@code maxMb}. Starred items are
     * skipped when {@link Policy#keepStarred} is set.
     *
     * @return ids to delete, in eviction order; empty when nothing has to be removed
     */
    public static List<String> evict(List<Item> items, Policy policy, long nowMillis) {
        List<String> evicted = new ArrayList<>();
        if (items == null || items.isEmpty() || policy == null) {
            return Collections.unmodifiableList(evicted);
        }
        List<Item> alive = new ArrayList<>();
        if (policy.ttlDays > 0) {
            long ttl = policy.ttlDays * DAY_MILLIS;
            List<Item> expired = new ArrayList<>();
            for (Item item : items) {
                if (item == null) {
                    continue;
                }
                boolean expiredNow = nowMillis - item.lastAccess > ttl;
                if (expiredNow && !(policy.keepStarred && item.starred)) {
                    expired.add(item);
                } else {
                    alive.add(item);
                }
            }
            Collections.sort(expired, oldestFirst());
            for (Item item : expired) {
                evicted.add(idOf(item));
            }
        } else {
            for (Item item : items) {
                if (item != null) {
                    alive.add(item);
                }
            }
        }
        if (policy.maxMb > 0) {
            long limit = policy.maxMb * MB;
            long total = 0L;
            for (Item item : alive) {
                total = saturatedAdd(total, sizeOf(item));
            }
            if (total > limit) {
                List<Item> candidates = new ArrayList<>();
                for (Item item : alive) {
                    if (!(policy.keepStarred && item.starred)) {
                        candidates.add(item);
                    }
                }
                Collections.sort(candidates, oldestFirst());
                for (Item item : candidates) {
                    if (total <= limit) {
                        break;
                    }
                    total -= sizeOf(item);
                    evicted.add(idOf(item));
                }
            }
        }
        return Collections.unmodifiableList(evicted);
    }

    /**
     * Auto-download decision.
     *
     * <ul>
     *   <li>unknown/zero sizes and disabled limits are rejected;</li>
     *   <li>files larger than {@code maxAutoMb} are always rejected, even in trusted chats;</li>
     *   <li>chats in {@code whitelist} do not require Wi-Fi;</li>
     *   <li>everything else is downloaded only over Wi-Fi.</li>
     * </ul>
     */
    public static boolean shouldAutoDownload(String chatId, Set<String> whitelist, long fileSize,
                                             long maxAutoMb, boolean wifi) {
        if (fileSize <= 0 || maxAutoMb <= 0) {
            return false;
        }
        long limit = maxAutoMb > Long.MAX_VALUE / MB ? Long.MAX_VALUE : maxAutoMb * MB;
        if (fileSize > limit) {
            return false;
        }
        String target = chatId == null ? "" : chatId.trim();
        boolean trusted = false;
        if (whitelist != null && !target.isEmpty()) {
            for (String entry : whitelist) {
                if (entry != null && entry.trim().equals(target)) {
                    trusted = true;
                    break;
                }
            }
        }
        return trusted || wifi;
    }

    private static Comparator<Item> oldestFirst() {
        return new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                if (a.lastAccess != b.lastAccess) {
                    return a.lastAccess < b.lastAccess ? -1 : 1;
                }
                return idOf(a).compareTo(idOf(b));
            }
        };
    }

    private static String idOf(Item item) {
        return item.id == null ? "" : item.id;
    }

    private static long sizeOf(Item item) {
        return Math.max(0L, item.sizeBytes);
    }

    private static long saturatedAdd(long a, long b) {
        if (a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }
}
