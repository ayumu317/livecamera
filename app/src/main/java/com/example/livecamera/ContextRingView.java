package com.example.livecamera;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Codex-inspired minimalist circular ring gauge for live context window occupancy.
 * Draws a subtle full-circle track and a smooth clockwise sweep arc starting at 12 o'clock.
 */
public final class ContextRingView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();

    private float animatedFraction = 0f;
    private float targetFraction = 0f;
    private boolean hasUsage = false;
    private int trackColor = Color.parseColor("#26000000");
    private int progressColor = Color.parseColor("#64748B");
    @Nullable private ValueAnimator animator;

    public ContextRingView(Context context) {
        super(context);
        init();
    }

    public ContextRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ContextRingView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        float strokePx = dp(2.4f);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokePx);
        trackPaint.setColor(trackColor);

        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(strokePx);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(progressColor);
    }

    public void setRingColors(int trackColor, int progressColor) {
        this.trackColor = trackColor;
        this.progressColor = progressColor;
        trackPaint.setColor(trackColor);
        progressPaint.setColor(progressColor);
        invalidate();
    }

    public void setProgressFraction(float fraction, boolean hasNonZeroTokens) {
        float clamped = Math.max(0f, Math.min(1f, fraction));
        this.hasUsage = hasNonZeroTokens;
        if (Math.abs(clamped - targetFraction) < 0.002f) {
            invalidate();
            return;
        }
        targetFraction = clamped;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!ValueAnimator.areAnimatorsEnabled() || !isAttachedToWindow()) {
            animatedFraction = clamped;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(animatedFraction, clamped);
        animator.setDuration(260L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            animatedFraction = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float stroke = progressPaint.getStrokeWidth();
        float pad = stroke * 0.65f + dp(0.6f);
        float size = Math.min(w, h) - pad * 2f;
        if (size <= 0f) return;

        float left = (w - size) * 0.5f;
        float top = (h - size) * 0.5f;
        arcBounds.set(left, top, left + size, top + size);

        canvas.drawOval(arcBounds, trackPaint);

        float sweep = animatedFraction * 360f;
        if (hasUsage && sweep < 14f) {
            sweep = 14f;
        }
        if (sweep > 0.5f) {
            canvas.drawArc(arcBounds, -90f, Math.min(360f, sweep), false, progressPaint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
