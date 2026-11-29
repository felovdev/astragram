package com.astragram.core.media;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic FIFO queue for media jobs (transcode, compress, sticker conversion, ...).
 *
 * <p>State machine: {@code QUEUED -> RUNNING -> DONE | FAILED}, with a retry path
 * {@code RUNNING -> QUEUED} while fewer than {@link #MAX_ATTEMPTS} attempts were made. A failed
 * job is moved to the back of the queue, so one broken file cannot starve the rest. There are no
 * threads, timers or clocks here: the caller drives the queue.</p>
 */
public final class MediaJobQueue {

    /** Total attempts per job (initial run + one retry). */
    public static final int MAX_ATTEMPTS = 2;

    private static final int VERSION = 1;

    public enum State {
        QUEUED,
        RUNNING,
        DONE,
        FAILED,
        CANCELLED
    }

    /** One unit of work. */
    public static final class Job {
        public String id;
        public String input;
        public String output;
        public String type;
        public State state;
        public int attempts;
        public long createdAt;

        public Job() {
            this.state = State.QUEUED;
        }

        public Job(String id, String input, String output, String type, long createdAt) {
            this.id = id;
            this.input = input;
            this.output = output;
            this.type = type;
            this.createdAt = createdAt;
            this.state = State.QUEUED;
        }
    }

    private final List<Job> jobs = new ArrayList<>();
    private long nextSequence;

    /**
     * Adds a job at the tail. A blank id is generated ({@code job-N}); a duplicate id is
     * rejected. The job always starts as {@link State#QUEUED}.
     *
     * @return {@code false} for {@code null} or duplicate ids
     */
    public boolean add(Job job) {
        if (job == null) {
            return false;
        }
        String id = job.id == null ? "" : job.id.trim();
        if (id.isEmpty()) {
            do {
                id = "job-" + (++nextSequence);
            } while (find(id) != null);
        } else if (find(id) != null) {
            return false;
        }
        job.id = id;
        job.state = State.QUEUED;
        job.attempts = clampAttempts(job.attempts);
        jobs.add(job);
        return true;
    }

    /** Takes the first queued job, marks it {@link State#RUNNING} and bumps its attempts. */
    public Job next() {
        for (Job job : jobs) {
            if (job.state == State.QUEUED) {
                job.state = State.RUNNING;
                job.attempts = Math.min(MAX_ATTEMPTS, job.attempts + 1);
                return job;
            }
        }
        return null;
    }

    /** Marks a running job as done. */
    public boolean complete(String id) {
        Job job = find(id);
        if (job == null || job.state != State.RUNNING) {
            return false;
        }
        job.state = State.DONE;
        return true;
    }

    /** Marks a running job as done and stores the output path. */
    public boolean complete(String id, String output) {
        if (!complete(id)) {
            return false;
        }
        Job job = find(id);
        if (job != null) {
            job.output = output;
        }
        return true;
    }

    /**
     * Reports a failure. While attempts remain the job is re-queued at the tail; otherwise it
     * becomes {@link State#FAILED}.
     */
    public boolean fail(String id) {
        Job job = find(id);
        if (job == null || job.state != State.RUNNING) {
            return false;
        }
        if (job.attempts < MAX_ATTEMPTS) {
            job.state = State.QUEUED;
            jobs.remove(job);
            jobs.add(job);
        } else {
            job.state = State.FAILED;
        }
        return true;
    }

    /** Cancels a queued or running job. */
    public boolean cancel(String id) {
        Job job = find(id);
        if (job == null || (job.state != State.QUEUED && job.state != State.RUNNING)) {
            return false;
        }
        job.state = State.CANCELLED;
        return true;
    }

    /** Manually re-queues a failed job with a fresh attempt budget. */
    public boolean retry(String id) {
        Job job = find(id);
        if (job == null || job.state != State.FAILED) {
            return false;
        }
        job.state = State.QUEUED;
        job.attempts = 0;
        jobs.remove(job);
        jobs.add(job);
        return true;
    }

    public Job get(String id) {
        return find(id);
    }

    /** Snapshot of all jobs in queue order (immutable copy of the list, live job objects). */
    public List<Job> jobs() {
        return Collections.unmodifiableList(new ArrayList<>(jobs));
    }

    public int size() {
        return jobs.size();
    }

    public int pendingCount() {
        int queued = 0;
        for (Job job : jobs) {
            if (job.state == State.QUEUED) {
                queued++;
            }
        }
        return queued;
    }

    public void clear() {
        jobs.clear();
    }

    /* ---------------------------------------------------------- serialization */

    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", VERSION);
        root.put("nextSequence", nextSequence);
        List<Object> list = new ArrayList<>();
        for (Job job : jobs) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", job.id);
            map.put("input", job.input == null ? "" : job.input);
            map.put("output", job.output == null ? "" : job.output);
            map.put("type", job.type == null ? "" : job.type);
            map.put("state", job.state == null ? State.QUEUED.name() : job.state.name());
            map.put("attempts", job.attempts);
            map.put("createdAt", job.createdAt);
            list.add(map);
        }
        root.put("jobs", list);
        return JsonLite.stringify(root);
    }

    /** Tolerant parser: bad JSON, unknown states and entries without ids are skipped. */
    public static MediaJobQueue deserialize(String json) {
        MediaJobQueue queue = new MediaJobQueue();
        if (Strings.isBlank(json)) {
            return queue;
        }
        Map<String, Object> root;
        try {
            root = JsonLite.parseObject(json);
        } catch (RuntimeException e) {
            return queue;
        }
        queue.nextSequence = Math.max(0L, JsonLite.optLong(root, "nextSequence", 0L));
        for (Object value : JsonLite.optArray(root, "jobs")) {
            if (!(value instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) value;
            String id = JsonLite.optString(map, "id", "").trim();
            if (id.isEmpty() || queue.find(id) != null) {
                continue;
            }
            Job job = new Job();
            job.id = id;
            job.input = JsonLite.optString(map, "input", "");
            job.output = JsonLite.optString(map, "output", "");
            job.type = JsonLite.optString(map, "type", "");
            job.state = parseState(JsonLite.optString(map, "state", State.QUEUED.name()));
            job.attempts = clampAttempts(JsonLite.optInt(map, "attempts", 0));
            job.createdAt = JsonLite.optLong(map, "createdAt", 0L);
            queue.jobs.add(job);
        }
        return queue;
    }

    /* --------------------------------------------------------------- internals */

    private Job find(String id) {
        if (id == null) {
            return null;
        }
        String key = id.trim();
        for (Job job : jobs) {
            if (key.equals(job.id)) {
                return job;
            }
        }
        return null;
    }

    private static State parseState(String name) {
        if (name != null) {
            for (State state : State.values()) {
                if (state.name().equalsIgnoreCase(name.trim())) {
                    return state;
                }
            }
        }
        return State.QUEUED;
    }

    private static int clampAttempts(int attempts) {
        return Math.max(0, Math.min(MAX_ATTEMPTS, attempts));
    }
}
