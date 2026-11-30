package com.astragram.ui;

import android.content.Context;
import android.widget.LinearLayout;

import com.astragram.android.AstraPreferences;
import com.astragram.core.AstraBuild;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.feature.AstraFeature;

import org.telegram.messenger.AndroidUtilities;

/** A category of the astraGram settings: dedicated tools plus every feature toggle. */
public class AstraCategoryActivity extends AstraBaseActivity {

    private final AstraFeature.Category category;

    public AstraCategoryActivity(AstraFeature.Category category) {
        this.category = category;
    }

    @Override
    protected String getTitle() {
        return category.title(true);
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        final AstraSettings settings = AstraPreferences.settings();

        LinearLayout intro = AstraUi.card(context);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        intro.addView(AstraUi.text(context, category.title(true), 20f,
                AstraTheme.textPrimary(), true));
        intro.addView(AstraUi.text(context, description(category), 13f,
                AstraTheme.textSecondary(), false));
        content.addView(intro);

        int tools = addTools(context, content);
        if (tools > 0) {
            AstraUi.sectionHeader(context, content, "Инструменты");
        }

        AstraUi.sectionHeader(context, content, "Функции");
        LinearLayout list = AstraUi.card(context);
        AstraFeature[] all = AstraFeature.values();
        boolean first = true;
        for (AstraFeature feature : all) {
            if (feature.category != category) {
                continue;
            }
            if (!first) {
                AstraUi.divider(context, list);
            }
            first = false;
            LinearLayout featureRow = AstraUi.switchRow(context, list, feature.title(true),
                    feature.summary(true) + "  ·  " + maturity(feature.maturity),
                    settings.isFeatureEnabled(feature),
                    (buttonView, isChecked) -> {
                        settings.setFeatureEnabled(feature, isChecked);
                        AstraFeatureHooks.onToggle(feature, isChecked);
                    });
            featureRow.setOnClickListener(v -> showFeatureInfo(context, feature, settings));
        }
        if (first) {
            list.addView(AstraUi.text(context, "В этой категории пока нет функций.",
                    14f, AstraTheme.textSecondary(), false));
        }
        content.addView(list);

        if (category == AstraFeature.Category.ABOUT) {
            AstraUi.primaryButton(context, content, "Официальный канал @astra_gram",
                    () -> org.telegram.messenger.browser.Browser.openUrl(
                            getParentActivity(), AstraBuild.CHANNEL_URL));
        }
    }

