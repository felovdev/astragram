package com.astragram.core.ui;

/** Small UI enums used by the astraGram settings screens. */
public final class UiOptions {

    private UiOptions() {
    }

    public enum Density {
        COMPACT(0.86f),
        NORMAL(1f),
        COMFORTABLE(1.16f);

        public final float scale;

        Density(float scale) {
            this.scale = scale;
        }

        public int id() {
            return ordinal();
        }

        public static Density fromId(int id) {
            Density[] values = values();
            return id >= 0 && id < values.length ? values[id] : NORMAL;
        }
    }

    public enum Contrast {
        STANDARD(0f),
        MEDIUM(0.5f),
        HIGH(1f);

        public final float level;

        Contrast(float level) {
            this.level = level;
        }

        public int id() {
            return ordinal();
        }

        public static Contrast fromId(int id) {
            Contrast[] values = values();
            return id >= 0 && id < values.length ? values[id] : STANDARD;
        }
    }

    public enum ShapeStyle {
        FULL(28f),
        ROUNDED(20f),
        SQUIRCLE(16f),
        SHARP(0f);

        public final float radiusDp;

        ShapeStyle(float radiusDp) {
            this.radiusDp = radiusDp;
        }

        public int id() {
            return ordinal();
        }

        public static ShapeStyle fromId(int id) {
            ShapeStyle[] values = values();
            return id >= 0 && id < values.length ? values[id] : ROUNDED;
        }
    }

    public enum PanelBehavior {
        /** Panels open as full screens (phones). */
        SCREENS,
        /** Panels open as side-by-side panes (tablets, landscape). */
        SIDE_BY_SIDE,
        /** Follow window size automatically. */
        AUTO;

        public int id() {
            return ordinal();
        }

        public static PanelBehavior fromId(int id) {
            PanelBehavior[] values = values();
            return id >= 0 && id < values.length ? values[id] : AUTO;
        }
    }
}
