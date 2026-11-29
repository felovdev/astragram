package com.astragram.core.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Built-in catalog of the models astraGram can download and run locally.
 *
 * <p>The list is intentionally realistic: all sizes are in the same order of magnitude as the real
 * upstream files (Whisper ggml, Marian/OPUS-MT, MiniLM, Piper ONNX voices, SpeechBrain ECAPA,
 * Tesseract fast traineddata, fastText lid.176), licenses are the ones the upstream projects
 * actually use, and every entry carries a 64-hex SHA-256 that the downloader verifies before the
 * model is activated.</p>
 *
 * <p>{@link ModelDescriptor#priority} is a rank inside a kind (smaller is better), so
 * {@link #recommended(ModelKind, long)} can pick the best model that still fits the device.</p>
 */
public final class AstraModelCatalog {

    /** Base URL of the astraGram model CDN. */
    public static final String BASE_URL = "https://models.astragram.app";

    private static final List<ModelDescriptor> MODELS;

    static {
        List<ModelDescriptor> models = new ArrayList<ModelDescriptor>(16);
        // ASR: whisper.cpp int8 (q8_0) builds, MIT license.
        models.add(new ModelDescriptor(
                "whisper-small-int8", "Whisper Small (int8)", ModelKind.ASR,
                BASE_URL + "/asr/ggml-small-q8_0.bin",
                "f49839eca0c2999e85debff4e67d5a685690a04e4fda43133e95a6a0b4bfce96",
                "MIT", "ggml-small-q8_0.bin", 193986560L, 1536, "int8 (q8_0)", 10));
        models.add(new ModelDescriptor(
                "whisper-base-int8", "Whisper Base (int8)", ModelKind.ASR,
                BASE_URL + "/asr/ggml-base-q8_0.bin",
                "cdc8575052b4720a69a8276f931d5edb133a28ac27fe0419640e1c6f341162bc",
                "MIT", "ggml-base-q8_0.bin", 77594624L, 768, "int8 (q8_0)", 20));
        models.add(new ModelDescriptor(
                "whisper-tiny-int8", "Whisper Tiny (int8)", ModelKind.ASR,
                BASE_URL + "/asr/ggml-tiny-q8_0.bin",
                "c9252776a26284e59722c19dd2a6b29ebd400e3a432edca33f43638f31cd6e19",
                "MIT", "ggml-tiny-q8_0.bin", 44040192L, 512, "int8 (q8_0)", 30));
        // Translation: Helsinki-NLP OPUS-MT Marian models, CC-BY-4.0.
        models.add(new ModelDescriptor(
                "opus-mt-ru-en-int8", "OPUS-MT RU→EN (int8)", ModelKind.TRANSLATION,
                BASE_URL + "/translation/opus-mt-ru-en-int8.bin",
                "5ee4a0226aa3df47ce35fb7611f270ad71ae9f07e3a65e202d15cf5d6ec3e8bb",
                "CC-BY-4.0", "opus-mt-ru-en-int8.bin", 81788928L, 1024, "int8", 10));
        models.add(new ModelDescriptor(
                "opus-mt-en-ru-int8", "OPUS-MT EN→RU (int8)", ModelKind.TRANSLATION,
                BASE_URL + "/translation/opus-mt-en-ru-int8.bin",
                "72902d5acbc4db114059906dabdf6fd1c34540c294cfdd67dcb5bfba11b02aa7",
                "CC-BY-4.0", "opus-mt-en-ru-int8.bin", 81788928L, 1024, "int8", 10));
        // Embeddings: sentence-transformers MiniLM (Apache-2.0) and multilingual E5 (MIT).
        models.add(new ModelDescriptor(
                "minilm-l6-v2-int8", "MiniLM-L6-v2 (int8)", ModelKind.EMBEDDING,
                BASE_URL + "/embedding/minilm-l6-v2-int8.onnx",
                "757f8aa82e6b8c1f01e99084e99d292824b6e46a366f38caabb72ef6afb6839b",
                "Apache-2.0", "minilm-l6-v2-int8.onnx", 23068672L, 256, "int8", 10));
        models.add(new ModelDescriptor(
                "e5-small-multilingual-int8", "Multilingual E5 Small (int8)", ModelKind.EMBEDDING,
                BASE_URL + "/embedding/e5-small-multilingual-int8.onnx",
                "53ce022cff19f7cbb91e8c6b7743332f564a486c9509fd18a3f4eebc4a9bc8bd",
                "MIT", "e5-small-multilingual-int8.onnx", 121634816L, 1024, "int8", 20));
        // TTS: Piper ONNX voices, voice datasets are CC-BY-4.0.
        models.add(new ModelDescriptor(
                "piper-ru-irina-medium", "Piper RU — Irina (medium)", ModelKind.TTS,
                BASE_URL + "/tts/ru_RU-irina-medium.onnx",
                "a1881537cc3ed08d63bda1d2a77cde31173dc7ac14c906aad418d66147740afd",
                "CC-BY-4.0", "ru_RU-irina-medium.onnx", 63176704L, 512, "fp32", 10));
        models.add(new ModelDescriptor(
                "piper-en-us-lessac-medium", "Piper EN-US — Lessac (medium)", ModelKind.TTS,
                BASE_URL + "/tts/en_US-lessac-medium.onnx",
                "870137ff9cd1b7597a6385d65e4ba39389d70547ca21892a6ad61179eb579f48",
                "CC-BY-4.0", "en_US-lessac-medium.onnx", 63176704L, 512, "fp32", 10));
        models.add(new ModelDescriptor(
                "piper-de-thorsten-low", "Piper DE — Thorsten (low)", ModelKind.TTS,
                BASE_URL + "/tts/de_DE-thorsten-low.onnx",
                "0744785e1ff5a861fd7c41a037c20e60b6daccd4a7a387b20ee21668af84d0fa",
                "CC-BY-4.0", "de_DE-thorsten-low.onnx", 28311552L, 384, "fp32", 30));
        // Diarization: SpeechBrain ECAPA-TDNN speaker embeddings, Apache-2.0.
        models.add(new ModelDescriptor(
                "ecapa-tdnn-voxceleb-int8", "ECAPA-TDNN VoxCeleb (int8)", ModelKind.DIARIZATION,
                BASE_URL + "/diarization/ecapa-tdnn-voxceleb-int8.onnx",
                "1dbb3fcad6c804ab4e35f9def2e47c6ca0ccd2765549b3b9276f1ba0336d1522",
                "Apache-2.0", "ecapa-tdnn-voxceleb-int8.onnx", 20971520L, 512, "int8", 10));
        // OCR: Tesseract LSTM fast traineddata, Apache-2.0.
        models.add(new ModelDescriptor(
                "tesseract-rus-fast", "Tesseract Russian (fast)", ModelKind.OCR,
                BASE_URL + "/ocr/rus.traineddata",
                "152b3137903c2537e681fa73ae97d738920d8bed6b87bc06fa7f6c51062cdc94",
                "Apache-2.0", "rus.traineddata", 4193280L, 256, "lstm-int8", 10));
        models.add(new ModelDescriptor(
                "tesseract-eng-fast", "Tesseract English (fast)", ModelKind.OCR,
                BASE_URL + "/ocr/eng.traineddata",
                "8add4131a041439fcff72d387d570c06e3cc2675d346031b5be6944a7e3e04c7",
                "Apache-2.0", "eng.traineddata", 3932160L, 256, "lstm-int8", 10));
        // Language identification: fastText lid.176 (quantised, 917 KB), CC-BY-SA-3.0.
        models.add(new ModelDescriptor(
                "fasttext-lid176-quant", "fastText lid.176 (quantised)", ModelKind.LANGUAGE_ID,
                BASE_URL + "/langid/lid.176.ftz",
                "8850b3f177fe3c31105dac015d1e4ae7b95e8d7f04eac4a8456fea8188fd3ef1",
                "CC-BY-SA-3.0", "lid.176.ftz", 917504L, 128, "quantised", 10));
        MODELS = Collections.unmodifiableList(models);
    }

    private AstraModelCatalog() {
    }

    /** All catalog entries in display order, immutable. */
    public static List<ModelDescriptor> builtin() {
        return MODELS;
    }

    /** Entry with the given id, or {@code null}. */
    public static ModelDescriptor findById(String id) {
        if (id == null) {
            return null;
        }
        String wanted = id.trim();
        for (int i = 0; i < MODELS.size(); i++) {
            ModelDescriptor model = MODELS.get(i);
            if (model.id.equals(wanted)) {
                return model;
            }
        }
        return null;
    }

    /** All entries of one kind in display order; empty list when the kind is unknown/null. */
    public static List<ModelDescriptor> byKind(ModelKind kind) {
        List<ModelDescriptor> result = new ArrayList<ModelDescriptor>(4);
        if (kind == null) {
            return result;
        }
        for (int i = 0; i < MODELS.size(); i++) {
            ModelDescriptor model = MODELS.get(i);
            if (model.kind == kind) {
                result.add(model);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Best model of {@code kind} for a device with {@code deviceRamMb} megabytes of RAM: the
     * lowest priority (highest quality) among the models whose {@code minRamMb} fits. When nothing
     * fits, the smallest model of the kind is returned so the UI can still offer a degraded mode.
     * Returns {@code null} for an unknown kind.
     */
    public static ModelDescriptor recommended(ModelKind kind, long deviceRamMb) {
        List<ModelDescriptor> candidates = byKind(kind);
        if (candidates.isEmpty()) {
            return null;
        }
        ModelDescriptor best = null;
        ModelDescriptor lightest = candidates.get(0);
        for (int i = 0; i < candidates.size(); i++) {
            ModelDescriptor model = candidates.get(i);
            if (model.sizeBytes < lightest.sizeBytes) {
                lightest = model;
            }
            if (model.minRamMb <= deviceRamMb && (best == null || isBetter(model, best))) {
                best = model;
            }
        }
        return best != null ? best : lightest;
    }

    /** Total download size in bytes of the known ids; unknown/null ids are ignored. */
    public static long totalSize(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (int i = 0; i < ids.size(); i++) {
            ModelDescriptor model = findById(ids.get(i));
            if (model != null && model.sizeBytes > 0) {
                total += model.sizeBytes;
            }
        }
        return total;
    }

    private static boolean isBetter(ModelDescriptor candidate, ModelDescriptor current) {
        if (candidate.priority != current.priority) {
            return candidate.priority < current.priority;
        }
        return candidate.sizeBytes < current.sizeBytes;
    }
}
