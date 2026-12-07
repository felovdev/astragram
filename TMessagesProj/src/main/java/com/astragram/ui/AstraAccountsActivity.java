package com.astragram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.feature.AstraFeature;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;

/** Accounts, local Premium and the bot-token entry point. */
public class AstraAccountsActivity extends AstraBaseActivity {

    @Override
    protected String getTitle() {
        return "Аккаунты";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        final AstraSettings settings = AstraPreferences.settings();

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));
        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = AstraUi.text(context, "Локальный premium", 21f,
                AstraTheme.textPrimary(), true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(AstraUi.badge(context, settings.isPremium() ? "АКТИВЕН" : "ЛОКАЛЬНЫЙ",
                settings.isPremium() ? 0xFF22C55E : 0xFF8A97A8));
        hero.addView(titleRow);
        TextView subtitle = AstraUi.text(context,
                "Локальный статус клиента. Не является подпиской Telegram Premium и не влияет "
                        + "на серверные функции. Разблокирует функции astraGram на этом устройстве.",
                13f, AstraTheme.textSecondary(), false);
        subtitle.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(10));
        hero.addView(subtitle);

        AstraUi.primaryButton(context, hero,
                settings.isPremium() ? "Отключить локальный Premium" : "Активировать локально",
                () -> confirmPremium(settings));
        content.addView(hero);





        AstraUi.sectionHeader(context, content, "Аккаунты");
        LinearLayout accounts = AstraUi.card(context);
        int activated = UserConfig.getActivatedAccountsCount();
        AstraUi.row(context, accounts, "Активные аккаунты",
                "Лимит astraGram: " + UserConfig.MAX_ACCOUNT_COUNT,
                activated + " / " + UserConfig.MAX_ACCOUNT_COUNT, null);
        AstraUi.divider(context, accounts);
        AstraUi.switchRow(context, accounts, "Неограниченные аккаунты",
                "Расширенный лимит до " + UserConfig.MAX_ACCOUNT_COUNT,
                settings.isFeatureEnabled(AstraFeature.UNLIMITED_ACCOUNTS),
                (buttonView, isChecked) -> {
                    settings.setFeatureEnabled(AstraFeature.UNLIMITED_ACCOUNTS, isChecked);
                    AstraFeatureHooks.onToggle(AstraFeature.UNLIMITED_ACCOUNTS, isChecked);
                });
        AstraUi.divider(context, accounts);
        AstraUi.row(context, accounts, "Вход по токену бота",
                "Авторизация бота через BotFather-токен", "",
                () -> open(new AstraBotLoginActivity()));
        content.addView(accounts);

        TextView accountsInfo = AstraUi.text(context,
                "Добавление аккаунтов — через штатный экран Telegram (профиль → аккаунты). "
                        + "Бот-аккаунт создаётся как отдельная сессия и не заменяет текущую.",
                12f, AstraTheme.textSecondary(), false);
        accountsInfo.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(2),
                AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        content.addView(accountsInfo);
    }

    private void confirmPremium(AstraSettings settings) {
        boolean activating = !settings.isPremium();
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(activating ? "Активировать локальный premium?" : "Отключить локальный premium?");
        builder.setMessage(activating
                ? "Локальный Premium разблокирует функции клиента на этом устройстве. "
                + "Он не оплачивается и не связан с Telegram Premium."
                : "Функции astraGram, помеченные как Premium, снова станут недоступны. "
                + "Бейдж в профиле нужно убрать отдельно.");
        builder.setPositiveButton(activating ? "Активировать" : "Отключить", (dialog, which) -> {
            settings.setPremium(activating);
            try {
                org.telegram.messenger.NotificationCenter.getGlobalInstance().postNotificationName(
                        org.telegram.messenger.NotificationCenter.premiumStatusChangedGlobal);
            } catch (Throwable ignored) {
            }
            Toast.makeText(getParentActivity(),
                    activating ? "Локальный premium активирован" : "Локальный premium отключён",
                    Toast.LENGTH_SHORT).show();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }
}
