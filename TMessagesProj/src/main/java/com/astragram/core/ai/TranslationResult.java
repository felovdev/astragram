package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable outcome of a single translation attempt.
 *
 * <p>User-facing {@link #notes} are in Russian, machine-readable identifiers are Latin. An empty
 * {@link #text} never happens for a successful route: the router falls back to the untranslated
 * source text, so callers can always display something.</p>
 */
public final class TranslationResult {

    /** Translated text (or the source text when nothing could be translated). Never null. */
    public final String text;
    /** Id of the engine that produced the result, {@code "none"} for a router fallback. */
    public final String engineId;
    /** 0..1, how much of the result can be trusted. */
    public final float confidence;
    /** True when a noticeable part of the source was left untranslated. */
    public final boolean partial;
    /** Human-readable Russian notes (dictionary coverage, fallbacks, detect hints). */
    public final List<String> notes;

    public TranslationResult(String text, String engineId, float confidence, boolean partial,
                             List<String> notes) {
        this.text = text == null ? "" : text;
        this.engineId = engineId == null ? "" : engineId;
        this.confidence = clamp(confidence);
        this.partial = partial;
        this.notes = notes == null || notes.isEmpty()
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(notes));
    }

    /** Source text returned unchanged by the router because no engine could handle the pair. */
    public static TranslationResult passthrough(String text, String note) {
        List<String> notes = new ArrayList<String>(1);
        if (note != null && !note.isEmpty()) {
            notes.add(note);
        }
        return new TranslationResult(text, "none", 0f, true, notes);
    }

    private static float clamp(float value) {
        if (Float.isNaN(value)) {
            return 0f;
        }
        if (value < 0f) {
            return 0f;
        }
        if (value > 1f) {
            return 1f;
        }
        return value;
    }

    public boolean isEmpty() {
        return text.isEmpty();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder(64);
        sb.append("TranslationResult{engine=").append(engineId)
                .append(", confidence=").append(confidence)
                .append(", partial=").append(partial)
                .append(", text=").append(text);
        if (!notes.isEmpty()) {
            sb.append(", notes=").append(notes);
        }
        return sb.append('}').toString();
    }
}
