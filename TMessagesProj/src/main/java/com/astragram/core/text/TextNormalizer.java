package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text normalisation helpers used before speech synthesis: expands numbers, dates, currencies,
 * abbreviations and URLs into spoken words; strips emoji; converts numbers to Russian/English words.
 *
 * <p>Everything is deterministic and offline.</p>
 */
public final class TextNormalizer {

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|ftp://|www\\.)\\S+");
    private static final Pattern EMAIL = Pattern.compile(
            "(?i)\\b[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}\\b");
    private static final Pattern DATE = Pattern.compile(
            "\\b(\\d{1,2})[./](\\d{1,2})(?:[./](\\d{2,4}))?\\b");
    private static final Pattern TIME = Pattern.compile("\\b(\\d{1,2}):(\\d{2})\\b");
    private static final Pattern CURRENCY_PREFIX = Pattern.compile("([\\u20bd$\\u20ac\\u00a3])\\s*(\\d+(?:[.,]\\d+)?)");
    private static final Pattern CURRENCY_SUFFIX = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*([\\u20bd$\\u20ac\\u00a3])");
    private static final Pattern CURRENCY_BARE = Pattern.compile("[\\u20bd$\\u20ac\\u00a3]");
    private static final Pattern NUMBER = Pattern.compile(
            "(?<![\\d.,])\\d++(?:[.,]\\d++)?(?![.,]\\d)");

    private static final String[] RU_UNITS = {
            "ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь",
            "девять", "десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать",
            "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать"
    };

    private static final String[] RU_TENS = {
            "", "", "двадцать", "тридцать", "сорок", "пятьдесят", "шестьдесят",
            "семьдесят", "восемьдесят", "девяносто"
    };

    private static final String[] RU_HUNDREDS = {
            "сто", "двести", "триста", "четыреста", "пятьсот", "шестьсот", "семьсот",
            "восемьсот", "девятьсот"
    };

    private static final String[][] RU_SCALES = {
            null,
            {"тысяча", "тысячи", "тысяч"},
            {"миллион", "миллиона", "миллионов"},
            {"миллиард", "миллиарда", "миллиардов"},
            {"триллион", "триллиона", "триллионов"},
            {"квадриллион", "квадриллиона", "квадриллионов"},
            {"квинтиллион", "квинтиллиона", "квинтиллионов"}
    };

    private static final String[] EN_UNITS = {
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen"
    };

    private static final String[] EN_TENS = {
            "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
    };

    private static final String[] EN_SCALES = {
            null, "thousand", "million", "billion", "trillion", "quadrillion", "quintillion"
    };

    private static final String[] RU_MONTHS = {
            "января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа",
            "сентября", "октября", "ноября", "декабря"
    };

    private static final String[] EN_MONTHS = {
            "January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"
    };

    private static final String[] RU_ORDINAL_SMALL = {
            "", "первое", "второе", "третье", "четвёртое", "пятое", "шестое", "седьмое",
            "восьмое", "девятое", "десятое", "одиннадцатое", "двенадцатое", "тринадцатое",
            "четырнадцатое", "пятнадцатое", "шестнадцатое", "семнадцатое", "восемнадцатое",
            "девятнадцатое", "двадцатое"
    };

    private static final String[] DIGIT_RU = {
            "ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"
    };

    private static final String[] DIGIT_EN = {
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"
    };

    private static final String[][] ABBREVIATIONS_RU = {
            {"т.е.", "то есть"}, {"т.д.", "так далее"}, {"т.п.", "тому подобное"},
            {"т.к.", "так как"}, {"др.", "другое"}, {"руб.", "рублей"}, {"коп.", "копеек"},
            {"тыс.", "тысяч"}, {"млн", "миллионов"}, {"млрд", "миллиардов"},
            {"США", "Соединённые Штаты Америки"}, {"РФ", "Российская Федерация"},
            {"ООН", "Организация Объединённых Наций"}, {"МВД", "Министерство внутренних дел"},
            {"ВУЗ", "высшее учебное заведение"}
    };

