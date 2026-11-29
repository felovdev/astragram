package com.astragram.core.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * In-memory note store with tags, search, chat backlinks, self-destruct support and a JSON
 * round-trip. Persistence itself (files/database) is the host app's job; this class is pure.
 */
public final class NoteStore {

    /** A note linked optionally to a chat message. */
    public static final class Note {
        public long id;
        public long createdAt;
        public long updatedAt;
        /** Absolute expiry time; {@code 0} means "never". */
        public long selfDestructAt;
        public long chatId;
        public long messageId;
        public String title;
        public String body;
        public Set<String> tags;
        public boolean pinned;

        public Note() {
            this.title = "";
            this.body = "";
            this.tags = new LinkedHashSet<>();
        }

        public Note(String title, String body) {
            this.title = title == null ? "" : title;
            this.body = body == null ? "" : body;
            this.tags = new LinkedHashSet<>();
        }

        public Note(String title, String body, Set<String> tags, long createdAt) {
            this.title = title == null ? "" : title;
            this.body = body == null ? "" : body;
            this.tags = tags == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(tags);
            this.createdAt = createdAt;
            this.updatedAt = createdAt;
        }

        public boolean isExpired(long now) {
            return selfDestructAt > 0L && selfDestructAt <= now;
        }

        public Note copy() {
            Note copy = new Note(title, body, tags, createdAt);
            copy.id = id;
            copy.updatedAt = updatedAt;
            copy.selfDestructAt = selfDestructAt;
            copy.chatId = chatId;
            copy.messageId = messageId;
            copy.pinned = pinned;
            return copy;
        }
    }

    private static final Comparator<Note> ORDER = new Comparator<Note>() {
        @Override
        public int compare(Note a, Note b) {
            if (a.pinned != b.pinned) {
                return a.pinned ? -1 : 1;
            }
            int byUpdated = Long.compare(b.updatedAt, a.updatedAt);
            if (byUpdated != 0) {
                return byUpdated;
            }
            return Long.compare(a.id, b.id);
        }
    };

    private final Map<Long, Note> notes = new LinkedHashMap<>();
    private long nextId = 1L;

    public long add(Note note) {
        if (note == null) {
            throw new IllegalArgumentException("note == null");
        }
        if (note.id <= 0L) {
            note.id = nextId;
        }
        if (note.tags == null) {
            note.tags = new LinkedHashSet<>();
        }
        if (note.title == null) {
            note.title = "";
        }
        if (note.body == null) {
            note.body = "";
        }
        notes.put(note.id, note);
        if (note.id >= nextId) {
            nextId = note.id + 1L;
        }
        return note.id;
    }

    public Note create(String title, String body, Set<String> tags, long now) {
        Note note = new Note(title, body, tags, now);
        add(note);
        return note;
    }

    public Note get(long id) {
        return notes.get(id);
    }

    public boolean remove(long id) {
        return notes.remove(id) != null;
    }

    public boolean update(Note note) {
        if (note == null || note.id <= 0L || !notes.containsKey(note.id)) {
            return false;
        }
        Note existing = notes.get(note.id);
        if (note.createdAt <= 0L) {
            note.createdAt = existing.createdAt;
        }
        if (note.updatedAt <= 0L) {
            note.updatedAt = Math.max(existing.updatedAt, note.createdAt);
        }
        if (note.tags == null) {
            note.tags = new LinkedHashSet<>();
        }
        if (note.title == null) {
            note.title = "";
        }
        if (note.body == null) {
            note.body = "";
        }
        notes.put(note.id, note);
        return true;
    }

    public boolean update(long id, String title, String body, Set<String> tags, boolean pinned,
                          long now) {
        Note note = notes.get(id);
        if (note == null) {
            return false;
        }
        note.title = title == null ? "" : title;
        note.body = body == null ? "" : body;
        note.tags = tags == null ? new LinkedHashSet<String>() : new LinkedHashSet<>(tags);
        note.pinned = pinned;
        note.updatedAt = now;
        return true;
    }

    public int size() {
        return notes.size();
    }

    public List<Note> all() {
        List<Note> result = new ArrayList<>(notes.values());
        Collections.sort(result, ORDER);
        return result;
    }

