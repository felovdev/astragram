package com.astragram.core.text;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Heuristic tone / aggression / toxicity analyser for short chat messages.
 *
 * <p>Pure Java 8, no models, no network. Supports Russian and English markers as well as a few
 * language-independent signals (CAPS, exclamation marks, emoji).</p>
 */
public final class ToneAnalyzer {

    /** Emotional tone of a message. */
    public enum Tone {
        NEUTRAL,
        FRIENDLY,
        FORMAL,
        AGGRESSIVE,
        PASSIVE_AGGRESSIVE,
        THREATENING,
        FLIRTY,
        SAD
    }

    /** Analysis outcome. */
    public static final class Result {
        public final Tone tone;
        public final double aggression;
        public final double toxicity;
        public final double confidence;
        public final List<String> reasons;
        public final List<String> suggestions;

        public Result(Tone tone, double aggression, double toxicity, double confidence,
                      List<String> reasons, List<String> suggestions) {
            this.tone = tone == null ? Tone.NEUTRAL : tone;
            this.aggression = clamp(aggression);
            this.toxicity = clamp(toxicity);
            this.confidence = clamp(confidence);
            this.reasons = immutableCopy(reasons);
            this.suggestions = immutableCopy(suggestions);
        }
    }

    private static final String[] INSULTS_RU = {
            "\u0434\u0443\u0440\u0430\u043a", "\u0434\u0443\u0440\u0430", "\u0438\u0434\u0438\u043e\u0442", "\u0438\u0434\u0438\u043e\u0442\u043a\u0430",
            "\u0434\u0435\u0431\u0438\u043b", "\u0434\u0435\u0431\u0438\u043b\u043a\u0430", "\u0442\u0443\u043f\u043e\u0439", "\u0442\u0443\u043f\u0430\u044f",
            "\u0442\u0443\u043f\u044b\u0435", "\u043a\u0440\u0435\u0442\u0438\u043d", "\u043a\u0440\u0435\u0442\u0438\u043d\u043a\u0430", "\u0443\u0440\u043e\u0434",
            "\u0443\u0440\u043e\u0434\u043a\u0430", "\u043c\u0440\u0430\u0437\u044c", "\u0441\u0432\u043e\u043b\u043e\u0447\u044c", "\u0433\u0430\u0434",
            "\u0433\u0430\u0434\u0438\u043d\u0430", "\u043a\u043e\u0437\u0451\u043b", "\u043a\u043e\u0437\u0435\u043b", "\u0431\u0430\u0440\u0430\u043d",
            "\u043e\u0432\u0446\u0430", "\u0447\u043c\u043e", "\u043f\u0440\u0438\u0434\u0443\u0440\u043e\u043a", "\u0443\u0431\u043b\u044e\u0434\u043e\u043a",
            "\u0441\u0443\u043a\u0430", "\u0445\u0430\u043c", "\u0445\u0430\u043c\u043b\u043e", "\u043d\u0430\u0445\u0430\u043b",
            "\u043d\u0438\u0447\u0442\u043e\u0436\u0435\u0441\u0442\u0432\u043e", "\u0436\u0430\u043b\u043a\u0438\u0439", "\u0436\u0430\u043b\u043a\u0430\u044f", "\u043e\u0442\u0431\u0440\u043e\u0441",
            "\u043e\u0442\u0431\u0440\u043e\u0441\u044b", "\u043c\u0440\u0430\u0437\u043e\u0442\u0430", "\u0434\u0435\u0433\u0435\u043d\u0435\u0440\u0430\u0442", "\u0438\u043c\u0431\u0435\u0446\u0438\u043b"
    };

    private static final String[] INSULTS_EN = {
            "idiot", "stupid", "dumb", "moron", "loser", "jerk", "asshole", "bitch",
            "bastard", "fool", "creep", "pathetic", "worthless", "trash", "scum",
            "retard", "imbecile", "ugly", "clown", "dumbass", "jackass", "piece of shit"
    };

    private static final String[] THREATS_RU = {
            "\u0443\u0431\u044c\u044e", "\u0443\u0431\u044c\u0451\u0442", "\u0443\u0431\u044c\u0435\u0442", "\u043f\u0440\u0438\u043a\u043e\u043d\u0447\u0443",
            "\u0437\u0430\u0440\u0435\u0436\u0443", "\u0441\u043e\u0436\u0433\u0443", "\u0443\u043d\u0438\u0447\u0442\u043e\u0436\u0443", "\u0440\u0430\u0437\u0434\u0430\u0432\u043b\u044e",
            "\u043f\u043e\u043a\u0430\u043b\u0435\u0447\u0443", "\u0438\u0437\u043e\u0431\u044c\u044e", "\u0441\u043b\u043e\u043c\u0430\u044e", "\u043e\u0442\u043e\u043c\u0449\u0443",
            "\u043d\u0430\u0439\u0434\u0443 \u0442\u0435\u0431\u044f", "\u0434\u043e\u0441\u0442\u0430\u043d\u0443 \u0442\u0435\u0431\u044f", "\u0442\u0435\u0431\u0435 \u043d\u0435 \u0436\u0438\u0442\u044c", "\u043f\u043e\u0436\u0430\u043b\u0435\u0435\u0448\u044c",
            "\u043f\u043e\u043f\u043b\u0430\u0442\u0438\u0448\u044c\u0441\u044f", "\u043a\u0438\u0448\u043a\u0438", "\u043c\u043e\u0440\u0434\u0443 \u043d\u0430\u0431\u044c\u044e", "\u043c\u043e\u0440\u0434\u0443 \u0440\u0430\u0437\u043e\u0431\u044c\u044e",
            "\u043f\u0440\u0438\u0434\u0443\u0448\u0443", "\u0437\u0430\u0434\u0443\u0448\u0443", "\u0432\u0437\u043e\u0440\u0432\u0443", "\u0437\u0430\u0441\u0442\u0440\u0435\u043b\u044e",
            "\u043f\u043e\u0440\u0435\u0436\u0443", "\u0442\u0435\u0431\u0435 \u043a\u043e\u043d\u0435\u0446", "\u044f \u0442\u0435\u0431\u044f \u0434\u043e\u0441\u0442\u0430\u043d\u0443"
    };

