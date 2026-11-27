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

/**
 * Interactive 120Hz pilgrimage comparison stage supporting:
 * 1) Curtain split (Before / After swipeable frosted glass divider)
 * 2) Onion-skin overlay (adjustable anime reference alpha over real shot)
 */
public class SceneCompareView extends View {

    public static final int MODE_CURTAIN = 0;
    public static final int MODE_OVERLAY = 1;

    private static final long INTRO_DEMO_DURATION_MS = 550L;
    private static final long MODE_CROSSFADE_DURATION_MS = 180L;
    private static final long HANDLE_PRESS_DOWN_MS = 140L;
    private static final long HANDLE_PRESS_UP_MS = 180L;

    private static final int ALPHA_HANDLE_FILL = 0xD9;
    private static final int ALPHA_HANDLE_STROKE_REST = 0xE6;
    private static final int ALPHA_LABEL_BG = 0xB3;
    private static final int ALPHA_LABEL_STROKE = 0x40;

    public interface OnProgressChangeListener {
        void onProgressChanged(float fraction);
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

    private int cachedOverlayBadgePercent = -1;
    private String cachedOverlayBadgeText = "叠图透明度 50%";

    @Nullable
    private ValueAnimator introDemoAnimator;
    @Nullable
    private ValueAnimator handlePressAnimator;
    @Nullable
    private ValueAnimator modeCrossfadeAnimator;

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
        int targetMode = (mode == MODE_OVERLAY) ? MODE_OVERLAY : MODE_CURTAIN;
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
        return compareMode == MODE_CURTAIN ? splitFraction : overlayAlpha;
    }

    public void setOnProgressChangeListener(@Nullable OnProgressChangeListener listener) {
        this.progressListener = listener;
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
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (animeBitmap == null || realBitmap == null) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();
        if (compareMode == MODE_CURTAIN) {
            if (action == MotionEvent.ACTION_DOWN) {
                cancelIntroDemo();
                isDraggingCurtain = true;
                animateHandlePress(true);
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                updateSplitFromTouch(event.getX());
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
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
            drawBitmapCenterCrop(canvas, realBitmap, bitmapPaint);
            drawCornerBadge(canvas, "REAL · 我的实拍", w - dp(12f), dp(12f), true, 1f);
            return;
        }

        // Base layer shared by both modes: user's real photo at full opacity
        drawBitmapCenterCrop(canvas, realBitmap, bitmapPaint);

        float curtainWeight;
        float overlayWeight;
        if (modeTransitionProgress >= 0.999f || previousCompareMode == compareMode) {
            curtainWeight = compareMode == MODE_CURTAIN ? 1f : 0f;
            overlayWeight = compareMode == MODE_OVERLAY ? 1f : 0f;
        } else {
            float progress = clamp01(modeTransitionProgress);
            curtainWeight = compareMode == MODE_CURTAIN ? progress : (1f - progress);
            overlayWeight = compareMode == MODE_OVERLAY ? progress : (1f - progress);
        }

        if (overlayWeight > 0.005f) {
            drawOverlayLayer(canvas, overlayWeight);
        }
        if (curtainWeight > 0.005f) {
            drawCurtainLayer(canvas, w, h, curtainWeight);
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
        drawCornerBadge(canvas, "REAL · 实拍", w - dp(12f), dp(12f), true, rightBadgeAlpha);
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
