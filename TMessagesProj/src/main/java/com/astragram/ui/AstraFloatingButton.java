package com.astragram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.astragram.android.AstraPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.LaunchActivity;

/** Draggable "M" quick-actions button over the whole client. */
public final class AstraFloatingButton {

    public static final String KEY_ENABLED = "ui.mbutton.enabled";
    public static final String KEY_COLOR = "ui.mbutton.color";
    public static final String KEY_X = "ui.mbutton.x";
    public static final String KEY_Y = "ui.mbutton.y";

    private static FrameLayout overlay;
    private static TextView button;
    private static LaunchActivity host;

    private AstraFloatingButton() {
    }

    public static boolean isEnabled() {
        try {
            return AstraPreferences.settings().getBoolean(KEY_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static int color() {
        try {
            return AstraPreferences.settings().getInt(KEY_COLOR, 0xFF6D5DF6);
        } catch (Throwable ignored) {
            return 0xFF6D5DF6;
        }
    }

    public static void install(LaunchActivity activity) {
        if (activity == null) {
            return;
        }
        if (!isEnabled()) {
            destroy();
            return;
        }
        destroy();
        host = activity;
        final FrameLayout root = activity.getMainContainerFrameLayout();
        overlay = new FrameLayout(activity);
        overlay.setClipChildren(false);
        overlay.setClipToPadding(false);
        overlay.setClickable(false);
        root.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        button = new TextView(activity);
        button.setText("M");
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(22);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        button.setElevation(AndroidUtilities.dp(8));
        button.setContentDescription("Быстрые действия astraGram");
        applyBackground();
        final int size = AndroidUtilities.dp(54);
        overlay.addView(button, new FrameLayout.LayoutParams(size, size));

        root.post(() -> {
            int width = root.getWidth();
            int height = root.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            int savedX = AstraPreferences.settings().getInt(KEY_X, width - size - AndroidUtilities.dp(18));
            int savedY = AstraPreferences.settings().getInt(KEY_Y, (int) (height * 0.62f));
            savedX = Math.max(AndroidUtilities.dp(8), Math.min(savedX, width - size - AndroidUtilities.dp(8)));
            savedY = Math.max(AndroidUtilities.dp(80), Math.min(savedY, height - size - AndroidUtilities.dp(90)));
            button.setX(savedX);
            button.setY(savedY);
        });

        button.setOnTouchListener(new DragTouchListener());
    }

    public static void refresh() {
        if (host != null) {
            install(host);
        }
    }

    public static void updateColor() {
        if (button != null) {
            applyBackground();
        }
    }

    public static void refresh(LaunchActivity activity) {
        if (activity != null) {
            host = activity;
            install(activity);
        }
    }

    public static void destroy() {
        try {
            if (overlay != null && overlay.getParent() instanceof FrameLayout) {
                ((FrameLayout) overlay.getParent()).removeView(overlay);
            }
        } catch (Throwable ignored) {
        }
        overlay = null;
        button = null;
        host = null;
    }

    private static void applyBackground() {
        if (button == null) {
            return;
        }
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(color());
        background.setStroke(AndroidUtilities.dp(1), 0x33FFFFFF);
        button.setBackground(background);
        button.setShadowLayer(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(3), 0x55000000);
    }

    private static final class DragTouchListener implements View.OnTouchListener {
        private float downRawX;
        private float downRawY;
        private float startX;
        private float startY;
        private boolean dragged;
        private final int slop = ViewConfiguration.get(
                host != null ? host : org.telegram.messenger.ApplicationLoader.applicationContext)
                .getScaledTouchSlop();

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    startX = view.getX();
                    startY = view.getY();
                    dragged = false;
                    view.animate().scaleX(1.06f).scaleY(1.06f).setDuration(90).start();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;
                    if (!dragged && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        dragged = true;
                    }
                    if (dragged) {
                        FrameLayout parent = (FrameLayout) view.getParent();
                        float x = Math.max(0, Math.min(startX + dx, parent.getWidth() - view.getWidth()));
                        float y = Math.max(0, Math.min(startY + dy, parent.getHeight() - view.getHeight()));
                        view.setX(x);
                        view.setY(y);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                    if (!dragged) {
                        AstraQuickActions.show(host);
                    } else {
                        AstraPreferences.settings().setInt(KEY_X, (int) view.getX());
                        AstraPreferences.settings().setInt(KEY_Y, (int) view.getY());
                    }
                    return true;
                default:
                    return false;
            }
        }
    }
}
