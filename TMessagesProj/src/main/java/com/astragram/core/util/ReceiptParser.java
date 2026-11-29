package com.astragram.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Heuristic parser for Russian/English OCR receipt text. It is deliberately forgiving: OCR noise
 * produces a low-confidence partial receipt instead of an exception.
 */
public final class ReceiptParser {

    public static final class Item {
        public String name;
        public double qty;
        public double price;
        public double sum;

        public Item() {
            this.name = "";
            this.qty = 1.0;
        }

        public Item(String name, double qty, double price, double sum) {
            this.name = name == null ? "" : name;
            this.qty = qty;
            this.price = price;
            this.sum = sum;
        }

        @Override
        public String toString() {
            return name + " " + qty + " x " + price + " = " + sum;
        }
    }

    public static final class Receipt {
        public double total;
        public String currency;
        public String date;
        public String fiscalNumber;
        public List<Item> items;
        public float confidence;

        public Receipt() {
            this.currency = "";
            this.date = "";
            this.fiscalNumber = "";
            this.items = new ArrayList<>();
        }

        public double itemsSum() {
            double sum = 0.0;
            for (Item item : items) {
                sum += item.sum;
            }
            return round2(sum);
        }

        @Override
        public String toString() {
            return "Receipt{total=" + total + " " + currency + ", items=" + items.size()
                    + ", confidence=" + confidence + '}';
        }
    }

