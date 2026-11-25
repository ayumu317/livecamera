package com.example.livecamera;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Luminous liquid-glass recognition overlay drawn over the camera/gallery preview while AI analysis runs.
 * Renders drifting iridescent caustic orbs, a diagonal glass specular sheen sweep, a prismatic scan beam,
 * twinkling 4-point anime sparkles, and a rotating bevelled glass rim highlight.
 */
public class GlassScanOverlayView extends View {

    private final Paint veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beamGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beamCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF boundsRect = new RectF();
    private final RectF beamRect = new RectF();
    private final Path sparklePath = new Path();
    private final Matrix shaderMatrix = new Matrix();

    private ValueAnimator loopAnimator;
    private float phase;
    private boolean running;
    private int primaryAccent = Color.parseColor("#5B6CFF");
    private int secondaryAccent = Color.parseColor("#FF6B9D");
    private final int prismCyan = Color.parseColor("#22D3EE");

    private static final float[][] SPARKLE_SEEDS = new float[][] {
            {0.16f, 0.24f, 1.00f, 0.00f},
            {0.82f, 0.20f, 0.85f, 0.18f},
            {0.34f, 0.52f, 1.15f, 0.35f},
            {0.71f, 0.48f, 0.90f, 0.52f},
            {0.22f, 0.74f, 0.80f, 0.67f},
            {0.62f, 0.70f, 1.05f, 0.81f},
            {0.86f, 0.66f, 0.75f, 0.93f}
    };

    public GlassScanOverlayView(Context context) {
        super(context);
        init();
    }

