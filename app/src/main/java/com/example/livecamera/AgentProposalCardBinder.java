package com.example.livecamera;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Package-private UI binder for pilgrimage route draft cards, action proposal ticket cards,
 * collapsible stop timelines, and prepare/confirm/conflict-reprepare state transitions.
 */
final class AgentProposalCardBinder {

    private static final int INITIAL_TIMELINE_VISIBLE_STOPS = 4;

    interface Callbacks {
        boolean isDestroyed();

        @NonNull
        TourAgentModels.AgentContextSnapshot getCurrentContext();

        void onOpenRouteDraftsSheet();

        void onOpenTravelPlans();

        void onPersistSession();

        void onPendingCountChanged();
    }

    private static final class ProposalRuntimeState {
        @NonNull String proposalId;
        @NonNull String proposalHash;
        @NonNull String actionType;
        int targetPlanId;
        @NonNull String targetPlanTitle;
        int skippedCount;
        boolean serverPrepared;
        @NonNull List<TourAgentModels.AgentStopItem> items;
        @NonNull List<TourAgentModels.OrderedStopRef> previousOrder;
        @NonNull List<TourAgentModels.OrderedStopRef> proposedOrder;

        ProposalRuntimeState(@NonNull TourAgentModels.AgentCard card) {
            this.proposalId = card.proposalId;
            this.proposalHash = card.proposalHash;
            this.actionType = card.actionType;
            this.targetPlanId = card.targetPlanId;
            this.targetPlanTitle = card.targetPlanTitle;
            this.skippedCount = card.skippedCount;
            this.items = new ArrayList<>(card.items);
            this.previousOrder = new ArrayList<>(card.previousOrder);
            this.proposedOrder = new ArrayList<>(card.proposedOrder);
            boolean isLocalPlaceholder = card.id.startsWith("local_")
                    || card.id.startsWith("tool_")
                    || card.id.startsWith("prop_card_");
            this.serverPrepared = !isLocalPlaceholder
                    && !card.proposalId.isEmpty()
                    && !card.proposalHash.isEmpty();
        }

        void applyPrepared(@NonNull TourAgentModels.ActionPrepareResult prep) {
            this.proposalId = prep.proposalId;
            this.proposalHash = prep.proposalHash;
            if (!prep.actionType.isEmpty()) {
                this.actionType = prep.actionType;
            }
            this.targetPlanId = prep.targetPlanId;
            if (!prep.targetPlanName.isEmpty()) {
                this.targetPlanTitle = prep.targetPlanName;
            }
            this.skippedCount = prep.skippedCount;
            if (!prep.items.isEmpty()) {
                this.items = new ArrayList<>(prep.items);
            }
            this.previousOrder = new ArrayList<>(prep.previousOrder);
            this.proposedOrder = new ArrayList<>(prep.proposedOrder);
            this.serverPrepared = !prep.proposalId.isEmpty() && !prep.proposalHash.isEmpty();
        }
    }

    private final AppCompatActivity activity;
    private final Handler mainHandler;
    private final TourAgentApiClient apiClient;
    private final TourAuthSession authSession;
    private final Callbacks callbacks;

    AgentProposalCardBinder(
            @NonNull AppCompatActivity activity,
            @NonNull Handler mainHandler,
            @NonNull TourAgentApiClient apiClient,
            @NonNull TourAuthSession authSession,
            @NonNull Callbacks callbacks
    ) {
        this.activity = activity;
        this.mainHandler = mainHandler;
        this.apiClient = apiClient;
        this.authSession = authSession;
        this.callbacks = callbacks;
    }

