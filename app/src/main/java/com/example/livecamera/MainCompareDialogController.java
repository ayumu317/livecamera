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
import android.widget.LinearLayout;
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
        MaterialButton btnOverlay = content.findViewById(R.id.btnCompareOverlay);
        MaterialButton btnExport = content.findViewById(R.id.btnCompareExport);
        MaterialButton btnGhostCamera = content.findViewById(R.id.btnCompareGhostCamera);
        MaterialButton btnResetAlign = content.findViewById(R.id.btnCompareResetAlign);
        TextView tvSliderLabel = content.findViewById(R.id.tvCompareSliderLabel);
        TextView tvPercent = content.findViewById(R.id.tvComparePercent);
        TextView status = content.findViewById(R.id.tvCompareStatus);
        SeekBar seekBar = content.findViewById(R.id.seekCompareControl);

        String titleText = host.resolveCompareTitle();
        String subtitleText = host.resolveCompareSubtitle(scene);
        tvTitle.setText("✦ " + titleText);
        tvSub.setText(subtitleText);
        compareView.setReferenceLabel(host.resolveSceneReferenceLabel(scene));
        host.bindSceneSource(content.findViewById(R.id.tvCompareSource), scene);

        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(activity, host.getColorTheme());
        seekBar.setProgressTintList(ColorStateList.valueOf(palette.primary));
        if (btnExport != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnExport, palette);
        }
        if (btnGhostCamera != null) {
            btnGhostCamera.setStrokeColor(ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(palette.primary, 140)));
        }
        if (btnResetAlign != null) {
            btnResetAlign.setStrokeColor(ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(palette.secondaryAccent, 180)));
            btnResetAlign.setVisibility(View.GONE);
        }

        Runnable syncModeButtons = () -> {
            boolean isCurtain = compareView.getCompareMode() == SceneCompareView.MODE_CURTAIN;
            btnCurtain.setBackgroundTintList(ColorStateList.valueOf(isCurtain ? palette.primaryButtonBg : Color.parseColor("#26FFFFFF")));
            btnCurtain.setTextColor(isCurtain ? palette.primaryButtonFg : Color.parseColor("#CBD5F5"));
            btnOverlay.setBackgroundTintList(ColorStateList.valueOf(!isCurtain ? palette.primaryButtonBg : Color.parseColor("#26FFFFFF")));
            btnOverlay.setTextColor(!isCurtain ? palette.primaryButtonFg : Color.parseColor("#CBD5F5"));
            tvSliderLabel.setText(isCurtain ? "拉帘位置" : "参考图透明度");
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
        compareView.setOnAlignmentChangedListener((hasCustom, scale, ox, oy) -> {
            if (btnResetAlign != null) {
                btnResetAlign.setVisibility(hasCustom ? View.VISIBLE : View.GONE);
            }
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
                if (compareView.getCompareMode() == SceneCompareView.MODE_CURTAIN) {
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
        UiMotionHelper.attachSpringPress(btnOverlay);
        if (btnExport != null) {
            UiMotionHelper.attachSpringPress(btnExport);
        }
        if (btnGhostCamera != null) {
            UiMotionHelper.attachSpringPress(btnGhostCamera);
        }
        dialog.show();

        Bitmap[] frames = new Bitmap[2];
        Uri[] activePhotoHolder = {photo};
        boolean[] finished = {false, photo == null};
        boolean[] introDemoPlayed = {false};
        @SuppressWarnings("unchecked")
        CustomTarget<Bitmap>[] photoTargetHolder = new CustomTarget[1];

        Runnable refreshFrames = () -> {
            compareView.setBitmaps(frames[0], frames[1]);
            boolean ready = frames[0] != null && frames[1] != null;
            btnCurtain.setEnabled(ready);
            btnOverlay.setEnabled(ready);
            seekBar.setEnabled(ready);
            if (btnExport != null) {
                btnExport.setEnabled(ready);
            }
            if (btnGhostCamera != null) {
                btnGhostCamera.setEnabled(frames[0] != null);
            }
            status.setVisibility(ready ? View.GONE : View.VISIBLE);
            if (ready && !introDemoPlayed[0]) {
                introDemoPlayed[0] = true;
                compareView.post(compareView::playIntroCurtainDemo);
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
                        scene.source
                );
            });
        }

        if (btnGhostCamera != null) {
            btnGhostCamera.setOnClickListener(v -> {
                if (frames[0] == null) {
                    host.showToast("参考分镜尚未加载完成");
                    return;
                }
                UiMotionHelper.tick(v);
                launchGhostOverlayCamera(frames[0], scene.imageUrl, titleText, subtitleText);
            });
        }

        refreshFrames.run();
        CustomTarget<Bitmap> sceneTarget = loadCompareImage(activity, scene.imageUrl, bitmap -> {
            frames[0] = bitmap;
            finished[0] = true;
            refreshFrames.run();
        });
        if (photo != null) {
            photoTargetHolder[0] = loadCompareImage(activity, photo, bitmap -> {
                frames[1] = bitmap;
                finished[1] = true;
                refreshFrames.run();
            });
        }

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
            compareView.resetAlignment();
            refreshFrames.run();
            photoTargetHolder[0] = loadCompareImage(activity, newPhotoUri, bitmap -> {
                frames[1] = bitmap;
                finished[1] = true;
                refreshFrames.run();
            });
        });

        dialog.setOnDismissListener(closed -> {
            host.setActiveComparePhotoReloader(null);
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
        tvSheetTitle.setText("导出高清巡礼对照图");
        tvSheetTitle.setTextColor(palette.textPrimary);
        tvSheetTitle.setTextSize(18f);
        tvSheetTitle.setTypeface(tvSheetTitle.getTypeface(), Typeface.BOLD);
        root.addView(tvSheetTitle);

        TextView tvSheetSub = new TextView(activity);
        tvSheetSub.setText("生成 1440px 高清纪念图，保留你微调后的机位对齐比例");
        tvSheetSub.setTextColor(palette.textSecondary);
        tvSheetSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 4);
        subLp.bottomMargin = dp(activity, 16);
        root.addView(tvSheetSub, subLp);

        final int[] selectedLayout = {SceneCompareExportHelper.LAYOUT_CURTAIN};
        String[] layoutNames = {"拉帘同框", "上下双联", "左右双联"};
        int[] layoutValues = {
                SceneCompareExportHelper.LAYOUT_CURTAIN,
                SceneCompareExportHelper.LAYOUT_STACKED,
                SceneCompareExportHelper.LAYOUT_SIDE_BY_SIDE
        };

        LinearLayout layoutRow = new LinearLayout(activity);
        layoutRow.setOrientation(LinearLayout.HORIZONTAL);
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
            btn.setTextSize(13f);
            btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
            btn.setCornerRadius(dp(activity, 14));
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            btn.setMinimumHeight(dp(activity, 40));
            btn.setMinHeight(dp(activity, 40));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(activity, 40), 1f);
            if (i > 0) {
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
            layoutRow.addView(btn);
        }
        syncLayoutChoices.run();
        root.addView(layoutRow);

        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionRowLp.topMargin = dp(activity, 18);

        MaterialButton btnSaveGallery = new MaterialButton(activity);
        btnSaveGallery.setText("保存到相册");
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
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 1f);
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
        AppThemeStyler.stylePrimaryFilledButton(btnShareImage, palette);
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(0, dp(activity, 44), 1f);
        shareLp.setMarginStart(dp(activity, 8));
        btnShareImage.setLayoutParams(shareLp);

        UiMotionHelper.attachSpringPress(btnSaveGallery);
        UiMotionHelper.attachSpringPress(btnShareImage);
        actionRow.addView(btnSaveGallery);
        actionRow.addView(btnShareImage);
        root.addView(actionRow, actionRowLp);

        Consumer<Boolean> runExport = saveToGalleryOnly -> {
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
                    System.currentTimeMillis()
            );
            sheet.dismiss();
            host.showToast(saveToGalleryOnly ? "正在保存高清对照图到相册…" : "正在绘制 1440px 高清对照图…");
            host.getBackgroundExecutor().execute(() -> {
                Bitmap rendered = null;
                try {
                    rendered = SceneCompareExportHelper.renderSouvenirBitmap(activity, request);
                    if (saveToGalleryOnly) {
                        SceneCompareExportHelper.saveBitmapToGallery(activity, rendered, animeTitle);
                        host.runSafelyOnUiThread(() -> host.showToast("已保存到系统相册（PilgrimCamera）"));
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

        btnSaveGallery.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runExport.accept(true);
        });
        btnShareImage.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            runExport.accept(false);
        });

        AppThemeStyler.presentBottomSheet(sheet, root);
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
