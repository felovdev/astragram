package com.astragram.core.tasks;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts monetary amounts from chat messages.
 *
 * <p>Supported shapes: {@code 1 234,56 ₽}, {@code $12.5}, {@code 12,5€}, {@code 2к},
 * {@code 1.5k}, {@code 3 тыс}, {@code 2 млн}, {@code 100 руб}, {@code 100 р.}, {@code 100 USD}.
 * Numbers without a currency or a multiplier are ignored: a bare "5" is not money.</p>
 *
 * <p>Separator convention: a dot followed by exactly three digits is an English thousands
 * separator ({@code 1.234 ₽} == 1234), a comma followed by three digits is a Russian decimal
 * fraction ({@code 1,500 ₽} == 1.5). Two-digit (or one-digit) fractions are always decimals.</p>
 */
public final class AmountExtractor {

    public static final String RUB = "RUB";
    public static final String USD = "USD";
    public static final String EUR = "EUR";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** A single monetary occurrence. */
    public static final class Money {
        public double value;
        public String currency;
        public int start;
        public int end;
        public String raw;

        public Money() {
        }

        public Money(double value, String currency, int start, int end, String raw) {
            this.value = value;
            this.currency = currency;
            this.start = start;
            this.end = end;
            this.raw = raw;
        }

        @Override
        public String toString() {
            return "Money{" + value + " " + currency + ", " + start + ".." + end + ", '" + raw + "'}";
        }
    }

    private static final String MULTIPLIER =
            "(?:\\s*(к|тыс\\.?|тысяч[а-яё]*|млн\\.?|миллион[а-яё]*|млрд\\.?|миллиард[а-яё]*|k|m))?";

    private static final String CURRENCY =
            "(?:\\s*(₽|руб[а-яё]*\\.?|р\\.|р(?!\\p{L})|RUB|USD|EUR|\\$|€|долл[а-яё]*\\.?"
                    + "|евро|rubles?|dollars?|bucks?|euros?))?";

    private static final String CURRENCY_PREFIX =
            "([₽$€]|rubles?|rub|usd|dollars?|bucks?|euros?|eur)";

    private static final Pattern P_MONEY = Pattern.compile(
            "(?<![\\p{L}\\d])(?:" + CURRENCY_PREFIX + "\\s*)?"
                    + "(\\d{1,3}(?:[ \\u00A0\\u202F]\\d{3})+|\\d+)"
                    + "(?:([.,])(\\d{1,3}))?"
                    + MULTIPLIER
                    + CURRENCY
                    + "(?![\\p{L}\\d])", FLAGS);

    private AmountExtractor() {
    }

