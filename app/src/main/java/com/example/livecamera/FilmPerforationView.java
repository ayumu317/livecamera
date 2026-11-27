package com.example.livecamera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Adaptive 35mm cinema film sprocket perforation column that tiles evenly-spaced
 * rounded sprocket holes across its full height as the enclosing card expands or collapses.
 * Performs zero heap allocations during onDraw().
 */
public class FilmPerforationView extends View {

    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF holeRect = new RectF();

    private float holeWidthPx;
    private float holeHeightPx;
    private float holeRadiusPx;
    private float holeGapPx;
    private float edgePaddingPx;
    private float rimStrokePx;

    public FilmPerforationView(Context context) {
        super(context);
        init();
    }

    public FilmPerforationView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FilmPerforationView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        float density = getResources().getDisplayMetrics().density;
        holeWidthPx = 7f * density;
        holeHeightPx = 11f * density;
        holeRadiusPx = 2.8f * density;
        holeGapPx = 10f * density;
        edgePaddingPx = 4f * density;
        rimStrokePx = 0.7f * density;

        holePaint.setStyle(Paint.Style.FILL);
        holePaint.setColor(Color.parseColor("#EEF3FB"));

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(rimStrokePx);
        rimPaint.setColor(Color.parseColor("#38818CF8"));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        int desiredWidth = Math.round(10f * density) + getPaddingLeft() + getPaddingRight();
        int desiredHeight = Math.round(48f * density) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(
                resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec)
        );
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float usableHeight = height - getPaddingTop() - getPaddingBottom() - edgePaddingPx * 2f;
        if (usableHeight < holeHeightPx) {
            return;
        }
        float pitch = holeHeightPx + holeGapPx;
        int count = Math.max(1, (int) Math.floor((usableHeight + holeGapPx) / pitch));
        float totalStripHeight = count * holeHeightPx + (count - 1) * holeGapPx;
        float startY = getPaddingTop() + (height - getPaddingTop() - getPaddingBottom() - totalStripHeight) * 0.5f;
        float left = getPaddingLeft() + (width - getPaddingLeft() - getPaddingRight() - holeWidthPx) * 0.5f;
        float right = left + holeWidthPx;

        for (int i = 0; i < count; i++) {
            float top = startY + i * pitch;
            holeRect.set(left, top, right, top + holeHeightPx);
            canvas.drawRoundRect(holeRect, holeRadiusPx, holeRadiusPx, holePaint);
            canvas.drawRoundRect(holeRect, holeRadiusPx, holeRadiusPx, rimPaint);
        }
    }
}
