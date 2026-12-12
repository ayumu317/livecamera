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
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 120Hz zero-allocation luminous reasoning-effort slider inspired by Codex,
 * enhanced with multi-tier color evolution, escalating flow velocity, cosmic stardust sparkles
 * on High/Max/Ultra tiers, and a 1.5x electric-boost mode when UltraFast lightning is enabled.
 */
public class ReasoningEffortSliderView extends View {

    public interface OnStepChangedListener {
        void onStepChanged(int stepIndex, boolean fromUser);
    }

    private static final int STAR_COUNT = 26;
    private static final int[][] TIER_GRADIENTS = new int[][]{
            {0xFF38BDF8, 0xFF60A5FA, 0xFF38BDF8}, // 0 轻度: 冰晴天蓝
            {0xFF3B82F6, 0xFF38BDF8, 0xFF60A5FA}, // 1 低: 清爽晴空蓝
            {0xFF2563EB, 0xFF5B6CFF, 0xFF38BDF8}, // 2 中: 星穹电光蓝
            {0xFF4F46E5, 0xFF7C3AED, 0xFF38BDF8}, // 3 高: 极光靛紫
            {0xFF4F46E5, 0xFF9333EA, 0xFFEC4899}, // 4 Max: 幻彩霓虹樱紫
            {0xFF3B82F6, 0xFF7C3AED, 0xFFC026D3, 0xFFFF6B9D, 0xFF38BDF8} // 5 Ultra: 宇宙星云全谱极光
    };
    private static final float[] TIER_SPEED = {0.26f, 0.48f, 0.80f, 1.25f, 1.85f, 2.65f};
    private static final int[] TIER_STAR_VISIBLE = {0, 0, 5, 11, 18, STAR_COUNT};

    private int stepCount = 6;
    private int currentStep = 2;
    private float animatedFraction = 0.4f;
    private boolean ultraFast = false;
    private boolean darkTheme = false;

    private float flowPhase = 0f;
    private long lastTickNanos = 0L;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();
    private final Path clipFillPath = new Path();
    private final Matrix fillMatrix = new Matrix();
    private final Matrix sheenMatrix = new Matrix();
    private final Matrix glowMatrix = new Matrix();

    @Nullable private LinearGradient fillShader;
    @Nullable private LinearGradient sheenShader;
    @Nullable private RadialGradient thumbGlowShader;
    private int shaderStepCached = -1;

    private final float[] starX = new float[STAR_COUNT];
    private final float[] starY = new float[STAR_COUNT];
    private final float[] starPhase = new float[STAR_COUNT];
    private final float[] starSize = new float[STAR_COUNT];
    private final boolean[] starCross = new boolean[STAR_COUNT];

    @Nullable private ValueAnimator frameDriver;
    @Nullable private OnStepChangedListener listener;

    public ReasoningEffortSliderView(Context context) {
        super(context);
        init();
    }