    public static List<Money> extract(String text) {
        if (Strings.isBlank(text)) {
            return Collections.emptyList();
        }
        List<Money> result = new ArrayList<>();
        Matcher m = P_MONEY.matcher(text);
        while (m.find()) {
            String prefix = m.group(1);
            String suffix = m.group(6);
            String multiplier = m.group(5);
            boolean hasCurrency = !isBlank(prefix) || !isBlank(suffix);
            if (!hasCurrency && isBlank(multiplier)) {
                continue;
            }
            Money money = build(m, m.start(), m.end(), text);
            if (money != null) {
                result.add(money);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Parses the first monetary token inside {@code token}; {@code null} when nothing is found. */
    public static Money parse(String token) {
        if (Strings.isBlank(token)) {
            return null;
        }
        Matcher m = P_MONEY.matcher(token);
        while (m.find()) {
            boolean hasCurrency = !isBlank(m.group(1)) || !isBlank(m.group(6));
            if (!hasCurrency && isBlank(m.group(5))) {
                continue;
            }
            return build(m, m.start(), m.end(), token);
        }
        return null;
    }

    /** Normalises a raw currency marker to {@code RUB}, {@code USD}, {@code EUR} or {@code ""}. */
    public static String currencyCode(String raw) {
        if (Strings.isBlank(raw)) {
            return "";
        }
        String c = Strings.trimLower(raw).replace(" ", "");
        if (c.indexOf('₽') >= 0 || c.startsWith("руб") || "р".equals(c) || "р.".equals(c)
                || c.startsWith("rub") || "рубль".equals(c)) {
            return RUB;
        }
        if (c.indexOf('$') >= 0 || c.startsWith("долл") || "usd".equals(c)
                || c.startsWith("buck") || c.startsWith("dollar")) {
            return USD;
        }
        if (c.indexOf('€') >= 0 || c.startsWith("евро") || "eur".equals(c)
                || c.startsWith("euro")) {
            return EUR;
        }
        return "";
    }

    /** Parses a numeric string with space/comma/dot separators, {@code NaN} on garbage. */
    public static double parseNumber(String raw) {
        if (Strings.isBlank(raw)) {
            return Double.NaN;
        }
        String s = raw.replace(" ", "").replace("\u00A0", "").replace("\u202F", "");
        if (s.isEmpty()) {
            return Double.NaN;
        }
        int lastDot = s.lastIndexOf('.');
        int lastComma = s.lastIndexOf(',');
        try {
            if (lastDot >= 0 && lastComma >= 0) {
                // The right-most separator is the decimal one, the other one groups thousands.
                boolean commaDecimal = lastComma > lastDot;
                String grouping = commaDecimal ? "." : ",";
                s = s.replace(grouping, "");
                if (commaDecimal) {
                    s = s.replace(',', '.');
                }
            } else if (lastDot >= 0 || lastComma >= 0) {
                char sep = lastDot >= 0 ? '.' : ',';
                String digits = s.substring(s.lastIndexOf(sep) + 1);
                if (digits.length() == 3 && sep == '.') {
                    s = s.replace(".", "");
                } else {
                    s = s.replace(sep, '.');
                }
            }
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Formats an amount for user-facing text: {@code 1 234,56 ₽} (RU) / {@code $1,234.56}. */
    public static String format(double value, String currency, boolean ru) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "";
        }
        String code = currency == null ? "" : currency;
        String body;
        if (ru) {
            body = String.format(Locale.US, "%,.2f", value).replace(",", " ").replace(".", ",");
            if (RUB.equals(code)) {
                return body + " ₽";
            }
            if (USD.equals(code)) {
                return body + " $";
            }
            if (EUR.equals(code)) {
                return body + " €";
            }
            return body;
        }
        body = String.format(Locale.US, "%,.2f", value);
        if (USD.equals(code)) {
            return "$" + body;
        }
        if (EUR.equals(code)) {
            return "€" + body;
        }
        if (RUB.equals(code)) {
            return body + " RUB";
        }
        return body;
    }

    private static Money build(Matcher m, int start, int end, String source) {
        String prefix = m.group(1);
        String intPart = m.group(2);
        String separator = m.group(3);
        String fraction = m.group(4);
        String multiplier = m.group(5);
        String suffix = m.group(6);

        String digits = intPart.replace(" ", "").replace("\u00A0", "").replace("\u202F", "");
        boolean thousands = separator != null && ".".equals(separator)
                && fraction != null && fraction.length() == 3;
        String numeric = digits;
        if (fraction != null) {
            numeric = thousands ? digits + fraction : digits + "." + fraction;
        }
        double value;
        try {
            value = Double.parseDouble(numeric);
        } catch (NumberFormatException e) {
            return null;
        }
        double factor = multiplierFactor(multiplier);
        value *= factor;
        if (Double.isNaN(value) || Double.isInfinite(value) || value < 0 || value > 1e15) {
            return null;
        }
        String currency = currencyCode(prefix);
        if (currency.isEmpty()) {
            currency = currencyCode(suffix);
        }
        String raw = source.substring(start, end);
        return new Money(value, currency, start, end, raw);
    }

    private static double multiplierFactor(String multiplier) {
        if (Strings.isBlank(multiplier)) {
            return 1d;
        }
        String m = Strings.trimLower(multiplier).replace(".", "");
        if ("к".equals(m) || "k".equals(m) || "тыс".equals(m) || m.startsWith("тысяч")) {
            return 1000d;
        }
        if ("млн".equals(m) || "m".equals(m) || m.startsWith("миллион")) {
            return 1000000d;
        }
        if ("млрд".equals(m) || m.startsWith("миллиард")) {
            return 1000000000d;
        }
        return 1d;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
