package com.astragram.core.ui;

/** The three interface modes required by astraGram. */
public enum UiMode {
    CLASSIC,
    LIQUID_GLASS,
    MATERIAL_YOU;

    public static UiMode fromId(int id) {
        UiMode[] values = values();
        if (id < 0 || id >= values.length) {
            return CLASSIC;
        }
        return values[id];
    }

    public int id() {
        return ordinal();
    }
}
