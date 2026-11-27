package com.example.livecamera;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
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
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Luminous liquid-glass recognition overlay drawn over the camera/gallery preview while AI analysis runs.
 * Renders drifting iridescent caustic orbs, a diagonal glass specular sheen sweep, a prismatic scan beam,
 * twinkling 4-point anime sparkles, and a rotating bevelled glass rim highlight with zero per-frame allocations.
 */
public class GlassScanOverlayView extends View {

    private static final int[] VEIL_COLORS = new int[] {
            Color.argb(46, 18, 26, 56),
            Color.argb(30, 255, 255, 255),
            Color.argb(52, 22, 20, 52)
    };
    private static final float[] VEIL_STOPS = new float[] {0f, 0.5f, 1f};
    private static final float[] ORB_STOPS = new float[] {0f, 1f};
    private static final int[] SHEEN_COLORS = new int[] {
            Color.TRANSPARENT,
            Color.argb(34, 255, 255, 255),
            Color.argb(96, 255, 255, 255),
            Color.argb(46, 165, 243, 252),
            Color.TRANSPARENT
    };
    private static final float[] SHEEN_STOPS = new float[] {0f, 0.32f, 0.5f, 0.68f, 1f};
    private static final float[] BEAM_GLOW_STOPS = new float[] {0f, 0.3f, 0.5f, 0.7f, 1f};
    private static final float[] BEAM_CORE_STOPS = new float[] {0f, 0.25f, 0.5f, 0.75f, 1f};

    private static final float[][] SPARKLE_SEEDS = new float[][] {
            {0.16f, 0.24f, 1.00f, 0.00f},
            {0.82f, 0.20f, 0.85f, 0.18f},
            {0.34f, 0.52f, 1.15f, 0.35f},
            {0.71f, 0.48f, 0.90f, 0.52f},
            {0.22f, 0.74f, 0.80f, 0.67f},
            {0.62f, 0.70f, 1.05f, 0.81f},
            {0.86f, 0.66f, 0.75f, 0.93f}
    };

    private final Paint veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beamGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beamCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF boundsRect = new RectF();
    private final RectF beamRect = new RectF();
    private final RectF rimRect = new RectF();
    private final Path sparklePath = new Path();
    private final Matrix shaderMatrix = new Matrix();

    @Nullable
    private LinearGradient veilGradient;
    @Nullable
    private RadialGradient orb1Gradient;
    @Nullable
    private RadialGradient orb2Gradient;
    @Nullable
    private RadialGradient orb3Gradient;
    @Nullable
    private LinearGradient sheenGradient;
    @Nullable
    private LinearGradient beamGlowGradient;
    @Nullable
    private LinearGradient beamCoreGradient;
    @Nullable
    private LinearGradient rimGradient;

    private float orb1Radius;
    private float orb2Radius;
    private float orb3Radius;
    private int cachedWidth;
    private int cachedHeight;
    private boolean shaderDirty = true;

    private float beamMarginY;
    private float glowHalfH;
    private float coreHalfH;
    private float coreInsetX;
    private float sparkleBaseSize;
    private float rimInset;
    private float rimCornerRadius;

    @Nullable
    private ValueAnimator loopAnimator;
    @Nullable
    private ValueAnimator exitAnimator;
    private float phase;
    private float disperseProgress;
    private boolean running;
    private int primaryAccent = Color.parseColor("#5B6CFF");
    private int secondaryAccent = Color.parseColor("#FF6B9D");
    private final int prismCyan = Color.parseColor("#22D3EE");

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

