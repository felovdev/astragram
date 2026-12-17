package com.astragram.ui;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraServerClient;
import com.astragram.android.AstraProfileOverlay;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Actions opened by the floating M button. */
public final class AstraQuickActions {

    private static final String KEY_COPIED = "quick.profile.copied";
    private static final String KEY_PHONE = "quick.fake.phone";
    private static final String KEY_TYPING = "quick.fake.typing";
    private static final String KEY_TEMPLATES = "quick.templates";
    private static TLRPC.User originalUser;
    private static String originalPhone;
    private static Runnable typingRunnable;

    private AstraQuickActions() {
    }

    public static void show(LaunchActivity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        ChatActivity chat = currentChat(activity);
        final boolean copied = AstraPreferences.settings().getBoolean(KEY_COPIED, false);
        final boolean typing = AstraPreferences.settings().getBoolean(KEY_TYPING, false);
        final boolean snow = AstraSnowController.isEnabled();
        String[] items = {
                copied ? "Вернуть профиль к изначальному" : "Копировать профиль",
                "Любой номер",
                "К первому непрочитанному",
                "В самое начало чата",
                "Шаблоны сообщений",
                "Локальный фильтр чата",
                typing ? "Фейк-печать (вкл)" : "Фейк-печать (выкл)",
                snow ? "Снег (вкл)" : "Снег (выкл)",
                "Удалённые сообщения",
                "Настройки astraGram"
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Быстрые действия astraGram");
        builder.setItems(items, (dialog, which) -> {
            switch (which) {
                case 0:
                    if (copied) restoreProfile(activity);
                    else copyProfile(activity, chat);
                    break;
                case 1:
                    askNumber(activity);
                    break;
                case 2:
                    if (chat == null) toast(activity, "Откройте чат");
                    else chat.astraScrollToFirstUnread();
                    break;
                case 3:
                    if (chat == null) toast(activity, "Откройте чат");
                    else chat.astraScrollToBeginning();
                    break;
                case 4:
                    showTemplates(activity, chat);
                    break;
                case 5:
                    showFilter(activity, chat);
                    break;
                case 6:
                    if (chat == null) toast(activity, "Откройте чат");
                    else toggleTyping(activity, chat, !typing);
                    break;
                case 7:
                    AstraSnowController.setEnabled(activity, !snow);
                    break;
                case 8:
                    activity.presentFragment(new AstraHistoryActivity());
                    break;
                case 9:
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
            toast(activity, "Откройте личный чат с пользователем");
            return;
        }
        UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
        TLRPC.User self = config.getCurrentUser();
        if (self == null) {
            return;
        }
        if (originalUser == null) {
            originalUser = new TLRPC.TL_user();
            originalUser.first_name = self.first_name;
            originalUser.last_name = self.last_name;
            originalUser.username = self.username;
            originalUser.phone = self.phone;
            originalUser.photo = self.photo;
            originalUser.verified = self.verified;
        }
        self.first_name = user.first_name;
        self.last_name = user.last_name;
        self.username = user.username;
        self.phone = user.phone;
        self.photo = user.photo;
        self.verified = user.verified;
        config.setCurrentUser(self);
        AstraProfileOverlay.save(user);
        notifySelf(self);
        AstraPreferences.settings().setBoolean(KEY_COPIED, true);
        AstraServerClient.publishProfile(self.id, UserObject.getUserName(user),
                user.username == null ? "" : user.username,
                user.phone == null ? "" : user.phone, "", user.id);
        toast(activity, "Профиль скопирован");
    }

    private static void restoreProfile(LaunchActivity activity) {
        UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
        TLRPC.User self = config.getCurrentUser();
        if (self != null && originalUser != null) {
            self.first_name = originalUser.first_name;
            self.last_name = originalUser.last_name;
            self.username = originalUser.username;
            self.phone = originalPhone != null ? originalPhone : originalUser.phone;
            self.photo = originalUser.photo;
            self.verified = originalUser.verified;
            config.setCurrentUser(self);
            notifySelf(self);
        }
        AstraProfileOverlay.clear();
        AstraPreferences.settings().setBoolean(KEY_COPIED, false);
        long selfId = config.getClientUserId();
        AstraServerClient.publishProfile(selfId, "", "", "", "", 0);
        toast(activity, "Профиль возвращён");
    }

    private static void notifySelf(TLRPC.User self) {
        try {
            MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
            controller.putUsers(new ArrayList<>(Collections.singletonList(self)), false);
            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                    NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                    NotificationCenter.dialogsNeedReload);
            if (LaunchActivity.instance != null) {
                LaunchActivity.instance.rebuildAllFragments(false);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void askNumber(LaunchActivity activity) {
        final EditText input = new EditText(activity);
        input.setHint("+375 ...");
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        String previous = AstraPreferences.settings().getString(KEY_PHONE, "");
        input.setText(previous);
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
            AstraPreferences.settings().setString(KEY_PHONE, value);
            AstraProfileOverlay.savePhone(value);
            UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
            TLRPC.User self = config.getCurrentUser();
            if (self != null) {
                if (originalPhone == null) originalPhone = self.phone;
                self.phone = value;
                config.setCurrentUser(self);
                notifySelf(self);
            }
            AstraServerClient.publishProfile(config.getClientUserId(),
                    AstraProfileOverlay.title(), AstraProfileOverlay.username(), value, "", 0);
            toast(activity, "Номер сохранён");
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();
    }

    private static void showTemplates(LaunchActivity activity, ChatActivity chat) {
        if (chat == null) {
            toast(activity, "Откройте чат");
            return;
        }
        String raw = AstraPreferences.settings().getString(KEY_TEMPLATES, "");
        final List<String> templates = new ArrayList<>();
        if (!raw.isEmpty()) {
            Collections.addAll(templates, raw.split("\\n"));
        }
        final List<String> labels = new ArrayList<>(templates);
        labels.add("＋ Добавить шаблон");
        new AlertDialog.Builder(activity)
                .setTitle("Шаблоны сообщений")
                .setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which == templates.size()) {
                        addTemplate(activity, raw);
                    } else {
                        chat.astraInsertTemplate(templates.get(which));
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static void addTemplate(LaunchActivity activity, String current) {
        EditText input = new EditText(activity);
        input.setHint("Текст шаблона");
        input.setMinLines(2);
        new AlertDialog.Builder(activity)
                .setTitle("Новый шаблон")
                .setView(input)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) return;
                    String next = current.isEmpty() ? text : current + "\n" + text;
                    AstraPreferences.settings().setString(KEY_TEMPLATES, next);
                    toast(activity, "Шаблон сохранён");
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private static void showFilter(LaunchActivity activity, ChatActivity chat) {
        if (chat == null) {
            toast(activity, "Откройте чат");
            return;
        }
        EditText input = new EditText(activity);
        input.setHint("Слово или фраза");
        new AlertDialog.Builder(activity)
                .setTitle("Локальный фильтр чата")
                .setView(input)
                .setPositiveButton("Найти", (dialog, which) -> {
                    String query = input.getText().toString().trim().toLowerCase();
                    if (query.isEmpty()) return;
                    List<String> labels = new ArrayList<>();
                    List<org.telegram.messenger.MessageObject> found = new ArrayList<>();
                    for (org.telegram.messenger.MessageObject object : chat.messages) {
                        String text = object.messageOwner == null || object.messageOwner.message == null
                                ? "" : object.messageOwner.message;
                        if (text.toLowerCase().contains(query)) {
                            labels.add(text.length() > 90 ? text.substring(0, 90) + "…" : text);
                            found.add(object);
                        }
                        if (found.size() >= 40) break;
                    }
                    if (found.isEmpty()) {
                        toast(activity, "Ничего не найдено");
                        return;
                    }
                    new AlertDialog.Builder(activity)
                            .setTitle("Найдено: " + found.size())
                            .setItems(labels.toArray(new CharSequence[0]), (d, index) ->
                                    chat.astraScrollToMessage(found.get(index).getId()))
                            .setNegativeButton("Закрыть", null)
                            .show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private static void toggleTyping(LaunchActivity activity, ChatActivity chat, boolean enabled) {
        AstraPreferences.settings().setBoolean(KEY_TYPING, enabled);
        AndroidUtilities.cancelRunOnUIThread(typingRunnable);
        typingRunnable = null;
        if (!enabled) {
            toast(activity, "Фейк-печать выключена");
            return;
        }
        typingRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
                    TLRPC.TL_messages_setTyping request = new TLRPC.TL_messages_setTyping();
                    request.peer = controller.getInputPeer(chat.getDialogId());
                    request.action = new TLRPC.TL_sendMessageTypingAction();
                    org.telegram.tgnet.ConnectionsManager.getInstance(UserConfig.selectedAccount)
                            .sendRequest(request, null);
                } catch (Throwable ignored) {
                }
                if (AstraPreferences.settings().getBoolean(KEY_TYPING, false)) {
                    AndroidUtilities.runOnUIThread(this, 4000);
                }
            }
        };
        AndroidUtilities.runOnUIThread(typingRunnable);
        toast(activity, "Фейк-печать включена");
    }

    private static void toast(Activity activity, String text) {
        try {
            Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
