package com.astragram.ui;

import com.astragram.core.ui.GlassConfig;
import com.astragram.core.ui.UiMode;

/** Runtime bridge between astraGram glass settings and the upstream glass renderer. */
public final class AstraGlassTuning {

    private AstraGlassTuning() {
    }

    /** Multiplier applied to the upstream glass blur radii (7dp and 36dp in exteraGram). */
    public static float blurScale() {
        if (AstraTheme.mode() != UiMode.LIQUID_GLASS) {
            return 1f;
        }
        GlassConfig config = AstraTheme.settings().getGlassConfig();
        float reference = 20f;
        return Math.max(0.15f, Math.min(2.2f, config.effectiveBlurDp() / reference));
    }

    /** 1 for HIGH, 2 for BALANCED, 4 for SAVER. Used only by astraGram surfaces. */
    public static int captureDownsample() {
        return AstraTheme.settings().getGlassConfig().captureDownsample();
    }

    public static float opacity() {
        return AstraTheme.settings().getGlassConfig().effectiveOpacity();
    }
}
