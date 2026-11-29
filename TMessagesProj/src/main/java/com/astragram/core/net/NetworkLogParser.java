package com.astragram.core.net;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tolerant parser for the log formats that show up in Telegram/Android bug reports. It never
 * throws: a line that cannot be understood is returned as an {@code UNKNOWN} entry whose message is
 * the original line.
 */
public final class NetworkLogParser {

    /** A parsed log line. */
    public static final class Entry {
        public long timestamp;
        public String level;
        public String tag;
        public String message;

        public Entry() {
            this(0L, "UNKNOWN", "", "");
        }

        public Entry(long timestamp, String level, String tag, String message) {
            this.timestamp = timestamp;
            this.level = level == null ? "UNKNOWN" : level;
            this.tag = tag == null ? "" : tag;
            this.message = message == null ? "" : message;
        }

        public boolean isError() {
            return "ERROR".equals(level) || "FATAL".equals(level) || "ASSERT".equals(level);
        }

        @Override
        public String toString() {
            return timestamp + " " + level + "/" + tag + ": " + message;
        }
    }

    private static final Map<String, String> LEVELS = new LinkedHashMap<>();

    static {
        LEVELS.put("V", "VERBOSE");
        LEVELS.put("VERBOSE", "VERBOSE");
        LEVELS.put("D", "DEBUG");
        LEVELS.put("DEBUG", "DEBUG");
        LEVELS.put("I", "INFO");
        LEVELS.put("INFO", "INFO");
        LEVELS.put("W", "WARN");
        LEVELS.put("WARN", "WARN");
        LEVELS.put("WARNING", "WARN");
        LEVELS.put("E", "ERROR");
        LEVELS.put("ERROR", "ERROR");
        LEVELS.put("F", "FATAL");
        LEVELS.put("FATAL", "FATAL");
        LEVELS.put("A", "ASSERT");
        LEVELS.put("ASSERT", "ASSERT");
        LEVELS.put("T", "TRACE");
        LEVELS.put("TRACE", "TRACE");
        LEVELS.put("N", "NOTICE");
        LEVELS.put("NOTICE", "NOTICE");
    }

    private static final Pattern ISO_TIMESTAMP = Pattern.compile(
            "^\\[?(\\d{4})-(\\d{2})-(\\d{2})[ T](\\d{2}):(\\d{2}):(\\d{2})(?:[.,](\\d{1,9}))?"
                    + "(Z|[+-]\\d{2}:?\\d{2})?\\]?\\s*");
    private static final Pattern DOTTED_TIMESTAMP = Pattern.compile(
            "^\\[?(\\d{1,2})[./](\\d{1,2})[./](\\d{2,4})[ T](\\d{2}):(\\d{2}):(\\d{2})(?:[.,](\\d{1,9}))?\\]?\\s*");
    private static final Pattern LOGCAT_DATE = Pattern.compile(
            "^(\\d{2})-(\\d{2})\\s+(\\d{2}):(\\d{2}):(\\d{2})(?:[.,](\\d{1,9}))?\\s+");
    private static final Pattern TIME_ONLY = Pattern.compile(
            "^\\[?(\\d{2}):(\\d{2}):(\\d{2})(?:[.,](\\d{1,9}))?\\]?\\s*");
    private static final Pattern EPOCH = Pattern.compile(
            "^\\[?(\\d{10,13})(?:[.,](\\d{1,3}))?\\]?\\s+");
    private static final Pattern LEVEL_SLASH = Pattern.compile(
            "^([VDIWEFAT])/([^(:]+?)\\s*(?:\\(\\s*\\d+\\s*\\))?\\s*:\\s?(.*)$");
    private static final Pattern TAG_COLON = Pattern.compile(
            "^([^:\\s][^:]{0,63}?)\\s*:\\s?(.*)$");
    private static final Pattern THREAD_IDS = Pattern.compile("^\\d+\\s+\\d+\\s+");

    private NetworkLogParser() {
    }

