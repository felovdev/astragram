package com.astragram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraTotpStore;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.security.PasswordGenerator;
import com.astragram.core.security.TotpEngine;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Password/passphrase generator and local TOTP authenticator with Keystore-protected seeds. */
public class AstraPasswordActivity extends AstraBaseActivity {

    private TextView passwordView;
    private TextView strengthView;
    private PasswordGenerator.Options options;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<TextView> codeViews = new ArrayList<>();
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateCodes();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected String getTitle() {
        return "Пароли и TOTP";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        AstraSettings settings = AstraPreferences.settings();
        options = new PasswordGenerator.Options(
                Math.max(8, settings.getInt(AstraSettings.KEY_PASS_LENGTH, 20)),
                true, true, true,
                settings.getBoolean(AstraSettings.KEY_PASS_SYMBOLS, true), true);

        AstraUi.sectionHeader(context, content, "Генератор");
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        passwordView = AstraUi.text(context, "", 18f, AstraTheme.textPrimary(), true);
        passwordView.setGravity(Gravity.CENTER);
        passwordView.setTextIsSelectable(true);
        passwordView.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
        card.addView(passwordView);
        strengthView = AstraUi.text(context, "", 12f, AstraTheme.textSecondary(), false);
        strengthView.setGravity(Gravity.CENTER);
        card.addView(strengthView);

        AstraUi.sliderRow(context, card, "Длина", 8, 64, 1, options.length, value -> {
            options.length = value;
            settings.setInt(AstraSettings.KEY_PASS_LENGTH, value);
            generatePassword();
        });
        AstraUi.switchRow(context, card, "Символы", "!@#$%^&*", options.symbols,
                (view, checked) -> {
                    options.symbols = checked;
                    settings.setBoolean(AstraSettings.KEY_PASS_SYMBOLS, checked);
                    generatePassword();
                });
        AstraUi.switchRow(context, card, "Цифры", "0-9", options.digits,
                (view, checked) -> {
                    options.digits = checked;
                    generatePassword();
                });
        AstraUi.switchRow(context, card, "Заглавные", "A-Z", options.upper,
                (view, checked) -> {
                    options.upper = checked;
                    generatePassword();
                });
        AstraUi.primaryButton(context, card, "Сгенерировать пароль", this::generatePassword);
        AstraUi.row(context, card, "Пасфраза", "4 слова + цифры, проще запомнить", "",
                () -> {
                    String phrase = PasswordGenerator.passphrase(4, "-", true, true);
                    passwordView.setText(phrase);
                    PasswordGenerator.Strength strength = PasswordGenerator.strength(phrase);
                    strengthView.setText(String.format(Locale.US,
                            "%s · %.0f бит · %s", strength.label, strength.bits,
                            crackTime(strength.crackTimeSeconds)));
                });
        content.addView(card);

        AstraUi.sectionHeader(context, content, "TOTP");
        LinearLayout totpCard = AstraUi.card(context);
        List<AstraTotpStore.Entry> entries = AstraTotpStore.load();
        codeViews.clear();
        if (entries.isEmpty()) {
            TextView empty = AstraUi.text(context,
                    "Нет добавленных кодов. Секреты шифруются ключом Android Keystore.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            totpCard.addView(empty);
        } else {
            for (int i = 0; i < entries.size(); i++) {
                AstraTotpStore.Entry entry = entries.get(i);
                if (i > 0) {
                    AstraUi.divider(context, totpCard);
                }
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                        AndroidUtilities.dp(12), AndroidUtilities.dp(10));
                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.addView(AstraUi.text(context, entry.label, 15f,
                        AstraTheme.textPrimary(), false));
                texts.addView(AstraUi.text(context, entry.issuer.isEmpty()
                                ? entry.algorithm + " · " + entry.digits + " цифр"
                                : entry.issuer,
                        11f, AstraTheme.textSecondary(), false));
                row.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView code = AstraUi.text(context, "------", 20f,
                        AstraTheme.accent(), true);
                code.setLetterSpacing(0.12f);
                code.setPadding(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(6), 0);
                row.addView(code);
                codeViews.add(code);
                row.setTag(entry);
                row.setOnClickListener(v -> confirmDelete(entry));
                totpCard.addView(row);
            }
        }
        AstraUi.primaryButton(context, totpCard, "Добавить TOTP", this::showAddDialog);
        content.addView(totpCard);

        TextView note = AstraUi.text(context,
                "TOTP работает офлайн: код считается локально по RFC 6238. "
                        + "Не добавляйте сюда секреты, которые не готовы хранить на устройстве.",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);

        generatePassword();
        updateCodes();
    }

