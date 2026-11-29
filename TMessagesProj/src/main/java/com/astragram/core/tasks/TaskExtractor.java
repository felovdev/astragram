package com.astragram.core.tasks;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Extracts task candidates (promises, requests, deadlines) from a single chat message.
 *
 * <p>Heuristics only, RU + EN: a message marker ("не забудь", "нужно", "please", "can you", ...)
 * turns a sentence into a candidate; calendar expressions, amounts and addresses are attached from
 * {@link DateExtractor}, {@link AmountExtractor} and {@link AddressExtractor}. Messages consisting
 * of acknowledgements ("ок", "+", "спасибо") never produce candidates.</p>
 */
public final class TaskExtractor {

    public static final int PRIORITY_LOW = 0;
    public static final int PRIORITY_NORMAL = 1;
    public static final int PRIORITY_URGENT = 2;

    /** A single task candidate. */
    public static final class Candidate {
        public String title;
        public String sourceText;
        public long dueMillis;
        public boolean hasTime;
        public int priority;
        public Double amount;
        public String currency;
        public String address;
        public float confidence;

        public Candidate() {
        }

        @Override
        public String toString() {
            return "Candidate{'" + title + "', due=" + dueMillis + ", hasTime=" + hasTime
                    + ", priority=" + priority + ", amount=" + amount + ", currency=" + currency
                    + ", address='" + address + "', confidence=" + confidence + "}";
        }
    }

    private static final int MAX_MESSAGE = 2000;

    private static final String[] MARKERS = {
            "не забудь", "не забудьте", "не забыть", "напомни", "напомните", "напоминаю",
            "надо", "нужно", "нужен", "нужна", "нужны", "необходимо", "требуется",
            "сделай", "сделайте", "сделать", "купи", "купите", "купить", "позвони",
            "позвоните", "позвонить", "отправь", "отправьте", "отправить", "проверь",
            "проверьте", "проверить", "забери", "заберите", "забрать", "оплати", "оплатите",
            "оплатить", "подготовь", "подготовьте", "подготовить", "запиши", "запишите",
            "записать", "напиши", "напишите", "написать", "пришли", "пришлите", "прислать",
            "закажи", "закажите", "заказать", "забронируй", "забронируйте", "забронировать",
            "встретимся", "встретиться", "договорились", "обещаю", "обещал", "обещала",
            "сможешь", "можешь", "сходи", "сходите", "съезди", "уточни", "уточните", "реши",
            "решите", "приготовь", "приготовить", "помой", "помыть", "убери", "убрать",
            "почини", "починить", "переведи", "перевести", "скинь", "скинуть", "доделай",
            "доделать", "закончи", "закончить", "сдай", "сдать", "оформи", "оформить",
            "заполни", "заполнить", "задача", "задание", "поручение", "дедлайн", "срок",
            "не опаздывай", "не потеряй", "проконтролируй", "подтверди", "подтвердить",
            "куплю", "позвоню", "сделаю", "отправлю", "оплачу", "принесу", "заберу",
            "напишу", "пришлю", "проверю", "закажу", "подготовлю", "встречусь", "успею",
            "договорюсь", "скину", "переведу", "запишу", "забронирую", "оформлю", "сдам",
            "заполню", "доделаю", "закончу", "напомню", "i'll", "i will", "we will",
            "i'm going to", "we're going to",
            "need to", "have to", "has to", "must", "should", "don't forget", "do not forget",
            "remember to", "remind me", "please", "could you", "can you", "would you",
            "make sure", "let's", "buy", "call", "send", "pay", "check", "pick up", "submit",
            "book", "schedule", "deadline", "asap", "urgent", "todo", "to-do", "task",
            "don't be late", "follow up"};

    private static final String[] EVENT_NOUNS = {
            "встреча", "встречу", "созвон", "звонок", "перезвонить", "дедлайн", "срок",
            "оплата", "платёж", "платеж", "приём", "прием", "визит", "отъезд", "вылет",
            "поезд", "самолёт", "самолет", "поездка", "собеседование", "экзамен", "тест",
            "врач", "стоматолог", "доставка", "заказ", "бронь", "бронирование", "митинг",
            "meeting", "call", "deadline", "appointment", "flight", "interview", "exam"};

