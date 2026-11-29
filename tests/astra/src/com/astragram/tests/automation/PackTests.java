package com.astragram.tests.automation;

import com.astragram.core.automation.AutomationRule;
import com.astragram.core.automation.DigestBuilder;
import com.astragram.core.automation.MacroChain;
import com.astragram.core.automation.MessageContext;
import com.astragram.core.automation.MorningBriefing;
import com.astragram.core.automation.NotificationRouter;
import com.astragram.core.automation.RuleEngine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Self-contained checks for the {@code automation} pack. Run with {@code main}. */
public final class PackTests {

    private static int passed;
    private static int failed;

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long NOON = utc(2026, 11, 29, 12, 0);

    public static void main(String[] args) {
        rules();
        ruleCooldownAndWindows();
        ruleJsonAndValidation();
        notificationRouting();
        digest();
        briefing();
        macro();
        garbage();
        System.out.println("automation: PASS=" + passed + " FAIL=" + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ rule matching

    private static void rules() {
        AutomationRule r1 = rule("r1", "срочно");
        r1.actions.add("notify");
        r1.replyText = "Принято";
        List<AutomationRule> list = Collections.singletonList(r1);

        List<RuleEngine.Match> hits = RuleEngine.evaluate(ctx("Привет, СРОЧНО нужен отчёт", 1),
                list, new RuleEngine.Memory(), NOON);
        eq(hits.size(), 1, "keyword match is case-insensitive");
        if (!hits.isEmpty()) {
            eq(hits.get(0).actions.size(), 1, "actions exposed");
            eq(hits.get(0).actions.get(0), "notify", "action value");
            eq(hits.get(0).replyText, "Принято", "reply text");
        }

        AutomationRule sensitive = rule("r2", "CAT");
        sensitive.caseSensitive = true;
        eq(RuleEngine.evaluate(ctx("cat CAT", 1), Collections.singletonList(sensitive),
                new RuleEngine.Memory(), NOON).size(), 1, "case-sensitive hit");
        eq(RuleEngine.evaluate(ctx("cat only", 1), Collections.singletonList(sensitive),
                new RuleEngine.Memory(), NOON).size(), 0, "case-sensitive miss");

        AutomationRule boundary = rule("r3", "кот");
        eq(RuleEngine.evaluate(ctx("который час", 1), Collections.singletonList(boundary),
                new RuleEngine.Memory(), NOON).size(), 0, "keyword respects word boundaries");
        eq(RuleEngine.evaluate(ctx("кот пришёл", 1), Collections.singletonList(boundary),
                new RuleEngine.Memory(), NOON).size(), 1, "keyword matches a whole word");

        AutomationRule regex = rule("r4");
        regex.regex = "\\d{6,}";
        eq(RuleEngine.evaluate(ctx("код 1234567", 1), Collections.singletonList(regex),
                new RuleEngine.Memory(), NOON).size(), 1, "regex hit");
        eq(RuleEngine.evaluate(ctx("код 123", 1), Collections.singletonList(regex),
                new RuleEngine.Memory(), NOON).size(), 0, "regex miss");

        AutomationRule both = rule("r5", "оплата");
        both.regex = "invoice\\s+\\d+";
        eq(RuleEngine.evaluate(ctx("invoice 42", 1), Collections.singletonList(both),
                new RuleEngine.Memory(), NOON).size(), 1, "regex or keyword: regex");
        eq(RuleEngine.evaluate(ctx("оплата", 1), Collections.singletonList(both),
                new RuleEngine.Memory(), NOON).size(), 1, "regex or keyword: keyword");

        AutomationRule none = rule("r6");
        eq(RuleEngine.evaluate(ctx("что угодно", 1), Collections.singletonList(none),
                new RuleEngine.Memory(), NOON).size(), 0, "rule without triggers never fires");
        check(!RuleEngine.contentMatches(none, "x"), "contentMatches without triggers");

        AutomationRule sender = rule("r7", "secret");
        sender.senderId = 42L;
        eq(RuleEngine.evaluate(ctx("secret", 42), Collections.singletonList(sender),
                new RuleEngine.Memory(), NOON).size(), 1, "sender filter hit");
        eq(RuleEngine.evaluate(ctx("secret", 7), Collections.singletonList(sender),
                new RuleEngine.Memory(), NOON).size(), 0, "sender filter miss");

        AutomationRule disabled = rule("r8", "привет");
        disabled.enabled = false;
        eq(RuleEngine.evaluate(ctx("привет", 1), Collections.singletonList(disabled),
                new RuleEngine.Memory(), NOON).size(), 0, "disabled rule never fires");

        AutomationRule noReply = rule("r9", "тест");
        eq(RuleEngine.evaluate(ctx("тест", 1), Collections.singletonList(noReply),
                new RuleEngine.Memory(), NOON).get(0).replyText, null, "blank reply is null");

        eq(RuleEngine.evaluate(null, list, null, NOON).size(), 0, "null context");
        eq(RuleEngine.evaluate(ctx("x", 1), null, null, NOON).size(), 0, "null rules");
        eq(RuleEngine.evaluate(ctx("x", 1), Collections.<AutomationRule>emptyList(), null, NOON)
                .size(), 0, "empty rules");
        List<AutomationRule> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add(r1);
        eq(RuleEngine.evaluate(ctx("срочно", 1), withNull, null, NOON).size(), 1,
                "null rule entries are skipped");
        MessageContext nullText = new MessageContext(1, 1, null, NOON);
        eq(RuleEngine.evaluate(nullText, list, null, NOON).size(), 0, "null text is safe");

        // Payload caps: over-long regex must not be compiled.
        AutomationRule longRegex = rule("r10");
        longRegex.regex = repeat("a", AutomationRule.MAX_REGEX_LENGTH + 10);
        eq(RuleEngine.evaluate(ctx(repeat("a", 100), 1), Collections.singletonList(longRegex),
                new RuleEngine.Memory(), NOON).size(), 0, "over-long regex is ignored");
        check(!longRegex.validate().isEmpty(), "over-long regex is reported");
    }

    // ------------------------------------------------------------------ windows / cooldown

    private static void ruleCooldownAndWindows() {
        AutomationRule day = rule("day", "созвон");
        day.startMinute = 9 * 60;
        day.endMinute = 18 * 60;
        List<AutomationRule> dayList = Collections.singletonList(day);
        eq(RuleEngine.evaluate(ctx("созвон", 1), dayList, new RuleEngine.Memory(), utc(2026, 11, 29, 12, 0)).size(),
                1, "day window inside");
        eq(RuleEngine.evaluate(ctx("созвон", 1), dayList, new RuleEngine.Memory(), utc(2026, 11, 29, 9, 0)).size(),
                1, "day window start inclusive");
        eq(RuleEngine.evaluate(ctx("созвон", 1), dayList, new RuleEngine.Memory(), utc(2026, 11, 29, 18, 0)).size(),
                0, "day window end exclusive");
        eq(RuleEngine.evaluate(ctx("созвон", 1), dayList, new RuleEngine.Memory(), utc(2026, 11, 29, 20, 0)).size(),
                0, "day window outside");

        AutomationRule night = rule("night", "смена");
        night.startMinute = 22 * 60;
        night.endMinute = 7 * 60;
        List<AutomationRule> nightList = Collections.singletonList(night);
        eq(RuleEngine.evaluate(ctx("смена", 1), nightList, new RuleEngine.Memory(), utc(2026, 11, 29, 23, 30)).size(),
                1, "overnight window before midnight");
        eq(RuleEngine.evaluate(ctx("смена", 1), nightList, new RuleEngine.Memory(), utc(2026, 11, 29, 2, 0)).size(),
                1, "overnight window after midnight");
        eq(RuleEngine.evaluate(ctx("смена", 1), nightList, new RuleEngine.Memory(), utc(2026, 11, 29, 12, 0)).size(),
                0, "overnight window at noon");
        eq(RuleEngine.evaluate(ctx("смена", 1), nightList, new RuleEngine.Memory(), utc(2026, 11, 29, 7, 0)).size(),
                0, "overnight window end exclusive");

        AutomationRule noWindow = rule("nowindow", "тест");
        eq(RuleEngine.evaluate(ctx("тест", 1), Collections.singletonList(noWindow),
                new RuleEngine.Memory(), utc(2026, 11, 29, 3, 15)).size(), 1,
                "no window means all day");

        // Cooldown: fires once, blocked immediately, fires again after the interval.
        AutomationRule cool = rule("cool", "cool");
        cool.cooldownSeconds = 60;
        List<AutomationRule> coolList = Collections.singletonList(cool);
        RuleEngine.Memory store = new RuleEngine.Memory();
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, store, NOON).size(), 1, "first fire");
        eq(store.lastFired("cool"), NOON, "lastFired recorded");
        eq(store.size(), 1, "memory store size");
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, store, NOON).size(), 0,
                "second fire blocked");
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, store, NOON + 59_000L).size(), 0,
                "still blocked before interval");
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, store, NOON + 60_000L).size(), 1,
                "fires again after interval");
        eq(store.lastFired("cool"), NOON + 60_000L, "lastFired updated");
        store.clear();
        eq(store.lastFired("cool"), 0L, "clear resets the store");
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, null, NOON).size(), 1,
                "null store does not break evaluation");

        // Clock skew: a firing in the future must not allow a re-fire now.
        store.clear();
        store.markFired("cool", NOON + 3_600_000L);
        eq(RuleEngine.evaluate(ctx("cool", 1), coolList, store, NOON).size(), 0,
                "future lastFired blocks");

        // Effective actions: unknown entries are dropped.
        AutomationRule messy = rule("messy", "тест");
        messy.actions = new ArrayList<>(Arrays.asList("notify", "explode", "NOTIFY", "reply"));
        messy.replyText = "ok";
        check(messy.effectiveActions().contains("notify"), "known action kept");
        check(!messy.effectiveActions().contains("explode"), "unknown action dropped");
        eq(messy.effectiveActions().size(), 2, "actions deduplicated");
        check(!messy.validate().isEmpty(), "unknown action is reported by validate()");
    }

    // ------------------------------------------------------------------ json / validation

    private static void ruleJsonAndValidation() {
        AutomationRule rule = new AutomationRule();
        rule.id = "rule-1";
        rule.name = "Работа";
        rule.replyText = "Занят, перезвоню";
        rule.tag = "work";
        rule.regex = "invoice|счёт";
        rule.keywords = new ArrayList<>(Arrays.asList("срочно", "оплата"));
        rule.enabled = false;
        rule.caseSensitive = true;
        rule.cooldownSeconds = 300;
        rule.startMinute = 9 * 60;
        rule.endMinute = 18 * 60;
        rule.senderId = 12345L;
        rule.actions = new ArrayList<>(Arrays.asList("reply", "tag"));
        rule.macroSteps = new ArrayList<>(Arrays.asList("notify {sender}", "wait 5"));
        Map<String, Object> json = rule.toJson();
        AutomationRule copy = AutomationRule.fromJson(json);
        eq(copy.id, "rule-1", "json id");
        eq(copy.name, "Работа", "json name");
        eq(copy.replyText, "Занят, перезвоню", "json reply");
        eq(copy.tag, "work", "json tag");
        eq(copy.regex, "invoice|счёт", "json regex");
        eq(copy.enabled, false, "json enabled");
        eq(copy.caseSensitive, true, "json caseSensitive");
        eq(copy.cooldownSeconds, 300, "json cooldown");
        eq(copy.startMinute, 540, "json startMinute");
        eq(copy.endMinute, 1080, "json endMinute");
        eq(copy.senderId, 12345L, "json senderId");
        eq(copy.keywords.size(), 2, "json keywords size");
        eq(copy.keywords.get(1), "оплата", "json keyword value");
        eq(copy.actions.size(), 2, "json actions size");
        eq(copy.macroSteps.size(), 2, "json macro steps");

        List<AutomationRule> rules = new ArrayList<>(Arrays.asList(rule, copy));
        String listJson = AutomationRule.listToJson(rules);
        List<AutomationRule> parsed = AutomationRule.listFromJson(listJson);
        eq(parsed.size(), 2, "list round-trip size");
        eq(parsed.get(0).id, rule.id, "list round-trip id");
        eq(parsed.get(1).keywords.get(0), "срочно", "list round-trip keyword");
        eq(AutomationRule.listFromJson("not json").size(), 0, "garbage list json");
        eq(AutomationRule.listFromJson("null").size(), 0, "null list json");
        eq(AutomationRule.listFromJson("{}").size(), 0, "object list json");
        eq(AutomationRule.listFromJson(null).size(), 0, "absent list json");
        eq(AutomationRule.listFromJson("[1,2,{\"name\":\"x\"}]").size(), 1,
                "list json skips non-objects");
        eq(AutomationRule.listToJson(null), "[]", "empty list json");
        eq(AutomationRule.listToJson(new ArrayList<AutomationRule>()), "[]",
                "null/empty rules serialize to []");

        AutomationRule defaults = AutomationRule.fromJson(new LinkedHashMap<String, Object>());
        eq(defaults.enabled, true, "default enabled");
        check(defaults.keywords.isEmpty(), "default keywords");
        eq(defaults.startMinute, -1, "default startMinute");
        eq(defaults.endMinute, -1, "default endMinute");
        check(!defaults.validate().isEmpty(), "empty rule is reported by validate()");
        check(defaults.validate().contains("правило не содержит условий (keywords или regex)"),
                "inert rule is reported");
        check(defaults.validate().toString().contains("не задано имя правила"),
                "missing name is reported");

        AutomationRule good = rule("good", "привет");
        good.name = "Приветствие";
        good.actions.add("notify");
        check(good.validate().isEmpty(), "well-formed rule has no problems: " + good.validate());

        AutomationRule bad = rule("bad", "x");
        bad.name = "bad";
        bad.actions.add("hack");
        bad.actions.add("reply");
        bad.regex = "[";
        bad.cooldownSeconds = -5;
        bad.startMinute = 5000;
        List<String> problems = bad.validate();
        check(problems.size() >= 5, "many validation problems: " + problems);
        check(problems.toString().contains("regex не компилируется"), "bad regex reported");
        check(problems.toString().contains("неизвестное действие"), "bad action reported");
        check(problems.toString().contains("cooldownSeconds"), "negative cooldown reported");
        check(problems.toString().contains("окно времени"), "bad window reported");
        check(problems.toString().contains("reply без replyText"), "reply without text reported");
    }

    // ------------------------------------------------------------------ notification router

    private static void notificationRouting() {
        NotificationRouter.Config config = new NotificationRouter.Config();
        config.quietEnabled = true;
        config.quietStart = 23 * 60;
        config.quietEnd = 7 * 60;
        NotificationRouter.Event event = new NotificationRouter.Event("Работа", "Иван", "привет");
        event.chatId = 10;
        event.senderId = 5;
        event.direct = true;

        NotificationRouter.Decision quiet = NotificationRouter.route(event, config,
                utc(2026, 11, 29, 23, 30));
        eq(quiet.allow, false, "quiet hours suppress the notification");
        eq(quiet.silent, true, "suppressed notification is silent");
        eq(quiet.channel, NotificationRouter.CHANNEL_NONE, "quiet channel");
        check(quiet.reason.contains("Тихие часы"), "quiet reason is Russian: " + quiet.reason);
        check(quiet.reason.contains("23:00") && quiet.reason.contains("07:00"),
                "quiet reason contains the window");

        config.exceptionContacts.add("Иван");
        NotificationRouter.Decision byName = NotificationRouter.route(event, config,
                utc(2026, 11, 29, 23, 30));
        eq(byName.allow, true, "contact-name exception allows");
        check(byName.reason.contains("исключение"), "name exception reason");
        config.exceptionContacts.clear();
        config.exceptionContacts.add("5");
        eq(NotificationRouter.route(event, config, utc(2026, 11, 29, 23, 30)).allow, true,
                "contact-id exception allows");
        config.exceptionContacts.clear();
        config.exceptionWords.add("привет");
        eq(NotificationRouter.route(event, config, utc(2026, 11, 29, 23, 30)).allow, true,
                "word exception allows");
        config.exceptionWords.clear();

        NotificationRouter.Event urgent = new NotificationRouter.Event("Работа", "Иван",
                "СРОЧНО позвони");
        urgent.chatId = 10;
        urgent.senderId = 5;
        urgent.direct = true;
        urgent.replyToMe = true;
        NotificationRouter.Decision bypass = NotificationRouter.route(urgent, config,
                utc(2026, 11, 29, 23, 30));
        eq(bypass.allow, true, "urgent messages bypass quiet hours");
        eq(bypass.silent, true, "quiet-hours bypass is delivered silently");
        eq(bypass.channel, NotificationRouter.CHANNEL_SILENT, "bypass channel");
        eq(bypass.urgency, 80, "bypass urgency");

        NotificationRouter.Event low = new NotificationRouter.Event("Работа", "Иван", "как дела");
        low.chatId = 10;
        low.senderId = 5;
        low.direct = true;
        NotificationRouter.Decision normal = NotificationRouter.route(low, config,
                utc(2026, 11, 29, 12, 0));
        eq(normal.allow, true, "outside quiet hours allowed");
        eq(normal.silent, true, "low urgency is silent");
        eq(normal.channel, NotificationRouter.CHANNEL_SILENT, "low urgency channel");
        check(normal.reason.contains("Приглушено"), "low urgency reason: " + normal.reason);

        NotificationRouter.Event high = new NotificationRouter.Event("Работа", "Иван",
                "срочно, ответь");
        high.chatId = 10;
        high.senderId = 5;
        high.mention = true;
        high.replyToMe = true;
        high.unreadCount = 10;
        NotificationRouter.Decision highDecision = NotificationRouter.route(high, config,
                utc(2026, 11, 29, 12, 0));
        eq(highDecision.urgency, 95, "high urgency score");
        eq(highDecision.allow, true, "high urgency allowed");
        eq(highDecision.silent, false, "high urgency is not silent");
        eq(highDecision.channel, NotificationRouter.CHANNEL_HIGH, "high urgency channel");
        check(highDecision.reason.contains("Высокий приоритет"), "high urgency reason");
        eq(highDecision.groupKey, "urgent:10", "urgent grouping key");

        NotificationRouter.Config noGrouping = new NotificationRouter.Config();
        noGrouping.quietEnabled = false;
        noGrouping.urgencyGrouping = false;
        eq(NotificationRouter.route(high, noGrouping, NOON).groupKey, "chat:10",
                "plain grouping key");
        NotificationRouter.Event noChat = new NotificationRouter.Event("x", "y", "z");
        eq(NotificationRouter.route(noChat, noGrouping, NOON).groupKey, "", "no chat id no group");

        check(NotificationRouter.route(null, config, NOON).allow == false, "null event is blocked");
        check(NotificationRouter.route(event, null, NOON).allow == true,
                "null config falls back to defaults");
        check(NotificationRouter.route(event, config, NOON).reason.length() > 0,
                "reason is never empty");

        NotificationRouter.Config dayQuiet = new NotificationRouter.Config(true, 9 * 60, 18 * 60);
        check(NotificationRouter.isQuiet(9 * 60, 18 * 60, 9 * 60), "day quiet start");
        check(NotificationRouter.isQuiet(9 * 60, 18 * 60, 12 * 60), "day quiet inside");
        check(!NotificationRouter.isQuiet(9 * 60, 18 * 60, 18 * 60), "day quiet end exclusive");
        check(!NotificationRouter.isQuiet(9 * 60, 18 * 60, 20 * 60), "day quiet outside");
        check(NotificationRouter.isQuiet(23 * 60, 7 * 60, 23 * 60), "overnight start");
        check(NotificationRouter.isQuiet(23 * 60, 7 * 60, 0), "overnight midnight");
        check(!NotificationRouter.isQuiet(23 * 60, 7 * 60, 12 * 60), "overnight outside");
        check(!NotificationRouter.isQuiet(60, 60, 60), "zero-length window is disabled");
        check(dayQuiet.exceptionContacts.isEmpty(), "config defaults to no exceptions");

        eq(NotificationRouter.urgencyOf(low, "как дела"), 25, "urgency direct only");
        eq(NotificationRouter.urgencyOf(high, "срочно, ответь"), 95, "urgency full");
    }

    // ------------------------------------------------------------------ digest

    private static void digest() {
        List<DigestBuilder.Item> items = new ArrayList<>();
        items.add(new DigestBuilder.Item("Работа", "Созвон в 15:00", NOON, 3, 85));
        items.add(new DigestBuilder.Item("Семья", "Купить хлеб", NOON - 3_600_000L, 1, 10));
        items.add(new DigestBuilder.Item("Друзья", repeat("очень длинный текст ", 40), NOON, 7, 55));

        String big = DigestBuilder.build(items, NOON, 5000, true, UTC);
        check(big.contains("Работа"), "digest contains chat name");
        check(big.contains("Дайджест"), "RU digest header");
        check(big.length() <= 5000, "big digest fits");
        int firstLine = big.indexOf('\n', 0);
        String firstItem = firstLine < 0 ? "" : big.substring(firstLine + 1, Math.min(big.length(),
                big.indexOf('\n', firstLine + 1) < 0 ? big.length() : big.indexOf('\n',
                        firstLine + 1)));
        check(firstItem.contains("Работа"), "urgent item goes first: " + firstItem);

        int[] limits = {10, 40, 80, 120, 200, 400, 1000};
        for (int limit : limits) {
            String out = DigestBuilder.build(items, NOON, limit, true, UTC);
            check(out.length() <= limit, "digest respects maxChars=" + limit + " (got "
                    + out.length() + ")");
        }
        String tiny = DigestBuilder.build(items, NOON, 5, true, UTC);
        check(tiny.length() <= 5, "tiny digest is clamped");
        String truncated = DigestBuilder.build(items, NOON, 1000, true, UTC);
        check(truncated.contains("…"), "truncated digest has an ellipsis");
        check(DigestBuilder.build(items, NOON, 0, true, UTC).isEmpty(), "zero limit is empty");
        check(DigestBuilder.build(items, NOON, -5, true, UTC).isEmpty(), "negative limit is empty");

        String en = DigestBuilder.build(items, NOON, 1000, false, UTC);
        check(en.contains("Digest"), "EN digest header");
        check(en.contains("unread"), "EN unread label");
        eq(DigestBuilder.build(new ArrayList<DigestBuilder.Item>(), NOON, 200, true, UTC)
                .contains("Нет важных сообщений"), true, "empty RU digest");
        eq(DigestBuilder.build(null, NOON, 200, false, UTC).contains("No important messages"),
                true, "null items digest");
        eq(DigestBuilder.unreadLabel(1, true), "1 непрочитанное", "singular unread");
        eq(DigestBuilder.unreadLabel(3, true), "3 непрочитанных", "few unread");
        eq(DigestBuilder.unreadLabel(5, true), "5 непрочитанных", "many unread");
        eq(DigestBuilder.unreadLabel(2, false), "2 unread", "EN unread");
        eq(DigestBuilder.urgencyLabel(85, true), "срочно", "urgent label");
        eq(DigestBuilder.urgencyLabel(55, false), "important", "important label");
        eq(DigestBuilder.urgencyLabel(10, true), null, "no label for low urgency");

        List<DigestBuilder.Item> many = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            many.add(new DigestBuilder.Item("Чат " + i, "текст " + i, NOON - i * 1000L, i % 4, 50));
        }
        String capped = DigestBuilder.build(many, NOON, 900, true, UTC);
        check(capped.length() <= 900, "many items fit: " + capped.length());
        check(capped.contains("ещё"), "many items report the remainder");
        String cappedTight = DigestBuilder.build(many, NOON, 600, true, UTC);
        check(cappedTight.length() <= 600, "tight digest fits: " + cappedTight.length());
    }

    // ------------------------------------------------------------------ briefing

    private static void briefing() {
        List<DigestBuilder.Item> important = new ArrayList<>();
        important.add(new DigestBuilder.Item("Работа", "Созвон в 15:00", NOON, 3, 85));
        List<String> tasks = new ArrayList<>(Arrays.asList("Купить хлеб", "Оплатить счёт"));
        List<String> reminders = new ArrayList<>(Collections.singletonList("Позвонить маме"));
        String ru = MorningBriefing.build(important, tasks, reminders, true);
        check(ru.contains("Доброе утро"), "RU briefing header");
        check(ru.contains("Важное"), "RU important section");
        check(ru.contains("Задачи"), "RU tasks section");
        check(ru.contains("Напоминания"), "RU reminders section");
        check(ru.contains("Купить хлеб"), "RU task text");
        check(ru.contains("Позвонить маме"), "RU reminder text");
        check(ru.contains("Созвон в 15:00"), "RU important text");

        String en = MorningBriefing.build(important, tasks, reminders, false);
        check(en.contains("Good morning"), "EN briefing header");
        check(en.contains("Tasks"), "EN tasks section");

        String empty = MorningBriefing.build(null, null, null, true);
        check(empty.contains("ничего важного"), "empty RU briefing: " + empty);
        check(MorningBriefing.build(new ArrayList<DigestBuilder.Item>(),
                Collections.<String>emptyList(), null, false).contains("Nothing important"),
                "empty EN briefing");

        List<String> manyTasks = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            manyTasks.add(repeat("задача " + i + " ", 30));
        }
        List<DigestBuilder.Item> manyItems = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            manyItems.add(new DigestBuilder.Item("Чат " + i, repeat("текст ", 50), NOON, 1, 90));
        }
        String huge = MorningBriefing.build(manyItems, manyTasks, reminders, true);
        check(huge.length() <= MorningBriefing.MAX_TOTAL_CHARS, "briefing is clamped: "
                + huge.length());
        check(MorningBriefing.build(manyItems, null, null, false).length() <= 2000,
                "briefing clamped without tasks");
    }

    // ------------------------------------------------------------------ macro

    private static void macro() {
        List<String> steps = new ArrayList<>(Arrays.asList(
                "Привет, {sender}!", "Чат: {chat}", "{date} {time}", "{datetime}",
                "{weekday}", "id {sender}", "{unknown}", "  ", null));
        List<String> expanded = MacroChain.expand(steps, "Иван", "Работа", NOON, UTC);
        eq(expanded.size(), 7, "macro step count");
        eq(expanded.get(0), "Привет, Иван!", "macro sender");
        eq(expanded.get(1), "Чат: Работа", "macro chat");
        eq(expanded.get(2), "29.11.2026 12:00", "macro date and time");
        eq(expanded.get(3), "29.11.2026 12:00", "macro datetime");
        eq(expanded.get(4), "воскресенье", "macro weekday");
        eq(expanded.get(5), "id Иван", "macro placeholder mid-text");
        eq(expanded.get(6), "{unknown}", "unknown placeholder preserved");
        check(MacroChain.expand(null, "a", "b", NOON).isEmpty(), "null steps");
        check(MacroChain.expand(new ArrayList<String>(), "a", "b", NOON).isEmpty(), "empty steps");

        List<String> nullNames = MacroChain.expand(
                Arrays.asList("{sender}|{chat}"), null, null, NOON);
        eq(nullNames.get(0), "|", "null names expand to empty strings");

        List<String> capped = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            capped.add("step " + i);
        }
        eq(MacroChain.expand(capped, null, null, NOON).size(), MacroChain.MAX_STEPS,
                "macro step cap");
        List<String> oversize = MacroChain.expand(
                Collections.singletonList(repeat("x", 600)), null, null, NOON);
        eq(oversize.size(), 1, "oversize step kept");
        eq(oversize.get(0).length(), MacroChain.MAX_STEP_LENGTH, "oversize step truncated");
        eq(MacroChain.substitute(null, null), "", "substitute null template");
        eq(MacroChain.substitute("plain", null), "plain", "substitute null variables");
        eq(MacroChain.substitute("100% {sender}", Collections.singletonMap("sender", "A")),
                "100% A", "substitute map");
        Map<String, String> vars = MacroChain.variables("A", "B", NOON, UTC);
        eq(vars.get("date"), "29.11.2026", "variables date");
        eq(vars.get("millis"), Long.toString(NOON), "variables millis");
        List<String> tzShift = MacroChain.expand(Collections.singletonList("{time}"), null, null,
                NOON, TimeZone.getTimeZone("Europe/Moscow"));
        eq(tzShift.get(0), "15:00", "macro honors the time zone");
    }

    // ------------------------------------------------------------------ garbage

    private static void garbage() {
        String[] samples = {null, "", " ", repeat("x", 9000), "\u0000\u0001", "🙂",
                "{\"id\":9}", "[]", "null", "\\", "a|b", ".*"};
        for (String sample : samples) {
            boolean ok = true;
            try {
                AutomationRule.listFromJson(sample);
                AutomationRule.fromJson(null).toJson();
                List<AutomationRule> rules = new ArrayList<>();
                AutomationRule rule = rule("g", sample);
                rule.regex = sample;
                rules.add(rule);
                RuleEngine.evaluate(ctx(sample, 1), rules, new RuleEngine.Memory(), NOON);
                NotificationRouter.Event event = new NotificationRouter.Event(sample, sample, sample);
                event.unreadCount = Integer.MAX_VALUE;
                event.senderId = Long.MIN_VALUE;
                NotificationRouter.route(event, null, NOON);
                NotificationRouter.route(event, new NotificationRouter.Config(), Long.MIN_VALUE);
                DigestBuilder.build(Collections.singletonList(new DigestBuilder.Item(sample, sample,
                        Long.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE)), NOON, 300, true);
                MorningBriefing.build(Collections.singletonList(new DigestBuilder.Item(sample,
                        sample, 0, -5, 999)), Collections.singletonList(sample), null, false);
                MacroChain.expand(Collections.singletonList(sample), sample, sample, Long.MIN_VALUE);
                MacroChain.expand(Collections.singletonList(sample), null, null, Long.MAX_VALUE);
            } catch (RuntimeException e) {
                ok = false;
                System.out.println("FAIL: garbage threw " + e + " for '" + sample + "'");
            }
            check(ok, "automation garbage is handled: " + sample);
        }
        check(NotificationRouter.urgencyOf(null, null) == 0, "null urgency");
        NotificationRouter.Event huge = new NotificationRouter.Event();
        huge.unreadCount = Integer.MAX_VALUE;
        check(NotificationRouter.urgencyOf(huge, "привет") <= 100, "urgency is clamped");
        check(AutomationRule.listFromJson(repeat("[", 500)).size() == 0,
                "broken json array is empty");
        check(RuleEngine.evaluate(ctx("x", 1),
                Collections.singletonList(rule("r", "x")), new RuleEngine.Memory(),
                Long.MIN_VALUE).size() >= 0, "extreme now does not throw");
        eq(MacroChain.expand(Collections.singletonList("hi"), null, null, Long.MAX_VALUE).size(),
                1, "extreme now macro");
    }

    // ------------------------------------------------------------------ helpers

    private static AutomationRule rule(String id, String... keywords) {
        AutomationRule rule = new AutomationRule();
        rule.id = id;
        rule.name = id;
        rule.keywords = new ArrayList<>(Arrays.asList(keywords));
        return rule;
    }

    private static MessageContext ctx(String text, long senderId) {
        return new MessageContext(10L, senderId, text, NOON);
    }

    private static long utc(int year, int month, int day, int hour, int minute) {
        GregorianCalendar calendar = new GregorianCalendar(UTC);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static String repeat(String value, int times) {
        StringBuilder sb = new StringBuilder(value.length() * times);
        for (int i = 0; i < times; i++) {
            sb.append(value);
        }
        return sb.toString();
    }

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + message);
        }
    }

    private static void eq(Object actual, Object expected, String message) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        check(ok, message + " (expected '" + expected + "', got '" + actual + "')");
    }

    private static void eq(long actual, long expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(int actual, int expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(boolean actual, boolean expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(double actual, double expected, double eps, String message) {
        check(!Double.isNaN(actual) && Math.abs(actual - expected) <= eps,
                message + " (expected " + expected + ", got " + actual + ")");
    }

    private PackTests() {
    }
}
