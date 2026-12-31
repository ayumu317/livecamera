package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java live recap engine computed from {@link PilgrimRecord} lists with zero Room schema
 * changes, plus a 5-theme WCAG AA frosted-glass BottomSheetDialog showcasing KPIs, top-5 works,
 * and a 6-month activity heat bar.
 */
public final class PilgrimDiaryRecapHelper {

    public static final int MAX_TOP_WORKS = 5;
    public static final int MAX_RECENT_MONTHS = 6;

    public static final String BADGE_REFERENCE = "◎ 同框";
    public static final String BADGE_GEO = "📍 坐标";
    public static final String BADGE_PHOTO = "✦ 实拍";

    private static final String EMPTY_HEADLINE = "还没有巡礼足迹，去拍下第一张圣地打卡吧";

    private static final Pattern COORD_PAIR_PATTERN = Pattern.compile(
            "(?<![\\d.])(-?\\d{1,2}\\.\\d{3,})\\s*[,，\\s]+\\s*(-?\\d{1,3}\\.\\d{3,})(?![\\d.])"
    );

    private PilgrimDiaryRecapHelper() {
    }

    public static final class WorkStat {
        @NonNull
        public final String name;
        public final int count;
        public final float shareFraction;

        public WorkStat(@NonNull String name, int count, float shareFraction) {
            this.name = name;
            this.count = Math.max(0, count);
            this.shareFraction = clampUnit(shareFraction);
        }
    }

    public static final class MonthBucket {
        @NonNull
        public final String yearMonth;
        @NonNull
        public final String shortLabel;
        public final int count;
        public final float intensityFraction;

        public MonthBucket(
                @NonNull String yearMonth,
                @NonNull String shortLabel,
                int count,
                float intensityFraction
        ) {
            this.yearMonth = yearMonth;
            this.shortLabel = shortLabel;
            this.count = Math.max(0, count);
            this.intensityFraction = clampUnit(intensityFraction);
        }
    }

    public static final class RecapSummary {
        public final int totalRecords;
        public final int animeCount;
        public final int domesticCount;
        public final int uniqueWorksCount;
        public final int photoCount;
        public final int referenceMatchedCount;
        public final int geoTaggedCount;
        public final int photoRatePercent;
        public final int referenceRatePercent;
        @NonNull
        public final List<WorkStat> topWorks;
        @NonNull
        public final List<MonthBucket> recentMonths;
        @NonNull
        public final String headlineLabel;

        public RecapSummary(
                int totalRecords,
                int animeCount,
                int domesticCount,
                int uniqueWorksCount,
                int photoCount,
                int referenceMatchedCount,
                int geoTaggedCount,
                int photoRatePercent,
                int referenceRatePercent,
                @NonNull List<WorkStat> topWorks,
                @NonNull List<MonthBucket> recentMonths,
                @NonNull String headlineLabel
        ) {
            this.totalRecords = Math.max(0, totalRecords);
            this.animeCount = Math.max(0, animeCount);
            this.domesticCount = Math.max(0, domesticCount);
            this.uniqueWorksCount = Math.max(0, uniqueWorksCount);
            this.photoCount = Math.max(0, photoCount);
            this.referenceMatchedCount = Math.max(0, referenceMatchedCount);
            this.geoTaggedCount = Math.max(0, geoTaggedCount);
            this.photoRatePercent = clampPercent(photoRatePercent);
            this.referenceRatePercent = clampPercent(referenceRatePercent);
            this.topWorks = Collections.unmodifiableList(new ArrayList<>(topWorks));
            this.recentMonths = Collections.unmodifiableList(new ArrayList<>(recentMonths));
            this.headlineLabel = headlineLabel;
        }

        public boolean isEmpty() {
            return totalRecords <= 0;
        }
    }

    @NonNull
    public static RecapSummary buildRecap(@Nullable List<PilgrimRecord> records) {
        return buildRecap(records, TimeZone.getDefault());
    }

