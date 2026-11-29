package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.List;

/**
 * Transliteration and keyboard-layout repair for Russian / English text.
 *
 * <p>All methods are pure and deterministic. {@link #fixLayoutSmart(String)} only rewrites the
 * string when the converted variant looks clearly more plausible than the original one.</p>
 */
public final class Transliterator {

    /** Detected keyboard layout of a text. */
    public enum Layout {
        RU,
        EN,
        UNKNOWN
    }

    /** Result of {@link #fixLayoutSmart(String)}. */
    public static final class SmartResult {
        public final String text;
        public final boolean changed;
        public final float confidence;

        public SmartResult(String text, boolean changed, float confidence) {
            this.text = text == null ? "" : text;
            this.changed = changed;
            this.confidence = Math.max(0f, Math.min(1f, confidence));
        }
    }

    /** Pairs of "qwerty char" -> "йцукен char"; index i is qwerty, index i+1 is cyrillic. */
    private static final char[] LAYOUT_PAIRS = {
            'q', '\u0439', 'w', '\u0446', 'e', '\u0443', 'r', '\u043a', 't', '\u0435',
            'y', '\u043d', 'u', '\u0433', 'i', '\u0448', 'o', '\u0449', 'p', '\u0437',
            '[', '\u0445', ']', '\u044a', ';', '\u0436', '\'', '\u044d',
            'a', '\u0444', 's', '\u044b', 'd', '\u0432', 'f', '\u0430', 'g', '\u043f',
            'h', '\u0440', 'j', '\u043e', 'k', '\u043b', 'l', '\u0434',
            'z', '\u044f', 'x', '\u0447', 'c', '\u0441', 'v', '\u043c', 'b', '\u0438',
            'n', '\u0442', 'm', '\u044c', ',', '\u0431', '.', '\u044e'
    };

    private static final char[] QWERTY = new char[LAYOUT_PAIRS.length / 2];
    private static final char[] JCUKEN = new char[LAYOUT_PAIRS.length / 2];

    static {
        for (int i = 0; i < LAYOUT_PAIRS.length / 2; i++) {
            QWERTY[i] = LAYOUT_PAIRS[i * 2];
            JCUKEN[i] = LAYOUT_PAIRS[i * 2 + 1];
        }
    }

    private static final String[] LATIN_MULTI = {
            "shch", "sch", "dzh", "yo", "zh", "kh", "ts", "ch", "sh", "yu", "ya", "ye"
    };

    private static final String[] LATIN_SINGLE = {
            "a", "b", "v", "g", "d", "e", "z", "i", "y", "k", "l", "m", "n", "o", "p",
            "r", "s", "t", "u", "f", "h", "c", "j", "w", "q", "x"
    };

    private static final String[] RU_LATIN = {
            "a", "b", "v", "g", "d", "e", "zh", "z", "i", "y", "k", "l", "m", "n", "o",
            "p", "r", "s", "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "y", "",
            "e", "yu", "ya"
    };

    private static final String[] RU_COMMON = {
            "\u043f\u0440\u0438\u0432\u0435\u0442", "\u043c\u0438\u0440", "\u043a\u0430\u043a",
            "\u0434\u0435\u043b\u0430", "\u0447\u0442\u043e", "\u044d\u0442\u043e", "\u043e\u0447\u0435\u043d\u044c",
            "\u0445\u043e\u0440\u043e\u0448\u043e", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e", "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430",
            "\u0434\u0430", "\u043d\u0435\u0442", "\u0442\u044b", "\u044f", "\u043c\u044b", "\u043e\u043d",
            "\u043e\u043d\u0430", "\u043e\u043d\u0438", "\u043d\u0430", "\u0432", "\u043d\u0435",
            "\u0437\u0430", "\u0434\u043b\u044f", "\u0441\u0435\u0433\u043e\u0434\u043d\u044f", "\u0437\u0430\u0432\u0442\u0440\u0430",
            "\u0434\u043e\u0431\u0440\u044b\u0439", "\u0434\u0435\u043d\u044c", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e"
    };

    private static final String[] EN_COMMON = {
            "hello", "world", "the", "and", "you", "how", "are", "what", "this", "very",
            "good", "thanks", "please", "yes", "no", "i", "we", "they", "he", "she",
            "on", "in", "not", "for", "today", "tomorrow", "hi", "there", "me", "my"
    };

    private Transliterator() {
    }

