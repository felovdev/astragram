package com.astragram.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.ui.GlassConfig;
import com.astragram.core.ui.GlassProfile;
import com.astragram.core.ui.UiMode;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.GlassOutlineStyle;
import com.exteragram.messenger.HeaderBlurStyle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.ui.ActionBar.Theme;

/** Applies Classic / Liquid Glass / Material You to the running client. */
public final class AstraThemeController {

    private static final String KEY_PREVIOUS_THEME = "ui.m3.prevTheme";

    private AstraThemeController() {
    }

    public static void apply(UiMode mode) {
        AstraSettings settings = AstraPreferences.settings();
        settings.setUiMode(mode);
        Context context = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (mode == UiMode.LIQUID_GLASS) {
            restoreThemeIfNeeded(settings);
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, true);
            ExteraConfig.setGlassOutlineStyle(GlassOutlineStyle.GLARE);
            ExteraConfig.setHeaderBlurStyle(HeaderBlurStyle.PROGRESSIVE);
            applyGlassProfile(settings, context);
        } else if (mode == UiMode.MATERIAL_YOU) {
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, false);
            applyMonet(settings);
        } else {
            restoreThemeIfNeeded(settings);
            LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, false);
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (org.telegram.ui.LaunchActivity.instance != null) {
                org.telegram.ui.LaunchActivity.instance.rebuildAllFragments(false);
            }
        });
    }

    public static void applyGlassProfile(AstraSettings settings, Context context) {
        if (!settings.isGlassAutoProfile() || context == null) {
            return;
        }
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        long ramMb = 4096;
        boolean lowRam = false;
        int cores = Runtime.getRuntime().availableProcessors();
        if (manager != null) {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            ramMb = info.totalMem / (1024L * 1024L);
            lowRam = manager.isLowRamDevice();
        }
        boolean tablet = AndroidUtilities.isTablet();
        boolean multiWindow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && context instanceof android.app.Activity
                && ((android.app.Activity) context).isInMultiWindowMode();
        GlassProfile profile = GlassProfile.recommend(ramMb, cores, lowRam, tablet, multiWindow);
        GlassConfig config = settings.getGlassConfig().withProfile(profile);
        settings.setGlassConfig(config);
    }

    private static void applyMonet(AstraSettings settings) {
        if (!AstraTheme.supportsRenderEffect()) {
            // Monet themes are only available on Android 12+; astraGram surfaces still use the palette.
            return;
        }
        Theme.ThemeInfo active = Theme.getActiveTheme();
        if (active != null && active.isMonet()) {
            return;
        }
        if (active != null && active.name != null) {
            settings.setString(KEY_PREVIOUS_THEME, active.name);
        }
        Theme.ThemeInfo target = Theme.getTheme(Theme.isCurrentThemeDark() ? "Monet Dark" : "Monet Light");
        if (target != null) {
            Theme.applyTheme(target);
        }
    }

    private static void restoreThemeIfNeeded(AstraSettings settings) {
        String previous = settings.getString(KEY_PREVIOUS_THEME, null);
        if (previous == null) {
            return;
        }
        Theme.ThemeInfo active = Theme.getActiveTheme();
        if (active != null && active.isMonet()) {
            Theme.ThemeInfo target = Theme.getTheme(previous);
            if (target != null) {
                Theme.applyTheme(target);
            }
        }
        settings.setString(KEY_PREVIOUS_THEME, null);
    }
}