    @NonNull
    public static RecapSummary buildRecap(
            @Nullable List<PilgrimRecord> records,
            @Nullable TimeZone timeZone
    ) {
        if (records == null || records.isEmpty()) {
            return emptySummary();
        }
        TimeZone safeTz = timeZone != null ? timeZone : TimeZone.getDefault();

        int totalRecords = 0;
        int animeCount = 0;
        int domesticCount = 0;
        int photoCount = 0;
        int referenceMatchedCount = 0;
        int geoTaggedCount = 0;

        Map<String, WorkAccumulator> workMap = new HashMap<>();
        Map<String, Integer> monthCounts = new HashMap<>();

        for (PilgrimRecord record : records) {
            if (record == null) {
                continue;
            }
            totalRecords++;

            if (PilgrimPassportHelper.isDomesticRecord(record)) {
                domesticCount++;
            } else {
                animeCount++;
            }

            if (!isBlank(record.localImageUri)) {
                photoCount++;
            }
            if (!isBlank(record.referenceImageUrl)) {
                referenceMatchedCount++;
            }
            if (hasValidGeoTag(record)) {
                geoTaggedCount++;
            }

            String trimmedWork = safeTrim(record.animeName);
            if (!trimmedWork.isEmpty()) {
                String key = trimmedWork.toLowerCase(Locale.ROOT);
                WorkAccumulator acc = workMap.get(key);
                if (acc == null) {
                    workMap.put(key, new WorkAccumulator(trimmedWork));
                } else {
                    acc.count++;
                }
            }

            if (record.timestamp > 0L) {
                String ym = PilgrimTimelineHelper.formatMonthKey(record.timestamp, safeTz);
                if (!ym.isEmpty()) {
                    Integer existing = monthCounts.get(ym);
                    monthCounts.put(ym, existing == null ? 1 : (existing + 1));
                }
            }
        }

        if (totalRecords == 0) {
            return emptySummary();
        }

        int photoRatePercent = clampPercent(Math.round((photoCount * 100f) / totalRecords));
        int referenceRatePercent = clampPercent(Math.round((referenceMatchedCount * 100f) / totalRecords));

        List<WorkAccumulator> sortedWorks = new ArrayList<>(workMap.values());
        Collections.sort(sortedWorks, (left, right) -> {
            int countCmp = Integer.compare(right.count, left.count);
            if (countCmp != 0) {
                return countCmp;
            }
            int ignoreCaseCmp = left.displayName.compareToIgnoreCase(right.displayName);
            if (ignoreCaseCmp != 0) {
                return ignoreCaseCmp;
            }
            return left.displayName.compareTo(right.displayName);
        });

        int topLimit = Math.min(MAX_TOP_WORKS, sortedWorks.size());
        List<WorkStat> topWorks = new ArrayList<>(topLimit);
        for (int i = 0; i < topLimit; i++) {
            WorkAccumulator acc = sortedWorks.get(i);
            float share = (float) acc.count / (float) totalRecords;
            topWorks.add(new WorkStat(acc.displayName, acc.count, share));
        }

        List<String> sortedMonths = new ArrayList<>(monthCounts.keySet());
        Collections.sort(sortedMonths);
        int startIdx = Math.max(0, sortedMonths.size() - MAX_RECENT_MONTHS);
        List<String> windowMonths = sortedMonths.subList(startIdx, sortedMonths.size());

        int maxMonthCount = 1;
        for (String ym : windowMonths) {
            Integer c = monthCounts.get(ym);
            if (c != null && c > maxMonthCount) {
                maxMonthCount = c;
            }
        }

        List<MonthBucket> recentMonths = new ArrayList<>(windowMonths.size());
        for (String ym : windowMonths) {
            int count = monthCounts.containsKey(ym) ? monthCounts.get(ym) : 0;
            float intensity = (float) count / (float) maxMonthCount;
            recentMonths.add(new MonthBucket(ym, formatShortMonthLabel(ym), count, intensity));
        }

        String headline;
        if (!topWorks.isEmpty()) {
            headline = "已收录 " + totalRecords + " 枚巡礼足迹 · 最常重访《" + topWorks.get(0).name + "》";
        } else if (animeCount > 0 && domesticCount > 0) {
            headline = "已收录 " + totalRecords + " 枚巡礼足迹 · 跨越动漫圣地与国内山河";
        } else if (domesticCount > 0) {
            headline = "已收录 " + totalRecords + " 枚国内旅行足迹";
        } else {
            headline = "已收录 " + totalRecords + " 枚动漫圣地巡礼足迹";
        }

        return new RecapSummary(
                totalRecords,
                animeCount,
                domesticCount,
                workMap.size(),
                photoCount,
                referenceMatchedCount,
                geoTaggedCount,
                photoRatePercent,
                referenceRatePercent,
                topWorks,
                recentMonths,
                headline
        );
    }

