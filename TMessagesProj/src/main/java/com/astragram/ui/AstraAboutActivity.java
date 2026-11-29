package com.astragram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraStatsRepository;
import com.astragram.core.AstraBuild;
import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Public astraGram user counter with explicit source, freshness and offline behaviour. */
public class AstraAboutActivity extends AstraBaseActivity {

    private AstraStatsRepository.Snapshot snapshot;
    private TextView counterView;
    private TextView statusView;
    private TextView sourceView;

    @Override
    protected String getTitle() {
        return "О клиенте";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        if (snapshot == null) {
            snapshot = AstraStatsRepository.cached();
        }

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(20),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        TextView label = AstraUi.text(context, "ПОЛЬЗУЮТСЯ astraGram", 12f,
                AstraTheme.textSecondary(), true);
        label.setGravity(Gravity.CENTER);
        hero.addView(label);
        counterView = AstraUi.text(context, snapshot.hasValue() ? snapshot.formatUsers() : "—",
                46f, AstraTheme.accent(), true);
        counterView.setGravity(Gravity.CENTER);
        hero.addView(counterView);
        statusView = AstraUi.text(context, statusText(snapshot), 13f,
                statusColor(snapshot), false);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(8));
        hero.addView(statusView);
        if (snapshot.hasValue() && snapshot.online > 0) {
            TextView online = AstraUi.text(context, "онлайн сейчас: " + snapshot.online,
                    12f, AstraTheme.textSecondary(), false);
            online.setGravity(Gravity.CENTER);
            hero.addView(online);
        }
        AstraUi.primaryButton(context, hero, "Обновить счётчик", this::refresh);
        sourceView = AstraUi.text(context, snapshot.estimate
                        ? "Источник: участники канала @astra_gram (оценка)"
                        : "Источник: " + AstraStatsRepository.endpoint(),
                11f, AstraTheme.textSecondary(), false);
        sourceView.setGravity(Gravity.CENTER);
        sourceView.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        hero.addView(sourceView);
        content.addView(hero);

        if (snapshot.error != null) {
            TextView error = AstraUi.text(context, "Ошибка: " + snapshot.error
                            + ". Показаны последние сохранённые данные.",
                    12f, 0xFFEF4444, false);
            error.setPadding(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10), AndroidUtilities.dp(8));
            content.addView(error);
        }

        AstraUi.sectionHeader(context, content, "Данные");
        LinearLayout data = AstraUi.card(context);
        AstraUi.row(context, data, "Источник",
                snapshot.estimate ? "Оценка по участникам официального канала"
                        : "Публичный агрегированный счётчик",
                snapshot.source == null || snapshot.source.isEmpty()
                        ? AstraStatsRepository.endpoint() : snapshot.source, null);
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Последнее обновление",
                snapshot.fetchedAt > 0 ? formatTime(snapshot.fetchedAt) : "—",
                AstraStatsRepository.lastUpdatedAgo(snapshot), null);
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Офлайн-режим",
                "При отсутствии сети показывается кэш с честным статусом", "",
                () -> Toast.makeText(context,
                        "Запрос не содержит идентификаторов и передаёт только GET без данных.",
                        Toast.LENGTH_LONG).show());
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Изменить endpoint", "Свой сервер статистики", "",
                this::editEndpoint);
        content.addView(data);

        AstraUi.sectionHeader(context, content, "Официальный канал");
        LinearLayout channel = AstraUi.card(context);
        channel.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14),
                AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        channel.addView(AstraUi.text(context, "@astra_gram", 18f,
                AstraTheme.textPrimary(), true));
        TextView link = AstraUi.text(context, AstraBuild.CHANNEL_URL, 14f,
                AstraTheme.accent(), false);
        link.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(8));
        channel.addView(link);
        AstraUi.primaryButton(context, channel, "Перейти в канал",
                () -> Browser.openUrl(getParentActivity(), AstraBuild.CHANNEL_URL));
        channel.setOnClickListener(v ->
                Browser.openUrl(getParentActivity(), AstraBuild.CHANNEL_URL));
        content.addView(channel);

        TextView note = AstraUi.text(context,
                "Счётчик — агрегированное публичное значение. astraGram не отправляет на сервер "
                        + "номера, имена, сообщения или идентификаторы устройства.",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(24));
        content.addView(note);
    }

    private void refresh() {
        if (statusView != null) {
            statusView.setText("Обновляем…");
            statusView.setTextColor(AstraTheme.textSecondary());
        }
        AstraStatsRepository.refreshWithFallback(result -> {
            snapshot = result;
            if (isFinishingSafely()) {
                return;
            }
            rebuild();
        });
    }

    private boolean isFinishingSafely() {
        return getParentActivity() == null || getParentActivity().isFinishing();
    }

    private void editEndpoint() {
        Context context = getParentActivity();
        EditText input = new EditText(context);
        input.setText(AstraStatsRepository.endpoint());
        input.setSingleLine(true);
        input.setTextSize(14f);
        input.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8),
                AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Endpoint счётчика");
        builder.setView(input);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            String value = input.getText().toString().trim();
            if (!value.startsWith("https://")) {
                Toast.makeText(context, "Нужен HTTPS-адрес", Toast.LENGTH_LONG).show();
                return;
            }
            AstraPreferences.settings().setString(AstraSettings.KEY_STATS_URL, value);
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private static String statusText(AstraStatsRepository.Snapshot snapshot) {
        if (!snapshot.hasValue()) {
            return snapshot.error != null ? "Нет данных (офлайн)" : "Нажмите «Обновить»";
        }
        long now = System.currentTimeMillis();
        if (snapshot.error != null) {
            return "Офлайн: кэш от " + AstraStatsRepository.lastUpdatedAgo(snapshot);
        }
        if (snapshot.isStale(now)) {
            return "Устарело: обновлено " + AstraStatsRepository.lastUpdatedAgo(snapshot);
        }
        return "Актуально · " + AstraStatsRepository.lastUpdatedAgo(snapshot);
    }

    private static int statusColor(AstraStatsRepository.Snapshot snapshot) {
        if (snapshot.error != null || !snapshot.hasValue()) {
            return 0xFFEF4444;
        }
        if (snapshot.isStale(System.currentTimeMillis())) {
            return 0xFFF59E0B;
        }
        return 0xFF22C55E;
    }

    private static String formatTime(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
        return format.format(new Date(millis));
    }
}
