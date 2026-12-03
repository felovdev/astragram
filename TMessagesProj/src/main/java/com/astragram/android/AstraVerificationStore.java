package com.astragram.android;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Cached server verification map: Telegram id -> astra / telegram / none. */
public final class AstraVerificationStore {

    private static final Map<Long, String> BADGES = Collections.synchronizedMap(new HashMap<>());

    private AstraVerificationStore() {
    }

    public static String badge(long userId) {
        String value = BADGES.get(userId);
        return value == null ? "none" : value;
    }

    public static void replace(Map<Long, String> values) {
        BADGES.clear();
        if (values != null) {
            BADGES.putAll(values);
        }
    }
}
