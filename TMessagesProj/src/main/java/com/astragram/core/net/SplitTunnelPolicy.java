package com.astragram.core.net;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;

/**
 * Splits traffic into plain text, media and calls, then decides whether a kind of traffic should go
 * through the proxy. Calls are never proxied unless explicitly overridden, which keeps NAT
 * traversal working.
 */
public final class SplitTunnelPolicy {

    /** Anything at least this big is treated as media when the MIME type is not decisive. */
    public static final long MEDIA_SIZE_THRESHOLD = 512L * 1024L;

    public enum Kind {
        TEXT,
        MEDIA,
        CALL
    }

    private SplitTunnelPolicy() {
    }

    /**
     * Classifies a payload. A call always wins; explicit media MIME types and large unnamed blobs
     * become {@link Kind#MEDIA}; everything else is text.
     */
    public static Kind classify(String mimeType, long size, boolean isCall) {
        if (isCall) {
            return Kind.CALL;
        }
        String mime = normalizeMime(mimeType);
        if (mime.startsWith("text/")) {
            return Kind.TEXT;
        }
        if (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")) {
            return Kind.MEDIA;
        }
        if (mime.contains("tgsticker") || mime.contains("sticker") || mime.contains("gif")) {
            return Kind.MEDIA;
        }
        if (size >= MEDIA_SIZE_THRESHOLD) {
            return Kind.MEDIA;
        }
        return Kind.TEXT;
    }

    /**
     * Decides proxying for a classified payload.
     *
     * <p>{@code mediaOverrides} may contain {@code all}, {@code media}, {@code text}, {@code call},
     * MIME families ({@code image}, {@code video}, {@code audio}) or negative entries such as
     * {@code direct}, {@code no-media}, {@code direct:call}.</p>
     */
    public static boolean shouldProxy(Kind kind, Set<String> mediaOverrides, boolean proxyForMedia) {
        Kind effective = kind == null ? Kind.TEXT : kind;
        Set<String> overrides = mediaOverrides == null ? Collections.<String>emptySet() : mediaOverrides;

        String lower = effective.name().toLowerCase(Locale.ROOT);
        if (contains(overrides, "all")) {
            return true;
        }
        if (contains(overrides, "direct") || contains(overrides, "no-" + lower)
                || contains(overrides, "direct:" + lower) || contains(overrides, "direct-" + lower)) {
            return false;
        }
        if (contains(overrides, lower)) {
            return true;
        }
        if (effective == Kind.MEDIA) {
            if (contains(overrides, "media") || contains(overrides, "image")
                    || contains(overrides, "video") || contains(overrides, "audio")) {
                return true;
            }
            if (containsMimeFamily(overrides, "image/") || containsMimeFamily(overrides, "video/")
                    || containsMimeFamily(overrides, "audio/")) {
                return true;
            }
            return proxyForMedia;
        }
        if (effective == Kind.TEXT && containsMimeFamily(overrides, "text/")) {
            return true;
        }
        if (effective == Kind.CALL) {
            return false;
        }
        return false;
    }

    private static boolean contains(Set<String> values, String needle) {
        for (String value : values) {
            if (value != null && value.trim().toLowerCase(Locale.ROOT).equals(needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsMimeFamily(Set<String> values, String prefix) {
        for (String value : values) {
            if (value != null && value.trim().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeMime(String mimeType) {
        if (mimeType == null) {
            return "";
        }
        String value = mimeType.trim().toLowerCase(Locale.ROOT);
        int semicolon = value.indexOf(';');
        if (semicolon >= 0) {
            value = value.substring(0, semicolon).trim();
        }
        return value;
    }
}
