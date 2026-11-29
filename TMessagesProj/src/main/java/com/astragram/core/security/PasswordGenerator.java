package com.astragram.core.security;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Password / passphrase generation and strength estimation.
 *
 * <p>Generation uses {@link SecureRandom} and guarantees, when the corresponding option is on,
 * that the result contains at least one character from every enabled class. The remaining
 * positions are filled from the merged alphabet and the whole result is shuffled, so class
 * positions are not predictable.</p>
 */
public final class PasswordGenerator {

    /** Generation parameters. Public mutable fields keep it Java-8 friendly. */
    public static final class Options {
        public int length = 20;
        public boolean upper = true;
        public boolean lower = true;
        public boolean digits = true;
        public boolean symbols = true;
        public boolean avoidAmbiguous = true;

        public Options() {
        }

        public Options(int length, boolean upper, boolean lower, boolean digits,
                boolean symbols, boolean avoidAmbiguous) {
            this.length = length;
            this.upper = upper;
            this.lower = lower;
            this.digits = digits;
            this.symbols = symbols;
            this.avoidAmbiguous = avoidAmbiguous;
        }

        public Options copy() {
            return new Options(length, upper, lower, digits, symbols, avoidAmbiguous);
        }
    }

    /** Human-readable strength estimate. */
    public static final class Strength {
        public final int score;
        public final String label;
        public final double bits;
        public final double crackTimeSeconds;

        public Strength(int score, String label, double bits, double crackTimeSeconds) {
            this.score = Math.max(0, Math.min(4, score));
            this.label = label == null ? "" : label;
            this.bits = bits;
            this.crackTimeSeconds = crackTimeSeconds;
        }

        public int score() {
            return score;
        }

        public String label() {
            return label;
        }

        public double bits() {
            return bits;
        }

        public double crackTimeSeconds() {
            return crackTimeSeconds;
        }

        @Override
        public String toString() {
            return label + " (" + score + "/4, " + Math.round(bits) + " бит)";
        }
    }

    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String DIGITS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?/|~";
    private static final String AMBIGUOUS = "0O1lI|`'\"{}[]()/\\";

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String[] WORDS = {
            "acorn", "agent", "alert", "alone", "anchor", "apple", "archer", "arrow", "august", "award",
            "bagel", "banana", "barley", "beach", "beaver", "biscuit", "blaze", "blossom", "border", "brave",
            "bright", "brush", "builder", "burrow", "cable", "camel", "candy", "capital", "card", "carve",
            "cedar", "cereal", "change", "cheese", "chief", "choir", "circus", "clean", "clock", "coach",
            "coffee", "color", "comic", "cookie", "corn", "cotton", "course", "crab", "crater", "cricket",
            "crow", "crystal", "curl", "custom", "dark", "day", "decade", "degree", "demand", "derby",
            "detour", "diesel", "dinosaur", "district", "dodge", "donkey", "double", "dragon", "drift", "drum",
            "dust", "earth", "edge", "elbow", "elevator", "empire", "engine", "entry", "error", "event",
            "exit", "fact", "fall", "farm", "favor", "fellow", "fever", "fill", "fine", "first",
            "fix", "flavor", "flock", "fluid", "fog", "foot", "fort", "found", "fresh", "fruit",
            "fur", "gallery", "garlic", "gear", "genuine", "girl", "glaze", "goal", "good", "gown",
            "grand", "grave", "greet", "ground", "guess", "gum", "half", "handle", "harp", "haven",
            "health", "heel", "herd", "high", "hire", "hold", "honey", "hope", "host", "hub",
            "hundred", "hurt", "icon", "impact", "inform", "insight", "island", "jacket", "jaw", "jewel",
            "journey", "jungle", "kayak", "key", "kind", "kitchen", "knife", "koala", "lack", "lamp",
            "lantern", "laugh", "layer", "lean", "lecture", "length", "level", "life", "lime", "liquid",
            "lizard", "lobster", "logic", "lunch", "main", "mango", "margin", "mason", "meal", "media",
            "menu", "merry", "method", "mind", "mist", "moment", "moose", "motel", "mouse", "mule",
            "mute", "narrow", "near", "nest", "next", "noodle", "novel", "oasis", "often", "opera",
            "organ", "owl", "paddle", "palm", "paper", "parrot", "patch", "pause", "peak", "people",
            "photo", "pier", "pioneer", "pizza", "plate", "plenty", "poem", "police", "porch", "potato",
            "praise", "price", "prize", "program", "protect", "pudding", "puppy", "quail", "queue", "quit",
            "rack", "rain", "range", "raven", "ready", "receive", "reduce", "region", "release", "remove",
            "repeat", "rescue", "respect", "return", "ribbon", "rifle", "risk", "robin", "role", "rope",
            "route", "rule", "safe", "salt", "sauce", "scale", "schedule", "score", "sea", "second",
            "seek", "send", "serve", "shadow", "share", "sheet", "shift", "shoe", "show", "shy",
            "sigma", "similar", "siren", "skate", "skirt", "slice", "small", "snack", "soap", "sofa",
            "solve", "sound", "spare", "speed", "spider", "spoke", "spring", "stadium", "stand", "stay",
            "steer", "still", "stop", "straight", "street", "student", "subject", "sudden", "sun", "support",
            "surprise", "swap", "swim", "system", "tail", "talk", "task", "team", "temple", "tent",
            "thank", "thick", "thorn", "throat", "thunder", "tile", "tire", "together", "tongue", "topic",
            "tour", "track", "trait", "treasure", "tribe", "truck", "try", "turkey", "twice", "ultra",
            "unique", "update", "usage", "vacant", "valve", "vast", "venture", "very", "victory", "violet",
            "vision", "vocal", "voyage", "wait", "walrus", "wash", "wave", "web", "welcome", "where",
            "wide", "willow", "wing", "wisdom", "wonder", "world", "wrist", "year", "yogurt", "zone"
    };

