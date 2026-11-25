package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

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

    public interface OnProgressChangeListener {
        void onProgressChanged(float fraction);
    }

    private Bitmap animeBitmap;
    private Bitmap realBitmap;
    private int compareMode = MODE_CURTAIN;
    private float splitFraction = 0.5f;
    private float overlayAlpha = 0.5f;
    private boolean snappedCenter;
    private OnProgressChangeListener progressListener;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint overlayBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dividerGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Matrix drawMatrix = new Matrix();
    private final RectF labelRect = new RectF();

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
        dividerLinePaint.setColor(Color.WHITE);
        dividerLinePaint.setStrokeWidth(dp(2f));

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

        labelTextPaint.setColor(Color.WHITE);
        labelTextPaint.setTextSize(sp(11f));
        labelTextPaint.setFakeBoldText(true);
    }

    public void setBitmaps(@Nullable Bitmap anime, @Nullable Bitmap real) {
        this.animeBitmap = anime;
        this.realBitmap = real;
        invalidate();
    }

    public void setCompareMode(int mode) {
        this.compareMode = mode;
        invalidate();
    }

    public int getCompareMode() {
        return compareMode;
    }

    public void setSplitFraction(float fraction) {
        this.splitFraction = Math.max(0.05f, Math.min(0.95f, fraction));
        invalidate();
    }

    public void setOverlayAlpha(float alpha) {
        this.overlayAlpha = Math.max(0f, Math.min(1f, alpha));
        invalidate();
    }

    public float getActiveProgress() {
        return compareMode == MODE_CURTAIN ? splitFraction : overlayAlpha;
    }

    public void setOnProgressChangeListener(@Nullable OnProgressChangeListener listener) {
        this.progressListener = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (compareMode != MODE_CURTAIN || animeBitmap == null || realBitmap == null) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (getWidth() > 0) {
                float raw = Math.max(0.05f, Math.min(0.95f, event.getX() / getWidth()));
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
            return true;
        }
        return super.onTouchEvent(event);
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
        if (realBitmap == null) {
            drawBitmapCenterCrop(canvas, animeBitmap, w, h, bitmapPaint);
            drawCornerBadge(canvas, "ANIME · 原片分镜", dp(12f), dp(12f), false);
            return;
        }
        if (animeBitmap == null) {
            drawBitmapCenterCrop(canvas, realBitmap, w, h, bitmapPaint);
            drawCornerBadge(canvas, "REAL · 我的实拍", w - dp(12f), dp(12f), true);
            return;
        }

        if (compareMode == MODE_CURTAIN) {
            // Right / base: user's real photo
            drawBitmapCenterCrop(canvas, realBitmap, w, h, bitmapPaint);
            // Left clipped: anime reference scene
            float splitX = w * splitFraction;
            canvas.save();
            canvas.clipRect(0f, 0f, splitX, h);
            drawBitmapCenterCrop(canvas, animeBitmap, w, h, bitmapPaint);
            canvas.restore();

            // Luminous liquid-glass divider glow
            float glowHalf = dp(10f);
            dividerGlowPaint.setShader(new LinearGradient(
                    splitX - glowHalf, 0f, splitX + glowHalf, 0f,
                    new int[] {Color.TRANSPARENT, Color.parseColor("#8822D3EE"), Color.TRANSPARENT},
                    new float[] {0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRect(splitX - glowHalf, 0f, splitX + glowHalf, h, dividerGlowPaint);
            canvas.drawLine(splitX, 0f, splitX, h, dividerLinePaint);

            // Tactile glass drag handle in center
            float cy = h * 0.5f;
            float r = dp(20f);
            canvas.drawCircle(splitX, cy, r, handleFillPaint);
            canvas.drawCircle(splitX, cy, r, handleStrokePaint);

            // Left / right chevrons inside handle
            float a = dp(5f);
            float offset = dp(6f);
            canvas.drawLine(splitX - offset + a * 0.6f, cy - a, splitX - offset - a * 0.4f, cy, arrowPaint);
            canvas.drawLine(splitX - offset - a * 0.4f, cy, splitX - offset + a * 0.6f, cy + a, arrowPaint);
            canvas.drawLine(splitX + offset - a * 0.6f, cy - a, splitX + offset + a * 0.4f, cy, arrowPaint);
            canvas.drawLine(splitX + offset + a * 0.4f, cy, splitX + offset - a * 0.6f, cy + a, arrowPaint);

            drawCornerBadge(canvas, "ANIME · 原片", dp(12f), dp(12f), false);
            drawCornerBadge(canvas, "REAL · 实拍", w - dp(12f), dp(12f), true);
        } else {
            // Overlay / onion-skin mode
            drawBitmapCenterCrop(canvas, realBitmap, w, h, bitmapPaint);
            overlayBitmapPaint.setAlpha(Math.round(overlayAlpha * 255f));
            drawBitmapCenterCrop(canvas, animeBitmap, w, h, overlayBitmapPaint);
            drawCornerBadge(canvas, "叠图透明度 " + Math.round(overlayAlpha * 100f) + "%", dp(12f), dp(12f), false);
        }
    }

    private void drawBitmapCenterCrop(Canvas canvas, Bitmap bmp, int viewW, int viewH, Paint paint) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) {
            return;
        }
        float scale = Math.max((float) viewW / bw, (float) viewH / bh);
        float dx = (viewW - bw * scale) * 0.5f;
        float dy = (viewH - bh * scale) * 0.5f;
        drawMatrix.reset();
        drawMatrix.setScale(scale, scale);
        drawMatrix.postTranslate(dx, dy);
        canvas.drawBitmap(bmp, drawMatrix, paint);
    }

    private void drawCornerBadge(Canvas canvas, String text, float anchorX, float topY, boolean alignRight) {
        float padH = dp(10f);
        float padV = dp(5f);
        float textW = labelTextPaint.measureText(text);
        Paint.FontMetrics fm = labelTextPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float boxW = textW + padH * 2f;
        float boxH = textH + padV * 2f;
        float left = alignRight ? anchorX - boxW : anchorX;
        labelRect.set(left, topY, left + boxW, topY + boxH);
        canvas.drawRoundRect(labelRect, boxH * 0.5f, boxH * 0.5f, labelBgPaint);
        canvas.drawText(text, left + padH, topY + padV - fm.ascent, labelTextPaint);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}
