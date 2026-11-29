package com.astragram.tests.text;

import com.astragram.core.text.HashedEmbedder;
import com.astragram.core.text.IdiomTranslator;
import com.astragram.core.text.LanguageDetector;
import com.astragram.core.text.SemanticSearchIndex;
import com.astragram.core.text.SlangDictionary;
import com.astragram.core.text.SmartReplyEngine;
import com.astragram.core.text.TextNormalizer;
import com.astragram.core.text.TextSummarizer;
import com.astragram.core.text.ToneAnalyzer;
import com.astragram.core.text.Transliterator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tests for the astraGram {@code text} core package.
 *
 * <p>Plain Java, deterministic and dependency-free. Run with:
 * {@code java -cp build com.astragram.tests.text.PackTests}.</p>
 */
public final class PackTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testTransliterator();
        testLanguageDetector();
        testToneAnalyzer();
        testSlangDictionary();
        testIdiomTranslator();
        testTextSummarizer();
        testHashedEmbedder();
        testSemanticSearchIndex();
        testSmartReplyEngine();
        testTextNormalizer();

        System.out.println("----------------------------------------");
        System.out.println("PASS: " + passed + "  FAIL: " + failed);
        if (failed > 0) {
            System.out.println("RESULT: FAILED");
            System.exit(1);
        }
        System.out.println("RESULT: OK");
        System.exit(0);
    }

    // ------------------------------------------------------------------ Transliterator

    private static void testTransliterator() {
        check("".equals(Transliterator.ruToLatin(null)), "ruToLatin(null) -> empty");
        check("".equals(Transliterator.latinToRu(null)), "latinToRu(null) -> empty");
        check("".equals(Transliterator.fixLayout(null)), "fixLayout(null) -> empty");
        check(Transliterator.detectLayout(null) == Transliterator.Layout.UNKNOWN,
                "detectLayout(null) -> UNKNOWN");
        check(!Transliterator.looksLikeWrongLayout(null), "looksLikeWrongLayout(null) false");
        Transliterator.SmartResult nullSmart = Transliterator.fixLayoutSmart(null);
        check(!nullSmart.changed && "".equals(nullSmart.text), "fixLayoutSmart(null) safe");

        check("Privet, mir!".equals(Transliterator.ruToLatin("Привет, мир!")),
                "ruToLatin basic: " + Transliterator.ruToLatin("Привет, мир!"));
        check("Yolka".equals(Transliterator.ruToLatin("Ёлка")), "ruToLatin ё");
        check("Ёлка".equals(Transliterator.latinToRu("Yolka")), "latinToRu yo");
        check("Привет".equals(Transliterator.latinToRu("Privet")), "latinToRu basic");
        check("Привет, мир!".equals(Transliterator.latinToRu(Transliterator.ruToLatin("Привет, мир!"))),
                "ru -> latin -> ru round-trip");
        check("Щ".equals(Transliterator.latinToRu("Shch")), "latinToRu shch");
        check("Юля".equals(Transliterator.latinToRu("Yulya")), "latinToRu digraphs");
        check("Москва".equals(Transliterator.latinToRu("Moskva")), "latinToRu Moskva");

        check("привет".equals(Transliterator.fixLayout("ghbdtn")), "fixLayout qwerty -> йцукен");
        check("ghbdtn".equals(Transliterator.fixLayout("привет")), "fixLayout йцукен -> qwerty");
        check("12345".equals(Transliterator.fixLayout("12345")), "fixLayout digits untouched");
        check(Transliterator.detectLayout("ghbdtn") == Transliterator.Layout.EN,
                "detectLayout latin");
        check(Transliterator.detectLayout("привет") == Transliterator.Layout.RU,
                "detectLayout cyrillic");
        check(Transliterator.detectLayout("12345") == Transliterator.Layout.UNKNOWN,
                "detectLayout digits");
        check(Transliterator.detectLayout("привет hello") == Transliterator.Layout.UNKNOWN,
                "detectLayout mixed");
        check(Transliterator.looksLikeWrongLayout("ghbdtn"), "wrong layout detected (latin)");
        check(Transliterator.looksLikeWrongLayout("руддщ"), "wrong layout detected (cyrillic)");
        check(!Transliterator.looksLikeWrongLayout("привет"), "correct RU layout not flagged");
        check(!Transliterator.looksLikeWrongLayout("hello world"), "correct EN layout not flagged");
        Transliterator.SmartResult smart = Transliterator.fixLayoutSmart("ghbdtn");
        check(smart.changed && "привет".equals(smart.text), "fixLayoutSmart changes gibberish");
        check(smart.confidence >= 0.6f && smart.confidence <= 1f,
                "fixLayoutSmart confidence range");
        Transliterator.SmartResult reverse = Transliterator.fixLayoutSmart("руддщ");
        check(reverse.changed && "hello".equals(reverse.text),
                "fixLayoutSmart fixes RU-typed English");
        Transliterator.SmartResult unchanged = Transliterator.fixLayoutSmart("hello world");
        check(!unchanged.changed && "hello world".equals(unchanged.text),
                "fixLayoutSmart keeps valid text");
    }

    // ------------------------------------------------------------------ LanguageDetector

    private static void testLanguageDetector() {
        check(LanguageDetector.detect(null) == LanguageDetector.Lang.UNKNOWN, "detect null");
        check(LanguageDetector.detect("   ") == LanguageDetector.Lang.UNKNOWN, "detect blank");
        check(LanguageDetector.detect("12345 !@#$%") == LanguageDetector.Lang.UNKNOWN,
                "detect digits/punct");
        check(LanguageDetector.detect("Привет, как дела?") == LanguageDetector.Lang.RU,
                "detect RU");
        check(LanguageDetector.detect("Hello, how are you?") == LanguageDetector.Lang.EN,
                "detect EN");
        check(LanguageDetector.detect("Привіт, як справи?") == LanguageDetector.Lang.UK,
                "detect UK");
        check(LanguageDetector.detect("Їжак і ґанок") == LanguageDetector.Lang.UK,
                "detect UK specific letters");

        float ru = LanguageDetector.confidence("Привет, как дела?", LanguageDetector.Lang.RU);
        float en = LanguageDetector.confidence("Hello, how are you?", LanguageDetector.Lang.EN);
        check(ru > 0.6f && ru <= 1f, "RU confidence range: " + ru);
        check(en > 0.6f && en <= 1f, "EN confidence range: " + en);
        check(LanguageDetector.confidence(null, LanguageDetector.Lang.RU) == 0f,
                "confidence null text");
        check(LanguageDetector.confidence("Hello", null) == 0f, "confidence null lang");
        check(LanguageDetector.confidence("Hello", LanguageDetector.Lang.UNKNOWN) == 0f,
                "confidence UNKNOWN");
        check(LanguageDetector.confidence("Привет", LanguageDetector.Lang.EN) < 0.2f,
                "confidence mismatched language");
        check(LanguageDetector.confidence("Привет", LanguageDetector.Lang.UK)
                        < LanguageDetector.confidence("Привет", LanguageDetector.Lang.RU),
                "UK confidence lower for Russian text");
        check(LanguageDetector.confidence("Привіт, як справи?", LanguageDetector.Lang.UK) > 0.6f,
                "UK confidence for Ukrainian text");
        check(LanguageDetector.displayName(LanguageDetector.Lang.RU).length() > 0,
                "displayName RU");
    }

    // ------------------------------------------------------------------ ToneAnalyzer

    private static void testToneAnalyzer() {
        ToneAnalyzer.Result empty = ToneAnalyzer.analyze(null);
        check(empty.tone == ToneAnalyzer.Tone.NEUTRAL, "tone null -> NEUTRAL");
        check(empty.reasons.size() > 0, "tone null has reasons");
        check(empty.suggestions.size() >= 1 && empty.suggestions.size() <= 3,
                "tone null suggestions 1..3");
        check(ToneAnalyzer.analyze("").tone == ToneAnalyzer.Tone.NEUTRAL,
                "tone empty -> NEUTRAL");

        check(ToneAnalyzer.analyze("Ты идиот!!!").tone == ToneAnalyzer.Tone.AGGRESSIVE,
                "tone aggressive");
        check(ToneAnalyzer.analyze("Я тебя убью").tone == ToneAnalyzer.Tone.THREATENING,
                "tone threatening");
        check(ToneAnalyzer.analyze("Ну-ну, как хочешь.").tone
                        == ToneAnalyzer.Tone.PASSIVE_AGGRESSIVE,
                "tone passive-aggressive");
        check(ToneAnalyzer.analyze("Ты такая красивая 😍").tone == ToneAnalyzer.Tone.FLIRTY,
                "tone flirty");
        check(ToneAnalyzer.analyze("Добрый день, подскажите, пожалуйста.").tone
                        == ToneAnalyzer.Tone.FORMAL,
                "tone formal");
        check(ToneAnalyzer.analyze("Мне очень грустно и одиноко.").tone == ToneAnalyzer.Tone.SAD,
                "tone sad");
        check(ToneAnalyzer.analyze("Спасибо, отлично!").tone == ToneAnalyzer.Tone.FRIENDLY,
                "tone friendly");
        check(ToneAnalyzer.analyze("Встреча в 15:00.").tone == ToneAnalyzer.Tone.NEUTRAL,
                "tone neutral");
        check(ToneAnalyzer.analyze("😡").tone == ToneAnalyzer.Tone.AGGRESSIVE,
                "tone angry emoji");
        check(ToneAnalyzer.analyze("😢").tone == ToneAnalyzer.Tone.SAD, "tone sad emoji");

        ToneAnalyzer.Result caps = ToneAnalyzer.analyze("ЭТО ПРОСТО УЖАС");
        check(caps.aggression > 0.05, "caps raises aggression");
        check(ToneAnalyzer.analyze("ТЫ ЧТО ТВОРИШЬ???").tone == ToneAnalyzer.Tone.AGGRESSIVE,
                "caps + punctuation means shouting");

        for (String text : Arrays.asList("", "!!!", "абракадабра 123", "😀😀😀",
                "как хочешь", "hello", "СРОЧНО!!!!!")) {
            ToneAnalyzer.Result result = ToneAnalyzer.analyze(text);
            check(result.aggression >= 0 && result.aggression <= 1,
                    "aggression range for: " + text);
            check(result.toxicity >= 0 && result.toxicity <= 1, "toxicity range for: " + text);
            check(result.confidence >= 0 && result.confidence <= 1, "confidence range: " + text);
            check(result.reasons.size() <= 4, "reasons bounded: " + text);
            check(result.suggestions.size() >= 1 && result.suggestions.size() <= 3,
                    "suggestions 1..3: " + text);
        }

        List<String> context = Arrays.asList("Ты идиот!!!", "Заткнись!", "Ты меня достал");
        ToneAnalyzer.Result base = ToneAnalyzer.analyze("Хорошо.");
        ToneAnalyzer.Result withContext = ToneAnalyzer.analyze("Хорошо.", context);
        check(withContext.aggression > base.aggression,
                "context raises aggression: " + withContext.aggression);
        check(withContext.reasons.size() >= base.reasons.size(), "context adds reasons");
        check(withContext.suggestions.size() <= 3, "context suggestions bounded");
        ToneAnalyzer.Result nullContext = ToneAnalyzer.analyze("Привет", null);
        check(nullContext != null, "null context tolerated");
    }

    // ------------------------------------------------------------------ SlangDictionary

    private static void testSlangDictionary() {
        SlangDictionary builtin = SlangDictionary.builtin();
        check(builtin.size() >= 60, "builtin slang >= 60: " + builtin.size());
        check("стыд, неловкость".equals(builtin.explain("кринж")), "explain кринж");
        check(builtin.explain("КРИНЖ") != null, "explain is case-insensitive");
        check(builtin.explain("  кринж!  ") != null, "explain trims punctuation");
        check(builtin.explain("неизвестноеслово") == null, "explain unknown -> null");
        check(builtin.explain(null) == null, "explain null -> null");
        check(builtin.explain("") == null, "explain empty -> null");

        String expanded = builtin.expand("Кринж и кринжный видос");
        check(expanded.startsWith("Стыд, неловкость"), "expand capitalizes replacement: " + expanded);
        check(expanded.contains("кринжный"), "expand keeps non-dictionary token: " + expanded);
        check(expanded.contains("видео"), "expand dictionary token");
        check("неизвестноеслово".equals(builtin.expand("неизвестноеслово")),
                "expand leaves unknown text");
        check("".equals(builtin.expand(null)), "expand null -> empty");
        check("".equals(builtin.expand("")), "expand empty -> empty");

        List<SlangDictionary.Match> matches = builtin.find("Это топ и кринж");
        check(matches.size() == 2, "find two slang terms");
        for (SlangDictionary.Match match : matches) {
            check(match.start >= 0 && match.end <= "Это топ и кринж".length(),
                    "match offsets in range");
            check(match.start < match.end, "match offsets ordered");
            check("Это топ и кринж".substring(match.start, match.end)
                            .equalsIgnoreCase(match.term),
                    "match term matches substring");
            check(match.explanation.length() > 0, "match explanation non-empty");
        }
        check(builtin.find(null).isEmpty(), "find null -> empty");
        check(builtin.find("").isEmpty(), "find empty -> empty");

        Map<String, String> customMap = new LinkedHashMap<>();
        customMap.put("тест", "проверка");
        customMap.put("мульти слово", "фраза из двух слов");
        SlangDictionary custom = new SlangDictionary(customMap);
        check(custom.size() == 2, "custom dictionary size");
        check("проверка".equals(custom.explain("тест")), "custom explain");
        check("это проверка".equals(custom.expand("это тест")), "custom expand");
        check(custom.find("мульти слово здесь").size() == 1, "custom multiword find");
        SlangDictionary nullDictionary = new SlangDictionary(null);
        check(nullDictionary.size() == 0, "null dictionary map tolerated");
    }

    // ------------------------------------------------------------------ IdiomTranslator

    private static void testIdiomTranslator() {
        IdiomTranslator idioms = IdiomTranslator.builtin();
        check(idioms.size("ru") >= 50, "RU idioms >= 50: " + idioms.size("ru"));
        check(idioms.size("en") >= 30, "EN idioms >= 30: " + idioms.size("en"));
        check(idioms.size("RU") == idioms.size("ru"), "size lang case-insensitive");

        check("to twiddle one's thumbs".equals(idioms.translate("бить баклуши", "en")),
                "RU -> EN idiom");
        check("проще простого".equals(idioms.translate("piece of cake", "ru")),
                "EN -> RU idiom");
        check("To twiddle one's thumbs".equals(idioms.translate("Бить баклуши", "en")),
                "idiom capitalization preserved");
        check("to twiddle one's thumbs".equals(idioms.translate("бить баклуши", "auto")),
                "auto target translates RU -> EN");
        check("проще простого".equals(idioms.translate("piece of cake", "auto")),
                "auto target translates EN -> RU");
        check("неизвестная фраза".equals(idioms.translate("неизвестная фраза", "en")),
                "unknown phrase returned unchanged");
        check("".equals(idioms.translate(null, "en")), "translate null -> empty");
        check("".equals(idioms.translate("   ", "ru")), "translate blank -> empty");

        String mixed = "Он любит бить баклуши, а она говорит break the ice";
        List<IdiomTranslator.Match> matches = idioms.find(mixed);
        check(matches.size() == 2, "find two idioms: " + matches.size());
        for (IdiomTranslator.Match match : matches) {
            check(match.start >= 0 && match.end <= mixed.length(), "idiom offsets in range");
            check(match.translation.length() > 0, "idiom translation non-empty");
            check(match.meaning.length() > 0, "idiom meaning non-empty");
            check(mixed.regionMatches(true, match.start, match.phrase, 0, match.phrase.length()),
                    "idiom phrase matches text");
        }
        check(idioms.find(null).isEmpty(), "idiom find null -> empty");
        check(idioms.find("").isEmpty(), "idiom find empty -> empty");
        check(idioms.find("просто текст без идиом").isEmpty(), "idiom find none");
    }

    // ------------------------------------------------------------------ TextSummarizer

    private static void testTextSummarizer() {
        TextSummarizer.Result empty = TextSummarizer.summarize(null, null);
        check("".equals(empty.summary), "summary null -> empty");
        check(empty.keySentences.isEmpty() && empty.keywords.isEmpty(), "summary null lists");
        check(empty.extractive, "summary extractive flag");
        check("".equals(TextSummarizer.summarize("   ", new TextSummarizer.Options()).summary),
                "summary blank -> empty");

        String two = "Привет. Как дела?";
        TextSummarizer.Result shortText = TextSummarizer.summarize(two, new TextSummarizer.Options());
        check(two.equals(shortText.summary), "<=2 sentences returns source");
        check(shortText.keySentences.size() == 2, "<=2 key sentences preserved");
        check(shortText.compressionRatio > 0.99, "short text ratio 1");

        String longText = "Сегодня мы обсуждали новый релиз приложения. "
                + "Команда долго готовила обновление и исправляла ошибки. "
                + "Пользователи ждут новую версию с нетерпением. "
                + "Релиз запланирован на следующую неделю. "
                + "Мы также добавили тёмную тему и улучшили поиск. "
                + "Новая версия должна стать быстрее и стабильнее.";
        TextSummarizer.Options options = new TextSummarizer.Options();
        options.maxSentences = 3;
        TextSummarizer.Result result = TextSummarizer.summarize(longText, options);
        check(result.summary.length() > 0, "summary non-empty");
        check(result.summary.length() < longText.length(), "summary shorter than source");
        check(result.keySentences.size() >= 1 && result.keySentences.size() <= 3,
                "key sentences respect maxSentences: " + result.keySentences.size());
        check(result.keywords.size() > 0, "summary keywords non-empty");
        check(result.compressionRatio > 0 && result.compressionRatio <= 1,
                "compression ratio range: " + result.compressionRatio);
        check(result.extractive, "summary extractive");
        TextSummarizer.Result again = TextSummarizer.summarize(longText, options);
        check(result.summary.equals(again.summary), "summary deterministic");

        options.maxSentences = 2;
        options.maxRatio = 0.1;
        TextSummarizer.Result one = TextSummarizer.summarize(longText, options);
        check(one.keySentences.size() == 1, "maxRatio limits to one sentence");

        TextSummarizer.Options strict = new TextSummarizer.Options();
        strict.minSentenceChars = 100;
        TextSummarizer.Result strictResult = TextSummarizer.summarize(longText, strict);
        check(strictResult.summary.length() > 0, "strict minSentenceChars fallback");

        List<String> messages = Arrays.asList("ок", "+", "Встретимся завтра в 10:00.",
                "Не забудь документы.", "Встретимся завтра в 10:00.");
        TextSummarizer.Result dialogue = TextSummarizer.summarizeMessages(messages, null);
        check(dialogue.summary.length() > 0, "dialogue summary non-empty");
        check(dialogue.summary.contains("Встретимся"), "dialogue keeps meaningful message");
        check(TextSummarizer.summarizeMessages(null, null).summary.isEmpty(),
                "summarizeMessages null -> empty");
        check(TextSummarizer.summarizeMessages(new ArrayList<String>(), null).summary.isEmpty(),
                "summarizeMessages empty -> empty");
        List<String> onlyFillers = Arrays.asList("ок", "+", ")))");
        check(TextSummarizer.summarizeMessages(onlyFillers, null).summary.isEmpty(),
                "summarizeMessages fillers only -> empty");

        TextSummarizer.Options junk = new TextSummarizer.Options();
        junk.maxSentences = -5;
        junk.maxRatio = -1;
        junk.minSentenceChars = -10;
        junk.language = null;
        TextSummarizer.Result sanitized = TextSummarizer.summarize(longText, junk);
        check(sanitized.summary.length() > 0, "invalid options sanitized");
    }

    // ------------------------------------------------------------------ HashedEmbedder

    private static void testHashedEmbedder() {
        HashedEmbedder small = new HashedEmbedder(32);
        check(small.embed("тест").length == 64, "dimensions clamped up to 64");
        HashedEmbedder large = new HashedEmbedder(5000);
        check(large.embed("тест").length == 1024, "dimensions clamped down to 1024");
        HashedEmbedder embedder = new HashedEmbedder(256);
        check(embedder.dimensions() == 256, "dimensions getter");

        float[] zero = embedder.embed(null);
        check(zero.length == 256, "null embed length");
        check(norm(zero) == 0, "null embed is zero vector");
        check(norm(embedder.embed("")) == 0, "empty embed is zero vector");

        float[] a = embedder.embed("Купить билеты на поезд завтра");
        float[] b = embedder.embed("Завтра покупаю билеты на поезд");
        float[] c = embedder.embed("Погода сегодня солнечная");
        check(Math.abs(norm(a) - 1.0) < 1e-4, "embedded vector is L2-normalized: " + norm(a));
        check(HashedEmbedder.cosine(a, b) > 0.4, "similar texts cosine > 0.4");
        check(HashedEmbedder.cosine(a, b) > HashedEmbedder.cosine(a, c),
                "similar text closer than unrelated");
        check(Math.abs(HashedEmbedder.cosine(a, a) - 1.0) < 1e-5, "self cosine ~ 1");

        float[] a2 = embedder.embed("Купить билеты на поезд завтра");
        check(Arrays.equals(a, a2), "embedding is deterministic");

        check(HashedEmbedder.cosine(null, a) == 0, "cosine null");
        check(HashedEmbedder.cosine(a, new float[10]) == 0, "cosine dimension mismatch");
        check(HashedEmbedder.cosine(new float[256], a) == 0, "cosine zero vector");

        check(HashedEmbedder.cosine(embedder.embed("билеты"), embedder.embed("билет")) > 0.99,
                "light RU stemming unifies билеты/билет");
        check(HashedEmbedder.cosine(embedder.embed("running"), embedder.embed("run")) > 0.99,
                "light EN stemming unifies running/run");
        check(HashedEmbedder.cosine(embedder.embed("loved"), embedder.embed("love")) > 0.99,
                "light EN stemming unifies loved/love");
        check(HashedEmbedder.cosine(embedder.embed("hello world"), embedder.embed("hello world!")) > 0.99,
                "punctuation does not change embedding");
        check(HashedEmbedder.cosine(embedder.embed("12345 67890"), embedder.embed("совсем другой текст")) < 0.2,
                "digits-only vs text not similar");
    }

    // ------------------------------------------------------------------ SemanticSearchIndex

    private static void testSemanticSearchIndex() {
        SemanticSearchIndex index = new SemanticSearchIndex(256);
        check(index.size() == 0, "new index empty");
        check(index.search(null, 5).isEmpty(), "search null -> empty");
        check(index.search("билеты", 5).isEmpty(), "search empty index -> empty");

        index.add("a", "Купить билеты на поезд", 1000L, -5L, 10L);
        index.add("b", "Погода сегодня солнечная", 2000L, -6L, 11L);
        index.add("c", "Билеты на самолёт дешевле", 3000L, -5L, 12L);
        check(index.size() == 3, "index size after add");

        List<SemanticSearchIndex.Hit> exact = index.search("Купить билеты на поезд", 3);
        check(!exact.isEmpty() && "a".equals(exact.get(0).id), "exact search ranks best match first");
        check(exact.get(0).timestamp == 1000L, "hit timestamp preserved");
        check(exact.get(0).chatId == -5L, "hit chatId preserved");
        check(exact.get(0).messageId == 10L, "hit messageId preserved");
        check(exact.get(0).score >= SemanticSearchIndex.MIN_SCORE, "hit score above threshold");
        check(exact.get(0).text.length() > 0, "hit text non-empty");

        check(index.search("Купить билеты на поезд", 1).size() == 1, "limit respected");
        check(index.search("билеты", 50).size() == 2, "both ticket docs found");

        List<SemanticSearchIndex.Hit> since = index.search("билеты", 10, 1500L, 0L, 0L);
        check(since.size() == 1 && "c".equals(since.get(0).id), "since filter");
        List<SemanticSearchIndex.Hit> until = index.search("билеты", 10, 0L, 1500L, 0L);
        check(until.size() == 1 && "a".equals(until.get(0).id), "until filter");
        List<SemanticSearchIndex.Hit> chat = index.search("билеты", 10, 0L, 0L, -5L);
        check(chat.size() == 2, "chat filter");
        check(index.search("билеты", 10, 0L, 0L, -99L).isEmpty(), "unknown chat filter");

        check(index.search("квантовая хромодинамика", 10).isEmpty(),
                "unrelated query below threshold");

        index.add("a", "Обновлённые билеты на поезд", 4000L, -5L, 10L);
        check(index.size() == 3, "duplicate id replaces document");
        List<SemanticSearchIndex.Hit> updated = index.search("Обновлённые билеты", 1);
        check(!updated.isEmpty() && "a".equals(updated.get(0).id), "replaced document searchable");
        check(updated.get(0).timestamp == 4000L, "replaced document timestamp");

        String json = index.serialize();
        check(json.contains("\"dims\":"), "serialized index has dims");
        SemanticSearchIndex restored = SemanticSearchIndex.deserialize(json);
        check(restored.size() == 3, "serialize/deserialize round-trip size");
        List<SemanticSearchIndex.Hit> restoredHits = restored.search("Обновлённые билеты", 1);
        check(!restoredHits.isEmpty() && "a".equals(restoredHits.get(0).id),
                "round-trip preserves ranking");
        check(restoredHits.get(0).timestamp == 4000L, "round-trip preserves timestamp");
        check(restoredHits.get(0).chatId == -5L, "round-trip preserves chatId");
        check(restoredHits.get(0).messageId == 10L, "round-trip preserves messageId");

        SemanticSearchIndex malformed = SemanticSearchIndex.deserialize("not a json at all");
        check(malformed.size() == 0, "malformed JSON -> empty index");
        SemanticSearchIndex nullJson = SemanticSearchIndex.deserialize(null);
        check(nullJson.size() == 0, "null JSON -> empty index");
        SemanticSearchIndex emptyObject = SemanticSearchIndex.deserialize("{}");
        check(emptyObject.size() == 0, "empty JSON object -> empty index");

        SemanticSearchIndex other = new SemanticSearchIndex(128);
        other.add("x", "Тестовый документ для поиска", 10L, 1L, 2L);
        SemanticSearchIndex otherRestored = SemanticSearchIndex.deserialize(other.serialize());
        check(otherRestored.size() == 1 && !otherRestored.search("тестовый документ", 1).isEmpty(),
                "round-trip with different dimensions");

        index.removeByChat(-5L);
        check(index.size() == 1, "removeByChat removes matching docs");
        check(index.search("билеты", 10).isEmpty(), "removed docs are gone");
        index.clear();
        check(index.size() == 0, "clear empties index");

        check(index.search("билеты", 0).size() <= 20, "non-positive limit uses default");
    }

    // ------------------------------------------------------------------ SmartReplyEngine

    private static void testSmartReplyEngine() {
        check(SmartReplyEngine.suggest(null, null, 3).isEmpty(), "suggest null incoming empty");
        check(SmartReplyEngine.suggest("   ", null, 3).isEmpty(), "suggest blank incoming empty");

        List<SmartReplyEngine.Suggestion> templates =
                SmartReplyEngine.suggest("Расскажи, как это работает?", null, 3);
        check(!templates.isEmpty(), "fallback templates present");
        check(templates.size() <= 3, "fallback templates respect limit");
        boolean allTemplateSource = true;
        for (SmartReplyEngine.Suggestion suggestion : templates) {
            if (!"template".equals(suggestion.source)) {
                allTemplateSource = false;
            }
            check(suggestion.score >= 0 && suggestion.score <= 1, "suggestion score range");
            check(suggestion.text.length() > 0, "suggestion text non-empty");
        }
        check(allTemplateSource, "no-history suggestions come from templates");
        check(containsText(templates, "Уточни, пожалуйста, детали."),
                "question fallback present");

        List<String> history = Arrays.asList(
                "Давай встретимся завтра",
                "Во сколько?",
                "В 10 утра",
                "Давай встретимся завтра",
                "ок");
        List<SmartReplyEngine.Suggestion> historyReplies =
                SmartReplyEngine.suggest("Давай встретимся завтра?", history, 5);
        check(!historyReplies.isEmpty(), "history suggestions present");
        check("history".equals(historyReplies.get(0).source),
                "best history suggestion ranked first");
        check(uniqueTexts(historyReplies), "history suggestions are deduplicated");
        check(historyReplies.size() <= 5, "history suggestions limit");

        List<SmartReplyEngine.Suggestion> noisy =
                SmartReplyEngine.suggest("Привет!", Arrays.asList("ок", "+", "<sticker>"), 3);
        check(!noisy.isEmpty(), "noise-only history falls back to templates");
        for (SmartReplyEngine.Suggestion suggestion : noisy) {
            check("template".equals(suggestion.source), "noise filtered from history");
        }

        List<SmartReplyEngine.Suggestion> aggressive =
                SmartReplyEngine.suggest("Ты идиот!", null, 3);
        check(containsText(aggressive, "Давай спокойно обсудим."),
                "aggressive fallback is calming");

        List<SmartReplyEngine.Suggestion> greeting =
                SmartReplyEngine.suggest("Привет!", null, 2);
        check(containsText(greeting, "Привет! Как дела?"), "RU greeting template");

        List<SmartReplyEngine.Suggestion> english =
                SmartReplyEngine.suggest("Hello!", null, 2);
        check(containsText(english, "Hi! How are you?"), "EN greeting template");

        List<SmartReplyEngine.Suggestion> limited =
                SmartReplyEngine.suggest("Давай встретимся", history, 2);
        check(limited.size() <= 2, "limit 2 respected");
        List<SmartReplyEngine.Suggestion> defaultLimit =
                SmartReplyEngine.suggest("Давай встретимся", history, 0);
        check(defaultLimit.size() <= 3 && defaultLimit.size() >= 1, "limit 0 uses default");
    }

    // ------------------------------------------------------------------ TextNormalizer

    private static void testTextNormalizer() {
        check("".equals(TextNormalizer.stripEmoji(null)), "stripEmoji null");
        check("".equals(TextNormalizer.stripEmoji("😀😀")), "stripEmoji emoji only");
        check("Привет мир !".equals(TextNormalizer.stripEmoji("Привет 😀 мир ❤️!")),
                "stripEmoji mixed: " + TextNormalizer.stripEmoji("Привет 😀 мир ❤️!"));
        check("Обычный текст".equals(TextNormalizer.stripEmoji("Обычный текст")),
                "stripEmoji plain text");

        check("ноль".equals(TextNormalizer.numberToWordsRu(0)), "RU 0");
        check("один".equals(TextNormalizer.numberToWordsRu(1)), "RU 1");
        check("двадцать один".equals(TextNormalizer.numberToWordsRu(21)), "RU 21");
        check("сто".equals(TextNormalizer.numberToWordsRu(100)), "RU 100");
        check("две тысячи".equals(TextNormalizer.numberToWordsRu(2000)), "RU 2000");
        check("одна тысяча один".equals(TextNormalizer.numberToWordsRu(1001)), "RU 1001");
        check("один миллион".equals(TextNormalizer.numberToWordsRu(1000000)), "RU 1e6");
        check("минус пять".equals(TextNormalizer.numberToWordsRu(-5)), "RU negative");
        check(TextNormalizer.numberToWordsRu(1234567)
                        .equals("один миллион двести тридцать четыре тысячи пятьсот шестьдесят семь"),
                "RU 1234567");
        check(TextNormalizer.numberToWordsRu(Long.MIN_VALUE).contains("квинтиллион"),
                "RU Long.MIN_VALUE exact words");
        check(TextNormalizer.numberToWordsRu(Long.MIN_VALUE).startsWith("минус "),
                "RU Long.MIN_VALUE sign");

        check("zero".equals(TextNormalizer.numberToWordsEn(0)), "EN 0");
        check("twenty one".equals(TextNormalizer.numberToWordsEn(21)), "EN 21");
        check("one hundred".equals(TextNormalizer.numberToWordsEn(100)), "EN 100");
        check("two thousand".equals(TextNormalizer.numberToWordsEn(2000)), "EN 2000");
        check("one million".equals(TextNormalizer.numberToWordsEn(1000000)), "EN 1e6");
        check("minus three".equals(TextNormalizer.numberToWordsEn(-3)), "EN negative");
        check(TextNormalizer.numberToWordsEn(Long.MIN_VALUE).contains("quintillion"),
                "EN Long.MIN_VALUE exact words");

        check("".equals(TextNormalizer.forSpeech(null, "ru")), "forSpeech null");
        check("".equals(TextNormalizer.forSpeech("   ", "ru")), "forSpeech blank");
        String url = TextNormalizer.forSpeech("Привет! Ссылка https://example.com/a", "ru");
        check(url.contains("ссылка") && !url.contains("http"), "URL spoken: " + url);
        String time = TextNormalizer.forSpeech("Встретимся в 18:30", "ru");
        check(time.contains("восемнадцать") && time.contains("тридцать") && !time.contains(":"),
                "time spoken: " + time);
        String money = TextNormalizer.forSpeech("Цена 1000 руб.", "ru");
        check(money.contains("тысяча") && money.contains("рублей") && !hasDigit(money),
                "rubles spoken: " + money);
        String date = TextNormalizer.forSpeech("Дедлайн 05.12.2026", "ru");
        check(date.contains("декабря") && date.contains("две тысячи"), "date spoken: " + date);
        String decimal = TextNormalizer.forSpeech("Вес 12.5 кг", "ru");
        check(decimal.contains("запятая") && !decimal.contains("мая"),
                "decimal not treated as date: " + decimal);
        String dollars = TextNormalizer.forSpeech("It costs $12.5", "en");
        check(dollars.contains("dollars") && dollars.contains("twelve"), "dollars spoken: " + dollars);
        String abbreviations = TextNormalizer.forSpeech("США и РФ", "ru");
        check(abbreviations.contains("Соединённые Штаты")
                && abbreviations.contains("Российская Федерация"), "abbreviations expanded");
        String auto = TextNormalizer.forSpeech("Hello 42", "auto");
        check(auto.contains("forty two"), "auto language number: " + auto);
        String list = TextNormalizer.forSpeech("У меня 5, 6 и 7 яблок", "ru");
        check(list.contains("пять") && list.contains("шесть") && list.contains("семь")
                && !hasDigit(list), "numbers next to punctuation: " + list);
        String zero = TextNormalizer.forSpeech("Было 0, стало 1", "ru");
        check(zero.contains("ноль") && zero.contains("один") && !hasDigit(zero),
                "number before comma: " + zero);
        String garbage = TextNormalizer.forSpeech("!!!@@@###", "ru");
        check(garbage.length() > 0, "garbage does not throw");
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

    private static double norm(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * (double) value;
        }
        return Math.sqrt(sum);
    }

    private static boolean containsText(List<SmartReplyEngine.Suggestion> suggestions, String text) {
        for (SmartReplyEngine.Suggestion suggestion : suggestions) {
            if (text.equals(suggestion.text)) {
                return true;
            }
        }
        return false;
    }

    private static boolean uniqueTexts(List<SmartReplyEngine.Suggestion> suggestions) {
        List<String> seen = new ArrayList<>();
        for (SmartReplyEngine.Suggestion suggestion : suggestions) {
            if (seen.contains(suggestion.text)) {
                return false;
            }
            seen.add(suggestion.text);
        }
        return true;
    }

    private static boolean hasDigit(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
