package com.example.livecamera;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Frosted-glass {@link BottomSheetDialog} for previewing 1080px-wide Pilgrim Diary
 * and Travel Plan long-image souvenirs, saving directly into {@code Pictures/巡礼相机},
 * or sharing via {@link FileProvider}.
 */
public final class PilgrimLongImageSheet {

    private static final int MAX_PREVIEW_VIEWPORT_DP = 420;
    private static final int MIN_PREVIEW_VIEWPORT_DP = 220;
    private static final int MAX_GPU_SAFE_PREVIEW_HEIGHT_PX = 4000;

    private interface LongBitmapRenderer {
        @NonNull
        Bitmap render(@NonNull Context appContext, @NonNull AppThemeStyler.Palette palette);
    }

    private final AppCompatActivity activity;
    private final AppThemeStyler.Palette palette;
    private final BottomSheetDialog dialog;
    private final ExecutorService workerExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean dismissed = new AtomicBoolean(false);
    private final DefaultLifecycleObserver activityLifecycleObserver = new DefaultLifecycleObserver() {
        @Override
        public void onDestroy(@NonNull LifecycleOwner owner) {
            if (dialog.isShowing()) {
                dialog.dismiss();
            } else {
                cleanupResources();
            }
        }
    };

    private final String sheetTitle;
    private final String sheetSubtitle;
    private final String badgeLabel;
    private final String exportPrefix;
    private final String shareSubject;
    private final LongBitmapRenderer renderer;

    private TextView tvTitle;
    private TextView tvSubtitle;
    private TextView tvModeBadge;
    private NestedScrollView svPreview;
    private ImageView ivPreview;
    private ProgressBar pbLoading;
    private MaterialButton btnSaveAlbum;
    private MaterialButton btnShare;

    @Nullable
    private Bitmap fullExportBitmap;
    @Nullable
    private Bitmap scaledPreviewBitmap;
    private boolean actionBusy;

    private PilgrimLongImageSheet(
            @NonNull AppCompatActivity activity,
            @NonNull String sheetTitle,
            @NonNull String sheetSubtitle,
            @NonNull String badgeLabel,
            @NonNull String exportPrefix,
            @NonNull String shareSubject,
            @NonNull LongBitmapRenderer renderer
    ) {
        this.activity = activity;
        this.palette = AppThemeStyler.resolvePalette(activity);
        this.dialog = new BottomSheetDialog(activity);
        this.sheetTitle = sheetTitle;
        this.sheetSubtitle = sheetSubtitle;
        this.badgeLabel = badgeLabel;
        this.exportPrefix = exportPrefix;
        this.shareSubject = shareSubject;
        this.renderer = renderer;
    }

    public static void showForDiary(
            @NonNull AppCompatActivity activity,
            @Nullable String filterSubtitle,
            @Nullable List<PilgrimRecord> records,
            @Nullable RouteTopologyHelper.TopologyModel topology
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        final List<PilgrimRecord> snapshotRecords = records == null
                ? Collections.emptyList()
                : new ArrayList<>(records);
        int count = snapshotRecords.size();
        String sub = (!isBlank(filterSubtitle) ? filterSubtitle.trim() + " · " : "")
                + "共 " + count + " 站 · 上下滑动预览 1080px 手帐全图";

        new PilgrimLongImageSheet(
                activity,
                "巡礼战绩手帐长图",
                sub,
                "✦ 1080P 手帐",
                "pilgrim_diary_long",
                "巡礼相机 · 巡礼战绩手帐长图",
                (appContext, activePalette) -> PilgrimLongImageGenerator.renderDiaryLongBitmap(
                        appContext,
                        filterSubtitle,
                        snapshotRecords,
                        topology,
                        activePalette
                )
        ).open();
    }

