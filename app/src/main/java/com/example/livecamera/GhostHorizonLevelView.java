package com.example.livecamera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Translucent electronic horizon level overlay drawn at the center of the camera viewfinder.
 * Shows fixed left/right horizontal reference ticks, a rotating horizon bar tilted by
 * {@code -rollDegrees}, an emerald alignment glow with one-shot debounced haptic tick when
 * level-aligned, and a compact floating angle pill.
 */
public class GhostHorizonLevelView extends View {

    private static final int COLOR_ALIGNED = Color.parseColor("#10B981");
    private static final int COLOR_ALIGNED_GLOW = Color.parseColor("#6610B981");
    private static final int COLOR_ALIGNED_PILL_BG = Color.parseColor("#CC064E3B");
    private static final int COLOR_TILTED_LINE = Color.parseColor("#E6E0F2FE");
    private static final int COLOR_TILTED_GLOW = Color.parseColor("#3D38BDF8");
    private static final int COLOR_TILTED_PILL_BG = Color.parseColor("#A60B1124");
    private static final int COLOR_FIXED_TICK = Color.parseColor("#B3FFFFFF");
    private static final int COLOR_PILL_STROKE_TILTED = Color.parseColor("#4D93C5FD");
    private static final int COLOR_PILL_STROKE_ALIGNED = Color.parseColor("#B310B981");

    private static final long HAPTIC_DEBOUNCE_MS = 450L;

    private final Paint fixedTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerLineGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();

    private float currentRollDegrees = 0f;
    private boolean hasReceivedSample = false;
    private boolean wasAligned = false;
    private long lastHapticUptimeMs = 0L;

    public GhostHorizonLevelView(Context context) {
        super(context);
        init();
    }

    public GhostHorizonLevelView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GhostHorizonLevelView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        float density = getResources().getDisplayMetrics().density;

        fixedTickPaint.setStyle(Paint.Style.STROKE);
        fixedTickPaint.setStrokeCap(Paint.Cap.ROUND);
        fixedTickPaint.setStrokeWidth(Math.max(1.5f, 1.8f * density));
        fixedTickPaint.setColor(COLOR_FIXED_TICK);

        centerLineGlowPaint.setStyle(Paint.Style.STROKE);
        centerLineGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        centerLineGlowPaint.setStrokeWidth(Math.max(5f, 6.5f * density));

        centerLinePaint.setStyle(Paint.Style.STROKE);
        centerLinePaint.setStrokeCap(Paint.Cap.ROUND);
        centerLinePaint.setStrokeWidth(Math.max(2f, 2.2f * density));

        centerDotPaint.setStyle(Paint.Style.FILL);

        pillBgPaint.setStyle(Paint.Style.FILL);

        pillStrokePaint.setStyle(Paint.Style.STROKE);
        pillStrokePaint.setStrokeWidth(Math.max(1f, 1.1f * density));

