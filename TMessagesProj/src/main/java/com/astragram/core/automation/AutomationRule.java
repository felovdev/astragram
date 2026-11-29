package com.astragram.core.automation;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One automation rule: trigger conditions (keywords / regex, sender, time window) plus actions.
 *
 * <p>JSON shape is the same as the public fields, so settings exported by the app stay readable and
 * forward compatible. Unknown keys are ignored, unknown actions are kept but reported by
 * {@link #validate()}.</p>
 */
public final class AutomationRule {

    public static final String ACTION_REPLY = "reply";
    public static final String ACTION_NOTIFY = "notify";
    public static final String ACTION_ARCHIVE = "archive";
    public static final String ACTION_MUTE = "mute";
    public static final String ACTION_TAG = "tag";
    public static final String ACTION_MACRO = "macro";

    public static final Set<String> KNOWN_ACTIONS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(ACTION_REPLY, ACTION_NOTIFY, ACTION_ARCHIVE,
                    ACTION_MUTE, ACTION_TAG, ACTION_MACRO)));

    public static final int MAX_KEYWORDS = 64;
    public static final int MAX_KEYWORD_LENGTH = 128;
    public static final int MAX_REGEX_LENGTH = 512;
    public static final int MAX_ACTIONS = 16;
    public static final int MAX_MACRO_STEPS = 32;
    public static final int MAX_MACRO_STEP_LENGTH = 200;

    public String id = "";
    public String name = "";
    public String replyText = "";
    public String tag = "";
    public String regex = "";
    public List<String> keywords = new ArrayList<>();
    public boolean enabled = true;
    public boolean caseSensitive;
    public int cooldownSeconds;
    public int startMinute = -1;
    public int endMinute = -1;
    public long senderId;
    public List<String> actions = new ArrayList<>();
    public List<String> macroSteps = new ArrayList<>();

    public AutomationRule() {
    }

    // ------------------------------------------------------------------ json

    public static AutomationRule fromJson(Map<String, Object> map) {
        AutomationRule rule = new AutomationRule();
        if (map == null) {
            return rule;
        }
        rule.id = JsonLite.optString(map, "id", "");
        rule.name = JsonLite.optString(map, "name", "");
        rule.replyText = JsonLite.optString(map, "replyText", "");
        rule.tag = JsonLite.optString(map, "tag", "");
        rule.regex = JsonLite.optString(map, "regex", "");
        rule.enabled = JsonLite.optBoolean(map, "enabled", true);
        rule.caseSensitive = JsonLite.optBoolean(map, "caseSensitive", false);
        rule.cooldownSeconds = JsonLite.optInt(map, "cooldownSeconds", 0);
        rule.startMinute = normalizeMinute(JsonLite.optInt(map, "startMinute", -1));
        rule.endMinute = normalizeMinute(JsonLite.optInt(map, "endMinute", -1));
        rule.senderId = JsonLite.optLong(map, "senderId", 0);
        rule.keywords = stringList(JsonLite.optArray(map, "keywords"), MAX_KEYWORDS,
                MAX_KEYWORD_LENGTH);
        rule.actions = stringList(JsonLite.optArray(map, "actions"), MAX_ACTIONS, 64);
        rule.macroSteps = stringList(JsonLite.optArray(map, "macroSteps"), MAX_MACRO_STEPS,
                MAX_MACRO_STEP_LENGTH);
        return rule;
    }

    public Map<String, Object> toJson() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id == null ? "" : id);
        map.put("name", name == null ? "" : name);
        map.put("replyText", replyText == null ? "" : replyText);
        map.put("tag", tag == null ? "" : tag);
        map.put("regex", regex == null ? "" : regex);
        map.put("keywords", keywords == null ? new ArrayList<Object>() : new ArrayList<Object>(keywords));
        map.put("enabled", Boolean.valueOf(enabled));
        map.put("caseSensitive", Boolean.valueOf(caseSensitive));
        map.put("cooldownSeconds", Integer.valueOf(cooldownSeconds));
        map.put("startMinute", Integer.valueOf(startMinute));
        map.put("endMinute", Integer.valueOf(endMinute));
        map.put("senderId", Long.valueOf(senderId));
        map.put("actions", actions == null ? new ArrayList<Object>() : new ArrayList<Object>(actions));
        map.put("macroSteps", macroSteps == null ? new ArrayList<Object>()
                : new ArrayList<Object>(macroSteps));
        return map;
    }

    public static String listToJson(List<AutomationRule> rules) {
        List<Object> items = new ArrayList<>();
        if (rules != null) {
            for (AutomationRule rule : rules) {
                if (rule != null) {
                    items.add(rule.toJson());
                }
            }
        }
        return JsonLite.stringify(items);
    }

    public static List<AutomationRule> listFromJson(String json) {
        List<AutomationRule> result = new ArrayList<>();
        if (Strings.isBlank(json)) {
            return result;
        }
        Object parsed;
        try {
            parsed = JsonLite.parse(json);
        } catch (RuntimeException e) {
            return result;
        }
        if (!(parsed instanceof List)) {
            return result;
        }
        for (Object raw : (List<?>) parsed) {
            if (!(raw instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) raw;
            result.add(fromJson(map));
            if (result.size() >= 200) {
                break;
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ validation

    /** Returns human-readable (Russian) problems; an empty list means the rule is usable. */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();
        if (Strings.isBlank(name)) {
            problems.add("не задано имя правила");
        }
        boolean hasKeywords = keywords != null && !keywords.isEmpty();
        boolean hasRegex = !Strings.isBlank(regex);
        if (!hasKeywords && !hasRegex) {
            problems.add("правило не содержит условий (keywords или regex)");
        }
        if (regex != null && regex.length() > MAX_REGEX_LENGTH) {
            problems.add("regex длиннее " + MAX_REGEX_LENGTH + " символов");
        }
        if (!Strings.isBlank(regex)) {
            try {
                java.util.regex.Pattern.compile(regex);
            } catch (RuntimeException e) {
                problems.add("regex не компилируется: " + e.getMessage());
            }
        }
        if (keywords != null) {
            if (keywords.size() > MAX_KEYWORDS) {
                problems.add("слишком много ключевых слов (максимум " + MAX_KEYWORDS + ")");
            }
            for (String keyword : keywords) {
                if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
                    problems.add("ключевое слово длиннее " + MAX_KEYWORD_LENGTH + " символов");
                    break;
                }
            }
        }
        if (actions != null) {
            for (String action : actions) {
                if (action == null || action.trim().isEmpty()) {
                    problems.add("пустое действие");
                    continue;
                }
                if (!KNOWN_ACTIONS.contains(Strings.trimLower(action))) {
                    problems.add("неизвестное действие: " + action);
                }
            }
            List<String> effective = effectiveActions();
            if (effective.contains(ACTION_REPLY) && Strings.isBlank(replyText)) {
                problems.add("действие reply без replyText");
            }
            if (effective.contains(ACTION_MACRO) && (macroSteps == null || macroSteps.isEmpty())) {
                problems.add("действие macro без шагов");
            }
        }
        if (cooldownSeconds < 0) {
            problems.add("cooldownSeconds не может быть отрицательным");
        }
        if (startMinute < -1 || startMinute > 1439 || endMinute < -1 || endMinute > 1439) {
            problems.add("некорректное окно времени (0..1439 или -1)");
        }
        if (senderId < 0) {
            problems.add("senderId не может быть отрицательным");
        }
        return problems;
    }

    /** Actions that the engine is allowed to execute, in declaration order. */
    public List<String> effectiveActions() {
        List<String> result = new ArrayList<>();
        if (actions == null) {
            return result;
        }
        Set<String> seen = new HashSet<>();
        for (String action : actions) {
            String normalized = Strings.trimLower(action);
            if (KNOWN_ACTIONS.contains(normalized) && seen.add(normalized)) {
                result.add(normalized);
            }
        }
        return result;
    }

    public AutomationRule copy() {
        AutomationRule rule = new AutomationRule();
        rule.id = id;
        rule.name = name;
        rule.replyText = replyText;
        rule.tag = tag;
        rule.regex = regex;
        rule.keywords = keywords == null ? new ArrayList<String>() : new ArrayList<>(keywords);
        rule.enabled = enabled;
        rule.caseSensitive = caseSensitive;
        rule.cooldownSeconds = cooldownSeconds;
        rule.startMinute = startMinute;
        rule.endMinute = endMinute;
        rule.senderId = senderId;
        rule.actions = actions == null ? new ArrayList<String>() : new ArrayList<>(actions);
        rule.macroSteps = macroSteps == null ? new ArrayList<String>() : new ArrayList<>(macroSteps);
        return rule;
    }

    @Override
    public String toString() {
        return "AutomationRule{" + id + ", '" + name + "', enabled=" + enabled + ", keywords="
                + keywords + ", actions=" + actions + "}";
    }

    static String normalizeAction(String action) {
        return action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
    }

    private static int normalizeMinute(int minute) {
        if (minute < 0) {
            return -1;
        }
        return Math.min(minute, 1439);
    }

    private static List<String> stringList(List<Object> raw, int maxItems, int maxLength) {
        List<String> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        for (Object item : raw) {
            if (!(item instanceof String)) {
                continue;
            }
            String value = ((String) item).trim();
            if (value.isEmpty()) {
                continue;
            }
            if (value.length() > maxLength) {
                value = value.substring(0, maxLength);
            }
            result.add(value);
            if (result.size() >= maxItems) {
                break;
            }
        }
        return result;
    }
}
