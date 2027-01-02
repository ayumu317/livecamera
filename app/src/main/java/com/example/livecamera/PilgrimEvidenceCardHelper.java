package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java evidence tier classification, safe host/source caption formatting,
 * and 5-theme WCAG AA frosted-glass UI helpers for candidate evidence cards.
 */
public final class PilgrimEvidenceCardHelper {

    public enum EvidenceTier {
        SCENE_VERIFIED("剧集分镜证据", "✦"),
        EVENT_OFFICIAL("官方演出 / 联名", "★"),
        PUBLIC_CROSS_CHECKED("多源地标资料", "◎"),
        PENDING_CLUE("线索待核实", "○");

        @NonNull public final String label;
        @NonNull public final String symbol;

        EvidenceTier(@NonNull String label, @NonNull String symbol) {
            this.label = label;
            this.symbol = symbol;
        }

        @NonNull
        public String chipText() {
            return symbol + " " + label;
        }

        public int chipBgColor(boolean isDark) {
            switch (this) {
                case SCENE_VERIFIED:
                    return isDark ? 0xFF133329 : 0xFFE6F8F0;
                case EVENT_OFFICIAL:
                    return isDark ? 0xFF20264C : 0xFFEEF0FF;
                case PUBLIC_CROSS_CHECKED:
                    return isDark ? 0xFF12303D : 0xFFE6F6FA;
                case PENDING_CLUE:
                default:
                    return isDark ? 0xFF382815 : 0xFFFFF6E5;
            }
        }

        public int chipStrokeColor(boolean isDark) {
            switch (this) {
                case SCENE_VERIFIED:
                    return isDark ? 0xFF236E55 : 0xFFA6E5C8;
                case EVENT_OFFICIAL:
                    return isDark ? 0xFF47539E : 0xFFC5CDFF;
                case PUBLIC_CROSS_CHECKED:
                    return isDark ? 0xFF206880 : 0xFFA7DDEF;
                case PENDING_CLUE:
                default:
                    return isDark ? 0xFF7D5520 : 0xFFF2CE8A;
            }
        }

        public int chipTextColor(boolean isDark) {
            switch (this) {
                case SCENE_VERIFIED:
                    return isDark ? 0xFF6EE7B7 : 0xFF0A6C4F;
                case EVENT_OFFICIAL:
                    return isDark ? 0xFFA5B4FC : 0xFF3B48C7;
                case PUBLIC_CROSS_CHECKED:
                    return isDark ? 0xFF67E8F9 : 0xFF0B667D;
                case PENDING_CLUE:
                default:
                    return isDark ? 0xFFFCD34D : 0xFF924C00;
            }
        }

        public int stripBgColor(boolean isDark) {
            switch (this) {
                case SCENE_VERIFIED:
                    return isDark ? 0xCC112620 : 0xEBF5FCF9;
                case EVENT_OFFICIAL:
                    return isDark ? 0xCC1A1F3C : 0xEBF7F8FF;
                case PUBLIC_CROSS_CHECKED:
                    return isDark ? 0xCC102530 : 0xEBF4FBFD;
                case PENDING_CLUE:
                default:
                    return isDark ? 0xCC2B2012 : 0xEBFFFBF2;
            }
        }
    }

    private static final int MAX_PREVIEW_LENGTH = 56;

    private PilgrimEvidenceCardHelper() {
    }

    @NonNull
    public static EvidenceTier classify(@Nullable AnimeCandidateGroups.Work work) {
        if (work == null) {
            return EvidenceTier.PENDING_CLUE;
        }
        return classify(work.landmarkRelation, work.researchStatus, work.bangumiSubjectId);
    }

    @NonNull
    public static EvidenceTier classify(
            @Nullable String landmarkRelation,
            @Nullable String researchStatus,
            int bangumiSubjectId
    ) {
        if (bangumiSubjectId <= 0) {
            return EvidenceTier.PENDING_CLUE;
        }
        String relation = normalize(landmarkRelation);
        String status = normalize(researchStatus);
        if ("scene".equals(relation)) {
            return EvidenceTier.SCENE_VERIFIED;
        }
        if ("live".equals(relation)
                || "collaboration".equals(relation)
                || "pilgrimage".equals(relation)) {
            return EvidenceTier.EVENT_OFFICIAL;
        }
        if ("cross_checked".equals(status)
                || "page_checked".equals(status)
                || "point_match".equals(status)) {
            return EvidenceTier.PUBLIC_CROSS_CHECKED;
        }
        if (relation.isEmpty() && !"snippet".equals(status)) {
            return EvidenceTier.PUBLIC_CROSS_CHECKED;
        }
        return EvidenceTier.PENDING_CLUE;
    }

    @NonNull
    public static String extractHostBadge(@Nullable String url) {
        if (url == null || url.trim().isEmpty()) {
            return "";
        }
        return ResearchLinks.publisher(url.trim());
    }

