package com.astragram.core.tasks;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts dates, clock times and relative deadlines from chat messages (Russian + English).
 *
 * <p>Everything is deterministic: the caller passes "now" and the time zone. No {@code java.time}
 * is used, all calendar arithmetic goes through {@link GregorianCalendar}, so DST transitions are
 * handled by the JDK.</p>
 *
 * <p>Date-only results ({@code hasTime == false}) are placed at 23:59 local time: a message that
 * says "tomorrow" or "by Friday" describes a deadline, not midnight. Results that are combined
 * with a clock time keep that clock time. A bare clock time ("в 18:30") resolves to the next
 * occurrence of that time, today if still in the future, otherwise tomorrow.</p>
 */
public final class DateExtractor {

    public static final String KIND_ABSOLUTE = "absolute";
    public static final String KIND_RELATIVE = "relative";
    public static final String KIND_WEEKDAY = "weekday";
    public static final String KIND_MONTH_END = "month_end";
    public static final String KIND_TIME = "time";
    public static final String KIND_PERIOD_END = "period_end";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final int MAX_SCAN = 4000;

    /** A single extracted date/time span. Offsets are UTF-16 indexes into the source text. */
    public static final class Extracted {
        public String text;
        public int start;
        public int end;
        public long millis;
        public boolean hasTime;
        public float confidence;
        public String kind;

        public Extracted() {
        }

        public Extracted(String text, int start, int end, long millis, boolean hasTime,
                         float confidence, String kind) {
            this.text = text;
            this.start = start;
            this.end = end;
            this.millis = millis;
            this.hasTime = hasTime;
            this.confidence = confidence;
            this.kind = kind;
        }

        @Override
        public String toString() {
            return "Extracted{" + text + ", " + start + ".." + end + ", millis=" + millis
                    + ", hasTime=" + hasTime + ", kind=" + kind + "}";
        }
    }

    private static final String RU_MONTH =
            "(?:январ[ья]|январь|январе|феврал[ья]|февраль|феврале|март[ае]?|апрел[ья]|апрель|апреле"
                    + "|ма[йяе]|июн[ья]|июнь|июне|июл[ья]|июль|июле|август[ае]?|сентябр[ья]|сентябрь|сентябре"
                    + "|октябр[ья]|октябрь|октябре|ноябр[ья]|ноябрь|ноябре|декабр[ья]|декабрь|декабре"
                    + "|янв\\.?|февр?\\.?|мар\\.?|апр\\.?|июн\\.?|июл\\.?|авг\\.?|сент\\.?|окт\\.?|нояб?\\.?|дек\\.?)";

    private static final String EN_MONTH =
            "(?:january|february|march|april|may|june|july|august|september|october|november|december"
                    + "|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)";

    private static final String WEEKDAY =
            "(?:понедельника|понедельник|понедельнику|вторника|вторник|вторнику"
                    + "|сред[ауые]|четверга|четверг|четвергу|пятниц[ауые]|суббот[ауые]|воскресень[ея]"
                    + "|monday|tuesday|wednesday|thursday|friday|saturday|sunday)";

    private static final Pattern P_ISO =
            Pattern.compile("(?<![\\d-])(\\d{4})-(\\d{1,2})-(\\d{1,2})(?![\\d-])");
    private static final Pattern P_ISO_ALT = Pattern.compile(
            "(?<![\\d./-])(\\d{4})([/.])(\\d{1,2})\\2(\\d{1,2})(?![\\d./-])");
    private static final Pattern P_DOT =
            Pattern.compile("(?<![\\d.])(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d{2})(?![\\d.])");
    private static final Pattern P_SLASH =
            Pattern.compile("(?<![\\d/])(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?(?![\\d/])");
    private static final Pattern P_RU_DM = Pattern.compile(
            "(?<![\\d.,])(\\d{1,2})(?:\\s*-\\s*(?:го|е|ое|ого|его))?\\s+(" + RU_MONTH + ")"
                    + "(?:\\s*,?\\s*(\\d{4}))?(?![а-яёa-z])", FLAGS);
    private static final Pattern P_EN_DM = Pattern.compile(
            "(?<![\\d.,])(\\d{1,2})\\s+(" + EN_MONTH + ")(?![a-z])(?:,?\\s*(\\d{4}))?", FLAGS);
    private static final Pattern P_EN_MD = Pattern.compile(
            "(?<![a-z])(" + EN_MONTH + ")\\s+(\\d{1,2})(?![\\d])(?:,?\\s*(\\d{4}))?", FLAGS);

