package com.astragram.core.premium;

import com.astragram.core.AstraBuild;

/**
 * Zero-width local-premium marker used to signal the badge to other astraGram clients through a
 * regular profile field. Other Telegram clients render the marker as nothing, so it does not alter
 * the visible profile; astraGram strips it before displaying/copying the text.
 */
public final class PremiumBadge {

    private PremiumBadge() {
    }

    public static String mark(String text) {
        String clean = strip(text);
        return clean + AstraBuild.BADGE_MARKER;
    }

    public static boolean hasMark(String text) {
        return text != null && text.contains(AstraBuild.BADGE_MARKER);
    }

    public static String strip(String text) {
        if (text == null) {
            return "";
        }
        return text.replace(AstraBuild.BADGE_MARKER, "");
    }

    /**
     * Telegram limits bio to 70 characters; the marker itself is 5 code units, so a bio near the
     * limit cannot be extended. Returns true when the marker fits.
     */
    public static boolean fits(String about) {
        String clean = strip(about);
        return clean.length() + AstraBuild.BADGE_MARKER.length() <= 70;
    }

    public static String displayName(String name) {
        return strip(name).trim();
    }
}
