package com.astragram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.astragram.android.AstraMessageArchive;

import org.telegram.messenger.AndroidUtilities;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Shows the locally observed versions of an edited message. */
public class AstraEditHistoryActivity extends AstraBaseActivity {

    private final long dialogId;
    private final int messageId;

    public AstraEditHistoryActivity(long dialogId, int messageId) {
        this.dialogId = dialogId;
        this.messageId = messageId;
    }

    @Override
    protected String getTitle() {
        return "История изменений";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        Context context = getParentActivity();
        List<AstraMessageArchive.Version> versions =
                AstraMessageArchive.versions(dialogId, messageId);

        LinearLayout intro = AstraUi.card(context);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        intro.addView(AstraUi.text(context, "Версии сообщения", 20f,
                AstraTheme.textPrimary(), true));
        intro.addView(AstraUi.text(context,
                "История хранится только на этом устройстве и только с момента, когда astraGram "
                        + "увидел сообщение или его изменение. Telegram не отдаёт историю правок.",
                13f, AstraTheme.textSecondary(), false));
        content.addView(intro);

        if (versions.isEmpty()) {
            LinearLayout empty = AstraUi.card(context);
            TextView text = AstraUi.text(context,
                    "Для этого сообщения нет сохранённых версий. Откройте его после изменения "
                            + "или включите архив в настройках.", 14f,
                    AstraTheme.textSecondary(), false);
            text.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            empty.addView(text);
            content.addView(empty);
            return;
        }

        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault());
        for (int i = 0; i < versions.size(); i++) {
            AstraMessageArchive.Version version = versions.get(i);
            LinearLayout card = AstraUi.card(context);
            card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(12));
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = AstraUi.text(context,
                    i == 0 ? "Исходный текст" : "Изменение " + i,
                    12f, AstraTheme.accent(), true);
            header.addView(label, new LinearLayout.LayoutParams(0,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            header.addView(AstraUi.text(context, format.format(new Date(version.time)),
                    11f, AstraTheme.textSecondary(), false));
            card.addView(header);
            TextView body = AstraUi.text(context, version.text, 15f,
                    AstraTheme.textPrimary(), false);
            body.setPadding(0, AndroidUtilities.dp(6), 0, 0);
            body.setTextIsSelectable(true);
            card.addView(body);
            content.addView(card);
        }

        AstraUi.primaryButton(context, content, "Скопировать последнюю версию", () -> {
            AstraMessageArchive.Version last = versions.get(versions.size() - 1);
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) context.getSystemService(
                            Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("astraGram", last.text));
            android.widget.Toast.makeText(context, "Скопировано", android.widget.Toast.LENGTH_SHORT).show();
        });
    }
}