        pillTextPaint.setColor(Color.WHITE);
        pillTextPaint.setTextSize(11.5f * getResources().getDisplayMetrics().scaledDensity);
        pillTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        pillTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void updateRollDegrees(float rollDegrees) {
        float sanitized;
        if (Float.isNaN(rollDegrees) || Float.isInfinite(rollDegrees)) {
            sanitized = 0f;
        } else {
            sanitized = Math.max(-90f, Math.min(90f, rollDegrees));
        }

        boolean aligned = GhostCameraSensorHelper.isLevelAligned(sanitized);
        if (hasReceivedSample && !wasAligned && aligned) {
            long now = SystemClock.uptimeMillis();
            if (now - lastHapticUptimeMs >= HAPTIC_DEBOUNCE_MS) {
                lastHapticUptimeMs = now;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        }
        hasReceivedSample = true;
        wasAligned = aligned;
        currentRollDegrees = sanitized;
        invalidate();
    }

    public float getCurrentRollDegrees() {
        return currentRollDegrees;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float cx = width * 0.5f;
        float cy = height * 0.5f;
        boolean aligned = GhostCameraSensorHelper.isLevelAligned(currentRollDegrees);

        float centerBarHalf = Math.min(width * 0.16f, 64f * density);
        float wingGap = 10f * density;
        float wingLength = 18f * density;
        float tickDrop = 5f * density;

        // Subtle fixed left/right horizontal reference wings
        fixedTickPaint.setColor(aligned ? COLOR_ALIGNED : COLOR_FIXED_TICK);
        float leftWingOuter = cx - centerBarHalf - wingGap - wingLength;
        float leftWingInner = cx - centerBarHalf - wingGap;
        float rightWingInner = cx + centerBarHalf + wingGap;
        float rightWingOuter = cx + centerBarHalf + wingGap + wingLength;

        canvas.drawLine(leftWingOuter, cy, leftWingInner, cy, fixedTickPaint);
        canvas.drawLine(leftWingInner, cy - tickDrop, leftWingInner, cy + tickDrop, fixedTickPaint);
        canvas.drawLine(rightWingInner, cy, rightWingOuter, cy, fixedTickPaint);
        canvas.drawLine(rightWingInner, cy - tickDrop, rightWingInner, cy + tickDrop, fixedTickPaint);

        // Rotating center horizon line tilted by -rollDegrees
        centerLineGlowPaint.setColor(aligned ? COLOR_ALIGNED_GLOW : COLOR_TILTED_GLOW);
        centerLinePaint.setColor(aligned ? COLOR_ALIGNED : COLOR_TILTED_LINE);
        centerDotPaint.setColor(aligned ? COLOR_ALIGNED : Color.WHITE);

        canvas.save();
        canvas.rotate(-currentRollDegrees, cx, cy);
        canvas.drawLine(cx - centerBarHalf, cy, cx + centerBarHalf, cy, centerLineGlowPaint);
        canvas.drawLine(cx - centerBarHalf, cy, cx + centerBarHalf, cy, centerLinePaint);
        canvas.drawCircle(cx, cy, 3.2f * density, centerDotPaint);
        canvas.restore();

        // Compact floating angle pill below center horizon bar
        String pillText = formatPillLabel(currentRollDegrees, aligned);
        float textWidth = pillTextPaint.measureText(pillText);
        Paint.FontMetrics fm = pillTextPaint.getFontMetrics();
        float textHeight = fm.descent - fm.ascent;
        float horizontalPad = 11f * density;
        float verticalPad = 4.5f * density;
        float pillWidth = textWidth + horizontalPad * 2f;
        float pillHeight = textHeight + verticalPad * 2f;
        float pillTop = cy + 20f * density;

        pillRect.set(
                cx - pillWidth * 0.5f,
                pillTop,
                cx + pillWidth * 0.5f,
                pillTop + pillHeight
        );
        float cornerRadius = pillHeight * 0.5f;

        pillBgPaint.setColor(aligned ? COLOR_ALIGNED_PILL_BG : COLOR_TILTED_PILL_BG);
        pillStrokePaint.setColor(aligned ? COLOR_PILL_STROKE_ALIGNED : COLOR_PILL_STROKE_TILTED);
        pillTextPaint.setColor(aligned ? Color.parseColor("#D1FAE5") : Color.parseColor("#F1F5F9"));

        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillBgPaint);
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillStrokePaint);

        float textBaseline = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(pillText, cx, textBaseline, pillTextPaint);
    }

    @NonNull
    private static String formatPillLabel(float rollDegrees, boolean aligned) {
        if (aligned) {
            return "0.0° 水平对齐";
        }
        float rounded = Math.round(rollDegrees * 10f) / 10f;
        if (Math.abs(rounded) < 0.05f) {
            rounded = 0f;
        }
        String sign = rounded > 0f ? "+" : (rounded < 0f ? "-" : "");
        return String.format(Locale.US, "%s%.1f°", sign, Math.abs(rounded));
    }
}
