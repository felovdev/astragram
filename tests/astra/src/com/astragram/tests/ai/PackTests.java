package com.astragram.tests.ai;

import com.astragram.core.ai.AstraModelCatalog;
import com.astragram.core.ai.DictionaryTranslator;
import com.astragram.core.ai.ModelDescriptor;
import com.astragram.core.ai.ModelKind;
import com.astragram.core.ai.ModelManifest;
import com.astragram.core.ai.SpeechSegmenter;
import com.astragram.core.ai.SubtitleBuilder;
import com.astragram.core.ai.TranscriptionPostProcessor;
import com.astragram.core.ai.TranslationEngine;
import com.astragram.core.ai.TranslationResult;
import com.astragram.core.ai.TranslationRouter;
import com.astragram.core.ai.TtsCatalog;
import com.astragram.core.ai.VoiceActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Self-contained checks for the astraGram {@code ai} pack (dictionary translation, model catalog,
 * speech segmentation/diarization, subtitles). Run with a plain JVM:
 *
 * <pre>
 * javac --release 8 -d out $(find src ...) &amp;&amp; java -cp out com.astragram.tests.ai.PackTests
 * </pre>
 */
public final class PackTests {

    private static int passed;
    private static int failed;
    private static final List<String> FAILURES = new ArrayList<String>();

    public static void main(String[] args) {
        try {
            testDictionarySize();
            testDictionaryWords();
            testDictionaryPhrases();
            testCaseAndPunctuation();
            testPartialFlag();
            testGarbageTranslation();
            testRouter();
            testRouterCache();
            testRouterFallback();
            testCatalog();
            testCatalogRecommendations();
            testManifest();
            testManifestGarbage();
            testManifestValidation();
            testVoiceActivity();
            testSyntheticSpeech();
            testSpeechEdgeCases();
            testSubtitles();
            testPostProcessing();
            testTtsCatalog();
        } catch (Throwable t) {
            failed++;
            FAILURES.add("unexpected exception: " + t);
            t.printStackTrace();
        }
        System.out.println();
        System.out.println("PASS=" + passed + " FAIL=" + failed);
        for (int i = 0; i < FAILURES.size(); i++) {
            System.out.println("  FAILED: " + FAILURES.get(i));
        }
        System.exit(failed == 0 ? 0 : 1);
    }

    // ── dictionary ──────────────────────────────────────────────────────────────────────────────

    private static void testDictionarySize() {
        check(DictionaryTranslator.wordCount() >= 600,
                "dictionary has >= 600 words (got " + DictionaryTranslator.wordCount() + ")");
        check(DictionaryTranslator.phraseCount() >= 200,
                "dictionary has >= 200 phrases (got " + DictionaryTranslator.phraseCount() + ")");
        check(DictionaryTranslator.wordCount() == 822,
                "word table size is stable (822)");
        check(DictionaryTranslator.phraseCount() == 343,
                "phrase table size is stable (343)");
    }

    private static void testDictionaryWords() {
        DictionaryTranslator dict = new DictionaryTranslator();
        check("dictionary".equals(dict.id()), "engine id is 'dictionary'");
        check(!dict.name().isEmpty(), "engine name is not empty");
        check(dict.isAvailable(), "dictionary is always available");
        check(dict.supports("ru", "en") && dict.supports("en", "ru"), "supports ru<->en");
        check(dict.supports("auto", "auto"), "supports auto");
        check(!dict.supports("ru", "de"), "does not support ru->de");
        check(!dict.supports(null, null), "null languages are not supported");

        checkEquals("привет", dict.translate("hello", "en", "ru").text, "hello->привет");
        checkEquals("hello", dict.translate("привет", "ru", "en").text, "привет->hello");
        checkEquals("мир", dict.translate("world", "en", "ru").text, "world->мир");
        checkEquals("один", dict.translate("one", "en", "ru").text, "one->один");
        checkEquals("want", dict.translate("хочу", "ru", "en").text,
                "inflected form хочу -> want");
        checkEquals("home", dict.translate("домой", "ru", "en").text,
                "inflected form домой -> home");
        checkEquals("me", dict.translate("мне", "ru", "en").text, "dative мне -> me");
        checkEquals("need", dict.translate("нужно", "ru", "en").text, "нужно -> need");
        checkEquals("work", dict.translate("работаю", "ru", "en").text, "работаю -> work");
        checkEquals("I", dict.translate("я", "ru", "en").text, "ru pronoun я -> I");
        checkEquals("hello there", dict.translate("привет там", "ru", "en").text,
                "multi-word translation keeps spacing");

        TranslationResult hello = dict.translate("hello", "en", "ru");
        check(!hello.partial, "known word is not partial");
        check(hello.confidence > 0.9f, "known word has high confidence");
        check("dictionary".equals(hello.engineId), "result carries engine id");
    }

