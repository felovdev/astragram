package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Local smart-reply suggester. Candidates are retrieved from the recent history by semantic
 * similarity and topped up with language/tone aware templates. No network involved.
 */
public final class SmartReplyEngine {

    /** A single suggested reply. */
    public static final class Suggestion {
        public final String text;
        public final double score;
        public final String source;

        public Suggestion(String text, double score, String source) {
            this.text = text == null ? "" : text;
            this.score = Math.max(0.0, Math.min(1.0, score));
            this.source = source == null ? "" : source;
        }
    }

    private static final Set<String> FILLERS = new HashSet<>(Arrays.asList(
            "ок", "ok", "окей", "okay", "ага", "угу", "да", "нет", "ладно", "ясно", "понятно",
            "спасибо", "привет", "hi", "hello", "лол", "lol", "ахах", "ахаха", "ха", "хаха",
            "хм", "ммм", "мм", "ну", "+", "-", "1", "2", "3", "стикер", "sticker"
    ));

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "и", "в", "не", "на", "что", "это", "как", "я", "ты", "он", "она", "мы", "вы",
            "они", "да", "нет", "для", "с", "у", "к", "по", "из", "от", "до", "то", "же",
            "ли", "а", "но", "или", "так", "там", "тут", "вот", "уже", "ещё", "еще", "быть",
            "есть", "очень", "просто", "the", "a", "an", "and", "or", "but", "is", "are",
            "was", "were", "be", "to", "of", "in", "on", "at", "for", "with", "from", "by",
            "as", "it", "this", "that", "i", "you", "he", "she", "we", "they", "my", "your",
            "not", "no", "yes", "do", "does", "did", "have", "has", "had", "will", "would",
            "can", "could", "should"
    ));

    private static final String[] QUESTION_WORDS_RU = {
            "как", "что", "почему", "когда", "где", "кто", "можно", "сможешь", "будешь",
            "есть", "сколько", "какой", "какая", "какие"
    };

    private static final String[] QUESTION_WORDS_EN = {
            "what", "why", "when", "where", "who", "how", "can", "could", "will", "would",
            "is", "are", "do", "does", "did", "should"
    };

    private SmartReplyEngine() {
    }

    /**
     * Returns up to {@code limit} suggestions for the incoming message.
     *
     * @param incoming text of the message that needs an answer
     * @param history  recent messages of the chat (any speaker), may be {@code null}
     * @param limit    desired number of suggestions (clamped to 1..10, default 3)
     */
    public static List<Suggestion> suggest(String incoming, List<String> history, int limit) {
        if (Strings.isBlank(incoming)) {
            return Collections.emptyList();
        }
        int max = limit <= 0 ? 3 : Math.min(limit, 100);
        LanguageDetector.Lang detected = LanguageDetector.detect(incoming);
        boolean ru;
        if (detected == LanguageDetector.Lang.EN) {
            ru = false;
        } else if (detected == LanguageDetector.Lang.UNKNOWN) {
            ru = Strings.containsCyrillic(incoming);
        } else {
            ru = true;
        }
        ToneAnalyzer.Tone tone = ToneAnalyzer.analyze(incoming).tone;
        HashedEmbedder embedder = new HashedEmbedder(256);
        float[] incomingVector = embedder.embed(incoming);
        String incomingKey = normalize(incoming);

        List<Suggestion> pool = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (history != null) {
            for (String raw : history) {
                if (Strings.isBlank(raw)) {
                    continue;
                }
                String candidate = raw.trim();
                if (candidate.length() < 3 || candidate.length() > 240) {
                    continue;
                }
                String key = normalize(candidate);
                if (key.equals(incomingKey) || seen.contains(key) || isNoise(candidate)) {
                    continue;
                }
                float[] candidateVector = embedder.embed(candidate);
                double similarity = HashedEmbedder.cosine(incomingVector, candidateVector);
                double overlap = overlap(incoming, candidate);
                if (similarity < 0.05 && overlap < 0.2) {
                    continue;
                }
                double score = 0.7 * similarity + 0.2 * overlap + lengthBonus(candidate);
                score = Math.max(0.05, Math.min(0.92, score));
                seen.add(key);
                pool.add(new Suggestion(candidate, score, "history"));
            }
        }

        double templateScore = 0.34;
        for (String template : templates(ru, tone, incoming)) {
            String key = normalize(template);
            if (seen.contains(key)) {
                continue;
            }
            seen.add(key);
            pool.add(new Suggestion(template, templateScore, "template"));
            templateScore = Math.max(0.18, templateScore - 0.03);
        }

        Collections.sort(pool, new Comparator<Suggestion>() {
            @Override
            public int compare(Suggestion a, Suggestion b) {
                int byScore = Double.compare(b.score, a.score);
                if (byScore != 0) {
                    return byScore;
                }
                return a.text.compareTo(b.text);
            }
        });
        if (pool.size() > max) {
            pool = new ArrayList<>(pool.subList(0, max));
        }
        return Collections.unmodifiableList(pool);
    }

    // ------------------------------------------------------------------ templates

    private static List<String> templates(boolean ru, ToneAnalyzer.Tone tone, String incoming) {
        List<String> out = new ArrayList<>();
        boolean question = isQuestion(incoming);
        boolean greeting = isGreeting(incoming);
        boolean thanks = isThanks(incoming);
        if (tone == ToneAnalyzer.Tone.THREATENING || tone == ToneAnalyzer.Tone.AGGRESSIVE) {
            if (ru) {
                out.add("Давай спокойно обсудим.");
                out.add("Я не хочу ссориться — давай по делу.");
                out.add("Понимаю, что ты злишься. Что случилось?");
            } else {
                out.add("Let's keep it calm.");
                out.add("I don't want to argue — let's stick to the point.");
                out.add("I can see you're upset. What happened?");
            }
            return out;
        }
        if (greeting) {
            if (ru) {
                out.add("Привет! Как дела?");
                out.add("Привет, рад тебя слышать.");
            } else {
                out.add("Hi! How are you?");
                out.add("Hey, good to hear from you.");
            }
            return out;
        }
        if (thanks) {
            if (ru) {
                out.add("Пожалуйста!");
                out.add("Рад помочь.");
            } else {
                out.add("You're welcome!");
                out.add("Glad I could help.");
            }
            return out;
        }
        if (tone == ToneAnalyzer.Tone.SAD) {
            if (ru) {
                out.add("Держись, я рядом.");
                out.add("Хочешь поговорить об этом?");
            } else {
                out.add("I'm here for you.");
                out.add("Want to talk about it?");
            }
            return out;
        }
        if (question) {
            if (ru) {
                out.add("Уточни, пожалуйста, детали.");
                out.add("Не совсем понял — можешь объяснить?");
                out.add("Хорошо, давай так и сделаем.");
            } else {
                out.add("Could you clarify the details?");
                out.add("I'm not sure I follow — can you explain?");
                out.add("Okay, let's do that.");
            }
            return out;
        }
        if (ru) {
            out.add("Хорошо, договорились.");
            out.add("Согласен, давай так и сделаем.");
            out.add("Уточни, пожалуйста, детали.");
            out.add("Давай обсудим это позже.");
        } else {
            out.add("Sounds good, let's do it.");
            out.add("Agreed, I'm in.");
            out.add("Could you clarify the details?");
            out.add("Let's discuss it later.");
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private static boolean isQuestion(String text) {
        String trimmed = text.trim();
        if (trimmed.endsWith("?")) {
            return true;
        }
        List<String> words = Strings.words(trimmed);
        if (words.isEmpty()) {
            return false;
        }
        String first = words.get(0);
        for (String word : QUESTION_WORDS_RU) {
            if (word.equals(first)) {
                return true;
            }
        }
        for (String word : QUESTION_WORDS_EN) {
            if (word.equals(first)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGreeting(String text) {
        String lower = text.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("привет") || lower.startsWith("здравствуй")
                || lower.startsWith("добрый день") || lower.startsWith("доброе утро")
                || lower.startsWith("добрый вечер") || lower.startsWith("hello")
                || lower.startsWith("hi ") || lower.equals("hi") || lower.startsWith("hey")) {
            return true;
        }
        List<String> words = Strings.words(lower);
        return !words.isEmpty() && ("привет".equals(words.get(0)) || "hello".equals(words.get(0))
                || "hi".equals(words.get(0)) || "hey".equals(words.get(0)));
    }

    private static boolean isThanks(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("спасибо") || lower.contains("благодарю")
                || lower.contains("thanks") || lower.contains("thank you");
    }

    private static boolean isNoise(String text) {
        String trimmed = text.trim();
        if (trimmed.length() < 3) {
            return true;
        }
        if (trimmed.startsWith("/")) {
            return true;
        }
        if ((trimmed.startsWith("<") && trimmed.endsWith(">"))
                || trimmed.startsWith("http://") || trimmed.startsWith("https://")
                || trimmed.startsWith("www.")) {
            return true;
        }
        List<String> words = Strings.words(trimmed);
        if (words.isEmpty()) {
            return true;
        }
        boolean allFillers = true;
        for (String word : words) {
            if (!FILLERS.contains(word)) {
                allFillers = false;
                break;
            }
        }
        return allFillers;
    }

    private static double overlap(String a, String b) {
        Set<String> setA = contentWords(a);
        Set<String> setB = contentWords(b);
        if (setA.isEmpty() || setB.isEmpty()) {
            return 0;
        }
        int intersection = 0;
        for (String word : setA) {
            if (setB.contains(word)) {
                intersection++;
            }
        }
        int union = setA.size() + setB.size() - intersection;
        return union == 0 ? 0 : intersection / (double) union;
    }

    private static Set<String> contentWords(String text) {
        Set<String> result = new HashSet<>();
        for (String word : Strings.words(text)) {
            if (word.length() >= 3 && !STOP.contains(word) && !FILLERS.contains(word)) {
                result.add(word);
            }
        }
        return result;
    }

    private static double lengthBonus(String candidate) {
        if (candidate.length() <= 80) {
            return 0.08;
        }
        if (candidate.length() <= 140) {
            return 0.04;
        }
        return 0;
    }

    private static String normalize(String text) {
        return Strings.normalizeSpace(text == null ? "" : text).toLowerCase(Locale.ROOT);
    }
}