    /** Transliterates Russian Cyrillic to Latin (GOST-like practical scheme). */
    public static String ruToLatin(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char lower = Character.toLowerCase(c);
            int index = lower - '\u0430';
            if (index >= 0 && index < RU_LATIN.length) {
                String mapped = RU_LATIN[index];
                if (mapped.isEmpty()) {
                    continue;
                }
                if (Character.isUpperCase(c)) {
                    out.append(capitalize(mapped));
                } else {
                    out.append(mapped);
                }
            } else if (lower == '\u0451') {
                out.append(Character.isUpperCase(c) ? "Yo" : "yo");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Transliterates Latin text back to Russian Cyrillic (greedy longest match). */
    public static String latinToRu(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 4);
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (!Character.isLetter(c)) {
                out.append(c);
                i++;
                continue;
            }
            String matched = null;
            String mapped = null;
            for (String key : LATIN_MULTI) {
                if (s.regionMatches(true, i, key, 0, key.length())) {
                    matched = s.substring(i, i + key.length());
                    mapped = latinMultiToRu(key);
                    break;
                }
            }
            if (matched == null) {
                String single = String.valueOf(Character.toLowerCase(c));
                for (String key : LATIN_SINGLE) {
                    if (key.equals(single)) {
                        matched = s.substring(i, i + 1);
                        mapped = latinSingleToRu(key);
                        break;
                    }
                }
            }
            if (matched == null || mapped == null) {
                out.append(c);
                i++;
                continue;
            }
            if (isAllUpper(matched)) {
                out.append(mapped.toUpperCase(java.util.Locale.ROOT));
            } else if (Character.isUpperCase(c)) {
                out.append(capitalize(mapped));
            } else {
                out.append(mapped);
            }
            i += matched.length();
        }
        return out.toString();
    }

