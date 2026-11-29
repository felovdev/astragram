package com.astragram.core.analytics;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline spam heuristics for an incoming message plus a short slice of chat history.
 *
 * <p>Signals: repeated / near-repeated messages, link and mention density, emoji flood,
 * forwarded flag, freshly created account, ALL CAPS and advertising vocabulary. Every signal
 * adds to a bounded score; the message is spam when the score reaches
 * {@link #SPAM_THRESHOLD}. Reasons are human readable and Russian, matching the rest of the
 * astraGram UI.</p>
 */
public final class SpamDetector {

    /** Score at or above this value marks a message as spam. */
    public static final double SPAM_THRESHOLD = 0.6;

    private static final int MAX_HISTORY = 50;
    private static final int MAX_TEXT = 4000;

    private static final Pattern LINK_PATTERN = Pattern.compile(
            "(?iu)(https?://|www\\.|t\\.me/|telegram\\.me/"
                    + "|\\b[a-z0-9][a-z0-9-]{0,62}\\.(com|ru|net|org|io|me|xyz|top|info|biz"
                    + "|site|online|app|dev)\\b)");

    private static final Pattern MENTION_PATTERN = Pattern.compile("@[A-Za-z0-9_]{3,}");

    private static final String[] AD_KEYWORDS = {
            "заработок", "заработать", "казино", "ставки", "крипт", "биткоин", "инвестиц",
            "подписывайся", "подпишись", "промокод", "скидка", "бесплатно", "выигрыш", "приз",
            "розыгрыш", "успей", "только сегодня", "гарантированно", "пассивный доход",
            "телеграм-канал", "переходи по ссылке",
            "crypto", "casino", "betting", "invest", "promo", "giveaway", "free money",
            "click here", "subscribe", "limited offer", "earn money", "passive income",
            "guaranteed", "bitcoin"
    };

    private SpamDetector() {
    }

    /** Spam verdict. Reasons are non-null, deterministic and ordered by signal strength. */
    public static final class Result {
        public final double score;
        public final List<String> reasons;
        public final boolean spam;

        Result(double score, List<String> reasons, boolean spam) {
            this.score = clamp01(score);
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
            this.spam = spam;
        }
    }

    /**
     * @param recentMessages last messages of the chat, oldest first; may be {@code null}
     * @param text           incoming message
     * @param forwarded      whether the message is a forward
     * @param newAccount     whether the sender account was created recently
     */
    public static Result analyze(List<String> recentMessages, String text, boolean forwarded,
                                 boolean newAccount) {
        List<String> reasons = new ArrayList<>();
        if (text == null) {
            return new Result(0.0, reasons, false);
        }
        String raw = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        String normalized = normalize(raw);

        int repeats = 0;
        boolean nearDuplicate = false;
        if (recentMessages != null) {
            int from = Math.max(0, recentMessages.size() - MAX_HISTORY);
            for (int i = from; i < recentMessages.size(); i++) {
                String other = normalize(recentMessages.get(i));
                if (other.isEmpty()) {
                    continue;
                }
                if (other.equals(normalized)) {
                    repeats++;
                } else if (!nearDuplicate && isNearDuplicate(other, normalized)) {
                    nearDuplicate = true;
                }
            }
        }

        int links = countMatches(LINK_PATTERN, raw);
        int mentions = countMatches(MENTION_PATTERN, raw);
        double emojiRatio = emojiRatio(raw);
        double capsRatio = capsRatio(raw);
        int letters = letterCount(raw);

        double score = 0.0;
        if (repeats >= 1) {
            score += 0.30;
            reasons.add("Повтор уже отправленного сообщения");
        }
        if (repeats >= 2) {
            score += 0.10;
            reasons.add("Сообщение повторялось несколько раз");
        }
        if (nearDuplicate) {
            score += 0.15;
            reasons.add("Похожее сообщение уже было в чате");
        }
        if (links >= 1) {
            score += 0.25;
            reasons.add(links == 1 ? "Содержит ссылку" : "Содержит несколько ссылок");
        }
        if (links >= 2) {
            score += 0.20;
        }
        if (mentions >= 3) {
            score += 0.15;
            reasons.add("Массовые упоминания пользователей");
        }
        if (links >= 1 && mentions >= 1) {
            score += 0.10;
            reasons.add("Ссылка вместе с упоминанием");
        }
        if (emojiRatio >= 0.5) {
            score += 0.30;
            reasons.add("Слишком много эмодзи");
        } else if (emojiRatio >= 0.25) {
            score += 0.18;
            reasons.add("Много эмодзи");
        }
        if (forwarded) {
            score += 0.22;
            reasons.add("Пересланное сообщение");
        }
        if (newAccount) {
            score += 0.20;
            reasons.add("Новый аккаунт отправителя");
        }
        if (letters >= 8 && capsRatio >= 0.6) {
            score += 0.15;
            reasons.add("Текст написан капсом");
        }

        String lower = raw.toLowerCase(Locale.ROOT);
        List<String> adHits = new ArrayList<>();
        for (String keyword : AD_KEYWORDS) {
            if (lower.contains(keyword)) {
                adHits.add(keyword);
            }
        }
        if (!adHits.isEmpty()) {
            score += Math.min(0.30, 0.10 * adHits.size());
            reasons.add("Рекламные слова: " + Strings.join(adHits, ", "));
            if (links >= 1) {
                score += 0.15;
                reasons.add("Рекламное сообщение со ссылкой");
            }
        }

        score = clamp01(score);
        return new Result(score, reasons, score >= SPAM_THRESHOLD);
    }

    /* --------------------------------------------------------------- internals */

    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return Strings.join(Strings.words(text), " ");
    }

    private static boolean isNearDuplicate(String a, String b) {
        int shortest = Math.min(a.length(), b.length());
        int longest = Math.max(a.length(), b.length());
        if (shortest < 12 || (longest - shortest) > longest / 5 + 1) {
            return false;
        }
        int allowed = Math.max(2, longest / 10);
        return Strings.levenshtein(a, b) <= allowed;
    }

    private static int countMatches(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int letterCount(String text) {
        int letters = 0;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) {
                letters++;
            }
        }
        return letters;
    }

    private static double capsRatio(String text) {
        int letters = 0;
        int upper = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) {
                    upper++;
                }
            }
        }
        return letters == 0 ? 0.0 : upper / (double) letters;
    }

    private static double emojiRatio(String text) {
        int total = 0;
        int emoji = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) {
                continue;
            }
            total++;
            if (isEmoji(cp)) {
                emoji++;
            }
        }
        return total == 0 ? 0.0 : emoji / (double) total;
    }

    private static boolean isEmoji(int codePoint) {
        return (codePoint >= 0x1F000 && codePoint <= 0x1FAFF)
                || (codePoint >= 0x2600 && codePoint <= 0x27BF)
                || (codePoint >= 0x2B00 && codePoint <= 0x2BFF)
                || (codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF);
    }

    private static double clamp01(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
