package com.astragram.core.analytics;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Groups duplicate media files.
 *
 * <p>Two files are duplicates when their SHA-256 digests match exactly, or when their perceptual
 * hashes differ by at most {@code hammingThreshold} bits. Both relations are merged with a
 * union-find structure, so an exact duplicate and a visually similar file end up in the same
 * group instead of producing overlapping groups.</p>
 *
 * <p>Perceptual comparison is quadratic in the number of files with hashes; it is meant for a
 * single sticker/photo library (a few thousand entries), not for a full server-side dedupe.</p>
 */
public final class MediaDeduplicator {

    private MediaDeduplicator() {
    }

    /** A file candidate. Both hashes are optional; missing hashes never match. */
    public static final class FileRef {
        public String id;
        public String sha256;
        public String perceptualHash;
        public long size;

        public FileRef() {
        }

        public FileRef(String id, String sha256, String perceptualHash, long size) {
            this.id = id;
            this.sha256 = sha256;
            this.perceptualHash = perceptualHash;
            this.size = size;
        }
    }

    /**
     * Finds duplicate groups. Input order is preserved inside a group and groups are ordered by
     * their first member. Groups always contain at least two files.
     *
     * @param hammingThreshold maximum perceptual-hash distance, clamped to {@code 0..64}
     */
    public static List<List<FileRef>> duplicates(List<FileRef> files, int hammingThreshold) {
        List<List<FileRef>> result = new ArrayList<>();
        if (files == null || files.size() < 2) {
            return Collections.unmodifiableList(result);
        }
        int count = files.size();
        int threshold = Math.max(0, Math.min(64, hammingThreshold));
        int[] parent = new int[count];
        for (int i = 0; i < count; i++) {
            parent[i] = i;
        }

        Map<String, Integer> firstBySha = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            FileRef ref = files.get(i);
            if (ref == null || Strings.isBlank(ref.sha256)) {
                continue;
            }
            String key = ref.sha256.trim().toLowerCase(Locale.ROOT);
            Integer previous = firstBySha.get(key);
            if (previous == null) {
                firstBySha.put(key, i);
            } else {
                union(parent, previous, i);
            }
        }

        for (int i = 0; i < count; i++) {
            FileRef a = files.get(i);
            if (a == null || Strings.isBlank(a.perceptualHash)) {
                continue;
            }
            for (int j = i + 1; j < count; j++) {
                FileRef b = files.get(j);
                if (b == null || Strings.isBlank(b.perceptualHash)) {
                    continue;
                }
                if (find(parent, i) == find(parent, j)) {
                    continue;
                }
                int distance = hammingHex(a.perceptualHash, b.perceptualHash);
                if (distance >= 0 && distance <= threshold) {
                    union(parent, i, j);
                }
            }
        }

        Map<Integer, List<FileRef>> groups = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            FileRef ref = files.get(i);
            if (ref == null) {
                continue;
            }
            int root = find(parent, i);
            List<FileRef> group = groups.get(root);
            if (group == null) {
                group = new ArrayList<>();
                groups.put(root, group);
            }
            group.add(ref);
        }
        for (List<FileRef> group : groups.values()) {
            if (group.size() >= 2) {
                result.add(Collections.unmodifiableList(new ArrayList<>(group)));
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Bytes saved by keeping one (the largest) copy per group.
     */
    public static long savingsBytes(List<List<FileRef>> groups) {
        long savings = 0L;
        if (groups == null) {
            return 0L;
        }
        for (List<FileRef> group : groups) {
            if (group == null || group.size() < 2) {
                continue;
            }
            long total = 0L;
            long largest = 0L;
            for (FileRef ref : group) {
                if (ref == null) {
                    continue;
                }
                long size = Math.max(0L, ref.size);
                total = saturatedAdd(total, size);
                largest = Math.max(largest, size);
            }
            savings = saturatedAdd(savings, Math.max(0L, total - largest));
        }
        return savings;
    }

    /* --------------------------------------------------------------- internals */

    private static int find(int[] parent, int index) {
        int root = index;
        while (parent[root] != root) {
            root = parent[root];
        }
        int current = index;
        while (parent[current] != root) {
            int next = parent[current];
            parent[current] = root;
            current = next;
        }
        return root;
    }

    private static void union(int[] parent, int a, int b) {
        int rootA = find(parent, a);
        int rootB = find(parent, b);
        if (rootA == rootB) {
            return;
        }
        if (rootA < rootB) {
            parent[rootB] = rootA;
        } else {
            parent[rootA] = rootB;
        }
    }

    /** Hamming distance over the hex digests, or {@code -1} when a hash is not hexadecimal. */
    private static int hammingHex(String a, String b) {
        String x = a.trim().toLowerCase(Locale.ROOT);
        String y = b.trim().toLowerCase(Locale.ROOT);
        if (x.isEmpty() || y.isEmpty()) {
            return -1;
        }
        int length = Math.max(x.length(), y.length());
        int distance = 0;
        for (int i = 0; i < length; i++) {
            int vx = i < x.length() ? Character.digit(x.charAt(i), 16) : 0;
            int vy = i < y.length() ? Character.digit(y.charAt(i), 16) : 0;
            if (vx < 0 || vy < 0) {
                return -1;
            }
            distance += Integer.bitCount(vx ^ vy);
        }
        return distance;
    }

    private static long saturatedAdd(long a, long b) {
        if (b > 0 && a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }
}
