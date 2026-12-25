package com.example.livecamera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Interactive 4-edge & 4-corner free-crop overlay view rendered over a fitted preview ImageView.
 * Draws a translucent dim scrim outside the crop box, crisp white 1.5dp frame,
 * glowing sky-blue corner L-brackets, edge midpoint handles, and 3x3 rule-of-thirds guides.
 */
public class CropFrameOverlayView extends View {

    private static final float MIN_CROP_FRACTION = 0.18f;
    private static final float TRIM_EPSILON = 0.002f;

    private static final int SCRIM_COLOR = Color.parseColor("#99080E1E");
    private static final int DEFAULT_ACCENT_COLOR = Color.parseColor("#3B82F6");

    private static final int DRAG_NONE = 0;
    private static final int DRAG_MOVE = 1;
    private static final int DRAG_LEFT = 2;
    private static final int DRAG_TOP = 3;
    private static final int DRAG_RIGHT = 4;
    private static final int DRAG_BOTTOM = 5;
    private static final int DRAG_TOP_LEFT = 6;
    private static final int DRAG_TOP_RIGHT = 7;
    private static final int DRAG_BOTTOM_LEFT = 8;
    private static final int DRAG_BOTTOM_RIGHT = 9;

    public interface OnCropChangedListener {
        void onCropChanged(@NonNull DeletterboxCropHelper.CropRect cropRect);
    }

    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bracketGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgeHandlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF imageDisplayRect = new RectF();
    private final RectF cropPxRect = new RectF();

    private float normLeft = 0f;
    private float normTop = 0f;
    private float normRight = 1f;
    private float normBottom = 1f;

    @ColorInt
    private int accentColor = DEFAULT_ACCENT_COLOR;
    private int activeDragMode = DRAG_NONE;
    private float lastTouchX;
    private float lastTouchY;

    @Nullable
    private OnCropChangedListener cropChangedListener;

    public CropFrameOverlayView(@NonNull Context context) {
        super(context);
        init();
    }

