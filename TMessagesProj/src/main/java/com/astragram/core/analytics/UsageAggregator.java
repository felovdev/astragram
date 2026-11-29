package com.astragram.core.analytics;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * In-memory usage statistics for astraGram: per-chat / per-hour / per-weekday aggregation,
 * heatmap, "top hours" ranking, reply-time statistics and retention pruning.
 *
 * <p>The class is deliberately storage agnostic and dependency free: events are plain
 * {@link Event} objects pushed by the caller, all numbers are computed on demand. There is no
 * clock inside — {@code nowMillis} is always an argument, which keeps the result deterministic.</p>
 *
 * <p>Time buckets are computed in the aggregator's {@link TimeZone}. The default constructor
 * uses UTC so unit tests and exports are reproducible; pass a local zone for a user-facing
 * heatmap.</p>
 */
public final class UsageAggregator {

    /** Safety cap: older events are dropped once the buffer grows beyond this size. */
    public static final int MAX_EVENTS = 200000;

    /** An incoming message is only treated as "answered" if the reply comes within a day. */
    public static final long RESPONSE_WINDOW_MILLIS = 24L * 60L * 60L * 1000L;

    public static final int HEATMAP_DAYS = 7;
    public static final int HEATMAP_HOURS = 24;

    private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;
    private static final int SERIALIZATION_VERSION = 1;

    private final List<Event> events = new ArrayList<>();
    private final TimeZone timeZone;

    public UsageAggregator() {
        this(TimeZone.getTimeZone("UTC"));
    }

    public UsageAggregator(TimeZone timeZone) {
        this.timeZone = timeZone == null ? TimeZone.getTimeZone("UTC") : timeZone;
    }

    /* ------------------------------------------------------------------ model */

    /** One usage event: a sent or received message. */
    public static final class Event {
        public long timestamp;
        public long chatId;
        public String chatTitle;
        public String kind;
        public boolean outgoing;
        public int chars;

        public Event() {
            this.kind = "text";
        }

        public Event(long timestamp, long chatId, String chatTitle, String kind,
                     boolean outgoing, int chars) {
            this.timestamp = timestamp;
            this.chatId = chatId;
            this.chatTitle = chatTitle;
            this.kind = kind == null || kind.trim().isEmpty() ? "text" : kind.trim();
            this.outgoing = outgoing;
            this.chars = Math.max(0, chars);
        }
    }

    /** Aggregate counters over every stored event. */
    public static final class Totals {
        public final long messages;
        public final long outgoing;
        public final long incoming;
        public final long chars;
        public final int chats;
        public final long firstMillis;
        public final long lastMillis;
        /** Messages per kind ("text", "photo", ...), sorted by kind. */
        public final Map<String, Integer> byKind;

        Totals(long messages, long outgoing, long incoming, long chars, int chats,
               long firstMillis, long lastMillis, Map<String, Integer> byKind) {
            this.messages = messages;
            this.outgoing = outgoing;
            this.incoming = incoming;
            this.chars = chars;
            this.chats = chats;
            this.firstMillis = firstMillis;
            this.lastMillis = lastMillis;
            this.byKind = Collections.unmodifiableMap(new TreeMap<>(byKind));
        }
    }

    /** Per-chat counters, used for the "top chats" list. */
    public static final class ChatStat {
        public final long chatId;
        public final String chatTitle;
        public final int messages;
        public final int outgoing;
        public final long chars;
        public final long lastMillis;
        /** Share of all messages, 0..1. */
        public final double share;

        ChatStat(long chatId, String chatTitle, int messages, int outgoing, long chars,
                 long lastMillis, double share) {
            this.chatId = chatId;
            this.chatTitle = chatTitle;
            this.messages = messages;
            this.outgoing = outgoing;
            this.chars = chars;
            this.lastMillis = lastMillis;
            this.share = share;
        }
    }

