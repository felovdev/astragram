package com.astragram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.astragram.android.AstraPreferences;
import com.astragram.core.config.AstraSettings;
import com.exteragram.messenger.appicons.AppIcon;
import com.exteragram.messenger.appicons.AppIconController;

import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Cat icon variants with a configurable background palette (activity-alias based). */
public class AstraIconsActivity extends AstraBaseActivity {

    @Override
    protected String getTitle() {
        return "Иконки и фон";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();
        final AstraSettings settings = AstraPreferences.settings();

        LinearLayout intro = AstraUi.card(context);
        intro.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16),
                AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        intro.addView(AstraUi.text(context, "Белый кот на вашем фоне", 19f,
                AstraTheme.textPrimary(), true));
        intro.addView(AstraUi.text(context,
                "Базовая иконка — белый кот на светлом фоне. Выберите вариант кота и цвет фона: "
                        + "иконка меняется без переустановки приложения. Лаунчер может применить "
                        + "изменение с небольшой задержкой.",
                13f, AstraTheme.textSecondary(), false));
        content.addView(intro);

        List<AppIcon> icons = new ArrayList<>();
        for (AppIcon icon : AppIconController.getAllIcons()) {
            if (icon.id != null && icon.id.startsWith("astra_")) {
                String art = artOf(icon.id);
                if (art.equals("cat") || art.equals("sleep") || art.equals("wink")) {
                    continue;
                }
                icons.add(icon);
            }
        }
        Map<String, List<AppIcon>> byArt = new LinkedHashMap<>();
        for (AppIcon icon : icons) {
            String art = artOf(icon.id);
            List<AppIcon> list = byArt.get(art);
            if (list == null) {
                list = new ArrayList<>();
                byArt.put(art, list);
            }
            list.add(icon);
        }

        String selectedId = settings.getIconId();
        for (Map.Entry<String, List<AppIcon>> entry : byArt.entrySet()) {
            AstraUi.sectionHeader(context, content, artTitle(entry.getKey()));
            LinearLayout row = AstraUi.card(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(10),
                    AndroidUtilities.dp(8), AndroidUtilities.dp(10));
            List<AppIcon> list = entry.getValue();
            LinearLayout line = null;
            for (int i = 0; i < list.size(); i++) {
                if (i % 5 == 0) {
                    line = new LinearLayout(context);
                    line.setOrientation(LinearLayout.HORIZONTAL);
                    line.setGravity(Gravity.CENTER);
                    row.addView(line);
                }
                AppIcon icon = list.get(i);
                line.addView(iconCell(context, icon, icon.id.equals(selectedId), settings));
            }
            content.addView(row);
        }

        LinearLayout hint = AstraUi.card(context);
        TextView hintText = AstraUi.text(context,
                "Если иконка не обновилась, сверните и разверните приложение или перезапустите лаунчер. "
                        + "На некоторых прошивках смена иконки применяется после перезагрузки.",
                12f, AstraTheme.textSecondary(), false);
        hintText.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12),
                AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        hint.addView(hintText);
        content.addView(hint);
    }

    private View iconCell(Context context, AppIcon icon, boolean selected, AstraSettings settings) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(6),
                AndroidUtilities.dp(6), AndroidUtilities.dp(6));
        LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cell.setLayoutParams(cellParams);

        ImageView image = new ImageView(context);
        image.setImageResource(icon.getForeground());
        image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        image.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8),
                AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        int background = 0xFFF7F7F5;
        try {
            background = context.getResources().getColor(icon.getBackground());
        } catch (Throwable ignored) {
        }
        image.setBackground(AstraTheme.rounded(background, AndroidUtilities.dp(99)));
        if (selected) {
            image.setBackground(ringDrawable(background));
        }
        cell.addView(image, new LinearLayout.LayoutParams(
                AndroidUtilities.dp(54), AndroidUtilities.dp(54)));

        TextView label = AstraUi.text(context, colorTitle(icon.id), 10f,
                selected ? AstraTheme.accent() : AstraTheme.textSecondary(), selected);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        cell.addView(label);

        cell.setOnClickListener(v -> {
            try {
                AppIconController.setIcon(icon);
                settings.setString(AstraSettings.KEY_ICON_ID, icon.id);
                settings.setString(AstraSettings.KEY_ICON_BG, colorOf(icon.id));
                Toast.makeText(context, "Иконка «" + icon.getTitle() + "» применена",
                        Toast.LENGTH_SHORT).show();
                rebuild();
            } catch (Throwable t) {
                Toast.makeText(context, "Не удалось сменить иконку: " + t.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        });
        return cell;
    }

    private android.graphics.drawable.Drawable ringDrawable(int background) {
        android.graphics.drawable.GradientDrawable outer = AstraTheme.rounded(
                AstraTheme.accent(), AndroidUtilities.dp(99));
        android.graphics.drawable.GradientDrawable inner = AstraTheme.rounded(
                background, AndroidUtilities.dp(99));
        android.graphics.drawable.InsetDrawable inset = new android.graphics.drawable.InsetDrawable(
                inner, AndroidUtilities.dp(4));
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{outer, inset});
        return layers;
    }

    private static String artOf(String id) {
        String rest = id.substring("astra_".length());
        int index = rest.lastIndexOf('_');
        return index < 0 ? rest : rest.substring(0, index);
    }

    private static String artTitle(String art) {
        switch (art) {
            case "user_black":
                return "Моя иконка · чёрная";
            case "user_white":
                return "Моя иконка · белая";
            case "user_accent":
                return "Моя иконка · акцент";
            case "cat":
                return "Кот";
            case "sleep":
                return "Спящий кот";
            case "wink":
                return "Кот подмигивает";
            default:
                return art;
        }
    }

    private static String colorTitle(String id) {
        int index = id.lastIndexOf('_');
        String color = index < 0 ? id : id.substring(index + 1);
        switch (color) {
            case "light":
                return "Светлый";
            case "graphite":
                return "Графит";
            case "mint":
                return "Мята";
            case "sky":
                return "Небо";
            case "lavender":
                return "Лаванда";
            case "peach":
                return "Персик";
            case "rose":
                return "Роза";
            case "sand":
                return "Песок";
            case "neon":
                return "Неон";
            default:
                return color;
        }
    }

    private static String colorOf(String id) {
        switch (colorTitle(id)) {
            case "Графит":
                return "#23262D";
            case "Мята":
                return "#CFE9DC";
            case "Небо":
                return "#CFE0F7";
            case "Лаванда":
                return "#E2D8F7";
            case "Персик":
                return "#F8DCCB";
            case "Роза":
                return "#F5D3DE";
            case "Песок":
                return "#EFE3C8";
            case "Неон":
                return "#C8FF6A";
            case "Светлый":
            default:
                return "#F7F7F5";
        }
    }
}
