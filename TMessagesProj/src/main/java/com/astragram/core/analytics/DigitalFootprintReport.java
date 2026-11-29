package com.astragram.core.analytics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Builds a human readable "digital footprint" report from local counters.
 *
 * <p>The report answers three questions: how much data the account holds, how exposed it is, and
 * what to do next. The risk score is a bounded, explainable sum of eight weighted factors and is
 * always in {@code 0..100}. The report text is Russian by default and English when
 * {@code ru == false}.</p>
 */
public final class DigitalFootprintReport {

    private static final long GB = 1024L * 1024L * 1024L;

    private DigitalFootprintReport() {
    }

    /** Raw counters; every field is optional (zero is a valid value). */
    public static final class Input {
        public long messages;
        public long photos;
        public long videos;
        public long files;
        public long chats;
        public long accounts;
        public long cachedBytes;
        public long vaultItems;
        public long exports;
        public long notes;

        public Input() {
        }

        public Input(long messages, long photos, long videos, long files, long chats,
                     long accounts, long cachedBytes, long vaultItems, long exports, long notes) {
            this.messages = messages;
            this.photos = photos;
            this.videos = videos;
            this.files = files;
            this.chats = chats;
            this.accounts = accounts;
            this.cachedBytes = cachedBytes;
            this.vaultItems = vaultItems;
            this.exports = exports;
            this.notes = notes;
        }
    }

    /** Generated report: text, actionable recommendations and the 0..100 risk score. */
    public static final class Report {
        public final String text;
        public final List<String> recommendations;
        public final int riskScore;

        Report(String text, List<String> recommendations, int riskScore) {
            this.text = text == null ? "" : text;
            this.recommendations = Collections.unmodifiableList(new ArrayList<>(recommendations));
            this.riskScore = Math.max(0, Math.min(100, riskScore));
        }
    }

