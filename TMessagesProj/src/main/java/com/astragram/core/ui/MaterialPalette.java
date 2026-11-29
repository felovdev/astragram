package com.astragram.core.ui;

/**
 * Small Material-3-like tonal palette built from one seed colour. It is intentionally simpler than
 * HCT but keeps the important properties: consistent hue, controlled chroma, and WCAG-checkable
 * contrast for text on surfaces.
 */
public final class MaterialPalette {

    public final int seed;
    public final boolean dark;
    public final float contrast;

    public final int primary;
    public final int onPrimary;
    public final int primaryContainer;
    public final int onPrimaryContainer;
    public final int surface;
    public final int onSurface;
    public final int surfaceVariant;
    public final int onSurfaceVariant;
    public final int outline;
    public final int secondaryContainer;
    public final int onSecondaryContainer;
    public final int error;

    private MaterialPalette(int seed, boolean dark, float contrast, int primary, int onPrimary,
                            int primaryContainer, int onPrimaryContainer, int surface, int onSurface,
                            int surfaceVariant, int onSurfaceVariant, int outline,
                            int secondaryContainer, int onSecondaryContainer, int error) {
        this.seed = seed;
        this.dark = dark;
        this.contrast = contrast;
        this.primary = primary;
        this.onPrimary = onPrimary;
        this.primaryContainer = primaryContainer;
        this.onPrimaryContainer = onPrimaryContainer;
        this.surface = surface;
        this.onSurface = onSurface;
        this.surfaceVariant = surfaceVariant;
        this.onSurfaceVariant = onSurfaceVariant;
        this.outline = outline;
        this.secondaryContainer = secondaryContainer;
        this.onSecondaryContainer = onSecondaryContainer;
        this.error = error;
    }

    public static MaterialPalette of(int seed, boolean dark, float contrast) {
        float c = clamp(contrast, 0f, 1f);
        float[] hsl = new float[3];
        rgbToHsl(seed, hsl);
        float hue = hsl[0];
        float sat = Math.max(0.18f, Math.min(0.72f, hsl[1]));
        // High contrast widens the lightness difference between surfaces and content.
        float surfaceLight = dark ? 0.10f - c * 0.04f : 0.98f - c * 0.03f;
        float onSurfaceLight = dark ? 0.94f : 0.12f;
        float primaryLight = dark ? 0.76f - c * 0.08f : 0.42f - c * 0.10f;

        int primary = hsl(hue, sat, primaryLight);
        int onPrimary = luminance(primary) > 0.45 ? hsl(hue, 0.30f, 0.10f) : 0xFFFFFFFF;
        int primaryContainer = dark ? hsl(hue, sat * 0.85f, 0.28f - c * 0.05f)
                : hsl(hue, sat * 0.55f, 0.90f - c * 0.04f);
        int onPrimaryContainer = dark ? hsl(hue, 0.35f, 0.92f) : hsl(hue, 0.55f, 0.20f);
        int surface = hsl(hue, Math.min(sat, 0.10f), surfaceLight);
        int onSurface = hsl(hue, Math.min(sat, 0.12f), onSurfaceLight);
        int surfaceVariant = dark ? hsl(hue, Math.min(sat, 0.16f), 0.20f + c * 0.04f)
                : hsl(hue, Math.min(sat, 0.16f), 0.91f - c * 0.05f);
        int onSurfaceVariant = dark ? hsl(hue, 0.14f, 0.82f) : hsl(hue, 0.16f, 0.32f);
        int outline = dark ? hsl(hue, 0.10f, 0.48f) : hsl(hue, 0.10f, 0.56f);
        int secondaryContainer = dark ? hsl((hue + 40f) % 360f, sat * 0.55f, 0.28f)
                : hsl((hue + 40f) % 360f, sat * 0.40f, 0.88f);
        int onSecondaryContainer = dark ? hsl(hue, 0.25f, 0.90f) : hsl(hue, 0.45f, 0.22f);
        int error = dark ? 0xFFFFB4AB : 0xFFB3261E;
        return new MaterialPalette(seed, dark, c, primary, onPrimary, primaryContainer,
                onPrimaryContainer, surface, onSurface, surfaceVariant, onSurfaceVariant,
                outline, secondaryContainer, onSecondaryContainer, error);
    }

    public static MaterialPalette fromSystem(int systemPrimary, int systemSurface, boolean dark) {
        MaterialPalette base = of(systemPrimary, dark, 0f);
        return new MaterialPalette(systemPrimary, dark, 0f,
                systemPrimary, base.onPrimary, base.primaryContainer, base.onPrimaryContainer,
                systemSurface, base.onSurface, base.surfaceVariant, base.onSurfaceVariant,
                base.outline, base.secondaryContainer, base.onSecondaryContainer, base.error);
    }

    /** WCAG relative luminance 0..1. */
    public static double luminance(int color) {
        double r = channel((color >> 16) & 0xFF);
        double g = channel((color >> 8) & 0xFF);
        double b = channel(color & 0xFF);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    /** WCAG contrast ratio between two opaque colours, 1..21. */
    public static double contrastRatio(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        double lighter = Math.max(la, lb);
        double darker = Math.min(la, lb);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public boolean isReadable(int foreground, int background) {
        return contrastRatio(foreground, background) >= 4.5;
    }

    public int blend(int a, int b, float ratio) {
        float t = clamp(ratio, 0f, 1f);
        int alpha = (int) (((a >>> 24) & 0xFF) * (1 - t) + ((b >>> 24) & 0xFF) * t);
        int red = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int green = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int blue = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static double channel(int value) {
        double s = value / 255.0;
        return s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    private static void rgbToHsl(int color, float[] out) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float h;
        float s;
        float l = (max + min) / 2f;
        if (max == min) {
            h = 0f;
            s = 0f;
        } else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6f : 0f);
            } else if (max == g) {
                h = (b - r) / d + 2f;
            } else {
                h = (r - g) / d + 4f;
            }
            h *= 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    private static int hsl(float h, float s, float l) {
        float hue = ((h % 360f) + 360f) % 360f / 360f;
        float sat = clamp(s, 0f, 1f);
        float light = clamp(l, 0f, 1f);
        float q = light < 0.5f ? light * (1f + sat) : light + sat - light * sat;
        float p = 2f * light - q;
        int r = Math.round(hueToRgb(p, q, hue + 1f / 3f) * 255f);
        int g = Math.round(hueToRgb(p, q, hue) * 255f);
        int b = Math.round(hueToRgb(p, q, hue - 1f / 3f) * 255f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float hueToRgb(float p, float q, float t) {
        float v = t;
        if (v < 0f) {
            v += 1f;
        }
        if (v > 1f) {
            v -= 1f;
        }
        if (v < 1f / 6f) {
            return p + (q - p) * 6f * v;
        }
        if (v < 1f / 2f) {
            return q;
        }
        if (v < 2f / 3f) {
            return p + (q - p) * (2f / 3f - v) * 6f;
        }
        return p;
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