    private static final Pattern P_DAY_WORD = Pattern.compile(
            "(?<![а-яёa-z])(сегодня|завтра|послезавтра|today|tomorrow|day\\s+after\\s+tomorrow)"
                    + "(?![а-яёa-z])", FLAGS);

    private static final Pattern P_RELATIVE = Pattern.compile(
            "(?<![а-яёa-z])(?:через|in)\\s+"
                    + "((?:\\d{1,3}|один|одну|одна|два|две|три|четыре|пять|шесть|семь|восемь|девять"
                    + "|десять|полтора|пару|a|an)\\s*)?"
                    + "(минут[уыо]?|мин|час(?:а|ов|ик)?|ч|день|дня|дней|сутки|суток|недел[юиь]?|нед"
                    + "|месяц(?:а|ев)?|год(?:а)?|minutes?|minute|mins?|min|hours?|hour|hrs?|hr"
                    + "|days?|day|weeks?|week|months?|month|years?|year|h|d|w)(?![а-яёa-z])", FLAGS);

    private static final Pattern P_HALF_HOUR =
            Pattern.compile("(?<![а-яёa-z])(?:через\\s+полчаса|in\\s+half\\s+an\\s+hour)(?![а-яёa-z])", FLAGS);

    private static final Pattern P_WEEKDAY = Pattern.compile(
            "(?<![а-яёa-z])((?:в|во|на|к|до|by|on|next|this)\\s+)?(" + WEEKDAY + ")(?![а-яёa-z])", FLAGS);

    private static final Pattern P_MONTH_END = Pattern.compile(
            "(?<![а-яёa-z])(?:(?:в|во|до|к|by)\\s+)?(?:конц[еа]|конец)\\s+(?:этого\\s+)?месяца"
                    + "|(?<![а-яёa-z])end\\s+of\\s+(?:the\\s+)?month(?![а-яёa-z])", FLAGS);

    private static final Pattern P_PERIOD_END = Pattern.compile(
            "(?<![а-яёa-z])(?:(?:до|к|в|by|at)\\s+)?конц[еау]\\s+(?:рабочего\\s+)?"
                    + "(дня|недели|года)|(?<![а-яёa-z])end\\s+of\\s+(?:the\\s+)?(day|week|year)"
                    + "(?![а-яёa-z])", FLAGS);

    private static final Pattern P_TIME_PREFIX = Pattern.compile(
            "(?<![а-яёa-z\\d])(?:в|во|к|at|by|around|около)\\s+(\\d{1,2})[:.](\\d{2})"
                    + "(?:\\s*(утра|дня|вечера|ночи|am|pm))?", FLAGS);

    private static final Pattern P_TIME_BARE = Pattern.compile(
            "(?<![\\d:.,])(\\d{1,2}):(\\d{2})(?:\\s*(утра|дня|вечера|ночи|am|pm))?(?![\\d:])", FLAGS);

    private static final Pattern P_TIME_PREFIX_DAYPART = Pattern.compile(
            "(?<![а-яёa-z\\d])(?:в|во|к|at|by)\\s+(\\d{1,2})\\s+"
                    + "(утра|дня|вечера|ночи|am|pm)(?![а-яёa-z])", FLAGS);

    private static final Pattern P_TIME_HOURS = Pattern.compile(
            "(?<![а-яёa-z\\d])(?:в|во|к|at|by)\\s+(\\d{1,2})\\s*(?:час(?:ов|а|у|ик)?|ч\\.?)"
                    + "(?:\\s*(утра|дня|вечера|ночи))?(?![а-яёa-z])", FLAGS);

    private static final Pattern P_TIME_DAYPART = Pattern.compile(
            "(?<![\\d])(\\d{1,2})\\s*(?:час(?:ов|а)?|ч)\\s+(утра|дня|вечера|ночи)(?![а-яёa-z])", FLAGS);

    private static final Pattern P_NOON = Pattern.compile(
            "(?<![а-яёa-z])(полдень|полночь|noon|midnight)(?![а-яёa-z])", FLAGS);

    private DateExtractor() {
    }

