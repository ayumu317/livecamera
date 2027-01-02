package com.example.livecamera;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Stage 6B 5-theme frosted BottomSheet for zero-upload local album GPS EXIF footprint scanning.
 * Displays an interactive {@link RouteTopologyCanvasView} map backdrop plotting discovered region
 * clusters, local thumbnail strips, and 1-tap actions to send photos to batch recognition or quick
 * local diary import.
 */
public final class AlbumExifScannerSheet {

    public interface Callback {
        void onSendToBatchIdentify(@NonNull List<Uri> photoUris, @NonNull String regionLabel);

        default void onImportedToDiary(int importedCount, @NonNull String regionLabel) {
        }

        default void onRequestScanPermission(@NonNull Runnable onPermissionResult) {
        }

        default void onPickManualPhotos(@NonNull Consumer<List<Uri>> onUrisPicked) {
        }
    }

    private AlbumExifScannerSheet() {
    }

    @Nullable
    public static BottomSheetDialog show(
            @NonNull AppCompatActivity activity,
            @Nullable Callback callback
    ) {
        return showInternal(activity, null, callback);
    }

    /**
     * Renders the sheet directly with a precomputed {@link AlbumExifFootprintHelper.ScanSummary}
     * (useful for previews and deterministic UI instrumentation tests).
     */
    @Nullable
    public static BottomSheetDialog showWithSummary(
            @NonNull AppCompatActivity activity,
            @NonNull AlbumExifFootprintHelper.ScanSummary presetSummary,
            @Nullable Callback callback
    ) {
        return showInternal(activity, presetSummary, callback);
    }

