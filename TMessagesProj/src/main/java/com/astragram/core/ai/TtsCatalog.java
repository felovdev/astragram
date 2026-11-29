package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Catalog of text-to-speech voices the client can use.
 *
 * <p>Offline voices are Piper ONNX models (the same files the model manager downloads). One optional
 * cloud voice is listed with {@code local=false} so the UI can show it as unavailable offline;
 * cloning is only advertised where the engine really supports it. Ids match the model ids in
 * {@link AstraModelCatalog} whenever the voice is backed by a downloadable model.</p>
 */
public final class TtsCatalog {

    /** One voice available to the TTS engine. */
    public static final class Voice {
        /** Stable id, also the model id when the voice is a downloadable Piper model. */
        public final String id;
        /** Human-readable name. */
        public final String name;
        /** ISO-639-1 language code, or {@code "multi"} for multilingual engines. */
        public final String lang;
        /** True when the engine supports cloning the user's voice (needs a reference sample). */
        public final boolean cloningSupported;
        /** True when synthesis runs fully on the device. */
        public final boolean local;

        public Voice(String id, String name, String lang, boolean cloningSupported, boolean local) {
            this.id = id == null ? "" : id;
            this.name = name == null ? "" : name;
            this.lang = lang == null ? "" : lang;
            this.cloningSupported = cloningSupported;
            this.local = local;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Voice)) {
                return false;
            }
            Voice o = (Voice) other;
            return cloningSupported == o.cloningSupported
                    && local == o.local
                    && id.equals(o.id)
                    && name.equals(o.name)
                    && lang.equals(o.lang);
        }

        @Override
        public int hashCode() {
            int result = id.hashCode();
            result = 31 * result + name.hashCode();
            result = 31 * result + lang.hashCode();
            result = 31 * result + (cloningSupported ? 1 : 0);
            result = 31 * result + (local ? 1 : 0);
            return result;
        }

        @Override
        public String toString() {
            return "Voice{" + id + ", lang=" + lang + ", local=" + local
                    + ", cloning=" + cloningSupported + '}';
        }
    }

    private static final List<Voice> VOICES;

    static {
        List<Voice> voices = new ArrayList<Voice>(12);
        voices.add(new Voice("piper-ru-irina-medium", "Ирина (русский)", "ru", false, true));
        voices.add(new Voice("piper-ru-dmitri-medium", "Дмитрий (русский)", "ru", false, true));
        voices.add(new Voice("piper-ru-denis-medium", "Денис (русский)", "ru", false, true));
        voices.add(new Voice("piper-en-us-lessac-medium", "Lessac (английский, US)", "en", false, true));
        voices.add(new Voice("piper-en-gb-alan-medium", "Alan (английский, GB)", "en", false, true));
        voices.add(new Voice("piper-de-thorsten-low", "Thorsten (немецкий)", "de", false, true));
        voices.add(new Voice("piper-fr-siwis-medium", "Siwis (французский)", "fr", false, true));
        voices.add(new Voice("piper-es-davefx-medium", "DaveFX (испанский)", "es", false, true));
        voices.add(new Voice("piper-pl-gosia-medium", "Gosia (польский)", "pl", false, true));
        voices.add(new Voice("xtts-v2-multilingual", "XTTS v2 (мультиязычный)", "multi", true, true));
        voices.add(new Voice("astra-neural-ru", "astraGram Neural RU (облако)", "ru", true, false));
        VOICES = Collections.unmodifiableList(voices);
    }

    private TtsCatalog() {
    }

    /** All known voices in display order, immutable. */
    public static List<Voice> builtin() {
        return VOICES;
    }

    /** Voice with the given id, or {@code null}. */
    public static Voice findById(String id) {
        if (id == null) {
            return null;
        }
        String wanted = id.trim();
        for (int i = 0; i < VOICES.size(); i++) {
            Voice voice = VOICES.get(i);
            if (voice.id.equals(wanted)) {
                return voice;
            }
        }
        return null;
    }

    /** Voices for a language code ({@code "ru"}, {@code "en"}, ...); empty list for null. */
    public static List<Voice> byLang(String lang) {
        List<Voice> result = new ArrayList<Voice>(4);
        if (lang == null) {
            return result;
        }
        String wanted = lang.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < VOICES.size(); i++) {
            Voice voice = VOICES.get(i);
            if (voice.lang.equals(wanted) || "multi".equals(voice.lang)) {
                result.add(voice);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
