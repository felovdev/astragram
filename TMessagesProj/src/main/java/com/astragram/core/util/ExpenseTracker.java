package com.astragram.core.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts expenses from chat messages by amount and Russian/English category keywords. Totals are
 * per calendar month in the device timezone, matching how users see dates in chats.
 */
public final class ExpenseTracker {

    public static final class Entry {
        public long id;
        public long timestamp;
        public double amount;
        public String currency;
        public String category;
        public String note;
        public String chatTitle;

        public Entry() {
            this.currency = "RUB";
            this.category = "other";
            this.note = "";
            this.chatTitle = "";
        }

        public Entry(long id, long timestamp, double amount, String currency, String category,
                     String note, String chatTitle) {
            this.id = id;
            this.timestamp = timestamp;
            this.amount = amount;
            this.currency = currency == null ? "" : currency;
            this.category = category == null ? "other" : category;
            this.note = note == null ? "" : note;
            this.chatTitle = chatTitle == null ? "" : chatTitle;
        }

        @Override
        public String toString() {
            return amount + " " + currency + " [" + category + "] " + note;
        }
    }

    private static final Pattern DATE = Pattern.compile(
            "\\b\\d{1,2}[./-]\\d{1,2}[./-]\\d{2,4}\\b|\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final Pattern TIME = Pattern.compile("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b");
    private static final Pattern AMOUNT = Pattern.compile(
            "(?iu)(\\d[\\d\\s\\u00A0.,]*(?:k|\\u043a|m|\\u043c|b|\\u0431|"
                    + "\\u0442\\u044b\\u0441\\.?|\\u043c\\u043b\\u043d\\.?|\\u043c\\u043b\\u0440\\u0434\\.?)?)");

    private static final Map<String, String[]> CATEGORY_KEYWORDS = new LinkedHashMap<>();

    static {
        CATEGORY_KEYWORDS.put("transport", new String[]{
                "\u0442\u0430\u043a\u0441\u0438", "taxi", "uber", "\u043c\u0435\u0442\u0440\u043e", "metro",
                "\u0430\u0432\u0442\u043e\u0431\u0443\u0441", "bus", "\u0442\u0440\u0430\u043c\u0432\u0430\u0439",
                "\u0442\u0440\u043e\u043b\u043b\u0435\u0439\u0431\u0443\u0441", "\u0431\u0435\u043d\u0437\u0438\u043d",
                "\u0437\u0430\u043f\u0440\u0430\u0432", "fuel", "gas", "\u043a\u0430\u0440\u0448\u0435\u0440\u0438\u043d\u0433",
                "carsharing", "\u043f\u043e\u0435\u0437\u0434", "train", "\u0430\u0432\u0438\u0430", "flight",
                "\u043f\u0440\u043e\u0435\u0437\u0434", "\u0431\u0438\u043b\u0435\u0442 \u043d\u0430"
        });
        CATEGORY_KEYWORDS.put("food", new String[]{
                "\u0435\u0434\u0430", "\u0435\u0434\u0443", "\u043f\u0440\u043e\u0434\u0443\u043a\u0442",
                "\u043e\u0431\u0435\u0434", "\u0443\u0436\u0438\u043d", "\u0437\u0430\u0432\u0442\u0440\u0430\u043a",
                "\u043a\u0430\u0444\u0435", "\u0440\u0435\u0441\u0442\u043e\u0440\u0430\u043d", "\u043a\u043e\u0444\u0435",
                "\u043f\u0438\u0446\u0446", "food", "lunch", "dinner", "breakfast", "cafe",
                "restaurant", "coffee", "pizza", "groceries", "grocery"
        });
        CATEGORY_KEYWORDS.put("bills", new String[]{
                "\u0436\u043a\u0445", "\u043a\u0432\u0430\u0440\u0442\u043f\u043b\u0430\u0442", "\u0430\u0440\u0435\u043d\u0434\u0430",
                "rent", "\u0438\u043d\u0442\u0435\u0440\u043d\u0435\u0442", "internet", "\u0441\u0432\u044f\u0437\u044c",
                "\u0442\u0435\u043b\u0435\u0444\u043e\u043d", "\u043c\u043e\u0431\u0438\u043b\u044c\u043d",
                "\u043a\u043e\u043c\u043c\u0443\u043d\u0430\u043b", "\u044d\u043b\u0435\u043a\u0442\u0440\u0438\u0447\u0435\u0441\u0442\u0432",
                "\u0432\u043e\u0434\u0430", "\u0433\u0430\u0437", "\u0448\u0442\u0440\u0430\u0444", "utility",
                "bill", "phone", "electricity"
        });
        CATEGORY_KEYWORDS.put("health", new String[]{
                "\u0430\u043f\u0442\u0435\u043a", "\u0432\u0440\u0430\u0447", "\u043c\u0435\u0434\u0438\u0446",
                "\u043b\u0435\u043a\u0430\u0440\u0441\u0442\u0432", "\u0431\u043e\u043b\u044c\u043d\u0438\u0446",
                "\u0441\u0442\u043e\u043c\u0430\u0442\u043e\u043b\u043e\u0433", "\u0430\u043d\u0430\u043b\u0438\u0437",
                "pharmacy", "doctor", "medicine", "hospital", "dentist"
        });
        CATEGORY_KEYWORDS.put("entertainment", new String[]{
                "\u043a\u0438\u043d\u043e", "\u0444\u0438\u043b\u044c\u043c", "\u0438\u0433\u0440",
                "\u043a\u043e\u043d\u0446\u0435\u0440\u0442", "\u043f\u043e\u0434\u043f\u0438\u0441\u043a",
                "netflix", "spotify", "youtube", "\u0442\u0435\u0430\u0442\u0440", "\u043c\u0443\u0437\u0435\u0439",
                "movie", "game", "concert", "subscription"
        });
        CATEGORY_KEYWORDS.put("education", new String[]{
                "\u043a\u0443\u0440\u0441", "\u043a\u043d\u0438\u0433", "\u043e\u0431\u0443\u0447\u0435\u043d",
                "\u0448\u043a\u043e\u043b\u0430", "\u0443\u043d\u0438\u0432\u0435\u0440", "course", "book",
                "school", "education", "university"
        });
        CATEGORY_KEYWORDS.put("travel", new String[]{
                "\u043e\u0442\u0435\u043b\u044c", "\u0433\u043e\u0441\u0442\u0438\u043d\u0438\u0446", "\u0442\u0443\u0440",
                "\u043f\u043e\u0435\u0437\u0434\u043a", "\u0432\u0438\u0437\u0430", "hotel", "trip", "travel", "visa"
        });
        CATEGORY_KEYWORDS.put("shopping", new String[]{
                "\u043a\u0443\u043f\u0438\u043b", "\u043f\u043e\u043a\u0443\u043f\u043a", "\u043e\u0434\u0435\u0436\u0434",
                "\u043e\u0431\u0443\u0432\u044c", "\u043c\u0430\u0433\u0430\u0437\u0438\u043d", "\u043c\u0430\u0440\u043a\u0435\u0442\u043f\u043b\u0435\u0439\u0441",
                "ozon", "ozone", "wildberries", "amazon", "clothes", "shoes", "store", "shopping", "bought"
        });
    }

    private static final String[] INCOME_KEYWORDS = {
            "\u0437\u0430\u0440\u043f\u043b\u0430\u0442", "salary", "income", "\u0434\u043e\u0445\u043e\u0434",
            "\u043f\u043e\u043b\u0443\u0447\u0438\u043b", "\u043f\u043e\u043b\u0443\u0447\u0438\u043b\u0430",
            "\u0432\u043e\u0437\u0432\u0440\u0430\u0442", "refund", "\u043f\u0435\u0440\u0435\u0432\u043e\u0434 \u043e\u0442"
    };

    private static final String[] EXPENSE_HINTS = {
            "\u043f\u043e\u0442\u0440\u0430\u0442\u0438\u043b", "\u043f\u043e\u0442\u0440\u0430\u0447\u0435\u043d\u043e",
            "\u043a\u0443\u043f\u0438\u043b", "\u043e\u043f\u043b\u0430\u0442\u0438\u043b", "spent", "paid", "bought"
    };

    private final List<Entry> entries = new ArrayList<>();
    private long nextId = 1L;

    public void addFromMessage(String text, long nowMillis, String chatTitle) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String normalized = Strings.normalizeSpace(text.replace('\u00A0', ' ').replace('\u202F', ' '));
        String lower = normalized.toLowerCase(Locale.ROOT);
        String category = detectCategory(lower);
        if (category == null) {
            if (containsAny(lower, INCOME_KEYWORDS) || !containsAny(lower, EXPENSE_HINTS)) {
                return;
            }
            category = "other";
        } else if (containsAny(lower, INCOME_KEYWORDS) && category.equals("other")) {
            return;
        }
        double amount = detectAmount(normalized);
        if (!(amount > 0.0) || Double.isNaN(amount) || Double.isInfinite(amount)) {
            return;
        }
        Entry entry = new Entry(nextId++, nowMillis, round2(amount), detectCurrency(lower), category,
                Strings.truncate(normalized, 200), chatTitle == null ? "" : chatTitle);
        entries.add(entry);
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }

