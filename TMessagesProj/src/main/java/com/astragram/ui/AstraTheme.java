package com.astragram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.View;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.ui.GlassConfig;
import com.astragram.core.ui.MaterialPalette;
import com.astragram.core.ui.UiMode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

/** Colour/typography helpers so every astraGram screen stays consistent with Telegram themes. */
public final class AstraTheme {

    public static final int ACCENT = 0xFF6D5DF6;
    public static final int ACCENT_SECONDARY = 0xFF3B82F6;

    private AstraTheme() {
    }

    public static AstraSettings settings() {
        return AstraPreferences.settings();
    }

    public static UiMode mode() {
        return settings().getUiMode();
    }

    public static boolean isGlass() {
        return mode() == UiMode.LIQUID_GLASS;
    }

    public static boolean isMaterial() {
        return mode() == UiMode.MATERIAL_YOU;
    }

    public static boolean isDark() {
        return Theme.isCurrentThemeDark();
    }

    public static int pageBackground() {
        if (isMaterial()) {
            return palette().surface;
        }
        return Theme.getColor(Theme.key_windowBackgroundGray);
    }

    public static int cardColor() {
        if (isMaterial()) {
            return palette().surfaceVariant;
        }
        if (isGlass()) {
            return isDark() ? 0x33FFFFFF : 0x99FFFFFF;
        }
        return Theme.getColor(Theme.key_windowBackgroundWhite);
    }

    public static int textPrimary() {
        if (isMaterial()) {
            return palette().onSurface;
        }
        return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
    }

    public static int textSecondary() {
        if (isMaterial()) {
            return palette().onSurfaceVariant;
        }
        return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
    }

    public static int accent() {
        if (isMaterial()) {
            return palette().primary;
        }
        int themed = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
        return themed == 0 ? ACCENT : themed;
    }

    public static int outline() {
        if (isMaterial()) {
            return palette().outline;
        }
        return isDark() ? 0x33FFFFFF : 0x1A000000;
    }

    public static int glassTint() {
        GlassConfig config = settings().getGlassConfig();
        int base = isDark() ? Color.WHITE : Color.WHITE;
        int alpha = (int) (config.effectiveOpacity() * 0.55f * 255);
        return (alpha << 24) | (base & 0x00FFFFFF);
    }

    public static float radiusPx() {
        float dp = settings().getCornersDp();
        if (isMaterial()) {
            dp = settings().getM3Shape().radiusDp;
        }
        return AndroidUtilities.dp(dp);
    }

    public static float smallRadiusPx() {
        return Math.max(AndroidUtilities.dp(8), radiusPx() * 0.6f);
    }

    public static int densityPadding() {
        return AndroidUtilities.dp(14f * settings().getDensity().scale);
    }

    public static MaterialPalette palette() {
        boolean dark = isDark();
        int seed = ACCENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && settings().getBoolean(AstraSettings.KEY_M3_DYNAMIC, true)) {
            try {
                seed = org.telegram.messenger.ApplicationLoader.applicationContext.getResources()
                        .getColor(android.R.color.system_accent1_500);
            } catch (Throwable ignored) {
                seed = ACCENT;
            }
        }
        String configured = settings().getM3Seed();
        if (configured != null && configured.startsWith("#")) {
            try {
                seed = Color.parseColor(configured);
            } catch (IllegalArgumentException ignored) {
                seed = ACCENT;
            }
        }
        return MaterialPalette.of(seed, dark, settings().getM3Contrast().level);
    }

    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radiusPx);
        return drawable;
    }

    public static Drawable cardBackground(Context context) {
        GradientDrawable drawable = rounded(cardColor(), radiusPx());
        if (isGlass() || isMaterial()) {
            drawable.setStroke(AndroidUtilities.dp(1), outline());
        }
        return drawable;
    }

    public static Drawable rowRipple(Context context) {
        GradientDrawable mask = rounded(0xFFFFFFFF, smallRadiusPx());
        return new RippleDrawable(ColorStateList.valueOf(isDark() ? 0x33FFFFFF : 0x1F000000), null, mask);
    }

    public static void applyCard(View view) {
        view.setBackground(cardBackground(view.getContext()));
        if (!isGlass() && !isMaterial()) {
            view.setElevation(AndroidUtilities.dp(1f));
        } else {
            view.setElevation(0f);
        }
    }

    public static int alpha(int color, float factor) {
        int a = (int) (((color >>> 24) & 0xFF) * factor);
        return (a << 24) | (color & 0x00FFFFFF);
    }

    public static boolean supportsRenderEffect() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
    }

    public static boolean supportsAgsl() {
        return Build.VERSION.SDK_INT >= 33;
    }
}