    @NonNull
    public static List<String> extractHostBadges(@Nullable List<String> sources) {
        if (sources == null || sources.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> hosts = new ArrayList<>();
        for (String url : sources) {
            String host = extractHostBadge(url);
            if (!host.isEmpty() && !hosts.contains(host)) {
                hosts.add(host);
            }
        }
        return hosts;
    }

    @NonNull
    public static String formatSourcePillCaption(@Nullable List<String> sources) {
        if (sources == null || sources.isEmpty()) {
            return "";
        }
        return "✦ " + ResearchLinks.caption(sources);
    }

    @NonNull
    public static String formatUrlPreview(@Nullable String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        String host = ResearchLinks.publisher(trimmed);
        if (host.isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(trimmed);
            String path = uri.getPath();
            String preview = host;
            if (path != null && !path.isEmpty() && !"/".equals(path)) {
                String cleanPath = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
                preview = host + cleanPath;
            }
            if (preview.length() > MAX_PREVIEW_LENGTH) {
                return preview.substring(0, MAX_PREVIEW_LENGTH - 1) + "…";
            }
            return preview;
        } catch (RuntimeException ignored) {
            return host;
        }
    }

    /**
     * Extracts a clean host label from an HTTP/HTTPS endpoint URL without ever exposing
     * credentials, user info, query parameters, or paths.
     */
    @NonNull
    public static String extractEndpointHost(@Nullable String baseUrl) {
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            return "";
        }
        try {
            URI uri = URI.create(baseUrl.trim());
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return "";
            }
            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return "";
            }
            return host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    @NonNull
    public static View createEvidenceBadgeRow(
            @NonNull Context context,
            @Nullable AnimeCandidateGroups.Work work,
            @NonNull AppThemeStyler.Palette palette
    ) {
        EvidenceTier tier = classify(work);
        String detailText = (work != null && !work.landmarkEvidenceLabel().isEmpty())
                ? work.landmarkEvidenceLabel()
                : "AI 推测 · 待核实";

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        container.setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8));

        GradientDrawable stripBg = new GradientDrawable();
        stripBg.setShape(GradientDrawable.RECTANGLE);
        stripBg.setCornerRadius(dp(context, 14));
        stripBg.setColor(tier.stripBgColor(palette.isDark));
        stripBg.setStroke(Math.max(1, dp(context, 1)), tier.chipStrokeColor(palette.isDark));
        container.setBackground(stripBg);

        LinearLayout.LayoutParams containerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        containerLp.topMargin = dp(context, 8);
        container.setLayoutParams(containerLp);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setTag(AppThemeStyler.TAG_KEEP_STYLE);

        TextView tierChip = new TextView(context);
        tierChip.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tierChip.setText(tier.chipText());
        tierChip.setTextSize(11.5f);
        tierChip.setIncludeFontPadding(false);
        tierChip.setTypeface(null, Typeface.BOLD);
        tierChip.setTextColor(tier.chipTextColor(palette.isDark));
        tierChip.setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(dp(context, 999));
        chipBg.setColor(tier.chipBgColor(palette.isDark));
        chipBg.setStroke(Math.max(1, dp(context, 1)), tier.chipStrokeColor(palette.isDark));
        tierChip.setBackground(chipBg);
        topRow.addView(tierChip);

        if (work != null && work.bangumiSubjectId > 0 && tier != EvidenceTier.PENDING_CLUE) {
            TextView tvVerified = new TextView(context);
            tvVerified.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvVerified.setText("Bangumi #" + work.bangumiSubjectId);
            tvVerified.setTextSize(10.5f);
            tvVerified.setIncludeFontPadding(false);
            tvVerified.setTextColor(palette.textSecondary);
            LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            vLp.setMarginStart(dp(context, 8));
            tvVerified.setLayoutParams(vLp);
            topRow.addView(tvVerified);
        }

        container.addView(topRow);

        TextView tvDetail = new TextView(context);
        tvDetail.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvDetail.setText(detailText);
        tvDetail.setTextSize(12.2f);
        tvDetail.setIncludeFontPadding(false);
        tvDetail.setLineSpacing(dp(context, 2), 1.0f);
        tvDetail.setTextColor(palette.textBody);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        detailLp.topMargin = dp(context, 6);
        tvDetail.setLayoutParams(detailLp);
        container.addView(tvDetail);

        return container;
    }

    @NonNull
    public static TextView createSourcePillButton(
            @NonNull Activity activity,
            @Nullable List<String> sources,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView pill = new TextView(activity);
        pill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        if (sources == null || sources.isEmpty()) {
            pill.setVisibility(View.GONE);
            return pill;
        }
        String caption = formatSourcePillCaption(sources);
        int accent = readableAccent(palette);

        pill.setText(caption);
        pill.setContentDescription(caption);
        pill.setTextSize(12.2f);
        pill.setTypeface(null, Typeface.BOLD);
        pill.setTextColor(accent);
        pill.setIncludeFontPadding(false);
        pill.setSingleLine(true);
        pill.setEllipsize(TextUtils.TruncateAt.END);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setMinHeight(dp(activity, 34));
        pill.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7));
        pill.setClickable(true);
        pill.setFocusable(true);

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(dp(activity, 999));
        pillBg.setColor(palette.isDark
                ? withAlpha(palette.surfaceElevated, 232)
                : withAlpha(palette.softPrimaryBg, 235));
        pillBg.setStroke(
                Math.max(1, dp(activity, 1)),
                withAlpha(palette.primary, palette.isDark ? 128 : 96)
        );
        pill.setBackground(pillBg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(activity, 8);
        pill.setLayoutParams(lp);

        UiMotionHelper.attachSpringPress(pill);
        final List<String> safeSources = new ArrayList<>(sources);
        pill.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            ResearchLinks.open(activity, safeSources);
        });
        return pill;
    }

    static int readableAccent(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    private static String normalize(@Nullable String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