    private static void testDictionaryPhrases() {
        DictionaryTranslator dict = new DictionaryTranslator();
        checkEquals("как дела", dict.translate("how are you", "en", "ru").text,
                "phrase 'how are you'");
        checkEquals("How are you?", dict.translate("Как дела?", "ru", "en").text,
                "phrase ru->en with punctuation");
        checkEquals("доброе утро", dict.translate("good morning", "en", "ru").text,
                "greedy longest match picks the phrase over two words");
        checkEquals("большое спасибо", dict.translate("thank you very much", "en", "ru").text,
                "four-token phrase matches");
        checkEquals("Я тебя люблю", dict.translate("I love you", "en", "ru").text,
                "capitalised phrase keeps capitalisation");
        checkEquals("I love you", dict.translate("я тебя люблю", "ru", "en").text,
                "English pronoun I is capitalised in output");
        checkEquals("сколько тебе лет", dict.translate("how old are you", "en", "ru").text,
                "question phrase");
        check(dict.translate("i don't know", "en", "ru").text.contains("не знаю"),
                "apostrophe phrase matches");
        checkEquals("с днём рождения", dict.translate("happy birthday", "en", "ru").text,
                "holiday phrase");

        String ru = "Привет, как дела?";
        String en = dict.translate(ru, "ru", "en").text;
        checkEquals("Hello, how are you?", en, "round-trip ru->en");
        checkEquals(ru, dict.translate(en, "en", "ru").text, "round-trip en->ru restores the source");
        String ru2 = "Доброе утро";
        String en2 = dict.translate(ru2, "ru", "en").text;
        checkEquals("Good morning", en2, "round-trip phrase ru->en");
        checkEquals(ru2, dict.translate(en2, "en", "ru").text,
                "round-trip phrase en->ru restores the source");
    }

    private static void testCaseAndPunctuation() {
        DictionaryTranslator dict = new DictionaryTranslator();
        checkEquals("ПРИВЕТ", dict.translate("HELLO", "en", "ru").text, "ALL CAPS is preserved");
        checkEquals("Привет мир", dict.translate("Hello world", "en", "ru").text,
                "first-letter capitalisation is preserved");
        checkEquals("Hello, world!", dict.translate("Привет, мир!", "ru", "en").text,
                "punctuation is preserved");
        checkEquals("Hello, ксюша!", dict.translate("Привет, ксюша!", "ru", "en").text,
                "unknown word is copied through");
        checkEquals("Hello,  world", dict.translate("Привет,  мир", "ru", "en").text,
                "double spaces survive untouched");
        checkEquals("2 + 2", dict.translate("2 + 2", "ru", "en").text,
                "digit-only text passes through");
        check(dict.translate("2 + 2", "ru", "en").confidence == 1.0f,
                "digit-only text is confident");
        checkEquals("", dict.translate("", "ru", "en").text, "empty text stays empty");
        checkEquals("", dict.translate(null, "ru", "en").text, "null text becomes empty");
        checkEquals("   ", dict.translate("   ", "ru", "en").text, "blank text is unchanged");

        TranslationResult auto = dict.translate("Привет", "auto", "en");
        checkEquals("Hello", auto.text, "auto source detects Cyrillic");
        check(!auto.notes.isEmpty(), "auto detection adds a note");

        TranslationResult reverse = dict.translate("hello", "auto", "ru");
        checkEquals("привет", reverse.text, "auto source detects Latin");

        TranslationResult same = dict.translate("привет", "ru", "ru");
        checkEquals("привет", same.text, "same language is not translated");
        check(same.confidence > 0.9f, "same language result is confident");

        TranslationResult unsupported = dict.translate("hola", "es", "ru");
        checkEquals("hola", unsupported.text, "unsupported pair returns source text");
        check(!unsupported.notes.isEmpty(), "unsupported pair explains itself");
        check(unsupported.confidence == 0f, "unsupported pair has zero confidence");
    }

    private static void testPartialFlag() {
        DictionaryTranslator dict = new DictionaryTranslator();
        TranslationResult partial = dict.translate("Привет, дорогой друг", "ru", "en");
        check(partial.partial, "50% unknown words -> partial");
        check(partial.confidence <= 0.45f, "partial translation lowers confidence");
        check(partial.notes.size() > 0, "partial translation explains itself");

        TranslationResult mostlyKnown = dict.translate("Привет мой дорогой друг", "ru", "en");
        check(!mostlyKnown.partial, "25% unknown words -> not partial");

        TranslationResult nothing = dict.translate("ксюша", "ru", "en");
        check(nothing.partial, "nothing translated -> partial");
        check(nothing.confidence == 0f, "nothing translated -> zero confidence");
        checkEquals("ксюша", nothing.text, "nothing translated -> source text");
    }

    private static void testGarbageTranslation() {
        DictionaryTranslator dict = new DictionaryTranslator();
        String[] garbage = {"\u0000\u0001", "!!!???", "𝔘𝔫𝔦𝔠𝔬𝔡𝔢", "\uD800", "  \u0000  ", "1234567890"};
        for (int i = 0; i < garbage.length; i++) {
            TranslationResult result = dict.translate(garbage[i], "auto", "auto");
            check(result != null && result.text != null, "garbage #" + i + " does not throw");
        }
        TranslationResult veryLong = dict.translate(repeat("привет ", 5000), "ru", "en");
        check(veryLong.text.length() > 0, "long input is translated");
    }

    // ── router ─────────────────────────────────────────────────────────────────────────────────

