package com.astragram.core.net;

import com.astragram.core.util.JsonLite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects connection attempts and derives a compact health report: latency percentiles, jitter,
 * packet-loss estimate, per-DC breakdown, a 0..100 score, a verdict and actionable Russian
 * recommendations.
 *
 * <p>The class is intentionally pure: no clocks, no sockets, no threads. Callers pass
 * {@link Attempt} timestamps in milliseconds.</p>
 */
public final class ConnectionDiagnostics {

    /** One connection attempt. Durations are derived from {@code finishedAt - startedAt}. */
    public static final class Attempt {
        public int dcId;
        public long startedAt;
        public long finishedAt;
        public boolean success;

        public Attempt() {
        }

        public Attempt(int dcId, long startedAt, long finishedAt, boolean success) {
            this.dcId = dcId;
            this.startedAt = startedAt;
            this.finishedAt = finishedAt;
            this.success = success;
        }

        /** Attempt duration in milliseconds, never negative. */
        public long duration() {
            return Math.max(0L, finishedAt - startedAt);
        }

        @Override
        public String toString() {
            return "Attempt{dc=" + dcId + ", ms=" + duration() + ", ok=" + success + '}';
        }
    }

    /** Aggregated statistics for one data centre. */
    public static final class DcStats {
        public final int dcId;
        public final int samples;
        public final int failures;
        public final double p50;
        public final double p95;
        public final double loss;

        public DcStats(int dcId, int samples, int failures, double p50, double p95, double loss) {
            this.dcId = dcId;
            this.samples = samples;
            this.failures = failures;
            this.p50 = p50;
            this.p95 = p95;
            this.loss = loss;
        }
    }

    /** Immutable snapshot returned by {@link #summary()}. */
    public static final class Summary {
        public final int samples;
        public final int failures;
        public final double p50;
        public final double p95;
        public final double jitter;
        public final double loss;
        public final int score;
        public final String verdict;
        public final List<String> recommendations;
        public final Map<Integer, DcStats> byDc;

        public Summary(int samples, int failures, double p50, double p95, double jitter, double loss,
                       int score, String verdict, List<String> recommendations,
                       Map<Integer, DcStats> byDc) {
            this.samples = samples;
            this.failures = failures;
            this.p50 = p50;
            this.p95 = p95;
            this.jitter = jitter;
            this.loss = loss;
            this.score = score;
            this.verdict = verdict;
            this.recommendations = Collections.unmodifiableList(new ArrayList<>(recommendations));
            this.byDc = Collections.unmodifiableMap(new LinkedHashMap<>(byDc));
        }

        public boolean isEmpty() {
            return samples == 0;
        }
    }

    private static final int SERIALIZE_VERSION = 1;
    private final List<Attempt> attempts = new ArrayList<>();

    public void record(Attempt attempt) {
        if (attempt != null) {
            attempts.add(attempt);
        }
    }

    public void add(int dcId, long startedAt, long finishedAt, boolean success) {
        record(new Attempt(dcId, startedAt, finishedAt, success));
    }

    public void clear() {
        attempts.clear();
    }

    public int size() {
        return attempts.size();
    }

    public List<Attempt> attempts() {
        return Collections.unmodifiableList(new ArrayList<>(attempts));
    }

    public Summary summary() {
        int total = attempts.size();
        if (total == 0) {
            List<String> tips = new ArrayList<>();
            tips.add("Недостаточно данных: запишите несколько попыток подключения.");
            return new Summary(0, 0, 0.0, 0.0, 0.0, 0.0, 50, "Нет данных", tips,
                    new LinkedHashMap<Integer, DcStats>());
        }

        int failures = 0;
        List<Double> latencies = new ArrayList<>();
        Map<Integer, List<Double>> dcLatencies = new LinkedHashMap<>();
        Map<Integer, Integer> dcFailures = new LinkedHashMap<>();
        Map<Integer, Integer> dcSamples = new LinkedHashMap<>();

        for (Attempt attempt : attempts) {
            int dc = attempt.dcId;
            Integer seen = dcSamples.get(dc);
            dcSamples.put(dc, seen == null ? 1 : seen + 1);
            if (!attempt.success) {
                failures++;
                Integer fail = dcFailures.get(dc);
                dcFailures.put(dc, fail == null ? 1 : fail + 1);
                continue;
            }
            double ms = attempt.duration();
            latencies.add(ms);
            List<Double> bucket = dcLatencies.get(dc);
            if (bucket == null) {
                bucket = new ArrayList<>();
                dcLatencies.put(dc, bucket);
            }
            bucket.add(ms);
        }

        double p50 = percentile(latencies, 50);
        double p95 = percentile(latencies, 95);
        double jitter = jitter(latencies);
        double loss = (double) failures / (double) total;

        List<Integer> dcIds = new ArrayList<>(dcSamples.keySet());
        Collections.sort(dcIds);
        Map<Integer, DcStats> byDc = new LinkedHashMap<>();
        for (Integer dcId : dcIds) {
            List<Double> bucket = dcLatencies.get(dcId);
            if (bucket == null) {
                bucket = new ArrayList<>();
            }
            int fail = dcFailures.containsKey(dcId) ? dcFailures.get(dcId) : 0;
            int count = dcSamples.get(dcId);
            byDc.put(dcId, new DcStats(dcId, count, fail, percentile(bucket, 50),
                    percentile(bucket, 95), (double) fail / (double) count));
        }

        int score = score(loss, p50, p95, jitter);
        String verdict = verdict(score);
        List<String> recommendations = recommendations(loss, p50, p95, jitter, failures, total, byDc);
        return new Summary(total, failures, round1(p50), round1(p95), round1(jitter), round3(loss),
                score, verdict, recommendations, byDc);
    }