    /** Sum for a category (blank = all) in a calendar month; {@code year <= 0} means all time. */
    public double total(String category, int year, int month) {
        String needle = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        double sum = 0.0;
        for (Entry entry : entries) {
            if (!needle.isEmpty() && !needle.equals(entry.category)) {
                continue;
            }
            if (!inPeriod(entry.timestamp, year, month)) {
                continue;
            }
            sum += entry.amount;
        }
        return round2(sum);
    }

    /** Category totals for a calendar month, sorted by category id. */
    public Map<String, Double> byCategory(int year, int month) {
        Map<String, Double> result = new TreeMap<>();
        for (Entry entry : entries) {
            if (!inPeriod(entry.timestamp, year, month)) {
                continue;
            }
            String category = entry.category == null ? "other" : entry.category;
            Double current = result.get(category);
            result.put(category, (current == null ? 0.0 : current) + entry.amount);
        }
        Map<String, Double> rounded = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : result.entrySet()) {
            rounded.put(entry.getKey(), round2(entry.getValue()));
        }
        return rounded;
    }

    public String serialize() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        root.put("nextId", nextId);
        List<Object> array = new ArrayList<>();
        for (Entry entry : entries) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", entry.id);
            item.put("timestamp", entry.timestamp);
            item.put("amount", entry.amount);
            item.put("currency", entry.currency);
            item.put("category", entry.category);
            item.put("note", entry.note);
            item.put("chatTitle", entry.chatTitle);
            array.add(item);
        }
        root.put("entries", array);
        return JsonLite.stringify(root);
    }

    public static ExpenseTracker deserialize(String json) {
        ExpenseTracker tracker = new ExpenseTracker();
        if (json == null || json.trim().isEmpty()) {
            return tracker;
        }
        try {
            Map<String, Object> root = JsonLite.parseObject(json);
            for (Object raw : JsonLite.optArray(root, "entries")) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> item = (Map<String, Object>) raw;
                Entry entry = new Entry();
                entry.id = JsonLite.optLong(item, "id", 0L);
                entry.timestamp = JsonLite.optLong(item, "timestamp", 0L);
                entry.amount = JsonLite.optDouble(item, "amount", 0.0);
                entry.currency = JsonLite.optString(item, "currency", "");
                entry.category = JsonLite.optString(item, "category", "other");
                entry.note = JsonLite.optString(item, "note", "");
                entry.chatTitle = JsonLite.optString(item, "chatTitle", "");
                if (entry.id <= 0L) {
                    entry.id = tracker.nextId;
                }
                tracker.nextId = Math.max(tracker.nextId, entry.id + 1L);
                tracker.entries.add(entry);
            }
            long storedNext = JsonLite.optLong(root, "nextId", 0L);
            if (storedNext > tracker.nextId) {
                tracker.nextId = storedNext;
            }
        } catch (RuntimeException ignored) {
            return new ExpenseTracker();
        }
        return tracker;
    }

    private static boolean inPeriod(long timestamp, int year, int month) {
        if (year <= 0) {
            return true;
        }
        ZonedDateTime time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault());
        return time.getYear() == year && (month <= 0 || time.getMonthValue() == month);
    }

    private static String detectCategory(String lower) {
        for (Map.Entry<String, String[]> entry : CATEGORY_KEYWORDS.entrySet()) {
            if (containsAny(lower, entry.getValue())) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static boolean containsAny(String haystack, String[] needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static double detectAmount(String text) {
        String masked = DATE.matcher(text).replaceAll(" ");
        masked = TIME.matcher(masked).replaceAll(" ");
        Matcher matcher = AMOUNT.matcher(masked);
        List<Double> values = new ArrayList<>();
        while (matcher.find()) {
            String token = matcher.group(1).trim();
            if (token.isEmpty()) {
                continue;
            }
            String digitsOnly = token.replaceAll("[^0-9]", "");
            if (digitsOnly.length() > 9) {
                continue;
            }
            double value = CurrencyConverter.parseAmount(token);
            if (value > 0.0 && !Double.isNaN(value) && !Double.isInfinite(value)) {
                values.add(value);
            }
        }
        if (values.isEmpty()) {
            return 0.0;
        }
        double best = 0.0;
        boolean hasNonYear = false;
        for (Double value : values) {
            if (!(value >= 1900.0 && value <= 2100.0)) {
                hasNonYear = true;
            }
        }
        for (Double value : values) {
            if (hasNonYear && value >= 1900.0 && value <= 2100.0 && value == Math.rint(value)) {
                continue;
            }
            if (value > best) {
                best = value;
            }
        }
        return best;
    }

    private static String detectCurrency(String lower) {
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
        return "RUB";
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
