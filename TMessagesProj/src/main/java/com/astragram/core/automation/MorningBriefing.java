package com.astragram.core.automation;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.List;

/**
 * Short morning briefing: a few important chats, open tasks and reminders. Pure text, bounded in
 * size, RU or EN.
 */
public final class MorningBriefing {

    public static final int MAX_IMPORTANT = 5;
    public static final int MAX_TASKS = 7;
    public static final int MAX_REMINDERS = 5;
    public static final int MAX_BULLET_CHARS = 140;
    public static final int MAX_TOTAL_CHARS = 2000;

    private MorningBriefing() {
    }

    public static String build(List<DigestBuilder.Item> important, List<String> tasks,
                               List<String> reminders, boolean ru) {
        String header = ru ? "Доброе утро!" : "Good morning!";
        int total = 0;
        if (important != null) {
            total += important.size();
        }
        if (tasks != null) {
            total += tasks.size();
        }
        if (reminders != null) {
            total += reminders.size();
        }
        StringBuilder sb = new StringBuilder(header);
        if (total == 0) {
            sb.append('\n').append(ru ? "На сегодня ничего важного." : "Nothing important today.");
            return clamp(sb.toString());
        }
        int written = 0;
        written += appendImportant(sb, important, ru);
        written += appendStrings(sb, tasks, MAX_TASKS, ru ? "Задачи:" : "Tasks:", ru);
        written += appendStrings(sb, reminders, MAX_REMINDERS, ru ? "Напоминания:" : "Reminders:",
                ru);
        if (written == 0) {
            sb.append('\n').append(ru ? "На сегодня ничего важного." : "Nothing important today.");
        }
        return clamp(sb.toString());
    }

    private static int appendImportant(StringBuilder sb, List<DigestBuilder.Item> items,
                                       boolean ru) {
        if (items == null || items.isEmpty()) {
            return 0;
        }
        List<DigestBuilder.Item> sorted = new ArrayList<>();
        for (DigestBuilder.Item item : items) {
            if (item != null) {
                sorted.add(item);
            }
        }
        if (sorted.isEmpty()) {
            return 0;
        }
        java.util.Collections.sort(sorted, new java.util.Comparator<DigestBuilder.Item>() {
            @Override
            public int compare(DigestBuilder.Item a, DigestBuilder.Item b) {
                if (a.urgency != b.urgency) {
                    return a.urgency > b.urgency ? -1 : 1;
                }
                return a.time == b.time ? 0 : (a.time > b.time ? -1 : 1);
            }
        });
        sb.append('\n').append(ru ? "Важное:" : "Important:");
        int written = 0;
        int limit = Math.min(sorted.size(), MAX_IMPORTANT);
        for (int i = 0; i < limit; i++) {
            DigestBuilder.Item item = sorted.get(i);
            if (item == null) {
                continue;
            }
            String chat = Strings.normalizeSpace(item.chat == null ? "" : item.chat);
            if (chat.isEmpty()) {
                chat = ru ? "Без названия" : "Untitled";
            }
            String text = Strings.normalizeSpace(item.text == null ? "" : item.text);
            String bullet = chat + (text.isEmpty() ? "" : ": " + text);
            sb.append('\n').append("• ").append(Strings.truncate(bullet, MAX_BULLET_CHARS));
            written++;
        }
        int remaining = sorted.size() - limit;
        if (remaining > 0) {
            sb.append('\n').append("• ").append(ru ? "… и ещё " + remaining
                    : "… and " + remaining + " more");
        }
        return written;
    }

    private static int appendStrings(StringBuilder sb, List<String> values, int limit,
                                     String title, boolean ru) {
        if (values == null || values.isEmpty()) {
            return 0;
        }
        List<String> cleaned = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                cleaned.add(value.trim());
            }
        }
        if (cleaned.isEmpty()) {
            return 0;
        }
        sb.append('\n').append(title);
        int written = 0;
        for (int i = 0; i < Math.min(cleaned.size(), limit); i++) {
            sb.append('\n').append("• ").append(Strings.truncate(cleaned.get(i), MAX_BULLET_CHARS));
            written++;
        }
        int remaining = cleaned.size() - Math.min(cleaned.size(), limit);
        if (remaining > 0) {
            sb.append('\n').append("• ").append(ru ? "… и ещё " + remaining
                    : "… and " + remaining + " more");
        }
        return written;
    }

    private static String clamp(String text) {
        if (text.length() <= MAX_TOTAL_CHARS) {
            return text;
        }
        return Strings.truncate(text, MAX_TOTAL_CHARS);
    }
}
