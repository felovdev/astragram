package com.astragram.core.automation;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Evaluates automation rules against incoming messages.
 *
 * <p>A rule fires when the message passes every configured filter: sender, time window, cooldown
 * and at least one content trigger (keywords <b>or</b> regex - if both are configured, either one
 * is enough). Rules without any content trigger never fire.</p>
 *
 * <p>The four-argument {@code evaluate} works in UTC so results never depend on the device time
 * zone; pass a {@link TimeZone} explicitly when the rule windows must follow the user's local
 * clock (see the five-argument overload).</p>
 */
public final class RuleEngine {

    public static final int MAX_TEXT_LENGTH = 4096;

    /** Persistent cooldown bookkeeping; the app can back it with SharedPreferences. */
    public interface CooldownStore {
        /** Epoch millis of the last firing or {@code 0}. */
        long lastFired(String ruleId);

        void markFired(String ruleId, long at);
    }

    /** A fired rule and the actions to execute. */
    public static final class Match {
        public final AutomationRule rule;
        public final List<String> actions;
        public final String replyText;

        public Match(AutomationRule rule, List<String> actions, String replyText) {
            this.rule = rule;
            this.actions = actions == null ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(actions));
            this.replyText = replyText;
        }

        @Override
        public String toString() {
            return "Match{" + (rule == null ? "null" : rule.id) + ", actions=" + actions + "}";
        }
    }

    /** Simple in-memory cooldown store (handy for tests and for short-lived sessions). */
    public static final class Memory implements CooldownStore {
        private final Map<String, Long> lastFired = new HashMap<>();

        @Override
        public long lastFired(String ruleId) {
            if (ruleId == null) {
                return 0L;
            }
            Long value = lastFired.get(ruleId);
            return value == null ? 0L : value.longValue();
        }

        @Override
        public void markFired(String ruleId, long at) {
            if (ruleId != null) {
                lastFired.put(ruleId, Long.valueOf(at));
            }
        }

        public void clear() {
            lastFired.clear();
        }

        public int size() {
            return lastFired.size();
        }
    }

    private RuleEngine() {
    }

    public static List<Match> evaluate(MessageContext ctx, List<AutomationRule> rules,
                                       CooldownStore store, long now) {
        return evaluate(ctx, rules, store, now, TimeZone.getTimeZone("UTC"));
    }

    public static List<Match> evaluate(MessageContext ctx, List<AutomationRule> rules,
                                       CooldownStore store, long now, TimeZone tz) {
        List<Match> result = new ArrayList<>();
        if (ctx == null || rules == null || rules.isEmpty()) {
            return Collections.unmodifiableList(result);
        }
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        String text = ctx.text == null ? "" : ctx.text;
        if (text.length() > MAX_TEXT_LENGTH) {
            text = text.substring(0, MAX_TEXT_LENGTH);
        }
        for (AutomationRule rule : rules) {
            if (rule == null || !rule.enabled) {
                continue;
            }
            if (!senderMatches(rule, ctx.senderId)) {
                continue;
            }
            if (!inWindow(rule.startMinute, rule.endMinute, now, zone)) {
                continue;
            }
            if (!contentMatches(rule, text)) {
                continue;
            }
            String ruleId = rule.id == null ? "" : rule.id.trim();
            if (!ruleId.isEmpty() && store != null) {
                long cooldownMs = Math.max(0, rule.cooldownSeconds) * 1000L;
                if (cooldownMs > 0) {
                    long last = store.lastFired(ruleId);
                    if (last > 0 && now - last < cooldownMs) {
                        continue;
                    }
                }
            }
            if (!ruleId.isEmpty() && store != null) {
                store.markFired(ruleId, now);
            }
            result.add(new Match(rule, rule.effectiveActions(), trimToNull(rule.replyText)));
        }
        return Collections.unmodifiableList(result);
    }

    // ------------------------------------------------------------------ conditions

    public static boolean senderMatches(AutomationRule rule, long senderId) {
        return rule != null && (rule.senderId == 0L || rule.senderId == senderId);
    }

    /**
     * Time-window test in local minutes. {@code -1} means "unbounded"; {@code start > end} is an
     * overnight window ({@code 22:00-07:00}); equal bounds mean "all day".
     */
    public static boolean inWindow(int startMinute, int endMinute, long now, TimeZone tz) {
        int start = startMinute < 0 || startMinute > 1439 ? -1 : startMinute;
        int end = endMinute < 0 || endMinute > 1439 ? -1 : endMinute;
        if (start < 0 && end < 0) {
            return true;
        }
        int minute = localMinute(now, tz);
        if (start < 0) {
            return minute < end;
        }
        if (end < 0) {
            return minute >= start;
        }
        if (start == end) {
            return true;
        }
        if (start < end) {
            return minute >= start && minute < end;
        }
        return minute >= start || minute < end;
    }

    /** Current minute of day (0..1439) in the given zone. */
    public static int localMinute(long now, TimeZone tz) {
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        java.util.Calendar calendar = java.util.Calendar.getInstance(zone);
        calendar.setTimeInMillis(now);
        return calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60
                + calendar.get(java.util.Calendar.MINUTE);
    }

    /** Keyword and regex trigger (OR). Rules without triggers never match. */
    public static boolean contentMatches(AutomationRule rule, String text) {
        if (rule == null) {
            return false;
        }
        String source = text == null ? "" : text;
        boolean keywordTrigger = false;
        boolean regexTrigger = false;
        boolean hasKeyword = rule.keywords != null && !rule.keywords.isEmpty();
        boolean hasRegex = !Strings.isBlank(rule.regex);
        if (hasKeyword) {
            for (String keyword : rule.keywords) {
                if (keyword == null || keyword.isEmpty()) {
                    continue;
                }
                if (containsToken(source, keyword, rule.caseSensitive)) {
                    keywordTrigger = true;
                    break;
                }
            }
        }
        if (hasRegex && rule.regex.length() <= AutomationRule.MAX_REGEX_LENGTH) {
            int flags = Pattern.UNICODE_CASE;
            if (!rule.caseSensitive) {
                flags |= Pattern.CASE_INSENSITIVE;
            }
            try {
                Pattern pattern = Pattern.compile(rule.regex, flags);
                regexTrigger = pattern.matcher(source).find();
            } catch (PatternSyntaxException e) {
                regexTrigger = false;
            }
        }
        if (!hasKeyword && !hasRegex) {
            return false;
        }
        return keywordTrigger || regexTrigger;
    }

    /** Substring search that respects token boundaries (so "кот" does not match "который"). */
    public static boolean containsToken(String haystack, String needle, boolean caseSensitive) {
        if (haystack == null || needle == null || needle.isEmpty()) {
            return false;
        }
        String h = caseSensitive ? haystack : Strings.lower(haystack);
        String n = caseSensitive ? needle : Strings.lower(needle);
        int from = 0;
        while (true) {
            int index = h.indexOf(n, from);
            if (index < 0) {
                return false;
            }
            int end = index + n.length();
            boolean leftOk = index == 0 || !isWordChar(h.charAt(index - 1));
            boolean rightOk = end >= h.length() || !isWordChar(h.charAt(end));
            if (leftOk && rightOk) {
                return true;
            }
            from = index + 1;
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
