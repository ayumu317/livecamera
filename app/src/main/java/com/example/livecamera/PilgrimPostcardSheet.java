package com.example.livecamera;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Interactive BottomSheet for previewing, customizing, saving, and sharing Pilgrim Postcard 2.0 cards.
 */
public final class PilgrimPostcardSheet {

    private final AppCompatActivity activity;
    private final PilgrimRecord record;
    private final AppThemeStyler.Palette palette;
    private final BottomSheetDialog dialog;
    private final ExecutorService renderExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger previewGeneration = new AtomicInteger(0);

    private PilgrimPostcardGenerator.PostcardOptions options;
    private boolean photoLoaded;
    @Nullable
    private Bitmap cachedSourcePhoto;
    @Nullable
    private Bitmap displayedPreviewBitmap;
    private boolean exportBusy;

    private ImageView ivPreview;
    private ProgressBar pbPreview;
    private TextView tvTemplateCaption;
    private TextView tvModeBadge;
    private LinearLayout layoutTemplates;
    private TextView chipShowLocation;
    private TextView chipShowCommentary;
    private TextView chipShowDate;
    private TextView chipShowPalette;
    private MaterialButton btnSaveGallery;
    private MaterialButton btnShare;

    private PilgrimPostcardSheet(@NonNull AppCompatActivity activity, @NonNull PilgrimRecord record) {
        this.activity = activity;
        this.record = record;
        this.palette = AppThemeStyler.resolvePalette(activity);
        this.options = PilgrimPostcardGenerator.PostcardOptions.defaults(activity);
        this.dialog = new BottomSheetDialog(activity);
    }

    public static void show(@NonNull AppCompatActivity activity, @Nullable PilgrimRecord record) {
        if (record == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        new PilgrimPostcardSheet(activity, record).open();
    }

    private void open() {
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_pilgrim_postcard_sheet, null, false);
        bindViews(root);
        AppThemeStyler.applyToBottomSheet(activity, root);
        styleStaticChrome(root);
        rebuildTemplateChips();
        updateToggleChipStyles();
        bindListeners();

        dialog.setOnDismissListener(d -> cleanupResources());
        AppThemeStyler.presentBottomSheet(dialog, root);
        schedulePreviewRender(false);
    }

    private void bindViews(@NonNull View root) {
        ivPreview = root.findViewById(R.id.ivPostcardPreview);
        pbPreview = root.findViewById(R.id.pbPostcardPreview);
        tvTemplateCaption = root.findViewById(R.id.tvPostcardTemplateCaption);
        tvModeBadge = root.findViewById(R.id.tvPostcardModeBadge);
        layoutTemplates = root.findViewById(R.id.layoutPostcardTemplates);
        chipShowLocation = root.findViewById(R.id.chipPostcardShowLocation);
        chipShowCommentary = root.findViewById(R.id.chipPostcardShowCommentary);
        chipShowDate = root.findViewById(R.id.chipPostcardShowDate);
        chipShowPalette = root.findViewById(R.id.chipPostcardShowPalette);
        btnSaveGallery = root.findViewById(R.id.btnPostcardSaveGallery);
        btnShare = root.findViewById(R.id.btnPostcardShare);
    }

    private void styleStaticChrome(@NonNull View root) {
        View handle = root.findViewById(R.id.viewPostcardSheetHandle);
        if (handle != null) {
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setCornerRadius(dp(99));
            handleBg.setColor(palette.stroke);
            handle.setBackground(handleBg);
        }

        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        PilgrimPostcardGenerator.RecordMode mode = PilgrimPostcardGenerator.resolveRecordMode(record);
        tvModeBadge.setText(mode.badgeText);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(99));
        badgeBg.setColor(palette.softPrimaryBg);
        badgeBg.setStroke(Math.max(1, dp(1)), withAlpha(readableAccent, palette.isDark ? 105 : 70));
        tvModeBadge.setBackground(badgeBg);
        tvModeBadge.setTextColor(readableAccent);