    /** One entry of {@link #topHours()} ranked by message count. */
    public static final class HourCount {
        public final int hour;
        public final int count;

        HourCount(int hour, int count) {
            this.hour = hour;
            this.count = count;
        }
    }

    /** Reply latency statistics for consecutive "incoming -> outgoing" pairs. */
    public static final class ResponseStats {
        public final int pairs;
        public final long medianMillis;
        public final long p90Millis;
        public final long avgMillis;
        public final long minMillis;
        public final long maxMillis;

        ResponseStats(int pairs, long medianMillis, long p90Millis, long avgMillis,
                      long minMillis, long maxMillis) {
            this.pairs = pairs;
            this.medianMillis = medianMillis;
            this.p90Millis = p90Millis;
            this.avgMillis = avgMillis;
            this.minMillis = minMillis;
            this.maxMillis = maxMillis;
        }

        public double medianSeconds() {
            return medianMillis / 1000.0;
        }

        public double p90Seconds() {
            return p90Millis / 1000.0;
        }
    }

    /* ------------------------------------------------------------------ input */

    /**
     * Adds an event. {@code null} is ignored. Negative character counts are clamped to zero and
     * an unknown kind becomes {@code "text"}.
     */
    public void add(Event event) {
        if (event == null) {
            return;
        }
        if (event.chars < 0) {
            event.chars = 0;
        }
        if (event.kind == null || event.kind.trim().isEmpty()) {
            event.kind = "text";
        }
        if (event.chatTitle == null) {
            event.chatTitle = "";
        }
        events.add(event);
        int overflow = events.size() - MAX_EVENTS;
        if (overflow > 0) {
            events.subList(0, overflow).clear();
        }
    }

    public int size() {
        return events.size();
    }

    public boolean isEmpty() {
        return events.isEmpty();
    }

    public void clear() {
        events.clear();
    }

    public TimeZone timeZone() {
        return timeZone;
    }

    /** Defensive copy of the stored events, in insertion order. */
    public List<Event> events() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    /* -------------------------------------------------------------- aggregates */

    public Totals totals() {
        long messages = 0;
        long outgoing = 0;
        long chars = 0;
        long first = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        Set<Long> chatIds = new HashSet<>();
        Map<String, Integer> byKind = new TreeMap<>();
        for (Event event : events) {
            messages++;
            if (event.outgoing) {
                outgoing++;
            }
            chars += Math.max(0, event.chars);
            first = Math.min(first, event.timestamp);
            last = Math.max(last, event.timestamp);
            chatIds.add(event.chatId);
            String kind = event.kind == null || event.kind.trim().isEmpty() ? "text" : event.kind;
            Integer count = byKind.get(kind);
            byKind.put(kind, count == null ? 1 : count + 1);
        }
        if (messages == 0) {
            first = 0;
            last = 0;
        }
        return new Totals(messages, outgoing, messages - outgoing, chars, chatIds.size(),
                first, last, byKind);
    }

