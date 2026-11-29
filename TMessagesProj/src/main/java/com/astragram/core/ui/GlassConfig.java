package com.astragram.core.ui;

/**
 * Immutable parameters of the Liquid Glass renderer. Values are clamped to safe ranges so a
 * corrupted preference can never produce an invisible or unusable UI.
 */
public final class GlassConfig {

    public final float blurRadiusDp;
    /** 0..1 — strength of background refraction/distortion. */
    public final float refraction;
    /** 0..1 — how opaque the glass tint is. */
    public final float opacity;
    /** 0..1 — specular highlight strength. */
    public final float highlight;
    /** 0..1 — master intensity, scales blur and refraction. */
    public final float intensity;
    /** 0..2 dp — outline width. */
    public final float borderDp;
    public final GlassProfile profile;

    public GlassConfig(float blurRadiusDp, float refraction, float opacity, float highlight,
                       float intensity, float borderDp, GlassProfile profile) {
        this.blurRadiusDp = clamp(blurRadiusDp, 0f, 64f);
        this.refraction = clamp(refraction, 0f, 1f);
        this.opacity = clamp(opacity, 0f, 1f);
        this.highlight = clamp(highlight, 0f, 1f);
        this.intensity = clamp(intensity, 0f, 1f);
        this.borderDp = clamp(borderDp, 0f, 3f);
        this.profile = profile == null ? GlassProfile.BALANCED : profile;
    }

    public static GlassConfig defaults() {
        return new GlassConfig(20f, 0.55f, 0.60f, 0.70f, 0.80f, 1f, GlassProfile.BALANCED);
    }

    public GlassConfig withBlurRadiusDp(float value) {
        return new GlassConfig(value, refraction, opacity, highlight, intensity, borderDp, profile);
    }

    public GlassConfig withRefraction(float value) {
        return new GlassConfig(blurRadiusDp, value, opacity, highlight, intensity, borderDp, profile);
    }

    public GlassConfig withOpacity(float value) {
        return new GlassConfig(blurRadiusDp, refraction, value, highlight, intensity, borderDp, profile);
    }

    public GlassConfig withHighlight(float value) {
        return new GlassConfig(blurRadiusDp, refraction, opacity, value, intensity, borderDp, profile);
    }

    public GlassConfig withIntensity(float value) {
        return new GlassConfig(blurRadiusDp, refraction, opacity, highlight, value, borderDp, profile);
    }

    public GlassConfig withProfile(GlassProfile value) {
        return new GlassConfig(blurRadiusDp, refraction, opacity, highlight, intensity, borderDp, value);
    }

    /** Blur radius actually used by the renderer for the selected profile. */
    public float effectiveBlurDp() {
        float multiplier;
        switch (profile) {
            case HIGH:
                multiplier = 1f;
                break;
            case BALANCED:
                multiplier = 0.75f;
                break;
            case SAVER:
            default:
                multiplier = 0.45f;
                break;
        }
        return clamp(blurRadiusDp * intensity * multiplier, 0f, 64f);
    }

    /** Refraction is disabled in SAVER because it needs an extra shader pass. */
    public float effectiveRefraction() {
        if (profile == GlassProfile.SAVER) {
            return 0f;
        }
        return clamp(refraction * intensity, 0f, 1f);
    }

    public float effectiveOpacity() {
        // Keep the surface readable even at low opacity settings.
        return clamp(0.18f + opacity * 0.72f, 0.18f, 0.95f);
    }

    /** Capture downscale factor: higher = cheaper, blurrier. */
    public int captureDownsample() {
        switch (profile) {
            case HIGH:
                return 1;
            case BALANCED:
                return 2;
            case SAVER:
            default:
                return 4;
        }
    }

    public int targetFps() {
        return profile == GlassProfile.SAVER ? 30 : 60;
    }

    public boolean supportsRefraction() {
        return profile != GlassProfile.SAVER && refraction > 0.01f;
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public String toString() {
        return "GlassConfig{blur=" + blurRadiusDp + "dp, refraction=" + refraction
                + ", opacity=" + opacity + ", highlight=" + highlight
                + ", intensity=" + intensity + ", profile=" + profile + '}';
    }
}
