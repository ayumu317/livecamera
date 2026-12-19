package com.example.livecamera;

import static com.example.livecamera.PilgrimSheetUiKit.*;
import static com.example.livecamera.PilgrimV01Sheets.TAG_GUIDE_EXPLAIN_DETAIL_BUTTON;
import static com.example.livecamera.PilgrimV01Sheets.TAG_GUIDE_SCENE_EVIDENCE_CARD;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;

import java.util.Collections;
import java.util.List;

/**
 * Section 2: Layered Guide Sheet + Opt-In Detailed Analysis ("explain_detail" + SceneEvidence).
 */
final class PilgrimLayeredGuideSheet {

    private PilgrimLayeredGuideSheet() {
    }

    static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @NonNull PilgrimV01Sheets.GuideActionCallback callback
    ) {
        TourAuthSession authSession = new TourAuthSession(activity);
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        showLayeredGuideSheet(
                activity,
                contextSnapshot,
                spotConfirmed,
                verifiedEpisodeCitation,
                new TourAgentApiClient(activity),
                authCred,
                authSession.getCurrentAppUserId(),
                null,
                Collections.emptyList(),
                callback
        );
    }

    static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @NonNull PilgrimV01Sheets.GuideActionCallback callback
    ) {
        AgentModelSettings settings = new AgentModelSettings(activity);
        AgentModelSettings.ResolvedEndpoint fallbackDirect = settings.resolveEffectiveDirectEndpoint();
        if (fallbackDirect == null) {
            fallbackDirect = settings.resolveFallbackDirectEndpoint();
        }
        showLayeredGuideSheet(
                activity,
                contextSnapshot,
                spotConfirmed,
                verifiedEpisodeCitation,
                apiClient,
                authCred,
                appUserId,
                sessionId,
                history,
                fallbackDirect,
                callback
        );
    }

    static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @Nullable AgentModelSettings.ResolvedEndpoint fallbackDirectEndpoint,
            @NonNull PilgrimV01Sheets.GuideActionCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final TourAgentModels.AgentContextSnapshot ctx = contextSnapshot == null
                ? TourAgentModels.AgentContextSnapshot.empty()
                : contextSnapshot;
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final PilgrimAssistantStore.GuidePresentation guide =
                PilgrimAssistantStore.buildGuidePresentation(ctx, spotConfirmed, verifiedEpisodeCitation);

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String ctxLabel = ctx.buildContextLabel();
        final String subtitle = ctxLabel.isEmpty()
                ? "现场导览讲解，按需展开深度解读"
                : ctxLabel;
        final LinearLayout root = createStyledSheetRoot(activity, palette, "现场导游解说", subtitle);
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Status badges row (wrapping ChipGroup prevents right-edge clipping)
        ChipGroup statusRow = new ChipGroup(activity);
        statusRow.setSingleLine(false);
        statusRow.setChipSpacingHorizontal(dp(activity, 8));
        statusRow.setChipSpacingVertical(dp(activity, 6));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.bottomMargin = dp(activity, 12);
        statusRow.setLayoutParams(srLp);

        if (!spotConfirmed && !ctx.animeName.isEmpty()) {
            statusRow.addView(createPillBadge(
                    activity,
                    "作品已确认 · 机位待确认",
                    amberTextColor(palette),
                    amberBgColor(palette)
            ));
        } else if (spotConfirmed && !ctx.animeName.isEmpty()) {
            statusRow.addView(createPillBadge(
                    activity,
                    "作品与机位已确认",
                    emeraldTextColor(palette),
                    emeraldBgColor(palette)
            ));
            TextView beatBadge = createPillBadge(
                    activity,
                    guide.hasVerifiedSceneBeat ? "已核实画面线索" : PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE,
                    guide.hasVerifiedSceneBeat ? palette.primary : amberTextColor(palette),
                    guide.hasVerifiedSceneBeat ? palette.softPrimaryBg : amberBgColor(palette)
            );
            statusRow.addView(beatBadge);
        } else {
            statusRow.addView(createPillBadge(
                    activity,
                    "尚未选定关联作品",
                    palette.textSecondary,
                    palette.surfaceElevated
            ));
        }
        content.addView(statusRow);

        // Spoiler-free brief guide card
        MaterialCardView briefCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 18);
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bcLp.bottomMargin = dp(activity, 12);
        briefCard.setLayoutParams(bcLp);

        LinearLayout briefInner = new LinearLayout(activity);
        briefInner.setOrientation(LinearLayout.VERTICAL);
        briefInner.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        TextView tvBriefTitle = new TextView(activity);
        tvBriefTitle.setText("现场导览要点");
        tvBriefTitle.setTextColor(palette.primary);
        tvBriefTitle.setTextSize(13f);
        tvBriefTitle.setTypeface(null, Typeface.BOLD);
        briefInner.addView(tvBriefTitle);

        TextView tvBriefBody = new TextView(activity);
        tvBriefBody.setText(guide.briefSpoilerFree);
        tvBriefBody.setTextColor(palette.textPrimary);
        tvBriefBody.setTextSize(14.5f);
        tvBriefBody.setLineSpacing(dp(activity, 4), 1f);
        tvBriefBody.setTextIsSelectable(true);
        LinearLayout.LayoutParams bbBodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bbBodyLp.topMargin = dp(activity, 8);
        briefInner.addView(tvBriefBody, bbBodyLp);

        briefCard.addView(briefInner);
        content.addView(briefCard);

        // Primary contextual action (confirm spot OR user-tapped navigation)
        if (!spotConfirmed && !ctx.animeName.isEmpty()) {
            MaterialButton btnConfirmSpot = createPrimaryButton(
                    activity, palette, "确认当前机位，解锁场景解说与导航");
            LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            csLp.bottomMargin = dp(activity, 10);
            btnConfirmSpot.setLayoutParams(csLp);
            btnConfirmSpot.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onConfirmSpotRequested();
            });
            content.addView(btnConfirmSpot);
        } else if (spotConfirmed) {
            MaterialButton btnNavigate = createPrimaryButton(activity, palette, "导航前往此机位");
            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            navLp.bottomMargin = dp(activity, 10);
            btnNavigate.setLayoutParams(navLp);
            btnNavigate.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onNavigateSpotRequested();
            });
            content.addView(btnNavigate);
        }

        // Opt-In Detailed Analysis button ("查看详细解读") -> requests intent:"explain_detail"
        final MaterialButton btnToggleDetail = createSoftButton(
                activity, palette, "查看详细解读");
        btnToggleDetail.setTag(TAG_GUIDE_EXPLAIN_DETAIL_BUTTON);
        btnToggleDetail.setContentDescription(TAG_GUIDE_EXPLAIN_DETAIL_BUTTON);
        LinearLayout.LayoutParams tdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tdLp.bottomMargin = dp(activity, 10);
        btnToggleDetail.setLayoutParams(tdLp);
        content.addView(btnToggleDetail);

        final MaterialCardView detailCard = createTintedCard(
                activity,
                palette.surfaceElevated,
                withAlpha(palette.primary, palette.isDark ? 120 : 80),
                18
        );
        detailCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dcLp.bottomMargin = dp(activity, 10);
        detailCard.setLayoutParams(dcLp);

        final LinearLayout detailInner = new LinearLayout(activity);
        detailInner.setOrientation(LinearLayout.VERTICAL);
        detailInner.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        final LinearLayout evidenceHolder = new LinearLayout(activity);
        evidenceHolder.setOrientation(LinearLayout.VERTICAL);
        evidenceHolder.setTag(TAG_GUIDE_SCENE_EVIDENCE_CARD);
        detailInner.addView(evidenceHolder);

        final TextView tvDetailBody = new TextView(activity);
        tvDetailBody.setTextColor(palette.textBody);
        tvDetailBody.setTextSize(13.8f);
        tvDetailBody.setLineSpacing(dp(activity, 4), 1f);
        tvDetailBody.setTextIsSelectable(true);
        detailInner.addView(tvDetailBody);

        MaterialButton btnAskChat = createOutlinedButton(activity, palette, "在对话中继续追问详情");
        LinearLayout.LayoutParams askLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        askLp.topMargin = dp(activity, 12);
        btnAskChat.setLayoutParams(askLp);
        btnAskChat.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String prompt = buildExplainDetailPrompt(ctx);
            dialog.dismiss();
            callback.onAskDetailedInChat(prompt);
        });
        detailInner.addView(btnAskChat);

        detailCard.addView(detailInner);
        content.addView(detailCard);

        final boolean[] detailFetchedOnce = {false};
        final boolean[] detailLoading = {false};

        final Runnable renderFallbackDetail = () -> {
            evidenceHolder.removeAllViews();
            evidenceHolder.addView(createSceneEvidenceBlockView(
                    activity, palette, ctx.sceneEvidence, ctx, spotConfirmed));
            String fallbackBody = guide.detailedAnalysis;
            if ((ctx.sceneEvidence == null || !ctx.sceneEvidence.isSceneVerified())
                    && !fallbackBody.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE)) {
                fallbackBody = fallbackBody + "\n• " + PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE;
            }
            tvDetailBody.setText(fallbackBody);
        };

        renderFallbackDetail.run();

        btnToggleDetail.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            boolean reveal = detailCard.getVisibility() != View.VISIBLE;
            detailCard.setVisibility(reveal ? View.VISIBLE : View.GONE);
            btnToggleDetail.setText(reveal ? "收起详细解读" : "查看详细解读");
            if (!reveal) {
                return;
            }
            UiMotionHelper.softFadeSlideIn(detailCard, dp(activity, 10));
            if (detailFetchedOnce[0] || detailLoading[0] || apiClient == null
                    || (ctx.animeName.isEmpty() && ctx.locationName.isEmpty())) {
                return;
            }
            detailLoading[0] = true;
            tvDetailBody.setText("正在获取作品、机位与分镜核实详情…");
            TourAgentModels.AgentContextSnapshot outboundSnapshot =
                    ctx.withSpotConfirmed(spotConfirmed, spotConfirmed ? ctx.pointId : "");
            List<TourAgentModels.AgentChatMessage> safeHistory =
                    history == null ? Collections.emptyList() : history;
            apiClient.chat(
                    sessionId,
                    buildExplainDetailPrompt(ctx),
                    "explain_detail",
                    safeHistory,
                    outboundSnapshot,
                    authCred,
                    appUserId,
                    fallbackDirectEndpoint,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.AgentTurnResult>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.AgentTurnResult result) {
                            MAIN_HANDLER.post(() -> {
                                detailLoading[0] = false;
                                detailFetchedOnce[0] = true;
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) {
                                    return;
                                }
                                callback.onDetailedAnalysisLoaded(result);
                                TourAgentModels.SceneEvidence ev = result.sceneEvidence != null
                                        ? result.sceneEvidence
                                        : ctx.sceneEvidence;
                                evidenceHolder.removeAllViews();
                                evidenceHolder.addView(createSceneEvidenceBlockView(
                                        activity, palette, ev, ctx, spotConfirmed));
                                String replyText = PilgrimAssistantStore.scrubTechnicalJargon(result.reply);
                                if (replyText.isEmpty()) {
                                    replyText = guide.detailedAnalysis;
                                }
                                if ((ev == null || !ev.isSceneVerified())
                                        && !replyText.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE)) {
                                    replyText = replyText + "\n• " + PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE;
                                }
                                tvDetailBody.setText(replyText);
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                detailLoading[0] = false;
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) {
                                    return;
                                }
                                renderFallbackDetail.run();
                            });
                        }
                    }
            );
        });

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    @NonNull
    private static String buildExplainDetailPrompt(@NonNull TourAgentModels.AgentContextSnapshot ctx) {
        if (ctx.animeName.isEmpty()) {
            return "请帮我介绍当前地点的巡礼看点、构图角度和周边延伸路线。";
        }
        String placePart = ctx.locationName.isEmpty() ? "" : "在「" + ctx.locationName + "」";
        return "请继续为我详细解读《" + ctx.animeName + "》" + placePart
                + "的角色关系、场景意义与拍摄建议；若具体动画桥段暂无确凿记录，请如实注明待核实。";
    }

    /**
     * Reusable SceneEvidence verification view used both in Layered Guide Sheet and AgentAssistantController chat feed.
     */
    @NonNull
    static View createSceneEvidenceBlockView(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable TourAgentModels.SceneEvidence evidence,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean spotConfirmed
    ) {
        PilgrimAssistantStore.SceneEvidencePresentation pres =
                PilgrimAssistantStore.presentSceneEvidence(evidence, ctx, spotConfirmed);

        MaterialCardView card = createTintedCard(
                activity,
                palette.surface,
                palette.stroke,
                14
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 10);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        TextView tvHead = new TextView(activity);
        tvHead.setText("取景核实状态");
        tvHead.setTextColor(palette.textSecondary);
        tvHead.setTextSize(11.5f);
        tvHead.setTypeface(null, Typeface.BOLD);
        inner.addView(tvHead);

        // Separate verification status pills for Work / Spot / Shot (wraps cleanly on narrow cards)
        ChipGroup pillRow = new ChipGroup(activity);
        pillRow.setSingleLine(false);
        pillRow.setChipSpacingHorizontal(dp(activity, 6));
        pillRow.setChipSpacingVertical(dp(activity, 6));
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(activity, 6);
        pillRow.setLayoutParams(prLp);

        TextView workPill = createPillBadge(
                activity,
                pres.workStatusLabel,
                pres.workVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.workVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(workPill);

        TextView spotPill = createPillBadge(
                activity,
                pres.spotStatusLabel,
                pres.spotVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.spotVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(spotPill);

        TextView scenePill = createPillBadge(
                activity,
                pres.sceneStatusLabel,
                pres.sceneVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.sceneVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(scenePill);
        inner.addView(pillRow);

        if (pres.sceneVerified) {
            StringBuilder beatLine = new StringBuilder("已核实分镜：");
            if (!pres.episodeLabel.isEmpty()) {
                beatLine.append(pres.episodeLabel);
            }
            if (!pres.timestampLabel.isEmpty()) {
                if (!pres.episodeLabel.isEmpty()) beatLine.append(" · ");
                beatLine.append("时码 ").append(pres.timestampLabel);
            }
            if (!pres.noteText.isEmpty()) {
                beatLine.append(" · ").append(pres.noteText);
            }
            TextView tvBeat = new TextView(activity);
            tvBeat.setText(beatLine.toString());
            tvBeat.setTextColor(emeraldTextColor(palette));
            tvBeat.setTextSize(12.5f);
            tvBeat.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = dp(activity, 8);
            inner.addView(tvBeat, bLp);

            if (!pres.sourceUrl.isEmpty() || !pres.workUrl.isEmpty()) {
                LinearLayout linkRow = new LinearLayout(activity);
                linkRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lrLp.topMargin = dp(activity, 6);
                linkRow.setLayoutParams(lrLp);

                if (!pres.sourceUrl.isEmpty()) {
                    MaterialButton btnSceneSrc = createCompactActionButton(
                            activity, "查看分镜来源 ↗", palette.primary, palette.softPrimaryBg);
                    LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    s1Lp.setMarginEnd(dp(activity, 8));
                    btnSceneSrc.setLayoutParams(s1Lp);
                    btnSceneSrc.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        openExternalUrl(activity, pres.sourceUrl);
                    });
                    linkRow.addView(btnSceneSrc);
                }
                if (!pres.workUrl.isEmpty()) {
                    MaterialButton btnWorkSrc = createCompactActionButton(
                            activity, "作品资料 ↗", palette.primary, palette.softPrimaryBg);
                    btnWorkSrc.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        openExternalUrl(activity, pres.workUrl);
                    });
                    linkRow.addView(btnWorkSrc);
                }
                inner.addView(linkRow);
            }
        } else {
            TextView tvUnverifiedTag = createPillBadge(
                    activity,
                    PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE,
                    amberTextColor(palette),
                    amberBgColor(palette)
            );
            LinearLayout.LayoutParams uvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            uvLp.topMargin = dp(activity, 8);
            inner.addView(tvUnverifiedTag, uvLp);

            if (!pres.noteText.isEmpty()) {
                TextView tvNote = new TextView(activity);
                tvNote.setText(pres.noteText);
                tvNote.setTextColor(palette.textSecondary);
                tvNote.setTextSize(12f);
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nLp.topMargin = dp(activity, 4);
                inner.addView(tvNote, nLp);
            }
        }

        card.addView(inner);
        return card;
    }

}
