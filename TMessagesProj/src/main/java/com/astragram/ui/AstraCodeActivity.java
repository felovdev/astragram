package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.astragram.core.util.ExpressionEvaluator;

import org.telegram.messenger.AndroidUtilities;

/** Safe arithmetic/expression evaluator used by the code snippet tool. */
public class AstraCodeActivity extends AstraBaseActivity {

    private EditText input;
    private TextView output;

    @Override
    protected String getTitle() {
        return "Выражения";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        input = new EditText(context);
        input.setHint("2 * (3 + 4) + sqrt(16)");
        input.setTextSize(15f);
        input.setMinLines(2);
        input.setMaxLines(4);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        input.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        card.addView(input);
        AstraUi.primaryButton(context, card, "Вычислить", this::evaluate);
        output = AstraUi.text(context, "", 16f, AstraTheme.accent(), true);
        output.setTextIsSelectable(true);
        output.setPadding(0, AndroidUtilities.dp(10), 0, 0);
        card.addView(output);
        content.addView(card);

        TextView note = AstraUi.text(context,
                "Поддерживаются + − * / % ^, скобки, sqrt/abs/min/max/round, pi и e. "
                        + "Это не JavaScript: произвольный код не выполняется — так безопаснее.",
                12f, AstraTheme.textSecondary(), false);
        note.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(note);
    }

    private void evaluate() {
        if (input == null || output == null) {
            return;
        }
        String expression = input.getText().toString().trim();
        if (expression.isEmpty()) {
            return;
        }
        String error = ExpressionEvaluator.error(expression);
        if (error != null) {
            output.setTextColor(0xFFEF4444);
            output.setText(error);
            return;
        }
        try {
            double value = ExpressionEvaluator.eval(expression);
            output.setTextColor(AstraTheme.accent());
            output.setText(String.valueOf(value));
        } catch (Throwable t) {
            output.setTextColor(0xFFEF4444);
            output.setText("Ошибка: " + t.getMessage());
        }
    }
}
