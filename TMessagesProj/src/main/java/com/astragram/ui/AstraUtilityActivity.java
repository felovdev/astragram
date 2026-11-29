package com.astragram.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.tasks.AmountExtractor;
import com.astragram.core.util.CurrencyConverter;
import com.astragram.core.util.ExpenseTracker;
import com.astragram.core.util.ParcelTracker;
import com.astragram.core.util.ReceiptParser;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Utility workbench: receipts, currency, parcel tracking and expenses. */
public class AstraUtilityActivity extends AstraBaseActivity {

    public static final int MODE_RECEIPT = 0;
    public static final int MODE_CURRENCY = 1;
    public static final int MODE_PARCEL = 2;
    public static final int MODE_EXPENSE = 3;

    private final int initialMode;
    private int mode;
    private EditText input;
    private TextView output;
    private ExpenseTracker expenses;

    public AstraUtilityActivity(int mode) {
        this.initialMode = mode;
        this.mode = mode;
    }

    @Override
    protected String getTitle() {
        return "Утилиты";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        if (expenses == null) {
            expenses = ExpenseTracker.deserialize(AstraPreferences.settings()
                    .getString(AstraSettings.KEY_EXPENSES_JSON, ""));
        }
        mode = initialMode;

        LinearLayout tabs = AstraUi.card(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8),
                AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        tabs.addView(tab(context, "Чек", MODE_RECEIPT), weight());
        tabs.addView(tab(context, "Валюты", MODE_CURRENCY), weight());
        tabs.addView(tab(context, "Посылки", MODE_PARCEL), weight());
        tabs.addView(tab(context, "Расходы", MODE_EXPENSE), weight());
        content.addView(tabs);

        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        input = new EditText(context);
        input.setTextSize(14f);
        input.setMinLines(4);
        input.setMaxLines(8);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        input.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        switch (mode) {
            case MODE_CURRENCY:
                input.setHint("Сумма и валюты: 100 USD → RUB");
                input.setMinLines(1);
                break;
            case MODE_PARCEL:
                input.setHint("Номер отслеживания");
                input.setMinLines(1);
                break;
            case MODE_EXPENSE:
                input.setHint("Сообщение: «потратил 1500 ₽ на такси»");
                break;
            case MODE_RECEIPT:
            default:
                input.setHint("Вставьте текст чека (OCR)");
                break;
        }
        card.addView(input);

        output = AstraUi.text(context, "", 14f, AstraTheme.textPrimary(), false);
        output.setTextIsSelectable(true);
        output.setPadding(0, AndroidUtilities.dp(10), 0, 0);

        AstraUi.primaryButton(context, card, actionLabel(), this::run);
        card.addView(output);
        content.addView(card);

        if (mode == MODE_CURRENCY) {
            buildRates(context, content);
        }
        if (mode == MODE_EXPENSE) {
            buildExpenses(context, content);
        }

        TextView note = AstraUi.text(context, noteText(), 12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);
    }

    private TextView tab(Context context, String label, int value) {
        TextView view = AstraUi.text(context, label, 13f,
                mode == value ? AstraTheme.accent() : AstraTheme.textSecondary(), mode == value);
        view.setGravity(Gravity.CENTER);
        view.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
        view.setOnClickListener(v -> {
            mode = value;
            rebuild();
        });
        return view;
    }


