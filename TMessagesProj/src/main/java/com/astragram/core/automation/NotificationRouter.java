package com.astragram.core.automation;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Decides whether an incoming message should produce a notification, whether it should be silent,
 * which channel to use, how to group it and why (the reason is shown in the app's diagnostics).
 *
 * <p>Quiet hours support overnight windows ({@code 23:00-07:00}), exceptions by contact id/name and
 * by words, plus an urgency override for genuinely urgent messages.</p>
 *
 * <p>Time of day is computed in UTC on purpose: the API has no time zone parameter, so a fixed zone
 * keeps the result deterministic. The app can pre-shift {@code nowMillis} (or use
 * {@link RuleEngine#localMinute}) if it needs the local clock.</p>
 */
public final class NotificationRouter {

    public static final String CHANNEL_NONE = "none";
    public static final String CHANNEL_SILENT = "silent";
    public static final String CHANNEL_NORMAL = "normal";
    public static final String CHANNEL_HIGH = "high";

    /** Urgency at which quiet hours are overridden and the notification is delivered silently. */
    public static final int QUIET_BYPASS_URGENCY = 80;
    /** Urgency below which a normal notification is delivered silently. */
    public static final int SILENT_URGENCY = 30;
    /** Urgency at which the notification goes to the high-priority channel. */
    public static final int HIGH_URGENCY = 80;

    private static final String[] URGENT_WORDS = {
            "срочно", "очень срочно", "срочный", "немедленно", "критично", "прямо сейчас",
            "до конца дня", "asap", "urgent", "emergency", "critical", "immediately"};

    public static final class Config {
        public boolean quietEnabled;
        public int quietStart = 23 * 60;
        public int quietEnd = 7 * 60;
        public Set<String> exceptionContacts = new HashSet<>();
        public List<String> exceptionWords = new ArrayList<>();
        public boolean urgencyGrouping = true;

        public Config() {
        }

        public Config(boolean quietEnabled, int quietStart, int quietEnd) {
            this.quietEnabled = quietEnabled;
            this.quietStart = quietStart;
            this.quietEnd = quietEnd;
        }
    }

    public static final class Event {
        public String chatTitle = "";
        public String senderName = "";
        public String text = "";
        public long chatId;
        public long senderId;
        public boolean direct;
        public boolean mention;
        public boolean replyToMe;
        public int unreadCount;

        public Event() {
        }

        public Event(String chatTitle, String senderName, String text) {
            this.chatTitle = chatTitle == null ? "" : chatTitle;
            this.senderName = senderName == null ? "" : senderName;
            this.text = text == null ? "" : text;
        }
    }

    public static final class Decision {
        public boolean allow;
        public boolean silent;
        public String channel = CHANNEL_NONE;
        public String groupKey = "";
        public String reason = "";
        public int urgency;

        public Decision() {
        }

        public Decision(boolean allow, boolean silent, String channel, String groupKey,
                        String reason, int urgency) {
            this.allow = allow;
            this.silent = silent;
            this.channel = channel;
            this.groupKey = groupKey == null ? "" : groupKey;
            this.reason = reason == null ? "" : reason;
            this.urgency = urgency;
        }

        @Override
        public String toString() {
            return "Decision{allow=" + allow + ", silent=" + silent + ", channel='" + channel
                    + "', groupKey='" + groupKey + "', urgency=" + urgency + ", reason='"
                    + reason + "'}";
        }
    }

    private NotificationRouter() {
    }

    public static Decision route(Event event, Config config, long nowMillis) {
        if (event == null) {
            return new Decision(false, true, CHANNEL_NONE, "", "Нет события для маршрутизации", 0);
        }
        Config cfg = config == null ? new Config() : config;
        String text = event.text == null ? "" : event.text;
        int urgency = urgencyOf(event, text);
        List<String> factors = factorsOf(event, text);
        String groupKey = groupKeyOf(cfg, event, urgency);
        int minute = RuleEngine.localMinute(nowMillis, java.util.TimeZone.getTimeZone("UTC"));
        boolean quiet = cfg.quietEnabled && isQuiet(cfg.quietStart, cfg.quietEnd, minute);
        if (quiet) {
            String window = hhmm(cfg.quietStart) + "–" + hhmm(cfg.quietEnd);
            boolean contactException = isContactException(cfg, event);
            boolean wordException = isWordException(cfg, text);
            if (contactException || wordException) {
                boolean silent = urgency < 60;
                String reason = "Тихие часы (" + window + "): исключение — "
                        + (contactException ? "контакт" : "ключевое слово");
                return new Decision(true, silent, channelOf(urgency, silent), groupKey, reason,
                        urgency);
            }
            if (urgency >= QUIET_BYPASS_URGENCY) {
                return new Decision(true, true, CHANNEL_SILENT, groupKey,
                        "Тихие часы (" + window + "): высокий приоритет, доставлено без звука",
                        urgency);
            }
            return new Decision(false, true, CHANNEL_NONE, groupKey,
                    "Тихие часы (" + window + "): уведомление подавлено", urgency);
        }
        boolean silent = urgency < SILENT_URGENCY;
        String channel = channelOf(urgency, silent);
        return new Decision(true, silent, channel, groupKey, reasonOf(urgency, silent, factors),
                urgency);
    }

    /** {@code true} when the minute of day falls inside the (possibly overnight) quiet window. */
    public static boolean isQuiet(int startMinute, int endMinute, int minuteOfDay) {
        if (startMinute < 0 || startMinute > 1439 || endMinute < 0 || endMinute > 1439) {
            return false;
        }
        if (startMinute == endMinute) {
            return false;
        }
        int minute = Math.max(0, Math.min(minuteOfDay, 1439));
        if (startMinute < endMinute) {
            return minute >= startMinute && minute < endMinute;
        }
        return minute >= startMinute || minute < endMinute;
    }

    /** Urgency score 0..100. */
    public static int urgencyOf(Event event, String text) {
        if (event == null) {
            return 0;
        }
        int score = 0;
        if (event.direct) {
            score += 25;
        }
        if (event.mention) {
            score += 20;
        }
        if (event.replyToMe) {
            score += 25;
        }
        if (containsUrgentWord(text)) {
            score += 30;
        }
        int unread = Math.max(0, Math.min(event.unreadCount, 1000));
        if (unread >= 2) {
            score += Math.min(20, unread * 2);
        }
        return Math.min(100, score);
    }

    private static List<String> factorsOf(Event event, String text) {
        List<String> factors = new ArrayList<>();
        if (event.direct) {
            factors.add("личное сообщение");
        }
        if (event.mention) {
            factors.add("упоминание");
        }
        if (event.replyToMe) {
            factors.add("ответ вам");
        }
        if (containsUrgentWord(text)) {
            factors.add("срочные слова");
        }
        int unread = Math.max(0, Math.min(event.unreadCount, 1000));
        if (unread >= 2) {
            factors.add(unread + " непрочитанных");
        }
        return factors;
    }

    private static String reasonOf(int urgency, boolean silent, List<String> factors) {
        String joined = Strings.join(factors, ", ");
        if (urgency >= HIGH_URGENCY) {
            return "Высокий приоритет: " + (joined.isEmpty() ? "срочное сообщение" : joined);
        }
        if (silent) {
            return "Приглушено: " + (joined.isEmpty() ? "нет прямого обращения" : joined);
        }
        return joined.isEmpty() ? "Обычное уведомление" : "Уведомление: " + joined;
    }

    private static String channelOf(int urgency, boolean silent) {
        if (urgency >= HIGH_URGENCY) {
            return CHANNEL_HIGH;
        }
        return silent ? CHANNEL_SILENT : CHANNEL_NORMAL;
    }

    private static String groupKeyOf(Config config, Event event, int urgency) {
        if (event.chatId <= 0) {
            return "";
        }
        if (config != null && config.urgencyGrouping && urgency >= 60) {
            return "urgent:" + event.chatId;
        }
        return "chat:" + event.chatId;
    }

    private static boolean isContactException(Config config, Event event) {
        Set<String> contacts = config.exceptionContacts;
        if (contacts == null || contacts.isEmpty()) {
            return false;
        }
        String id = Long.toString(event.senderId);
        String name = event.senderName == null ? "" : event.senderName.trim();
        for (String raw : contacts) {
            if (raw == null) {
                continue;
            }
            String candidate = raw.trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (candidate.equals(id)) {
                return true;
            }
            if (!name.isEmpty() && candidate.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWordException(Config config, String text) {
        List<String> words = config.exceptionWords;
        if (words == null || words.isEmpty() || Strings.isBlank(text)) {
            return false;
        }
        for (String word : words) {
            if (RuleEngine.containsToken(text, word, false)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsUrgentWord(String text) {
        if (Strings.isBlank(text)) {
            return false;
        }
        for (String word : URGENT_WORDS) {
            if (RuleEngine.containsToken(text, word, false)) {
                return true;
            }
        }
        return false;
    }

    private static String hhmm(int minute) {
        int value = Math.max(0, Math.min(minute, 1439));
        return String.format(Locale.US, "%02d:%02d", value / 60, value % 60);
    }
}