    private static final Pattern DATE = Pattern.compile(
            "\\b(\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern FISCAL = Pattern.compile(
            "(?iu)(?:\\u0444\\u043d|fn|fiscal(?:\\s*number)?|\\u0444\\u043f\\u0434|fpd|\\u0444\\u0434|fd|"
                    + "\\u0438\\u043d\\u043d|inn|rnm|rrn|n\\u00ba|no|\\u2116)\\s*[:#.]?\\s*"
                    + "([0-9A-Za-z-]{4,})");
    private static final Pattern TOTAL = Pattern.compile(
            "(?iu)(\\u043a\\s*\\u043e\\u043f\\u043b\\u0430\\u0442\\u0435|\\u0438\\u0442\\u043e\\u0433\\u043e|"
                    + "\\u0438\\u0442\\u043e\\u0433|\\u0432\\u0441\\u0435\\u0433\\u043e|"
                    + "grand\\s*total|total|\\bsum\\b|\\bamount\\b|amount\\s*due|balance\\s*due|\\u0441\\u0443\\u043c\\u043c\\u0430)");
    private static final Pattern NOT_TOTAL = Pattern.compile(
            "(?iu)(\\u043f\\u043e\\u0434\\u044b\\u0442\\u043e\\u0433|subtotal|\\u043d\\u0434\\u0441|vat|"
                    + "\\u0441\\u043a\\u0438\\u0434\\u043a|discount|\\u043a\\u043e\\u043b\\u0438\\u0447\\u0435\\u0441\\u0442\\u0432\\u043e|qty|"
                    + "\\u0441\\u0434\\u0430\\u0447\\u0430|change|\\u043d\\u0430\\u043b\\u0438\\u0447\\u043d|cash|\\u043a\\u0430\\u0440\\u0442|card|"
                    + "\\u0431\\u043e\\u043d\\u0443\\u0441|bonus|\\u0442\\u0435\\u043b\\u0435\\u0444\\u043e\\u043d|phone|\\u0438\\u043d\\u043d|\\u0444\\u043d|\\u0444\\u0434|\\u0444\\u043f\\u0434|\\u0440\\u043d\\u043c|rnm|rrn|fiscal)");
    private static final Pattern SKIP_LINE = Pattern.compile(
            "(?iu)(\\u0441\\u043f\\u0430\\u0441\\u0438\\u0431|thank|\\u0447\\u0435\\u043a|receipt|"
                    + "\\u043a\\u0430\\u0441\\u0441\\u0438\\u0440|\\u043a\\u0430\\u0441\\u0441\\u0430|cashier|"
                    + "\\u043f\\u0440\\u043e\\u0434\\u0430\\u0432\\u0435\\u0446|seller|"
                    + "\\u043e\\u043f\\u0435\\u0440\\u0430\\u0442\\u043e\\u0440|operator|"
                    + "\\u043d\\u0430\\u043b\\u043e\\u0433|tax|\\u043d\\u0434\\u0441|vat|"
                    + "\\u0441\\u043a\\u0438\\u0434\\u043a|discount|\\u0431\\u043e\\u043d\\u0443\\u0441|bonus|"
                    + "\\u0441\\u0434\\u0430\\u0447\\u0430|change|\\u0438\\u0442\\u043e\\u0433|total|"
                    + "\\u043f\\u043e\\u0434\\u044b\\u0442\\u043e\\u0433|subtotal)");
    private static final Pattern QTY_X_PRICE = Pattern.compile(
            "^(.+?)\\s+(\\d+(?:[.,]\\d+)?)\\s*(?:\\u0448\\u0442\\.?|pcs?\\.?|x|\\u0445|\\u00d7|\\*)\\s*"
                    + "(\\d+(?:[.,]\\d+)?)(?:\\s*(?:=|\\u2014|\\u2013|-|:)?\\s*(\\d+(?:[.,]\\d+)?))?\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern AMOUNT = Pattern.compile("\\d[\\d\\s\\u00A0.,]*\\d|\\d");

    private ReceiptParser() {
    }

    /** Parses OCR text. Never throws; returns an empty low-confidence receipt for garbage. */
    public static Receipt parse(String ocrText, String defaultCurrency) {
        Receipt receipt = new Receipt();
        receipt.currency = normalizeCurrency(defaultCurrency);
        if (ocrText == null || ocrText.trim().isEmpty()) {
            return receipt;
        }
        try {
            return parseInternal(ocrText, defaultCurrency);
        } catch (RuntimeException ignored) {
            Receipt fallback = new Receipt();
            fallback.currency = normalizeCurrency(defaultCurrency);
            return fallback;
        }
    }

    private static Receipt parseInternal(String ocrText, String defaultCurrency) {
        Receipt receipt = new Receipt();
        String text = ocrText.replace("\r\n", "\n").replace('\r', '\n')
                .replace('\u00A0', ' ').replace('\u202F', ' ');
        receipt.currency = detectCurrency(text, defaultCurrency);
        receipt.date = detectDate(text);
        receipt.fiscalNumber = detectFiscal(text);

        String[] rawLines = text.split("\n");
        double bestTotal = 0.0;
        int bestPriority = -1;
        List<Item> items = new ArrayList<>();

        for (String raw : rawLines) {
            String line = Strings.normalizeSpace(raw);
            if (line.isEmpty()) {
                continue;
            }
            String masked = maskSpecial(line);

            boolean totalLine = TOTAL.matcher(line).find() && !NOT_TOTAL.matcher(line).find();
            if (totalLine) {
                List<Double> amounts = amounts(masked);
                if (!amounts.isEmpty()) {
                    double candidate = amounts.get(amounts.size() - 1);
                    int priority = totalPriority(line);
                    if (priority > bestPriority || (priority == bestPriority && candidate > bestTotal)) {
                        bestPriority = priority;
                        bestTotal = candidate;
                    }
                }
                continue;
            }
            if (SKIP_LINE.matcher(line).find() || NOT_TOTAL.matcher(line).find()) {
                continue;
            }
            Item item = parseItem(line);
            if (item != null && items.size() < 200) {
                items.add(item);
            }
        }

        receipt.items = items;
        double itemsSum = receipt.itemsSum();
        if (bestTotal > 0.0) {
            receipt.total = round2(bestTotal);
        } else if (itemsSum > 0.0) {
            receipt.total = itemsSum;
        }
        receipt.confidence = confidence(text, receipt, itemsSum);
        return receipt;
    }

    private static Item parseItem(String line) {
        String normalized = DATE.matcher(Strings.normalizeSpace(line)).replaceAll(" ").trim();
        normalized = Strings.normalizeSpace(normalized);
        if (normalized.isEmpty()) {
            return null;
        }
        Matcher quantity = QTY_X_PRICE.matcher(normalized);
        if (quantity.matches()) {
            String name = cleanName(quantity.group(1));
            double qty = CurrencyConverter.parseAmount(quantity.group(2));
            double price = CurrencyConverter.parseAmount(quantity.group(3));
            double sum = quantity.group(4) == null
                    ? round2(qty * price)
                    : CurrencyConverter.parseAmount(quantity.group(4));
            if (qty <= 0.0 || price < 0.0 || sum < 0.0) {
                return null;
            }
            if (name.isEmpty()) {
                name = "\u0422\u043e\u0432\u0430\u0440";
            }
            return new Item(name, qty, round2(price), round2(sum));
        }

        if (!containsLetter(normalized)) {
            return null;
        }
        Matcher amount = AMOUNT.matcher(normalized);
        int lastStart = -1;
        int lastEnd = -1;
        String lastToken = null;
        double lastValue = 0.0;
        int count = 0;
        while (amount.find()) {
            String token = trim(amount.group());
            if (token.isEmpty()) {
                continue;
            }
            double value = CurrencyConverter.parseAmount(token);
            lastStart = amount.start();
            lastEnd = amount.end();
            lastToken = token;
            lastValue = value;
            count++;
        }
        if (count == 0 || lastToken == null || lastValue <= 0.0) {
            return null;
        }
        // Avoid treating a long number (fiscal/phone/date remnant) as a price.
        if (lastToken.replaceAll("[^0-9]", "").length() > 9) {
            return null;
        }
        String name = cleanName(normalized.substring(0, lastStart).trim());
        if (name.isEmpty()) {
            return null;
        }
        if (name.length() > 120) {
            name = name.substring(0, 120).trim();
        }
        return new Item(name, 1.0, round2(lastValue), round2(lastValue));
    }

    private static int totalPriority(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("\u043a \u043e\u043f\u043b\u0430\u0442\u0435") || lower.contains("\u043a\u043e\u043f\u043b\u0430\u0442\u0435")) {
            return 5;
        }
        if (lower.contains("\u0438\u0442\u043e\u0433\u043e") || lower.contains("total")) {
            return 4;
        }
        if (lower.contains("\u0432\u0441\u0435\u0433\u043e")) {
            return 3;
        }
        if (lower.contains("\u0441\u0443\u043c\u043c\u0430")) {
            return 2;
        }
        return 1;
    }

