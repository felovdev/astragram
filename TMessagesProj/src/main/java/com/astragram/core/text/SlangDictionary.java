package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Small built-in dictionary of Russian/English internet slang with whole-token expansion.
 *
 * <p>Explanations are written in Russian and never leave the device.</p>
 */
public final class SlangDictionary {

    /** One occurrence of a slang term in a text. */
    public static final class Match {
        public final String term;
        public final String explanation;
        public final int start;
        public final int end;

        public Match(String term, String explanation, int start, int end) {
            this.term = term == null ? "" : term;
            this.explanation = explanation == null ? "" : explanation;
            this.start = start;
            this.end = end;
        }
    }

    private static final class Entry {
        final String term;
        final String explanation;

        Entry(String term, String explanation) {
            this.term = term;
            this.explanation = explanation;
        }
    }

    private final Map<String, String> terms;
    private final List<Entry> entries;

    /** Creates a dictionary from the supplied map; {@code null} values are ignored. */
    public SlangDictionary(Map<String, String> terms) {
        this.terms = new LinkedHashMap<>();
        if (terms != null) {
            for (Map.Entry<String, String> item : terms.entrySet()) {
                if (item == null) {
                    continue;
                }
                String key = normalizeTerm(item.getKey());
                String value = item.getValue();
                if (key.isEmpty() || value == null || value.trim().isEmpty()) {
                    continue;
                }
                this.terms.put(key, value.trim());
            }
        }
        this.entries = new ArrayList<>();
        for (Map.Entry<String, String> item : this.terms.entrySet()) {
            entries.add(new Entry(item.getKey(), item.getValue()));
        }
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.term.length() != b.term.length()) {
                    return b.term.length() - a.term.length();
                }
                return a.term.compareTo(b.term);
            }
        });
    }

    /** Number of known terms. */
    public int size() {
        return terms.size();
    }

    /** Returns the Russian explanation or {@code null}. */
    public String explain(String term) {
        String key = normalizeTerm(term);
        if (key.isEmpty()) {
            return null;
        }
        return terms.get(key);
    }

    /** Replaces every whole-token slang occurrence with its explanation. */
    public String expand(String text) {
        if (Strings.isBlank(text)) {
            return text == null ? "" : text;
        }
        List<Match> matches = scan(text);
        if (matches.isEmpty()) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        int cursor = 0;
        for (Match match : matches) {
            if (match.start < cursor) {
                continue;
            }
            out.append(text, cursor, match.start);
            String replacement = match.explanation;
            if (match.start < text.length() && Character.isUpperCase(text.charAt(match.start))) {
                replacement = capitalize(replacement);
            }
            out.append(replacement);
            cursor = match.end;
        }
        out.append(text, cursor, text.length());
        return out.toString();
    }

    /** Finds slang occurrences with character offsets. The list is never null. */
    public List<Match> find(String text) {
        if (Strings.isBlank(text)) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(scan(text));
    }

    // ------------------------------------------------------------------ internals

    private List<Match> scan(String text) {
        List<Match> result = new ArrayList<>();
        if (text == null || text.isEmpty() || entries.isEmpty()) {
            return result;
        }
        int i = 0;
        while (i < text.length()) {
            if (i > 0 && isWordChar(text.charAt(i - 1))) {
                i++;
                continue;
            }
            boolean matched = false;
            for (Entry entry : entries) {
                int length = entry.term.length();
                if (length == 0 || i + length > text.length()) {
                    continue;
                }
                if (!text.regionMatches(true, i, entry.term, 0, length)) {
                    continue;
                }
                int end = i + length;
                if (end < text.length() && isWordChar(text.charAt(end))) {
                    continue;
                }
                result.add(new Match(text.substring(i, end), entry.explanation, i, end));
                i = end;
                matched = true;
                break;
            }
            if (!matched) {
                i++;
            }
        }
        return result;
    }

    private static String normalizeTerm(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        int start = 0;
        int end = trimmed.length();
        while (start < end && !isWordChar(trimmed.charAt(start))) {
            start++;
        }
        while (end > start && !isWordChar(trimmed.charAt(end - 1))) {
            end--;
        }
        return trimmed.substring(start, end);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    /** Built-in dictionary with more than 60 Russian slang terms plus common English ones. */
    public static SlangDictionary builtin() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("\u043a\u0440\u0438\u043d\u0436", "\u0441\u0442\u044b\u0434, \u043d\u0435\u043b\u043e\u0432\u043a\u043e\u0441\u0442\u044c");
        map.put("\u043a\u0440\u0430\u0448", "\u0447\u0435\u043b\u043e\u0432\u0435\u043a, \u043a\u043e\u0442\u043e\u0440\u044b\u0439 \u043e\u0447\u0435\u043d\u044c \u043d\u0440\u0430\u0432\u0438\u0442\u0441\u044f");
        map.put("\u0432\u0430\u0439\u0431", "\u0430\u0442\u043c\u043e\u0441\u0444\u0435\u0440\u0430, \u043d\u0430\u0441\u0442\u0440\u043e\u0435\u043d\u0438\u0435");
        map.put("\u0445\u0430\u0439\u043f", "\u0448\u0443\u043c\u043d\u044b\u0439 \u0430\u0436\u0438\u043e\u0442\u0430\u0436 \u0432\u043e\u043a\u0440\u0443\u0433 \u0447\u0435\u0433\u043e-\u0442\u043e");
        map.put("\u0440\u043e\u0444\u043b", "\u0448\u0443\u0442\u043a\u0430, \u0441\u043c\u0435\u0445");
        map.put("\u043b\u043e\u043b", "\u0441\u043c\u0435\u044e\u0441\u044c, \u043e\u0447\u0435\u043d\u044c \u0441\u043c\u0435\u0448\u043d\u043e");
        map.put("\u043a\u0435\u043a", "\u0441\u043c\u0435\u0448\u043d\u0430\u044f \u043d\u0435\u043b\u0435\u043f\u043e\u0441\u0442\u044c");
        map.put("\u043e\u0440\u0443", "\u043e\u0447\u0435\u043d\u044c \u0441\u043c\u0435\u0448\u043d\u043e");
        map.put("\u0442\u043e\u043f", "\u043e\u0442\u043b\u0438\u0447\u043d\u043e, \u043b\u0443\u0447\u0448\u0435\u0435");
        map.put("\u0436\u0438\u0437\u0430", "\u0443\u0437\u043d\u0430\u0432\u0430\u0435\u043c\u0430\u044f \u0436\u0438\u0437\u043d\u0435\u043d\u043d\u0430\u044f \u0441\u0438\u0442\u0443\u0430\u0446\u0438\u044f");
        map.put("\u0438\u043c\u0431\u0430", "\u0447\u0442\u043e-\u0442\u043e \u043e\u0447\u0435\u043d\u044c \u0441\u0438\u043b\u044c\u043d\u043e\u0435");
        map.put("\u043d\u0435\u0440\u0444", "\u043e\u0441\u043b\u0430\u0431\u043b\u0435\u043d\u0438\u0435");
        map.put("\u0431\u0430\u0444\u0444", "\u0443\u0441\u0438\u043b\u0435\u043d\u0438\u0435");
        map.put("\u0441\u043a\u0438\u043f", "\u043f\u0440\u043e\u043f\u0443\u0441\u043a");
        map.put("\u0431\u0430\u0439\u0442\u0438\u0442\u044c", "\u043f\u0440\u043e\u0432\u043e\u0446\u0438\u0440\u043e\u0432\u0430\u0442\u044c");
        map.put("\u0437\u0430\u0448\u043a\u0432\u0430\u0440", "\u043f\u043e\u0437\u043e\u0440, \u0447\u0442\u043e-\u0442\u043e \u043d\u0435\u043f\u0440\u0438\u0435\u043c\u043b\u0435\u043c\u043e\u0435");
        map.put("\u0448\u0435\u0439\u043c\u0438\u0442\u044c", "\u043f\u0443\u0431\u043b\u0438\u0447\u043d\u043e \u0441\u0442\u044b\u0434\u0438\u0442\u044c");
        map.put("\u0442\u043e\u043a\u0441\u0438\u043a", "\u043d\u0435\u043f\u0440\u0438\u044f\u0442\u043d\u044b\u0439 \u0447\u0435\u043b\u043e\u0432\u0435\u043a");
        map.put("\u0444\u043b\u0435\u043a\u0441", "\u0445\u0432\u0430\u0441\u0442\u043e\u0432\u0441\u0442\u0432\u043e");
        map.put("\u0433\u043e", "\u043f\u043e\u0448\u043b\u0438, \u0434\u0430\u0432\u0430\u0439");
        map.put("\u0447\u0435\u043b", "\u0447\u0435\u043b\u043e\u0432\u0435\u043a, \u043f\u0430\u0440\u0435\u043d\u044c");
        map.put("\u0447\u0438\u043b\u043b", "\u043e\u0442\u0434\u044b\u0445, \u0441\u043f\u043e\u043a\u043e\u0439\u0441\u0442\u0432\u0438\u0435");
        map.put("\u0445\u0435\u0439\u0442", "\u043d\u0435\u043d\u0430\u0432\u0438\u0441\u0442\u044c, \u043a\u0440\u0438\u0442\u0438\u043a\u0430");
        map.put("\u0445\u0435\u0439\u0442\u0435\u0440", "\u0442\u043e\u0442, \u043a\u0442\u043e \u043a\u0440\u0438\u0442\u0438\u043a\u0443\u0435\u0442");
        map.put("\u043b\u0430\u0439\u043a", "\u043e\u0442\u043c\u0435\u0442\u043a\u0430 \u00ab\u043d\u0440\u0430\u0432\u0438\u0442\u0441\u044f\u00bb");
        map.put("\u0440\u0435\u043f\u043e\u0441\u0442", "\u043f\u043e\u0432\u0442\u043e\u0440\u043d\u0430\u044f \u043f\u0443\u0431\u043b\u0438\u043a\u0430\u0446\u0438\u044f");
        map.put("\u0441\u0442\u043e\u0440\u0438\u0441", "\u043a\u043e\u0440\u043e\u0442\u043a\u0430\u044f \u0438\u0441\u0442\u043e\u0440\u0438\u044f");
        map.put("\u043c\u0435\u043c", "\u0448\u0443\u0442\u043a\u0430 \u0438\u043b\u0438 \u043a\u0430\u0440\u0442\u0438\u043d\u043a\u0430");
        map.put("\u0432\u043e\u0439\u0441", "\u0433\u043e\u043b\u043e\u0441\u043e\u0432\u043e\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u0435");
        map.put("\u044e\u0437\u0435\u0440", "\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u0442\u0435\u043b\u044c");
        map.put("\u0430\u043a\u043a", "\u0430\u043a\u043a\u0430\u0443\u043d\u0442");
        map.put("\u0431\u0430\u043d", "\u0431\u043b\u043e\u043a\u0438\u0440\u043e\u0432\u043a\u0430");
        map.put("\u0440\u0430\u0437\u0431\u0430\u043d", "\u0441\u043d\u044f\u0442\u0438\u0435 \u0431\u043b\u043e\u043a\u0438\u0440\u043e\u0432\u043a\u0438");
        map.put("\u043c\u0443\u0442", "\u0437\u0430\u043f\u0440\u0435\u0442 \u043f\u0438\u0441\u0430\u0442\u044c");
        map.put("\u0431\u0443\u043b\u043b\u0438\u043d\u0433", "\u0442\u0440\u0430\u0432\u043b\u044f");
        map.put("\u0433\u0430\u0437\u043b\u0430\u0439\u0442\u0438\u043d\u0433", "\u043c\u0430\u043d\u0438\u043f\u0443\u043b\u044f\u0446\u0438\u044f \u0447\u0443\u0432\u0441\u0442\u0432\u043e\u043c \u0440\u0435\u0430\u043b\u044c\u043d\u043e\u0441\u0442\u0438");
        map.put("\u0444\u0435\u0439\u043a", "\u043b\u043e\u0436\u044c, \u043f\u043e\u0434\u0434\u0435\u043b\u043a\u0430");
        map.put("\u0445\u0430\u0439\u043f\u043e\u0436\u043e\u0440", "\u0442\u043e\u0442, \u043a\u0442\u043e \u0433\u043e\u043d\u0438\u0442\u0441\u044f \u0437\u0430 \u0445\u0430\u0439\u043f\u043e\u043c");
        map.put("\u043a\u0440\u0438\u043f\u043e\u0432\u043e", "\u0436\u0443\u0442\u043a\u043e");
        map.put("\u043d\u043e\u0440\u043c", "\u043d\u043e\u0440\u043c\u0430\u043b\u044c\u043d\u043e");
        map.put("\u043e\u043a", "\u0445\u043e\u0440\u043e\u0448\u043e");
        map.put("\u0437\u0431\u0441", "\u043e\u0447\u0435\u043d\u044c \u0445\u043e\u0440\u043e\u0448\u043e");
        map.put("\u043f\u0437\u0434\u0446", "\u043e\u0447\u0435\u043d\u044c \u043f\u043b\u043e\u0445\u043e");
        map.put("\u043a\u0430\u043f\u0435\u0446", "\u043f\u043b\u043e\u0445\u043e, \u0434\u043e\u0441\u0430\u0434\u043d\u043e");
        map.put("\u0436\u0435\u0441\u0442\u044c", "\u0443\u0436\u0430\u0441, \u043e\u0447\u0435\u043d\u044c \u0441\u0438\u043b\u044c\u043d\u043e");
        map.put("\u0442\u0440\u044d\u0448", "\u043d\u0435\u0447\u0442\u043e \u0443\u0436\u0430\u0441\u043d\u043e\u0435");
        map.put("\u0448\u043e\u043a", "\u0443\u0434\u0438\u0432\u043b\u0435\u043d\u0438\u0435");
        map.put("\u0431\u043e\u043c\u0431\u0438\u0442", "\u0437\u043b\u0438\u0442");
        map.put("\u0431\u0435\u0441\u0438\u0442", "\u0440\u0430\u0437\u0434\u0440\u0430\u0436\u0430\u0435\u0442");
        map.put("\u043b\u0430\u0434\u043d\u043e", "\u0445\u043e\u0440\u043e\u0448\u043e, \u0441\u043e\u0433\u043b\u0430\u0441\u0435\u043d");
        map.put("\u044f\u0441\u043d\u043e", "\u043f\u043e\u043d\u044f\u0442\u043d\u043e");
        map.put("\u043f\u043e\u043d\u044f\u0442\u043d\u043e", "\u044f\u0441\u043d\u043e");
        map.put("\u0431\u0440\u043e", "\u0434\u0440\u0443\u0433, \u0431\u0440\u0430\u0442");
        map.put("\u0447\u0435\u043b\u0438\u043a", "\u0447\u0435\u043b\u043e\u0432\u0435\u043a");
        map.put("\u0447\u0443\u0432\u0430\u043a", "\u043f\u0430\u0440\u0435\u043d\u044c");
        map.put("\u043c\u0430\u043b\u043e\u0439", "\u043c\u043b\u0430\u0434\u0448\u0438\u0439");
        map.put("\u0440\u043e\u0434\u0430\u043a\u0438", "\u0440\u043e\u0434\u0438\u0442\u0435\u043b\u0438");
        map.put("\u043f\u0440\u0435\u0434\u043a\u0438", "\u0440\u043e\u0434\u0438\u0442\u0435\u043b\u0438");
        map.put("\u0445\u0430\u0432\u0447\u0438\u043a", "\u0435\u0434\u0430");
        map.put("\u0434\u0432\u0438\u0436", "\u0430\u043a\u0442\u0438\u0432\u043d\u043e\u0441\u0442\u044c, \u0442\u0443\u0441\u043e\u0432\u043a\u0430");
        map.put("\u0434\u0432\u0438\u0436\u043d\u044f\u043a", "\u0430\u043a\u0442\u0438\u0432\u043d\u043e\u0441\u0442\u044c");
        map.put("\u0442\u0443\u0441\u043e\u0432\u043a\u0430", "\u043a\u043e\u043c\u043f\u0430\u043d\u0438\u044f, \u0432\u0441\u0442\u0440\u0435\u0447\u0430");
        map.put("\u0441\u0445\u043e\u0434\u043a\u0430", "\u0432\u0441\u0442\u0440\u0435\u0447\u0430");
        map.put("\u0437\u0430\u043b\u0438\u043f\u043d\u0443\u0442\u044c", "\u043d\u0430\u0434\u043e\u043b\u0433\u043e \u0443\u0432\u043b\u0435\u0447\u044c\u0441\u044f");
        map.put("\u0438\u043d\u0444\u0430", "\u0438\u043d\u0444\u043e\u0440\u043c\u0430\u0446\u0438\u044f");
        map.put("\u043f\u0440\u043e\u0433\u0435\u0440", "\u043f\u0440\u043e\u0433\u0440\u0430\u043c\u043c\u0438\u0441\u0442");
        map.put("\u0434\u0435\u0431\u0430\u0436\u0438\u0442\u044c", "\u0438\u0441\u043a\u0430\u0442\u044c \u043e\u0448\u0438\u0431\u043a\u0438");
        map.put("\u0444\u0438\u043a\u0441\u0438\u0442\u044c", "\u0438\u0441\u043f\u0440\u0430\u0432\u043b\u044f\u0442\u044c");
        map.put("\u0430\u043f\u0434\u0435\u0439\u0442", "\u043e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u0435");
        map.put("\u0440\u0435\u043b\u0438\u0437", "\u0432\u044b\u043f\u0443\u0441\u043a");
        map.put("\u0431\u0435\u0442\u0430", "\u0442\u0435\u0441\u0442\u043e\u0432\u0430\u044f \u0432\u0435\u0440\u0441\u0438\u044f");
        map.put("\u0434\u0440\u043e\u043f\u043d\u0443\u0442\u044c", "\u0432\u044b\u0431\u0440\u043e\u0441\u0438\u0442\u044c \u0438\u043b\u0438 \u0443\u0434\u0430\u043b\u0438\u0442\u044c");
        map.put("\u0441\u043a\u0438\u043f\u043d\u0443\u0442\u044c", "\u043f\u0440\u043e\u043f\u0443\u0441\u0442\u0438\u0442\u044c");
        map.put("\u043b\u0430\u0439\u0444\u0445\u0430\u043a", "\u043f\u043e\u043b\u0435\u0437\u043d\u044b\u0439 \u0441\u043e\u0432\u0435\u0442");
        map.put("\u0445\u0430\u0440\u0434\u043a\u043e\u0440", "\u043e\u0447\u0435\u043d\u044c \u0441\u043b\u043e\u0436\u043d\u043e");
        map.put("\u043a\u0430\u0437\u0443\u0430\u043b", "\u043d\u0435\u0441\u0435\u0440\u044c\u0451\u0437\u043d\u044b\u0439 \u0438\u0433\u0440\u043e\u043a");
        map.put("\u043d\u0443\u0431", "\u043d\u043e\u0432\u0438\u0447\u043e\u043a");
        map.put("\u043d\u0443\u0431\u0430\u0441", "\u043d\u043e\u0432\u0438\u0447\u043e\u043a");
        map.put("\u0447\u0438\u0442\u0435\u0440", "\u043d\u0435\u0447\u0435\u0441\u0442\u043d\u044b\u0439 \u0438\u0433\u0440\u043e\u043a");
        map.put("\u0433\u0430\u0439\u0437", "\u0440\u0435\u0431\u044f\u0442\u0430");
        map.put("\u0441\u043e\u0440\u044f\u043d", "\u0438\u0437\u0432\u0438\u043d\u0438");
        map.put("\u043f\u043b\u0438\u0437", "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430");
        map.put("\u0441\u043f\u0441", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e");
        map.put("\u043f\u0436", "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430");
        map.put("\u0430\u0433\u0440\u0438\u0442\u044c\u0441\u044f", "\u0437\u043b\u0438\u0442\u044c\u0441\u044f");
        map.put("\u0442\u0440\u0438\u0433\u0433\u0435\u0440", "\u0440\u0430\u0437\u0434\u0440\u0430\u0436\u0438\u0442\u0435\u043b\u044c");
        map.put("\u0431\u0443\u0441\u0442\u0438\u0442\u044c", "\u043f\u0440\u043e\u0434\u0432\u0438\u0433\u0430\u0442\u044c");
        map.put("\u043c\u0435\u043c\u0430\u0441", "\u043c\u0435\u043c");
        map.put("\u0432\u0438\u0434\u043e\u0441", "\u0432\u0438\u0434\u0435\u043e");
        map.put("\u0444\u043e\u0442\u043e\u0447\u043a\u0430", "\u0444\u043e\u0442\u043e\u0433\u0440\u0430\u0444\u0438\u044f");
        map.put("\u0447\u0435\u043a\u0430\u0442\u044c", "\u043f\u0440\u043e\u0432\u0435\u0440\u044f\u0442\u044c");
        map.put("\u0447\u0435\u043a\u043d\u0443\u0442\u044c", "\u043f\u0440\u043e\u0432\u0435\u0440\u0438\u0442\u044c");
        map.put("\u0433\u043e\u0443", "\u043f\u043e\u0448\u043b\u0438");
        map.put("\u0439\u043e\u0443", "\u043f\u0440\u0438\u0432\u0435\u0442\u0441\u0442\u0432\u0438\u0435");
        map.put("\u0445\u0430\u0439", "\u043f\u0440\u0438\u0432\u0435\u0442\u0441\u0442\u0432\u0438\u0435");
        map.put("\u0441\u0430\u043b\u044e\u0442", "\u043f\u0440\u0438\u0432\u0435\u0442");
        map.put("\u043a\u0443", "\u043f\u0440\u0438\u0432\u0435\u0442");
        map.put("\u0438\u0437\u0438", "\u043b\u0435\u0433\u043a\u043e");
        map.put("\u043a\u0440\u0438\u043d\u0436\u043e\u0432\u044b\u0439", "\u0432\u044b\u0437\u044b\u0432\u0430\u044e\u0449\u0438\u0439 \u0441\u0442\u044b\u0434");
        map.put("\u0431\u0430\u0437\u0430", "\u043f\u0440\u0430\u0432\u0434\u0430, \u043e\u0441\u043d\u043e\u0432\u0430");
        map.put("\u0441\u043b\u0435\u043d\u0433", "\u0436\u0430\u0440\u0433\u043e\u043d");
        map.put("\u0442\u0438\u043f\u0430", "\u0432\u0440\u043e\u0434\u0435, \u043a\u0430\u043a \u0431\u044b");
        map.put("\u043a\u043e\u0440\u043e\u0447\u0435", "\u0432\u043e\u043e\u0431\u0449\u0435 \u0433\u043e\u0432\u043e\u0440\u044f");
        map.put("lol", "\u0441\u043c\u0435\u0448\u043d\u043e");
        map.put("brb", "\u0441\u043a\u043e\u0440\u043e \u0432\u0435\u0440\u043d\u0443\u0441\u044c");
        map.put("omg", "\u043e \u0431\u043e\u0436\u0435");
        map.put("idk", "\u044f \u043d\u0435 \u0437\u043d\u0430\u044e");
        map.put("tbh", "\u0447\u0435\u0441\u0442\u043d\u043e \u0433\u043e\u0432\u043e\u0440\u044f");
        map.put("imo", "\u043f\u043e \u043c\u043e\u0435\u043c\u0443 \u043c\u043d\u0435\u043d\u0438\u044e");
        map.put("afk", "\u043e\u0442\u043e\u0448\u0451\u043b");
        map.put("gg", "\u0445\u043e\u0440\u043e\u0448\u0430\u044f \u0438\u0433\u0440\u0430");
        map.put("wp", "\u0445\u043e\u0440\u043e\u0448\u0430\u044f \u0438\u0433\u0440\u0430");
        map.put("np", "\u043d\u0435 \u0437\u0430 \u0447\u0442\u043e");
        map.put("thx", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e");
        map.put("pls", "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430");
        map.put("rn", "\u043f\u0440\u044f\u043c\u043e \u0441\u0435\u0439\u0447\u0430\u0441");
        map.put("smh", "\u043a\u0430\u0447\u0430\u044e \u0433\u043e\u043b\u043e\u0432\u043e\u0439");
        map.put("fomo", "\u0441\u0442\u0440\u0430\u0445 \u0443\u043f\u0443\u0441\u0442\u0438\u0442\u044c \u0447\u0442\u043e-\u0442\u043e");
        map.put("ghosting", "\u0440\u0435\u0437\u043a\u043e\u0435 \u043f\u0440\u0435\u043a\u0440\u0430\u0449\u0435\u043d\u0438\u0435 \u043e\u0431\u0449\u0435\u043d\u0438\u044f");
        return new SlangDictionary(map);
    }
}