    void appendRouteDraftCard(@NonNull LinearLayout layoutFeed, @NonNull TourAgentModels.AgentCard card) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        MaterialCardView box = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        box.setLayoutParams(lp);
        box.setTag(AppThemeStyler.TAG_GROUPED_CARD);
        box.setCardBackgroundColor(palette.surface);
        box.setRadius(dp(22));
        box.setCardElevation(0f);
        box.setStrokeColor(palette.stroke);
        box.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(14), dp(16), dp(10));

        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText(card.title.isEmpty() ? "顺路顺序建议" : card.title);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(14.5f);
        title.setTypeface(null, Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);

        TextView badge = new TextView(activity);
        badge.setText("草稿 · 未写入");
        badge.setTextSize(10.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(palette.primary);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(palette.softPrimaryBg);
        badge.setBackground(bg);
        head.addView(badge);
        inner.addView(head);

        if (!card.subtitle.isEmpty()) {
            TextView sub = new TextView(activity);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(4);
            subLp.bottomMargin = dp(8);
            sub.setLayoutParams(subLp);
            sub.setText(card.subtitle);
            sub.setTextColor(palette.textSecondary);
            sub.setTextSize(12f);
            inner.addView(sub);
        }

        PilgrimAssistantStore.RouteCardSummary summary = PilgrimAssistantStore.summarizeRouteStops(card.stops);
        if (summary.stopCount > 0) {
            LinearLayout metaRow = new LinearLayout(activity);
            metaRow.setOrientation(LinearLayout.HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mLp.bottomMargin = dp(10);
            metaRow.setLayoutParams(mLp);

            TextView tvDur = createCompactChip(
                    summary.durationLabel,
                    palette.primary,
                    palette.softPrimaryBg,
                    palette.stroke
            );
            metaRow.addView(tvDur);

            if (!summary.riskLabel.isEmpty()) {
                boolean hasClosingRisk = summary.closingSoonCount > 0;
                int fg = hasClosingRisk
                        ? (palette.isDark ? Color.parseColor("#FCD34D") : Color.parseColor("#9A5400"))
                        : palette.textSecondary;
                int bgColor = hasClosingRisk
                        ? (palette.isDark ? Color.parseColor("#3B2C17") : Color.parseColor("#FFF7E6"))
                        : palette.surfaceElevated;
                int stroke = hasClosingRisk
                        ? (palette.isDark ? Color.parseColor("#6B4B1E") : Color.parseColor("#F4D49C"))
                        : palette.stroke;
                TextView tvRisk = createCompactChip(summary.riskLabel, fg, bgColor, stroke);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.setMarginStart(dp(6));
                metaRow.addView(tvRisk, rLp);
            }
            inner.addView(metaRow);
        }

        renderTimelineStops(inner, card.stops, palette);

        MaterialButton btnEditDraft = new MaterialButton(activity);
        btnEditDraft.setText("在路线草稿中编辑与预演");
        btnEditDraft.setAllCaps(false);
        btnEditDraft.setTextSize(12f);
        btnEditDraft.setCornerRadius(dp(12));
        btnEditDraft.setMinHeight(dp(36));
        btnEditDraft.setInsetTop(0);
        btnEditDraft.setInsetBottom(0);
        btnEditDraft.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnEditDraft.setTextColor(palette.primary);
        LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        edLp.topMargin = dp(4);
        btnEditDraft.setLayoutParams(edLp);
        UiMotionHelper.attachSpringPress(btnEditDraft);
        btnEditDraft.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onOpenRouteDraftsSheet();
        });
        inner.addView(btnEditDraft);

        box.addView(inner);
        layoutFeed.addView(box);
        UiMotionHelper.springPopIn(box, 35L);
    }

    void appendActionProposalCard(@NonNull LinearLayout layoutFeed, @NonNull TourAgentModels.AgentCard proposal) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        View view = LayoutInflater.from(activity).inflate(R.layout.item_agent_proposal_card, layoutFeed, false);

        MaterialCardView card = view.findViewById(R.id.cardAgentProposal);
        TextView tvTitle = view.findViewById(R.id.tvProposalTitle);
        TextView tvBadge = view.findViewById(R.id.tvProposalStateBadge);
        TextView tvSubtitle = view.findViewById(R.id.tvProposalSubtitle);
        LinearLayout layoutStops = view.findViewById(R.id.layoutProposalStops);
        LinearLayout layoutActions = view.findViewById(R.id.layoutProposalActions);
        MaterialButton btnCancel = view.findViewById(R.id.btnProposalCancel);
        MaterialButton btnConfirm = view.findViewById(R.id.btnProposalConfirm);
        MaterialButton btnOpenPlan = view.findViewById(R.id.btnProposalOpenPlan);

        final ProposalRuntimeState state = new ProposalRuntimeState(proposal);

        card.setCardBackgroundColor(palette.surface);
        tvTitle.setTextColor(palette.textPrimary);
        tvSubtitle.setTextColor(palette.textSecondary);
        tvTitle.setText("✦ " + (proposal.title.isEmpty() ? "行程更新提案" : proposal.title));

        final Runnable renderCardBody = () -> {
            layoutStops.removeAllViews();
            boolean isReorder = "travel_plan_reorder_stops".equals(state.actionType)
                    || (!state.previousOrder.isEmpty() && !state.proposedOrder.isEmpty());
            if (isReorder) {
                String planLabel = state.targetPlanTitle.isEmpty()
                        ? ("行程 #" + state.targetPlanId)
                        : state.targetPlanTitle;
                tvSubtitle.setText("目标行程：「" + planLabel + "」· 调整站点顺序预览");
                layoutStops.addView(PilgrimV01Sheets.createReorderDiffCardView(
                        activity, palette, state.previousOrder, state.proposedOrder));
            } else {
                String skipNote = state.skippedCount > 0
                        ? ("（自动跳过重复站点 " + state.skippedCount + " 处）")
                        : "";
                if (state.serverPrepared && !state.targetPlanTitle.isEmpty()) {
                    tvSubtitle.setText("目标行程：「" + state.targetPlanTitle + "」· 拟写入 "
                            + state.items.size() + " 处机位" + skipNote);
                } else {
                    tvSubtitle.setText(proposal.subtitle + skipNote);
                }
                if (!"confirmed".equals(proposal.status) && !"cancelled".equals(proposal.status)) {
                    MaterialButton btnSwitchPlan = new MaterialButton(activity);
                    btnSwitchPlan.setTag(PilgrimV01Sheets.TAG_PREPARE_SWITCH_PLAN_BUTTON);
                    btnSwitchPlan.setText(state.targetPlanId > 0
                            ? "切换目标行程（当前：" + (state.targetPlanTitle.isEmpty() ? ("#" + state.targetPlanId) : state.targetPlanTitle) + "）"
                            : "选择或新建目标待出行计划");
                    btnSwitchPlan.setAllCaps(false);
                    btnSwitchPlan.setTextSize(12f);
                    btnSwitchPlan.setCornerRadius(dp(12));
                    btnSwitchPlan.setMinHeight(dp(36));
                    btnSwitchPlan.setInsetTop(0);
                    btnSwitchPlan.setInsetBottom(0);
                    btnSwitchPlan.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
                    btnSwitchPlan.setTextColor(palette.primary);
                    LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    spLp.bottomMargin = dp(8);
                    btnSwitchPlan.setLayoutParams(spLp);
                    UiMotionHelper.attachSpringPress(btnSwitchPlan);
                    btnSwitchPlan.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        if (!authSession.isLoggedIn()) {
                            Toast.makeText(activity, "请先登录账号后再选择待出行计划", Toast.LENGTH_SHORT).show();
                            activity.startActivity(new Intent(activity, AccountActivity.class));
                            return;
                        }
                        String authCred = authSession.getToken();
                        PilgrimV01Sheets.pickTargetTravelPlanIncludingCreateNew(
                                activity,
                                authCred,
                                state.targetPlanId,
                                (chosenId, chosenTitle) -> {
                                    if (chosenId == 0) {
                                        // Open full prepare sheet so user can name the new plan & destination
                                        PilgrimV01Sheets.showActionPrepareConfirmSheet(
                                                activity,
                                                apiClient,
                                                authCred,
                                                null,
                                                state.items,
                                                0,
                                                "",
                                                callbacks.getCurrentContext().locationName,
                                                confirmRes -> markProposalCardConfirmed(
                                                        proposal, state, confirmRes, card, tvBadge, tvSubtitle, layoutActions, btnOpenPlan)
                                        );
                                        return;
                                    }
                                    // Re-call prepareAction whenever user switches target plan!
                                    refreshCardProposalViaPrepare(
                                            proposal,
                                            state,
                                            chosenId,
                                            chosenTitle,
                                            authCred,
                                            tvSubtitle,
                                            btnConfirm,
                                            layoutStops,
                                            palette
                                    );
                                }
                        );
                    });
                    layoutStops.addView(btnSwitchPlan);
                }
                renderTimelineStops(layoutStops, state.items, palette);
            }
        };

        btnCancel.setText(proposal.cancelLabel);
        btnCancel.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCancel.setTextColor(palette.textSecondary);
        btnCancel.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnConfirm.setText(proposal.confirmLabel);
        AppThemeStyler.stylePrimaryFilledButton(btnConfirm, palette);
        btnOpenPlan.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnOpenPlan.setTextColor(palette.primary);

        if (activity.getResources().getConfiguration().fontScale >= 1.3f) {
            layoutActions.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cancelLp.bottomMargin = dp(8);
            btnCancel.setLayoutParams(cancelLp);
            btnConfirm.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        renderCardBody.run();

        UiMotionHelper.attachSpringPress(btnCancel);
        UiMotionHelper.attachSpringPress(btnConfirm);
        UiMotionHelper.attachSpringPress(btnOpenPlan);

        if ("confirmed".equals(proposal.status)) {
            tvBadge.setText("已写入行程");
            AgentComposerDockHelper.styleSuccessBadgePill(activity, tvBadge, palette);
            card.setStrokeColor(AgentComposerDockHelper.successStrokeColor(palette));
            layoutActions.setVisibility(View.GONE);
            btnOpenPlan.setVisibility(View.VISIBLE);
        } else if ("cancelled".equals(proposal.status)) {
            tvBadge.setText("已暂不写入");
            tvBadge.setTextColor(palette.textSecondary);
            GradientDrawable cancelledBg = new GradientDrawable();
            cancelledBg.setCornerRadius(dp(99));
            cancelledBg.setColor(palette.surfaceElevated);
            tvBadge.setBackground(cancelledBg);
            card.setStrokeColor(palette.stroke);
            layoutActions.setVisibility(View.GONE);
        }

        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            proposal.status = "cancelled";
            tvBadge.setText("已暂不写入");
            tvBadge.setTextColor(palette.textSecondary);
            GradientDrawable cancelledBg = new GradientDrawable();
            cancelledBg.setCornerRadius(dp(99));
            cancelledBg.setColor(palette.surfaceElevated);
            tvBadge.setBackground(cancelledBg);
            card.setStrokeColor(palette.stroke);
            layoutActions.setVisibility(View.GONE);
            renderCardBody.run();
            callbacks.onPersistSession();
            callbacks.onPendingCountChanged();
        });

        btnConfirm.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            handleProposalConfirm(
                    proposal,
                    state,
                    card,
                    tvBadge,
                    tvSubtitle,
                    layoutStops,
                    layoutActions,
                    btnConfirm,
                    btnCancel,
                    btnOpenPlan,
                    renderCardBody
            );
        });

        btnOpenPlan.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onOpenTravelPlans();
        });

        layoutFeed.addView(view);
        UiMotionHelper.springPopIn(view, 50L);
    }

    private void refreshCardProposalViaPrepare(
            @NonNull TourAgentModels.AgentCard proposal,
            @NonNull ProposalRuntimeState state,
            int newTargetPlanId,
            @NonNull String newTargetPlanTitle,
            @NonNull String authCred,
            @NonNull TextView tvSubtitle,
            @NonNull MaterialButton btnConfirm,
            @NonNull LinearLayout layoutStops,
            @NonNull AppThemeStyler.Palette palette
    ) {
        btnConfirm.setEnabled(false);
        btnConfirm.setText("正在刷新写入预览…");
        apiClient.prepareAppendStopsAction(
                authCred,
                newTargetPlanId,
                state.items,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            state.applyPrepared(result);
                            if (state.targetPlanTitle.isEmpty()) {
                                state.targetPlanTitle = newTargetPlanTitle;
                            }
                            proposal.targetPlanId = state.targetPlanId;
                            proposal.targetPlanTitle = state.targetPlanTitle;
                            btnConfirm.setEnabled(true);
                            btnConfirm.setText("确认加入行程");
                            String skipPart = state.skippedCount > 0
                                    ? ("（自动跳过重复站点 " + state.skippedCount + " 处）")
                                    : "";
                            tvSubtitle.setText("目标行程：「" + state.targetPlanTitle + "」· 拟写入 "
                                    + state.items.size() + " 处机位" + skipPart);
                            layoutStops.removeAllViews();
                            renderTimelineStops(layoutStops, state.items, palette);
                            Toast.makeText(activity, "已按所选行程刷新写入预览", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            btnConfirm.setEnabled(true);
                            btnConfirm.setText("确认加入行程");
                            if (PilgrimAssistantStore.isRouteMissingOnLegacyServer(error)) {
                                // Legacy server doesn't have /actions/prepare yet -> update local plan selection cleanly
                                state.targetPlanId = newTargetPlanId;
                                state.targetPlanTitle = newTargetPlanTitle;
                                state.serverPrepared = false;
                                state.proposalHash = TourAgentModels.computeProposalHash(newTargetPlanId, state.items);
                                proposal.targetPlanId = newTargetPlanId;
                                proposal.targetPlanTitle = newTargetPlanTitle;
                                tvSubtitle.setText("将向「" + newTargetPlanTitle + "」新增 "
                                        + state.items.size() + " 处机位，确认后写入行程");
                                return;
                            }
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "切换目标行程预览未成功"),
                                    Toast.LENGTH_LONG
                            ).show();
                        });
                    }
                }
        );
    }

    private void handleProposalConfirm(
            @NonNull TourAgentModels.AgentCard proposal,
            @NonNull ProposalRuntimeState state,
            @NonNull MaterialCardView card,
            @NonNull TextView tvBadge,
            @NonNull TextView tvSubtitle,
            @NonNull LinearLayout layoutStops,
            @NonNull View layoutActions,
            @NonNull MaterialButton btnConfirm,
            @NonNull MaterialButton btnCancel,
            @NonNull MaterialButton btnOpenPlan,
            @NonNull Runnable renderCardBody
    ) {
        if (!authSession.isLoggedIn()) {
            Toast.makeText(activity, "请先在账号中心登录后再确认写入行程", Toast.LENGTH_SHORT).show();
            activity.startActivity(new Intent(activity, AccountActivity.class));
            return;
        }
        String authCred = authSession.getToken();

        // If already server-prepared (e.g. savedProposal or refreshed via target-plan switch), confirm directly!
        if (state.serverPrepared && !state.proposalId.isEmpty() && !state.proposalHash.isEmpty()) {
            executePreparedConfirmOnCard(
                    proposal,
                    state,
                    authCred,
                    card,
                    tvBadge,
                    tvSubtitle,
                    layoutActions,
                    btnConfirm,
                    btnCancel,
                    btnOpenPlan,
                    renderCardBody
            );
            return;
        }

        // Otherwise open ActionPrepareConfirmSheet so /actions/prepare runs & shows preview before confirm!
        PilgrimV01Sheets.showActionPrepareConfirmSheet(
                activity,
                apiClient,
                authCred,
                null,
                state.items,
                state.targetPlanId,
                state.targetPlanTitle,
                callbacks.getCurrentContext().locationName,
                confirmRes -> markProposalCardConfirmed(
                        proposal, state, confirmRes, card, tvBadge, tvSubtitle, layoutActions, btnOpenPlan)
        );
    }

    private void executePreparedConfirmOnCard(
            @NonNull TourAgentModels.AgentCard proposal,
            @NonNull ProposalRuntimeState state,
            @NonNull String authCred,
            @NonNull MaterialCardView card,
            @NonNull TextView tvBadge,
            @NonNull TextView tvSubtitle,
            @NonNull View layoutActions,
            @NonNull MaterialButton btnConfirm,
            @NonNull MaterialButton btnCancel,
            @NonNull MaterialButton btnOpenPlan,
            @NonNull Runnable renderCardBody
    ) {
        btnConfirm.setEnabled(false);
        btnCancel.setEnabled(false);
        btnConfirm.setText("正在确认写入…");

        apiClient.confirmPreparedAction(
                authCred,
                state.proposalId,
                state.targetPlanId,
                state.proposalHash,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt receipt) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            markProposalCardConfirmed(
                                    proposal,
                                    state,
                                    receipt.toLegacyConfirmResult(),
                                    card,
                                    tvBadge,
                                    tvSubtitle,
                                    layoutActions,
                                    btnOpenPlan
                            );
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            btnConfirm.setEnabled(true);
                            btnCancel.setEnabled(true);
                            btnConfirm.setText(proposal.confirmLabel);

                            if (error instanceof TourAgentApiClient.SitesApiException) {
                                TourAgentApiClient.SitesApiException ex = (TourAgentApiClient.SitesApiException) error;
                                if (ex.isAuthRequired()) {
                                    Toast.makeText(activity, "登录状态已失效，请先登录账号", Toast.LENGTH_SHORT).show();
                                    activity.startActivity(new Intent(activity, AccountActivity.class));
                                    return;
                                }
                                if (ex.isConflict()) {
                                    Toast.makeText(
                                            activity,
                                            "预览已过期或目标行程已发生变化，正在重新生成最新预览，请核对后再确认",
                                            Toast.LENGTH_LONG
                                    ).show();
                                    reprepareCardAfterConflict(
                                            proposal, state, authCred, btnConfirm, renderCardBody);
                                    return;
                                }
                            }
                            UiMotionHelper.shakeError(card);
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "写入行程未成功，请稍后重试"),
                                    Toast.LENGTH_LONG
                            ).show();
                        });
                    }
                }
        );
    }

    private void reprepareCardAfterConflict(
            @NonNull TourAgentModels.AgentCard proposal,
            @NonNull ProposalRuntimeState state,
            @NonNull String authCred,
            @NonNull MaterialButton btnConfirm,
            @NonNull Runnable renderCardBody
    ) {
        boolean isReorder = "travel_plan_reorder_stops".equals(state.actionType);
        btnConfirm.setEnabled(false);
        btnConfirm.setText("正在重做预览…");
        TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult> cb =
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult refreshed) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            state.applyPrepared(refreshed);
                            proposal.targetPlanId = state.targetPlanId;
                            proposal.targetPlanTitle = state.targetPlanTitle;
                            btnConfirm.setEnabled(true);
                            btnConfirm.setText(proposal.confirmLabel);
                            renderCardBody.run();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception err) {
                        mainHandler.post(() -> {
                            if (callbacks.isDestroyed()) return;
                            btnConfirm.setEnabled(true);
                            btnConfirm.setText(proposal.confirmLabel);
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(err, "暂时无法刷新预览，请稍后重试"),
                                    Toast.LENGTH_LONG
                            ).show();
                        });
                    }
                };

        if (isReorder && state.targetPlanId > 0) {
            List<Integer> ids = new ArrayList<>();
            for (TourAgentModels.OrderedStopRef r : state.proposedOrder) {
                ids.add(r.id);
            }
            apiClient.prepareReorderStopsAction(authCred, state.targetPlanId, ids, cb);
        } else if (state.targetPlanId > 0) {
            apiClient.prepareAppendStopsAction(authCred, state.targetPlanId, state.items, cb);
        } else {
            String locationName = callbacks.getCurrentContext().locationName;
            apiClient.prepareCreatePlanAction(
                    authCred,
                    state.targetPlanTitle.isEmpty() ? "圣地巡礼行程" : state.targetPlanTitle,
                    locationName.isEmpty() ? "巡礼目的地" : locationName,
                    state.items,
                    cb
            );
        }
    }

    private void markProposalCardConfirmed(
            @NonNull TourAgentModels.AgentCard proposal,
            @NonNull ProposalRuntimeState state,
            @NonNull TourAgentModels.AgentActionConfirmResult result,
            @NonNull MaterialCardView card,
            @NonNull TextView tvBadge,
            @NonNull TextView tvSubtitle,
            @NonNull View layoutActions,
            @NonNull MaterialButton btnOpenPlan
    ) {
        proposal.status = "confirmed";
        proposal.targetPlanId = result.planId;
        state.targetPlanId = result.planId;
        if (!result.planName.isEmpty()) {
            proposal.targetPlanTitle = result.planName;
            state.targetPlanTitle = result.planName;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        tvBadge.setText("已写入行程");
        AgentComposerDockHelper.styleSuccessBadgePill(activity, tvBadge, palette);
        card.setStrokeColor(AgentComposerDockHelper.successStrokeColor(palette));
        String skipPart = result.skippedCount > 0 ? "（已跳过重复站点 " + result.skippedCount + " 处）" : "";
        tvSubtitle.setText(result.message + skipPart);
        layoutActions.setVisibility(View.GONE);
        btnOpenPlan.setVisibility(View.VISIBLE);
        UiMotionHelper.flashAmberBorder(card);
        View stampOverlay = card.findViewById(R.id.tvProposalStampOverlay);
        if (stampOverlay != null) {
            UiMotionHelper.playPersistentStamp(stampOverlay);
        } else {
            UiMotionHelper.confirm(card);
        }
        Toast.makeText(activity, result.message, Toast.LENGTH_SHORT).show();
        callbacks.onPersistSession();
        callbacks.onPendingCountChanged();
    }

    private void renderTimelineStops(
            @NonNull LinearLayout container,
            @NonNull List<TourAgentModels.AgentStopItem> stops,
            @NonNull AppThemeStyler.Palette palette
    ) {
        LayoutInflater inflater = LayoutInflater.from(activity);
        boolean collapsible = stops.size() > INITIAL_TIMELINE_VISIBLE_STOPS;
        int visibleLimit = collapsible ? INITIAL_TIMELINE_VISIBLE_STOPS : stops.size();

        LinearLayout extraContainer = null;
        if (collapsible) {
            extraContainer = new LinearLayout(activity);
            extraContainer.setOrientation(LinearLayout.VERTICAL);
            extraContainer.setVisibility(View.GONE);
        }

        for (int i = 0; i < stops.size(); i++) {
            TourAgentModels.AgentStopItem stop = stops.get(i);
            LinearLayout targetParent = (collapsible && i >= visibleLimit) ? extraContainer : container;
            View node = inflater.inflate(R.layout.item_travel_stop_node, targetParent, false);
            View topLine = node.findViewById(R.id.viewStopLineTop);
            View bottomLine = node.findViewById(R.id.viewStopLineBottom);
            TextView tvNum = node.findViewById(R.id.tvStopNumber);
            TextView tvName = node.findViewById(R.id.tvStopName);
            TextView tvBadge = node.findViewById(R.id.tvStopBadge);
            View layoutAddr = node.findViewById(R.id.layoutStopAddress);
            TextView tvAddr = node.findViewById(R.id.tvStopAddress);
            TextView tvDesc = node.findViewById(R.id.tvStopDescription);
            MaterialCardView stopCard = node.findViewById(R.id.cardStopItem);

            topLine.setVisibility(i == 0 ? View.INVISIBLE : View.VISIBLE);
            bottomLine.setVisibility(i == stops.size() - 1 ? View.INVISIBLE : View.VISIBLE);
            tvNum.setText(String.format(Locale.US, "%02d", i + 1));
            tvName.setText(stop.name);
            tvName.setTextColor(palette.textPrimary);

            boolean isExisting = "existing".equals(stop.statusTag);
            tvBadge.setText(isExisting ? "已有站点" : "+ 拟新增");
            tvBadge.setTextColor(isExisting ? palette.textSecondary : palette.primary);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(99));
            badgeBg.setColor(isExisting ? palette.placeholderBg : palette.softPrimaryBg);
            tvBadge.setBackground(badgeBg);

            String distLabel = stop.buildDistanceLabel();
            String addrText = !stop.address.isEmpty() ? stop.address : distLabel;
            if (!addrText.isEmpty()) {
                layoutAddr.setVisibility(View.VISIBLE);
                tvAddr.setText(addrText);
                tvAddr.setTextColor(palette.textSecondary);
            } else {
                layoutAddr.setVisibility(View.GONE);
            }

            String descText = !stop.episode.isEmpty()
                    ? stop.episode + (stop.description.isEmpty() ? "" : " · " + stop.description)
                    : stop.description;
            if (!descText.isEmpty()) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(descText);
                tvDesc.setTextColor(palette.textBody);
            } else {
                tvDesc.setVisibility(View.GONE);
            }

            if (stopCard != null) {
                stopCard.setCardBackgroundColor(palette.surfaceElevated);
                stopCard.setStrokeColor(palette.stroke);
                // Add walk time & opening-hours / closing-soon semantic pills inside card body
                String hoursBadge = PilgrimAssistantStore.formatStopHoursBadge(stop);
                boolean showWalkPill = !distLabel.isEmpty() && !distLabel.equals(addrText);
                if ((showWalkPill || !hoursBadge.isEmpty()) && stopCard.getChildCount() > 0
                        && stopCard.getChildAt(0) instanceof LinearLayout) {
                    LinearLayout cardInner = (LinearLayout) stopCard.getChildAt(0);
                    LinearLayout pillRow = new LinearLayout(activity);
                    pillRow.setOrientation(LinearLayout.HORIZONTAL);
                    pillRow.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    pLp.topMargin = dp(6);
                    pillRow.setLayoutParams(pLp);

                    if (showWalkPill) {
                        pillRow.addView(createCompactChip(
                                distLabel,
                                palette.primary,
                                palette.softPrimaryBg,
                                palette.stroke
                        ));
                    }
                    if (!hoursBadge.isEmpty()) {
                        boolean closingSoon = PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(stop.openHoursStatus);
                        boolean unknown = PilgrimAssistantStore.HOURS_UNKNOWN.equals(stop.openHoursStatus);
                        int fg = closingSoon
                                ? (palette.isDark ? Color.parseColor("#FCD34D") : Color.parseColor("#9A5400"))
                                : (unknown
                                ? palette.textSecondary
                                : (palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58")));
                        int bgColor = closingSoon
                                ? (palette.isDark ? Color.parseColor("#3B2C17") : Color.parseColor("#FFF7E6"))
                                : (unknown
                                ? palette.surface
                                : (palette.isDark ? Color.parseColor("#16372C") : Color.parseColor("#EAF8F1")));
                        int stroke = closingSoon
                                ? (palette.isDark ? Color.parseColor("#6B4B1E") : Color.parseColor("#F4D49C"))
                                : (unknown
                                ? palette.stroke
                                : (palette.isDark ? Color.parseColor("#245B49") : Color.parseColor("#BEEAD3")));
                        TextView tvHrs = createCompactChip(hoursBadge, fg, bgColor, stroke);
                        if (showWalkPill) {
                            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                            hLp.setMarginStart(dp(6));
                            pillRow.addView(tvHrs, hLp);
                        } else {
                            pillRow.addView(tvHrs);
                        }
                    }
                    cardInner.addView(pillRow);
                }
            }
            targetParent.addView(node);
        }

        if (collapsible && extraContainer != null) {
            final int hiddenCount = stops.size() - visibleLimit;
            final LinearLayout extraRef = extraContainer;
            container.addView(extraRef);

            MaterialButton btnExpand = new MaterialButton(activity);
            btnExpand.setText("展开其余 " + hiddenCount + " 站 ▾");
            btnExpand.setAllCaps(false);
            btnExpand.setTextSize(12f);
            btnExpand.setCornerRadius(dp(12));
            btnExpand.setMinHeight(dp(34));
            btnExpand.setInsetTop(0);
            btnExpand.setInsetBottom(0);
            btnExpand.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            btnExpand.setTextColor(palette.primary);
            btnExpand.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btnExpand.setStrokeWidth(dp(1));
            LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            exLp.bottomMargin = dp(6);
            btnExpand.setLayoutParams(exLp);
            UiMotionHelper.attachSpringPress(btnExpand);
            btnExpand.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                boolean expand = extraRef.getVisibility() != View.VISIBLE;
                extraRef.setVisibility(expand ? View.VISIBLE : View.GONE);
                btnExpand.setText(expand ? "收起部分站点 ▴" : ("展开其余 " + hiddenCount + " 站 ▾"));
                if (expand) {
                    UiMotionHelper.softFadeSlideIn(extraRef, dp(6));
                }
            });
            container.addView(btnExpand);
        }
    }

    @NonNull
    private TextView createCompactChip(
            @NonNull String text,
            int textColor,
            int bgColor,
            int strokeColor
    ) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(10.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(textColor);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        tv.setBackground(bg);
        return tv;
    }

    private int dp(int value) {
        return AgentComposerDockHelper.dp(activity, value);
    }
}
