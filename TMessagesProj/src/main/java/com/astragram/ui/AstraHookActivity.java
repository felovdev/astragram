package com.astragram.ui;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.browser.Browser;

/** Explanation screen for features that need an external component/model. */
public class AstraHookActivity extends AstraBaseActivity {

    private final String title;
    private final String body;
    private final String link;

    public AstraHookActivity(String title, String body, String link) {
        this.title = title;
        this.body = body;
        this.link = link;
    }

    @Override
    protected String getTitle() {
        return title;
    }

    @Override
    protected void buildContent(LinearLayout content) {
        Context context = getParentActivity();
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(18),
                AndroidUtilities.dp(16), AndroidUtilities.dp(18));
        card.addView(AstraUi.text(context, title, 20f, AstraTheme.textPrimary(), true));
        TextView text = AstraUi.text(context, body, 14f, AstraTheme.textSecondary(), false);
        text.setPadding(0, AndroidUtilities.dp(8), 0, 0);
        card.addView(text);
        content.addView(card);

        if (link != null && !link.isEmpty()) {
            AstraUi.primaryButton(context, content, "Открыть описание",
                    () -> Browser.openUrl(getParentActivity(), link));
        }
    }
}
