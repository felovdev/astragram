package com.astragram.core.media;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Simple sticker -> tags index with CRUD, search and JSON round-trip.
 *
 * <p>Tags are normalized on write: trimmed, lowercased, a leading {@code #} is dropped, blank
 * tags are ignored, length and count are capped. Sticker ids are kept verbatim (only trimmed).
 * Iteration order is deterministic (sorted), so serialized snapshots are stable.</p>
 */
public final class StickerTagStore {

    public static final int MAX_TAG_LENGTH = 40;
    public static final int MAX_TAGS_PER_STICKER = 30;

    private static final int VERSION = 1;

    private final TreeMap<String, TreeSet<String>> bySticker = new TreeMap<>();

    public StickerTagStore() {
    }

    /** Replaces every tag of the sticker; {@code null} or an empty set removes the sticker. */
    public void setTags(String stickerId, Set<String> tags) {
        String id = normalizeId(stickerId);
        if (id.isEmpty()) {
            return;
        }
        bySticker.remove(id);
        if (tags == null || tags.isEmpty()) {
            return;
        }
        TreeSet<String> normalized = new TreeSet<>();
        for (String tag : tags) {
            String value = normalizeTag(tag);
            if (value.isEmpty()) {
                continue;
            }
            normalized.add(value);
            if (normalized.size() >= MAX_TAGS_PER_STICKER) {
                break;
            }
        }
        if (!normalized.isEmpty()) {
            bySticker.put(id, normalized);
        }
    }

    /** Tags of one sticker; empty set when unknown. The result is an immutable copy. */
    public Set<String> tags(String stickerId) {
        String id = normalizeId(stickerId);
        TreeSet<String> tags = bySticker.get(id);
        return tags == null
                ? Collections.<String>emptySet()
                : Collections.unmodifiableSet(new TreeSet<>(tags));
    }

    /** @return {@code true} when the tag was added, {@code false} for duplicates/invalid input */
    public boolean addTag(String stickerId, String tag) {
        String id = normalizeId(stickerId);
        String value = normalizeTag(tag);
        if (id.isEmpty() || value.isEmpty()) {
            return false;
        }
        TreeSet<String> tags = bySticker.get(id);
        if (tags == null) {
            tags = new TreeSet<>();
            bySticker.put(id, tags);
        }
        if (tags.size() >= MAX_TAGS_PER_STICKER && !tags.contains(value)) {
            return false;
        }
        return tags.add(value);
    }

    /** @return {@code true} when the tag existed and was removed */
    public boolean removeTag(String stickerId, String tag) {
        String id = normalizeId(stickerId);
        String value = normalizeTag(tag);
        if (id.isEmpty() || value.isEmpty()) {
            return false;
        }
        TreeSet<String> tags = bySticker.get(id);
        if (tags == null || !tags.remove(value)) {
            return false;
        }
        if (tags.isEmpty()) {
            bySticker.remove(id);
        }
        return true;
    }

    /** @return {@code true} when the sticker had tags and was removed */
    public boolean removeSticker(String stickerId) {
        return bySticker.remove(normalizeId(stickerId)) != null;
    }

    /** Sticker ids carrying the tag, sorted; empty when nothing matches. */
    public List<String> findByTag(String tag) {
        String value = normalizeTag(tag);
        List<String> result = new ArrayList<>();
        if (value.isEmpty()) {
            return Collections.unmodifiableList(result);
        }
        for (Map.Entry<String, TreeSet<String>> entry : bySticker.entrySet()) {
            if (entry.getValue().contains(value)) {
                result.add(entry.getKey());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** All distinct tags, alphabetically sorted. */
    public List<String> allTags() {
        TreeSet<String> all = new TreeSet<>();
        for (TreeSet<String> tags : bySticker.values()) {
            all.addAll(tags);
        }
        return Collections.unmodifiableList(new ArrayList<>(all));
    }

    /** All sticker ids that have at least one tag, sorted. */
    public List<String> stickerIds() {
        return Collections.unmodifiableList(new ArrayList<>(bySticker.keySet()));
    }

    public int size() {
        return bySticker.size();
    }

    public boolean isEmpty() {
        return bySticker.isEmpty();
    }

    public void clear() {
        bySticker.clear();
    }

    /* ---------------------------------------------------------- serialization */

    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", VERSION);
        Map<String, Object> stickers = new LinkedHashMap<>();
        for (Map.Entry<String, TreeSet<String>> entry : bySticker.entrySet()) {
            stickers.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        root.put("stickers", stickers);
        return JsonLite.stringify(root);
    }

    /**
     * Tolerant parser: malformed JSON, missing/duplicate entries and non-string tags are skipped.
     * A broken document produces an empty store, never an exception.
     */
    public static StickerTagStore deserialize(String json) {
        StickerTagStore store = new StickerTagStore();
        if (Strings.isBlank(json)) {
            return store;
        }
        Map<String, Object> root;
        try {
            root = JsonLite.parseObject(json);
        } catch (RuntimeException e) {
            return store;
        }
        Map<String, Object> stickers = JsonLite.optObject(root, "stickers");
        if (stickers.isEmpty()) {
            // Legacy/flat format: {"stickerId": ["tag", ...], ...}
            stickers = root;
        }
        for (Map.Entry<String, Object> entry : stickers.entrySet()) {
            if (!(entry.getValue() instanceof List)) {
                continue;
            }
            Set<String> tags = new TreeSet<>();
            for (Object value : (List<?>) entry.getValue()) {
                if (value instanceof String) {
                    String tag = normalizeTag((String) value);
                    if (!tag.isEmpty()) {
                        tags.add(tag);
                    }
                }
            }
            store.setTags(entry.getKey(), tags);
        }
        return store;
    }

    /* --------------------------------------------------------------- internals */

    private static String normalizeId(String stickerId) {
        return stickerId == null ? "" : stickerId.trim();
    }

    private static String normalizeTag(String tag) {
        if (tag == null) {
            return "";
        }
        String value = tag.trim().toLowerCase(Locale.ROOT);
        while (value.startsWith("#")) {
            value = value.substring(1).trim();
        }
        if (value.length() > MAX_TAG_LENGTH) {
            value = value.substring(0, MAX_TAG_LENGTH).trim();
        }
        return value;
    }
}
