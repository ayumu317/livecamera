package com.example.livecamera;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Frosted-glass BottomSheet for pre-recognition auto-deletterboxing and free 4-edge cropping.
 */
public final class ImageCropBottomSheet {

    private static final int PREVIEW_MAX_EDGE = 1280;

    public interface OnCropAppliedListener {
        void onCropApplied(@NonNull Uri croppedUri);
    }

    private final AppCompatActivity activity;
    private final Uri sourceUri;
    private final OnCropAppliedListener listener;
    private final AppThemeStyler.Palette palette;
    private final BottomSheetDialog dialog;
    private final ExecutorService workerExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cleanedUp = new AtomicBoolean(false);

    private ImageView ivCropPreview;
    private CropFrameOverlayView viewCropOverlay;
    private ProgressBar pbCropLoading;
    private TextView tvCropSubtitle;
    private TextView tvCropStatusBadge;
    private MaterialButton btnCropAutoDeletterbox;
    private MaterialButton btnCropReset;
    private MaterialButton btnCropCancel;
    private MaterialButton btnCropApply;

    @Nullable
    private Bitmap previewBitmap;
    @Nullable
    private DeletterboxCropHelper.CropRect detectedAutoBounds;
    private boolean previewReady;
    private boolean applyBusy;

    private final DefaultLifecycleObserver lifecycleObserver = new DefaultLifecycleObserver() {
        @Override
        public void onDestroy(@NonNull LifecycleOwner owner) {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
            cleanupResources();
        }
    };

    private ImageCropBottomSheet(
            @NonNull AppCompatActivity activity,
            @NonNull Uri sourceUri,
            @NonNull OnCropAppliedListener listener
    ) {
        this.activity = activity;
        this.sourceUri = sourceUri;
        this.listener = listener;
        this.palette = AppThemeStyler.resolvePalette(activity);
        this.dialog = new BottomSheetDialog(activity);
    }

    public static void show(
            @NonNull AppCompatActivity activity,
            @NonNull Uri sourceUri,
            @NonNull OnCropAppliedListener listener
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        new ImageCropBottomSheet(activity, sourceUri, listener).open();
    }

    private void open() {
        View root = LayoutInflater.from(activity).inflate(R.layout.dialog_image_crop_sheet, null, false);
        bindViews(root);
        AppThemeStyler.applyToBottomSheet(activity, root);
        styleStaticChrome(root);
        bindListeners();
        setControlsEnabled(false);

        activity.getLifecycle().addObserver(lifecycleObserver);
        dialog.setOnDismissListener(d -> cleanupResources());
        AppThemeStyler.presentBottomSheet(dialog, root);
        loadPreviewAndAutoBounds();
    }

    private void bindViews(@NonNull View root) {
        ivCropPreview = root.findViewById(R.id.ivCropPreview);
        viewCropOverlay = root.findViewById(R.id.viewCropOverlay);
        pbCropLoading = root.findViewById(R.id.pbCropLoading);
        tvCropSubtitle = root.findViewById(R.id.tvCropSheetSubtitle);
        tvCropStatusBadge = root.findViewById(R.id.tvCropStatusBadge);
        btnCropAutoDeletterbox = root.findViewById(R.id.btnCropAutoDeletterbox);
        btnCropReset = root.findViewById(R.id.btnCropReset);
        btnCropCancel = root.findViewById(R.id.btnCropCancel);
        btnCropApply = root.findViewById(R.id.btnCropApply);
    }

    private void styleStaticChrome(@NonNull View root) {
        View handle = root.findViewById(R.id.viewCropSheetHandle);
        if (handle != null) {
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setCornerRadius(dp(99));
            handleBg.setColor(palette.stroke);
            handle.setBackground(handleBg);
        }

        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;

        // Status badge pill
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(99));
        badgeBg.setColor(palette.softPrimaryBg);
        badgeBg.setStroke(Math.max(1, dp(1)), withAlpha(readableAccent, palette.isDark ? 105 : 70));
        tvCropStatusBadge.setBackground(badgeBg);
        tvCropStatusBadge.setTextColor(readableAccent);

        // Glowing corner bracket accent color synced with sky-blue / palette primary
        int overlayAccent = AppThemeStyler.THEME_DEFAULT.equals(palette.key)
                ? Color.parseColor("#3B82F6")
                : palette.primary;
        viewCropOverlay.setAccentColor(overlayAccent);