    private static void testRouter() {
        TranslationRouter router = new TranslationRouter();
        router.addEngine(new DictionaryTranslator());
        check(router.engines().size() == 1, "one engine registered");
        router.addEngine(new DictionaryTranslator());
        check(router.engines().size() == 1, "duplicate engine id is ignored");
        router.addEngine(null);
        check(router.engines().size() == 1, "null engine is ignored");

        TranslationResult result = router.translate("Привет, как дела?", "auto", "en");
        checkEquals("Hello, how are you?", result.text, "router translates with auto detection");
        check(!result.partial, "router result is complete");
        check(result.notes.size() > 0, "router explains detected language");

        checkEquals("ru", router.detectLanguage("Привет, мир"), "detect ru");
        checkEquals("en", router.detectLanguage("Hello there"), "detect en");
        checkEquals("unknown", router.detectLanguage("12345"), "detect unknown for digits");
        checkEquals("uk", router.detectLanguage("Привіт, як справи"), "detect uk");
        checkEquals("unknown", router.detectLanguage(null), "detect null");

        TranslationResult same = router.translate("привет", "ru", "ru");
        checkEquals("passthrough", same.engineId, "same language is a passthrough");

        TranslationResult autoTarget = router.translate("привет", "ru", "auto");
        checkEquals("hello", autoTarget.text, "auto target picks English for Russian");

        TranslationResult empty = router.translate("   ", "ru", "en");
        checkEquals("none", empty.engineId, "blank text returns a 'none' result");

        boolean immutable = false;
        try {
            router.engines().add(new DictionaryTranslator());
        } catch (UnsupportedOperationException expected) {
            immutable = true;
        }
        check(immutable, "engines() is immutable");

        TranslationResult nullText = router.translate(null, null, null);
        check(nullText != null && nullText.text.isEmpty(), "null text does not throw");
    }

    private static void testRouterCache() {
        TranslationRouter router = new TranslationRouter();
        router.addEngine(new DictionaryTranslator());
        router.translate("hello", "auto", "ru");
        check(router.cacheSize() == 1, "first translation is cached");
        router.translate("hello", "auto", "ru");
        check(router.cacheSize() == 1, "second identical translation hits the cache");
        for (int i = 0; i < 240; i++) {
            router.translate("hello " + i, "en", "ru");
        }
        check(router.cacheSize() == TranslationRouter.CACHE_LIMIT,
                "LRU cache is capped at " + TranslationRouter.CACHE_LIMIT + " entries");
        router.clearCache();
        check(router.cacheSize() == 0, "cache can be cleared");
    }

    private static void testRouterFallback() {
        TranslationRouter router = new TranslationRouter();
        router.addEngine(new NullEngine());
        router.addEngine(new ThrowingEngine());
        router.addEngine(new UnavailableEngine());
        router.addEngine(new DictionaryTranslator());
        TranslationResult result = router.translate("привет", "auto", "en");
        checkEquals("hello", result.text, "broken engines are skipped");
        check("dictionary".equals(result.engineId), "healthy engine wins");

        TranslationRouter empty = new TranslationRouter();
        TranslationResult fallback = empty.translate("привет", "ru", "en");
        checkEquals("привет", fallback.text, "no engine -> source text");
        checkEquals("none", fallback.engineId, "no engine -> id 'none'");
        check(fallback.partial, "no engine -> partial flag");
        check(!fallback.notes.isEmpty(), "no engine -> Russian note");

        TranslationRouter onlyUnavailable = new TranslationRouter();
        onlyUnavailable.addEngine(new UnavailableEngine());
        TranslationResult unavailable = onlyUnavailable.translate("hello", "en", "ru");
        checkEquals("hello", unavailable.text, "unavailable engine fallback keeps text");

        TranslationRouter throwing = new TranslationRouter();
        throwing.addEngine(new ThrowingEngine());
        TranslationResult thrown = throwing.translate("hello", "en", "ru");
        checkEquals("hello", thrown.text, "throwing engine falls back gracefully");
    }

    // ── catalog ────────────────────────────────────────────────────────────────────────────────

    private static void testCatalog() {
        List<ModelDescriptor> models = AstraModelCatalog.builtin();
        check(models.size() >= 10, "catalog has >= 10 models (got " + models.size() + ")");
        check(models.size() == 14, "catalog size is stable (14)");

        Set<String> ids = new HashSet<String>();
        Set<String> shas = new HashSet<String>();
        for (int i = 0; i < models.size(); i++) {
            ModelDescriptor model = models.get(i);
            ids.add(model.id);
            shas.add(model.sha256);
            check(ModelManifest.validate(model).isEmpty(),
                    "catalog entry '" + model.id + "' is valid: "
                            + ModelManifest.validate(model));
            check(model.url.startsWith("https://models.astragram.app/"),
                    "entry '" + model.id + "' uses the models CDN over HTTPS");
            check(model.sha256.length() == 64 && isHex(model.sha256),
                    "entry '" + model.id + "' has a 64-hex SHA-256");
            check(model.sizeBytes > 100000L, "entry '" + model.id + "' has a realistic size");
            check(model.minRamMb > 0, "entry '" + model.id + "' has a RAM requirement");
            check(ModelManifest.KNOWN_LICENSES.contains(model.license),
                    "entry '" + model.id + "' has a known license");
        }
        check(ids.size() == models.size(), "catalog ids are unique");
        check(shas.size() == models.size(), "catalog hashes are unique");

        ModelKind[] kinds = ModelKind.values();
        for (int i = 0; i < kinds.length; i++) {
            check(!AstraModelCatalog.byKind(kinds[i]).isEmpty(),
                    "kind " + kinds[i] + " has at least one model");
        }
        check(AstraModelCatalog.byKind(null).isEmpty(), "byKind(null) is empty");

        ModelDescriptor tiny = AstraModelCatalog.findById("whisper-tiny-int8");
        check(tiny != null && tiny.kind == ModelKind.ASR, "findById finds whisper-tiny");
        check(AstraModelCatalog.findById(null) == null, "findById(null) is null");
        check(AstraModelCatalog.findById("nope") == null, "findById(unknown) is null");
        check(AstraModelCatalog.byKind(ModelKind.ASR).size() == 3, "three ASR models");

        long total = AstraModelCatalog.totalSize(
                Arrays.asList("whisper-tiny-int8", "opus-mt-ru-en-int8", null, "nope"));
        check(total == 44040192L + 81788928L, "totalSize sums known ids and ignores the rest");
        check(AstraModelCatalog.totalSize(null) == 0L, "totalSize(null) is 0");
    }

