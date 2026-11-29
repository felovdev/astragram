package com.astragram.ui;

import android.content.Context;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraRuntime;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.feature.AstraFeature;
import com.astragram.core.security.PrivacyProfile;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/** Quick privacy profiles: Work / Personal / Night. */
public final class AstraPrivacyProfiles {

    private AstraPrivacyProfiles() {
    }

    public static void show(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        AstraSettings settings = AstraPreferences.settings();
        CharSequence[] labels = new CharSequence[]{
                "Работа — призрак, скрытые превью, автоблокировка",
                "Личное — сбалансированные настройки",
                "Ночь — тихие уведомления, без скриншотов"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Профиль приватности (сейчас: "
                + settings.getPrivacyProfile().titleRu() + ")");
        builder.setItems(labels, (dialog, which) -> {
            PrivacyProfile profile = PrivacyProfile.fromId(which);
            apply(profile);
            Toast.makeText(context, "Профиль: " + profile.titleRu(), Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    public static void apply(PrivacyProfile profile) {
        AstraSettings settings = AstraPreferences.settings();
        settings.setPrivacyProfile(profile);
        settings.setFeatureEnabled(AstraFeature.GHOST_MODE, profile.ghostMode());
        AstraRuntime.onFeatureToggled(AstraFeature.GHOST_MODE, profile.ghostMode());
        settings.setFeatureEnabled(AstraFeature.HIDE_FROM_GALLERY, profile.hideMediaPreview());
        settings.setBoolean(AstraSettings.KEY_QUIET, profile.quietNotifications());
        settings.setFeatureEnabled(AstraFeature.SCREENSHOT_WATERMARK, !profile.allowScreenshots());
        settings.setBoolean("security.autolock", profile.autoLock());
    }
}
