package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.android.AstraServerClient;
import com.astragram.android.AstraVerificationStore;
import com.astragram.core.feature.AstraFeature;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

/** Promo code activation screen. */
public class AstraPromoActivity extends AstraBaseActivity {

    private EditText input;
    private android.widget.TextView status;

    @Override
    protected String getTitle() {
        return "Промокоды";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        Context context = getParentActivity();
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        card.addView(AstraUi.text(context, "Активация промокода", 19f,
                AstraTheme.textPrimary(), true));
        card.addView(AstraUi.text(context,
                "Промокод выдаёт значок в профиле, который видят все клиенты astraGram.",
                13f, AstraTheme.textSecondary(), false));
        input = new EditText(context);
        input.setHint("ASTRA2026");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        card.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AstraUi.primaryButton(context, card, "Активировать", this::activate);
        content.addView(card);

        status = AstraUi.text(context, "", 14f, AstraTheme.textSecondary(), false);
        status.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(10),
                AndroidUtilities.dp(6), AndroidUtilities.dp(10));
        content.addView(status);
    }

    private void activate() {
        String code = input.getText().toString().trim().toUpperCase();
        if (code.isEmpty()) {
            status.setText("Введите код");
            return;
        }
        status.setText("Проверяем...");
        AstraServerClient.redeemPromo(code, result -> {
            if (result == null) {
                status.setText("Код не найден, уже активирован или закончились активации.");
                return;
            }
            String badge = result.optString("badge_type", "astra");
            long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            AstraVerificationStore.put(selfId, badge);
            try {
                UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
                TLRPC.User self = config.getCurrentUser();
                if (self != null) {
                    self.verified = true;
                    config.setCurrentUser(self);
                    MessagesController.getInstance(UserConfig.selectedAccount)
                            .putUsers(new java.util.ArrayList<>(java.util.Collections.singletonList(self)), false);
                    NotificationCenter.getInstance(UserConfig.selectedAccount).postNotificationName(
                            NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                }
            } catch (Throwable ignored) {
            }
            String label = result.optString("label", "");
            status.setText("Активирован" + (label.isEmpty() ? "" : ": " + label)
                    + " · осталось " + result.optInt("remaining", 0));
            Toast.makeText(getParentActivity(), "Промокод активирован", Toast.LENGTH_SHORT).show();
            rebuild();
        });
    }
}
