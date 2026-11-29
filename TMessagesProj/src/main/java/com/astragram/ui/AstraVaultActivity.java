package com.astragram.ui;

import android.app.Activity;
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
import com.astragram.android.AstraVaultStore;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** PIN vault: encrypted local files, hidden from the gallery. */
public class AstraVaultActivity extends AstraBaseActivity {

    private static final int REQUEST_IMPORT = 4702;
    private static final int REQUEST_EXPORT = 4703;

    private char[] pin;
    private List<AstraVaultStore.Item> items = new ArrayList<>();
    private AstraVaultStore.Item pendingExport;

    @Override
    protected String getTitle() {
        return "PIN-сейф";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        AstraSettings settings = AstraPreferences.settings();

        if (!AstraVaultStore.hasVault()) {
            buildSetup(context, content);
            return;
        }
        if (pin == null) {
            buildLocked(context, content, settings);
            return;
        }

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Сейф разблокирован", 20f,
                AstraTheme.textPrimary(), true));
        hero.addView(AstraUi.text(context,
                "Файлы лежат в приватном каталоге приложения, зашифрованы AES-256-GCM и "
                        + "исключены из галереи (.nomedia).",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, hero, "Добавить файл", this::pickImport);
        content.addView(hero);

        AstraUi.sectionHeader(context, content, "Содержимое (" + items.size() + ")");
        LinearLayout list = AstraUi.card(context);
        if (items.isEmpty()) {
            TextView empty = AstraUi.text(context, "Пока пусто. Добавьте фото или документ.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            list.addView(empty);
        } else {
            for (int i = 0; i < items.size(); i++) {
                AstraVaultStore.Item item = items.get(i);
                if (i > 0) {
                    AstraUi.divider(context, list);
                }
                AstraUi.row(context, list, item.name,
                        Strings.formatBytes(item.size) + " · "
                                + android.text.format.DateFormat.format("dd.MM.yyyy HH:mm",
                                item.addedAt),
                        "", () -> showItemOptions(item));
            }
        }
        content.addView(list);

        AstraUi.primaryButton(context, content, "Заблокировать", () -> {
            if (pin != null) {
                java.util.Arrays.fill(pin, '\0');
                pin = null;
            }
            items.clear();
            rebuild();
        });
        AstraUi.row(context, AstraUi.card(context), "Очистить сейф",
                "Безвозвратно удалить все файлы", "", this::confirmClear);
    }

    private void buildSetup(Context context, LinearLayout content) {
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));
        card.addView(AstraUi.text(context, "Создайте PIN", 21f,
                AstraTheme.textPrimary(), true));
        card.addView(AstraUi.text(context,
                "PIN не хранится в открытом виде: он проверяется через зашифрованный верификатор. "
                        + "Если PIN забыт, файлы восстановить невозможно.",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, card, "Задать PIN", this::showSetupDialog);
        content.addView(card);
    }

    private void buildLocked(Context context, LinearLayout content, AstraSettings settings) {
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));
        card.addView(AstraUi.text(context, "Сейф заблокирован", 21f,
                AstraTheme.textPrimary(), true));
        card.addView(AstraUi.text(context,
                "Введите PIN. После " + settings.getInt(AstraSettings.KEY_VAULT_WIPE_AFTER, 8)
                        + " неудачных попыток сейф будет очищен (настраивается).",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, card, "Разблокировать", this::showUnlockDialog);
        content.addView(card);
    }

    private void showSetupDialog() {
        Context context = getParentActivity();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8),
                AndroidUtilities.dp(20), 0);
        EditText first = pinField(context, "PIN (минимум 6 цифр)");
        EditText second = pinField(context, "Повторите PIN");
        layout.addView(first);
        layout.addView(second);
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("PIN-сейф");
        builder.setView(layout);
        builder.setPositiveButton("Создать", (dialog, which) -> {
            String a = first.getText().toString();
            String b = second.getText().toString();
            if (a.length() < 6) {
                Toast.makeText(context, "PIN должен быть не короче 6 символов",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (!a.equals(b)) {
                Toast.makeText(context, "PIN не совпадает", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                AstraVaultStore.setup(a.toCharArray());
                pin = a.toCharArray();
                items = AstraVaultStore.loadIndex(pin);
                rebuild();
            } catch (Throwable t) {
                Toast.makeText(context, "Ошибка: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void showUnlockDialog() {
        Context context = getParentActivity();
        EditText field = pinField(context, "PIN");
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Разблокировать сейф");
        builder.setView(field);
        builder.setPositiveButton("Открыть", (dialog, which) -> {
            char[] entered = field.getText().toString().toCharArray();
            if (AstraVaultStore.unlock(entered)) {
                pin = entered;
                items = AstraVaultStore.loadIndex(pin);
                AstraPreferences.settings().setInt(AstraSettings.KEY_VAULT_FAILS, 0);
                rebuild();
            } else {
                java.util.Arrays.fill(entered, '\0');
                int fails = AstraPreferences.settings().getInt(AstraSettings.KEY_VAULT_FAILS, 0) + 1;
                AstraPreferences.settings().setInt(AstraSettings.KEY_VAULT_FAILS, fails);
                int limit = AstraPreferences.settings().getInt(AstraSettings.KEY_VAULT_WIPE_AFTER, 8);
                if (fails >= limit) {
                    wipeVault();
                    Toast.makeText(context, "Сейф очищен после " + fails + " попыток",
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(context, "Неверный PIN (" + fails + "/" + limit + ")",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private EditText pinField(Context context, String hint) {
        EditText field = new EditText(context);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8),
                AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        return field;
    }

    private void pickImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT);
        } catch (Throwable t) {
            Toast.makeText(getParentActivity(), "Нет файлового менеджера", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        if (requestCode == REQUEST_IMPORT) {
            importFile(uri);
        } else if (requestCode == REQUEST_EXPORT && pendingExport != null) {
            exportFile(uri, pendingExport);
            pendingExport = null;
        }
    }

    private void importFile(Uri uri) {
        final Context context = getParentActivity();
        if (pin == null) {
            return;
        }
        final char[] currentPin = pin.clone();
        String name = "file";
        String mime = context.getContentResolver().getType(uri);
        try {
            android.database.Cursor cursor = context.getContentResolver().query(uri, null,
                    null, null, null);
            if (cursor != null) {
                int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(index);
                }
                cursor.close();
            }
        } catch (Throwable ignored) {
        }
        final String fileName = name;
        final String fileMime = mime;
        Toast.makeText(context, "Шифруем…", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new java.io.IOException("Нет доступа к файлу");
                }
                AstraVaultStore.importFile(input, fileName, fileMime, currentPin, items);
            } catch (Throwable t) {
                FileLog.e(t);
                error = t.getMessage();
            }
            final String failure = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (failure != null) {
                    Toast.makeText(context, "Ошибка: " + failure, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(context, "Файл в сейфе", Toast.LENGTH_SHORT).show();
                }
                rebuild();
            });
        });
    }

    private void showItemOptions(AstraVaultStore.Item item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(item.name);
        builder.setMessage(Strings.formatBytes(item.size));
        builder.setPositiveButton("Экспорт", (dialog, which) -> export(item));
        builder.setNeutralButton("Удалить", (dialog, which) -> confirmDelete(item));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void export(AstraVaultStore.Item item) {
        pendingExport = item;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(item.mime);
        intent.putExtra(Intent.EXTRA_TITLE, item.name);
        try {
            startActivityForResult(intent, REQUEST_EXPORT);
        } catch (Throwable t) {
            Toast.makeText(getParentActivity(), "Нет файлового менеджера", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportFile(Uri uri, AstraVaultStore.Item item) {
        if (pin == null) {
            return;
        }
        final char[] currentPin = pin.clone();
        final Context context = getParentActivity();
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            try (OutputStream output = context.getContentResolver().openOutputStream(uri)) {
                byte[] plain = AstraVaultStore.readItem(item, currentPin);
                if (output != null) {
                    output.write(plain);
                }
            } catch (Throwable t) {
                FileLog.e(t);
                error = t.getMessage();
            }
            final String failure = error;
            AndroidUtilities.runOnUIThread(() -> Toast.makeText(context,
                    failure == null ? "Файл экспортирован" : "Ошибка: " + failure,
                    Toast.LENGTH_LONG).show());
        });
    }

    private void confirmDelete(AstraVaultStore.Item item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить из сейфа?");
        builder.setMessage(item.name);
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            if (pin != null) {
                AstraVaultStore.delete(item, pin, items);
                rebuild();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void confirmClear() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Очистить сейф?");
        builder.setMessage("Все файлы будут удалены без возможности восстановления.");
        builder.setPositiveButton("Очистить", (dialog, which) -> {
            if (pin != null) {
                AstraVaultStore.clearAll(pin);
                items.clear();
                rebuild();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void wipeVault() {
        AstraVaultStore.clearAll(new char[]{'w', 'i', 'p', 'e'});
        AstraPreferences.settings().remove(AstraSettings.KEY_VAULT_VERIFIER);
        AstraPreferences.settings().setInt(AstraSettings.KEY_VAULT_FAILS, 0);
        pin = null;
        items.clear();
        rebuild();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (pin != null) {
            java.util.Arrays.fill(pin, '\0');
            pin = null;
        }
    }
}
