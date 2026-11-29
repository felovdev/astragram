package com.astragram.core.tasks;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * In-memory task store with stable sequential ids and JSON (de)serialisation.
 *
 * <p>Ids are assigned by the store and are never reused: they survive a
 * {@link #serialize()}/{@link #deserialize(String)} round-trip, so UI selections and notification
 * references stay valid after the app restarts.</p>
 */
public final class TaskStore {

    public static final int MAX_TASKS = 5000;

    /** A single task. Public fields: the store works with plain entity objects. */
    public static final class Task {
        public long id;
        public long createdAt;
        public long dueAt;
        public long chatId;
        public long messageId;
        public String title;
        public String note;
        public String tag;
        public boolean done;
        public int priority;

        public Task() {
            this.title = "";
            this.note = "";
            this.tag = "";
        }

        public Task(String title, long dueAt, long createdAt) {
            this();
            this.title = title == null ? "" : title;
            this.dueAt = dueAt;
            this.createdAt = createdAt;
        }

        public Task copy() {
            Task t = new Task();
            t.id = id;
            t.createdAt = createdAt;
            t.dueAt = dueAt;
            t.chatId = chatId;
            t.messageId = messageId;
            t.title = title;
            t.note = note;
            t.tag = tag;
            t.done = done;
            t.priority = priority;
            return t;
        }

        @Override
        public String toString() {
            return "Task{" + id + ", '" + title + "', due=" + dueAt + ", done=" + done
                    + ", priority=" + priority + "}";
        }
    }

    private static final Comparator<Task> ORDER = new Comparator<Task>() {
        @Override
        public int compare(Task a, Task b) {
            long da = a.dueAt > 0 ? a.dueAt : Long.MAX_VALUE;
            long db = b.dueAt > 0 ? b.dueAt : Long.MAX_VALUE;
            if (da != db) {
                return da < db ? -1 : 1;
            }
            if (a.priority != b.priority) {
                return a.priority > b.priority ? -1 : 1;
            }
            if (a.id != b.id) {
                return a.id < b.id ? -1 : 1;
            }
            return 0;
        }
    };

    private final List<Task> tasks = new ArrayList<>();
    private long nextId = 1L;

    public TaskStore() {
    }

    // ------------------------------------------------------------------ mutations

    /** Adds a task, assigning a fresh id when it is not set. Returns the stored task. */
    public Task add(Task task) {
        if (task == null) {
            return null;
        }
        if (tasks.size() >= MAX_TASKS) {
            return null;
        }
        if (task.id <= 0) {
            task.id = nextId++;
        } else if (task.id >= nextId) {
            nextId = task.id + 1;
        }
        if (task.title == null) {
            task.title = "";
        }
        if (task.note == null) {
            task.note = "";
        }
        if (task.tag == null) {
            task.tag = "";
        }
        task.priority = clampPriority(task.priority);
        tasks.add(task);
        return task;
    }

    public Task add(String title, long dueAt, long nowMillis) {
        Task task = new Task(title, dueAt, nowMillis);
        return add(task);
    }

    public Task add(String title, long dueAt, long nowMillis, long chatId, long messageId,
                    int priority, String tag) {
        Task task = new Task(title, dueAt, nowMillis);
        task.chatId = chatId;
        task.messageId = messageId;
        task.priority = priority;
        task.tag = tag == null ? "" : tag;
        return add(task);
    }

    /** Replaces the task with the same id. Returns {@code false} when it is unknown. */
    public boolean update(Task task) {
        if (task == null || task.id <= 0) {
            return false;
        }
        for (int i = 0; i < tasks.size(); i++) {
            if (tasks.get(i).id == task.id) {
                if (task.title == null) {
                    task.title = "";
                }
                if (task.note == null) {
                    task.note = "";
                }
                if (task.tag == null) {
                    task.tag = "";
                }
                task.priority = clampPriority(task.priority);
                tasks.set(i, task);
                return true;
            }
        }
        return false;
    }

    public boolean remove(long id) {
        for (int i = 0; i < tasks.size(); i++) {
            if (tasks.get(i).id == id) {
                tasks.remove(i);
                return true;
            }
        }
        return false;
    }

    public boolean toggle(long id) {
        Task task = get(id);
        if (task == null) {
            return false;
        }
        task.done = !task.done;
        return true;
    }

    public boolean markDone(long id, boolean done) {
        Task task = get(id);
        if (task == null) {
            return false;
        }
        task.done = done;
        return true;
    }

    public void clear() {
        tasks.clear();
        nextId = 1L;
    }

    // ------------------------------------------------------------------ queries

    public Task get(long id) {
        for (Task task : tasks) {
            if (task.id == id) {
                return task;
            }
        }
        return null;
    }

    public int size() {
        return tasks.size();
    }

    public boolean isEmpty() {
        return tasks.isEmpty();
    }

    /** All tasks, sorted by due date (undated last), then priority, then id. */
    public List<Task> all() {
        List<Task> copy = new ArrayList<>(tasks);
        Collections.sort(copy, ORDER);
        return Collections.unmodifiableList(copy);
    }

    /** Not-done tasks due in {@code [now, now + horizon]}. A horizon &lt;= 0 means "no limit". */
    public List<Task> upcoming(long now, long horizonMillis) {
        long until = horizonMillis <= 0 ? Long.MAX_VALUE : safeAdd(now, horizonMillis);
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (task.done || task.dueAt <= 0) {
                continue;
            }
            if (task.dueAt >= now && task.dueAt <= until) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    /** Not-done tasks strictly in the past. */
    public List<Task> overdue(long now) {
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (!task.done && task.dueAt > 0 && task.dueAt < now) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    public List<Task> byChat(long chatId) {
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (task.chatId == chatId) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    public List<Task> byTag(String tag) {
        String needle = Strings.trimLower(tag);
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (needle.isEmpty() || Strings.trimLower(task.tag).equals(needle)) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    /** Case-insensitive substring search over title, note and tag. Blank query returns all. */
    public List<Task> search(String query) {
        String needle = Strings.trimLower(query);
        if (needle.isEmpty()) {
            return all();
        }
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (Strings.trimLower(task.title).contains(needle)
                    || Strings.trimLower(task.note).contains(needle)
                    || Strings.trimLower(task.tag).contains(needle)) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    public List<Task> pending() {
        List<Task> result = new ArrayList<>();
        for (Task task : tasks) {
            if (!task.done) {
                result.add(task);
            }
        }
        Collections.sort(result, ORDER);
        return Collections.unmodifiableList(result);
    }

    // ------------------------------------------------------------------ json

    public String serialize() {
        List<Object> items = new ArrayList<>();
        for (Task task : tasks) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", Long.valueOf(task.id));
            map.put("title", task.title);
            map.put("note", task.note);
            map.put("tag", task.tag);
            map.put("createdAt", Long.valueOf(task.createdAt));
            map.put("dueAt", Long.valueOf(task.dueAt));
            map.put("chatId", Long.valueOf(task.chatId));
            map.put("messageId", Long.valueOf(task.messageId));
            map.put("done", Boolean.valueOf(task.done));
            map.put("priority", Integer.valueOf(task.priority));
            items.add(map);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", Integer.valueOf(1));
        root.put("nextId", Long.valueOf(nextId));
        root.put("tasks", items);
        return JsonLite.stringify(root);
    }

    public static TaskStore deserialize(String json) {
        TaskStore store = new TaskStore();
        if (Strings.isBlank(json)) {
            return store;
        }
        Map<String, Object> root;
        try {
            root = JsonLite.parseObject(json);
        } catch (RuntimeException e) {
            return store;
        }
        long maxId = 0;
        for (Object raw : JsonLite.optArray(root, "tasks")) {
            if (!(raw instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) raw;
            Task task = new Task();
            task.id = JsonLite.optLong(map, "id", 0);
            task.title = sanitize(JsonLite.optString(map, "title", ""));
            task.note = sanitize(JsonLite.optString(map, "note", ""));
            task.tag = sanitize(JsonLite.optString(map, "tag", ""));
            task.createdAt = JsonLite.optLong(map, "createdAt", 0);
            task.dueAt = JsonLite.optLong(map, "dueAt", 0);
            task.chatId = JsonLite.optLong(map, "chatId", 0);
            task.messageId = JsonLite.optLong(map, "messageId", 0);
            task.done = JsonLite.optBoolean(map, "done", false);
            task.priority = clampPriority(JsonLite.optInt(map, "priority", 0));
            if (task.id <= 0) {
                task.id = maxId + 1;
            }
            if (store.tasks.size() >= MAX_TASKS) {
                break;
            }
            store.tasks.add(task);
            if (task.id > maxId) {
                maxId = task.id;
            }
        }
        long persistedNext = JsonLite.optLong(root, "nextId", 1);
        store.nextId = Math.max(Math.max(1L, persistedNext), maxId + 1);
        return store;
    }

    private static String sanitize(String value) {
        // Strip control characters so JSON round-trips stay printable.
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x20 || c == '\n' || c == '\r' || c == '\t') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int clampPriority(int priority) {
        if (priority < 0) {
            return 0;
        }
        return Math.min(priority, 2);
    }

    private static long safeAdd(long a, long b) {
        long result = a + b;
        if (((a ^ result) & (b ^ result)) < 0) {
            return Long.MAX_VALUE;
        }
        return result;
    }

    /** Exposed for UI grouping: stable lowercase tag or {@code ""}. */
    public static String normalizeTag(String tag) {
        return Strings.trimLower(tag).replace(' ', '_');
    }

    static String debugSummary(TaskStore store) {
        if (store == null) {
            return "null";
        }
        return String.format(Locale.ROOT, "TaskStore{tasks=%d, nextId=%d}", store.size(),
                store.nextId);
    }
}
