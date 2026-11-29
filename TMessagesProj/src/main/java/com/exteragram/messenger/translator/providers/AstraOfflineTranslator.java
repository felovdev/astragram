package com.exteragram.messenger.translator.providers;

import com.astragram.core.ai.DictionaryTranslator;
import com.astragram.core.ai.TranslationResult;
import com.astragram.core.ai.TranslationRouter;
import com.exteragram.messenger.translator.TranslatorUtils;
import com.exteragram.messenger.translator.core.BaseTranslator;
import com.exteragram.messenger.translator.core.TranslationError;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * astraGram offline translation provider. It plugs into exteraGram's translator pipeline so the
 * regular "Translate" action on selected text/messages can run entirely on-device.
 */
public final class AstraOfflineTranslator extends BaseTranslator {

    private static final AstraOfflineTranslator INSTANCE = new AstraOfflineTranslator();

    private static final Set<String> LANGUAGES = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList("ru", "en", "uk")));

    private final TranslationRouter router = new TranslationRouter();

    private AstraOfflineTranslator() {
        router.addEngine(new DictionaryTranslator());
    }

    public static AstraOfflineTranslator getInstance() {
        return INSTANCE;
    }

    @Override
    public Set<String> getSupportedLanguages() {
        return LANGUAGES;
    }

    @Override
    public String getDisplayName() {
        return "astraGram Offline";
    }

    @Override
    public void translate(String text, String fromLang, String toLang,
                          TranslatorUtils.TranslateCallback callback) {
        if (text == null || text.trim().isEmpty()) {
            callback.onSuccess(text == null ? "" : text);
            return;
        }
        String from = normalize(fromLang);
        String to = normalize(toLang);
        if (from != null && !LANGUAGES.contains(from) || to != null && !LANGUAGES.contains(to)) {
            callback.onFailed(TranslationError.LanguageUnsupported.INSTANCE);
            return;
        }
        try {
            TranslationResult result = router.translate(text, from == null ? "auto" : from,
                    to == null ? "auto" : to);
            if (result == null || result.text == null || result.text.isEmpty()) {
                callback.onFailed(TranslationError.Transient.INSTANCE);
            } else {
                callback.onSuccess(result.text);
            }
        } catch (Throwable t) {
            callback.onFailed(TranslationError.Transient.INSTANCE);
        }
    }

    private static String normalize(String language) {
        if (language == null) {
            return null;
        }
        String value = language.trim().toLowerCase(java.util.Locale.US);
        if (value.isEmpty() || "auto".equals(value) || "app".equals(value)) {
            return null;
        }
        int dash = value.indexOf('-');
        return dash > 0 ? value.substring(0, dash) : value;
    }
}
