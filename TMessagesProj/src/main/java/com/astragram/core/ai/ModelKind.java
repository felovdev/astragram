package com.astragram.core.ai;

/**
 * Kind of an on-device model the astraGram client can download and run locally.
 *
 * <p>Every kind is backed by at least one entry in {@link AstraModelCatalog}; the settings UI groups
 * the model manager by this enum.</p>
 */
public enum ModelKind {
    /** Text translation (OPUS-MT and friends). */
    TRANSLATION,
    /** Speech recognition / transcription (Whisper). */
    ASR,
    /** Speaker diarization embeddings (ECAPA-TDNN). */
    DIARIZATION,
    /** Sentence embeddings for semantic search. */
    EMBEDDING,
    /** Text-to-speech voices (Piper). */
    TTS,
    /** Optical character recognition (Tesseract). */
    OCR,
    /** Language identification of a text (fastText lid.176). */
    LANGUAGE_ID
}