    /**
     * Builds the report. {@code null} input is treated as an all-zero {@link Input}; the method
     * never throws for negative or absurd counters.
     */
    public static Report build(Input input, boolean ru) {
        Input in = input == null ? new Input() : input;
        long messages = Math.max(0, in.messages);
        long photos = Math.max(0, in.photos);
        long videos = Math.max(0, in.videos);
        long files = Math.max(0, in.files);
        long chats = Math.max(0, in.chats);
        long accounts = Math.max(0, in.accounts);
        long cachedBytes = Math.max(0, in.cachedBytes);
        long vaultItems = Math.max(0, in.vaultItems);
        long exports = Math.max(0, in.exports);
        long notes = Math.max(0, in.notes);

        double risk = 0.0;
        risk += 3.0 * Math.min(4, Math.max(0, accounts - 1));
        risk += 12.0 * Math.min(1.0, chats / 100.0);
        risk += 12.0 * Math.min(1.0, messages / 50000.0);
        risk += 16.0 * Math.min(1.0, (photos / 20000.0) + (videos / 5000.0) + (files / 10000.0));
        risk += 14.0 * Math.min(1.0, cachedBytes / (double) (4L * GB));
        risk += 10.0 * Math.min(1.0, vaultItems / 50.0);
        risk += 14.0 * Math.min(1.0, exports / 5.0);
        risk += 10.0 * Math.min(1.0, notes / 500.0);
        int riskScore = (int) Math.round(Math.max(0.0, Math.min(100.0, risk)));
        String level = riskLevel(riskScore, ru);

        List<String> recommendations = new ArrayList<>();
        if (riskScore >= 70) {
            recommendations.add(ru
                    ? "Снизьте цифровой след: удалите старые чаты, лишние аккаунты и неиспользуемые файлы."
                    : "Reduce your footprint: delete old chats, extra accounts and unused files.");
        }
        if (cachedBytes >= 2L * GB) {
            recommendations.add(ru
                    ? "Очистите кэш медиа: он занимает " + formatSize(cachedBytes, true) + "."
                    : "Clear the media cache: it takes " + formatSize(cachedBytes, false) + ".");
        }
        if (vaultItems > 0) {
            recommendations.add(ru
                    ? "Проверьте защищённое хранилище: удалите лишние элементы и обновите пароль."
                    : "Review the secure vault: remove unnecessary items and rotate the password.");
        }
        if (exports > 0) {
            recommendations.add(ru
                    ? "Удалите или зашифруйте старые экспорты данных — они содержат полную переписку."
                    : "Delete or encrypt old data exports: they contain the full message history.");
        }
        if (accounts > 2) {
            recommendations.add(ru
                    ? "Включите двухфакторную аутентификацию на всех аккаунтах и проверьте активные сессии."
                    : "Enable two-factor authentication on every account and review active sessions.");
        }
        if (chats > 200) {
            recommendations.add(ru
                    ? "Проверьте список чатов: покиньте неактивные группы и скройте номер телефона."
                    : "Review the chat list: leave inactive groups and hide your phone number.");
        }
        if (photos + videos + files > 10000) {
            recommendations.add(ru
                    ? "Отключите автоскачивание медиа в мобильной сети и удалите дубликаты."
                    : "Disable media auto-download on mobile data and remove duplicates.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add(ru
                    ? "Проверьте настройки приватности: кто видит номер телефона, фото и время визита."
                    : "Review privacy settings: who can see your phone number, photo and last seen.");
        }
        if (recommendations.size() < 2) {
            recommendations.add(ru
                    ? "Регулярно просматривайте активные сессии и подключённые устройства."
                    : "Regularly review active sessions and connected devices.");
        }

        StringBuilder sb = new StringBuilder(512);
        if (ru) {
            sb.append("ЦИФРОВОЙ СЛЕД ASTRAGRAM\n");
            sb.append("========================\n\n");
            sb.append("Активность\n");
            sb.append("  Сообщений: ").append(formatNumber(messages, true)).append('\n');
            sb.append("  Чатов: ").append(formatNumber(chats, true)).append('\n');
            sb.append("  Аккаунтов: ").append(formatNumber(accounts, true)).append("\n\n");
            sb.append("Медиа и кэш\n");
            sb.append("  Фото: ").append(formatNumber(photos, true)).append('\n');
            sb.append("  Видео: ").append(formatNumber(videos, true)).append('\n');
            sb.append("  Файлов: ").append(formatNumber(files, true)).append('\n');
            sb.append("  Объём кэша: ").append(formatSize(cachedBytes, true)).append("\n\n");
            sb.append("Хранилище\n");
            sb.append("  Элементов хранилища: ").append(formatNumber(vaultItems, true)).append('\n');
            sb.append("  Экспортов: ").append(formatNumber(exports, true)).append('\n');
            sb.append("  Заметок: ").append(formatNumber(notes, true)).append("\n\n");
            sb.append("Оценка риска: ").append(riskScore).append("/100 — ").append(level).append('\n');
            sb.append(explainRu(riskScore)).append("\n\n");
            sb.append("Рекомендации:\n");
        } else {
            sb.append("DIGITAL FOOTPRINT ASTRAGRAM\n");
            sb.append("===========================\n\n");
            sb.append("Activity\n");
            sb.append("  Messages: ").append(formatNumber(messages, false)).append('\n');
            sb.append("  Chats: ").append(formatNumber(chats, false)).append('\n');
            sb.append("  Accounts: ").append(formatNumber(accounts, false)).append("\n\n");
            sb.append("Media and cache\n");
            sb.append("  Photos: ").append(formatNumber(photos, false)).append('\n');
            sb.append("  Videos: ").append(formatNumber(videos, false)).append('\n');
            sb.append("  Files: ").append(formatNumber(files, false)).append('\n');
            sb.append("  Cache size: ").append(formatSize(cachedBytes, false)).append("\n\n");
            sb.append("Storage\n");
            sb.append("  Vault items: ").append(formatNumber(vaultItems, false)).append('\n');
            sb.append("  Exports: ").append(formatNumber(exports, false)).append('\n');
            sb.append("  Notes: ").append(formatNumber(notes, false)).append("\n\n");
            sb.append("Risk score: ").append(riskScore).append("/100 — ").append(level).append('\n');
            sb.append(explainEn(riskScore)).append("\n\n");
            sb.append("Recommendations:\n");
        }
        for (int i = 0; i < recommendations.size(); i++) {
            sb.append("  ").append(i + 1).append(". ").append(recommendations.get(i)).append('\n');
        }
        return new Report(sb.toString(), recommendations, riskScore);
    }

    private static String riskLevel(int score, boolean ru) {
        if (score >= 70) {
            return ru ? "высокий" : "high";
        }
        if (score >= 30) {
            return ru ? "средний" : "medium";
        }
        return ru ? "низкий" : "low";
    }

    private static String explainRu(int score) {
        if (score >= 70) {
            return "  Много данных и слабый контроль доступа: след легко восстановить.";
        }
        if (score >= 30) {
            return "  Заметный след: данные есть, но критических точек пока немного.";
        }
        return "  След небольшой: критичных данных и открытых копий почти нет.";
    }

    private static String explainEn(int score) {
        if (score >= 70) {
            return "  Lots of data with weak access control: the footprint is easy to reconstruct.";
        }
        if (score >= 30) {
            return "  Noticeable footprint: data exists, but few critical exposure points.";
        }
        return "  Small footprint: little critical data and almost no open copies.";
    }

    private static String formatNumber(long value, boolean ru) {
        String digits = Long.toString(Math.max(0, value));
        StringBuilder sb = new StringBuilder(digits.length() + 4);
        int first = digits.length() % 3;
        if (first == 0) {
            first = 3;
        }
        for (int i = 0; i < digits.length(); i++) {
            if (i == first) {
                sb.append(ru ? '\u00A0' : ',');
                first += 3;
            }
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    private static String formatSize(long bytes, boolean ru) {
        if (bytes < 1024) {
            return bytes + (ru ? " Б" : " B");
        }
        double value = bytes;
        String[] units = ru
                ? new String[]{"КБ", "МБ", "ГБ", "ТБ"}
                : new String[]{"KB", "MB", "GB", "TB"};
        int unit = -1;
        do {
            value /= 1024.0;
            unit++;
        } while (value >= 1024 && unit < units.length - 1);
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }
}
