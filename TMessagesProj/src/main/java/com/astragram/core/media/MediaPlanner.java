package com.astragram.core.media;

import java.util.Locale;

/**
 * Media planning helpers: a GIF encoding plan that fits a byte budget and an audio size
 * estimator.
 *
 * <p>{@link #gifPlan(int, int, long, int)} searches a deterministic grid of frame rates,
 * scales and palette sizes and picks the highest-quality combination whose estimated size fits
 * {@code maxBytes}. If even the smallest plan does not fit, the smallest supported plan is
 * returned — the caller should then reject or shorten the clip.</p>
 */
public final class MediaPlanner {

    public static final int MIN_FPS = 5;
    public static final int MAX_FPS = 30;
    public static final int MIN_SCALE_PERCENT = 10;
    public static final int MAX_SCALE_PERCENT = 100;
    public static final int MIN_COLORS = 2;
    public static final int MAX_COLORS = 256;

    /** Source frame rate; the {@code frames} argument is expected to be measured at this rate. */
    private static final int BASE_FPS = 30;
    private static final int MAX_DIMENSION = 4096;
    private static final int MAX_FRAMES = 20000;

    private static final int[] FPS_STEPS = {30, 24, 20, 15, 12, 10, 8, 5};
    private static final int[] SCALE_STEPS = {100, 90, 80, 70, 60, 50, 40, 33, 25, 20, 15, 10};
    private static final int[] COLOR_STEPS = {256, 128, 64, 32, 16, 8, 4, 2};

    private MediaPlanner() {
    }

    /**
     * Chooses GIF parameters so that the estimated animation size stays within {@code maxBytes}.
     *
     * @param width    source width in pixels, clamped to {@code 1..4096} (defaults to 320)
     * @param height   source height in pixels, clamped to {@code 1..4096} (defaults to 240)
     * @param maxBytes byte budget; {@code <= 0} produces the minimal plan
     * @param frames   source frame count at 30 fps (the plan re-times frames to the chosen fps)
     * @return {@code int[] {fps, scalePercent, colors}} within the documented bounds
     */
    public static int[] gifPlan(int width, int height, long maxBytes, int frames) {
        int w = clampDimension(width, 320);
        int h = clampDimension(height, 240);
        int frameCount = frames <= 0 ? 1 : Math.min(frames, MAX_FRAMES);
        long budget = maxBytes <= 0 ? 0L : maxBytes;

        int[] best = {MIN_FPS, MIN_SCALE_PERCENT, MIN_COLORS};
        double bestQuality = -1.0;
        for (int scale : SCALE_STEPS) {
            for (int fps : FPS_STEPS) {
                for (int colors : COLOR_STEPS) {
                    long estimate = estimateGifBytes(w, h, scale, fps, colors, frameCount);
                    if (estimate > budget) {
                        continue;
                    }
                    double quality = quality(w, h, scale, fps, colors);
                    if (quality > bestQuality + 1e-9) {
                        bestQuality = quality;
                        best[0] = fps;
                        best[1] = scale;
                        best[2] = colors;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Estimated encoded audio size for a constant bitrate stream (container overhead ignored).
     * Non-positive arguments return {@code 0}; overflow saturates at {@link Long#MAX_VALUE}.
     */
    public static long estimateAudioBytes(int seconds, int kbps) {
        if (seconds <= 0 || kbps <= 0) {
            return 0L;
        }
        double bytes = (double) seconds * (double) kbps * 1000.0 / 8.0;
        if (bytes >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) bytes;
    }

    /* --------------------------------------------------------------- internals */

    private static long estimateGifBytes(int width, int height, int scale, int fps, int colors,
                                         int frames) {
        int scaledWidth = Math.max(1, (int) Math.round(width * scale / 100.0));
        int scaledHeight = Math.max(1, (int) Math.round(height * scale / 100.0));
        int bits = bitsForColors(colors);
        int effectiveFrames = Math.max(1, (int) Math.round(frames * fps / (double) BASE_FPS));
        // LZW-compressed indexed frame (~45% of raw bits) plus a per-frame header.
        double frameBytes = (double) scaledWidth * scaledHeight * bits / 8.0 * 0.45 + 24.0;
        double total = 512.0 + effectiveFrames * frameBytes;
        if (total >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) Math.ceil(total);
    }

    private static double quality(int width, int height, int scale, int fps, int colors) {
        double pixels = (double) width * scale / 100.0 * height * scale / 100.0;
        // Perceptual weights: resolution matters most, then palette depth, then frame rate.
        // Without the sub-linear exponent the search happily produces 2-colour full-size GIFs.
        double fpsFactor = Math.pow(fps / (double) BASE_FPS, 0.7);
        double colorFactor = bitsForColors(colors) / 8.0;
        return Math.pow(pixels, 0.7) * colorFactor * fpsFactor;
    }

    private static int bitsForColors(int colors) {
        int bits = 1;
        while ((1 << bits) < colors && bits < 8) {
            bits++;
        }
        return bits;
    }

    private static int clampDimension(int value, int fallback) {
        if (value <= 0) {
            return fallback;
        }
        return Math.min(MAX_DIMENSION, value);
    }

    /** Locale-independent debug string, mainly for logs. */
    public static String describe(int[] plan) {
        if (plan == null || plan.length < 3) {
            return "";
        }
        return String.format(Locale.ROOT, "%d fps, %d%%, %d colors", plan[0], plan[1], plan[2]);
    }
}
