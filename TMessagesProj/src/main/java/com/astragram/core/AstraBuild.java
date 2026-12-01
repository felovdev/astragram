package com.astragram.core;

/**
 * Static build/channel constants shared by the astraGram layer.
 *
 * <p>This class is part of {@code com.astragram.core} and therefore must stay free of Android
 * imports, so it can be unit-tested on a plain JVM.</p>
 */
public final class AstraBuild {

    public static final String CLIENT_NAME = "astraGram";
    public static final String CLIENT_VERSION_NAME = "1.5.0";
    public static final int CLIENT_VERSION_CODE = 1;
    /** Telegram layer this build is based on (exteraGram 13.2.2). */
    public static final String BASE_CLIENT = "exteraGram 13.2.2";

    public static final String CHANNEL_URL = "https://t.me/astra_gram";
    public static final String SERVER_BASE_URL = "https://103-80-87-82.nip.io";
    // Public read/heartbeat key embedded in the client (admin access is separate).
    public static final String SERVER_API_KEY = "ptGVOaV6jXZAPp5K-Yv1HiCprW3aRl8o";
    public static final String CHANNEL_USERNAME = "astra_gram";
    public static final String SOURCE_URL = "https://github.com/astragram/astraGram";

    /**
     * Endpoint returning the public user counter. The payload is JSON:
     * {@code {"users": 12345, "online": 1200, "updated_at": 1700000000, "source": "..."}}.
     * A different endpoint can be configured by the user; the client never sends private data.
     */
    public static final String DEFAULT_STATS_URL = "https://astragram.app/api/v1/stats";
    /** Counter values older than this are shown as stale. */
    public static final long STATS_TTL_MS = 15L * 60L * 1000L;
    /** Hard limit so a broken cache can never be shown as "fresh". */
    public static final long STATS_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;

    /** Zero-width marker prefix used by the local-premium badge protocol. */
    public static final String BADGE_MARKER = "\u2063AGP1";

    private AstraBuild() {
    }
}
