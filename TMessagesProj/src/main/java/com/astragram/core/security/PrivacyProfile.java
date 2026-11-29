package com.astragram.core.security;

/**
 * Behaviour profiles. Each profile is a named bundle of security switches that can be applied
 * instantly ("quick privacy switch") without touching the rest of the settings.
 */
public enum PrivacyProfile {
    WORK,
    PERSONAL,
    NIGHT;

    public static PrivacyProfile fromId(int id) {
        PrivacyProfile[] values = values();
        return id >= 0 && id < values.length ? values[id] : PERSONAL;
    }

    public boolean ghostMode() {
        return this == WORK || this == NIGHT;
    }

    public boolean hideReadReceipts() {
        return this == WORK;
    }

    public boolean quietNotifications() {
        return this == NIGHT;
    }

    public boolean hideMediaPreview() {
        return this == WORK;
    }

    public boolean allowScreenshots() {
        return this != NIGHT;
    }

    public boolean autoLock() {
        return this == WORK;
    }

    public String titleRu() {
        switch (this) {
            case WORK:
                return "Работа";
            case NIGHT:
                return "Ночь";
            case PERSONAL:
            default:
                return "Личное";
        }
    }

    public String titleEn() {
        switch (this) {
            case WORK:
                return "Work";
            case NIGHT:
                return "Night";
            case PERSONAL:
            default:
                return "Personal";
        }
    }
}
