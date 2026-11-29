package com.astragram.tests.analytics;

import com.astragram.core.analytics.CachePolicyEngine;
import com.astragram.core.analytics.DigitalFootprintReport;
import com.astragram.core.analytics.MediaDeduplicator;
import com.astragram.core.analytics.SpamDetector;
import com.astragram.core.analytics.ToxicityAnalyzer;
import com.astragram.core.analytics.UsageAggregator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * Assertion based tests for {@code com.astragram.core.analytics}.
 * Run: {@code java -cp <classes> com.astragram.tests.analytics.PackTests}
 */
public final class PackTests {

    private static final long DAY = 24L * 60L * 60L * 1000L;

    private static int passed;
    private static int failed;

    private PackTests() {
    }

    public static void main(String[] args) {
        usageEmpty();
        usageAggregates();
        usageHeatmap();
        usageResponse();
        usagePrune();
        usageSerialization();
        usageRobustness();
        toxicityBasics();
        toxicityTension();
        spamHeuristics();
        footprintReport();
        cachePolicy();
        deduplication();

        System.out.println();
        System.out.println("analytics: PASS " + passed + ", FAIL " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    /* ------------------------------------------------------------------ usage */

    private static void usageEmpty() {
        UsageAggregator agg = new UsageAggregator();
        UsageAggregator.Totals totals = agg.totals();
        check(totals.messages == 0, "empty totals.messages");
        check(totals.chats == 0, "empty totals.chats");
        check(totals.byKind.isEmpty(), "empty totals.byKind");
        check(agg.perChat(0).isEmpty(), "empty perChat");
        check(agg.topHours().isEmpty(), "empty topHours");
        check(agg.responseStats().pairs == 0, "empty response pairs");
        check(agg.responseStats().medianSeconds() == 0.0, "empty median is zero");
        check(!Double.isNaN(agg.responseStats().medianSeconds()), "empty median not NaN");
        check(!Double.isNaN(agg.responseStats().p90Seconds()), "empty p90 not NaN");
        check(agg.heatmap().length == 7, "empty heatmap days");
        check(agg.heatmap()[0].length == 24, "empty heatmap hours");
        check(agg.prune(System.currentTimeMillis(), 7) == 0, "prune empty returns 0");
        check(agg.size() == 0, "empty size");
        check(agg.isEmpty(), "empty isEmpty");
    }

    private static UsageAggregator buildSample() {
        UsageAggregator agg = new UsageAggregator(TimeZone.getTimeZone("UTC"));
        agg.add(event(utc(2026, 1, 5, 10, 0), 1, "Работа", true, 100));
        agg.add(event(utc(2026, 1, 5, 10, 4), 1, "Работа", false, 50));
        agg.add(event(utc(2026, 1, 5, 10, 4, 30), 1, "Работа", true, 40));
        agg.add(event(utc(2026, 1, 6, 23, 30), 2, "Друзья", false, 10));
        agg.add(event(utc(2026, 1, 7, 9, 0), 2, "Друзья", false, 20));
        agg.add(event(utc(2026, 1, 7, 9, 10), 2, "Друзья", true, 30));
        agg.add(event(utc(2025, 12, 1, 12, 0), 1, "Работа", false, 5));
        agg.add(event(utc(2026, 1, 11, 18, 0), 3, "Семья", false, 10));
        return agg;
    }

    private static void usageAggregates() {
        UsageAggregator agg = buildSample();
        UsageAggregator.Totals totals = agg.totals();
        checkEquals(8, totals.messages, "totals.messages");
        checkEquals(3, totals.outgoing, "totals.outgoing");
        checkEquals(5, totals.incoming, "totals.incoming");
        checkEquals(265, totals.chars, "totals.chars");
        checkEquals(3, totals.chats, "totals.chats");
        checkEquals(8, totals.byKind.get("text").intValue(), "totals.byKind.text");
        checkEquals(utc(2025, 12, 1, 12, 0), totals.firstMillis, "totals.firstMillis");
        checkEquals(utc(2026, 1, 11, 18, 0), totals.lastMillis, "totals.lastMillis");

        List<UsageAggregator.ChatStat> chats = agg.perChat(0);
        checkEquals(3, chats.size(), "perChat all size");
        checkEquals(1, chats.get(0).chatId, "perChat first chat id");
        checkEquals(4, chats.get(0).messages, "perChat first messages");
        check("Работа".equals(chats.get(0).chatTitle), "perChat first title");
        check(Math.abs(chats.get(0).share - 0.5) < 1e-9, "perChat first share");
        check(chats.get(0).messages >= chats.get(1).messages, "perChat sorted by messages");
        checkEquals(1, agg.perChat(1).size(), "perChat limit 1");
        check(agg.perChat(-5).size() == 3, "perChat negative limit returns all");

        List<UsageAggregator.HourCount> hours = agg.topHours();
        checkEquals(10, hours.get(0).hour, "topHours first hour");
        checkEquals(3, hours.get(0).count, "topHours first count");
        checkEquals(5, hours.size(), "topHours distinct hours");
        for (int i = 1; i < hours.size(); i++) {
            check(hours.get(i - 1).count >= hours.get(i).count, "topHours sorted at " + i);
        }
    }

    private static void usageHeatmap() {
        UsageAggregator agg = buildSample();
        int[][] heatmap = agg.heatmap();
        checkEquals(7, heatmap.length, "heatmap rows");
        for (int day = 0; day < heatmap.length; day++) {
            checkEquals(24, heatmap[day].length, "heatmap cols day " + day);
            for (int hour = 0; hour < heatmap[day].length; hour++) {
                check(heatmap[day][hour] >= 0, "heatmap cell non-negative " + day + "/" + hour);
            }
        }
        checkEquals(3, heatmap[0][10], "heatmap monday 10:00");
        checkEquals(1, heatmap[1][23], "heatmap tuesday 23:00");
        checkEquals(2, heatmap[2][9], "heatmap wednesday 09:00");
        checkEquals(1, heatmap[6][18], "heatmap sunday 18:00");
        checkEquals(0, heatmap[5][0], "heatmap saturday empty");
    }

    private static void usageResponse() {
        UsageAggregator agg = buildSample();
        UsageAggregator.ResponseStats stats = agg.responseStats();
        checkEquals(2, stats.pairs, "response pairs");
        checkEquals(315000L, stats.medianMillis, "response median");
        checkEquals(600000L, stats.p90Millis, "response p90");
        checkEquals(315000L, stats.avgMillis, "response avg");
        checkEquals(30000L, stats.minMillis, "response min");
        checkEquals(600000L, stats.maxMillis, "response max");
        check(stats.medianSeconds() == 315.0, "response median seconds");

        UsageAggregator exact = new UsageAggregator(TimeZone.getTimeZone("UTC"));
        long start = utc(2026, 2, 1, 12, 0);
        exact.add(event(start, 7, "a", false, 1));
        exact.add(event(start + 24L * 60L * 60L * 1000L, 7, "a", true, 1));
        checkEquals(1, exact.responseStats().pairs, "24h boundary counts");

        UsageAggregator late = new UsageAggregator(TimeZone.getTimeZone("UTC"));
        late.add(event(start, 7, "a", false, 1));
        late.add(event(start + 24L * 60L * 60L * 1000L + 1L, 7, "a", true, 1));
        checkEquals(0, late.responseStats().pairs, "over 24h ignored");

        UsageAggregator consecutive = new UsageAggregator(TimeZone.getTimeZone("UTC"));
        consecutive.add(event(start, 9, "c", false, 1));
        consecutive.add(event(start + 5000L, 9, "c", false, 1));
        consecutive.add(event(start + 15000L, 9, "c", true, 1));
        checkEquals(1, consecutive.responseStats().pairs, "only last incoming answered");
        checkEquals(10000L, consecutive.responseStats().medianMillis,
                "consecutive incoming uses the latest one");

        UsageAggregator noIncoming = new UsageAggregator(TimeZone.getTimeZone("UTC"));
        noIncoming.add(event(start, 9, "c", true, 1));
        checkEquals(0, noIncoming.responseStats().pairs, "outgoing without incoming ignored");
    }

    private static void usagePrune() {
        UsageAggregator agg = buildSample();
        long now = utc(2026, 1, 8, 0, 0);
        checkEquals(0, agg.prune(now, 0), "retention 0 disables pruning");
        checkEquals(0, agg.prune(now, -10), "negative retention disables pruning");
        checkEquals(8, agg.size(), "nothing pruned for non-positive retention");
        checkEquals(1, agg.prune(now, 7), "one old event pruned");
        checkEquals(7, agg.size(), "size after prune");
        checkEquals(7, agg.totals().messages, "totals after prune");
        checkEquals(260, agg.totals().chars, "chars after prune");
        checkEquals(2, agg.responseStats().pairs, "pairs survive prune");
        checkEquals(4, agg.topHours().size(), "topHours after prune");
    }

    private static void usageSerialization() {
        UsageAggregator original = buildSample();
        String json = original.serialize();
        check(json != null && json.length() > 10, "serialize produces json");
        UsageAggregator copy = UsageAggregator.deserialize(json);
        checkEquals(original.size(), copy.size(), "roundtrip size");
        checkEquals(original.totals().messages, copy.totals().messages, "roundtrip messages");
        checkEquals(original.totals().chars, copy.totals().chars, "roundtrip chars");
        checkEquals(original.totals().firstMillis, copy.totals().firstMillis, "roundtrip first");
        checkEquals(original.responseStats().medianMillis, copy.responseStats().medianMillis,
                "roundtrip median");
        checkEquals(original.heatmap()[0][10], copy.heatmap()[0][10], "roundtrip heatmap");
        checkEquals(original.perChat(1).get(0).chatId, copy.perChat(1).get(0).chatId,
                "roundtrip perChat");
        check("Цитата \"кавычки\" и перенос\nстроки".equals(roundtripTitle("Цитата \"кавычки\" и перенос\nстроки")),
                "roundtrip escapes title");
    }

    private static String roundtripTitle(String title) {
        UsageAggregator agg = new UsageAggregator();
        agg.add(new UsageAggregator.Event(1000L, 5L, title, "text", false, 3));
        UsageAggregator copy = UsageAggregator.deserialize(agg.serialize());
        return copy.perChat(1).get(0).chatTitle;
    }

    private static void usageRobustness() {
        UsageAggregator agg = new UsageAggregator();
        agg.add(null);
        check(agg.isEmpty(), "add(null) ignored");
        UsageAggregator.Event bad = new UsageAggregator.Event();
        bad.timestamp = 5000L;
        bad.chatId = 42L;
        bad.kind = null;
        bad.chars = -100;
        agg.add(bad);
        checkEquals(1, agg.size(), "bad event added");
        checkEquals(0, agg.totals().chars, "negative chars clamped");
        checkEquals(1, agg.totals().byKind.get("text").intValue(), "null kind normalized");

        String[] garbage = {null, "", "   ", "not json", "{", "[]", "{\"events\":[1,2,3]}",
                "{\"events\":\"nope\"}"};
        for (String value : garbage) {
            UsageAggregator parsed = UsageAggregator.deserialize(value);
            check(parsed.size() == 0, "garbage deserialize is empty: " + value);
            check(parsed.heatmap().length == 7, "garbage heatmap valid: " + value);
        }
        UsageAggregator partial = UsageAggregator.deserialize(
                "{\"events\":[{\"ts\":1000,\"chatId\":1,\"out\":true,\"chars\":4}]}");
        checkEquals(1, partial.size(), "partial event parsed");
        check(partial.totals().byKind.containsKey("text"), "missing kind defaults to text");
        check(partial.heatmap().length == 7, "partial heatmap valid");
    }

    /* -------------------------------------------------------------- toxicity */

    private static void toxicityBasics() {
        ToxicityAnalyzer.Result empty = ToxicityAnalyzer.analyze(null);
        check(empty.toxicity == 0.0, "null toxicity 0");
        check(empty.aggression == 0.0, "null aggression 0");
        check(empty.confidence == 0.0, "null confidence 0");
        check(!empty.toxic, "null not toxic");
        check(empty.categories.isEmpty(), "null categories empty");
        check(empty.matches.isEmpty(), "null matches empty");

        ToxicityAnalyzer.Result blank = ToxicityAnalyzer.analyze("   \n\t ");
        check(blank.toxicity == 0.0 && !blank.toxic, "blank not toxic");

        ToxicityAnalyzer.Result calm = ToxicityAnalyzer.analyze(
                "Привет! Созвонимся в 15:00, скинь, пожалуйста, презентацию.");
        check(!calm.toxic, "calm not toxic");
        check(calm.toxicity < 0.2, "calm low toxicity: " + calm.toxicity);
        check(calm.toxicity >= 0.0 && calm.aggression >= 0.0, "calm non-negative");
        check(calm.toxicity <= 1.0 && calm.aggression <= 1.0, "calm bounded");
        check(calm.confidence > 0.0 && calm.confidence <= 1.0, "calm confidence bounded");

        ToxicityAnalyzer.Result insult = ToxicityAnalyzer.analyze("Ты дурак и идиот");
        check(insult.toxic, "insult is toxic");
        check(insult.toxicity >= 0.5, "insult toxicity high: " + insult.toxicity);
        check(insult.categories.contains("insult"), "insult category");
        check(insult.categories.contains("personal_attack"), "insult personal attack category");
        check(!insult.matches.isEmpty(), "insult matches non-empty");

        ToxicityAnalyzer.Result englishInsult = ToxicityAnalyzer.analyze("You're an idiot");
        check(englishInsult.toxic, "english insult is toxic");
        check(englishInsult.categories.contains("personal_attack"), "english personal attack");

        ToxicityAnalyzer.Result threat = ToxicityAnalyzer.analyze("I will kill you");
        check(threat.toxic, "threat is toxic");
        check(threat.toxicity >= 0.5, "threat toxicity high: " + threat.toxicity);
        check(threat.aggression >= 0.4, "threat aggression high: " + threat.aggression);
        check(threat.categories.contains("threat"), "threat category");

        ToxicityAnalyzer.Result caps = ToxicityAnalyzer.analyze("ЗАТКНИСЬ!!! ТЫ ТУПОЙ!!!");
        check(caps.toxic, "caps aggression toxic");
        check(caps.categories.contains("caps"), "caps category");
        check(caps.categories.contains("aggression"), "aggression category");
        check(caps.categories.contains("exclamation"), "exclamation category");

        String[] junk = {"!!!???)))", "😀😀😀😀", "ааааааааааааааааааа",
                "Lorem ipsum dolor sit amet", "1234567890", "SELECT * FROM users; DROP TABLE"};
        for (String value : junk) {
            ToxicityAnalyzer.Result result = ToxicityAnalyzer.analyze(value);
            check(result.toxicity >= 0.0 && result.toxicity <= 1.0, "junk toxicity bounded: " + value);
            check(result.aggression >= 0.0 && result.aggression <= 1.0, "junk aggression bounded");
            check(!Double.isNaN(result.toxicity), "junk toxicity not NaN");
            check(!Double.isNaN(result.confidence), "junk confidence not NaN");
        }
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 4000; i++) {
            huge.append("оченьдлинныйтекст ");
        }
        ToxicityAnalyzer.Result longResult = ToxicityAnalyzer.analyze(huge.toString());
        check(longResult.toxicity <= 1.0, "long text bounded");
    }

    private static void toxicityTension() {
        checkEquals(0.0, ToxicityAnalyzer.conversationTension(null), "tension null");
        checkEquals(0.0, ToxicityAnalyzer.conversationTension(new ArrayList<String>()), "tension empty");
        double calm = ToxicityAnalyzer.conversationTension(Arrays.asList(
                "Привет", "Как дела?", "Хорошо, спасибо", "До встречи в офисе"));
        double hot = ToxicityAnalyzer.conversationTension(Arrays.asList(
                "Привет", "Ты дурак", "Заткнись, идиот", "Я тебя убью"));
        check(calm >= 0.0 && calm <= 1.0, "calm tension bounded");
        check(hot >= 0.0 && hot <= 1.0, "hot tension bounded");
        check(hot > calm, "hot conversation tension higher");
        check(hot >= 0.3, "hot tension noticeable: " + hot);
        List<String> withNulls = Arrays.asList(null, "", "Привет");
        double safe = ToxicityAnalyzer.conversationTension(withNulls);
        check(safe >= 0.0 && safe <= 1.0 && !Double.isNaN(safe), "tension tolerates nulls");
    }

    /* ------------------------------------------------------------------- spam */

    private static void spamHeuristics() {
        SpamDetector.Result normal = SpamDetector.analyze(
                Arrays.asList("привет", "как дела"), "нормально, спасибо", false, false);
        check(!normal.spam, "normal message not spam");
        check(normal.score < 0.3, "normal score low: " + normal.score);
        check(normal.reasons.isEmpty(), "normal has no reasons");

        String spamText = "ЗАРАБОТОК 50000 В МЕСЯЦ!!! ПЕРЕХОДИ https://promo.example.com/free "
                + "@admin @moder @helper 😀😀😀😀😀";
        SpamDetector.Result spam = SpamDetector.analyze(
                Arrays.asList(spamText, spamText), spamText, true, true);
        check(spam.spam, "spam detected");
        check(spam.score >= SpamDetector.SPAM_THRESHOLD, "spam score above threshold");
        check(spam.score <= 1.0, "spam score bounded");
        check(spam.reasons.size() >= 3, "spam has multiple reasons");
        check(spam.reasons.contains("Пересланное сообщение"), "forwarded reason");
        check(spam.reasons.contains("Новый аккаунт отправителя"), "new account reason");

        SpamDetector.Result repeatOnly = SpamDetector.analyze(
                Collections.singletonList("купи слона"), "купи слона", false, false);
        check(repeatOnly.score >= 0.2, "repeat alone scores");
        check(!repeatOnly.spam, "repeat alone below threshold");

        SpamDetector.Result capsOnly = SpamDetector.analyze(null, "ПРИВЕТ, КАК ДЕЛА?", false, false);
        check(!capsOnly.spam, "caps only not spam");

        SpamDetector.Result emoji = SpamDetector.analyze(null, "😀😀😀😀😀😀😀😀", false, false);
        check(emoji.score >= 0.2, "emoji flood scores");
        check(emoji.score <= 1.0, "emoji flood bounded");

        SpamDetector.Result empty = SpamDetector.analyze(null, "   ", false, false);
        check(empty.score == 0.0 && !empty.spam && empty.reasons.isEmpty(), "blank not spam");
        SpamDetector.Result nullText = SpamDetector.analyze(null, null, false, false);
        check(nullText.score == 0.0 && !nullText.spam, "null text not spam");
        SpamDetector.Result shortOk = SpamDetector.analyze(null, "ок", false, false);
        check(!shortOk.spam, "short acknowledgement not spam");
    }

    /* -------------------------------------------------------------- footprint */

    private static void footprintReport() {
        DigitalFootprintReport.Report empty = DigitalFootprintReport.build(null, true);
        check(empty.riskScore >= 0 && empty.riskScore <= 100, "empty footprint risk bounded");
        check(empty.riskScore < 30, "empty footprint low risk");
        check(empty.text.length() > 50, "empty footprint text present");
        check(empty.text.contains("ЦИФРОВОЙ СЛЕД"), "empty footprint russian heading");
        check(empty.text.contains("Оценка риска"), "empty footprint risk section");
        check(!empty.recommendations.isEmpty(), "empty footprint recommendations");

        DigitalFootprintReport.Input idle = new DigitalFootprintReport.Input();
        DigitalFootprintReport.Report idleReport = DigitalFootprintReport.build(idle, true);
        check(idleReport.riskScore == 0, "zero input risk 0");
        check(idleReport.recommendations.size() >= 2, "zero input still recommends");

        DigitalFootprintReport.Input heavy = new DigitalFootprintReport.Input(
                1000000L, 300000L, 20000L, 50000L, 500L, 5L,
                20L * 1024L * 1024L * 1024L, 100L, 10L, 1000L);
        DigitalFootprintReport.Report heavyReport = DigitalFootprintReport.build(heavy, true);
        check(heavyReport.riskScore >= 70, "heavy footprint high risk: " + heavyReport.riskScore);
        check(heavyReport.riskScore <= 100, "heavy footprint risk cap");
        check(heavyReport.text.contains("высокий"), "heavy footprint high label");
        check(heavyReport.recommendations.size() >= 4, "heavy footprint recommendations");
        check(heavyReport.riskScore > empty.riskScore, "heavy risk above empty");

        DigitalFootprintReport.Report english = DigitalFootprintReport.build(heavy, false);
        check(english.text.contains("DIGITAL FOOTPRINT"), "english heading");
        check(english.text.contains("Risk score"), "english risk section");
        check(english.riskScore == heavyReport.riskScore, "risk independent of language");

        DigitalFootprintReport.Input negative = new DigitalFootprintReport.Input(
                -5L, -1L, -2L, -3L, -4L, -5L, -6L, -7L, -8L, -9L);
        DigitalFootprintReport.Report negativeReport = DigitalFootprintReport.build(negative, true);
        check(negativeReport.riskScore == 0, "negative counters risk 0");
        check(negativeReport.text.length() > 0, "negative counters text present");
    }

    /* ------------------------------------------------------------------ cache */

    private static void cachePolicy() {
        long now = 1_800_000_000_000L;
        List<CachePolicyEngine.Item> items = new ArrayList<>();
        items.add(new CachePolicyEngine.Item("old-plain", 10L, now - 10 * DAY, false));
        items.add(new CachePolicyEngine.Item("old-star", 10L, now - 10 * DAY, true));
        items.add(new CachePolicyEngine.Item("fresh", 10L, now - 1 * DAY, false));

        CachePolicyEngine.Policy keepStars = new CachePolicyEngine.Policy(7, 0, true);
        List<String> evicted = CachePolicyEngine.evict(items, keepStars, now);
        checkEquals(1, evicted.size(), "ttl evicts non-starred");
        check("old-plain".equals(evicted.get(0)), "ttl keeps starred");

        CachePolicyEngine.Policy dropStars = new CachePolicyEngine.Policy(7, 0, false);
        List<String> evictedAll = CachePolicyEngine.evict(items, dropStars, now);
        checkEquals(2, evictedAll.size(), "ttl evicts starred when allowed");
        check(evictedAll.contains("old-star"), "starred eligible without protection");
        check(!evictedAll.contains("fresh"), "fresh survives ttl");

        long fiveMb = 5L * 1024L * 1024L;
        List<CachePolicyEngine.Item> sized = new ArrayList<>();
        sized.add(new CachePolicyEngine.Item("a", fiveMb, now - 3 * DAY, false));
        sized.add(new CachePolicyEngine.Item("b", fiveMb, now - 2 * DAY, false));
        sized.add(new CachePolicyEngine.Item("c", fiveMb, now - 1 * DAY, false));
        CachePolicyEngine.Policy tenMb = new CachePolicyEngine.Policy(0, 10, true);
        checkEquals(Collections.singletonList("a"), CachePolicyEngine.evict(sized, tenMb, now),
                "size eviction oldest first");

        sized.get(1).starred = true;
        CachePolicyEngine.Policy fiveMbPolicy = new CachePolicyEngine.Policy(0, 5, true);
        List<String> sizeEvicted = CachePolicyEngine.evict(sized, fiveMbPolicy, now);
        checkEquals(2, sizeEvicted.size(), "size eviction removes two");
        check(sizeEvicted.contains("a") && sizeEvicted.contains("c"), "size eviction oldest first");
        check(!sizeEvicted.contains("b"), "size eviction keeps starred");

        CachePolicyEngine.Policy unlimited = new CachePolicyEngine.Policy(0, 0, true);
        check(CachePolicyEngine.evict(sized, unlimited, now).isEmpty(), "zero limits evict nothing");
        check(CachePolicyEngine.evict(null, tenMb, now).isEmpty(), "null items safe");
        check(CachePolicyEngine.evict(items, null, now).isEmpty(), "null policy safe");
        check(CachePolicyEngine.evict(new ArrayList<CachePolicyEngine.Item>(), tenMb, now).isEmpty(),
                "empty items safe");

        Set<String> whitelist = new HashSet<>(Arrays.asList(" 123 ", "family"));
        check(CachePolicyEngine.shouldAutoDownload("123", whitelist, 5L * 1024L * 1024L, 10, false),
                "whitelist ignores wifi requirement");
        check(!CachePolicyEngine.shouldAutoDownload("999", whitelist, 5L * 1024L * 1024L, 10, false),
                "non-whitelist without wifi denied");
        check(CachePolicyEngine.shouldAutoDownload("999", whitelist, 5L * 1024L * 1024L, 10, true),
                "non-whitelist over wifi allowed");
        check(!CachePolicyEngine.shouldAutoDownload("999", whitelist, 20L * 1024L * 1024L, 10, true),
                "oversized denied");
        check(!CachePolicyEngine.shouldAutoDownload("999", whitelist, 0L, 10, true),
                "unknown size denied");
        check(!CachePolicyEngine.shouldAutoDownload("999", whitelist, 1024L, 0, true),
                "disabled limit denied");
        check(!CachePolicyEngine.shouldAutoDownload(null, whitelist, 1024L, 10, false),
                "null chat without wifi denied");
        check(CachePolicyEngine.shouldAutoDownload("999", null, 1024L, 10, true),
                "null whitelist over wifi allowed");
    }

    /* -------------------------------------------------------------- dedupe */

    private static void deduplication() {
        List<MediaDeduplicator.FileRef> files = new ArrayList<>();
        files.add(new MediaDeduplicator.FileRef("1", "sha-a", "0000000000000000", 100L));
        files.add(new MediaDeduplicator.FileRef("2", "sha-a", "ffffffffffffffff", 100L));
        files.add(new MediaDeduplicator.FileRef("3", "sha-b", "0000000000000001", 60L));
        files.add(new MediaDeduplicator.FileRef("4", "sha-c", "aaaaaaaaaaaaaaaa", 40L));

        List<List<MediaDeduplicator.FileRef>> groups = MediaDeduplicator.duplicates(files, 4);
        checkEquals(1, groups.size(), "dedupe group count");
        checkEquals(3, groups.get(0).size(), "dedupe group size");
        checkEquals(160L, MediaDeduplicator.savingsBytes(groups), "dedupe savings");
        boolean hasOne = false;
        boolean hasTwo = false;
        boolean hasThree = false;
        boolean hasFour = false;
        for (MediaDeduplicator.FileRef ref : groups.get(0)) {
            hasOne |= "1".equals(ref.id);
            hasTwo |= "2".equals(ref.id);
            hasThree |= "3".equals(ref.id);
            hasFour |= "4".equals(ref.id);
        }
        check(hasOne && hasTwo && hasThree, "dedupe merged exact and perceptual");
        check(!hasFour, "dedupe does not merge distant hashes");

        List<List<MediaDeduplicator.FileRef>> exactOnly = MediaDeduplicator.duplicates(files, 0);
        checkEquals(1, exactOnly.size(), "exact group count");
        checkEquals(2, exactOnly.get(0).size(), "exact group size");
        checkEquals(100L, MediaDeduplicator.savingsBytes(exactOnly), "exact savings");

        List<List<MediaDeduplicator.FileRef>> negative = MediaDeduplicator.duplicates(files, -3);
        checkEquals(1, negative.size(), "negative threshold clamped to exact");
        List<List<MediaDeduplicator.FileRef>> tooWide = MediaDeduplicator.duplicates(files, 1000);
        checkEquals(1, tooWide.size(), "wide threshold merges close hashes");
        checkEquals(4, tooWide.get(0).size(), "wide threshold merges everything");

        check(MediaDeduplicator.duplicates(null, 4).isEmpty(), "null files safe");
        check(MediaDeduplicator.duplicates(new ArrayList<MediaDeduplicator.FileRef>(), 4).isEmpty(),
                "empty files safe");
        check(MediaDeduplicator.duplicates(
                Collections.singletonList(new MediaDeduplicator.FileRef("x", "sha", "00", 1L)), 4)
                .isEmpty(), "single file not a duplicate");

        List<MediaDeduplicator.FileRef> broken = new ArrayList<>();
        broken.add(null);
        broken.add(new MediaDeduplicator.FileRef("a", null, null, 10L));
        broken.add(new MediaDeduplicator.FileRef("b", "", "", 10L));
        broken.add(new MediaDeduplicator.FileRef("c", "same", "zz", 10L));
        broken.add(new MediaDeduplicator.FileRef("d", "same", "zz", 10L));
        checkEquals(1, MediaDeduplicator.duplicates(broken, 4).size(), "null refs ignored");
        checkEquals(0L, MediaDeduplicator.savingsBytes(null), "null savings");
        checkEquals(0L, MediaDeduplicator.savingsBytes(new ArrayList<List<MediaDeduplicator.FileRef>>()),
                "empty savings");
    }

    /* ---------------------------------------------------------------- helpers */

    private static UsageAggregator.Event event(long timestamp, long chatId, String title,
                                               boolean outgoing, int chars) {
        return new UsageAggregator.Event(timestamp, chatId, title, "text", outgoing, chars);
    }

    private static long utc(int year, int month, int day, int hour, int minute) {
        return utc(year, month, day, hour, minute, 0);
    }

    private static long utc(int year, int month, int day, int hour, int minute, int second) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, second);
        return calendar.getTimeInMillis();
    }

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message);
        }
    }

    private static void checkEquals(long expected, long actual, String message) {
        if (expected == actual) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (expected " + expected + ", got "
                    + actual + ")");
        }
    }

    private static void checkEquals(double expected, double actual, String message) {
        if (Math.abs(expected - actual) < 1e-9) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (expected " + expected + ", got "
                    + actual + ")");
        }
    }

    private static void checkEquals(List<String> expected, List<String> actual, String message) {
        if (expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (expected " + expected + ", got "
                    + actual + ")");
        }
    }
}
