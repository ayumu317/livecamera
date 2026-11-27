package com.example.livecamera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Proportionally invariant anime viewfinder HUD overlay.
 * Draws crisp non-stretching L-corner brackets, a subtle center reticle, and
 * (when no image is loaded) an airy radial glow + rule-of-thirds composition grid.
 */
public class ViewfinderHudView extends View {

    private final Paint primaryBracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentBracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint reticlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean hasLoadedImage;
    private boolean darkMode;
    @ColorInt
    private int primaryAccent = Color.parseColor("#5B6CFF");
    @ColorInt
    private int secondaryAccent = Color.parseColor("#FF6B9D");
    private RadialGradient emptyGlowShader;

    public ViewfinderHudView(@NonNull Context context) {
        super(context);
        init();
    }

    public ViewfinderHudView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ViewfinderHudView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        primaryBracketPaint.setStyle(Paint.Style.STROKE);
        primaryBracketPaint.setStrokeCap(Paint.Cap.ROUND);
        primaryBracketPaint.setStrokeJoin(Paint.Join.ROUND);
        primaryBracketPaint.setStrokeWidth(dp(2.4f));

        accentBracketPaint.setStyle(Paint.Style.STROKE);
        accentBracketPaint.setStrokeCap(Paint.Cap.ROUND);
        accentBracketPaint.setStrokeJoin(Paint.Join.ROUND);
        accentBracketPaint.setStrokeWidth(dp(2.4f));

        reticlePaint.setStyle(Paint.Style.STROKE);
        reticlePaint.setStrokeCap(Paint.Cap.ROUND);
        reticlePaint.setStrokeWidth(dp(1.3f));

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(0.8f));

        glowPaint.setStyle(Paint.Style.FILL);
        syncPaintColors();
    }

    public void setHudStyle(@ColorInt int primary, @ColorInt int secondary, boolean isDark, boolean imageLoaded) {
        boolean changed = primaryAccent != primary
                || secondaryAccent != secondary
                || darkMode != isDark
                || hasLoadedImage != imageLoaded;
        primaryAccent = primary;
        secondaryAccent = secondary;
        darkMode = isDark;
        hasLoadedImage = imageLoaded;
        syncPaintColors();
        if (changed) {
            rebuildGlowShader(getWidth(), getHeight());
            invalidate();
        }
    }

    private void syncPaintColors() {
        int bracketAlpha = hasLoadedImage ? 215 : 185;
        primaryBracketPaint.setColor(withAlpha(primaryAccent, bracketAlpha));
        accentBracketPaint.setColor(withAlpha(secondaryAccent, bracketAlpha));
        reticlePaint.setColor(withAlpha(hasLoadedImage ? Color.WHITE : primaryAccent, hasLoadedImage ? 140 : 95));
        gridPaint.setColor(withAlpha(primaryAccent, darkMode ? 34 : 26));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildGlowShader(w, h);
    }

    private void rebuildGlowShader(int w, int h) {
        if (w <= 0 || h <= 0) {
            emptyGlowShader = null;
            return;
        }
        float radius = Math.max(w, h) * 0.62f;
        int centerColor = withAlpha(primaryAccent, darkMode ? 52 : 34);
        int midColor = withAlpha(secondaryAccent, darkMode ? 24 : 18);
        emptyGlowShader = new RadialGradient(
                w * 0.5f,
                h * 0.44f,
                Math.max(1f, radius),
                new int[] {centerColor, midColor, Color.TRANSPARENT},
                new float[] {0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        );
        glowPaint.setShader(emptyGlowShader);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        if (!hasLoadedImage) {
            if (emptyGlowShader != null) {
                canvas.drawRect(0f, 0f, w, h, glowPaint);
            }
            // Subtle rule-of-thirds composition hairlines in empty state
            float x1 = w / 3f;
            float x2 = w * 2f / 3f;
            float y1 = h / 3f;
            float y2 = h * 2f / 3f;
            float gridPad = dp(18f);
            canvas.drawLine(x1, gridPad, x1, h - gridPad, gridPaint);
            canvas.drawLine(x2, gridPad, x2, h - gridPad, gridPaint);
            canvas.drawLine(gridPad, y1, w - gridPad, y1, gridPaint);
            canvas.drawLine(gridPad, y2, w - gridPad, y2, gridPaint);
        }

        float inset = dp(14f);
        float arm = Math.min(dp(20f), Math.min(w, h) * 0.14f);
        float r = dp(4.5f);

        // Top-Left (primary)
        drawCornerBracket(canvas, inset, inset, 1f, 1f, arm, r, primaryBracketPaint);
        // Bottom-Right (primary)
        drawCornerBracket(canvas, w - inset, h - inset, -1f, -1f, arm, r, primaryBracketPaint);
        // Top-Right (secondary accent)
        drawCornerBracket(canvas, w - inset, inset, -1f, 1f, arm, r, accentBracketPaint);
        // Bottom-Left (secondary accent)
        drawCornerBracket(canvas, inset, h - inset, 1f, -1f, arm, r, accentBracketPaint);

        // Center crisp reticle ticks
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float gap = dp(4.5f);
        float tick = dp(4f);
        canvas.drawLine(cx, cy - gap - tick, cx, cy - gap, reticlePaint);
        canvas.drawLine(cx, cy + gap, cx, cy + gap + tick, reticlePaint);
        canvas.drawLine(cx - gap - tick, cy, cx - gap, cy, reticlePaint);
        canvas.drawLine(cx + gap, cy, cx + gap + tick, cy, reticlePaint);
    }

    private void drawCornerBracket(
            @NonNull Canvas canvas,
            float cornerX,
            float cornerY,
            float dirX,
            float dirY,
            float arm,
            float radius,
            @NonNull Paint paint
    ) {
        // Vertical arm
        canvas.drawLine(cornerX, cornerY + dirY * radius, cornerX, cornerY + dirY * arm, paint);
        // Horizontal arm
        canvas.drawLine(cornerX + dirX * radius, cornerY, cornerX + dirX * arm, cornerY, paint);
        // Smooth rounded corner connector
        canvas.drawLine(cornerX, cornerY + dirY * radius, cornerX + dirX * radius, cornerY, paint);
    }

    @ColorInt
    private static int withAlpha(@ColorInt int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
