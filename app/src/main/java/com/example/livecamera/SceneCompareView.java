package com.example.livecamera;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.Keyframe;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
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
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Interactive 120Hz pilgrimage comparison stage supporting:
 * 1) Curtain split (Before / After swipeable frosted glass divider)
 * 2) Onion-skin overlay (adjustable anime reference alpha over real shot)
 */
public class SceneCompareView extends View {

    public static final int MODE_CURTAIN = 0;
    public static final int MODE_OVERLAY = 1;
    public static final int MODE_DIAGONAL = 2;

    public static final float DIAGONAL_TILT_RATIO = 0.20f;

    public static final float MIN_REAL_SCALE = 0.85f;
    public static final float MAX_REAL_SCALE = 2.2f;
    public static final float DEFAULT_REAL_SCALE = 1.0f;
    private static final float BASE_OFFSET_FRACTION_LIMIT = 0.35f;
    private static final float MAX_OFFSET_FRACTION_LIMIT = 0.85f;
    private static final float SCALE_EPSILON = 0.005f;
    private static final float OFFSET_EPSILON = 0.003f;

    private static final long INTRO_DEMO_DURATION_MS = 550L;
    private static final long MODE_CROSSFADE_DURATION_MS = 180L;
    private static final long HANDLE_PRESS_DOWN_MS = 140L;
    private static final long HANDLE_PRESS_UP_MS = 180L;
    private static final long RESET_ALIGN_DURATION_MS = 190L;
    private static final long PINCH_STAGGER_WINDOW_MS = 180L;

    private static final int ALPHA_HANDLE_FILL = 0xD9;
    private static final int ALPHA_HANDLE_STROKE_REST = 0xE6;
    private static final int ALPHA_LABEL_BG = 0xB3;
    private static final int ALPHA_LABEL_STROKE = 0x40;

    public interface OnProgressChangeListener {
        void onProgressChanged(float fraction);
    }

    public interface OnAlignmentChangedListener {
        void onAlignmentChanged(
                boolean hasCustomAlignment,
                float scale,
                float offsetXFraction,
                float offsetYFraction
        );
    }

    /**
     * Pure-Java alignment state for the user's real-shot layer (scale 0.85x-2.2x + normalized pan).
     */
    public static final class AlignmentState {
        private float scale = DEFAULT_REAL_SCALE;
        private float offsetXFraction = 0f;
        private float offsetYFraction = 0f;

        public float getScale() {
            return scale;
        }

        public float getOffsetXFraction() {
            return offsetXFraction;
        }

        public float getOffsetYFraction() {
            return offsetYFraction;
        }

        public boolean hasCustomAlignment() {
            return isCustomAlignment(scale, offsetXFraction, offsetYFraction);
        }

        public void set(float nextScale, float nextOffsetXFraction, float nextOffsetYFraction) {
            float clampedScale = clampScale(nextScale);
            this.scale = clampedScale;
            this.offsetXFraction = clampOffsetFraction(nextOffsetXFraction, clampedScale);
            this.offsetYFraction = clampOffsetFraction(nextOffsetYFraction, clampedScale);
        }

        public void reset() {
            this.scale = DEFAULT_REAL_SCALE;
            this.offsetXFraction = 0f;
            this.offsetYFraction = 0f;
        }
    }

    private Bitmap animeBitmap;
    private Bitmap realBitmap;
    private int compareMode = MODE_CURTAIN;
    private int previousCompareMode = MODE_CURTAIN;
    private float modeTransitionProgress = 1f;
    private float splitFraction = 0.5f;
    private float overlayAlpha = 0.5f;
    private boolean snappedCenter;
    private String referenceLabel;
    private OnProgressChangeListener progressListener;
    private OnAlignmentChangedListener alignmentChangedListener;

    // Logical fine-tuning alignment on the user's real photo layer
    private final AlignmentState alignmentState = new AlignmentState();

    // Rendered alignment (animates smoothly back to identity on resetAlignment())
    private float visualRealScale = DEFAULT_REAL_SCALE;
    private float visualOffsetXFraction = 0f;
    private float visualOffsetYFraction = 0f;

    private float dividerGlowHalf;
    private float handleRadiusRest;
    private float handleRadiusPressed;
    private float handleHaloBaseRadius;
    private float handleHaloExpand;
    private float handlePressProgress;

    private boolean isDraggingCurtain;
    private boolean isDraggingOverlay;
    private float overlayTouchStartX;
    private float overlayStartAlpha;
    private long lastSingleTouchDownMs;
    private float splitBeforeTouchDown = 0.5f;
    private float overlayAlphaBeforeTouchDown = 0.5f;

    // Two-finger pinch-zoom & pan tracking
    private boolean isPinchPanning;
    private boolean ignoreSingleTouchUntilUp;
    private float lastPinchFocusX;
    private float lastPinchFocusY;
    private float lastPinchSpan;
    private final float[] pinchGeometryScratch = new float[3];

    private int cachedOverlayBadgePercent = -1;
    private String cachedOverlayBadgeText = "叠图透明度 50%";

    @Nullable
    private ValueAnimator introDemoAnimator;
    @Nullable
    private ValueAnimator handlePressAnimator;
    @Nullable
    private ValueAnimator modeCrossfadeAnimator;
    @Nullable
    private ValueAnimator resetAlignmentAnimator;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint overlayBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dividerGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private LinearGradient dividerGlowShader;
    private RadialGradient handleHaloShader;
    private final Matrix dividerGlowMatrix = new Matrix();
    private final Matrix handleHaloMatrix = new Matrix();
    private final Matrix drawMatrix = new Matrix();
    private final Path diagonalClipPath = new Path();
    private final RectF labelRect = new RectF();
    private final RectF frameRect = new RectF();

    public SceneCompareView(Context context) {
        super(context);
        init();
    }

    public SceneCompareView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SceneCompareView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        referenceLabel = getResources().getString(R.string.scene_point_frame);