    private static void testCatalogRecommendations() {
        check("whisper-small-int8".equals(
                AstraModelCatalog.recommended(ModelKind.ASR, 4096).id), "4 GB RAM -> whisper-small");
        check("whisper-base-int8".equals(
                AstraModelCatalog.recommended(ModelKind.ASR, 800).id), "800 MB RAM -> whisper-base");
        check("whisper-tiny-int8".equals(
                AstraModelCatalog.recommended(ModelKind.ASR, 256).id),
                "tiny device falls back to the lightest model");
        check("minilm-l6-v2-int8".equals(
                AstraModelCatalog.recommended(ModelKind.EMBEDDING, 512).id),
                "512 MB RAM -> MiniLM");
        check(AstraModelCatalog.recommended(null, 1024) == null, "recommended(null) is null");
        check(AstraModelCatalog.recommended(ModelKind.LANGUAGE_ID, 128) != null,
                "language id model fits the smallest device");
    }

    // ── manifest ───────────────────────────────────────────────────────────────────────────────

    private static void testManifest() {
        List<ModelDescriptor> builtin = AstraModelCatalog.builtin();
        String json = ModelManifest.toJson(builtin);
        check(json.contains("\"models\""), "manifest JSON has a models array");
        check(json.contains("\"version\""), "manifest JSON has a version");
        List<ModelDescriptor> parsed = ModelManifest.parse(json);
        check(parsed.size() == builtin.size(), "manifest round-trip keeps all entries");
        boolean equal = true;
        for (int i = 0; i < parsed.size() && i < builtin.size(); i++) {
            if (!parsed.get(i).equals(builtin.get(i))) {
                equal = false;
                break;
            }
        }
        check(equal, "manifest round-trip preserves every field");
        check(ModelManifest.validate(null).contains("model.null"), "validate(null) reports model.null");

        String single = "[{\"id\":\"x-y\",\"name\":\"X\",\"kind\":\"asr\","
                + "\"url\":\"https://models.astragram.app/asr/x.bin\",\"sha256\":\""
                + repeat("a", 64) + "\",\"license\":\"MIT\",\"fileName\":\"x.bin\","
                + "\"sizeBytes\":1000,\"minRamMb\":256,\"quantization\":\"int8\","
                + "\"priority\":10}]";
        List<ModelDescriptor> one = ModelManifest.parse(single);
        check(one.size() == 1, "bare array with lowercase kind parses");
        check(one.get(0).kind == ModelKind.ASR, "lowercase kind is normalised");
        check(ModelManifest.validate(one.get(0)).isEmpty(), "parsed descriptor validates");

        String singleObject = "{\"id\":\"x-y\",\"name\":\"X\",\"kind\":\"ASR\","
                + "\"url\":\"https://models.astragram.app/asr/x.bin\",\"sha256\":\""
                + repeat("a", 64) + "\",\"license\":\"MIT\",\"fileName\":\"x.bin\","
                + "\"sizeBytes\":1000,\"minRamMb\":256,\"quantization\":\"int8\","
                + "\"priority\":10}";
        check(ModelManifest.parse(singleObject).size() == 1, "single object parses");
        check(ModelManifest.parse("{\"models\":[" + singleObject + "]}").size() == 1,
                "object wrapper parses");

        String unknownKind = "[{\"id\":\"x-y\",\"kind\":\"SPEECH\"}]";
        check(ModelManifest.parse(unknownKind).isEmpty(), "unknown kind is skipped");

        String aliases = "[{\"id\":\"x-y\",\"name\":\"X\",\"kind\":\"TTS\","
                + "\"url\":\"https://models.astragram.app/tts/x.bin\",\"sha\":\"" + repeat("b", 64)
                + "\",\"license\":\"MIT\",\"file_name\":\"x.bin\",\"size_bytes\":2048,"
                + "\"min_ram_mb\":128,\"quant\":\"int8\"}]";
        List<ModelDescriptor> alias = ModelManifest.parse(aliases);
        check(alias.size() == 1 && alias.get(0).sizeBytes == 2048L && alias.get(0).minRamMb == 128,
                "snake_case aliases are accepted");
    }

