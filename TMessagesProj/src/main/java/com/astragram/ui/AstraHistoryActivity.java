package com.astragram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraMessageArchive;
import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Locally archived deleted messages and the trash-icon colour. */
public class AstraHistoryActivity extends AstraBaseActivity {

    private static final String TRASH_COLOR = "deleted.trash.color";
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF6D5DF6, 0xFFEF4444, 0xFF22C55E,
            0xFFF59E0B, 0xFF3B82F6, 0xFFEC4899, 0xFF8A97A8
    };

    @Override
    protected String getTitle() {
        return "Удалённые сообщения";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        int trashColor = AstraPreferences.settings().getInt(TRASH_COLOR, AstraTheme.accent());

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(AstraUi.text(context, "Локальный архив удалённого", 20f,
                AstraTheme.textPrimary(), true), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView heroTrash = new ImageView(context);
        heroTrash.setImageResource(R.drawable.astra_trash);
        heroTrash.setColorFilter(trashColor, PorterDuff.Mode.SRC_IN);
        titleRow.addView(heroTrash, new LinearLayout.LayoutParams(
                AndroidUtilities.dp(26), AndroidUtilities.dp(26)));
        hero.addView(titleRow);
        hero.addView(AstraUi.text(context,
                "Текст сохраняется только с момента, когда astraGram увидел сообщение. "
                        + "Медиа не копируется: Telegram удаляет файл из кэша.",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.row(context, hero, "Цвет иконки корзины",
                "Применяется к удалённым сообщениям", "", () -> chooseTrashColor(context));
        content.addView(hero);

        List<AstraMessageArchive.Deleted> deleted = AstraMessageArchive.deleted();
        AstraUi.sectionHeader(context, content, "Удалённые (" + deleted.size() + ")");
        LinearLayout list = AstraUi.card(context);
        if (deleted.isEmpty()) {
            TextView empty = AstraUi.text(context,
                    "Пока ничего не удалялось — или архив начал работу после удаления.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            list.addView(empty);
        } else {
            SimpleDateFormat format = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            for (int i = 0; i < deleted.size(); i++) {
                AstraMessageArchive.Deleted item = deleted.get(i);
                if (i > 0) {
                    AstraUi.divider(context, list);
                }
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                        AndroidUtilities.dp(12), AndroidUtilities.dp(10));
                row.setBackground(AstraTheme.rowRipple(context));

                ImageView trash = new ImageView(context);
                trash.setImageResource(R.drawable.astra_trash);
                trash.setColorFilter(trashColor, PorterDuff.Mode.SRC_IN);
                row.addView(trash, new LinearLayout.LayoutParams(
                        AndroidUtilities.dp(22), AndroidUtilities.dp(22)));

                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(AndroidUtilities.dp(12), 0, 0, 0);
                texts.addView(AstraUi.text(context,
                        item.chatTitle.isEmpty() ? "Удалённая переписка" : item.chatTitle,
                        15f, AstraTheme.textPrimary(), true));
                TextView body = AstraUi.text(context, item.text, 13f,
                        AstraTheme.textSecondary(), false);
                body.setMaxLines(3);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                texts.addView(body);
                texts.addView(AstraUi.text(context,
                        format.format(new Date(item.deletedAt)), 11f,
                        AstraTheme.textSecondary(), false));
                row.addView(texts, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.setOnClickListener(v -> showDeletedOptions(context, item));
                list.addView(row);
            }
        }
        content.addView(list);

        if (!deleted.isEmpty()) {
            AstraUi.primaryButton(context, content, "Очистить удалённые из памяти", () -> {
                AlertDialog.Builder builder = new AlertDialog.Builder(context);
                builder.setTitle("Очистить архив удалённых?");
                builder.setMessage("Текст удалённых сообщений будет удалён с устройства.");
                builder.setPositiveButton("Очистить", (dialog, which) -> {
                    AstraMessageArchive.clearDeleted();
                    rebuild();
                });
                builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
                builder.show();
            });
        }

        TextView note = AstraUi.text(context,
                "Это не серверная корзина Telegram: архив существует только на этом устройстве "
                        + "и может быть очищен в любой момент.",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);
    }

    private void showDeletedOptions(Context context, AstraMessageArchive.Deleted item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(item.chatTitle.isEmpty() ? "Удалённое сообщение" : item.chatTitle);
        builder.setMessage(item.text);
        builder.setPositiveButton("Копировать", (dialog, which) -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) context.getSystemService(
                            Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("astraGram", item.text));
            Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show();
        });
        builder.setNeutralButton("Убрать из архива", (dialog, which) -> {
            AstraMessageArchive.removeDeleted(item);
            rebuild();
        });
        builder.setNegativeButton("Закрыть", null);
        builder.show();
    }

    private void chooseTrashColor(Context context) {
        CharSequence[] labels = {"Белая", "Акцент", "Красная", "Зелёная",
                "Оранжевая", "Синяя", "Розовая", "Серая"};
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Цвет иконки корзины");
        builder.setItems(labels, (dialog, which) -> {
            AstraPreferences.settings().setInt(TRASH_COLOR, COLORS[which]);
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }
}