        dividerGlowHalf = dp(10f);
        dividerGlowShader = new LinearGradient(
                -dividerGlowHalf, 0f, dividerGlowHalf, 0f,
                new int[] {Color.TRANSPARENT, Color.parseColor("#8822D3EE"), Color.TRANSPARENT},
                new float[] {0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        );
        dividerGlowPaint.setShader(dividerGlowShader);

        dividerLinePaint.setColor(Color.WHITE);
        dividerLinePaint.setStrokeWidth(dp(2f));

        handleRadiusRest = dp(20f);
        handleRadiusPressed = dp(24f);
        handleHaloExpand = dp(12f);
        handleHaloBaseRadius = handleRadiusPressed + handleHaloExpand;
        handleHaloShader = new RadialGradient(
                0f, 0f, handleHaloBaseRadius,
                new int[] {
                        Color.parseColor("#5522D3EE"),
                        Color.parseColor("#4438BDF8"),
                        Color.TRANSPARENT
                },
                new float[] {0f, 0.58f, 1f},
                Shader.TileMode.CLAMP
        );
        handleHaloPaint.setShader(handleHaloShader);

        handleFillPaint.setColor(Color.parseColor("#D9161E3B"));
        handleFillPaint.setStyle(Paint.Style.FILL);

        handleStrokePaint.setColor(Color.parseColor("#E6A5F3FC"));
        handleStrokePaint.setStyle(Paint.Style.STROKE);
        handleStrokePaint.setStrokeWidth(dp(1.8f));

        arrowPaint.setColor(Color.WHITE);
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeWidth(dp(2f));
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setStrokeJoin(Paint.Join.ROUND);

        labelBgPaint.setColor(Color.parseColor("#B3131830"));
        labelBgPaint.setStyle(Paint.Style.FILL);

        labelStrokePaint.setColor(Color.parseColor("#40FFFFFF"));
        labelStrokePaint.setStyle(Paint.Style.STROKE);
        labelStrokePaint.setStrokeWidth(dp(0.8f));

        labelTextPaint.setColor(Color.WHITE);
        labelTextPaint.setTextSize(sp(11f));
        labelTextPaint.setFakeBoldText(true);
    }

    public void setBitmaps(@Nullable Bitmap anime, @Nullable Bitmap real) {
        this.animeBitmap = anime;
        this.realBitmap = real;
        if (anime == null || real == null) {
            cancelIntroDemo();
            cancelModeCrossfade(true);
        }
        invalidate();
    }

    void setReferenceLabel(String label) {
        referenceLabel = label;
        invalidate();
    }