    public static List<Extracted> extract(String text, long nowMillis, TimeZone tz) {
        if (Strings.isBlank(text)) {
            return Collections.emptyList();
        }
        String source = text.length() > MAX_SCAN ? text.substring(0, MAX_SCAN) : text;
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;

        List<Extracted> dates = new ArrayList<>();
        List<Extracted> times = new ArrayList<>();

        collectAbsolute(source, nowMillis, zone, dates);
        collectWeekdays(source, nowMillis, zone, dates);
        collectMonthEnd(source, nowMillis, zone, dates);
        collectPeriodEnd(source, nowMillis, zone, dates);
        collectDayWords(source, nowMillis, zone, dates);
        collectRelative(source, nowMillis, zone, dates);
        collectTimes(source, nowMillis, zone, times);

        mergeTimes(dates, times, source, zone);

        List<Extracted> all = new ArrayList<>(dates.size() + times.size());
        all.addAll(dates);
        all.addAll(times);
        Collections.sort(all, new Comparator<Extracted>() {
            @Override
            public int compare(Extracted a, Extracted b) {
                if (a.start != b.start) {
                    return a.start < b.start ? -1 : 1;
                }
                int la = a.end - a.start;
                int lb = b.end - b.start;
                return la == lb ? 0 : (la > lb ? -1 : 1);
            }
        });
        List<Extracted> result = new ArrayList<>();
        int lastEnd = -1;
        for (Extracted e : all) {
            if (e.start < lastEnd) {
                continue;
            }
            result.add(e);
            lastEnd = e.end;
        }
        return Collections.unmodifiableList(result);
    }

    /** First extracted span or {@code null}. */
    public static Extracted first(String text, long nowMillis, TimeZone tz) {
        List<Extracted> all = extract(text, nowMillis, tz);
        return all.isEmpty() ? null : all.get(0);
    }

    /** First span that carries an explicit clock time, otherwise the first span; may be null. */
    public static Extracted best(List<Extracted> spans) {
        if (spans == null || spans.isEmpty()) {
            return null;
        }
        for (Extracted e : spans) {
            if (e.hasTime) {
                return e;
            }
        }
        return spans.get(0);
    }

    // ------------------------------------------------------------------ absolute

    private static void collectAbsolute(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_ISO.matcher(s);
        while (m.find()) {
            int year = parseInt(m.group(1), -1);
            int month = parseInt(m.group(2), -1);
            int day = parseInt(m.group(3), -1);
            Long millis = makeDate(tz, year, month, day, 23, 59);
            addDate(out, s, m.start(), m.end(), millis, false, 0.95f, KIND_ABSOLUTE);
        }
        m = P_ISO_ALT.matcher(s);
        while (m.find()) {
            Long millis = makeDate(tz, parseInt(m.group(1), -1), parseInt(m.group(3), -1),
                    parseInt(m.group(4), -1), 23, 59);
            addDate(out, s, m.start(), m.end(), millis, false, 0.95f, KIND_ABSOLUTE);
        }
        m = P_DOT.matcher(s);
        while (m.find()) {
            int day = parseInt(m.group(1), -1);
            int month = parseInt(m.group(2), -1);
            String yearRaw = m.group(3);
            int year = normalizeYear(parseInt(yearRaw, -1), yearRaw.length());
            Long millis = makeDate(tz, year, month, day, 23, 59);
            addDate(out, s, m.start(), m.end(), millis, false, 0.95f, KIND_ABSOLUTE);
        }
        m = P_SLASH.matcher(s);
        while (m.find()) {
            int first = parseInt(m.group(1), -1);
            int second = parseInt(m.group(2), -1);
            String yearRaw = m.group(3);
            int day;
            int month;
            if (first > 12 && second <= 12) {
                day = first;
                month = second;
            } else if (second > 12 && first <= 12) {
                month = first;
                day = second;
            } else {
                day = first;
                month = second;
            }
            Long millis;
            if (yearRaw != null) {
                millis = makeDate(tz, normalizeYear(parseInt(yearRaw, -1), yearRaw.length()),
                        month, day, 23, 59);
            } else {
                millis = rollingDate(tz, currentYear(now, tz), month, day, now);
            }
            addDate(out, s, m.start(), m.end(), millis, false, 0.7f, KIND_ABSOLUTE);
        }
        m = P_RU_DM.matcher(s);
        while (m.find()) {
            int day = parseInt(m.group(1), -1);
            int month = monthIndexRu(m.group(2));
            String yearRaw = m.group(3);
            Long millis = yearRaw != null
                    ? makeDate(tz, parseInt(yearRaw, -1), month, day, 23, 59)
                    : rollingDate(tz, currentYear(now, tz), month, day, now);
            addDate(out, s, m.start(), m.end(), millis, false,
                    yearRaw != null ? 0.95f : 0.8f, KIND_ABSOLUTE);
        }
        m = P_EN_DM.matcher(s);
        while (m.find()) {
            int day = parseInt(m.group(1), -1);
            int month = monthIndexEn(m.group(2));
            String yearRaw = m.group(3);
            Long millis = yearRaw != null
                    ? makeDate(tz, parseInt(yearRaw, -1), month, day, 23, 59)
                    : rollingDate(tz, currentYear(now, tz), month, day, now);
            addDate(out, s, m.start(), m.end(), millis, false,
                    yearRaw != null ? 0.9f : 0.75f, KIND_ABSOLUTE);
        }
        m = P_EN_MD.matcher(s);
        while (m.find()) {
            int month = monthIndexEn(m.group(1));
            int day = parseInt(m.group(2), -1);
            String yearRaw = m.group(3);
            Long millis = yearRaw != null
                    ? makeDate(tz, parseInt(yearRaw, -1), month, day, 23, 59)
                    : rollingDate(tz, currentYear(now, tz), month, day, now);
            addDate(out, s, m.start(), m.end(), millis, false,
                    yearRaw != null ? 0.9f : 0.75f, KIND_ABSOLUTE);
        }
    }