    private static void testManifestGarbage() {
        String[] garbage = {null, "", "   ", "{", "[]", "{}", "null", "42", "\"text\"",
                "[1,2,3]", "[{\"kind\":\"ASR\"}]", "{\"models\":null}", "\u0000\u0001"};
        for (int i = 0; i < garbage.length; i++) {
            List<ModelDescriptor> parsed = ModelManifest.parse(garbage[i]);
            check(parsed != null, "garbage manifest #" + i + " returns a list");
        }
        check(ModelManifest.parse("{\"models\":[{\"id\":\"x\",\"kind\":\"ASR\",\"sha256\":\"zz\"}]}")
                .size() == 1, "structurally valid but semantically broken entries are kept");
    }

    private static void testManifestValidation() {
        ModelDescriptor broken = new ModelDescriptor("BAD ID", "", null, "http://example.com/x",
                "abc", "WTF", "../x.bin", -5L, -1, "", -2);
        List<String> problems = ModelManifest.validate(broken);
        String[] expected = {"id.charset", "name.empty", "kind.null", "url.scheme",
                "sha256.length", "license.unknown", "fileName.traversal", "size.range",
                "ram.range", "quantization.empty", "priority.range"};
        for (int i = 0; i < expected.length; i++) {
            check(problems.contains(expected[i]), "validation reports " + expected[i]);
        }
        check(problems.size() >= expected.length, "validation reports every problem");

        ModelDescriptor noPath = new ModelDescriptor("x-y", "X", ModelKind.ASR,
                "http://models.astragram.app/asr/x.bin", repeat("a", 64), "MIT", "x.bin",
                1000L, 256, "int8", 10);
        check(ModelManifest.validate(noPath).contains("url.scheme"), "http is rejected");

        ModelDescriptor absolutePath = new ModelDescriptor("x-y", "X", ModelKind.ASR,
                "https://models.astragram.app/asr/x.bin", repeat("a", 64), "MIT", "/tmp/x.bin",
                1000L, 256, "int8", 10);
        check(ModelManifest.validate(absolutePath).contains("fileName.path"),
                "absolute file name is rejected");

        ModelDescriptor upperSha = new ModelDescriptor("x-y", "X", ModelKind.ASR,
                "https://models.astragram.app/asr/x.bin", repeat("A", 64), "MIT", "x.bin",
                1000L, 256, "int8", 10);
        check(ModelManifest.validate(upperSha).isEmpty(), "uppercase SHA-256 is accepted");
    }

    // ── VAD & segmentation ─────────────────────────────────────────────────────────────────────

    private static void testVoiceActivity() {
        int sampleRate = 16000;
        check(!VoiceActivity.isSpeech(null, sampleRate), "VAD: null frame is not speech");
        check(!VoiceActivity.isSpeech(new float[8], sampleRate), "VAD: too short is not speech");
        check(!VoiceActivity.isSpeech(new float[400], sampleRate), "VAD: silence is not speech");
        check(!VoiceActivity.isSpeech(sine(400, 16000, 440.0d, 0.3d), 0),
                "VAD: invalid sample rate");
        check(VoiceActivity.isSpeech(sine(400, sampleRate, 440.0d, 0.3d), sampleRate),
                "VAD: 440 Hz tone is speech-like");
        check(VoiceActivity.isSpeech(sine(400, sampleRate, 100.0d, 0.01d), sampleRate),
                "VAD: quiet tone above floor is speech-like");

        float[] alternating = new float[400];
        for (int i = 0; i < alternating.length; i++) {
            alternating[i] = (i % 2 == 0) ? 0.8f : -0.8f;
        }
        check(!VoiceActivity.isSpeech(alternating, sampleRate),
                "VAD: high ZCR noise is rejected");
    }