    private static final String[] THREATS_EN = {
            "kill you", "i'll kill", "i will kill", "hurt you", "beat you", "destroy you",
            "hunt you", "find you", "you'll regret", "you will regret", "watch your back",
            "bash your", "smash your", "gonna get you", "you're dead", "you are dead",
            "cut you", "shoot you", "strangle you", "end you", "break your"
    };

    private static final String[] AGGRO_IMPERATIVES_RU = {
            "\u0437\u0430\u0442\u043a\u043d\u0438\u0441\u044c", "\u0437\u0430\u043c\u043e\u043b\u0447\u0438", "\u0443\u0439\u0434\u0438",
            "\u0441\u0432\u0430\u043b\u0438", "\u043e\u0442\u0432\u0430\u043b\u0438", "\u043d\u0435 \u043b\u0435\u0437\u044c", "\u0438\u0434\u0438 \u043e\u0442\u0441\u044e\u0434\u0430",
            "\u043f\u043e\u0448\u0451\u043b \u0442\u044b", "\u043f\u043e\u0448\u0435\u043b \u0442\u044b", "\u043f\u043e\u0448\u043b\u0430 \u0442\u044b", "\u0437\u0430\u043a\u0440\u043e\u0439 \u0440\u043e\u0442",
            "\u0437\u0430\u043a\u0440\u043e\u0439\u0441\u044f", "\u0441\u0434\u043e\u0445\u043d\u0438", "\u0443\u0431\u0438\u0440\u0430\u0439\u0441\u044f", "\u043d\u0435 \u043f\u0438\u0448\u0438 \u043c\u043d\u0435",
            "\u0445\u0432\u0430\u0442\u0438\u0442 \u043f\u0438\u0441\u0430\u0442\u044c"
    };

    private static final String[] AGGRO_IMPERATIVES_EN = {
            "shut up", "get out", "get lost", "piss off", "screw you", "fuck off",
            "stop writing", "leave me alone", "go away", "drop dead"
    };

    private static final String[] PROFANITY = {
            "\u0431\u043b\u044f\u0434\u044c", "\u0431\u043b\u044f", "\u0445\u0443\u0439", "\u0445\u0443\u0451", "\u043f\u0438\u0437\u0434\u0435\u0446",
            "\u043f\u0438\u0437\u0434\u0430", "\u0435\u0431\u0430\u0442\u044c", "\u0451\u0431\u0430\u043d\u044b\u0439", "\u0433\u043e\u0432\u043d\u043e",
            "\u0436\u043e\u043f\u0430", "fuck", "shit", "crap", "damn", "asshole", "bitch"
    };

