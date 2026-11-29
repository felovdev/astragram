package com.astragram.ui;

import android.app.Activity;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.premium.PremiumBadge;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;

/** Writes/removes the astraGram Premium marker in the user's own profile. */
public final class AstraBadgeProtocol {

    private AstraBadgeProtocol() {
    }

    public static void apply(Activity activity, boolean enable) {
        final int account = UserConfig.selectedAccount;
        final TLRPC.User self = UserConfig.getInstance(account).getCurrentUser();
        if (self == null) {
            Toast.makeText(activity, "Аккаунт не активирован", Toast.LENGTH_SHORT).show();
            return;
        }
        final TLRPC.UserFull full = MessagesController.getInstance(account).getUserFull(self.id);
        if (full == null) {
            Toast.makeText(activity,
                    "Профиль ещё не загружен. Откройте «Мой профиль» и повторите.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        AstraSettings settings = AstraPreferences.settings();
        boolean bio = settings.getBoolean(AstraSettings.KEY_PREMIUM_BADGE_BIO, true);
        boolean name = settings.getBoolean(AstraSettings.KEY_PREMIUM_BADGE_NAME, false);
        if (!bio && !name) {
            Toast.makeText(activity, "Выберите, где показывать бейдж", Toast.LENGTH_SHORT).show();
            return;
        }

        final TL_account.updateProfile request = new TL_account.updateProfile();
        if (bio) {
            String about = PremiumBadge.strip(full.about);
            if (enable) {
                if (!PremiumBadge.fits(about)) {
                    Toast.makeText(activity, "В профиле недостаточно места для бейджа",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                about = PremiumBadge.mark(about);
            }
            request.about = about;
            request.flags |= 4;
        }
        if (name) {
            String lastName = PremiumBadge.strip(self.last_name);
            if (enable) {
                lastName = lastName.isEmpty() ? "astra" : lastName;
                lastName = PremiumBadge.mark(lastName);
            }
            request.last_name = lastName;
            request.flags |= 2;
        }

        Toast.makeText(activity, enable ? "Записываем бейдж…" : "Убираем бейдж…",
                Toast.LENGTH_SHORT).show();

        org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            AndroidUtilities.runOnUIThread(() -> {
                if (error == null && response instanceof TLRPC.User) {
                    TLRPC.User updated = (TLRPC.User) response;
                    if (bio) {
                        full.about = request.about;
                    }
                    if (name) {
                        updated.last_name = request.last_name;
                    }
                    NotificationCenter.getInstance(account).postNotificationName(
                            NotificationCenter.userInfoDidLoad, self.id, full);
                    Toast.makeText(activity, enable ? "Бейдж astraGram включён" : "Бейдж убран",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(activity, "Не удалось обновить профиль", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    public static boolean isPremiumProfile(TLRPC.UserFull full) {
        return full != null && PremiumBadge.hasMark(full.about);
    }
}
