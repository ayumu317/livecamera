package com.example.livecamera;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Fullscreen scene comparison dialog, ghost overlay camera launcher, and HD souvenir export sheet
 * extracted from {@link MainActivity}.
 */
final class MainCompareDialogController {

    private static final String TAG = "MainActivity";
    private static final String GHOST_OVERLAY_REF_FILE = "ghost_overlay_ref.png";

    interface Host {
        @NonNull AppCompatActivity getActivity();

        @NonNull String getColorTheme();

        @NonNull ExecutorService getBackgroundExecutor();

        @Nullable ActivityResultLauncher<Intent> getGhostCameraLauncher();

        @Nullable SceneReference getCurrentSceneReference();

        @Nullable Uri getSelectedImageUri();

        @NonNull String resolveCompareTitle();

        @NonNull String resolveCompareSubtitle(@NonNull SceneReference scene);

        @NonNull String resolveSceneReferenceLabel(@NonNull SceneReference scene);

        void bindSceneSource(@NonNull TextView view, @NonNull SceneReference scene);

        void setActiveComparePhotoReloader(@Nullable Consumer<Uri> reloader);

        void runSafelyOnUiThread(@NonNull Runnable action);

        void showToast(@NonNull String message);
    }

    private final Host host;

    MainCompareDialogController(@NonNull Host host) {
        this.host = host;
    }

    void openFullscreenSceneCompare(@Nullable View hapticAnchor) {
        AppCompatActivity activity = host.getActivity();
        SceneReference scene = host.getCurrentSceneReference();
        Uri photo = host.getSelectedImageUri();
        if (scene == null) {
            host.showToast(activity.getString(R.string.scene_frame_missing));
            return;
        }
        if (hapticAnchor != null) {
            UiMotionHelper.tick(hapticAnchor);
        }
        openCompareDialogInternal(
                activity,
                host.getColorTheme(),
                host.getBackgroundExecutor(),
                scene.imageUrl,
                photo,
                host.resolveCompareTitle(),
                host.resolveCompareSubtitle(scene),
                host.resolveSceneReferenceLabel(scene),
                scene.source,
                scene,
                true
        );
    }

    /**
     * Standalone entry point allowing Home custom 2-photo studio or Diary records to launch the
     * exact same fullscreen comparison studio (sync score, 5-color palette, 1440px PNG, 4s MP4).
     */
    static void openStandaloneSceneCompare(
            @NonNull AppCompatActivity activity,
            @NonNull String colorTheme,
            @NonNull ExecutorService backgroundExecutor,
            @NonNull Object referenceSource,
            @NonNull Object realSource,
            @NonNull String titleText,
            @NonNull String subtitleText,
            @Nullable String sourceAttribution,
            @NonNull Consumer<String> toastCallback
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        MainCompareDialogController standalone = new MainCompareDialogController(new Host() {
            @NonNull
            @Override
            public AppCompatActivity getActivity() {
                return activity;
            }

            @NonNull
            @Override
            public String getColorTheme() {
                return colorTheme;
            }

            @NonNull
            @Override
            public ExecutorService getBackgroundExecutor() {
                return backgroundExecutor;
            }

            @Nullable
            @Override
            public ActivityResultLauncher<Intent> getGhostCameraLauncher() {
                return null;
            }

            @Nullable
            @Override
            public SceneReference getCurrentSceneReference() {
                return null;
            }

            @Nullable
            @Override
            public Uri getSelectedImageUri() {
                return realSource instanceof Uri ? (Uri) realSource : null;
            }

            @NonNull
            @Override
            public String resolveCompareTitle() {
                return titleText;
            }

            @NonNull
            @Override
            public String resolveCompareSubtitle(@NonNull SceneReference scene) {
                return subtitleText;
            }

            @NonNull
            @Override
            public String resolveSceneReferenceLabel(@NonNull SceneReference scene) {
                return "参考原片";
            }

            @Override
            public void bindSceneSource(@NonNull TextView view, @NonNull SceneReference scene) {
                view.setVisibility(View.GONE);
            }

            @Override
            public void setActiveComparePhotoReloader(@Nullable Consumer<Uri> reloader) {
            }

            @Override
            public void runSafelyOnUiThread(@NonNull Runnable action) {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        action.run();
                    }
                });
            }

