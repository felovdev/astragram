package com.astragram.android;

import com.astragram.core.feature.AstraFeature;
import com.astragram.core.ui.UiMode;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.GlassOutlineStyle;
import com.exteragram.messenger.HeaderBlurStyle;

import org.telegram.messenger.LiteMode;

/**
 * Fast, allocation-free accessors for switches that upstream code consults on hot paths.
 * Values are cached and refreshed whenever astraGram settings change.
 */
public final class AstraRuntime {

    private static volatile boolean ghostMode;
    private static volatile boolean deletedCache;
    private static volatile boolean watermark;
    private static volatile boolean loaded;

    private AstraRuntime() {
    }

    public static void load() {
        ghostMode = AstraPreferences.settings().isFeatureEnabled(AstraFeature.GHOST_MODE);
        deletedCache = AstraPreferences.settings().isFeatureEnabled(AstraFeature.DELETED_MESSAGES);
        watermark = AstraPreferences.settings().isFeatureEnabled(AstraFeature.SCREENSHOT_WATERMARK);
        try {
            boolean glass = AstraPreferences.settings().getUiMode() == UiMode.LIQUID_GLASS;
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, glass);
            if (glass) {
                ExteraConfig.setGlassOutlineStyle(GlassOutlineStyle.GLARE);
                ExteraConfig.setHeaderBlurStyle(HeaderBlurStyle.PROGRESSIVE);
            }
        } catch (Throwable ignored) {
        }
        loaded = true;
    }

    private static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static boolean isGhostMode() {
        ensureLoaded();
        return ghostMode;
    }

    public static boolean isDeletedCacheEnabled() {
        ensureLoaded();
        return deletedCache;
    }

    public static boolean isWatermarkEnabled() {
        ensureLoaded();
        return watermark;
    }

    public static void onFeatureToggled(AstraFeature feature, boolean enabled) {
        switch (feature) {
            case GHOST_MODE:
                ghostMode = enabled;
                break;
            case DELETED_MESSAGES:
                deletedCache = enabled;
                break;
            case SCREENSHOT_WATERMARK:
                watermark = enabled;
                break;
            default:
                break;
        }
    }
}