    /**
     * Resolves a concise overlay micro-badge for 2-column gallery cards:
     * {@code "◎ 同框"} > {@code "📍 坐标"} > {@code "✦ 实拍"} > {@code ""}.
     */
    @NonNull
    public static String resolveGridMetaBadge(@Nullable PilgrimRecord record) {
        return resolveGridMetaBadge(record, null, null);
    }

    /**
     * Overload accepting optional explicit/EXIF coordinates alongside embedded record metadata.
     */
    @NonNull
    public static String resolveGridMetaBadge(
            @Nullable PilgrimRecord record,
            @Nullable Double latitude,
            @Nullable Double longitude
    ) {
        if (record == null) {
            return "";
        }
        if (!isBlank(record.referenceImageUrl)) {
            return BADGE_REFERENCE;
        }
        if (TravelDepartureHelper.isValidCoordinatePair(latitude, longitude) || hasValidGeoTag(record)) {
            return BADGE_GEO;
        }
        if (!isBlank(record.localImageUri)) {
            return BADGE_PHOTO;
        }
        return "";
    }

    /**
     * Checks whether a {@link PilgrimRecord} carries a valid latitude/longitude coordinate pair
     * in its description or location text, validated via
     * {@link TravelDepartureHelper#isValidCoordinatePair(Double, Double)}.
     */
    public static boolean hasValidGeoTag(@Nullable PilgrimRecord record) {
        if (record == null) {
            return false;
        }
        return extractValidCoordinates(record.description) != null
                || extractValidCoordinates(record.locationName) != null;
    }

    @Nullable
    static double[] extractValidCoordinates(@Nullable String text) {
        if (isBlank(text)) {
            return null;
        }
        Matcher matcher = COORD_PAIR_PATTERN.matcher(text);
        while (matcher.find()) {
            try {
                double lat = Double.parseDouble(matcher.group(1));
                double lng = Double.parseDouble(matcher.group(2));
                if (TravelDepartureHelper.isValidCoordinatePair(lat, lng)) {
                    return new double[] {lat, lng};
                }
            } catch (NumberFormatException ignored) {
                // Skip non-numeric matches
            }
        }
        return null;
    }

    @Nullable
    public static BottomSheetDialog showRecapSheet(
            @NonNull AppCompatActivity activity,
            @Nullable List<PilgrimRecord> records
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        RecapSummary summary = buildRecap(records);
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

        // Header row: title + count pill
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headerLp.bottomMargin = dp(activity, 4);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("✦ 巡礼足迹 · 作品与月度回顾");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        titleLp.setMarginEnd(dp(activity, 8));
        headerRow.addView(tvTitle, titleLp);

        TextView tvCountPill = new TextView(activity);
        tvCountPill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvCountPill.setText(summary.isEmpty() ? "待启程" : ("共 " + summary.totalRecords + " 枚"));
        tvCountPill.setTextColor(readableAccent);
        tvCountPill.setTextSize(11.5f);
        tvCountPill.setTypeface(null, Typeface.BOLD);
        tvCountPill.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        GradientDrawable countBg = new GradientDrawable();
        countBg.setShape(GradientDrawable.RECTANGLE);
        countBg.setCornerRadius(dp(activity, 999));
        countBg.setColor(palette.softPrimaryBg);
        countBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(readableAccent, palette.isDark ? 110 : 75));
        tvCountPill.setBackground(countBg);
        headerRow.addView(tvCountPill);
        root.addView(headerRow, headerLp);

        // Headline subtitle
        TextView tvHeadline = new TextView(activity);
        tvHeadline.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvHeadline.setText(summary.headlineLabel);
        tvHeadline.setTextColor(palette.textSecondary);
        tvHeadline.setTextSize(12.5f);
        tvHeadline.setLineSpacing(dp(activity, 2), 1f);
        LinearLayout.LayoutParams headlineLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headlineLp.bottomMargin = dp(activity, 14);
        root.addView(tvHeadline, headlineLp);

        // Scrollable sheet body
        LinearLayout scrollBody = AppThemeStyler.createSheetScrollContainer(activity, root);
        scrollBody.setPadding(0, 0, 0, dp(activity, 8));

        List<View> animatedViews = new ArrayList<>();

