package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic hashing embedder ("hashing trick") for short messages.
 *
 * <p>Features: lowercase tokens, light Russian/English stemming, stop-word removal and adjacent
 * token bigrams. Vectors are signed and L2-normalised, so {@link #cosine(float[], float[])} is a
 * regular cosine similarity in {@code [-1, 1]}.</p>
 */
public final class HashedEmbedder {

    public static final int MIN_DIMENSIONS = 64;
    public static final int MAX_DIMENSIONS = 1024;

    private static final float TOKEN_WEIGHT = 1.0f;
    private static final float BIGRAM_WEIGHT = 0.5f;

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "и", "в", "во", "не", "на", "что", "это", "как", "я", "ты", "он", "она", "мы",
            "вы", "они", "да", "нет", "для", "с", "со", "у", "к", "ко", "по", "из", "от",
            "до", "если", "то", "же", "бы", "ли", "а", "но", "или", "так", "там", "тут",
            "вот", "уже", "ещё", "еще", "был", "была", "было", "были", "быть", "есть",
            "очень", "просто", "себя", "свой", "своя", "своё", "свое", "этот", "эта",
            "эти", "тот", "та", "те", "при", "без", "над", "под", "о", "об", "про", "меня",
            "тебя", "его", "её", "ее", "их", "нам", "вам", "мне", "тебе",
            "the", "a", "an", "and", "or", "but", "is", "are", "was", "were", "be", "been",
            "to", "of", "in", "on", "at", "for", "with", "from", "by", "as", "it", "this",
            "that", "these", "those", "i", "you", "he", "she", "we", "they", "my", "your",
            "his", "her", "our", "their", "not", "no", "yes", "do", "does", "did", "have",
            "has", "had", "will", "would", "can", "could", "should", "very", "just", "so",
            "me", "him", "them", "us", "am", "its"
    ));

    private static final String[] RU_ENDINGS = {
            "иями", "ями", "ами", "ией", "иях", "ях", "ах", "ию", "ью", "ия", "ие", "ый",
            "ий", "ой", "ей", "ая", "яя", "ое", "ее", "ые", "ом", "ем", "ам", "ям",
            "ов", "ев", "ешь", "ишь", "ует", "уют", "ать", "ять", "ить", "еть", "ла", "ло",
            "ли", "ть", "ся", "сь", "у", "ю", "а", "я", "о", "е", "и", "ы", "ь"
    };

    private static final String[] EN_ENDINGS = {
            "ational", "ization", "ingly", "edly", "ment", "ness", "ing", "ers", "er", "est",
            "ied", "ed", "ly", "es", "s"
    };

    private final int dimensions;

    /** Creates an embedder; dimensions are clamped to {@code [64, 1024]}. */
    public HashedEmbedder(int dimensions) {
        this.dimensions = Math.max(MIN_DIMENSIONS, Math.min(MAX_DIMENSIONS, dimensions));
    }

    /** Configured vector size. */
    public int dimensions() {
        return dimensions;
    }

    /** Embeds the text into an L2-normalised vector. Empty input yields a zero vector. */
    public float[] embed(String text) {
        float[] vector = new float[dimensions];
        if (Strings.isBlank(text)) {
            return vector;
        }
        List<String> tokens = new ArrayList<>();
        for (String raw : Strings.words(text)) {
            if (raw.length() < 2 || STOP.contains(raw)) {
                continue;
            }
            boolean hasLetter = false;
            for (int i = 0; i < raw.length(); i++) {
                if (Character.isLetter(raw.charAt(i))) {
                    hasLetter = true;
                    break;
                }
            }
            if (!hasLetter) {
                continue;
            }
            String stem = stem(raw);
            if (!stem.isEmpty()) {
                tokens.add(stem);
            }
        }
        for (String token : tokens) {
            add(vector, token, TOKEN_WEIGHT);
        }
        for (int i = 0; i + 1 < tokens.size(); i++) {
            add(vector, tokens.get(i) + " " + tokens.get(i + 1), BIGRAM_WEIGHT);
        }
        double norm = 0;
        for (float value : vector) {
            norm += value * (double) value;
        }
        if (norm > 0) {
            float scale = (float) (1.0 / Math.sqrt(norm));
            for (int i = 0; i < vector.length; i++) {
                vector[i] *= scale;
            }
        }
        return vector;
    }

    /** Cosine similarity of two vectors. Mismatched or zero vectors produce {@code 0}. */
    public static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0;
        }
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * (double) b[i];
            normA += a[i] * (double) a[i];
            normB += b[i] * (double) b[i];
        }
        if (normA <= 0 || normB <= 0) {
            return 0;
        }
        double value = dot / (Math.sqrt(normA) * Math.sqrt(normB));
        if (value > 1) {
            return 1;
        }
        if (value < -1) {
            return -1;
        }
        return value;
    }

    // ------------------------------------------------------------------ internals

    private void add(float[] vector, String feature, float weight) {
        int hash = fnv1a(feature);
        int index = (hash & 0x7fffffff) % dimensions;
        float sign = (hash & 1) == 0 ? 1f : -1f;
        vector[index] += sign * weight;
    }

    private static int fnv1a(String value) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x01000193;
        }
        return hash;
    }

    /** Light stemmer; deliberately conservative so that short words stay intact. */
    static String stem(String word) {
        if (word == null || word.length() <= 3) {
            return word == null ? "" : word;
        }
        if (isCyrillicWord(word)) {
            for (String ending : RU_ENDINGS) {
                if (word.endsWith(ending) && word.length() - ending.length() >= 3) {
                    return word.substring(0, word.length() - ending.length());
                }
            }
            return word;
        }
        String lower = word.toLowerCase(Locale.ROOT);
        if (lower.length() >= 5 && lower.endsWith("ies")) {
            return normalizeEnStem(lower.substring(0, lower.length() - 3) + "y");
        }
        if (lower.length() >= 5 && lower.endsWith("ied")) {
            return normalizeEnStem(lower.substring(0, lower.length() - 3) + "y");
        }
        if (lower.length() >= 5 && lower.endsWith("sses")) {
            return normalizeEnStem(lower.substring(0, lower.length() - 2));
        }
        for (String ending : EN_ENDINGS) {
            if (!lower.endsWith(ending) || lower.length() - ending.length() < 3) {
                continue;
            }
            if ("s".equals(ending) && lower.endsWith("ss")) {
                continue;
            }
            String stem = lower.substring(0, lower.length() - ending.length());
            if (stem.length() > 3) {
                char last = stem.charAt(stem.length() - 1);
                char previous = stem.charAt(stem.length() - 2);
                if (last == previous && isConsonant(last) && last != 'l' && last != 's' && last != 'z') {
                    stem = stem.substring(0, stem.length() - 1);
                }
            }
            return normalizeEnStem(stem);
        }
        return normalizeEnStem(lower);
    }

    private static String normalizeEnStem(String stem) {
        if (stem.length() > 3 && stem.endsWith("e")) {
            stem = stem.substring(0, stem.length() - 1);
        }
        if (stem.length() > 3 && stem.endsWith("y")) {
            stem = stem.substring(0, stem.length() - 1) + "i";
        }
        return stem;
    }

    private static boolean isConsonant(char c) {
        return c != 'a' && c != 'e' && c != 'i' && c != 'o' && c != 'u' && c != 'y';
    }

    private static boolean isCyrillicWord(String word) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c >= '\u0400' && c <= '\u04ff') {
                return true;
            }
        }
        return false;
    }
}