    /**
     * Chat ranking, biggest first. Ties are broken by character count (descending) and then by
     * chat id (ascending) so the order is stable.
     *
     * @param limit maximum number of chats; values {@code <= 0} return every chat
     */
    public List<ChatStat> perChat(int limit) {
        final Map<Long, ChatAgg> aggregates = new LinkedHashMap<>();
        long totalMessages = 0;
        for (Event event : events) {
            ChatAgg agg = aggregates.get(event.chatId);
            if (agg == null) {
                agg = new ChatAgg();
                agg.chatId = event.chatId;
                aggregates.put(event.chatId, agg);
            }
            agg.messages++;
            totalMessages++;
            if (event.outgoing) {
                agg.outgoing++;
            }
            agg.chars += Math.max(0, event.chars);
            agg.lastMillis = Math.max(agg.lastMillis, event.timestamp);
            if (event.chatTitle != null && !event.chatTitle.trim().isEmpty()) {
                agg.title = event.chatTitle;
            }
        }
        List<ChatAgg> sorted = new ArrayList<>(aggregates.values());
        Collections.sort(sorted, new Comparator<ChatAgg>() {
            @Override
            public int compare(ChatAgg a, ChatAgg b) {
                if (a.messages != b.messages) {
                    return b.messages - a.messages;
                }
                if (a.chars != b.chars) {
                    return a.chars < b.chars ? 1 : -1;
                }
                return a.chatId < b.chatId ? -1 : (a.chatId == b.chatId ? 0 : 1);
            }
        });
        List<ChatStat> result = new ArrayList<>();
        for (ChatAgg agg : sorted) {
            if (limit > 0 && result.size() >= limit) {
                break;
            }
            double share = totalMessages == 0 ? 0.0 : agg.messages / (double) totalMessages;
            result.add(new ChatStat(agg.chatId, agg.title, agg.messages, agg.outgoing,
                    agg.chars, agg.lastMillis, share));
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Activity heatmap: {@code [7][24]}, day index 0 = Monday ... 6 = Sunday, hour 0..23 in the
     * aggregator time zone. Never {@code null}, always exactly 7x24 cells.
     */
    public int[][] heatmap() {
        int[][] result = new int[HEATMAP_DAYS][HEATMAP_HOURS];
        Calendar calendar = Calendar.getInstance(timeZone);
        for (Event event : events) {
            calendar.setTimeInMillis(event.timestamp);
            int day = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int hour = calendar.get(Calendar.HOUR_OF_DAY);
            result[day][hour]++;
        }
        return result;
    }

    /** Hours with at least one message, most active first; ties by hour ascending. */
    public List<HourCount> topHours() {
        int[] counts = new int[HEATMAP_HOURS];
        Calendar calendar = Calendar.getInstance(timeZone);
        for (Event event : events) {
            calendar.setTimeInMillis(event.timestamp);
            counts[calendar.get(Calendar.HOUR_OF_DAY)]++;
        }
        List<HourCount> result = new ArrayList<>();
        for (int hour = 0; hour < HEATMAP_HOURS; hour++) {
            if (counts[hour] > 0) {
                result.add(new HourCount(hour, counts[hour]));
            }
        }
        Collections.sort(result, new Comparator<HourCount>() {
            @Override
            public int compare(HourCount a, HourCount b) {
                if (a.count != b.count) {
                    return b.count - a.count;
                }
                return a.hour - b.hour;
            }
        });
        return Collections.unmodifiableList(result);
    }

    /**
     * Reply latency for consecutive incoming -> outgoing pairs in the same chat, bounded by
     * {@link #RESPONSE_WINDOW_MILLIS}. The incoming message is consumed by the first outgoing
     * one, so a burst of replies is not counted twice. Percentiles use nearest-rank; for an
     * empty sample every value is zero (never NaN).
     */
    public ResponseStats responseStats() {
        List<Event> sorted = new ArrayList<>(events);
        Collections.sort(sorted, new Comparator<Event>() {
            @Override
            public int compare(Event a, Event b) {
                return a.timestamp < b.timestamp ? -1 : (a.timestamp == b.timestamp ? 0 : 1);
            }
        });
        Map<Long, Long> pendings = new LinkedHashMap<>();
        List<Long> deltas = new ArrayList<>();
        for (Event event : sorted) {
            if (!event.outgoing) {
                pendings.put(event.chatId, event.timestamp);
                continue;
            }
            Long incomingAt = pendings.remove(event.chatId);
            if (incomingAt == null) {
                continue;
            }
            long delta = event.timestamp - incomingAt;
            if (delta >= 0 && delta <= RESPONSE_WINDOW_MILLIS) {
                deltas.add(delta);
            }
        }
        if (deltas.isEmpty()) {
            return new ResponseStats(0, 0, 0, 0, 0, 0);
        }
        Collections.sort(deltas);
        long[] values = new long[deltas.size()];
        long sum = 0;
        for (int i = 0; i < values.length; i++) {
            values[i] = deltas.get(i);
            sum += values[i];
        }
        long median;
        if ((values.length & 1) == 1) {
            median = values[values.length / 2];
        } else {
            int mid = values.length / 2;
            median = values[mid - 1] + (values[mid] - values[mid - 1]) / 2;
        }
        long p90 = percentile(values, 0.90);
        long avg = sum / values.length;
        return new ResponseStats(values.length, median, p90, avg, values[0],
                values[values.length - 1]);
    }

    private static long percentile(long[] sortedValues, double percentile) {
        if (sortedValues.length == 0) {
            return 0;
        }
        double p = Math.max(0.0, Math.min(1.0, percentile));
        int rank = (int) Math.ceil(p * sortedValues.length);
        int index = Math.max(0, Math.min(sortedValues.length - 1, rank - 1));
        return sortedValues[index];
    }

    /**
     * Removes events older than {@code retentionDays} relative to {@code nowMillis}.
     *
     * @return number of removed events; {@code retentionDays <= 0} disables pruning
     */
    public int prune(long nowMillis, int retentionDays) {
        if (retentionDays <= 0) {
            return 0;
        }
        long cutoff = nowMillis - retentionDays * DAY_MILLIS;
        int removed = 0;
        Iterator<Event> iterator = events.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().timestamp < cutoff) {
                iterator.remove();
                removed++;
            }
        }
        return removed;
    }

