package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.AstraBuild;
import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.regex.Pattern;

/** Bot-token authorisation (auth.importBotAuthorization) for a separate astraGram account slot. */
public class AstraBotLoginActivity extends AstraBaseActivity {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("^\\d{5,}:[A-Za-z0-9_-]{20,}$");

    private EditText tokenField;
    private TextView errorView;
    private TextView statusView;

    @Override
    protected String getTitle() {
        return "Вход по токену бота";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        AstraSettings settings = AstraPreferences.settings();

        LinearLayout intro = AstraUi.card(context);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));
        intro.addView(AstraUi.text(context, "Бот как отдельный аккаунт", 20f,
                AstraTheme.textPrimary(), true));
        TextView info = AstraUi.text(context,
                "Вставьте токен из @BotFather. astraGram создаст отдельную сессию через "
                        + "auth.importBotAuthorization. Токен не сохраняется на диск и не "
                        + "передаётся никому, кроме серверов Telegram.",
                13f, AstraTheme.textSecondary(), false);
        info.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(12));
        intro.addView(info);

        tokenField = new EditText(context);
        tokenField.setHint("123456789:AA…");
        tokenField.setSingleLine(true);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        tokenField.setTextSize(14f);
        tokenField.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        tokenField.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        intro.addView(tokenField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        errorView = AstraUi.text(context, "", 12f, 0xFFEF4444, false);
        errorView.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        errorView.setVisibility(TextView.GONE);
        intro.addView(errorView);

        statusView = AstraUi.text(context, "Свободных слотов: " + freeSlots() + " из "
                        + UserConfig.MAX_ACCOUNT_COUNT, 12f, AstraTheme.textSecondary(), false);
        statusView.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        intro.addView(statusView);

        AstraUi.primaryButton(context, intro, "Войти как бот", this::login);
        content.addView(intro);

        AstraUi.sectionHeader(context, content, "Ограничения протокола");
        LinearLayout limits = AstraUi.card(context);
        limits.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        limits.addView(AstraUi.text(context,
                "• У бота нет обычных диалогов и контактов, как у пользователя.\n"
                        + "• Интерфейс работает в режиме управления ботом: профиль, команды, "
                        + "настройки, сессии.\n"
                        + "• Пользовательские функции (секретные чаты, звонки) недоступны.\n"
                        + "• Токен можно отозвать в @BotFather — сессия завершится.",
                13f, AstraTheme.textSecondary(), false));
        content.addView(limits);

        LinearLayout premium = AstraUi.card(context);
        AstraUi.switchRow(context, premium, "astraGram Premium для бота",
                "Локальные функции клиента", settings.isPremium(),
                (buttonView, isChecked) -> settings.setPremium(isChecked));
        content.addView(premium);
    }

    private void login() {
        if (tokenField == null) {
            return;
        }
        String token = tokenField.getText().toString().trim();
        if (!TOKEN_PATTERN.matcher(token).matches()) {
            showError("Формат токена: <id>:<секрет>. Проверьте токен в @BotFather.");
            return;
        }
        final int index = firstFreeSlot();
        if (index < 0) {
            showError("Нет свободного слота аккаунта (лимит " + UserConfig.MAX_ACCOUNT_COUNT + ").");
            return;
        }
        showError(null);
        setBusy(true);

        final TLRPC.TL_auth_importBotAuthorization request = new TLRPC.TL_auth_importBotAuthorization();
        request.api_id = BuildVars.getExteraAppId();
        request.api_hash = BuildVars.getExteraAppHash();
        request.bot_auth_token = token;

        final ConnectionsManager connectionsManager = ConnectionsManager.getInstance(index);
        connectionsManager.sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            setBusy(false);
            if (error != null) {
                String message = error.text != null ? error.text : "ошибка авторизации";
                if ("ACCESS_TOKEN_INVALID".equals(error.text)
                        || "ACCESS_TOKEN_EXPIRED".equals(error.text)) {
                    message = "Токен недействителен или отозван";
                }
                showError(message);
                return;
            }
            if (!(response instanceof TLRPC.TL_auth_authorization)) {
                showError("Сервер вернул неожиданный ответ");
                return;
            }
            completeLogin(index, (TLRPC.TL_auth_authorization) response, token);
        }), ConnectionsManager.RequestFlagWithoutLogin
                | ConnectionsManager.RequestFlagEnableUnauthorized);
    }

    private void completeLogin(int index, TLRPC.TL_auth_authorization authorization, String token) {
        try {
            final TLRPC.User bot = authorization.user;
            if (bot == null) {
                showError("Сервер не вернул профиль бота");
                return;
            }
            final ConnectionsManager connectionsManager = ConnectionsManager.getInstance(index);
            MessagesController.getInstance(index).cleanup();
            connectionsManager.setUserId(bot.id);
            UserConfig.getInstance(index).clearConfig();
            UserConfig.getInstance(index).setCurrentUser(bot);
            UserConfig.getInstance(index).saveConfig(true);
            MessagesStorage.getInstance(index).cleanup(true);
            ArrayList<TLRPC.User> users = new ArrayList<>();
            users.add(bot);
            MessagesStorage.getInstance(index).putUsersAndChats(users, null, true, true);
            MessagesController.getInstance(index).putUser(bot, true);
            connectionsManager.updateDcSettings();
            MessagesController.getInstance(index).loadAppConfig();
            UserConfig.selectedAccount = index;
            UserConfig.getInstance(index).saveConfig(false);
            AstraPreferences.settings().setString(AstraSettings.KEY_BOT_LAST_USERNAME,
                    bot.username == null ? "" : bot.username);
            AstraPreferences.settings().setBoolean("accounts.bot.enabled", true);
            Toast.makeText(getParentActivity(),
                    "Бот @" + (bot.username == null ? bot.id : bot.username) + " добавлен",
                    Toast.LENGTH_LONG).show();
            if (LaunchActivity.instance != null) {
                LaunchActivity.instance.switchToAccount(index, true);
            } else {
                finishFragment();
            }
        } catch (Throwable t) {
            FileLog.e(t);
            showError("Не удалось создать сессию: " + t.getMessage());
        }
    }

    private void setBusy(boolean busy) {
        if (tokenField != null) {
            tokenField.setEnabled(!busy);
        }
        if (statusView != null) {
            statusView.setText(busy ? "Авторизация…" : "Свободных слотов: " + freeSlots()
                    + " из " + UserConfig.MAX_ACCOUNT_COUNT);
        }
    }

    private void showError(String message) {
        if (errorView == null) {
            return;
        }
        if (message == null) {
            errorView.setVisibility(TextView.GONE);
        } else {
            errorView.setText(message);
            errorView.setVisibility(TextView.VISIBLE);
        }
    }

    private static int firstFreeSlot() {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            if (!UserConfig.getInstance(i).isClientActivated()) {
                return i;
            }
        }
        return -1;
    }

    private static int freeSlots() {
        int count = 0;
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            if (!UserConfig.getInstance(i).isClientActivated()) {
                count++;
            }
        }
        return count;
    }
}
