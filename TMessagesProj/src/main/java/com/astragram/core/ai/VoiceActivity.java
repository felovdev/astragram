package com.astragram.core.ai;

/**
 * Single-frame voice activity test used for cheap pre-filtering before the full
 * {@link SpeechSegmenter} pipeline runs.
 *
 * <p>The rule is deliberately simple and stateless: a frame is "speech" when its RMS level is above
 * the absolute floor ({@value #MIN_RMS_DB} dBFS) and its zero-crossing rate stays below
 * {@value #MAX_ZCR}. That accepts voiced speech and tonal signals (tones have a near-zero ZCR) while
 * rejecting digital silence and most broadband hiss. Adaptive noise tracking lives in
 * {@link SpeechSegmenter}, where the whole utterance is available.</p>
 */
public final class VoiceActivity {

    /** Absolute RMS floor in dBFS; anything quieter is treated as silence. */
    public static final double MIN_RMS_DB = -45.0d;
    /** Zero-crossing rate above which a frame is considered noise rather than speech. */
    public static final double MAX_ZCR = 0.60d;

    private VoiceActivity() {
    }

    public static boolean isSpeech(float[] frame, int sampleRate) {
        if (frame == null || frame.length < 16 || sampleRate <= 0) {
            return false;
        }
        double sumSquares = 0.0d;
        int crossings = 0;
        boolean previousPositive = false;
        for (int i = 0; i < frame.length; i++) {
            float raw = frame[i];
            double x = Float.isNaN(raw) || Float.isInfinite(raw) ? 0.0d : raw;
            sumSquares += x * x;
            boolean positive = x >= 0.0d;
            if (i > 0 && positive != previousPositive) {
                crossings++;
            }
            previousPositive = positive;
        }
        double mse = sumSquares / frame.length;
        if (mse <= 0.0d) {
            return false;
        }
        double db = 10.0d * Math.log10(mse + 1e-12d);
        double zcr = crossings / (double) (frame.length - 1);
        return db > MIN_RMS_DB && zcr < MAX_ZCR;
    }
}
