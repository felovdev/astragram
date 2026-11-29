package com.astragram.core.tasks;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts postal addresses from chat messages.
 *
 * <p>Russian addresses are recognised by a street-type marker ({@code ул.}, {@code проспект},
 * {@code шоссе}, ...) followed by a name and optional house/apartment parts, so arbitrary numbers
 * and dates never look like addresses. English addresses are recognised by the usual
 * {@code 123 Main Street} / {@code Flat 3, 12 Baker Street} shapes.</p>
 */
public final class AddressExtractor {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final int MAX_ADDRESS = 90;

    /** A single extracted address span. */
    public static final class Address {
        public String text;
        public int start;
        public int end;
        public float confidence;

        public Address() {
        }

        public Address(String text, int start, int end, float confidence) {
            this.text = text;
            this.start = start;
            this.end = end;
            this.confidence = confidence;
        }

        @Override
        public String toString() {
            return "Address{" + start + ".." + end + ", " + confidence + ", '" + text + "'}";
        }
    }

    private static final String STREET_KEYWORD =
            "(?:проспект|просп\\.?|пр-т|пр-кт|переулок|пер\\.?|бульвар|бул\\.?|б-р|набережная|наб\\.?"
                    + "|площадь|пл\\.?|проезд|пр-д|тупик|туп\\.?|аллея|микрорайон|мкр\\.?|квартал"
                    + "|кв-л|микрорайон|шоссе|ш\\.|улица|улицу|улиц|ул\\.?|город|гор\\.?|г\\."
                    + "|поселок|пос\\.?|деревня|дер\\.?|село|с\\.|область|обл\\.?|район|р-н"
                    + "|линия)";

    private static final Pattern P_STREET = Pattern.compile(
            "(?<![а-яёa-z])(" + STREET_KEYWORD + ")(?![а-яёa-z])", FLAGS);

    private static final Pattern P_ADDRESS_PART = Pattern.compile(
            "^(?:\\d[\\wа-яё/\\-]*|(?:д|дом|кв|квартира|корп|корпус|стр|строение|оф|офис|пом"
                    + "|помещение|этаж|эт|лит|литера|влад|владение|зд|здание|подъезд|наб|обл|р-н"
                    + "|район|мкр|микрорайон|пос|поселок|дер|деревня|с|село|г|город)\\.?\\s*\\S.*)$",
            FLAGS);

    private static final Pattern P_CITY_KEYWORD = Pattern.compile("^(?:г|гор|город)\\.?$", FLAGS);

    private static final String EN_STREET =
            "(?:street|st|road|rd|avenue|ave|lane|ln|drive|dr|boulevard|blvd|way|court|ct"
                    + "|place|pl|square|sq|parkway|pkwy|highway|hwy|terrace|ter)";

    private static final Pattern P_EN_SIMPLE = Pattern.compile(
            "(?<![a-z0-9])(\\d{1,4}[a-z]?\\s+(?:[a-z][a-z'\\-]{1,20}\\s+){1,3}" + EN_STREET
                    + ")(?![\u0430-\u044f\u0451a-z])(?:,?\\s*(?:apt|flat|suite|unit)\\.?\\s*\\d+[a-z]?)?",
            FLAGS);

    private static final Pattern P_EN_FLAT_FIRST = Pattern.compile(
            "(?<![a-z0-9])((?:apt|flat|apartment|suite|unit)\\.?\\s*\\d+[a-z]?(?:\\s*,\\s*|\\s+)"
                    + "\\d{1,4}[a-z]?\\s+(?:[a-z][a-z'\\-]{1,20}\\s+){1,3}" + EN_STREET + ")",
            FLAGS);

    private static final Pattern P_ADDRESS_STOP = Pattern.compile(
            "(?<![а-яёa-z])(?:завтра|сегодня|послезавтра|в\\s+\\d{1,2}[:.]\\d{2}"
                    + "|к\\s+\\d{1,2}[:.]\\d{2}|через\\s+|в\\s+(?:понедельник|вторник|среду"
                    + "|четверг|пятницу|субботу|воскресенье)|tomorrow|today|at\\s+\\d)", FLAGS);

    private AddressExtractor() {
    }

