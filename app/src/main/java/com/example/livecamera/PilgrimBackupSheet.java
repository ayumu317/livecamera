package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

/**
 * Frosted-glass 5-theme adaptive BottomSheet for Pilgrim Diary ZIP/JSON backup & restore.
 */
public final class PilgrimBackupSheet {

    public interface Callbacks {
        void onRequestExportZip();
        void onRequestImportBackup();
    }

    private PilgrimBackupSheet() {
    }

    public static void show(
            @NonNull Activity activity,
            int totalRecords,
            int localPhotoCount,
            @NonNull Callbacks callbacks
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        int safeRecords = Math.max(0, totalRecords);
        int safePhotos = Math.max(0, localPhotoCount);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;

        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 26));

        // Top drag handle pill
        View handle = new View(activity);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(
                dp(activity, 42),
                dp(activity, 4)
        );
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(activity, 16);
        root.addView(handle, handleLp);

        // Eyebrow pill
        TextView tvEyebrow = new TextView(activity);
        tvEyebrow.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvEyebrow.setText("✦ 数据安全");
        tvEyebrow.setTextSize(11.5f);
        tvEyebrow.setTypeface(tvEyebrow.getTypeface(), Typeface.BOLD);
        tvEyebrow.setTextColor(readableAccent);
        tvEyebrow.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        GradientDrawable eyebrowBg = new GradientDrawable();
        eyebrowBg.setShape(GradientDrawable.RECTANGLE);
        eyebrowBg.setCornerRadius(dp(activity, 999));
        eyebrowBg.setColor(palette.softPrimaryBg);
        eyebrowBg.setStroke(
                Math.max(1, dp(activity, 1)),
                withAlpha(readableAccent, palette.isDark ? 105 : 70)
        );
        tvEyebrow.setBackground(eyebrowBg);
        LinearLayout.LayoutParams eyebrowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        eyebrowLp.bottomMargin = dp(activity, 10);
        root.addView(tvEyebrow, eyebrowLp);

        // Sheet title
        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("巡礼手帐备份与恢复");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(19f);
        tvTitle.setTypeface(tvTitle.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleLp.bottomMargin = dp(activity, 14);
        root.addView(tvTitle, titleLp);

        // Inset stats summary card
        MaterialCardView statsCard = new MaterialCardView(activity);
        statsCard.setTag(AppThemeStyler.TAG_SURFACE_INSET);
        statsCard.setRadius(dp(activity, 18));
        statsCard.setCardElevation(0f);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.bottomMargin = dp(activity, 18);
        statsCard.setLayoutParams(cardLp);

        LinearLayout cardContent = new LinearLayout(activity);
        cardContent.setOrientation(LinearLayout.VERTICAL);
        cardContent.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        TextView tvStatsHeadline = new TextView(activity);
        tvStatsHeadline.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStatsHeadline.setText(
                "本地手帐共 " + safeRecords + " 篇 · 含 " + safePhotos + " 张本地实拍图"
        );
        tvStatsHeadline.setTextColor(palette.textPrimary);
        tvStatsHeadline.setTextSize(14.5f);
        tvStatsHeadline.setTypeface(tvStatsHeadline.getTypeface(), Typeface.BOLD);
        cardContent.addView(tvStatsHeadline);

        TextView tvStatsHint = new TextView(activity);
        tvStatsHint.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStatsHint.setText(safeRecords > 0
                ? "导出包将完整打包全部手帐文字与本地实拍原图，方便换机或离线留档。"
                : "当前暂无可导出的本地手帐，仍可直接选择历史备份文件进行恢复。");
        tvStatsHint.setTextColor(palette.textSecondary);
        tvStatsHint.setTextSize(12.5f);
        tvStatsHint.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams statsHintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statsHintLp.topMargin = dp(activity, 5);
        cardContent.addView(tvStatsHint, statsHintLp);

        statsCard.addView(cardContent);
        root.addView(statsCard);

        // Primary action button: Export ZIP
        MaterialButton btnExport = new MaterialButton(activity);
        btnExport.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnExport.setText("导出完整备份 (.zip)");
        btnExport.setAllCaps(false);
        btnExport.setTextSize(14.5f);
        btnExport.setTypeface(btnExport.getTypeface(), Typeface.BOLD);
        btnExport.setCornerRadius(dp(activity, 16));
        btnExport.setInsetTop(0);
        btnExport.setInsetBottom(0);
        btnExport.setMinHeight(dp(activity, 48));
        btnExport.setMinimumHeight(dp(activity, 48));
        btnExport.setElevation(0f);
        AppThemeStyler.stylePrimaryFilledButton(btnExport, palette);
        btnExport.setEnabled(safeRecords > 0);
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 48)
        );
        exportLp.bottomMargin = safeRecords > 0 ? dp(activity, 10) : dp(activity, 6);
        if (safeRecords > 0) {
            UiMotionHelper.attachSpringPress(btnExport);
            btnExport.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callbacks.onRequestExportZip();
            });
        }
        root.addView(btnExport, exportLp);

        if (safeRecords == 0) {
            TextView tvExportDisabledHint = new TextView(activity);
            tvExportDisabledHint.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvExportDisabledHint.setText("拍下或恢复至少 1 篇巡礼手帐后即可导出完整备份");
            tvExportDisabledHint.setTextColor(palette.textSecondary);
            tvExportDisabledHint.setTextSize(12f);
            tvExportDisabledHint.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams disabledHintLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            disabledHintLp.bottomMargin = dp(activity, 10);
            root.addView(tvExportDisabledHint, disabledHintLp);
        }

        // Secondary outlined action button: Import ZIP / JSON (always enabled)
        MaterialButton btnImport = new MaterialButton(
                activity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnImport.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnImport.setText("从备份恢复 (.zip / .json)");
        btnImport.setAllCaps(false);
        btnImport.setTextSize(14.5f);
        btnImport.setTypeface(btnImport.getTypeface(), Typeface.BOLD);
        btnImport.setCornerRadius(dp(activity, 16));
        btnImport.setInsetTop(0);
        btnImport.setInsetBottom(0);
        btnImport.setMinHeight(dp(activity, 48));
        btnImport.setMinimumHeight(dp(activity, 48));
        btnImport.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnImport.setTextColor(readableAccent);
        btnImport.setStrokeWidth(Math.max(1, dp(activity, 1)));
        btnImport.setStrokeColor(ColorStateList.valueOf(
                withAlpha(readableAccent, palette.isDark ? 150 : 120)
        ));
        btnImport.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 32)));
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 48)
        );
        UiMotionHelper.attachSpringPress(btnImport);
        btnImport.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
            callbacks.onRequestImportBackup();
        });
        root.addView(btnImport, importLp);

        // Bottom safety caption
        TextView tvSafetyCaption = new TextView(activity);
        tvSafetyCaption.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSafetyCaption.setText("全程通过系统文件选择器操作，无需存储权限；重复导入自动去重，不覆盖已有记录。");
        tvSafetyCaption.setTextColor(palette.textSecondary);
        tvSafetyCaption.setTextSize(12f);
        tvSafetyCaption.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams captionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        captionLp.topMargin = dp(activity, 14);
        root.addView(tvSafetyCaption, captionLp);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }
}
