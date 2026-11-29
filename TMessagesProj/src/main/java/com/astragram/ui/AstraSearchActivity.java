package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.text.HashedEmbedder;
import com.astragram.core.text.SemanticSearchIndex;
import com.astragram.core.util.JsonLite;
import com.astragram.core.util.NoteStore;
import com.astragram.core.util.Strings;

import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Offline semantic search over notes and user-saved texts using hashed embeddings. */
public class AstraSearchActivity extends AstraBaseActivity {

    private static final String DOCS_KEY = "ai.search.docs";

    private EditText queryField;
    private EditText newDocField;
    private List<SemanticSearchIndex.Hit> hits;

    @Override
    protected String getTitle() {
        return "Семантический поиск";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Поиск по смыслу", 20f,
                AstraTheme.textPrimary(), true));
        hero.addView(AstraUi.text(context,
                "Локальные эмбеддинги (hashing vectorizer) ищут близкие по смыслу фрагменты "
                        + "среди заметок и сохранённых текстов. Без сети и без отправки данных.",
                13f, AstraTheme.textSecondary(), false));

        queryField = new EditText(context);
        queryField.setHint("Что ищем? Например: «договор аренды»");
        queryField.setSingleLine(true);
        queryField.setTextSize(14f);
        queryField.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        queryField.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qp.topMargin = AndroidUtilities.dp(10);
        hero.addView(queryField, qp);
        AstraUi.primaryButton(context, hero, "Найти", this::search);
        content.addView(hero);

        if (hits != null) {
            AstraUi.sectionHeader(context, content, "Результаты (" + hits.size() + ")");
            LinearLayout list = AstraUi.card(context);
            if (hits.isEmpty()) {
                TextView empty = AstraUi.text(context, "Ничего не найдено.",
                        13f, AstraTheme.textSecondary(), false);
                empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                        AndroidUtilities.dp(14), AndroidUtilities.dp(14));
                list.addView(empty);
            } else {
                for (int i = 0; i < hits.size(); i++) {
                    SemanticSearchIndex.Hit hit = hits.get(i);
                    if (i > 0) {
                        AstraUi.divider(context, list);
                    }
                    AstraUi.row(context, list, Strings.truncate(hit.text, 90),
                            String.format(java.util.Locale.US, "релевантность %.0f%%",
                                    hit.score * 100), "", null);
                }
            }
            content.addView(list);
        }

        AstraUi.sectionHeader(context, content, "Добавить текст в индекс");
        LinearLayout add = AstraUi.card(context);
        add.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        newDocField = new EditText(context);
        newDocField.setHint("Фрагмент текста, который нужно запомнить");
        newDocField.setMinLines(3);
        newDocField.setMaxLines(6);
        newDocField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        newDocField.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        newDocField.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        add.addView(newDocField);
        AstraUi.primaryButton(context, add, "Сохранить в индекс", this::addDocument);
        content.addView(add);

        TextView hint = AstraUi.text(context,
                "Для поиска по всей истории чатов включите «Семантический поиск» в разделе ИИ: "
                        + "индексирование выполняется локально и хранится в приватных настройках.",
                12f, AstraTheme.textSecondary(), false);
        hint.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(hint);
    }

    private void search() {
        if (queryField == null) {
            return;
        }
        String query = queryField.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(getParentActivity(), "Введите запрос", Toast.LENGTH_SHORT).show();
            return;
        }
        SemanticSearchIndex index = buildIndex();
        hits = index.search(query, 20);
        rebuild();
    }

    private SemanticSearchIndex buildIndex() {
        int dims = AstraPreferences.settings().getInt(AstraSettings.KEY_SEARCH_DIMS, 256);
        SemanticSearchIndex index = new SemanticSearchIndex(dims);
        NoteStore notes = NoteStore.deserialize(AstraPreferences.settings()
                .getString(AstraSettings.KEY_NOTES_JSON, ""));
        for (NoteStore.Note note : notes.all()) {
            index.add("note:" + note.id, note.title + "\n" + note.body, note.updatedAt,
                    0, 0);
        }
        for (Map<String, Object> doc : loadDocs()) {
            index.add(JsonLite.optString(doc, "id", ""),
                    JsonLite.optString(doc, "text", ""),
                    JsonLite.optLong(doc, "ts", 0), 0, 0);
        }
        return index;
    }

    private void addDocument() {
        if (newDocField == null) {
            return;
        }
        String text = newDocField.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        List<Map<String, Object>> docs = loadDocs();
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("id", "doc:" + System.currentTimeMillis());
        doc.put("text", text);
        doc.put("ts", System.currentTimeMillis());
        docs.add(doc);
        List<Object> out = new ArrayList<>(docs);
        AstraPreferences.settings().setString(DOCS_KEY, JsonLite.stringify(out));
        newDocField.setText("");
        Toast.makeText(getParentActivity(), "Текст добавлен в индекс", Toast.LENGTH_SHORT).show();
    }

    private List<Map<String, Object>> loadDocs() {
        List<Map<String, Object>> result = new ArrayList<>();
        String json = AstraPreferences.settings().getString(DOCS_KEY, "");
        if (Strings.isBlank(json)) {
            return result;
        }
        try {
            Object parsed = JsonLite.parse(json);
            if (parsed instanceof List) {
                for (Object item : (List<?>) parsed) {
                    if (item instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> map = (Map<String, Object>) item;
                        result.add(map);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }
}
