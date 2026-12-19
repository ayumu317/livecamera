package com.example.livecamera;

import static com.example.livecamera.PilgrimSheetUiKit.*;
import static com.example.livecamera.PilgrimV01Sheets.TAG_DRAFT_CONFLICT_OVERWRITE;
import static com.example.livecamera.PilgrimV01Sheets.TAG_DRAFT_CONFLICT_USE_CLOUD;
import static com.example.livecamera.PilgrimV01Sheets.TAG_DRAFT_SYNC_CLOUD_BUTTON;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREVIEW_CURRENT_LOCATION_OPT_IN;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREVIEW_DROP_ACCEPT_BUTTON;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREVIEW_DROP_KEEP_BUTTON;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREVIEW_RESULT_CONTAINER;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREVIEW_RUN_BUTTON;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * Section 3: Cloud Drafts, 409 Conflict Compare, Cross-Work Merge & Route Preview Sheet.
 */
final class PilgrimRouteDraftSheet {

    private static final int[] QUICK_REMAINING_MINUTES = {90, 120, 180, 240};
    private static final int[] QUICK_DEPART_OFFSET_MINUTES = {0, 30, 60};
    private static final String[] QUICK_DEPART_OFFSET_LABELS = {"现在", "30分后", "1小时后"};

    private PilgrimRouteDraftSheet() {
    }