    public GlassScanOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GlassScanOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        veilPaint.setStyle(Paint.Style.FILL);
        orbPaint.setStyle(Paint.Style.FILL);
        sheenPaint.setStyle(Paint.Style.FILL);
        beamGlowPaint.setStyle(Paint.Style.FILL);
        beamCorePaint.setStyle(Paint.Style.FILL);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(1.8f));
        sparklePaint.setStyle(Paint.Style.FILL);
    }

    public void setAccentColors(int primaryColor, int secondaryColor) {
        this.primaryAccent = primaryColor;
        this.secondaryAccent = secondaryColor;
        invalidate();
    }

    public void startGlassAnimation() {
        if (running) {
            return;
        }
        running = true;
        setVisibility(VISIBLE);
        setAlpha(0f);
        animate().cancel();
        animate().alpha(1f).setDuration(260L).start();

        if (loopAnimator != null) {
            loopAnimator.cancel();
        }
        loopAnimator = ValueAnimator.ofFloat(0f, 1f);
        loopAnimator.setDuration(2600L);
        loopAnimator.setRepeatCount(ValueAnimator.INFINITE);
        loopAnimator.setInterpolator(new LinearInterpolator());
        loopAnimator.addUpdateListener(anim -> {
            phase = (float) anim.getAnimatedValue();
            invalidate();
        });
        loopAnimator.start();
    }

    public void stopGlassAnimation() {
        running = false;
        if (loopAnimator != null) {
            loopAnimator.cancel();
            loopAnimator = null;
        }
        animate().cancel();
        setAlpha(0f);
        setVisibility(GONE);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (loopAnimator != null) {
            loopAnimator.cancel();
            loopAnimator = null;
        }
        running = false;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        boundsRect.set(0f, 0f, w, h);
        double rad = phase * Math.PI * 2.0;

        // 1. Subtle frosted glass veil
        veilPaint.setShader(new LinearGradient(
                0f, 0f, w, h,
                new int[] {
                        Color.argb(46, 18, 26, 56),
                        Color.argb(30, 255, 255, 255),
                        Color.argb(52, 22, 20, 52)
                },
                new float[] {0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(boundsRect, veilPaint);

        // 2. Drifting iridescent liquid-glass caustic orbs
        float orb1X = w * (0.28f + 0.16f * (float) Math.cos(rad));
        float orb1Y = h * (0.30f + 0.12f * (float) Math.sin(rad));
        drawOrb(canvas, orb1X, orb1Y, Math.max(w, h) * 0.42f, withAlpha(primaryAccent, 72));

        float orb2X = w * (0.74f + 0.14f * (float) Math.sin(rad + 1.1));
        float orb2Y = h * (0.64f + 0.14f * (float) Math.cos(rad + 0.6));
        drawOrb(canvas, orb2X, orb2Y, Math.max(w, h) * 0.38f, withAlpha(secondaryAccent, 64));

        float orb3X = w * (0.52f + 0.18f * (float) Math.cos(rad * 1.0 + 2.4));
        float orb3Y = h * (0.45f + 0.16f * (float) Math.sin(rad * 1.0 + 2.0));
        drawOrb(canvas, orb3X, orb3Y, Math.max(w, h) * 0.32f, withAlpha(prismCyan, 58));

        // 3. Diagonal polished-glass specular sheen sweep
        float sweepProgress = (phase * 1.35f) % 1.35f;
        float sweepCenterX = -w * 0.45f + (w * 1.9f) * (sweepProgress / 1.35f);
        float sheenWidth = w * 0.42f;
        canvas.save();
        canvas.rotate(-24f, w * 0.5f, h * 0.5f);
        sheenPaint.setShader(new LinearGradient(
                sweepCenterX - sheenWidth, 0f,
                sweepCenterX + sheenWidth, 0f,
                new int[] {
                        Color.TRANSPARENT,
                        Color.argb(34, 255, 255, 255),
                        Color.argb(96, 255, 255, 255),
                        Color.argb(46, 165, 243, 252),
                        Color.TRANSPARENT
                },
                new float[] {0f, 0.32f, 0.5f, 0.68f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(-w * 0.5f, -h * 0.5f, w * 1.5f, h * 1.5f, sheenPaint);
        canvas.restore();

        // 4. Prismatic horizontal scanning glass beam (smooth cosine up-down travel)
        float scanNorm = 0.5f - 0.5f * (float) Math.cos(rad);
        float beamY = dp(18f) + scanNorm * Math.max(1f, h - dp(36f));
        float glowHalfH = dp(26f);
        beamRect.set(0f, beamY - glowHalfH, w, beamY + glowHalfH);
        beamGlowPaint.setShader(new LinearGradient(
                0f, beamRect.top, 0f, beamRect.bottom,
                new int[] {
                        Color.TRANSPARENT,
                        withAlpha(primaryAccent, 68),
                        withAlpha(prismCyan, 130),
                        withAlpha(secondaryAccent, 68),
                        Color.TRANSPARENT
                },
                new float[] {0f, 0.3f, 0.5f, 0.7f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(beamRect, beamGlowPaint);

        float coreHalfH = dp(1.5f);
        beamCorePaint.setShader(new LinearGradient(
                0f, beamY, w, beamY,
                new int[] {
                        Color.argb(40, 255, 255, 255),
                        withAlpha(prismCyan, 235),
                        Color.argb(255, 255, 255, 255),
                        withAlpha(secondaryAccent, 235),
                        Color.argb(40, 255, 255, 255)
                },
                new float[] {0f, 0.25f, 0.5f, 0.75f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(
                dp(10f), beamY - coreHalfH, w - dp(10f), beamY + coreHalfH,
                coreHalfH, coreHalfH, beamCorePaint
        );

        // 5. Twinkling anime 4-point sparkles amplified near the scan beam
        for (float[] seed : SPARKLE_SEEDS) {
            float sx = w * seed[0];
            float sy = h * seed[1];
            float pulse = 0.5f + 0.5f * (float) Math.sin((phase + seed[3]) * Math.PI * 2.0);
            float distRatio = Math.max(0f, 1f - Math.abs(sy - beamY) / (h * 0.28f));
            float strength = Math.min(1f, 0.28f + pulse * 0.42f + distRatio * 0.55f);
            float size = dp(5.5f) * seed[2] * (0.7f + 0.5f * strength);
            drawSparkle(canvas, sx, sy, size, Color.argb(Math.round(strength * 235), 255, 255, 255));
        }

        // 6. Rotating iridescent bevelled glass rim highlight
        float inset = dp(1.5f);
        RectF rimRect = new RectF(inset, inset, w - inset, h - inset);
        LinearGradient rimGradient = new LinearGradient(
                0f, 0f, w, h,
                new int[] {
                        Color.argb(175, 255, 255, 255),
                        withAlpha(prismCyan, 165),
                        withAlpha(secondaryAccent, 150),
                        Color.argb(110, 255, 255, 255)
                },
                null,
                Shader.TileMode.CLAMP
        );
        shaderMatrix.reset();
        shaderMatrix.setRotate(phase * 360f, w * 0.5f, h * 0.5f);
        rimGradient.setLocalMatrix(shaderMatrix);
        rimPaint.setShader(rimGradient);
        canvas.drawRoundRect(rimRect, dp(24f), dp(24f), rimPaint);
    }

    private void drawOrb(Canvas canvas, float cx, float cy, float radius, int centerColor) {
        if (radius <= 1f) {
            return;
        }
        orbPaint.setShader(new RadialGradient(
                cx, cy, radius,
                new int[] {centerColor, Color.TRANSPARENT},
                new float[] {0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, radius, orbPaint);
    }

    private void drawSparkle(Canvas canvas, float cx, float cy, float radius, int color) {
        float inner = radius * 0.24f;
        sparklePath.reset();
        sparklePath.moveTo(cx, cy - radius);
        sparklePath.lineTo(cx + inner, cy - inner);
        sparklePath.lineTo(cx + radius, cy);
        sparklePath.lineTo(cx + inner, cy + inner);
        sparklePath.lineTo(cx, cy + radius);
        sparklePath.lineTo(cx - inner, cy + inner);
        sparklePath.lineTo(cx - radius, cy);
        sparklePath.lineTo(cx - inner, cy - inner);
        sparklePath.close();
        sparklePaint.setColor(color);
        canvas.drawPath(sparklePath, sparklePaint);
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