    // ------------------------------------------------------------------ weekday

    private static void collectWeekdays(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_WEEKDAY.matcher(s);
        while (m.find()) {
            String prefix = m.group(1);
            String word = m.group(2);
            int target = weekdayIndex(word);
            if (target < 1) {
                continue;
            }
            String lowerPrefix = prefix == null ? "" : Strings.trimLower(prefix);
            boolean deadline = "до".equals(lowerPrefix) || "к".equals(lowerPrefix)
                    || "by".equals(lowerPrefix);
            GregorianCalendar c = new GregorianCalendar(tz);
            c.setTimeInMillis(now);
            int today = c.get(Calendar.DAY_OF_WEEK);
            int isoToday = today == Calendar.SUNDAY ? 7 : today - 1;
            int diff = (target - isoToday + 7) % 7;
            if (diff == 0 && !deadline) {
                diff = 7;
            }
            c.add(Calendar.DAY_OF_MONTH, diff);
            c.set(Calendar.HOUR_OF_DAY, 23);
            c.set(Calendar.MINUTE, 59);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long millis = c.getTimeInMillis();
            if (millis <= now) {
                c.add(Calendar.DAY_OF_MONTH, 7);
                millis = c.getTimeInMillis();
            }
            int start = m.start(1) >= 0 ? m.start(1) : m.start(2);
            addDate(out, s, start, m.end(2), Long.valueOf(millis), false, 0.8f, KIND_WEEKDAY);
        }
    }

    // ------------------------------------------------------------------ month end