    private static final String[][] ABBREVIATIONS_EN = {
            {"e.g.", "for example"}, {"i.e.", "that is"}, {"etc.", "etcetera"},
            {"vs.", "versus"}, {"mr.", "mister"}, {"dr.", "doctor"}, {"approx.", "approximately"},
            {"USA", "United States of America"}, {"UK", "United Kingdom"},
            {"UN", "United Nations"}, {"AI", "artificial intelligence"},
            {"IT", "information technology"}
    };

    private TextNormalizer() {
    }

    /** Prepares text for speech: URLs, numbers, dates, currencies and abbreviations. */
    public static String forSpeech(String text, String lang) {
        if (Strings.isBlank(text)) {
            return "";
        }
        boolean ru = resolveRu(text, lang);
        String value = text;
        value = URL.matcher(value).replaceAll(Matcher.quoteReplacement(ru ? "ссылка" : "link"));
        value = EMAIL.matcher(value).replaceAll(Matcher.quoteReplacement(ru ? "почта" : "email"));
        value = expandAbbreviations(value, ru);
        value = expandCurrencies(value, ru);
        value = expandDates(value, ru);
        value = expandTimes(value, ru);
        value = expandNumbers(value, ru);
        return Strings.normalizeSpace(value);
    }

    /** Removes emoji (including variation selectors / ZWJ) and collapses whitespace. */
    public static String stripEmoji(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (!isEmoji(cp)) {
                out.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return Strings.normalizeSpace(out.toString());
    }

    /** Converts an integer to Russian words. */
    public static String numberToWordsRu(long n) {
        if (n == 0) {
            return "ноль";
        }
        if (n < 0) {
            return "минус " + ruNumberWords(Long.toString(n).substring(1));
        }
        return ruNumberWords(Long.toString(n));
    }

    /** Converts an integer to English words. */
    public static String numberToWordsEn(long n) {
        if (n == 0) {
            return "zero";
        }
        if (n < 0) {
            return "minus " + enNumberWords(Long.toString(n).substring(1));
        }
        return enNumberWords(Long.toString(n));
    }

    private static String ruNumberWords(String digits) {
        List<Integer> groups = splitGroups(digits);
        StringBuilder out = new StringBuilder();
        for (int i = groups.size() - 1; i >= 0; i--) {
            int group = groups.get(i);
            if (group == 0) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(tripleRu(group, i == 1));
            if (i > 0) {
                out.append(' ').append(scaleRu(group, i));
            }
        }
        return out.toString();
    }

    private static String enNumberWords(String digits) {
        List<Integer> groups = splitGroups(digits);
        StringBuilder out = new StringBuilder();
        for (int i = groups.size() - 1; i >= 0; i--) {
            int group = groups.get(i);
            if (group == 0) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(tripleEn(group));
            if (i > 0) {
                out.append(' ').append(EN_SCALES[i]);
            }
        }
        return out.toString();
    }

    private static List<Integer> splitGroups(String digits) {
        List<Integer> groups = new ArrayList<>();
        int end = digits.length();
        while (end > 0) {
            int start = Math.max(0, end - 3);
            groups.add(Integer.parseInt(digits.substring(start, end)));
            end = start;
        }
        if (groups.isEmpty()) {
            groups.add(0);
        }
        return groups;
    }

    // ------------------------------------------------------------------ words

    private static String tripleRu(int value, boolean feminine) {
        int hundreds = value / 100;
        int rest = value % 100;
        StringBuilder out = new StringBuilder();
        if (hundreds > 0) {
            out.append(RU_HUNDREDS[hundreds - 1]);
        }
        if (rest > 0) {
            if (out.length() > 0) {
                out.append(' ');
            }
            if (rest < 20) {
                out.append(unitRu(rest, feminine));
            } else {
                out.append(RU_TENS[rest / 10]);
                if (rest % 10 != 0) {
                    out.append(' ').append(unitRu(rest % 10, feminine));
                }
            }
        }
        return out.toString();
    }

    private static String unitRu(int value, boolean feminine) {
        if (value == 1) {
            return feminine ? "одна" : "один";
        }
        if (value == 2) {
            return feminine ? "две" : "два";
        }
        return RU_UNITS[value];
    }

    private static String scaleRu(int tail, int index) {
        String[] forms = RU_SCALES[index];
        int lastTwo = tail % 100;
        int last = tail % 10;
        if (lastTwo >= 11 && lastTwo <= 14) {
            return forms[2];
        }
        if (last == 1) {
            return forms[0];
        }
        if (last >= 2 && last <= 4) {
            return forms[1];
        }
        return forms[2];
    }

    private static String tripleEn(int value) {
        int hundreds = value / 100;
        int rest = value % 100;
        StringBuilder out = new StringBuilder();
        if (hundreds > 0) {
            out.append(EN_UNITS[hundreds]).append(" hundred");
        }
        if (rest > 0) {
            if (out.length() > 0) {
                out.append(' ');
            }
            if (rest < 20) {
                out.append(EN_UNITS[rest]);
            } else {
                out.append(EN_TENS[rest / 10]);
                if (rest % 10 != 0) {
                    out.append(' ').append(EN_UNITS[rest % 10]);
                }
            }
        }
        return out.toString();
    }

    private static String ordinalRu(int day) {
        if (day <= 0) {
            return numberToWordsRu(day);
        }
        if (day <= 20) {
            return RU_ORDINAL_SMALL[day];
        }
        if (day < 30) {
            return "двадцать " + RU_ORDINAL_SMALL[day - 20];
        }
        if (day == 30) {
            return "тридцатое";
        }
        if (day == 31) {
            return "тридцать первое";
        }
        return numberToWordsRu(day);
    }

    // ------------------------------------------------------------------ expansion

    private static String expandAbbreviations(String text, boolean ru) {
        String value = text;
        String[][] table = ru ? ABBREVIATIONS_RU : ABBREVIATIONS_EN;
        for (String[] pair : table) {
            value = replaceAbbreviation(value, pair[0], pair[1]);
        }
        return value;
    }

    private static String expandCurrencies(String text, boolean ru) {
        String value = text;
        Matcher prefix = CURRENCY_PREFIX.matcher(value);
        StringBuffer sb = new StringBuffer();
        while (prefix.find()) {
            String amount = speakNumber(prefix.group(2), ru);
            String currency = currencyWord(prefix.group(1), ru);
            prefix.appendReplacement(sb, Matcher.quoteReplacement(amount + " " + currency));
        }
        prefix.appendTail(sb);
        value = sb.toString();

        Matcher suffix = CURRENCY_SUFFIX.matcher(value);
        sb = new StringBuffer();
        while (suffix.find()) {
            String amount = speakNumber(suffix.group(1), ru);
            String currency = currencyWord(suffix.group(2), ru);
            suffix.appendReplacement(sb, Matcher.quoteReplacement(amount + " " + currency));
        }
        suffix.appendTail(sb);
        value = sb.toString();

        Matcher bare = CURRENCY_BARE.matcher(value);
        sb = new StringBuffer();
        while (bare.find()) {
            bare.appendReplacement(sb, Matcher.quoteReplacement(currencyWord(bare.group(), ru)));
        }
        bare.appendTail(sb);
        return sb.toString();
    }

    private static String currencyWord(String symbol, boolean ru) {
        if ("\u20bd".equals(symbol)) {
            return ru ? "рублей" : "rubles";
        }
        if ("$".equals(symbol)) {
            return ru ? "долларов" : "dollars";
        }
        if ("\u20ac".equals(symbol)) {
            return "евро";
        }
        if ("\u00a3".equals(symbol)) {
            return ru ? "фунтов стерлингов" : "pounds";
        }
        return symbol;
    }

    private static String expandDates(String text, boolean ru) {
        Matcher matcher = DATE.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            int day = parseInt(matcher.group(1), -1);
            int month = parseInt(matcher.group(2), -1);
            int year = matcher.group(3) == null ? -1 : parseInt(matcher.group(3), -1);
            if (day < 1 || day > 31 || month < 1 || month > 12) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            if (matcher.group(3) == null && day <= 12 && month <= 12) {
                int separatorIndex = matcher.start() + matcher.group(1).length();
                char separator = separatorIndex < text.length() ? text.charAt(separatorIndex) : '.';
                if (separator == '.') {
                    // "12.5" is far more likely a decimal number than a date without a year.
                    matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
                    continue;
                }
            }
            if (year >= 0 && year < 100) {
                year = year < 50 ? 2000 + year : 1900 + year;
            }
            String spoken;
            if (ru) {
                spoken = ordinalRu(day) + " " + RU_MONTHS[month - 1];
                if (year > 0) {
                    spoken += " " + numberToWordsRu(year);
                }
            } else {
                spoken = EN_MONTHS[month - 1] + " " + numberToWordsEn(day);
                if (year > 0) {
                    spoken += ", " + numberToWordsEn(year);
                }
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(spoken));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String expandTimes(String text, boolean ru) {
        Matcher matcher = TIME.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            int hours = parseInt(matcher.group(1), -1);
            int minutes = parseInt(matcher.group(2), -1);
            if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            String spoken = ru
                    ? numberToWordsRu(hours) + " " + numberToWordsRu(minutes)
                    : numberToWordsEn(hours) + " " + numberToWordsEn(minutes);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(spoken));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String expandNumbers(String text, boolean ru) {
        Matcher matcher = NUMBER.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(sb, Matcher.quoteReplacement(speakNumber(matcher.group(), ru)));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String speakNumber(String token, boolean ru) {
        String normalized = token.replace(',', '.');
        int dot = normalized.indexOf('.');
        if (dot < 0) {
            return integerWords(normalized, ru);
        }
        String integerPart = normalized.substring(0, dot);
        String fractionPart = normalized.substring(dot + 1);
        StringBuilder out = new StringBuilder();
        out.append(integerWords(integerPart, ru));
        out.append(ru ? " запятая " : " point ");
        if (fractionPart.length() > 1 && fractionPart.charAt(0) == '0') {
            out.append(digits(fractionPart, ru));
        } else {
            out.append(integerWords(fractionPart, ru));
        }
        return out.toString();
    }

    private static String integerWords(String token, boolean ru) {
        if (token.isEmpty()) {
            return ru ? "ноль" : "zero";
        }
        if (token.length() > 1 && token.charAt(0) == '0') {
            return digits(token, ru);
        }
        try {
            long value = Long.parseLong(token);
            return ru ? numberToWordsRu(value) : numberToWordsEn(value);
        } catch (NumberFormatException ignored) {
            return digits(token, ru);
        }
    }

    private static String digits(String token, boolean ru) {
        String[] words = ru ? DIGIT_RU : DIGIT_EN;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c < '0' || c > '9') {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(words[c - '0']);
        }
        return out.toString();
    }

    private static String replaceAbbreviation(String text, String from, String to) {
        if (from.isEmpty()) {
            return text;
        }
        boolean caseSensitive = isShortUppercase(from);
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
        Pattern pattern = Pattern.compile(
                "(?<![\\p{L}\\p{N}])" + Pattern.quote(from) + "(?![\\p{L}\\p{N}])", flags);
        return pattern.matcher(text).replaceAll(Matcher.quoteReplacement(to));
    }

    private static boolean isShortUppercase(String value) {
        if (value.length() > 4) {
            return false;
        }
        boolean hasLetter = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (!Character.isUpperCase(c)) {
                    return false;
                }
            } else if (c == '.' || c == '-') {
                return false;
            }
        }
        return hasLetter;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean resolveRu(String text, String lang) {
        String code = Strings.trimLower(lang);
        if (code.startsWith("ru") || code.startsWith("uk") || code.startsWith("be")) {
            return true;
        }
        if (code.startsWith("en")) {
            return false;
        }
        return LanguageDetector.detect(text) != LanguageDetector.Lang.EN;
    }

    private static boolean isEmoji(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2B00 && cp <= 0x2BFF)
                || (cp >= 0x1F1E6 && cp <= 0x1F1FF)
                || (cp >= 0x2190 && cp <= 0x21FF)
                || (cp >= 0x3297 && cp <= 0x3299)
                || cp == 0x2764 || cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D
                || cp == 0x2122 || cp == 0x2139 || cp == 0x3030 || cp == 0x303D;
    }
}