    /** Number of words available to {@link #passphrase(int, String, boolean, boolean)}. */
    public static final int WORDLIST_SIZE = WORDS.length;

    private static final String[] COMMON = {
            "123456", "123456789", "qwerty", "password", "111111", "12345678", "abc123",
            "1234567", "password1", "12345", "iloveyou", "admin", "welcome", "monkey",
            "dragon", "football", "letmein", "master", "sunshine", "qazwsx", "1234567890",
            "qwerty123", "1q2w3e4r", "123qwe", "000000", "654321", "superman", "batman",
            "\u0439\u0446\u0443\u043a\u0435\u043d", "\u043f\u0430\u0440\u043e\u043b\u044c",
            "\u043f\u0440\u0438\u0432\u0435\u0442", "\u043b\u044e\u0431\u043e\u0432\u044c"
    };

    private static final String[] SEQUENCES = {
            "0123", "1234", "2345", "3456", "4567", "5678", "6789", "abcd", "bcde", "cdef",
            "qwer", "wert", "asdf", "sdfg", "zxcv", "xcvb", "9876", "8765", "4321"
    };

    private PasswordGenerator() {
    }

    // ------------------------------------------------------------------ generation

    public static String generate(Options options) {
        Options o = options == null ? new Options() : options;
        int length = o.length;
        if (length < 1) {
            throw new IllegalArgumentException("Длина пароля должна быть положительной");
        }
        if (length > 4096) {
            throw new IllegalArgumentException("Слишком большая длина пароля");
        }

        List<String> classes = new ArrayList<String>(4);
        if (o.lower) {
            classes.add(filter(LOWER, o.avoidAmbiguous));
        }
        if (o.upper) {
            classes.add(filter(UPPER, o.avoidAmbiguous));
        }
        if (o.digits) {
            classes.add(filter(DIGITS, o.avoidAmbiguous));
        }
        if (o.symbols) {
            classes.add(filter(SYMBOLS, o.avoidAmbiguous));
        }
        if (classes.isEmpty()) {
            throw new IllegalArgumentException("Включите хотя бы один класс символов");
        }
        if (length < classes.size()) {
            throw new IllegalArgumentException("Длина меньше количества включённых классов символов");
        }

        StringBuilder pool = new StringBuilder();
        for (int i = 0; i < classes.size(); i++) {
            pool.append(classes.get(i));
        }
        if (pool.length() == 0) {
            throw new IllegalArgumentException("Пустой алфавит символов");
        }

        char[] out = new char[length];
        int pos = 0;
        for (int i = 0; i < classes.size(); i++) {
            String alphabet = classes.get(i);
            out[pos++] = alphabet.charAt(RANDOM.nextInt(alphabet.length()));
        }
        while (pos < length) {
            out[pos++] = pool.charAt(RANDOM.nextInt(pool.length()));
        }
        for (int i = length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = out[i];
            out[i] = out[j];
            out[j] = tmp;
        }
        return new String(out);
    }

