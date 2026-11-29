package com.astragram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.ui.GlassConfig;
import com.astragram.core.ui.GlassProfile;
import com.astragram.core.ui.UiMode;
import com.astragram.core.ui.UiOptions;

import org.telegram.messenger.AndroidUtilities;

import java.util.Locale;

/** Interface modes with fine-grained control over glass, Material You and layout. */
public class AstraAppearanceActivity extends AstraBaseActivity {

    private AstraSettings settings;

    @Override
    protected String getTitle() {
        return "Режим интерфейса";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        settings = AstraPreferences.settings();
        UiMode current = settings.getUiMode();

        AstraUi.sectionHeader(context, content, "Режим");
        for (UiMode mode : UiMode.values()) {
            LinearLayout card = AstraUi.card(context);
            card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14),
                    AndroidUtilities.dp(16), AndroidUtilities.dp(14));
            if (mode == current) {
                card.setBackground(AstraTheme.rounded(
                        AstraTheme.alpha(AstraTheme.accent(), 0.16f), AstraTheme.radiusPx()));
                card.setBackground(AstraTheme.cardBackground(context));
            }
            TextView title = AstraUi.text(context,
                    (mode == current ? "●  " : "○  ") + modeTitle(mode), 17f,
                    mode == current ? AstraTheme.accent() : AstraTheme.textPrimary(), true);
            card.addView(title);
            TextView desc = AstraUi.text(context, modeDescription(mode), 13f,
                    AstraTheme.textSecondary(), false);
            desc.setPadding(0, AndroidUtilities.dp(3), 0, 0);
            card.addView(desc);
            card.setOnClickListener(v -> {
                if (settings.getUiMode() == mode) {
                    return;
                }
                AstraThemeController.apply(mode);
                rebuild();
            });
            content.addView(card);
        }

        if (current == UiMode.LIQUID_GLASS) {
            buildGlass(context, content);
        } else if (current == UiMode.MATERIAL_YOU) {
            buildMaterial(context, content);
        }
        buildLayout(context, content);
    }

    private void buildGlass(Context context, LinearLayout content) {
        AstraUi.sectionHeader(context, content, "Liquid Glass");
        LinearLayout card = AstraUi.card(context);
        GlassConfig config = settings.getGlassConfig();

        AstraUi.sliderRow(context, card, "Размытие, dp", 4, 48, 2,
                Math.round(config.blurRadiusDp), value -> {
                    settings.setGlassConfig(settings.getGlassConfig().withBlurRadiusDp(value));
                });
        AstraUi.sliderRow(context, card, "Преломление, %", 0, 100, 5,
                Math.round(config.refraction * 100), value -> {
                    settings.setGlassConfig(settings.getGlassConfig().withRefraction(value / 100f));
                });
        AstraUi.sliderRow(context, card, "Прозрачность, %", 20, 95, 5,
                Math.round(config.opacity * 100), value -> {
                    settings.setGlassConfig(settings.getGlassConfig().withOpacity(value / 100f));
                });
        AstraUi.sliderRow(context, card, "Блики и границы, %", 0, 100, 5,
                Math.round(config.highlight * 100), value -> {
                    settings.setGlassConfig(settings.getGlassConfig().withHighlight(value / 100f));
                });
        AstraUi.sliderRow(context, card, "Интенсивность, %", 10, 100, 5,
                Math.round(config.intensity * 100), value -> {
                    settings.setGlassConfig(settings.getGlassConfig().withIntensity(value / 100f));
                });
        AstraUi.divider(context, card);
        AstraUi.switchRow(context, card, "Подбирать профиль автоматически",
                "По RAM, ядрам и multi-window", settings.isGlassAutoProfile(),
                (buttonView, isChecked) -> settings.setGlassAutoProfile(isChecked));
        AstraUi.divider(context, card);
        AstraUi.row(context, card, "Профиль производительности",
                "HIGH — максимум качества, SAVER — для слабых устройств",
                config.profile.name(),
                () -> {
                    GlassProfile next = nextProfile(settings.getGlassProfile());
                    settings.setGlassConfig(settings.getGlassConfig().withProfile(next));
                    rebuild();
                });
        content.addView(card);

        AstraUi.sectionHeader(context, content, "Совместимость");
        LinearLayout info = AstraUi.card(context);
        TextView text = AstraUi.text(context,
                "AGSL-преломление доступно на Android 13+. На Android 12 используется размытие, "
                        + "на более старых версиях — полупрозрачная подложка. "
                        + "В SAVER преломление отключается автоматически.",
                13f, AstraTheme.textSecondary(), false);
        text.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        info.addView(text);
        content.addView(info);
    }

    private void buildMaterial(Context context, LinearLayout content) {
        AstraUi.sectionHeader(context, content, "Material You");
        LinearLayout card = AstraUi.card(context);

        AstraUi.row(context, card, "Контрастность", "Standard / Medium / High",
                settings.getM3Contrast().name(),
                () -> {
                    int next = (settings.getM3Contrast().ordinal() + 1) % UiOptions.Contrast.values().length;
                    settings.setInt(AstraSettings.KEY_M3_CONTRAST, next);
                    rebuild();
                });
        AstraUi.divider(context, card);
        AstraUi.row(context, card, "Форма компонентов", "Full / Rounded / Squircle / Sharp",
                settings.getM3Shape().name(),
                () -> {
                    int next = (settings.getM3Shape().ordinal() + 1) % UiOptions.ShapeStyle.values().length;
                    settings.setInt(AstraSettings.KEY_M3_SHAPE, next);
                    rebuild();
                });
        AstraUi.divider(context, card);
        AstraUi.row(context, card, "Динамическая палитра", "Использовать системные обои",
                settings.getBoolean(AstraSettings.KEY_M3_DYNAMIC, true) ? "Вкл" : "Выкл",
                () -> {
                    boolean value = !settings.getBoolean(AstraSettings.KEY_M3_DYNAMIC, true);
                    settings.setBoolean(AstraSettings.KEY_M3_DYNAMIC, value);
                    rebuild();
                });
        content.addView(card);

        AstraUi.sectionHeader(context, content, "Акцент");
        LinearLayout colors = AstraUi.card(context);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        colors.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12),
                AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        int[] seeds = {0xFF6D5DF6, 0xFF3B82F6, 0xFF22C55E, 0xFFF59E0B, 0xFFEF4444,
                0xFFEC4899, 0xFF14B8A6};
        for (int seed : seeds) {
            android.view.View dot = new android.view.View(context);
            dot.setBackground(AstraTheme.rounded(seed, AndroidUtilities.dp(99)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    AndroidUtilities.dp(38), AndroidUtilities.dp(38));
            lp.rightMargin = AndroidUtilities.dp(10);
            dot.setLayoutParams(lp);
            dot.setOnClickListener(v -> {
                settings.setString(AstraSettings.KEY_M3_SEED,
                        String.format(Locale.US, "#%06X", seed & 0xFFFFFF));
                rebuild();
            });
            colors.addView(dot);
        }
        content.addView(colors);
    }

    private void buildLayout(Context context, LinearLayout content) {
        AstraUi.sectionHeader(context, content, "Компоновка");
        LinearLayout card = AstraUi.card(context);
        AstraUi.row(context, card, "Плотность списков", "Compact / Normal / Comfortable",
                settings.getDensity().name(),
                () -> {
                    int next = (settings.getDensity().ordinal() + 1) % UiOptions.Density.values().length;
                    settings.setInt(AstraSettings.KEY_DENSITY, next);
                    rebuild();
                });
        AstraUi.divider(context, card);
        AstraUi.sliderRow(context, card, "Скругления, dp", 0, 32, 2,
                Math.round(settings.getCornersDp()), value ->
                        settings.setFloat(AstraSettings.KEY_CORNERS, value));
        AstraUi.divider(context, card);
        AstraUi.row(context, card, "Панели", "Screens / Side-by-side / Auto",
                settings.getPanelBehavior().name(),
                () -> {
                    int next = (settings.getPanelBehavior().ordinal() + 1)
                            % UiOptions.PanelBehavior.values().length;
                    settings.setInt(AstraSettings.KEY_PANELS, next);
                    rebuild();
                });
        AstraUi.divider(context, card);
        AstraUi.switchRow(context, card, "Адаптивная вёрстка",
                "Планшеты, складные, поворот и многооконность", true, (b, checked) -> {
                });
        content.addView(card);

        AstraUi.primaryButton(context, content, "Иконки и фон приложения",
                () -> open(new AstraIconsActivity()));
    }

    private static GlassProfile nextProfile(GlassProfile current) {
        switch (current) {
            case HIGH:
                return GlassProfile.BALANCED;
            case BALANCED:
                return GlassProfile.SAVER;
            case SAVER:
            default:
                return GlassProfile.HIGH;
        }
    }

    private static String modeTitle(UiMode mode) {
        switch (mode) {
            case LIQUID_GLASS:
                return "Liquid Glass";
            case MATERIAL_YOU:
                return "Material You (M3)";
            case CLASSIC:
            default:
                return "Обычный (классический)";
        }
    }

    private static String modeDescription(UiMode mode) {
        switch (mode) {
            case LIQUID_GLASS:
                return "Полупрозрачное стекло с преломлением, размытием и бликами. Есть профиль для слабых устройств.";
            case MATERIAL_YOU:
                return "Динамическая палитра, тональные поверхности и формы Material 3.";
            case CLASSIC:
            default:
                return "Стандартная подача клиента: предсказуемо и максимально быстро.";
        }
    }
}