    public static List<Address> extract(String text) {
        if (Strings.isBlank(text)) {
            return Collections.emptyList();
        }
        List<Address> found = new ArrayList<>();
        Matcher m = P_STREET.matcher(text);
        while (m.find()) {
            String keyword = m.group(1);
            int keywordStart = m.start();
            int start = extendStart(text, keywordStart);
            boolean nameBefore = start < keywordStart;
            int end = addressEnd(text, keywordStart, m.end(), nameBefore ? start : m.end(),
                    nameBefore);
            if (end <= m.end()) {
                continue;
            }
            if (start < m.start() && text.charAt(start) == ' ') {
                start++;
            }
            String raw = text.substring(start, end);
            String normalized = Strings.normalizeSpace(raw);
            if (normalized.length() < 4) {
                continue;
            }
            float confidence;
            if (containsDigit(text, m.end(), end)) {
                confidence = 0.9f;
            } else if (P_CITY_KEYWORD.matcher(Strings.trimLower(keyword)).matches()) {
                confidence = 0.5f;
            } else {
                confidence = 0.65f;
            }
            found.add(new Address(normalized, start, end, confidence));
        }
        Matcher en = P_EN_SIMPLE.matcher(text);
        while (en.find()) {
            found.add(new Address(Strings.normalizeSpace(en.group()), en.start(), en.end(), 0.85f));
        }
        en = P_EN_FLAT_FIRST.matcher(text);
        while (en.find()) {
            found.add(new Address(Strings.normalizeSpace(en.group()), en.start(), en.end(), 0.85f));
        }
        Collections.sort(found, new Comparator<Address>() {
            @Override
            public int compare(Address a, Address b) {
                if (a.start != b.start) {
                    return a.start < b.start ? -1 : 1;
                }
                return a.end == b.end ? 0 : (a.end > b.end ? -1 : 1);
            }
        });
        List<Address> result = new ArrayList<>();
        int lastEnd = -1;
        for (Address a : found) {
            if (a.start < lastEnd) {
                continue;
            }
            result.add(a);
            lastEnd = a.end;
        }
        return Collections.unmodifiableList(result);
    }

    /** {@code true} when the text contains a street-type marker and a name after it. */
    public static boolean looksLikeAddress(String text) {
        return !extract(text).isEmpty();
    }

    private static int addressEnd(String text, int kwStart, int kwEnd, int scanFrom,
                                  boolean nameBefore) {
        int limit = Math.min(text.length(), kwStart + MAX_ADDRESS);
        int stop = limit;
        for (int i = kwEnd; i < limit; i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r' || c == '!' || c == '?' || c == ';' || c == '|'
                    || c == '(' || c == ')') {
                stop = i;
                break;
            }
        }
        int pos = scanFrom;
        boolean first = true;
        while (pos < stop) {
            int comma = text.indexOf(',', pos);
            int segEnd = comma < 0 || comma >= stop ? stop : comma;
            String segment = text.substring(pos, segEnd).trim();
            if (segment.isEmpty()) {
                break;
            }
            if (first) {
                if (!hasLetter(segment) || segment.length() < 2) {
                    break;
                }
                if (!nameBefore && Strings.containsCyrillic(text.substring(kwStart, kwEnd))
                        && !Strings.containsCyrillic(segment)
                        && !Character.isDigit(segment.charAt(0))) {
                    // "ул and stuff" is not an address: a Russian street marker needs a Russian name.
                    break;
                }
                first = false;
            } else if (!isAddressPart(segment)) {
                break;
            }
            pos = segEnd;
            if (comma < 0 || comma >= stop) {
                break;
            }
            pos = comma + 1;
        }
        int end = pos;
        if (end <= kwEnd) {
            return kwEnd;
        }
        Matcher stopMatcher = P_ADDRESS_STOP.matcher(text.substring(kwEnd, end));
        if (stopMatcher.find()) {
            end = kwEnd + stopMatcher.start();
        }
        while (end > kwEnd) {
            char c = text.charAt(end - 1);
            if (Character.isWhitespace(c) || c == ',' || c == ':' || c == '-') {
                end--;
            } else {
                break;
            }
        }
        return end;
    }

    private static final java.util.Set<String> PREPOSITIONS = new java.util.HashSet<>(
            java.util.Arrays.asList("на", "в", "во", "и", "с", "со", "по", "до", "около", "рядом",
                    "возле", "к", "у", "от", "за", "из", "под", "над", "через", "при", "для", "by",
                    "at", "on", "the", "of"));

    /** "Тверская площадь" - the name may precede the street type. */
    private static int extendStart(String text, int kwStart) {
        int i = kwStart - 1;
        while (i >= 0 && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i--;
        }
        int wordEnd = i + 1;
        while (i >= 0) {
            char c = text.charAt(i);
            if (Character.isLetter(c) || c == '-') {
                i--;
            } else {
                break;
            }
        }
        int wordStart = i + 1;
        if (wordStart >= wordEnd || wordEnd - wordStart < 3) {
            return kwStart;
        }
        String word = text.substring(wordStart, wordEnd);
        if (!Character.isUpperCase(word.charAt(0)) || !Strings.containsCyrillic(word)) {
            return kwStart;
        }
        if (PREPOSITIONS.contains(Strings.trimLower(word))) {
            return kwStart;
        }
        return wordStart;
    }

    private static boolean isAddressPart(String segment) {
        String s = segment.trim();
        if (s.isEmpty() || s.length() > 60) {
            return false;
        }
        if (P_ADDRESS_PART.matcher(s).matches()) {
            return true;
        }
        Matcher kw = P_STREET.matcher(s);
        return kw.lookingAt();
    }

    private static boolean hasLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsDigit(String text, int from, int to) {
        int limit = Math.min(to, text.length());
        for (int i = from; i < limit; i++) {
            if (Character.isDigit(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