    /** Parses one line; returns an {@code UNKNOWN} entry for {@code null} or malformed input. */
    public static Entry parse(String line) {
        if (line == null) {
            return new Entry();
        }
        String source = line.replace("\r", "").replace("\u0000", "");
        String work = source.trim();
        if (work.isEmpty()) {
            return new Entry();
        }
        try {
            TimestampPrefix prefix = readTimestamp(work);
            long timestamp = 0L;
            if (prefix != null) {
                timestamp = prefix.millis;
                work = work.substring(Math.min(prefix.end, work.length())).trim();
            }
            work = THREAD_IDS.matcher(work).replaceFirst("");
            ParsedRest rest = readLevelAndTag(work);
            return new Entry(timestamp, rest.level, rest.tag, rest.message);
        } catch (RuntimeException ignored) {
            return new Entry(0L, "UNKNOWN", "", source);
        }
    }

    /** Parses a whole log. Blank lines are skipped, malformed lines are kept as entries. */
    public static List<Entry> parseAll(String text) {
        if (text == null || text.isEmpty()) {
            return new ArrayList<>();
        }
        List<Entry> result = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (String line : lines) {
            String trimmed = line.replace("\r", "").trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            result.add(parse(line));
        }
        return Collections.unmodifiableList(result);
    }

    private static ParsedRest readLevelAndTag(String work) {
        String level = "UNKNOWN";
        String tag = "";
        String message = work;

        if (work.startsWith("[")) {
            int close = work.indexOf(']');
            if (close > 1) {
                String inside = work.substring(1, close).trim();
                String bracketedLevel = LEVELS.get(inside.toUpperCase(Locale.ROOT));
                if (bracketedLevel != null) {
                    String rest = work.substring(close + 1).trim();
                    if (rest.startsWith("[")) {
                        int tagEnd = rest.indexOf(']');
                        if (tagEnd > 1) {
                            String tagText = rest.substring(1, tagEnd).trim();
                            return new ParsedRest(bracketedLevel, tagText,
                                    rest.substring(tagEnd + 1).trim());
                        }
                    }
                    TagMessage bracketed = splitTagMessage(rest);
                    return new ParsedRest(bracketedLevel, bracketed.tag, bracketed.message);
                }
            }
        }

        Matcher slash = LEVEL_SLASH.matcher(work);
        if (slash.matches()) {
            level = normalizeLevel(slash.group(1));
            tag = slash.group(2).trim();
            message = slash.group(3);
            return new ParsedRest(level, tag, message);
        }

        int firstSpace = indexOfWhitespace(work);
        String first = firstSpace < 0 ? work : work.substring(0, firstSpace);
        String afterFirst = firstSpace < 0 ? "" : work.substring(firstSpace).trim();
        String lookup = first.endsWith(":") ? first.substring(0, first.length() - 1) : first;
        String mapped = LEVELS.get(lookup.toUpperCase(Locale.ROOT));
        if (mapped != null) {
            level = mapped;
            TagMessage tm = splitTagMessage(afterFirst);
            return new ParsedRest(level, tm.tag, tm.message);
        }

        TagMessage direct = splitTagMessage(work);
        if (!direct.tag.isEmpty()) {
            return new ParsedRest(level, direct.tag, direct.message);
        }
        return new ParsedRest(level, tag, message);
    }

    private static TagMessage splitTagMessage(String text) {
        Matcher matcher = TAG_COLON.matcher(text);
        if (matcher.matches()) {
            String candidate = matcher.group(1).trim();
            // "I/SomeTag: msg" was handled earlier; here a tag is a single short token.
            if (!candidate.isEmpty() && candidate.indexOf(' ') < 0
                    && candidate.length() <= 64) {
                return new TagMessage(candidate, matcher.group(2));
            }
        }
        return new TagMessage("", text);
    }

    private static String normalizeLevel(String token) {
        if (token == null) {
            return "UNKNOWN";
        }
        String mapped = LEVELS.get(token.trim().toUpperCase(Locale.ROOT));
        return mapped == null ? "UNKNOWN" : mapped;
    }