    private static void testSyntheticSpeech() {
        int sampleRate = 16000;
        float[] pcm = concat(
                silence(8000),
                sine(12800, sampleRate, 440.0d, 0.3d),
                silence(6400),
                sine(12800, sampleRate, 880.0d, 0.3d));
        check(pcm.length == 40000, "synthetic input is 2.5 s at 16 kHz");

        List<SpeechSegmenter.Segment> segments = SpeechSegmenter.segment(pcm, sampleRate, 2);
        check(segments.size() >= 2, "two tones produce >= 2 segments (got " + segments.size() + ")");
        if (segments.size() < 2) {
            logSegments(segments);
            return;
        }
        Set<Integer> speakers = new HashSet<Integer>();
        int changes = 0;
        long previousEnd = 0L;
        for (int i = 0; i < segments.size(); i++) {
            SpeechSegmenter.Segment segment = segments.get(i);
            check(segment.endMs > segment.startMs,
                    "segment #" + i + " has positive duration");
            check(segment.startMs >= previousEnd, "segment #" + i + " does not overlap");
            check(segment.endMs <= 2500L, "segment #" + i + " stays inside the buffer");
            check(segment.energy < 0f, "segment #" + i + " has negative energy in dBFS");
            check(segment.confidence > 0f && segment.confidence <= 1f,
                    "segment #" + i + " confidence is in (0,1]");
            if (i > 0 && segments.get(i - 1).speaker != segment.speaker) {
                changes++;
            }
            speakers.add(segment.speaker);
            previousEnd = segment.endMs;
        }
        check(speakers.size() >= 2, "distinct speakers detected (got " + speakers.size() + ")");
        check(changes >= 1, "at least one speaker change (got " + changes + ")");
        check(segments.get(0).startMs >= 400L && segments.get(0).startMs <= 700L,
                "first tone starts around 0.5 s (got " + segments.get(0).startMs + " ms)");
        check(segments.get(segments.size() - 1).endMs >= 2400L,
                "last tone ends near 2.5 s");

        List<SpeechSegmenter.Segment> again = SpeechSegmenter.segment(pcm, sampleRate, 2);
        boolean deterministic = again.size() == segments.size();
        for (int i = 0; i < again.size() && deterministic; i++) {
            SpeechSegmenter.Segment left = segments.get(i);
            SpeechSegmenter.Segment right = again.get(i);
            deterministic = left.startMs == right.startMs && left.endMs == right.endMs
                    && left.speaker == right.speaker
                    && Float.compare(left.confidence, right.confidence) == 0
                    && Float.compare(left.energy, right.energy) == 0;
        }
        check(deterministic, "segmentation is deterministic across runs");

        List<SpeechSegmenter.Segment> single = SpeechSegmenter.segment(pcm, sampleRate, 1);
        check(single.size() == segments.size(), "maxSpeakers=1 keeps the same segments");
        boolean allZero = true;
        for (int i = 0; i < single.size(); i++) {
            if (single.get(i).speaker != 0) {
                allZero = false;
            }
        }
        check(allZero, "maxSpeakers=1 assigns speaker 0 to everything");

        List<SpeechSegmenter.Segment> continuous = SpeechSegmenter.segment(
                sine(19200, sampleRate, 440.0d, 0.3d), sampleRate, 2);
        check(continuous.size() == 1, "one continuous tone -> one segment");
        check(continuous.get(0).speaker == 0, "one continuous tone -> one speaker");

        List<SpeechSegmenter.Segment> sameTone = SpeechSegmenter.segment(
                concat(silence(8000), sine(12800, sampleRate, 440.0d, 0.3d), silence(6400),
                        sine(12800, sampleRate, 440.0d, 0.3d)), sampleRate, 2);
        check(sameTone.size() >= 2, "same tone twice yields two segments");
        Set<Integer> sameToneSpeakers = new HashSet<Integer>();
        for (int i = 0; i < sameTone.size(); i++) {
            sameToneSpeakers.add(sameTone.get(i).speaker);
        }
        check(sameToneSpeakers.size() == 1,
                "identical timbre stays one speaker (documented stable behaviour)");
    }

    private static void testSpeechEdgeCases() {
        check(SpeechSegmenter.segment(null, 16000, 2).isEmpty(), "null pcm -> empty");
        check(SpeechSegmenter.segment(new float[0], 16000, 2).isEmpty(), "empty pcm -> empty");
        check(SpeechSegmenter.segment(new float[200], 16000, 2).isEmpty(), "short pcm -> empty");
        check(SpeechSegmenter.segment(silence(32000), 16000, 2).isEmpty(), "silence -> empty");
        check(SpeechSegmenter.segment(sine(16000, 16000, 440.0d, 0.3d), 0, 2).isEmpty(),
                "zero sample rate -> empty");
        check(SpeechSegmenter.segment(sine(16000, 16000, 440.0d, 0.3d), -1, 2).isEmpty(),
                "negative sample rate -> empty");

        float[] poisoned = sine(19200, 16000, 440.0d, 0.3d);
        poisoned[500] = Float.NaN;
        poisoned[1000] = Float.POSITIVE_INFINITY;
        poisoned[1500] = Float.NEGATIVE_INFINITY;
        List<SpeechSegmenter.Segment> result = SpeechSegmenter.segment(poisoned, 16000, 2);
        check(result != null, "NaN/Inf samples do not throw");

        List<SpeechSegmenter.Segment> eightK = SpeechSegmenter.segment(
                concat(silence(4000), sine(6400, 8000, 440.0d, 0.3d), silence(3200),
                        sine(6400, 8000, 1200.0d, 0.3d)), 8000, 2);
        check(eightK.size() >= 2, "8 kHz input is segmented too");

        List<SpeechSegmenter.Segment> dc = SpeechSegmenter.segment(
                constant(16000, 0.4f), 16000, 2);
        check(dc != null, "constant DC input does not throw");
    }

    // ── subtitles & post-processing ────────────────────────────────────────────────────────────