    private static CurrencyConverter currency() {
        CurrencyConverter converter = new CurrencyConverter();
        converter.loadRates(AstraPreferences.settings().getString(
                AstraSettings.KEY_CURRENCY_RATES, ""));
        if (!converter.hasRate("RUB")) {
            converter.setRate("RUB", 95.0);
        }
        if (!converter.hasRate("EUR")) {
            converter.setRate("EUR", 0.92);
        }
        if (!converter.hasRate("GBP")) {
            converter.setRate("GBP", 0.79);
        }
        if (!converter.hasRate("CNY")) {
            converter.setRate("CNY", 7.2);
        }
        if (!converter.hasRate("KZT")) {
            converter.setRate("KZT", 480.0);
        }
        return converter;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private String actionLabel() {
        switch (mode) {
            case MODE_CURRENCY:
                return "Конвертировать";
            case MODE_PARCEL:
                return "Найти посылку";
            case MODE_EXPENSE:
                return "Добавить расход";
            case MODE_RECEIPT:
            default:
                return "Разобрать чек";
        }
    }

    private String noteText() {
        switch (mode) {
            case MODE_CURRENCY:
                return "Курсы задаются вручную и сохраняются локально. Сеть не используется.";
            case MODE_PARCEL:
                return "Номер проверяется по локальным шаблонам перевозчиков; "
                        + "открывается публичная страница отслеживания без API-ключей.";
            case MODE_EXPENSE:
                return "Расходы извлекаются из текста и хранятся локально. "
                        + "Категории определяются по ключевым словам.";
            case MODE_RECEIPT:
            default:
                return "Чек разбирается офлайн: суммы, позиции, дата и фискальные номера. "
                        + "Точность зависит от качества OCR-текста.";
        }
    }

    private void run() {
        String text = input == null ? "" : input.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        switch (mode) {
            case MODE_RECEIPT:
                parseReceipt(text);
                break;
            case MODE_CURRENCY:
                convertCurrency(text);
                break;
            case MODE_PARCEL:
                trackParcel(text);
                break;
            case MODE_EXPENSE:
                addExpense(text);
                break;
            default:
                break;
        }
    }

    private void parseReceipt(String text) {
        ReceiptParser.Receipt receipt = ReceiptParser.parse(text, "RUB");
        StringBuilder sb = new StringBuilder();
        sb.append("Итого: ").append(String.format(Locale.US, "%.2f", receipt.total))
                .append(' ').append(receipt.currency).append('\n');
        if (receipt.date != null && !receipt.date.isEmpty()) {
            sb.append("Дата: ").append(receipt.date).append('\n');
        }
        if (receipt.fiscalNumber != null && !receipt.fiscalNumber.isEmpty()) {
            sb.append("Фискальный номер: ").append(receipt.fiscalNumber).append('\n');
        }
        sb.append("Позиции:\n");
        for (ReceiptParser.Item item : receipt.items) {
            sb.append("• ").append(item.name).append(" × ").append(item.qty)
                    .append(" = ").append(String.format(Locale.US, "%.2f", item.sum)).append('\n');
        }
        sb.append(String.format(Locale.US, "Уверенность: %.0f%%", receipt.confidence * 100));
        output.setText(sb.toString());
    }

    private void convertCurrency(String text) {
        CurrencyConverter converter = currency();
        AmountExtractor.Money money = null;
        List<AmountExtractor.Money> found = AmountExtractor.extract(text);
        if (!found.isEmpty()) {
            money = found.get(0);
        }
        if (money == null) {
            output.setText("Не удалось распознать сумму.");
            return;
        }
        String target = text.toUpperCase(Locale.ROOT).contains("USD") ? "USD"
                : text.toUpperCase(Locale.ROOT).contains("EUR") ? "EUR" : "RUB";
        double value = converter.convert(money.value, money.currency, target);
        output.setText(String.format(Locale.US, "%.2f %s → %.2f %s",
                money.value, money.currency, value, target));
    }

    private void trackParcel(String text) {
        ParcelTracker.Carrier carrier = ParcelTracker.detect(text);
        if (carrier == null) {
            output.setText("Перевозчик не распознан. Проверьте номер.");
            return;
        }
        String url = ParcelTracker.trackingUrl(carrier, text);
        output.setText(carrier.name + "\n" + url);
        output.setOnClickListener(v -> Browser.openUrl(getParentActivity(), url));
    }

    private void addExpense(String text) {
        expenses.addFromMessage(text, System.currentTimeMillis(), "astraGram");
        AstraPreferences.settings().setString(AstraSettings.KEY_EXPENSES_JSON,
                expenses.serialize());
        output.setText("Добавлено. Записей: " + expenses.size());
        rebuild();
    }

    private void buildRates(Context context, LinearLayout content) {
        CurrencyConverter converter = currency();
        AstraUi.sectionHeader(context, content, "Курсы (за 1 USD)");
        LinearLayout card = AstraUi.card(context);
        for (String code : new String[]{"USD", "EUR", "RUB", "GBP", "CNY", "KZT"}) {
            double rate = converter.rate(code);
            AstraUi.row(context, card, code,
                    "1 USD = " + String.format(Locale.US, "%.4f", rate) + " " + code,
                    "", () -> editRate(code, rate));
        }
        content.addView(card);
    }

    private void editRate(String code, double current) {
        EditText field = new EditText(getParentActivity());
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setText(String.format(Locale.US, "%.4f", current));
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(
                getParentActivity());
        builder.setTitle("Курс " + code + " за 1 USD");
        builder.setView(field);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            CurrencyConverter converter = currency();
            try {
                converter.setRate(code, Double.parseDouble(field.getText().toString()));
            } catch (NumberFormatException ignored) {
                return;
            }
            AstraPreferences.settings().setString(AstraSettings.KEY_CURRENCY_RATES,
                    converter.serializeRates());
            rebuild();
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();
    }

    private void buildExpenses(Context context, LinearLayout content) {
        AstraUi.sectionHeader(context, content, "Расходы за месяц");
        LinearLayout card = AstraUi.card(context);
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        Map<String, Double> byCategory = expenses.byCategory(
                calendar.get(java.util.Calendar.YEAR),
                calendar.get(java.util.Calendar.MONTH) + 1);
        if (byCategory.isEmpty()) {
            TextView empty = AstraUi.text(context, "Нет расходов за этот месяц.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            card.addView(empty);
        } else {
            double total = 0;
            for (Map.Entry<String, Double> entry : byCategory.entrySet()) {
                total += entry.getValue();
                AstraUi.row(context, card, entry.getKey(), "категория",
                        String.format(Locale.US, "%.2f", entry.getValue()), null);
            }
            TextView sum = AstraUi.text(context,
                    "Итого: " + String.format(Locale.US, "%.2f", total), 15f,
                    AstraTheme.accent(), true);
            sum.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(8),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            card.addView(sum);
        }
        content.addView(card);
    }
}
