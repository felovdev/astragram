package com.astragram.core.ai;

/**
 * A pluggable offline translation backend: the built-in {@link DictionaryTranslator} today, a
 * bundled OPUS-MT model tomorrow.
 *
 * <p>Implementations must be deterministic, must never touch the network and must not throw on
 * garbage input: return a {@link TranslationResult} that carries the original text instead.
 * {@link TranslationRouter} calls {@link #isAvailable()} and {@link #supports(String, String)}
 * before {@link #translate(String, String, String)}, but every method is expected to be safe when
 * called with {@code null} or with an {@code "auto"} language code.</p>
 */
public interface TranslationEngine {

    String id();

    String name();

    boolean isAvailable();

    boolean supports(String from, String to);

    TranslationResult translate(String text, String from, String to);
}
