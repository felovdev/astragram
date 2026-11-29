package com.astragram.core.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Manual-rate currency converter. Rates are expressed as "units of currency per 1 USD", which is
 * the form most public rate feeds expose. No network access is performed here.
 */
public final class CurrencyConverter {

    private static final Map<String, String> SYMBOLS = new LinkedHashMap<>();

    static {
        SYMBOLS.put("RUB", "\u20BD");
        SYMBOLS.put("USD", "$");
        SYMBOLS.put("EUR", "\u20AC");
        SYMBOLS.put("GBP", "\u00A3");
        SYMBOLS.put("CNY", "\u00A5");
        SYMBOLS.put("KZT", "\u20B8");
        SYMBOLS.put("UAH", "\u20B4");
    }

    private final Map<String, Double> rates = new LinkedHashMap<>();

    public CurrencyConverter() {
        rates.put("USD", 1.0);
    }

    public void setRate(String code, double perUsd) {
        String normalized = normalizeCode(code);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Currency code is empty");
        }
        if (!(perUsd > 0.0) || Double.isInfinite(perUsd) || Double.isNaN(perUsd)) {
            throw new IllegalArgumentException("Rate must be positive: " + perUsd);
        }
        rates.put(normalized, perUsd);
    }

    public double rate(String code) {
        String normalized = normalizeCode(code);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Currency code is empty");
        }
        if (rates.containsKey(normalized)) {
            return rates.get(normalized);
        }
        throw new IllegalArgumentException("No rate for " + normalized);
    }

    public boolean hasRate(String code) {
        return rates.containsKey(normalizeCode(code));
    }

    /** Converts through USD. Throws when either rate is unknown. */
    public double convert(double amount, String from, String to) {
        String source = normalizeCode(from);
        String target = normalizeCode(to);
        if (source.equals(target)) {
            return amount;
        }
        double sourceRate = rate(source);
        double targetRate = rate(target);
        double usd = amount / sourceRate;
        return usd * targetRate;
    }

    public String serializeRates() {
        Map<String, Object> root = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : rates.entrySet()) {
            root.put(entry.getKey(), entry.getValue());
        }
        return JsonLite.stringify(root);
    }

    /** Loads rates from JSON; malformed entries are skipped, USD always stays available. */
    public void loadRates(String json) {
        rates.clear();
        rates.put("USD", 1.0);
        if (json == null || json.trim().isEmpty()) {
            return;
        }
        try {
            Map<String, Object> root = JsonLite.parseObject(json);
            for (Map.Entry<String, Object> entry : root.entrySet()) {
                Object value = entry.getValue();
                if (!(value instanceof Number)) {
                    continue;
                }
                double rate = ((Number) value).doubleValue();
                if (rate > 0.0 && !Double.isInfinite(rate) && !Double.isNaN(rate)) {
                    rates.put(normalizeCode(entry.getKey()), rate);
                }
            }
        } catch (RuntimeException ignored) {
            // Keep the USD default.
        }
    }

    /**
     * Parses human amounts: {@code "1 234,56"}, {@code "1.5k"}, {@code "2 млн"}, {@code "$12.30"}.
     * Unparseable text yields {@code 0}.
     */
    public static double parseAmount(String text) {
        if (text == null) {
            return 0.0;
        }
        String value = text.trim();
        if (value.isEmpty()) {
            return 0.0;
        }
        value = value.replace('\u00A0', ' ').replace('\u202F', ' ').replace('\u2212', '-');
        value = value.replaceAll("(?i)(rub|rur|usd|eur|gbp|cny|kzt|uah|руб\\.?|дол\\.?|евро|тенге|грн\\.?)", "");
        value = value.replace(" ", "");
        java.util.regex.Matcher number = java.util.regex.Pattern
                .compile("[-+]?(?:[0-9][0-9.,]*|[.,][0-9]+)").matcher(value);
        if (!number.find()) {
            return 0.0;
        }
        String digits = number.group();
        String tail = value.substring(number.end()).toLowerCase(Locale.ROOT).trim();
        digits = trimSeparators(digits);
        if (digits.isEmpty()) {
            return 0.0;
        }
        boolean negative = digits.startsWith("-");
        if (negative || digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        double parsed;
        try {
            parsed = Double.parseDouble(normalizeSeparators(digits));
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
        if (Double.isNaN(parsed) || Double.isInfinite(parsed)) {
            return 0.0;
        }
        double multiplier = multiplier(tail);
        double result = parsed * multiplier;
        return negative ? -result : result;
    }

    /** Formats using a currency-appropriate style: {@code 1 234,56 ₽} or {@code $1,234.56}. */
    public static String format(double value, String currency) {
        String code = normalizeCode(currency);
        if (!(value == value) || Double.isInfinite(value)) {
            return "0";
        }
        boolean ruStyle = "RUB".equals(code) || "EUR".equals(code) || "KZT".equals(code)
                || "UAH".equals(code) || code.isEmpty();
        String number = formatNumber(value, ruStyle);
        String symbol = SYMBOLS.get(code);
        if (code.isEmpty()) {
            return number;
        }
        if (symbol == null) {
            return number + " " + code;
        }
        return ruStyle ? number + " " + symbol : symbol + number;
    }

    private static String formatNumber(double value, boolean ruStyle) {
        boolean negative = value < 0.0;
        double absolute = Math.abs(value);
        if (absolute > 1.0e15) {
            absolute = 1.0e15;
        }
        long cents = Math.round(absolute * 100.0);
        long whole = cents / 100L;
        int fraction = (int) (cents % 100L);
        String wholeText = group(Long.toString(whole), ruStyle ? ' ' : ',');
        String fractionText = fraction < 10 ? "0" + fraction : Integer.toString(fraction);
        return (negative ? "-" : "") + wholeText + (ruStyle ? ',' : '.') + fractionText;
    }

    private static String group(String digits, char separator) {
        StringBuilder out = new StringBuilder(digits.length() + digits.length() / 3);
        int mod = digits.length() % 3;
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (i - mod) % 3 == 0) {
                out.append(separator);
            }
            out.append(digits.charAt(i));
        }
        return out.toString();
    }

    private static double multiplier(String tail) {
        if (tail.isEmpty()) {
            return 1.0;
        }
        if (tail.startsWith("\u0442\u044b\u0441") || tail.startsWith("k")
                || tail.startsWith("\u043a")) {
            return 1_000.0;
        }
        if (tail.startsWith("\u043c\u043b\u0440\u0434") || tail.startsWith("b")
                || tail.startsWith("\u0431")) {
            return 1_000_000_000.0;
        }
        if (tail.startsWith("\u043c\u043b\u043d") || tail.startsWith("m")
                || tail.startsWith("\u043c")) {
            return 1_000_000.0;
        }
        return 1.0;
    }

    private static String trimSeparators(String value) {
        int end = value.length();
        while (end > 0) {
            char c = value.charAt(end - 1);
            if (c == '.' || c == ',' || c == ' ') {
                end--;
            } else {
                break;
            }
        }
        return value.substring(0, end);
    }

    private static String normalizeSeparators(String digits) {
        int lastDot = digits.lastIndexOf('.');
        int lastComma = digits.lastIndexOf(',');
        if (lastDot >= 0 && lastComma >= 0) {
            int decimal = Math.max(lastDot, lastComma);
            String before = digits.substring(0, decimal).replace(".", "").replace(",", "");
            String after = digits.substring(decimal + 1).replace(".", "").replace(",", "");
            return before + "." + after;
        }
        if (lastComma >= 0) {
            String before = digits.substring(0, lastComma).replace(",", "");
            String after = digits.substring(lastComma + 1).replace(",", "");
            return before + "." + after;
        }
        if (lastDot >= 0) {
            String before = digits.substring(0, lastDot).replace(".", "");
            String after = digits.substring(lastDot + 1).replace(".", "");
            return before + "." + after;
        }
        return digits;
    }

    private static String normalizeCode(String code) {
        if (code == null) {
            return "";
        }
        String value = code.trim().toUpperCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : SYMBOLS.entrySet()) {
            if (entry.getValue().equals(code == null ? null : code.trim())) {
                return entry.getKey();
            }
        }
        switch (value) {
            case "\u20BD":
                return "RUB";
            case "$":
                return "USD";
            case "\u20AC":
                return "EUR";
            case "\u00A3":
                return "GBP";
            case "\u00A5":
                return "CNY";
            case "\u20B8":
                return "KZT";
            case "\u20B4":
                return "UAH";
            case "RUR":
                return "RUB";
            case "РУБ":
                return "RUB";
            default:
                return value;
        }
    }
}