    public ReasoningEffortSliderView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ReasoningEffortSliderView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(true);
        setFocusable(true);
        thumbStrokePaint.setStyle(Paint.Style.STROKE);
        thumbStrokePaint.setStrokeWidth(dp(2.6f));
        starPaint.setStyle(Paint.Style.FILL);
        seedStarfield();
        syncStaticColors();
    }

    private void seedStarfield() {
        int seed = 1337;
        for (int i = 0; i < STAR_COUNT; i++) {
            seed = seed * 1103515245 + 12345;
            float r1 = ((seed >>> 16) & 0x7FFF) / 32768f;
            seed = seed * 1103515245 + 12345;
            float r2 = ((seed >>> 16) & 0x7FFF) / 32768f;
            seed = seed * 1103515245 + 12345;
            float r3 = ((seed >>> 16) & 0x7FFF) / 32768f;
            starX[i] = 0.04f + r1 * 0.90f;
            starY[i] = 0.16f + r2 * 0.68f;
            starPhase[i] = r3 * 6.283185f;
            starSize[i] = dp(1.1f + (i % 4) * 0.45f);
            starCross[i] = (i % 3 == 0);
        }
    }

    public void applyTheme(@NonNull AppThemeStyler.Palette palette) {
        darkTheme = palette.isDark;
        syncStaticColors();
        rebuildShaders();
        invalidate();
    }

    public void setUltraFast(boolean enabled) {
        if (this.ultraFast != enabled) {
            this.ultraFast = enabled;
            rebuildShaders();
            invalidate();
        }
    }

    public boolean isUltraFast() {
        return ultraFast;
    }

    public void setStepCount(int count) {
        this.stepCount = Math.max(2, count);
        this.currentStep = Math.max(0, Math.min(stepCount - 1, currentStep));
        this.animatedFraction = (float) currentStep / (stepCount - 1);
        rebuildShaders();
        invalidate();
    }

    public void setCurrentStep(int step, boolean notify) {
        int clamped = Math.max(0, Math.min(stepCount - 1, step));
        boolean changed = clamped != currentStep;
        currentStep = clamped;
        animatedFraction = (float) currentStep / (stepCount - 1);
        rebuildShaders();
        invalidate();
        if (notify && changed && listener != null) {
            listener.onStepChanged(currentStep, false);
        }
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public void setOnStepChangedListener(@Nullable OnStepChangedListener listener) {
        this.listener = listener;
    }

    private void syncStaticColors() {
        trackPaint.setColor(darkTheme ? Color.parseColor("#242B3E") : Color.parseColor("#E6EAF4"));
        thumbFillPaint.setColor(darkTheme ? Color.parseColor("#161B2E") : Color.WHITE);
    }

    private void rebuildShaders() {
        int w = getWidth();
        if (w <= 0) return;
        int tier = Math.max(0, Math.min(TIER_GRADIENTS.length - 1, currentStep));
        int[] colors = TIER_GRADIENTS[tier];
        fillShader = new LinearGradient(0f, 0f, w * 1.35f, 0f, colors, null, Shader.TileMode.MIRROR);
        fillPaint.setShader(fillShader);

        int sheenPeak = ultraFast ? Color.argb(175, 255, 250, 210) : Color.argb(130, 255, 255, 255);
        sheenShader = new LinearGradient(
                0f, 0f, dp(105f), dp(22f),
                new int[]{0x00FFFFFF, sheenPeak, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        );
        sheenPaint.setShader(sheenShader);

        int accent = AgentModelSettings.effortAccentColorForIndex(tier, darkTheme);
        thumbStrokePaint.setColor(ultraFast && tier >= 3 ? Color.parseColor("#F59E0B") : accent);
        int haloCenter = Color.argb(tier >= 4 ? 130 : 82, Color.red(accent), Color.green(accent), Color.blue(accent));
        thumbGlowShader = new RadialGradient(0f, 0f, dp(24f), haloCenter, 0x00000000, Shader.TileMode.CLAMP);
        glowPaint.setShader(thumbGlowShader);
        shaderStepCached = tier;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShaders();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateDriverState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopDriver();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateDriverState();
    }

    private void updateDriverState() {
        if (isAttachedToWindow() && isShown() && ValueAnimator.areAnimatorsEnabled()) {
            startDriver();
        } else {
            stopDriver();
        }
    }

    private void startDriver() {
        if (frameDriver != null) return;
        lastTickNanos = System.nanoTime();
        frameDriver = ValueAnimator.ofFloat(0f, 1f);
        frameDriver.setDuration(1000L);
        frameDriver.setRepeatCount(ValueAnimator.INFINITE);
        frameDriver.setInterpolator(new LinearInterpolator());
        frameDriver.addUpdateListener(anim -> {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0f, (now - lastTickNanos) / 1_000_000_000f));
            lastTickNanos = now;
            int tier = Math.max(0, Math.min(TIER_SPEED.length - 1, currentStep));
            float speed = TIER_SPEED[tier] * (ultraFast ? 1.5f : 1.0f);
            flowPhase = (flowPhase + dt * speed) % 1000f;
            invalidate();
        });
        frameDriver.start();
    }

    private void stopDriver() {
        if (frameDriver != null) {
            frameDriver.cancel();
            frameDriver = null;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredH = Math.round(dp(48f));
        int h = resolveSize(desiredH, heightMeasureSpec);
        int w = resolveSize(Math.round(dp(260f)), widthMeasureSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (shaderStepCached != currentStep || fillShader == null) {
            rebuildShaders();
        }

        float padX = dp(20f);
        float trackH = dp(32f);
        float cy = getHeight() * 0.5f;
        float top = cy - trackH * 0.5f;
        float bottom = cy + trackH * 0.5f;
        float left = padX - dp(12f);
        float right = getWidth() - padX + dp(12f);
        float radius = trackH * 0.5f;

        trackRect.set(left, top, right, bottom);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        float usableStart = padX + dp(4f);
        float usableEnd = getWidth() - padX - dp(4f);
        float span = Math.max(1f, usableEnd - usableStart);
        float thumbX = usableStart + span * animatedFraction;

        float fillRight = Math.min(right, Math.max(left + trackH, thumbX + radius * 0.85f));
        fillRect.set(left, top, fillRight, bottom);

        // 1. Flowing aurora gradient fill (speed escalates with reasoning tier + UltraFast)
        if (fillShader != null) {
            fillMatrix.reset();
            fillMatrix.setTranslate(-(flowPhase * dp(110f)) % (getWidth() * 1.35f), 0f);
            fillShader.setLocalMatrix(fillMatrix);
        }
        canvas.drawRoundRect(fillRect, radius, radius, fillPaint);

        // 2. Clipped inner specular sheen + cosmic stardust sparkles
        int save = canvas.save();
        clipFillPath.reset();
        clipFillPath.addRoundRect(fillRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipFillPath);

        if (sheenShader != null) {
            float sweepSpan = fillRect.width() + dp(130f);
            float sweepX = fillRect.left - dp(110f) + ((flowPhase * 0.55f) % 1.0f) * sweepSpan;
            sheenMatrix.reset();
            sheenMatrix.setTranslate(sweepX, top);
            sheenShader.setLocalMatrix(sheenMatrix);
            canvas.drawRect(fillRect, sheenPaint);
        }

        int tier = Math.max(0, Math.min(TIER_STAR_VISIBLE.length - 1, currentStep));
        int visibleStars = TIER_STAR_VISIBLE[tier] + (ultraFast ? 5 : 0);
        visibleStars = Math.min(STAR_COUNT, visibleStars);
        float fillWidth = Math.max(1f, fillRect.width() - dp(16f));
        for (int i = 0; i < visibleStars; i++) {
            float drift = (starX[i] + flowPhase * (0.045f + (i % 3) * 0.02f)) % 1.0f;
            float sx = fillRect.left + dp(8f) + drift * fillWidth;
            float sy = top + starY[i] * trackH;
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(flowPhase * 4.2f + starPhase[i]));
            int alpha = Math.round(twinkle * (tier >= 4 ? 245 : 195));
            starPaint.setColor(ultraFast && (i % 4 == 0)
                    ? Color.argb(alpha, 255, 244, 180)
                    : Color.argb(alpha, 255, 255, 255));
            float r = starSize[i] * (0.75f + 0.45f * twinkle);
            if (starCross[i] && tier >= 3) {
                // Crisp 4-point anime star sparkle
                canvas.drawLine(sx - r * 1.9f, sy, sx + r * 1.9f, sy, starPaint);
                canvas.drawLine(sx, sy - r * 1.9f, sx, sy + r * 1.9f, starPaint);
                canvas.drawCircle(sx, sy, r * 0.65f, starPaint);
            } else {
                canvas.drawCircle(sx, sy, r, starPaint);
            }
        }
        canvas.restoreToCount(save);

        // 3. Discrete snap dots
        float dotR = dp(2.7f);
        int inactiveDot = darkTheme ? Color.parseColor("#64708D") : Color.parseColor("#9EA8BE");
        for (int i = 0; i < stepCount; i++) {
            float x = usableStart + span * ((float) i / (stepCount - 1));
            if (Math.abs(x - thumbX) < dp(13f)) continue;
            dotPaint.setColor(x < thumbX ? Color.argb(145, 255, 255, 255) : inactiveDot);
            canvas.drawCircle(x, cy, dotR, dotPaint);
        }

        // 4. Pulsing outer halo behind thumb (intensifies on High/Max/Ultra & UltraFast)
        if (thumbGlowShader != null && (tier >= 2 || ultraFast)) {
            float pulseScale = 0.92f + 0.14f * (float) Math.sin(flowPhase * 4.0f);
            glowMatrix.reset();
            glowMatrix.setScale(pulseScale, pulseScale);
            glowMatrix.postTranslate(thumbX, cy);
            thumbGlowShader.setLocalMatrix(glowMatrix);
            canvas.drawCircle(thumbX, cy, dp(24f) * pulseScale, glowPaint);
        }

        // 5. Crisp floating thumb
        float thumbR = dp(16.5f);
        canvas.drawCircle(thumbX, cy, thumbR, thumbFillPaint);
        canvas.drawCircle(thumbX, cy, thumbR - dp(1.2f), thumbStrokePaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            float padX = dp(22f);
            float span = Math.max(1f, getWidth() - padX * 2f);
            float ratio = Math.max(0f, Math.min(1f, (event.getX() - padX) / span));
            int nextStep = Math.round(ratio * (stepCount - 1));
            animatedFraction = (action == MotionEvent.ACTION_UP)
                    ? ((float) nextStep / (stepCount - 1))
                    : ratio;
            if (nextStep != currentStep) {
                currentStep = nextStep;
                rebuildShaders();
                UiMotionHelper.tick(this);
                if (listener != null) {
                    listener.onStepChanged(currentStep, true);
                }
            }
            if (action == MotionEvent.ACTION_UP) {
                performClick();
            }
            invalidate();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