    /**
     * Search by free text (all words must occur in title/body/tags) and/or an exact tag. Blank
     * criteria match everything.
     */
    public List<Note> search(String query, String tag) {
        List<String> words = Strings.words(query);
        String tagNeedle = normalizeTag(tag);
        List<Note> result = new ArrayList<>();
        for (Note note : notes.values()) {
            if (!tagNeedle.isEmpty() && !hasTag(note, tagNeedle)) {
                continue;
            }
            if (!words.isEmpty()) {
                String haystack = ((note.title == null ? "" : note.title) + " "
                        + (note.body == null ? "" : note.body) + " "
                        + Strings.join(note.tags, " ")).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String word : words) {
                    if (!haystack.contains(word)) {
                        all = false;
                        break;
                    }
                }
                if (!all) {
                    continue;
                }
            }
            result.add(note);
        }
        Collections.sort(result, ORDER);
        return result;
    }

    public List<Note> byTag(String tag) {
        return search(null, tag);
    }

    /** Notes attached to exactly this chat message, newest first. */
    public List<Note> backlinksFor(long chatId, long messageId) {
        List<Note> result = new ArrayList<>();
        for (Note note : notes.values()) {
            if (note.chatId == chatId && note.messageId == messageId) {
                result.add(note);
            }
        }
        Collections.sort(result, ORDER);
        return result;
    }

    /** Removes all expired notes and returns how many were dropped. */
    public int purgeExpired(long now) {
        int removed = 0;
        java.util.Iterator<Map.Entry<Long, Note>> iterator = notes.entrySet().iterator();
        while (iterator.hasNext()) {
            Note note = iterator.next().getValue();
            if (note.isExpired(now)) {
                iterator.remove();
                removed++;
            }
        }
        return removed;
    }

    public Set<String> allTags() {
        Set<String> tags = new TreeSet<>();
        for (Note note : notes.values()) {
            for (String tag : note.tags) {
                String normalized = normalizeTag(tag);
                if (!normalized.isEmpty()) {
                    tags.add(normalized);
                }
            }
        }
        return new LinkedHashSet<>(tags);
    }

    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        root.put("nextId", nextId);
        List<Object> array = new ArrayList<>();
        for (Note note : notes.values()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", note.id);
            item.put("createdAt", note.createdAt);
            item.put("updatedAt", note.updatedAt);
            item.put("selfDestructAt", note.selfDestructAt);
            item.put("chatId", note.chatId);
            item.put("messageId", note.messageId);
            item.put("title", note.title == null ? "" : note.title);
            item.put("body", note.body == null ? "" : note.body);
            item.put("pinned", note.pinned);
            List<Object> tags = new ArrayList<>();
            if (note.tags != null) {
                tags.addAll(note.tags);
            }
            item.put("tags", tags);
            array.add(item);
        }
        root.put("notes", array);
        return JsonLite.stringify(root);
    }

    /** Tolerant deserializer; malformed JSON yields an empty store. */
    public static NoteStore deserialize(String json) {
        NoteStore store = new NoteStore();
        if (json == null || json.trim().isEmpty()) {
            return store;
        }
        try {
            Object parsed = JsonLite.parse(json);
            List<Object> items;
            Map<String, Object> root = null;
            if (parsed instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) parsed;
                root = map;
                items = JsonLite.optArray(root, "notes");
            } else if (parsed instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) parsed;
                items = list;
            } else {
                return store;
            }
            for (Object raw : items) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> item = (Map<String, Object>) raw;
                Note note = new Note();
                note.id = JsonLite.optLong(item, "id", 0L);
                note.createdAt = JsonLite.optLong(item, "createdAt", 0L);
                note.updatedAt = JsonLite.optLong(item, "updatedAt", note.createdAt);
                note.selfDestructAt = JsonLite.optLong(item, "selfDestructAt", 0L);
                note.chatId = JsonLite.optLong(item, "chatId", 0L);
                note.messageId = JsonLite.optLong(item, "messageId", 0L);
                note.title = JsonLite.optString(item, "title", "");
                note.body = JsonLite.optString(item, "body", "");
                note.pinned = JsonLite.optBoolean(item, "pinned", false);
                for (Object tag : JsonLite.optArray(item, "tags")) {
                    if (tag != null) {
                        note.tags.add(String.valueOf(tag));
                    }
                }
                store.add(note);
            }
            if (root != null) {
                long declaredNext = JsonLite.optLong(root, "nextId", 0L);
                if (declaredNext > store.nextId) {
                    store.nextId = declaredNext;
                }
            }
        } catch (RuntimeException ignored) {
            return new NoteStore();
        }
        return store;
    }

    private static boolean hasTag(Note note, String needle) {
        if (note.tags == null) {
            return false;
        }
        for (String tag : note.tags) {
            if (needle.equals(normalizeTag(tag))) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeTag(String tag) {
        return tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
    }
}