    private static void testSubtitles() {
        List<SpeechSegmenter.Segment> segments = new ArrayList<SpeechSegmenter.Segment>();
        segments.add(new SpeechSegmenter.Segment(0L, 1250L, 0, 0.9f, -18f));
        segments.add(new SpeechSegmenter.Segment(1250L, 3000L, 1, 0.8f, -20f));
        List<String> names = new ArrayList<String>();
        names.add("Анна");

        String srt = SubtitleBuilder.toSrt(segments, names);
        check(srt.startsWith("1\n00:00:00,000 --> 00:00:01,250\nАнна\n\n"),
                "SRT starts with the first cue and the known speaker name");
        check(srt.contains("2\n00:00:01,250 --> 00:00:03,000\nСпикер 2\n\n"),
                "SRT falls back to 'Спикер N' for an unnamed speaker");
        check(!srt.contains("null"), "SRT contains no 'null' labels");

        String vtt = SubtitleBuilder.toVtt(segments, names);
        check(vtt.startsWith("WEBVTT\n\n"), "VTT starts with the WEBVTT header");
        check(vtt.contains("00:00:00.000 --> 00:00:01.250"), "VTT timestamps use a dot");
        check(vtt.contains("\nАнна\n") && vtt.contains("Спикер 2"),
                "VTT labels the speaker without text");

        List<String> texts = Arrays.asList("Привет", "Как дела?");
        String srtText = SubtitleBuilder.toSrt(segments, names, texts);
        check(srtText.contains("Анна: Привет\n"), "SRT includes transcript text");
        check(srtText.contains("Спикер 2: Как дела?\n"), "SRT pairs text with the right speaker");
        String vttText = SubtitleBuilder.toVtt(segments, names, texts);
        check(vttText.contains("<v Анна>Привет</v>"), "VTT uses voice tags with text");

        checkEquals("", SubtitleBuilder.toSrt(null, null), "null segments -> empty SRT");
        checkEquals("", SubtitleBuilder.toSrt(new ArrayList<SpeechSegmenter.Segment>(), null),
                "empty segments -> empty SRT");
        checkEquals("WEBVTT\n\n", SubtitleBuilder.toVtt(null, null), "null -> empty VTT");

        List<SpeechSegmenter.Segment> degenerate = new ArrayList<SpeechSegmenter.Segment>();
        degenerate.add(new SpeechSegmenter.Segment(-100L, -100L, -3, 0.5f, -30f));
        String degenerateSrt = SubtitleBuilder.toSrt(degenerate, null);
        check(degenerateSrt.contains("00:00:00,000 --> 00:00:00,001"),
                "negative/zero cues are clamped to a valid range");
        check(degenerateSrt.contains("Спикер 1"), "negative speaker id is clamped to 1");

        List<SpeechSegmenter.Segment> one = new ArrayList<SpeechSegmenter.Segment>();
        one.add(new SpeechSegmenter.Segment(0L, 1000L, 0, 0.9f, -20f));
        String sanitized = SubtitleBuilder.toSrt(one, null,
                Arrays.asList("строка один\nстрока два --> хвост"));
        check(sanitized.contains("Спикер 1: строка один строка два -> хвост"),
                "cue text is sanitised (newlines and arrow)");

        checkEquals("01:02:03,456", SubtitleBuilder.formatSrtTimestamp(3723456L),
                "SRT timestamp formatting");
        checkEquals("00:00:00.000", SubtitleBuilder.formatVttTimestamp(-5L),
                "VTT timestamp clamps negatives");
        checkEquals("00:00:00,000", SubtitleBuilder.formatSrtTimestamp(0L),
                "SRT zero timestamp");
    }

    private static void testPostProcessing() {
        checkEquals("", TranscriptionPostProcessor.cleanup(null, "ru"), "cleanup(null)");
        checkEquals("", TranscriptionPostProcessor.cleanup("   ", "ru"), "cleanup(blank)");
        checkEquals("Привет как дела.", TranscriptionPostProcessor.cleanup(
                "ну привет как дела", "ru"), "leading filler is dropped, caps added");
        checkEquals("Я не знаю.", TranscriptionPostProcessor.cleanup(
                "я я я не знаю", "ru"), "stutter is collapsed");
        checkEquals("Привет, мир.", TranscriptionPostProcessor.cleanup(
                "привет , мир", "ru"), "space before punctuation is fixed");
        checkEquals("Hello world.", TranscriptionPostProcessor.cleanup(
                "hello   world", "en"), "whitespace is collapsed and a full stop is added");
        checkEquals("I think I can.", TranscriptionPostProcessor.cleanup(
                "i think i can", "en"), "English pronoun i becomes I");
        checkEquals("I'm here.", TranscriptionPostProcessor.cleanup(
                "i'm here", "en"), "contracted English i'm becomes I'm");
        checkEquals("Ок", TranscriptionPostProcessor.cleanup("ок", "ru"),
                "single word gets no full stop");
        check(TranscriptionPostProcessor.cleanup("...", "ru").length() == 3,
                "punctuation-only input survives");

        String garbage = "\u0000\u0007  эм эм  \uD800";
        check(TranscriptionPostProcessor.cleanup(garbage, "auto") != null,
                "garbage cleanup does not throw");

        List<SpeechSegmenter.Segment> segments = new ArrayList<SpeechSegmenter.Segment>();
        segments.add(new SpeechSegmenter.Segment(0L, 1000L, 0, 0.9f, -18f));
        segments.add(new SpeechSegmenter.Segment(1000L, 2000L, 0, 0.9f, -18f));
        segments.add(new SpeechSegmenter.Segment(2000L, 3000L, 1, 0.9f, -18f));
        List<String> names = Arrays.asList("Анна", "Борис");
        List<String> texts = Arrays.asList("Привет.", "Как дела?", "Всё хорошо.");
        String joined = TranscriptionPostProcessor.joinBySpeaker(segments, names, texts);
        check(joined.contains("Анна: Привет. Как дела?"),
                "same-speaker turns are merged into one paragraph");
        check(joined.contains("Борис: Всё хорошо."), "next speaker starts a new paragraph");
        String timeline = TranscriptionPostProcessor.joinBySpeaker(segments, names);
        check(timeline.contains("Анна (00:00:00.000 - 00:00:02.000)"),
                "timeline mode reports the turn range");
        checkEquals("", TranscriptionPostProcessor.joinBySpeaker(null, null),
                "null timeline is empty");
    }

