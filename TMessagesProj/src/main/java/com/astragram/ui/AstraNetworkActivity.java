package com.astragram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraInsights;
import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.net.ConnectionDiagnostics;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Locale;

/** Network diagnostics: TCP latency to Telegram DCs, MTProto state and log viewer. */
public class AstraNetworkActivity extends AstraBaseActivity {

    private static final int[][] DC = {
            {1, 149, 154, 175, 53},
            {2, 149, 154, 167, 51},
            {3, 149, 154, 175, 100},
            {4, 149, 154, 167, 91},
            {5, 149, 154, 171, 5},
    };

    private ConnectionDiagnostics diagnostics;
    private TextView statusView;
    private TextView summaryView;

    @Override
    protected String getTitle() {
        return "Диагностика сети";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        String raw = AstraPreferences.settings().getString(AstraSettings.KEY_DIAG_LAST_JSON, "");
        diagnostics = ConnectionDiagnostics.deserialize(raw);
        if (diagnostics == null) {
            diagnostics = new ConnectionDiagnostics();
        }

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "MTProto и связь", 20f,
                AstraTheme.textPrimary(), true));
        int dc = 0;
        try {
            dc = ConnectionsManager.getInstance(org.telegram.messenger.UserConfig.selectedAccount)
                    .getCurrentDatacenterId();
        } catch (Throwable ignored) {
        }
        hero.addView(AstraUi.text(context,
                "Текущий DC: " + dc + " · проверка TCP-подключением к официальным DC "
                        + "Telegram (443). Данные не отправляются, кроме обычного TLS/TCP-коннекта.",
                13f, AstraTheme.textSecondary(), false));
        summaryView = AstraUi.text(context, summaryText(diagnostics.summary()), 13f,
                AstraTheme.textPrimary(), false);
        summaryView.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        hero.addView(summaryView);
        AstraUi.primaryButton(context, hero, "Проверить связь", this::runDiagnostics);
        statusView = AstraUi.text(context, "", 12f, AstraTheme.textSecondary(), false);
        statusView.setPadding(0, AndroidUtilities.dp(6), 0, 0);
        hero.addView(statusView);
        content.addView(hero);

        AstraUi.sectionHeader(context, content, "По DC");
        LinearLayout perDc = AstraUi.card(context);
        ConnectionDiagnostics.Summary summary = diagnostics.summary();
        boolean first = true;
        for (Integer id : summary.byDc.keySet()) {
            ConnectionDiagnostics.DcStats stats = summary.byDc.get(id);
            if (!first) {
                AstraUi.divider(context, perDc);
            }
            first = false;
            AstraUi.row(context, perDc, "DC " + id,
                    String.format(Locale.US, "p50 %.0f мс · p95 %.0f мс · потерь %.0f%%",
                            stats.p50, stats.p95, stats.loss * 100),
                    stats.samples + " проб", null);
        }
        if (first) {
            TextView empty = AstraUi.text(context, "Проверок ещё не было.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            perDc.addView(empty);
        }
        content.addView(perDc);

        AstraUi.sectionHeader(context, content, "Сеть и прокси");
        LinearLayout network = AstraUi.card(context);
        AstraUi.row(context, network, "Прокси и DC-правила",
                "Автопереключение и условия — в настройках exteraGram / astraGram", "",
                () -> open(new org.telegram.ui.ProxySettingsActivity()));
        AstraUi.divider(context, network);
        AstraUi.switchRow(context, network, "Split-tunnel",
                "Медиа и текст по разным маршрутам",
                AstraPreferences.settings().getBoolean("net.split.enabled", false),
                (buttonView, isChecked) ->
                        AstraPreferences.settings().setBoolean("net.split.enabled", isChecked));
        AstraUi.divider(context, network);
        AstraUi.row(context, network, "Журнал сетевых событий",
                "Последние строки локального лога Telegram", "", this::showLog);
        content.addView(network);

        TextView note = AstraUi.text(context,
                "Диагностика измеряет только TCP-задержку до официальных DC. "
                        + "Прокси-менеджер не обходит ограничения оператора сам по себе — "
                        + "используйте только законные конфигурации.",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);
    }

    private void runDiagnostics() {
        if (statusView == null) {
            return;
        }
        statusView.setText("Проверяем…");
        Utilities.globalQueue.postRunnable(() -> {
            ConnectionDiagnostics local = new ConnectionDiagnostics();
            for (int[] dc : DC) {
                String host = dc[1] + "." + dc[2] + "." + dc[3] + "." + dc[4];
                for (int attempt = 0; attempt < 2; attempt++) {
                    long start = System.currentTimeMillis();
                    boolean ok = false;
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress(host, 443), 3000);
                        ok = true;
                    } catch (Throwable ignored) {
                    }
                    long end = System.currentTimeMillis();
                    local.add(dc[0], start, end, ok);
                }
            }
            ConnectionDiagnostics old = ConnectionDiagnostics.deserialize(
                    AstraPreferences.settings().getString(AstraSettings.KEY_DIAG_LAST_JSON, ""));
            if (old != null) {
                for (ConnectionDiagnostics.Attempt attempt : old.attempts()) {
                    local.record(attempt);
                }
            }
            diagnostics = local;
            AstraPreferences.settings().setString(AstraSettings.KEY_DIAG_LAST_JSON,
                    local.serialize());
            AndroidUtilities.runOnUIThread(() -> {
                Toast.makeText(getParentActivity(), "Проверка завершена",
                        Toast.LENGTH_SHORT).show();
                rebuild();
            });
        });
    }

    private void showLog() {
        String[] lines = AstraInsights.recentLog();
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, lines.length - 200);
        for (int i = start; i < lines.length; i++) {
            sb.append(lines[i]).append('\n');
        }
        if (sb.length() == 0) {
            sb.append("Лог пуст или логирование отключено в exteraGram.");
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Сетевой журнал");
        builder.setMessage(sb.toString());
        builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
        builder.show();
    }

    private static String summaryText(ConnectionDiagnostics.Summary summary) {
        if (summary == null || summary.samples == 0) {
            return "Нет измерений. Нажмите «Проверить связь».";
        }
        return String.format(Locale.US,
                "Качество: %d/100 · %s\np50 %.0f мс · p95 %.0f мс · джиттер %.0f мс · потери %.0f%%",
                summary.score, summary.verdict, summary.p50, summary.p95, summary.jitter,
                summary.loss * 100);
    }
}
