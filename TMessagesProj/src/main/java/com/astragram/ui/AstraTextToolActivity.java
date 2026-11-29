package com.astragram.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.ai.DictionaryTranslator;
import com.astragram.core.ai.TranslationResult;
import com.astragram.core.ai.TranslationRouter;
import com.astragram.core.security.PhishingScanner;
import com.astragram.core.text.TextSummarizer;
import com.astragram.core.text.ToneAnalyzer;
import com.astragram.core.text.Transliterator;

import org.telegram.messenger.AndroidUtilities;

import java.util.List;
import java.util.Locale;

/** Local text workbench: offline translation, summaries, tone, transliteration and link checks. */
public class AstraTextToolActivity extends AstraBaseActivity {

    public static final int MODE_TRANSLATE = 0;
    public static final int MODE_SUMMARY = 1;
    public static final int MODE_TONE = 2;
    public static final int MODE_TRANSLIT = 3;
    public static final int MODE_SCAN = 4;

    private final int mode;
    private EditText input;
    private TextView result;
    private String targetLang = "ru";

    public AstraTextToolActivity(int mode) {
        this.mode = mode;
    }

    @Override
    protected String getTitle() {
        switch (mode) {
            case MODE_SUMMARY:
                return "Суммаризация";
            case MODE_TONE:
                return "Проверка тона";
            case MODE_TRANSLIT:
                return "Транслитерация";
            case MODE_SCAN:
                return "Проверка ссылки";
            case MODE_TRANSLATE:
            default:
                return "Офлайн-перевод";
        }
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        LinearLayout card = AstraUi.card(context);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                AndroidUtilities.dp(14), AndroidUtilities.dp(14));

        TextView hint = AstraUi.text(context, hint(), 13f, AstraTheme.textSecondary(), false);
        hint.setPadding(0, 0, 0, AndroidUtilities.dp(8));
        card.addView(hint);

