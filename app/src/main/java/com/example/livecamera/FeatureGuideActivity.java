package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class FeatureGuideActivity extends AppCompatActivity {

    private View layoutFeatureGuideHeader;
    private View scrollFeatureGuideContent;

    private View viewGuideStepLine1;
    private View viewGuideStepLine2;
    private View viewGuideStepLine3;

    private View cardGuideModeAuto;
    private ImageView ivGuideModeAutoIcon;
    private TextView tvGuideModeAutoTitle;
    private TextView tvGuideModeAutoTag;
    private TextView tvGuideModeAutoDesc;

    private View cardGuideModeAnime;
    private ImageView ivGuideModeAnimeIcon;
    private TextView tvGuideModeAnimeTitle;
    private TextView tvGuideModeAnimeTag;
    private TextView tvGuideModeAnimeDesc;

    private View cardGuideModeDomestic;
    private ImageView ivGuideModeDomesticIcon;
    private TextView tvGuideModeDomesticTitle;
    private TextView tvGuideModeDomesticTag;
    private TextView tvGuideModeDomesticDesc;

    private ImageView ivGuideTipCamera;
    private ImageView ivGuideTipRematch;
    private ImageView ivGuideTipLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_feature_guide);
        bindViews();
        applyWindowInsets();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainFeatureGuide));
        applyGuideThemeAccents();
        UiMotionHelper.staggerSpringPopIn(
                50L,
                findViewById(R.id.cardGuideHero),
                findViewById(R.id.cardGuideSteps),
                findViewById(R.id.cardGuideModes),
                findViewById(R.id.cardGuideTips)
        );
        ViewCompat.requestApplyInsets(findViewById(R.id.mainFeatureGuide));
    }

    private void applyWindowInsets() {
        final int headerStart = layoutFeatureGuideHeader.getPaddingStart();
        final int headerTop = layoutFeatureGuideHeader.getPaddingTop();
        final int headerEnd = layoutFeatureGuideHeader.getPaddingEnd();
        final int headerBottom = layoutFeatureGuideHeader.getPaddingBottom();

        final int scrollStart = scrollFeatureGuideContent.getPaddingStart();
        final int scrollTop = scrollFeatureGuideContent.getPaddingTop();
        final int scrollEnd = scrollFeatureGuideContent.getPaddingEnd();
        final int scrollBottom = scrollFeatureGuideContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainFeatureGuide), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            layoutFeatureGuideHeader.setPaddingRelative(
                    headerStart + systemBars.left,
                    headerTop + systemBars.top,
                    headerEnd + systemBars.right,
                    headerBottom
            );
            scrollFeatureGuideContent.setPaddingRelative(
                    scrollStart + systemBars.left,
                    scrollTop,
                    scrollEnd + systemBars.right,
                    scrollBottom + systemBars.bottom
            );
            return insets;
        });
    }

    private void bindViews() {
        layoutFeatureGuideHeader = findViewById(R.id.layoutFeatureGuideHeader);
        scrollFeatureGuideContent = findViewById(R.id.scrollFeatureGuideContent);
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutFeatureGuideHeader,
                "巡礼指南",
                "实景识图、三种模式与打卡手帐全览",
                "使用说明"
        );

        viewGuideStepLine1 = findViewById(R.id.viewGuideStepLine1);
        viewGuideStepLine2 = findViewById(R.id.viewGuideStepLine2);
        viewGuideStepLine3 = findViewById(R.id.viewGuideStepLine3);

        cardGuideModeAuto = findViewById(R.id.cardGuideModeAuto);
        ivGuideModeAutoIcon = findViewById(R.id.ivGuideModeAutoIcon);
        tvGuideModeAutoTitle = findViewById(R.id.tvGuideModeAutoTitle);
        tvGuideModeAutoTag = findViewById(R.id.tvGuideModeAutoTag);
        tvGuideModeAutoDesc = findViewById(R.id.tvGuideModeAutoDesc);

        cardGuideModeAnime = findViewById(R.id.cardGuideModeAnime);
        ivGuideModeAnimeIcon = findViewById(R.id.ivGuideModeAnimeIcon);
        tvGuideModeAnimeTitle = findViewById(R.id.tvGuideModeAnimeTitle);
        tvGuideModeAnimeTag = findViewById(R.id.tvGuideModeAnimeTag);
        tvGuideModeAnimeDesc = findViewById(R.id.tvGuideModeAnimeDesc);

        cardGuideModeDomestic = findViewById(R.id.cardGuideModeDomestic);
        ivGuideModeDomesticIcon = findViewById(R.id.ivGuideModeDomesticIcon);
        tvGuideModeDomesticTitle = findViewById(R.id.tvGuideModeDomesticTitle);
        tvGuideModeDomesticTag = findViewById(R.id.tvGuideModeDomesticTag);
        tvGuideModeDomesticDesc = findViewById(R.id.tvGuideModeDomesticDesc);

        ivGuideTipCamera = findViewById(R.id.ivGuideTipCamera);
        ivGuideTipRematch = findViewById(R.id.ivGuideTipRematch);
        ivGuideTipLocation = findViewById(R.id.ivGuideTipLocation);
    }

    private void applyGuideThemeAccents() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        int stepAxisColor = withAlpha(palette.primary, palette.isDark ? 112 : 76);
        styleStepConnector(viewGuideStepLine1, stepAxisColor);
        styleStepConnector(viewGuideStepLine2, stepAxisColor);
        styleStepConnector(viewGuideStepLine3, stepAxisColor);

        if (palette.isDark) {
            styleModeSubCard(
                    cardGuideModeAuto,
                    ivGuideModeAutoIcon,
                    tvGuideModeAutoTitle,
                    tvGuideModeAutoTag,
                    tvGuideModeAutoDesc,
                    palette,
                    Color.parseColor("#1D2545"),
                    Color.parseColor("#38457A"),
                    Color.parseColor("#92A0FF"),
                    Color.parseColor("#2A3562"),
                    Color.parseColor("#B3BDFF")
            );
            styleModeSubCard(
                    cardGuideModeAnime,
                    ivGuideModeAnimeIcon,
                    tvGuideModeAnimeTitle,
                    tvGuideModeAnimeTag,
                    tvGuideModeAnimeDesc,
                    palette,
                    Color.parseColor("#2C1E38"),
                    Color.parseColor("#61345C"),
                    Color.parseColor("#F472B6"),
                    Color.parseColor("#422548"),
                    Color.parseColor("#F9A8D4")
            );
            styleModeSubCard(
                    cardGuideModeDomestic,
                    ivGuideModeDomesticIcon,
                    tvGuideModeDomesticTitle,
                    tvGuideModeDomesticTag,
                    tvGuideModeDomesticDesc,
                    palette,
                    Color.parseColor("#152E2B"),
                    Color.parseColor("#265C52"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#1D443E"),
                    Color.parseColor("#6EE7B7")
            );
        } else {
            styleModeSubCard(
                    cardGuideModeAuto,
                    ivGuideModeAutoIcon,
                    tvGuideModeAutoTitle,
                    tvGuideModeAutoTag,
                    tvGuideModeAutoDesc,
                    palette,
                    Color.parseColor("#F1F3FF"),
                    Color.parseColor("#D6DCFF"),
                    Color.parseColor("#5B6BFF"),
                    Color.parseColor("#E1E6FF"),
                    Color.parseColor("#4B5BF0")
            );
            styleModeSubCard(
                    cardGuideModeAnime,
                    ivGuideModeAnimeIcon,
                    tvGuideModeAnimeTitle,
                    tvGuideModeAnimeTag,
                    tvGuideModeAnimeDesc,
                    palette,
                    Color.parseColor("#FFF1F7"),
                    Color.parseColor("#FBCFE8"),
                    Color.parseColor("#EC4899"),
                    Color.parseColor("#FCE2EF"),
                    Color.parseColor("#DB2777")
            );
            styleModeSubCard(
                    cardGuideModeDomestic,
                    ivGuideModeDomesticIcon,
                    tvGuideModeDomesticTitle,
                    tvGuideModeDomesticTag,
                    tvGuideModeDomesticDesc,
                    palette,
                    Color.parseColor("#ECFDF5"),
                    Color.parseColor("#BDEFD9"),
                    Color.parseColor("#10B981"),
                    Color.parseColor("#D1FAE5"),
                    Color.parseColor("#059669")
            );
        }

        styleTipIconPill(ivGuideTipCamera, palette);
        styleTipIconPill(ivGuideTipRematch, palette);
        styleTipIconPill(ivGuideTipLocation, palette);
    }

    private void styleStepConnector(@Nullable View lineView, int color) {
        if (lineView == null) {
            return;
        }
        GradientDrawable lineBg = new GradientDrawable();
        lineBg.setShape(GradientDrawable.RECTANGLE);
        lineBg.setCornerRadius(dp(99));
        lineBg.setColor(color);
        lineView.setBackground(lineBg);
    }

    private void styleModeSubCard(
            @Nullable View cardView,
            @Nullable ImageView iconView,
            @Nullable TextView titleView,
            @Nullable TextView tagView,
            @Nullable TextView descView,
            @NonNull AppThemeStyler.Palette palette,
            int fillColor,
            int strokeColor,
            int accentColor,
            int pillBgColor,
            int tagTextColor
    ) {
        if (cardView != null) {
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setShape(GradientDrawable.RECTANGLE);
            cardBg.setCornerRadius(dp(18));
            cardBg.setColor(fillColor);
            cardBg.setStroke(Math.max(1, dp(1)), strokeColor);
            cardView.setBackground(cardBg);
        }

        if (iconView != null) {
            GradientDrawable iconBg = new GradientDrawable();
            iconBg.setShape(GradientDrawable.RECTANGLE);
            iconBg.setCornerRadius(dp(11));
            iconBg.setColor(pillBgColor);
            iconView.setBackground(iconBg);
            iconView.setImageTintList(ColorStateList.valueOf(accentColor));
        }

        if (titleView != null) {
            titleView.setTextColor(palette.textPrimary);
        }

        if (tagView != null) {
            GradientDrawable tagBg = new GradientDrawable();
            tagBg.setShape(GradientDrawable.RECTANGLE);
            tagBg.setCornerRadius(dp(99));
            tagBg.setColor(pillBgColor);
            tagView.setBackground(tagBg);
            tagView.setTextColor(tagTextColor);
        }

        if (descView != null) {
            descView.setTextColor(palette.textSecondary);
        }
    }

    private void styleTipIconPill(@Nullable ImageView iconView, @NonNull AppThemeStyler.Palette palette) {
        if (iconView == null) {
            return;
        }
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.RECTANGLE);
        iconBg.setCornerRadius(dp(11));
        iconBg.setColor(palette.softPrimaryBg);
        iconView.setBackground(iconBg);
        iconView.setImageTintList(ColorStateList.valueOf(palette.primary));
    }

    private int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
