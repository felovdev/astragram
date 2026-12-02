package com.astragram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.astragram.android.AstraPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.LaunchActivity;

import java.util.Random;

/** Lightweight snowfall overlay. It is decorative and never intercepts touches. */
public final class AstraSnowController {

    public static final String KEY_ENABLED = "ui.snow.enabled";
    public static final String KEY_SPEED = "ui.snow.speed";
    private static FrameLayout overlay;
    private static SnowView view;

    private AstraSnowController() {
    }

    public static boolean isEnabled() {
        try {
            return AstraPreferences.settings().getBoolean(KEY_ENABLED, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setEnabled(LaunchActivity activity, boolean enabled) {
        AstraPreferences.settings().setBoolean(KEY_ENABLED, enabled);
        if (activity == null) {
            return;
        }
        if (enabled) {
            install(activity);
        } else {
            destroy();
        }
    }

    public static void sync(LaunchActivity activity) {
        if (isEnabled()) {
            install(activity);
        } else {
            destroy();
        }
    }

    public static void install(LaunchActivity activity) {
        if (activity == null || overlay != null) {
            return;
        }
        FrameLayout root = activity.getMainContainerFrameLayout();
        overlay = new FrameLayout(activity);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        view = new SnowView(activity);
        overlay.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public static void destroy() {
        if (overlay != null && overlay.getParent() instanceof ViewGroup) {
            ((ViewGroup) overlay.getParent()).removeView(overlay);
        }
        overlay = null;
        view = null;
    }

    @SuppressLint("ViewConstructor")
    private static final class SnowView extends View implements SensorEventListener {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random random = new Random();
        private final float[] x = new float[90];
        private final float[] y = new float[90];
        private final float[] speed = new float[90];
        private final float[] size = new float[90];
        private final float[] drift = new float[90];
        private long lastFrame;
        private float tilt;
        private final SensorManager sensorManager;

        SnowView(Context context) {
            super(context);
            setWillNotDraw(false);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            Sensor sensor = sensorManager == null ? null
                    : sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (sensor != null) {
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
            }
            for (int i = 0; i < x.length; i++) {
                x[i] = random.nextFloat();
                y[i] = random.nextFloat();
                speed[i] = 0.15f + random.nextFloat() * 0.55f;
                size[i] = 1.5f + random.nextFloat() * 3.5f;
                drift[i] = (random.nextFloat() - 0.5f) * 0.12f;
            }
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                tilt = Math.max(-1f, Math.min(1f, event.values[0] / 9.81f));
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }

        @Override
        protected void onDetachedFromWindow() {
            if (sensorManager != null) {
                sensorManager.unregisterListener(this);
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            int save = canvas.save();
            canvas.rotate(tilt * 14f, w / 2f, h / 2f);
            long now = System.nanoTime();
            float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1_000_000_000f);
            lastFrame = now;
            for (int i = 0; i < x.length; i++) {
                float factor = AstraPreferences.settings().getFloat(KEY_SPEED, 1f);
                y[i] += speed[i] * dt * 0.55f * factor;
                x[i] += drift[i] * dt + tilt * dt * 0.12f;
                if (y[i] > 1.02f) {
                    y[i] = -0.02f;
                    x[i] = random.nextFloat();
                }
                if (x[i] < -0.02f) x[i] = 1.02f;
                if (x[i] > 1.02f) x[i] = -0.02f;
                paint.setColor((int) (140 + random.nextInt(80)) << 24 | 0xFFFFFF);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(x[i] * w, y[i] * h, size[i] * getResources().getDisplayMetrics().density, paint);
            }
            canvas.restoreToCount(save);
            postInvalidateOnAnimation();
        }
    }
}