    private static final String[] PASSIVE_MARKERS = {
            "\u043a\u0430\u043a \u0445\u043e\u0447\u0435\u0448\u044c", "\u043a\u0430\u043a \u0445\u043e\u0442\u0438\u0442\u0435", "\u043d\u0443-\u043d\u0443", "\u043d\u0443 \u043d\u0443",
            "\u043d\u0443 \u0438 \u043b\u0430\u0434\u043d\u043e", "\u043c\u043d\u0435 \u0432\u0441\u0451 \u0440\u0430\u0432\u043d\u043e", "\u043c\u043d\u0435 \u0432\u0441\u0435 \u0440\u0430\u0432\u043d\u043e",
            "\u043d\u0435 \u0432\u0430\u0436\u043d\u043e", "\u043d\u0435\u0432\u0430\u0436\u043d\u043e", "\u043b\u0430\u0434\u043d\u043e, \u043f\u0440\u043e\u0435\u0445\u0430\u043b\u0438",
            "\u043b\u0430\u0434\u043d\u043e \u043f\u0440\u043e\u0435\u0445\u0430\u043b\u0438", "\u043f\u0440\u043e\u0435\u0445\u0430\u043b\u0438", "\u0445\u043e\u0440\u043e\u0448\u0435\u0433\u043e \u0434\u043d\u044f",
            "\u043d\u0435 \u043e\u0431\u0438\u0436\u0430\u0439\u0441\u044f", "\u044f \u0442\u0430\u043a \u0438 \u0437\u043d\u0430\u043b", "\u044f \u0442\u0430\u043a \u0438 \u0437\u043d\u0430\u043b\u0430",
            "\u043a\u0430\u043a \u0441\u043a\u0430\u0436\u0435\u0448\u044c", "\u043a\u0430\u043a \u0441\u043a\u0430\u0436\u0435\u0442\u0435", "\u0434\u0435\u043b\u0430\u0439 \u0447\u0442\u043e \u0445\u043e\u0447\u0435\u0448\u044c",
            "\u0434\u0435\u043b\u0430\u0439\u0442\u0435 \u0447\u0442\u043e \u0445\u043e\u0442\u0438\u0442\u0435", "\u043c\u043e\u0436\u0435\u0448\u044c \u043d\u0435 \u043e\u0442\u0432\u0435\u0447\u0430\u0442\u044c",
            "\u043d\u0435 \u0431\u0443\u0434\u0443 \u043c\u0435\u0448\u0430\u0442\u044c", "\u043d\u0443 \u043a\u043e\u043d\u0435\u0447\u043d\u043e", "\u043a\u043e\u043d\u0435\u0447\u043d\u043e-\u043a\u043e\u043d\u0435\u0447\u043d\u043e",
            "\u0432\u0441\u0451 \u0441 \u0442\u043e\u0431\u043e\u0439 \u044f\u0441\u043d\u043e", "\u0432\u0441\u0435 \u0441 \u0442\u043e\u0431\u043e\u0439 \u044f\u0441\u043d\u043e",
            "whatever", "suit yourself", "if you say so", "as you wish", "no offence",
            "no offense", "noted", "cool story", "sure, sure", "yeah right", "oh really",
            "thanks, captain", "wow, genius"
    };

    private static final String[] SARCASM_MARKERS = {
            "\u043d\u0443 \u043a\u043e\u043d\u0435\u0447\u043d\u043e", "\u043a\u043e\u043d\u0435\u0447\u043d\u043e-\u043a\u043e\u043d\u0435\u0447\u043d\u043e", "\u043a\u0430\u043a \u0436\u0435",
            "\u043e\u0447\u0435\u0432\u0438\u0434\u043d\u043e", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e, \u043a\u044d\u043f", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e \u043a\u044d\u043f",
            "\u0434\u0430 \u0447\u0442\u043e \u0442\u044b", "\u0441\u0435\u0440\u044c\u0451\u0437\u043d\u043e?", "\u0441\u0435\u0440\u044c\u0435\u0437\u043d\u043e?",
            "wow, genius", "thanks, captain", "yeah right", "oh really", "sure, sure",
            "how original", "what a surprise"
    };

    private static final String[] POLITE = {
            "\u043f\u043e\u0436\u0430\u043b\u0443\u0439\u0441\u0442\u0430", "\u0441\u043f\u0430\u0441\u0438\u0431\u043e", "\u0438\u0437\u0432\u0438\u043d\u0438\u0442\u0435",
            "\u043f\u0440\u043e\u0441\u0442\u0438\u0442\u0435", "\u0431\u0443\u0434\u044c\u0442\u0435 \u0434\u043e\u0431\u0440\u044b", "\u0431\u043b\u0430\u0433\u043e\u0434\u0430\u0440\u044e",
            "\u0434\u043e\u0431\u0440\u044b\u0439 \u0434\u0435\u043d\u044c", "\u0434\u043e\u0431\u0440\u043e\u0439 \u043d\u043e\u0447\u0438", "\u0437\u0434\u0440\u0430\u0432\u0441\u0442\u0432\u0443\u0439\u0442\u0435",
            "\u0443\u0432\u0430\u0436\u0430\u0435\u043c\u044b\u0439", "\u0443\u0432\u0430\u0436\u0430\u0435\u043c\u0430\u044f", "\u0441 \u0443\u0432\u0430\u0436\u0435\u043d\u0438\u0435\u043c",
            "\u0440\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u0435", "\u043f\u043e\u0437\u0432\u043e\u043b\u044c\u0442\u0435",
            "please", "thank you", "thanks", "sorry", "excuse me", "kindly", "could you",
            "would you", "dear", "best regards", "regards"
    };

    private static final String[] FORMAL = {
            "\u0443\u0432\u0430\u0436\u0430\u0435\u043c\u044b\u0439", "\u0443\u0432\u0430\u0436\u0430\u0435\u043c\u0430\u044f", "\u0441 \u0443\u0432\u0430\u0436\u0435\u043d\u0438\u0435\u043c",
            "\u0434\u043e\u0431\u0440\u044b\u0439 \u0434\u0435\u043d\u044c", "\u0437\u0434\u0440\u0430\u0432\u0441\u0442\u0432\u0443\u0439\u0442\u0435", "\u0440\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u0435",
            "\u043f\u043e\u0437\u0432\u043e\u043b\u044c\u0442\u0435", "\u043d\u0430 \u043e\u0441\u043d\u043e\u0432\u0430\u043d\u0438\u0438", "\u0432 \u0441\u043e\u043e\u0442\u0432\u0435\u0442\u0441\u0442\u0432\u0438\u0438",
            "\u043f\u0440\u043e\u0448\u0443 \u0440\u0430\u0441\u0441\u043c\u043e\u0442\u0440\u0435\u0442\u044c", "dear", "kind regards", "best regards",
            "to whom it may concern", "sincerely", "hereby", "yours faithfully"
    };

