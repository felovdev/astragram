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
import com.astragram.core.automation.AutomationRule;
import com.astragram.core.automation.MessageContext;
import com.astragram.core.automation.RuleEngine;
import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;

/** Local automation rules: keyword/regex triggers, cooldowns and reply/action chains. */
public class AstraAutomationActivity extends AstraBaseActivity {

    private List<AutomationRule> rules;
    private EditText testInput;
    private List<RuleEngine.Match> matches;

    @Override
    protected String getTitle() {
        return "Автоматизация";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        com.astragram.android.AstraAutomationService.install();
        rules = AutomationRule.listFromJson(AstraPreferences.settings()
                .getString(AstraSettings.KEY_RULES_JSON, "[]"));

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Правила и автоответы", 20f,
                AstraTheme.textPrimary(), true));
        hero.addView(AstraUi.text(context,
                "Правила выполняются локально: ключевые слова, отправитель, окно времени, "
                        + "кулдаун. Действия — ответ, уведомление, архив, метка, макрос.",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, hero, "Создать правило", () -> editRule(null));
        content.addView(hero);

        AstraUi.sectionHeader(context, content, "Правила (" + rules.size() + ")");
        LinearLayout list = AstraUi.card(context);
        if (rules.isEmpty()) {
            TextView empty = AstraUi.text(context,
                    "Пока нет правил. Пример: «цена» → автоответ с прайсом.",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            list.addView(empty);
        } else {
            for (int i = 0; i < rules.size(); i++) {
                AutomationRule rule = rules.get(i);
                if (i > 0) {
                    AstraUi.divider(context, list);
                }
                AstraUi.switchRow(context, list,
                        rule.name.isEmpty() ? "Без названия" : rule.name,
                        rule.keywords.isEmpty() ? "regex" : join(rule.keywords)
                                + " · " + join(rule.actions),
                        rule.enabled, (buttonView, isChecked) -> {
                            rule.enabled = isChecked;
                            persist();
                        });
                LinearLayout row = (LinearLayout) list.getChildAt(list.getChildCount() - 1);
                row.setOnLongClickListener(v -> {
                    confirmDelete(rule);
                    return true;
                });
                row.setOnClickListener(v -> editRule(rule));
            }
        }
        content.addView(list);

        AstraUi.sectionHeader(context, content, "Проверить правило");
        LinearLayout test = AstraUi.card(context);
        test.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        testInput = new EditText(context);
        testInput.setHint("Входящее сообщение");
        testInput.setTextSize(14f);
        testInput.setSingleLine(false);
        testInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        testInput.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        testInput.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        test.addView(testInput);
        AstraUi.primaryButton(context, test, "Проверить", this::testRules);
        if (matches != null) {
            TextView result = AstraUi.text(context, describeMatches(), 13f,
                    matches.isEmpty() ? AstraTheme.textSecondary() : AstraTheme.accent(), false);
            result.setPadding(0, AndroidUtilities.dp(8), 0, 0);
            test.addView(result);
        }
        content.addView(test);

        AstraUi.sectionHeader(context, content, "Уведомления");
        LinearLayout notifications = AstraUi.card(context);
        AstraUi.switchRow(context, notifications, "Тихий час",
                "Исключения по контактам и словам — в расширенных настройках",
                AstraPreferences.settings().getBoolean(AstraSettings.KEY_QUIET, false),
                (buttonView, isChecked) ->
                        AstraPreferences.settings().setBoolean(AstraSettings.KEY_QUIET, isChecked));
        AstraUi.divider(context, notifications);
        AstraUi.switchRow(context, notifications, "Дайджест непрочитанного",
                "Сводка по расписанию",
                AstraPreferences.settings().getBoolean(AstraSettings.KEY_DIGEST, false),
                (buttonView, isChecked) ->
                        AstraPreferences.settings().setBoolean(AstraSettings.KEY_DIGEST, isChecked));
        AstraUi.divider(context, notifications);
        AstraUi.switchRow(context, notifications, "Утренний брифинг",
                "Чаты, задачи и напоминания на день",
                AstraPreferences.settings().getBoolean(AstraSettings.KEY_BRIEFING, false),
                (buttonView, isChecked) ->
                        AstraPreferences.settings().setBoolean(AstraSettings.KEY_BRIEFING, isChecked));
        content.addView(notifications);
    }

    private void testRules() {
        if (testInput == null) {
            return;
        }
        String text = testInput.getText().toString();
        MessageContext context = new MessageContext(1L, 1L, text, System.currentTimeMillis());
        matches = RuleEngine.evaluate(context, rules, new RuleEngine.Memory(),
                System.currentTimeMillis(), TimeZone.getDefault());
        rebuild();
    }

    private String describeMatches() {
        if (matches == null || matches.isEmpty()) {
            return "Ни одно правило не совпало.";
        }
        StringBuilder sb = new StringBuilder("Совпало правил: ").append(matches.size());
        for (RuleEngine.Match match : matches) {
            sb.append("\n• ").append(match.rule.name)
                    .append(" → ").append(join(match.actions));
            if (match.replyText != null && !match.replyText.isEmpty()) {
                sb.append(": ").append(match.replyText);
            }
        }
        return sb.toString();
    }

    private void editRule(AutomationRule existing) {
        Context context = getParentActivity();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4),
                AndroidUtilities.dp(20), 0);
        EditText name = new EditText(context);
        name.setHint("Название правила");
        name.setSingleLine(true);
        name.setText(existing == null ? "" : existing.name);
        layout.addView(name);
        EditText keywords = new EditText(context);
        keywords.setHint("Ключевые слова через запятую");
        keywords.setSingleLine(true);
        keywords.setText(existing == null ? "" : join(existing.keywords));
        layout.addView(keywords);
        EditText reply = new EditText(context);
        reply.setHint("Текст автоответа");
        reply.setSingleLine(false);
        reply.setMaxLines(4);
        reply.setText(existing == null ? "" : existing.replyText);
        layout.addView(reply);
        EditText cooldown = new EditText(context);
        cooldown.setHint("Кулдаун, секунд (0 — без)");
        cooldown.setSingleLine(true);
        cooldown.setInputType(InputType.TYPE_CLASS_NUMBER);
        cooldown.setText(existing == null ? "0" : String.valueOf(existing.cooldownSeconds));
        layout.addView(cooldown);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(existing == null ? "Новое правило" : "Правило");
        builder.setView(layout);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            AutomationRule rule = existing == null ? new AutomationRule() : existing;
            if (rule.id == null || rule.id.isEmpty()) {
                rule.id = UUID.randomUUID().toString();
            }
            rule.name = name.getText().toString().trim();
            rule.keywords = new ArrayList<>();
            for (String keyword : keywords.getText().toString().split(",")) {
                String clean = keyword.trim();
                if (!clean.isEmpty()) {
                    rule.keywords.add(clean);
                }
            }
            rule.replyText = reply.getText().toString();
            try {
                rule.cooldownSeconds = Integer.parseInt(cooldown.getText().toString().trim());
            } catch (NumberFormatException ignored) {
                rule.cooldownSeconds = 0;
            }
            rule.actions = new ArrayList<>();
            if (!rule.replyText.isEmpty()) {
                rule.actions.add(AutomationRule.ACTION_REPLY);
            }
            rule.actions.add(AutomationRule.ACTION_NOTIFY);
            List<String> validation = rule.validate();
            if (!validation.isEmpty()) {
                Toast.makeText(context, join(validation), Toast.LENGTH_LONG).show();
                return;
            }
            if (existing == null) {
                rules.add(rule);
            }
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.setNeutralButton("Удалить", (dialog, which) -> {
            if (existing != null) {
                rules.remove(existing);
                persist();
                rebuild();
            }
        });
        builder.show();
    }

    private void confirmDelete(AutomationRule rule) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить правило?");
        builder.setMessage(rule.name);
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            rules.remove(rule);
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void persist() {
        AstraPreferences.settings().setString(AstraSettings.KEY_RULES_JSON,
                AutomationRule.listToJson(rules));
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(value);
        }
        return sb.toString();
    }
}