    /** Converts text typed in the wrong keyboard layout, character by character. */
    public static String fixLayout(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        Layout layout = detectLayout(s);
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (layout == Layout.RU) {
                out.append(ruKeyToEn(c));
            } else if (layout == Layout.EN) {
                out.append(enKeyToRu(c));
            } else {
                char converted = enKeyToRu(c);
                if (converted == c) {
                    converted = ruKeyToEn(c);
                }
                out.append(converted);
            }
        }
        return out.toString();
    }

    /** Detects the keyboard layout by counting Cyrillic and Latin letters. */
    public static Layout detectLayout(String s) {
        if (s == null || s.isEmpty()) {
            return Layout.UNKNOWN;
        }
        int cyrillic = 0;
        int latin = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isCyrillic(c)) {
                cyrillic++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        int total = cyrillic + latin;
        if (total == 0) {
            return Layout.UNKNOWN;
        }
        double cyrShare = cyrillic / (double) total;
        if (cyrShare >= 0.6) {
            return Layout.RU;
        }
        if (cyrShare <= 0.4) {
            return Layout.EN;
        }
        return Layout.UNKNOWN;
    }

    /** True when the text looks like it was typed with the wrong keyboard layout. */
    public static boolean looksLikeWrongLayout(String s) {
        if (Strings.isBlank(s)) {
            return false;
        }
        String converted = fixLayout(s);
        if (converted.equals(s)) {
            return false;
        }
        float sourceScore = layoutPlausibility(s);
        float convertedScore = layoutPlausibility(converted);
        return sourceScore < 0.75f && convertedScore >= 0.6f
                && convertedScore > sourceScore + 0.15f;
    }

    /**
     * Repairs the layout only when confident. The returned {@link SmartResult#text} is always
     * non-null; {@link SmartResult#changed} is false when the original text is kept.
     */
    public static SmartResult fixLayoutSmart(String s) {
        if (Strings.isBlank(s)) {
            return new SmartResult(s == null ? "" : s, false, 0f);
        }
        String converted = fixLayout(s);
        if (converted.equals(s)) {
            return new SmartResult(s, false, 0f);
        }
        float sourceScore = layoutPlausibility(s);
        float convertedScore = layoutPlausibility(converted);
        if (convertedScore >= 0.6f && convertedScore > sourceScore + 0.15f) {
            return new SmartResult(converted, true, Math.min(1f, convertedScore));
        }
        return new SmartResult(s, false, Math.min(1f, Math.max(0f, sourceScore)));
    }

    // ------------------------------------------------------------------ internals

    private static String latinMultiToRu(String key) {
        if ("shch".equals(key)) {
            return "\u0449";
        }
        if ("sch".equals(key)) {
            return "\u0449";
        }
        if ("dzh".equals(key)) {
            return "\u0434\u0436";
        }
        if ("yo".equals(key)) {
            return "\u0451";
        }
        if ("zh".equals(key)) {
            return "\u0436";
        }
        if ("kh".equals(key)) {
            return "\u0445";
        }
        if ("ts".equals(key)) {
            return "\u0446";
        }
        if ("ch".equals(key)) {
            return "\u0447";
        }
        if ("sh".equals(key)) {
            return "\u0448";
        }
        if ("yu".equals(key)) {
            return "\u044e";
        }
        if ("ya".equals(key)) {
            return "\u044f";
        }
        return "\u0435";
    }

    private static String latinSingleToRu(String key) {
        char c = key.charAt(0);
        switch (c) {
            case 'a':
                return "\u0430";
            case 'b':
                return "\u0431";
            case 'v':
                return "\u0432";
            case 'g':
                return "\u0433";
            case 'd':
                return "\u0434";
            case 'e':
                return "\u0435";
            case 'z':
                return "\u0437";
            case 'i':
                return "\u0438";
            case 'y':
                return "\u0439";
            case 'k':
                return "\u043a";
            case 'l':
                return "\u043b";
            case 'm':
                return "\u043c";
            case 'n':
                return "\u043d";
            case 'o':
                return "\u043e";
            case 'p':
                return "\u043f";
            case 'r':
                return "\u0440";
            case 's':
                return "\u0441";
            case 't':
                return "\u0442";
            case 'u':
                return "\u0443";
            case 'f':
                return "\u0444";
            case 'h':
                return "\u0445";
            case 'c':
                return "\u0446";
            case 'j':
                return "\u0434\u0436";
            case 'w':
                return "\u0432";
            case 'q':
                return "\u043a";
            case 'x':
                return "\u043a\u0441";
            default:
                return null;
        }
    }

    private static char enKeyToRu(char c) {
        char lower = Character.toLowerCase(c);
        for (int i = 0; i < QWERTY.length; i++) {
            if (QWERTY[i] == lower) {
                char ru = JCUKEN[i];
                return Character.isUpperCase(c) ? Character.toUpperCase(ru) : ru;
            }
        }
        if (lower == '"' || c == '"') {
            return '\u042d';
        }
        return c;
    }

    private static char ruKeyToEn(char c) {
        char lower = Character.toLowerCase(c);
        for (int i = 0; i < JCUKEN.length; i++) {
            if (JCUKEN[i] == lower) {
                char en = QWERTY[i];
                return Character.isUpperCase(c) ? Character.toUpperCase(en) : en;
            }
        }
        if (lower == '\u044d') {
            return c == '\u042d' ? '"' : '\'';
        }
        return c;
    }

    private static float layoutPlausibility(String s) {
        List<String> tokens = Strings.words(s);
        if (tokens.isEmpty()) {
            return 0f;
        }
        float sum = 0f;
        int counted = 0;
        for (String token : tokens) {
            if (isDigits(token)) {
                continue;
            }
            counted++;
            sum += tokenPlausibility(token);
        }
        if (counted == 0) {
            return 0f;
        }
        return sum / counted;
    }

    private static float tokenPlausibility(String token) {
        boolean cyr = false;
        boolean lat = false;
        int letters = 0;
        int vowels = 0;
        int run = 0;
        int maxRun = 0;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (isCyrillic(c)) {
                cyr = true;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                lat = true;
            } else {
                continue;
            }
            letters++;
            char lower = Character.toLowerCase(c);
            boolean vowel = isRussianVowel(lower) || lower == 'a' || lower == 'e' || lower == 'i'
                    || lower == 'o' || lower == 'u' || lower == 'y';
            if (vowel) {
                vowels++;
                run = 0;
            } else {
                run++;
                maxRun = Math.max(maxRun, run);
            }
        }
        if (letters == 0) {
            return 0f;
        }
        if (cyr && lat) {
            return 0.2f;
        }
        float score;
        if (vowels == 0) {
            score = 0.1f;
        } else {
            double ratio = vowels / (double) letters;
            score = (float) Math.min(1.0, 0.25 + ratio * 2.2);
        }
        if (maxRun > 4) {
            score *= 0.3f;
        }
        if (cyr && matchesAny(token, RU_COMMON)) {
            score = Math.min(1f, score + 0.3f);
        } else if (lat && matchesAny(token, EN_COMMON)) {
            score = Math.min(1f, score + 0.3f);
        }
        return score;
    }

    private static boolean matchesAny(String token, String[] dictionary) {
        for (String word : dictionary) {
            if (word.equals(token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRussianVowel(char c) {
        return c == '\u0430' || c == '\u0435' || c == '\u0451' || c == '\u0438' || c == '\u043e'
                || c == '\u0443' || c == '\u044b' || c == '\u044d' || c == '\u044e' || c == '\u044f';
    }

    private static boolean isCyrillic(char c) {
        return (c >= '\u0400' && c <= '\u04ff');
    }

    private static boolean isDigits(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAllUpper(String s) {
        boolean hasLetter = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (!Character.isUpperCase(c)) {
                    return false;
                }
            }
        }
        return hasLetter;
    }

    private static String capitalize(String s) {
        if (s.isEmpty()) {
            return s;
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