    public void setCompareMode(int mode) {
        int targetMode = (mode == MODE_OVERLAY || mode == MODE_DIAGONAL) ? mode : MODE_CURTAIN;
        if (this.compareMode == targetMode) {
            return;
        }
        int fromMode = this.compareMode;
        this.compareMode = targetMode;

        cancelIntroDemo();
        if (isDraggingCurtain) {
            isDraggingCurtain = false;
            animateHandlePress(false);
        }
        isDraggingOverlay = false;

        cancelModeCrossfade(false);
        boolean canCrossfade = isAttachedToWindow()
                && isLaidOut()
                && animeBitmap != null
                && realBitmap != null
                && areAnimatorsEnabledCompat();
        if (!canCrossfade) {
            this.previousCompareMode = targetMode;
            this.modeTransitionProgress = 1f;
            invalidate();
            return;
        }

        this.previousCompareMode = fromMode;
        this.modeTransitionProgress = 0f;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(MODE_CROSSFADE_DURATION_MS);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            modeTransitionProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (modeCrossfadeAnimator == animation) {
                    modeCrossfadeAnimator = null;
                    previousCompareMode = compareMode;
                    modeTransitionProgress = 1f;
                    invalidate();
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (modeCrossfadeAnimator == animation) {
                    modeCrossfadeAnimator = null;
                }
            }
        });
        modeCrossfadeAnimator = animator;
        animator.start();
    }

    public int getCompareMode() {
        return compareMode;
    }

    public void setSplitFraction(float fraction) {
        cancelIntroDemo();
        this.splitFraction = Math.max(0.05f, Math.min(0.95f, fraction));
        invalidate();
    }

    public void setOverlayAlpha(float alpha) {
        this.overlayAlpha = clamp01(alpha);
        invalidate();
    }

    public float getActiveProgress() {
        return (compareMode == MODE_CURTAIN || compareMode == MODE_DIAGONAL)
                ? splitFraction
                : overlayAlpha;
    }

    /**
     * Pure-Java geometry helper returning {@code [topX, topY, bottomX, bottomY]} for the
     * cinematic diagonal split passing through {@code (left + width * splitFrac, centerY)}.
     */
    @NonNull
    public static float[] computeDiagonalLineEndpoints(
            float left,
            float top,
            float right,
            float bottom,
            float splitFrac
    ) {
        float w = Math.max(0f, right - left);
        float h = Math.max(0f, bottom - top);
        float clampedSplit = Math.max(0.05f, Math.min(0.95f, splitFrac));
        float cx = left + w * clampedSplit;
        float dx = h * DIAGONAL_TILT_RATIO;
        return new float[] { cx + dx, top, cx - dx, bottom };
    }

    public void setOnProgressChangeListener(@Nullable OnProgressChangeListener listener) {
        this.progressListener = listener;
    }

    public void setOnAlignmentChangedListener(@Nullable OnAlignmentChangedListener listener) {
        this.alignmentChangedListener = listener;
    }

    public float getSplitFraction() {
        return splitFraction;
    }

    public float getOverlayAlpha() {
        return overlayAlpha;
    }

    public float getRealScale() {
        return alignmentState.getScale();
    }

    public float getRealOffsetXFraction() {
        return alignmentState.getOffsetXFraction();
    }

    public float getRealOffsetYFraction() {
        return alignmentState.getOffsetYFraction();
    }

    public boolean hasCustomAlignment() {
        return alignmentState.hasCustomAlignment();
    }

    public void setRealAlignment(float scale, float offsetXFraction, float offsetYFraction) {
        cancelResetAlignmentAnimator();
        alignmentState.set(scale, offsetXFraction, offsetYFraction);
        this.visualRealScale = alignmentState.getScale();
        this.visualOffsetXFraction = alignmentState.getOffsetXFraction();
        this.visualOffsetYFraction = alignmentState.getOffsetYFraction();
        notifyAlignmentChanged();
        invalidate();
    }

    public void resetAlignment() {
        boolean hadCustom = hasCustomAlignment();
        float startScale = visualRealScale;
        float startX = visualOffsetXFraction;
        float startY = visualOffsetYFraction;
        cancelResetAlignmentAnimator();

        // Update logical alignment immediately so hasCustomAlignment() and export are deterministic
        alignmentState.reset();
        notifyAlignmentChanged();

        boolean shouldAnimate = hadCustom
                && isAttachedToWindow()
                && areAnimatorsEnabledCompat()
                && (Math.abs(startScale - DEFAULT_REAL_SCALE) > SCALE_EPSILON
                || Math.abs(startX) > OFFSET_EPSILON
                || Math.abs(startY) > OFFSET_EPSILON);
        if (!shouldAnimate) {
            visualRealScale = DEFAULT_REAL_SCALE;
            visualOffsetXFraction = 0f;
            visualOffsetYFraction = 0f;
            invalidate();
            return;
        }

        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(RESET_ALIGN_DURATION_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            visualRealScale = startScale + (DEFAULT_REAL_SCALE - startScale) * t;
            visualOffsetXFraction = startX * (1f - t);
            visualOffsetYFraction = startY * (1f - t);
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (resetAlignmentAnimator == animation) {
                    resetAlignmentAnimator = null;
                    visualRealScale = alignmentState.getScale();
                    visualOffsetXFraction = alignmentState.getOffsetXFraction();
                    visualOffsetYFraction = alignmentState.getOffsetYFraction();
                    invalidate();
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (resetAlignmentAnimator == animation) {
                    resetAlignmentAnimator = null;
                }
            }
        });
        resetAlignmentAnimator = animator;
        animator.start();
    }

    public static float clampScale(float scale) {
        if (Float.isNaN(scale) || Float.isInfinite(scale)) {
            return DEFAULT_REAL_SCALE;
        }
        return Math.max(MIN_REAL_SCALE, Math.min(MAX_REAL_SCALE, scale));
    }

    public static float maxOffsetFractionForScale(float scale) {
        float clampedScale = clampScale(scale);
        float extra = Math.max(0f, (clampedScale - 1f) * 0.5f);
        return Math.min(MAX_OFFSET_FRACTION_LIMIT, BASE_OFFSET_FRACTION_LIMIT + extra);
    }

    public static float clampOffsetFraction(float offsetFraction, float scale) {
        if (Float.isNaN(offsetFraction) || Float.isInfinite(offsetFraction)) {
            return 0f;
        }
        float limit = maxOffsetFractionForScale(scale);
        return Math.max(-limit, Math.min(limit, offsetFraction));
    }

    public static boolean isCustomAlignment(float scale, float offsetXFraction, float offsetYFraction) {
        return Math.abs(scale - DEFAULT_REAL_SCALE) > SCALE_EPSILON
                || Math.abs(offsetXFraction) > OFFSET_EPSILON
                || Math.abs(offsetYFraction) > OFFSET_EPSILON;
    }

    /**
     * Renders a high-resolution comparison bitmap using the current alignment, split, or overlay
     * state. When {@code sideBySide} is true, renders a two-panel "动画原片 × 实拍巡礼" bitmap.
     */
    @Nullable
    public Bitmap renderComparisonBitmap(int width, int height, boolean sideBySide) {
        if (width <= 0 || height <= 0 || animeBitmap == null || realBitmap == null) {
            return null;
        }
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.parseColor("#0F1426"));

        if (sideBySide) {
            float gap = Math.max(6f, Math.round(width * 0.01f));
            float panelW = (width - gap) * 0.5f;
            RectF leftRect = new RectF(0f, 0f, panelW, height);
            RectF rightRect = new RectF(panelW + gap, 0f, width, height);
            Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            drawAlignedCenterCrop(canvas, animeBitmap, leftRect, 1f, 0f, 0f, bmpPaint);
            drawAlignedCenterCrop(
                    canvas,
                    realBitmap,
                    rightRect,
                    alignmentState.getScale(),
                    alignmentState.getOffsetXFraction(),
                    alignmentState.getOffsetYFraction(),
                    bmpPaint
            );
            float badgeScale = Math.max(1f, width / 720f);
            drawStandaloneCornerBadge(canvas, "动画原片", leftRect.left + 16f * badgeScale,
                    leftRect.top + 16f * badgeScale, false, badgeScale);
            drawStandaloneCornerBadge(canvas, "实拍巡礼", rightRect.right - 16f * badgeScale,
                    rightRect.top + 16f * badgeScale, true, badgeScale);
        } else {
            RectF target = new RectF(0f, 0f, width, height);
            renderCompositeToRect(
                    canvas,
                    target,
                    animeBitmap,
                    realBitmap,
                    compareMode,
                    splitFraction,
                    overlayAlpha,
                    alignmentState.getScale(),
                    alignmentState.getOffsetXFraction(),
                    alignmentState.getOffsetYFraction(),
                    true,
                    "动画原片",
                    "实拍巡礼"
            );
        }
        return out;
    }

    public static void renderCompositeToRect(
            @NonNull Canvas canvas,
            @NonNull RectF targetRect,
            @NonNull Bitmap anime,
            @NonNull Bitmap real,
            int mode,
            float splitFrac,
            float overlayAlphaVal,
            float scaleMultiplier,
            float offsetXFrac,
            float offsetYFrac,
            boolean drawBadges,
            @Nullable String animeBadgeText,
            @Nullable String realBadgeText
    ) {
        if (targetRect.width() <= 0f || targetRect.height() <= 0f) {
            return;
        }
        Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        drawAlignedCenterCrop(canvas, real, targetRect, scaleMultiplier, offsetXFrac, offsetYFrac, basePaint);

        float badgeScale = Math.max(0.85f, targetRect.width() / 720f);
        float margin = 16f * badgeScale;

        if (mode == MODE_OVERLAY) {
            Paint overPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            overPaint.setAlpha(scaleAlpha(255, clamp01(overlayAlphaVal)));
            drawAlignedCenterCrop(canvas, anime, targetRect, 1f, 0f, 0f, overPaint);
            if (drawBadges) {
                int pct = Math.round(clamp01(overlayAlphaVal) * 100f);
                drawStandaloneCornerBadge(
                        canvas,
                        "原片叠图 " + pct + "%",
                        targetRect.left + margin,
                        targetRect.top + margin,
                        false,
                        badgeScale
                );
            }
            return;
        }

        if (mode == MODE_DIAGONAL) {
            float clampedSplit = Math.max(0.05f, Math.min(0.95f, splitFrac));
            float[] pts = computeDiagonalLineEndpoints(
                    targetRect.left, targetRect.top, targetRect.right, targetRect.bottom, clampedSplit);
            Path diagClip = new Path();
            diagClip.moveTo(targetRect.left, targetRect.top);
            diagClip.lineTo(pts[0], pts[1]);
            diagClip.lineTo(pts[2], pts[3]);
            diagClip.lineTo(targetRect.left, targetRect.bottom);
            diagClip.close();

            canvas.save();
            canvas.clipPath(diagClip);
            drawAlignedCenterCrop(canvas, anime, targetRect, 1f, 0f, 0f, basePaint);
            canvas.restore();

            float glowHalf = Math.max(8f, targetRect.width() * 0.012f);
            float cx = (pts[0] + pts[2]) * 0.5f;
            float cy = (pts[1] + pts[3]) * 0.5f;
            float len = (float) Math.hypot(pts[0] - pts[2], pts[1] - pts[3]);
            float angleDeg = (float) Math.toDegrees(Math.atan2(pts[3] - pts[1], pts[2] - pts[0])) - 90f;

            canvas.save();
            canvas.clipRect(targetRect);
            canvas.translate(cx, cy);
            canvas.rotate(angleDeg);
            Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            glowPaint.setShader(new LinearGradient(
                    -glowHalf, 0f, glowHalf, 0f,
                    new int[] {Color.TRANSPARENT, Color.parseColor("#9922D3EE"), Color.TRANSPARENT},
                    new float[] {0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRect(-glowHalf, -len * 0.55f, glowHalf, len * 0.55f, glowPaint);
            canvas.restore();

            Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            linePaint.setColor(Color.WHITE);
            linePaint.setStrokeWidth(Math.max(2.2f, targetRect.width() * 0.003f));
            canvas.save();
            canvas.clipRect(targetRect);
            canvas.drawLine(pts[0], pts[1], pts[2], pts[3], linePaint);
            canvas.restore();

            if (drawBadges) {
                if (clampedSplit > 0.16f && animeBadgeText != null && !animeBadgeText.isEmpty()) {
                    drawStandaloneCornerBadge(
                            canvas, animeBadgeText, targetRect.left + margin, targetRect.top + margin, false, badgeScale);
                }
                if (clampedSplit < 0.84f && realBadgeText != null && !realBadgeText.isEmpty()) {
                    drawStandaloneCornerBadge(
                            canvas, realBadgeText, targetRect.right - margin, targetRect.bottom - margin - 34f * badgeScale, true, badgeScale);
                }
            }
            return;
        }

        float clampedSplit = Math.max(0.05f, Math.min(0.95f, splitFrac));
        float splitX = targetRect.left + targetRect.width() * clampedSplit;
        canvas.save();
        canvas.clipRect(targetRect.left, targetRect.top, splitX, targetRect.bottom);
        drawAlignedCenterCrop(canvas, anime, targetRect, 1f, 0f, 0f, basePaint);
        canvas.restore();

        float glowHalf = Math.max(8f, targetRect.width() * 0.012f);
        Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setShader(new LinearGradient(
                splitX - glowHalf, 0f, splitX + glowHalf, 0f,
                new int[] {Color.TRANSPARENT, Color.parseColor("#8822D3EE"), Color.TRANSPARENT},
                new float[] {0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(splitX - glowHalf, targetRect.top, splitX + glowHalf, targetRect.bottom, glowPaint);

        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.WHITE);
        linePaint.setStrokeWidth(Math.max(2f, targetRect.width() * 0.0028f));
        canvas.drawLine(splitX, targetRect.top, splitX, targetRect.bottom, linePaint);

        if (drawBadges) {
            if (clampedSplit > 0.16f && animeBadgeText != null && !animeBadgeText.isEmpty()) {
                drawStandaloneCornerBadge(
                        canvas, animeBadgeText, targetRect.left + margin, targetRect.top + margin, false, badgeScale);
            }
            if (clampedSplit < 0.84f && realBadgeText != null && !realBadgeText.isEmpty()) {
                drawStandaloneCornerBadge(
                        canvas, realBadgeText, targetRect.right - margin, targetRect.top + margin, true, badgeScale);
            }
        }
    }

    public static void drawAlignedCenterCrop(
            @NonNull Canvas canvas,
            @NonNull Bitmap bmp,
            @NonNull RectF targetRect,
            float scaleMultiplier,
            float offsetXFraction,
            float offsetYFraction,
            @NonNull Paint paint
    ) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0 || targetRect.width() <= 0f || targetRect.height() <= 0f) {
            return;
        }
        float clampedScale = clampScale(scaleMultiplier);
        float clampedOx = clampOffsetFraction(offsetXFraction, clampedScale);
        float clampedOy = clampOffsetFraction(offsetYFraction, clampedScale);
        float baseScale = Math.max(targetRect.width() / bw, targetRect.height() / bh);
        float effectiveScale = baseScale * clampedScale;
        float centerX = targetRect.centerX() + clampedOx * targetRect.width();
        float centerY = targetRect.centerY() + clampedOy * targetRect.height();
        float dx = centerX - bw * effectiveScale * 0.5f;
        float dy = centerY - bh * effectiveScale * 0.5f;
        Matrix matrix = new Matrix();
        matrix.setScale(effectiveScale, effectiveScale);
        matrix.postTranslate(dx, dy);
        canvas.save();
        canvas.clipRect(targetRect);
        canvas.drawBitmap(bmp, matrix, paint);
        canvas.restore();
    }

    private static void drawStandaloneCornerBadge(
            @NonNull Canvas canvas,
            @NonNull String text,
            float anchorX,
            float topY,
            boolean alignRight,
            float scaleFactor
    ) {
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(15f * scaleFactor);
        textPaint.setFakeBoldText(true);

        float padH = 12f * scaleFactor;
        float padV = 6f * scaleFactor;
        float textW = textPaint.measureText(text);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float boxW = textW + padH * 2f;
        float boxH = textH + padV * 2f;
        float left = alignRight ? anchorX - boxW : anchorX;
        RectF rect = new RectF(left, topY, left + boxW, topY + boxH);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(Color.parseColor("#B8131830"));
        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(1f, 1.2f * scaleFactor));
        strokePaint.setColor(Color.parseColor("#4DFFFFFF"));

        float radius = boxH * 0.5f;
        canvas.drawRoundRect(rect, radius, radius, bgPaint);
        canvas.drawRoundRect(rect, radius, radius, strokePaint);
        canvas.drawText(text, left + padH, topY + padV - fm.ascent, textPaint);
    }

    public void playIntroCurtainDemo() {
        cancelIntroDemo();
        if (compareMode != MODE_CURTAIN
                || animeBitmap == null
                || realBitmap == null
                || !isAttachedToWindow()
                || !areAnimatorsEnabledCompat()) {
            return;
        }
        Keyframe startFrame = Keyframe.ofFloat(0f, 0.50f);
        Keyframe midFrame = Keyframe.ofFloat(0.5f, 0.34f);
        midFrame.setInterpolator(new AccelerateDecelerateInterpolator());
        Keyframe endFrame = Keyframe.ofFloat(1f, 0.50f);
        endFrame.setInterpolator(new AccelerateDecelerateInterpolator());
        PropertyValuesHolder holder = PropertyValuesHolder.ofKeyframe(
                "split", startFrame, midFrame, endFrame);

        ValueAnimator animator = ValueAnimator.ofPropertyValuesHolder(holder);
        animator.setDuration(INTRO_DEMO_DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(anim -> {
            splitFraction = (float) anim.getAnimatedValue();
            if (progressListener != null) {
                progressListener.onProgressChanged(splitFraction);
            }
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (introDemoAnimator == animation) {
                    introDemoAnimator = null;
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (introDemoAnimator == animation) {
                    introDemoAnimator = null;
                }
            }
        });
        introDemoAnimator = animator;
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelIntroDemo();
        cancelHandlePressAnimator(true);
        cancelModeCrossfade(true);
        cancelResetAlignmentAnimator();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (animeBitmap == null || realBitmap == null) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();

        // Two-finger pinch-zoom & pan on the user's real photo layer
        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() >= 2) {
            cancelIntroDemo();
            cancelResetAlignmentAnimator();
            // If the second finger arrived shortly after ACTION_DOWN, restore single-finger move
            if (event.getEventTime() - lastSingleTouchDownMs <= PINCH_STAGGER_WINDOW_MS) {
                if (compareMode == MODE_CURTAIN || compareMode == MODE_DIAGONAL) {
                    splitFraction = splitBeforeTouchDown;
                    if (progressListener != null) {
                        progressListener.onProgressChanged(splitFraction);
                    }
                } else {
                    overlayAlpha = overlayAlphaBeforeTouchDown;
                    if (progressListener != null) {
                        progressListener.onProgressChanged(overlayAlpha);
                    }
                }
            }
            if (isDraggingCurtain) {
                isDraggingCurtain = false;
                animateHandlePress(false);
            }
            isDraggingOverlay = false;
            isPinchPanning = true;
            ignoreSingleTouchUntilUp = true;
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (computeTwoFingerGeometry(event, -1, pinchGeometryScratch)) {
                lastPinchFocusX = pinchGeometryScratch[0];
                lastPinchFocusY = pinchGeometryScratch[1];
                lastPinchSpan = pinchGeometryScratch[2];
            }
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_POINTER_UP && isPinchPanning) {
            int skipIndex = event.getActionIndex();
            if (event.getPointerCount() - 1 >= 2
                    && computeTwoFingerGeometry(event, skipIndex, pinchGeometryScratch)) {
                lastPinchFocusX = pinchGeometryScratch[0];
                lastPinchFocusY = pinchGeometryScratch[1];
                lastPinchSpan = pinchGeometryScratch[2];
            } else {
                isPinchPanning = false;
                invalidate();
            }
            return true;
        }

        if (isPinchPanning) {
            if (action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (event.getPointerCount() >= 2
                        && frameRect.width() > 1f
                        && frameRect.height() > 1f
                        && computeTwoFingerGeometry(event, -1, pinchGeometryScratch)) {
                    float focusX = pinchGeometryScratch[0];
                    float focusY = pinchGeometryScratch[1];
                    float span = pinchGeometryScratch[2];

                    float oldScale = alignmentState.getScale();
                    float newScale = oldScale;
                    float minSpan = dp(16f);
                    if (lastPinchSpan > minSpan && span > minSpan) {
                        float scaleFactor = Math.max(0.75f, Math.min(1.35f, span / lastPinchSpan));
                        newScale = clampScale(oldScale * scaleFactor);
                    }

                    float dfx = focusX - lastPinchFocusX;
                    float dfy = focusY - lastPinchFocusY;
                    float curCx = frameRect.centerX() + alignmentState.getOffsetXFraction() * frameRect.width();
                    float curCy = frameRect.centerY() + alignmentState.getOffsetYFraction() * frameRect.height();
                    float scaleRatio = oldScale > 0f ? (newScale / oldScale) : 1f;
                    float newCx = curCx + dfx + (focusX - curCx) * (1f - scaleRatio);
                    float newCy = curCy + dfy + (focusY - curCy) * (1f - scaleRatio);

                    float nextOx = (newCx - frameRect.centerX()) / frameRect.width();
                    float nextOy = (newCy - frameRect.centerY()) / frameRect.height();

                    alignmentState.set(newScale, nextOx, nextOy);
                    visualRealScale = alignmentState.getScale();
                    visualOffsetXFraction = alignmentState.getOffsetXFraction();
                    visualOffsetYFraction = alignmentState.getOffsetYFraction();

                    lastPinchFocusX = focusX;
                    lastPinchFocusY = focusY;
                    lastPinchSpan = span;

                    notifyAlignmentChanged();
                    invalidate();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isPinchPanning = false;
                ignoreSingleTouchUntilUp = false;
                invalidate();
                return true;
            }
            return true;
        }

        if (ignoreSingleTouchUntilUp) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                ignoreSingleTouchUntilUp = false;
                invalidate();
            }
            return true;
        }

        if (compareMode == MODE_CURTAIN || compareMode == MODE_DIAGONAL) {
            if (action == MotionEvent.ACTION_DOWN) {
                cancelIntroDemo();
                lastSingleTouchDownMs = event.getEventTime();
                splitBeforeTouchDown = splitFraction;
                isDraggingCurtain = true;
                animateHandlePress(true);
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                updateSplitFromTouch(event.getX());
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && isDraggingCurtain) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                updateSplitFromTouch(event.getX());
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (isDraggingCurtain) {
                    isDraggingCurtain = false;
                    animateHandlePress(false);
                    return true;
                }
            }
            return super.onTouchEvent(event);
        }

        if (compareMode == MODE_OVERLAY) {
            if (action == MotionEvent.ACTION_DOWN) {
                cancelIntroDemo();
                lastSingleTouchDownMs = event.getEventTime();
                overlayAlphaBeforeTouchDown = overlayAlpha;
                isDraggingOverlay = true;
                overlayTouchStartX = event.getX();
                overlayStartAlpha = overlayAlpha;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && isDraggingOverlay) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                float dragSpan = frameRect.width() > 0f
                        ? frameRect.width() * 0.85f
                        : Math.max(getWidth() * 0.85f, dp(160f));
                if (dragSpan > 0f) {
                    float delta = (event.getX() - overlayTouchStartX) / dragSpan;
                    overlayAlpha = clamp01(overlayStartAlpha + delta);
                    if (progressListener != null) {
                        progressListener.onProgressChanged(overlayAlpha);
                    }
                    invalidate();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (isDraggingOverlay) {
                    isDraggingOverlay = false;
                    return true;
                }
            }
        }
        return super.onTouchEvent(event);
    }

    private static boolean computeTwoFingerGeometry(MotionEvent event, int skipIndex, float[] out) {
        int count = event.getPointerCount();
        int first = -1;
        int second = -1;
        for (int i = 0; i < count; i++) {
            if (i == skipIndex) {
                continue;
            }
            if (first < 0) {
                first = i;
            } else {
                second = i;
                break;
            }
        }
        if (first < 0 || second < 0) {
            return false;
        }
        float x0 = event.getX(first);
        float y0 = event.getY(first);
        float x1 = event.getX(second);
        float y1 = event.getY(second);
        out[0] = (x0 + x1) * 0.5f;
        out[1] = (y0 + y1) * 0.5f;
        out[2] = (float) Math.hypot(x1 - x0, y1 - y0);
        return true;
    }

    private void updateSplitFromTouch(float touchX) {
        if (frameRect.width() <= 0f) {
            return;
        }
        float raw = Math.max(0.05f,
                Math.min(0.95f, (touchX - frameRect.left) / frameRect.width()));
        if (Math.abs(raw - 0.5f) < 0.018f) {
            raw = 0.5f;
            if (!snappedCenter) {
                snappedCenter = true;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        } else {
            snappedCenter = false;
        }
        splitFraction = raw;
        if (progressListener != null) {
            progressListener.onProgressChanged(splitFraction);
        }
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        canvas.drawColor(Color.parseColor("#0F1426"));

        if (realBitmap == null && animeBitmap == null) {
            return;
        }
        Bitmap framingImage = animeBitmap != null ? animeBitmap : realBitmap;
        float scale = Math.min((float) w / framingImage.getWidth(), (float) h / framingImage.getHeight());
        float halfWidth = framingImage.getWidth() * scale * 0.5f;
        float halfHeight = framingImage.getHeight() * scale * 0.5f;
        frameRect.set(w * 0.5f - halfWidth, h * 0.5f - halfHeight,
                w * 0.5f + halfWidth, h * 0.5f + halfHeight);

        bitmapPaint.setAlpha(255);
        if (realBitmap == null) {
            drawBitmapCenterCrop(canvas, animeBitmap, bitmapPaint);
            drawCornerBadge(canvas, referenceLabel, dp(12f), dp(12f), false, 1f);
            return;
        }
        if (animeBitmap == null) {
            drawRealBitmapAligned(canvas, realBitmap, bitmapPaint);
            drawCornerBadge(canvas, "实拍巡礼", w - dp(12f), dp(12f), true, 1f);
            return;
        }

        // Base layer shared by both modes: user's real photo with pinch/pan fine alignment
        drawRealBitmapAligned(canvas, realBitmap, bitmapPaint);

        float curtainWeight;
        float diagonalWeight;
        float overlayWeight;
        if (modeTransitionProgress >= 0.999f || previousCompareMode == compareMode) {
            curtainWeight = compareMode == MODE_CURTAIN ? 1f : 0f;
            diagonalWeight = compareMode == MODE_DIAGONAL ? 1f : 0f;
            overlayWeight = compareMode == MODE_OVERLAY ? 1f : 0f;
        } else {
            float progress = clamp01(modeTransitionProgress);
            curtainWeight = (compareMode == MODE_CURTAIN ? progress : 0f)
                    + (previousCompareMode == MODE_CURTAIN ? (1f - progress) : 0f);
            diagonalWeight = (compareMode == MODE_DIAGONAL ? progress : 0f)
                    + (previousCompareMode == MODE_DIAGONAL ? (1f - progress) : 0f);
            overlayWeight = (compareMode == MODE_OVERLAY ? progress : 0f)
                    + (previousCompareMode == MODE_OVERLAY ? (1f - progress) : 0f);
        }

        if (overlayWeight > 0.005f) {
            drawOverlayLayer(canvas, overlayWeight);
        }
        if (curtainWeight > 0.005f) {
            drawCurtainLayer(canvas, w, h, curtainWeight);
        }
        if (diagonalWeight > 0.005f) {
            drawDiagonalLayer(canvas, w, h, diagonalWeight);
        }

        if (isPinchPanning) {
            String zoomBadge = String.format(Locale.US, "实拍微调 · %.2f×", visualRealScale);
            float badgeWidth = labelTextPaint.measureText(zoomBadge) + dp(20f);
            float topY = Math.max(dp(12f), h - dp(40f));
            drawCornerBadge(canvas, zoomBadge, (w - badgeWidth) * 0.5f, topY, false, 1f);
        }
    }

    private void drawCurtainLayer(Canvas canvas, int w, int h, float layerAlpha) {
        float splitX = frameRect.left + frameRect.width() * splitFraction;
        canvas.save();
        canvas.clipRect(frameRect.left, frameRect.top, splitX, frameRect.bottom);
        if (layerAlpha >= 0.999f) {
            bitmapPaint.setAlpha(255);
            drawBitmapCenterCrop(canvas, animeBitmap, bitmapPaint);
        } else {
            overlayBitmapPaint.setAlpha(scaleAlpha(255, layerAlpha));
            drawBitmapCenterCrop(canvas, animeBitmap, overlayBitmapPaint);
        }
        canvas.restore();

        // Pre-allocated luminous liquid-glass divider glow translated via local matrix
        dividerGlowMatrix.setTranslate(splitX, 0f);
        dividerGlowShader.setLocalMatrix(dividerGlowMatrix);
        dividerGlowPaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.drawRect(
                splitX - dividerGlowHalf,
                frameRect.top,
                splitX + dividerGlowHalf,
                frameRect.bottom,
                dividerGlowPaint
        );

        dividerLinePaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.drawLine(splitX, frameRect.top, splitX, frameRect.bottom, dividerLinePaint);

        // Tactile glass drag handle in center with animated press radius and cyan glow halo
        float cy = h * 0.5f;
        float handleRadius = handleRadiusRest
                + (handleRadiusPressed - handleRadiusRest) * handlePressProgress;

        if (handlePressProgress > 0.005f) {
            float haloRadius = handleRadius + handleHaloExpand * handlePressProgress;
            float haloScale = haloRadius / handleHaloBaseRadius;
            handleHaloMatrix.setScale(haloScale, haloScale);
            handleHaloMatrix.postTranslate(splitX, cy);
            handleHaloShader.setLocalMatrix(handleHaloMatrix);
            handleHaloPaint.setAlpha(scaleAlpha(255, handlePressProgress * layerAlpha));
            canvas.drawCircle(splitX, cy, haloRadius, handleHaloPaint);
        }

        handleFillPaint.setAlpha(scaleAlpha(ALPHA_HANDLE_FILL, layerAlpha));
        int strokeBaseAlpha = ALPHA_HANDLE_STROKE_REST
                + Math.round((255 - ALPHA_HANDLE_STROKE_REST) * handlePressProgress);
        handleStrokePaint.setAlpha(scaleAlpha(strokeBaseAlpha, layerAlpha));
        canvas.drawCircle(splitX, cy, handleRadius, handleFillPaint);
        canvas.drawCircle(splitX, cy, handleRadius, handleStrokePaint);

        // Left / right chevrons inside handle
        float chevronScale = 1f + 0.08f * handlePressProgress;
        float a = dp(5f) * chevronScale;
        float offset = dp(6f) * chevronScale;
        arrowPaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.drawLine(splitX - offset + a * 0.6f, cy - a, splitX - offset - a * 0.4f, cy, arrowPaint);
        canvas.drawLine(splitX - offset - a * 0.4f, cy, splitX - offset + a * 0.6f, cy + a, arrowPaint);
        canvas.drawLine(splitX + offset - a * 0.6f, cy - a, splitX + offset + a * 0.4f, cy, arrowPaint);
        canvas.drawLine(splitX + offset + a * 0.4f, cy, splitX + offset - a * 0.6f, cy + a, arrowPaint);

        // Auto-fade corner badges near edges so they never collide with the divider/handle
        float leftBadgeAlpha = clamp01((splitFraction - 0.08f) / 0.10f) * layerAlpha;
        float rightBadgeAlpha = clamp01((0.92f - splitFraction) / 0.10f) * layerAlpha;
        drawCornerBadge(canvas, referenceLabel, dp(12f), dp(12f), false, leftBadgeAlpha);
        drawCornerBadge(canvas, "实拍巡礼", w - dp(12f), dp(12f), true, rightBadgeAlpha);
    }

    private void drawDiagonalLayer(Canvas canvas, int w, int h, float layerAlpha) {
        float cx = frameRect.left + frameRect.width() * splitFraction;
        float cy = frameRect.centerY();
        float dx = frameRect.height() * DIAGONAL_TILT_RATIO;
        float topX = cx + dx;
        float bottomX = cx - dx;

        diagonalClipPath.reset();
        diagonalClipPath.moveTo(frameRect.left, frameRect.top);
        diagonalClipPath.lineTo(topX, frameRect.top);
        diagonalClipPath.lineTo(bottomX, frameRect.bottom);
        diagonalClipPath.lineTo(frameRect.left, frameRect.bottom);
        diagonalClipPath.close();

        canvas.save();
        canvas.clipPath(diagonalClipPath);
        if (layerAlpha >= 0.999f) {
            bitmapPaint.setAlpha(255);
            drawBitmapCenterCrop(canvas, animeBitmap, bitmapPaint);
        } else {
            overlayBitmapPaint.setAlpha(scaleAlpha(255, layerAlpha));
            drawBitmapCenterCrop(canvas, animeBitmap, overlayBitmapPaint);
        }
        canvas.restore();

        float len = (float) Math.hypot(topX - bottomX, frameRect.height());
        float angleDeg = (float) Math.toDegrees(Math.atan2(frameRect.height(), bottomX - topX)) - 90f;

        canvas.save();
        canvas.clipRect(frameRect);
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);
        dividerGlowMatrix.reset();
        dividerGlowShader.setLocalMatrix(dividerGlowMatrix);
        dividerGlowPaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.drawRect(-dividerGlowHalf, -len * 0.55f, dividerGlowHalf, len * 0.55f, dividerGlowPaint);
        dividerLinePaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.drawLine(0f, -len * 0.55f, 0f, len * 0.55f, dividerLinePaint);
        canvas.restore();

        float handleRadius = handleRadiusRest
                + (handleRadiusPressed - handleRadiusRest) * handlePressProgress;
        if (handlePressProgress > 0.005f) {
            float haloRadius = handleRadius + handleHaloExpand * handlePressProgress;
            float haloScale = haloRadius / handleHaloBaseRadius;
            handleHaloMatrix.setScale(haloScale, haloScale);
            handleHaloMatrix.postTranslate(cx, cy);
            handleHaloShader.setLocalMatrix(handleHaloMatrix);
            handleHaloPaint.setAlpha(scaleAlpha(255, handlePressProgress * layerAlpha));
            canvas.drawCircle(cx, cy, haloRadius, handleHaloPaint);
        }

        handleFillPaint.setAlpha(scaleAlpha(ALPHA_HANDLE_FILL, layerAlpha));
        int strokeBaseAlpha = ALPHA_HANDLE_STROKE_REST
                + Math.round((255 - ALPHA_HANDLE_STROKE_REST) * handlePressProgress);
        handleStrokePaint.setAlpha(scaleAlpha(strokeBaseAlpha, layerAlpha));
        canvas.drawCircle(cx, cy, handleRadius, handleFillPaint);
        canvas.drawCircle(cx, cy, handleRadius, handleStrokePaint);

        float chevronScale = 1f + 0.08f * handlePressProgress;
        float a = dp(5f) * chevronScale;
        float offset = dp(6f) * chevronScale;
        arrowPaint.setAlpha(scaleAlpha(255, layerAlpha));
        canvas.save();
        canvas.rotate(angleDeg, cx, cy);
        canvas.drawLine(cx - offset + a * 0.6f, cy - a, cx - offset - a * 0.4f, cy, arrowPaint);
        canvas.drawLine(cx - offset - a * 0.4f, cy, cx - offset + a * 0.6f, cy + a, arrowPaint);
        canvas.drawLine(cx + offset - a * 0.6f, cy - a, cx + offset + a * 0.4f, cy, arrowPaint);
        canvas.drawLine(cx + offset + a * 0.4f, cy, cx + offset - a * 0.6f, cy + a, arrowPaint);
        canvas.restore();

        float leftBadgeAlpha = clamp01((splitFraction - 0.08f) / 0.10f) * layerAlpha;
        float rightBadgeAlpha = clamp01((0.92f - splitFraction) / 0.10f) * layerAlpha;
        drawCornerBadge(canvas, referenceLabel, dp(12f), dp(12f), false, leftBadgeAlpha);
        drawCornerBadge(canvas, "实拍巡礼", w - dp(12f), h - dp(40f), true, rightBadgeAlpha);
    }

    private void drawOverlayLayer(Canvas canvas, float layerAlpha) {
        overlayBitmapPaint.setAlpha(scaleAlpha(255, overlayAlpha * layerAlpha));
        drawBitmapCenterCrop(canvas, animeBitmap, overlayBitmapPaint);

        int percent = Math.round(overlayAlpha * 100f);
        if (percent != cachedOverlayBadgePercent) {
            cachedOverlayBadgePercent = percent;
            cachedOverlayBadgeText = "叠图透明度 " + percent + "%";
        }
        drawCornerBadge(canvas, cachedOverlayBadgeText, dp(12f), dp(12f), false, layerAlpha);
    }

    private void drawBitmapCenterCrop(Canvas canvas, Bitmap bmp, Paint paint) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) {
            return;
        }
        float scale = Math.max(frameRect.width() / bw, frameRect.height() / bh);
        float dx = frameRect.centerX() - bw * scale * 0.5f;
        float dy = frameRect.centerY() - bh * scale * 0.5f;
        drawMatrix.reset();
        drawMatrix.setScale(scale, scale);
        drawMatrix.postTranslate(dx, dy);
        canvas.save();
        canvas.clipRect(frameRect);
        canvas.drawBitmap(bmp, drawMatrix, paint);
        canvas.restore();
    }

    private void drawRealBitmapAligned(Canvas canvas, Bitmap bmp, Paint paint) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0 || frameRect.width() <= 0f || frameRect.height() <= 0f) {
            return;
        }
        float baseScale = Math.max(frameRect.width() / bw, frameRect.height() / bh);
        float effectiveScale = baseScale * clampScale(visualRealScale);
        float centerX = frameRect.centerX() + visualOffsetXFraction * frameRect.width();
        float centerY = frameRect.centerY() + visualOffsetYFraction * frameRect.height();
        float dx = centerX - bw * effectiveScale * 0.5f;
        float dy = centerY - bh * effectiveScale * 0.5f;
        drawMatrix.reset();
        drawMatrix.setScale(effectiveScale, effectiveScale);
        drawMatrix.postTranslate(dx, dy);
        canvas.save();
        canvas.clipRect(frameRect);
        canvas.drawBitmap(bmp, drawMatrix, paint);
        canvas.restore();
    }

    private void notifyAlignmentChanged() {
        if (alignmentChangedListener != null) {
            alignmentChangedListener.onAlignmentChanged(
                    alignmentState.hasCustomAlignment(),
                    alignmentState.getScale(),
                    alignmentState.getOffsetXFraction(),
                    alignmentState.getOffsetYFraction()
            );
        }
    }

    private void cancelResetAlignmentAnimator() {
        ValueAnimator active = resetAlignmentAnimator;
        resetAlignmentAnimator = null;
        if (active != null) {
            active.cancel();
        }
    }

    private void drawCornerBadge(
            Canvas canvas,
            @Nullable String text,
            float anchorX,
            float topY,
            boolean alignRight,
            float alphaFactor
    ) {
        if (text == null || text.isEmpty() || alphaFactor <= 0.01f) {
            return;
        }
        float clampedAlpha = clamp01(alphaFactor);
        float padH = dp(10f);
        float padV = dp(5f);
        float textW = labelTextPaint.measureText(text);
        Paint.FontMetrics fm = labelTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float boxW = textW + padH * 2f;
        float boxH = textH + padV * 2f;
        float left = alignRight ? anchorX - boxW : anchorX;
        labelRect.set(left, topY, left + boxW, topY + boxH);

        labelBgPaint.setAlpha(scaleAlpha(ALPHA_LABEL_BG, clampedAlpha));
        labelStrokePaint.setAlpha(scaleAlpha(ALPHA_LABEL_STROKE, clampedAlpha));
        labelTextPaint.setAlpha(scaleAlpha(255, clampedAlpha));

        float cornerRadius = boxH * 0.5f;
        canvas.drawRoundRect(labelRect, cornerRadius, cornerRadius, labelBgPaint);
        canvas.drawRoundRect(labelRect, cornerRadius, cornerRadius, labelStrokePaint);
        canvas.drawText(text, left + padH, topY + padV - fm.ascent, labelTextPaint);
    }

    private void animateHandlePress(boolean pressed) {
        float target = pressed ? 1f : 0f;
        cancelHandlePressAnimator(false);
        if (!isAttachedToWindow() || !areAnimatorsEnabledCompat()) {
            handlePressProgress = target;
            invalidate();
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(handlePressProgress, target);
        animator.setDuration(pressed ? HANDLE_PRESS_DOWN_MS : HANDLE_PRESS_UP_MS);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(anim -> {
            handlePressProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (handlePressAnimator == animation) {
                    handlePressAnimator = null;
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (handlePressAnimator == animation) {
                    handlePressAnimator = null;
                }
            }
        });
        handlePressAnimator = animator;
        animator.start();
    }

    private void cancelIntroDemo() {
        ValueAnimator active = introDemoAnimator;
        introDemoAnimator = null;
        if (active != null) {
            active.cancel();
        }
    }

    private void cancelHandlePressAnimator(boolean resetState) {
        ValueAnimator active = handlePressAnimator;
        handlePressAnimator = null;
        if (active != null) {
            active.cancel();
        }
        if (resetState) {
            isDraggingCurtain = false;
            handlePressProgress = 0f;
        }
    }

    private void cancelModeCrossfade(boolean snapToCurrent) {
        ValueAnimator active = modeCrossfadeAnimator;
        modeCrossfadeAnimator = null;
        if (active != null) {
            active.cancel();
        }
        if (snapToCurrent) {
            previousCompareMode = compareMode;
            modeTransitionProgress = 1f;
        }
    }

    private static boolean areAnimatorsEnabledCompat() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static int scaleAlpha(int baseAlpha, float factor) {
        return Math.max(0, Math.min(255, Math.round(baseAlpha * clamp01(factor))));
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}