        // Secondary outline button: 保存相册
        btnSaveGallery.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnSaveGallery.setTextColor(palette.textPrimary);
        btnSaveGallery.setIconTint(ColorStateList.valueOf(readableAccent));
        btnSaveGallery.setStrokeWidth(Math.max(1, dp(1)));
        btnSaveGallery.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnSaveGallery.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));

        // Primary filled CTA: 分享纪念卡 (WCAG-safe across all 5 themes)
        AppThemeStyler.stylePrimaryFilledButton(btnShare, palette);
    }

    private void bindListeners() {
        UiMotionHelper.attachSpringPress(chipShowLocation);
        chipShowLocation.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            options = options.withShowLocation(!options.showLocation);
            updateToggleChipStyles();
            schedulePreviewRender(true);
        });

        UiMotionHelper.attachSpringPress(chipShowCommentary);
        chipShowCommentary.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            options = options.withShowCommentary(!options.showCommentary);
            updateToggleChipStyles();
            schedulePreviewRender(true);
        });

        UiMotionHelper.attachSpringPress(chipShowDate);
        chipShowDate.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            options = options.withShowDate(!options.showDate);
            updateToggleChipStyles();
            schedulePreviewRender(true);
        });

        if (chipShowPalette != null) {
            UiMotionHelper.attachSpringPress(chipShowPalette);
            chipShowPalette.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                options = options.withShowColorPalette(!options.showColorPalette);
                updateToggleChipStyles();
                schedulePreviewRender(true);
            });
        }

        UiMotionHelper.attachSpringPress(btnSaveGallery);
        btnSaveGallery.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            saveCurrentPostcardToGallery();
        });

        UiMotionHelper.attachSpringPress(btnShare);
        btnShare.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            shareCurrentPostcard();
        });
    }

    private void rebuildTemplateChips() {
        layoutTemplates.removeAllViews();
        PilgrimPostcardGenerator.PostcardTemplate[] templates = PilgrimPostcardGenerator.PostcardTemplate.values();
        int chipGap = dp(8);
        int strokeWidth = Math.max(1, dp(1));

        for (int i = 0; i < templates.length; i++) {
            final PilgrimPostcardGenerator.PostcardTemplate template = templates[i];
            boolean selected = template == options.template;

            LinearLayout chip = new LinearLayout(activity);
            chip.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setMinimumHeight(dp(38));
            chip.setPadding(dp(12), dp(8), dp(14), dp(8));

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(999));
            if (selected) {
                bg.setColor(palette.primaryButtonBg);
            } else {
                bg.setColor(palette.surfaceElevated);
                bg.setStroke(strokeWidth, palette.stroke);
            }
            chip.setBackground(bg);

            View dot = new View(activity);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(resolveTemplateSwatchColor(template));
            if (selected) {
                dotBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primaryButtonFg, 180));
            }
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotLp.setMarginEnd(dp(7));
            chip.addView(dot, dotLp);

            TextView label = new TextView(activity);
            label.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            label.setText(template.displayName);
            label.setSingleLine(true);
            label.setIncludeFontPadding(false);
            label.setTextSize(12.5f);
            label.setTypeface(label.getTypeface(), Typeface.BOLD);
            label.setTextColor(selected ? palette.primaryButtonFg : palette.textPrimary);
            chip.addView(label);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i < templates.length - 1) {
                lp.setMarginEnd(chipGap);
            }
            chip.setLayoutParams(lp);

            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                if (options.template != template) {
                    options = options.withTemplate(template);
                    rebuildTemplateChips();
                    schedulePreviewRender(true);
                }
            });
            layoutTemplates.addView(chip);
        }

        tvTemplateCaption.setText(options.template.subtitle);
    }

    private void updateToggleChipStyles() {
        applyToggleChipStyle(chipShowLocation, "显示地点", options.showLocation);
        applyToggleChipStyle(chipShowCommentary, "显示解说", options.showCommentary);
        applyToggleChipStyle(chipShowDate, "显示日期", options.showDate);
        if (chipShowPalette != null) {
            applyToggleChipStyle(chipShowPalette, "叠加 5 色电影帧色卡", options.showColorPalette);
        }
    }

    private void applyToggleChipStyle(@NonNull TextView chip, @NonNull String label, boolean enabled) {
        chip.setText((enabled ? "✓ " : "○ ") + label);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(14));
        int strokeWidth = Math.max(1, dp(1));
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (enabled) {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(strokeWidth, readableAccent);
            chip.setTextColor(readableAccent);
        } else {
            bg.setColor(palette.surfaceElevated);
            bg.setStroke(strokeWidth, palette.stroke);
            chip.setTextColor(palette.textSecondary);
        }
        chip.setBackground(bg);
    }

    private void schedulePreviewRender(boolean crossfade) {
        final int generation = previewGeneration.incrementAndGet();
        final PilgrimPostcardGenerator.PostcardOptions snapshot = options;
        if (displayedPreviewBitmap == null) {
            pbPreview.setVisibility(View.VISIBLE);
        }
        renderExecutor.execute(() -> {
            if (generation != previewGeneration.get()) {
                return;
            }
            if (!photoLoaded) {
                cachedSourcePhoto = PilgrimPostcardGenerator.loadPreviewPhoto(activity, record);
                photoLoaded = true;
            }
            if (generation != previewGeneration.get()) {
                return;
            }
            Bitmap rendered = PilgrimPostcardGenerator.renderPostcardPreviewBitmap(
                    activity,
                    record,
                    snapshot,
                    cachedSourcePhoto
            );
            runSafelyOnUiThread(() -> {
                if (generation != previewGeneration.get() || !dialog.isShowing()) {
                    rendered.recycle();
                    return;
                }
                Bitmap previous = displayedPreviewBitmap;
                displayedPreviewBitmap = rendered;
                pbPreview.setVisibility(View.GONE);
                ivPreview.setImageBitmap(rendered);
                if (crossfade) {
                    ivPreview.animate().cancel();
                    ivPreview.setAlpha(0.72f);
                    ivPreview.animate().alpha(1f).setDuration(150L).start();
                } else {
                    ivPreview.setAlpha(1f);
                }
                if (previous != null && previous != rendered && !previous.isRecycled()) {
                    previous.recycle();
                }
            });
        });
    }

    private void saveCurrentPostcardToGallery() {
        if (exportBusy) {
            return;
        }
        setExportBusy(true, true);
        final PilgrimPostcardGenerator.PostcardOptions snapshot = options;
        renderExecutor.execute(() -> {
            try {
                PilgrimPostcardGenerator.savePostcardToGallery(activity, record, snapshot);
                runSafelyOnUiThread(() -> {
                    setExportBusy(false, false);
                    UiMotionHelper.confirm(btnSaveGallery);
                    Toast.makeText(activity, "已保存到系统相册「巡礼相机」", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    setExportBusy(false, false);
                    Toast.makeText(activity, "保存到相册失败，请稍后重试", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void shareCurrentPostcard() {
        if (exportBusy) {
            return;
        }
        setExportBusy(true, false);
        final PilgrimPostcardGenerator.PostcardOptions snapshot = options;
        renderExecutor.execute(() -> {
            try {
                File cardFile = PilgrimPostcardGenerator.generatePostcardPng(activity, record, snapshot);
                Uri fileUri = FileProvider.getUriForFile(
                        activity,
                        activity.getPackageName() + ".fileprovider",
                        cardFile
                );
                PilgrimPostcardGenerator.RecordMode mode = PilgrimPostcardGenerator.resolveRecordMode(record);
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "巡礼相机 · " + mode.badgeText.replace("✦ ", ""));
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runSafelyOnUiThread(() -> {
                    setExportBusy(false, false);
                    UiMotionHelper.confirm(btnShare);
                    activity.startActivity(Intent.createChooser(shareIntent, "分享巡礼纪念卡"));
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    setExportBusy(false, false);
                    Toast.makeText(activity, "纪念卡生成失败，请稍后重试", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void setExportBusy(boolean busy, boolean savingGallery) {
        exportBusy = busy;
        btnSaveGallery.setEnabled(!busy);
        btnShare.setEnabled(!busy);
        if (busy) {
            btnSaveGallery.setText(savingGallery ? "保存中…" : "保存相册");
            btnShare.setText(savingGallery ? "分享纪念卡" : "生成中…");
        } else {
            btnSaveGallery.setText("保存相册");
            btnShare.setText("分享纪念卡");
        }
    }

    private int resolveTemplateSwatchColor(@NonNull PilgrimPostcardGenerator.PostcardTemplate template) {
        switch (template) {
            case FILM_TICKET:
                return Color.parseColor("#2A324B");
            case JAPAN_STAMP:
                return Color.parseColor("#D93860");
            case STARLIGHT_DARK:
                return Color.parseColor("#F2C97D");
            case SKY_POLAROID:
            default:
                return palette.primary;
        }
    }

    private void cleanupResources() {
        previewGeneration.incrementAndGet();
        if (ivPreview != null) {
            ivPreview.setImageDrawable(null);
        }
        if (displayedPreviewBitmap != null && !displayedPreviewBitmap.isRecycled()) {
            displayedPreviewBitmap.recycle();
            displayedPreviewBitmap = null;
        }
        if (!renderExecutor.isShutdown()) {
            renderExecutor.execute(() -> {
                if (cachedSourcePhoto != null && !cachedSourcePhoto.isRecycled()) {
                    cachedSourcePhoto.recycle();
                    cachedSourcePhoto = null;
                }
            });
            renderExecutor.shutdown();
        }
    }

    private void runSafelyOnUiThread(@NonNull Runnable action) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        activity.runOnUiThread(action);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }
}
