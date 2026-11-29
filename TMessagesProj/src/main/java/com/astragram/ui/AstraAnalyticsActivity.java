package com.astragram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.astragram.android.AstraInsights;
import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraVaultStore;
import com.astragram.core.analytics.DigitalFootprintReport;
import com.astragram.core.analytics.ToxicityAnalyzer;
import com.astragram.core.analytics.UsageAggregator;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.util.NoteStore;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.List;
import java.util.Locale;

/** Local analytics dashboard and digital-footprint report. */
public class AstraAnalyticsActivity extends AstraBaseActivity {

    @Override
    protected String getTitle() {
        return "Аналитика";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        AstraInsights.install();
        AstraInsights.getInstance().aggregator();
        UsageAggregator aggregator = AstraInsights.getInstance().aggregator();
        UsageAggregator.Totals totals = aggregator.totals();

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Статистика общения", 20f,
                AstraTheme.textPrimary(), true));
        if (totals.messages == 0) {
            hero.addView(AstraUi.text(context,
                    "Данных пока нет. Статистика собирается локально при включённой функции "
                            + "«Статистика общения» и после получения/отправки сообщений.",
                    13f, AstraTheme.textSecondary(), false));
        } else {
            hero.addView(AstraUi.text(context,
                    String.format(Locale.US,
                            "Сообщений: %d · исходящих: %d · входящих: %d\n"
                                    + "Символов: %d · чатов: %d · период: %s — %s",
                            totals.messages, totals.outgoing, totals.incoming, totals.chars,
                            totals.chats, date(totals.firstMillis), date(totals.lastMillis)),
                    13f, AstraTheme.textSecondary(), false));
        }
        content.addView(hero);

        if (totals.messages > 0) {
            AstraUi.sectionHeader(context, content, "Теплокарта активности");
            LinearLayout heatCard = AstraUi.card(context);
            heatCard.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10),
                    AndroidUtilities.dp(10), AndroidUtilities.dp(10));
            heatCard.addView(heatmap(context, aggregator.heatmap()));
            TextView legend = AstraUi.text(context,
                    "Строки — дни недели (Пн…Вс), столбцы — часы. Насыщенность — активность.",
                    11f, AstraTheme.textSecondary(), false);
            legend.setPadding(0, AndroidUtilities.dp(8), 0, 0);
            heatCard.addView(legend);
            content.addView(heatCard);

            AstraUi.sectionHeader(context, content, "Топ чатов");
            LinearLayout chats = AstraUi.card(context);
            List<UsageAggregator.ChatStat> perChat = aggregator.perChat(8);
            for (int i = 0; i < perChat.size(); i++) {
                UsageAggregator.ChatStat stat = perChat.get(i);
                if (i > 0) {
                    AstraUi.divider(context, chats);
                }
                AstraUi.row(context, chats, stat.chatTitle,
                        stat.messages + " сообщений · " + Math.round(stat.share * 100) + "%",
                        "", null);
            }
            content.addView(chats);

            UsageAggregator.ResponseStats response = aggregator.responseStats();
            if (response.pairs > 0) {
                AstraUi.sectionHeader(context, content, "Время ответа");
                LinearLayout responseCard = AstraUi.card(context);
                responseCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                        AndroidUtilities.dp(14), AndroidUtilities.dp(12));
                responseCard.addView(AstraUi.text(context, String.format(Locale.US,
                        "Медиана: %s · p90: %s · пар: %d",
                        duration(response.medianMillis), duration(response.p90Millis),
                        response.pairs), 14f, AstraTheme.textPrimary(), false));
                content.addView(responseCard);
            }
        }

        AstraUi.sectionHeader(context, content, "Цифровой след");
        DigitalFootprintReport.Input input = new DigitalFootprintReport.Input();
        input.messages = totals.messages;
        input.chats = totals.chats;
        input.accounts = org.telegram.messenger.UserConfig.getActivatedAccountsCount();
        input.notes = NoteStore.deserialize(AstraPreferences.settings()
                .getString(AstraSettings.KEY_NOTES_JSON, "")).size();
        input.vaultItems = AstraVaultStore.loadIndex(new char[0]).size();
        input.cachedBytes = dirSize(org.telegram.messenger.ApplicationLoader.applicationContext.getCacheDir());
        input.photos = totals.byKind.containsKey("photo") ? totals.byKind.get("photo") : 0;
        input.videos = totals.byKind.containsKey("video") ? totals.byKind.get("video") : 0;
        input.files = totals.byKind.containsKey("document") ? totals.byKind.get("document") : 0;
        DigitalFootprintReport.Report report = DigitalFootprintReport.build(input, true);
        LinearLayout footprint = AstraUi.card(context);
        footprint.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        TextView reportText = AstraUi.text(context, report.text, 13f,
                AstraTheme.textSecondary(), false);
        footprint.addView(reportText);
        TextView risk = AstraUi.text(context, "Оценка риска: " + report.riskScore + "/100",
                14f, report.riskScore > 60 ? 0xFFEF4444
                        : report.riskScore > 30 ? 0xFFF59E0B : 0xFF22C55E, true);
        risk.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        footprint.addView(risk);
        for (String recommendation : report.recommendations) {
            TextView item = AstraUi.text(context, "• " + recommendation, 12f,
                    AstraTheme.textSecondary(), false);
            item.setPadding(0, AndroidUtilities.dp(3), 0, 0);
            footprint.addView(item);
        }
        content.addView(footprint);

        AstraUi.sectionHeader(context, content, "Управление данными");
        LinearLayout manage = AstraUi.card(context);
        AstraUi.row(context, manage, "Журнал изменений настроек",
                "Что и когда менялось в astraGram", "",
                this::showSettingsLog);
        AstraUi.divider(context, manage);
        AstraUi.row(context, manage, "Проверить токсичность текста",
                "Локальный анализ перед отправкой", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_TONE)));
        AstraUi.divider(context, manage);
        AstraUi.row(context, manage, "Очистить статистику",
                "Удалить локальные счётчики", "", this::confirmClear);
        content.addView(manage);

        TextView footer = AstraUi.text(context,
                "Данные не покидают устройство. Статистика хранится в приватных настройках "
                        + "и может быть удалена в любой момент.",
                12f, AstraTheme.textSecondary(), false);
        footer.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(footer);
    }

    private View heatmap(Context context, int[][] data) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int max = 1;
        for (int[] row : data) {
            for (int value : row) {
                max = Math.max(max, value);
            }
        }
        for (int day = 0; day < data.length; day++) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int hour = 0; hour < data[day].length; hour++) {
                View cell = new View(context);
                float ratio = data[day][hour] / (float) max;
                int alpha = 30 + (int) (ratio * 225);
                cell.setBackground(AstraTheme.rounded(
                        (alpha << 24) | (AstraTheme.accent() & 0xFFFFFF),
                        AndroidUtilities.dp(2)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, AndroidUtilities.dp(14), 1f);
                lp.setMargins(1, 1, 1, 1);
                row.addView(cell, lp);
            }
            root.addView(row);
        }
        return root;
    }

    private void showSettingsLog() {
        List<AstraSettings.Entry> entries = AstraPreferences.settings().getChangeLog();
        StringBuilder sb = new StringBuilder();
        if (entries.isEmpty()) {
            sb.append("Журнал пуст.");
        } else {
            int from = Math.max(0, entries.size() - 100);
            for (int i = entries.size() - 1; i >= from; i--) {
                AstraSettings.Entry entry = entries.get(i);
                sb.append(android.text.format.DateFormat.format("dd.MM HH:mm",
                        entry.timestamp)).append("  ").append(entry.describe()).append('\n');
            }
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Журнал настроек");
        builder.setMessage(sb.toString());
        builder.setPositiveButton("Очистить", (dialog, which) -> {
            AstraPreferences.settings().clearChangeLog();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void confirmClear() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Очистить статистику?");
        builder.setMessage("Локальные счётчики будут удалены.");
        builder.setPositiveButton("Очистить", (dialog, which) -> {
            AstraInsights.getInstance().clear();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private static String date(long millis) {
        if (millis <= 0) {
            return "—";
        }
        return android.text.format.DateFormat.format("dd.MM.yyyy", millis).toString();
    }

    private static String duration(long millis) {
        if (millis < 1000) {
            return millis + " мс";
        }
        long seconds = millis / 1000;
        if (seconds < 60) {
            return seconds + " с";
        }
        return (seconds / 60) + " мин";
    }

    private static long dirSize(java.io.File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }
        long total = 0;
        java.io.File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        for (java.io.File file : files) {
            total += file.isDirectory() ? dirSize(file) : file.length();
        }
        return total;
    }
}
