package com.example.livecamera;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Stage 6C 5-theme interactive Flipbook Digital Passport Viewer.
 * Zero external paging dependencies: supports horizontal swipe gestures and tactile flip buttons
 * with smooth 120Hz 3D page-turn depth animation across Cover, Shrine Stamp Visa Spread, and
 * Pilgrimage Souvenir Record Pages, paired with 1-tap {@link PilgrimPassportPdfExporter} export.
 */
public final class PilgrimPassportBookSheet {

    private static final int MAX_BROWSE_RECORDS = 30;
    private static final float SWIPE_MIN_DISTANCE_DP = 44f;

    public interface Callback {
        void onRequestExportPdf();
    }

    public static final class BookHandle {
        @NonNull
        public final BottomSheetDialog dialog;
        @NonNull
        private final Runnable nextPageAction;
        @NonNull
        private final Runnable prevPageAction;
        @NonNull
        private final java.util.function.IntSupplier pageIndexSupplier;
        public final int totalPages;

        BookHandle(
                @NonNull BottomSheetDialog dialog,
                @NonNull Runnable nextPageAction,
                @NonNull Runnable prevPageAction,
                @NonNull java.util.function.IntSupplier pageIndexSupplier,
                int totalPages
        ) {
            this.dialog = dialog;
            this.nextPageAction = nextPageAction;
            this.prevPageAction = prevPageAction;
            this.pageIndexSupplier = pageIndexSupplier;
            this.totalPages = totalPages;
        }

        public void turnNext() {
            nextPageAction.run();
        }

        public void turnPrev() {
            prevPageAction.run();
        }

        public int getCurrentPageIndex() {
            return pageIndexSupplier.getAsInt();
        }
    }

    private PilgrimPassportBookSheet() {
    }

    @Nullable
    public static BookHandle show(
            @NonNull AppCompatActivity activity,
            @Nullable List<PilgrimRecord> records,
            @Nullable Callback callback
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }

        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;

        final List<PilgrimRecord> browseRecords = new ArrayList<>();
        if (records != null) {
            for (PilgrimRecord rec : records) {
                if (rec != null && browseRecords.size() < MAX_BROWSE_RECORDS) {
                    browseRecords.add(rec);
                }
            }
        }
        final PilgrimPassportPdfExporter.ExportPlan plan =
                PilgrimPassportPdfExporter.buildExportPlan(records, System.currentTimeMillis());
        final PilgrimAchievementHelper.AchievementSummary achievementSummary =
                PilgrimAchievementHelper.evaluate(records);