        if (summary.isEmpty()) {
            MaterialCardView emptyCard = createGlassSectionCard(activity, palette);
            LinearLayout emptyInner = new LinearLayout(activity);
            emptyInner.setOrientation(LinearLayout.VERTICAL);
            emptyInner.setGravity(Gravity.CENTER_HORIZONTAL);
            emptyInner.setPadding(dp(activity, 18), dp(activity, 24), dp(activity, 18), dp(activity, 24));

            TextView tvSparkle = new TextView(activity);
            tvSparkle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvSparkle.setText("✦");
            tvSparkle.setTextColor(readableAccent);
            tvSparkle.setTextSize(26f);
            tvSparkle.setTypeface(null, Typeface.BOLD);
            emptyInner.addView(tvSparkle);

            TextView tvEmptyTitle = new TextView(activity);
            tvEmptyTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvEmptyTitle.setText("巡礼画卷尚未展开");
            tvEmptyTitle.setTextColor(palette.textPrimary);
            tvEmptyTitle.setTextSize(15.5f);
            tvEmptyTitle.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            etLp.topMargin = dp(activity, 8);
            emptyInner.addView(tvEmptyTitle, etLp);

            TextView tvEmptyDesc = new TextView(activity);
            tvEmptyDesc.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvEmptyDesc.setText("在首页完成识图打卡或保存圣地手帐后，这里会自动汇总你的实拍覆盖率、常去作品榜与月度足迹热力。");
            tvEmptyDesc.setTextColor(palette.textSecondary);
            tvEmptyDesc.setTextSize(12.5f);
            tvEmptyDesc.setGravity(Gravity.CENTER);
            tvEmptyDesc.setLineSpacing(dp(activity, 3), 1f);
            LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            edLp.topMargin = dp(activity, 6);
            emptyInner.addView(tvEmptyDesc, edLp);

            emptyCard.addView(emptyInner);
            scrollBody.addView(emptyCard);
            animatedViews.add(emptyCard);
        } else {
            // 1) Top 3 KPI glass tiles
            LinearLayout kpiRow = new LinearLayout(activity);
            kpiRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams kpiRowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            kpiRowLp.bottomMargin = dp(activity, 12);

            int tileGap = dp(activity, 8);
            MaterialCardView tilePhoto = createKpiGlassTile(
                    activity, palette, readableAccent,
                    summary.photoRatePercent + "%",
                    "实拍覆盖率",
                    summary.photoCount + " / " + summary.totalRecords + " 张"
            );
            LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            tpLp.setMarginEnd(tileGap / 2);
            kpiRow.addView(tilePhoto, tpLp);

            MaterialCardView tileRef = createKpiGlassTile(
                    activity, palette, readableAccent,
                    summary.referenceRatePercent + "%",
                    "原画同框率",
                    summary.referenceMatchedCount + " 次对照"
            );
            LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            trLp.setMarginStart(tileGap / 2);
            trLp.setMarginEnd(tileGap / 2);
            kpiRow.addView(tileRef, trLp);

            MaterialCardView tileSplit = createKpiGlassTile(
                    activity, palette, palette.textPrimary,
                    summary.animeCount + " / " + summary.domesticCount,
                    "足迹分布",
                    "动漫 · 国内"
            );
            LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            tsLp.setMarginStart(tileGap / 2);
            kpiRow.addView(tileSplit, tsLp);

            scrollBody.addView(kpiRow, kpiRowLp);
            animatedViews.add(tilePhoto);
            animatedViews.add(tileRef);
            animatedViews.add(tileSplit);

            // 2) Top 5 常去作品榜
            MaterialCardView worksCard = createGlassSectionCard(activity, palette);
            LinearLayout.LayoutParams worksCardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            worksCardLp.bottomMargin = dp(activity, 12);

            LinearLayout worksInner = new LinearLayout(activity);
            worksInner.setOrientation(LinearLayout.VERTICAL);
            worksInner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

            worksInner.addView(createSectionHeaderRow(
                    activity,
                    palette,
                    "✦ 常去作品榜",
                    "共 " + summary.uniqueWorksCount + " 部作品"
            ));

            if (summary.topWorks.isEmpty()) {
                TextView tvNoWorks = new TextView(activity);
                tvNoWorks.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                tvNoWorks.setText("暂无作品名归档，保存日记时填写作品标题即可生成排行");
                tvNoWorks.setTextColor(palette.textSecondary);
                tvNoWorks.setTextSize(12f);
                LinearLayout.LayoutParams nwLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                nwLp.topMargin = dp(activity, 10);
                worksInner.addView(tvNoWorks, nwLp);
            } else {
                int maxWorkCount = Math.max(1, summary.topWorks.get(0).count);
                for (int i = 0; i < summary.topWorks.size(); i++) {
                    WorkStat stat = summary.topWorks.get(i);
                    View workRow = createTopWorkRow(
                            activity, palette, readableAccent, i, stat, maxWorkCount
                    );
                    LinearLayout.LayoutParams wrLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    wrLp.topMargin = dp(activity, i == 0 ? 11 : 10);
                    worksInner.addView(workRow, wrLp);
                    animatedViews.add(workRow);
                }
            }
            worksCard.addView(worksInner);
            scrollBody.addView(worksCard, worksCardLp);

            // 3) 6-month 月度巡礼热力条
            MaterialCardView monthCard = createGlassSectionCard(activity, palette);
            LinearLayout.LayoutParams monthCardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            monthCardLp.bottomMargin = dp(activity, 8);

            LinearLayout monthInner = new LinearLayout(activity);
            monthInner.setOrientation(LinearLayout.VERTICAL);
            monthInner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

            monthInner.addView(createSectionHeaderRow(
                    activity,
                    palette,
                    "✦ 月度巡礼热力条",
                    summary.recentMonths.isEmpty()
                            ? "暂无日期"
                            : ("近 " + summary.recentMonths.size() + " 个活跃月")
            ));

            if (summary.recentMonths.isEmpty()) {
                TextView tvNoMonths = new TextView(activity);
                tvNoMonths.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                tvNoMonths.setText("暂无带时间戳的巡礼记录");
                tvNoMonths.setTextColor(palette.textSecondary);
                tvNoMonths.setTextSize(12f);
                LinearLayout.LayoutParams nmLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                nmLp.topMargin = dp(activity, 10);
                monthInner.addView(tvNoMonths, nmLp);
            } else {
                LinearLayout columnsRow = new LinearLayout(activity);
                columnsRow.setOrientation(LinearLayout.HORIZONTAL);
                columnsRow.setGravity(Gravity.BOTTOM);
                LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                colsLp.topMargin = dp(activity, 12);

                int barMaxHeightPx = dp(activity, 68);
                int barMinHeightPx = dp(activity, 14);
                int colWidthPx = dp(activity, 20);

                for (int i = 0; i < summary.recentMonths.size(); i++) {
                    MonthBucket bucket = summary.recentMonths.get(i);
                    LinearLayout col = new LinearLayout(activity);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);

                    TextView tvColCount = new TextView(activity);
                    tvColCount.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                    tvColCount.setText(String.valueOf(bucket.count));
                    tvColCount.setTextSize(11f);
                    tvColCount.setTypeface(null, Typeface.BOLD);
                    tvColCount.setIncludeFontPadding(false);
                    tvColCount.setTextColor(bucket.intensityFraction >= 0.85f
                            ? readableAccent
                            : palette.textSecondary);
                    LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    ccLp.bottomMargin = dp(activity, 5);
                    col.addView(tvColCount, ccLp);

                    FrameLayout trackFrame = new FrameLayout(activity);
                    trackFrame.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                    GradientDrawable trackBg = new GradientDrawable();
                    trackBg.setCornerRadius(dp(activity, 99));
                    trackBg.setColor(palette.placeholderBg);
                    trackFrame.setBackground(trackBg);

                    int fillHeightPx = Math.max(
                            barMinHeightPx,
                            Math.round(barMaxHeightPx * bucket.intensityFraction)
                    );
                    View heatFill = new View(activity);
                    heatFill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                    int alpha = Math.round(115f + 140f * bucket.intensityFraction);
                    GradientDrawable heatBg = new GradientDrawable(
                            GradientDrawable.Orientation.BOTTOM_TOP,
                            new int[] {
                                    withAlpha(palette.primary, alpha),
                                    withAlpha(palette.secondaryAccent, Math.min(255, alpha + 20))
                            }
                    );
                    heatBg.setCornerRadius(dp(activity, 99));
                    heatFill.setBackground(heatBg);
                    FrameLayout.LayoutParams fillLp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            fillHeightPx,
                            Gravity.BOTTOM
                    );
                    trackFrame.addView(heatFill, fillLp);

                    heatFill.setPivotY(fillHeightPx);
                    heatFill.setScaleY(0f);
                    final long delay = 70L + (i * 45L);
                    trackFrame.post(() -> {
                        heatFill.setPivotY(fillHeightPx);
                        heatFill.animate()
                                .scaleY(1f)
                                .setStartDelay(delay)
                                .setDuration(360L)
                                .setInterpolator(new DecelerateInterpolator())
                                .start();
                    });

                    col.addView(trackFrame, new LinearLayout.LayoutParams(colWidthPx, barMaxHeightPx));

                    TextView tvMonth = new TextView(activity);
                    tvMonth.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                    tvMonth.setText(bucket.shortLabel);
                    tvMonth.setTextColor(palette.textSecondary);
                    tvMonth.setTextSize(10.5f);
                    tvMonth.setSingleLine(true);
                    tvMonth.setIncludeFontPadding(false);
                    LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    mlLp.topMargin = dp(activity, 6);
                    col.addView(tvMonth, mlLp);

                    columnsRow.addView(col, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                    ));
                }

                monthInner.addView(columnsRow, colsLp);
            }

            if (summary.geoTaggedCount > 0) {
                TextView tvGeoFootnote = new TextView(activity);
                tvGeoFootnote.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                tvGeoFootnote.setText("📍 其中 " + summary.geoTaggedCount + " 枚记录包含有效地理坐标");
                tvGeoFootnote.setTextColor(palette.textSecondary);
                tvGeoFootnote.setTextSize(11f);
                LinearLayout.LayoutParams gfLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                gfLp.topMargin = dp(activity, 10);
                monthInner.addView(tvGeoFootnote, gfLp);
            }

            monthCard.addView(monthInner);
            scrollBody.addView(monthCard, monthCardLp);
            animatedViews.add(monthCard);
        }

        // Pinned footer dismiss button
        MaterialButton btnClose = new MaterialButton(
                activity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnClose.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnClose.setText("收起回顾");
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
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 44)
        );
        closeLp.topMargin = dp(activity, 10);
        UiMotionHelper.attachSpringPress(btnClose);
        btnClose.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        root.addView(btnClose, closeLp);

        AppThemeStyler.presentBottomSheet(dialog, root);
        UiMotionHelper.staggerSpringPopInList(38L, animatedViews);
        return dialog;
    }

    @NonNull
    private static MaterialCardView createGlassSectionCard(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialCardView card = new MaterialCardView(activity);
        card.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        card.setRadius(dp(activity, 18));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(palette.surfaceElevated);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(Math.max(1, dp(activity, 1)));
        return card;
    }

    @NonNull
    private static MaterialCardView createKpiGlassTile(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            int valueColor,
            @NonNull String valueText,
            @NonNull String labelText,
            @NonNull String detailText
    ) {
        MaterialCardView tile = new MaterialCardView(activity);
        tile.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tile.setRadius(dp(activity, 16));
        tile.setCardElevation(0f);
        tile.setCardBackgroundColor(palette.surfaceElevated);
        tile.setStrokeColor(palette.stroke);
        tile.setStrokeWidth(Math.max(1, dp(activity, 1)));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(activity, 8), dp(activity, 11), dp(activity, 8), dp(activity, 11));

        TextView tvVal = new TextView(activity);
        tvVal.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvVal.setText(valueText);
        tvVal.setTextColor(valueColor);
        tvVal.setTextSize(17.5f);
        tvVal.setTypeface(null, Typeface.BOLD);
        tvVal.setSingleLine(true);
        tvVal.setIncludeFontPadding(false);
        inner.addView(tvVal);

        TextView tvLabel = new TextView(activity);
        tvLabel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvLabel.setText(labelText);
        tvLabel.setTextColor(palette.textPrimary);
        tvLabel.setTextSize(11.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setSingleLine(true);
        tvLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lbLp.topMargin = dp(activity, 5);
        inner.addView(tvLabel, lbLp);

        TextView tvDetail = new TextView(activity);
        tvDetail.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvDetail.setText(detailText);
        tvDetail.setTextColor(palette.textSecondary);
        tvDetail.setTextSize(10.5f);
        tvDetail.setSingleLine(true);
        tvDetail.setIncludeFontPadding(false);
        LinearLayout.LayoutParams dtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        dtLp.topMargin = dp(activity, 3);
        inner.addView(tvDetail, dtLp);

        tile.addView(inner);
        return tile;
    }

    @NonNull
    private static LinearLayout createSectionHeaderRow(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @NonNull String trailingText
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setIncludeFontPadding(false);
        row.addView(tvTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        TextView tvTrail = new TextView(activity);
        tvTrail.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTrail.setText(trailingText);
        tvTrail.setTextColor(palette.textSecondary);
        tvTrail.setTextSize(11.5f);
        tvTrail.setIncludeFontPadding(false);
        row.addView(tvTrail);
        return row;
    }

    @NonNull
    private static LinearLayout createTopWorkRow(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            int readableAccent,
            int rankIndex,
            @NonNull WorkStat stat,
            int maxWorkCount
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);

        LinearLayout labelRow = new LinearLayout(activity);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvRank = new TextView(activity);
        tvRank.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvRank.setText("#" + (rankIndex + 1));
        tvRank.setTextColor(rankIndex == 0 ? readableAccent : palette.textSecondary);
        tvRank.setTextSize(11.5f);
        tvRank.setTypeface(null, Typeface.BOLD);
        tvRank.setIncludeFontPadding(false);
        LinearLayout.LayoutParams rkLp = new LinearLayout.LayoutParams(
                dp(activity, 24), ViewGroup.LayoutParams.WRAP_CONTENT
        );
        labelRow.addView(tvRank, rkLp);

        TextView tvName = new TextView(activity);
        tvName.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvName.setText(stat.name);
        tvName.setTextColor(palette.textPrimary);
        tvName.setTextSize(13f);
        tvName.setTypeface(null, rankIndex == 0 ? Typeface.BOLD : Typeface.NORMAL);
        tvName.setSingleLine(true);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        tvName.setIncludeFontPadding(false);
        LinearLayout.LayoutParams nmLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        nmLp.setMarginEnd(dp(activity, 8));
        labelRow.addView(tvName, nmLp);

        int sharePct = clampPercent(Math.round(stat.shareFraction * 100f));
        TextView tvCount = new TextView(activity);
        tvCount.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvCount.setText(stat.count + " 次 · " + sharePct + "%");
        tvCount.setTextColor(rankIndex == 0 ? readableAccent : palette.textSecondary);
        tvCount.setTextSize(11.5f);
        tvCount.setTypeface(null, Typeface.BOLD);
        tvCount.setIncludeFontPadding(false);
        labelRow.addView(tvCount);
        row.addView(labelRow);

        FrameLayout track = new FrameLayout(activity);
        track.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(activity, 99));
        trackBg.setColor(palette.placeholderBg);
        track.setBackground(trackBg);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 7)
        );
        trackLp.topMargin = dp(activity, 5);

        float relativeFill = Math.max(0.08f, Math.min(1.0f, (float) stat.count / (float) maxWorkCount));
        View fill = new View(activity);
        fill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable fillBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                rankIndex == 0
                        ? new int[] {palette.primary, palette.secondaryAccent}
                        : new int[] {withAlpha(palette.primary, 210), withAlpha(palette.secondaryAccent, 185)}
        );
        fillBg.setCornerRadius(dp(activity, 99));
        fill.setBackground(fillBg);
        track.addView(fill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        fill.setPivotX(0f);
        fill.setScaleX(0f);
        final long delay = 60L + (rankIndex * 50L);
        track.post(() -> {
            fill.setPivotX(0f);
            fill.animate()
                    .scaleX(relativeFill)
                    .setStartDelay(delay)
                    .setDuration(380L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        });
        row.addView(track, trackLp);

        return row;
    }

    @NonNull
    private static RecapSummary emptySummary() {
        return new RecapSummary(
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                Collections.emptyList(),
                Collections.emptyList(),
                EMPTY_HEADLINE
        );
    }

    @NonNull
    private static String formatShortMonthLabel(@NonNull String yearMonth) {
        if (yearMonth.length() == 7 && yearMonth.charAt(4) == '-') {
            return yearMonth.substring(2).replace('-', '.');
        }
        return yearMonth.replace('-', '.');
    }

    private static float clampUnit(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }

    private static int clampPercent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    @NonNull
    private static String safeTrim(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private static int dp(@NonNull AppCompatActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static final class WorkAccumulator {
        final String displayName;
        int count = 1;

        WorkAccumulator(@NonNull String displayName) {
            this.displayName = displayName;
        }
    }
}
