package com.astragram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/** Programmatic UI kit for astraGram settings screens (Telegram-styled, RTL-safe enough). */
public final class AstraUi {

    private AstraUi() {
    }

    public static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    public static TextView text(Context context, CharSequence value, float sizeSp, int color,
                                boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    public static void sectionHeader(Context context, LinearLayout parent, CharSequence title) {
        TextView view = text(context, title, 13f, AstraTheme.accent(), true);
        view.setAllCaps(true);
        view.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(6);
        parent.addView(view, lp);
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(AstraTheme.cardBackground(context));
        card.setElevation(AstraTheme.isGlass() || AstraTheme.isMaterial() ? 0 : dp(1));
        int pad = dp(4);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    public static void addCard(LinearLayout parent, LinearLayout card) {
        parent.addView(card);
    }

    public static View row(Context context, LinearLayout parent, CharSequence title,
                           CharSequence subtitle, CharSequence value, Runnable onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        if (onClick != null) {
            row.setBackground(AstraTheme.rowRipple(context));
            row.setOnClickListener(v -> onClick.run());
        }

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(context, title, 16f, AstraTheme.textPrimary(), false);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        if (!TextUtils.isEmpty(subtitle)) {
            TextView subtitleView = text(context, subtitle, 13f, AstraTheme.textSecondary(), false);
            subtitleView.setPadding(0, dp(2), 0, 0);
            subtitleView.setMaxLines(2);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(subtitleView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!TextUtils.isEmpty(value)) {
            TextView valueView = text(context, value, 14f, AstraTheme.textSecondary(), false);
            valueView.setPadding(dp(8), 0, dp(2), 0);
            valueView.setSingleLine(true);
            valueView.setMaxWidth(dp(150));
            valueView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(valueView);
        }
        if (onClick != null) {
            TextView arrow = text(context, "\u203A", 24f, AstraTheme.textSecondary(), false);
            arrow.setPadding(dp(6), 0, 0, 0);
            row.addView(arrow);
        }
        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    public static LinearLayout switchRow(Context context, LinearLayout parent, CharSequence title,
                                   CharSequence subtitle, boolean checked,
                                   CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(context, title, 16f, AstraTheme.textPrimary(), false);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        if (!TextUtils.isEmpty(subtitle)) {
            TextView subtitleView = text(context, subtitle, 13f, AstraTheme.textSecondary(), false);
            subtitleView.setPadding(0, dp(2), 0, 0);
            subtitleView.setMaxLines(2);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(subtitleView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(context);
        toggle.setChecked(checked);
        toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(AstraTheme.accent()));
        toggle.setTrackTintList(android.content.res.ColorStateList.valueOf(
                AstraTheme.alpha(AstraTheme.accent(), 0.35f)));
        toggle.setOnCheckedChangeListener(listener);
        row.addView(toggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    public static TextView primaryButton(Context context, LinearLayout parent, CharSequence label,
                                         Runnable onClick) {
        TextView view = text(context, label, 16f, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(18), dp(14), dp(18), dp(14));
        view.setBackground(AstraTheme.rounded(AstraTheme.accent(), AstraTheme.smallRadiusPx()));
        view.setOnClickListener(v -> {
            if (onClick != null) {
                onClick.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        parent.addView(view, lp);
        return view;
    }

    public static void fitContentWidth(View content, int parentWidth) {
        int max = dp(760);
        int horizontal = dp(16);
        int width = Math.min(max, Math.max(dp(280), parentWidth - horizontal * 2));
        ViewGroup.LayoutParams lp = content.getLayoutParams();
        if (lp != null && lp.width != width) {
            lp.width = width;
            content.setLayoutParams(lp);
        }
    }

    public static void divider(Context context, LinearLayout parent) {
        View view = new View(context);
        view.setBackgroundColor(AstraTheme.alpha(AstraTheme.outline(), 0.7f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.6f)));
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        parent.addView(view, lp);
    }

    public static TextView badge(Context context, CharSequence label, int background) {
        TextView view = text(context, label, 11f, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        int padH = dp(7);
        view.setPadding(padH, dp(2), padH, dp(2));
        view.setBackground(AstraTheme.rounded(background, dp(99)));
        return view;
    }

    public static SeekBar sliderRow(Context context, LinearLayout parent, CharSequence title,
                                    int min, int max, int step, int value,
                                    SliderListener listener) {
        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(dp(12), dp(10), dp(12), dp(4));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleView = text(context, title, 15f, AstraTheme.textPrimary(), false);
        header.addView(titleView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = text(context, String.valueOf(value), 14f, AstraTheme.accent(), true);
        header.addView(valueView);
        wrapper.addView(header);

        SeekBar bar = new SeekBar(context);
        int steps = Math.max(1, (max - min) / Math.max(1, step));
        bar.setMax(steps);
        bar.setProgress(Math.max(0, Math.min(steps, (value - min) / Math.max(1, step))));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(AstraTheme.accent()));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(AstraTheme.accent()));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int actual = min + progress * step;
                valueView.setText(String.valueOf(actual));
                if (fromUser) {
                    listener.onChanged(actual);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        wrapper.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(wrapper, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    public interface SliderListener {
        void onChanged(int value);
    }
}