    private int addTools(Context context, LinearLayout content) {
        int count = 0;
        switch (category) {
            case APPEARANCE:
                count += tool(context, content, "Режим и эффекты",
                        "Classic, Liquid Glass, Material You и тонкая настройка",
                        () -> open(new AstraAppearanceActivity()));
                count += tool(context, content, "Иконки и фон",
                        "Белый кот, варианты и палитра фона",
                        () -> open(new AstraIconsActivity()));
                break;
            case ACCOUNTS:
                count += tool(context, content, "premium и вход по токену",
                        "Локальный Premium, бейдж, бот-аккаунт, лимиты",
                        () -> open(new AstraAccountsActivity()));
                break;
            case AI:
                count += tool(context, content, "Перевод и суммаризация",
                        "Офлайн-инструменты на локальных движках",
                        () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_TRANSLATE)));
                count += tool(context, content, "Локальные модели",
                        "Каталог, размеры, установка и проверка",
                        () -> open(new AstraModelsActivity()));
                break;
            case SECURITY:
                count += tool(context, content, "Проверка ссылок и файлов",
                        "Локальный анти-фишинг и эвристика",
                        () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_SCAN)));
                count += tool(context, content, "PIN-сейф",
                        "Шифрованные фото и документы",
                        () -> open(new AstraVaultActivity()));
                count += tool(context, content, "Профили приватности",
                        "Работа, Личное, Ночь — одним нажатием",
                        () -> AstraPrivacyProfiles.show(this));
                break;
            case AUTOMATION:
                count += tool(context, content, "Правила и автоответы",
                        "Триггеры, макросы, тихие часы",
                        () -> open(new AstraAutomationActivity()));
                break;
            case TASKS:
                count += tool(context, content, "Задачи и напоминания",
                        "Извлечение из сообщений, дедлайны, календарь",
                        () -> open(new AstraTasksActivity()));
                break;
            case ANALYTICS:
                count += tool(context, content, "Аналитика и отчёты",
                        "Время, активность, токсичность, цифровой след",
                        () -> open(new AstraAnalyticsActivity()));
                break;
            case DATA:
                count += tool(context, content, "Данные и кэш",
                        "Экспорт, дедупликация, автоочистка",
                        () -> open(new AstraAnalyticsActivity()));
                break;
            case MEDIA:
            case AUDIO:
                count += tool(context, content, "Медиа-мастерская",
                        "Стикеры, GIF, аудио, субтитры",
                        () -> open(new AstraMediaToolsActivity()));
                break;
            case NETWORK:
                count += tool(context, content, "Диагностика сети",
                        "DC, MTProto, прокси и split-tunnel",
                        () -> open(new AstraNetworkActivity()));
                break;
            case UTILITIES:
                count += tool(context, content, "Все инструменты",
                        "Пароли, TOTP, заметки, чеки, валюты, посылки",
                        () -> open(new AstraToolsActivity()));
                break;
            case ABOUT:
                count += tool(context, content, "Счётчик и источник данных",
                        "Пользователи astraGram, офлайн-режим",
                        () -> open(new AstraAboutActivity()));
                break;
            default:
                break;
        }
        return count;
    }

    private int tool(Context context, LinearLayout content, String title, String subtitle,
                     Runnable action) {
        LinearLayout card = AstraUi.card(context);
        AstraUi.row(context, card, title, subtitle, "", action);
        content.addView(card);
        return 1;
    }

    private void showFeatureInfo(Context context, AstraFeature feature, AstraSettings settings) {
        boolean enabled = settings.isFeatureEnabled(feature);
        org.telegram.ui.ActionBar.AlertDialog.Builder builder =
                new org.telegram.ui.ActionBar.AlertDialog.Builder(context);
        builder.setTitle(feature.title(true));
        builder.setMessage(feature.summary(true)
                + "\n\nСтатус: " + maturity(feature.maturity)
                + (enabled ? "\nСейчас включено." : "\nСейчас выключено."));
        builder.setPositiveButton(enabled ? "Отключить" : "Включить", (dialog, which) -> {
            settings.setFeatureEnabled(feature, !enabled);
            AstraFeatureHooks.onToggle(feature, !enabled);
            rebuild();
        });
        builder.setNegativeButton("Закрыть", null);
        builder.show();
    }

    private static String maturity(AstraFeature.Maturity maturity) {
        switch (maturity) {
            case READY:
                return "готово";
            case BETA:
                return "beta / нужна модель";
            case HOOK:
            default:
                return "требуется компонент";
        }
    }

    private static String description(AstraFeature.Category category) {
        switch (category) {
            case APPEARANCE:
                return "Режимы интерфейса, стекло с преломлением, Material You, плотность и адаптивность.";
            case ACCOUNTS:
                return "До 100 аккаунтов, вход по токену бота и локальный astraGram Premium.";
            case AI:
                return "Офлайн-перевод, транскрибация с диаризацией, суммаризация, поиск и текстовые ассистенты.";
            case SECURITY:
                return "Анти-фишинг, сканер файлов, сейф, призрак, паника и профили приватности.";
            case AUTOMATION:
                return "Правила автоответов, макросы, маршрутизация уведомлений, тихие часы и дайджесты.";
            case TASKS:
                return "Задачи из сообщений, даты, суммы, адреса, календарь и напоминания.";
            case ANALYTICS:
                return "Статистика общения, теплокарта, токсичность, спам и карантин чатов.";
            case DATA:
                return "Кэш, автоочистка, шифрованный экспорт, цифровой след и поиск дубликатов.";
            case MEDIA:
                return "Стикеры и теги, конструктор паков, GIF, конвертация, аудио и субтитры.";
            case AUDIO:
                return "Озвучка, шумоподавление, эквалайзер и нормализация громкости.";
            case NETWORK:
                return "Качество связи, журнал MTProto, DC/прокси-правила и split-tunnel.";
            case UTILITIES:
                return "Пароли, TOTP, заметки, Markdown, OCR, чеки, валюты, расходы и посылки.";
            case ABOUT:
            default:
                return "Счётчик пользователей astraGram и официальный канал.";
        }
    }
}
