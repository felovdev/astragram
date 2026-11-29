package com.astragram.tests.net;

import com.astragram.core.net.ConnectionDiagnostics;
import com.astragram.core.net.DcAddress;
import com.astragram.core.net.NetworkLogParser;
import com.astragram.core.net.ProxyRuleEngine;
import com.astragram.core.net.SplitTunnelPolicy;
import com.astragram.core.net.StatsClientLogic;
import com.astragram.core.net.StatsSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Standalone test pack for {@code com.astragram.core.net}. No JUnit, no Android, Java 8 only.
 *
 * <p>Run: {@code java -cp <classes> com.astragram.tests.net.PackTests}. Exit code 0 means every
 * check passed.</p>
 */
public final class PackTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        System.out.println("== astraGram net pack tests ==");
        try {
            dcAddressTests();
            diagnosticsTests();
            logParserTests();
            proxyTests();
            splitTunnelTests();
            statsTests();
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL: unexpected exception: " + t);
            t.printStackTrace(System.out);
        }
        System.out.println("-----------------------------------");
        System.out.println("PASS=" + passed + " FAIL=" + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ helpers

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        check(ok, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void eq(long expected, long actual, String message) {
        check(expected == actual, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void near(double expected, double actual, double epsilon, String message) {
        check(Math.abs(expected - actual) <= epsilon,
                message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    // ------------------------------------------------------------------ DcAddress

    private static void dcAddressTests() {
        System.out.println("[dc-address]");
        DcAddress address = new DcAddress(2, "149.154.167.51", 443);
        check(address.isValid(), "valid dc address");
        check(!new DcAddress(2, "", 443).isValid(), "empty ip invalid");
        check(!new DcAddress(2, "1.2.3.4", 0).isValid(), "zero port invalid");
        check(!new DcAddress(2, "1.2.3.4", 70000).isValid(), "port > 65535 invalid");

        DcAddress parsed = DcAddress.parse("2:149.154.167.51:443");
        check(parsed != null, "parse dc:ip:port");
        eq(2, parsed.dcId, "parsed dc id");
        eq("149.154.167.51", parsed.ip, "parsed ip");
        eq(443, parsed.port, "parsed port");

        DcAddress ipPort = DcAddress.parse("1.2.3.4:8080");
        check(ipPort != null, "parse ip:port");
        eq(0, ipPort.dcId, "ip:port dc defaults to 0");
        eq(8080, ipPort.port, "ip:port port");

        DcAddress v6 = DcAddress.parse("[2001:db8::1]:443");
        check(v6 != null, "parse IPv6 bracket address");
        eq("2001:db8::1", v6.ip, "IPv6 host");
        eq(443, v6.port, "IPv6 port");

        check(DcAddress.parse(null) == null, "parse null -> null");
        check(DcAddress.parse("") == null, "parse empty -> null");
        check(DcAddress.parse("2:1.2.3.4:notaport") == null, "parse bad port -> null");

        eq(address, new DcAddress(2, "149.154.167.51", 443), "equals");
        eq(address.hashCode(), new DcAddress(2, "149.154.167.51", 443).hashCode(), "hashCode");
        check(address.key().contains("2|"), "key contains dc id");
    }

    // ------------------------------------------------------------------ diagnostics

    private static void diagnosticsTests() {
        System.out.println("[diagnostics]");
        ConnectionDiagnostics empty = new ConnectionDiagnostics();
        ConnectionDiagnostics.Summary neutral = empty.summary();
        eq(0, neutral.samples, "empty samples");
        eq(50, neutral.score, "empty score is neutral 50");
        eq("Нет данных", neutral.verdict, "empty verdict");
        check(!neutral.recommendations.isEmpty(), "empty has recommendation");
        near(0.0, neutral.loss, 1e-9, "empty loss");
        check(neutral.byDc.isEmpty(), "empty byDc");
        check(neutral.isEmpty(), "summary empty flag");

        ConnectionDiagnostics diagnostics = new ConnectionDiagnostics();
        int[] latencies = {100, 200, 300, 400, 500};
        long start = 1_000_000L;
        for (int latency : latencies) {
            diagnostics.add(1, start, start + latency, true);
            start += 1000L;
        }
        ConnectionDiagnostics.Summary summary = diagnostics.summary();
        eq(5, summary.samples, "samples count");
        eq(0, summary.failures, "no failures");
        near(300.0, summary.p50, 1e-9, "p50 nearest-rank");
        near(500.0, summary.p95, 1e-9, "p95 nearest-rank");
        near(100.0, summary.jitter, 1e-9, "jitter mean abs delta");
        near(0.0, summary.loss, 1e-9, "loss zero");
        check(summary.score >= 0 && summary.score <= 100, "score within 0..100");
        check(summary.recommendations.size() >= 1, "recommendation present");
        eq(1, summary.byDc.size(), "one dc bucket");
        eq(5, summary.byDc.get(1).samples, "dc samples");
        near(0.0, summary.byDc.get(1).loss, 1e-9, "dc loss");

        diagnostics.clear();
        diagnostics.add(1, 0, 100, true);
        diagnostics.add(1, 0, 100, true);
        diagnostics.add(1, 0, 200, true);
        diagnostics.add(1, 0, 300, true);
        diagnostics.add(2, 0, 0, false);
        diagnostics.add(2, 0, 0, false);
        ConnectionDiagnostics.Summary mixed = diagnostics.summary();
        eq(6, mixed.samples, "mixed samples");
        eq(2, mixed.failures, "mixed failures");
        near(1.0 / 3.0, mixed.loss, 1e-3, "mixed loss");
        eq(2, mixed.byDc.size(), "two dc buckets");
        eq(2, mixed.byDc.get(2).failures, "dc2 failures");
        near(1.0, mixed.byDc.get(2).loss, 1e-9, "dc2 loss");
        boolean mentionsDc2 = false;
        for (String tip : mixed.recommendations) {
            if (tip.contains("DC2")) {
                mentionsDc2 = true;
            }
        }
        check(mentionsDc2, "recommendation mentions failing DC");

        ConnectionDiagnostics down = new ConnectionDiagnostics();
        down.add(4, 0, 0, false);
        down.add(4, 0, 0, false);
        ConnectionDiagnostics.Summary downSummary = down.summary();
        check(downSummary.score <= 30, "all-failed link scores low");
        check(!"Отлично".equals(downSummary.verdict), "all-failed link not excellent");
        check(downSummary.loss >= 0.999, "all-failed loss");

        String json = diagnostics.serialize();
        check(json.contains("\"attempts\""), "serialize contains attempts");
        ConnectionDiagnostics restored = ConnectionDiagnostics.deserialize(json);
        eq(6, restored.size(), "deserialize attempt count");
        eq(6, restored.summary().samples, "restored summary samples");
        eq(2, restored.summary().failures, "restored failures");
        ConnectionDiagnostics.Attempt first = restored.attempts().get(0);
        eq(1, first.dcId, "restored dc");
        eq(true, first.success, "restored success");

        eq(0, ConnectionDiagnostics.deserialize("not json").size(), "garbage deserialize empty");
        eq(0, ConnectionDiagnostics.deserialize(null).size(), "null deserialize empty");
        check(new ConnectionDiagnostics.Attempt(1, 100, 50, false).duration() >= 0,
                "duration never negative");
    }

    // ------------------------------------------------------------------ log parser

    private static void logParserTests() {
        System.out.println("[log-parser]");
        NetworkLogParser.Entry iso = NetworkLogParser.parse(
                "2024-01-02 12:34:56.789 D/Net: connected");
        check(iso.timestamp > 0, "ISO timestamp parsed");
        eq("DEBUG", iso.level, "DEBUG level");
        eq("Net", iso.tag, "tag Net");
        eq("connected", iso.message, "message connected");

        NetworkLogParser.Entry threadtime = NetworkLogParser.parse(
                "01-02 12:34:56.789  1234  5678 E/Telegram: timeout");
        check(threadtime.timestamp > 0, "threadtime timestamp");
        eq("ERROR", threadtime.level, "ERROR level");
        eq("Telegram", threadtime.tag, "threadtime tag");
        eq("timeout", threadtime.message, "threadtime message");
        check(threadtime.isError(), "isError true");

        NetworkLogParser.Entry brief = NetworkLogParser.parse("I/OkHttp: call");
        eq("INFO", brief.level, "brief level");
        eq("OkHttp", brief.tag, "brief tag");
        eq("call", brief.message, "brief message");
        eq(0L, brief.timestamp, "no timestamp -> 0");

        NetworkLogParser.Entry withPid = NetworkLogParser.parse("W/Media( 4321): slow codec");
        eq("WARN", withPid.level, "pid level");
        eq("Media", withPid.tag, "pid tag");
        eq("slow codec", withPid.message, "pid message");

        NetworkLogParser.Entry named = NetworkLogParser.parse(
                "2024-01-02T12:34:56Z WARNING Tag: slow");
        eq("WARN", named.level, "named level normalized");
        eq("Tag", named.tag, "named tag");

        NetworkLogParser.Entry plain = NetworkLogParser.parse("просто сообщение без уровня");
        eq("UNKNOWN", plain.level, "plain UNKNOWN");
        eq("просто сообщение без уровня", plain.message, "plain message preserved");

        NetworkLogParser.Entry nullEntry = NetworkLogParser.parse(null);
        check(nullEntry != null, "null line returns entry");
        eq("UNKNOWN", nullEntry.level, "null line level");

        NetworkLogParser.Entry bracket = NetworkLogParser.parse(
                "2024-01-02 12:34:56.789 [ERROR] [Net] boom");
        eq("ERROR", bracket.level, "bracketed level");
        eq("Net", bracket.tag, "bracketed tag");
        eq("boom", bracket.message, "bracketed message");

        NetworkLogParser.Entry malformed = NetworkLogParser.parse("2024-13-99 99:99:99 X/Y: z");
        check(malformed != null, "malformed does not throw");

        List<NetworkLogParser.Entry> all = NetworkLogParser.parseAll(
                "I/One: a\n\nD/Two: b\nnot a log line\n");
        eq(3, all.size(), "parseAll skips blank lines");
        eq("One", all.get(0).tag, "parseAll first tag");
        eq("UNKNOWN", all.get(2).level, "parseAll keeps malformed line");
        eq(0, NetworkLogParser.parseAll(null).size(), "parseAll null");
        eq(0, NetworkLogParser.parseAll("").size(), "parseAll empty");
    }

    // ------------------------------------------------------------------ proxy

    private static void proxyTests() {
        System.out.println("[proxy]");
        eq(-1, ProxyRuleEngine.choose(new ArrayList<ProxyRuleEngine.Proxy>(),
                ProxyRuleEngine.State.online(), 2, false), "empty proxy list");

        ProxyRuleEngine.Proxy general = proxy("general", "mtproto", 10, true);
        ProxyRuleEngine.Proxy disabled = proxy("disabled", "mtproto", 100, false);
        ProxyRuleEngine.Proxy preferred = proxy("preferred", "mtproto", 20, true);
        List<ProxyRuleEngine.Proxy> proxies = new ArrayList<>(Arrays.asList(general, disabled, preferred));
        ProxyRuleEngine.State online = ProxyRuleEngine.State.online();
        eq(2, ProxyRuleEngine.choose(proxies, online, 2, false), "highest priority wins");
        eq(2, ProxyRuleEngine.choose(proxies, online, 2, false), "choice is deterministic");
        eq(-1, ProxyRuleEngine.choose(proxies, new ProxyRuleEngine.State(-1, 0, false, false), 2, false),
                "no network -> -1");
        eq(-1, ProxyRuleEngine.choose(null, online, 2, false), "null proxies");

        ProxyRuleEngine.Proxy dc2 = proxy("dc2", "mtproto", 20, true);
        dc2.dcId = 2;
        ProxyRuleEngine.Proxy dc3 = proxy("dc3", "mtproto", 20, true);
        dc3.dcId = 3;
        List<ProxyRuleEngine.Proxy> dcList = new ArrayList<>(Arrays.asList(dc3, dc2));
        eq(1, ProxyRuleEngine.choose(dcList, online, 2, false), "dc-specific proxy chosen");
        eq(0, ProxyRuleEngine.choose(dcList, online, 3, false), "other dc picks its proxy");

        ProxyRuleEngine.Proxy media = proxy("media", "media", 5, true);
        media.mediaOnly = true;
        List<ProxyRuleEngine.Proxy> mediaList = new ArrayList<>(Arrays.asList(preferred, media));
        eq(1, ProxyRuleEngine.choose(mediaList, online, 2, true), "media prefers media proxy");
        eq(0, ProxyRuleEngine.choose(mediaList, online, 2, false), "non-media skips media-only");

        ProxyRuleEngine.State failed = new ProxyRuleEngine.State(0, ProxyRuleEngine.FAILOVER_THRESHOLD, true, true);
        List<ProxyRuleEngine.Proxy> failover = new ArrayList<>(Arrays.asList(
                proxy("active", "mtproto", 100, true), proxy("backup", "mtproto", 10, true)));
        eq(1, ProxyRuleEngine.choose(failover, failed, 2, false), "failover after threshold");
        eq(0, ProxyRuleEngine.choose(failover,
                new ProxyRuleEngine.State(0, 0, true, true), 2, false), "sticky active before threshold");

        ProxyRuleEngine.Proxy mobileOnly = proxy("mobile", "mtproto", 100, true);
        mobileOnly.mobileOnly = true;
        ProxyRuleEngine.Proxy wifi = proxy("wifi", "mtproto", 10, true);
        List<ProxyRuleEngine.Proxy> networkList = new ArrayList<>(Arrays.asList(mobileOnly, wifi));
        eq(1, ProxyRuleEngine.choose(networkList,
                new ProxyRuleEngine.State(-1, 0, true, false), 2, false), "wifi-only network skips mobile");
        eq(0, ProxyRuleEngine.choose(networkList,
                new ProxyRuleEngine.State(-1, 0, false, true), 2, false), "mobile-only network picks mobile");

        ProxyRuleEngine.Proxy taggedDc = proxy("tagged", "mtproto,dc2", 100, true);
        ProxyRuleEngine.Proxy other = proxy("other", "mtproto", 10, true);
        List<ProxyRuleEngine.Proxy> taggedList = new ArrayList<>(Arrays.asList(other, taggedDc));
        eq(1, ProxyRuleEngine.choose(taggedList, online, 2, false), "type dc tag respected");
        eq(0, ProxyRuleEngine.choose(taggedList, online, 3, false), "type dc tag excludes other dc");

        ProxyRuleEngine.Proxy colonTag = proxy("colon", "mtproto:dc2", 100, true);
        List<ProxyRuleEngine.Proxy> colonList = new ArrayList<>(Arrays.asList(other, colonTag));
        eq(1, ProxyRuleEngine.choose(colonList, online, 2, false), "colon dc tag respected");
    }

    private static ProxyRuleEngine.Proxy proxy(String id, String type, int priority, boolean enabled) {
        ProxyRuleEngine.Proxy proxy = new ProxyRuleEngine.Proxy(id, type, "127.0.0.1", 443, "secret");
        proxy.priority = priority;
        proxy.enabled = enabled;
        return proxy;
    }

    // ------------------------------------------------------------------ split tunnel

    private static void splitTunnelTests() {
        System.out.println("[split-tunnel]");
        eq(SplitTunnelPolicy.Kind.CALL, SplitTunnelPolicy.classify(null, 10, true), "call wins");
        eq(SplitTunnelPolicy.Kind.MEDIA, SplitTunnelPolicy.classify("image/jpeg", 10, false), "image");
        eq(SplitTunnelPolicy.Kind.MEDIA, SplitTunnelPolicy.classify("video/mp4; codecs=avc1", 10, false),
                "video with parameters");
        eq(SplitTunnelPolicy.Kind.MEDIA, SplitTunnelPolicy.classify("audio/ogg", 10, false), "audio");
        eq(SplitTunnelPolicy.Kind.TEXT, SplitTunnelPolicy.classify("text/plain", 10_000_000, false),
                "text mime wins over size");
        eq(SplitTunnelPolicy.Kind.MEDIA,
                SplitTunnelPolicy.classify(null, SplitTunnelPolicy.MEDIA_SIZE_THRESHOLD, false),
                "large unknown is media");
        eq(SplitTunnelPolicy.Kind.TEXT,
                SplitTunnelPolicy.classify("application/json", 100, false), "small json is text");
        eq(SplitTunnelPolicy.Kind.TEXT, SplitTunnelPolicy.classify(null, 0, false), "tiny null mime text");

        Set<String> none = new HashSet<>();
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA, none, true), "media proxied");
        check(!SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA, none, false),
                "media not proxied when disabled");
        check(!SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.CALL, none, true),
                "calls are direct by default");
        check(!SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.TEXT, none, true),
                "text is direct by default");
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.TEXT,
                new HashSet<>(Arrays.asList("all")), false), "all override");
        check(!SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA,
                new HashSet<>(Arrays.asList("direct")), true), "direct override");
        check(!SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA,
                new HashSet<>(Arrays.asList("no-media")), true), "no-media override");
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA,
                new HashSet<>(Arrays.asList("media")), false), "media override forces proxy");
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.CALL,
                new HashSet<>(Arrays.asList("call")), false), "call override forces proxy");
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA,
                new HashSet<>(Arrays.asList("VIDEO")), false), "override is case-insensitive");
        check(SplitTunnelPolicy.shouldProxy(SplitTunnelPolicy.Kind.MEDIA,
                new HashSet<>(Arrays.asList("image/jpeg")), false), "MIME override forces media");
    }

    // ------------------------------------------------------------------ stats

    private static void statsTests() {
        System.out.println("[stats]");
        StatsSnapshot snapshot = new StatsSnapshot(12300, 500, 1000, 1000, "api", false);
        eq("12,3 тыс.", snapshot.formatUsers(true), "RU thousands");
        eq("12.3K", snapshot.formatUsers(false), "EN thousands");
        eq("999", new StatsSnapshot(999, 1, 0, 0, "", false).formatUsers(true), "below thousand");
        eq("1 тыс.", new StatsSnapshot(1000, 1, 0, 0, "", false).formatUsers(true), "exact thousand RU");
        eq("1K", new StatsSnapshot(1000, 1, 0, 0, "", false).formatUsers(false), "exact thousand EN");
        eq("1,5 млн", new StatsSnapshot(1_500_000, 1, 0, 0, "", false).formatUsers(true), "millions RU");
        eq("1.5M", new StatsSnapshot(1_500_000, 1, 0, 0, "", false).formatUsers(false), "millions EN");
        eq("1 млрд", new StatsSnapshot(1_000_000_000, 1, 0, 0, "", false).formatUsers(true), "billions RU");
        eq("1B", new StatsSnapshot(1_000_000_000, 1, 0, 0, "", false).formatUsers(false), "billions EN");
        eq("0", new StatsSnapshot(-5, 0, 0, 0, "", false).formatUsers(true), "negative clamps");

        long now = 1_700_000_000_000L;
        StatsSnapshot fresh = new StatsSnapshot(10, 2, now, now, "api", false);
        check(!fresh.isStale(now), "fresh not stale");
        check(fresh.isStale(now + 15L * 60L * 1000L + 1L), "older than TTL stale");
        check(new StatsSnapshot(10, 2, now, 0, "", false).isStale(now), "missing updatedAt stale");
        check(fresh.isStale(now + 8L * 24L * 60L * 60L * 1000L), "week old stale");

        String json = "{\"users\":12345,\"online\":1200,\"updated_at\":1700000000,\"source\":\"api\"}";
        StatsSnapshot parsed = StatsClientLogic.parse(json, now);
        check(parsed != null, "parse valid stats");
        eq(12345L, parsed.users, "parsed users");
        eq(1200L, parsed.online, "parsed online");
        eq(now, parsed.fetchedAt, "fetchedAt now");
        eq(1_700_000_000_000L, parsed.updatedAt, "updated_at seconds normalized");
        eq("api", parsed.source, "parsed source");
        check(StatsClientLogic.isValid(parsed), "parsed snapshot valid");

        check(StatsClientLogic.parse("not json", now) == null, "invalid json -> null");
        check(StatsClientLogic.parse("{\"online\":1}", now) == null, "missing users -> null");
        check(StatsClientLogic.parse(null, now) == null, "null json -> null");
        StatsSnapshot clamped = StatsClientLogic.parse(
                "{\"users\":100,\"online\":500,\"updated_at\":1700000000000}", now);
        eq(100L, clamped.users, "clamped users");
        eq(100L, clamped.online, "online clamped to users");
        StatsSnapshot stringCount = StatsClientLogic.parse(
                "{\"users\":\"12,345\",\"online\":\"1_200\"}", now);
        eq(12345L, stringCount.users, "string users with separators");
        eq(1200L, stringCount.online, "string online with separators");
        StatsSnapshot negative = StatsClientLogic.parse("{\"users\":-10,\"online\":-2}", now);
        eq(0L, negative.users, "negative users clamp");
        eq(0L, negative.online, "negative online clamp");

        StatsSnapshot offline = StatsClientLogic.offline(fresh);
        check(offline != null && offline.offline, "offline copy flag");
        eq(fresh.users, offline.users, "offline keeps users");
        check(StatsClientLogic.needsRefresh(null, now, 1000), "null needs refresh");
        check(!StatsClientLogic.needsRefresh(fresh, now, 60_000), "fresh does not need refresh");
        check(StatsClientLogic.needsRefresh(fresh, now + 60_001L, 60_000), "aged needs refresh");
        check(StatsClientLogic.needsRefresh(offline, now, 60_000), "offline needs refresh");
        check(StatsClientLogic.needsRefresh(fresh, now, 0), "zero ttl always refresh");
        check(StatsClientLogic.offline(null) == null, "offline null -> null");
        check(StatsClientLogic.millisUntilRefresh(fresh, now, 10_000) == 10_000L,
                "millis until refresh");
        check(StatsClientLogic.millisUntilRefresh(fresh, now + 20_000L, 10_000) == 0L,
                "expired millis until refresh");
    }
}