    /**
     * Nearest-rank percentile: the smallest value such that at least {@code p}% of samples are
     * less than or equal to it. Empty input yields {@code 0}.
     */
    static double percentile(List<Double> values, double p) {
        if (values == null || values.isEmpty()) {
            return 0.0;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        double clamped = Math.max(0.0, Math.min(100.0, p));
        int rank = (int) Math.ceil(clamped / 100.0 * sorted.size());
        if (rank < 1) {
            rank = 1;
        }
        return sorted.get(rank - 1);
    }

    /** Mean absolute difference between consecutive successful latencies. */
    static double jitter(List<Double> values) {
        if (values == null || values.size() < 2) {
            return 0.0;
        }
        double sum = 0.0;
        int count = 0;
        for (int i = 1; i < values.size(); i++) {
            sum += Math.abs(values.get(i) - values.get(i - 1));
            count++;
        }
        return count == 0 ? 0.0 : sum / count;
    }

    private static int score(double loss, double p50, double p95, double jitter) {
        double penalty = 0.0;
        penalty += Math.min(90.0, loss * 90.0);
        penalty += p50Penalty(p50);
        penalty += p95Penalty(p95);
        penalty += jitterPenalty(jitter);
        int result = (int) Math.round(100.0 - penalty);
        return Math.max(0, Math.min(100, result));
    }

    private static double p50Penalty(double p50) {
        if (p50 <= 80) {
            return 0.0;
        }
        if (p50 <= 200) {
            return (p50 - 80) / 120.0 * 10.0;
        }
        if (p50 <= 500) {
            return 10.0 + (p50 - 200) / 300.0 * 15.0;
        }
        return Math.min(35.0, 25.0 + (p50 - 500) / 200.0 * 10.0);
    }

    private static double p95Penalty(double p95) {
        if (p95 <= 150) {
            return 0.0;
        }
        if (p95 <= 500) {
            return (p95 - 150) / 350.0 * 10.0;
        }
        return Math.min(20.0, 10.0 + (p95 - 500) / 500.0 * 10.0);
    }

    private static double jitterPenalty(double jitter) {
        if (jitter <= 30) {
            return 0.0;
        }
        if (jitter <= 100) {
            return (jitter - 30) / 70.0 * 8.0;
        }
        return Math.min(15.0, 8.0 + (jitter - 100) / 200.0 * 7.0);
    }

    private static String verdict(int score) {
        if (score >= 85) {
            return "Отлично";
        }
        if (score >= 70) {
            return "Хорошо";
        }
        if (score >= 50) {
            return "Средне";
        }
        if (score >= 30) {
            return "Плохо";
        }
        return "Критично";
    }

    private static List<String> recommendations(double loss, double p50, double p95, double jitter,
                                               int failures, int total, Map<Integer, DcStats> byDc) {
        List<String> tips = new ArrayList<>();
        if (loss > 0.2) {
            tips.add("Высокие потери пакетов: смените сеть или включите резервный прокси.");
        } else if (loss > 0.05) {
            tips.add("Заметны потери пакетов: проверьте стабильность Wi-Fi/мобильной сети.");
        }
        if (p50 > 500) {
            tips.add("Высокая средняя задержка: выберите ближайший дата-центр или другой маршрут.");
        } else if (p95 > 800) {
            tips.add("Высокая задержка p95: канал периодически перегружен.");
        }
        if (jitter > 100) {
            tips.add("Высокий джиттер: возможны обрывы звонков и медиа, попробуйте другой прокси.");
        }
        for (DcStats stats : byDc.values()) {
            if (stats.failures > 0 && stats.loss >= 0.5) {
                tips.add("Дата-центр DC" + stats.dcId + " часто недоступен: исключите его из пула.");
            }
        }
        if (tips.isEmpty()) {
            if (failures == 0 && total > 0) {
                tips.add("Соединение стабильно, вмешательство не требуется.");
            } else {
                tips.add("Соединение в целом рабочее; следите за задержкой при пиковых нагрузках.");
            }
        }
        return tips;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    /** Serializes attempts as a small versioned JSON document. */
    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", SERIALIZE_VERSION);
        List<Object> array = new ArrayList<>();
        for (Attempt attempt : attempts) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("dc", attempt.dcId);
            item.put("start", attempt.startedAt);
            item.put("finish", attempt.finishedAt);
            item.put("success", attempt.success);
            array.add(item);
        }
        root.put("attempts", array);
        return JsonLite.stringify(root);
    }

    /** Tolerant deserializer: malformed input yields an empty instance, never an exception. */
    public static ConnectionDiagnostics deserialize(String json) {
        ConnectionDiagnostics result = new ConnectionDiagnostics();
        if (json == null || json.trim().isEmpty()) {
            return result;
        }
        try {
            Map<String, Object> root = JsonLite.parseObject(json);
            List<Object> items = JsonLite.optArray(root, "attempts");
            for (Object raw : items) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> item = (Map<String, Object>) raw;
                int dc = JsonLite.optInt(item, "dc", 0);
                long start = JsonLite.optLong(item, "start", 0L);
                long finish = JsonLite.optLong(item, "finish", start);
                boolean success = JsonLite.optBoolean(item, "success", false);
                result.record(new Attempt(dc, start, finish, success));
            }
        } catch (RuntimeException ignored) {
            return new ConnectionDiagnostics();
        }
        return result;
    }
}