        beamMarginY = dp(18f);
        glowHalfH = Math.max(1f, dp(26f));
        coreHalfH = dp(1.5f);
        coreInsetX = dp(10f);
        sparkleBaseSize = dp(5.5f);
        rimInset = dp(1.5f);
        rimCornerRadius = dp(24f);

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
        if (this.primaryAccent == primaryColor && this.secondaryAccent == secondaryColor) {
            return;
        }
        this.primaryAccent = primaryColor;
        this.secondaryAccent = secondaryColor;
        shaderDirty = true;
        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            rebuildShaders(w, h);
        }
        invalidate();
    }

    public void startGlassAnimation() {
        cancelExitAnimation();
        disperseProgress = 0f;
        resetDispersePaintAlphas();
        setScaleX(1f);
        setScaleY(1f);

        if (running) {
            setVisibility(VISIBLE);
            animate().cancel();
            setAlpha(1f);
            invalidate();
            return;
        }

        running = true;
        setVisibility(VISIBLE);
        animate().cancel();
        if (areAnimatorsEnabled()) {
            setAlpha(0f);
            animate().alpha(1f).setDuration(260L).start();
        } else {
            setAlpha(1f);
        }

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
        invalidate();
    }

    public void stopGlassAnimation() {
        running = false;
        cancelExitAnimation();
        if (loopAnimator != null) {
            loopAnimator.cancel();
            loopAnimator = null;
        }
        animate().cancel();
        disperseProgress = 0f;
        resetDispersePaintAlphas();
        setScaleX(1f);
        setScaleY(1f);
        setAlpha(0f);
        setVisibility(GONE);
    }

    public void stopGlassAnimationSmooth(@Nullable Runnable onFinished) {
        if (getVisibility() != VISIBLE || !isAttachedToWindow() || !areAnimatorsEnabled()) {
            stopGlassAnimation();
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }

        running = false;
        cancelExitAnimation();
        animate().cancel();

        final float startAlpha = getAlpha();
        final float startScaleX = getScaleX();
        final float startScaleY = getScaleY();
        final float targetScale = 1.035f;

        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(220L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            disperseProgress = t;
            setAlpha(startAlpha * (1f - t));
            setScaleX(startScaleX + (targetScale - startScaleX) * t);
            setScaleY(startScaleY + (targetScale - startScaleY) * t);
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (exitAnimator == animator) {
                    exitAnimator = null;
                }
                if (!cancelled) {
                    stopGlassAnimation();
                    if (onFinished != null) {
                        onFinished.run();
                    }
                }
            }
        });
        exitAnimator = animator;
        animator.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            rebuildShaders(w, h);
        } else {
            cachedWidth = 0;
            cachedHeight = 0;
            shaderDirty = true;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelExitAnimation();
        if (loopAnimator != null) {
            loopAnimator.cancel();
            loopAnimator = null;
        }
        animate().cancel();
        running = false;
        disperseProgress = 0f;
        resetDispersePaintAlphas();
        setScaleX(1f);
        setScaleY(1f);
    }

    private void cancelExitAnimation() {
        if (exitAnimator != null) {
            ValueAnimator pending = exitAnimator;
            exitAnimator = null;
            pending.cancel();
        }
    }

    private void resetDispersePaintAlphas() {
        sheenPaint.setAlpha(255);
        beamGlowPaint.setAlpha(255);
        beamCorePaint.setAlpha(255);
    }

    private void rebuildShaders(int w, int h) {
        cachedWidth = w;
        cachedHeight = h;
        shaderDirty = false;

        boundsRect.set(0f, 0f, w, h);
        rimRect.set(rimInset, rimInset, w - rimInset, h - rimInset);

        veilGradient = new LinearGradient(
                0f, 0f, w, h,
                VEIL_COLORS,
                VEIL_STOPS,
                Shader.TileMode.CLAMP
        );
        veilPaint.setShader(veilGradient);

        float maxDim = Math.max(w, h);
        orb1Radius = maxDim * 0.42f;
        orb2Radius = maxDim * 0.38f;
        orb3Radius = maxDim * 0.32f;

        orb1Gradient = orb1Radius > 1f ? new RadialGradient(
                0f, 0f, orb1Radius,
                new int[] {withAlpha(primaryAccent, 72), Color.TRANSPARENT},
                ORB_STOPS,
                Shader.TileMode.CLAMP
        ) : null;

        orb2Gradient = orb2Radius > 1f ? new RadialGradient(
                0f, 0f, orb2Radius,
                new int[] {withAlpha(secondaryAccent, 64), Color.TRANSPARENT},
                ORB_STOPS,
                Shader.TileMode.CLAMP
        ) : null;

        orb3Gradient = orb3Radius > 1f ? new RadialGradient(
                0f, 0f, orb3Radius,
                new int[] {withAlpha(prismCyan, 58), Color.TRANSPARENT},
                ORB_STOPS,
                Shader.TileMode.CLAMP
        ) : null;

        float sheenWidth = Math.max(1f, w * 0.42f);
        sheenGradient = new LinearGradient(
                -sheenWidth, 0f,
                sheenWidth, 0f,
                SHEEN_COLORS,
                SHEEN_STOPS,
                Shader.TileMode.CLAMP
        );
        sheenPaint.setShader(sheenGradient);

        beamGlowGradient = new LinearGradient(
                0f, -glowHalfH, 0f, glowHalfH,
                new int[] {
                        Color.TRANSPARENT,
                        withAlpha(primaryAccent, 68),
                        withAlpha(prismCyan, 130),
                        withAlpha(secondaryAccent, 68),
                        Color.TRANSPARENT
                },
                BEAM_GLOW_STOPS,
                Shader.TileMode.CLAMP
        );
        beamGlowPaint.setShader(beamGlowGradient);

        beamCoreGradient = new LinearGradient(
                0f, 0f, w, 0f,
                new int[] {
                        Color.argb(40, 255, 255, 255),
                        withAlpha(prismCyan, 235),
                        Color.argb(255, 255, 255, 255),
                        withAlpha(secondaryAccent, 235),
                        Color.argb(40, 255, 255, 255)
                },
                BEAM_CORE_STOPS,
                Shader.TileMode.CLAMP
        );
        beamCorePaint.setShader(beamCoreGradient);

        rimGradient = new LinearGradient(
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
        rimPaint.setShader(rimGradient);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (shaderDirty || w != cachedWidth || h != cachedHeight) {
            rebuildShaders(w, h);
        }

        double rad = phase * Math.PI * 2.0;

        if (disperseProgress > 0f) {
            int sheenAlpha = Math.round(255f * (1f - 0.55f * disperseProgress));
            int beamAlpha = Math.round(255f * (1f - 0.65f * disperseProgress));
            sheenPaint.setAlpha(sheenAlpha);
            beamGlowPaint.setAlpha(beamAlpha);
            beamCorePaint.setAlpha(beamAlpha);
        } else {
            resetDispersePaintAlphas();
        }

        // 1. Subtle frosted glass veil
        if (veilGradient != null) {
            canvas.drawRect(boundsRect, veilPaint);
        }

        // 2. Drifting iridescent liquid-glass caustic orbs
        float orb1X = w * (0.28f + 0.16f * (float) Math.cos(rad));
        float orb1Y = h * (0.30f + 0.12f * (float) Math.sin(rad));
        drawOrb(canvas, orb1Gradient, orb1X, orb1Y, orb1Radius);

        float orb2X = w * (0.74f + 0.14f * (float) Math.sin(rad + 1.1));
        float orb2Y = h * (0.64f + 0.14f * (float) Math.cos(rad + 0.6));
        drawOrb(canvas, orb2Gradient, orb2X, orb2Y, orb2Radius);

        float orb3X = w * (0.52f + 0.18f * (float) Math.cos(rad + 2.4));
        float orb3Y = h * (0.45f + 0.16f * (float) Math.sin(rad + 2.0));
        drawOrb(canvas, orb3Gradient, orb3X, orb3Y, orb3Radius);

        // 3. Diagonal polished-glass specular sheen sweep
        if (sheenGradient != null) {
            float sweepProgress = (phase * 1.35f) % 1.35f;
            float sweepCenterX = -w * 0.45f + (w * 1.9f) * (sweepProgress / 1.35f);
            canvas.save();
            canvas.rotate(-24f, w * 0.5f, h * 0.5f);
            shaderMatrix.setTranslate(sweepCenterX, 0f);
            sheenGradient.setLocalMatrix(shaderMatrix);
            canvas.drawRect(-w * 0.5f, -h * 0.5f, w * 1.5f, h * 1.5f, sheenPaint);
            canvas.restore();
        }

        // 4. Prismatic horizontal scanning glass beam (smooth cosine up-down travel)
        float scanNorm = 0.5f - 0.5f * (float) Math.cos(rad);
        float beamY = beamMarginY + scanNorm * Math.max(1f, h - beamMarginY * 2f);
        beamRect.set(0f, beamY - glowHalfH, w, beamY + glowHalfH);
        if (beamGlowGradient != null) {
            shaderMatrix.setTranslate(0f, beamY);
            beamGlowGradient.setLocalMatrix(shaderMatrix);
            canvas.drawRect(beamRect, beamGlowPaint);
        }

        if (beamCoreGradient != null) {
            canvas.drawRoundRect(
                    coreInsetX, beamY - coreHalfH, w - coreInsetX, beamY + coreHalfH,
                    coreHalfH, coreHalfH, beamCorePaint
            );
        }

        // 5. Twinkling anime 4-point sparkles amplified near the scan beam
        float sparkleAlphaScale = 1f - 0.35f * disperseProgress;
        for (int i = 0; i < SPARKLE_SEEDS.length; i++) {
            float[] seed = SPARKLE_SEEDS[i];
            float sx = w * seed[0];
            float sy = h * seed[1];
            float pulse = 0.5f + 0.5f * (float) Math.sin((phase + seed[3]) * Math.PI * 2.0);
            float distRatio = Math.max(0f, 1f - Math.abs(sy - beamY) / (h * 0.28f));
            float strength = Math.min(1f, 0.28f + pulse * 0.42f + distRatio * 0.55f);
            float size = sparkleBaseSize * seed[2] * (0.7f + 0.5f * strength);
            drawSparkle(
                    canvas,
                    sx,
                    sy,
                    size,
                    Color.argb(Math.round(strength * 235f * sparkleAlphaScale), 255, 255, 255)
            );
        }

        // 6. Rotating iridescent bevelled glass rim highlight
        if (rimGradient != null) {
            shaderMatrix.setRotate(phase * 360f, w * 0.5f, h * 0.5f);
            rimGradient.setLocalMatrix(shaderMatrix);
            canvas.drawRoundRect(rimRect, rimCornerRadius, rimCornerRadius, rimPaint);
        }
    }

    private void drawOrb(
            @NonNull Canvas canvas,
            @Nullable RadialGradient gradient,
            float cx,
            float cy,
            float radius
    ) {
        if (gradient == null || radius <= 1f) {
            return;
        }
        shaderMatrix.setTranslate(cx, cy);
        gradient.setLocalMatrix(shaderMatrix);
        orbPaint.setShader(gradient);
        canvas.drawCircle(cx, cy, radius, orbPaint);
    }

    private void drawSparkle(@NonNull Canvas canvas, float cx, float cy, float radius, int color) {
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

    private static boolean areAnimatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
