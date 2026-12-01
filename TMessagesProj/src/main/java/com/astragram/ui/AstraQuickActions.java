package com.astragram.ui;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraServerClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.LaunchActivity;

/** Actions opened by the floating M button. */
public final class AstraQuickActions {

    private static final String KEY_COPIED = "quick.profile.copied";

    private AstraQuickActions() {
    }

    public static void show(LaunchActivity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        ChatActivity chat = currentChat(activity);
        final boolean copied = AstraPreferences.settings().getBoolean(KEY_COPIED, false);
        String[] items = {
                copied ? "Вернуть профиль к изначальному" : "Копировать профиль",
                "Любой номер",
                "Настройки astraGram",
                "Закрыть"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Быстрые действия astraGram");
        builder.setItems(items, (dialog, which) -> {
            switch (which) {
                case 0:
                    if (copied) {
                        restoreProfile(activity);
                    } else {
                        copyProfile(activity, chat);
                    }
                    break;
                case 1:
                    askNumber(activity);
                    break;
                case 2:
                    activity.presentFragment(new AstraSettingsActivity());
                    break;
                default:
                    break;
            }
        });
        builder.setNegativeButton("Закрыть", null);
        builder.show();
    }

    private static ChatActivity currentChat(LaunchActivity activity) {
        try {
            BaseFragment fragment = activity.getActionBarLayout().getLastFragment();
            return fragment instanceof ChatActivity ? (ChatActivity) fragment : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void copyProfile(LaunchActivity activity, ChatActivity chat) {
        TLRPC.User user = chat == null ? null : chat.getCurrentUser();
        if (user == null) {
            Toast.makeText(activity, "Откройте личный чат с пользователем", Toast.LENGTH_SHORT).show();
            return;
        }
        long self = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        String title = UserObject.getUserName(user);
        String username = user.username == null ? "" : user.username;
        String phone = user.phone == null ? "" : user.phone;
        AstraServerClient.publishProfile(self, title, username, phone, "", user.id);
        AstraPreferences.settings().setBoolean(KEY_COPIED, true);
        Toast.makeText(activity, "Профиль скопирован на сервере astraGram", Toast.LENGTH_SHORT).show();
    }

    private static void restoreProfile(LaunchActivity activity) {
        long self = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        AstraServerClient.publishProfile(self, "", "", "", "", 0);
        AstraPreferences.settings().setBoolean(KEY_COPIED, false);
        Toast.makeText(activity, "Профиль возвращён к исходному", Toast.LENGTH_SHORT).show();
    }

    private static void askNumber(LaunchActivity activity) {
        final EditText input = new EditText(activity);
        input.setHint("+375 ...");
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(8),
                AndroidUtilities.dp(22), 0);
        wrapper.addView(input);
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Любой номер");
        builder.setMessage("Номер будет виден другим клиентам astraGram в вашем профиле.");
        builder.setView(wrapper);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            String value = input.getText().toString().trim();
            long self = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            AstraServerClient.publishProfile(self, "", "", value, "", 0);
            Toast.makeText(activity, "Номер сохранён", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();
    }
}
