package com.astragram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import com.astragram.core.ui.MaterialPalette;

/** Decorative astraGram backdrop: tonal gradient plus soft colour blobs, blurred when allowed. */
public final class AstraBackdropView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int baseColor;
    private int accent;
    private int secondary;

    public AstraBackdropView(Context context) {
        super(context);
        setWillNotDraw(false);
        MaterialPalette palette = AstraTheme.palette();
        baseColor = AstraTheme.pageBackground();
        accent = palette.primary;
        secondary = AstraTheme.isMaterial() ? palette.secondaryContainer : AstraTheme.ACCENT_SECONDARY;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (AstraTheme.isGlass() && AstraTheme.supportsRenderEffect() && w > 0 && h > 0) {
            try {
                float radius = Math.max(8f, AstraTheme.settings().getGlassConfig().effectiveBlurDp());
                setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                        radius, radius, Shader.TileMode.CLAMP));
            } catch (Throwable ignored) {
                setRenderEffect(null);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(null);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        canvas.drawColor(baseColor);

        if (!AstraTheme.isGlass() && !AstraTheme.isMaterial()) {
            return;
        }

        drawBlob(canvas, w * 0.15f, h * 0.12f, w * 0.55f, AstraTheme.alpha(accent, 0.30f));
        drawBlob(canvas, w * 0.88f, h * 0.30f, w * 0.48f, AstraTheme.alpha(secondary, 0.25f));
        drawBlob(canvas, w * 0.22f, h * 0.85f, w * 0.60f, AstraTheme.alpha(accent, 0.18f));

        // Slight vertical scrim keeps text readable over the blobs.
        paint.setShader(new LinearGradient(0, 0, 0, h,
                AstraTheme.alpha(baseColor, 0.10f), AstraTheme.alpha(baseColor, 0.55f),
                Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawBlob(Canvas canvas, float cx, float cy, float radius, int color) {
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{color, AstraTheme.alpha(color, 0f)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
    }

    public void refresh() {
        MaterialPalette palette = AstraTheme.palette();
        baseColor = AstraTheme.pageBackground();
        accent = palette.primary;
        secondary = AstraTheme.isMaterial() ? palette.secondaryContainer : AstraTheme.ACCENT_SECONDARY;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            onSizeChanged(getWidth(), getHeight(), 0, 0);
        }
        invalidate();
    }
}
