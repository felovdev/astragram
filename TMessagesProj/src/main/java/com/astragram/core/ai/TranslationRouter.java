package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ordered, fault-tolerant front door to every available {@link TranslationEngine}.
 *
 * <p>Engines are consulted in registration order; unavailable engines and engines that do not
 * support the requested pair are skipped without an exception escaping. The first usable result is
 * cached in a small LRU ({@value #CACHE_LIMIT} entries). When nothing can translate the pair the
 * router returns the original text with a Russian note and {@code engineId="none"} instead of
 * failing: offline translation must never break the chat UI.</p>
 *
 * <p>{@code "auto"} is accepted on either side. The right side is resolved from
 * {@link #detectLanguage(String)} (Cyrillic/Latin script, Ukrainian letters included); if the
 * script is unknown the router keeps {@code "auto"} and lets the engines decide.</p>
 */
public final class TranslationRouter {

    /** Hard limit of the LRU result cache. */
    public static final int CACHE_LIMIT = 200;

    private final List<TranslationEngine> engines = new ArrayList<TranslationEngine>();
    private final Map<String, TranslationResult> cache =
            new LinkedHashMap<String, TranslationResult>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, TranslationResult> eldest) {
                    return size() > CACHE_LIMIT;
                }
            };

    public TranslationRouter() {
    }

    /**
     * Appends an engine to the routing order. Engines with a duplicate id or a blank id are
     * ignored; {@code null} is ignored as well.
     */
    public void addEngine(TranslationEngine engine) {
        if (engine == null) {
            return;
        }
        String id = safeId(engine);
        if (id.isEmpty()) {
            return;
        }
        for (int i = 0; i < engines.size(); i++) {
            if (id.equals(safeId(engines.get(i)))) {
                return;
            }
        }
        engines.add(engine);
    }

    public TranslationResult translate(String text, String from, String to) {
        String original = text == null ? "" : text;
        String src = normalizeLang(from);
        String dst = normalizeLang(to);
        List<String> notes = new ArrayList<String>();

        if (src.isEmpty() || "auto".equals(src)) {
            src = detectLanguage(original);
            if ("unknown".equals(src)) {
                src = "auto";
                notes.add("Язык текста не распознан, движки попробуют определить его сами.");
            } else {
                notes.add("Язык исходного текста: " + languageName(src) + ".");
            }
        }
        if (dst.isEmpty() || "auto".equals(dst)) {
            dst = "auto";
        }
        if ("auto".equals(dst)) {
            if ("auto".equals(src)) {
                dst = "en";
            } else {
                dst = src.equals("ru") ? "en" : "ru";
            }
            notes.add("Целевой язык: " + languageName(dst) + ".");
        }
        if (original.trim().isEmpty()) {
            notes.add("Пустой текст: переводить нечего.");
            return new TranslationResult(original, "none", 0f, false, notes);
        }
        if (src.equals(dst) && !"auto".equals(src)) {
            notes.add("Язык текста совпадает с целевым, перевод не нужен.");
            return new TranslationResult(original, "passthrough", 1f, false, notes);
        }

        String cacheKey = src + '\u0000' + dst + '\u0000' + original;
        TranslationResult cached = cache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        TranslationResult weak = null;
        for (TranslationEngine engine : engines) {
            if (!safeAvailable(engine)) {
                continue;
            }
            if (!safeSupports(engine, src, dst)) {
                continue;
            }
            TranslationResult result;
            try {
                result = engine.translate(original, src, dst);
            } catch (RuntimeException ignored) {
                notes.add("Движок " + safeId(engine) + " завершился с ошибкой.");
                continue;
            }
            if (result == null || result.text == null || result.text.isEmpty()) {
                continue;
            }
            boolean meaningful = result.confidence > 0.01f || !result.text.equals(original);
            if (!meaningful) {
                if (weak == null) {
                    weak = result;
                }
                continue;
            }
            if (!notes.isEmpty()) {
                // Keep the engine's own notes and add what the router learned (detected language,
                // skipped broken engines) so the UI can explain the result honestly.
                List<String> merged = new ArrayList<String>(result.notes.size() + notes.size());
                merged.addAll(result.notes);
                merged.addAll(notes);
                result = new TranslationResult(result.text, result.engineId, result.confidence,
                        result.partial, merged);
            }
            cache.put(cacheKey, result);
            return result;
        }
        if (weak != null) {
            return weak;
        }
        notes.add("Нет движка перевода для пары " + src + "→" + dst + ".");
        notes.add("Установите модель перевода в каталоге моделей или используйте встроенный словарь.");
        return new TranslationResult(original, "none", 0f, true, notes);
    }

    /**
     * Language guess used for {@code "auto"}: script heuristics with a Ukrainian special case
     * (і, ї, є, ґ). Returns {@code "ru"}, {@code "en"}, {@code "uk"} or {@code "unknown"}.
     */
    public String detectLanguage(String text) {
        if (text == null) {
            return "unknown";
        }
        int cyrillic = 0;
        int latin = 0;
        boolean ukrainian = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.CYRILLIC
                    || block == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY) {
                cyrillic++;
                char lower = Character.toLowerCase(c);
                if (lower == '\u0456' || lower == '\u0457' || lower == '\u0454' || lower == '\u0491') {
                    ukrainian = true;
                }
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        if (cyrillic == 0 && latin == 0) {
            return "unknown";
        }
        if (cyrillic > 0 && cyrillic >= latin) {
            return ukrainian ? "uk" : "ru";
        }
        return "en";
    }

    /** Immutable snapshot of the routing order. */
    public List<TranslationEngine> engines() {
        return Collections.unmodifiableList(new ArrayList<TranslationEngine>(engines));
    }

    /** Number of cached translations, never more than {@link #CACHE_LIMIT}. */
    public int cacheSize() {
        return cache.size();
    }

    public void clearCache() {
        cache.clear();
    }

    private static boolean safeAvailable(TranslationEngine engine) {
        try {
            return engine.isAvailable();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean safeSupports(TranslationEngine engine, String src, String dst) {
        try {
            if (engine.supports(src, dst)) {
                return true;
            }
            return "auto".equals(src) && engine.supports("auto", dst);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static String safeId(TranslationEngine engine) {
        try {
            String id = engine.id();
            return id == null ? "" : id.trim();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String normalizeLang(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }

    private static String languageName(String code) {
        if ("ru".equals(code)) {
            return "русский";
        }
        if ("en".equals(code)) {
            return "английский";
        }
        if ("uk".equals(code)) {
            return "украинский";
        }
        return "неизвестный";
    }
}
