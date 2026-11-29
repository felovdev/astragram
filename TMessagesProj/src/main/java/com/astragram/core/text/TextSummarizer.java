package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Extractive summariser built on a light TF-IDF / TextRank hybrid with MMR re-ranking.
 *
 * <p>The implementation is deterministic, dependency-free and tuned for chat messages in Russian
 * and English. Short dialogues (two sentences or fewer) are returned as-is.</p>
 */
public final class TextSummarizer {

    /** Summariser knobs. Fields are public for easy configuration from settings code. */
    public static final class Options {
        public int maxSentences = 5;
        public double maxRatio = 0.35;
        public boolean keepQuotes = true;
        public String language = "auto";
        public int minSentenceChars = 12;

        public Options() {
        }
    }

    /** Result of summarisation. */
    public static final class Result {
        public final String summary;
        public final List<String> keySentences;
        public final List<String> keywords;
        public final double compressionRatio;
        public final boolean extractive;

        public Result(String summary, List<String> keySentences, List<String> keywords,
                      double compressionRatio, boolean extractive) {
            this.summary = summary == null ? "" : summary;
            this.keySentences = immutableCopy(keySentences);
            this.keywords = immutableCopy(keywords);
            this.compressionRatio = Math.max(0.0, Math.min(1.0, compressionRatio));
            this.extractive = extractive;
        }
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "и", "в", "во", "не", "на", "что", "это", "как", "я", "ты", "он", "она", "мы",
            "вы", "они", "да", "нет", "для", "с", "со", "у", "к", "ко", "по", "из", "от",
            "до", "если", "то", "же", "бы", "ли", "а", "но", "или", "так", "там", "тут",
            "вот", "уже", "ещё", "еще", "был", "была", "было", "были", "быть", "есть",
            "очень", "просто", "себя", "свой", "своя", "своё", "свое", "этот", "эта",
            "эти", "тот", "та", "те", "при", "без", "над", "под", "о", "об", "про",
            "the", "a", "an", "and", "or", "but", "is", "are", "was", "were", "be", "been",
            "to", "of", "in", "on", "at", "for", "with", "from", "by", "as", "it", "this",
            "that", "these", "those", "i", "you", "he", "she", "we", "they", "my", "your",
            "his", "her", "our", "their", "not", "no", "yes", "do", "does", "did", "have",
            "has", "had", "will", "would", "can", "could", "should", "very", "just", "so"
    ));

    private static final Set<String> FILLERS = new HashSet<>(Arrays.asList(
            "ок", "ok", "окей", "okay", "ага", "угу", "да", "нет", "ладно", "ясно", "понятно",
            "спасибо", "привет", "hi", "hello", "лол", "lol", "ахах", "ахаха", "ха", "хаха",
            "хм", "ммм", "мм", "ну", "вот", "эх", "упс", "+", "-", "1", "2", "3", "5",
            "стикер", "sticker", "фото", "photo", "видео", "video", "голосовое", "voice"
    ));

    private static final int TEXT_RANK_ITERATIONS = 20;
    private static final double DAMPING = 0.85;
    private static final int MAX_KEYWORDS = 8;

    private TextSummarizer() {
    }

    /** Summarises a plain text (several sentences). Never throws. */
    public static Result summarize(String text, Options options) {
        Options opts = sanitize(options);
        String original = text == null ? "" : text.trim();
        if (original.isEmpty()) {
            return emptyResult();
        }
        List<String> sentences = new ArrayList<>();
        for (String sentence : Strings.sentences(original)) {
            if (Strings.notBlank(sentence)) {
                sentences.add(sentence.trim());
            }
        }
        if (sentences.isEmpty()) {
            sentences.add(original);
        }
        if (sentences.size() <= 2) {
            return trivial(original, sentences);
        }
        List<String> candidates = new ArrayList<>();
        for (String sentence : sentences) {
            if (meaningful(sentence, opts)) {
                candidates.add(sentence);
            }
        }
        if (candidates.size() <= 1) {
            return trivial(original, sentences);
        }
        return summarizeCandidates(original, candidates, opts);
    }

    /** Summarises a dialogue: short fillers, stickers and "+" messages are dropped first. */
    public static Result summarizeMessages(List<String> messages, Options options) {
        if (messages == null || messages.isEmpty()) {
            return emptyResult();
        }
        List<String> cleaned = new ArrayList<>();
        for (String message : messages) {
            if (Strings.isBlank(message)) {
                continue;
            }
            String trimmed = message.trim();
            if (trimmed.length() <= 2) {
                continue;
            }
            List<String> words = Strings.words(trimmed);
            if (words.isEmpty()) {
                continue;
            }
            boolean allFillers = true;
            for (String word : words) {
                if (!FILLERS.contains(word)) {
                    allFillers = false;
                    break;
                }
            }
            if (allFillers) {
                continue;
            }
            if (trimmed.startsWith("<") && trimmed.endsWith(">")) {
                continue;
            }
            cleaned.add(trimmed);
        }
        if (cleaned.isEmpty()) {
            return emptyResult();
        }
        String joined = Strings.join(cleaned, "\n");
        return summarize(joined, options);
    }

    // ------------------------------------------------------------------ scoring

    private static Result summarizeCandidates(String original, List<String> candidates, Options opts) {
        int n = candidates.size();
        List<Map<String, Integer>> termFreq = new ArrayList<>();
        List<List<String>> contentWords = new ArrayList<>();
        Map<String, Integer> documentFrequency = new HashMap<>();
        for (String sentence : candidates) {
            Map<String, Integer> tf = new LinkedHashMap<>();
            List<String> content = new ArrayList<>();
            for (String word : Strings.words(sentence)) {
                if (!isContentWord(word)) {
                    continue;
                }
                Integer old = tf.get(word);
                tf.put(word, old == null ? 1 : old + 1);
                content.add(word);
            }
            termFreq.add(tf);
            contentWords.add(content);
            for (String term : tf.keySet()) {
                Integer old = documentFrequency.get(term);
                documentFrequency.put(term, old == null ? 1 : old + 1);
            }
        }

        double[] tfIdf = new double[n];
        for (int i = 0; i < n; i++) {
            Map<String, Integer> tf = termFreq.get(i);
            double score = 0;
            for (Map.Entry<String, Integer> entry : tf.entrySet()) {
                int df = documentFrequency.containsKey(entry.getKey()) ? documentFrequency.get(entry.getKey()) : 1;
                double idf = Math.log(1.0 + n / (double) df);
                score += entry.getValue() * idf;
            }
            double length = Math.sqrt(Math.max(1, contentWords.get(i).size()));
            tfIdf[i] = score / length;
        }

        double[][] similarity = new double[n][n];
        double[] rowSum = new double[n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i == j) {
                    continue;
                }
                double sim = jaccard(contentWords.get(i), contentWords.get(j));
                similarity[i][j] = sim;
                rowSum[i] += sim;
            }
        }

        double[] textRank = new double[n];
        Arrays.fill(textRank, 1.0 / n);
        for (int iteration = 0; iteration < TEXT_RANK_ITERATIONS; iteration++) {
            double[] next = new double[n];
            for (int i = 0; i < n; i++) {
                double sum = 0;
                for (int j = 0; j < n; j++) {
                    if (i == j || rowSum[j] <= 0) {
                        continue;
                    }
                    sum += similarity[j][i] / rowSum[j] * textRank[j];
                }
                next[i] = (1.0 - DAMPING) / n + DAMPING * sum;
            }
            textRank = next;
        }

        double[] normalizedTfIdf = normalize(tfIdf);
        double[] normalizedRank = normalize(textRank);

        double[] combined = new double[n];
        for (int i = 0; i < n; i++) {
            double score = 0.55 * normalizedTfIdf[i] + 0.35 * normalizedRank[i];
            if (i == 0) {
                score += 0.12;
            } else if (i == n - 1) {
                score += 0.06;
            }
            if (opts.keepQuotes && containsQuote(candidates.get(i))) {
                score += 0.05;
            }
            int length = contentWords.get(i).size();
            if (length > 45 || length < 4) {
                score -= 0.05;
            }
            combined[i] = score;
        }

        int target = Math.min(opts.maxSentences,
                Math.max(1, (int) Math.ceil(n * opts.maxRatio)));
        boolean[] selected = new boolean[n];
        List<Integer> chosen = new ArrayList<>();
        for (int step = 0; step < target; step++) {
            int bestIndex = -1;
            double bestValue = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < n; i++) {
                if (selected[i]) {
                    continue;
                }
                double maxSimilarity = 0;
                for (Integer picked : chosen) {
                    maxSimilarity = Math.max(maxSimilarity, similarity[i][picked]);
                }
                double value = 0.75 * combined[i] - 0.25 * maxSimilarity;
                if (value > bestValue + 1e-12
                        || (Math.abs(value - bestValue) <= 1e-12 && (bestIndex < 0 || i < bestIndex))) {
                    bestValue = value;
                    bestIndex = i;
                }
            }
            if (bestIndex < 0) {
                break;
            }
            selected[bestIndex] = true;
            chosen.add(bestIndex);
        }
        Collections.sort(chosen);

        List<String> keySentences = new ArrayList<>();
        StringBuilder summary = new StringBuilder();
        for (Integer index : chosen) {
            if (summary.length() > 0) {
                summary.append(' ');
            }
            summary.append(candidates.get(index));
            keySentences.add(candidates.get(index));
        }
        String summaryText = summary.toString();
        double ratio = original.isEmpty() ? 0 : summaryText.length() / (double) original.length();
        List<String> keywords = keywords(candidates);
        return new Result(summaryText, keySentences, keywords, ratio, true);
    }

    private static List<String> keywords(List<String> sentences) {
        Map<String, Integer> tf = new LinkedHashMap<>();
        Map<String, Integer> firstPosition = new LinkedHashMap<>();
        Map<String, Integer> df = new HashMap<>();
        int position = 0;
        for (String sentence : sentences) {
            Set<String> seen = new HashSet<>();
            for (String word : Strings.words(sentence)) {
                if (!isContentWord(word)) {
                    continue;
                }
                Integer old = tf.get(word);
                tf.put(word, old == null ? 1 : old + 1);
                if (!firstPosition.containsKey(word)) {
                    firstPosition.put(word, position);
                }
                if (seen.add(word)) {
                    Integer oldDf = df.get(word);
                    df.put(word, oldDf == null ? 1 : oldDf + 1);
                }
                position++;
            }
        }
        int total = Math.max(1, sentences.size());
        List<KeywordScore> scores = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : tf.entrySet()) {
            String term = entry.getKey();
            double idf = Math.log(1.0 + total / (double) df.get(term));
            double score = entry.getValue() * idf;
            Integer first = firstPosition.get(term);
            scores.add(new KeywordScore(term, score, first == null ? Integer.MAX_VALUE : first));
        }
        Collections.sort(scores, new Comparator<KeywordScore>() {
            @Override
            public int compare(KeywordScore a, KeywordScore b) {
                int byScore = Double.compare(b.score, a.score);
                if (byScore != 0) {
                    return byScore;
                }
                if (a.firstPosition != b.firstPosition) {
                    return a.firstPosition < b.firstPosition ? -1 : 1;
                }
                return a.term.compareTo(b.term);
            }
        });
        List<String> result = new ArrayList<>();
        for (KeywordScore score : scores) {
            if (result.size() >= MAX_KEYWORDS) {
                break;
            }
            result.add(score.term);
        }
        return result;
    }

    private static Result trivial(String original, List<String> sentences) {
        List<String> keys = new ArrayList<>();
        for (String sentence : sentences) {
            if (Strings.notBlank(sentence)) {
                keys.add(sentence.trim());
            }
        }
        List<String> keywords = keywords(keys);
        double ratio = original.isEmpty() ? 0 : 1.0;
        return new Result(original, keys, keywords, ratio, true);
    }

    private static Result emptyResult() {
        return new Result("", Collections.<String>emptyList(), Collections.<String>emptyList(), 0, true);
    }

    // ------------------------------------------------------------------ helpers

    private static boolean meaningful(String sentence, Options opts) {
        if (Strings.isBlank(sentence)) {
            return false;
        }
        String trimmed = sentence.trim();
        if (trimmed.length() < opts.minSentenceChars) {
            return false;
        }
        List<String> words = Strings.words(trimmed);
        if (words.isEmpty()) {
            return false;
        }
        if (words.size() < 2 && trimmed.length() < 20) {
            return false;
        }
        boolean allFillers = true;
        for (String word : words) {
            if (!FILLERS.contains(word)) {
                allFillers = false;
                break;
            }
        }
        return !allFillers;
    }

    private static boolean isContentWord(String word) {
        if (word.length() < 3) {
            return false;
        }
        if (STOP.contains(word) || FILLERS.contains(word)) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            if (Character.isLetter(word.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static double jaccard(List<String> a, List<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> setA = new HashSet<>(a);
        Set<String> setB = new HashSet<>(b);
        int intersection = 0;
        for (String value : setA) {
            if (setB.contains(value)) {
                intersection++;
            }
        }
        int union = setA.size() + setB.size() - intersection;
        return union == 0 ? 0 : intersection / (double) union;
    }

    private static double[] normalize(double[] values) {
        double[] result = new double[values.length];
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (double value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        if (max - min < 1e-12) {
            Arrays.fill(result, 0.5);
            return result;
        }
        for (int i = 0; i < values.length; i++) {
            result[i] = (values[i] - min) / (max - min);
        }
        return result;
    }

    private static boolean containsQuote(String sentence) {
        return sentence.indexOf('"') >= 0 || sentence.indexOf('\u00ab') >= 0
                || sentence.indexOf('\u00bb') >= 0 || sentence.indexOf('\u201c') >= 0
                || sentence.indexOf('\u201d') >= 0;
    }

    private static Options sanitize(Options options) {
        Options source = options == null ? new Options() : options;
        Options result = new Options();
        result.maxSentences = Math.max(1, Math.min(30, source.maxSentences));
        result.maxRatio = Math.max(0.05, Math.min(1.0, source.maxRatio));
        result.keepQuotes = source.keepQuotes;
        result.language = Strings.isBlank(source.language) ? "auto" : source.language.trim().toLowerCase(Locale.ROOT);
        result.minSentenceChars = Math.max(0, Math.min(300, source.minSentenceChars));
        return result;
    }

    private static List<String> immutableCopy(List<String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(source));
    }

    private static final class KeywordScore {
        final String term;
        final double score;
        final int firstPosition;

        KeywordScore(String term, double score, int firstPosition) {
            this.term = term;
            this.score = score;
            this.firstPosition = firstPosition;
        }
    }
}