        // Quick pill: 一键去黑边 (soft primary highlight)
        btnCropAutoDeletterbox.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnCropAutoDeletterbox.setTextColor(readableAccent);
        btnCropAutoDeletterbox.setIconTint(ColorStateList.valueOf(readableAccent));
        btnCropAutoDeletterbox.setStrokeWidth(Math.max(1, dp(1)));
        btnCropAutoDeletterbox.setStrokeColor(ColorStateList.valueOf(withAlpha(readableAccent, palette.isDark ? 115 : 80)));
        btnCropAutoDeletterbox.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));

        // Quick pill: 还原全图 (subtle elevated surface)
        btnCropReset.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCropReset.setTextColor(palette.textPrimary);
        btnCropReset.setIconTint(ColorStateList.valueOf(palette.textSecondary));
        btnCropReset.setStrokeWidth(Math.max(1, dp(1)));
        btnCropReset.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnCropReset.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 28)));

        // Bottom dock secondary: 取消
        btnCropCancel.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCropCancel.setTextColor(palette.textPrimary);
        btnCropCancel.setStrokeWidth(Math.max(1, dp(1)));
        btnCropCancel.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnCropCancel.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 28)));

        // Bottom dock primary: 应用裁剪
        AppThemeStyler.stylePrimaryFilledButton(btnCropApply, palette);
    }

    private void bindListeners() {
        ivCropPreview.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                updateOverlayDisplayRect();
            }
        });

        viewCropOverlay.setOnCropChangedListener(this::updateCropStatusBadge);

        UiMotionHelper.attachSpringPress(btnCropAutoDeletterbox);
        btnCropAutoDeletterbox.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            applyAutoDeletterboxAction();
        });

        UiMotionHelper.attachSpringPress(btnCropReset);
        btnCropReset.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            viewCropOverlay.setCropRect(DeletterboxCropHelper.CropRect.full());
            tvCropSubtitle.setText("已还原完整画面，可继续拖拽四边微调");
        });

        UiMotionHelper.attachSpringPress(btnCropCancel);
        btnCropCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });

        UiMotionHelper.attachSpringPress(btnCropApply);
        btnCropApply.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            applyCropAndFinish();
        });
    }

    private void loadPreviewAndAutoBounds() {
        final Context appContext = activity.getApplicationContext();
        workerExecutor.execute(() -> {
            if (cleanedUp.get()) {
                return;
            }
            Bitmap decoded = null;
            Bitmap oriented = null;
            try {
                decoded = MainMediaBitmapHelper.decodeScaledBitmap(appContext, sourceUri, PREVIEW_MAX_EDGE);
                oriented = MainMediaBitmapHelper.applyExifRotation(appContext, sourceUri, decoded);
                if (oriented != decoded && !decoded.isRecycled()) {
                    decoded.recycle();
                }
                decoded = null;

                final DeletterboxCropHelper.CropRect autoBounds =
                        DeletterboxCropHelper.detectContentBounds(oriented);
                final Bitmap loadedBitmap = oriented;
                oriented = null;

                runSafelyOnUiThread(() -> {
                    if (cleanedUp.get() || !dialog.isShowing()) {
                        if (!loadedBitmap.isRecycled()) {
                            loadedBitmap.recycle();
                        }
                        return;
                    }
                    previewBitmap = loadedBitmap;
                    detectedAutoBounds = autoBounds;
                    previewReady = true;
                    pbCropLoading.setVisibility(View.GONE);
                    ivCropPreview.setImageBitmap(loadedBitmap);
                    updateOverlayDisplayRect();
                    ivCropPreview.post(this::updateOverlayDisplayRect);

                    if (autoBounds.hasTrim) {
                        viewCropOverlay.setCropRect(autoBounds);
                        tvCropSubtitle.setText("已自动框选去黑边区域，可继续拖拽四角微调");
                    } else {
                        viewCropOverlay.setCropRect(DeletterboxCropHelper.CropRect.full());
                        tvCropSubtitle.setText("拖拽四角或四边自由裁切，聚焦待识别主体");
                    }
                    setControlsEnabled(true);
                });
            } catch (Exception e) {
                if (oriented != null && !oriented.isRecycled()) {
                    oriented.recycle();
                }
                if (decoded != null && !decoded.isRecycled()) {
                    decoded.recycle();
                }
                runSafelyOnUiThread(() -> {
                    if (cleanedUp.get() || !dialog.isShowing()) {
                        return;
                    }
                    pbCropLoading.setVisibility(View.GONE);
                    Toast.makeText(activity, "图片加载失败，无法裁剪", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            }
        });
    }

    private void applyAutoDeletterboxAction() {
        if (!previewReady || applyBusy) {
            return;
        }
        DeletterboxCropHelper.CropRect bounds = detectedAutoBounds;
        if (bounds == null && previewBitmap != null && !previewBitmap.isRecycled()) {
            bounds = DeletterboxCropHelper.detectContentBounds(previewBitmap);
            detectedAutoBounds = bounds;
        }
        if (bounds != null && bounds.hasTrim) {
            viewCropOverlay.setCropRect(bounds);
            tvCropSubtitle.setText("已自动去除画面黑边，点击「应用裁剪」生效");
        } else {
            viewCropOverlay.setCropRect(DeletterboxCropHelper.CropRect.full());
            tvCropSubtitle.setText("当前画面未检测到明显黑边，可手动拖拽裁切");
            Toast.makeText(activity, "未检测到明显黑边", Toast.LENGTH_SHORT).show();
        }
    }

    private void applyCropAndFinish() {
        if (!previewReady || applyBusy || cleanedUp.get()) {
            return;
        }
        applyBusy = true;
        setControlsEnabled(false);
        btnCropApply.setText("裁剪中…");

        final DeletterboxCropHelper.CropRect selectedRect = viewCropOverlay.getCropRect();
        final Context appContext = activity.getApplicationContext();

        workerExecutor.execute(() -> {
            if (cleanedUp.get()) {
                return;
            }
            try {
                Uri croppedUri = DeletterboxCropHelper.applyCropToPrivateFile(
                        appContext,
                        sourceUri,
                        selectedRect
                );
                runSafelyOnUiThread(() -> {
                    if (cleanedUp.get()) {
                        return;
                    }
                    applyBusy = false;
                    UiMotionHelper.confirm(btnCropApply);
                    dialog.dismiss();
                    listener.onCropApplied(croppedUri);
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    if (cleanedUp.get() || !dialog.isShowing()) {
                        return;
                    }
                    applyBusy = false;
                    btnCropApply.setText("应用裁剪");
                    setControlsEnabled(true);
                    Toast.makeText(activity, "裁剪保存失败，请稍后重试", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void updateOverlayDisplayRect() {
        if (ivCropPreview == null || viewCropOverlay == null
                || previewBitmap == null || previewBitmap.isRecycled()) {
            return;
        }
        int viewW = ivCropPreview.getWidth();
        int viewH = ivCropPreview.getHeight();
        int availW = viewW - ivCropPreview.getPaddingLeft() - ivCropPreview.getPaddingRight();
        int availH = viewH - ivCropPreview.getPaddingTop() - ivCropPreview.getPaddingBottom();
        int bmpW = previewBitmap.getWidth();
        int bmpH = previewBitmap.getHeight();
        if (availW <= 0 || availH <= 0 || bmpW <= 0 || bmpH <= 0) {
            return;
        }

        float scale = Math.min((float) availW / (float) bmpW, (float) availH / (float) bmpH);
        float drawW = bmpW * scale;
        float drawH = bmpH * scale;
        float left = ivCropPreview.getPaddingLeft() + (availW - drawW) * 0.5f;
        float top = ivCropPreview.getPaddingTop() + (availH - drawH) * 0.5f;
        viewCropOverlay.setImageDisplayRect(new RectF(left, top, left + drawW, top + drawH));
    }

    private void updateCropStatusBadge(@NonNull DeletterboxCropHelper.CropRect rect) {
        if (tvCropStatusBadge == null) {
            return;
        }
        if (!rect.hasTrim) {
            tvCropStatusBadge.setText("完整画面");
            return;
        }
        int widthPct = Math.max(1, Math.min(100, Math.round(rect.width() * 100f)));
        int heightPct = Math.max(1, Math.min(100, Math.round(rect.height() * 100f)));
        tvCropStatusBadge.setText(String.format(Locale.US, "保留 %d%% × %d%%", widthPct, heightPct));
    }

    private void setControlsEnabled(boolean enabled) {
        if (btnCropAutoDeletterbox != null) {
            btnCropAutoDeletterbox.setEnabled(enabled);
        }
        if (btnCropReset != null) {
            btnCropReset.setEnabled(enabled);
        }
        if (btnCropCancel != null) {
            btnCropCancel.setEnabled(!applyBusy);
        }
        if (btnCropApply != null) {
            btnCropApply.setEnabled(enabled);
        }
    }

    private void cleanupResources() {
        if (!cleanedUp.compareAndSet(false, true)) {
            return;
        }
        activity.getLifecycle().removeObserver(lifecycleObserver);
        if (ivCropPreview != null) {
            ivCropPreview.setImageDrawable(null);
        }
        if (previewBitmap != null && !previewBitmap.isRecycled()) {
            previewBitmap.recycle();
        }
        previewBitmap = null;
        if (!workerExecutor.isShutdown()) {
            workerExecutor.shutdown();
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
