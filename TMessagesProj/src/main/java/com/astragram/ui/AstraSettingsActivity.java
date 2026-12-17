package com.astragram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.astragram.android.AstraPreferences;
import com.astragram.core.AstraBuild;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.feature.AstraFeature;
import com.exteragram.messenger.appicons.AppIconController;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;

/** astraGram settings home: status hero, quick actions and all feature categories. */
public class AstraSettingsActivity extends AstraBaseActivity {

    private boolean statsRequested;
    private com.astragram.android.AstraServerClient.Stats liveStats;
    private boolean liveStatsRequested;

    @Override
    protected String getTitle() {
        return "astraGram";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        final AstraSettings settings = AstraPreferences.settings();

        AstraGlassCard hero = new AstraGlassCard(context);
        LinearLayout heroRow = new LinearLayout(context);
        heroRow.setOrientation(LinearLayout.HORIZONTAL);
        heroRow.setGravity(Gravity.CENTER_VERTICAL);
        heroRow.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));

        ImageView logo = new ImageView(context);
        logo.setImageResource(org.telegram.messenger.R.drawable.astragram_icon);
        logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        logo.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10),
                AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        logo.setBackground(AstraTheme.rounded(AstraTheme.accent(), AndroidUtilities.dp(18)));
        heroRow.addView(logo, new LinearLayout.LayoutParams(AndroidUtilities.dp(64), AndroidUtilities.dp(64)));

        LinearLayout heroTexts = new LinearLayout(context);
        heroTexts.setOrientation(LinearLayout.VERTICAL);
        heroTexts.setPadding(AndroidUtilities.dp(14), 0, 0, 0);

        TextView name = AstraUi.text(context, "astraGram", 24f, AstraTheme.textPrimary(), true);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        heroTexts.addView(name);

        TextView version = AstraUi.text(context,
                "v" + AstraBuild.CLIENT_VERSION_NAME + " · " + AstraBuild.BASE_CLIENT,
                12f, AstraTheme.textSecondary(), false);
        version.setPadding(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(6));
        heroTexts.addView(version);

        LinearLayout badges = new LinearLayout(context);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        if (settings.isPremium()) {
            TextView premium = AstraUi.badge(context, "PREMIUM", AstraTheme.accent());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = AndroidUtilities.dp(6);
            badges.addView(premium, lp);
        }
        TextView glassBadge = AstraUi.badge(context,
                settings.getUiMode().name().replace('_', ' '),
                AstraTheme.alpha(AstraTheme.accent(), 0.65f));
        badges.addView(glassBadge);
        heroTexts.addView(badges);

        heroRow.addView(heroTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(heroRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroParams.bottomMargin = AndroidUtilities.dp(14);
        content.addView(hero, heroParams);

        LinearLayout stats = AstraUi.card(context);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.addView(stat(context, String.valueOf(AstraFeature.values().length), "функций"), weight());
        stats.addView(stat(context, String.valueOf(AstraFeature.Category.values().length), "разделов"), weight());
        stats.addView(stat(context, AstraBuild.BASE_CLIENT.replace("exteraGram ", ""), "база"), weight());
        content.addView(stats);

        LinearLayout channelCard = AstraUi.card(context);
        channelCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        LinearLayout channelTop = new LinearLayout(context);
        channelTop.setOrientation(LinearLayout.HORIZONTAL);
        channelTop.setGravity(android.view.Gravity.CENTER_VERTICAL);
        channelTop.addView(AstraUi.text(context, "@astra_gram", 18f,
                AstraTheme.textPrimary(), true), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final com.astragram.android.AstraStatsRepository.Snapshot cached =
                com.astragram.android.AstraStatsRepository.cached();
        if (liveStats == null && !liveStatsRequested) {
            liveStatsRequested = true;
            com.astragram.android.AstraServerClient.fetchStats(serverStats -> {
                if (serverStats != null) {
                    liveStats = serverStats;
                    if (getParentActivity() != null) {
                        rebuild();
                    }
                }
            });
        }
        if (liveStats == null && !cached.hasValue() && !statsRequested) {
            statsRequested = true;
            com.astragram.android.AstraStatsRepository.refreshWithFallback(snapshot -> {
                if (getParentActivity() != null) {
                    rebuild();
                }
            });
        }
        final String liveLabel;
        if (liveStats != null) {
            liveLabel = "● " + liveStats.online + " онлайн";
        } else if (cached.hasValue()) {
            liveLabel = "● " + cached.formatUsers() + (cached.estimate ? " скач." : " чел.");
        } else {
            liveLabel = "● нет связи";
        }
        channelTop.addView(AstraUi.text(context, liveLabel,
                13f, AstraTheme.accent(), true));
        channelCard.addView(channelTop);
        channelCard.addView(AstraUi.text(context,
                "Официальный канал astraGram: обновления и поддержка", 12f,
                AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, channelCard, "Перейти в канал", () ->
                Browser.openUrl(getParentActivity(), AstraBuild.CHANNEL_URL));
        AstraUi.row(context, channelCard, "Онлайн и установки",
                liveStats != null ? "Данные с сервера astraGram в реальном времени"
                        : "Подключение к серверу astraGram",
                liveStats != null ? (liveStats.online + " / " + liveStats.total) : "—",
                () -> open(new AstraAboutActivity()));
        content.addView(channelCard);

        AstraUi.sectionHeader(context, content, "Фичи");
        LinearLayout quick = AstraUi.card(context);
        String iconTitle = "Моя иконка · Светлый";
        try {
            CharSequence selected = AppIconController.getSelectedIcon().getTitle();
            if (selected != null) {
                iconTitle = selected.toString();
            }
        } catch (Throwable ignored) {
        }
        AstraUi.row(context, quick, "Иконка приложения",
                "Белый кот, варианты и цвет фона", iconTitle,
                () -> open(new AstraIconsActivity()));
        AstraUi.divider(context, quick);
        AstraUi.row(context, quick, "Локальный premium",
                "Локальный премиум и бейдж", settings.isPremium() ? "Активен" : "Выключен",
                () -> open(new AstraAccountsActivity()));
        AstraUi.divider(context, quick);
        AstraUi.row(context, quick, "Локальные модели",
                "Перевод, речь, эмбеддинги, OCR", "",
                () -> open(new AstraModelsActivity()));
        AstraUi.divider(context, quick);
        AstraUi.switchRow(context, quick, "Режим призрака",
                "Скрывает онлайн, печать и прочтение сообщений",
                settings.isFeatureEnabled(AstraFeature.GHOST_MODE),
                (buttonView, isChecked) -> {
                    settings.setFeatureEnabled(AstraFeature.GHOST_MODE, isChecked);
                    AstraFeatureHooks.onToggle(AstraFeature.GHOST_MODE, isChecked);
                });
        AstraUi.divider(context, quick);
        AstraUi.switchRow(context, quick, "Снег",
                "Снежинки поверх всего клиента",
                AstraSnowController.isEnabled(), (buttonView, isChecked) ->
                        AstraSnowController.setEnabled((org.telegram.ui.LaunchActivity) getParentActivity(), isChecked));
        AstraUi.divider(context, quick);
        AstraUi.row(context, quick, "Скорость снега",
                "Скорость падения снежинок", "x" + String.format(java.util.Locale.US, "%.1f",
                        settings.getFloat(AstraSnowController.KEY_SPEED, 1f)),
                () -> showSnowSpeed(context, settings));
        AstraUi.divider(context, quick);
        AstraUi.switchRow(context, quick, "Кнопка M",
                "Плавающая кнопка быстрых действий поверх клиента",
                AstraFloatingButton.isEnabled(), (buttonView, isChecked) -> {
                    settings.setBoolean(AstraFloatingButton.KEY_ENABLED, isChecked);
                    AstraFloatingButton.refresh((org.telegram.ui.LaunchActivity) getParentActivity());
                });
        AstraUi.divider(context, quick);
        AstraUi.row(context, quick, "Цвет кнопки M",
                "Индивидуальный цвет плавающей кнопки", "",
                () -> chooseMButtonColor(context, settings));
        AstraUi.divider(context, quick);
        AstraUi.row(context, quick, "Удалённые сообщения",
                "Локальный архив и цвет иконки корзины", "",
                () -> open(new AstraHistoryActivity()));
        content.addView(quick);

        AstraUi.sectionHeader(context, content, "Категории фич");
        LinearLayout categories = AstraUi.card(context);
        AstraFeature.Category[] values = AstraFeature.Category.values();
        for (int i = 0; i < values.length; i++) {
            AstraFeature.Category category = values[i];
            if (i > 0) {
                AstraUi.divider(context, categories);
            }
            AstraUi.row(context, categories, category.title(true),
                    AstraFeature.countByCategory(category) + " функций", "",
                    () -> open(new AstraCategoryActivity(category)));
        }
        content.addView(categories);

        AstraUi.sectionHeader(context, content, "Сообщество");
        LinearLayout community = AstraUi.card(context);
        AstraUi.row(context, community, "Официальный канал",
                "https://t.me/astra_gram — обновления и поддержка", "",
                () -> Browser.openUrl(getParentActivity(), AstraBuild.CHANNEL_URL));
        AstraUi.divider(context, community);
        AstraUi.row(context, community, "О клиенте",
                "Счётчик пользователей, источник данных, офлайн-режим", "",
                () -> open(new AstraAboutActivity()));
        AstraUi.divider(context, community);
        AstraUi.row(context, community, "Последняя ошибка",
                com.astragram.android.AstraCrashLogger.hasCrash(context)
                        ? "Есть сохранённый crash-лог" : "Журнал пуст", "",
                () -> showCrashLog(context));
        content.addView(community);

        TextView footer = AstraUi.text(context,
                "astraGram — независимый клиент. Не отправляет ваши сообщения третьим сторонам. "
                        + "Локальные функции работают без сети.",
                12f, AstraTheme.textSecondary(), false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(18),
                AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        content.addView(footer);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private android.view.View stat(Context context, String value, String label) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(12),
                AndroidUtilities.dp(8), AndroidUtilities.dp(12));
        TextView valueView = AstraUi.text(context, value, 18f, AstraTheme.accent(), true);
        valueView.setGravity(Gravity.CENTER);
        TextView labelView = AstraUi.text(context, label, 12f, AstraTheme.textSecondary(), false);
        labelView.setGravity(Gravity.CENTER);
        layout.addView(valueView);
        layout.addView(labelView);
        return layout;
    }

    private void showSnowSpeed(Context context, AstraSettings settings) {
        android.widget.SeekBar seekBar = new android.widget.SeekBar(context);
        seekBar.setMax(28);
        seekBar.setProgress(Math.max(0, Math.min(28,
                Math.round(settings.getFloat(AstraSnowController.KEY_SPEED, 1f) * 10f) - 2)));
        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), 0);
        wrapper.addView(seekBar);
        new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                .setTitle("Скорость снега")
                .setView(wrapper)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    float value = (seekBar.getProgress() + 2) / 10f;
                    settings.setFloat(AstraSnowController.KEY_SPEED, value);
                    rebuild();
                })
                .setNegativeButton(org.telegram.messenger.LocaleController.getString(
                        org.telegram.messenger.R.string.Cancel), null)
                .show();
    }

    private void chooseMButtonColor(Context context, AstraSettings settings) {
        final int[] colors = {0xFF6D5DF6, 0xFF3B82F6, 0xFF22C55E, 0xFFEF4444,
                0xFFF59E0B, 0xFFEC4899, 0xFF8A97A8, 0xFFFFFFFF};
        CharSequence[] labels = {"Фиолетовый", "Синий", "Зелёный", "Красный",
                "Оранжевый", "Розовый", "Серый", "Белый"};
        new org.telegram.ui.ActionBar.AlertDialog.Builder(context)
                .setTitle("Цвет кнопки M")
                .setItems(labels, (dialog, which) -> {
                    settings.setInt(AstraFloatingButton.KEY_COLOR, colors[which]);
                    AstraFloatingButton.updateColor();
                    AstraFloatingButton.refresh((org.telegram.ui.LaunchActivity) getParentActivity());
                })
                .setNegativeButton(org.telegram.messenger.LocaleController.getString(
                        org.telegram.messenger.R.string.Cancel), null)
                .show();
    }

    private void showCrashLog(Context context) {
        String text = com.astragram.android.AstraCrashLogger.read(context);
        final String crashText = text.isEmpty() ? "Сохранённых ошибок нет." : text;
        org.telegram.ui.ActionBar.AlertDialog.Builder builder =
                new org.telegram.ui.ActionBar.AlertDialog.Builder(context);
        builder.setTitle("Последняя ошибка astraGram");
        builder.setMessage(crashText);
        builder.setPositiveButton("Копировать", (dialog, which) -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) context.getSystemService(
                            Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("astraGram crash", crashText));
            android.widget.Toast.makeText(context, "Скопировано", android.widget.Toast.LENGTH_SHORT).show();
        });
        builder.setNeutralButton("Очистить", (dialog, which) -> {
            com.astragram.android.AstraCrashLogger.clear(context);
            rebuild();
        });
        builder.setNegativeButton("Закрыть", null);
        builder.show();
    }

    private static String modeName(com.astragram.core.ui.UiMode mode) {
        switch (mode) {
            case LIQUID_GLASS:
                return "Liquid Glass";
            case MATERIAL_YOU:
                return "Material You";
            case CLASSIC:
            default:
                return "Classic";
        }
    }
}
