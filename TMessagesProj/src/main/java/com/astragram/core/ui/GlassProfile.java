package com.astragram.core.ui;

/** Performance profile for the glass renderer. */
public enum GlassProfile {
    /** Full quality: refraction, high-resolution capture, 60 fps. */
    HIGH,
    /** Reduced capture resolution and refraction strength. */
    BALANCED,
    /** Weak devices / tablets in multi-window: no refraction, low-res capture, 30 fps. */
    SAVER;

    public static GlassProfile fromId(int id) {
        GlassProfile[] values = values();
        if (id < 0 || id >= values.length) {
            return BALANCED;
        }
        return values[id];
    }

    public int id() {
        return ordinal();
    }

    /**
     * Chooses a sensible profile for a device. Pure logic so it can be tested and overridden.
     *
     * @param totalRamMb      total RAM in megabytes
     * @param cores           CPU cores
     * @param lowRamDevice    ActivityManager.isLowRamDevice()
     * @param tablet          screen is large
     * @param multiWindow     activity is in multi-window mode
     */
    public static GlassProfile recommend(long totalRamMb, int cores, boolean lowRamDevice,
                                         boolean tablet, boolean multiWindow) {
        if (lowRamDevice || totalRamMb < 2600 || cores <= 4) {
            return SAVER;
        }
        if (multiWindow) {
            return BALANCED;
        }
        if (tablet && totalRamMb < 4096) {
            return BALANCED;
        }
        if (totalRamMb >= 6000 && cores >= 8) {
            return HIGH;
        }
        return BALANCED;
    }
}