    private static final String[] FLIRT = {
            "\u043c\u0438\u043b\u044b\u0439", "\u043c\u0438\u043b\u0430\u044f", "\u043a\u0440\u0430\u0441\u0438\u0432\u044b\u0439", "\u043a\u0440\u0430\u0441\u0438\u0432\u0430\u044f",
            "\u043a\u0440\u0430\u0441\u043e\u0442\u043a\u0430", "\u0441\u043a\u0443\u0447\u0430\u044e", "\u043e\u0431\u043d\u0438\u043c\u0430\u044e", "\u0446\u0435\u043b\u0443\u044e",
            "\u0442\u044b \u043a\u043b\u0430\u0441\u0441\u043d\u044b\u0439", "\u0442\u044b \u043a\u043b\u0430\u0441\u0441\u043d\u0430\u044f", "\u0442\u044b \u043b\u0443\u0447\u0448\u0438\u0439",
            "\u0442\u044b \u043b\u0443\u0447\u0448\u0430\u044f", "\u0441\u0435\u0440\u0434\u0435\u0447\u043a\u043e", "\u0441\u043e\u043b\u043d\u044b\u0448\u043a\u043e", "\u0437\u0430\u0439\u043a\u0430",
            "\u0434\u0435\u0442\u043a\u0430", "\u043b\u044e\u0431\u043b\u044e \u0442\u0435\u0431\u044f",
            "cute", "miss you", "hug", "kiss", "sweetheart", "darling", "beautiful",
            "gorgeous", "love you", "babe", "honey"
    };

    private static final String[] SAD = {
            "\u0433\u0440\u0443\u0441\u0442\u043d\u043e", "\u0433\u0440\u0443\u0441\u0442\u044c", "\u043f\u043b\u043e\u0445\u043e", "\u0443\u0441\u0442\u0430\u043b",
            "\u0443\u0441\u0442\u0430\u043b\u0430", "\u0443\u0441\u0442\u0430\u043b\u0438", "\u0442\u044f\u0436\u0435\u043b\u043e", "\u043e\u0434\u0438\u043d\u043e\u043a\u043e",
            "\u043e\u0434\u0438\u043d\u043e\u043a\u0430", "\u043f\u043b\u0430\u0447\u0443", "\u043f\u043b\u0430\u043a\u0430\u0442\u044c", "\u0434\u0435\u043f\u0440\u0435\u0441\u0441\u0438\u044f",
            "\u0434\u0435\u043f\u0440\u0435\u0441\u0441\u0438\u0432\u043d\u043e", "\u043d\u0435 \u0445\u043e\u0447\u0443 \u0436\u0438\u0442\u044c", "\u0432\u0441\u0451 \u043f\u043b\u043e\u0445\u043e",
            "\u0432\u0441\u0435 \u043f\u043b\u043e\u0445\u043e", "\u043d\u0435\u0442 \u0441\u0438\u043b", "\u0432\u044b\u0433\u043e\u0440\u0430\u044e",
            "sad", "tired", "depressed", "lonely", "cry", "crying", "exhausted",
            "hopeless", "miserable", "heartbroken", "devastated"
    };

    private static final String[] POSITIVE = {
            "\u0441\u043f\u0430\u0441\u0438\u0431\u043e", "\u043e\u0442\u043b\u0438\u0447\u043d\u043e", "\u0441\u0443\u043f\u0435\u0440", "\u043a\u043b\u0430\u0441\u0441",
            "\u0437\u0434\u043e\u0440\u043e\u0432\u043e", "\u043f\u0440\u0435\u043a\u0440\u0430\u0441\u043d\u043e", "\u0440\u0430\u0434", "\u0440\u0430\u0434\u0430",
            "\u0441\u0447\u0430\u0441\u0442\u043b\u0438\u0432", "\u0441\u0447\u0430\u0441\u0442\u043b\u0438\u0432\u0430", "\u043b\u044e\u0431\u043b\u044e", "\u043c\u043e\u043b\u043e\u0434\u0435\u0446",
            "\u0443\u043c\u043d\u0438\u0446\u0430", "great", "awesome", "excellent", "perfect", "happy",
            "love", "nice", "wonderful", "amazing", "good job"
    };

    private static final int[] POSITIVE_EMOJI = {
            0x1F600, 0x1F603, 0x1F604, 0x1F601, 0x1F606, 0x1F609, 0x1F60A, 0x1F60D,
            0x1F618, 0x1F61C, 0x1F61D, 0x1F642, 0x1F643, 0x1F970, 0x1F929, 0x1F60E,
            0x2764, 0x1F525, 0x1F44D, 0x1F389, 0x1F496, 0x1F49B, 0x1F49C, 0x1F49A,
            0x1F60B, 0x1F917
    };