    public CropFrameOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CropFrameOverlayView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        scrimPaint.setStyle(Paint.Style.FILL);
        scrimPaint.setColor(SCRIM_COLOR);

        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(dp(1.5f));
        framePaint.setColor(Color.parseColor("#F2FFFFFF"));

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(0.85f));
        gridPaint.setColor(Color.parseColor("#4CFFFFFF"));

        bracketGlowPaint.setStyle(Paint.Style.STROKE);
        bracketGlowPaint.setStrokeCap(Paint.Cap.ROUND);
        bracketGlowPaint.setStrokeJoin(Paint.Join.ROUND);
        bracketGlowPaint.setStrokeWidth(dp(6.5f));

        bracketPaint.setStyle(Paint.Style.STROKE);
        bracketPaint.setStrokeCap(Paint.Cap.ROUND);
        bracketPaint.setStrokeJoin(Paint.Join.ROUND);
        bracketPaint.setStrokeWidth(dp(3f));

        edgeHandlePaint.setStyle(Paint.Style.STROKE);
        edgeHandlePaint.setStrokeCap(Paint.Cap.ROUND);
        edgeHandlePaint.setStrokeWidth(dp(2.6f));

        syncAccentPaints();
    }

    public void setAccentColor(@ColorInt int color) {
        accentColor = color;
        syncAccentPaints();
        invalidate();
    }

    public void setOnCropChangedListener(@Nullable OnCropChangedListener listener) {
        this.cropChangedListener = listener;
    }

    public void setImageDisplayRect(@NonNull RectF displayRect) {
        imageDisplayRect.set(displayRect);
        syncPixelRectFromNormalized();
        invalidate();
    }

    public void setCropRect(@NonNull DeletterboxCropHelper.CropRect cropRect) {
        float l = clampUnit(cropRect.left);
        float t = clampUnit(cropRect.top);
        float r = clampUnit(cropRect.right);
        float b = clampUnit(cropRect.bottom);

        if (r - l < MIN_CROP_FRACTION) {
            float centerX = (l + r) * 0.5f;
            l = Math.max(0f, centerX - MIN_CROP_FRACTION * 0.5f);
            r = Math.min(1f, l + MIN_CROP_FRACTION);
            l = Math.max(0f, r - MIN_CROP_FRACTION);
        }
        if (b - t < MIN_CROP_FRACTION) {
            float centerY = (t + b) * 0.5f;
            t = Math.max(0f, centerY - MIN_CROP_FRACTION * 0.5f);
            b = Math.min(1f, t + MIN_CROP_FRACTION);
            t = Math.max(0f, b - MIN_CROP_FRACTION);
        }

        normLeft = l;
        normTop = t;
        normRight = r;
        normBottom = b;
        syncPixelRectFromNormalized();
        invalidate();
        notifyCropChanged();
    }

    @NonNull
    public DeletterboxCropHelper.CropRect getCropRect() {
        boolean hasTrim = normLeft > TRIM_EPSILON
                || normTop > TRIM_EPSILON
                || normRight < (1f - TRIM_EPSILON)
                || normBottom < (1f - TRIM_EPSILON);
        return new DeletterboxCropHelper.CropRect(normLeft, normTop, normRight, normBottom, hasTrim);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (imageDisplayRect.isEmpty() && w > 0 && h > 0) {
            imageDisplayRect.set(0f, 0f, w, h);
        }
        syncPixelRectFromNormalized();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int viewW = getWidth();
        int viewH = getHeight();
        if (viewW <= 0 || viewH <= 0 || cropPxRect.width() <= 1f || cropPxRect.height() <= 1f) {
            return;
        }

        float l = cropPxRect.left;
        float t = cropPxRect.top;
        float r = cropPxRect.right;
        float b = cropPxRect.bottom;

        // 1. Translucent dim scrim outside the crop box
        canvas.drawRect(0f, 0f, viewW, t, scrimPaint);
        canvas.drawRect(0f, b, viewW, viewH, scrimPaint);
        canvas.drawRect(0f, t, l, b, scrimPaint);
        canvas.drawRect(r, t, viewW, b, scrimPaint);

        // 2. Subtle 3x3 rule-of-thirds guides
        gridPaint.setAlpha(activeDragMode != DRAG_NONE ? 128 : 76);
        float thirdW = (r - l) / 3f;
        float thirdH = (b - t) / 3f;
        canvas.drawLine(l + thirdW, t, l + thirdW, b, gridPaint);
        canvas.drawLine(l + thirdW * 2f, t, l + thirdW * 2f, b, gridPaint);
        canvas.drawLine(l, t + thirdH, r, t + thirdH, gridPaint);
        canvas.drawLine(l, t + thirdH * 2f, r, t + thirdH * 2f, gridPaint);

        // 3. Crisp white 1.5dp inner frame
        canvas.drawRect(l, t, r, b, framePaint);

        // 4. Subtle midpoint drag pills on all 4 edges
        float edgePillHalf = Math.min(dp(11f), Math.min(r - l, b - t) * 0.14f);
        float midX = (l + r) * 0.5f;
        float midY = (t + b) * 0.5f;
        canvas.drawLine(midX - edgePillHalf, t, midX + edgePillHalf, t, edgeHandlePaint);
        canvas.drawLine(midX - edgePillHalf, b, midX + edgePillHalf, b, edgeHandlePaint);
        canvas.drawLine(l, midY - edgePillHalf, l, midY + edgePillHalf, edgeHandlePaint);
        canvas.drawLine(r, midY - edgePillHalf, r, midY + edgePillHalf, edgeHandlePaint);

        // 5. Glowing corner L-brackets (two-pass hardware-accelerated glow)
        float arm = Math.min(dp(20f), Math.min(r - l, b - t) * 0.28f);
        drawCornerL(canvas, l, t, 1f, 1f, arm, bracketGlowPaint);
        drawCornerL(canvas, r, t, -1f, 1f, arm, bracketGlowPaint);
        drawCornerL(canvas, l, b, 1f, -1f, arm, bracketGlowPaint);
        drawCornerL(canvas, r, b, -1f, -1f, arm, bracketGlowPaint);

        drawCornerL(canvas, l, t, 1f, 1f, arm, bracketPaint);
        drawCornerL(canvas, r, t, -1f, 1f, arm, bracketPaint);
        drawCornerL(canvas, l, b, 1f, -1f, arm, bracketPaint);
        drawCornerL(canvas, r, b, -1f, -1f, arm, bracketPaint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        if (imageDisplayRect.width() <= 1f || imageDisplayRect.height() <= 1f) {
            return false;
        }
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activeDragMode = resolveDragMode(x, y);
                if (activeDragMode == DRAG_NONE) {
                    return false;
                }
                lastTouchX = x;
                lastTouchY = y;
                requestParentDisallowIntercept(true);
                UiMotionHelper.tick(this);
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (activeDragMode == DRAG_NONE) {
                    return false;
                }
                float dx = x - lastTouchX;
                float dy = y - lastTouchY;
                lastTouchX = x;
                lastTouchY = y;
                applyDragDelta(dx, dy);
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (activeDragMode != DRAG_NONE) {
                    activeDragMode = DRAG_NONE;
                    requestParentDisallowIntercept(false);
                    invalidate();
                    return true;
                }
                return false;

            default:
                return super.onTouchEvent(event);
        }
    }

    private int resolveDragMode(float x, float y) {
        float cornerHit = dp(28f);
        float edgeHit = dp(22f);

        float l = cropPxRect.left;
        float t = cropPxRect.top;
        float r = cropPxRect.right;
        float b = cropPxRect.bottom;

        // Check 4 corners first (nearest corner wins if box is small)
        int bestCorner = DRAG_NONE;
        float bestDistSq = cornerHit * cornerHit;

        float dTl = distSq(x, y, l, t);
        if (dTl <= bestDistSq) {
            bestDistSq = dTl;
            bestCorner = DRAG_TOP_LEFT;
        }
        float dTr = distSq(x, y, r, t);
        if (dTr <= bestDistSq) {
            bestDistSq = dTr;
            bestCorner = DRAG_TOP_RIGHT;
        }
        float dBl = distSq(x, y, l, b);
        if (dBl <= bestDistSq) {
            bestDistSq = dBl;
            bestCorner = DRAG_BOTTOM_LEFT;
        }
        float dBr = distSq(x, y, r, b);
        if (dBr <= bestDistSq) {
            bestCorner = DRAG_BOTTOM_RIGHT;
        }
        if (bestCorner != DRAG_NONE) {
            return bestCorner;
        }

        // Check 4 edges
        boolean nearLeft = Math.abs(x - l) <= edgeHit && y >= t - edgeHit && y <= b + edgeHit;
        boolean nearRight = Math.abs(x - r) <= edgeHit && y >= t - edgeHit && y <= b + edgeHit;
        boolean nearTop = Math.abs(y - t) <= edgeHit && x >= l - edgeHit && x <= r + edgeHit;
        boolean nearBottom = Math.abs(y - b) <= edgeHit && x >= l - edgeHit && x <= r + edgeHit;

        if (nearLeft && nearTop) {
            return DRAG_TOP_LEFT;
        }
        if (nearRight && nearTop) {
            return DRAG_TOP_RIGHT;
        }
        if (nearLeft && nearBottom) {
            return DRAG_BOTTOM_LEFT;
        }
        if (nearRight && nearBottom) {
            return DRAG_BOTTOM_RIGHT;
        }
        if (nearLeft) {
            return DRAG_LEFT;
        }
        if (nearRight) {
            return DRAG_RIGHT;
        }
        if (nearTop) {
            return DRAG_TOP;
        }
        if (nearBottom) {
            return DRAG_BOTTOM;
        }

        // Check interior pan
        if (cropPxRect.contains(x, y)) {
            return DRAG_MOVE;
        }
        return DRAG_NONE;
    }

    private void applyDragDelta(float dx, float dy) {
        float dispW = imageDisplayRect.width();
        float dispH = imageDisplayRect.height();
        if (dispW <= 1f || dispH <= 1f) {
            return;
        }

        float minW = dispW * MIN_CROP_FRACTION;
        float minH = dispH * MIN_CROP_FRACTION;

        float l = cropPxRect.left;
        float t = cropPxRect.top;
        float r = cropPxRect.right;
        float b = cropPxRect.bottom;

        switch (activeDragMode) {
            case DRAG_MOVE: {
                float boxW = r - l;
                float boxH = b - t;
                float newL = clamp(l + dx, imageDisplayRect.left, imageDisplayRect.right - boxW);
                float newT = clamp(t + dy, imageDisplayRect.top, imageDisplayRect.bottom - boxH);
                l = newL;
                r = newL + boxW;
                t = newT;
                b = newT + boxH;
                break;
            }
            case DRAG_LEFT:
                l = clamp(l + dx, imageDisplayRect.left, r - minW);
                break;
            case DRAG_RIGHT:
                r = clamp(r + dx, l + minW, imageDisplayRect.right);
                break;
            case DRAG_TOP:
                t = clamp(t + dy, imageDisplayRect.top, b - minH);
                break;
            case DRAG_BOTTOM:
                b = clamp(b + dy, t + minH, imageDisplayRect.bottom);
                break;
            case DRAG_TOP_LEFT:
                l = clamp(l + dx, imageDisplayRect.left, r - minW);
                t = clamp(t + dy, imageDisplayRect.top, b - minH);
                break;
            case DRAG_TOP_RIGHT:
                r = clamp(r + dx, l + minW, imageDisplayRect.right);
                t = clamp(t + dy, imageDisplayRect.top, b - minH);
                break;
            case DRAG_BOTTOM_LEFT:
                l = clamp(l + dx, imageDisplayRect.left, r - minW);
                b = clamp(b + dy, t + minH, imageDisplayRect.bottom);
                break;
            case DRAG_BOTTOM_RIGHT:
                r = clamp(r + dx, l + minW, imageDisplayRect.right);
                b = clamp(b + dy, t + minH, imageDisplayRect.bottom);
                break;
            default:
                return;
        }

        cropPxRect.set(l, t, r, b);
        normLeft = clampUnit((l - imageDisplayRect.left) / dispW);
        normTop = clampUnit((t - imageDisplayRect.top) / dispH);
        normRight = clampUnit((r - imageDisplayRect.left) / dispW);
        normBottom = clampUnit((b - imageDisplayRect.top) / dispH);
        notifyCropChanged();
    }

    private void syncPixelRectFromNormalized() {
        if (imageDisplayRect.width() <= 0f || imageDisplayRect.height() <= 0f) {
            cropPxRect.setEmpty();
            return;
        }
        float w = imageDisplayRect.width();
        float h = imageDisplayRect.height();
        cropPxRect.set(
                imageDisplayRect.left + normLeft * w,
                imageDisplayRect.top + normTop * h,
                imageDisplayRect.left + normRight * w,
                imageDisplayRect.top + normBottom * h
        );
    }

    private void syncAccentPaints() {
        bracketGlowPaint.setColor(withAlpha(accentColor, 108));
        bracketPaint.setColor(accentColor);
        edgeHandlePaint.setColor(withAlpha(Color.WHITE, 230));
    }

    private void drawCornerL(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float dirX,
            float dirY,
            float arm,
            @NonNull Paint paint
    ) {
        canvas.drawLine(cx, cy, cx + dirX * arm, cy, paint);
        canvas.drawLine(cx, cy, cx, cy + dirY * arm, paint);
    }

    private void notifyCropChanged() {
        if (cropChangedListener != null) {
            cropChangedListener.onCropChanged(getCropRect());
        }
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        ViewParent parent = getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private static float distSq(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampUnit(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    @ColorInt
    private static int withAlpha(@ColorInt int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
