package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.util.NoteStore;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Local notes with tags and backlinks to chats/messages. */
public class AstraNotesActivity extends AstraBaseActivity {

    private NoteStore store;
    private String query = "";

    @Override
    protected String getTitle() {
        return "Заметки";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        store = loadStore();

        LinearLayout header = AstraUi.card(context);
        header.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        header.addView(AstraUi.text(context, "Локальные заметки", 19f,
                AstraTheme.textPrimary(), true));
        header.addView(AstraUi.text(context,
                "Заметки хранятся в приватных настройках приложения. К заметке можно привязать "
                        + "чат и сообщение — обратные ссылки ищутся через NoteStore.",
                13f, AstraTheme.textSecondary(), false));

        EditText search = new EditText(context);
        search.setHint("Поиск по заметкам и тегам");
        search.setSingleLine(true);
        search.setText(query);
        search.setTextSize(14f);
        search.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10),
                AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        search.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.07f), AstraTheme.smallRadiusPx()));
        search.setOnEditorActionListener((v, actionId, event) -> {
            query = search.getText().toString().trim();
            rebuild();
            return true;
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchParams.topMargin = AndroidUtilities.dp(10);
        header.addView(search, searchParams);
        AstraUi.primaryButton(context, header, "Новая заметка", this::createNote);
        content.addView(header);

        List<NoteStore.Note> notes = query.isEmpty()
                ? store.all() : store.search(query, null);
        AstraUi.sectionHeader(context, content, "Заметки (" + notes.size() + ")");
        LinearLayout list = AstraUi.card(context);
        if (notes.isEmpty()) {
            TextView empty = AstraUi.text(context, "Пока нет заметок.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            list.addView(empty);
        } else {
            for (int i = 0; i < notes.size(); i++) {
                NoteStore.Note note = notes.get(i);
                if (i > 0) {
                    AstraUi.divider(context, list);
                }
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                        AndroidUtilities.dp(14), AndroidUtilities.dp(12));
                row.setBackground(AstraTheme.rowRipple(context));
                TextView title = AstraUi.text(context, note.title, 16f,
                        AstraTheme.textPrimary(), true);
                row.addView(title);
                if (note.body != null && !note.body.isEmpty()) {
                    TextView body = AstraUi.text(context, note.body, 13f,
                            AstraTheme.textSecondary(), false);
                    body.setMaxLines(3);
                    body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    body.setPadding(0, AndroidUtilities.dp(3), 0, 0);
                    row.addView(body);
                }
                if (note.tags != null && !note.tags.isEmpty()) {
                    TextView tags = AstraUi.text(context, "#" + join(note.tags), 11f,
                            AstraTheme.accent(), false);
                    tags.setPadding(0, AndroidUtilities.dp(4), 0, 0);
                    row.addView(tags);
                }
                row.setOnClickListener(v -> editNote(note));
                row.setOnLongClickListener(v -> {
                    confirmDelete(note);
                    return true;
                });
                list.addView(row);
            }
        }
        content.addView(list);

        TextView hint = AstraUi.text(context,
                "Нажмите на заметку, чтобы изменить. Долгое нажатие — удалить. "
                        + "Self-destruct задаётся в редакторе (поле «Удалить через минут»).",
                12f, AstraTheme.textSecondary(), false);
        hint.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(hint);
    }

    private NoteStore loadStore() {
        String json = AstraPreferences.settings().getString(AstraSettings.KEY_NOTES_JSON, "");
        return NoteStore.deserialize(json);
    }

    private void persist() {
        AstraPreferences.settings().setString(AstraSettings.KEY_NOTES_JSON, store.serialize());
    }

    private void createNote() {
        editNote(null);
    }

    private void editNote(NoteStore.Note existing) {
        Context context = getParentActivity();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(6),
                AndroidUtilities.dp(20), 0);

        EditText title = new EditText(context);
        title.setHint("Заголовок");
        title.setSingleLine(true);
        title.setText(existing == null ? "" : existing.title);
        layout.addView(title);

        EditText body = new EditText(context);
        body.setHint("Текст заметки");
        body.setMinLines(3);
        body.setMaxLines(8);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setText(existing == null ? "" : existing.body);
        layout.addView(body);

        EditText tags = new EditText(context);
        tags.setHint("Теги через запятую");
        tags.setSingleLine(true);
        tags.setText(existing == null || existing.tags == null ? "" : join(existing.tags));
        layout.addView(tags);

        EditText selfDestruct = new EditText(context);
        selfDestruct.setHint("Удалить через минут (0 — не удалять)");
        selfDestruct.setSingleLine(true);
        selfDestruct.setInputType(InputType.TYPE_CLASS_NUMBER);
        layout.addView(selfDestruct);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(existing == null ? "Новая заметка" : "Редактировать");
        builder.setView(layout);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            String titleText = title.getText().toString().trim();
            String bodyText = body.getText().toString();
            if (titleText.isEmpty() && bodyText.trim().isEmpty()) {
                return;
            }
            Set<String> tagSet = new LinkedHashSet<>();
            for (String tag : tags.getText().toString().split(",")) {
                String clean = tag.trim();
                if (!clean.isEmpty()) {
                    tagSet.add(clean);
                }
            }
            long now = System.currentTimeMillis();
            long ttl = 0;
            try {
                ttl = Long.parseLong(selfDestruct.getText().toString().trim());
            } catch (NumberFormatException ignored) {
            }
            if (existing == null) {
                NoteStore.Note note = store.create(
                        titleText.isEmpty() ? "Без названия" : titleText,
                        bodyText, tagSet, now);
                if (ttl > 0) {
                    note.selfDestructAt = now + ttl * 60000L;
                    store.update(note);
                }
            } else {
                existing.title = titleText.isEmpty() ? "Без названия" : titleText;
                existing.body = bodyText;
                existing.tags = tagSet;
                existing.updatedAt = now;
                existing.selfDestructAt = ttl > 0 ? now + ttl * 60000L : 0;
                store.update(existing);
            }
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void confirmDelete(NoteStore.Note note) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить заметку?");
        builder.setMessage(note.title);
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            store.remove(note.id);
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private static String join(Set<String> tags) {
        StringBuilder sb = new StringBuilder();
        for (String tag : tags) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(tag);
        }
        return sb.toString();
    }
}