    @Nullable
    private static BottomSheetDialog showInternal(
            @NonNull AppCompatActivity activity,
            @Nullable AlbumExifFootprintHelper.ScanSummary presetSummary,
            @Nullable Callback callback
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final int readableAccent = readableAccent(palette);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final boolean[] dismissed = { false };

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        dialog.setOnDismissListener(d -> {
            dismissed[0] = true;
            worker.shutdownNow();
        });

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 18));

        // Drag handle
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 12);
        handle.setLayoutParams(hLp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        root.addView(handle);

        // Header Row: Title + Local Zero-Upload Shield + Manual Pick button
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout titleBadgeRow = new LinearLayout(activity);
        titleBadgeRow.setOrientation(LinearLayout.HORIZONTAL);
        titleBadgeRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("相册 EXIF 足迹扫描");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        titleBadgeRow.addView(tvTitle);

        TextView tvPrivacyPill = createPillBadge(
                activity,
                "✦ 本地零上传",
                palette.isDark ? 0xFF133329 : 0xFFE6F8F0,
                palette.isDark ? 0xFF236E55 : 0xFFA6E5C8,
                palette.isDark ? 0xFF6EE7B7 : 0xFF0A6C4F
        );
        LinearLayout.LayoutParams privLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        privLp.setMarginStart(dp(activity, 8));
        tvPrivacyPill.setLayoutParams(privLp);
        titleBadgeRow.addView(tvPrivacyPill);
        titleCol.addView(titleBadgeRow);

        TextView tvSub = new TextView(activity);
        tvSub.setText("读取本机相册 GPS 坐标并离线聚类，不上传任何原图");
        tvSub.setTextSize(12f);
        tvSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 3);
        tvSub.setLayoutParams(subLp);
        titleCol.addView(tvSub);
        headerRow.addView(titleCol);

        MaterialButton btnManualPick = createSoftPillButton(activity, "手选扫描", palette);
        btnManualPick.setContentDescription("手动选择照片扫描 EXIF 坐标");
        headerRow.addView(btnManualPick);
        root.addView(headerRow);

        // Scrollable content body
        NestedScrollView scroll = new NestedScrollView(activity);
        int maxBodyHeight = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.72f);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxBodyHeight);
        scrollLp.topMargin = dp(activity, 12);
        scroll.setLayoutParams(scrollLp);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, dp(activity, 12));
        scroll.addView(content);
        root.addView(scroll);

        final int[] selectedClusterIndex = { -1 };
        final List<MaterialCardView> clusterCards = new ArrayList<>();
        final Runnable[] startAutoScanRef = new Runnable[1];
        @SuppressWarnings("unchecked")
        final Consumer<List<Uri>>[] manualUriConsumerRef = new Consumer[1];

        final Consumer<AlbumExifFootprintHelper.ScanSummary> renderSummary = summary -> {
            if (dismissed[0] || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            content.removeAllViews();
            clusterCards.clear();
            selectedClusterIndex[0] = -1;

            // KPI strip
            LinearLayout kpiRow = new LinearLayout(activity);
            kpiRow.setOrientation(LinearLayout.HORIZONTAL);
            kpiRow.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            kpiRow.addView(createKpiTile(activity, String.valueOf(summary.scannedCount), "已扫描照片", palette, 0));
            kpiRow.addView(createKpiTile(activity, String.valueOf(summary.geotaggedCount), "含 GPS 坐标", palette, dp(activity, 8)));
            kpiRow.addView(createKpiTile(activity, String.valueOf(summary.clusters.size()), "发现足迹区", palette, dp(activity, 8)));
            content.addView(kpiRow);

            if (!summary.hasClusters()) {
                content.addView(buildEmptyStateCard(
                        activity,
                        palette,
                        summary.scannedCount,
                        callback,
                        () -> {
                            if (startAutoScanRef[0] != null) {
                                startAutoScanRef[0].run();
                            }
                        },
                        uris -> {
                            if (manualUriConsumerRef[0] != null) {
                                manualUriConsumerRef[0].accept(uris);
                            }
                        }
                ));
                return;
            }

            // Interactive map preview card using RouteTopologyCanvasView + real map tiles
            final RouteTopologyHelper.TopologyModel model =
                    AlbumExifFootprintHelper.buildClusterTopologyModel(summary.clusters);
            MaterialCardView mapCard = createGroupedCard(activity, palette, dp(activity, 12));
            LinearLayout mapInner = new LinearLayout(activity);
            mapInner.setOrientation(LinearLayout.VERTICAL);
            mapInner.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12));

            LinearLayout mapHeader = new LinearLayout(activity);
            mapHeader.setOrientation(LinearLayout.HORIZONTAL);
            mapHeader.setGravity(Gravity.CENTER_VERTICAL);
            TextView tvMapTitle = new TextView(activity);
            tvMapTitle.setText("足迹分布预览");
            tvMapTitle.setTextSize(13.5f);
            tvMapTitle.setTypeface(null, Typeface.BOLD);
            tvMapTitle.setTextColor(palette.textPrimary);
            tvMapTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mapHeader.addView(tvMapTitle);

            TextView tvMapSpan = new TextView(activity);
            tvMapSpan.setText(model.spanBadgeText.isEmpty()
                    ? (summary.clusters.size() + " 处聚类")
                    : model.spanBadgeText);
            tvMapSpan.setTextSize(11.5f);
            tvMapSpan.setTextColor(readableAccent);
            tvMapSpan.setTypeface(null, Typeface.BOLD);
            mapHeader.addView(tvMapSpan);
            mapInner.addView(mapHeader);

            RouteTopologyCanvasView mapCanvas = new RouteTopologyCanvasView(activity);
            LinearLayout.LayoutParams canvasLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 200));
            canvasLp.topMargin = dp(activity, 8);
            mapCanvas.setLayoutParams(canvasLp);
            mapCanvas.setTopologyModel(model, palette);
            mapInner.addView(mapCanvas);

            TextView tvMapHint = new TextView(activity);
            tvMapHint.setText("轻触地图节点可定位对应足迹聚类，再批量识图或导入手帐");
            tvMapHint.setTextSize(11.5f);
            tvMapHint.setTextColor(palette.textSecondary);
            LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hintLp.topMargin = dp(activity, 8);
            tvMapHint.setLayoutParams(hintLp);
            mapInner.addView(tvMapHint);

            mapCard.addView(mapInner);
            content.addView(mapCard);

            // RouteTopologyCanvasView loads map tiles automatically inside setTopologyModel()!

            TextView tvClusterHeading = new TextView(activity);
            tvClusterHeading.setText("发现的巡礼 / 旅行足迹（按时间倒序）");
            tvClusterHeading.setTextSize(12.5f);
            tvClusterHeading.setTypeface(null, Typeface.BOLD);
            tvClusterHeading.setTextColor(palette.textSecondary);
            LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            headingLp.topMargin = dp(activity, 14);
            headingLp.bottomMargin = dp(activity, 6);
            tvClusterHeading.setLayoutParams(headingLp);
            content.addView(tvClusterHeading);

            for (int i = 0; i < summary.clusters.size(); i++) {
                final int idx = i;
                final AlbumExifFootprintHelper.FootprintCluster cluster = summary.clusters.get(i);
                MaterialCardView card = buildClusterCard(
                        activity,
                        idx,
                        cluster,
                        palette,
                        dialog,
                        worker,
                        mainHandler,
                        dismissed,
                        callback
                );
                clusterCards.add(card);
                card.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    selectedClusterIndex[0] = idx;
                    mapCanvas.setSelectedNodeIndex(idx);
                    tvMapHint.setText(String.format(
                            Locale.CHINA,
                            "已选中 #%d %s · %d 张实拍 · %s",
                            idx + 1,
                            cluster.regionLabel,
                            cluster.getPhotoCount(),
                            cluster.dateSpanLabel
                    ));
                    highlightClusterCards(clusterCards, idx, palette, activity);
                });
                content.addView(card);
            }

            mapCanvas.setOnNodeSelectedListener((nodeIndex, node) -> {
                if (nodeIndex < 0 || nodeIndex >= summary.clusters.size()) {
                    return;
                }
                selectedClusterIndex[0] = nodeIndex;
                AlbumExifFootprintHelper.FootprintCluster target = summary.clusters.get(nodeIndex);
                tvMapHint.setText(String.format(
                        Locale.CHINA,
                        "已选中 #%d %s · %d 张实拍 · %s",
                        nodeIndex + 1,
                        target.regionLabel,
                        target.getPhotoCount(),
                        target.dateSpanLabel
                ));
                highlightClusterCards(clusterCards, nodeIndex, palette, activity);
                if (nodeIndex < clusterCards.size()) {
                    View targetCard = clusterCards.get(nodeIndex);
                    scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, targetCard.getTop() - dp(activity, 12))));
                }
            });
        };

        final Consumer<List<Uri>> manualUriConsumer = pickedUris -> {
            if (pickedUris == null || pickedUris.isEmpty()) {
                return;
            }
            runManualUriScan(activity, pickedUris, worker, mainHandler, dismissed, content, palette, renderSummary);
        };
        manualUriConsumerRef[0] = manualUriConsumer;

        btnManualPick.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (callback != null) {
                callback.onPickManualPhotos(manualUriConsumer);
            }
        });

        startAutoScanRef[0] = () -> {
            if (dismissed[0] || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            if (!RecentScreenshotDetector.hasReadMediaPermission(activity)) {
                content.removeAllViews();
                content.addView(buildPermissionCard(
                        activity,
                        palette,
                        callback,
                        () -> {
                            if (startAutoScanRef[0] != null) {
                                startAutoScanRef[0].run();
                            }
                        },
                        manualUriConsumer
                ));
                return;
            }
            showScanningState(activity, content, palette, "正在本机读取最近 120 张照片 EXIF 坐标…");
            final Context appContext = activity.getApplicationContext();
            try {
                worker.execute(() -> {
                    AlbumExifFootprintHelper.ScanSummary scanned =
                            AlbumExifFootprintHelper.scanRecentMediaStorePhotos(
                                    appContext,
                                    AlbumExifFootprintHelper.DEFAULT_MAX_SCAN_ITEMS,
                                    (done, total, found) -> mainHandler.post(() -> {
                                        if (!dismissed[0]) {
                                            updateScanningProgress(content, done, total, found);
                                        }
                                    })
                            );
                    mainHandler.post(() -> renderSummary.accept(scanned));
                });
            } catch (Throwable ignored) {
                renderSummary.accept(new AlbumExifFootprintHelper.ScanSummary(0, 0, null, false));
            }
        };

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
        dialog.show();

        if (presetSummary != null) {
            renderSummary.accept(presetSummary);
        } else {
            startAutoScanRef[0].run();
        }
        return dialog;
    }

    private static void runManualUriScan(
            @NonNull AppCompatActivity activity,
            @NonNull List<Uri> pickedUris,
            @NonNull ExecutorService worker,
            @NonNull Handler mainHandler,
            @NonNull boolean[] dismissed,
            @NonNull LinearLayout content,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable Consumer<AlbumExifFootprintHelper.ScanSummary> renderSummary
    ) {
        if (renderSummary == null || dismissed[0]) {
            return;
        }
        showScanningState(activity, content, palette, "正在解析所选 " + pickedUris.size() + " 张照片的本地 EXIF 坐标…");
        final Context appContext = activity.getApplicationContext();
        try {
            worker.execute(() -> {
                AlbumExifFootprintHelper.ScanSummary summary =
                        AlbumExifFootprintHelper.scanExplicitUris(
                                appContext,
                                pickedUris,
                                (done, total, found) -> mainHandler.post(() -> {
                                    if (!dismissed[0]) {
                                        updateScanningProgress(content, done, total, found);
                                    }
                                })
                        );
                mainHandler.post(() -> renderSummary.accept(summary));
            });
        } catch (Throwable ignored) {
            renderSummary.accept(new AlbumExifFootprintHelper.ScanSummary(0, 0, null, true));
        }
    }

    private static void showScanningState(
            @NonNull AppCompatActivity activity,
            @NonNull LinearLayout content,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String statusText
    ) {
        content.removeAllViews();
        MaterialCardView card = createGroupedCard(activity, palette, dp(activity, 4));
        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(activity, 20), dp(activity, 26), dp(activity, 20), dp(activity, 26));

        ProgressBar pb = new ProgressBar(activity);
        pb.setIndeterminateTintList(ColorStateList.valueOf(palette.primary));
        inner.addView(pb);

        TextView tvStatus = new TextView(activity);
        tvStatus.setTag("exif_scan_status");
        tvStatus.setText(statusText);
        tvStatus.setTextSize(14f);
        tvStatus.setTypeface(null, Typeface.BOLD);
        tvStatus.setTextColor(palette.textPrimary);
        tvStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(activity, 12);
        tvStatus.setLayoutParams(sLp);
        inner.addView(tvStatus);

        TextView tvPrivacy = new TextView(activity);
        tvPrivacy.setText("全部解析均在手机本地完成，不会向云端发送相册照片");
        tvPrivacy.setTextSize(12f);
        tvPrivacy.setTextColor(palette.textSecondary);
        tvPrivacy.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(activity, 5);
        tvPrivacy.setLayoutParams(pLp);
        inner.addView(tvPrivacy);

        card.addView(inner);
        content.addView(card);
    }

    private static void updateScanningProgress(
            @NonNull LinearLayout content,
            int done,
            int total,
            int found
    ) {
        View foundView = content.findViewWithTag("exif_scan_status");
        if (foundView instanceof TextView) {
            ((TextView) foundView).setText(String.format(
                    Locale.CHINA,
                    "本地扫描中 %d / %d 张 · 已发现 %d 张带定位照片",
                    done,
                    Math.max(done, total),
                    found
            ));
        }
    }

    @NonNull
    private static MaterialCardView buildPermissionCard(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable Callback callback,
            @NonNull Runnable retryAutoScan,
            @NonNull Consumer<List<Uri>> manualUriConsumer
    ) {
        MaterialCardView card = createGroupedCard(activity, palette, dp(activity, 4));
        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 16), dp(activity, 18), dp(activity, 16), dp(activity, 18));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("需要本地相册与位置 EXIF 读取权限");
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        inner.addView(tvTitle);

        TextView tvDesc = new TextView(activity);
        tvDesc.setText("巡礼相机会在手机本地读取最近照片的经纬度 EXIF 并按城市/片区聚类，方便一键批量识图或补录手帐，扫描过程绝不上传原图。");
        tvDesc.setTextSize(13f);
        tvDesc.setTextColor(palette.textBody);
        tvDesc.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(activity, 6);
        tvDesc.setLayoutParams(dLp);
        inner.addView(tvDesc);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(activity, 14);
        actions.setLayoutParams(aLp);

        MaterialButton btnGrant = createPrimaryButton(activity, "授权扫描相册", palette);
        btnGrant.setLayoutParams(new LinearLayout.LayoutParams(0, dp(activity, 42), 1f));
        btnGrant.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (callback != null) {
                callback.onRequestScanPermission(retryAutoScan);
            }
        });
        actions.addView(btnGrant);

        MaterialButton btnManual = createSoftPillButton(activity, "手选多图扫描", palette);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
        mLp.setMarginStart(dp(activity, 8));
        btnManual.setLayoutParams(mLp);
        btnManual.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (callback != null) {
                callback.onPickManualPhotos(manualUriConsumer);
            }
        });
        actions.addView(btnManual);

        inner.addView(actions);
        card.addView(inner);
        return card;
    }

    @NonNull
    private static MaterialCardView buildEmptyStateCard(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            int scannedCount,
            @Nullable Callback callback,
            @NonNull Runnable retryAutoScan,
            @NonNull Consumer<List<Uri>> manualUriConsumer
    ) {
        MaterialCardView card = createGroupedCard(activity, palette, dp(activity, 12));
        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 16), dp(activity, 18), dp(activity, 16), dp(activity, 18));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(scannedCount > 0 ? "最近照片暂未包含 GPS 定位信息" : "暂未读取到可扫描的照片");
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        inner.addView(tvTitle);

        boolean missingMediaLocation = AlbumExifFootprintHelper.needsMediaLocationPermission(activity);
        TextView tvBody = new TextView(activity);
        tvBody.setText(missingMediaLocation
                ? "检测到系统尚未授予「读取媒体位置信息」权限，Android 会自动抹除相册 EXIF 经纬度。点击下方按钮补充授权，或直接手动挑选带定位原图。"
                : "常见于截屏、微信保存图或关闭了相机定位水印的照片。你可以手动挑选相机原图，或重新扫描最新相册。");
        tvBody.setTextSize(12.5f);
        tvBody.setTextColor(palette.textSecondary);
        tvBody.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(activity, 6);
        tvBody.setLayoutParams(bLp);
        inner.addView(tvBody);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(activity, 14);
        actions.setLayoutParams(aLp);

        MaterialButton btnPrimary = createPrimaryButton(
                activity,
                missingMediaLocation ? "补充定位 EXIF 权限" : "手动选择照片",
                palette
        );
        btnPrimary.setLayoutParams(new LinearLayout.LayoutParams(0, dp(activity, 40), 1f));
        btnPrimary.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (callback != null) {
                if (missingMediaLocation) {
                    callback.onRequestScanPermission(retryAutoScan);
                } else {
                    callback.onPickManualPhotos(manualUriConsumer);
                }
            }
        });
        actions.addView(btnPrimary);

        MaterialButton btnRetry = createSoftPillButton(activity, "重新扫描", palette);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 40));
        rLp.setMarginStart(dp(activity, 8));
        btnRetry.setLayoutParams(rLp);
        btnRetry.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            retryAutoScan.run();
        });
        actions.addView(btnRetry);

        inner.addView(actions);
        card.addView(inner);
        return card;
    }

    @NonNull
    private static MaterialCardView buildClusterCard(
            @NonNull AppCompatActivity activity,
            int index,
            @NonNull AlbumExifFootprintHelper.FootprintCluster cluster,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull BottomSheetDialog dialog,
            @NonNull ExecutorService worker,
            @NonNull Handler mainHandler,
            @NonNull boolean[] dismissed,
            @Nullable Callback callback
    ) {
        MaterialCardView card = createGroupedCard(activity, palette, dp(activity, 8));
        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

        // Top meta line: #index + Region Label + photo count pill
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvIndex = createPillBadge(
                activity,
                "#" + (index + 1),
                palette.softPrimaryBg,
                withAlpha(palette.primary, palette.isDark ? 120 : 84),
                readableAccent(palette)
        );
        head.addView(tvIndex);

        TextView tvRegion = new TextView(activity);
        tvRegion.setText(cluster.regionLabel);
        tvRegion.setTextSize(15f);
        tvRegion.setTypeface(null, Typeface.BOLD);
        tvRegion.setTextColor(palette.textPrimary);
        tvRegion.setSingleLine(true);
        tvRegion.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams regLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        regLp.setMarginStart(dp(activity, 8));
        tvRegion.setLayoutParams(regLp);
        head.addView(tvRegion);

        TextView tvCount = createPillBadge(
                activity,
                cluster.getPhotoCount() + " 张实拍",
                palette.surfaceElevated,
                palette.stroke,
                palette.textSecondary
        );
        LinearLayout.LayoutParams cntLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cntLp.setMarginStart(dp(activity, 6));
        tvCount.setLayoutParams(cntLp);
        head.addView(tvCount);
        inner.addView(head);

        // Date span + coordinates subtitle
        TextView tvMeta = new TextView(activity);
        tvMeta.setText(String.format(
                Locale.US,
                "%s  ·  %.4f, %.4f",
                cluster.dateSpanLabel,
                cluster.centroidLat,
                cluster.centroidLng
        ));
        tvMeta.setTextSize(11.5f);
        tvMeta.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(activity, 5);
        tvMeta.setLayoutParams(metaLp);
        inner.addView(tvMeta);

        // Local thumbnail strip (up to 6 photos, loaded strictly from local URI)
        HorizontalScrollView thumbScroll = new HorizontalScrollView(activity);
        thumbScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = dp(activity, 10);
        thumbScroll.setLayoutParams(tsLp);

        LinearLayout thumbRow = new LinearLayout(activity);
        thumbRow.setOrientation(LinearLayout.HORIZONTAL);
        int previewCount = Math.min(cluster.photos.size(), AlbumExifFootprintHelper.MAX_CLUSTER_IMPORT_PHOTOS);
        int thumbSize = dp(activity, 58);
        int cornerPx = dp(activity, 12);
        for (int i = 0; i < previewCount; i++) {
            AlbumExifFootprintHelper.ScannedPhoto photo = cluster.photos.get(i);
            ImageView iv = new ImageView(activity);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(thumbSize, thumbSize);
            if (i > 0) {
                ivLp.setMarginStart(dp(activity, 6));
            }
            iv.setLayoutParams(ivLp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable placeholderBg = new GradientDrawable();
            placeholderBg.setCornerRadius(cornerPx);
            placeholderBg.setColor(palette.surfaceElevated);
            placeholderBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
            iv.setBackground(placeholderBg);
            iv.setContentDescription(cluster.regionLabel + " 实拍缩略图");
            if (!photo.uriString.isEmpty()) {
                try {
                    Glide.with(activity)
                            .load(Uri.parse(photo.uriString))
                            .transform(new CenterCrop(), new RoundedCorners(cornerPx))
                            .into(iv);
                } catch (Throwable ignored) {
                    // Leave soft placeholder surface
                }
            }
            thumbRow.addView(iv);
        }
        thumbScroll.addView(thumbRow);
        inner.addView(thumbScroll);

        // Action row: 1 Primary CTA (Batch Identify) + 1 Secondary Soft Pill (Quick Diary Import)
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(activity, 11);
        actions.setLayoutParams(actLp);

        int batchCount = Math.min(cluster.getPhotoCount(), BatchIdentifyQueueHelper.MAX_BATCH_SIZE);
        MaterialButton btnBatch = createPrimaryButton(
                activity,
                "批量识图（" + batchCount + " 张）",
                palette
        );
        btnBatch.setLayoutParams(new LinearLayout.LayoutParams(0, dp(activity, 38), 1.15f));
        btnBatch.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            List<Uri> uris = AlbumExifFootprintHelper.collectBatchUris(
                    cluster,
                    BatchIdentifyQueueHelper.MAX_BATCH_SIZE
            );
            dialog.dismiss();
            if (callback != null && !uris.isEmpty()) {
                callback.onSendToBatchIdentify(uris, cluster.regionLabel);
            }
        });
        actions.addView(btnBatch);

        MaterialButton btnImport = createSoftPillButton(activity, "导入手帐", palette);
        LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(0, dp(activity, 38), 0.85f);
        impLp.setMarginStart(dp(activity, 8));
        btnImport.setLayoutParams(impLp);
        btnImport.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            btnImport.setEnabled(false);
            btnImport.setText("导入中…");
            final Context appContext = activity.getApplicationContext();
            try {
                worker.execute(() -> {
                    int imported = AlbumExifFootprintHelper.importClusterToDiary(
                            appContext,
                            cluster,
                            AlbumExifFootprintHelper.MAX_CLUSTER_IMPORT_PHOTOS
                    );
                    mainHandler.post(() -> {
                        if (dismissed[0] || activity.isFinishing() || activity.isDestroyed()) {
                            return;
                        }
                        btnImport.setEnabled(true);
                        btnImport.setText(imported > 0 ? ("已导入 " + imported + " 条") : "已存在手帐");
                        if (imported > 0) {
                            UiMotionHelper.confirm(btnImport);
                            if (callback != null) {
                                callback.onImportedToDiary(imported, cluster.regionLabel);
                            }
                        }
                    });
                });
            } catch (Throwable ignored) {
                btnImport.setEnabled(true);
                btnImport.setText("导入手帐");
            }
        });
        actions.addView(btnImport);

        inner.addView(actions);
        card.addView(inner);
        return card;
    }

    private static void highlightClusterCards(
            @NonNull List<MaterialCardView> cards,
            int selectedIndex,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Context context
    ) {
        int strokeNormal = Math.max(1, dp(context, 1));
        int strokeSelected = Math.max(2, dp(context, 2));
        for (int i = 0; i < cards.size(); i++) {
            MaterialCardView card = cards.get(i);
            boolean selected = (i == selectedIndex);
            card.setStrokeColor(selected ? palette.primary : palette.stroke);
            card.setStrokeWidth(selected ? strokeSelected : strokeNormal);
        }
    }

    @NonNull
    private static LinearLayout createKpiTile(
            @NonNull Context context,
            @NonNull String value,
            @NonNull String label,
            @NonNull AppThemeStyler.Palette palette,
            int marginStartPx
    ) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(marginStartPx);
        tile.setLayoutParams(lp);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        tile.setBackground(bg);

        TextView tvVal = new TextView(context);
        tvVal.setText(value);
        tvVal.setTextSize(17f);
        tvVal.setTypeface(null, Typeface.BOLD);
        tvVal.setTextColor(readableAccent(palette));
        tvVal.setIncludeFontPadding(false);
        tile.addView(tvVal);

        TextView tvLab = new TextView(context);
        tvLab.setText(label);
        tvLab.setTextSize(11f);
        tvLab.setTextColor(palette.textSecondary);
        tvLab.setIncludeFontPadding(false);
        LinearLayout.LayoutParams labLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labLp.topMargin = dp(context, 3);
        tvLab.setLayoutParams(labLp);
        tile.addView(tvLab);
        return tile;
    }

    @NonNull
    private static MaterialCardView createGroupedCard(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            int topMarginPx
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        card.setCardBackgroundColor(palette.surface);
        card.setRadius(dp(context, 20));
        card.setCardElevation(0f);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(Math.max(1, dp(context, 1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMarginPx;
        card.setLayoutParams(lp);
        return card;
    }

    @NonNull
    private static TextView createPillBadge(
            @NonNull Context context,
            @NonNull String text,
            int bgColor,
            int strokeColor,
            int textColor
    ) {
        TextView badge = new TextView(context);
        badge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        badge.setText(text);
        badge.setTextSize(10.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setIncludeFontPadding(false);
        badge.setSingleLine(true);
        badge.setTextColor(textColor);
        badge.setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 999));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(context, 1)), strokeColor);
        badge.setBackground(bg);
        return badge;
    }

    @NonNull
    private static MaterialButton createPrimaryButton(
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

    @NonNull
    private static MaterialButton createSoftPillButton(
            @NonNull Context context,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextSize(12f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(dp(context, 34));
        btn.setMinimumHeight(dp(context, 34));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(context, 11), dp(context, 5), dp(context, 11), dp(context, 5));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btn.setTextColor(readableAccent(palette));
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 105 : 70)));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static int readableAccent(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