    private void generatePassword() {
        if (passwordView == null) {
            return;
        }
        String password = PasswordGenerator.generate(options);
        passwordView.setText(password);
        PasswordGenerator.Strength strength = PasswordGenerator.strength(password);
        strengthView.setText(String.format(Locale.US, "%s · %.0f бит · %s",
                strength.label, strength.bits, crackTime(strength.crackTimeSeconds)));
        strengthView.setTextColor(strength.score >= 3 ? 0xFF22C55E
                : strength.score >= 2 ? 0xFFF59E0B : 0xFFEF4444);
    }

    private void updateCodes() {
        if (codeViews.isEmpty()) {
            return;
        }
        List<AstraTotpStore.Entry> entries = AstraTotpStore.load();
        long now = System.currentTimeMillis();
        for (int i = 0; i < codeViews.size() && i < entries.size(); i++) {
            AstraTotpStore.Entry entry = entries.get(i);
            try {
                String code = TotpEngine.generate(entry.secret, now, entry.digits,
                        entry.period, entry.algorithm);
                int seconds = TotpEngine.secondsRemaining(now, entry.period);
                codeViews.get(i).setText(code + "  " + seconds + "с");
            } catch (Throwable t) {
                codeViews.get(i).setText("ошибка");
            }
        }
    }

    private void showAddDialog() {
        Context context = getParentActivity();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8),
                AndroidUtilities.dp(20), 0);
        EditText label = new EditText(context);
        label.setHint("Название (например, GitHub)");
        label.setSingleLine(true);
        layout.addView(label);
        EditText secret = new EditText(context);
        secret.setHint("Секрет Base32 или otpauth://…");
        secret.setSingleLine(true);
        secret.setInputType(InputType.TYPE_CLASS_TEXT);
        layout.addView(secret);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Новый TOTP");
        builder.setView(layout);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            String raw = secret.getText().toString().trim();
            if (raw.isEmpty()) {
                return;
            }
            AstraTotpStore.Entry entry = new AstraTotpStore.Entry();
            try {
                if (raw.startsWith("otpauth://")) {
                    TotpEngine.OtpAuth auth = TotpEngine.parseUri(raw);
                    entry.label = auth.label.isEmpty() ? auth.issuer : auth.label;
                    entry.issuer = auth.issuer;
                    entry.secret = auth.secret;
                    entry.algorithm = auth.algorithm;
                    entry.digits = auth.digits;
                    entry.period = auth.period;
                } else {
                    entry.secret = raw.replace(" ", "").toUpperCase(Locale.US);
                    entry.label = label.getText().toString().trim();
                }
                TotpEngine.generate(entry.secret, System.currentTimeMillis(), entry.digits,
                        entry.period, entry.algorithm);
            } catch (Throwable t) {
                Toast.makeText(context, "Неверный секрет: " + t.getMessage(),
                        Toast.LENGTH_LONG).show();
                return;
            }
            AstraTotpStore.add(entry);
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void confirmDelete(AstraTotpStore.Entry entry) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить код?");
        builder.setMessage(entry.label);
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            AstraTotpStore.remove(entry.id);
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private static String crackTime(double seconds) {
        if (seconds < 60) {
            return String.format(Locale.US, "%.1f сек", seconds);
        }
        if (seconds < 3600) {
            return String.format(Locale.US, "%.0f мин", seconds / 60);
        }
        if (seconds < 86400) {
            return String.format(Locale.US, "%.0f ч", seconds / 3600);
        }
        return String.format(Locale.US, "%.0f дней", seconds / 86400);
    }
}