    public static void showForTravelPlan(
            @NonNull AppCompatActivity activity,
            @Nullable String planTitle,
            @Nullable String planMeta,
            @Nullable List<RouteTopologyHelper.TopologyStop> stops,
            @Nullable RouteTopologyHelper.TopologyModel topology
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        final List<RouteTopologyHelper.TopologyStop> snapshotStops = stops == null
                ? Collections.emptyList()
                : new ArrayList<>(stops);
        String resolvedPlan = isBlank(planTitle) ? "巡礼出行路书" : planTitle.trim();
        String sub = resolvedPlan + " · 共 " + snapshotStops.size() + " 站 · 上下滑动预览全图";

        new PilgrimLongImageSheet(
                activity,
                "巡礼出行路书长图",
                sub,
                "✦ 1080P 路书",
                "pilgrim_roadbook_long",
                "巡礼相机 · " + resolvedPlan,
                (appContext, activePalette) -> PilgrimLongImageGenerator.renderTravelItineraryBitmap(
                        appContext,
                        planTitle,
                        planMeta,
                        snapshotStops,
                        topology,
                        activePalette
                )
        ).open();
    }

    private void open() {
        View root = LayoutInflater.from(activity)
                .inflate(R.layout.dialog_pilgrim_long_image_sheet, null, false);
        bindViews(root);
        AppThemeStyler.applyToBottomSheet(activity, root);
        styleChrome(root);
        bindListeners();

        activity.getLifecycle().addObserver(activityLifecycleObserver);
        dialog.setOnDismissListener(d -> cleanupResources());
        AppThemeStyler.presentBottomSheet(dialog, root);
        startAsyncRender();
    }

    private void bindViews(@NonNull View root) {
        tvTitle = root.findViewById(R.id.tvLongImageSheetTitle);
        tvSubtitle = root.findViewById(R.id.tvLongImageSheetSubtitle);
        tvModeBadge = root.findViewById(R.id.tvLongImageModeBadge);
        svPreview = root.findViewById(R.id.svLongImagePreview);
        ivPreview = root.findViewById(R.id.ivLongImagePreview);
        pbLoading = root.findViewById(R.id.pbLongImageLoading);
        btnSaveAlbum = root.findViewById(R.id.btnLongImageSaveAlbum);
        btnShare = root.findViewById(R.id.btnLongImageShare);
    }

    private void styleChrome(@NonNull View root) {
        View handle = root.findViewById(R.id.viewLongImageSheetHandle);
        if (handle != null) {
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setCornerRadius(dp(99));
            handleBg.setColor(palette.stroke);
            handle.setBackground(handleBg);
        }

        tvTitle.setText(sheetTitle);
        tvTitle.setTextColor(palette.textPrimary);
        tvSubtitle.setText(sheetSubtitle);
        tvSubtitle.setTextColor(palette.textSecondary);

        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (tvModeBadge != null) {
            tvModeBadge.setText(badgeLabel);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(99));
            badgeBg.setColor(palette.softPrimaryBg);
            badgeBg.setStroke(Math.max(1, dp(1)), withAlpha(readableAccent, palette.isDark ? 105 : 70));
            tvModeBadge.setBackground(badgeBg);
            tvModeBadge.setTextColor(readableAccent);
        }