        input = new EditText(context);
        input.setHint(mode == MODE_SCAN ? "https://example.com" : "Вставьте текст…");
        input.setTextSize(15f);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setMinLines(4);
        input.setMaxLines(8);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        input.setBackground(AstraTheme.rounded(
                AstraTheme.alpha(AstraTheme.textPrimary(), 0.06f), AstraTheme.smallRadiusPx()));
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(170));
        card.addView(input, inputParams);

        if (mode == MODE_TRANSLATE) {
            LinearLayout langRow = new LinearLayout(context);
            langRow.setOrientation(LinearLayout.HORIZONTAL);
            langRow.setPadding(0, AndroidUtilities.dp(8), 0, 0);
            TextView toRu = AstraUi.text(context, "→ Русский", 13f, AstraTheme.accent(), true);
            toRu.setPadding(0, AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
            toRu.setOnClickListener(v -> {
                targetLang = "ru";
                run();
            });
            TextView toEn = AstraUi.text(context, "→ English", 13f, AstraTheme.accent(), true);
            toEn.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
            toEn.setOnClickListener(v -> {
                targetLang = "en";
                run();
            });
            langRow.addView(toRu);
            langRow.addView(toEn);
            card.addView(langRow);
        }

        AstraUi.primaryButton(context, card, actionLabel(), this::run);
        content.addView(card);

        AstraUi.sectionHeader(context, content, "Результат");
        LinearLayout resultCard = AstraUi.card(context);
        result = AstraUi.text(context, "Здесь появится результат.", 15f,
                AstraTheme.textPrimary(), false);
        result.setTextIsSelectable(true);
        result.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14),
                AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        resultCard.addView(result);
        content.addView(resultCard);

        AstraUi.primaryButton(context, content, "Скопировать результат", () -> {
            if (result == null) {
                return;
            }
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                    Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("astraGram",
                    result.getText().toString()));
            Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show();
        });

        TextView privacy = AstraUi.text(context,
                "Всё выполняется локально. Текст не отправляется в сеть; для перевода "
                        + "используется встроенный словарь, для суммаризации — экстрактивный алгоритм.",
                12f, AstraTheme.textSecondary(), false);
        privacy.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8),
                AndroidUtilities.dp(12), AndroidUtilities.dp(20));
        content.addView(privacy);
    }

    private String actionLabel() {
        switch (mode) {
            case MODE_SUMMARY:
                return "Суммировать";
            case MODE_TONE:
                return "Проверить тон";
            case MODE_TRANSLIT:
                return "Исправить раскладку";
            case MODE_SCAN:
                return "Проверить ссылку";
            case MODE_TRANSLATE:
            default:
                return "Перевести";
        }
    }

    private String hint() {
        switch (mode) {
            case MODE_SUMMARY:
                return "Вставьте переписку или длинный текст — получите ключевые предложения.";
            case MODE_TONE:
                return "Проверьте сообщение до отправки: агрессия, токсичность и советы.";
            case MODE_TRANSLIT:
                return "Исправляет текст, набранный в неверной раскладке (qwerty ↔ йцукен).";
            case MODE_SCAN:
                return "Локальная проверка ссылки: IDN, гомоглифы, бренды, короткие ссылки.";
            case MODE_TRANSLATE:
            default:
                return "Офлайн-перевод RU ↔ EN. Выберите целевой язык кнопками ниже.";
        }
    }

    private void run() {
        if (input == null || result == null) {
            return;
        }
        final String text = input.getText().toString();
        if (text.trim().isEmpty()) {
            result.setText("Введите текст.");
            return;
        }
        switch (mode) {
            case MODE_TRANSLATE:
                translate(text);
                break;
            case MODE_SUMMARY:
                summarize(text);
                break;
            case MODE_TONE:
                analyzeTone(text);
                break;
            case MODE_TRANSLIT:
                transliterate(text);
                break;
            case MODE_SCAN:
                scan(text);
                break;
            default:
                break;
        }
    }

    private void translate(String text) {
        TranslationRouter router = new TranslationRouter();
        router.addEngine(new DictionaryTranslator());
        TranslationResult translation = router.translate(text, "auto", targetLang);
        StringBuilder sb = new StringBuilder(translation.text);
        sb.append("\n\n");
        sb.append(String.format(Locale.US, "Движок: %s · уверенность %.0f%%",
                translation.engineId, translation.confidence * 100));
        if (translation.partial) {
            sb.append("\nЧасть слов не найдена в словаре — установите нейромодель в «Моделях».");
        }
        for (String note : translation.notes) {
            sb.append('\n').append("• ").append(note);
        }
        result.setText(sb.toString());
    }

    private void summarize(String text) {
        TextSummarizer.Options options = new TextSummarizer.Options();
        options.maxSentences = AstraPreferences.settings().getInt(
                com.astragram.core.config.AstraSettings.KEY_SUMMARY_SENTENCES, 5);
        TextSummarizer.Result summary = TextSummarizer.summarize(text, options);
        StringBuilder sb = new StringBuilder(summary.summary);
        if (!summary.keywords.isEmpty()) {
            sb.append("\n\nКлючевые слова: ").append(join(summary.keywords));
        }
        sb.append(String.format(Locale.US, "\nСжатие: %.0f%%",
                (1f - summary.compressionRatio) * 100f));
        result.setText(sb.toString());
    }

    private void analyzeTone(String text) {
        ToneAnalyzer.Result tone = ToneAnalyzer.analyze(text);
        StringBuilder sb = new StringBuilder();
        sb.append("Тон: ").append(toneName(tone.tone)).append('\n');
        sb.append(String.format(Locale.US, "Агрессия: %.0f%% · Токсичность: %.0f%%%n",
                tone.aggression * 100, tone.toxicity * 100));
        if (!tone.reasons.isEmpty()) {
            sb.append("\nПричины:\n");
            for (String reason : tone.reasons) {
                sb.append("• ").append(reason).append('\n');
            }
        }
        if (!tone.suggestions.isEmpty()) {
            sb.append("\nСоветы:\n");
            for (String suggestion : tone.suggestions) {
                sb.append("• ").append(suggestion).append('\n');
            }
        }
        result.setText(sb.toString());
    }

    private void transliterate(String text) {
        Transliterator.SmartResult fixed = Transliterator.fixLayoutSmart(text);
        StringBuilder sb = new StringBuilder();
        if (fixed.changed) {
            sb.append(fixed.text);
            sb.append(String.format(Locale.US, "\n\nРаскладка исправлена (уверенность %.0f%%)",
                    fixed.confidence * 100));
        } else {
            sb.append("Раскладка выглядит корректно.\n\nВ латинице: ")
                    .append(Transliterator.ruToLatin(text))
                    .append("\nВ кириллице: ")
                    .append(Transliterator.latinToRu(text));
        }
        result.setText(sb.toString());
    }

    private void scan(String text) {
        String url = text.trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        PhishingScanner.Verdict verdict = PhishingScanner.scan(url);
        StringBuilder sb = new StringBuilder();
        sb.append("Вердикт: ").append(riskName(verdict.risk))
                .append(" (").append(verdict.score).append("/100)\n");
        sb.append("Хост: ").append(verdict.host).append('\n');
        if (!verdict.registrableDomain.isEmpty()) {
            sb.append("Домен: ").append(verdict.registrableDomain).append('\n');
        }
        if (verdict.punycode) {
            sb.append("Обнаружен punycode/IDN-домен\n");
        }
        if (!verdict.findings.isEmpty()) {
            sb.append("\nПричины:\n");
            for (PhishingScanner.Finding finding : verdict.findings) {
                sb.append("• ").append(finding.message)
                        .append(" (+").append(finding.weight).append(")\n");
            }
        } else {
            sb.append("\nПодозрительных признаков не найдено.");
        }
        result.setText(sb.toString());
    }

    private static String toneName(ToneAnalyzer.Tone tone) {
        switch (tone) {
            case AGGRESSIVE:
                return "агрессивный";
            case THREATENING:
                return "угрожающий";
            case PASSIVE_AGGRESSIVE:
                return "пассивно-агрессивный";
            case FRIENDLY:
                return "дружелюбный";
            case FORMAL:
                return "формальный";
            case FLIRTY:
                return "флирт";
            case SAD:
                return "грустный";
            case NEUTRAL:
            default:
                return "нейтральный";
        }
    }

    private static String riskName(PhishingScanner.Risk risk) {
        switch (risk) {
            case DANGEROUS:
                return "ОПАСНО";
            case SUSPICIOUS:
                return "ПОДОЗРИТЕЛЬНО";
            case SAFE:
            default:
                return "безопасно";
        }
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(values.get(i));
        }
        return sb.toString();
    }
}