            @Override
            public void showToast(@NonNull String message) {
                toastCallback.accept(message);
            }
        });
        standalone.openCompareDialogInternal(
                activity,
                colorTheme,
                backgroundExecutor,
                referenceSource,
                realSource,
                titleText,
                subtitleText,
                "参考原片",
                sourceAttribution,
                null,
                false
        );
    }

    private void openCompareDialogInternal(
            @NonNull AppCompatActivity activity,
            @NonNull String colorTheme,
            @NonNull ExecutorService backgroundExecutor,
            @NonNull Object referenceSource,
            @Nullable Object realPhotoSource,
            @NonNull String titleText,
            @NonNull String subtitleText,
            @NonNull String referenceLabel,
            @Nullable String sourceAttribution,
            @Nullable SceneReference boundScene,
            boolean enableGhostCameraAndReloader
    ) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        View content = activity.getLayoutInflater().inflate(R.layout.dialog_scene_compare, null, false);
        dialog.setContentView(content);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        SceneCompareView compareView = content.findViewById(R.id.viewSceneCompare);
        TextView tvTitle = content.findViewById(R.id.tvCompareTitle);
        TextView tvSub = content.findViewById(R.id.tvCompareSubtitle);
        MaterialButton btnClose = content.findViewById(R.id.btnCompareClose);
        MaterialButton btnCurtain = content.findViewById(R.id.btnCompareCurtain);
        MaterialButton btnDiagonal = content.findViewById(R.id.btnCompareDiagonal);
        MaterialButton btnOverlay = content.findViewById(R.id.btnCompareOverlay);
        MaterialButton btnExport = content.findViewById(R.id.btnCompareExport);
        MaterialButton btnGhostCamera = content.findViewById(R.id.btnCompareGhostCamera);
        MaterialButton btnResetAlign = content.findViewById(R.id.btnCompareResetAlign);
        TextView tvSliderLabel = content.findViewById(R.id.tvCompareSliderLabel);
        TextView tvPercent = content.findViewById(R.id.tvComparePercent);
        TextView status = content.findViewById(R.id.tvCompareStatus);
        SeekBar seekBar = content.findViewById(R.id.seekCompareControl);
        View layoutInsightStrip = content.findViewById(R.id.layoutCompareInsightStrip);
        TextView tvSyncBadge = content.findViewById(R.id.tvCompareSyncBadge);
        TextView tvSyncTip = content.findViewById(R.id.tvCompareSyncTip);
        LinearLayout layoutPaletteSwatches = content.findViewById(R.id.layoutComparePaletteSwatches);

        tvTitle.setText("✦ " + titleText);
        tvSub.setText(subtitleText);
        compareView.setReferenceLabel(referenceLabel);
        if (boundScene != null) {
            host.bindSceneSource(content.findViewById(R.id.tvCompareSource), boundScene);
        }

        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(activity, colorTheme);
        seekBar.setProgressTintList(ColorStateList.valueOf(palette.primary));
        if (btnExport != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnExport, palette);
        }
        if (btnGhostCamera != null) {
            if (enableGhostCameraAndReloader && host.getGhostCameraLauncher() != null) {
                btnGhostCamera.setVisibility(View.VISIBLE);
                btnGhostCamera.setStrokeColor(ColorStateList.valueOf(
                        ColorUtils.setAlphaComponent(palette.primary, 140)));
            } else {
                btnGhostCamera.setVisibility(View.GONE);
            }
        }
        if (btnResetAlign != null) {
            btnResetAlign.setStrokeColor(ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(palette.secondaryAccent, 180)));
            btnResetAlign.setVisibility(View.GONE);
        }

        Runnable syncModeButtons = () -> {
            int mode = compareView.getCompareMode();
            boolean isCurtain = mode == SceneCompareView.MODE_CURTAIN;
            boolean isDiagonal = mode == SceneCompareView.MODE_DIAGONAL;
            boolean isOverlay = mode == SceneCompareView.MODE_OVERLAY;
            btnCurtain.setBackgroundTintList(ColorStateList.valueOf(isCurtain ? palette.primaryButtonBg : Color.parseColor("#26FFFFFF")));
            btnCurtain.setTextColor(isCurtain ? palette.primaryButtonFg : Color.parseColor("#CBD5F5"));
            if (btnDiagonal != null) {
                btnDiagonal.setBackgroundTintList(ColorStateList.valueOf(isDiagonal ? palette.primaryButtonBg : Color.parseColor("#26FFFFFF")));
                btnDiagonal.setTextColor(isDiagonal ? palette.primaryButtonFg : Color.parseColor("#CBD5F5"));
            }
            btnOverlay.setBackgroundTintList(ColorStateList.valueOf(isOverlay ? palette.primaryButtonBg : Color.parseColor("#26FFFFFF")));
            btnOverlay.setTextColor(isOverlay ? palette.primaryButtonFg : Color.parseColor("#CBD5F5"));
            tvSliderLabel.setText(isDiagonal ? "斜切位置" : (isCurtain ? "拉帘位置" : "参考图透明度"));
            int pct = Math.round(compareView.getActiveProgress() * 100f);
            seekBar.setProgress(pct);
            tvPercent.setText(pct + "%");
        };
        syncModeButtons.run();

        btnCurtain.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            compareView.setCompareMode(SceneCompareView.MODE_CURTAIN);
            syncModeButtons.run();
        });
        if (btnDiagonal != null) {
            btnDiagonal.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                compareView.setCompareMode(SceneCompareView.MODE_DIAGONAL);
                syncModeButtons.run();
            });
        }
        btnOverlay.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            compareView.setCompareMode(SceneCompareView.MODE_OVERLAY);
            syncModeButtons.run();
        });
        compareView.setOnProgressChangeListener(fraction -> {
            int pct = Math.max(0, Math.min(100, Math.round(fraction * 100f)));
            seekBar.setProgress(pct);
            tvPercent.setText(pct + "%");
        });
        if (btnResetAlign != null) {
            btnResetAlign.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                compareView.resetAlignment();
            });
            UiMotionHelper.attachSpringPress(btnResetAlign);
        }
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float fraction = progress / 100f;
                if (compareView.getCompareMode() == SceneCompareView.MODE_CURTAIN
                        || compareView.getCompareMode() == SceneCompareView.MODE_DIAGONAL) {
                    compareView.setSplitFraction(fraction);
                } else {
                    compareView.setOverlayAlpha(fraction);
                }
                tvPercent.setText(progress + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());
        UiMotionHelper.attachSpringPress(btnClose);
        UiMotionHelper.attachSpringPress(btnCurtain);
        if (btnDiagonal != null) {
            UiMotionHelper.attachSpringPress(btnDiagonal);
        }
        UiMotionHelper.attachSpringPress(btnOverlay);
        if (btnExport != null) {
            UiMotionHelper.attachSpringPress(btnExport);
        }
        if (btnGhostCamera != null) {
            UiMotionHelper.attachSpringPress(btnGhostCamera);
        }
        dialog.show();

        Bitmap[] frames = new Bitmap[2];
        Object[] activePhotoHolder = {realPhotoSource};
        boolean[] finished = {false, realPhotoSource == null};
        boolean[] introDemoPlayed = {false};
        SceneCompositionAnalyzer.SyncAnalysis[] latestSyncHolder = {null};
        int[][] latestPaletteHolder = {null};
        AtomicInteger analysisGeneration = new AtomicInteger(0);
        Runnable[] pendingReanalyzeHolder = {null};
        @SuppressWarnings("unchecked")
        CustomTarget<Bitmap>[] photoTargetHolder = new CustomTarget[1];

        Runnable triggerCompositionAnalysis = () -> {
            Bitmap refBmp = frames[0];
            Bitmap realBmp = frames[1];
            if (refBmp == null || realBmp == null || refBmp.isRecycled() || realBmp.isRecycled()) {
                if (layoutInsightStrip != null) {
                    layoutInsightStrip.setVisibility(View.GONE);
                }
                return;
            }
            final int gen = analysisGeneration.incrementAndGet();
            final float snapScale = compareView.getRealScale();
            final float snapOx = compareView.getRealOffsetXFraction();
            final float snapOy = compareView.getRealOffsetYFraction();
            final Bitmap refCopy = refBmp.copy(Bitmap.Config.ARGB_8888, false);
            final Bitmap realCopy = realBmp.copy(Bitmap.Config.ARGB_8888, false);
            if (refCopy == null || realCopy == null) {
                if (refCopy != null) refCopy.recycle();
                if (realCopy != null) realCopy.recycle();
                return;
            }
            final boolean needPalette = latestPaletteHolder[0] == null;
            backgroundExecutor.execute(() -> {
                try {
                    SceneCompositionAnalyzer.SyncAnalysis analysis = SceneCompositionAnalyzer.analyzeBitmaps(
                            refCopy, realCopy, snapScale, snapOx, snapOy);
                    int[] extractedPalette = needPalette
                            ? SceneCompositionAnalyzer.extractCinemaPalette(refCopy, realCopy)
                            : latestPaletteHolder[0];
                    host.runSafelyOnUiThread(() -> {
                        if (!dialog.isShowing() || gen != analysisGeneration.get()) {
                            return;
                        }
                        latestSyncHolder[0] = analysis;
                        latestPaletteHolder[0] = extractedPalette;
                        bindCompareInsightStrip(
                                activity,
                                layoutInsightStrip,
                                tvSyncBadge,
                                tvSyncTip,
                                layoutPaletteSwatches,
                                analysis,
                                extractedPalette,
                                palette
                        );
                    });
                } finally {
                    refCopy.recycle();
                    realCopy.recycle();
                }
            });
        };

        compareView.setOnAlignmentChangedListener((hasCustom, scale, ox, oy) -> {
            if (btnResetAlign != null) {
                btnResetAlign.setVisibility(hasCustom ? View.VISIBLE : View.GONE);
            }
            if (pendingReanalyzeHolder[0] != null) {
                compareView.removeCallbacks(pendingReanalyzeHolder[0]);
            }
            pendingReanalyzeHolder[0] = triggerCompositionAnalysis;
            compareView.postDelayed(triggerCompositionAnalysis, 220L);
        });

        Runnable refreshFrames = () -> {
            compareView.setBitmaps(frames[0], frames[1]);
            boolean ready = frames[0] != null && frames[1] != null;
            btnCurtain.setEnabled(ready);
            btnOverlay.setEnabled(ready);
            seekBar.setEnabled(ready);
            if (btnExport != null) {
                btnExport.setEnabled(ready);
            }
            if (btnGhostCamera != null && btnGhostCamera.getVisibility() == View.VISIBLE) {
                btnGhostCamera.setEnabled(frames[0] != null);
            }
            status.setVisibility(ready ? View.GONE : View.VISIBLE);
            if (ready) {
                if (!introDemoPlayed[0]) {
                    introDemoPlayed[0] = true;
                    compareView.post(compareView::playIntroCurtainDemo);
                }
                triggerCompositionAnalysis.run();
            } else {
                if (layoutInsightStrip != null) {
                    layoutInsightStrip.setVisibility(View.GONE);
                }
            }
            if (!ready) {
                if (!finished[0] || !finished[1]) {
                    status.setText(R.string.scene_compare_loading);
                } else if (activePhotoHolder[0] == null && frames[0] != null) {
                    status.setText(R.string.scene_compare_photo_missing);
                } else {
                    status.setText(R.string.scene_compare_failed);
                }
            }
        };

        if (btnExport != null) {
            btnExport.setOnClickListener(v -> {
                if (frames[0] == null || frames[1] == null) {
                    return;
                }
                UiMotionHelper.tick(v);
                showSceneCompareExportSheet(
                        frames[0],
                        frames[1],
                        compareView,
                        titleText,
                        subtitleText,
                        sourceAttribution,
                        latestSyncHolder[0],
                        latestPaletteHolder[0]
                );
            });
        }

        if (btnGhostCamera != null && enableGhostCameraAndReloader && boundScene != null) {
            btnGhostCamera.setOnClickListener(v -> {
                if (frames[0] == null) {
                    host.showToast("参考分镜尚未加载完成");
                    return;
                }
                UiMotionHelper.tick(v);
                launchGhostOverlayCamera(frames[0], boundScene.imageUrl, titleText, subtitleText);
            });
        }

        refreshFrames.run();
        CustomTarget<Bitmap> sceneTarget = loadCompareImage(activity, referenceSource, bitmap -> {
            frames[0] = bitmap;
            finished[0] = true;
            refreshFrames.run();
        });
        if (realPhotoSource != null) {
            photoTargetHolder[0] = loadCompareImage(activity, realPhotoSource, bitmap -> {
                frames[1] = bitmap;
                finished[1] = true;
                refreshFrames.run();
            });
        }

        if (enableGhostCameraAndReloader) {
            host.setActiveComparePhotoReloader(newPhotoUri -> {
                if (!dialog.isShowing() || newPhotoUri == null) {
                    return;
                }
                if (photoTargetHolder[0] != null) {
                    Glide.with(activity.getApplicationContext()).clear(photoTargetHolder[0]);
                    photoTargetHolder[0] = null;
                }
                activePhotoHolder[0] = newPhotoUri;
                frames[1] = null;
                finished[1] = false;
                latestSyncHolder[0] = null;
                latestPaletteHolder[0] = null;
                compareView.resetAlignment();
                refreshFrames.run();
                photoTargetHolder[0] = loadCompareImage(activity, newPhotoUri, bitmap -> {
                    frames[1] = bitmap;
                    finished[1] = true;
                    refreshFrames.run();
                });
            });
        }

        dialog.setOnDismissListener(closed -> {
            analysisGeneration.incrementAndGet();
            if (pendingReanalyzeHolder[0] != null) {
                compareView.removeCallbacks(pendingReanalyzeHolder[0]);
                pendingReanalyzeHolder[0] = null;
            }
            if (enableGhostCameraAndReloader) {
                host.setActiveComparePhotoReloader(null);
            }
            Glide.with(activity.getApplicationContext()).clear(sceneTarget);
            if (photoTargetHolder[0] != null) {
                Glide.with(activity.getApplicationContext()).clear(photoTargetHolder[0]);
                photoTargetHolder[0] = null;
            }
        });
    }

    void launchGhostOverlayCamera(
            @NonNull Bitmap referenceBitmap,
            @Nullable String referenceUrl,
            @NonNull String spotTitle,
            @NonNull String spotSubtitle
    ) {
        ActivityResultLauncher<Intent> ghostCameraLauncher = host.getGhostCameraLauncher();
        if (ghostCameraLauncher == null) {
            host.showToast("当前相机入口尚未就绪");
            return;
        }
        AppCompatActivity activity = host.getActivity();
        final Bitmap refCopy = referenceBitmap.isRecycled()
                ? null
                : referenceBitmap.copy(Bitmap.Config.ARGB_8888, false);
        host.getBackgroundExecutor().execute(() -> {
            String cachedPath = null;
            if (refCopy != null) {
                try {
                    cachedPath = MainMediaBitmapHelper.saveBitmapToCachePng(
                            activity,
                            refCopy,
                            GHOST_OVERLAY_REF_FILE
                    );
                } finally {
                    refCopy.recycle();
                }
            }
            final String finalCachedPath = cachedPath;
            host.runSafelyOnUiThread(() -> {
                Intent intent = new Intent(activity, GhostOverlayCameraActivity.class);
                if (finalCachedPath != null) {
                    intent.putExtra(GhostOverlayCameraActivity.EXTRA_REFERENCE_PATH, finalCachedPath);
                }
                if (referenceUrl != null) {
                    intent.putExtra(GhostOverlayCameraActivity.EXTRA_REFERENCE_URL, referenceUrl);
                }
                intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, spotTitle);
                intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, spotSubtitle);
                ghostCameraLauncher.launch(intent);
            });
        });
    }

    void showSceneCompareExportSheet(
            @NonNull Bitmap animeBitmap,
            @NonNull Bitmap realBitmap,
            @NonNull SceneCompareView compareView,
            @NonNull String animeTitle,
            @NonNull String spotSubtitle,
            @Nullable String sourceAttribution
    ) {
        showSceneCompareExportSheet(
                animeBitmap,
                realBitmap,
                compareView,
                animeTitle,
                spotSubtitle,
                sourceAttribution,
                null,
                null
        );
    }

    void showSceneCompareExportSheet(
            @NonNull Bitmap animeBitmap,
            @NonNull Bitmap realBitmap,
            @NonNull SceneCompareView compareView,
            @NonNull String animeTitle,
            @NonNull String spotSubtitle,
            @Nullable String sourceAttribution,
            @Nullable SceneCompositionAnalyzer.SyncAnalysis syncAnalysis,
            @Nullable int[] paletteColors
    ) {
        AppCompatActivity activity = host.getActivity();
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(activity, host.getColorTheme());
        BottomSheetDialog sheet = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 14), dp(activity, 20), dp(activity, 26));
        AppThemeStyler.applyToBottomSheet(activity, root);

        View handle = new View(activity);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(activity, 14);
        root.addView(handle, handleLp);

        TextView tvSheetTitle = new TextView(activity);
        tvSheetTitle.setText("导出巡礼对照成片");
        tvSheetTitle.setTextColor(palette.textPrimary);
        tvSheetTitle.setTextSize(18f);
        tvSheetTitle.setTypeface(tvSheetTitle.getTypeface(), Typeface.BOLD);
        root.addView(tvSheetTitle);

        TextView tvSheetSub = new TextView(activity);
        tvSheetSub.setText("支持 1440px 高清对照图与 4 秒拉帘穿梭短视频，保留你的对齐比例");
        tvSheetSub.setTextColor(palette.textSecondary);
        tvSheetSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 4);
        subLp.bottomMargin = dp(activity, 12);
        root.addView(tvSheetSub, subLp);

        if (syncAnalysis != null || (paletteColors != null && paletteColors.length > 0)) {
            LinearLayout insightCard = new LinearLayout(activity);
            insightCard.setOrientation(LinearLayout.HORIZONTAL);
            insightCard.setGravity(Gravity.CENTER_VERTICAL);
            insightCard.setPadding(dp(activity, 12), dp(activity, 9), dp(activity, 12), dp(activity, 9));
            GradientDrawable insightBg = new GradientDrawable();
            insightBg.setCornerRadius(dp(activity, 14));
            insightBg.setColor(palette.surfaceElevated);
            insightBg.setStroke(dp(activity, 1), palette.stroke);
            insightCard.setBackground(insightBg);
            LinearLayout.LayoutParams insightLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            insightLp.bottomMargin = dp(activity, 14);

            if (syncAnalysis != null) {
                TextView tvSync = new TextView(activity);
                tvSync.setText(syncAnalysis.formatBadgeText());
                tvSync.setTextSize(12f);
                tvSync.setTypeface(tvSync.getTypeface(), Typeface.BOLD);
                boolean highMatch = syncAnalysis.scorePercent >= 72;
                tvSync.setTextColor(highMatch
                        ? (palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58"))
                        : palette.primary);
                LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                insightCard.addView(tvSync, syncLp);
            }
            if (paletteColors != null && paletteColors.length > 0) {
                LinearLayout swatchRow = new LinearLayout(activity);
                swatchRow.setOrientation(LinearLayout.HORIZONTAL);
                swatchRow.setGravity(Gravity.CENTER_VERTICAL);
                populatePaletteSwatches(activity, swatchRow, paletteColors, palette.stroke, 18, 14);
                insightCard.addView(swatchRow);
            }
            root.addView(insightCard, insightLp);
        }

        int initialLayout = compareView.getCompareMode() == SceneCompareView.MODE_DIAGONAL
                ? SceneCompareExportHelper.LAYOUT_DIAGONAL
                : SceneCompareExportHelper.LAYOUT_CURTAIN;
        final int[] selectedLayout = {initialLayout};
        String[] layoutNames = {"拉帘同框", "时空斜切", "35mm 胶片", "上下双联", "左右双联"};
        int[] layoutValues = {
                SceneCompareExportHelper.LAYOUT_CURTAIN,
                SceneCompareExportHelper.LAYOUT_DIAGONAL,
                SceneCompareExportHelper.LAYOUT_FILMSTRIP,
                SceneCompareExportHelper.LAYOUT_STACKED,
                SceneCompareExportHelper.LAYOUT_SIDE_BY_SIDE
        };

        LinearLayout layoutRow1 = new LinearLayout(activity);
        layoutRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout layoutRow2 = new LinearLayout(activity);
        layoutRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.topMargin = dp(activity, 8);
        layoutRow2.setLayoutParams(row2Lp);

        MaterialButton[] layoutButtons = new MaterialButton[layoutNames.length];
        Runnable syncLayoutChoices = () -> {
            for (int i = 0; i < layoutButtons.length; i++) {
                boolean active = selectedLayout[0] == layoutValues[i];
                MaterialButton btn = layoutButtons[i];
                btn.setBackgroundTintList(ColorStateList.valueOf(
                        active ? palette.primaryButtonBg : palette.surfaceElevated));
                btn.setTextColor(active ? palette.primaryButtonFg : palette.textPrimary);
                btn.setStrokeColor(ColorStateList.valueOf(active ? palette.primary : palette.stroke));
                btn.setStrokeWidth(dp(activity, 1));
            }
        };

        for (int i = 0; i < layoutNames.length; i++) {
            final int modeVal = layoutValues[i];
            MaterialButton btn = new MaterialButton(activity);
            btn.setText(layoutNames[i]);
            btn.setAllCaps(false);
            btn.setSingleLine(true);
            btn.setTextSize(12.5f);
            btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
            btn.setCornerRadius(dp(activity, 14));
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            btn.setMinimumHeight(dp(activity, 38));
            btn.setMinHeight(dp(activity, 38));
            btn.setPadding(dp(activity, 8), dp(activity, 4), dp(activity, 8), dp(activity, 4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(activity, 38), 1f);
            boolean firstInRow = (i == 0 || i == 3);
            if (!firstInRow) {
                lp.setMarginStart(dp(activity, 8));
            }
            btn.setLayoutParams(lp);
            UiMotionHelper.attachSpringPress(btn);
            btn.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                selectedLayout[0] = modeVal;
                syncLayoutChoices.run();
            });
            layoutButtons[i] = btn;
            if (i < 3) {
                layoutRow1.addView(btn);
            } else {
                layoutRow2.addView(btn);
            }
        }
        syncLayoutChoices.run();
        root.addView(layoutRow1);
        root.addView(layoutRow2);

        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionRowLp.topMargin = dp(activity, 14);

        MaterialButton btnSaveGallery = new MaterialButton(activity);
        btnSaveGallery.setText("保存图片");
        btnSaveGallery.setAllCaps(false);
        btnSaveGallery.setTextSize(13.5f);
        btnSaveGallery.setTypeface(btnSaveGallery.getTypeface(), Typeface.BOLD);
        btnSaveGallery.setCornerRadius(dp(activity, 16));
        btnSaveGallery.setInsetTop(0);
        btnSaveGallery.setInsetBottom(0);
        btnSaveGallery.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnSaveGallery.setTextColor(palette.primary);
        btnSaveGallery.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnSaveGallery.setStrokeWidth(dp(activity, 1));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
        saveLp.setMarginEnd(dp(activity, 8));
        btnSaveGallery.setLayoutParams(saveLp);

        MaterialButton btnShareImage = new MaterialButton(activity);
        btnShareImage.setText("分享对照图");
        btnShareImage.setAllCaps(false);
        btnShareImage.setTextSize(13.5f);
        btnShareImage.setTypeface(btnShareImage.getTypeface(), Typeface.BOLD);
        btnShareImage.setCornerRadius(dp(activity, 16));
        btnShareImage.setInsetTop(0);
        btnShareImage.setInsetBottom(0);
        btnShareImage.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnShareImage.setTextColor(palette.textPrimary);
        btnShareImage.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnShareImage.setStrokeWidth(dp(activity, 1));
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
        shareLp.setMarginStart(dp(activity, 8));
        btnShareImage.setLayoutParams(shareLp);

        UiMotionHelper.attachSpringPress(btnSaveGallery);
        UiMotionHelper.attachSpringPress(btnShareImage);
        actionRow.addView(btnSaveGallery);
        actionRow.addView(btnShareImage);
        root.addView(actionRow, actionRowLp);

        // Stage 5A: Animated Curtain Reveal MP4 Card
        LinearLayout videoCard = new LinearLayout(activity);
        videoCard.setOrientation(LinearLayout.VERTICAL);
        videoCard.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 14));
        GradientDrawable videoCardBg = new GradientDrawable();
        videoCardBg.setCornerRadius(dp(activity, 18));
        videoCardBg.setColor(palette.surfaceElevated);
        videoCardBg.setStroke(dp(activity, 1), ColorUtils.setAlphaComponent(palette.primary, 100));
        videoCard.setBackground(videoCardBg);
        LinearLayout.LayoutParams videoCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        videoCardLp.topMargin = dp(activity, 16);

        TextView tvVideoTitle = new TextView(activity);
        tvVideoTitle.setText("✦ 拉帘穿梭短视频（MP4 · 1080p）");
        tvVideoTitle.setTextColor(palette.textPrimary);
        tvVideoTitle.setTextSize(14f);
        tvVideoTitle.setTypeface(tvVideoTitle.getTypeface(), Typeface.BOLD);
        videoCard.addView(tvVideoTitle);

        TextView tvVideoSub = new TextView(activity);
        tvVideoSub.setText("4 秒丝滑拉帘动画 + 电影帧色卡 + 「巡礼済」朱印，直存相册 Movies/巡礼相机");
        tvVideoSub.setTextColor(palette.textSecondary);
        tvVideoSub.setTextSize(11.5f);
        LinearLayout.LayoutParams vSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vSubLp.topMargin = dp(activity, 3);
        vSubLp.bottomMargin = dp(activity, 10);
        videoCard.addView(tvVideoSub, vSubLp);

        ProgressBar pbVideoExport = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        pbVideoExport.setMax(100);
        pbVideoExport.setProgress(0);
        pbVideoExport.setProgressTintList(ColorStateList.valueOf(palette.primary));
        pbVideoExport.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 6));
        pbLp.bottomMargin = dp(activity, 6);
        videoCard.addView(pbVideoExport, pbLp);

        TextView tvVideoProgress = new TextView(activity);
        tvVideoProgress.setTextColor(palette.primary);
        tvVideoProgress.setTextSize(11.5f);
        tvVideoProgress.setTypeface(tvVideoProgress.getTypeface(), Typeface.BOLD);
        tvVideoProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams vpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vpLp.bottomMargin = dp(activity, 8);
        videoCard.addView(tvVideoProgress, vpLp);

        LinearLayout videoBtnRow = new LinearLayout(activity);
        videoBtnRow.setOrientation(LinearLayout.HORIZONTAL);

        MaterialButton btnSaveVideo = new MaterialButton(activity);
        btnSaveVideo.setText("保存拉帘视频");
        btnSaveVideo.setAllCaps(false);
        btnSaveVideo.setTextSize(13f);
        btnSaveVideo.setTypeface(btnSaveVideo.getTypeface(), Typeface.BOLD);
        btnSaveVideo.setCornerRadius(dp(activity, 16));
        btnSaveVideo.setInsetTop(0);
        btnSaveVideo.setInsetBottom(0);
        btnSaveVideo.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnSaveVideo.setTextColor(palette.primary);
        btnSaveVideo.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnSaveVideo.setStrokeWidth(dp(activity, 1));
        LinearLayout.LayoutParams saveVidLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 1f);
        saveVidLp.setMarginEnd(dp(activity, 8));
        btnSaveVideo.setLayoutParams(saveVidLp);

        MaterialButton btnShareVideo = new MaterialButton(activity);
        btnShareVideo.setText("导出并分享 MP4");
        btnShareVideo.setAllCaps(false);
        btnShareVideo.setTextSize(13f);
        btnShareVideo.setTypeface(btnShareVideo.getTypeface(), Typeface.BOLD);
        btnShareVideo.setCornerRadius(dp(activity, 16));
        btnShareVideo.setInsetTop(0);
        btnShareVideo.setInsetBottom(0);
        AppThemeStyler.stylePrimaryFilledButton(btnShareVideo, palette);
        LinearLayout.LayoutParams shareVidLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 1f);
        shareVidLp.setMarginStart(dp(activity, 8));
        btnShareVideo.setLayoutParams(shareVidLp);

        UiMotionHelper.attachSpringPress(btnSaveVideo);
        UiMotionHelper.attachSpringPress(btnShareVideo);
        videoBtnRow.addView(btnSaveVideo);
        videoBtnRow.addView(btnShareVideo);
        videoCard.addView(videoBtnRow);
        root.addView(videoCard, videoCardLp);

        final int syncScoreVal = syncAnalysis != null ? syncAnalysis.scorePercent : 0;
        final String syncGradeVal = syncAnalysis != null ? syncAnalysis.gradeLabel : null;
        final boolean[] videoBusy = {false};

        Consumer<Boolean> runExport = saveToGalleryOnly -> {
            if (videoBusy[0]) {
                return;
            }
            if (animeBitmap.isRecycled() || realBitmap.isRecycled()) {
                host.showToast("对照图片正在刷新，请稍后重试");
                return;
            }
            Bitmap animeCopy = animeBitmap.copy(Bitmap.Config.ARGB_8888, false);
            Bitmap realCopy = realBitmap.copy(Bitmap.Config.ARGB_8888, false);
            if (animeCopy == null || realCopy == null) {
                if (animeCopy != null) animeCopy.recycle();
                if (realCopy != null) realCopy.recycle();
                host.showToast("导出失败，请稍后重试");
                return;
            }
            SceneCompareExportHelper.ExportRequest request = new SceneCompareExportHelper.ExportRequest(
                    animeCopy,
                    realCopy,
                    selectedLayout[0],
                    compareView.getCompareMode(),
                    compareView.getSplitFraction(),
                    compareView.getOverlayAlpha(),
                    compareView.getRealScale(),
                    compareView.getRealOffsetXFraction(),
                    compareView.getRealOffsetYFraction(),
                    animeTitle,
                    spotSubtitle,
                    sourceAttribution,
                    System.currentTimeMillis(),
                    syncScoreVal,
                    syncGradeVal,
                    paletteColors
            );
            sheet.dismiss();
            host.showToast(saveToGalleryOnly ? "正在保存高清对照图到相册…" : "正在绘制 1440px 高清对照图…");
            host.getBackgroundExecutor().execute(() -> {
                Bitmap rendered = null;
                try {
                    rendered = SceneCompareExportHelper.renderSouvenirBitmap(activity, request);
                    if (saveToGalleryOnly) {
                        SceneCompareExportHelper.saveBitmapToGallery(activity, rendered, animeTitle);
                        host.runSafelyOnUiThread(() -> host.showToast("已保存到系统相册「巡礼相机」"));
                    } else {
                        File outFile = SceneCompareExportHelper.saveBitmapToShareCache(activity, rendered);
                        Intent shareIntent = SceneCompareExportHelper.createShareIntent(
                                activity, outFile, animeTitle);
                        host.runSafelyOnUiThread(() -> activity.startActivity(shareIntent));
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Scene comparison export failed", e);
                    host.runSafelyOnUiThread(() -> host.showToast(
                            saveToGalleryOnly ? "保存到相册失败，请稍后重试" : "对照图生成失败，请稍后重试"
                    ));
                } finally {
                    if (rendered != null) {
                        rendered.recycle();
                    }
                    animeCopy.recycle();
                    realCopy.recycle();
                }
            });
        };

        Consumer<Boolean> runVideoExport = saveOnly -> {
            if (videoBusy[0]) {
                return;
            }
            if (animeBitmap.isRecycled() || realBitmap.isRecycled()) {
                host.showToast("对照图片正在刷新，请稍后重试");
                return;
            }
            Bitmap animeCopy = animeBitmap.copy(Bitmap.Config.ARGB_8888, false);
            Bitmap realCopy = realBitmap.copy(Bitmap.Config.ARGB_8888, false);
            if (animeCopy == null || realCopy == null) {
                if (animeCopy != null) animeCopy.recycle();
                if (realCopy != null) realCopy.recycle();
                host.showToast("视频渲染初始化失败，请稍后重试");
                return;
            }
            videoBusy[0] = true;
            btnSaveGallery.setEnabled(false);
            btnShareImage.setEnabled(false);
            btnSaveVideo.setEnabled(false);
            btnShareVideo.setEnabled(false);
            pbVideoExport.setVisibility(View.VISIBLE);
            pbVideoExport.setProgress(4);
            tvVideoProgress.setVisibility(View.VISIBLE);
            tvVideoProgress.setText("正在渲染拉帘穿梭视频 0%…");

            SceneCurtainVideoExporter.VideoExportRequest videoRequest =
                    new SceneCurtainVideoExporter.VideoExportRequest(
                            animeCopy,
                            realCopy,
                            compareView.getRealScale(),
                            compareView.getRealOffsetXFraction(),
                            compareView.getRealOffsetYFraction(),
                            animeTitle,
                            spotSubtitle,
                            sourceAttribution,
                            syncScoreVal,
                            syncGradeVal,
                            paletteColors,
                            System.currentTimeMillis()
                    );

            host.getBackgroundExecutor().execute(() -> {
                try {
                    File mp4File = SceneCurtainVideoExporter.exportCurtainMp4(
                            activity,
                            videoRequest,
                            (percent, stageLabel) -> host.runSafelyOnUiThread(() -> {
                                if (!sheet.isShowing()) return;
                                pbVideoExport.setProgress(percent);
                                tvVideoProgress.setText("正在渲染「" + stageLabel + "」" + percent + "%…");
                            })
                    );
                    if (saveOnly) {
                        SceneCurtainVideoExporter.saveVideoToGallery(activity, mp4File, animeTitle);
                        host.runSafelyOnUiThread(() -> {
                            videoBusy[0] = false;
                            if (sheet.isShowing()) {
                                sheet.dismiss();
                            }
                            UiMotionHelper.confirm(compareView);
                            host.showToast("拉帘视频已保存到系统相册「Movies/巡礼相机」");
                        });
                    } else {
                        Intent shareIntent = SceneCurtainVideoExporter.createShareVideoIntent(
                                activity, mp4File, animeTitle);
                        host.runSafelyOnUiThread(() -> {
                            videoBusy[0] = false;
                            if (sheet.isShowing()) {
                                sheet.dismiss();
                            }
                            UiMotionHelper.confirm(compareView);
                            activity.startActivity(shareIntent);
                        });
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Curtain reveal MP4 export failed", e);
                    host.runSafelyOnUiThread(() -> {
                        videoBusy[0] = false;
                        if (sheet.isShowing()) {
                            btnSaveGallery.setEnabled(true);
                            btnShareImage.setEnabled(true);
                            btnSaveVideo.setEnabled(true);
                            btnShareVideo.setEnabled(true);
                            pbVideoExport.setVisibility(View.GONE);
                            tvVideoProgress.setVisibility(View.GONE);
                        }
                        host.showToast("拉帘视频导出失败，请稍后重试");
                    });
                } finally {
                    animeCopy.recycle();
                    realCopy.recycle();
                }
            });
        };

        btnSaveGallery.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runExport.accept(true);
        });
        btnShareImage.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runExport.accept(false);
        });
        btnSaveVideo.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runVideoExport.accept(true);
        });
        btnShareVideo.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runVideoExport.accept(false);
        });

        AppThemeStyler.presentBottomSheet(sheet, root);
    }

    private static void bindCompareInsightStrip(
            @NonNull Context context,
            @Nullable View container,
            @Nullable TextView tvSyncBadge,
            @Nullable TextView tvSyncTip,
            @Nullable LinearLayout layoutPaletteSwatches,
            @NonNull SceneCompositionAnalyzer.SyncAnalysis analysis,
            @Nullable int[] paletteColors,
            @NonNull AppThemeStyler.Palette themePalette
    ) {
        if (container == null) {
            return;
        }
        if (tvSyncBadge != null) {
            tvSyncBadge.setText(analysis.formatBadgeText());
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(context, 999));
            int bgColor;
            int fgColor;
            int strokeColor;
            if (analysis.tier == SceneCompositionAnalyzer.SyncTier.S) {
                bgColor = Color.parseColor("#3310B981");
                fgColor = Color.parseColor("#6EE7B7");
                strokeColor = Color.parseColor("#6634D399");
            } else if (analysis.tier == SceneCompositionAnalyzer.SyncTier.A) {
                bgColor = ColorUtils.setAlphaComponent(themePalette.primary, 52);
                fgColor = Color.parseColor("#C7D2FE");
                strokeColor = ColorUtils.setAlphaComponent(themePalette.primary, 130);
            } else if (analysis.tier == SceneCompositionAnalyzer.SyncTier.B) {
                bgColor = Color.parseColor("#33F59E0B");
                fgColor = Color.parseColor("#FDE68A");
                strokeColor = Color.parseColor("#66F59E0B");
            } else {
                bgColor = Color.parseColor("#26FFFFFF");
                fgColor = Color.parseColor("#CBD5E1");
                strokeColor = Color.parseColor("#4D94A3B8");
            }
            badgeBg.setColor(bgColor);
            badgeBg.setStroke(dp(context, 1), strokeColor);
            tvSyncBadge.setBackground(badgeBg);
            tvSyncBadge.setTextColor(fgColor);
        }
        if (tvSyncTip != null) {
            tvSyncTip.setText(analysis.alignmentTip);
            tvSyncTip.setVisibility(analysis.alignmentTip.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (layoutPaletteSwatches != null && paletteColors != null && paletteColors.length > 0) {
            populatePaletteSwatches(
                    context,
                    layoutPaletteSwatches,
                    paletteColors,
                    Color.parseColor("#55FFFFFF"),
                    18,
                    14
            );
        }
        if (container.getVisibility() != View.VISIBLE) {
            container.setAlpha(0f);
            container.setVisibility(View.VISIBLE);
            container.animate().alpha(1f).setDuration(200L).start();
        }
    }

    private static void populatePaletteSwatches(
            @NonNull Context context,
            @NonNull LinearLayout container,
            @NonNull int[] colors,
            int strokeColor,
            int widthDp,
            int heightDp
    ) {
        container.removeAllViews();
        int count = Math.min(5, colors.length);
        for (int i = 0; i < count; i++) {
            View chip = new View(context);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(context, 5));
            bg.setColor(colors[i] | 0xFF000000);
            bg.setStroke(Math.max(1, dp(context, 1)), strokeColor);
            chip.setBackground(bg);
            chip.setContentDescription(SceneCompositionAnalyzer.toHexColor(colors[i]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    dp(context, widthDp), dp(context, heightDp));
            if (i > 0) {
                lp.setMarginStart(dp(context, 5));
            }
            container.addView(chip, lp);
        }
    }

    /**
     * Interactive two-photo picker sheet so users can launch the fullscreen comparison studio
     * and 4-second curtain MP4 exporter at any time, even without an online Anitabi match.
     */
    static final class CustomComparePickerSession {
        @Nullable Uri refUri;
        @Nullable Uri realUri;
        @Nullable ImageView ivRefPreview;
        @Nullable ImageView ivRealPreview;
        @Nullable TextView tvRefHint;
        @Nullable TextView tvRealHint;
        @Nullable MaterialButton btnLaunch;
        boolean pickingRef;

        void syncUi(@NonNull AppCompatActivity activity) {
            if (ivRefPreview != null && refUri != null) {
                Glide.with(activity).load(refUri).centerCrop().into(ivRefPreview);
                if (tvRefHint != null) {
                    tvRefHint.setText("✓ 已选参考原片（点击更换）");
                }
            }
            if (ivRealPreview != null && realUri != null) {
                Glide.with(activity).load(realUri).centerCrop().into(ivRealPreview);
                if (tvRealHint != null) {
                    tvRealHint.setText("✓ 已选实拍照片（点击更换）");
                }
            }
            if (btnLaunch != null) {
                boolean ready = refUri != null && realUri != null;
                btnLaunch.setEnabled(ready);
                btnLaunch.setAlpha(ready ? 1f : 0.5f);
            }
        }
    }

    @NonNull
    static CustomComparePickerSession showCustomComparePickerSheet(
            @NonNull AppCompatActivity activity,
            @NonNull String colorTheme,
            @NonNull ExecutorService backgroundExecutor,
            @Nullable Uri prefilledRealUri,
            @NonNull String defaultTitle,
            @NonNull String defaultSubtitle,
            @NonNull Runnable pickImageAction,
            @NonNull Consumer<String> toastCallback
    ) {
        CustomComparePickerSession session = new CustomComparePickerSession();
        session.realUri = prefilledRealUri;
        if (activity.isFinishing() || activity.isDestroyed()) {
            return session;
        }

        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(activity, colorTheme);
        BottomSheetDialog sheet = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 14), dp(activity, 20), dp(activity, 26));
        AppThemeStyler.applyToBottomSheet(activity, root);

        View handle = new View(activity);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(activity, 14);
        root.addView(handle, handleLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("✦ 同框对照台 · 拉帘成片工坊");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(tvTitle.getTypeface(), Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText("任选「参考原片」与「实拍照片」，即可实时查看机位同步率、提取 5 色电影色卡并导出拉帘短视频");
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 4);
        subLp.bottomMargin = dp(activity, 16);
        root.addView(tvSub, subLp);

        LinearLayout slotsRow = new LinearLayout(activity);
        slotsRow.setOrientation(LinearLayout.HORIZONTAL);
        slotsRow.setBaselineAligned(false);

        // Slot 1: Reference Frame
        LinearLayout refSlot = buildPickerSlot(
                activity,
                palette,
                "1. 动画原片 / 参考图",
                "点击从相册选择参考图",
                img -> session.ivRefPreview = img,
                hint -> session.tvRefHint = hint
        );
        LinearLayout.LayoutParams refSlotLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        refSlotLp.setMarginEnd(dp(activity, 8));
        refSlot.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            session.pickingRef = true;
            pickImageAction.run();
        });
        UiMotionHelper.attachSpringPress(refSlot);
        slotsRow.addView(refSlot, refSlotLp);

        // Slot 2: Real Shot
        LinearLayout realSlot = buildPickerSlot(
                activity,
                palette,
                "2. 实拍巡礼照片",
                prefilledRealUri != null ? "✓ 已载入当前照片（点击更换）" : "点击从相册选择实拍图",
                img -> session.ivRealPreview = img,
                hint -> session.tvRealHint = hint
        );
        LinearLayout.LayoutParams realSlotLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        realSlotLp.setMarginStart(dp(activity, 8));
        realSlot.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            session.pickingRef = false;
            pickImageAction.run();
        });
        UiMotionHelper.attachSpringPress(realSlot);
        slotsRow.addView(realSlot, realSlotLp);
        root.addView(slotsRow);

        MaterialButton btnLaunch = new MaterialButton(activity);
        btnLaunch.setText("✦ 进入同框对照台 / 导出拉帘视频");
        btnLaunch.setAllCaps(false);
        btnLaunch.setTextSize(14f);
        btnLaunch.setTypeface(btnLaunch.getTypeface(), Typeface.BOLD);
        btnLaunch.setCornerRadius(dp(activity, 16));
        btnLaunch.setInsetTop(0);
        btnLaunch.setInsetBottom(0);
        AppThemeStyler.stylePrimaryFilledButton(btnLaunch, palette);
        LinearLayout.LayoutParams launchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 46));
        launchLp.topMargin = dp(activity, 18);
        btnLaunch.setLayoutParams(launchLp);
        UiMotionHelper.attachSpringPress(btnLaunch);
        btnLaunch.setOnClickListener(v -> {
            if (session.refUri == null || session.realUri == null) {
                toastCallback.accept("请先选择「参考原片」和「实拍照片」");
                return;
            }
            UiMotionHelper.confirm(v);
            sheet.dismiss();
            openStandaloneSceneCompare(
                    activity,
                    colorTheme,
                    backgroundExecutor,
                    session.refUri,
                    session.realUri,
                    defaultTitle,
                    defaultSubtitle,
                    null,
                    toastCallback
            );
        });
        session.btnLaunch = btnLaunch;
        root.addView(btnLaunch);

        session.syncUi(activity);
        AppThemeStyler.presentBottomSheet(sheet, root);
        return session;
    }

    @NonNull
    private static LinearLayout buildPickerSlot(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @NonNull String hint,
            @NonNull Consumer<ImageView> imageHolder,
            @NonNull Consumer<TextView> hintHolder
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(activity, 16));
        cardBg.setColor(palette.surfaceElevated);
        cardBg.setStroke(dp(activity, 1), palette.stroke);
        card.setBackground(cardBg);

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(title);
        tvLabel.setTextColor(palette.textPrimary);
        tvLabel.setTextSize(12.5f);
        tvLabel.setTypeface(tvLabel.getTypeface(), Typeface.BOLD);
        card.addView(tvLabel);

        ImageView preview = new ImageView(activity);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable imgPlaceholder = new GradientDrawable();
        imgPlaceholder.setCornerRadius(dp(activity, 12));
        imgPlaceholder.setColor(palette.softPrimaryBg);
        preview.setBackground(imgPlaceholder);
        preview.setClipToOutline(true);
        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 112));
        imgLp.topMargin = dp(activity, 8);
        card.addView(preview, imgLp);
        imageHolder.accept(preview);

        TextView tvHint = new TextView(activity);
        tvHint.setText(hint);
        tvHint.setTextColor(palette.textSecondary);
        tvHint.setTextSize(11f);
        tvHint.setMaxLines(2);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(activity, 6);
        card.addView(tvHint, hintLp);
        hintHolder.accept(tvHint);

        return card;
    }

    @NonNull
    private CustomTarget<Bitmap> loadCompareImage(
            @NonNull AppCompatActivity activity,
            @NonNull Object source,
            @NonNull Consumer<Bitmap> receive
    ) {
        CustomTarget<Bitmap> target = new CustomTarget<Bitmap>(1280, 1280) {
            @Override
            public void onResourceReady(@NonNull Bitmap frame, @Nullable Transition<? super Bitmap> transition) {
                receive.accept(frame);
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                receive.accept(null);
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                receive.accept(null);
            }
        };
        return Glide.with(activity).asBitmap().load(source).dontTransform().disallowHardwareConfig().into(target);
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
