package com.example.livecamera;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight frosted-glass directional bearing compass dial matching DESIGN.md.
 * Renders a circular glass bezel, subtle cardinal tick marks, a smoothly damped
 * center directional arrow that glows mint when aligned with the target bearing,
 * and an optional warm amber sun indicator orbiting on the outer ring.
 *
 * Designed for 120Hz HUD rendering with zero allocations in {@link #onDraw(Canvas)}.
 */
public class PilgrimBearingDialView extends View {

    private static final int DEFAULT_PRIMARY_COLOR = 0xFF5B6CFF;
    private static final int DEFAULT_ALIGNED_COLOR = 0xFF10B981;
    private static final int DEFAULT_ALIGNED_SOFT_COLOR = 0xFF6EE7B7;
    private static final int DEFAULT_SURFACE_COLOR = 0xCC0E1324;
    private static final int DEFAULT_STROKE_COLOR = 0x66DCE3FA;
    private static final int COLOR_SUN_AMBER = 0xFFF59E0B;
    private static final int COLOR_SUN_HALO = 0x59F59E0B;
    private static final int COLOR_SUN_HIGHLIGHT = 0xFFFEF3C7;
    private static final int COLOR_INNER_GLASS_SHEEN = 0x2AFFFFFF;
    private static final int COLOR_PIVOT_WHITE = 0xDCFFFFFF;

    private static final float DAMPING_RATE_PER_SECOND = 15.0f;
    private static final float ANGLE_SETTLE_EPSILON = 0.25f;
    private static final float GLOW_SETTLE_EPSILON = 0.01f;
    private static final float DEFAULT_SIZE_DP = 40f;

    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerGlassHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bezelStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint alignedGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardinalTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indexTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPivotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sunHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path arrowPath = new Path();

    private float density = 1f;
    private float centerX = 0f;
    private float centerY = 0f;
    private float dialRadius = 0f;
    private float sunCoreRadius = 0f;
    private float sunHaloRadius = 0f;
    private float sunHighlightRadius = 0f;
    private float pivotRadius = 0f;

    @ColorInt
    private int primaryColor = DEFAULT_PRIMARY_COLOR;
    @ColorInt
    private int alignedColor = DEFAULT_ALIGNED_COLOR;
    @ColorInt
    private int surfaceColor = DEFAULT_SURFACE_COLOR;
    @ColorInt
    private int strokeColor = DEFAULT_STROKE_COLOR;

    private float displayedTurnDegrees = 0f;
    private float targetTurnDegrees = 0f;
    private boolean targetAligned = false;
    private float alignedGlowProgress = 0f;

    private float displayedSunRelativeDegrees = 0f;
    private float targetSunRelativeDegrees = 0f;
    private boolean sunVisible = false;
    private boolean hasSunAngle = false;

    private boolean animationScheduled = false;
    private long lastFrameUptimeMs = 0L;

    private final Runnable animationFrameRunnable = new Runnable() {
        @Override
        public void run() {
            animationScheduled = false;
            stepAnimation();
        }
    };

    public PilgrimBearingDialView(@NonNull Context context) {
        super(context);
        init();
    }

    public PilgrimBearingDialView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PilgrimBearingDialView(
            @NonNull Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr
    ) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        if (getResources() != null && getResources().getDisplayMetrics() != null) {
            density = Math.max(1f, getResources().getDisplayMetrics().density);
        }

        surfacePaint.setStyle(Paint.Style.FILL);

        innerGlassHighlightPaint.setStyle(Paint.Style.STROKE);
        innerGlassHighlightPaint.setStrokeWidth(Math.max(1f, 0.9f * density));
        innerGlassHighlightPaint.setColor(COLOR_INNER_GLASS_SHEEN);

        bezelStrokePaint.setStyle(Paint.Style.STROKE);
        bezelStrokePaint.setStrokeWidth(Math.max(1f, 1.15f * density));

        alignedGlowPaint.setStyle(Paint.Style.STROKE);
        alignedGlowPaint.setStrokeWidth(Math.max(2.5f, 3.4f * density));

        cardinalTickPaint.setStyle(Paint.Style.STROKE);
        cardinalTickPaint.setStrokeCap(Paint.Cap.ROUND);
        cardinalTickPaint.setStrokeWidth(Math.max(1f, 1.1f * density));

        indexTickPaint.setStyle(Paint.Style.STROKE);
        indexTickPaint.setStrokeCap(Paint.Cap.ROUND);
        indexTickPaint.setStrokeWidth(Math.max(1.4f, 1.7f * density));

        arrowGlowPaint.setStyle(Paint.Style.STROKE);
        arrowGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        arrowGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowGlowPaint.setStrokeWidth(Math.max(2.2f, 2.8f * density));

        arrowFillPaint.setStyle(Paint.Style.FILL);

        centerPivotPaint.setStyle(Paint.Style.FILL);
        centerPivotPaint.setColor(COLOR_PIVOT_WHITE);

        sunHaloPaint.setStyle(Paint.Style.FILL);
        sunHaloPaint.setColor(COLOR_SUN_HALO);

        sunCorePaint.setStyle(Paint.Style.FILL);
        sunCorePaint.setColor(COLOR_SUN_AMBER);

        sunHighlightPaint.setStyle(Paint.Style.FILL);
        sunHighlightPaint.setColor(COLOR_SUN_HIGHLIGHT);

        applyStaticColors();
    }

    /**
     * Updates the target relative turn angle (degrees in {@code (-180, 180]}) and alignment state.
     * Smoothly damps arrow rotation along the shortest angular arc when attached and animators are enabled.
     */
    public void setTargetState(float relativeTurnDegrees, boolean aligned) {
        float sanitized = sanitizeSignedAngle(relativeTurnDegrees);
        targetTurnDegrees = sanitized;
        targetAligned = aligned;

        if (!shouldAnimate()) {
            displayedTurnDegrees = sanitized;
            alignedGlowProgress = aligned ? 1f : 0f;
            cancelScheduledFrame();
            invalidate();
            return;
        }

        scheduleNextFrameIfNeeded();
        invalidate();
    }

    /**
     * Positions the optional warm amber sun dot on the outer bezel ring relative to device heading.
     */
    public void setSunRelativeAngle(float sunRelativeDegrees, boolean visible) {
        float sanitized = sanitizeSignedAngle(sunRelativeDegrees);
        targetSunRelativeDegrees = sanitized;
        boolean wasVisible = sunVisible;
        sunVisible = visible;

        if (!visible || !hasSunAngle || !wasVisible || !shouldAnimate()) {
            displayedSunRelativeDegrees = sanitized;
            hasSunAngle = visible;
            invalidate();
            return;
        }

        hasSunAngle = true;
        scheduleNextFrameIfNeeded();
        invalidate();
    }

    /**
     * Applies theme colors for light, dark, and multi-accent palettes.
     */
    public void setThemeColors(
            @ColorInt int primaryColor,
            @ColorInt int alignedColor,
            @ColorInt int surfaceColor,
            @ColorInt int strokeColor
    ) {
        this.primaryColor = primaryColor;
        this.alignedColor = alignedColor;
        this.surfaceColor = surfaceColor;
        this.strokeColor = strokeColor;
        applyStaticColors();
        invalidate();
    }

    /**
     * Returns the current displayed arrow rotation angle in degrees {@code (-180f, 180f]}.
     */
    public float getDisplayedTurnDegrees() {
        return displayedTurnDegrees;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int defaultPx = Math.round(DEFAULT_SIZE_DP * density);
        int width = resolveSize(defaultPx, widthMeasureSpec);
        int height = resolveSize(defaultPx, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildGeometry(w, h);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelScheduledFrame();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (dialRadius <= 0f) {
            return;
        }

        int alignedSoftColor = alignedColor == DEFAULT_ALIGNED_COLOR
                ? DEFAULT_ALIGNED_SOFT_COLOR
                : blendColors(alignedColor, 0xFFFFFFFF, 0.42f);
        int activeArrowColor = blendColors(primaryColor, alignedColor, alignedGlowProgress);
        int activeStrokeColor = blendColors(
                strokeColor,
                withAlpha(alignedSoftColor, 220),
                alignedGlowProgress
        );

        // Soft mint halo around the circular bezel when aligned with target bearing.
        if (alignedGlowProgress > 0.01f) {
            int haloAlpha = Math.round(105f * alignedGlowProgress);
            alignedGlowPaint.setColor(withAlpha(alignedColor, haloAlpha));
            canvas.drawCircle(centerX, centerY, dialRadius + 0.8f * density, alignedGlowPaint);
        }

        // Frosted glass circular bezel fill + subtle inner rim sheen + crisp border.
        canvas.drawCircle(centerX, centerY, dialRadius, surfacePaint);
        if (dialRadius > 2f * density) {
            canvas.drawCircle(centerX, centerY, dialRadius - 1.1f * density, innerGlassHighlightPaint);
        }
        bezelStrokePaint.setColor(activeStrokeColor);
        canvas.drawCircle(centerX, centerY, dialRadius, bezelStrokePaint);

        // Subtle cardinal tick marks (12-o'clock forward index accented).
        float tickOuter = dialRadius - 1.4f * density;
        float tickInner = Math.max(dialRadius * 0.68f, tickOuter - 2.2f * density);
        float indexInner = Math.max(dialRadius * 0.62f, tickOuter - 3.0f * density);

        indexTickPaint.setColor(blendColors(
                withAlpha(primaryColor, 220),
                alignedSoftColor,
                alignedGlowProgress
        ));
        canvas.drawLine(centerX, centerY - tickOuter, centerX, centerY - indexInner, indexTickPaint);
        canvas.drawLine(centerX + tickInner, centerY, centerX + tickOuter, centerY, cardinalTickPaint);
        canvas.drawLine(centerX, centerY + tickInner, centerX, centerY + tickOuter, cardinalTickPaint);
        canvas.drawLine(centerX - tickOuter, centerY, centerX - tickInner, centerY, cardinalTickPaint);

        // Crisp center directional arrow rotated by displayedTurnDegrees.
        int arrowGlowAlpha = Math.round(64f + 56f * alignedGlowProgress);
        arrowGlowPaint.setColor(withAlpha(
                alignedGlowProgress > 0.5f ? alignedSoftColor : activeArrowColor,
                arrowGlowAlpha
        ));
        arrowFillPaint.setColor(activeArrowColor);

        canvas.save();
        canvas.rotate(displayedTurnDegrees, centerX, centerY);
        canvas.drawPath(arrowPath, arrowGlowPaint);
        canvas.drawPath(arrowPath, arrowFillPaint);
        canvas.restore();

        canvas.drawCircle(centerX, centerY, pivotRadius, centerPivotPaint);

        // Optional warm amber sun dot orbiting along the outer dial bezel.
        if (sunVisible) {
            double sunRad = Math.toRadians(displayedSunRelativeDegrees);
            float sunX = centerX + (float) (dialRadius * Math.sin(sunRad));
            float sunY = centerY - (float) (dialRadius * Math.cos(sunRad));
            canvas.drawCircle(sunX, sunY, sunHaloRadius, sunHaloPaint);
            canvas.drawCircle(sunX, sunY, sunCoreRadius, sunCorePaint);
            canvas.drawCircle(sunX, sunY, sunHighlightRadius, sunHighlightPaint);
        }
    }

    private void rebuildGeometry(int width, int height) {
        if (width <= 0 || height <= 0) {
            dialRadius = 0f;
            arrowPath.reset();
            return;
        }
        centerX = width * 0.5f;
        centerY = height * 0.5f;

        float minDim = Math.min(width, height);
        float outerPad = Math.max(3.8f * density, minDim * 0.135f);
        dialRadius = Math.max(1f, (minDim * 0.5f) - outerPad);

        sunCoreRadius = Math.max(2.0f * density, dialRadius * 0.165f);
        sunHaloRadius = Math.min(outerPad * 0.94f, sunCoreRadius * 1.85f);
        sunHighlightRadius = Math.max(0.8f * density, sunCoreRadius * 0.38f);
        pivotRadius = Math.max(1.2f * density, dialRadius * 0.105f);

        float arrowLength = dialRadius * 0.56f;
        float wingHalfWidth = arrowLength * 0.62f;
        float wingTailY = arrowLength * 0.66f;
        float notchY = arrowLength * 0.28f;

        arrowPath.reset();
        arrowPath.moveTo(centerX, centerY - arrowLength);
        arrowPath.lineTo(centerX + wingHalfWidth, centerY + wingTailY);
        arrowPath.lineTo(centerX, centerY + notchY);
        arrowPath.lineTo(centerX - wingHalfWidth, centerY + wingTailY);
        arrowPath.close();
    }

    private void applyStaticColors() {
        surfacePaint.setColor(surfaceColor);
        bezelStrokePaint.setColor(strokeColor);
        int strokeAlpha = (strokeColor >>> 24) & 0xFF;
        cardinalTickPaint.setColor(withAlpha(strokeColor, Math.max(115, strokeAlpha)));
    }

    private void stepAnimation() {
        if (!shouldAnimate()) {
            displayedTurnDegrees = targetTurnDegrees;
            displayedSunRelativeDegrees = targetSunRelativeDegrees;
            alignedGlowProgress = targetAligned ? 1f : 0f;
            lastFrameUptimeMs = 0L;
            invalidate();
            return;
        }

        long now = SystemClock.uptimeMillis();
        float dtSec;
        if (lastFrameUptimeMs == 0L || now <= lastFrameUptimeMs) {
            dtSec = 1f / 60f;
        } else {
            dtSec = Math.min(0.05f, (now - lastFrameUptimeMs) / 1000f);
        }
        lastFrameUptimeMs = now;

        float factor = 1f - (float) Math.exp(-DAMPING_RATE_PER_SECOND * dtSec);
        boolean needsMoreFrames = false;

        float turnDelta = shortestSignedDelta(displayedTurnDegrees, targetTurnDegrees);
        if (Math.abs(turnDelta) <= ANGLE_SETTLE_EPSILON) {
            displayedTurnDegrees = targetTurnDegrees;
        } else {
            displayedTurnDegrees = sanitizeSignedAngle(displayedTurnDegrees + turnDelta * factor);
            needsMoreFrames = true;
        }

        if (sunVisible) {
            float sunDelta = shortestSignedDelta(displayedSunRelativeDegrees, targetSunRelativeDegrees);
            if (Math.abs(sunDelta) <= ANGLE_SETTLE_EPSILON) {
                displayedSunRelativeDegrees = targetSunRelativeDegrees;
            } else {
                displayedSunRelativeDegrees = sanitizeSignedAngle(
                        displayedSunRelativeDegrees + sunDelta * factor
                );
                needsMoreFrames = true;
            }
        }

        float targetGlow = targetAligned ? 1f : 0f;
        float glowDelta = targetGlow - alignedGlowProgress;
        if (Math.abs(glowDelta) <= GLOW_SETTLE_EPSILON) {
            alignedGlowProgress = targetGlow;
        } else {
            alignedGlowProgress += glowDelta * factor;
            needsMoreFrames = true;
        }

        invalidate();
        if (needsMoreFrames) {
            scheduleNextFrameIfNeeded();
        } else {
            lastFrameUptimeMs = 0L;
        }
    }

    private void scheduleNextFrameIfNeeded() {
        if (animationScheduled) {
            return;
        }
        animationScheduled = true;
        postOnAnimation(animationFrameRunnable);
    }

    private void cancelScheduledFrame() {
        if (animationScheduled) {
            removeCallbacks(animationFrameRunnable);
            animationScheduled = false;
        }
        lastFrameUptimeMs = 0L;
    }

    private boolean shouldAnimate() {
        if (!isAttachedToWindow()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return ValueAnimator.areAnimatorsEnabled();
        }
        return true;
    }

    private static float sanitizeSignedAngle(float degrees) {
        if (Float.isNaN(degrees) || Float.isInfinite(degrees)) {
            return 0f;
        }
        float wrapped = degrees % 360f;
        if (wrapped <= -180f) {
            wrapped += 360f;
        } else if (wrapped > 180f) {
            wrapped -= 360f;
        }
        if (wrapped == -180f) {
            return 180f;
        }
        if (Math.abs(wrapped) < 1e-5f) {
            return 0f;
        }
        return wrapped;
    }

    private static float shortestSignedDelta(float fromDegrees, float toDegrees) {
        return sanitizeSignedAngle(toDegrees - fromDegrees);
    }

    @ColorInt
    private static int withAlpha(@ColorInt int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (clamped << 24) | (color & 0x00FFFFFF);
    }

    @ColorInt
    private static int blendColors(@ColorInt int startColor, @ColorInt int endColor, float fraction) {
        float clamped = Math.max(0f, Math.min(1f, fraction));
        float inv = 1f - clamped;
        int a = Math.round(((startColor >>> 24) & 0xFF) * inv + ((endColor >>> 24) & 0xFF) * clamped);
        int r = Math.round(((startColor >>> 16) & 0xFF) * inv + ((endColor >>> 16) & 0xFF) * clamped);
        int g = Math.round(((startColor >>> 8) & 0xFF) * inv + ((endColor >>> 8) & 0xFF) * clamped);
        int b = Math.round((startColor & 0xFF) * inv + (endColor & 0xFF) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
