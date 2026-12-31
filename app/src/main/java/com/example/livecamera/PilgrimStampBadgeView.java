package com.example.livecamera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Custom Japanese shrine / station ink stamp badge view supporting all 5 authentic
 * {@link PilgrimAchievementHelper.StampShape} silhouettes (circular shrine, square hanko,
 * octagonal station stamp, 8-lobe sakura petal seal, and diamond crest).
 * Zero allocations inside {@link #onDraw(Canvas)}.
 */
public class PilgrimStampBadgeView extends View {

    private static final float DEFAULT_SIZE_DP = 96f;
    private static final String HEADER_LABEL = "巡礼記念";
    private static final String LOCKED_LABEL = "未解锁";
    private static final String UNLOCKED_FALLBACK_DATE = "巡礼済";

    private final Paint washPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ornamentStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ornamentFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint kanjiTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint lockBadgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockBadgeStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockIconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockShacklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path outerShapePath = new Path();
    private final Path innerShapePath = new Path();
    private final Path ornamentStrokePath = new Path();
    private final Path ornamentFillPath = new Path();
    private final RectF topArcRect = new RectF();
    private final Path topArcPath = new Path();

    private final RectF lockBodyRect = new RectF();
    private final RectF lockShackleRect = new RectF();
    private final Path lockShacklePath = new Path();

    private DashPathEffect lockedDashEffect;

    private float density = 1f;
    private float centerX;
    private float centerY;
    private float stampRadius;
    private float topLabelBaselineY;
    private float kanjiBaselineY;
    private float bottomBaselineY;
    private float lockCx;
    private float lockCy;
    private float lockBadgeRadius;

    private boolean isUnlocked = false;
    private boolean darkTheme = false;
    @NonNull
    private PilgrimAchievementHelper.StampPalette stampPalette = PilgrimAchievementHelper.StampPalette.CRIMSON;
    @NonNull
    private PilgrimAchievementHelper.StampShape stampShape = PilgrimAchievementHelper.StampShape.CIRCULAR_SHRINE;
    @NonNull
    private String kanjiSeal = "初踏";
    @NonNull
    private String bottomLabel = LOCKED_LABEL;

    public PilgrimStampBadgeView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public PilgrimStampBadgeView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PilgrimStampBadgeView(
            @NonNull Context context,
            @Nullable AttributeSet attrs,
            int defStyleAttr
    ) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(@NonNull Context context) {
        density = context.getResources().getDisplayMetrics().density;
        lockedDashEffect = new DashPathEffect(new float[] {4f * density, 3f * density}, 0f);

        washPaint.setStyle(Paint.Style.FILL);

        outerRingPaint.setStyle(Paint.Style.STROKE);
        outerRingPaint.setStrokeJoin(Paint.Join.ROUND);

        innerRingPaint.setStyle(Paint.Style.STROKE);
        innerRingPaint.setStrokeJoin(Paint.Join.ROUND);

        ornamentStrokePaint.setStyle(Paint.Style.STROKE);
        ornamentStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        ornamentFillPaint.setStyle(Paint.Style.FILL);

        topTextPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        topTextPaint.setTextAlign(Paint.Align.CENTER);
        topTextPaint.setLetterSpacing(0.12f);

        kanjiTextPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        kanjiTextPaint.setTextAlign(Paint.Align.CENTER);
        kanjiTextPaint.setLetterSpacing(0.06f);

        bottomTextPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        bottomTextPaint.setTextAlign(Paint.Align.CENTER);

        lockBadgeBgPaint.setStyle(Paint.Style.FILL);
        lockBadgeStrokePaint.setStyle(Paint.Style.STROKE);
        lockIconFillPaint.setStyle(Paint.Style.FILL);
        lockShacklePaint.setStyle(Paint.Style.STROKE);
        lockShacklePaint.setStrokeCap(Paint.Cap.ROUND);

        applyColors();
    }

    public void bindStamp(
            @NonNull PilgrimAchievementHelper.StampAchievement achievement,
            boolean isDarkTheme
    ) {
        this.isUnlocked = achievement.unlocked;
        this.darkTheme = isDarkTheme;
        this.stampPalette = achievement.palette;
        this.stampShape = achievement.shape;
        this.kanjiSeal = achievement.kanjiSeal;
        if (achievement.unlocked) {
            this.bottomLabel = achievement.formattedUnlockDate.isEmpty()
                    ? UNLOCKED_FALLBACK_DATE
                    : achievement.formattedUnlockDate;
        } else {
            this.bottomLabel = LOCKED_LABEL;
        }
        setContentDescription(
                achievement.title + "，" + achievement.shape.displayLabel + "，"
                        + (achievement.unlocked ? "已解锁" : "未解锁")
        );
        applyColors();
        if (stampRadius > 0f) {
            rebuildShapePaths();
            updateTextMetrics();
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredPx = Math.round(DEFAULT_SIZE_DP * density);
        int width = resolveSize(desiredPx + getPaddingLeft() + getPaddingRight(), widthMeasureSpec);
        int height = resolveSize(desiredPx + getPaddingTop() + getPaddingBottom(), heightMeasureSpec);
        int side = Math.min(width, height);
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateGeometry(w, h);
    }

    private void updateGeometry(int w, int h) {
        int availW = Math.max(0, w - getPaddingLeft() - getPaddingRight());
        int availH = Math.max(0, h - getPaddingTop() - getPaddingBottom());
        int side = Math.min(availW, availH);
        centerX = getPaddingLeft() + availW * 0.5f;
        centerY = getPaddingTop() + availH * 0.5f;
        if (side <= 0) {
            stampRadius = 0f;
            return;
        }

        stampRadius = side * 0.445f;
        float outerStroke = Math.max(1.8f * density, stampRadius * 0.068f);
        float innerStroke = Math.max(1.0f * density, stampRadius * 0.030f);

        outerRingPaint.setStrokeWidth(outerStroke);
        innerRingPaint.setStrokeWidth(innerStroke);
        ornamentStrokePaint.setStrokeWidth(Math.max(0.8f * density, stampRadius * 0.024f));

        rebuildShapePaths();
        updateTextMetrics();

        // Upright padlock badge on bottom-right rim
        lockBadgeRadius = Math.max(8f * density, stampRadius * 0.27f);
        lockCx = centerX + stampRadius * 0.68f;
        lockCy = centerY + stampRadius * 0.68f;
        lockBadgeStrokePaint.setStrokeWidth(Math.max(1.1f * density, lockBadgeRadius * 0.12f));

        float bodyW = lockBadgeRadius * 0.90f;
        float bodyH = lockBadgeRadius * 0.68f;
        float bodyTop = lockCy - bodyH * 0.20f;
        lockBodyRect.set(lockCx - bodyW * 0.5f, bodyTop, lockCx + bodyW * 0.5f, bodyTop + bodyH);

        float shackleR = bodyW * 0.30f;
        lockShackleRect.set(
                lockCx - shackleR,
                bodyTop - shackleR * 1.45f,
                lockCx + shackleR,
                bodyTop + shackleR * 0.55f
        );
        lockShacklePath.reset();
        lockShacklePath.addArc(lockShackleRect, 180f, 180f);
        lockShacklePaint.setStrokeWidth(Math.max(1.3f * density, lockBadgeRadius * 0.15f));
    }

    private void rebuildShapePaths() {
        float outerStroke = outerRingPaint.getStrokeWidth();
        float outerR = Math.max(1f, stampRadius - outerStroke * 0.5f);
        PilgrimAchievementHelper.buildStampOutlinePath(outerShapePath, stampShape, centerX, centerY, outerR);

        innerShapePath.reset();
        if (stampShape == PilgrimAchievementHelper.StampShape.PETAL_SAKURA) {
            innerShapePath.addCircle(centerX, centerY, stampRadius * 0.74f, Path.Direction.CW);
        } else {
            PilgrimAchievementHelper.buildStampOutlinePath(
                    innerShapePath, stampShape, centerX, centerY, stampRadius * 0.85f
            );
        }

        ornamentStrokePath.reset();
        ornamentFillPath.reset();
        topArcPath.reset();

        switch (stampShape) {
            case CIRCULAR_SHRINE: {
                float arcR = stampRadius * 0.695f;
                topArcRect.set(centerX - arcR, centerY - arcR, centerX + arcR, centerY + arcR);
                topArcPath.addArc(topArcRect, 200f, 140f);
                float barHalf = stampRadius * 0.58f;
                ornamentStrokePath.moveTo(centerX - barHalf, centerY - stampRadius * 0.34f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY - stampRadius * 0.34f);
                ornamentStrokePath.moveTo(centerX - barHalf, centerY + stampRadius * 0.35f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY + stampRadius * 0.35f);
                float dotOff = stampRadius * 0.72f;
                float dotR = Math.max(1.2f * density, stampRadius * 0.032f);
                ornamentFillPath.addCircle(centerX - dotOff, centerY, dotR, Path.Direction.CW);
                ornamentFillPath.addCircle(centerX + dotOff, centerY, dotR, Path.Direction.CW);
                break;
            }
            case SQUARE_HANKO: {
                float h = stampRadius * 0.64f;
                float vHalf = stampRadius * 0.31f;
                // Left/right vertical hanko rails + horizontal inner separators
                ornamentStrokePath.moveTo(centerX - h, centerY - vHalf);
                ornamentStrokePath.lineTo(centerX - h, centerY + vHalf);
                ornamentStrokePath.moveTo(centerX + h, centerY - vHalf);
                ornamentStrokePath.lineTo(centerX + h, centerY + vHalf);
                ornamentStrokePath.moveTo(centerX - h * 0.80f, centerY - stampRadius * 0.33f);
                ornamentStrokePath.lineTo(centerX + h * 0.80f, centerY - stampRadius * 0.33f);
                ornamentStrokePath.moveTo(centerX - h * 0.80f, centerY + stampRadius * 0.34f);
                ornamentStrokePath.lineTo(centerX + h * 0.80f, centerY + stampRadius * 0.34f);
                break;
            }
            case OCTAGON_STATION: {
                // Railway top/bottom ticks + left/right diamond pips
                float tickStep = stampRadius * 0.14f;
                float tickOuter = stampRadius * 0.77f;
                float tickInner = stampRadius * 0.69f;
                for (int i = -2; i <= 2; i++) {
                    float tx = centerX + i * tickStep;
                    ornamentStrokePath.moveTo(tx, centerY - tickOuter);
                    ornamentStrokePath.lineTo(tx, centerY - tickInner);
                    ornamentStrokePath.moveTo(tx, centerY + tickInner);
                    ornamentStrokePath.lineTo(tx, centerY + tickOuter);
                }
                float barHalf = stampRadius * 0.54f;
                ornamentStrokePath.moveTo(centerX - barHalf, centerY - stampRadius * 0.32f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY - stampRadius * 0.32f);
                ornamentStrokePath.moveTo(centerX - barHalf, centerY + stampRadius * 0.33f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY + stampRadius * 0.33f);
                float pipOff = stampRadius * 0.71f;
                float pipSize = Math.max(1.8f * density, stampRadius * 0.048f);
                addDiamondToPath(ornamentFillPath, centerX - pipOff, centerY, pipSize);
                addDiamondToPath(ornamentFillPath, centerX + pipOff, centerY, pipSize);
                break;
            }
            case PETAL_SAKURA: {
                float dotR = stampRadius * 0.855f;
                float pipR = Math.max(1.1f * density, stampRadius * 0.028f);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.toRadians(i * 45.0);
                    float px = centerX + (float) (dotR * Math.cos(angle));
                    float py = centerY + (float) (dotR * Math.sin(angle));
                    ornamentFillPath.addCircle(px, py, pipR, Path.Direction.CW);
                }
                float barHalf = stampRadius * 0.48f;
                ornamentStrokePath.moveTo(centerX - barHalf, centerY - stampRadius * 0.31f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY - stampRadius * 0.31f);
                ornamentStrokePath.moveTo(centerX - barHalf, centerY + stampRadius * 0.32f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY + stampRadius * 0.32f);
                break;
            }
            case DIAMOND_CREST: {
                float starOff = stampRadius * 0.72f;
                float starSize = Math.max(2.2f * density, stampRadius * 0.060f);
                addFourPointStarToPath(ornamentFillPath, centerX, centerY - starOff, starSize);
                addFourPointStarToPath(ornamentFillPath, centerX, centerY + starOff, starSize);
                addFourPointStarToPath(ornamentFillPath, centerX - starOff, centerY, starSize);
                addFourPointStarToPath(ornamentFillPath, centerX + starOff, centerY, starSize);
                float barHalf = stampRadius * 0.45f;
                ornamentStrokePath.moveTo(centerX - barHalf, centerY - stampRadius * 0.29f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY - stampRadius * 0.29f);
                ornamentStrokePath.moveTo(centerX - barHalf, centerY + stampRadius * 0.30f);
                ornamentStrokePath.lineTo(centerX + barHalf, centerY + stampRadius * 0.30f);
                break;
            }
            default:
                break;
        }
    }

    private void updateTextMetrics() {
        if (stampRadius <= 0f) {
            return;
        }
        boolean compactInterior = stampShape == PilgrimAchievementHelper.StampShape.PETAL_SAKURA
                || stampShape == PilgrimAchievementHelper.StampShape.DIAMOND_CREST;
        topTextPaint.setTextSize(stampRadius * (compactInterior ? 0.140f : 0.158f));
        kanjiTextPaint.setTextSize(stampRadius * (compactInterior ? 0.415f : 0.460f));
        bottomTextPaint.setTextSize(stampRadius * (compactInterior ? 0.130f : 0.142f));

        topLabelBaselineY = centerY - stampRadius * (compactInterior ? 0.44f : 0.49f)
                - (topTextPaint.descent() + topTextPaint.ascent()) * 0.5f;
        kanjiBaselineY = centerY - (kanjiTextPaint.descent() + kanjiTextPaint.ascent()) * 0.5f;
        bottomBaselineY = centerY + stampRadius * (compactInterior ? 0.49f : 0.54f)
                - (bottomTextPaint.descent() + bottomTextPaint.ascent()) * 0.5f;
    }

    private void applyColors() {
        if (isUnlocked) {
            int inkColor = PilgrimAchievementHelper.resolveStampInkColor(stampPalette, darkTheme);
            int washColor = PilgrimAchievementHelper.resolveStampWashColor(stampPalette, darkTheme);
            washPaint.setColor(withAlpha(washColor, darkTheme ? 215 : 196));
            outerRingPaint.setColor(inkColor);
            outerRingPaint.setPathEffect(null);
            innerRingPaint.setColor(withAlpha(inkColor, 200));
            innerRingPaint.setPathEffect(null);
            ornamentStrokePaint.setColor(withAlpha(inkColor, 150));
            ornamentFillPaint.setColor(inkColor);
            topTextPaint.setColor(inkColor);
            kanjiTextPaint.setColor(inkColor);
            bottomTextPaint.setColor(inkColor);
        } else {
            int mutedInk = darkTheme
                    ? Color.parseColor("#6D7AA0")
                    : Color.parseColor("#8A95B2");
            int mutedWash = darkTheme
                    ? Color.parseColor("#212A48")
                    : Color.parseColor("#EDF1FA");
            washPaint.setColor(withAlpha(mutedWash, darkTheme ? 150 : 175));
            outerRingPaint.setColor(withAlpha(mutedInk, darkTheme ? 145 : 150));
            outerRingPaint.setPathEffect(lockedDashEffect);
            innerRingPaint.setColor(withAlpha(mutedInk, darkTheme ? 100 : 105));
            innerRingPaint.setPathEffect(null);
            ornamentStrokePaint.setColor(withAlpha(mutedInk, 88));
            ornamentFillPaint.setColor(withAlpha(mutedInk, 108));
            topTextPaint.setColor(withAlpha(mutedInk, 125));
            kanjiTextPaint.setColor(withAlpha(mutedInk, 132));
            bottomTextPaint.setColor(withAlpha(mutedInk, 145));

            lockBadgeBgPaint.setColor(darkTheme
                    ? Color.parseColor("#1B2440")
                    : Color.parseColor("#FFFFFF"));
            lockBadgeStrokePaint.setColor(withAlpha(mutedInk, darkTheme ? 185 : 165));
            lockIconFillPaint.setColor(mutedInk);
            lockShacklePaint.setColor(mutedInk);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (stampRadius <= 0f) {
            return;
        }

        canvas.save();
        canvas.rotate(stampShape.tiltDegrees, centerX, centerY);

        // Multi-shape silhouette wash + double frame
        canvas.drawPath(outerShapePath, washPaint);
        canvas.drawPath(outerShapePath, outerRingPaint);
        canvas.drawPath(innerShapePath, innerRingPaint);

        // Precomputed shape-specific ornaments
        if (!ornamentStrokePath.isEmpty()) {
            canvas.drawPath(ornamentStrokePath, ornamentStrokePaint);
        }
        if (!ornamentFillPath.isEmpty()) {
            canvas.drawPath(ornamentFillPath, ornamentFillPaint);
        }

        // Top header "巡礼記念" (curved on circular shrine, crisp centered on geometric seals)
        if (stampShape == PilgrimAchievementHelper.StampShape.CIRCULAR_SHRINE) {
            canvas.drawTextOnPath(HEADER_LABEL, topArcPath, 0f, 0f, topTextPaint);
        } else {
            canvas.drawText(HEADER_LABEL, centerX, topLabelBaselineY, topTextPaint);
        }

        // Bold centered 2-char kanji seal
        canvas.drawText(kanjiSeal, centerX, kanjiBaselineY, kanjiTextPaint);

        // Bottom unlock date or "未解锁"
        canvas.drawText(bottomLabel, centerX, bottomBaselineY, bottomTextPaint);

        canvas.restore();

        if (!isUnlocked) {
            canvas.drawCircle(lockCx, lockCy, lockBadgeRadius, lockBadgeBgPaint);
            canvas.drawCircle(lockCx, lockCy, lockBadgeRadius, lockBadgeStrokePaint);
            canvas.drawPath(lockShacklePath, lockShacklePaint);
            float cornerR = lockBadgeRadius * 0.16f;
            canvas.drawRoundRect(lockBodyRect, cornerR, cornerR, lockIconFillPaint);
        }
    }

    private static void addDiamondToPath(@NonNull Path path, float cx, float cy, float size) {
        path.moveTo(cx, cy - size);
        path.lineTo(cx + size, cy);
        path.lineTo(cx, cy + size);
        path.lineTo(cx - size, cy);
        path.close();
    }

    private static void addFourPointStarToPath(@NonNull Path path, float cx, float cy, float size) {
        float inner = size * 0.30f;
        path.moveTo(cx, cy - size);
        path.lineTo(cx + inner, cy - inner);
        path.lineTo(cx + size, cy);
        path.lineTo(cx + inner, cy + inner);
        path.lineTo(cx, cy + size);
        path.lineTo(cx - inner, cy + inner);
        path.lineTo(cx - size, cy);
        path.lineTo(cx - inner, cy - inner);
        path.close();
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }
}