    static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @NonNull PilgrimV01Sheets.RouteDraftCallback callback
    ) {
        TourAuthSession authSession = new TourAuthSession(activity);
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        showRouteDraftAndMergeSheet(
                activity,
                store,
                appUserId,
                currentDraft,
                allDrafts,
                null,
                new TourAgentApiClient(activity),
                authCred,
                callback
        );
    }

    static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull PilgrimV01Sheets.RouteDraftCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final TourAgentModels.AgentContextSnapshot ctx = contextSnapshot == null
                ? TourAgentModels.AgentContextSnapshot.empty()
                : contextSnapshot;
        final boolean isLoggedIn = authCred != null && !authCred.trim().isEmpty();
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final List<PilgrimAssistantStore.WorkRouteDraft> draftList = new ArrayList<>();
        if (allDrafts != null) {
            for (PilgrimAssistantStore.WorkRouteDraft d : allDrafts) {
                if (d != null) upsertDraft(draftList, d, false);
            }
        } else {
            for (PilgrimAssistantStore.WorkRouteDraft d : store.loadDrafts(appUserId)) {
                if (d != null) upsertDraft(draftList, d, false);
            }
        }
        if (currentDraft != null) {
            upsertDraft(draftList, currentDraft, true);
        }

        final PilgrimAssistantStore.WorkRouteDraft[] activeRef = {
                currentDraft != null ? currentDraft : (draftList.isEmpty() ? null : draftList.get(0))
        };
        final boolean[] mergePickerExpanded = {false};
        final boolean[] optInCurrentLocation = {
                activeRef[0] != null
                        && PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(activeRef[0].departureMode)
        };
        final boolean[] limitReturnDeadline = {true};
        final int[] selectedDepartOffsetIdx = {0};
        final TourAgentModels.RoutePreviewResult[] lastPreviewResult = {null};
        final String[] lastPreviewOfflineNotice = {""};
        final Set<String> checkedUnverifiedNames = new LinkedHashSet<>();

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "巡礼路线草稿",
                "核对站点 → 试排时间轴 → 确认写入正式行程"
        );
        root.setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 20), dp(activity, 16));
        if (root.getChildCount() >= 3) {
            View subView = root.getChildAt(2);
            ViewGroup.LayoutParams rawSubLp = subView.getLayoutParams();
            if (rawSubLp instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) rawSubLp).bottomMargin = dp(activity, 10);
                subView.setLayoutParams(rawSubLp);
            }
        }
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Sticky Bottom Action Bar: the ONLY solid primary filled CTA in this BottomSheet
        LinearLayout stickyFooter = new LinearLayout(activity);
        stickyFooter.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sfLp.topMargin = dp(activity, 6);
        stickyFooter.setLayoutParams(sfLp);

        View footerDivider = new View(activity);
        footerDivider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 120 : 155));
        LinearLayout.LayoutParams fdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
        fdLp.bottomMargin = dp(activity, 10);
        stickyFooter.addView(footerDivider, fdLp);

        final MaterialButton btnConfirmPlan = new MaterialButton(activity);
        btnConfirmPlan.setText("生成行程确认提案（确认后写入正式行程）");
        btnConfirmPlan.setAllCaps(false);
        btnConfirmPlan.setTextSize(14.5f);
        btnConfirmPlan.setTypeface(null, Typeface.BOLD);
        btnConfirmPlan.setCornerRadius(dp(activity, 16));
        btnConfirmPlan.setInsetTop(0);
        btnConfirmPlan.setInsetBottom(0);
        btnConfirmPlan.setMinHeight(dp(activity, 48));
        btnConfirmPlan.setMinimumHeight(dp(activity, 48));
        AppThemeStyler.stylePrimaryFilledButton(btnConfirmPlan, palette);
        UiMotionHelper.attachSpringPress(btnConfirmPlan);
        stickyFooter.addView(btnConfirmPlan, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvConfirmCaption = new TextView(activity);
        tvConfirmCaption.setText("仅生成预览提案，确认后才会写入正式行程");
        tvConfirmCaption.setTextColor(palette.textSecondary);
        tvConfirmCaption.setTextSize(11.5f);
        tvConfirmCaption.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = dp(activity, 5);
        stickyFooter.addView(tvConfirmCaption, capLp);

        root.addView(stickyFooter);

        final Runnable[] renderRef = new Runnable[1];

        // Auto-sync cloud drafts when logged in (graceful silent fallback when unswitched/offline)
        if (isLoggedIn && apiClient != null) {
            apiClient.listDrafts(authCred, new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
                @Override
                public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> cloudDrafts) {
                    MAIN_HANDLER.post(() -> {
                        if (isActivityUnavailable(activity) || !dialog.isShowing() || cloudDrafts.isEmpty()) {
                            return;
                        }
                        boolean updatedAny = mergePulledCloudDrafts(
                                store, appUserId, draftList, activeRef, cloudDrafts, false);
                        if (updatedAny && renderRef[0] != null) {
                            renderRef[0].run();
                        }
                    });
                }

                @Override
                public void onFailure(@NonNull Exception error) {
                    // Online Sites may not have switched yet; silently retain local drafts.
                }
            });
        }

        renderRef[0] = () -> {
            content.removeAllViews();
            final PilgrimAssistantStore.WorkRouteDraft active = activeRef[0];

            // Compact multi-work draft switcher (soft-tinted chips, only when 2+ drafts exist)
            if (draftList.size() > 1) {
                HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
                tabScroll.setHorizontalScrollBarEnabled(false);
                LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tsLp.bottomMargin = dp(activity, 8);
                tabScroll.setLayoutParams(tsLp);

                LinearLayout tabRow = new LinearLayout(activity);
                tabRow.setOrientation(LinearLayout.HORIZONTAL);
                for (PilgrimAssistantStore.WorkRouteDraft item : draftList) {
                    boolean selected = active != null && item.draftKey.equals(active.draftKey);
                    String revTag = item.isCloudSynced() ? (" · v" + item.cloudRevision) : "";
                    TextView chip = createSelectableChip(
                            activity,
                            palette,
                            item.workName + " · " + item.activeStops.size() + "站" + revTag,
                            selected
                    );
                    LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cLp.setMarginEnd(dp(activity, 6));
                    chip.setLayoutParams(cLp);
                    chip.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        activeRef[0] = item;
                        optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(item.departureMode);
                        mergePickerExpanded[0] = false;
                        lastPreviewResult[0] = null;
                        lastPreviewOfflineNotice[0] = "";
                        checkedUnverifiedNames.clear();
                        renderRef[0].run();
                    });
                    tabRow.addView(chip);
                }
                tabScroll.addView(tabRow);
                content.addView(tabScroll);
            }

            if (active == null) {
                content.addView(createInfoBanner(
                        activity,
                        palette,
                        "暂无可编辑的路线草稿。请先选择一部作品生成路线建议，再回到此处排序或合并。"
                ));
                btnConfirmPlan.setEnabled(false);
                return;
            }

            // Keep origin state single-source-of-truth with active draft
            optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(active.departureMode);

            boolean canConfirm = !active.activeStops.isEmpty();
            btnConfirmPlan.setEnabled(canConfirm);
            btnConfirmPlan.setOnClickListener(v -> {
                PilgrimAssistantStore.WorkRouteDraft latest = activeRef[0];
                if (latest == null || latest.activeStops.isEmpty()) {
                    Toast.makeText(activity, "请先保留至少 1 个主路线站点", Toast.LENGTH_SHORT).show();
                    return;
                }
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onRequestConfirmSaveToPlan(latest);
            });

            // Helper to commit & notify draft update
            final PilgrimV01Sheets.DraftConsumer applyUpdate = updated -> {
                activeRef[0] = updated;
                optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(updated.departureMode);
                upsertDraft(draftList, updated, false);
                store.saveDraft(appUserId, updated);
                callback.onDraftUpdated(updated);
                renderRef[0].run();
            };

            // Compact 1-Row Inline Cloud Sync Strip (soft/outlined pills, NEVER heavy solid-blue)
            if (isLoggedIn && apiClient != null) {
                MaterialCardView cloudStrip = createTintedCard(
                        activity,
                        palette.surfaceElevated,
                        palette.stroke,
                        14
                );
                LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clLp.bottomMargin = dp(activity, 12);
                cloudStrip.setLayoutParams(clLp);

                LinearLayout cloudRow = new LinearLayout(activity);
                cloudRow.setOrientation(LinearLayout.HORIZONTAL);
                cloudRow.setGravity(Gravity.CENTER_VERTICAL);
                cloudRow.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 10), dp(activity, 7));

                View statusDot = new View(activity);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(active.isCloudSynced() ? emeraldTextColor(palette) : amberTextColor(palette));
                statusDot.setBackground(dotBg);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(activity, 7), dp(activity, 7));
                dotLp.setMarginEnd(dp(activity, 8));
                cloudRow.addView(statusDot, dotLp);

                TextView tvCloudStatus = new TextView(activity);
                tvCloudStatus.setText(active.isCloudSynced()
                        ? "云端草稿 · 第 " + active.cloudRevision + " 版"
                        : "本机草稿 · 未同步");
                tvCloudStatus.setTextColor(active.isCloudSynced() ? emeraldTextColor(palette) : palette.textPrimary);
                tvCloudStatus.setTextSize(12.5f);
                tvCloudStatus.setTypeface(null, Typeface.BOLD);
                tvCloudStatus.setSingleLine(true);
                tvCloudStatus.setEllipsize(TextUtils.TruncateAt.END);
                cloudRow.addView(tvCloudStatus, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final TextView btnPullCloud = createInlineStripPill(
                        activity,
                        palette,
                        "拉取云端",
                        false
                );
                LinearLayout.LayoutParams pullLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pullLp.setMarginStart(dp(activity, 6));
                btnPullCloud.setLayoutParams(pullLp);
                btnPullCloud.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    btnPullCloud.setEnabled(false);
                    btnPullCloud.setText("拉取中…");
                    apiClient.listDrafts(authCred, new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
                        @Override
                        public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> cloudDrafts) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnPullCloud.setEnabled(true);
                                btnPullCloud.setText("拉取云端");
                                if (cloudDrafts.isEmpty()) {
                                    Toast.makeText(activity, "云端暂无可拉取的草稿", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                boolean updated = mergePulledCloudDrafts(
                                        store, appUserId, draftList, activeRef, cloudDrafts, true);
                                if (updated) {
                                    Toast.makeText(activity, "已拉取最新云端草稿", Toast.LENGTH_SHORT).show();
                                    renderRef[0].run();
                                } else {
                                    Toast.makeText(activity, "当前已是最新云端版本", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnPullCloud.setEnabled(true);
                                btnPullCloud.setText("拉取云端");
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "暂无法拉取云端草稿"),
                                        Toast.LENGTH_SHORT
                                ).show();
                            });
                        }
                    });
                });
                cloudRow.addView(btnPullCloud);

                final String syncLabel = active.isCloudSynced() ? "同步修改" : "同步云端";
                final TextView btnSyncCloud = createInlineStripPill(
                        activity,
                        palette,
                        syncLabel,
                        true
                );
                btnSyncCloud.setTag(TAG_DRAFT_SYNC_CLOUD_BUTTON);
                btnSyncCloud.setContentDescription(TAG_DRAFT_SYNC_CLOUD_BUTTON);
                LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bsLp.setMarginStart(dp(activity, 6));
                btnSyncCloud.setLayoutParams(bsLp);
                btnSyncCloud.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    btnSyncCloud.setEnabled(false);
                    btnSyncCloud.setText("同步中…");
                    saveDraftToCloudWithConflictHandling(
                            activity,
                            palette,
                            apiClient,
                            authCred,
                            active,
                            ctx,
                            syncedDraft -> applyUpdate.accept(syncedDraft),
                            () -> {
                                if (!isActivityUnavailable(activity) && dialog.isShowing()) {
                                    btnSyncCloud.setEnabled(true);
                                    btnSyncCloud.setText(syncLabel);
                                }
                            }
                    );
                });
                cloudRow.addView(btnSyncCloud);
                cloudStrip.addView(cloudRow);
                content.addView(cloudStrip);
            }

            // =========================================================
            // Step ① 路线站点 (Immediately visible above the fold!)
            // =========================================================
            int estimatedTotal = active.estimateTotalMinutes();
            boolean overBudget = limitReturnDeadline[0] && estimatedTotal > active.remainingMinutes;

            LinearLayout step1Header = new LinearLayout(activity);
            step1Header.setOrientation(LinearLayout.HORIZONTAL);
            step1Header.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams s1hLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            s1hLp.bottomMargin = dp(activity, 8);
            step1Header.setLayoutParams(s1hLp);

            LinearLayout step1TitleGroup = new LinearLayout(activity);
            step1TitleGroup.setOrientation(LinearLayout.HORIZONTAL);
            step1TitleGroup.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvStep1Title = new TextView(activity);
            tvStep1Title.setText("① 路线站点");
            tvStep1Title.setTextColor(palette.textPrimary);
            tvStep1Title.setTextSize(14.5f);
            tvStep1Title.setTypeface(null, Typeface.BOLD);
            step1TitleGroup.addView(tvStep1Title);

            if (!active.workName.isEmpty()) {
                TextView tvStep1Work = new TextView(activity);
                tvStep1Work.setText(" · " + active.workName);
                tvStep1Work.setTextColor(palette.textSecondary);
                tvStep1Work.setTextSize(12f);
                tvStep1Work.setSingleLine(true);
                tvStep1Work.setEllipsize(TextUtils.TruncateAt.END);
                step1TitleGroup.addView(tvStep1Work, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            step1Header.addView(step1TitleGroup, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvLiveSummary = createPillBadge(
                    activity,
                    active.activeStops.size() + " 站 · 约 " + estimatedTotal + " 分钟",
                    overBudget ? amberTextColor(palette) : accentTextColor(palette),
                    overBudget ? amberBgColor(palette) : palette.softPrimaryBg
            );
            LinearLayout.LayoutParams lsBadgeLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lsBadgeLp.setMarginStart(dp(activity, 8));
            step1Header.addView(tvLiveSummary, lsBadgeLp);
            content.addView(step1Header);

            // Unified 20dp card containing all active stops with crisp hairline dividers
            MaterialCardView stopsCard = createTintedCard(activity, palette.surface, palette.stroke, 20);
            LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            scLp.bottomMargin = dp(activity, 10);
            stopsCard.setLayoutParams(scLp);

            LinearLayout stopsListContainer = new LinearLayout(activity);
            stopsListContainer.setOrientation(LinearLayout.VERTICAL);

            if (active.activeStops.isEmpty()) {
                TextView tvEmptyStops = new TextView(activity);
                tvEmptyStops.setText("当前主路线暂无站点，可从下方备选机位点击加入。");
                tvEmptyStops.setTextColor(palette.textSecondary);
                tvEmptyStops.setTextSize(13f);
                tvEmptyStops.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                stopsListContainer.addView(tvEmptyStops);
            } else {
                for (int i = 0; i < active.activeStops.size(); i++) {
                    if (i > 0) {
                        View divider = new View(activity);
                        divider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
                        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
                        dLp.setMarginStart(dp(activity, 46));
                        dLp.setMarginEnd(dp(activity, 14));
                        stopsListContainer.addView(divider, dLp);
                    }
                    final int index = i;
                    final TourAgentModels.AgentStopItem stop = active.activeStops.get(i);
                    stopsListContainer.addView(createEditableStopRow(
                            activity,
                            palette,
                            index,
                            active.activeStops.size(),
                            active.workName,
                            stop,
                            () -> {
                                if (index <= 0) return;
                                List<TourAgentModels.AgentStopItem> reordered = new ArrayList<>(active.activeStops);
                                TourAgentModels.AgentStopItem cur = reordered.remove(index);
                                reordered.add(index - 1, cur);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        reordered,
                                        active.backupStops
                                ));
                            },
                            () -> {
                                if (index >= active.activeStops.size() - 1) return;
                                List<TourAgentModels.AgentStopItem> reordered = new ArrayList<>(active.activeStops);
                                TourAgentModels.AgentStopItem cur = reordered.remove(index);
                                reordered.add(index + 1, cur);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        reordered,
                                        active.backupStops
                                ));
                            },
                            () -> {
                                List<TourAgentModels.AgentStopItem> remaining = new ArrayList<>(active.activeStops);
                                remaining.remove(index);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        remaining,
                                        active.backupStops
                                ));
                            }
                    ));
                }
            }
            stopsCard.addView(stopsListContainer);
            content.addView(stopsCard);

            // Backup stops section (备选（开放时间待确认）)
            if (!active.backupStops.isEmpty()) {
                MaterialCardView backupCard = createTintedCard(
                        activity, palette.surfaceElevated, palette.stroke, 16);
                LinearLayout.LayoutParams bkCardLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bkCardLp.bottomMargin = dp(activity, 10);
                backupCard.setLayoutParams(bkCardLp);

                LinearLayout backupInner = new LinearLayout(activity);
                backupInner.setOrientation(LinearLayout.VERTICAL);
                backupInner.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 10));

                backupInner.addView(createSectionHeader(
                        activity,
                        palette,
                        PilgrimAssistantStore.BACKUP_UNKNOWN_SECTION_TITLE,
                        active.backupStops.size() + " 站"
                ));

                TextView tvBackupHint = new TextView(activity);
                tvBackupHint.setText("以下机位暂未核实开放时间，默认放入备选池，确认后可随时加入主路线并重排。");
                tvBackupHint.setTextColor(palette.textSecondary);
                tvBackupHint.setTextSize(11.8f);
                LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bhLp.bottomMargin = dp(activity, 6);
                backupInner.addView(tvBackupHint, bhLp);

                for (int i = 0; i < active.backupStops.size(); i++) {
                    if (i > 0) {
                        View bDiv = new View(activity);
                        bDiv.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
                        LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
                        bdLp.topMargin = dp(activity, 6);
                        bdLp.bottomMargin = dp(activity, 6);
                        backupInner.addView(bDiv, bdLp);
                    }
                    final int backupIndex = i;
                    final TourAgentModels.AgentStopItem backupStop = active.backupStops.get(i);

                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(activity, 4), 0, dp(activity, 4));

                    LinearLayout info = new LinearLayout(activity);
                    info.setOrientation(LinearLayout.VERTICAL);

                    TextView tvName = new TextView(activity);
                    tvName.setText(backupStop.name);
                    tvName.setTextColor(palette.textPrimary);
                    tvName.setTextSize(13.5f);
                    tvName.setTypeface(null, Typeface.BOLD);
                    info.addView(tvName);

                    LinearLayout metaRow = new LinearLayout(activity);
                    metaRow.setOrientation(LinearLayout.HORIZONTAL);
                    metaRow.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    mrLp.topMargin = dp(activity, 3);
                    metaRow.setLayoutParams(mrLp);

                    metaRow.addView(createPillBadge(
                            activity,
                            PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                            amberTextColor(palette),
                            amberBgColor(palette)
                    ));

                    TextView tvMeta = new TextView(activity);
                    tvMeta.setText(buildCompactStopTimingText(backupStop));
                    tvMeta.setTextColor(palette.textSecondary);
                    tvMeta.setTextSize(11.5f);
                    LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tmLp.setMarginStart(dp(activity, 6));
                    metaRow.addView(tvMeta, tmLp);
                    info.addView(metaRow);

                    row.addView(info, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView btnPromote = createInlineStripPill(activity, palette, "加入路线", true);
                    LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    prLp.setMarginStart(dp(activity, 8));
                    btnPromote.setLayoutParams(prLp);
                    btnPromote.setOnClickListener(v -> {
                        UiMotionHelper.confirm(v);
                        List<TourAgentModels.AgentStopItem> nextActive = new ArrayList<>(active.activeStops);
                        List<TourAgentModels.AgentStopItem> nextBackup = new ArrayList<>(active.backupStops);
                        TourAgentModels.AgentStopItem promoted = nextBackup.remove(backupIndex);
                        nextActive.add(promoted);
                        checkedUnverifiedNames.add(promoted.name);
                        applyUpdate.accept(copyDraft(
                                active,
                                active.departureMode,
                                active.remainingMinutes,
                                nextActive,
                                nextBackup
                        ));
                    });
                    row.addView(btnPromote);
                    backupInner.addView(row);
                }

                backupCard.addView(backupInner);
                content.addView(backupCard);
            }

            // Collapsible Cross-Work Merge secondary row (tucked cleanly right below stops card)
            PilgrimAssistantStore.CrossWorkMergeRecommendation bestMerge = findBestMergeRecommendation(
                    active, draftList, active.remainingMinutes);
            if (bestMerge != null) {
                content.addView(createCrossWorkMergeCard(
                        activity,
                        palette,
                        bestMerge,
                        active.remainingMinutes,
                        mergePickerExpanded,
                        apiClient,
                        authCred,
                        merged -> {
                            mergePickerExpanded[0] = false;
                            upsertDraft(draftList, merged, true);
                            activeRef[0] = merged;
                            optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(merged.departureMode);
                            store.saveDraft(appUserId, merged);
                            callback.onDraftUpdated(merged);
                            Toast.makeText(activity, "已生成合并试排路线，原作品草稿均已保留", Toast.LENGTH_SHORT).show();
                            renderRef[0].run();
                        }
                ));
            }

            // Reorder existing formal travel plan secondary row if context carries travelPlanId > 0
            if (isLoggedIn && ctx.travelPlanId > 0) {
                MaterialCardView reorderRowCard = createTintedCard(
                        activity, palette.surfaceElevated, palette.stroke, 14);
                LinearLayout.LayoutParams roLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                roLp.bottomMargin = dp(activity, 12);
                reorderRowCard.setLayoutParams(roLp);

                LinearLayout roRow = new LinearLayout(activity);
                roRow.setOrientation(LinearLayout.HORIZONTAL);
                roRow.setGravity(Gravity.CENTER_VERTICAL);
                roRow.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

                TextView tvRo = new TextView(activity);
                tvRo.setText("调整正式行程「"
                        + (ctx.travelPlanTitle.isEmpty() ? ("#" + ctx.travelPlanId) : ctx.travelPlanTitle)
                        + "」站点顺序");
                tvRo.setTextColor(accentTextColor(palette));
                tvRo.setTextSize(13f);
                tvRo.setTypeface(null, Typeface.BOLD);
                tvRo.setSingleLine(true);
                tvRo.setEllipsize(TextUtils.TruncateAt.END);
                roRow.addView(tvRo, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvRoArrow = new TextView(activity);
                tvRoArrow.setText("›");
                tvRoArrow.setTextColor(accentTextColor(palette));
                tvRoArrow.setTextSize(16f);
                tvRoArrow.setTypeface(null, Typeface.BOLD);
                roRow.addView(tvRoArrow);

                reorderRowCard.addView(roRow);
                UiMotionHelper.attachSpringPress(reorderRowCard);
                reorderRowCard.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    callback.onRequestReorderExistingPlan(ctx.travelPlanId, ctx.travelPlanTitle);
                });
                content.addView(reorderRowCard);
            }

            // =========================================================
            // Step ② 时间轴试排 (Deduplicated 3-row controls, zero redundant checkboxes)
            // =========================================================
            content.addView(createSectionHeader(
                    activity,
                    palette,
                    "② 时间轴试排",
                    "最多 " + PilgrimAssistantStore.MAX_ROUTE_PREVIEW_STOPS + " 站"
            ));

            content.addView(createRoutePreviewSectionCard(
                    activity,
                    palette,
                    active,
                    ctx,
                    apiClient,
                    authCred,
                    optInCurrentLocation,
                    limitReturnDeadline,
                    selectedDepartOffsetIdx,
                    checkedUnverifiedNames,
                    lastPreviewResult,
                    lastPreviewOfflineNotice,
                    applyUpdate,
                    renderRef[0]
            ));
        };

        renderRef[0].run();
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static boolean mergePulledCloudDrafts(
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> draftList,
            @NonNull PilgrimAssistantStore.WorkRouteDraft[] activeRef,
            @NonNull List<TourAgentModels.CloudDraft> cloudDrafts,
            boolean adoptNewerRevision
    ) {
        boolean updatedAny = false;
        for (TourAgentModels.CloudDraft cd : cloudDrafts) {
            PilgrimAssistantStore.WorkRouteDraft matchedLocal = findMatchingLocalDraft(draftList, cd);
            if (matchedLocal == null) {
                PilgrimAssistantStore.WorkRouteDraft imported =
                        PilgrimAssistantStore.WorkRouteDraft.fromCloudDraft(cd, null);
                upsertDraft(draftList, imported, false);
                store.saveDraft(appUserId, imported);
                updatedAny = true;
            } else if (matchedLocal.cloudId.isEmpty()) {
                PilgrimAssistantStore.WorkRouteDraft linked =
                        matchedLocal.withCloudSync(cd.id, cd.revision, cd.updatedAt);
                upsertDraft(draftList, linked, false);
                store.saveDraft(appUserId, linked);
                if (activeRef[0] != null && activeRef[0].draftKey.equals(linked.draftKey)) {
                    activeRef[0] = linked;
                }
                updatedAny = true;
            } else if (adoptNewerRevision && cd.revision > matchedLocal.cloudRevision) {
                PilgrimAssistantStore.WorkRouteDraft refreshed =
                        PilgrimAssistantStore.resolveConflictUseCloud(matchedLocal, cd);
                upsertDraft(draftList, refreshed, false);
                store.saveDraft(appUserId, refreshed);
                if (activeRef[0] != null && activeRef[0].draftKey.equals(refreshed.draftKey)) {
                    activeRef[0] = refreshed;
                }
                updatedAny = true;
            }
        }
        if (activeRef[0] == null && !draftList.isEmpty()) {
            activeRef[0] = draftList.get(0);
            updatedAny = true;
        }
        return updatedAny;
    }

    private static void saveDraftToCloudWithConflictHandling(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentApiClient apiClient,
            @NonNull String authCred,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @NonNull PilgrimV01Sheets.DraftConsumer onSynced,
            @NonNull Runnable onFinished
    ) {
        TourAgentModels.CloudDraft outbound = draft.toCloudDraft(ctx);
        if (!draft.isCloudSynced()) {
            apiClient.createDraft(authCred, outbound, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                @Override
                public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                    MAIN_HANDLER.post(() -> {
                        onFinished.run();
                        if (isActivityUnavailable(activity)) return;
                        PilgrimAssistantStore.WorkRouteDraft synced =
                                draft.withCloudSync(result.id, result.revision, result.updatedAt);
                        onSynced.accept(synced);
                        Toast.makeText(activity, "已保存到云端草稿（第 " + result.revision + " 版）", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onFailure(@NonNull Exception error) {
                    MAIN_HANDLER.post(() -> {
                        onFinished.run();
                        if (isActivityUnavailable(activity)) return;
                        if (PilgrimAssistantStore.isRouteMissingOnLegacyServer(error)) {
                            Toast.makeText(activity, "已保存在本机草稿（云端同步服务尚未开启）", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "已保存在本机草稿，云端暂未连接"),
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
                }
            });
            return;
        }

        apiClient.updateDraft(
                authCred,
                draft.cloudId,
                draft.cloudRevision,
                outbound,
                new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                        MAIN_HANDLER.post(() -> {
                            onFinished.run();
                            if (isActivityUnavailable(activity)) return;
                            PilgrimAssistantStore.WorkRouteDraft synced =
                                    draft.withCloudSync(result.id, result.revision, result.updatedAt);
                            onSynced.accept(synced);
                            Toast.makeText(activity, "云端草稿已更新至第 " + result.revision + " 版", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        MAIN_HANDLER.post(() -> {
                            if (isActivityUnavailable(activity)) {
                                onFinished.run();
                                return;
                            }
                            if (error instanceof TourAgentApiClient.SitesApiException
                                    && ((TourAgentApiClient.SitesApiException) error).isConflict()) {
                                // HTTP 409 revision conflict -> fetch latest cloud version and compare!
                                apiClient.getDraft(authCred, draft.cloudId, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                                    @Override
                                    public void onSuccess(@NonNull TourAgentModels.CloudDraft latestCloud) {
                                        MAIN_HANDLER.post(() -> {
                                            onFinished.run();
                                            if (isActivityUnavailable(activity)) return;
                                            showDraftConflictComparisonDialog(
                                                    activity,
                                                    palette,
                                                    apiClient,
                                                    authCred,
                                                    draft,
                                                    latestCloud,
                                                    ctx,
                                                    onSynced
                                            );
                                        });
                                    }

                                    @Override
                                    public void onFailure(@NonNull Exception fetchErr) {
                                        MAIN_HANDLER.post(() -> {
                                            onFinished.run();
                                            if (isActivityUnavailable(activity)) return;
                                            Toast.makeText(
                                                    activity,
                                                    "云端草稿版本已更新，请稍后重新打开草稿面板核对最新版本",
                                                    Toast.LENGTH_LONG
                                            ).show();
                                        });
                                    }
                                });
                                return;
                            }
                            onFinished.run();
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "云端同步暂未成功，本机修改已保留"),
                                    Toast.LENGTH_SHORT
                            ).show();
                        });
                    }
                }
        );
    }

    static void showDraftConflictComparisonDialog(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentApiClient apiClient,
            @NonNull String authCred,
            @NonNull PilgrimAssistantStore.WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @NonNull PilgrimV01Sheets.DraftConsumer onResolved
    ) {
        if (isActivityUnavailable(activity)) return;
        PilgrimAssistantStore.DraftConflictComparison cmp =
                PilgrimAssistantStore.buildDraftConflictComparison(localDraft, latestCloud);

        BottomSheetDialog conflictDialog = new BottomSheetDialog(activity);
        LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "发现草稿版本冲突",
                "云端已有更新版本，请核对两份站点后选择保留方式"
        );
        LinearLayout body = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Local version card
        MaterialCardView localCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 16);
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lcLp.bottomMargin = dp(activity, 10);
        localCard.setLayoutParams(lcLp);
        LinearLayout localInner = new LinearLayout(activity);
        localInner.setOrientation(LinearLayout.VERTICAL);
        localInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        localInner.addView(createPillBadge(
                activity, "本机当前修改 · 基于第 " + Math.max(1, cmp.localRevision) + " 版", palette.primary, palette.softPrimaryBg));
        TextView tvLocalSum = new TextView(activity);
        tvLocalSum.setText(cmp.localSummary);
        tvLocalSum.setTextColor(palette.textPrimary);
        tvLocalSum.setTextSize(13.5f);
        tvLocalSum.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lsLp.topMargin = dp(activity, 8);
        localInner.addView(tvLocalSum, lsLp);
        localCard.addView(localInner);
        body.addView(localCard);

        // Cloud latest card
        MaterialCardView cloudCard = createTintedCard(
                activity, emeraldBgColor(palette), emeraldStrokeColor(palette), 16);
        LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ccLp.bottomMargin = dp(activity, 14);
        cloudCard.setLayoutParams(ccLp);
        LinearLayout cloudInner = new LinearLayout(activity);
        cloudInner.setOrientation(LinearLayout.VERTICAL);
        cloudInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        cloudInner.addView(createPillBadge(
                activity, "云端最新版本 · 第 " + Math.max(1, cmp.cloudRevision) + " 版", emeraldTextColor(palette), palette.surface));
        TextView tvCloudSum = new TextView(activity);
        tvCloudSum.setText(cmp.cloudSummary);
        tvCloudSum.setTextColor(emeraldBodyColor(palette));
        tvCloudSum.setTextSize(13.5f);
        tvCloudSum.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        csLp.topMargin = dp(activity, 8);
        cloudInner.addView(tvCloudSum, csLp);
        cloudCard.addView(cloudInner);
        body.addView(cloudCard);

        // Action 1: 采用云端最新
        MaterialButton btnUseCloud = createOutlinedButton(activity, palette, "采用云端最新");
        btnUseCloud.setTag(TAG_DRAFT_CONFLICT_USE_CLOUD);
        btnUseCloud.setContentDescription(TAG_DRAFT_CONFLICT_USE_CLOUD);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b1Lp.bottomMargin = dp(activity, 8);
        btnUseCloud.setLayoutParams(b1Lp);
        btnUseCloud.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            conflictDialog.dismiss();
            PilgrimAssistantStore.WorkRouteDraft adopted =
                    PilgrimAssistantStore.resolveConflictUseCloud(localDraft, latestCloud);
            onResolved.accept(adopted);
            Toast.makeText(activity, "已采用云端第 " + latestCloud.revision + " 版草稿", Toast.LENGTH_SHORT).show();
        });
        root.addView(btnUseCloud);

        // Action 2: 基于最新版本覆盖保存
        MaterialButton btnOverwrite = createPrimaryButton(activity, palette, "基于最新版本覆盖保存");
        btnOverwrite.setTag(TAG_DRAFT_CONFLICT_OVERWRITE);
        btnOverwrite.setContentDescription(TAG_DRAFT_CONFLICT_OVERWRITE);
        btnOverwrite.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            btnOverwrite.setEnabled(false);
            btnUseCloud.setEnabled(false);
            btnOverwrite.setText("正在覆盖保存…");
            PilgrimAssistantStore.WorkRouteDraft rebased =
                    PilgrimAssistantStore.resolveConflictOverwriteWithLocal(localDraft, latestCloud);
            apiClient.updateDraft(
                    authCred,
                    latestCloud.id,
                    latestCloud.revision,
                    rebased.toCloudDraft(ctx),
                    new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.CloudDraft saved) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                conflictDialog.dismiss();
                                onResolved.accept(rebased.withCloudSync(saved.id, saved.revision, saved.updatedAt));
                                Toast.makeText(activity, "已基于最新版本保存（第 " + saved.revision + " 版）", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                btnOverwrite.setEnabled(true);
                                btnUseCloud.setEnabled(true);
                                btnOverwrite.setText("基于最新版本覆盖保存");
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "覆盖保存未成功，请重试"),
                                        Toast.LENGTH_SHORT
                                ).show();
                            });
                        }
                    }
            );
        });
        root.addView(btnOverwrite);

        AppThemeStyler.presentBottomSheet(conflictDialog, root);
    }

    @NonNull
    private static View createRoutePreviewSectionCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.WorkRouteDraft active,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull boolean[] optInCurrentLocation,
            @NonNull boolean[] limitReturnDeadline,
            @NonNull int[] selectedDepartOffsetIdx,
            @NonNull Set<String> checkedUnverifiedNames,
            @NonNull TourAgentModels.RoutePreviewResult[] lastPreviewResult,
            @NonNull String[] lastPreviewOfflineNotice,
            @NonNull PilgrimV01Sheets.DraftConsumer applyUpdate,
            @NonNull Runnable triggerSheetRerender
    ) {
        MaterialCardView card = createTintedCard(activity, palette.surface, palette.stroke, 20);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

        // Selector Row 1: 出发起点 (已确认机位 / 当前位置) — single source of truth, zero redundant checkbox
        LinearLayout originRow = new LinearLayout(activity);
        originRow.setOrientation(LinearLayout.HORIZONTAL);
        originRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams orgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orgLp.bottomMargin = dp(activity, 10);
        originRow.setLayoutParams(orgLp);

        TextView tvOriginLabel = createCompactSelectorLabel(activity, palette, "出发起点");
        originRow.addView(tvOriginLabel, new LinearLayout.LayoutParams(
                dp(activity, 64), ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean isMyLocation = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(active.departureMode);
        TextView pillConfirmedSpot = createTogglePill(activity, palette, "已确认机位", !isMyLocation);
        LinearLayout.LayoutParams o1Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        o1Lp.setMarginEnd(dp(activity, 6));
        pillConfirmedSpot.setLayoutParams(o1Lp);
        pillConfirmedSpot.setOnClickListener(v -> {
            if (!isMyLocation) return;
            UiMotionHelper.tick(v);
            optInCurrentLocation[0] = false;
            applyUpdate.accept(copyDraft(
                    active,
                    PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                    active.remainingMinutes,
                    active.activeStops,
                    active.backupStops
            ));
        });

        TextView pillMyLocation = createTogglePill(activity, palette, "当前位置", isMyLocation);
        pillMyLocation.setTag(TAG_PREVIEW_CURRENT_LOCATION_OPT_IN);
        pillMyLocation.setContentDescription(TAG_PREVIEW_CURRENT_LOCATION_OPT_IN);
        pillMyLocation.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pillMyLocation.setOnClickListener(v -> {
            if (isMyLocation) return;
            UiMotionHelper.tick(v);
            optInCurrentLocation[0] = true;
            applyUpdate.accept(copyDraft(
                    active,
                    PilgrimAssistantStore.DEPARTURE_MY_LOCATION,
                    active.remainingMinutes,
                    active.activeStops,
                    active.backupStops
            ));
        });

        originRow.addView(pillConfirmedSpot);
        originRow.addView(pillMyLocation);
        inner.addView(originRow);

        // Selector Row 2: 返程预算 (不限 / 90分 / 120分 / 180分 / 240分) — single source of truth, zero redundant checkbox
        int estimatedTotal = active.estimateTotalMinutes();
        LinearLayout budgetHeader = new LinearLayout(activity);
        budgetHeader.setOrientation(LinearLayout.HORIZONTAL);
        budgetHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bhLp.bottomMargin = dp(activity, 6);
        budgetHeader.setLayoutParams(bhLp);

        budgetHeader.addView(createCompactSelectorLabel(activity, palette, "返程预算"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvBudgetHint = new TextView(activity);
        tvBudgetHint.setText(limitReturnDeadline[0]
                ? ("预计 " + estimatedTotal + " / " + active.remainingMinutes + " 分钟")
                : "不限返程时间");
        tvBudgetHint.setTextColor(limitReturnDeadline[0] && estimatedTotal > active.remainingMinutes
                ? amberTextColor(palette)
                : palette.textSecondary);
        tvBudgetHint.setTextSize(11.5f);
        budgetHeader.addView(tvBudgetHint);
        inner.addView(budgetHeader);

        LinearLayout budgetRow = new LinearLayout(activity);
        budgetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = dp(activity, 10);
        budgetRow.setLayoutParams(brLp);

        TextView pillUnlimited = createTogglePill(activity, palette, "不限", !limitReturnDeadline[0]);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        uLp.setMarginEnd(dp(activity, 5));
        pillUnlimited.setLayoutParams(uLp);
        pillUnlimited.setOnClickListener(v -> {
            if (!limitReturnDeadline[0]) return;
            UiMotionHelper.tick(v);
            limitReturnDeadline[0] = false;
            triggerSheetRerender.run();
        });
        budgetRow.addView(pillUnlimited);

        for (int i = 0; i < QUICK_REMAINING_MINUTES.length; i++) {
            final int minutes = QUICK_REMAINING_MINUTES[i];
            boolean selected = limitReturnDeadline[0] && active.remainingMinutes == minutes;
            TextView timePill = createTogglePill(activity, palette, minutes + "分", selected);
            LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < QUICK_REMAINING_MINUTES.length - 1) {
                tpLp.setMarginEnd(dp(activity, 5));
            }
            timePill.setLayoutParams(tpLp);
            timePill.setOnClickListener(v -> {
                if (limitReturnDeadline[0] && active.remainingMinutes == minutes) return;
                UiMotionHelper.tick(v);
                limitReturnDeadline[0] = true;
                if (active.remainingMinutes == minutes) {
                    triggerSheetRerender.run();
                } else {
                    applyUpdate.accept(copyDraft(
                            active,
                            active.departureMode,
                            minutes,
                            active.activeStops,
                            active.backupStops
                    ));
                }
            });
            budgetRow.addView(timePill);
        }
        inner.addView(budgetRow);

        // Selector Row 3: 出发时间 (现在 / 30分后 / 1小时后)
        LinearLayout departRow = new LinearLayout(activity);
        departRow.setOrientation(LinearLayout.HORIZONTAL);
        departRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.bottomMargin = dp(activity, 12);
        departRow.setLayoutParams(drLp);

        departRow.addView(createCompactSelectorLabel(activity, palette, "出发时间"),
                new LinearLayout.LayoutParams(dp(activity, 64), ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < QUICK_DEPART_OFFSET_LABELS.length; i++) {
            final int idx = i;
            boolean sel = selectedDepartOffsetIdx[0] == idx;
            TextView pill = createTogglePill(activity, palette, QUICK_DEPART_OFFSET_LABELS[i], sel);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < QUICK_DEPART_OFFSET_LABELS.length - 1) pLp.setMarginEnd(dp(activity, 6));
            pill.setLayoutParams(pLp);
            pill.setOnClickListener(v -> {
                if (selectedDepartOffsetIdx[0] == idx) return;
                UiMotionHelper.tick(v);
                selectedDepartOffsetIdx[0] = idx;
                triggerSheetRerender.run();
            });
            departRow.addView(pill);
        }
        inner.addView(departRow);

        // Local Return-conflict advisor (shown only when return budget is active & no cloud conflict shown)
        PilgrimAssistantStore.ReturnConflictAdvice conflict =
                PilgrimAssistantStore.evaluateReturnConflict(active);
        boolean cloudHasReturnConflict = lastPreviewResult[0] != null
                && TourAgentModels.RoutePreviewResult.STATUS_RETURN_CONFLICT.equals(lastPreviewResult[0].status);
        if (limitReturnDeadline[0] && conflict.hasConflict && !cloudHasReturnConflict) {
            MaterialCardView conflictCard = createTintedCard(
                    activity,
                    amberBgColor(palette),
                    amberStrokeColor(palette),
                    14
            );
            LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ccLp.bottomMargin = dp(activity, 10);
            conflictCard.setLayoutParams(ccLp);

            LinearLayout cInner = new LinearLayout(activity);
            cInner.setOrientation(LinearLayout.VERTICAL);
            cInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            LinearLayout cHeader = new LinearLayout(activity);
            cHeader.setOrientation(LinearLayout.HORIZONTAL);
            cHeader.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvCTitle = new TextView(activity);
            tvCTitle.setText("返程时间冲突提醒");
            tvCTitle.setTextColor(amberTextColor(palette));
            tvCTitle.setTextSize(13f);
            tvCTitle.setTypeface(null, Typeface.BOLD);
            cHeader.addView(tvCTitle, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvSaved = createPillBadge(
                    activity,
                    "可省约 " + conflict.estimatedSavedMinutes + " 分钟",
                    amberTextColor(palette),
                    palette.surface
            );
            cHeader.addView(tvSaved);
            cInner.addView(cHeader);

            TextView tvReason = new TextView(activity);
            tvReason.setText(conflict.reason + "（原始站点均已保留，需你确认后才会移除）");
            tvReason.setTextColor(amberBodyColor(palette));
            tvReason.setTextSize(12.2f);
            tvReason.setLineSpacing(dp(activity, 3), 1f);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = dp(activity, 5);
            cInner.addView(tvReason, rLp);

            if (conflict.recommendedDropStop != null) {
                final TourAgentModels.AgentStopItem dropTarget = conflict.recommendedDropStop;
                MaterialButton btnDrop = createAmberButton(activity, "按建议移除并重排");
                LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bdLp.topMargin = dp(activity, 8);
                btnDrop.setLayoutParams(bdLp);
                btnDrop.setOnClickListener(v -> {
                    UiMotionHelper.confirm(v);
                    List<TourAgentModels.AgentStopItem> nextActive = removeStop(active.activeStops, dropTarget);
                    applyUpdate.accept(copyDraft(
                            active,
                            active.departureMode,
                            active.remainingMinutes,
                            nextActive,
                            active.backupStops
                    ));
                    Toast.makeText(activity, "已移除「" + dropTarget.name + "」并重排", Toast.LENGTH_SHORT).show();
                });
                cInner.addView(btnDrop);
            }

            conflictCard.addView(cInner);
            inner.addView(conflictCard);
        }

        final MaterialButton btnRunPreview = createSoftButton(
                activity,
                palette,
                lastPreviewResult[0] != null ? "重新试排路线时间轴" : "开始路线时间轴试排"
        );
        btnRunPreview.setCornerRadius(dp(activity, 16));
        btnRunPreview.setMinHeight(dp(activity, 44));
        btnRunPreview.setMinimumHeight(dp(activity, 44));
        btnRunPreview.setTag(TAG_PREVIEW_RUN_BUTTON);
        btnRunPreview.setContentDescription(TAG_PREVIEW_RUN_BUTTON);
        inner.addView(btnRunPreview);

        final LinearLayout resultContainer = new LinearLayout(activity);
        resultContainer.setOrientation(LinearLayout.VERTICAL);
        resultContainer.setTag(TAG_PREVIEW_RESULT_CONTAINER);
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rcLp.topMargin = (lastPreviewResult[0] != null || !lastPreviewOfflineNotice[0].isEmpty())
                ? dp(activity, 8)
                : 0;
        resultContainer.setLayoutParams(rcLp);
        inner.addView(resultContainer);

        final Runnable executePreviewCall = new Runnable() {
            @Override
            public void run() {
                if (active.activeStops.isEmpty() && active.backupStops.isEmpty()) {
                    Toast.makeText(activity, "当前草稿暂无可试排的机位", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (apiClient == null) {
                    lastPreviewResult[0] = null;
                    lastPreviewOfflineNotice[0] = "当前处于本地试排模式，已为你估算步行与停留总时长（约 "
                            + active.estimateTotalMinutes() + " 分钟）。";
                    triggerSheetRerender.run();
                    return;
                }
                TimeZone tz = TimeZone.getDefault();
                long baseNow = System.currentTimeMillis()
                        + QUICK_DEPART_OFFSET_MINUTES[selectedDepartOffsetIdx[0]] * 60_000L;
                String departAtIso = PilgrimAssistantStore.formatIsoWithTimezone(baseNow, tz);
                String returnByIso = limitReturnDeadline[0]
                        ? PilgrimAssistantStore.formatIsoPlusMinutes(baseNow, active.remainingMinutes, tz)
                        : null;

                TourAgentModels.RoutePreviewRequest req = PilgrimAssistantStore.buildRoutePreviewRequest(
                        active,
                        ctx,
                        optInCurrentLocation[0],
                        departAtIso,
                        returnByIso,
                        new ArrayList<>(checkedUnverifiedNames)
                );

                btnRunPreview.setEnabled(false);
                btnRunPreview.setText("正在测算路线时间轴…");
                apiClient.previewRoute(
                        authCred,
                        req,
                        new TourAgentApiClient.ApiCallback<TourAgentModels.RoutePreviewResult>() {
                            @Override
                            public void onSuccess(@NonNull TourAgentModels.RoutePreviewResult result) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnRunPreview.setEnabled(true);
                                    btnRunPreview.setText("重新试排路线时间轴");
                                    lastPreviewResult[0] = result;
                                    lastPreviewOfflineNotice[0] = "";
                                    if (TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS.equals(result.status)
                                            || TourAgentModels.RoutePreviewResult.STATUS_OPENING_HOURS_CONFLICT.equals(result.status)) {
                                        PilgrimAssistantStore.WorkRouteDraft partitioned =
                                                PilgrimAssistantStore.mergePreviewAlternativesIntoBackup(active, result.alternatives);
                                        if (partitioned != active) {
                                            applyUpdate.accept(partitioned);
                                            return;
                                        }
                                    }
                                    triggerSheetRerender.run();
                                });
                            }

                            @Override
                            public void onFailure(@NonNull Exception error) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnRunPreview.setEnabled(true);
                                    btnRunPreview.setText("开始路线时间轴试排");
                                    lastPreviewResult[0] = null;
                                    lastPreviewOfflineNotice[0] = "云端时间轴服务暂未连接，已为你切换本地耗时估算：共 "
                                            + active.activeStops.size() + " 站，预计约 " + active.estimateTotalMinutes() + " 分钟。";
                                    triggerSheetRerender.run();
                                });
                            }
                        }
                );
            }
        };

        btnRunPreview.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            executePreviewCall.run();
        });

        // Render active RoutePreviewResult (all 5 statuses) or offline fallback notice
        if (lastPreviewResult[0] != null) {
            renderRoutePreviewOutcome(
                    activity,
                    palette,
                    resultContainer,
                    active,
                    lastPreviewResult[0],
                    checkedUnverifiedNames,
                    executePreviewCall,
                    updatedAfterDrop -> {
                        lastPreviewResult[0] = null;
                        applyUpdate.accept(updatedAfterDrop);
                    },
                    () -> {
                        Toast.makeText(activity, "已保留原站点不变", Toast.LENGTH_SHORT).show();
                    }
            );
        } else if (!lastPreviewOfflineNotice[0].isEmpty()) {
            resultContainer.addView(createInfoBanner(activity, palette, lastPreviewOfflineNotice[0]));
        }

        card.addView(inner);
        return card;
    }

    private static void renderRoutePreviewOutcome(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull LinearLayout container,
            @NonNull PilgrimAssistantStore.WorkRouteDraft activeDraft,
            @NonNull TourAgentModels.RoutePreviewResult previewResult,
            @NonNull Set<String> checkedUnverifiedNames,
            @NonNull Runnable onRerunPreview,
            @NonNull PilgrimV01Sheets.DraftConsumer onAcceptDropAndReplan,
            @NonNull Runnable onKeepOriginalStops
    ) {
        PilgrimAssistantStore.RoutePreviewPresentation pres =
                PilgrimAssistantStore.presentRoutePreviewResult(previewResult);

        boolean isWarn = pres.hasReturnConflict || pres.requiresUnverifiedSelection || pres.isNavigationFallback;
        MaterialCardView statusCard = createTintedCard(
                activity,
                isWarn ? amberBgColor(palette) : emeraldBgColor(palette),
                isWarn ? amberStrokeColor(palette) : emeraldStrokeColor(palette),
                14
        );
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = dp(activity, 8);
        statusCard.setLayoutParams(scLp);

        LinearLayout sInner = new LinearLayout(activity);
        sInner.setOrientation(LinearLayout.VERTICAL);
        sInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        LinearLayout sHead = new LinearLayout(activity);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvHeadline = new TextView(activity);
        tvHeadline.setText(pres.headline);
        tvHeadline.setTextColor(isWarn ? amberTextColor(palette) : emeraldTextColor(palette));
        tvHeadline.setTextSize(13.5f);
        tvHeadline.setTypeface(null, Typeface.BOLD);
        sHead.addView(tvHeadline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sHead.addView(createPillBadge(
                activity,
                pres.statusBadge,
                isWarn ? amberTextColor(palette) : emeraldTextColor(palette),
                palette.surface
        ));
        sInner.addView(sHead);

        if (!pres.noticeText.isEmpty()) {
            TextView tvNotice = new TextView(activity);
            tvNotice.setText(pres.noticeText);
            tvNotice.setTextColor(isWarn ? amberBodyColor(palette) : emeraldBodyColor(palette));
            tvNotice.setTextSize(12.5f);
            tvNotice.setLineSpacing(dp(activity, 3), 1f);
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nLp.topMargin = dp(activity, 5);
            sInner.addView(tvNotice, nLp);
        }

        // Status: return_conflict -> explicit user confirmation buttons ("按建议移除并重排" vs "保留原站点")
        if (pres.hasReturnConflict && pres.dropSuggestion != null && !pres.dropSuggestion.stopName.isEmpty()) {
            final String dropName = pres.dropSuggestion.stopName;
            LinearLayout dropActions = new LinearLayout(activity);
            dropActions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams daLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            daLp.topMargin = dp(activity, 10);
            dropActions.setLayoutParams(daLp);

            MaterialButton btnKeep = createOutlinedButton(activity, palette, "保留原站点");
            btnKeep.setTag(TAG_PREVIEW_DROP_KEEP_BUTTON);
            btnKeep.setContentDescription(TAG_PREVIEW_DROP_KEEP_BUTTON);
            LinearLayout.LayoutParams bkLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bkLp.setMarginEnd(dp(activity, 8));
            btnKeep.setLayoutParams(bkLp);
            btnKeep.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                onKeepOriginalStops.run();
            });
            dropActions.addView(btnKeep);

            MaterialButton btnAcceptDrop = createAmberButton(activity, "按建议移除并重排");
            btnAcceptDrop.setTag(TAG_PREVIEW_DROP_ACCEPT_BUTTON);
            btnAcceptDrop.setContentDescription(TAG_PREVIEW_DROP_ACCEPT_BUTTON);
            btnAcceptDrop.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));
            btnAcceptDrop.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                PilgrimAssistantStore.WorkRouteDraft updated =
                        PilgrimAssistantStore.applyAcceptedDropSuggestion(activeDraft, dropName);
                onAcceptDropAndReplan.accept(updated);
                onRerunPreview.run();
            });
            dropActions.addView(btnAcceptDrop);
            sInner.addView(dropActions);
        }

        statusCard.addView(sInner);
        container.addView(statusCard);

        // Scheduled timeline rows
        for (int i = 0; i < pres.scheduledStops.size(); i++) {
            TourAgentModels.RoutePreviewResult.ScheduledStop sched = pres.scheduledStops.get(i);
            MaterialCardView rowCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 12);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(activity, 6);
            rowCard.setLayoutParams(rLp);

            LinearLayout rInner = new LinearLayout(activity);
            rInner.setOrientation(LinearLayout.VERTICAL);
            rInner.setPadding(dp(activity, 11), dp(activity, 9), dp(activity, 11), dp(activity, 9));

            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvStopTitle = new TextView(activity);
            tvStopTitle.setText((i + 1) + ". " + sched.stop.name);
            tvStopTitle.setTextColor(palette.textPrimary);
            tvStopTitle.setTextSize(13.5f);
            tvStopTitle.setTypeface(null, Typeface.BOLD);
            top.addView(tvStopTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String arrClock = PilgrimAssistantStore.formatFriendlyClock(sched.arriveAt);
            String depClock = PilgrimAssistantStore.formatFriendlyClock(sched.departAt);
            if (!arrClock.isEmpty() || !depClock.isEmpty()) {
                TextView tvClock = createPillBadge(
                        activity,
                        arrClock + (depClock.isEmpty() ? "" : " ~ " + depClock),
                        accentTextColor(palette),
                        palette.softPrimaryBg
                );
                top.addView(tvClock);
            }
            rInner.addView(top);

            String hrsStatus = sched.openHoursStatus;
            String hrsLabel = !sched.openHoursLabel.isEmpty()
                    ? sched.openHoursLabel
                    : (PilgrimAssistantStore.HOURS_UNKNOWN.equals(hrsStatus)
                    ? PilgrimAssistantStore.UNKNOWN_HOURS_LABEL
                    : (PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(hrsStatus) ? "临近闭馆" : "开放时段正常"));
            StringBuilder subLine = new StringBuilder(hrsLabel);
            if (!sched.risk.isEmpty()) {
                subLine.append(" · ").append(PilgrimAssistantStore.scrubTechnicalJargon(sched.risk));
            }
            TextView tvSub = new TextView(activity);
            tvSub.setText(subLine.toString());
            tvSub.setTextColor(PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(hrsStatus)
                    || PilgrimAssistantStore.HOURS_UNKNOWN.equals(hrsStatus)
                    ? amberTextColor(palette)
                    : palette.textSecondary);
            tvSub.setTextSize(11.8f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 3);
            rInner.addView(tvSub, subLp);

            if (!sched.openingSourceUrl.isEmpty()) {
                MaterialButton btnHoursSrc = createCompactActionButton(
                        activity, "营业信息来源 ↗", accentTextColor(palette), palette.softPrimaryBg);
                LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hsLp.topMargin = dp(activity, 5);
                btnHoursSrc.setLayoutParams(hsLp);
                btnHoursSrc.setOnClickListener(v -> openExternalUrl(activity, sched.openingSourceUrl));
                rInner.addView(btnHoursSrc);
            }

            rowCard.addView(rInner);
            container.addView(rowCard);
        }

        // Unverified / alternative stops pool with checkboxes to re-run via include_unverified_names
        if (!pres.unverifiedAlternatives.isEmpty()) {
            MaterialCardView altCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 14);
            LinearLayout altInner = new LinearLayout(activity);
            altInner.setOrientation(LinearLayout.VERTICAL);
            altInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            TextView tvAltHead = new TextView(activity);
            tvAltHead.setText(PilgrimAssistantStore.BACKUP_UNKNOWN_SECTION_TITLE);
            tvAltHead.setTextColor(palette.textPrimary);
            tvAltHead.setTextSize(13f);
            tvAltHead.setTypeface(null, Typeface.BOLD);
            altInner.addView(tvAltHead);

            final List<CheckBox> boxes = new ArrayList<>();
            final List<String> names = new ArrayList<>();
            for (TourAgentModels.RoutePreviewResult.AlternativeStop alt : pres.unverifiedAlternatives) {
                CheckBox cb = new CheckBox(activity);
                cb.setText(alt.stop.name);
                cb.setTextColor(palette.textBody);
                cb.setTextSize(12.8f);
                cb.setChecked(checkedUnverifiedNames.contains(alt.stop.name));
                styleCheckBox(cb, palette);
                altInner.addView(cb);
                boxes.add(cb);
                names.add(alt.stop.name);
            }

            MaterialButton btnRerunWithUnverified = createSoftButton(
                    activity, palette, "纳入勾选备选机位并重新试排");
            LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rrLp.topMargin = dp(activity, 8);
            btnRerunWithUnverified.setLayoutParams(rrLp);
            btnRerunWithUnverified.setOnClickListener(v -> {
                checkedUnverifiedNames.clear();
                for (int i = 0; i < boxes.size(); i++) {
                    if (boxes.get(i).isChecked()) {
                        checkedUnverifiedNames.add(names.get(i));
                    }
                }
                if (checkedUnverifiedNames.isEmpty()) {
                    Toast.makeText(activity, "请先勾选至少 1 处已确认开放的机位", Toast.LENGTH_SHORT).show();
                    return;
                }
                UiMotionHelper.confirm(v);
                onRerunPreview.run();
            });
            altInner.addView(btnRerunWithUnverified);

            altCard.addView(altInner);
            container.addView(altCard);
        }
    }

    @Nullable
    private static PilgrimAssistantStore.WorkRouteDraft findMatchingLocalDraft(
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> list,
            @NonNull TourAgentModels.CloudDraft cloud
    ) {
        for (PilgrimAssistantStore.WorkRouteDraft local : list) {
            if (!cloud.id.isEmpty() && cloud.id.equals(local.cloudId)) {
                return local;
            }
        }
        for (PilgrimAssistantStore.WorkRouteDraft local : list) {
            if (!cloud.confirmedWork.isEmpty() && cloud.confirmedWork.equalsIgnoreCase(local.workName)) {
                return local;
            }
        }
        return null;
    }

    @Nullable
    private static PilgrimAssistantStore.CrossWorkMergeRecommendation findBestMergeRecommendation(
            @NonNull PilgrimAssistantStore.WorkRouteDraft active,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            int remainingMinutes
    ) {
        PilgrimAssistantStore.CrossWorkMergeRecommendation bestNearby = null;
        PilgrimAssistantStore.WorkRouteDraft fallbackOther = null;
        for (PilgrimAssistantStore.WorkRouteDraft other : allDrafts) {
            if (other == null || other.draftKey.equals(active.draftKey)
                    || other.workName.equalsIgnoreCase(active.workName)
                    || other.activeStops.isEmpty()) {
                continue;
            }
            if (fallbackOther == null) {
                fallbackOther = other;
            }
            PilgrimAssistantStore.CrossWorkMergeRecommendation rec =
                    PilgrimAssistantStore.evaluateCrossWorkMerge(active, other, remainingMinutes);
            if (rec.worthMerging && (bestNearby == null || rec.transferMinutes < bestNearby.transferMinutes)) {
                bestNearby = rec;
            }
        }
        if (bestNearby != null) {
            return bestNearby;
        }
        if (fallbackOther != null && !active.activeStops.isEmpty()) {
            return new PilgrimAssistantStore.CrossWorkMergeRecommendation(
                    true,
                    active,
                    fallbackOther,
                    25,
                    "可从《" + active.workName + "》与《" + fallbackOther.workName + "》中勾选机位合并为新草稿，原草稿将独立保留。"
            );
        }
        return null;
    }

    private static View createCrossWorkMergeCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.CrossWorkMergeRecommendation rec,
            int remainingMinutes,
            @NonNull boolean[] expandedState,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull PilgrimV01Sheets.DraftConsumer onMergedCreated
    ) {
        MaterialCardView card = createTintedCard(
                activity,
                palette.surfaceElevated,
                palette.stroke,
                14
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);

        // Compact 1-row collapsible trigger header
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("＋ 合并其他作品草稿");
        tvTitle.setTextColor(accentTextColor(palette));
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        headerRow.addView(tvTitle);

        TextView tvSubHint = new TextView(activity);
        tvSubHint.setText(" · 《" + rec.draftB.workName + "》约" + rec.transferMinutes + "分");
        tvSubHint.setTextColor(palette.textSecondary);
        tvSubHint.setTextSize(11.8f);
        tvSubHint.setSingleLine(true);
        tvSubHint.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(tvSubHint, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView tvToggle = new TextView(activity);
        tvToggle.setText(expandedState[0] ? "收起 ▴" : "展开 ▾");
        tvToggle.setTextColor(accentTextColor(palette));
        tvToggle.setTextSize(12f);
        tvToggle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tgLp.setMarginStart(dp(activity, 8));
        headerRow.addView(tvToggle, tgLp);
        UiMotionHelper.attachSpringPress(headerRow);
        inner.addView(headerRow);

        LinearLayout pickerBox = new LinearLayout(activity);
        pickerBox.setOrientation(LinearLayout.VERTICAL);
        pickerBox.setPadding(dp(activity, 14), dp(activity, 2), dp(activity, 14), dp(activity, 12));
        pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);

        View topDiv = new View(activity);
        topDiv.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
        LinearLayout.LayoutParams tdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
        tdLp.bottomMargin = dp(activity, 8);
        pickerBox.addView(topDiv, tdLp);

        TextView tvSummary = new TextView(activity);
        tvSummary.setText(rec.summary);
        tvSummary.setTextColor(palette.textSecondary);
        tvSummary.setTextSize(12.2f);
        tvSummary.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = dp(activity, 6);
        pickerBox.addView(tvSummary, sLp);

        final List<CheckBox> stopCheckBoxes = new ArrayList<>();
        final List<String> stopCheckboxNames = new ArrayList<>();

        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftA, stopCheckBoxes, stopCheckboxNames);
        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftB, stopCheckBoxes, stopCheckboxNames);

        final MaterialButton btnBuildMerge = createSoftButton(activity, palette, "生成合并试排路线");
        LinearLayout.LayoutParams bmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bmLp.topMargin = dp(activity, 8);
        btnBuildMerge.setLayoutParams(bmLp);
        btnBuildMerge.setOnClickListener(v -> {
            final Set<String> selectedNames = new LinkedHashSet<>();
            for (int i = 0; i < stopCheckBoxes.size(); i++) {
                if (stopCheckBoxes.get(i).isChecked()) {
                    selectedNames.add(stopCheckboxNames.get(i));
                }
            }
            if (selectedNames.isEmpty()) {
                UiMotionHelper.shakeError(pickerBox);
                Toast.makeText(activity, "请至少勾选 1 个需要合并的机位", Toast.LENGTH_SHORT).show();
                return;
            }
            UiMotionHelper.confirm(v);
            String mergeTitle = rec.draftA.workName + " × " + rec.draftB.workName + " 合并路线";
            List<TourAgentModels.DraftMergeSelection> cloudSelections =
                    PilgrimAssistantStore.buildCloudMergeSelections(rec.draftA, rec.draftB, selectedNames);

            if (apiClient != null && authCred != null && !authCred.trim().isEmpty() && !cloudSelections.isEmpty()) {
                btnBuildMerge.setEnabled(false);
                btnBuildMerge.setText("正在合并云端草稿…");
                apiClient.mergeDrafts(
                        authCred,
                        mergeTitle,
                        cloudSelections,
                        new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                            @Override
                            public void onSuccess(@NonNull TourAgentModels.CloudDraft mergedCloud) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnBuildMerge.setEnabled(true);
                                    btnBuildMerge.setText("生成合并试排路线");
                                    PilgrimAssistantStore.WorkRouteDraft converted =
                                            PilgrimAssistantStore.WorkRouteDraft.fromCloudDraft(mergedCloud, null);
                                    onMergedCreated.accept(converted);
                                });
                            }

                            @Override
                            public void onFailure(@NonNull Exception error) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnBuildMerge.setEnabled(true);
                                    btnBuildMerge.setText("生成合并试排路线");
                                    if (error instanceof TourAgentApiClient.SitesApiException
                                            && ((TourAgentApiClient.SitesApiException) error).isConflict()) {
                                        Toast.makeText(
                                                activity,
                                                "原草稿在云端已有新版本，请先同步最新草稿后再执行云端合并",
                                                Toast.LENGTH_LONG
                                        ).show();
                                        return;
                                    }
                                    // Graceful offline / unswitched fallback to local merge preserving originals
                                    PilgrimAssistantStore.WorkRouteDraft localMerged =
                                            PilgrimAssistantStore.buildMergedDraft(
                                                    rec.draftA, rec.draftB, selectedNames, remainingMinutes);
                                    onMergedCreated.accept(localMerged);
                                });
                            }
                        }
                );
                return;
            }

            PilgrimAssistantStore.WorkRouteDraft merged = PilgrimAssistantStore.buildMergedDraft(
                    rec.draftA,
                    rec.draftB,
                    selectedNames,
                    remainingMinutes
            );
            onMergedCreated.accept(merged);
        });
        pickerBox.addView(btnBuildMerge);
        inner.addView(pickerBox);

        headerRow.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            expandedState[0] = !expandedState[0];
            pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);
            tvToggle.setText(expandedState[0] ? "收起 ▴" : "展开 ▾");
            if (expandedState[0]) {
                UiMotionHelper.softFadeSlideIn(pickerBox, dp(activity, 8));
            }
        });

        card.addView(inner);
        return card;
    }

    private static void addMergeWorkStopGroup(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull LinearLayout container,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            @NonNull List<CheckBox> outBoxes,
            @NonNull List<String> outNames
    ) {
        TextView tvGroup = new TextView(context);
        tvGroup.setText("《" + draft.workName + "》机位");
        tvGroup.setTextColor(palette.textPrimary);
        tvGroup.setTextSize(12.5f);
        tvGroup.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = dp(context, 4);
        gLp.bottomMargin = dp(context, 2);
        container.addView(tvGroup, gLp);

        for (TourAgentModels.AgentStopItem stop : draft.activeStops) {
            CheckBox cb = new CheckBox(context);
            cb.setText(stop.name + "（" + buildStopTimingText(stop) + "）");
            cb.setTextColor(palette.textBody);
            cb.setTextSize(13f);
            cb.setChecked(true);
            styleCheckBox(cb, palette);
            container.addView(cb);
            outBoxes.add(cb);
            outNames.add(stop.name);
        }
    }

    private static View createEditableStopRow(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            int index,
            int totalCount,
            @NonNull String activeWorkName,
            @NonNull TourAgentModels.AgentStopItem stop,
            @NonNull Runnable onMoveUp,
            @NonNull Runnable onMoveDown,
            @NonNull Runnable onRemove
    ) {
        LinearLayout rowRoot = new LinearLayout(context);
        rowRoot.setOrientation(LinearLayout.VERTICAL);
        rowRoot.setPadding(dp(context, 14), dp(context, 10), dp(context, 12), dp(context, 9));

        // Line 1: soft-tinted index circle + stop name + optional closing-soon badge
        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvIndex = new TextView(context);
        tvIndex.setText(String.valueOf(index + 1));
        tvIndex.setTextColor(accentTextColor(palette));
        tvIndex.setTextSize(11.5f);
        tvIndex.setTypeface(null, Typeface.BOLD);
        tvIndex.setGravity(Gravity.CENTER);
        GradientDrawable idxBg = new GradientDrawable();
        idxBg.setShape(GradientDrawable.OVAL);
        idxBg.setColor(palette.softPrimaryBg);
        idxBg.setStroke(Math.max(1, dp(context, 1)), withAlpha(palette.primary, palette.isDark ? 120 : 80));
        tvIndex.setBackground(idxBg);
        LinearLayout.LayoutParams idxLp = new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22));
        idxLp.setMarginEnd(dp(context, 10));
        topRow.addView(tvIndex, idxLp);

        TextView tvName = new TextView(context);
        tvName.setText(stop.name);
        tvName.setTextColor(palette.textPrimary);
        tvName.setTextSize(14f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setSingleLine(true);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        topRow.addView(tvName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(stop.openHoursStatus)) {
            TextView tvClosing = createPillBadge(
                    context, "临近闭馆", amberTextColor(palette), amberBgColor(palette));
            LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clLp.setMarginStart(dp(context, 6));
            topRow.addView(tvClosing, clLp);
        }

        rowRoot.addView(topRow);

        // Line 2: compact walk/stay metadata on left + unobtrusive inline reorder/remove controls on right
        LinearLayout bottomRow = new LinearLayout(context);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(context, 3);
        brLp.setMarginStart(dp(context, 32));
        bottomRow.setLayoutParams(brLp);

        StringBuilder meta = new StringBuilder(buildCompactStopTimingText(stop));
        if (!stop.workName.isEmpty() && !stop.workName.equalsIgnoreCase(activeWorkName)) {
            meta.append(" · 《").append(stop.workName).append("》");
        }
        if (!stop.openHoursLabel.isEmpty()) {
            meta.append(" · ").append(stop.openHoursLabel);
        }
        TextView tvMeta = new TextView(context);
        tvMeta.setText(meta.toString());
        tvMeta.setTextColor(palette.textSecondary);
        tvMeta.setTextSize(11.5f);
        tvMeta.setSingleLine(true);
        tvMeta.setEllipsize(TextUtils.TruncateAt.END);
        bottomRow.addView(tvMeta, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean canMoveUp = index > 0;
        TextView btnUp = createQuietStopControl(
                context,
                palette,
                "上移",
                canMoveUp,
                false
        );
        btnUp.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveUp.run();
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.setMarginStart(dp(context, 6));
        bottomRow.addView(btnUp, uLp);

        boolean canMoveDown = index < totalCount - 1;
        TextView btnDown = createQuietStopControl(
                context,
                palette,
                "下移",
                canMoveDown,
                false
        );
        btnDown.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveDown.run();
        });
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.setMarginStart(dp(context, 4));
        bottomRow.addView(btnDown, dLp);

        TextView btnRemove = createQuietStopControl(
                context,
                palette,
                "移除",
                true,
                true
        );
        btnRemove.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onRemove.run();
        });
        LinearLayout.LayoutParams rmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rmLp.setMarginStart(dp(context, 4));
        bottomRow.addView(btnRemove, rmLp);

        rowRoot.addView(bottomRow);
        return rowRoot;
    }

    @NonNull
    private static TextView createQuietStopControl(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            boolean enabled,
            boolean isDanger
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setEnabled(enabled);
        tv.setClickable(enabled);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(context, 26));
        tv.setPadding(dp(context, 7), dp(context, 3), dp(context, 7), dp(context, 3));
        int textColor;
        int bgColor;
        if (!enabled) {
            textColor = palette.disabledText;
            bgColor = Color.TRANSPARENT;
        } else if (isDanger) {
            textColor = dangerTextColor(palette);
            bgColor = dangerBgColor(palette);
        } else {
            textColor = accentTextColor(palette);
            bgColor = palette.surfaceElevated;
        }
        tv.setTextColor(textColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 8));
        bg.setColor(bgColor);
        if (enabled && !isDanger) {
            bg.setStroke(Math.max(1, dp(context, 1)), withAlpha(palette.stroke, palette.isDark ? 160 : 185));
        }
        tv.setBackground(bg);
        if (enabled) {
            UiMotionHelper.attachSpringPress(tv);
        }
        return tv;
    }


    @NonNull
    private static TextView createCompactSelectorLabel(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(palette.textSecondary);
        tv.setTextSize(12.2f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    @NonNull
    private static String buildCompactStopTimingText(@NonNull TourAgentModels.AgentStopItem stop) {
        int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
        int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
        return "步行" + walk + "分 · 停留" + stay + "分";
    }

}
