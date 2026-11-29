package com.astragram.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraModelStore;
import com.astragram.core.ai.AstraModelCatalog;
import com.astragram.core.ai.ModelDescriptor;
import com.astragram.core.ai.ModelKind;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.InputStream;
import java.util.List;

/** Catalog of local models: size, RAM requirements, SHA-256, import and verified download. */
public class AstraModelsActivity extends AstraBaseActivity {

    private static final int REQUEST_IMPORT_CODE = 4701;

    @Override
    protected String getTitle() {
        return "Локальные модели";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Модели не входят в APK", 19f,
                AstraTheme.textPrimary(), true));
        hero.addView(AstraUi.text(context,
                "Без моделей работают встроенные офлайн-алгоритмы: словарный перевод, "
                        + "экстрактивная суммаризация, хеширующие эмбеддинги. Нейрокачество "
                        + "включается после установки модели — файл проверяется по SHA-256.",
                13f, AstraTheme.textSecondary(), false));
        TextView stats = AstraUi.text(context,
                "Устройство: " + deviceRamMb() + " МБ RAM · занято моделями: "
                        + Strings.formatBytes(AstraModelStore.installedSize()),
                12f, AstraTheme.textSecondary(), false);
        stats.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        hero.addView(stats);
        AstraUi.primaryButton(context, hero, "Импортировать файл модели", this::pickFile);
        content.addView(hero);

        for (ModelKind kind : ModelKind.values()) {
            List<ModelDescriptor> models = AstraModelCatalog.byKind(kind);
            if (models.isEmpty()) {
                continue;
            }
            AstraUi.sectionHeader(context, content, kindTitle(kind));
            LinearLayout card = AstraUi.card(context);
            for (int i = 0; i < models.size(); i++) {
                ModelDescriptor model = models.get(i);
                if (i > 0) {
                    AstraUi.divider(context, card);
                }
                boolean installed = AstraModelStore.isInstalled(model);
                AstraUi.row(context, card, model.name,
                        Strings.formatBytes(model.sizeBytes) + " · " + model.quantization
                                + " · ≥" + model.minRamMb + " МБ RAM · " + model.license,
                        installed ? "установлена" : "",
                        () -> showModel(model, installed));
            }
            content.addView(card);
        }

        TextView footer = AstraUi.text(context,
                "Отсутствующие модели можно скачать по HTTPS с проверкой SHA-256 или импортировать "
                        + "вручную. astraGram не запускает файл, пока хеш не совпал с каталогом.",
                12f, AstraTheme.textSecondary(), false);
        footer.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(footer);
    }

    private void showModel(ModelDescriptor model, boolean installed) {
        Context context = getParentActivity();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(model.name);
        builder.setMessage("Тип: " + model.kind.name() + "\n"
                + "Размер: " + Strings.formatBytes(model.sizeBytes) + "\n"
                + "Квантование: " + model.quantization + "\n"
                + "Лицензия: " + model.license + "\n"
                + "Мин. RAM: " + model.minRamMb + " МБ\n"
                + "Файл: " + model.fileName + "\n"
                + "SHA-256: " + model.sha256 + "\n"
                + "URL: " + model.url);
        if (installed) {
            builder.setPositiveButton("Удалить", (dialog, which) -> {
                AstraModelStore.delete(model);
                rebuild();
            });
        } else {
            builder.setPositiveButton("Скачать", (dialog, which) -> download(model));
        }
        builder.setNeutralButton("Копировать URL", (dialog, which) -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("model", model.url));
            Toast.makeText(context, "URL скопирован", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void download(ModelDescriptor model) {
        Toast.makeText(getParentActivity(), "Скачиваем " + model.name + "…", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            String error = null;
            try {
                AstraModelStore.download(model, (read, total) -> {
                });
                ok = true;
            } catch (Throwable t) {
                FileLog.e(t);
                error = t.getMessage();
            }
            final boolean success = ok;
            final String failure = error;
            AndroidUtilities.runOnUIThread(() -> {
                Toast.makeText(getParentActivity(),
                        success ? "Модель установлена" : "Не удалось скачать: " + failure,
                        Toast.LENGTH_LONG).show();
                if (success) {
                    rebuild();
                }
            });
        });
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT_CODE);
        } catch (Throwable t) {
            Toast.makeText(getParentActivity(), "Нет файлового менеджера", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_CODE || resultCode != Activity.RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            return;
        }
        String name = "model.bin";
        try {
            android.database.Cursor cursor = getParentActivity().getContentResolver()
                    .query(uri, null, null, null, null);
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
        Toast.makeText(getParentActivity(), "Импортируем " + fileName + "…", Toast.LENGTH_SHORT).show();
        Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            try (InputStream input = getParentActivity().getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new java.io.IOException("Не удалось открыть файл");
                }
                AstraModelStore.importFile(input, fileName, null);
            } catch (Throwable t) {
                FileLog.e(t);
                error = t.getMessage();
            }
            final String failure = error;
            AndroidUtilities.runOnUIThread(() -> {
                Toast.makeText(getParentActivity(),
                        failure == null ? "Файл импортирован" : "Ошибка: " + failure,
                        Toast.LENGTH_LONG).show();
                if (failure == null) {
                    rebuild();
                }
            });
        });
    }

    private static long deviceRamMb() {
        ActivityManager manager = (ActivityManager) org.telegram.messenger.ApplicationLoader
                .applicationContext.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) {
            return 0;
        }
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return info.totalMem / (1024L * 1024L);
    }

    private static String kindTitle(ModelKind kind) {
        switch (kind) {
            case TRANSLATION:
                return "Перевод";
            case ASR:
                return "Распознавание речи";
            case DIARIZATION:
                return "Диаризация";
            case EMBEDDING:
                return "Эмбеддинги";
            case TTS:
                return "Синтез речи";
            case OCR:
                return "OCR";
            case LANGUAGE_ID:
            default:
                return "Определение языка";
        }
    }
}