        // Secondary outline action: 直存系统相册
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        btnSaveAlbum.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.surfaceElevated}
        ));
        btnSaveAlbum.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, palette.textPrimary}
        ));
        btnSaveAlbum.setIconTint(new ColorStateList(
                states,
                new int[] {palette.disabledText, readableAccent}
        ));
        btnSaveAlbum.setStrokeWidth(Math.max(1, dp(1)));
        btnSaveAlbum.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnSaveAlbum.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));

        // Primary filled action: 分享长图
        AppThemeStyler.stylePrimaryFilledButton(btnShare, palette);

        setButtonsReady(false);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void bindListeners() {
        // Prevent BottomSheetBehavior from hijacking vertical scroll inside the preview viewport
        if (svPreview != null) {
            svPreview.setOnTouchListener((v, event) -> {
                if (event == null || v.getParent() == null) {
                    return false;
                }
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                    boolean canScroll = svPreview.canScrollVertically(-1) || svPreview.canScrollVertically(1);
                    if (canScroll) {
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return false;
            });
        }

        UiMotionHelper.attachSpringPress(btnSaveAlbum);
        btnSaveAlbum.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            saveToSystemAlbum();
        });

        UiMotionHelper.attachSpringPress(btnShare);
        btnShare.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            shareLongImage();
        });
    }

    private void startAsyncRender() {
        if (dismissed.get() || workerExecutor.isShutdown()) {
            return;
        }
        final Context appContext = activity.getApplicationContext();
        pbLoading.setVisibility(View.VISIBLE);
        workerExecutor.execute(() -> {
            if (dismissed.get()) {
                return;
            }
            Bitmap rendered = null;
            Bitmap displayCopy = null;
            try {
                rendered = renderer.render(appContext, palette);
                if (rendered == null || rendered.isRecycled()) {
                    throw new IllegalStateException("Long-image renderer returned empty bitmap");
                }
                if (dismissed.get() || activity.isFinishing() || activity.isDestroyed()) {
                    recycleQuietly(rendered);
                    return;
                }
                if (rendered.getHeight() > MAX_GPU_SAFE_PREVIEW_HEIGHT_PX) {
                    float scale = MAX_GPU_SAFE_PREVIEW_HEIGHT_PX / (float) rendered.getHeight();
                    int previewW = Math.max(1, Math.round(rendered.getWidth() * scale));
                    displayCopy = Bitmap.createScaledBitmap(
                            rendered,
                            previewW,
                            MAX_GPU_SAFE_PREVIEW_HEIGHT_PX,
                            true
                    );
                    if (displayCopy == rendered) {
                        displayCopy = null;
                    }
                }
                if (dismissed.get() || activity.isFinishing() || activity.isDestroyed()) {
                    recycleQuietly(displayCopy);
                    recycleQuietly(rendered);
                    return;
                }
                final Bitmap finalFull = rendered;
                final Bitmap finalPreview = displayCopy;
                runSafelyOnUiThread(() -> {
                    if (dismissed.get() || !dialog.isShowing()) {
                        recycleQuietly(finalPreview);
                        recycleQuietly(finalFull);
                        return;
                    }
                    fullExportBitmap = finalFull;
                    scaledPreviewBitmap = finalPreview;
                    Bitmap bitmapForView = finalPreview != null ? finalPreview : finalFull;

                    pbLoading.setVisibility(View.GONE);
                    adjustPreviewViewportHeight(bitmapForView);
                    ivPreview.setAlpha(0f);
                    ivPreview.setImageBitmap(bitmapForView);
                    ivPreview.animate().alpha(1f).setDuration(180L).start();
                    setButtonsReady(true);
                });
            } catch (Exception e) {
                recycleQuietly(displayCopy);
                recycleQuietly(rendered);
                runSafelyOnUiThread(() -> {
                    if (!dismissed.get() && dialog.isShowing()) {
                        pbLoading.setVisibility(View.GONE);
                        Toast.makeText(activity, "长图生成失败，请稍后重试", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }
                });
            }
        });
    }

    private void adjustPreviewViewportHeight(@NonNull Bitmap bitmap) {
        if (svPreview == null || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            return;
        }
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int measuredW = svPreview.getWidth();
        if (measuredW <= 0) {
            measuredW = Math.max(dp(220), dm.widthPixels - dp(66));
        }
        int maxViewportPx = Math.min(
                dp(MAX_PREVIEW_VIEWPORT_DP),
                Math.max(dp(160), Math.round(dm.heightPixels * 0.52f))
        );
        int minViewportPx = Math.min(dp(MIN_PREVIEW_VIEWPORT_DP), maxViewportPx);
        int proportionalHeight = Math.round(measuredW * (bitmap.getHeight() / (float) bitmap.getWidth()));
        int clampedHeight = Math.max(minViewportPx, Math.min(maxViewportPx, proportionalHeight));
        ViewGroup.LayoutParams lp = svPreview.getLayoutParams();
        if (lp != null && lp.height != clampedHeight) {
            lp.height = clampedHeight;
            svPreview.setLayoutParams(lp);
        }
    }

    private void saveToSystemAlbum() {
        if (actionBusy || dismissed.get() || workerExecutor.isShutdown()
                || fullExportBitmap == null || fullExportBitmap.isRecycled()) {
            return;
        }
        setActionBusy(true, true);
        final Context appContext = activity.getApplicationContext();
        workerExecutor.execute(() -> {
            Bitmap target = fullExportBitmap;
            if (dismissed.get() || target == null || target.isRecycled()) {
                return;
            }
            try {
                MediaStoreSaveHelper.saveBitmapToSystemAlbum(appContext, target, exportPrefix);
                runSafelyOnUiThread(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    setActionBusy(false, false);
                    UiMotionHelper.confirm(btnSaveAlbum);
                    Toast.makeText(activity, "已保存到系统相册「巡礼相机」", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    setActionBusy(false, false);
                    Toast.makeText(activity, "保存到相册失败，请稍后重试", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void shareLongImage() {
        if (actionBusy || dismissed.get() || workerExecutor.isShutdown()
                || fullExportBitmap == null || fullExportBitmap.isRecycled()) {
            return;
        }
        setActionBusy(true, false);
        final Context appContext = activity.getApplicationContext();
        workerExecutor.execute(() -> {
            Bitmap target = fullExportBitmap;
            if (dismissed.get() || target == null || target.isRecycled()) {
                return;
            }
            try {
                File pngFile = PilgrimLongImageGenerator.writeLongImageTempPng(
                        appContext,
                        target,
                        exportPrefix
                );
                Uri shareUri = FileProvider.getUriForFile(
                        appContext,
                        appContext.getPackageName() + ".fileprovider",
                        pngFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, shareSubject);
                shareIntent.setClipData(ClipData.newRawUri(shareSubject, shareUri));
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(shareIntent, "分享高清巡礼长图");
                runSafelyOnUiThread(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    setActionBusy(false, false);
                    UiMotionHelper.confirm(btnShare);
                    activity.startActivity(chooser);
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    setActionBusy(false, false);
                    Toast.makeText(activity, "分享长图失败，请稍后重试", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void setButtonsReady(boolean ready) {
        btnSaveAlbum.setEnabled(ready);
        btnShare.setEnabled(ready);
    }

    private void setActionBusy(boolean busy, boolean savingAlbum) {
        actionBusy = busy;
        btnSaveAlbum.setEnabled(!busy);
        btnShare.setEnabled(!busy);
        if (busy) {
            btnSaveAlbum.setText(savingAlbum ? "保存中…" : "直存系统相册");
            btnShare.setText(savingAlbum ? "分享长图" : "准备中…");
        } else {
            btnSaveAlbum.setText("直存系统相册");
            btnShare.setText("分享长图");
        }
    }

    private void cleanupResources() {
        if (!dismissed.compareAndSet(false, true)) {
            return;
        }
        activity.getLifecycle().removeObserver(activityLifecycleObserver);
        if (ivPreview != null) {
            ivPreview.animate().cancel();
            ivPreview.setImageDrawable(null);
        }
        final Bitmap previewToRecycle = scaledPreviewBitmap;
        final Bitmap fullToRecycle = fullExportBitmap;
        scaledPreviewBitmap = null;
        fullExportBitmap = null;

        if (!workerExecutor.isShutdown()) {
            workerExecutor.execute(() -> {
                recycleQuietly(previewToRecycle);
                recycleQuietly(fullToRecycle);
            });
            workerExecutor.shutdown();
        } else {
            recycleQuietly(previewToRecycle);
            recycleQuietly(fullToRecycle);
        }
    }

    private static void recycleQuietly(@Nullable Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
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

    private static boolean isBlank(@Nullable String text) {
        return text == null || text.trim().isEmpty();
    }
}