        // Pages: 0 = Cover, 1 = Shrine Stamps Visa Spread, 2..(2 + browseRecords.size() - 1) = Souvenir Pages
        final int totalPages = 2 + browseRecords.size();
        final int[] currentPage = { 0 };

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 18));

        // Drag handle
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 10);
        handle.setLayoutParams(hLp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        root.addView(handle);

        // Header Row: Title + Live Page Indicator
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("巡礼电子护照本");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(tvTitle);

        TextView tvPageBadge = new TextView(activity);
        tvPageBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvPageBadge.setTextSize(11.5f);
        tvPageBadge.setTypeface(null, Typeface.BOLD);
        tvPageBadge.setTextColor(accent);
        tvPageBadge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        GradientDrawable pageBg = new GradientDrawable();
        pageBg.setCornerRadius(dp(activity, 999));
        pageBg.setColor(palette.softPrimaryBg);
        pageBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.primary, palette.isDark ? 110 : 75));
        tvPageBadge.setBackground(pageBg);
        headerRow.addView(tvPageBadge);
        root.addView(headerRow);

        // Quick jump tabs: 封面 / 朱印页 / 足迹页
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabRowLp.topMargin = dp(activity, 10);
        tabRowLp.bottomMargin = dp(activity, 10);
        tabRow.setLayoutParams(tabRowLp);

        MaterialButton tabCover = createJumpTabButton(activity, "封面", palette);
        MaterialButton tabStamps = createJumpTabButton(activity, "朱印页 (" + achievementSummary.unlockedCount + "/12)", palette);
        MaterialButton tabPages = createJumpTabButton(activity, "足迹页 (" + browseRecords.size() + ")", palette);

        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, dp(activity, 34), 0.8f);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, dp(activity, 34), 1.15f);
        t2.setMarginStart(dp(activity, 6));
        LinearLayout.LayoutParams t3 = new LinearLayout.LayoutParams(0, dp(activity, 34), 1.05f);
        t3.setMarginStart(dp(activity, 6));
        tabRow.addView(tabCover, t1);
        tabRow.addView(tabStamps, t2);
        tabRow.addView(tabPages, t3);
        root.addView(tabRow);

        // Flipbook Stage Container (3D perspective page-turn viewport)
        int stageHeight = Math.min(dp(activity, 430),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.54f));
        FrameLayout stage = new FrameLayout(activity);
        stage.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stageHeight));
        stage.setCameraDistance(8000f * activity.getResources().getDisplayMetrics().density);
        root.addView(stage);

        // Bottom Controls: Prev | Export PDF (Primary CTA) | Next
        LinearLayout bottomRow = new LinearLayout(activity);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams botLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        botLp.topMargin = dp(activity, 12);
        bottomRow.setLayoutParams(botLp);

        MaterialButton btnPrev = createNavPillButton(activity, "‹ 上页", palette);
        MaterialButton btnExportPdf = createPrimaryCtaButton(activity, "导出 PDF 护照本", palette);
        MaterialButton btnNext = createNavPillButton(activity, "下页 ›", palette);

        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 40));
        LinearLayout.LayoutParams pdfLp = new LinearLayout.LayoutParams(0, dp(activity, 40), 1f);
        pdfLp.setMarginStart(dp(activity, 8));
        pdfLp.setMarginEnd(dp(activity, 8));
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 40));
        bottomRow.addView(btnPrev, prevLp);
        bottomRow.addView(btnExportPdf, pdfLp);
        bottomRow.addView(btnNext, nextLp);
        root.addView(bottomRow);

        final java.util.function.BiConsumer<Integer, Integer> renderPage = (targetIndex, direction) -> {
            int safeIndex = Math.max(0, Math.min(totalPages - 1, targetIndex));
            currentPage[0] = safeIndex;

            View pageView;
            if (safeIndex == 0) {
                pageView = buildCoverPage(activity, plan, palette);
            } else if (safeIndex == 1) {
                pageView = buildStampsPage(activity, achievementSummary, palette);
            } else {
                PilgrimRecord rec = browseRecords.get(safeIndex - 2);
                pageView = buildRecordPage(activity, rec, safeIndex - 1, browseRecords.size(), palette);
            }

            stage.removeAllViews();
            stage.addView(pageView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            if (direction != 0 && canAnimate()) {
                pageView.setPivotX(direction > 0 ? 0f : stage.getWidth());
                pageView.setRotationY(direction > 0 ? 18f : -18f);
                pageView.setTranslationX(direction > 0 ? dp(activity, 26) : -dp(activity, 26));
                pageView.setAlpha(0.35f);
                pageView.animate()
                        .rotationY(0f)
                        .translationX(0f)
                        .alpha(1f)
                        .setDuration(240L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }

            tvPageBadge.setText("第 " + (safeIndex + 1) + " / " + totalPages + " 页");
            btnPrev.setEnabled(safeIndex > 0);
            btnPrev.setAlpha(safeIndex > 0 ? 1f : 0.42f);
            btnNext.setEnabled(safeIndex < totalPages - 1);
            btnNext.setAlpha(safeIndex < totalPages - 1 ? 1f : 0.42f);

            styleJumpTabActive(tabCover, safeIndex == 0, palette);
            styleJumpTabActive(tabStamps, safeIndex == 1, palette);
            styleJumpTabActive(tabPages, safeIndex >= 2, palette);
            tabPages.setEnabled(!browseRecords.isEmpty());
            tabPages.setAlpha(browseRecords.isEmpty() ? 0.48f : 1f);
        };

        Runnable goNext = () -> {
            if (currentPage[0] < totalPages - 1) {
                renderPage.accept(currentPage[0] + 1, 1);
            }
        };
        Runnable goPrev = () -> {
            if (currentPage[0] > 0) {
                renderPage.accept(currentPage[0] - 1, -1);
            }
        };

        // Horizontal swipe gesture detector on the flipbook viewport
        final float minSwipePx = SWIPE_MIN_DISTANCE_DP * activity.getResources().getDisplayMetrics().density;
        GestureDetector swipeDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onFling(
                    @Nullable MotionEvent e1,
                    @NonNull MotionEvent e2,
                    float velocityX,
                    float velocityY
            ) {
                if (e1 == null) return false;
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > minSwipePx) {
                    if (dx < 0) {
                        UiMotionHelper.tick(stage);
                        goNext.run();
                    } else {
                        UiMotionHelper.tick(stage);
                        goPrev.run();
                    }
                    return true;
                }
                return false;
            }
        });
        attachSwipeListener(stage, swipeDetector);

        btnPrev.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            goPrev.run();
        });
        btnNext.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            goNext.run();
        });
        tabCover.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            renderPage.accept(0, currentPage[0] == 0 ? 0 : -1);
        });
        tabStamps.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            renderPage.accept(1, currentPage[0] < 1 ? 1 : (currentPage[0] > 1 ? -1 : 0));
        });
        tabPages.setOnClickListener(v -> {
            if (browseRecords.isEmpty()) return;
            UiMotionHelper.tick(v);
            renderPage.accept(2, currentPage[0] < 2 ? 1 : 0);
        });
        btnExportPdf.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            if (callback != null) {
                callback.onRequestExportPdf();
            }
        });

        renderPage.accept(0, 0);
        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
        dialog.show();

        return new BookHandle(dialog, goNext, goPrev, () -> currentPage[0], totalPages);
    }

    @SuppressLint("ClickableViewAccessibility")
    private static void attachSwipeListener(@NonNull View target, @NonNull GestureDetector detector) {
        target.setOnTouchListener((v, event) -> detector.onTouchEvent(event));
    }

    @NonNull
    private static View buildCoverPage(
            @NonNull Context context,
            @NonNull PilgrimPassportPdfExporter.ExportPlan plan,
            @NonNull AppThemeStyler.Palette palette
    ) {
        LinearLayout cover = new LinearLayout(context);
        cover.setOrientation(LinearLayout.VERTICAL);
        cover.setGravity(Gravity.CENTER_HORIZONTAL);
        cover.setPadding(dp(context, 22), dp(context, 24), dp(context, 22), dp(context, 20));

        GradientDrawable leatherBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { Color.parseColor("#182040"), Color.parseColor("#2A3566") }
        );
        leatherBg.setCornerRadius(dp(context, 22));
        leatherBg.setStroke(dp(context, 2), Color.parseColor("#D9B66C"));
        cover.setBackground(leatherBg);

        TextView tvEyebrow = new TextView(context);
        tvEyebrow.setText("PILGRIM JOURNEY PASSPORT");
        tvEyebrow.setTextSize(10.5f);
        tvEyebrow.setLetterSpacing(0.14f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        tvEyebrow.setTextColor(Color.parseColor("#F3D99B"));
        cover.addView(tvEyebrow);

        TextView tvHeading = new TextView(context);
        tvHeading.setText("圣地巡礼电子护照");
        tvHeading.setTextSize(22f);
        tvHeading.setTypeface(null, Typeface.BOLD);
        tvHeading.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headLp.topMargin = dp(context, 10);
        cover.addView(tvHeading, headLp);

        // Embossed circular gold seal
        TextView seal = new TextView(context);
        seal.setText("巡礼済");
        seal.setGravity(Gravity.CENTER);
        seal.setTextSize(18f);
        seal.setTypeface(Typeface.SERIF, Typeface.BOLD);
        seal.setTextColor(Color.parseColor("#F7E4B2"));
        GradientDrawable sealBg = new GradientDrawable();
        sealBg.setShape(GradientDrawable.OVAL);
        sealBg.setColor(Color.parseColor("#22E6C378"));
        sealBg.setStroke(dp(context, 2), Color.parseColor("#E6C378"));
        seal.setBackground(sealBg);
        LinearLayout.LayoutParams sealLp = new LinearLayout.LayoutParams(dp(context, 86), dp(context, 86));
        sealLp.topMargin = dp(context, 18);
        cover.addView(seal, sealLp);

        TextView tvRank = new TextView(context);
        tvRank.setText("✦ " + plan.rankTitle + " ✦");
        tvRank.setTextSize(14f);
        tvRank.setTypeface(null, Typeface.BOLD);
        tvRank.setTextColor(Color.parseColor("#E8EEFF"));
        LinearLayout.LayoutParams rankLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rankLp.topMargin = dp(context, 16);
        cover.addView(tvRank, rankLp);

        // Stats pill row inside cover
        LinearLayout statRow = new LinearLayout(context);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        statRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statLp.topMargin = dp(context, 18);
        statRow.addView(createCoverStatPill(context, plan.totalCheckIns + " 站", "巡礼打卡", 0));
        statRow.addView(createCoverStatPill(context, plan.uniqueWorksCount + " 部", "收录作品", dp(context, 8)));
        statRow.addView(createCoverStatPill(context, plan.unlockedStampsCount + "/12", "解锁朱印", dp(context, 8)));
        cover.addView(statRow, statLp);

        TextView tvCode = new TextView(context);
        tvCode.setText("NO. " + plan.passportCode + "  ·  " + plan.generatedDateLabel);
        tvCode.setTextSize(11f);
        tvCode.setTypeface(Typeface.MONOSPACE);
        tvCode.setTextColor(Color.parseColor("#A5B4D8"));
        LinearLayout.LayoutParams codeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        codeLp.topMargin = dp(context, 20);
        cover.addView(tvCode, codeLp);

        TextView tvSwipeHint = new TextView(context);
        tvSwipeHint.setText("向左滑动或点击「下页 ›」翻开护照");
        tvSwipeHint.setTextSize(11f);
        tvSwipeHint.setTextColor(Color.parseColor("#90A5D4"));
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(context, 10);
        cover.addView(tvSwipeHint, hintLp);

        return cover;
    }

    @NonNull
    private static LinearLayout createCoverStatPill(
            @NonNull Context context,
            @NonNull String val,
            @NonNull String label,
            int marginStartPx
    ) {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(context, 8), dp(context, 9), dp(context, 8), dp(context, 9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 12));
        bg.setColor(Color.parseColor("#24FFFFFF"));
        bg.setStroke(Math.max(1, dp(context, 1)), Color.parseColor("#44E6C378"));
        col.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(marginStartPx);
        col.setLayoutParams(lp);

        TextView tvV = new TextView(context);
        tvV.setText(val);
        tvV.setTextSize(14.5f);
        tvV.setTypeface(null, Typeface.BOLD);
        tvV.setTextColor(Color.parseColor("#F7E4B2"));
        col.addView(tvV);

        TextView tvL = new TextView(context);
        tvL.setText(label);
        tvL.setTextSize(10.5f);
        tvL.setTextColor(Color.parseColor("#CBD5F2"));
        col.addView(tvL);
        return col;
    }

    @NonNull
    private static View buildStampsPage(
            @NonNull Context context,
            @NonNull PilgrimAchievementHelper.AchievementSummary summary,
            @NonNull AppThemeStyler.Palette palette
    ) {
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 22));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        card.setBackground(bg);

        TextView tvHead = new TextView(context);
        tvHead.setText("✦ 签证页 · 御朱印与铁道纪念章（" + summary.unlockedCount + "/" + summary.totalCount + "）");
        tvHead.setTextSize(13.5f);
        tvHead.setTypeface(null, Typeface.BOLD);
        tvHead.setTextColor(palette.textPrimary);
        card.addView(tvHead);

        List<PilgrimAchievementHelper.StampAchievement> list = summary.achievements;
        int cols = 3;
        int stampPx = dp(context, 74);
        for (int rowStart = 0; rowStart < list.size(); rowStart += cols) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = dp(context, 10);
            row.setLayoutParams(rLp);

            for (int c = 0; c < cols; c++) {
                int idx = rowStart + c;
                LinearLayout cell = new LinearLayout(context);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (idx < list.size()) {
                    PilgrimAchievementHelper.StampAchievement item = list.get(idx);
                    PilgrimStampBadgeView badge = new PilgrimStampBadgeView(context);
                    badge.bindStamp(item, palette.isDark);
                    cell.addView(badge, new LinearLayout.LayoutParams(stampPx, stampPx));

                    TextView tvName = new TextView(context);
                    tvName.setText(item.title);
                    tvName.setTextSize(10.5f);
                    tvName.setTypeface(null, item.unlocked ? Typeface.BOLD : Typeface.NORMAL);
                    tvName.setTextColor(item.unlocked ? palette.textPrimary : palette.textSecondary);
                    tvName.setGravity(Gravity.CENTER);
                    tvName.setMaxLines(1);
                    tvName.setEllipsize(TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    nLp.topMargin = dp(context, 3);
                    cell.addView(tvName, nLp);
                }
                row.addView(cell);
            }
            card.addView(row);
        }

        scroll.addView(card);
        return scroll;
    }

    @NonNull
    private static View buildRecordPage(
            @NonNull Context context,
            @NonNull PilgrimRecord record,
            int recordOrder,
            int totalRecords,
            @NonNull AppThemeStyler.Palette palette
    ) {
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);

        int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 22));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        card.setBackground(bg);

        // Top eyebrow row: Record index + Date Postmark
        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvNo = new TextView(context);
        tvNo.setText(String.format(Locale.US, "STAMP #%02d / %02d", recordOrder, totalRecords));
        tvNo.setTextSize(10.5f);
        tvNo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvNo.setTextColor(accent);
        tvNo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(tvNo);

        TextView tvDate = new TextView(context);
        tvDate.setText(formatDate(record.timestamp));
        tvDate.setTextSize(11f);
        tvDate.setTextColor(palette.textSecondary);
        topRow.addView(tvDate);
        card.addView(topRow);

        // Photo frame
        ImageView ivPhoto = new ImageView(context);
        int photoH = dp(context, 195);
        LinearLayout.LayoutParams photoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, photoH);
        photoLp.topMargin = dp(context, 10);
        ivPhoto.setLayoutParams(photoLp);
        ivPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable phBg = new GradientDrawable();
        phBg.setCornerRadius(dp(context, 16));
        phBg.setColor(palette.surface);
        phBg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        ivPhoto.setBackground(phBg);
        ivPhoto.setContentDescription("巡礼实拍纪念照");
        if (record.localImageUri != null && !record.localImageUri.trim().isEmpty()) {
            Object model = resolvePhotoModel(record.localImageUri.trim());
            try {
                Glide.with(context)
                        .load(model)
                        .transform(new CenterCrop(), new RoundedCorners(dp(context, 16)))
                        .into(ivPhoto);
            } catch (Throwable ignored) {
                // Keep clean rounded placeholder
            }
        }
        card.addView(ivPhoto);

        // Work title + Location
        TextView tvWork = new TextView(context);
        tvWork.setText(safeText(record.animeName, "巡礼记录"));
        tvWork.setTextSize(16.5f);
        tvWork.setTypeface(null, Typeface.BOLD);
        tvWork.setTextColor(palette.textPrimary);
        LinearLayout.LayoutParams workLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        workLp.topMargin = dp(context, 12);
        card.addView(tvWork, workLp);

        TextView tvLoc = new TextView(context);
        String locStr = "📍 " + safeText(record.locationName, "实地打卡点");
        if (record.referenceImageUrl != null && !record.referenceImageUrl.trim().isEmpty()) {
            locStr += "  ·  ◎ 已关联原片分镜";
        }
        tvLoc.setText(locStr);
        tvLoc.setTextSize(12.5f);
        tvLoc.setTypeface(null, Typeface.BOLD);
        tvLoc.setTextColor(accent);
        LinearLayout.LayoutParams locLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        locLp.topMargin = dp(context, 4);
        card.addView(tvLoc, locLp);

        TextView tvDesc = new TextView(context);
        tvDesc.setText(safeText(record.description, "已盖章收录至巡礼电子护照本。"));
        tvDesc.setTextSize(13f);
        tvDesc.setTextColor(palette.textBody);
        tvDesc.setLineSpacing(dp(context, 3), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(context, 8);
        card.addView(tvDesc, descLp);

        scroll.addView(card);
        return scroll;
    }

    @NonNull
    private static Object resolvePhotoModel(@NonNull String raw) {
        if (raw.startsWith("content://") || raw.startsWith("file://")
                || raw.startsWith("http://") || raw.startsWith("https://")) {
            return Uri.parse(raw);
        }
        File f = new File(raw);
        return f.exists() ? f : Uri.parse(raw);
    }

    @NonNull
    private static MaterialButton createJumpTabButton(
            @NonNull Context context,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setTextSize(11.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 12));
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4));
        UiMotionHelper.attachSpringPress(btn);
        styleJumpTabActive(btn, false, palette);
        return btn;
    }

    private static void styleJumpTabActive(
            @NonNull MaterialButton btn,
            boolean active,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        btn.setBackgroundTintList(ColorStateList.valueOf(active ? palette.softPrimaryBg : palette.surfaceElevated));
        btn.setTextColor(active ? accent : palette.textSecondary);
        btn.setStrokeWidth(Math.max(1, dp(btn.getContext(), 1)));
        btn.setStrokeColor(ColorStateList.valueOf(active ? accent : palette.stroke));
    }

    @NonNull
    private static MaterialButton createNavPillButton(
            @NonNull Context context,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextSize(12.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btn.setTextColor(palette.textPrimary);
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createPrimaryCtaButton(
            @NonNull Context context,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextSize(13f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
        btn.setTextColor(palette.primaryButtonFg);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static boolean canAnimate() {
        return android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O
                || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    @NonNull
    private static String formatDate(long ts) {
        if (ts <= 0L) return "";
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
        fmt.setTimeZone(TimeZone.getDefault());
        return fmt.format(new Date(ts));
    }

    @NonNull
    private static String safeText(@Nullable String value, @NonNull String fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