    public static String passphrase(int words, String separator, boolean capitalize, boolean addDigits) {
        if (words < 1) {
            throw new IllegalArgumentException("Количество слов должно быть положительным");
        }
        if (words > 64) {
            throw new IllegalArgumentException("Слишком много слов в парольной фразе");
        }
        String sep = separator == null ? "-" : separator;
        List<String> picked = new ArrayList<String>(words);
        for (int i = 0; i < words; i++) {
            String word = WORDS[RANDOM.nextInt(WORDS.length)];
            if (capitalize) {
                word = Character.toUpperCase(word.charAt(0)) + word.substring(1);
            }
            picked.add(word);
        }
        if (addDigits) {
            int index = RANDOM.nextInt(picked.size());
            picked.set(index, picked.get(index) + RANDOM.nextInt(10));
        }
        StringBuilder sb = new StringBuilder(words * 8 + 4);
        for (int i = 0; i < picked.size(); i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(picked.get(i));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ entropy

    public static double entropyBits(Options options) {
        Options o = options == null ? new Options() : options;
        if (o.length <= 0) {
            return 0.0;
        }
        int pool = 0;
        if (o.lower) {
            pool += filter(LOWER, o.avoidAmbiguous).length();
        }
        if (o.upper) {
            pool += filter(UPPER, o.avoidAmbiguous).length();
        }
        if (o.digits) {
            pool += filter(DIGITS, o.avoidAmbiguous).length();
        }
        if (o.symbols) {
            pool += filter(SYMBOLS, o.avoidAmbiguous).length();
        }
        if (pool <= 1) {
            return 0.0;
        }
        return o.length * (Math.log(pool) / Math.log(2.0));
    }

    public static double passphraseEntropyBits(int words) {
        if (words <= 0) {
            return 0.0;
        }
        return words * (Math.log(WORDLIST_SIZE) / Math.log(2.0));
    }

    // ------------------------------------------------------------------ strength

    public static Strength strength(String password) {
        if (password == null || password.isEmpty()) {
            return new Strength(0, "Пустой пароль", 0.0, 0.0);
        }
        int length = password.length();
        boolean lower = false;
        boolean upper = false;
        boolean digit = false;
        boolean symbol = false;
        boolean other = false;
        int repeated = 0;
        char previous = 0;
        int run = 0;
        for (int i = 0; i < length; i++) {
            char c = password.charAt(i);
            if (c >= 'a' && c <= 'z') {
                lower = true;
                if (c == previous) {
                    run++;
                }
            } else if (c >= 'A' && c <= 'Z') {
                upper = true;
                if (c == previous) {
                    run++;
                }
            } else if (c >= '0' && c <= '9') {
                digit = true;
                if (c == previous) {
                    run++;
                }
            } else if (c < 0x80) {
                symbol = true;
                if (c == previous) {
                    run++;
                }
            } else {
                other = true;
                if (c == previous) {
                    run++;
                }
            }
            if (run >= 2) {
                repeated++;
            }
            previous = c;
        }

        int pool = 0;
        if (lower) {
            pool += 26;
        }
        if (upper) {
            pool += 26;
        }
        if (digit) {
            pool += 10;
        }
        if (symbol) {
            pool += 33;
        }
        if (other) {
            pool += 100;
        }
        if (pool <= 1) {
            pool = 1;
        }
        double bits = length * (Math.log(pool) / Math.log(2.0));

        String lowerPassword = password.toLowerCase(Locale.ROOT);
        boolean common = false;
        for (int i = 0; i < COMMON.length; i++) {
            if (lowerPassword.equals(COMMON[i])) {
                common = true;
                break;
            }
        }
        if (common) {
            bits = Math.min(bits, 12.0);
        } else {
            for (int i = 0; i < SEQUENCES.length; i++) {
                if (lowerPassword.contains(SEQUENCES[i])) {
                    bits *= 0.65;
                    break;
                }
            }
            if (password.length() >= 4 && isAllSame(password)) {
                bits *= 0.4;
            } else if (repeated > password.length() / 3) {
                bits *= 0.7;
            }
        }
        if (bits < 0) {
            bits = 0;
        }

        int score;
        if (bits < 28) {
            score = 0;
        } else if (bits < 40) {
            score = 1;
        } else if (bits < 60) {
            score = 2;
        } else if (bits < 80) {
            score = 3;
        } else {
            score = 4;
        }
        String[] labels = {"Очень слабый", "Слабый", "Средний", "Надёжный", "Очень надёжный"};
        return new Strength(score, labels[score], bits, crackTimeSeconds(bits));
    }

    /** Offline attack model: ~10^10 guesses per second. */
    public static double crackTimeSeconds(double bits) {
        if (bits <= 0) {
            return 0.0;
        }
        double capped = Math.min(bits, 1000.0);
        double guesses = Math.pow(2.0, capped);
        double seconds = guesses / 1.0e10;
        if (Double.isInfinite(seconds) || seconds > Double.MAX_VALUE / 2) {
            return Double.MAX_VALUE;
        }
        return seconds;
    }

    private static boolean isAllSame(String password) {
        char first = password.charAt(0);
        for (int i = 1; i < password.length(); i++) {
            if (password.charAt(i) != first) {
                return false;
            }
        }
        return password.length() > 1;
    }

    private static String filter(String alphabet, boolean avoidAmbiguous) {
        if (!avoidAmbiguous) {
            return alphabet;
        }
        StringBuilder sb = new StringBuilder(alphabet.length());
        for (int i = 0; i < alphabet.length(); i++) {
            char c = alphabet.charAt(i);
            if (AMBIGUOUS.indexOf(c) < 0) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