    private static final String[] URGENT_WORDS = {
            "срочно", "очень срочно", "срочный", "asap", "urgent", "немедленно", "критично",
            "прямо сейчас", "до конца дня", "сегодня же", "emergency", "критический"};

    private static final String[] IMPORTANT_WORDS = {
            "важно", "важный", "important", "дедлайн", "deadline", "не забудь", "не забыть",
            "обязательно", "must", "необходимо", "приоритет", "важная"};

    private static final String[] STRIP_PREFIX = {
            "не могли бы вы", "не мог бы ты", "не могли бы", "не мог бы", "будь добра",
            "будь добр", "будьте добры", "could you please", "can you please", "would you please",
            "do not forget to", "don't forget to", "do not forget", "don't forget",
            "remember to", "remind me to", "i need to", "we need to", "you need to",
            "please", "пожалуйста", "прошу", "напоминаю", "напомни мне", "напомни",
            "напомните", "не забудь", "не забудьте", "не забыть", "давай", "давайте",
            "можешь", "сможешь", "нужно", "надо", "нужен", "нужна", "нужны", "необходимо",
            "тебе", "мне", "нам", "вам", "я должен", "нам надо", "мне надо", "тебе надо",
            "тебе нужно", "мне нужно", "нам нужно", "про", "срочно", "очень срочно",
            "срочный", "важно", "urgent", "asap", "ок", "окей", "okay", "ok", "хорошо",
            "ладно", "я"};

    private static final String[] STRIP_SUFFIX = {
            "пожалуйста", "плиз", "pls", "please", "спасибо", "thanks", "thank you", "спс",
            "it's urgent", "it is urgent", "это срочно", "это важно", "срочно",
            "очень срочно", "asap", "urgent", "important", "важно", "не забудь",
            "не забудьте", "напомни"};

    private static final Set<String> ACKNOWLEDGEMENTS = new HashSet<>(Arrays.asList(
            "ок", "ok", "окей", "okey", "okay", "хорошо", "да", "нет", "ага", "угу", "спасибо",
            "thanks", "thank", "привет", "hi", "hello", "ладно", "согласен", "согласна",
            "понял", "поняла", "принято", "плюс", "супер", "отлично", "класс", "yes", "no",
            "sure", "fine", "great", "cool", "lol", "ха", "хаха"));

    private static final Set<String> SENTENCE_ABBREVIATIONS = new HashSet<>(Arrays.asList(
            "ул", "пр", "пер", "д", "кв", "корп", "стр", "оф", "г", "гор", "наб", "пл", "бул",
            "ш", "просп", "мкр", "руб", "коп", "тыс", "млн", "млрд", "др", "т", "е", "им",
            "проф", "акад", "рис", "см", "мин", "англ", "рус", "пн", "вт", "ср", "чт", "пт",
            "сб", "вс", "янв", "фев", "мар", "апр", "июн", "июл", "авг", "сен", "окт", "ноя",
            "дек", "mr", "mrs", "ms", "dr", "st", "jr", "sr", "inc", "ltd", "vs", "approx",
            "apt", "no", "e.g", "i.e", "etc"));

    private static final String[] NEGATIVE_PREFIX = {
            "не надо", "не нужно", "не стоит", "не буду", "не могу", "не хочу",
            "don't need", "no need", "not necessary", "не смогу", "не успею"};

    private TaskExtractor() {
    }