    // ── TTS ────────────────────────────────────────────────────────────────────────────────────

    private static void testTtsCatalog() {
        List<TtsCatalog.Voice> voices = TtsCatalog.builtin();
        check(voices.size() >= 8, "TTS catalog has >= 8 voices (got " + voices.size() + ")");
        Set<String> ids = new HashSet<String>();
        boolean local = false;
        boolean cloning = false;
        int russian = 0;
        for (int i = 0; i < voices.size(); i++) {
            TtsCatalog.Voice voice = voices.get(i);
            check(voice != null && !voice.id.isEmpty() && !voice.lang.isEmpty(),
                    "voice #" + i + " is well formed");
            ids.add(voice.id);
            local |= voice.local;
            cloning |= voice.cloningSupported;
            if ("ru".equals(voice.lang)) {
                russian++;
            }
        }
        check(ids.size() == voices.size(), "voice ids are unique");
        check(local, "at least one offline voice exists");
        check(cloning, "at least one cloning voice exists");
        check(russian >= 2, "at least two Russian voices exist");
        check(TtsCatalog.findById("piper-ru-irina-medium") != null, "findById finds a voice");
        check(TtsCatalog.findById(null) == null, "findById(null) is null");
        check(!TtsCatalog.byLang("ru").isEmpty(), "byLang(ru) is not empty");
        check(TtsCatalog.byLang(null).isEmpty(), "byLang(null) is empty");
        boolean allMatch = true;
        List<TtsCatalog.Voice> ruVoices = TtsCatalog.byLang("ru");
        for (int i = 0; i < ruVoices.size(); i++) {
            TtsCatalog.Voice voice = ruVoices.get(i);
            if (!"ru".equals(voice.lang) && !"multi".equals(voice.lang)) {
                allMatch = false;
            }
        }
        check(allMatch, "byLang(ru) only returns ru/multi voices");
    }

    // ── helpers ────────────────────────────────────────────────────────────────────────────────

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            FAILURES.add(message);
        }
    }

    private static void checkEquals(String expected, String actual, String message) {
        if (expected == null ? actual == null : expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            FAILURES.add(message + " — expected [" + expected + "], got [" + actual + "]");
        }
    }

    private static void logSegments(List<SpeechSegmenter.Segment> segments) {
        for (int i = 0; i < segments.size(); i++) {
            System.out.println("  segment: " + segments.get(i));
        }
    }

    private static String repeat(String value, int count) {
        StringBuilder sb = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) {
            sb.append(value);
        }
        return sb.toString();
    }

    private static boolean isHex(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static float[] silence(int samples) {
        return new float[samples];
    }

    private static float[] constant(int samples, float value) {
        float[] out = new float[samples];
        for (int i = 0; i < samples; i++) {
            out[i] = value;
        }
        return out;
    }

    private static float[] sine(int samples, int sampleRate, double frequency, double amplitude) {
        float[] out = new float[samples];
        for (int i = 0; i < samples; i++) {
            out[i] = (float) (amplitude * Math.sin(2.0d * Math.PI * frequency * i / sampleRate));
        }
        return out;
    }

    private static float[] concat(float[]... parts) {
        int total = 0;
        for (int i = 0; i < parts.length; i++) {
            total += parts[i].length;
        }
        float[] out = new float[total];
        int offset = 0;
        for (int i = 0; i < parts.length; i++) {
            System.arraycopy(parts[i], 0, out, offset, parts[i].length);
            offset += parts[i].length;
        }
        return out;
    }

    // ── test doubles ──────────────────────────────────────────────────────────────────────────

    private static final class NullEngine implements TranslationEngine {
        public String id() {
            return "null-engine";
        }

        public String name() {
            return "Null";
        }

        public boolean isAvailable() {
            return true;
        }

        public boolean supports(String from, String to) {
            return true;
        }

        public TranslationResult translate(String text, String from, String to) {
            return null;
        }
    }

    private static final class ThrowingEngine implements TranslationEngine {
        public String id() {
            return "throwing";
        }

        public String name() {
            return "Throwing";
        }

        public boolean isAvailable() {
            return true;
        }

        public boolean supports(String from, String to) {
            return true;
        }

        public TranslationResult translate(String text, String from, String to) {
            throw new IllegalStateException("boom");
        }
    }

    private static final class UnavailableEngine implements TranslationEngine {
        public String id() {
            return "unavailable";
        }

        public String name() {
            return "Unavailable";
        }

        public boolean isAvailable() {
            return false;
        }

        public boolean supports(String from, String to) {
            return true;
        }

        public TranslationResult translate(String text, String from, String to) {
            throw new IllegalStateException("must not be called");
        }
    }

    private PackTests() {
    }
}
