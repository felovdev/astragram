package com.astragram.android;

import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;

/** Persists the locally copied profile and fake phone so they survive restarts. */
public final class AstraProfileOverlay {

    private static final String KEY_ACTIVE = "quick.profile.copied";
    private static final String KEY_FIRST = "quick.profile.first";
    private static final String KEY_LAST = "quick.profile.last";
    private static final String KEY_USERNAME = "quick.profile.username";
    private static final String KEY_PHONE = "quick.phone";
    private static final String KEY_PHOTO_ID = "quick.profile.photo.id";
    private static final String KEY_PHOTO_HASH = "quick.profile.photo.hash";
    private static final String KEY_PHOTO_DC = "quick.profile.photo.dc";

    private AstraProfileOverlay() {
    }

    public static boolean isActive() {
        return AstraPreferences.settings().getBoolean(KEY_ACTIVE, false);
    }

    public static void save(TLRPC.User source) {
        if (source == null) {
            return;
        }
        AstraSettings settings = AstraPreferences.settings();
        settings.setBoolean(KEY_ACTIVE, true);
        settings.setString(KEY_FIRST, source.first_name == null ? "" : source.first_name);
        settings.setString(KEY_LAST, source.last_name == null ? "" : source.last_name);
        settings.setString(KEY_USERNAME, source.username == null ? "" : source.username);
        settings.setString(KEY_PHONE, source.phone == null ? "" : source.phone);
        settings.setLong(KEY_PHOTO_ID, source.photo == null ? 0 : source.photo.photo_id);
        settings.setInt(KEY_PHOTO_DC, source.photo == null ? 0 : source.photo.dc_id);
    }

    public static void savePhone(String phone) {
        AstraPreferences.settings().setString(KEY_PHONE, phone == null ? "" : phone);
    }

    public static String title() {
        AstraSettings s = AstraPreferences.settings();
        String first = s.getString(KEY_FIRST, "");
        String last = s.getString(KEY_LAST, "");
        return (first + " " + last).trim();
    }

    public static String username() {
        return AstraPreferences.settings().getString(KEY_USERNAME, "");
    }

    public static String phone() {
        return AstraPreferences.settings().getString(KEY_PHONE, "");
    }

    public static void clear() {
        AstraSettings settings = AstraPreferences.settings();
        settings.setBoolean(KEY_ACTIVE, false);
        settings.setString(KEY_FIRST, "");
        settings.setString(KEY_LAST, "");
        settings.setString(KEY_USERNAME, "");
        settings.setString(KEY_PHONE, "");
        settings.setLong(KEY_PHOTO_ID, 0);
        settings.setLong(KEY_PHOTO_HASH, 0);
        settings.setInt(KEY_PHOTO_DC, 0);
    }

    /** Applies the saved overlay to the current account. Safe to call repeatedly. */
    public static boolean apply() {
        AstraSettings settings = AstraPreferences.settings();
        if (!settings.getBoolean(KEY_ACTIVE, false)) {
            String phone = settings.getString(KEY_PHONE, "");
            if (phone == null || phone.isEmpty()) {
                return false;
            }
            UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
            TLRPC.User self = config.getCurrentUser();
            if (self == null) {
                return false;
            }
            self.phone = phone;
            config.setCurrentUser(self);
            notifySelf(self);
            return true;
        }
        UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
        TLRPC.User self = config.getCurrentUser();
        if (self == null) {
            return false;
        }
        self.first_name = settings.getString(KEY_FIRST, self.first_name);
        self.last_name = settings.getString(KEY_LAST, self.last_name);
        self.username = settings.getString(KEY_USERNAME, self.username);
        self.phone = settings.getString(KEY_PHONE, self.phone);
        long photoId = settings.getLong(KEY_PHOTO_ID, 0);
        if (photoId != 0) {
            TLRPC.TL_userProfilePhoto photo = new TLRPC.TL_userProfilePhoto();
            photo.photo_id = photoId;
            photo.dc_id = settings.getInt(KEY_PHOTO_DC, 0);
            self.photo = photo;
        }
        config.setCurrentUser(self);
        notifySelf(self);
        return true;
    }

    private static void notifySelf(TLRPC.User self) {
        try {
            MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
            controller.putUsers(new ArrayList<>(Collections.singletonList(self)), false);
            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
        } catch (Throwable ignored) {
        }
    }
}