    public static List<Candidate> extract(String message, long nowMillis, TimeZone tz) {
        if (Strings.isBlank(message)) {
            return Collections.emptyList();
        }
        String source = message.length() > MAX_MESSAGE ? message.substring(0, MAX_MESSAGE) : message;
        TimeZone zone = tz == null ? TimeZone.getTimeZone("UTC") : tz;
        String lowerSource = Strings.lower(source);

        List<DateExtractor.Extracted> messageDates = DateExtractor.extract(source, nowMillis, zone);
        List<AmountExtractor.Money> messageAmounts = AmountExtractor.extract(source);
        List<AddressExtractor.Address> messageAddresses = AddressExtractor.extract(source);

        List<int[]> sentences = splitSentences(source);
        List<Candidate> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int index = 0; index < sentences.size(); index++) {
            int[] range = sentences.get(index);
            String sentence = source.substring(range[0], range[1]).trim();
            if (sentence.isEmpty() || isNoise(sentence)) {
                continue;
            }
            if (!containsAnyMarker(Strings.lower(sentence))) {
                continue;
            }
            String unit = sentence;
            List<DateExtractor.Extracted> unitDates = DateExtractor.extract(unit, nowMillis, zone);
            String title = cleanTitle(unit, unitDates);
            if ((title.length() < 3 || !hasLetter(title)) && index > 0) {
                // "Встреча завтра в 15:00. Не забудь!" - the marker sentence is contentless.
                String previous = source.substring(sentences.get(index - 1)[0],
                        sentences.get(index - 1)[1]).trim();
                if (!previous.isEmpty() && !isNoise(previous)) {
                    String merged = previous + " " + unit;
                    if (merged.length() <= MAX_MESSAGE) {
                        List<DateExtractor.Extracted> mergedDates =
                                DateExtractor.extract(merged, nowMillis, zone);
                        String mergedTitle = cleanTitle(merged, mergedDates);
                        if (mergedTitle.length() >= 3 && hasLetter(mergedTitle)) {
                            unit = merged;
                            unitDates = mergedDates;
                            title = mergedTitle;
                        }
                    }
                }
            }
            if (title.length() < 3 || !hasLetter(title)) {
                continue;
            }
            DateExtractor.Extracted due = bestDate(unitDates);
            if (due == null) {
                due = bestDate(messageDates);
            }
            List<AmountExtractor.Money> unitAmounts = AmountExtractor.extract(unit);
            AmountExtractor.Money money = unitAmounts.isEmpty()
                    ? (messageAmounts.isEmpty() ? null : messageAmounts.get(0))
                    : unitAmounts.get(0);
            String address = bestAddress(unit);
            if (address == null) {
                address = bestAddress(source);
            }
            int priority = priorityOf(unit);
            float confidence = 0.6f;
            if (due != null) {
                confidence += 0.15f;
            }
            if (money != null || address != null) {
                confidence += 0.1f;
            }
            if (priority > 0) {
                confidence += 0.05f;
            }
            if (confidence > 0.95f) {
                confidence = 0.95f;
            }
            Candidate candidate = new Candidate();
            candidate.title = title;
            candidate.sourceText = unit;
            candidate.dueMillis = due == null ? 0L : due.millis;
            candidate.hasTime = due != null && due.hasTime;
            candidate.priority = priority;
            candidate.amount = money == null ? null : Double.valueOf(money.value);
            candidate.currency = money == null ? "" : money.currency;
            candidate.address = address;
            candidate.confidence = confidence;
            String key = dedupeKey(title, candidate.dueMillis, zone);
            if (seen.add(key)) {
                result.add(candidate);
            }
        }
        // Event-only messages ("Встреча завтра в 15:00") are tasks too, but only as a fallback.
        if (result.isEmpty()) {
            for (int[] range : sentences) {
                String sentence = source.substring(range[0], range[1]).trim();
                if (sentence.isEmpty() || isNoise(sentence)
                        || !containsAny(Strings.lower(sentence), EVENT_NOUNS)) {
                    continue;
                }
                List<DateExtractor.Extracted> unitDates = DateExtractor.extract(sentence,
                        nowMillis, zone);
                DateExtractor.Extracted due = bestDate(unitDates);
                if (due == null) {
                    continue;
                }
                String title = cleanTitle(sentence, unitDates);
                if (title.length() < 3 || !hasLetter(title)) {
                    continue;
                }
                String address = bestAddress(sentence);
                if (address == null) {
                    address = bestAddress(source);
                }
                List<AmountExtractor.Money> unitAmounts = AmountExtractor.extract(sentence);
                AmountExtractor.Money money = unitAmounts.isEmpty() ? null : unitAmounts.get(0);
                Candidate candidate = new Candidate();
                candidate.title = title;
                candidate.sourceText = sentence;
                candidate.dueMillis = due.millis;
                candidate.hasTime = due.hasTime;
                candidate.priority = priorityOf(sentence);
                candidate.amount = money == null ? null : Double.valueOf(money.value);
                candidate.currency = money == null ? "" : money.currency;
                candidate.address = address;
                candidate.confidence = 0.5f;
                String key = dedupeKey(title, candidate.dueMillis, zone);
                if (seen.add(key)) {
                    result.add(candidate);
                }
                break;
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Convenience: first candidate or {@code null}. */
    public static Candidate first(String message, long nowMillis, TimeZone tz) {
        List<Candidate> all = extract(message, nowMillis, tz);
        return all.isEmpty() ? null : all.get(0);
    }

    // ------------------------------------------------------------------ internals

    private static DateExtractor.Extracted bestDate(List<DateExtractor.Extracted> dates) {
        return DateExtractor.best(dates);
    }

    private static String bestAddress(String text) {
        List<AddressExtractor.Address> addresses = AddressExtractor.extract(text);
        if (addresses.isEmpty()) {
            return null;
        }
        AddressExtractor.Address best = addresses.get(0);
        for (AddressExtractor.Address a : addresses) {
            if (a.confidence > best.confidence) {
                best = a;
            }
        }
        return best.confidence >= 0.6f ? best.text : null;
    }

    private static int priorityOf(String text) {
        String lower = Strings.lower(text);
        if (containsAny(lower, URGENT_WORDS)) {
            return PRIORITY_URGENT;
        }
        if (containsAny(lower, IMPORTANT_WORDS)) {
            return PRIORITY_NORMAL;
        }
        return PRIORITY_LOW;
    }

    private static boolean containsAnyMarker(String lower) {
        return containsAny(lower, MARKERS);
    }

    private static boolean containsAny(String lowerText, String[] phrases) {
        for (String phrase : phrases) {
            if (containsPhrase(lowerText, phrase)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsPhrase(String lowerText, String phrase) {
        String needle = Strings.lower(phrase);
        if (needle.isEmpty()) {
            return false;
        }
        int from = 0;
        while (true) {
            int i = lowerText.indexOf(needle, from);
            if (i < 0) {
                return false;
            }
            int end = i + needle.length();
            boolean leftOk = i == 0 || !isWordChar(lowerText.charAt(i - 1));
            boolean rightOk = end >= lowerText.length() || !isWordChar(lowerText.charAt(end));
            if (leftOk && rightOk) {
                return true;
            }
            from = i + 1;
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String cleanTitle(String unit, List<DateExtractor.Extracted> dates) {
        StringBuilder sb = new StringBuilder();
        List<DateExtractor.Extracted> sorted = new ArrayList<>(dates);
        Collections.sort(sorted, new Comparator<DateExtractor.Extracted>() {
            @Override
            public int compare(DateExtractor.Extracted a, DateExtractor.Extracted b) {
                return a.start == b.start ? 0 : (a.start < b.start ? -1 : 1);
            }
        });
        int cursor = 0;
        for (DateExtractor.Extracted e : sorted) {
            int start = Math.max(0, Math.min(e.start, unit.length()));
            int end = Math.max(start, Math.min(e.end, unit.length()));
            if (start < cursor) {
                continue;
            }
            sb.append(unit, cursor, start).append(' ');
            cursor = end;
        }
        if (cursor < unit.length()) {
            sb.append(unit, cursor, unit.length());
        }
        String title = fixPunctuationSpacing(Strings.normalizeSpace(sb.toString()));
        title = stripPhrases(title, STRIP_PREFIX, true);
        title = stripPhrases(title, STRIP_SUFFIX, false);
        title = trimPunctuation(title);
        if (title.isEmpty()) {
            return "";
        }
        char first = title.charAt(0);
        char upper = Character.toUpperCase(first);
        if (upper != first) {
            title = upper + title.substring(1);
        }
        return Strings.truncate(title, 120);
    }

    private static String stripPhrases(String input, String[] phrases, boolean prefix) {
        String result = input;
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 12) {
            changed = false;
            String lower = Strings.lower(result);
            for (String phrase : phrases) {
                String p = Strings.lower(phrase);
                int index;
                if (prefix) {
                    index = lower.startsWith(p) ? 0 : -1;
                    if (index == 0) {
                        int end = p.length();
                        if (end < lower.length() && isWordChar(lower.charAt(end))) {
                            index = -1;
                        }
                    }
                } else {
                    index = lower.lastIndexOf(p);
                    if (index >= 0) {
                        if (index > 0 && isWordChar(lower.charAt(index - 1))) {
                            index = -1;
                        }
                        if (index >= 0) {
                            for (int j = index + p.length(); j < lower.length(); j++) {
                                if (isWordChar(lower.charAt(j))) {
                                    index = -1;
                                    break;
                                }
                            }
                        }
                    }
                }
                if (index < 0) {
                    continue;
                }
                if (prefix) {
                    result = result.substring(p.length());
                } else {
                    result = result.substring(0, Math.max(0, index));
                }
                result = Strings.normalizeSpace(result);
                result = trimPunctuation(result);
                changed = true;
                break;
            }
        }
        return result;
    }

    /** Removes spaces before punctuation left over after date/amount span removal. */
    private static String fixPunctuationSpacing(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if ((c == ',' || c == '.' || c == '!' || c == '?' || c == ';' || c == ':')
                    && sb.length() > 0 && sb.charAt(sb.length() - 1) == ' ') {
                sb.setLength(sb.length() - 1);
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String trimPunctuation(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && isTrimChar(s.charAt(start))) {
            start++;
        }
        while (end > start && isTrimChar(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(start, end).trim();
    }

    private static boolean isTrimChar(char c) {
        if (Character.isWhitespace(c)) {
            return true;
        }
        switch (c) {
            case ',':
            case '.':
            case ';':
            case ':':
            case '!':
            case '?':
            case '-':
            case '\u2013':
            case '\u2014':
            case '"':
            case '\'':
            case '\u00AB':
            case '\u00BB':
            case '(':
            case ')':
            case '[':
            case ']':
            case '*':
            case '\u2026':
                return true;
            default:
                return false;
        }
    }

    private static boolean hasLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNoise(String sentence) {
        String lower = Strings.lower(Strings.normalizeSpace(sentence));
        if (lower.length() < 4) {
            return true;
        }
        for (String negative : NEGATIVE_PREFIX) {
            if (lower.startsWith(negative)) {
                return true;
            }
        }
        StringBuilder letters = new StringBuilder();
        boolean hasLetter = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                letters.append(c);
                hasLetter = true;
            }
        }
        if (!hasLetter) {
            return true;
        }
        return ACKNOWLEDGEMENTS.contains(letters.toString());
    }

    private static String dedupeKey(String title, long due, TimeZone tz) {
        StringBuilder sb = new StringBuilder();
        String lower = Strings.lower(title);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        long day = due <= 0 ? 0 : (due / 86400000L);
        return sb.toString() + "|" + day;
    }

    /** Sentence ranges; dotted dates, decimals and common abbreviations are not split. */
    private static List<int[]> splitSentences(String text) {
        List<int[]> result = new ArrayList<>();
        int start = 0;
        int length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            boolean boundary;
            if (c == '\n' || c == '!' || c == '?' || c == ';' || c == '|') {
                boundary = true;
            } else if (c == '.') {
                boundary = isSentenceDot(text, i);
            } else {
                boundary = false;
            }
            if (!boundary) {
                continue;
            }
            int end = i + 1;
            if (end > start) {
                result.add(new int[]{start, end});
            }
            start = end;
        }
        if (start < length) {
            result.add(new int[]{start, length});
        }
        if (result.isEmpty()) {
            result.add(new int[]{0, length});
        }
        return result;
    }

    private static boolean isSentenceDot(String text, int index) {
        if (index + 1 < text.length() && text.charAt(index + 1) == '.') {
            return false;
        }
        if (index > 0 && index + 1 < text.length()
                && Character.isDigit(text.charAt(index - 1))
                && Character.isDigit(text.charAt(index + 1))) {
            return false;
        }
        int next = index + 1;
        while (next < text.length() && (text.charAt(next) == ' ' || text.charAt(next) == '\t')) {
            next++;
        }
        if (next < text.length() && Character.isDigit(text.charAt(next))) {
            return false;
        }
        if (next < text.length() && Character.isLowerCase(text.charAt(next))) {
            return false;
        }
        int wordEnd = index;
        int wordStart = wordEnd;
        while (wordStart > 0 && wordStart > wordEnd - 8) {
            char c = text.charAt(wordStart - 1);
            if (Character.isLetter(c)) {
                wordStart--;
            } else {
                break;
            }
        }
        String word = Strings.trimLower(text.substring(wordStart, wordEnd));
        if (word.length() <= 1) {
            return false;
        }
        return !SENTENCE_ABBREVIATIONS.contains(word);
    }

    /** Lowercased first 60 characters, handy for tests and logs. */
    static String preview(String text) {
        return text == null ? "" : text.substring(0, Math.min(60, text.length()))
                .toLowerCase(Locale.ROOT);
    }
}
