package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 5-theme Japanese shrine / station stamp gallery BottomSheetDialog.
 * Displays the user's passport rank, overall progress bar, a scrollable 2-column grid of
 * all 12 multi-silhouette stamps, and an interactive detail customizer with live 3:4 preview
 * across 4 souvenir card design styles.
 */
public final class PilgrimAchievementSheet {

    private PilgrimAchievementSheet() {
    }

    @Nullable
    public static BottomSheetDialog show(
            @NonNull AppCompatActivity activity,
            @Nullable List<PilgrimRecord> records
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        PilgrimAchievementHelper.AchievementSummary summary = PilgrimAchievementHelper.evaluate(records);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;

        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 20));
        AppThemeStyler.applyToBottomSheet(activity, root);

        // Drag handle pill
        View handle = new View(activity);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(activity, 14);
        root.addView(handle, handleLp);

        // Header row: title + rank badge
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headerRowLp.bottomMargin = dp(activity, 12);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("✦ 巡礼护照 · 朱印成就馆");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        titleLp.setMarginEnd(dp(activity, 8));
        headerRow.addView(tvTitle, titleLp);

        TextView tvRankBadge = new TextView(activity);
        tvRankBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvRankBadge.setText(summary.rankTitle);
        tvRankBadge.setTextColor(readableAccent);
        tvRankBadge.setTextSize(11.5f);
        tvRankBadge.setTypeface(null, Typeface.BOLD);
        tvRankBadge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        GradientDrawable rankBg = new GradientDrawable();
        rankBg.setShape(GradientDrawable.RECTANGLE);
        rankBg.setCornerRadius(dp(activity, 999));
        rankBg.setColor(palette.softPrimaryBg);
        rankBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(readableAccent, palette.isDark ? 110 : 75));
        tvRankBadge.setBackground(rankBg);
        headerRow.addView(tvRankBadge);
        root.addView(headerRow, headerRowLp);

        // Progress summary inset card
        MaterialCardView summaryCard = new MaterialCardView(activity);
        summaryCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        summaryCard.setRadius(dp(activity, 16));
        summaryCard.setCardElevation(0f);
        summaryCard.setCardBackgroundColor(palette.surfaceElevated);
        summaryCard.setStrokeColor(palette.stroke);
        summaryCard.setStrokeWidth(Math.max(1, dp(activity, 1)));
        LinearLayout.LayoutParams summaryCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        summaryCardLp.bottomMargin = dp(activity, 14);

        LinearLayout summaryInner = new LinearLayout(activity);
        summaryInner.setOrientation(LinearLayout.VERTICAL);
        summaryInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

        LinearLayout progressLabelRow = new LinearLayout(activity);
        progressLabelRow.setOrientation(LinearLayout.HORIZONTAL);
        progressLabelRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvProgressCount = new TextView(activity);
        tvProgressCount.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvProgressCount.setText("已点亮 " + summary.unlockedCount + " / " + summary.totalCount + " 枚朱印");
        tvProgressCount.setTextColor(palette.textPrimary);
        tvProgressCount.setTextSize(13.5f);
        tvProgressCount.setTypeface(null, Typeface.BOLD);
        progressLabelRow.addView(tvProgressCount, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        TextView tvPercent = new TextView(activity);
        tvPercent.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvPercent.setText(summary.completionPercent + "%");
        tvPercent.setTextColor(readableAccent);
        tvPercent.setTextSize(13.5f);
        tvPercent.setTypeface(null, Typeface.BOLD);
        progressLabelRow.addView(tvPercent);
        summaryInner.addView(progressLabelRow);

        // Smooth horizontal progress track + animated fill bar
        FrameLayout progressTrack = new FrameLayout(activity);
        progressTrack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(activity, 99));
        trackBg.setColor(palette.placeholderBg);
        progressTrack.setBackground(trackBg);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 8)
        );
        trackLp.topMargin = dp(activity, 8);
        trackLp.bottomMargin = dp(activity, 6);

        View progressFill = new View(activity);
        progressFill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable fillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {palette.primary, palette.secondaryAccent}
        );
        fillBg.setCornerRadius(dp(activity, 99));
        progressFill.setBackground(fillBg);
        progressTrack.addView(progressFill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        float targetRatio = Math.max(0f, Math.min(1f, summary.unlockedCount / (float) summary.totalCount));
        progressFill.setPivotX(0f);
        progressFill.setScaleX(0f);
        progressTrack.post(() -> {
            progressFill.setPivotX(0f);
            progressFill.animate()
                    .scaleX(targetRatio)
                    .setDuration(420L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        });
        summaryInner.addView(progressTrack, trackLp);

        TextView tvSummaryHint = new TextView(activity);
        tvSummaryHint.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSummaryHint.setText(summary.unlockedCount > 0
                ? "点击已点亮朱印可切换 4 种画风预览并分享专属成就卡"
                : "完成巡礼实拍与圣地打卡，逐枚集齐 5 种造型 12 枚专属朱印");
        tvSummaryHint.setTextColor(palette.textSecondary);
        tvSummaryHint.setTextSize(11.5f);
        summaryInner.addView(tvSummaryHint);

        summaryCard.addView(summaryInner);
        root.addView(summaryCard, summaryCardLp);

        // Scrollable 2-column grid of all 12 stamps
        LinearLayout scrollContent = AppThemeStyler.createSheetScrollContainer(activity, root);
        scrollContent.setPadding(0, 0, 0, dp(activity, 8));

        List<View> animatedCards = new ArrayList<>(summary.achievements.size());
        int cardGap = dp(activity, 10);
        int totalItems = summary.achievements.size();
        for (int i = 0; i < totalItems; i += 2) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i + 2 < totalItems) {
                rowLp.bottomMargin = cardGap;
            }

            PilgrimAchievementHelper.StampAchievement leftStamp = summary.achievements.get(i);
            MaterialCardView leftCard = createStampCard(activity, palette, leftStamp, summary);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            );
            leftLp.setMarginEnd(cardGap / 2);
            row.addView(leftCard, leftLp);
            animatedCards.add(leftCard);

            if (i + 1 < totalItems) {
                PilgrimAchievementHelper.StampAchievement rightStamp = summary.achievements.get(i + 1);
                MaterialCardView rightCard = createStampCard(activity, palette, rightStamp, summary);
                LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
                );
                rightLp.setMarginStart(cardGap / 2);
                row.addView(rightCard, rightLp);
                animatedCards.add(rightCard);
            } else {
                View spacer = new View(activity);
                LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
                );
                spacerLp.setMarginStart(cardGap / 2);
                row.addView(spacer, spacerLp);
            }

            scrollContent.addView(row, rowLp);
        }

        AppThemeStyler.presentBottomSheet(dialog, root);
        UiMotionHelper.staggerSpringPopInList(36L, animatedCards);
        return dialog;
    }

    @NonNull
    private static MaterialCardView createStampCard(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAchievementHelper.StampAchievement achievement,
            @NonNull PilgrimAchievementHelper.AchievementSummary summary
    ) {
        int inkColor = PilgrimAchievementHelper.resolveStampInkColor(achievement.palette, palette.isDark);
        int washColor = PilgrimAchievementHelper.resolveStampWashColor(achievement.palette, palette.isDark);

        MaterialCardView card = new MaterialCardView(activity);
        card.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        card.setRadius(dp(activity, 16));
        card.setCardElevation(0f);
        card.setStrokeWidth(Math.max(1, dp(activity, 1)));
        if (achievement.unlocked) {
            card.setCardBackgroundColor(palette.surface);
            card.setStrokeColor(withAlpha(inkColor, palette.isDark ? 128 : 95));
        } else {
            card.setCardBackgroundColor(palette.surfaceElevated);
            card.setStrokeColor(palette.stroke);
        }

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 11));

        // Subtle collectible silhouette tag
        TextView tvShapeTag = new TextView(activity);
        tvShapeTag.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvShapeTag.setText(achievement.shape.displayLabel);
        tvShapeTag.setTextSize(10f);
        tvShapeTag.setTypeface(null, Typeface.BOLD);
        tvShapeTag.setTextColor(achievement.unlocked ? inkColor : palette.textSecondary);
        tvShapeTag.setPadding(dp(activity, 7), dp(activity, 2), dp(activity, 7), dp(activity, 2));
        GradientDrawable tagBg = new GradientDrawable();
        tagBg.setCornerRadius(dp(activity, 999));
        tagBg.setColor(achievement.unlocked ? washColor : palette.placeholderBg);
        tvShapeTag.setBackground(tagBg);
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tagLp.bottomMargin = dp(activity, 6);
        inner.addView(tvShapeTag, tagLp);

        PilgrimStampBadgeView badgeView = new PilgrimStampBadgeView(activity);
        badgeView.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        badgeView.bindStamp(achievement, palette.isDark);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                dp(activity, 84), dp(activity, 84)
        );
        badgeLp.bottomMargin = dp(activity, 7);
        inner.addView(badgeView, badgeLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(achievement.title);
        tvTitle.setTextColor(achievement.unlocked ? palette.textPrimary : palette.textSecondary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        inner.addView(tvTitle);

        TextView tvSubtitle = new TextView(activity);
        tvSubtitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSubtitle.setText(achievement.subtitle);
        tvSubtitle.setTextColor(palette.textSecondary);
        tvSubtitle.setTextSize(11f);
        tvSubtitle.setGravity(Gravity.CENTER);
        tvSubtitle.setMaxLines(2);
        tvSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(activity, 2);
        subLp.bottomMargin = dp(activity, 8);
        inner.addView(tvSubtitle, subLp);

        if (achievement.unlocked) {
            TextView tvDatePill = new TextView(activity);
            tvDatePill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            String label = achievement.formattedUnlockDate.isEmpty()
                    ? "✦ 已点亮 · 分享"
                    : "✦ " + achievement.formattedUnlockDate;
            tvDatePill.setText(label);
            tvDatePill.setTextColor(inkColor);
            tvDatePill.setTextSize(10.5f);
            tvDatePill.setTypeface(null, Typeface.BOLD);
            tvDatePill.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setCornerRadius(dp(activity, 999));
            pillBg.setColor(washColor);
            pillBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(inkColor, palette.isDark ? 105 : 75));
            tvDatePill.setBackground(pillBg);
            inner.addView(tvDatePill);
        } else {
            FrameLayout miniTrack = new FrameLayout(activity);
            miniTrack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            GradientDrawable miniTrackBg = new GradientDrawable();
            miniTrackBg.setCornerRadius(dp(activity, 99));
            miniTrackBg.setColor(palette.placeholderBg);
            miniTrack.setBackground(miniTrackBg);
            LinearLayout.LayoutParams miniTrackLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(activity, 5)
            );
            miniTrackLp.leftMargin = dp(activity, 6);
            miniTrackLp.rightMargin = dp(activity, 6);
            miniTrackLp.bottomMargin = dp(activity, 4);

            View miniFill = new View(activity);
            miniFill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            GradientDrawable miniFillBg = new GradientDrawable();
            miniFillBg.setCornerRadius(dp(activity, 99));
            miniFillBg.setColor(withAlpha(palette.primary, palette.isDark ? 175 : 155));
            miniFill.setBackground(miniFillBg);
            miniFill.setPivotX(0f);
            miniFill.setScaleX(achievement.progressFraction);
            miniTrack.addView(miniFill, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            inner.addView(miniTrack, miniTrackLp);

            TextView tvProgress = new TextView(activity);
            tvProgress.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            int shown = Math.min(achievement.currentProgress, achievement.targetProgress);
            tvProgress.setText("进度 " + shown + " / " + achievement.targetProgress);
            tvProgress.setTextColor(palette.textSecondary);
            tvProgress.setTextSize(10.5f);
            tvProgress.setGravity(Gravity.CENTER);
            inner.addView(tvProgress);
        }

        card.addView(inner);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> {
            if (achievement.unlocked) {
                UiMotionHelper.confirm(v);
                showUnlockedStampDetailSheet(activity, palette, achievement, summary);
            } else {
                UiMotionHelper.tick(v);
                int remaining = Math.max(1, achievement.targetProgress - achievement.currentProgress);
                int shown = Math.min(achievement.currentProgress, achievement.targetProgress);
                Toast.makeText(
                        activity,
                        "「" + achievement.title + "」尚未解锁：还差 " + remaining + " 次达成（当前 "
                                + shown + "/" + achievement.targetProgress + "）",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
        return card;
    }

    private static void showUnlockedStampDetailSheet(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAchievementHelper.StampAchievement achievement,
            @NonNull PilgrimAchievementHelper.AchievementSummary summary
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        int inkColor = PilgrimAchievementHelper.resolveStampInkColor(achievement.palette, palette.isDark);
        int washColor = PilgrimAchievementHelper.resolveStampWashColor(achievement.palette, palette.isDark);

        final ExecutorService previewExecutor = Executors.newSingleThreadExecutor();
        final AtomicInteger renderGeneration = new AtomicInteger(0);
        final AtomicReference<Bitmap> displayedPreviewRef = new AtomicReference<>(null);
        final PilgrimAchievementHelper.CardStyle[] selectedStyle = {achievement.defaultCardStyle};

        BottomSheetDialog detailDialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 20));
        AppThemeStyler.applyToBottomSheet(activity, root);

        View handle = new View(activity);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 12);
        root.addView(handle, hLp);

        // Scrollable detail content so CTA buttons remain pinned and never clip on shorter screens
        LinearLayout scrollBody = AppThemeStyler.createSheetScrollContainer(activity, root);
        scrollBody.setGravity(Gravity.CENTER_HORIZONTAL);
        scrollBody.setPadding(0, 0, 0, dp(activity, 12));

        // Compact header strip: stamp badge + title/subtitle/meta
        LinearLayout topInfoRow = new LinearLayout(activity);
        topInfoRow.setOrientation(LinearLayout.HORIZONTAL);
        topInfoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topInfoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        topInfoLp.bottomMargin = dp(activity, 14);

        PilgrimStampBadgeView headerBadge = new PilgrimStampBadgeView(activity);
        headerBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        headerBadge.bindStamp(achievement, palette.isDark);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                dp(activity, 64), dp(activity, 64)
        );
        badgeLp.setMarginEnd(dp(activity, 12));
        topInfoRow.addView(headerBadge, badgeLp);

        LinearLayout infoTexts = new LinearLayout(activity);
        infoTexts.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(achievement.title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        infoTexts.addView(tvTitle);

        TextView tvSubtitle = new TextView(activity);
        tvSubtitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSubtitle.setText(achievement.subtitle);
        tvSubtitle.setTextColor(palette.textSecondary);
        tvSubtitle.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(activity, 2);
        subLp.bottomMargin = dp(activity, 6);
        infoTexts.addView(tvSubtitle, subLp);

        TextView tvMetaPill = new TextView(activity);
        tvMetaPill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        String metaText = achievement.formattedUnlockDate.isEmpty()
                ? ("✦ " + achievement.shape.displayLabel + " · " + summary.rankTitle)
                : ("✦ " + achievement.formattedUnlockDate + " · " + achievement.shape.displayLabel);
        tvMetaPill.setText(metaText);
        tvMetaPill.setTextColor(inkColor);
        tvMetaPill.setTextSize(11f);
        tvMetaPill.setTypeface(null, Typeface.BOLD);
        tvMetaPill.setPadding(dp(activity, 9), dp(activity, 3), dp(activity, 9), dp(activity, 3));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(activity, 999));
        pillBg.setColor(washColor);
        pillBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(inkColor, palette.isDark ? 120 : 85));
        tvMetaPill.setBackground(pillBg);
        infoTexts.addView(tvMetaPill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        topInfoRow.addView(infoTexts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));
        scrollBody.addView(topInfoRow, topInfoLp);

        // 3:4 Live Share Card Preview Frame
        int previewWidth = dp(activity, 210);
        int previewHeight = dp(activity, 280);
        MaterialCardView previewCard = new MaterialCardView(activity);
        previewCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        previewCard.setRadius(dp(activity, 18));
        previewCard.setCardElevation(dp(activity, palette.isDark ? 2 : 3));
        previewCard.setCardBackgroundColor(palette.surfaceElevated);
        previewCard.setStrokeColor(palette.stroke);
        previewCard.setStrokeWidth(Math.max(1, dp(activity, 1)));
        LinearLayout.LayoutParams previewCardLp = new LinearLayout.LayoutParams(previewWidth, previewHeight);
        previewCardLp.gravity = Gravity.CENTER_HORIZONTAL;
        previewCardLp.bottomMargin = dp(activity, 14);

        FrameLayout previewFrame = new FrameLayout(activity);
        ImageView ivPreview = new ImageView(activity);
        ivPreview.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        ivPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ivPreview.setContentDescription("朱印成就卡风格预览");
        previewFrame.addView(ivPreview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        ProgressBar pbLoading = new ProgressBar(activity);
        pbLoading.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        pbLoading.setIndeterminateTintList(ColorStateList.valueOf(palette.primary));
        FrameLayout.LayoutParams pbLp = new FrameLayout.LayoutParams(dp(activity, 28), dp(activity, 28));
        pbLp.gravity = Gravity.CENTER;
        previewFrame.addView(pbLoading, pbLp);

        previewCard.addView(previewFrame);
        scrollBody.addView(previewCard, previewCardLp);

        // Style selector label
        TextView tvStyleLabel = new TextView(activity);
        tvStyleLabel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStyleLabel.setText("选择成就卡设计风格");
        tvStyleLabel.setTextColor(palette.textSecondary);
        tvStyleLabel.setTextSize(12f);
        tvStyleLabel.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams styleLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        styleLabelLp.bottomMargin = dp(activity, 8);
        scrollBody.addView(tvStyleLabel, styleLabelLp);

        // Horizontal 4-style pill selector
        HorizontalScrollView styleScroll = new HorizontalScrollView(activity);
        styleScroll.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        styleScroll.setHorizontalScrollBarEnabled(false);
        styleScroll.setClipToPadding(false);

        LinearLayout styleRow = new LinearLayout(activity);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setGravity(Gravity.CENTER_VERTICAL);
        styleScroll.addView(styleRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams styleScrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        styleScrollLp.bottomMargin = dp(activity, 4);
        scrollBody.addView(styleScroll, styleScrollLp);

        final Runnable[] renderPreviewHolder = new Runnable[1];
        final Runnable[] rebuildStylePillsHolder = new Runnable[1];

        renderPreviewHolder[0] = () -> {
            final int gen = renderGeneration.incrementAndGet();
            final PilgrimAchievementHelper.CardStyle activeStyle = selectedStyle[0];
            if (displayedPreviewRef.get() == null) {
                pbLoading.setVisibility(View.VISIBLE);
            }
            if (previewExecutor.isShutdown()) {
                return;
            }
            previewExecutor.execute(() -> {
                if (gen != renderGeneration.get()) {
                    return;
                }
                Bitmap rendered = PilgrimAchievementHelper.renderStampCardPreview(
                        activity, achievement, summary, activeStyle
                );
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()
                            || !detailDialog.isShowing() || gen != renderGeneration.get()) {
                        rendered.recycle();
                        return;
                    }
                    Bitmap previous = displayedPreviewRef.getAndSet(rendered);
                    pbLoading.setVisibility(View.GONE);
                    ivPreview.setImageBitmap(rendered);
                    ivPreview.animate().cancel();
                    ivPreview.setAlpha(0.68f);
                    ivPreview.animate()
                            .alpha(1f)
                            .setDuration(160L)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                    if (previous != null && previous != rendered && !previous.isRecycled()) {
                        previous.recycle();
                    }
                });
            });
        };

        rebuildStylePillsHolder[0] = () -> {
            styleRow.removeAllViews();
            PilgrimAchievementHelper.CardStyle[] allStyles = PilgrimAchievementHelper.CardStyle.values();
            int gap = dp(activity, 8);
            int strokePx = Math.max(1, dp(activity, 1));

            for (int i = 0; i < allStyles.length; i++) {
                final PilgrimAchievementHelper.CardStyle itemStyle = allStyles[i];
                boolean isSelected = itemStyle == selectedStyle[0];

                LinearLayout pill = new LinearLayout(activity);
                pill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                pill.setOrientation(LinearLayout.HORIZONTAL);
                pill.setGravity(Gravity.CENTER_VERTICAL);
                pill.setMinimumHeight(dp(activity, 38));
                pill.setPadding(dp(activity, 11), dp(activity, 7), dp(activity, 13), dp(activity, 7));

                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(dp(activity, 999));
                if (isSelected) {
                    bg.setColor(palette.primaryButtonBg);
                } else {
                    bg.setColor(palette.surfaceElevated);
                    bg.setStroke(strokePx, palette.stroke);
                }
                pill.setBackground(bg);

                View swatch = new View(activity);
                swatch.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(Color.parseColor(itemStyle.swatchHex));
                if (isSelected) {
                    dotBg.setStroke(strokePx, withAlpha(palette.primaryButtonFg, 200));
                }
                swatch.setBackground(dotBg);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(activity, 10), dp(activity, 10));
                dotLp.setMarginEnd(dp(activity, 6));
                pill.addView(swatch, dotLp);

                TextView label = new TextView(activity);
                label.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                label.setText(itemStyle.displayLabel);
                label.setSingleLine(true);
                label.setIncludeFontPadding(false);
                label.setTextSize(12.5f);
                label.setTypeface(null, Typeface.BOLD);
                label.setTextColor(isSelected ? palette.primaryButtonFg : palette.textPrimary);
                pill.addView(label);

                LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                if (i < allStyles.length - 1) {
                    pillLp.setMarginEnd(gap);
                }
                UiMotionHelper.attachSpringPress(pill);
                pill.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    if (selectedStyle[0] != itemStyle) {
                        selectedStyle[0] = itemStyle;
                        rebuildStylePillsHolder[0].run();
                        renderPreviewHolder[0].run();
                    }
                });
                styleRow.addView(pill, pillLp);
            }
        };

        rebuildStylePillsHolder[0].run();

        // Pinned action row: Secondary "关闭" + Primary "分享朱印成就卡"
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        footerLp.topMargin = dp(activity, 10);

        MaterialButton btnClose = new MaterialButton(
                activity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnClose.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnClose.setText("关闭");
        btnClose.setAllCaps(false);
        btnClose.setTextSize(14f);
        btnClose.setTypeface(btnClose.getTypeface(), Typeface.BOLD);
        btnClose.setCornerRadius(dp(activity, 16));
        btnClose.setInsetTop(0);
        btnClose.setInsetBottom(0);
        btnClose.setMinHeight(dp(activity, 44));
        btnClose.setMinimumHeight(dp(activity, 44));
        btnClose.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnClose.setTextColor(palette.textPrimary);
        btnClose.setStrokeWidth(Math.max(1, dp(activity, 1)));
        btnClose.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnClose.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 28)));
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 0.36f);
        closeLp.setMarginEnd(dp(activity, 10));
        UiMotionHelper.attachSpringPress(btnClose);
        btnClose.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            detailDialog.dismiss();
        });
        footer.addView(btnClose, closeLp);

        MaterialButton btnShare = new MaterialButton(activity);
        btnShare.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnShare.setText("分享朱印成就卡");
        btnShare.setAllCaps(false);
        btnShare.setTextSize(14f);
        btnShare.setTypeface(btnShare.getTypeface(), Typeface.BOLD);
        btnShare.setCornerRadius(dp(activity, 16));
        btnShare.setInsetTop(0);
        btnShare.setInsetBottom(0);
        btnShare.setMinHeight(dp(activity, 44));
        btnShare.setMinimumHeight(dp(activity, 44));
        btnShare.setElevation(0f);
        AppThemeStyler.stylePrimaryFilledButton(btnShare, palette);
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 0.64f);
        UiMotionHelper.attachSpringPress(btnShare);
        btnShare.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            PilgrimAchievementHelper.CardStyle chosen = selectedStyle[0];
            detailDialog.dismiss();
            PilgrimAchievementHelper.shareStampCard(activity, achievement, summary, chosen);
        });
        footer.addView(btnShare, shareLp);

        root.addView(footer, footerLp);

        detailDialog.setOnDismissListener(d -> {
            renderGeneration.incrementAndGet();
            ivPreview.setImageDrawable(null);
            Bitmap bmp = displayedPreviewRef.getAndSet(null);
            if (bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
            previewExecutor.shutdownNow();
        });

        AppThemeStyler.presentBottomSheet(detailDialog, root);
        UiMotionHelper.springPopIn(headerBadge, 30L);
        renderPreviewHolder[0].run();
    }

    private static int dp(@NonNull AppCompatActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }
}
