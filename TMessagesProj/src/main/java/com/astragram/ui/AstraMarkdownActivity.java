package com.astragram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.core.util.MarkdownLite;

import org.telegram.messenger.AndroidUtilities;

/** Markdown editor with live plain-text preview and copy/export. */
public class AstraMarkdownActivity extends AstraBaseActivity {

    private EditText editor;
    private TextView preview;

    @Override
    protected String getTitle() {
        return "Markdown";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        editor = new EditText(context);
        editor.setHint("# Заголовок\n**жирный** и *курсив*\n- список\n`код`");
        editor.setMinLines(8);
        editor.setMaxLines(14);
        editor.setTextSize(14f);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editor.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        editor.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        card.addView(editor, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(220)));
        AstraUi.primaryButton(context, card, "Предпросмотр", this::render);
        AstraUi.row(context, card, "Скопировать Markdown", "В буфер обмена", "",
                () -> copy(editor.getText().toString()));
        AstraUi.row(context, card, "Скопировать HTML", "Экспорт для вставки", "",
                () -> copy(MarkdownLite.toHtml(editor.getText().toString())));
        content.addView(card);

        AstraUi.sectionHeader(context, content, "Предпросмотр");
        LinearLayout previewCard = AstraUi.card(context);
        preview = AstraUi.text(context, "Введите текст и нажмите «Предпросмотр».",
                14f, AstraTheme.textPrimary(), false);
        preview.setTextIsSelectable(true);
        preview.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        previewCard.addView(preview);
        content.addView(previewCard);
    }

    private void render() {
        if (editor == null || preview == null) {
            return;
        }
        String markdown = editor.getText().toString();
        MarkdownLite.parse(markdown);
        preview.setText(MarkdownLite.toPlainText(markdown));
    }

    private void copy(String text) {
        ClipboardManager clipboard = (ClipboardManager) getParentActivity()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("astraGram", text));
        Toast.makeText(getParentActivity(), "Скопировано", Toast.LENGTH_SHORT).show();
    }
}
