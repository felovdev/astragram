package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lightweight script/stop-word language detector for Russian, English and Ukrainian.
 *
 * <p>The detector never throws: unknown or empty input is reported as {@link Lang#UNKNOWN}.</p>
 */
public final class LanguageDetector {

    /** Supported languages of the astraGram text core. */
    public enum Lang {
        RU,
        EN,
        UK,
        UNKNOWN
    }

    private static final Set<String> RU_STOP = new HashSet<>(Arrays.asList(
            "\u0438", "\u0432", "\u043d\u0435", "\u043d\u0430", "\u0447\u0442\u043e", "\u044d\u0442\u043e",
            "\u043a\u0430\u043a", "\u044f", "\u0442\u044b", "\u043e\u043d", "\u043e\u043d\u0430", "\u043c\u044b",
            "\u0432\u044b", "\u043e\u043d\u0438", "\u0434\u0430", "\u043d\u0435\u0442", "\u0434\u043b\u044f",
            "\u0441", "\u0443", "\u043a", "\u043f\u043e", "\u0438\u0437", "\u043e\u0442", "\u0434\u043e",
            "\u0435\u0441\u043b\u0438", "\u0442\u043e", "\u0436\u0435", "\u0431\u044b", "\u043b\u0438",
            "\u043f\u0440\u0438\u0432\u0435\u0442", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e", "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430",
            "\u0445\u043e\u0440\u043e\u0448\u043e", "\u043f\u043b\u043e\u0445\u043e", "\u0441\u0435\u0433\u043e\u0434\u043d\u044f", "\u0437\u0430\u0432\u0442\u0440\u0430"
    ));

    private static final Set<String> EN_STOP = new HashSet<>(Arrays.asList(
            "the", "and", "is", "are", "you", "to", "of", "in", "on", "at", "it", "this",
            "that", "for", "with", "not", "no", "yes", "i", "we", "they", "he", "she",
            "my", "your", "what", "how", "why", "when", "where", "hello", "thanks",
            "please", "good", "bad", "today", "tomorrow", "a", "an", "be", "have", "do"
    ));

    private static final Set<String> UK_STOP = new HashSet<>(Arrays.asList(
            "\u0456", "\u0439", "\u0442\u0430", "\u0446\u0435", "\u0449\u043e", "\u044f\u043a",
            "\u043d\u0435", "\u043d\u0430", "\u0432", "\u0443", "\u0437", "\u0434\u043b\u044f",
            "\u0432\u0456\u043d", "\u0432\u043e\u043d\u0430", "\u0432\u043e\u043d\u0438", "\u043c\u0438",
            "\u0432\u0438", "\u0434\u0443\u0436\u0435", "\u0434\u044f\u043a\u0443\u044e", "\u043f\u0440\u0438\u0432\u0456\u0442",
            "\u0431\u0443\u0434\u044c", "\u043b\u0430\u0441\u043a\u0430", "\u0442\u0430\u043a", "\u0442\u043e\u0431\u0456"
    ));

    private static final char[] UK_CHARS = {
            '\u0456', '\u0457', '\u0454', '\u0491', '\u0406', '\u0407', '\u0404', '\u0490'
    };

    private static final char[] RU_CHARS = {
            '\u044b', '\u044d', '\u0451', '\u044a', '\u042b', '\u042d', '\u0401', '\u042a'
    };

    private LanguageDetector() {
    }

    /** Detects the dominant language of the text. Never returns null. */
    public static Lang detect(String text) {
        if (Strings.isBlank(text)) {
            return Lang.UNKNOWN;
        }
        int cyrillic = 0;
        int latin = 0;
        int ukSpecific = 0;
        int ruSpecific = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isCyrillic(c)) {
                cyrillic++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
            if (containsChar(UK_CHARS, c)) {
                ukSpecific++;
            }
            if (containsChar(RU_CHARS, c)) {
                ruSpecific++;
            }
        }
        if (cyrillic == 0 && latin == 0) {
            return Lang.UNKNOWN;
        }
        if (cyrillic == 0) {
            return Lang.EN;
        }
        if (latin == 0) {
            if (ukSpecific > 0) {
                return Lang.UK;
            }
            return Lang.RU;
        }
        double cyrShare = cyrillic / (double) (cyrillic + latin);
        if (cyrShare >= 0.6) {
            if (ukSpecific > 0 && ukSpecific >= ruSpecific) {
                return Lang.UK;
            }
            return Lang.RU;
        }
        if (cyrShare <= 0.4) {
            return Lang.EN;
        }
        // Mixed script: rely on stop-word evidence.
        List<String> words = Strings.words(text);
        int ru = stopHits(words, RU_STOP);
        int en = stopHits(words, EN_STOP);
        int uk = stopHits(words, UK_STOP);
        if (ukSpecific > 0 && uk >= ru && uk >= en) {
            return Lang.UK;
        }
        if (ru > en) {
            return Lang.RU;
        }
        if (en > ru) {
            return Lang.EN;
        }
        return Lang.UNKNOWN;
    }

    /** Returns a confidence in {@code [0, 1]} that the text is written in {@code lang}. */
    public static float confidence(String text, Lang lang) {
        if (lang == null || lang == Lang.UNKNOWN || Strings.isBlank(text)) {
            return 0f;
        }
        int cyrillic = 0;
        int latin = 0;
        int ukSpecific = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isCyrillic(c)) {
                cyrillic++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
            if (containsChar(UK_CHARS, c)) {
                ukSpecific++;
            }
        }
        int total = cyrillic + latin;
        if (total == 0) {
            return 0f;
        }
        double script;
        if (lang == Lang.EN) {
            script = latin / (double) total;
        } else {
            script = cyrillic / (double) total;
            if (lang == Lang.UK && ukSpecific == 0) {
                // Cyrillic alone is weak evidence for Ukrainian without specific letters.
                script *= 0.35;
            }
        }
        List<String> words = Strings.words(text);
        Set<String> dictionary;
        if (lang == Lang.RU) {
            dictionary = RU_STOP;
        } else if (lang == Lang.UK) {
            dictionary = UK_STOP;
        } else {
            dictionary = EN_STOP;
        }
        int hits = stopHits(words, dictionary);
        double stop = words.isEmpty() ? 0 : Math.min(1.0, hits / (double) Math.min(5, words.size()));
        double score = 0.65 * script + 0.35 * stop;
        if (lang == Lang.UK && ukSpecific > 0) {
            score += 0.1;
        }
        if (lang == Lang.RU && script >= 0.6 && stop > 0) {
            score += 0.05;
        }
        return (float) Math.max(0.0, Math.min(1.0, score));
    }

    /** Human-readable Russian name of a language (for UI/debug output). */
    public static String displayName(Lang lang) {
        if (lang == null) {
            return "\u043d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u043e";
        }
        switch (lang) {
            case RU:
                return "\u0440\u0443\u0441\u0441\u043a\u0438\u0439";
            case EN:
                return "\u0430\u043d\u0433\u043b\u0438\u0439\u0441\u043a\u0438\u0439";
            case UK:
                return "\u0443\u043a\u0440\u0430\u0438\u043d\u0441\u043a\u0438\u0439";
            default:
                return "\u043d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u043e";
        }
    }

    private static int stopHits(List<String> words, Set<String> dictionary) {
        int hits = 0;
        for (String word : words) {
            if (dictionary.contains(word)) {
                hits++;
            }
        }
        return hits;
    }

    private static boolean containsChar(char[] chars, char c) {
        for (char candidate : chars) {
            if (candidate == c) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCyrillic(char c) {
        return (c >= '\u0400' && c <= '\u04ff');
    }
}
