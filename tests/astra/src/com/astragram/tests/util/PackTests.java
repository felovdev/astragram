package com.astragram.tests.util;

import com.astragram.core.util.CurrencyConverter;
import com.astragram.core.util.ExpenseTracker;
import com.astragram.core.util.ExpressionEvaluator;
import com.astragram.core.util.MarkdownLite;
import com.astragram.core.util.NoteStore;
import com.astragram.core.util.NoteStore.Note;
import com.astragram.core.util.OcrLayout;
import com.astragram.core.util.ParcelTracker;
import com.astragram.core.util.ReceiptParser;
import com.astragram.core.util.ZipSafety;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Standalone test pack for {@code com.astragram.core.util}. No JUnit, no Android, Java 8 only.
 *
 * <p>Run: {@code java -cp <classes> com.astragram.tests.util.PackTests}. Exit code 0 means every
 * check passed.</p>
 */
public final class PackTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        System.out.println("== astraGram util pack tests ==");
        try {
            markdownTests();
            noteTests();
            receiptTests();
            currencyTests();
            parcelTests();
            expenseTests();
            expressionTests();
            zipTests();
            ocrTests();
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL: unexpected exception: " + t);
            t.printStackTrace(System.out);
        }
        System.out.println("-----------------------------------");
        System.out.println("PASS=" + passed + " FAIL=" + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ helpers

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        check(ok, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void eq(long expected, long actual, String message) {
        check(expected == actual, message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void near(double expected, double actual, double epsilon, String message) {
        check(Math.abs(expected - actual) <= epsilon,
                message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void throwsIAE(String message, Runnable action) {
        try {
            action.run();
            failed++;
            System.out.println("FAIL: " + message + " (no exception)");
        } catch (IllegalArgumentException expected) {
            passed++;
        } catch (RuntimeException e) {
            failed++;
            System.out.println("FAIL: " + message + " (wrong exception " + e + ")");
        }
    }

    private static boolean hasCode(List<ZipSafety.Finding> findings, String code) {
        for (ZipSafety.Finding finding : findings) {
            if (code.equals(finding.code)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSpan(List<MarkdownLite.Span> spans, MarkdownLite.Type type) {
        for (MarkdownLite.Span span : spans) {
            if (span.type == type) {
                return true;
            }
        }
        return false;
    }

    private static MarkdownLite.Span firstSpan(List<MarkdownLite.Span> spans, MarkdownLite.Type type) {
        for (MarkdownLite.Span span : spans) {
            if (span.type == type) {
                return span;
            }
        }
        return null;
    }

    private static Set<String> set(String... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    // ------------------------------------------------------------------ markdown

    private static void markdownTests() {
        System.out.println("[markdown]");
        List<MarkdownLite.Span> bold = MarkdownLite.parse("**bold**");
        MarkdownLite.Span boldSpan = firstSpan(bold, MarkdownLite.Type.BOLD);
        check(boldSpan != null, "bold span parsed");
        eq(2, boldSpan.start, "bold span start");
        eq(6, boldSpan.end, "bold span end");

        MarkdownLite.Span code = firstSpan(MarkdownLite.parse("`code`"), MarkdownLite.Type.CODE);
        check(code != null, "code span parsed");
        eq(1, code.start, "code start");
        eq(5, code.end, "code end");

        MarkdownLite.Span link = firstSpan(MarkdownLite.parse("[text](https://x.y)"),
                MarkdownLite.Type.LINK);
        check(link != null, "link span parsed");
        eq(1, link.start, "link start");
        eq(5, link.end, "link end");
        eq("https://x.y", link.url, "link url");

        MarkdownLite.Span heading = firstSpan(MarkdownLite.parse("## Title"), MarkdownLite.Type.HEADING);
        check(heading != null, "heading parsed");
        eq(3, heading.start, "heading content start");
        eq(8, heading.end, "heading content end");
        eq(2, heading.level, "heading level");

        check(hasSpan(MarkdownLite.parse("> quote"), MarkdownLite.Type.QUOTE), "quote parsed");
        check(hasSpan(MarkdownLite.parse("- item"), MarkdownLite.Type.LIST_ITEM), "list item parsed");
        MarkdownLite.Span checked = firstSpan(MarkdownLite.parse("- [x] done"),
                MarkdownLite.Type.CHECK_ITEM);
        check(checked != null, "checked item parsed");
        eq(1, checked.level, "checked flag");
        MarkdownLite.Span unchecked = firstSpan(MarkdownLite.parse("- [ ] todo"),
                MarkdownLite.Type.CHECK_ITEM);
        check(unchecked != null, "unchecked item parsed");
        eq(0, unchecked.level, "unchecked flag");
        check(hasSpan(MarkdownLite.parse("~~gone~~"), MarkdownLite.Type.STRIKE), "strike parsed");
        check(hasSpan(MarkdownLite.parse("_italic_"), MarkdownLite.Type.ITALIC), "italic parsed");

        eq("<strong>bold</strong>", MarkdownLite.toHtml("**bold**"), "bold html");
        eq("<em>it</em>", MarkdownLite.toHtml("*it*"), "italic html");
        eq("<del>gone</del>", MarkdownLite.toHtml("~~gone~~"), "strike html");
        eq("<code>&lt;x&gt;</code>", MarkdownLite.toHtml("`<x>`"), "code html escaping");
        check(MarkdownLite.toHtml("[a](https://e.com/?a=1&b=2)")
                        .contains("<a href=\"https://e.com/?a=1&amp;b=2\">a</a>"),
                "link html with escaped query");
        check(MarkdownLite.toHtml("# Hi").contains("<h1>Hi</h1>"), "heading html");
        check(MarkdownLite.toHtml("> hi").contains("<blockquote>hi</blockquote>"), "quote html");
        check(MarkdownLite.toHtml("- a\n- b").contains("<ul>"), "unordered list html");
        check(MarkdownLite.toHtml("- a\n- b").contains("<li>a</li>"), "list item html");
        check(MarkdownLite.toHtml("1. a\n2. b").contains("<ol>"), "ordered list html");
        check(MarkdownLite.toHtml("1. a\n2. b").contains("</ol>"), "ordered list closes");
        check(MarkdownLite.toHtml("- [x] done").contains("type=\"checkbox\" disabled checked"),
                "checkbox html");
        check(MarkdownLite.toHtml("```\n<b>\n```").contains("<pre><code>&lt;b&gt;</code></pre>"),
                "code block html");
        String hostile = "<script>alert(1)</script>";
        check(!MarkdownLite.toHtml(hostile).contains("<script>"), "script tag escaped");
        check(MarkdownLite.toHtml(hostile).contains("&lt;script&gt;"), "script escaped content");

        eq("bold and code link",
                MarkdownLite.toPlainText("**bold** and `code` [link](u)"), "plain text stripping");
        eq(2, MarkdownLite.wordCount("Hello **world**"), "word count");
        eq(3, MarkdownLite.wordCount("- one\n- two\n- three"), "word count list");
        eq(0, MarkdownLite.wordCount(null), "word count null");
        eq(0, MarkdownLite.wordCount(""), "word count empty");
        eq(0, MarkdownLite.parse("").size(), "empty parse");
        eq("", MarkdownLite.toHtml(null), "null html");
        eq("", MarkdownLite.toPlainText(null), "null plain");
        check(!hasSpan(MarkdownLite.parse("**unclosed"), MarkdownLite.Type.BOLD),
                "unclosed markup not bold");
        eq(1, MarkdownLite.parse("plain text").size(), "plain text span");
        eq(MarkdownLite.Type.TEXT, MarkdownLite.parse("plain text").get(0).type,
                "plain text span type");
        eq(0, MarkdownLite.parse("plain text").get(0).start, "plain text span start");
        eq(10, MarkdownLite.parse("plain text").get(0).end, "plain text span end");
        check(MarkdownLite.toHtml("**a `b`**").contains("<strong>a <code>b</code></strong>"),
                "nested inline rendering");
    }

    // ------------------------------------------------------------------ notes

    private static void noteTests() {
        System.out.println("[notes]");
        NoteStore store = new NoteStore();
        Note milk = new Note("Milk", "buy milk and bread", set("Home"), 1000);
        milk.chatId = 10;
        milk.messageId = 20;
        long milkId = store.add(milk);
        eq(1L, milkId, "first note id");
        eq(milk, store.get(milkId), "get note");

        Note work = new Note("Work", "quarterly report", set("work"), 2000);
        work.pinned = true;
        long workId = store.add(work);
        eq(2L, workId, "second note id");
        eq(2, store.size(), "store size");

        eq(1, store.search("milk", null).size(), "search by word");
        eq(1, store.search("REPORT", null).size(), "search case-insensitive");
        eq(1, store.search(null, "HOME").size(), "search by tag case-insensitive");
        eq(0, store.search("missing", null).size(), "search miss");
        eq(2, store.search(null, null).size(), "blank search returns all");
        eq(workId, store.search(null, null).get(0).id, "pinned note first");
        eq(2, store.allTags().size(), "all tags");
        eq(1, store.byTag("home").size(), "byTag");

        eq(1, store.backlinksFor(10, 20).size(), "backlink by chat/message");
        eq(0, store.backlinksFor(10, 21).size(), "backlink different message");
        eq(0, store.backlinksFor(11, 20).size(), "backlink different chat");

        Note update = milk.copy();
        update.title = "Milk 2";
        update.updatedAt = 3000;
        check(store.update(update), "update existing");
        eq("Milk 2", store.get(milkId).title, "updated title");
        check(!store.update(new Note("x", "y", null, 1)), "update missing fails");

        store.get(milkId).selfDestructAt = 1500;
        eq(1, store.purgeExpired(1500), "purge expired");
        check(store.get(milkId) == null, "expired removed");
        eq(1, store.size(), "purge keeps live note");
        eq(0, store.purgeExpired(1500), "second purge nothing");

        String json = store.serialize();
        check(json.contains("\"notes\""), "notes serialize");
        NoteStore restored = NoteStore.deserialize(json);
        eq(1, restored.size(), "notes round-trip size");
        Note restoredWork = restored.get(workId);
        check(restoredWork != null, "notes round-trip note");
        eq("Work", restoredWork.title, "notes round-trip title");
        eq(true, restoredWork.pinned, "notes round-trip pinned");
        check(restoredWork.tags.contains("work"), "notes round-trip tags");
        eq(0, NoteStore.deserialize("not json").size(), "notes garbage empty");
        eq(0, NoteStore.deserialize(null).size(), "notes null empty");

        check(store.remove(workId), "remove note");
        eq(0, store.size(), "remove reduces size");
        check(!store.remove(999), "remove missing false");
    }

    // ------------------------------------------------------------------ receipts

    private static void receiptTests() {
        System.out.println("[receipts]");
        String ru = "Магазин Пятёрочка\n"
                + "01.02.2024 12:30\n"
                + "Молоко 2 x 89,90 179,80\n"
                + "Хлеб 45,00\n"
                + "ИТОГО 224,80\n"
                + "ФН 123456789012\n"
                + "ФД 12345\n"
                + "Спасибо за покупку\n";
        ReceiptParser.Receipt receipt = ReceiptParser.parse(ru, "RUB");
        near(224.80, receipt.total, 1e-9, "RU total");
        eq("RUB", receipt.currency, "RU currency");
        eq("01.02.2024", receipt.date, "RU date");
        eq("123456789012", receipt.fiscalNumber, "RU fiscal number");
        eq(2, receipt.items.size(), "RU item count");
        eq(2.0, receipt.items.get(0).qty, "RU item qty");
        near(89.90, receipt.items.get(0).price, 1e-9, "RU item price");
        near(179.80, receipt.items.get(0).sum, 1e-9, "RU item sum");
        check(receipt.items.get(1).name.contains("Хлеб"), "RU second item name");
        near(224.80, receipt.itemsSum(), 1e-9, "RU items sum");
        check(receipt.confidence > 0.8f, "RU confidence high");

        String en = "Coffee 2 x 3.50 7.00\n"
                + "Croissant 4.25\n"
                + "TOTAL 11.25\n"
                + "Date 2024-03-05\n";
        ReceiptParser.Receipt english = ReceiptParser.parse(en, "USD");
        near(11.25, english.total, 1e-9, "EN total");
        eq("USD", english.currency, "EN currency");
        eq("2024-03-05", english.date, "EN date");
        eq(2, english.items.size(), "EN item count");
        near(7.00, english.items.get(0).sum, 1e-9, "EN first item sum");
        near(11.25, english.itemsSum(), 1e-9, "EN items sum");

        ReceiptParser.Receipt derived = ReceiptParser.parse("Apple 10,00\nBread 20,00\n", "RUB");
        near(30.00, derived.total, 1e-9, "total derived from items");
        eq(2, derived.items.size(), "derived item count");

        ReceiptParser.Receipt qtyOnly = ReceiptParser.parse("Apple 3 x 5,00\n", "RUB");
        eq(1, qtyOnly.items.size(), "qty-only item");
        near(15.00, qtyOnly.items.get(0).sum, 1e-9, "qty * price sum");

        ReceiptParser.Receipt sumLine = ReceiptParser.parse("Item 12.34\nSum: 12.34\n", "USD");
        near(12.34, sumLine.total, 1e-9, "sum line total");
        eq(1, sumLine.items.size(), "sum line not an item");

        ReceiptParser.Receipt garbage = ReceiptParser.parse("???\n!!!\n", "RUB");
        near(0.0, garbage.total, 1e-9, "garbage total");
        eq(0, garbage.items.size(), "garbage items");
        check(garbage.confidence < 0.5f, "garbage low confidence");
        ReceiptParser.Receipt empty = ReceiptParser.parse("", "RUB");
        eq(0, empty.items.size(), "empty receipt items");
        near(0.0, empty.confidence, 1e-9, "empty receipt confidence");
        check(ReceiptParser.parse(null, null) != null, "null receipt safe");

        ReceiptParser.Receipt explicit = ReceiptParser.parse(
                "Товар 1 x 100,00 100,00\nК ОПЛАТЕ 100,00\n", "RUB");
        near(100.00, explicit.total, 1e-9, "payable total");
        eq(1, explicit.items.size(), "payable item");
    }

    // ------------------------------------------------------------------ currency

    private static void currencyTests() {
        System.out.println("[currency]");
        CurrencyConverter converter = new CurrencyConverter();
        converter.setRate("RUB", 90.0);
        converter.setRate("EUR", 0.92);
        near(1.0, converter.rate("USD"), 1e-12, "USD implicit rate");
        near(100.0, converter.convert(9000.0, "RUB", "USD"), 1e-9, "RUB -> USD");
        near(9000.0, converter.convert(100.0, "USD", "RUB"), 1e-9, "USD -> RUB");
        near(92.0, converter.convert(100.0, "USD", "EUR"), 1e-9, "USD -> EUR");
        near(92.0, converter.convert(9000.0, "RUB", "EUR"), 1e-9, "RUB -> EUR cross");
        near(46.6666667, converter.convert(4565.217391304348, "RUB", "EUR"), 1e-6, "cross conversion");
        near(5.0, converter.convert(5.0, "USD", "USD"), 1e-12, "same currency");
        throwsIAE("unknown rate throws", new Runnable() {
            @Override
            public void run() {
                new CurrencyConverter().convert(1.0, "USD", "XYZ");
            }
        });
        throwsIAE("zero rate throws", new Runnable() {
            @Override
            public void run() {
                new CurrencyConverter().setRate("RUB", 0.0);
            }
        });
        throwsIAE("negative rate throws", new Runnable() {
            @Override
            public void run() {
                new CurrencyConverter().setRate("RUB", -1.0);
            }
        });

        near(1234.56, CurrencyConverter.parseAmount("1 234,56"), 1e-9, "parse space comma");
        near(1500.0, CurrencyConverter.parseAmount("1.5k"), 1e-9, "parse k suffix");
        near(2_000_000.0, CurrencyConverter.parseAmount("2 млн"), 1e-9, "parse million suffix");
        near(1234.56, CurrencyConverter.parseAmount("1,234.56"), 1e-9, "parse us grouping");
        near(12.5, CurrencyConverter.parseAmount("12,5"), 1e-9, "parse comma decimal");
        near(12.30, CurrencyConverter.parseAmount("$12.30"), 1e-9, "parse dollar");
        near(-1000.0, CurrencyConverter.parseAmount("-1 000"), 1e-9, "parse negative");
        near(3500.0, CurrencyConverter.parseAmount("3,5 тыс."), 1e-9, "parse thousands suffix");
        near(1_500_000_000.0, CurrencyConverter.parseAmount("1.5b"), 1e-9, "parse billion suffix");
        near(0.5, CurrencyConverter.parseAmount(".5"), 1e-9, "parse leading decimal");
        near(-5.0, CurrencyConverter.parseAmount("\u22125"), 1e-9, "parse unicode minus");
        near(0.0, CurrencyConverter.parseAmount("garbage"), 1e-9, "parse garbage zero");
        near(0.0, CurrencyConverter.parseAmount(null), 1e-9, "parse null zero");

        eq("1 234,56 ₽", CurrencyConverter.format(1234.56, "RUB"), "format RUB");
        eq("$1,234.56", CurrencyConverter.format(1234.56, "USD"), "format USD");
        eq("1 234,56 €", CurrencyConverter.format(1234.56, "EUR"), "format EUR");
        eq("1,234.56 XYZ", CurrencyConverter.format(1234.56, "XYZ"), "format unknown");
        eq("0,00 ₽", CurrencyConverter.format(0.0, "RUB"), "format zero");

        String rates = converter.serializeRates();
        check(rates.contains("RUB"), "serialize rates");
        CurrencyConverter loaded = new CurrencyConverter();
        loaded.loadRates(rates);
        near(9000.0, loaded.convert(100.0, "USD", "RUB"), 1e-9, "loaded rates");
        check(loaded.hasRate("USD"), "loaded has USD");
        CurrencyConverter bad = new CurrencyConverter();
        bad.loadRates("not json");
        check(bad.hasRate("USD"), "bad rates keep USD");
        check(!bad.hasRate("RUB"), "bad rates no RUB");
    }

    // ------------------------------------------------------------------ parcels

    private static void parcelTests() {
        System.out.println("[parcels]");
        eq("russian-post", carrierId("RA123456789RU"), "detect RU Post international");
        eq("russian-post", carrierId("12345678901234"), "detect RU Post 14 digits");
        eq("sdek", carrierId("1234567890"), "detect SDEK 10 digits");
        eq("sdek", carrierId("SDEK1234567"), "detect SDEK prefix");
        eq("boxberry", carrierId("12345678901"), "detect Boxberry 11 digits");
        eq("dhl", carrierId("JJD0099999999"), "detect DHL prefix");
        eq("dhl", carrierId("0034043416"), "detect DHL 00 prefix");
        eq("ups", carrierId("1Z999AA10123456784"), "detect UPS");
        eq("fedex", carrierId("123456789012"), "detect FedEx 12 digits");
        eq("china-post", carrierId("LP123456789CN"), "detect China Post");
        eq("cainiao", carrierId("CNA123456789"), "detect Cainiao CNA");
        eq("cainiao", carrierId("LP1234567890123"), "detect Cainiao LP long");
        eq("amazon", carrierId("TBA123456789012"), "detect Amazon");

        check(ParcelTracker.detect("hello") == null, "unknown carrier null");
        check(ParcelTracker.detect(null) == null, "null carrier null");
        check(ParcelTracker.looksValid("1Z999AA10123456784"), "valid UPS");
        check(ParcelTracker.looksValid("RA123456789RU"), "valid RU Post");
        check(!ParcelTracker.looksValid("123"), "short invalid");
        check(!ParcelTracker.looksValid("!!!@@@"), "garbage invalid");

        ParcelTracker.Carrier ups = ParcelTracker.byId("ups");
        check(ups != null, "byId ups");
        String url = ParcelTracker.trackingUrl(ups, "1Z999AA10123456784");
        check(url.contains("1Z999AA10123456784"), "tracking URL number");
        check(url.startsWith("https://"), "tracking URL https");
        eq("", ParcelTracker.trackingUrl(null, "x"), "null carrier URL");
        check(ParcelTracker.byId("nope") == null, "unknown carrier id");
        check(ParcelTracker.carriers().size() >= 9, "carrier registry");
    }

    private static String carrierId(String number) {
        ParcelTracker.Carrier carrier = ParcelTracker.detect(number);
        return carrier == null ? null : carrier.id;
    }

    // ------------------------------------------------------------------ expenses

    private static void expenseTests() {
        System.out.println("[expenses]");
        long march = Instant.parse("2024-03-15T12:00:00Z").toEpochMilli();
        long april = Instant.parse("2024-04-02T12:00:00Z").toEpochMilli();
        ExpenseTracker tracker = new ExpenseTracker();
        tracker.addFromMessage("Обед в кафе 450,50 ₽", march, "Family");
        tracker.addFromMessage("Такси 350 рублей", march, "Work");
        tracker.addFromMessage("Купил книгу за 1 200 ₽", march, "Self");
        tracker.addFromMessage("Получил зарплату 50000", march, "Work");
        tracker.addFromMessage("Просто сообщение без суммы", march, "Work");
        tracker.addFromMessage("Такси 100", april, "Work");
        eq(4, tracker.size(), "expense entries added");
        eq(4, tracker.entries().size(), "entries view");

        near(450.50, tracker.total("food", 2024, 3), 1e-9, "food total");
        near(350.00, tracker.total("transport", 2024, 3), 1e-9, "transport total");
        near(1200.00, tracker.total("education", 2024, 3), 1e-9, "education total");
        near(2000.50, tracker.total(null, 2024, 3), 1e-9, "month total");
        near(100.00, tracker.total("transport", 2024, 4), 1e-9, "april total");
        near(0.0, tracker.total("health", 2024, 3), 1e-9, "empty category total");

        Map<String, Double> byCategory = tracker.byCategory(2024, 3);
        eq(3, byCategory.size(), "category count");
        near(450.50, byCategory.get("food"), 1e-9, "byCategory food");
        near(350.00, byCategory.get("transport"), 1e-9, "byCategory transport");
        near(1200.00, byCategory.get("education"), 1e-9, "byCategory education");

        ExpenseTracker other = new ExpenseTracker();
        other.addFromMessage("Coffee $5", march, "Cafe");
        eq(1, other.size(), "USD expense added");
        eq("food", other.entries().get(0).category, "coffee category");
        eq("USD", other.entries().get(0).currency, "coffee currency");
        near(5.0, other.entries().get(0).amount, 1e-9, "coffee amount");

        ExpenseTracker shopping = new ExpenseTracker();
        shopping.addFromMessage("Купил одежду 3000", march, "Self");
        eq("shopping", shopping.entries().get(0).category, "shopping category");

        ExpenseTracker restored = ExpenseTracker.deserialize(tracker.serialize());
        eq(4, restored.size(), "expense JSON size");
        near(2000.50, restored.total(null, 2024, 3), 1e-9, "expense JSON total");
        near(100.00, restored.total(null, 2024, 4), 1e-9, "expense JSON april");
        eq(0, ExpenseTracker.deserialize("not json").size(), "expense garbage empty");
        eq(0, ExpenseTracker.deserialize(null).size(), "expense null empty");
    }

    // ------------------------------------------------------------------ expressions

    private static void expressionTests() {
        System.out.println("[expressions]");
        near(7.0, ExpressionEvaluator.eval("1+2*3"), 1e-9, "precedence");
        near(9.0, ExpressionEvaluator.eval("(1+2)*3"), 1e-9, "parentheses");
        near(512.0, ExpressionEvaluator.eval("2^3^2"), 1e-9, "right-assoc power");
        near(-4.0, ExpressionEvaluator.eval("-2^2"), 1e-9, "unary minus vs power");
        near(-5.0, ExpressionEvaluator.eval("-(2+3)"), 1e-9, "unary parentheses");
        near(-6.0, ExpressionEvaluator.eval("2*(-3)"), 1e-9, "unary in product");
        near(1.0, ExpressionEvaluator.eval("10%3"), 1e-9, "modulo");
        near(4.0, ExpressionEvaluator.eval("sqrt(16)"), 1e-9, "sqrt");
        near(5.0, ExpressionEvaluator.eval("abs(-5)"), 1e-9, "abs");
        near(1.0, ExpressionEvaluator.eval("min(3,1,2)"), 1e-9, "min");
        near(3.0, ExpressionEvaluator.eval("max(3,1,2)"), 1e-9, "max");
        near(3.0, ExpressionEvaluator.eval("round(2.6)"), 1e-9, "round");
        near(1024.0, ExpressionEvaluator.eval("pow(2,10)"), 1e-9, "pow");
        near(Math.PI, ExpressionEvaluator.eval("pi"), 1e-12, "pi constant");
        near(Math.E, ExpressionEvaluator.eval("e"), 1e-12, "e constant");
        near(2.0, ExpressionEvaluator.eval("sqrt(2)^2"), 1e-9, "sqrt then power");
        near(2.0, ExpressionEvaluator.eval("--2"), 1e-9, "double unary minus");
        near(0.125, ExpressionEvaluator.eval("2^-3"), 1e-9, "negative exponent");

        eq(null, ExpressionEvaluator.error("1+2*3"), "valid expression no error");
        check(ExpressionEvaluator.error("1/0") != null, "division by zero error");
        check(ExpressionEvaluator.error("1/0").contains("ноль"), "division error text");
        check(ExpressionEvaluator.error("1+") != null, "trailing operator error");
        check(ExpressionEvaluator.error("sqrt(") != null, "unclosed paren error");
        check(ExpressionEvaluator.error("sqrt(").contains("скобк"), "unclosed paren text");
        check(ExpressionEvaluator.error("foo(1)") != null, "unknown function error");
        check(ExpressionEvaluator.error("foo(1)").contains("функц"), "unknown function text");
        check(ExpressionEvaluator.error("bar") != null, "unknown variable error");
        check(ExpressionEvaluator.error("2**3") != null, "double operator error");
        check(ExpressionEvaluator.error("()") != null, "empty parens error");
        check(ExpressionEvaluator.error("1..2") != null, "bad number error");
        check(ExpressionEvaluator.error("@") != null, "bad symbol error");
        check(ExpressionEvaluator.error(null) != null, "null expression error");
        check(ExpressionEvaluator.error("  ") != null, "blank expression error");
        check(ExpressionEvaluator.error("min()") != null, "empty min error");
        throwsIAE("eval throws on error", new Runnable() {
            @Override
            public void run() {
                ExpressionEvaluator.eval("1/0");
            }
        });
    }

    // ------------------------------------------------------------------ zip safety

    private static void zipTests() {
        System.out.println("[zip]");
        check(ZipSafety.inspectEntryNames(Arrays.asList("a.txt", "dir/b.txt"), 1000L, 500L).isEmpty(),
                "clean zip");
        check(ZipSafety.isSafe(Arrays.asList("a.txt"), 100L, 50L), "isSafe clean");
        check(!ZipSafety.isSafe(Arrays.asList("../evil"), 100L, 50L), "isSafe traversal false");

        List<ZipSafety.Finding> traversal = ZipSafety.inspectEntryNames(
                Arrays.asList("../etc/passwd"), 100L, 50L);
        check(hasCode(traversal, "PATH_TRAVERSAL"), "path traversal detected");

        List<ZipSafety.Finding> absolute = ZipSafety.inspectEntryNames(
                Arrays.asList("/etc/passwd"), 100L, 50L);
        check(hasCode(absolute, "ABSOLUTE_PATH"), "absolute path detected");

        List<ZipSafety.Finding> windows = ZipSafety.inspectEntryNames(
                Arrays.asList("..\\evil.txt"), 100L, 50L);
        check(hasCode(windows, "BACKSLASH_SEPARATOR"), "backslash detected");
        check(hasCode(windows, "PATH_TRAVERSAL"), "backslash traversal detected");

        List<ZipSafety.Finding> drive = ZipSafety.inspectEntryNames(
                Arrays.asList("C:\\temp\\a"), 100L, 50L);
        check(hasCode(drive, "ABSOLUTE_PATH"), "drive path detected");

        List<ZipSafety.Finding> bomb = ZipSafety.inspectEntryNames(
                Arrays.asList("a.txt"), 100_000_000L, 1000L);
        check(hasCode(bomb, "ZIP_BOMB"), "zip bomb ratio detected");

        List<String> many = new ArrayList<>();
        for (int i = 0; i <= ZipSafety.MAX_ENTRIES; i++) {
            many.add("f" + i + ".txt");
        }
        List<ZipSafety.Finding> tooMany = ZipSafety.inspectEntryNames(many, 100L, 50L);
        check(hasCode(tooMany, "TOO_MANY_ENTRIES"), "too many entries detected");

        List<ZipSafety.Finding> tooLarge = ZipSafety.inspectEntryNames(
                Arrays.asList("a.txt"), ZipSafety.MAX_TOTAL_UNCOMPRESSED + 1L, 1_000_000L);
        check(hasCode(tooLarge, "ARCHIVE_TOO_LARGE"), "large archive detected");

        List<ZipSafety.Finding> invalid = ZipSafety.inspectEntryNames(
                Arrays.asList("a.txt"), -1L, -1L);
        check(hasCode(invalid, "INVALID_SIZES"), "invalid sizes detected");

        List<ZipSafety.Finding> control = ZipSafety.inspectEntryNames(
                Arrays.asList("a\u0000b"), 100L, 50L);
        check(hasCode(control, "SUSPICIOUS_NAME"), "control character detected");

        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < ZipSafety.MAX_NAME_LENGTH + 1; i++) {
            longName.append('a');
        }
        List<ZipSafety.Finding> tooLong = ZipSafety.inspectEntryNames(
                Arrays.asList(longName.toString()), 100L, 50L);
        check(hasCode(tooLong, "NAME_TOO_LONG"), "long name detected");

        check(ZipSafety.inspectEntryNames(new ArrayList<String>(), 0L, 0L).isEmpty(),
                "empty archive clean");
        check(ZipSafety.inspectEntryNames(null, 0L, 0L).isEmpty(), "null entries clean");
    }

    // ------------------------------------------------------------------ OCR layout

    private static void ocrTests() {
        System.out.println("[ocr]");
        List<OcrLayout.Block> blocks = new ArrayList<>();
        blocks.add(new OcrLayout.Block("Second", 10, 50, 80, 70));
        blocks.add(new OcrLayout.Block("world", 60, 10, 100, 30));
        blocks.add(new OcrLayout.Block("Hello", 10, 10, 50, 30));
        blocks.add(new OcrLayout.Block("line", 90, 50, 120, 70));

        List<OcrLayout.Block> ordered = OcrLayout.readingOrder(blocks);
        eq(4, ordered.size(), "reading order size");
        eq("Hello", ordered.get(0).text, "reading order first");
        eq("world", ordered.get(1).text, "reading order second");
        eq("Second", ordered.get(2).text, "reading order third");
        eq("line", ordered.get(3).text, "reading order fourth");
        eq("Hello world\nSecond line", OcrLayout.toPlainText(blocks), "OCR plain text");
        eq("", OcrLayout.toPlainText(new ArrayList<OcrLayout.Block>()), "empty OCR text");
        eq("", OcrLayout.toPlainText(null), "null OCR text");

        List<OcrLayout.Block> found = OcrLayout.search(blocks, "WORLD");
        eq(1, found.size(), "search result count");
        eq("world", found.get(0).text, "search result text");
        eq(0, OcrLayout.search(blocks, "missing").size(), "search miss");
        eq(0, OcrLayout.search(blocks, "").size(), "empty search");
        eq(0, OcrLayout.search(blocks, null).size(), "null search");
        eq(3, OcrLayout.search(blocks, "l").size(), "substring search");
    }
}