    private static int indexOfWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static TimestampPrefix readTimestamp(String text) {
        Matcher iso = ISO_TIMESTAMP.matcher(text);
        if (iso.lookingAt()) {
            int year = parseInt(iso.group(1));
            int month = parseInt(iso.group(2));
            int day = parseInt(iso.group(3));
            LocalDateTime time = LocalDateTime.of(year, month, day, parseInt(iso.group(4)),
                    parseInt(iso.group(5)), parseInt(iso.group(6)), nanos(iso.group(7)));
            ZoneOffset offset = parseOffset(iso.group(8));
            return new TimestampPrefix(time.toInstant(offset).toEpochMilli(), iso.end());
        }
        Matcher dotted = DOTTED_TIMESTAMP.matcher(text);
        if (dotted.lookingAt()) {
            int year = parseInt(dotted.group(3));
            if (year < 100) {
                year += year < 70 ? 2000 : 1900;
            }
            LocalDateTime time = LocalDateTime.of(year, parseInt(dotted.group(2)),
                    parseInt(dotted.group(1)), parseInt(dotted.group(4)), parseInt(dotted.group(5)),
                    parseInt(dotted.group(6)), nanos(dotted.group(7)));
            return new TimestampPrefix(time.toInstant(ZoneOffset.UTC).toEpochMilli(), dotted.end());
        }
        Matcher logcat = LOGCAT_DATE.matcher(text);
        if (logcat.lookingAt()) {
            LocalDateTime time = LocalDateTime.of(1970, parseInt(logcat.group(1)),
                    parseInt(logcat.group(2)), parseInt(logcat.group(3)), parseInt(logcat.group(4)),
                    parseInt(logcat.group(5)), nanos(logcat.group(6)));
            return new TimestampPrefix(time.toInstant(ZoneOffset.UTC).toEpochMilli(), logcat.end());
        }
        Matcher timeOnly = TIME_ONLY.matcher(text);
        if (timeOnly.lookingAt()) {
            LocalDateTime time = LocalDateTime.of(1970, 1, 1, parseInt(timeOnly.group(1)),
                    parseInt(timeOnly.group(2)), parseInt(timeOnly.group(3)), nanos(timeOnly.group(4)));
            return new TimestampPrefix(time.toInstant(ZoneOffset.UTC).toEpochMilli(), timeOnly.end());
        }
        Matcher epoch = EPOCH.matcher(text);
        if (epoch.lookingAt()) {
            long value = Long.parseLong(epoch.group(1));
            if (value < 100000000000L) {
                value *= 1000L;
            }
            return new TimestampPrefix(value, epoch.end());
        }
        return null;
    }

    private static int parseInt(String value) {
        return value == null ? 0 : Integer.parseInt(value);
    }

    private static int nanos(String fraction) {
        if (fraction == null || fraction.isEmpty()) {
            return 0;
        }
        StringBuilder padded = new StringBuilder(fraction);
        while (padded.length() < 9) {
            padded.append('0');
        }
        return Integer.parseInt(padded.substring(0, 9));
    }

    private static ZoneOffset parseOffset(String suffix) {
        if (suffix == null || "Z".equals(suffix)) {
            return ZoneOffset.UTC;
        }
        String value = suffix;
        if (value.indexOf(':') < 0) {
            value = value.substring(0, 3) + ":" + value.substring(3);
        }
        try {
            return ZoneOffset.of(value);
        } catch (RuntimeException ignored) {
            return ZoneOffset.UTC;
        }
    }

    private static final class TimestampPrefix {
        final long millis;
        final int end;

        TimestampPrefix(long millis, int end) {
            this.millis = millis;
            this.end = end;
        }
    }

    private static final class ParsedRest {
        final String level;
        final String tag;
        final String message;

        ParsedRest(String level, String tag, String message) {
            this.level = level;
            this.tag = tag;
            this.message = message;
        }
    }

    private static final class TagMessage {
        final String tag;
        final String message;

        TagMessage(String tag, String message) {
            this.tag = tag;
            this.message = message;
        }
    }
}
