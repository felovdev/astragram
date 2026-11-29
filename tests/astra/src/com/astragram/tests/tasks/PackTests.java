package com.astragram.tests.tasks;

import com.astragram.core.tasks.AddressExtractor;
import com.astragram.core.tasks.AmountExtractor;
import com.astragram.core.tasks.DateExtractor;
import com.astragram.core.tasks.Geofence;
import com.astragram.core.tasks.ReminderEngine;
import com.astragram.core.tasks.TaskExtractor;
import com.astragram.core.tasks.TaskStore;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;

/** Self-contained checks for the {@code tasks} pack. Run with {@code main}. */
public final class PackTests {

    private static int passed;
    private static int failed;

    private static final TimeZone MSK = TimeZone.getTimeZone("Europe/Moscow");
    private static final TimeZone BERLIN = TimeZone.getTimeZone("Europe/Berlin");

    public static void main(String[] args) {
        dates();
        amounts();
        addresses();
        taskExtraction();
        garbage();
        store();
        reminders();
        geofence();
        System.out.println("tasks: PASS=" + passed + " FAIL=" + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ dates

    private static void dates() {
        long now = at(MSK, 2026, 11, 29, 17, 0);

        checkDate("05.12.2026", now, MSK, "05.12.2026", "23:59", false, DateExtractor.KIND_ABSOLUTE);
        checkDate("2026-12-05", now, MSK, "05.12.2026", "23:59", false, DateExtractor.KIND_ABSOLUTE);
        checkDate("2026/12/05", now, MSK, "05.12.2026", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("2026.12.05", now, MSK, "05.12.2026", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("5/12", now, MSK, "05.12.2026", "23:59", false, DateExtractor.KIND_ABSOLUTE);
        checkDate("1/2/2027", now, MSK, "01.02.2027", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("5 декабря 2026", now, MSK, "05.12.2026", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("5 дек", now, MSK, "05.12.2026", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("5 декабря 2026 в 18:30", now, MSK, "05.12.2026", "18:30", true,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("сегодня", now, MSK, "29.11.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("завтра", now, MSK, "30.11.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("послезавтра", now, MSK, "01.12.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("через 3 дня", now, MSK, "02.12.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("через неделю", now, MSK, "06.12.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("через 2 часа", now, MSK, "29.11.2026", "19:00", true,
                DateExtractor.KIND_RELATIVE);
        checkDate("через полчаса", now, MSK, "29.11.2026", "17:30", true,
                DateExtractor.KIND_RELATIVE);
        checkDate("в 18:30", now, MSK, "29.11.2026", "18:30", true, DateExtractor.KIND_TIME);
        checkDate("к 9:00", now, MSK, "30.11.2026", "09:00", true, DateExtractor.KIND_TIME);
        checkDate("в понедельник", now, MSK, "30.11.2026", "23:59", false,
                DateExtractor.KIND_WEEKDAY);
        checkDate("до пятницы", now, MSK, "04.12.2026", "23:59", false,
                DateExtractor.KIND_WEEKDAY);
        checkDate("конец месяца", now, MSK, "30.11.2026", "23:59", false,
                DateExtractor.KIND_MONTH_END);
        checkDate("до конца дня", now, MSK, "29.11.2026", "23:59", false,
                DateExtractor.KIND_PERIOD_END);
        checkDate("сегодня в 23:00", now, MSK, "29.11.2026", "23:00", true,
                DateExtractor.KIND_RELATIVE);
        checkDate("5 мая 2027", now, MSK, "05.05.2027", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("в 5 вечера", now, MSK, "30.11.2026", "17:00", true, DateExtractor.KIND_TIME);
        checkDate("Dec 5, 2026", now, MSK, "05.12.2026", "23:59", false,
                DateExtractor.KIND_ABSOLUTE);
        checkDate("in 3 days", now, MSK, "02.12.2026", "23:59", false,
                DateExtractor.KIND_RELATIVE);
        checkDate("tomorrow at 18:30", now, MSK, "30.11.2026", "18:30", true,
                DateExtractor.KIND_RELATIVE);

        // Several dates, no duplicates.
        List<DateExtractor.Extracted> many = DateExtractor.extract("5.12.2026 и 7.12.2026", now, MSK);
        eq(many.size(), 2, "two dates are extracted");
        eq(DateExtractor.formatDate(many.get(0).millis, MSK), "05.12.2026", "first date");
        eq(DateExtractor.formatDate(many.get(1).millis, MSK), "07.12.2026", "second date");

        // Leap years.
        List<DateExtractor.Extracted> leap = DateExtractor.extract("29.02.2028", now, MSK);
        eq(leap.size(), 1, "leap day 2028 is valid");
        eq(DateExtractor.formatDate(leap.get(0).millis, MSK), "29.02.2028", "leap day date");
        eq(DateExtractor.extract("29.02.2026", now, MSK).size(), 0, "29 Feb 2026 is rejected");
        eq(DateExtractor.extract("30.02.2026", now, MSK).size(), 0, "30 Feb is rejected");
        List<DateExtractor.Extracted> isoLeap = DateExtractor.extract("2028-02-29", now, MSK);
        eq(isoLeap.size(), 1, "ISO leap day is valid");
        eq(DateExtractor.formatDate(isoLeap.get(0).millis, MSK), "29.02.2028", "ISO leap day");

        // DST-safe basics: Berlin switches 29.03.2026 at 02:00 -> 03:00.
        long berlinNow = at(BERLIN, 2026, 3, 28, 12, 0);
        List<DateExtractor.Extracted> dst = DateExtractor.extract("29.03.2026", berlinNow, BERLIN);
        eq(dst.size(), 1, "DST transition day is parsed");
        eq(DateExtractor.formatDate(dst.get(0).millis, BERLIN), "29.03.2026", "DST day keeps date");
        eq(localHour(dst.get(0).millis, BERLIN), 23, "DST day keeps end-of-day hour");
        check(dst.get(0).millis > berlinNow, "DST day is in the future");
        List<DateExtractor.Extracted> wallDays = DateExtractor.extract("через 2 дня", berlinNow,
                BERLIN);
        eq(wallDays.size(), 1, "relative days across DST parse");
        eq(DateExtractor.formatDate(wallDays.get(0).millis, BERLIN), "30.03.2026",
                "relative days keep wall clock");
        List<DateExtractor.Extracted> gap = DateExtractor.extract("29.03.2026 в 02:30", berlinNow,
                BERLIN);
        eq(gap.size(), 1, "non-existent DST time still yields one result");
        eq(DateExtractor.formatDate(gap.get(0).millis, BERLIN), "29.03.2026",
                "DST gap keeps the date");
        int gapHour = localHour(gap.get(0).millis, BERLIN);
        check(gapHour == 2 || gapHour == 3, "DST gap moves the hour forward, got " + gapHour);

        // At a DST fall-back the local time may repeat; the later instant must still be accepted.
        long fallNow = at(BERLIN, 2026, 10, 24, 12, 0);
        List<DateExtractor.Extracted> fall = DateExtractor.extract("25.10.2026 в 02:30", fallNow,
                BERLIN);
        eq(fall.size(), 1, "fall-back day parses");
        eq(DateExtractor.formatDate(fall.get(0).millis, BERLIN), "25.10.2026", "fall-back date");

        // Garbage safety.
        eq(DateExtractor.extract(null, now, MSK).size(), 0, "null date text");
        eq(DateExtractor.extract("", now, MSK).size(), 0, "empty date text");
        eq(DateExtractor.extract("   ", now, MSK).size(), 0, "blank date text");
        eq(DateExtractor.extract("абракадабра !!! ???", now, MSK).size(), 0, "garbage date text");
        eq(DateExtractor.extract("просто сообщение без дат", now, MSK).size(), 0,
                "no dates in plain text");
        check(DateExtractor.extract("завтра", now, null).size() == 1, "null timezone falls back");

        // Formatting helpers.
        eq(DateExtractor.formatDate(at(MSK, 2026, 1, 5, 9, 7), MSK), "05.01.2026",
                "formatDate pads");
        eq(DateExtractor.formatTime(at(MSK, 2026, 1, 5, 9, 7), MSK), "09:07",
                "formatTime pads");
    }

    private static void checkDate(String text, long now, TimeZone tz, String expectedDate,
                                  String expectedTime, boolean hasTime, String kind) {
        List<DateExtractor.Extracted> all = DateExtractor.extract(text, now, tz);
        eq(all.size(), 1, "exactly one date in '" + text + "'");
        if (all.isEmpty()) {
            return;
        }
        DateExtractor.Extracted e = all.get(0);
        eq(DateExtractor.formatDate(e.millis, tz), expectedDate, "date for '" + text + "'");
        eq(DateExtractor.formatTime(e.millis, tz), expectedTime, "time for '" + text + "'");
        eq(e.hasTime, hasTime, "hasTime for '" + text + "'");
        eq(e.kind, kind, "kind for '" + text + "'");
        check(e.confidence > 0.4f && e.confidence <= 1f, "confidence sane for '" + text + "'");
        check(e.end > e.start && e.start >= 0 && e.end <= text.length(),
                "offsets sane for '" + text + "'");
    }

    // ------------------------------------------------------------------ amounts

    private static void amounts() {
        List<AmountExtractor.Money> one = AmountExtractor.extract("1 234,56 ₽");
        eq(one.size(), 1, "one amount");
        if (!one.isEmpty()) {
            eq(one.get(0).value, 1234.56, 1e-9, "1 234,56 value");
            eq(one.get(0).currency, "RUB", "ruble currency");
        }
        eq(firstValue("$12.5"), 12.5, 1e-9, "dollar prefix");
        eq(firstCurrency("$12.5"), "USD", "dollar currency");
        eq(firstValue("12,5€"), 12.5, 1e-9, "euro suffix");
        eq(firstCurrency("12,5€"), "EUR", "euro currency");
        eq(firstValue("2к"), 2000.0, 1e-9, "2к");
        eq(firstValue("1.5k"), 1500.0, 1e-9, "1.5k");
        eq(firstValue("3 тыс"), 3000.0, 1e-9, "3 тыс");
        eq(firstValue("2 млн"), 2000000.0, 1e-9, "2 млн");
        eq(firstValue("2 млрд руб"), 2000000000.0, 1e-3, "2 млрд");
        eq(firstCurrency("2 млрд руб"), "RUB", "2 млрд currency");
        eq(firstValue("100 р."), 100.0, 1e-9, "р.");
        eq(firstCurrency("100 р."), "RUB", "р. currency");
        eq(firstValue("1000р"), 1000.0, 1e-9, "no-space ruble");
        eq(firstValue("1 000 000 рублей"), 1000000.0, 1e-9, "spaces + рублей");
        eq(firstValue("1.234 ₽"), 1234.0, 1e-9, "dot thousands");
        eq(firstValue("1,500 ₽"), 1.5, 1e-9, "comma decimal with three digits");
        eq(firstValue("100 USD"), 100.0, 1e-9, "USD");
        eq(firstCurrency("100 USD"), "USD", "USD code");
        eq(firstCurrency("100 EUR"), "EUR", "EUR code");
        eq(firstValue("USD 12.5"), 12.5, 1e-9, "word currency prefix");
        eq(firstCurrency("USD 12.5"), "USD", "word currency prefix code");
        eq(firstValue("100 dollars"), 100.0, 1e-9, "dollars suffix");
        eq(firstCurrency("100 dollars"), "USD", "dollars currency");
        eq(firstCurrency("50 euros"), "EUR", "euros currency");
        eq(firstCurrency("100 rubles"), "RUB", "rubles currency");
        eq(firstCurrency("1000 руб"), "RUB", "RUB code from руб");

        List<AmountExtractor.Money> two = AmountExtractor.extract("100 ₽ и 200 $");
        eq(two.size(), 2, "two amounts");
        eq(two.get(0).value, 100.0, 1e-9, "first of two");
        eq(two.get(1).value, 200.0, 1e-9, "second of two");

        eq(AmountExtractor.extract("5").size(), 0, "bare number is not money");
        eq(AmountExtractor.extract("18:30").size(), 0, "time is not money");
        eq(AmountExtractor.extract("05.12.2026").size(), 0, "date is not money");
        eq(AmountExtractor.extract("просто текст").size(), 0, "text is not money");
        eq(AmountExtractor.extract(null).size(), 0, "null amounts");
        eq(AmountExtractor.extract("").size(), 0, "empty amounts");

        check(AmountExtractor.parse("1 234,56 ₽") != null, "parse money token");
        check(AmountExtractor.parse("") == null, "parse empty token");
        check(AmountExtractor.parse("hello") == null, "parse garbage token");
        check(AmountExtractor.parse("42") == null, "parse bare number");

        eq(AmountExtractor.currencyCode("₽"), "RUB", "currencyCode ruble sign");
        eq(AmountExtractor.currencyCode("руб."), "RUB", "currencyCode руб.");
        eq(AmountExtractor.currencyCode("$"), "USD", "currencyCode dollar");
        eq(AmountExtractor.currencyCode("€"), "EUR", "currencyCode euro");
        eq(AmountExtractor.currencyCode(""), "", "currencyCode blank");

        eq(AmountExtractor.format(1234.56, "RUB", true), "1 234,56 ₽", "format RUB ru");
        eq(AmountExtractor.format(1234.56, "USD", false), "$1,234.56", "format USD en");
    }

    // ------------------------------------------------------------------ addresses

    private static void addresses() {
        List<AddressExtractor.Address> ru = AddressExtractor.extract(
                "встреча на ул. Ленина, 10, кв 5");
        eq(ru.size(), 1, "one RU address");
        if (!ru.isEmpty()) {
            eq(ru.get(0).text, "ул. Ленина, 10, кв 5", "RU address text");
            check(ru.get(0).confidence >= 0.85f, "RU address confidence");
        }
        List<AddressExtractor.Address> city = AddressExtractor.extract(
                "г. Москва, ул. Тверская, д. 1");
        eq(city.size(), 1, "city + street address");
        if (!city.isEmpty()) {
            check(city.get(0).text.contains("Тверская"), "city + street text");
        }
        List<AddressExtractor.Address> en = AddressExtractor.extract("123 Main Street, Apt 4");
        eq(en.size(), 1, "EN address");
        if (!en.isEmpty()) {
            check(en.get(0).text.contains("Main Street"), "EN address text");
            check(en.get(0).confidence >= 0.8f, "EN address confidence");
        }
        List<AddressExtractor.Address> square = AddressExtractor.extract("Суворовская площадь, 2");
        eq(square.size(), 1, "name-before-type address");
        if (!square.isEmpty()) {
            check(square.get(0).text.contains("площадь"), "square text");
        }
        eq(AddressExtractor.extract("5 декабря 2026 в 18:30").size(), 0,
                "dates are not addresses");
        eq(AddressExtractor.extract("цена 1 234,56 ₽").size(), 0, "amounts are not addresses");
        eq(AddressExtractor.extract("just some text about ул and stuff").size(), 0,
                "noise is not an address");
        eq(AddressExtractor.extract(null).size(), 0, "null address");
        eq(AddressExtractor.extract("").size(), 0, "empty address");
        check(!AddressExtractor.looksLikeAddress("привет"), "looksLikeAddress false");
        check(AddressExtractor.looksLikeAddress("ул. Ленина 10"), "looksLikeAddress true");
    }

    // ------------------------------------------------------------------ task extraction

    private static void taskExtraction() {
        long now = at(MSK, 2026, 11, 29, 17, 0);

        List<TaskExtractor.Candidate> t1 = TaskExtractor.extract(
                "Не забудь купить хлеб завтра", now, MSK);
        eq(t1.size(), 1, "one promising task");
        if (!t1.isEmpty()) {
            eq(t1.get(0).title, "Купить хлеб", "clean title");
            eq(DateExtractor.formatDate(t1.get(0).dueMillis, MSK), "30.11.2026", "task due date");
            eq(t1.get(0).hasTime, false, "task has no exact time");
            eq(t1.get(0).priority, 1, "important word gives priority 1");
            check(t1.get(0).confidence > 0.5f, "task confidence");
        }

        List<TaskExtractor.Candidate> t2 = TaskExtractor.extract(
                "Надо оплатить счёт 3 500 ₽ до пятницы", now, MSK);
        eq(t2.size(), 1, "payment task");
        if (!t2.isEmpty()) {
            eq(t2.get(0).amount.doubleValue(), 3500.0, 1e-9, "task amount");
            eq(t2.get(0).currency, "RUB", "task currency");
            eq(DateExtractor.formatDate(t2.get(0).dueMillis, MSK), "04.12.2026",
                    "task deadline to Friday");
        }

        List<TaskExtractor.Candidate> t3 = TaskExtractor.extract("Можешь позвонить маме в 18:30?",
                now, MSK);
        eq(t3.size(), 1, "request task");
        if (!t3.isEmpty()) {
            eq(t3.get(0).title, "Позвонить маме", "request title");
            eq(t3.get(0).hasTime, true, "request has time");
            eq(DateExtractor.formatTime(t3.get(0).dueMillis, MSK), "18:30", "request time");
        }

        List<TaskExtractor.Candidate> urgent = TaskExtractor.extract(
                "СРОЧНО: отправь отчёт до конца дня", now, MSK);
        eq(urgent.size(), 1, "urgent task");
        if (!urgent.isEmpty()) {
            eq(urgent.get(0).priority, 2, "urgent priority");
            eq(DateExtractor.formatDate(urgent.get(0).dueMillis, MSK), "29.11.2026",
                    "end of day deadline");
        }

        List<TaskExtractor.Candidate> event = TaskExtractor.extract("Встреча завтра в 15:00", now,
                MSK);
        eq(event.size(), 1, "event-only task");
        if (!event.isEmpty()) {
            eq(event.get(0).title, "Встреча", "event title");
            eq(DateExtractor.formatTime(event.get(0).dueMillis, MSK), "15:00", "event time");
        }

        List<TaskExtractor.Candidate> markerAfter = TaskExtractor.extract(
                "Завтра в 15:00 встреча. Не забудь!", now, MSK);
        eq(markerAfter.size(), 1, "contentless marker sentence uses previous sentence");
        if (!markerAfter.isEmpty()) {
            eq(markerAfter.get(0).title, "Встреча", "merged title");
            eq(DateExtractor.formatTime(markerAfter.get(0).dueMillis, MSK), "15:00",
                    "merged time");
        }

        eq(TaskExtractor.extract("Купи хлеб. Купи хлеб.", now, MSK).size(), 1, "dedupe titles");

        List<TaskExtractor.Candidate> promise = TaskExtractor.extract(
                "Ок, я куплю хлеб завтра", now, MSK);
        eq(promise.size(), 1, "first-person promise is a task");
        if (!promise.isEmpty()) {
            eq(promise.get(0).title, "Куплю хлеб", "promise title is cleaned");
        }
        List<TaskExtractor.Candidate> promise2 = TaskExtractor.extract("Позвоню маме завтра", now,
                MSK);
        eq(promise2.size(), 1, "future-tense promise is a task");
        if (!promise2.isEmpty()) {
            eq(promise2.get(0).title, "Позвоню маме", "future-tense title");
        }

        List<TaskExtractor.Candidate> en = TaskExtractor.extract(
                "I need to call John at 9:00 tomorrow", now, MSK);
        eq(en.size(), 1, "EN task");
        if (!en.isEmpty()) {
            eq(en.get(0).title, "Call John", "EN title");
            eq(en.get(0).hasTime, true, "EN time");
            eq(DateExtractor.formatTime(en.get(0).dueMillis, MSK), "09:00", "EN clock time");
        }

        List<TaskExtractor.Candidate> withAddress = TaskExtractor.extract(
                "Напомни про встречу на ул. Ленина 10 завтра в 18:30", now, MSK);
        eq(withAddress.size(), 1, "task with address");
        if (!withAddress.isEmpty()) {
            check(withAddress.get(0).address != null
                    && withAddress.get(0).address.contains("Ленина"), "task address attached");
            eq(DateExtractor.formatTime(withAddress.get(0).dueMillis, MSK), "18:30",
                    "task address time");
        }

        eq(TaskExtractor.extract("ок", now, MSK).size(), 0, "ок is noise");
        eq(TaskExtractor.extract("Ок!", now, MSK).size(), 0, "Ок! is noise");
        eq(TaskExtractor.extract("+", now, MSK).size(), 0, "+ is noise");
        eq(TaskExtractor.extract("Спасибо большое", now, MSK).size(), 0, "thanks is noise");
        eq(TaskExtractor.extract("Привет, как дела?", now, MSK).size(), 0, "greeting is not a task");
        eq(TaskExtractor.extract("Не надо покупать хлеб", now, MSK).size(), 0,
                "negative request is not a task");
        eq(TaskExtractor.extract("молоко", now, MSK).size(), 0, "single noun is not a task");
        eq(TaskExtractor.extract(null, now, MSK).size(), 0, "null task text");
        eq(TaskExtractor.extract("", now, MSK).size(), 0, "empty task text");
        check(TaskExtractor.first("Купи хлеб", now, MSK) != null, "first() returns a candidate");
        check(TaskExtractor.first("ок", now, MSK) == null, "first() null for noise");
    }

    // ------------------------------------------------------------------ garbage

    private static void garbage() {
        long now = at(MSK, 2026, 11, 29, 17, 0);
        String[] samples = {
                null, "", " ", "\u0000\u0001\u0002", "🙂🙂🙂", "ул. ", "через 0 дней",
                "через -3 дня", "99.99.9999", "31.04.2026", "в 99:99", "12:60", "0/0", "1/13",
                "5/0", "2026-13-40", "до пятницы в 30:00", repeat("а", 5000),
                "{\"a\":1}", "<script>alert(1)</script>", "\n\n\n", "1 234 567 890 123 ₽",
                "конец", "через", "через миллион лет", "ул. Ленина, , , , 10"};
        for (String sample : samples) {
            boolean ok = true;
            try {
                DateExtractor.extract(sample, now, MSK);
                DateExtractor.extract(sample, now, null);
                AmountExtractor.extract(sample);
                AddressExtractor.extract(sample);
                TaskExtractor.extract(sample, now, MSK);
                TaskExtractor.extract(sample, now, null);
                ReminderEngine.nextTrigger(sample == null ? 0 : Math.abs((long) sample.hashCode()),
                        5, now);
                Geofence.distanceMeters(sample == null ? 0 : sample.length(), 0, 0, 0);
                Geofence.contains(Double.NaN, Double.POSITIVE_INFINITY, 0, 0, 100);
            } catch (RuntimeException e) {
                ok = false;
                System.out.println("FAIL: garbage threw " + e + " for '" + sample + "'");
            }
            check(ok, "garbage is handled without exceptions: " + sample);
        }
        check(DateExtractor.extract("через 0 дней", now, MSK).isEmpty(), "zero relative is ignored");
        check(DateExtractor.extract("13/13", now, MSK).isEmpty(), "month 13 is rejected");
        eq(DateExtractor.extract("1/13", now, MSK).size(), 1,
                "ambiguous 1/13 is read as 13 January");
        check(DateExtractor.extract("12:60", now, MSK).isEmpty(), "minute 60 is rejected");
        check(DateExtractor.extract("31.04.2026", now, MSK).isEmpty(), "31 April is rejected");
        check(AddressExtractor.extract("ул. ").isEmpty(), "orphan street marker is rejected");
    }

    // ------------------------------------------------------------------ store

    private static void store() {
        TaskStore store = new TaskStore();
        check(store.isEmpty(), "new store is empty");
        long now = 1_000_000L;
        TaskStore.Task first = store.add("Купить хлеб", now + 1000, now);
        TaskStore.Task second = store.add("Позвонить маме", now + 2000, now);
        TaskStore.Task third = store.add("Оплатить счёт", now - 5000, now);
        eq(first.id, 1L, "first id");
        eq(second.id, 2L, "second id");
        eq(third.id, 3L, "third id");
        eq(store.size(), 3, "store size");
        eq(store.get(2).title, "Позвонить маме", "get by id");
        check(store.get(99) == null, "get unknown id");
        check(store.add((TaskStore.Task) null) == null, "add null task");

        second.chatId = 42;
        second.priority = 2;
        second.note = "не забыть";
        second.tag = "звонки";
        eq(store.byChat(42).size(), 1, "byChat");
        eq(store.byTag("ЗВОНКИ").size(), 1, "byTag is case-insensitive");
        eq(store.search("маме").size(), 1, "search by title");
        eq(store.search("не забыть").size(), 1, "search by note");
        eq(store.search("").size(), 3, "blank search returns all");

        List<TaskStore.Task> upcoming = store.upcoming(now, 10_000);
        eq(upcoming.size(), 2, "upcoming excludes overdue");
        eq(upcoming.get(0).id, 1L, "upcoming sorted by due");
        eq(store.upcoming(now, 0).size(), 2, "unbounded horizon");
        eq(store.overdue(now).size(), 1, "overdue");
        eq(store.overdue(now).get(0).id, 3L, "overdue id");

        long boundary = now + 1000;
        eq(store.upcoming(boundary, 1000).size(), 2, "dueAt == now is upcoming");
        eq(store.overdue(boundary).size(), 1, "dueAt == now is not overdue");

        check(store.markDone(1, true), "markDone existing");
        eq(store.get(1).done, true, "done flag");
        eq(store.upcoming(now, 10_000).size(), 1, "done tasks leave upcoming");
        check(store.toggle(1), "toggle existing");
        eq(store.get(1).done, false, "toggle restores");
        check(!store.toggle(999), "toggle unknown");
        check(store.remove(3), "remove existing");
        check(!store.remove(3), "remove twice");
        eq(store.size(), 2, "size after remove");

        TaskStore.Task replacement = store.get(2).copy();
        replacement.title = "Позвонить папе";
        check(store.update(replacement), "update existing");
        eq(store.get(2).title, "Позвонить папе", "update applied");
        check(!store.update(new TaskStore.Task("x", 0, 0)), "update without id");

        // JSON round-trip keeps ids, order and the next id counter.
        String json = store.serialize();
        TaskStore copy = TaskStore.deserialize(json);
        eq(copy.size(), 2, "round-trip size");
        eq(copy.get(1).id, 1L, "round-trip id");
        eq(copy.get(2).title, "Позвонить папе", "round-trip title");
        eq(copy.get(2).note, "не забыть", "round-trip note");
        eq(copy.get(2).tag, "звонки", "round-trip tag");
        eq(copy.get(2).chatId, 42L, "round-trip chat id");
        eq(copy.get(2).priority, 2, "round-trip priority");
        TaskStore.Task added = copy.add("Новая задача", 0, now);
        eq(added.id, 4L, "ids stay stable after deserialize");

        TaskStore unicode = new TaskStore();
        TaskStore.Task unusual = unicode.add("Отчёт: «Q4» — 100 %", now, now);
        unusual.note = "строка 1\nстрока 2";
        unusual.title = "Двойной  пробел и \"кавычки\"";
        TaskStore unicodeCopy = TaskStore.deserialize(unicode.serialize());
        eq(unicodeCopy.get(1).title, "Двойной  пробел и \"кавычки\"",
                "spaces and quotes survive the round-trip");
        eq(unicodeCopy.get(1).note, "строка 1\nстрока 2", "newlines survive the round-trip");
        TaskStore unicode2 = new TaskStore();
        unicode2.add("Отчёт: «Q4» — 100 %", now, now);
        TaskStore unicodeCopy2 = TaskStore.deserialize(unicode2.serialize());
        eq(unicodeCopy2.get(1).title, "Отчёт: «Q4» — 100 %", "unicode title round-trip");
        TaskStore empty = TaskStore.deserialize(null);
        check(empty.isEmpty(), "deserialize null");
        check(TaskStore.deserialize("").isEmpty(), "deserialize empty");
        check(TaskStore.deserialize("not json").isEmpty(), "deserialize garbage");
        check(TaskStore.deserialize("[]").isEmpty(), "deserialize array instead of object");
        check(TaskStore.deserialize("{}").isEmpty(), "deserialize empty object");
        TaskStore wrongTypes = TaskStore.deserialize("{\"tasks\":[{\"title\":42},null]}");
        eq(wrongTypes.size(), 1, "deserialize skips null entries");
        eq(wrongTypes.get(1).title, "", "non-string title becomes empty");
        check(TaskStore.deserialize("{\"tasks\":[{\"id\":5,\"title\":\"x\"}],\"nextId\":1}")
                .add("y", 0, 0).id > 5, "nextId reconciled with max id");

        store.clear();
        check(store.isEmpty(), "clear empties the store");
    }

    // ------------------------------------------------------------------ reminders

    private static void reminders() {
        long now = 1_000_000_000L;
        eq(ReminderEngine.nextTrigger(0, 0, now), 0L, "no deadline means no trigger");
        eq(ReminderEngine.nextTrigger(-5, 0, now), 0L, "negative deadline");
        eq(ReminderEngine.nextTrigger(now + 5000, 0, now), now + 5000,
                "single trigger at deadline");
        eq(ReminderEngine.nextTrigger(now - 5000, 0, now), 0L, "missed single trigger");
        eq(ReminderEngine.nextTrigger(now - 5000, 15, now), now - 5000 + 15 * 60000L,
                "repeat continues after a missed deadline");
        eq(ReminderEngine.nextTrigger(now, 15, now), now, "trigger exactly now");
        eq(ReminderEngine.nextTrigger(now - 30 * 60000L, 15, now), now,
                "trigger aligned to now");
        eq(ReminderEngine.nextTrigger(now - 31 * 60000L, 15, now), now + 14 * 60000L,
                "next aligned trigger");
        check(ReminderEngine.hasUpcoming(now + 1000, 0, now), "hasUpcoming future");
        check(!ReminderEngine.hasUpcoming(now - 1000, 0, now), "hasUpcoming past");
        eq(ReminderEngine.millisUntil(now + 1000, now), 1000L, "millisUntil");
        eq(ReminderEngine.millisUntil(0, now), Long.MAX_VALUE, "millisUntil no due");
        long[] plan = ReminderEngine.plan(now, 10, now, 3);
        eq(plan.length, 3, "plan length");
        eq(plan[0], now, "plan first");
        eq(plan[1], now + 600000L, "plan second");
        eq(ReminderEngine.plan(now - 10, 10, now, 0).length, 0, "plan zero");
    }

    // ------------------------------------------------------------------ geofence

    private static void geofence() {
        double moscowLat = 55.7558;
        double moscowLon = 37.6173;
        double spbLat = 59.9343;
        double spbLon = 30.3351;
        double distance = Geofence.distanceMeters(moscowLat, moscowLon, spbLat, spbLon);
        check(distance > 600000 && distance < 700000, "Moscow-SPb distance ~634 km: " + distance);
        eq(Geofence.distanceMeters(moscowLat, moscowLon, moscowLat, moscowLon), 0.0, 1e-6,
                "same point distance");
        double small = Geofence.distanceMeters(55.7558, 37.6173, 55.7568, 37.6173);
        check(small > 100 && small < 120, "~111 m per 0.001 latitude: " + small);
        check(Geofence.contains(55.7568, 37.6173, 55.7558, 37.6173, 200),
                "point inside 200 m radius");
        check(!Geofence.contains(55.7568, 37.6173, 55.7558, 37.6173, 50),
                "point outside 50 m radius");
        check(!Geofence.contains(55.7558, 37.6173, 55.7558, 37.6173, 0),
                "zero radius contains nothing");
        check(!Geofence.contains(Double.NaN, 37.6173, 55.7558, 37.6173, 100),
                "NaN coordinate is rejected");
        check(Double.isNaN(Geofence.distanceMeters(91, 0, 0, 0)), "invalid latitude gives NaN");
        check(Geofence.isValidCoordinate(55.75, 37.61), "valid coordinate");
        check(!Geofence.isValidCoordinate(55.75, 200), "invalid longitude");
        eq(Geofence.transition(false, true), 1, "enter");
        eq(Geofence.transition(true, false), -1, "exit");
        eq(Geofence.transition(true, true), 0, "still inside");
        eq(Geofence.transition(false, false), 0, "still outside");
    }

    // ------------------------------------------------------------------ helpers

    private static long at(TimeZone tz, int year, int month, int day, int hour, int minute) {
        GregorianCalendar calendar = new GregorianCalendar(tz);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static String repeat(String value, int times) {
        StringBuilder sb = new StringBuilder(value.length() * times);
        for (int i = 0; i < times; i++) {
            sb.append(value);
        }
        return sb.toString();
    }

    private static int localHour(long millis, TimeZone tz) {
        GregorianCalendar calendar = new GregorianCalendar(tz);
        calendar.setTimeInMillis(millis);
        return calendar.get(Calendar.HOUR_OF_DAY);
    }

    private static double firstValue(String text) {
        List<AmountExtractor.Money> all = AmountExtractor.extract(text);
        return all.isEmpty() ? Double.NaN : all.get(0).value;
    }

    private static String firstCurrency(String text) {
        List<AmountExtractor.Money> all = AmountExtractor.extract(text);
        return all.isEmpty() ? "?" : all.get(0).currency;
    }

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + message);
        }
    }

    private static void eq(Object actual, Object expected, String message) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        check(ok, message + " (expected '" + expected + "', got '" + actual + "')");
    }

    private static void eq(long actual, long expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(int actual, int expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(boolean actual, boolean expected, String message) {
        check(actual == expected, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(double actual, double expected, double eps, String message) {
        boolean ok = !Double.isNaN(actual) && Math.abs(actual - expected) <= eps;
        check(ok, message + " (expected " + expected + ", got " + actual + ")");
    }

    private static void eq(float actual, float expected, float eps, String message) {
        boolean ok = Math.abs(actual - expected) <= eps;
        check(ok, message + " (expected " + expected + ", got " + actual + ")");
    }

    private PackTests() {
    }
}
