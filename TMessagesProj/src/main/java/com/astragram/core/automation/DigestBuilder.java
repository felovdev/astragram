package com.astragram.core.automation;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Builds a short "what did I miss" digest out of important chats.
 *
 * <p>Output is bounded by {@code maxChars}; items are sorted by urgency then recency, and if not
 * everything fits the digest ends with "… ещё N". The four-argument overload formats times in UTC
 * (deterministic); pass a {@link TimeZone} with the five-argument overload for local time.</p>
 */
public final class DigestBuilder {

    public static final int MAX_ITEMS = 40;
    public static final int MAX_TEXT_CHARS = 140;
    public static final int MAX_CHAT_CHARS = 40;

    public static final class Item {
        public String chat = "";
        public String text = "";
        public long time;
        public int unread;
        public int urgency;

        public Item() {
        }

        public Item(String chat, String text, long time, int unread, int urgency) {
            this.chat = chat == null ? "" : chat;
            this.text = text == null ? "" : text;
            this.time = time;
            this.unread = unread;
            this.urgency = urgency;
        }

        @Override
        public String toString() {
            return "Item{" + chat + ", urgency=" + urgency + ", unread=" + unread + "}";
        }
    }

    private static final Comparator<Item> ORDER = new Comparator<Item>() {
        @Override
        public int compare(Item a, Item b) {
            if (a.urgency != b.urgency) {
                return a.urgency > b.urgency ? -1 : 1;
            }
            if (a.time != b.time) {
                return a.time > b.time ? -1 : 1;
            }
            String ca = a.chat == null ? "" : a.chat;
            String cb = b.chat == null ? "" : b.chat;
            return ca.compareToIgnoreCase(cb);
        }
    };

    private DigestBuilder() {
    }

    public static String build(List<Item> items, long now, int maxChars, boolean ru) {
        return build(items, now, maxChars, ru, TimeZone.getTimeZone("UTC"));
    }

    public static String build(List<Item> items, long now, int maxChars, boolean ru, TimeZone tz) {
        if (maxChars <= 0) {
            return "";
        }
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        List<Item> sorted = new ArrayList<>();
        if (items != null) {
            for (Item item : items) {
                if (item != null) {
                    sorted.add(item);
                }
            }
        }
        Collections.sort(sorted, ORDER);
        String header = (ru ? "Дайджест · " : "Digest · ") + formatDateTime(now, zone, ru);
        if (sorted.isEmpty()) {
            return clamp(header + "\n\n" + (ru ? "Нет важных сообщений." : "No important messages."),
                    maxChars);
        }
        int total = Math.min(sorted.size(), MAX_ITEMS);
        StringBuilder sb = new StringBuilder(header);
        int shown = 0;
        for (int i = 0; i < total; i++) {
            String block = renderItem(i + 1, sorted.get(i), ru, zone);
            if (sb.length() + 1 + block.length() > maxChars) {
                break;
            }
            sb.append('\n').append(block);
            shown++;
        }
        int remaining = sorted.size() - shown;
        if (remaining > 0) {
            String footer = "\n" + (ru ? "… ещё " + remaining : "… +" + remaining + " more");
            if (sb.length() + footer.length() <= maxChars) {
                sb.append(footer);
            }
        }
        return clamp(sb.toString(), maxChars);
    }

    /** One digest entry (header line plus an optional quoted text line). */
    public static String renderItem(int index, Item item, boolean ru, TimeZone tz) {
        StringBuilder sb = new StringBuilder();
        String chat = item.chat == null ? "" : Strings.normalizeSpace(item.chat);
        if (chat.isEmpty()) {
            chat = ru ? "Без названия" : "Untitled";
        }
        sb.append(index).append(". ").append(Strings.truncate(chat, MAX_CHAT_CHARS));
        if (item.time > 0) {
            sb.append(" · ").append(formatTime(item.time, tz == null
                    ? TimeZone.getTimeZone("UTC") : tz));
        }
        if (item.unread > 0) {
            sb.append(" · ").append(unreadLabel(item.unread, ru));
        }
        String urgency = urgencyLabel(item.urgency, ru);
        if (urgency != null) {
            sb.append(" · ").append(urgency);
        }
        String text = item.text == null ? "" : Strings.normalizeSpace(item.text);
        if (!text.isEmpty()) {
            sb.append('\n').append("   ").append(quote(Strings.truncate(text, MAX_TEXT_CHARS), ru));
        }
        return sb.toString();
    }

    public static String unreadLabel(int count, boolean ru) {
        int n = Math.max(0, count);
        if (!ru) {
            return n + " unread";
        }
        if (n == 1) {
            return "1 непрочитанное";
        }
        return n + " " + plural(n, "непрочитанное", "непрочитанных", "непрочитанных");
    }

    public static String urgencyLabel(int urgency, boolean ru) {
        if (urgency >= 80) {
            return ru ? "срочно" : "urgent";
        }
        if (urgency >= 50) {
            return ru ? "важно" : "important";
        }
        return null;
    }

    static String plural(int n, String one, String few, String many) {
        int mod100 = n % 100;
        int mod10 = n % 10;
        if (mod10 == 1 && mod100 != 11) {
            return one;
        }
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
            return few;
        }
        return many;
    }

    static String quote(String text, boolean ru) {
        return ru ? "\u00AB" + text + "\u00BB" : "\"" + text + "\"";
    }

    static String formatDate(long millis, TimeZone tz, boolean ru) {
        GregorianCalendar c = new GregorianCalendar(tz);
        c.setTimeInMillis(millis);
        if (ru) {
            return String.format(Locale.US, "%02d.%02d.%04d", c.get(Calendar.DAY_OF_MONTH),
                    c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
        }
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR),
                c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static String formatTime(long millis, TimeZone tz) {
        GregorianCalendar c = new GregorianCalendar(tz);
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE));
    }

    static String formatDateTime(long millis, TimeZone tz, boolean ru) {
        return formatDate(millis, tz, ru) + " " + formatTime(millis, tz);
    }

    private static String clamp(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return Strings.truncate(text, maxChars);
    }
}