    private static void collectMonthEnd(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_MONTH_END.matcher(s);
        while (m.find()) {
            GregorianCalendar c = new GregorianCalendar(tz);
            c.setTimeInMillis(now);
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.HOUR_OF_DAY, 23);
            c.set(Calendar.MINUTE, 59);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            c.add(Calendar.MONTH, 1);
            c.add(Calendar.DAY_OF_MONTH, -1);
            addDate(out, s, m.start(), m.end(), Long.valueOf(c.getTimeInMillis()), false, 0.85f,
                    KIND_MONTH_END);
        }
    }

    // ------------------------------------------------------------------ end of day/week/year

    private static void collectPeriodEnd(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_PERIOD_END.matcher(s);
        while (m.find()) {
            String unit = m.group(1) != null ? m.group(1) : m.group(2);
            if (unit == null) {
                continue;
            }
            String lower = Strings.trimLower(unit);
            GregorianCalendar c = new GregorianCalendar(tz);
            c.setTimeInMillis(now);
            if ("дня".equals(lower) || "day".equals(lower)) {
                // today
            } else if ("недели".equals(lower) || "week".equals(lower)) {
                int dayOfWeek = c.get(Calendar.DAY_OF_WEEK);
                int daysToSunday = dayOfWeek == Calendar.SUNDAY ? 0 : 7 - (dayOfWeek - 1);
                c.add(Calendar.DAY_OF_MONTH, daysToSunday);
            } else {
                c.set(Calendar.MONTH, Calendar.DECEMBER);
                c.set(Calendar.DAY_OF_MONTH, 31);
            }
            c.set(Calendar.HOUR_OF_DAY, 23);
            c.set(Calendar.MINUTE, 59);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            addDate(out, s, m.start(), m.end(), Long.valueOf(c.getTimeInMillis()), false, 0.85f,
                    KIND_PERIOD_END);
        }
    }

    // ------------------------------------------------------------------ today / tomorrow

    private static void collectDayWords(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_DAY_WORD.matcher(s);
        while (m.find()) {
            String word = Strings.trimLower(m.group(1));
            int offset;
            if ("сегодня".equals(word) || "today".equals(word)) {
                offset = 0;
            } else if ("завтра".equals(word) || "tomorrow".equals(word)) {
                offset = 1;
            } else {
                offset = 2;
            }
            GregorianCalendar c = new GregorianCalendar(tz);
            c.setTimeInMillis(now);
            c.add(Calendar.DAY_OF_MONTH, offset);
            c.set(Calendar.HOUR_OF_DAY, 23);
            c.set(Calendar.MINUTE, 59);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            long millis = c.getTimeInMillis();
            if (offset == 0 && millis <= now) {
                // "сегодня" already past midnight end-of-day: keep it, it is still today's deadline.
                millis = now;
            }
            addDate(out, s, m.start(), m.end(), Long.valueOf(millis), false, 0.85f, KIND_RELATIVE);
        }
    }

    // ------------------------------------------------------------------ relative

    private static void collectRelative(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher half = P_HALF_HOUR.matcher(s);
        while (half.find()) {
            addDate(out, s, half.start(), half.end(), Long.valueOf(now + 30L * 60000L), true, 0.9f,
                    KIND_RELATIVE);
        }
        Matcher m = P_RELATIVE.matcher(s);
        while (m.find()) {
            String numberRaw = m.group(1);
            String unit = Strings.trimLower(m.group(2));
            double value = numberRaw == null || numberRaw.trim().isEmpty()
                    ? 1d : numberValue(Strings.trimLower(numberRaw));
            if (value <= 0) {
                continue;
            }
            int kind = unitKind(unit);
            Long millis;
            boolean hasTime = false;
            if (kind == UNIT_MINUTE) {
                millis = Long.valueOf(now + (long) (value * 60000d));
                hasTime = true;
            } else if (kind == UNIT_HOUR) {
                millis = Long.valueOf(now + (long) (value * 3600000d));
                hasTime = true;
            } else {
                GregorianCalendar c = new GregorianCalendar(tz);
                c.setTimeInMillis(now);
                if (kind == UNIT_DAY) {
                    c.add(Calendar.DAY_OF_MONTH, (int) value);
                } else if (kind == UNIT_WEEK) {
                    c.add(Calendar.DAY_OF_MONTH, (int) value * 7);
                } else if (kind == UNIT_MONTH) {
                    c.add(Calendar.MONTH, (int) value);
                } else {
                    c.add(Calendar.YEAR, (int) value);
                }
                c.set(Calendar.HOUR_OF_DAY, 23);
                c.set(Calendar.MINUTE, 59);
                c.set(Calendar.SECOND, 0);
                c.set(Calendar.MILLISECOND, 0);
                millis = Long.valueOf(c.getTimeInMillis());
            }
            addDate(out, s, m.start(), m.end(), millis, hasTime, 0.85f, KIND_RELATIVE);
        }
    }

    private static final int UNIT_MINUTE = 1;
    private static final int UNIT_HOUR = 2;
    private static final int UNIT_DAY = 3;
    private static final int UNIT_WEEK = 4;
    private static final int UNIT_MONTH = 5;
    private static final int UNIT_YEAR = 6;

    private static int unitKind(String unit) {
        if (unit.startsWith("мин") || unit.startsWith("min")) {
            return UNIT_MINUTE;
        }
        if (unit.startsWith("час") || unit.startsWith("hour") || unit.startsWith("hr")
                || "ч".equals(unit) || "h".equals(unit)) {
            return UNIT_HOUR;
        }
        if (unit.startsWith("дн") || unit.startsWith("день") || unit.startsWith("сут")
                || unit.startsWith("day") || "d".equals(unit)) {
            return UNIT_DAY;
        }
        if (unit.startsWith("нед") || unit.startsWith("week") || "w".equals(unit)) {
            return UNIT_WEEK;
        }
        if (unit.startsWith("мес") || unit.startsWith("month")) {
            return UNIT_MONTH;
        }
        return UNIT_YEAR;
    }

    private static double numberValue(String token) {
        String t = token.trim();
        if ("один".equals(t) || "одну".equals(t) || "одна".equals(t) || "a".equals(t)
                || "an".equals(t)) {
            return 1d;
        }
        if ("два".equals(t) || "две".equals(t) || "пару".equals(t)) {
            return 2d;
        }
        if ("три".equals(t)) {
            return 3d;
        }
        if ("четыре".equals(t)) {
            return 4d;
        }
        if ("пять".equals(t)) {
            return 5d;
        }
        if ("шесть".equals(t)) {
            return 6d;
        }
        if ("семь".equals(t)) {
            return 7d;
        }
        if ("восемь".equals(t)) {
            return 8d;
        }
        if ("девять".equals(t)) {
            return 9d;
        }
        if ("десять".equals(t)) {
            return 10d;
        }
        if ("полтора".equals(t)) {
            return 1.5d;
        }
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return 1d;
        }
    }

    // ------------------------------------------------------------------ clock time

    private static void collectTimes(String s, long now, TimeZone tz, List<Extracted> out) {
        Matcher m = P_TIME_PREFIX.matcher(s);
        while (m.find()) {
            addTime(out, s, m.start(), m.end(), parseInt(m.group(1), -1),
                    parseInt(m.group(2), -1), m.group(3), now, tz, 0.9f);
        }
        m = P_TIME_PREFIX_DAYPART.matcher(s);
        while (m.find()) {
            addTime(out, s, m.start(), m.end(), parseInt(m.group(1), -1), 0, m.group(2), now, tz,
                    0.8f);
        }
        m = P_TIME_HOURS.matcher(s);
        while (m.find()) {
            addTime(out, s, m.start(), m.end(), parseInt(m.group(1), -1), 0, m.group(2), now, tz,
                    0.8f);
        }
        m = P_TIME_DAYPART.matcher(s);
        while (m.find()) {
            if (overlapsAny(out, m.start(), m.end())) {
                continue;
            }
            addTime(out, s, m.start(), m.end(), parseInt(m.group(1), -1), 0, m.group(2), now, tz,
                    0.7f);
        }
        m = P_TIME_BARE.matcher(s);
        while (m.find()) {
            if (overlapsAny(out, m.start(), m.end())) {
                continue;
            }
            addTime(out, s, m.start(), m.end(), parseInt(m.group(1), -1),
                    parseInt(m.group(2), -1), m.group(3), now, tz, 0.85f);
        }
        Matcher noon = P_NOON.matcher(s);
        while (noon.find()) {
            if (overlapsAny(out, noon.start(), noon.end())) {
                continue;
            }
            String word = Strings.trimLower(noon.group(1));
            int hour = "полдень".equals(word) || "noon".equals(word) ? 12 : 0;
            addTime(out, s, noon.start(), noon.end(), hour, 0, null, now, tz, 0.9f);
        }
    }

    private static void addTime(List<Extracted> out, String source, int start, int end, int hour,
                                int minute, String dayPart, long now, TimeZone tz, float confidence) {
        int adjusted = applyDayPart(hour, dayPart);
        if (adjusted < 0 || adjusted > 23 || minute < 0 || minute > 59) {
            return;
        }
        if (dayPart != null && !dayPart.trim().isEmpty()) {
            String lower = Strings.trimLower(dayPart);
            if ("am".equals(lower) || "pm".equals(lower)) {
                if (hour < 1 || hour > 12) {
                    return;
                }
            }
        }
        if (overlapsAny(out, start, end)) {
            return;
        }
        out.add(new Extracted(source.substring(start, end), start, end,
                nextClockMillis(tz, now, adjusted, minute), true, confidence, KIND_TIME));
    }

    private static int applyDayPart(int hour, String dayPart) {
        if (hour < 0) {
            return -1;
        }
        if (dayPart == null) {
            return hour;
        }
        String part = Strings.trimLower(dayPart);
        if ("pm".equals(part)) {
            if (hour == 12) {
                return 12;
            }
            return hour < 12 ? hour + 12 : hour;
        }
        if ("am".equals(part)) {
            return hour == 12 ? 0 : hour;
        }
        if ("вечера".equals(part) || "дня".equals(part)) {
            if (hour == 12) {
                return "вечера".equals(part) ? 0 : 12;
            }
            return hour < 12 ? hour + 12 : hour;
        }
        if ("ночи".equals(part) || "утра".equals(part)) {
            return hour == 12 ? 0 : hour;
        }
        return hour;
    }

    private static long nextClockMillis(TimeZone tz, long now, int hour, int minute) {
        GregorianCalendar nowCal = new GregorianCalendar(tz);
        nowCal.setTimeInMillis(now);
        long millis = localMillis(tz, nowCal.get(Calendar.YEAR), nowCal.get(Calendar.MONTH),
                nowCal.get(Calendar.DAY_OF_MONTH), hour, minute);
        if (millis <= now) {
            // Move from noon, not from the requested clock time, so a DST gap cannot shift the day.
            nowCal.set(Calendar.HOUR_OF_DAY, 12);
            nowCal.set(Calendar.MINUTE, 0);
            nowCal.add(Calendar.DAY_OF_MONTH, 1);
            millis = localMillis(tz, nowCal.get(Calendar.YEAR), nowCal.get(Calendar.MONTH),
                    nowCal.get(Calendar.DAY_OF_MONTH), hour, minute);
        }
        return millis;
    }

    /** Lenient local-time resolution: a non-existent wall time in a DST gap moves forward. */
    private static long localMillis(TimeZone tz, int year, int month, int day, int hour, int minute) {
        GregorianCalendar c = new GregorianCalendar(tz);
        c.clear();
        c.set(year, month, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    // ------------------------------------------------------------------ merge

    private static void mergeTimes(List<Extracted> dates, List<Extracted> times, String source,
                                   TimeZone tz) {
        List<Extracted> merged = new ArrayList<>();
        for (Extracted time : times) {
            boolean consumed = false;
            for (Extracted date : dates) {
                if (date.hasTime) {
                    continue;
                }
                if (time.start < date.end && date.start < time.end) {
                    // Clock time inside an explicit date span ("в 05.12.2026"): the date wins.
                    consumed = true;
                    break;
                }
            }
            if (consumed) {
                continue;
            }
            Extracted target = null;
            for (Extracted date : dates) {
                if (date.hasTime) {
                    continue;
                }
                int gapStart;
                int gapEnd;
                if (date.end <= time.start) {
                    gapStart = date.end;
                    gapEnd = time.start;
                } else if (time.end <= date.start) {
                    gapStart = time.end;
                    gapEnd = date.start;
                } else {
                    continue;
                }
                if (gapEnd - gapStart > 8) {
                    continue;
                }
                String gap = Strings.trimLower(source.substring(gapStart, gapEnd));
                if (!isConnector(gap)) {
                    continue;
                }
                target = date;
                break;
            }
            if (target == null) {
                merged.add(time);
                continue;
            }
            GregorianCalendar c = new GregorianCalendar(tz);
            c.setTimeInMillis(target.millis);
            int year = c.get(Calendar.YEAR);
            int month = c.get(Calendar.MONTH) + 1;
            int day = c.get(Calendar.DAY_OF_MONTH);
            GregorianCalendar timeCal = new GregorianCalendar(tz);
            timeCal.setTimeInMillis(time.millis);
            int hour = timeCal.get(Calendar.HOUR_OF_DAY);
            int minute = timeCal.get(Calendar.MINUTE);
            Long combined = makeDate(tz, year, month, day, hour, minute);
            if (combined == null) {
                merged.add(time);
                continue;
            }
            int start = Math.min(target.start, time.start);
            int end = Math.max(target.end, time.end);
            target.start = start;
            target.end = end;
            target.text = source.substring(start, end);
            target.millis = combined.longValue();
            target.hasTime = true;
            target.confidence = Math.min(0.98f, target.confidence + 0.05f);
        }
        times.clear();
        times.addAll(merged);
    }

    private static boolean isConnector(String gap) {
        String g = gap.trim();
        if (g.isEmpty()) {
            return true;
        }
        return "в".equals(g) || "во".equals(g) || "к".equals(g) || "на".equals(g)
                || "at".equals(g) || "by".equals(g) || "около".equals(g)
                || "around".equals(g) || ",".equals(g) || "-".equals(g) || "—".equals(g);
    }

    // ------------------------------------------------------------------ helpers

    private static void addDate(List<Extracted> out, String source, int start, int end,
                                Long millis, boolean hasTime, float confidence, String kind) {
        if (millis == null || start < 0 || end <= start || end > source.length()) {
            return;
        }
        if (overlapsAny(out, start, end)) {
            return;
        }
        out.add(new Extracted(source.substring(start, end), start, end, millis.longValue(),
                hasTime, confidence, kind));
    }

    private static boolean overlapsAny(List<Extracted> out, int start, int end) {
        for (Extracted e : out) {
            if (start < e.end && e.start < end) {
                return true;
            }
        }
        return false;
    }

    private static Long makeDate(TimeZone tz, int year, int month, int day, int hour, int minute) {
        if (year < 1900 || year > 2200 || month < 1 || month > 12 || day < 1 || day > 31
                || hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return null;
        }
        // Validate the calendar date at noon: noon is never swallowed by a DST gap, so a throw
        // here means "no such day" (30 February, 29 February in a common year, ...).
        GregorianCalendar probe = new GregorianCalendar(tz);
        probe.setLenient(false);
        probe.clear();
        probe.set(year, month - 1, day, 12, 0, 0);
        try {
            probe.getTimeInMillis();
        } catch (RuntimeException e) {
            return null;
        }
        GregorianCalendar c = new GregorianCalendar(tz);
        c.setLenient(false);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        try {
            return Long.valueOf(c.getTimeInMillis());
        } catch (RuntimeException gap) {
            // The requested wall-clock time does not exist (spring-forward gap): move forward.
            GregorianCalendar lenient = new GregorianCalendar(tz);
            lenient.clear();
            lenient.set(year, month - 1, day, hour, minute, 0);
            try {
                return Long.valueOf(lenient.getTimeInMillis());
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    /** Date without an explicit year: next year if it already passed (tries leap years too). */
    private static Long rollingDate(TimeZone tz, int year, int month, int day, long now) {
        long floor = startOfDay(now, tz);
        for (int i = 0; i <= 4; i++) {
            Long millis = makeDate(tz, year + i, month, day, 23, 59);
            if (millis == null) {
                continue;
            }
            if (millis.longValue() >= floor) {
                return millis;
            }
        }
        return null;
    }

    private static long startOfDay(long now, TimeZone tz) {
        GregorianCalendar c = new GregorianCalendar(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static int currentYear(long now, TimeZone tz) {
        GregorianCalendar c = new GregorianCalendar(tz);
        c.setTimeInMillis(now);
        return c.get(Calendar.YEAR);
    }

    private static int normalizeYear(int year, int digits) {
        if (digits == 2 && year >= 0) {
            return year < 70 ? 2000 + year : 1900 + year;
        }
        return year;
    }

    private static int parseInt(String s, int def) {
        if (s == null) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int monthIndexRu(String token) {
        String t = Strings.trimLower(token).replace(".", "");
        if (t.length() < 3) {
            return -1;
        }
        String key = t.substring(0, 3);
        if ("янв".equals(key)) {
            return 1;
        }
        if ("фев".equals(key)) {
            return 2;
        }
        if ("мар".equals(key)) {
            return 3;
        }
        if ("апр".equals(key)) {
            return 4;
        }
        if ("май".equals(key) || "мая".equals(key) || "мае".equals(key) || "ма".equals(key)) {
            return 5;
        }
        if ("июн".equals(key)) {
            return 6;
        }
        if ("июл".equals(key)) {
            return 7;
        }
        if ("авг".equals(key)) {
            return 8;
        }
        if ("сен".equals(key)) {
            return 9;
        }
        if ("окт".equals(key)) {
            return 10;
        }
        if ("ноя".equals(key)) {
            return 11;
        }
        if ("дек".equals(key)) {
            return 12;
        }
        return -1;
    }

    private static int monthIndexEn(String token) {
        String t = Strings.trimLower(token);
        if (t.length() < 3) {
            return -1;
        }
        String key = t.substring(0, 3);
        if ("jan".equals(key)) {
            return 1;
        }
        if ("feb".equals(key)) {
            return 2;
        }
        if ("mar".equals(key)) {
            return 3;
        }
        if ("apr".equals(key)) {
            return 4;
        }
        if ("may".equals(key)) {
            return 5;
        }
        if ("jun".equals(key)) {
            return 6;
        }
        if ("jul".equals(key)) {
            return 7;
        }
        if ("aug".equals(key)) {
            return 8;
        }
        if ("sep".equals(key)) {
            return 9;
        }
        if ("oct".equals(key)) {
            return 10;
        }
        if ("nov".equals(key)) {
            return 11;
        }
        if ("dec".equals(key)) {
            return 12;
        }
        return -1;
    }

    private static int weekdayIndex(String token) {
        String t = Strings.trimLower(token);
        if (t.startsWith("пон")) {
            return 1;
        }
        if (t.startsWith("втор")) {
            return 2;
        }
        if (t.startsWith("сред")) {
            return 3;
        }
        if (t.startsWith("чет")) {
            return 4;
        }
        if (t.startsWith("пят")) {
            return 5;
        }
        if (t.startsWith("суб")) {
            return 6;
        }
        if (t.startsWith("вос") || t.startsWith("sunday")) {
            return 7;
        }
        if (t.startsWith("monday")) {
            return 1;
        }
        if (t.startsWith("tuesday")) {
            return 2;
        }
        if (t.startsWith("wednesday")) {
            return 3;
        }
        if (t.startsWith("thursday")) {
            return 4;
        }
        if (t.startsWith("friday")) {
            return 5;
        }
        if (t.startsWith("saturday")) {
            return 6;
        }
        return -1;
    }

    /** Formats the local date of {@code millis} as {@code dd.MM.yyyy}. */
    public static String formatDate(long millis, TimeZone tz) {
        GregorianCalendar c = new GregorianCalendar(tz == null ? TimeZone.getTimeZone("UTC") : tz);
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%02d.%02d.%04d", c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
    }

    /** Formats the local time of {@code millis} as {@code HH:mm}. */
    public static String formatTime(long millis, TimeZone tz) {
        GregorianCalendar c = new GregorianCalendar(tz == null ? TimeZone.getTimeZone("UTC") : tz);
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE));
    }
}