    private static float confidence(String text, Receipt receipt, double itemsSum) {
        float score = 0.05f;
        if (!text.trim().isEmpty()) {
            score += 0.05f;
        }
        if (receipt.total > 0.0) {
            score += 0.3f;
        }
        if (!receipt.items.isEmpty()) {
            score += 0.2f;
        }
        if (receipt.total > 0.0 && !receipt.items.isEmpty()) {
            double tolerance = Math.max(0.05, receipt.total * 0.02);
            if (Math.abs(itemsSum - receipt.total) <= tolerance) {
                score += 0.2f;
            }
        }
        if (!receipt.date.isEmpty()) {
            score += 0.1f;
        }
        if (!receipt.fiscalNumber.isEmpty()) {
            score += 0.1f;
        }
        if (!receipt.currency.isEmpty()) {
            score += 0.05f;
        }
        return Math.max(0.0f, Math.min(0.99f, score));
    }

    private static String detectCurrency(String text, String defaultCurrency) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.indexOf('\u20BD') >= 0 || lower.contains("\u0440\u0443\u0431")
                || lower.contains("rub") || lower.contains("rur")) {
            return "RUB";
        }
        if (lower.indexOf('$') >= 0 || lower.contains("usd") || lower.contains("\u0434\u043e\u043b")) {
            return "USD";
        }
        if (lower.indexOf('\u20AC') >= 0 || lower.contains("eur") || lower.contains("\u0435\u0432\u0440\u043e")) {
            return "EUR";
        }
        if (lower.indexOf('\u20B8') >= 0 || lower.contains("kzt") || lower.contains("\u0442\u0435\u043d\u0433\u0435")) {
            return "KZT";
        }
        if (lower.indexOf('\u20B4') >= 0 || lower.contains("uah") || lower.contains("\u0433\u0440\u043d")) {
            return "UAH";
        }
        if (lower.indexOf('\u00A3') >= 0 || lower.contains("gbp")) {
            return "GBP";
        }
        return normalizeCurrency(defaultCurrency);
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null) {
            return "";
        }
        String value = currency.trim().toUpperCase(Locale.ROOT);
        if ("\u20BD".equals(value) || "\u0420\u0423\u0411".equals(value) || "RUR".equals(value)) {
            return "RUB";
        }
        if ("$".equals(value)) {
            return "USD";
        }
        if ("\u20AC".equals(value)) {
            return "EUR";
        }
        return value;
    }

    private static String detectDate(String text) {
        Matcher matcher = DATE.matcher(text);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String detectFiscal(String text) {
        Matcher matcher = FISCAL.matcher(text);
        String best = "";
        int bestPriority = -1;
        while (matcher.find()) {
            String value = matcher.group(1).trim();
            if (value.length() < 4) {
                continue;
            }
            String lower = matcher.group().toLowerCase(Locale.ROOT);
            int priority = lower.startsWith("\u0444\u043d") || lower.startsWith("fn") ? 3
                    : lower.startsWith("\u0444\u043f\u0434") || lower.startsWith("fpd") ? 2 : 1;
            if (priority > bestPriority) {
                bestPriority = priority;
                best = value;
            }
        }
        return best;
    }

    private static String maskSpecial(String line) {
        String masked = DATE.matcher(line).replaceAll(" ");
        masked = FISCAL.matcher(masked).replaceAll(" ");
        return masked;
    }

    private static List<Double> amounts(String line) {
        List<Double> result = new ArrayList<>();
        Matcher matcher = AMOUNT.matcher(line);
        while (matcher.find()) {
            String token = trim(matcher.group());
            if (token.isEmpty()) {
                continue;
            }
            double value = CurrencyConverter.parseAmount(token);
            if (value > 0.0 && !Double.isNaN(value) && !Double.isInfinite(value)) {
                result.add(value);
            }
        }
        return result;
    }

    private static String cleanName(String name) {
        String value = name == null ? "" : name.trim();
        value = value.replaceAll("^\\d{1,3}[.)]\\s*", "");
        value = value.replaceAll("^[\\s\\-*•·]+", "");
        value = value.replaceAll("[\\s:;=]+$", "");
        return value.trim();
    }

    private static boolean containsLetter(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String trim(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && (value.charAt(start) == ' ' || value.charAt(start) == '\u00A0'
                || value.charAt(start) == '.' || value.charAt(start) == ',')) {
            start++;
        }
        while (end > start && (value.charAt(end - 1) == ' ' || value.charAt(end - 1) == '\u00A0'
                || value.charAt(end - 1) == '.' || value.charAt(end - 1) == ',')) {
            end--;
        }
        return value.substring(start, end);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
