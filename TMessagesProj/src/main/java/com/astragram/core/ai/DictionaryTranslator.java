package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offline RU↔EN dictionary translator: the always-available fallback of
 * {@link TranslationRouter}.
 *
 * <p>Translation is a greedy longest-match pass over the word/phrase tables in
 * {@link DictionaryData} (822 word entries and 343 phrases, including frequent Russian inflected
 * forms that only serve the RU→EN direction). The matcher keeps the original punctuation and
 * whitespace gaps, restores letter case (ALL CAPS → ALL CAPS, Capitalised → Capitalised) and
 * reports how much of the source it actually understood: {@link TranslationResult#partial} is set when more than 30%
 * of the words stay untranslated. Unknown words are copied through, never dropped.</p>
 *
 * <p>The {@code "auto"} source or target code is resolved from the script of the text (Cyrillic →
 * {@code ru}, Latin → {@code en}), so the engine can be used without a separate language detector.
 * Only {@code ru} and {@code en} are supported; any other pair is reported gracefully instead of
 * throwing.</p>
 */
public final class DictionaryTranslator implements TranslationEngine {

    /** Stable engine id used by {@link TranslationRouter} and the settings UI. */
    public static final String ID = "dictionary";

    /** Longest phrase (in tokens) the greedy matcher tries per position. */
    private static final int MAX_PHRASE_TOKENS = 9;
    /** Above this share of unknown words a translation is reported as partial. */
    private static final double PARTIAL_THRESHOLD = 0.30d;

    private static final Map<String, String> EN_TO_RU;
    private static final Map<String, String> RU_TO_EN;
    private static final int WORD_COUNT;
    private static final int PHRASE_COUNT;

    static {
        Map<String, String> enRu = new HashMap<String, String>(2048);
        Map<String, String> ruEn = new HashMap<String, String>(2048);
        WORD_COUNT = loadPairs(DictionaryData.WORD_PAIRS, enRu, ruEn);
        PHRASE_COUNT = loadPairs(DictionaryData.PHRASE_PAIRS, enRu, ruEn);
        EN_TO_RU = Collections.unmodifiableMap(enRu);
        RU_TO_EN = Collections.unmodifiableMap(ruEn);
    }

    private static int loadPairs(String blob, Map<String, String> enRu, Map<String, String> ruEn) {
        if (blob == null) {
            return 0;
        }
        int count = 0;
        for (String entry : blob.split("\\|")) {
            if (entry.isEmpty()) {
                continue;
            }
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq == entry.length() - 1) {
                continue;
            }
            String enRaw = entry.substring(0, eq).trim();
            String ruRaw = entry.substring(eq + 1).trim();
            String enKey = lookupKey(enRaw);
            String ruKey = lookupKey(ruRaw);
            if (enKey.isEmpty() || ruKey.isEmpty()) {
                continue;
            }
            if (!enRu.containsKey(enKey)) {
                // First entry is canonical; later duplicates only teach the RU->EN direction.
                enRu.put(enKey, ruRaw);
            }
            if (!ruEn.containsKey(ruKey)) {
                ruEn.put(ruKey, enRaw);
            }
            count++;
        }
        return count;
    }

    /** Number of single-word entries (a few are additional RU→EN-only surface forms). */
    public static int wordCount() {
        return WORD_COUNT;
    }

    /** Number of multi-word entries available in both directions. */
    public static int phraseCount() {
        return PHRASE_COUNT;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String name() {
        return "Встроенный словарь RU↔EN";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean supports(String from, String to) {
        String src = normalizeLang(from);
        String dst = normalizeLang(to);
        return isSupportedCode(src) && isSupportedCode(dst);
    }

    @Override
    public TranslationResult translate(String text, String from, String to) {
        String original = text == null ? "" : text;
        List<String> notes = new ArrayList<String>();
        String src = normalizeLang(from);
        String dst = normalizeLang(to);
        if (src.isEmpty() || src.equals("auto")) {
            src = detectLanguage(original);
            if (!src.equals("unknown")) {
                notes.add("Язык определён автоматически: " + languageName(src) + ".");
            }
        }
        if (dst.isEmpty() || dst.equals("auto")) {
            dst = src.equals("ru") ? "en" : "ru";
            notes.add("Целевой язык выбран автоматически: " + languageName(dst) + ".");
        }
        if (!isSupported(src) || !isSupported(dst)) {
            notes.add("Словарь поддерживает только пары RU↔EN.");
            return new TranslationResult(original, ID, 0f, false, notes);
        }
        if (src.equals(dst)) {
            notes.add("Текст уже на целевом языке, перевод не требуется.");
            return new TranslationResult(original, ID, 1f, false, notes);
        }
        if (original.trim().isEmpty()) {
            notes.add("Пустой текст: переводить нечего.");
            return new TranslationResult(original, ID, 1f, false, notes);
        }
        Map<String, String> table = src.equals("ru") ? RU_TO_EN : EN_TO_RU;
        boolean toEnglish = src.equals("ru");

        List<Token> tokens = tokenize(original);
        int letters = 0;
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).hasLetter) {
                letters++;
            }
        }
        if (letters == 0) {
            notes.add("В тексте нет слов для перевода.");
            return new TranslationResult(original, ID, 1f, false, notes);
        }

        StringBuilder out = new StringBuilder(original.length() + 16);
        int pos = 0;
        int matched = 0;
        int unknown = 0;
        int i = 0;
        while (i < tokens.size()) {
            Token first = tokens.get(i);
            int matchLength = 0;
            String matchValue = null;
            if (first.hasLetter) {
                for (int j = i; j < tokens.size() && j - i < MAX_PHRASE_TOKENS; j++) {
                    if (j > i && !isPlainSpace(original, tokens.get(j - 1).end, tokens.get(j).start)) {
                        break;
                    }
                    String key = joinKey(tokens, i, j + 1);
                    String value = table.get(key);
                    if (value != null) {
                        matchLength = j - i + 1;
                        matchValue = value;
                    }
                }
            }
            if (matchValue != null) {
                out.append(original, pos, first.start);
                String translated = applyCase(matchValue, first.text);
                if (toEnglish) {
                    translated = capitaliseEnglishI(translated);
                }
                out.append(translated);
                pos = tokens.get(i + matchLength - 1).end;
                matched += matchLength;
                i += matchLength;
            } else {
                out.append(original, pos, first.start);
                out.append(first.text);
                pos = first.end;
                if (first.hasLetter) {
                    unknown++;
                }
                i++;
            }
        }
        out.append(original, pos, original.length());

        int content = matched + unknown;
        double coverage = content == 0 ? 1d : (double) matched / (double) content;
        boolean partial = content > 0 && unknown > PARTIAL_THRESHOLD * content;
        float confidence;
        if (matched == 0) {
            confidence = 0f;
        } else {
            confidence = (float) (0.5d + 0.48d * coverage);
            if (partial) {
                confidence = Math.min(confidence, 0.45f);
            }
        }
        if (matched == 0) {
            notes.add("Словарь не знает ни одного слова из этого текста.");
        } else if (partial) {
            notes.add("Переведено частично: " + unknown + " из " + content + " слов не найдено.");
        }
        return new TranslationResult(out.toString(), ID, confidence, partial, notes);
    }

    /**
     * Script-based language guess used by the {@code "auto"} handling: Cyrillic letters win over
     * Latin ones, a text without letters is {@code "unknown"}.
     */
    static String detectLanguage(String text) {
        if (text == null) {
            return "unknown";
        }
        int cyrillic = 0;
        int latin = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.CYRILLIC
                    || block == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY) {
                cyrillic++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        if (cyrillic == 0 && latin == 0) {
            return "unknown";
        }
        return cyrillic >= latin ? "ru" : "en";
    }

    private static boolean isSupportedCode(String code) {
        return "auto".equals(code) || isSupported(code);
    }

    private static boolean isSupported(String code) {
        return "ru".equals(code) || "en".equals(code);
    }

    private static String normalizeLang(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }

    private static String languageName(String code) {
        if ("ru".equals(code)) {
            return "русский";
        }
        if ("en".equals(code)) {
            return "английский";
        }
        return "неизвестный";
    }

    /** Case-insensitive lookup form: lower case, ё→е, curly apostrophe→straight, '-'→space. */
    static String lookupKey(String value) {
        if (value == null) {
            return "";
        }
        String lower = value.trim().toLowerCase(Locale.ROOT)
                .replace('\u0451', '\u0435')
                .replace('\u2019', '\'')
                .replace('-', ' ');
        StringBuilder sb = new StringBuilder(lower.length());
        boolean space = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isWhitespace(c)) {
                space = sb.length() > 0;
            } else {
                if (space) {
                    sb.append(' ');
                    space = false;
                }
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String joinKey(List<Token> tokens, int fromInclusive, int toExclusive) {
        StringBuilder sb = new StringBuilder(32);
        for (int i = fromInclusive; i < toExclusive; i++) {
            if (i > fromInclusive) {
                sb.append(' ');
            }
            sb.append(lookupKey(tokens.get(i).text));
        }
        return sb.toString();
    }

    /** True when the gap between two tokens contains only spaces/tabs (no newline, no punctuation). */
    private static boolean isPlainSpace(String text, int from, int to) {
        if (from < 0 || to > text.length() || from >= to) {
            return false;
        }
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (c != ' ' && c != '\t' && c != '\u00A0') {
                return false;
            }
        }
        return true;
    }

    /** English always writes the pronoun as "I", even when the Russian source was lowercase. */
    private static String capitaliseEnglishI(String value) {
        if ("i".equals(value)) {
            return "I";
        }
        if (value.length() > 1 && value.charAt(0) == 'i' && value.charAt(1) == ' ') {
            return "I" + value.substring(1);
        }
        return value;
    }

    private static String applyCase(String translation, String source) {
        if (translation.isEmpty()) {
            return translation;
        }
        int letters = 0;
        int upper = 0;
        char firstLetter = 0;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            letters++;
            if (firstLetter == 0) {
                firstLetter = c;
            }
            if (Character.isUpperCase(c) || Character.isTitleCase(c)) {
                upper++;
            }
        }
        if (letters == 0) {
            return translation;
        }
        if (letters > 1 && upper == letters) {
            return translation.toUpperCase(Locale.ROOT);
        }
        boolean capitalise = Character.isUpperCase(firstLetter) || Character.isTitleCase(firstLetter);
        if (!capitalise) {
            return translation;
        }
        char first = translation.charAt(0);
        char upperFirst = Character.toUpperCase(first);
        if (first == upperFirst) {
            return translation;
        }
        return upperFirst + translation.substring(1);
    }

    private static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<Token>(16);
        int start = -1;
        boolean hasLetter = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isTokenChar(c)) {
                if (start < 0) {
                    start = i;
                    hasLetter = false;
                }
                if (Character.isLetter(c)) {
                    hasLetter = true;
                }
            } else if (start >= 0) {
                tokens.add(new Token(start, i, text.substring(start, i), hasLetter));
                start = -1;
            }
        }
        if (start >= 0) {
            tokens.add(new Token(start, text.length(), text.substring(start), hasLetter));
        }
        return tokens;
    }

    private static boolean isTokenChar(char c) {
        return Character.isLetterOrDigit(c) || c == '\'' || c == '\u2019';
    }

    private static final class Token {
        final int start;
        final int end;
        final String text;
        final boolean hasLetter;

        Token(int start, int end, String text, boolean hasLetter) {
            this.start = start;
            this.end = end;
            this.text = text;
            this.hasLetter = hasLetter;
        }
    }
}