    private static final int[] ANGRY_EMOJI = {
            0x1F621, 0x1F620, 0x1F92C, 0x1F624, 0x1F44E, 0x1F612, 0x1F615, 0x1F641,
            0x1F62C
    };

    private static final int[] SAD_EMOJI = {
            0x1F62D, 0x1F622, 0x1F61E, 0x1F494
    };

    private ToneAnalyzer() {
    }

    /** Analyses a single message. */
    public static Result analyze(String text) {
        return analyzeInternal(text);
    }

    /** Analyses a message taking the previous dialogue into account. */
    public static Result analyze(String text, List<String> context) {
        Result base = analyzeInternal(text);
        if (context == null || context.isEmpty() || Strings.isBlank(text)) {
            return base;
        }
        double aggressionSum = 0;
        double toxicitySum = 0;
        int counted = 0;
        int from = Math.max(0, context.size() - 5);
        for (int i = from; i < context.size(); i++) {
            String message = context.get(i);
            if (Strings.isBlank(message)) {
                continue;
            }
            Result previous = analyzeInternal(message);
            aggressionSum += previous.aggression;
            toxicitySum += previous.toxicity;
            counted++;
        }
        if (counted == 0) {
            return base;
        }
        double avgAggression = aggressionSum / counted;
        double avgToxicity = toxicitySum / counted;
        if (avgAggression < 0.2 && avgToxicity < 0.2) {
            return base;
        }
        Tone tone = base.tone;
        double aggression = Math.min(1.0, base.aggression + 0.1 + avgAggression * 0.15);
        double toxicity = Math.min(1.0, base.toxicity + avgToxicity * 0.1);
        List<String> reasons = new ArrayList<>(base.reasons);
        reasons.add("\u0412 \u043f\u0440\u0435\u0434\u044b\u0434\u0443\u0449\u0438\u0445 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f\u0445 \u0443\u0436\u0435 \u0435\u0441\u0442\u044c \u043d\u0430\u043f\u0440\u044f\u0436\u0435\u043d\u0438\u0435");
        if ((tone == Tone.NEUTRAL || tone == Tone.FRIENDLY) && avgAggression >= 0.45) {
            tone = Tone.AGGRESSIVE;
            reasons.add("\u041e\u0442\u0432\u0435\u0442 \u043c\u043e\u0436\u0435\u0442 \u0431\u044b\u0442\u044c \u0432\u043e\u0441\u043f\u0440\u0438\u043d\u044f\u0442 \u043a\u0430\u043a \u0440\u0435\u0430\u043a\u0446\u0438\u044f \u043d\u0430 \u043a\u043e\u043d\u0444\u043b\u0438\u043a\u0442");
        }
        List<String> suggestions = new ArrayList<>(base.suggestions);
        addSuggestion(suggestions, "\u0414\u0438\u0430\u043b\u043e\u0433 \u0443\u0436\u0435 \u043d\u0430 \u0432\u0437\u0432\u043e\u0434\u0435 \u2014 \u043e\u0442\u0432\u0435\u0447\u0430\u0439\u0442\u0435 \u0441\u043f\u043e\u043a\u043e\u0439\u043d\u0435\u0435 \u0438 \u043a\u043e\u0440\u043e\u0447\u0435.");
        double confidence = Math.min(1.0, base.confidence + 0.05);
        return new Result(tone, aggression, toxicity, confidence, reasons, suggestions);
    }

    // ------------------------------------------------------------------ internals

