package com.astragram.core.automation;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Expands macro steps with {@code {placeholder}} variables.
 *
 * <p>Supported placeholders: {@code {sender}}, {@code {chat}}, {@code {time}}, {@code {date}},
 * {@code {datetime}}, {@code {now}} (alias of datetime), {@code {millis}}, {@code {weekday}}.
 * Unknown placeholders are kept verbatim so a macro is never silently mangled. Times are formatted
 * in UTC unless a {@link TimeZone} is passed explicitly.</p>
 *
 * <p>Safety caps: at most {@link #MAX_STEPS} steps, {@link #MAX_STEP_LENGTH} chars per step and
 * {@link #MAX_TOTAL_CHARS} chars overall. {@code null} and blank steps are skipped.</p>
 */
public final class MacroChain {

    public static final int MAX_STEPS = 32;
    public static final int MAX_STEP_LENGTH = 500;
    public static final int MAX_TOTAL_CHARS = 8000;

    private static final String[] RU_WEEKDAYS = {
            "воскресенье", "понедельник", "вторник", "среда", "четверг", "пятница", "суббота"};

    private MacroChain() {
    }

    public static List<String> expand(List<String> steps, String senderName, String chatName,
                                      long now) {
        return expand(steps, senderName, chatName, now, TimeZone.getTimeZone("UTC"));
    }

    public static List<String> expand(List<String> steps, String senderName, String chatName,
                                      long now, TimeZone tz) {
        List<String> result = new ArrayList<>();
        if (steps == null || steps.isEmpty()) {
            return result;
        }
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        Map<String, String> variables = variables(senderName, chatName, now, zone);
        int totalChars = 0;
        for (String step : steps) {
            if (result.size() >= MAX_STEPS || totalChars >= MAX_TOTAL_CHARS) {
                break;
            }
            if (step == null || step.trim().isEmpty()) {
                continue;
            }
            String expanded = substitute(step, variables);
            if (expanded.length() > MAX_STEP_LENGTH) {
                expanded = Strings.truncate(expanded, MAX_STEP_LENGTH);
            }
            int room = MAX_TOTAL_CHARS - totalChars;
            if (expanded.length() > room) {
                expanded = Strings.truncate(expanded, Math.max(0, room));
            }
            if (expanded.isEmpty()) {
                break;
            }
            result.add(expanded);
            totalChars += expanded.length();
        }
        return Collections.unmodifiableList(result);
    }

    /** All supported variable values for the given moment. */
    public static Map<String, String> variables(String senderName, String chatName, long now,
                                                TimeZone tz) {
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        GregorianCalendar c = new GregorianCalendar(zone);
        c.setTimeInMillis(now);
        String time = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE));
        String date = String.format(Locale.US, "%02d.%02d.%04d", c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
        String datetime = date + " " + time;
        Map<String, String> map = new LinkedHashMap<>();
        map.put("sender", senderName == null ? "" : senderName.trim());
        map.put("chat", chatName == null ? "" : chatName.trim());
        map.put("time", time);
        map.put("date", date);
        map.put("datetime", datetime);
        map.put("now", datetime);
        map.put("millis", Long.toString(now));
        map.put("weekday", RU_WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1]);
        return map;
    }

    /** Replaces {@code {name}} placeholders; unknown names are left intact. */
    public static String substitute(String template, Map<String, String> variables) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        if (variables == null || variables.isEmpty()) {
            return template;
        }
        StringBuilder sb = new StringBuilder(template.length());
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if (c == '{') {
                int close = template.indexOf('}', i + 1);
                if (close > i + 1) {
                    String name = Strings.trimLower(template.substring(i + 1, close));
                    String value = variables.get(name);
                    if (value != null) {
                        sb.append(value);
                        i = close + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }
}
