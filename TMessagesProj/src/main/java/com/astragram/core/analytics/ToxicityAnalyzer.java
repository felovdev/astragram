package com.astragram.core.analytics;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lightweight, offline toxicity heuristics for Russian and English chat messages.
 *
 * <p>Signals: insult / threat / aggression / profanity lexicons, personal attacks built from a
 * second-person pronoun next to an insult, family attacks, CAPS LOCK and punctuation bursts.
 * Scores are squashed into {@code 0..1}, so the analyzer never returns NaN and never exceeds the
 * documented range even for pathological input.</p>
 *
 * <p>This is a heuristic, not a classifier: it intentionally prefers a small, explainable
 * lexicon over coverage. {@link Result#matches} exposes what was actually matched so the UI can
 * explain the verdict.</p>
 */
public final class ToxicityAnalyzer {

    /** {@link Result#toxicity} at or above this value marks a message as toxic. */
    public static final double TOXIC_THRESHOLD = 0.5;

    private static final int MAX_TEXT = 4000;
    private static final int MAX_MATCHES = 20;

    private static final String[] INSULT_STEMS = {
            // Russian
            "дурак", "дура", "дурочк", "дурень", "дурн", "идиот", "идиотк", "кретин", "кретинк",
            "дебил", "дебильн", "дебилоид", "тупиц", "тупой", "тупая", "тупые", "тупое", "тупо",
            "тупизм", "тупорыл", "туповат", "мразь", "мрази", "тварь", "твари", "сволоч", "гадин",
            "подонок", "подонк", "придурок", "придурк", "придурошн", "чмо", "чмошн", "лошар",
            "мудак", "мудил", "козел", "козлина", "сука", "сучк", "урод", "уродлив", "ничтожеств",
            "быдло", "шизик", "неадекват", "ублюдок", "ублюдк", "дегенерат", "имбецил",
            "олигофрен",
            // English
            "idiot", "moron", "stupid", "dumb", "retard", "loser", "freak", "scum", "bastard",
            "bitch", "asshole", "jerk", "imbecile", "cretin", "dumbass", "jackass", "prick",
            "wanker", "cunt", "twat", "douche", "dickhead", "arsehole"
    };

    private static final String[] PROFANITY_STEMS = {
            "бля", "бляд", "блят", "хуй", "хуя", "хуе", "хую", "пизд", "еба", "ебал", "ебан",
            "ебу", "залуп", "жоп", "дерьм", "говн", "сран", "нахуй", "нахуя", "нихуя", "похуй",
            "хер", "хрен",
            "fuck", "fucking", "shit", "bullshit", "crap", "damn", "dick", "pussy", "piss",
            "wtf", "ass"
    };

    private static final String[] THREAT_STEMS = {
            "убью", "убье", "убит", "убив", "убий", "зареж", "зареза", "пореж", "придуш",
            "душил", "изобью", "избит", "избива", "покалеч", "сломаю", "сломат", "уничтож",
            "раздавл", "сожг", "сжига", "взорв", "закоп", "пристрел", "отреж", "вырв",
            "пожалееш", "пожалеет",
            "murder", "strangle", "stab"
    };

    private static final String[] THREAT_PHRASES = {
            "я тебя убью", "я тебя зарежу", "я тебя придушу", "я тебя изобью", "я тебя найду",
            "найду тебя", "я тебя достану", "я тебя уничтожу", "тебе конец", "ты труп",
            "ты покойник", "ты пожалеешь", "ноги вырву", "руки сломаю", "глаза выколю",
            "последнее предупреждение", "kill you", "i will kill", "ill kill", "i will hurt you",
            "i will find you", "ill find you", "beat you", "break your", "punch you",
            "destroy you", "hurt you", "shoot you", "stab you", "strangle you", "youre dead",
            "you are dead", "watch your back", "your end", "cut you", "smash you", "murder you",
            "i will end you", "ill end you", "you will regret", "youll regret"
    };

    private static final String[] AGGRESSION_STEMS = {
            "заткнись", "заткнитесь", "замолчи", "замолкни", "замолчите", "достал", "достала",
            "достали", "бесит", "бесят", "бесиш", "ненавиж", "прекрати", "отвали", "свали",
            "свалите", "убирайся", "проваливай", "надоел", "надоела", "надоели"
    };

    private static final String[] AGGRESSION_PHRASES = {
            "иди на", "иди ты", "пошел ты", "какого черта", "какого хрена", "как ты меня достал",
            "ты меня достал", "ты меня бесишь", "меня бесит", "не лезь", "не лезьте", "отстань",
            "отстаньте", "отойди от меня", "я тебя предупреждал", "хватит уже", "закрой рот",
            "закройте рот", "рот закрой", "вали отсюда", "иди отсюда", "уйди отсюда",
            "ты меня не понял", "да пошел ты",
            "shut up", "screw you", "fuck you", "piss off", "get lost", "leave me alone",
            "i hate you", "youre annoying", "you are annoying", "stfu", "gtfo", "back off",
            "mind your own", "dont touch me", "go away", "stop it", "youre pathetic",
            "you are pathetic", "who do you think you are", "dont talk to me"
    };

    private static final String[] FAMILY_PHRASES = {
            "твоя мать", "твоя мама", "твою мать", "твои родители", "твоя семья", "твой отец",
            "your mom", "your mother", "your parents", "your family",
            "ты никто", "ты ноль", "ты ничтожество", "ты бесполезен", "ты пустое место",
            "you are nothing", "youre nothing", "you are worthless", "youre worthless"
    };

    private static final Set<String> SECOND_PERSON = new LinkedHashSet<>();

    static {
        Collections.addAll(SECOND_PERSON, "ты", "вы", "тебя", "тебе", "тобой", "твой", "твоя",
                "твое", "твои", "ваш", "ваша", "ваше", "ваши", "у", "для",
                "you", "your", "youre", "u");
    }

    private ToxicityAnalyzer() {
    }

    /** Analysis outcome. Textual collections are non-null and immutable. */
    public static final class Result {
        public final double toxicity;
        public final double aggression;
        public final double confidence;
        public final boolean toxic;
        public final List<String> categories;
        public final List<String> matches;

        Result(double toxicity, double aggression, double confidence, boolean toxic,
               List<String> categories, List<String> matches) {
            this.toxicity = clamp01(toxicity);
            this.aggression = clamp01(aggression);
            this.confidence = clamp01(confidence);
            this.toxic = toxic;
            this.categories = Collections.unmodifiableList(new ArrayList<>(categories));
            this.matches = Collections.unmodifiableList(new ArrayList<>(matches));
        }
    }

    /**
     * Analyzes one message. {@code null}, blank or emoji-only input yields a neutral result with
     * zero confidence instead of an exception.
     */
    public static Result analyze(String text) {
        List<String> categories = new ArrayList<>();
        Set<String> matches = new LinkedHashSet<>();
        if (Strings.isBlank(text)) {
            return new Result(0.0, 0.0, 0.0, false, categories, new ArrayList<>(matches));
        }
        String raw = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
        String normalized = normalize(raw);
        List<String> tokens = Strings.words(normalized);
        if (tokens.isEmpty()) {
            return new Result(0.0, 0.0, 0.0, false, categories, new ArrayList<>(matches));
        }
        String flat = flatten(tokens);

        int insultHits = matchStems(tokens, INSULT_STEMS, "insult", categories, matches);
        int profanityHits = matchStems(tokens, PROFANITY_STEMS, "profanity", categories, matches);
        int threatHits = matchStems(tokens, THREAT_STEMS, "threat", categories, matches)
                + matchPhrases(flat, THREAT_PHRASES, "threat", categories, matches);
        int aggressionHits = matchStems(tokens, AGGRESSION_STEMS, "aggression", categories, matches)
                + matchPhrases(flat, AGGRESSION_PHRASES, "aggression", categories, matches);
        int personalHits = matchPhrases(flat, FAMILY_PHRASES, "personal_attack", categories, matches)
                + personalAttacks(tokens, categories, matches);

        int letters = 0;
        int upper = 0;
        int exclamations = 0;
        int questions = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) {
                    upper++;
                }
            } else if (c == '!') {
                exclamations++;
            } else if (c == '?') {
                questions++;
            }
        }
        double capsRatio = letters >= 4 ? upper / (double) letters : 0.0;
        boolean caps = letters >= 6 && capsRatio >= 0.55;
        boolean strongCaps = letters >= 6 && capsRatio >= 0.8;
        boolean exclaim = exclamations >= 2;
        boolean strongExclaim = exclamations >= 3;
        boolean questionBurst = questions >= 3;

        if (caps) {
            addCategory(categories, "caps");
        }
        if (exclaim || questionBurst) {
            addCategory(categories, "exclamation");
        }

        double rawScore = 0.0;
        rawScore += 1.1 * Math.min(insultHits, 3);
        rawScore += 3.0 * Math.min(threatHits, 2);
        rawScore += 0.7 * Math.min(aggressionHits, 3);
        rawScore += 0.8 * Math.min(profanityHits, 2);
        rawScore += 1.4 * Math.min(personalHits, 2);
        if (strongCaps) {
            rawScore += 0.9;
        } else if (caps) {
            rawScore += 0.5;
        }
        if (strongExclaim) {
            rawScore += 0.6;
        } else if (exclaim) {
            rawScore += 0.2;
        }
        if (questionBurst) {
            rawScore += 0.25;
        }

        double aggressionRaw = 0.6 * Math.min(aggressionHits, 3)
                + 1.1 * Math.min(threatHits, 2)
                + 1.1 * Math.min(personalHits, 2)
                + 0.5 * Math.min(profanityHits, 2)
                + (strongCaps ? 0.8 : (caps ? 0.4 : 0.0))
                + (strongExclaim ? 0.5 : (exclaim ? 0.2 : 0.0))
                + (questionBurst ? 0.2 : 0.0);

        double toxicity = saturate(rawScore, 2.5);
        double aggression = saturate(aggressionRaw, 2.0);

        int evidence = insultHits + profanityHits + threatHits + aggressionHits + personalHits
                + (caps ? 1 : 0) + (exclaim || questionBurst ? 1 : 0);
        double confidence;
        if (evidence == 0) {
            confidence = letters >= 10 ? 0.5 : 0.4;
        } else {
            confidence = 0.4 + 0.12 * Math.min(evidence, 4) + (letters >= 20 ? 0.08 : 0.0);
        }

        List<String> matchList = new ArrayList<>(matches);
        if (matchList.size() > MAX_MATCHES) {
            matchList = new ArrayList<>(matchList.subList(0, MAX_MATCHES));
        }
        return new Result(toxicity, aggression, confidence, toxicity >= TOXIC_THRESHOLD,
                categories, matchList);
    }

    /**
     * Aggregated tension of a conversation: recency-weighted toxicity plus a bonus when the
     * second half of the window is more hostile than the first half. Range {@code 0..1}; an
     * empty list returns {@code 0.0}.
     */
    public static double conversationTension(List<String> recentMessages) {
        if (recentMessages == null || recentMessages.isEmpty()) {
            return 0.0;
        }
        int size = recentMessages.size();
        int start = Math.max(0, size - 20);
        int window = size - start;
        double weighted = 0.0;
        double weights = 0.0;
        double firstSum = 0.0;
        double secondSum = 0.0;
        int firstCount = 0;
        int secondCount = 0;
        for (int i = start; i < size; i++) {
            double toxicity = analyze(recentMessages.get(i)).toxicity;
            double weight = Math.pow(0.75, size - 1 - i);
            weighted += toxicity * weight;
            weights += weight;
            if (i < start + window / 2) {
                firstSum += toxicity;
                firstCount++;
            } else {
                secondSum += toxicity;
                secondCount++;
            }
        }
        double base = weights > 0 ? weighted / weights : 0.0;
        double trend = 0.0;
        if (firstCount > 0 && secondCount > 0) {
            double rise = secondSum / secondCount - firstSum / firstCount;
            if (rise > 0) {
                trend = rise * 0.35;
            }
        }
        return clamp01(base + trend);
    }

    /* --------------------------------------------------------------- internals */

    private static String normalize(String text) {
        // Lowercase and unify "ё"; letter stretching ("дууурак") is handled per token below,
        // because collapsing globally would destroy legitimate double letters ("kill").
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    /** Collapses runs of the same character to one, used only as an extra matching variant. */
    private static String collapse(String token) {
        if (token.length() < 2) {
            return token;
        }
        StringBuilder sb = new StringBuilder(token.length());
        char previous = 0;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c != previous) {
                sb.append(c);
                previous = c;
            }
        }
        return sb.toString();
    }

    private static boolean matchesStem(String token, String stem) {
        return matchesSingle(token, stem) || matchesSingle(collapse(token), stem);
    }

    private static boolean matchesSingle(String token, String stem) {
        return stem.length() >= 4 ? token.startsWith(stem) : token.equals(stem);
    }

    private static String flatten(List<String> tokens) {
        String joined = " " + Strings.join(tokens, " ") + " ";
        return joined.replace("'", "").replace("\u2019", "");
    }

    private static int matchStems(List<String> tokens, String[] stems, String category,
                                  List<String> categories, Set<String> matches) {
        int hits = 0;
        for (String token : tokens) {
            for (String stem : stems) {
                if (matchesStem(token, stem)) {
                    hits++;
                    addCategory(categories, category);
                    if (matches.size() < 64) {
                        matches.add(token);
                    }
                    break;
                }
            }
        }
        return hits;
    }

    private static int matchPhrases(String flat, String[] phrases, String category,
                                    List<String> categories, Set<String> matches) {
        int hits = 0;
        for (String phrase : phrases) {
            if (flat.contains(" " + phrase + " ")) {
                hits++;
                addCategory(categories, category);
                if (matches.size() < 64) {
                    matches.add(phrase);
                }
            }
        }
        return hits;
    }

    private static int personalAttacks(List<String> tokens, List<String> categories,
                                       Set<String> matches) {
        int hits = 0;
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            boolean insult = false;
            for (String stem : INSULT_STEMS) {
                if (matchesStem(token, stem)) {
                    insult = true;
                    break;
                }
            }
            if (!insult) {
                continue;
            }
            for (int back = 1; back <= 2 && i - back >= 0; back++) {
                String previous = tokens.get(i - back).replace("'", "").replace("\u2019", "");
                if (SECOND_PERSON.contains(previous)) {
                    hits++;
                    addCategory(categories, "personal_attack");
                    if (matches.size() < 64) {
                        matches.add(tokens.get(i - back) + " " + token);
                    }
                    break;
                }
            }
        }
        return hits;
    }

    private static void addCategory(List<String> categories, String category) {
        if (!categories.contains(category)) {
            categories.add(category);
        }
    }

    private static double saturate(double raw, double half) {
        if (raw <= 0.0) {
            return 0.0;
        }
        return raw / (raw + half);
    }

    private static double clamp01(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