    /* ---------------------------------------------------------- serialization */

    /** JSON snapshot via {@link JsonLite}; event order is preserved. */
    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", SERIALIZATION_VERSION);
        root.put("tz", timeZone.getID());
        List<Object> list = new ArrayList<>();
        for (Event event : events) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("ts", event.timestamp);
            map.put("chatId", event.chatId);
            map.put("title", event.chatTitle == null ? "" : event.chatTitle);
            map.put("kind", event.kind == null ? "text" : event.kind);
            map.put("out", event.outgoing);
            map.put("chars", event.chars);
            list.add(map);
        }
        root.put("events", list);
        return JsonLite.stringify(root);
    }

    /**
     * Tolerant parser: malformed JSON, missing fields and non-object entries are skipped instead
     * of throwing. The returned aggregator is empty when nothing usable was found.
     */
    public static UsageAggregator deserialize(String json) {
        if (Strings.isBlank(json)) {
            return new UsageAggregator();
        }
        Map<String, Object> root;
        try {
            root = JsonLite.parseObject(json);
        } catch (RuntimeException e) {
            return new UsageAggregator();
        }
        String tzId = JsonLite.optString(root, "tz", "");
        UsageAggregator aggregator = Strings.isBlank(tzId)
                ? new UsageAggregator()
                : new UsageAggregator(TimeZone.getTimeZone(tzId));
        List<Object> rawEvents = JsonLite.optArray(root, "events");
        for (Object value : rawEvents) {
            if (!(value instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) value;
            Event event = new Event();
            event.timestamp = JsonLite.optLong(map, "ts", 0L);
            event.chatId = JsonLite.optLong(map, "chatId", 0L);
            event.chatTitle = JsonLite.optString(map, "title", "");
            event.kind = JsonLite.optString(map, "kind", "text");
            event.outgoing = JsonLite.optBoolean(map, "out", false);
            event.chars = Math.max(0, JsonLite.optInt(map, "chars", 0));
            aggregator.events.add(event);
        }
        int overflow = aggregator.events.size() - MAX_EVENTS;
        if (overflow > 0) {
            aggregator.events.subList(0, overflow).clear();
        }
        return aggregator;
    }

    /* ------------------------------------------------------------------ helper */

    private static final class ChatAgg {
        long chatId;
        String title = "";
        int messages;
        int outgoing;
        long chars;
        long lastMillis;
    }
}