    private static Result analyzeInternal(String text) {
        String source = text == null ? "" : text;
        String lower = source.toLowerCase(Locale.ROOT);
        int letters = 0;
        int upper = 0;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) {
                    upper++;
                }
            }
        }
        boolean caps = letters >= 4 && upper >= 4 && upper / (double) letters >= 0.65;
        int exclamations = countChar(source, '!');
        int questions = countChar(source, '?');
        int insults = countAll(lower, INSULTS_RU) + countAll(lower, INSULTS_EN);
        int threats = countAll(lower, THREATS_RU) + countAll(lower, THREATS_EN);
        int imperatives = countAll(lower, AGGRO_IMPERATIVES_RU) + countAll(lower, AGGRO_IMPERATIVES_EN);
        int profanity = countAll(lower, PROFANITY);
        int passive = countAll(lower, PASSIVE_MARKERS);
        int sarcasm = countAll(lower, SARCASM_MARKERS);
        int polite = countAll(lower, POLITE);
        int formal = countAll(lower, FORMAL);
        int flirt = countAll(lower, FLIRT);
        int sad = countAll(lower, SAD);
        int positive = countAll(lower, POSITIVE);
        int positiveEmoji = countEmoji(source, POSITIVE_EMOJI);
        int angryEmoji = countEmoji(source, ANGRY_EMOJI);
        int sadEmoji = countEmoji(source, SAD_EMOJI);
        int totalEmoji = countAnyEmoji(source);
        if (sadEmoji > 0) {
            sad++;
        }

        double aggression = 0.0;
        aggression += Math.min(0.6, insults * 0.3);
        aggression += Math.min(0.6, threats * 0.45);
        aggression += Math.min(0.35, imperatives * 0.3);
        aggression += Math.min(0.2, profanity * 0.15);
        if (caps) {
            aggression += 0.2;
        }
        if (exclamations >= 2) {
            aggression += 0.1;
        }
        if (caps && (exclamations >= 1 || questions >= 2)) {
            aggression += 0.15;
        }
        if (angryEmoji > 0) {
            aggression += Math.min(0.24, angryEmoji * 0.12);
        }
        aggression = Math.min(1.0, aggression);

        double toxicity = 0.0;
        toxicity += Math.min(0.7, insults * 0.35);
        toxicity += Math.min(0.6, threats * 0.4);
        toxicity += Math.min(0.3, profanity * 0.2);
        toxicity += Math.min(0.2, imperatives * 0.1);
        if (caps) {
            toxicity += 0.08;
        }
        toxicity = Math.min(1.0, toxicity);

        Tone tone;
        double signal;
        if (threats > 0) {
            tone = Tone.THREATENING;
            signal = 0.6 + Math.min(0.4, threats * 0.15);
        } else if (aggression >= 0.3 || angryEmoji > 0) {
            tone = Tone.AGGRESSIVE;
            signal = 0.5 + aggression * 0.4;
        } else if (passive > 0 || sarcasm > 0) {
            tone = Tone.PASSIVE_AGGRESSIVE;
            signal = 0.5 + Math.min(0.35, (passive + sarcasm) * 0.1);
        } else if (flirt > 0) {
            tone = Tone.FLIRTY;
            signal = 0.55 + Math.min(0.35, flirt * 0.1);
        } else if (sad > 0) {
            tone = Tone.SAD;
            signal = 0.55 + Math.min(0.35, sad * 0.1);
        } else if (formal > 0) {
            tone = Tone.FORMAL;
            signal = 0.55 + Math.min(0.3, formal * 0.1);
        } else if (polite > 0 || positive > 0 || positiveEmoji > 0 || totalEmoji > 0) {
            tone = Tone.FRIENDLY;
            signal = 0.5 + Math.min(0.35, (polite + positive + positiveEmoji) * 0.08);
        } else {
            tone = Tone.NEUTRAL;
            signal = 0.55;
        }

        List<String> reasons = new ArrayList<>();
        if (threats > 0) {
            reasons.add("\u041e\u0431\u043d\u0430\u0440\u0443\u0436\u0435\u043d\u044b \u0443\u0433\u0440\u043e\u0437\u044b \u0432 \u0442\u0435\u043a\u0441\u0442\u0435");
        }
        if (insults > 0) {
            reasons.add("\u0415\u0441\u0442\u044c \u043e\u0441\u043a\u043e\u0440\u0431\u043b\u0435\u043d\u0438\u044f");
        }
        if (profanity > 0) {
            reasons.add("\u0418\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u043d\u0430 \u043d\u0435\u043d\u043e\u0440\u043c\u0430\u0442\u0438\u0432\u043d\u0430\u044f \u043b\u0435\u043a\u0441\u0438\u043a\u0430");
        }
        if (caps) {
            reasons.add("\u041f\u043e\u0432\u044b\u0448\u0435\u043d\u043d\u044b\u0439 \u0442\u043e\u043d: \u043c\u043d\u043e\u0433\u043e \u0437\u0430\u0433\u043b\u0430\u0432\u043d\u044b\u0445 \u0431\u0443\u043a\u0432");
        }
        if (exclamations >= 3) {
            reasons.add("\u041c\u043d\u043e\u0433\u043e \u0432\u043e\u0441\u043a\u043b\u0438\u0446\u0430\u0442\u0435\u043b\u044c\u043d\u044b\u0445 \u0437\u043d\u0430\u043a\u043e\u0432");
        }
        if (passive > 0 || sarcasm > 0) {
            reasons.add("\u0421\u0430\u0440\u043a\u0430\u0437\u043c \u0438\u043b\u0438 \u043f\u0430\u0441\u0441\u0438\u0432\u043d\u0430\u044f \u0430\u0433\u0440\u0435\u0441\u0441\u0438\u044f");
        }
        if (flirt > 0) {
            reasons.add("\u0424\u043b\u0438\u0440\u0442\u0443\u044e\u0449\u0438\u0435 \u0444\u043e\u0440\u043c\u0443\u043b\u0438\u0440\u043e\u0432\u043a\u0438");
        }
        if (sad > 0) {
            reasons.add("\u0413\u0440\u0443\u0441\u0442\u043d\u044b\u0439 \u044d\u043c\u043e\u0446\u0438\u043e\u043d\u0430\u043b\u044c\u043d\u044b\u0439 \u0444\u043e\u043d");
        }
        if (formal > 0) {
            reasons.add("\u041e\u0444\u0438\u0446\u0438\u0430\u043b\u044c\u043d\u044b\u0439 \u0441\u0442\u0438\u043b\u044c \u043e\u0431\u0440\u0430\u0449\u0435\u043d\u0438\u044f");
        }
        if (polite > 0) {
            reasons.add("\u0412\u0435\u0436\u043b\u0438\u0432\u044b\u0435 \u0444\u043e\u0440\u043c\u0443\u043b\u0438\u0440\u043e\u0432\u043a\u0438");
        }
        if (positive > 0 || positiveEmoji > 0) {
            reasons.add("\u041f\u043e\u043b\u043e\u0436\u0438\u0442\u0435\u043b\u044c\u043d\u0430\u044f \u043b\u0435\u043a\u0441\u0438\u043a\u0430 \u0438\u043b\u0438 \u044d\u043c\u043e\u0434\u0437\u0438");
        }
        if (angryEmoji > 0) {
            reasons.add("\u041d\u0435\u0433\u0430\u0442\u0438\u0432\u043d\u044b\u0435 \u044d\u043c\u043e\u0434\u0437\u0438");
        }
        if (questions >= 2) {
            reasons.add("\u041c\u043d\u043e\u0433\u043e \u0432\u043e\u043f\u0440\u043e\u0441\u043e\u0432 \u2014 \u0432\u043e\u0437\u043c\u043e\u0436\u043d\u043e \u043d\u0435\u0442\u0435\u0440\u043f\u0435\u043d\u0438\u0435");
        }
        if (reasons.isEmpty()) {
            reasons.add("\u042f\u0432\u043d\u044b\u0445 \u044d\u043c\u043e\u0446\u0438\u043e\u043d\u0430\u043b\u044c\u043d\u044b\u0445 \u043c\u0430\u0440\u043a\u0435\u0440\u043e\u0432 \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d\u043e");
        }
        while (reasons.size() > 4) {
            reasons.remove(reasons.size() - 1);
        }

        List<String> suggestions = suggestionsFor(tone);
        return new Result(tone, aggression, toxicity, signal, reasons, suggestions);
    }

    private static List<String> suggestionsFor(Tone tone) {
        List<String> out = new ArrayList<>();
        switch (tone) {
            case THREATENING:
                out.add("\u041d\u0435 \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u044f\u0439\u0442\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u0435 \u0432 \u0442\u0430\u043a\u043e\u043c \u0442\u043e\u043d\u0435 \u2014 \u0441\u0434\u0435\u043b\u0430\u0439\u0442\u0435 \u043f\u0430\u0443\u0437\u0443.");
                out.add("\u0421\u0444\u043e\u0440\u043c\u0443\u043b\u0438\u0440\u0443\u0439\u0442\u0435 \u043f\u0440\u0435\u0442\u0435\u043d\u0437\u0438\u044e \u0431\u0435\u0437 \u0443\u0433\u0440\u043e\u0437 \u0438 \u043e\u0441\u043a\u043e\u0440\u0431\u043b\u0435\u043d\u0438\u0439.");
                out.add("\u0415\u0441\u043b\u0438 \u0435\u0441\u0442\u044c \u043a\u043e\u043d\u0444\u043b\u0438\u043a\u0442, \u043f\u0440\u0435\u0434\u043b\u043e\u0436\u0438\u0442\u0435 \u043e\u0431\u0441\u0443\u0434\u0438\u0442\u044c \u0435\u0433\u043e \u0441\u043f\u043e\u043a\u043e\u0439\u043d\u043e.");
                break;
            case AGGRESSIVE:
                out.add("\u0421\u043d\u0438\u0437\u044c\u0442\u0435 \u043d\u0430\u043a\u0430\u043b: \u0443\u0431\u0435\u0440\u0438\u0442\u0435 \u043e\u0441\u043a\u043e\u0440\u0431\u043b\u0435\u043d\u0438\u044f \u0438 \u041a\u0410\u041f\u0421.");
                out.add("\u0421\u043a\u0430\u0436\u0438\u0442\u0435, \u0447\u0442\u043e \u0438\u043c\u0435\u043d\u043d\u043e \u0432\u0430\u0441 \u043d\u0435 \u0443\u0441\u0442\u0440\u043e\u0438\u043b\u043e, \u0431\u0435\u0437 \u043e\u0446\u0435\u043d\u043e\u043a \u0441\u043e\u0431\u0435\u0441\u0435\u0434\u043d\u0438\u043a\u0430.");
                out.add("\u041f\u0440\u0435\u0434\u043b\u043e\u0436\u0438\u0442\u0435 \u043a\u043e\u043d\u043a\u0440\u0435\u0442\u043d\u043e\u0435 \u0440\u0435\u0448\u0435\u043d\u0438\u0435.");
                break;
            case PASSIVE_AGGRESSIVE:
                out.add("\u0413\u043e\u0432\u043e\u0440\u0438\u0442\u0435 \u043f\u0440\u044f\u043c\u043e: \u0447\u0442\u043e \u0432\u044b \u0447\u0443\u0432\u0441\u0442\u0432\u0443\u0435\u0442\u0435 \u0438 \u0447\u0435\u0433\u043e \u0445\u043e\u0442\u0438\u0442\u0435.");
                out.add("\u0424\u0440\u0430\u0437\u044b \u0432\u0440\u043e\u0434\u0435 \u00ab\u043a\u0430\u043a \u0445\u043e\u0447\u0435\u0448\u044c\u00bb \u0443\u0441\u0438\u043b\u0438\u0432\u0430\u044e\u0442 \u043d\u0430\u043f\u0440\u044f\u0436\u0435\u043d\u0438\u0435.");
                break;
            case FLIRTY:
                out.add("\u0422\u043e\u043d \u0438\u0433\u0440\u0438\u0432\u044b\u0439 \u2014 \u0443\u0431\u0435\u0434\u0438\u0442\u0435\u0441\u044c, \u0447\u0442\u043e \u043e\u043d \u0443\u043c\u0435\u0441\u0442\u0435\u043d \u0432 \u044d\u0442\u043e\u043c \u0447\u0430\u0442\u0435.");
                break;
            case SAD:
                out.add("\u041c\u043e\u0436\u043d\u043e \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u0430\u0442\u044c \u0441\u043e\u0431\u0435\u0441\u0435\u0434\u043d\u0438\u043a\u0430 \u0438 \u043f\u0440\u0435\u0434\u043b\u043e\u0436\u0438\u0442\u044c \u043f\u043e\u043c\u043e\u0449\u044c.");
                out.add("\u0423\u0442\u043e\u0447\u043d\u0438\u0442\u0435, \u043d\u0443\u0436\u043d\u0430 \u043b\u0438 \u0435\u043c\u0443 \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0430 \u0438\u043b\u0438 \u0441\u043e\u0432\u0435\u0442.");
                break;
            case FORMAL:
                out.add("\u0422\u043e\u043d \u043e\u0444\u0438\u0446\u0438\u0430\u043b\u044c\u043d\u044b\u0439 \u2014 \u043c\u043e\u0436\u043d\u043e \u0447\u0443\u0442\u044c \u0441\u043e\u043a\u0440\u0430\u0442\u0438\u0442\u044c \u0444\u043e\u0440\u043c\u0430\u043b\u044c\u043d\u043e\u0441\u0442\u0438, \u0435\u0441\u043b\u0438 \u044d\u0442\u043e \u0443\u043c\u0435\u0441\u0442\u043d\u043e.");
                break;
            case FRIENDLY:
                out.add("\u0422\u043e\u043d \u0434\u0440\u0443\u0436\u0435\u043b\u044e\u0431\u043d\u044b\u0439 \u2014 \u0445\u043e\u0440\u043e\u0448\u0438\u0439 \u043c\u043e\u043c\u0435\u043d\u0442 \u0434\u043b\u044f \u043a\u043e\u043d\u0441\u0442\u0440\u0443\u043a\u0442\u0438\u0432\u043d\u043e\u0433\u043e \u043e\u0442\u0432\u0435\u0442\u0430.");
                break;
            default:
                out.add("\u0422\u043e\u043d \u043d\u0435\u0439\u0442\u0440\u0430\u043b\u044c\u043d\u044b\u0439 \u2014 \u043c\u043e\u0436\u043d\u043e \u043e\u0442\u0432\u0435\u0442\u0438\u0442\u044c \u043f\u043e \u0441\u0443\u0449\u0435\u0441\u0442\u0432\u0443.");
                break;
        }
        return out;
    }

    private static void addSuggestion(List<String> suggestions, String text) {
        for (String existing : suggestions) {
            if (existing.equals(text)) {
                return;
            }
        }
        suggestions.add(text);
        while (suggestions.size() > 3) {
            suggestions.remove(suggestions.size() - 1);
        }
    }

    private static int countAll(String lower, String[] phrases) {
        int total = 0;
        for (String phrase : phrases) {
            total += countPhrase(lower, phrase);
        }
        return total;
    }

    private static int countPhrase(String lower, String phrase) {
        if (phrase.isEmpty()) {
            return 0;
        }
        int count = 0;
        int index = 0;
        while (index <= lower.length() - phrase.length()) {
            int found = lower.indexOf(phrase, index);
            if (found < 0) {
                break;
            }
            boolean leftOk = found == 0 || !isWordChar(lower.charAt(found - 1));
            int end = found + phrase.length();
            boolean rightOk = end >= lower.length() || !isWordChar(lower.charAt(end));
            if (leftOk && rightOk) {
                count++;
                index = end;
            } else {
                index = found + 1;
            }
        }
        return count;
    }

    private static int countChar(String text, char target) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }

    private static int countEmoji(String text, int[] codepoints) {
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            for (int candidate : codepoints) {
                if (candidate == cp) {
                    count++;
                    break;
                }
            }
            i += Character.charCount(cp);
        }
        return count;
    }

    private static int countAnyEmoji(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isEmoji(cp)) {
                count++;
            }
            i += Character.charCount(cp);
        }
        return count;
    }

    private static boolean isEmoji(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x2B00 && cp <= 0x2BFF)
                || (cp >= 0x1F1E6 && cp <= 0x1F1FF)
                || cp == 0x2764 || cp == 0xFE0F || cp == 0x200D;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }

    private static List<String> immutableCopy(List<String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(source));
    }

    private static double clamp(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
