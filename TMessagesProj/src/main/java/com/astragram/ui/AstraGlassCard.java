package com.astragram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.widget.FrameLayout;

import com.astragram.core.ui.GlassConfig;

/**
 * A rounded card whose surface follows the selected interface mode. In Liquid Glass mode it draws a
 * translucent gradient, a specular highlight and — on API 33+ — an AGSL refraction pass. On older
 * devices it degrades to a plain translucent surface without the shader.
 */
public final class AstraGlassCard extends FrameLayout {

    private static final String REFRACTION_SHADER =
            "uniform shader content;\n"
                    + "uniform float2 size;\n"
                    + "uniform float amp;\n"
                    + "half4 main(float2 coord) {\n"
                    + "    float2 p = coord / max(size, float2(1.0));\n"
                    + "    float2 edge = min(p, float2(1.0) - p);\n"
                    + "    float e = smoothstep(0.0, 0.22, min(edge.x, edge.y));\n"
                    + "    float2 wobble = float2(sin(p.y * 14.0), cos(p.x * 12.0));\n"
                    + "    float2 off = (1.0 - e) * amp * 18.0 * wobble;\n"
                    + "    return content.eval(coord + off);\n"
                    + "}\n";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final boolean glass;
    private final boolean material;
    private final GlassConfig glassConfig;
    private RuntimeShader shader;
    private Shader gradient;
    private int lastWidth;
    private int lastHeight;

    public AstraGlassCard(Context context) {
        super(context);
        glass = AstraTheme.isGlass();
        material = AstraTheme.isMaterial();
        glassConfig = AstraTheme.settings().getGlassConfig();
        setWillNotDraw(false);
        setClipToPadding(false);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP, 1f, getResources().getDisplayMetrics()));
        borderPaint.setColor(AstraTheme.outline());
        if (!glass && !material) {
            setBackground(AstraTheme.cardBackground(context));
            setElevation(android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_DIP, 1f, getResources().getDisplayMetrics()));
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        lastWidth = w;
        lastHeight = h;
        gradient = null;
        shader = null;
    }

    private void ensureShader(int w, int h) {
        if (gradient == null) {
            int top = AstraTheme.alpha(AstraTheme.accent(), glass ? 0.26f : 0.14f);
            int bottom = AstraTheme.alpha(AstraTheme.cardColor(), 1f);
            gradient = new LinearGradient(0, 0, w * 0.25f, h,
                    new int[]{top, bottom}, new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        }
        if (shader == null && glass && AstraTheme.supportsAgsl()
                && glassConfig != null && glassConfig.effectiveRefraction() > 0.01f) {
            try {
                RuntimeShader runtimeShader = new RuntimeShader(REFRACTION_SHADER);
                runtimeShader.setInputShader("content", gradient);
                runtimeShader.setFloatUniform("size", Math.max(1, w), Math.max(1, h));
                runtimeShader.setFloatUniform("amp", glassConfig.effectiveRefraction());
                shader = runtimeShader;
            } catch (Throwable ignored) {
                shader = null;
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float radius = AstraTheme.radiusPx();
        rect.set(0, 0, w, h);
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);

        if (!glass && !material) {
            return;
        }

        ensureShader(w, h);
        int save = canvas.save();
        canvas.clipPath(path);

        paint.setShader(shader != null ? shader : gradient);
        canvas.drawRect(rect, paint);
        paint.setShader(null);

        if (glass) {
            // Tint keeps the surface readable regardless of the underlying wallpaper.
            paint.setColor(AstraTheme.glassTint());
            canvas.drawRect(rect, paint);

            // Specular highlight along the top edge.
            int strength = (int) (Math.max(0.05f, glassConfig == null ? 0.6f
                    : glassConfig.highlight) * 90);
            highlightPaint.setShader(new LinearGradient(0, 0, 0, Math.max(1, h * 0.22f),
                    (strength << 24) | 0x00FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, Math.max(1, h * 0.22f), highlightPaint);
            highlightPaint.setShader(null);
        }

        canvas.restoreToCount(save);
        canvas.drawPath(path, borderPaint);
    }

    public void refreshTheme() {
        borderPaint.setColor(AstraTheme.outline());
        gradient = null;
        shader = null;
        invalidate();
    }
}
