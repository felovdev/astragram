package com.astragram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.tasks.DateExtractor;
import com.astragram.core.tasks.TaskExtractor;
import com.astragram.core.tasks.TaskStore;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Local task tracker with extraction from pasted messages and due dates. */
public class AstraTasksActivity extends AstraBaseActivity {

    private TaskStore store;
    private EditText extractInput;
    private List<TaskExtractor.Candidate> candidates;
    private String extractSource = "";

    @Override
    protected String getTitle() {
        return "Задачи";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        store = loadStore();

        LinearLayout hero = AstraUi.card(context);
        hero.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        hero.addView(AstraUi.text(context, "Задачи и обещания", 20f,
                AstraTheme.textPrimary(), true));
        List<TaskStore.Task> overdue = store.overdue(System.currentTimeMillis());
        hero.addView(AstraUi.text(context,
                "Всего: " + store.size() + " · просрочено: " + overdue.size()
                        + " · напоминания работают локально.",
                13f, AstraTheme.textSecondary(), false));
        AstraUi.primaryButton(context, hero, "Добавить задачу", this::addManual);
        content.addView(hero);

        AstraUi.sectionHeader(context, content, "Извлечь из сообщения");
        LinearLayout extractCard = AstraUi.card(context);
        extractCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        extractInput = new EditText(context);
        extractInput.setHint("Вставьте сообщение: «напомни завтра в 15:00 оплатить счёт»");
        extractInput.setTextSize(14f);
        extractInput.setMinLines(2);
        extractInput.setMaxLines(5);
        extractInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        extractInput.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        extractInput.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        extractCard.addView(extractInput);
        AstraUi.primaryButton(context, extractCard, "Найти задачи", this::extract);
        content.addView(extractCard);

        if (candidates != null && !candidates.isEmpty()) {
            AstraUi.sectionHeader(context, content, "Найдено");
            LinearLayout found = AstraUi.card(context);
            for (int i = 0; i < candidates.size(); i++) {
                TaskExtractor.Candidate candidate = candidates.get(i);
                if (i > 0) {
                    AstraUi.divider(context, found);
                }
                AstraUi.row(context, found, candidate.title,
                        dueLabel(candidate.dueMillis) + " · приоритет " + candidate.priority,
                        "Добавить", () -> addCandidate(candidate));
            }
            content.addView(found);
        }

        AstraUi.sectionHeader(context, content, "Активные");
        LinearLayout list = AstraUi.card(context);
        List<TaskStore.Task> tasks = store.pending();
        if (tasks.isEmpty()) {
            TextView empty = AstraUi.text(context, "Задач нет. Хорошего дня!",
                    13f, AstraTheme.textSecondary(), false);
            empty.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(14), AndroidUtilities.dp(14));
            list.addView(empty);
        } else {
            for (int i = 0; i < tasks.size(); i++) {
                TaskStore.Task task = tasks.get(i);
                if (i > 0) {
                    AstraUi.divider(context, list);
                }
                list.addView(taskRow(context, task));
            }
        }
        content.addView(list);

        TextView hint = AstraUi.text(context,
                "Напоминания по времени создаются локально; уведомления появляются, когда "
                        + "приложение активно или работает сервис напоминаний.",
                12f, AstraTheme.textSecondary(), false);
        hint.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(hint);
    }

    private LinearLayout taskRow(Context context, TaskStore.Task task) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        CheckBox check = new CheckBox(context);
        check.setChecked(task.done);
        check.setButtonTintList(android.content.res.ColorStateList.valueOf(AstraTheme.accent()));
        check.setOnCheckedChangeListener((buttonView, isChecked) -> {
            store.markDone(task.id, isChecked);
            persist();
            rebuild();
        });
        row.addView(check);

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = AstraUi.text(context, task.title, 15f,
                task.done ? AstraTheme.textSecondary() : AstraTheme.textPrimary(), true);
        texts.addView(title);
        TextView subtitle = AstraUi.text(context,
                dueLabel(task.dueAt) + (task.priority == TaskExtractor.PRIORITY_URGENT
                        ? " · срочно" : ""),
                12f, task.dueAt > 0 && task.dueAt < System.currentTimeMillis()
                        ? 0xFFEF4444 : AstraTheme.textSecondary(), false);
        texts.addView(subtitle);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnLongClickListener(v -> {
            confirmDelete(task);
            return true;
        });
        return row;
    }

    private void extract() {
        if (extractInput == null) {
            return;
        }
        String text = extractInput.getText().toString();
        if (text.trim().isEmpty()) {
            Toast.makeText(getParentActivity(), "Вставьте текст сообщения", Toast.LENGTH_SHORT).show();
            return;
        }
        extractSource = text;
        candidates = TaskExtractor.extract(text, System.currentTimeMillis(), TimeZone.getDefault());
        if (candidates.isEmpty()) {
            Toast.makeText(getParentActivity(), "Задач не найдено", Toast.LENGTH_SHORT).show();
        }
        rebuild();
    }

    private void addCandidate(TaskExtractor.Candidate candidate) {
        TaskStore.Task task = store.add(candidate.title, candidate.dueMillis,
                System.currentTimeMillis());
        task.priority = candidate.priority;
        task.note = extractSource;
        store.update(task);
        persist();
        if (candidates != null) {
            candidates.remove(candidate);
        }
        Toast.makeText(getParentActivity(), "Задача добавлена", Toast.LENGTH_SHORT).show();
        rebuild();
    }

    private void addManual() {
        Context context = getParentActivity();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(6),
                AndroidUtilities.dp(20), 0);
        EditText title = new EditText(context);
        title.setHint("Что сделать");
        title.setSingleLine(true);
        layout.addView(title);
        EditText when = new EditText(context);
        when.setHint("Когда (необязательно): завтра 15:00");
        when.setSingleLine(true);
        layout.addView(when);

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Новая задача");
        builder.setView(layout);
        builder.setPositiveButton("Добавить", (dialog, which) -> {
            String titleText = title.getText().toString().trim();
            if (titleText.isEmpty()) {
                return;
            }
            long now = System.currentTimeMillis();
            long due = 0;
            String whenText = when.getText().toString().trim();
            if (!whenText.isEmpty()) {
                DateExtractor.Extracted extracted = DateExtractor.first(whenText, now,
                        TimeZone.getDefault());
                if (extracted != null) {
                    due = extracted.millis;
                }
            }
            store.add(titleText, due, now);
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private void confirmDelete(TaskStore.Task task) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle("Удалить задачу?");
        builder.setMessage(task.title);
        builder.setPositiveButton("Удалить", (dialog, which) -> {
            store.remove(task.id);
            persist();
            rebuild();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        builder.show();
    }

    private TaskStore loadStore() {
        String json = AstraPreferences.settings().getString(AstraSettings.KEY_TASKS_JSON, "");
        return TaskStore.deserialize(json);
    }

    private void persist() {
        AstraPreferences.settings().setString(AstraSettings.KEY_TASKS_JSON, store.serialize());
    }

    private static String dueLabel(long millis) {
        if (millis <= 0) {
            return "без срока";
        }
        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
        return format.format(new Date(millis));
    }
}
