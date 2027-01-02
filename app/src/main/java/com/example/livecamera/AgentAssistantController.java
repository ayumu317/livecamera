package com.example.livecamera;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

/**
 * Shared controller rendering the built-in pilgrimage navigator Agent workspace inside both
 * the 75%-height contextual BottomSheet and the full-screen AgentAssistantActivity.
 */
public final class AgentAssistantController {

    public interface HostCallbacks {
        void onPendingCountChanged(int pendingProposals);

        void onOpenTravelPlans();

        void onRequestClose();

        default void onSidebarStateChanged() {
        }

        default boolean onRequestVoiceDictation() {
            return false;
        }
    }

    private static final class AssistantBubbleViews {
        @NonNull final LinearLayout container;
        @NonNull final TextView tvBadge;
        @NonNull final LinearLayout traceBox;
        @NonNull final LinearLayout traceHeaderRow;
        @NonNull final View traceLiveDot;
        @NonNull final TextView tvTraceStatusIcon;
        @NonNull final TextView tvTraceHeader;
        @NonNull final TextView tvTraceCountBadge;
        @NonNull final ImageView ivTraceChevron;
        @NonNull final LinearLayout traceContentContainer;
        @NonNull final LinearLayout traceStepsContainer;
        @NonNull final LinearLayout traceThinkingContainer;
        @NonNull final TextView tvTraceThinkingBody;
        boolean traceExpanded = false;
        boolean traceUserToggled = false;
        @NonNull final TextView tvBody;
        @NonNull final LinearLayout bodyBlocksContainer;
        @NonNull final LinearLayout footerActions;
        @NonNull final String audioItemKey;
        @NonNull final TextView btnAudioSpeak;
        @NonNull final TextView btnAudioSpeed;

        AssistantBubbleViews(
                @NonNull LinearLayout container,
                @NonNull TextView tvBadge,
                @NonNull LinearLayout traceBox,
                @NonNull LinearLayout traceHeaderRow,
                @NonNull View traceLiveDot,
                @NonNull TextView tvTraceStatusIcon,
                @NonNull TextView tvTraceHeader,
                @NonNull TextView tvTraceCountBadge,
                @NonNull ImageView ivTraceChevron,
                @NonNull LinearLayout traceContentContainer,
                @NonNull LinearLayout traceStepsContainer,
                @NonNull LinearLayout traceThinkingContainer,
                @NonNull TextView tvTraceThinkingBody,
                @NonNull TextView tvBody,
                @NonNull LinearLayout bodyBlocksContainer,
                @NonNull LinearLayout footerActions,
                @NonNull String audioItemKey,
                @NonNull TextView btnAudioSpeak,
                @NonNull TextView btnAudioSpeed
        ) {
            this.container = container;
            this.tvBadge = tvBadge;
            this.traceBox = traceBox;
            this.traceHeaderRow = traceHeaderRow;
            this.traceLiveDot = traceLiveDot;
            this.tvTraceStatusIcon = tvTraceStatusIcon;
            this.tvTraceHeader = tvTraceHeader;
            this.tvTraceCountBadge = tvTraceCountBadge;
            this.ivTraceChevron = ivTraceChevron;
            this.traceContentContainer = traceContentContainer;
            this.traceStepsContainer = traceStepsContainer;
            this.traceThinkingContainer = traceThinkingContainer;
            this.tvTraceThinkingBody = tvTraceThinkingBody;
            this.tvBody = tvBody;
            this.bodyBlocksContainer = bodyBlocksContainer;
            this.footerActions = footerActions;
            this.audioItemKey = audioItemKey;
            this.btnAudioSpeak = btnAudioSpeak;
            this.btnAudioSpeed = btnAudioSpeed;
        }
    }

    private final AppCompatActivity activity;
    private final HostCallbacks hostCallbacks;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TourAgentApiClient apiClient;
    private final TourAuthSession authSession;
    private final AgentModelSettings modelSettings;
    private final PilgrimAssistantStore pilgrimStore;
    private final AgentSessionStore sessionStore;
    private final AgentComposerDockHelper composerDockHelper;
    private final AgentSpotCarouselBinder spotCarouselBinder;
    private final AgentProposalCardBinder proposalCardBinder;
    private final PilgrimAudioGuideHelper.AudioGuidePlayer audioGuidePlayer;
    private final List<AssistantBubbleViews> renderedAssistantBubbles = new ArrayList<>();
    private int audioBubbleSequence = 0;

    private final List<TourAgentModels.AgentChatMessage> messages = new ArrayList<>();
    private final List<TourAgentModels.AgentCard> activeProposals = new ArrayList<>();

    private TourAgentModels.AgentContextSnapshot currentContext;
    private boolean spotConfirmed;
    @NonNull private String anchorLocationKey;
    @Nullable private PilgrimAssistantStore.WorkRouteDraft latestReceivedRouteDraft;
    @Nullable private TourAgentModels.ActionPrepareResult latestSavedProposal;
    @Nullable private AppAgentBridge.LiveAppTelemetry liveTelemetry;
    private String compressedSummary = "";
    private int foldedTurnCount = 0;
    private int compressionCount = 0;
    private boolean isCompacting = false;
    private TourInfoApiClient planClient;
    private final TravelPlanConversation planConversation = new TravelPlanConversation();
    private volatile int planActionId;
    private int discoveryRequest = -1;
    private String discoveryChat, discoveryOwner, lastDiscoveryChannel, discoveryPrompt;

    private String discoveryChannel(AgentModelSettings.ResolvedEndpoint ep) {
        return modelSettings.getActiveCustomProfileId() + "|" + ep.baseUrl + "|" + ep.modelId;
    }
    private volatile String sessionId = "";
    private String currentSessionTitle = "";
    private String currentProjectId = "";
    private String currentSessionCreatedAt = "";
    private boolean currentSessionPinned = false;
    private volatile boolean isRequestRunning = false;
    private volatile boolean destroyed = false;

    @NonNull private String carriedContextPhotoUri = "";
    @Nullable private final TextView tvPilgrimVisionFallbackBadge;
    @Nullable private Runnable onSidebarStateChanged;
    private final NestedScrollView scrollMessages;
    @Nullable private final MaterialButton btnScrollBottom;
    private final View cardWelcome;
    private final LinearLayout layoutFeed;

    @Nullable private AssistantBubbleViews activeStreamingBubble;
    private final List<AgentTraceSummaryHelper.TraceStep> activeTraceSteps = new ArrayList<>();
    private final StringBuilder activeTraceReasoning = new StringBuilder();
    private boolean activeTraceThinkingLive = false;
    private boolean activeTraceAutoCollapsed = false;
    @Nullable private ObjectAnimator tracePulseAnimator;
    private long streamingReasoningStartMs = 0L;
    private boolean userPausedAutoScroll = false;
    @NonNull private String activeRequestPrompt = "";
    @NonNull private String activeRequestIntent = "";
    @NonNull private String activeStreamedContent = "";

    public AgentAssistantController(
            @NonNull AppCompatActivity activity,
            @NonNull View workspaceRoot,
            @Nullable TourAgentModels.AgentContextSnapshot initialContext,
            @NonNull HostCallbacks hostCallbacks
    ) {
        this.activity = activity;
        this.hostCallbacks = hostCallbacks;
        this.currentContext = initialContext == null ? TourAgentModels.AgentContextSnapshot.empty() : initialContext;
        this.spotConfirmed = this.currentContext.spotConfirmed;
        this.anchorLocationKey = !this.currentContext.locationName.isEmpty()
                ? this.currentContext.locationName
                : this.currentContext.address;
        this.apiClient = new TourAgentApiClient(activity);
        this.authSession = new TourAuthSession(activity);
        this.modelSettings = new AgentModelSettings(activity);
        this.pilgrimStore = new PilgrimAssistantStore(activity);
        this.sessionStore = new AgentSessionStore(activity);

        this.carriedContextPhotoUri = AgentComposerDockHelper.readCarriedPhotoUriFromIntent(activity.getIntent());
        this.tvPilgrimVisionFallbackBadge = workspaceRoot.findViewById(R.id.tvPilgrimVisionFallbackBadge);
        this.scrollMessages = workspaceRoot.findViewById(R.id.scrollAgentMessages);
        this.btnScrollBottom = workspaceRoot.findViewById(R.id.btnAgentScrollBottom);
        this.cardWelcome = workspaceRoot.findViewById(R.id.cardAgentWelcome);
        LinearLayout layoutDynamicSuggestions = workspaceRoot.findViewById(R.id.layoutAgentDynamicSuggestions);
        this.layoutFeed = workspaceRoot.findViewById(R.id.layoutAgentFeed);

        this.composerDockHelper = new AgentComposerDockHelper(
                activity,
                workspaceRoot,
                modelSettings,
                authSession,
                new AgentComposerDockHelper.Callbacks() {
                    @Override
                    public boolean isDestroyed() {
                        return destroyed;
                    }

                    @Override
                    public boolean isRequestRunning() {
                        return isRequestRunning;
                    }

                    @Override
                    public void onClearContextClicked() {
                        currentContext = TourAgentModels.AgentContextSnapshot.empty();
                        carriedContextPhotoUri = "";
                        spotConfirmed = false;
                        anchorLocationKey = "";
                        refreshContextPill();
                        refreshPilgrimV01Strip();
                        spotCarouselBinder.refreshWelcomeSuggestions(currentContext, liveTelemetry, true);
                        refreshContextMeter();
                        persistCurrentSessionIfNonEmpty();
                    }

                    @Override
                    public void onCancelRequestClicked() {
                        cancelActiveRequestGracefully();
                    }

                    @Override
                    public void onSubmitInputText(@NonNull String text) {
                        submitPrompt(text, "");
                    }

                    @Override
                    public void onModelControlsChanged() {
                        refreshModelControls();
                    }

                    @Override
                    public void onContextMeterRefreshRequested() {
                        refreshContextMeter();
                    }

                    @Override
                    public void onTriggerManualCompaction() {
                        triggerContextCompaction(true, null);
                    }

                    @Override
                    public void onRecheckLiveAppChannel() {
                        refreshLiveAppChannel(true);
                    }

                    @Override
                    public void onVoiceInputClicked() {
                        if (!PilgrimVoiceInputHelper.isVoiceInputAvailable(activity)) {
                            Toast.makeText(activity, "当前设备暂未安装系统语音输入服务", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!hostCallbacks.onRequestVoiceDictation()) {
                            Toast.makeText(activity, "请在完整巡礼助手页使用语音输入", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );

        this.audioGuidePlayer = new PilgrimAudioGuideHelper.AudioGuidePlayer(
                activity,
                (playing, activeKey, speed, statusHint) -> mainHandler.post(() -> {
                    if (destroyed) {
                        return;
                    }
                    if (statusHint != null && !statusHint.trim().isEmpty()) {
                        Toast.makeText(activity, statusHint, Toast.LENGTH_SHORT).show();
                    }
                    refreshAssistantAudioControls(playing, activeKey, speed);
                })
        );

        this.spotCarouselBinder = new AgentSpotCarouselBinder(
                activity,
                workspaceRoot,
                cardWelcome,
                layoutDynamicSuggestions,
                new AgentSpotCarouselBinder.Callbacks() {
                    @Override
                    public boolean isDestroyed() {
                        return destroyed;
                    }

                    @Nullable
                    @Override
                    public AppAgentBridge.LiveAppTelemetry getLiveTelemetry() {
                        return liveTelemetry;
                    }

                    @Override
                    public void onSubmitPrompt(@NonNull String prompt, @NonNull String explicitIntent) {
                        submitPrompt(prompt, explicitIntent);
                    }
                }
        );

        this.proposalCardBinder = new AgentProposalCardBinder(
                activity,
                mainHandler,
                apiClient,
                authSession,
                new AgentProposalCardBinder.Callbacks() {
                    @Override
                    public boolean isDestroyed() {
                        return destroyed;
                    }

                    @NonNull
                    @Override
                    public TourAgentModels.AgentContextSnapshot getCurrentContext() {
                        return currentContext;
                    }

                    @Override
                    public void onOpenRouteDraftsSheet() {
                        openRouteDraftsSheet();
                    }

                    @Override
                    public void onOpenTravelPlans() {
                        hostCallbacks.onOpenTravelPlans();
                    }

                    @Override
                    public void onPersistSession() {
                        persistCurrentSessionIfNonEmpty();
                    }

                    @Override
                    public void onPendingCountChanged() {
                        notifyPendingCount();
                    }
                }
        );

        bindInteractions();
        refreshContextPill();
        refreshModelControls();
        spotCarouselBinder.refreshWelcomeSuggestions(currentContext, liveTelemetry, false);
        refreshLiveAppChannel(false);
        refreshContextMeter();
        updateSendButtonState(false);
        spotCarouselBinder.animateWelcomeEntry();

        if (!currentContext.initialPrompt.isEmpty()) {
            mainHandler.postDelayed(() -> {
                if (!destroyed) {
                    submitPrompt(currentContext.initialPrompt, currentContext.initialIntent);
                }
            }, 120L);
        }
    }

    @NonNull
    public TourAgentModels.AgentContextSnapshot getCurrentContext() {
        return currentContext;
    }

    @Nullable
    public TourAgentModels.SceneEvidence getLatestSceneEvidence() {
        return currentContext.sceneEvidence;
    }

    @Nullable
    public TourAgentModels.ActionPrepareResult getLatestSavedProposal() {
        return latestSavedProposal;
    }

    public void setOnSidebarStateChanged(@Nullable Runnable listener) {
        this.onSidebarStateChanged = listener;
    }

    public void prefillComposerInput(@Nullable String promptText) {
        if (composerDockHelper != null && promptText != null && !promptText.trim().isEmpty()) {
            composerDockHelper.prefillInputText(promptText);
        }
    }

    public void notifyExternalClueLoaded(@NonNull String bannerMessage) {
        if (composerDockHelper != null && !bannerMessage.trim().isEmpty()) {
            composerDockHelper.highlightComposerClueArrival(bannerMessage.trim());
        }
    }

    public void onVoiceDictationResult(@Nullable String transcript) {
        if (destroyed || composerDockHelper == null || transcript == null || transcript.trim().isEmpty()) {
            return;
        }
        composerDockHelper.applyVoiceTranscript(transcript);
    }

    public void stopAudioGuide() {
        if (audioGuidePlayer != null) {
            audioGuidePlayer.stop();
        }
    }

    @Nullable
    public String getActiveSessionId() {
        return sessionId == null || sessionId.trim().isEmpty() ? null : sessionId;
    }

    @NonNull
    public AgentSessionStore getSessionStore() {
        return sessionStore;
    }

    private void notifySidebarStateChanged() {
        if (destroyed) return;
        hostCallbacks.onSidebarStateChanged();
        if (onSidebarStateChanged != null) {
            onSidebarStateChanged.run();
        }
    }

    public void destroy() {
        destroyed = true;
        if (planClient != null) planClient.cancelAll();
        apiClient.cancelAll();
        audioGuidePlayer.release();
        renderedAssistantBubbles.clear();
        stopTraceHeaderPulse();
        composerDockHelper.destroy();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void bindInteractions() {
        composerDockHelper.bindInteractions();
        spotCarouselBinder.bindWelcomeQuickChips();

        if (tvPilgrimVisionFallbackBadge != null) {
            UiMotionHelper.attachSpringPress(tvPilgrimVisionFallbackBadge);
            tvPilgrimVisionFallbackBadge.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                String reason = PilgrimAssistantStore.scrubTechnicalJargon(currentContext.visionFallbackReason.trim());
                String note = reason.isEmpty()
                        ? "主识图通道繁忙，本次已自动切换至备用识图模型"
                        : "本次已切换备用识图模型（" + reason + "）";
                Toast.makeText(activity, note, Toast.LENGTH_SHORT).show();
            });
        }

        if (btnScrollBottom != null) {
            UiMotionHelper.attachSpringPress(btnScrollBottom);
            btnScrollBottom.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                userPausedAutoScroll = false;
                scrollToBottomSmooth();
                btnScrollBottom.setVisibility(View.GONE);
            });
        }
        if (scrollMessages != null) {
            scrollMessages.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                    (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                        if (scrollY < oldScrollY - dp(4)) {
                            userPausedAutoScroll = true;
                        } else if (isNearBottom() && scrollY >= oldScrollY) {
                            userPausedAutoScroll = false;
                        }
                        updateScrollBottomButtonVisibility();
                    });
        }
    }

    private void updateScrollBottomButtonVisibility() {
        if (btnScrollBottom == null || scrollMessages == null) return;
        boolean shouldShow = layoutFeed.getChildCount() > 0 && !isNearBottom();
        if (shouldShow && btnScrollBottom.getVisibility() != View.VISIBLE) {
            AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
            btnScrollBottom.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
            btnScrollBottom.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btnScrollBottom.setIconTint(ColorStateList.valueOf(palette.primary));
            btnScrollBottom.setVisibility(View.VISIBLE);
            UiMotionHelper.springPopIn(btnScrollBottom, 0L);
        } else if (!shouldShow && btnScrollBottom.getVisibility() == View.VISIBLE) {
            btnScrollBottom.setVisibility(View.GONE);
        }
    }

    private void scrollToBottomSmooth() {
        if (scrollMessages == null || scrollMessages.getChildCount() == 0) return;
        scrollMessages.post(() -> {
            if (scrollMessages == null || scrollMessages.getChildCount() == 0) return;
            View child = scrollMessages.getChildAt(0);
            int targetY = Math.max(0, child.getBottom() - scrollMessages.getHeight() + scrollMessages.getPaddingBottom());
            scrollMessages.smoothScrollTo(0, targetY);
        });
    }

    public void refreshModelControls() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        composerDockHelper.refreshModelControlsViews(palette);
        spotCarouselBinder.applyWelcomeDeskTheme(palette);
        refreshPilgrimV01Strip();
        composerDockHelper.refreshBridgeChip();
        refreshContextMeter();
        refreshAssistantAudioControls(
                audioGuidePlayer.isPlaying(),
                audioGuidePlayer.getActiveKey(),
                audioGuidePlayer.getCurrentSpeed()
        );
    }

    public void refreshLiveAppChannel() {
        refreshLiveAppChannel(false);
    }

    private void refreshLiveAppChannel(boolean showToast) {
        if (destroyed) return;
        composerDockHelper.refreshBridgeChip();
        AppAgentBridge.collectLiveTelemetryAsync(activity, true, telemetry -> mainHandler.post(() -> {
            if (destroyed) return;
            liveTelemetry = telemetry;
            composerDockHelper.refreshBridgeChip();
            refreshContextMeter();
            spotCarouselBinder.refreshWelcomeSuggestions(currentContext, liveTelemetry, true);
            if (showToast) {
                Toast.makeText(activity, modelSettings.isAppTakeoverEnabled() ? "PA 联通状态正常" : "PA 通道已暂停", Toast.LENGTH_SHORT).show();
            }
        }));
    }

    @NonNull
    public AgentContextCompactor.ContextUsageSnapshot measureCurrentContextUsage() {
        String sysPrompt = TourAgentApiClient.buildDirectSystemPrompt(
                currentContext,
                liveTelemetry,
                "",
                modelSettings.isAppTakeoverEnabled()
        );
        String draft = composerDockHelper.getDraftInputText();
        return AgentContextCompactor.measure(
                sysPrompt,
                compressedSummary,
                messages,
                draft,
                modelSettings.getContextWindowTokens(),
                foldedTurnCount,
                compressionCount
        );
    }

    public void refreshContextMeter() {
        if (destroyed) return;
        composerDockHelper.refreshContextMeter(measureCurrentContextUsage(), isCompacting, isRequestRunning);
    }

    public void triggerContextCompaction(boolean manualTrigger, @Nullable Runnable onAfterCompacted) {
        if (destroyed || isCompacting || isRequestRunning) return;
        AgentContextCompactor.CompactionSplit previewSplit = AgentContextCompactor.planSplit(messages, manualTrigger);
        if (!previewSplit.canCompact()) {
            if (manualTrigger) {
                Toast.makeText(activity, "当前对话轮次较少（需至少 2 轮），暂无需压缩", Toast.LENGTH_SHORT).show();
            }
            if (onAfterCompacted != null) onAfterCompacted.run();
            return;
        }
        isCompacting = true;
        refreshContextMeter();
        startThinkingIndicator(manualTrigger ? "正在压缩对话上下文，保留关键巡礼记忆…" : "上下文接近上限，正在自动压缩较早对话…");

        String sysPrompt = TourAgentApiClient.buildDirectSystemPrompt(
                currentContext,
                liveTelemetry,
                "",
                modelSettings.isAppTakeoverEnabled()
        );
        apiClient.compactConversation(
                sessionId,
                new ArrayList<>(messages),
                compressedSummary,
                currentContext,
                sysPrompt,
                modelSettings.resolveEffectiveDirectEndpoint(),
                manualTrigger,
                outcome -> mainHandler.post(() -> {
                    if (destroyed) return;
                    isCompacting = false;
                    stopThinkingIndicator();
                    if (outcome.foldedTurnCount > 0) {
                        compressedSummary = outcome.newSummary;
                        foldedTurnCount += outcome.foldedTurnCount;
                        compressionCount += 1;
                        messages.clear();
                        messages.addAll(outcome.keptTurns);
                        composerDockHelper.appendCompactionSummaryCard(layoutFeed, outcome, manualTrigger);
                        persistCurrentSessionIfNonEmpty();
                    }
                    refreshContextMeter();
                    scrollToBottom();
                    if (onAfterCompacted != null) {
                        onAfterCompacted.run();
                    }
                })
        );
    }

    private void refreshContextPill() {
        composerDockHelper.refreshContextPill(currentContext, carriedContextPhotoUri);
        refreshPilgrimV01Strip();
    }

    public void sendUserMessage(@NonNull String prompt, @Nullable String explicitIntent) {
        submitPrompt(prompt, explicitIntent);
    }

    public void submitPrompt(@NonNull String userText, @Nullable String explicitIntent) {
        if (destroyed || isRequestRunning || isCompacting) return;
        String clean = userText.trim();
        if (clean.isEmpty()) return;

        if ("/compact".equalsIgnoreCase(clean) || "压缩上下文".equals(clean)) {
            triggerContextCompaction(true, null);
            return;
        }

        if (modelSettings.isAutoCompactEnabled()) {
            AgentContextCompactor.ContextUsageSnapshot usage = measureCurrentContextUsage();
            if (usage.shouldAutoCompact(modelSettings.getAutoCompactThresholdPercent())) {
                triggerContextCompaction(false, () -> executeSubmitPromptInternal(clean, explicitIntent));
                return;
            }
        }
        executeSubmitPromptInternal(clean, explicitIntent);
    }

    private void executeSubmitPromptInternal(@NonNull String clean, @Nullable String explicitIntent) {
        executeSubmitPromptInternal(clean, explicitIntent, true);
    }

    private void executeSubmitPromptInternal(
            @NonNull String clean,
            @Nullable String explicitIntent,
            boolean appendUserMessage
    ) {
        if (destroyed || isRequestRunning) return;

        if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
            cardWelcome.setVisibility(View.GONE);
        }
        spotCarouselBinder.hideActiveFollowUpStrip();
        composerDockHelper.hideAllPopovers();

        // Keep context.spot_confirmed & point_id strictly synchronized for ask_scene / explain_detail
        currentContext = currentContext.withSpotConfirmed(
                spotConfirmed,
                spotConfirmed ? currentContext.pointId : ""
        );
        final String resolvedIntent = PilgrimAssistantStore.resolveOutboundChatIntent(
                explicitIntent,
                clean,
                currentContext
        );

        if (appendUserMessage) {
            TourAgentModels.AgentChatMessage userMsg = new TourAgentModels.AgentChatMessage(true, clean, null, "");
            messages.add(userMsg);
            appendUserBubble(clean);
            persistCurrentSessionIfNonEmpty();
            refreshContextMeter();
        }

        int request = ++planActionId;
        planConversation.bind(sessionId, authSession.getToken());
        int originPlan = currentContext.travelPlanId;
        boolean followRoute = TripRevision.explicitEdit(clean) || (planConversation.route.accepts(clean)
                && (originPlan > 0 || planConversation.hasContext() || clean.matches(".*(计划|行程).*")));
        TravelPlanCommand planCommand = followRoute || TravelFieldQuery.match(clean, planConversation.hasContext() || originPlan > 0) != null
                ? TravelPlanCommand.FIELD : TravelPlanCommand.parse(clean, planConversation.hasContext());
        if (!TransportOptions.requested(clean) && !planConversation.route.editing(clean) && ((TripDiscovery.preferDiscovery(clean, followRoute, planConversation.hasContext())
                    && (planCommand == TravelPlanCommand.LIST || planCommand == TravelPlanCommand.FIELD))
                || (planCommand == TravelPlanCommand.LIST && TripReviewTool.requested(clean))
                || (planCommand == TravelPlanCommand.FIELD && TripComparisonTool.duration(clean) > 0
                    && (originPlan > 0 || !planConversation.hasContext())))
                && authSession.isLoggedIn() && modelSettings.isAppTakeoverEnabled()) {
            AgentModelSettings.ResolvedEndpoint selected = modelSettings.resolveEffectiveDirectEndpoint();
            if (selected != null && selected.isReady() && AgentModelSettings.PROTOCOL_OPENAI_CHAT.equals(selected.protocol))
                planCommand = null;
        }
        if (planCommand != null && (explicitIntent == null || explicitIntent.isEmpty())) {
            if (planClient == null) planClient = TourManagementBackendConfig.newClient(activity);
            String chat = sessionId;
            new TravelPlanActions(activity, authSession, planClient,
                    () -> !destroyed && request == planActionId && java.util.Objects.equals(chat, sessionId),
                    message -> {
                        appendLocalAssistantBubble("待出行计划", message);
                        persistCurrentSessionIfNonEmpty();
                        scrollToBottomSmooth();
                    }, () -> TravelPlanActivity.notifyPlansChanged(activity), planConversation).handle(planCommand, clean, originPlan);
            return;
        }
        // A side question must not discard a local multi-day draft. The next edit
        // still reloads the plan and checks its exact snapshot before using it.
        if (planConversation.route.draft == null) planConversation.clear();

        AgentModelSettings.ResolvedEndpoint endpoint = modelSettings.resolveEffectiveDirectEndpoint();
        String query = clean;
        if (request == discoveryRequest + 1 && endpoint != null && modelSettings.isAppTakeoverEnabled()
                && (explicitIntent == null || explicitIntent.isEmpty())
                && sessionId.equals(discoveryChat) && discoveryOwner != null && discoveryOwner.equals(authSession.recentOwner())
                && discoveryChannel(endpoint).equals(lastDiscoveryChannel)) {
            query = TripDiscovery.clarify(discoveryPrompt, clean);
        }
        discoveryPrompt = null;
        sendModelTurn(query, resolvedIntent, request, endpoint, false);
    }

    private void sendModelTurn(String clean, String resolvedIntent, int request,
                               @Nullable AgentModelSettings.ResolvedEndpoint directEndpoint, boolean backup) {
        isRequestRunning = true;
        userPausedAutoScroll = false;
        activeRequestPrompt = clean;
        activeRequestIntent = resolvedIntent;
        activeStreamedContent = "";
        updateSendButtonState();
        refreshContextMeter();
        String requestedChannel = directEndpoint == null ? "" : discoveryChannel(directEndpoint);
        String prefix = backup ? "本次备用 · " : "";
        String thinkingModelLabel = prefix + ModelPolicy.label(directEndpoint, "");
        String activeBadgeLabel = thinkingModelLabel + " · " + modelSettings.getReasoningEffortLabel();
        startThinkingIndicator("正在由 " + thinkingModelLabel + " 联动 APP 思考并整理建议…");
        clearStreamingViewRefs();
        scrollToBottomSmooth();

        String authCredential = authSession.isLoggedIn() ? authSession.getToken() : null;
        String appUserId = authSession.getCurrentAppUserId();

        apiClient.sendMessageWithEndpoint(
                sessionId,
                clean,
                resolvedIntent,
                messages,
                currentContext,
                compressedSummary,
                liveTelemetry,
                modelSettings.isAppTakeoverEnabled(),
                authCredential,
                appUserId,
                directEndpoint,
                null,
                new TourAgentApiClient.StreamCallback() {
                    private volatile TravelRouteCopy suggested;
                    private final String routeChat = sessionId;
                    @Override public boolean researchActive() {
                        return !destroyed && isRequestRunning && request == planActionId
                                && java.util.Objects.equals(routeChat, sessionId);
                    }
                    @Override public boolean routeActive() {
                        return researchActive() && modelSettings.isAppTakeoverEnabled();
                    }
                    @Override public void onRouteOption(TravelRouteCopy route) { suggested = route; }

                    final StringBuilder streamed = new StringBuilder();
                    final StringBuilder streamedReasoning = new StringBuilder();
                    final List<TourAgentModels.AgentCard> receivedCards = new ArrayList<>();

                    @Override
                    public void onStage(@NonNull String stageLabel) {
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId || !isRequestRunning) return;
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel);
                            }
                            recordStreamingTraceStage(stageLabel);
                            AgentTraceSummaryHelper.TraceSummary liveSummary = buildActiveTraceSummary(false);
                            String pillStage = !liveSummary.headerText.isEmpty()
                                    ? liveSummary.headerText
                                    : (stageLabel + "…");
                            startThinkingIndicator(pillStage);
                            scrollToBottom(false);
                        });
                    }

                    @Override
                    public void onReasoningDelta(@NonNull String reasoningChunk) {
                        streamedReasoning.append(reasoningChunk);
                        final String rSnapshot = streamedReasoning.toString();
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId || !isRequestRunning) return;
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel);
                            }
                            boolean firstReasoningChunk = !activeTraceThinkingLive && activeTraceReasoning.length() == 0;
                            if (firstReasoningChunk) {
                                streamingReasoningStartMs = SystemClock.uptimeMillis();
                                activeTraceAutoCollapsed = false;
                            }
                            activeTraceThinkingLive = true;
                            activeTraceReasoning.setLength(0);
                            activeTraceReasoning.append(rSnapshot);
                            renderUnifiedTrace(activeStreamingBubble, buildActiveTraceSummary(false), false);
                            if (firstReasoningChunk
                                    && modelSettings.isShowReasoningChainEnabled()
                                    && !activeStreamingBubble.traceUserToggled) {
                                setTraceExpanded(activeStreamingBubble, true, true);
                            }
                            startThinkingIndicator("思考中（" + modelSettings.getReasoningEffortLabel() + "）…");
                            scrollToBottom(false);
                        });
                    }

                    @Override
                    public void onDelta(@NonNull String textChunk) {
                        streamed.append(textChunk);
                        final String snapshot = streamed.toString();
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId || !isRequestRunning) return;
                            activeStreamedContent = snapshot;
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel);
                            }
                            if (!snapshot.trim().isEmpty()
                                    && !activeTraceAutoCollapsed
                                    && hasAnyActiveTrace()) {
                                activeTraceAutoCollapsed = true;
                                finalizeStreamingTrace(activeStreamingBubble, false);
                            }
                            setAssistantBodyMarkdown(activeStreamingBubble, snapshot);
                            scrollToBottom(false);
                        });
                    }

                    @Override
                    public void onCard(@NonNull TourAgentModels.AgentCard card) {
                        receivedCards.add(card);
                    }

                    @Override
                    public void onTakeoverAction(@NonNull AppAgentBridge.TakeoverAction action) {
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId) return;
                            handleAppTakeoverAction(action);
                        });
                    }

                    @Override
                    public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId || !isRequestRunning) return;
                            boolean ready = suggested != null && routeActive() && authCredential != null
                                    && authCredential.equals(authSession.getToken());
                            isRequestRunning = false;
                            stopThinkingIndicator();
                            updateSendButtonState();

                            if (!result.sessionId.isEmpty() && !result.sessionId.equals(sessionId)) {
                                if (!sessionId.isEmpty()) {
                                    sessionStore.deleteSession(authSession.getCurrentAppUserId(), sessionId);
                                }
                                sessionId = result.sessionId;
                            }
                            boolean isOfflineFallbackMode = "local_fallback".equals(result.mode)
                                    || "local_structured".equals(result.mode)
                                    || "local_assist".equals(result.mode);
                            String effectiveBadgeLabel = isOfflineFallbackMode ? "离线兜底"
                                    : prefix + ModelPolicy.label(directEndpoint, result.model);
                            String finalReply = !result.reply.isEmpty() ? result.reply : streamed.toString().trim();
                            if (!backup && directEndpoint != null && TripDiscovery.requested(clean)
                                    && authCredential != null && authCredential.equals(authSession.getToken())
                                    && !isOfflineFallbackMode && finalReply.contains("本轮只读 · ")) {
                                discoveryRequest = request;
                                discoveryChat = sessionId;
                                discoveryOwner = authSession.recentOwner();
                                lastDiscoveryChannel = requestedChannel;
                                discoveryPrompt = clean;
                            }
                            if (ready) {
                                planConversation.bind(sessionId, authCredential);
                                planConversation.showDetail(suggested.source);
                                planConversation.alternative = suggested;
                                finalReply += "\n\n已试算，未写入。回复「应用备选」可预览并确认另存。\n" + suggested.preview();
                            }
                            if (!finalReply.isEmpty()) {
                                if (activeStreamingBubble == null) {
                                    activeStreamingBubble = ensureActiveStreamingBubble(effectiveBadgeLabel);
                                } else {
                                    activeStreamingBubble.tvBadge.setText(effectiveBadgeLabel);
                                }
                                setAssistantBodyMarkdown(activeStreamingBubble, finalReply);
                                activeStreamingBubble.footerActions.setVisibility(View.VISIBLE);
                                UiMotionHelper.springPopIn(activeStreamingBubble.footerActions, 25L);
                            } else if (activeStreamingBubble != null) {
                                activeStreamingBubble.tvBadge.setText(effectiveBadgeLabel);
                            }
                            if (activeStreamingBubble != null && hasAnyActiveTrace()) {
                                activeTraceAutoCollapsed = true;
                                finalizeStreamingTrace(activeStreamingBubble, false);
                            } else {
                                stopTraceHeaderPulse();
                            }

                            // Store & surface SceneEvidence when returned by chat JSON or stream done
                            if (result.sceneEvidence != null) {
                                currentContext = currentContext.withSceneEvidence(result.sceneEvidence);
                                appendSceneEvidenceToFeed(result.sceneEvidence);
                                refreshContextPill();
                            }

                            List<TourAgentModels.AgentCard> cardsToShow = new ArrayList<>(
                                    !result.cards.isEmpty() ? result.cards : receivedCards
                            );

                            // Store & surface server-saved proposal card when returned by chat
                            if (result.savedProposal != null) {
                                latestSavedProposal = result.savedProposal;
                                boolean alreadyIncluded = false;
                                for (TourAgentModels.AgentCard c : cardsToShow) {
                                    if (c != null && !result.savedProposal.proposalId.isEmpty()
                                            && result.savedProposal.proposalId.equals(c.proposalId)) {
                                        alreadyIncluded = true;
                                        break;
                                    }
                                }
                                if (!alreadyIncluded) {
                                    cardsToShow.add(result.savedProposal.toAgentCard());
                                }
                            }

                            for (TourAgentModels.AgentCard card : cardsToShow) {
                                appendStructuredCard(card);
                            }
                            if (!finalReply.isEmpty()) {
                                spotCarouselBinder.appendContextualFollowUpStrip(layoutFeed, finalReply, cardsToShow);
                            }
                            messages.add(new TourAgentModels.AgentChatMessage(false, finalReply, cardsToShow, result.mode, effectiveBadgeLabel));
                            clearStreamingViewRefs();
                            activeStreamedContent = "";
                            persistCurrentSessionIfNonEmpty();
                            notifyPendingCount();
                            refreshContextMeter();
                            scrollToBottom(!userPausedAutoScroll && !cardsToShow.isEmpty());
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (destroyed || request != planActionId || !isRequestRunning) return;
                            isRequestRunning = false;
                            stopThinkingIndicator();
                            updateSendButtonState();
                            if (activeStreamingBubble != null) {
                                if (activeStreamedContent.trim().isEmpty() && !hasAnyActiveTrace()) {
                                    layoutFeed.removeView(activeStreamingBubble.container);
                                } else if (hasAnyActiveTrace()) {
                                    finalizeStreamingTrace(activeStreamingBubble, true);
                                    if (activeStreamedContent.trim().isEmpty()) {
                                        activeStreamingBubble.tvBody.setVisibility(View.GONE);
                                    }
                                }
                            }
                            clearStreamingViewRefs();
                            activeStreamedContent = "";
                            if (!java.util.Objects.equals(appUserId, authSession.getCurrentAppUserId())) return;
                            String friendly = PilgrimAssistantStore.formatFriendlySitesError(
                                    error, "巡礼助手暂时无法响应，请检查网络后重试。");
                            if (error instanceof TourAgentApiClient.SitesApiException) {
                                int status = ((TourAgentApiClient.SitesApiException) error).httpStatus;
                                if (status == 429 || status >= 500) friendly = ModelPolicy.error("", status);
                            }
                            appendRetryableErrorCard(thinkingModelLabel + "\n" + friendly, clean, resolvedIntent, true);
                            refreshContextMeter();
                            scrollToBottom(!userPausedAutoScroll);
                        });
                    }
                }
        );
    }

    private void cancelActiveRequestGracefully() {
        apiClient.cancelAll();
        isRequestRunning = false;
        stopThinkingIndicator();
        updateSendButtonState();
        String partial = activeStreamedContent.trim();
        String retryPrompt = activeRequestPrompt;
        String retryIntent = activeRequestIntent;
        activeStreamedContent = "";
        if (!partial.isEmpty() && activeStreamingBubble != null) {
            activeStreamingBubble.tvBadge.setText("已停止");
            if (hasAnyActiveTrace()) {
                finalizeStreamingTrace(activeStreamingBubble, false);
            } else {
                stopTraceHeaderPulse();
            }
            activeStreamingBubble.footerActions.setVisibility(View.VISIBLE);
            messages.add(new TourAgentModels.AgentChatMessage(false, partial, null, "stopped"));
            clearStreamingViewRefs();
            persistCurrentSessionIfNonEmpty();
            Toast.makeText(activity, "已停止生成，保留当前已输出内容", Toast.LENGTH_SHORT).show();
        } else {
            if (activeStreamingBubble != null) {
                layoutFeed.removeView(activeStreamingBubble.container);
            }
            clearStreamingViewRefs();
            if (!retryPrompt.isEmpty()) {
                appendRetryableErrorCard("已停止本次生成，你可以随时重新发送。", retryPrompt, retryIntent, false);
                scrollToBottom(true);
            }
        }
        refreshContextMeter();
    }

    private void clearStreamingViewRefs() {
        stopTraceHeaderPulse();
        streamingReasoningStartMs = 0L;
        activeTraceThinkingLive = false;
        activeTraceAutoCollapsed = false;
        activeTraceReasoning.setLength(0);
        activeTraceSteps.clear();
        activeStreamingBubble = null;
    }

    private void startTraceLiveDotPulse(@NonNull View dotView) {
        stopTraceHeaderPulse();
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
                && !ValueAnimator.areAnimatorsEnabled()) {
            dotView.setAlpha(1f);
            return;
        }
        tracePulseAnimator = ObjectAnimator.ofFloat(dotView, View.ALPHA, 1f, 0.34f);
        tracePulseAnimator.setDuration(720L);
        tracePulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        tracePulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        tracePulseAnimator.start();
    }

    private void stopTraceHeaderPulse() {
        if (tracePulseAnimator != null) {
            tracePulseAnimator.cancel();
            tracePulseAnimator = null;
        }
        if (activeStreamingBubble != null) {
            activeStreamingBubble.traceLiveDot.setAlpha(1f);
            activeStreamingBubble.tvTraceHeader.setAlpha(1f);
        }
    }

    private boolean hasAnyActiveTrace() {
        return activeTraceThinkingLive
                || activeTraceReasoning.length() > 0
                || !activeTraceSteps.isEmpty();
    }

    private long resolveThinkingElapsedMs() {
        if (streamingReasoningStartMs <= 0L) {
            return 0L;
        }
        return Math.max(0L, SystemClock.uptimeMillis() - streamingReasoningStartMs);
    }

    @NonNull
    private AgentTraceSummaryHelper.TraceSummary buildActiveTraceSummary(boolean turnCompleted) {
        return AgentTraceSummaryHelper.summarize(
                activeTraceReasoning.toString(),
                activeTraceThinkingLive && !turnCompleted,
                resolveThinkingElapsedMs(),
                activeTraceSteps,
                turnCompleted
        );
    }

    @NonNull
    private AssistantBubbleViews ensureActiveStreamingBubble(@NonNull String stateLabel) {
        AssistantBubbleViews views = createAssistantBubbleShell(stateLabel);
        if (hasAnyActiveTrace()) {
            renderUnifiedTrace(views, buildActiveTraceSummary(false), false);
        }
        return views;
    }

    private void recordStreamingTraceStage(@NonNull String rawStage) {
        boolean failed = AgentTraceSummaryHelper.looksLikeFailureStage(rawStage);
        AgentTraceSummaryHelper.StepStatus nextStatus = failed
                ? AgentTraceSummaryHelper.StepStatus.FAILED
                : AgentTraceSummaryHelper.StepStatus.RUNNING;
        AgentTraceSummaryHelper.TraceStep candidate = AgentTraceSummaryHelper.TraceStep.fromRaw(rawStage, nextStatus);
        if (candidate.displayLabel.isEmpty()) {
            return;
        }
        if (!activeTraceSteps.isEmpty()) {
            int lastIdx = activeTraceSteps.size() - 1;
            AgentTraceSummaryHelper.TraceStep prev = activeTraceSteps.get(lastIdx);
            if (prev.rawLabel.equals(candidate.rawLabel) && prev.status == candidate.status) {
                return;
            }
            if (prev.status == AgentTraceSummaryHelper.StepStatus.RUNNING) {
                activeTraceSteps.set(lastIdx, prev.withStatus(AgentTraceSummaryHelper.StepStatus.COMPLETED));
            }
        }
        activeTraceSteps.add(candidate);
        if (activeStreamingBubble != null) {
            renderUnifiedTrace(activeStreamingBubble, buildActiveTraceSummary(false), false);
        }
    }

    private void finalizeStreamingTrace(@NonNull AssistantBubbleViews bubble, boolean markRunningAsFailed) {
        stopTraceHeaderPulse();
        activeTraceThinkingLive = false;
        for (int i = 0; i < activeTraceSteps.size(); i++) {
            AgentTraceSummaryHelper.TraceStep step = activeTraceSteps.get(i);
            if (step.status == AgentTraceSummaryHelper.StepStatus.RUNNING) {
                activeTraceSteps.set(
                        i,
                        step.withStatus(markRunningAsFailed
                                ? AgentTraceSummaryHelper.StepStatus.FAILED
                                : AgentTraceSummaryHelper.StepStatus.COMPLETED)
                );
            }
        }
        AgentTraceSummaryHelper.TraceSummary summary = buildActiveTraceSummary(true);
        renderUnifiedTrace(bubble, summary, true);
    }

    private void renderUnifiedTrace(
            @NonNull AssistantBubbleViews bubble,
            @NonNull AgentTraceSummaryHelper.TraceSummary summary,
            boolean autoCollapseOnFinish
    ) {
        if (!summary.visible) {
            bubble.traceBox.setVisibility(View.GONE);
            stopTraceHeaderPulse();
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        int successFg = palette.isDark ? Color.parseColor("#34D399") : Color.parseColor("#0F7B58");
        int successBg = palette.isDark ? Color.parseColor("#133A2E") : Color.parseColor("#E3F9F3");
        int warnFg = palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#9A5400");
        int warnBg = palette.isDark ? Color.parseColor("#3A2810") : Color.parseColor("#FFF7E6");

        boolean wasHidden = bubble.traceBox.getVisibility() != View.VISIBLE;
        bubble.traceBox.setVisibility(View.VISIBLE);
        bubble.tvTraceHeader.setText(summary.headerText);
        bubble.ivTraceChevron.setImageTintList(ColorStateList.valueOf(palette.textSecondary));

        if (summary.active) {
            bubble.traceLiveDot.setVisibility(View.VISIBLE);
            bubble.tvTraceStatusIcon.setVisibility(View.GONE);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(readableAccent);
            bubble.traceLiveDot.setBackground(dotBg);
            bubble.tvTraceHeader.setTextColor(readableAccent);
            startTraceLiveDotPulse(bubble.traceLiveDot);
        } else {
            stopTraceHeaderPulse();
            bubble.traceLiveDot.setVisibility(View.GONE);
            bubble.tvTraceStatusIcon.setVisibility(View.VISIBLE);
            GradientDrawable iconBg = new GradientDrawable();
            iconBg.setShape(GradientDrawable.OVAL);
            iconBg.setColor(summary.hasError ? warnBg : successBg);
            bubble.tvTraceStatusIcon.setBackground(iconBg);
            bubble.tvTraceStatusIcon.setText(summary.hasError ? "!" : "✓");
            bubble.tvTraceStatusIcon.setTextColor(summary.hasError ? warnFg : successFg);
            bubble.tvTraceHeader.setTextColor(summary.hasError ? warnFg : palette.textSecondary);
        }

        if (summary.countBadgeText.isEmpty()) {
            bubble.tvTraceCountBadge.setVisibility(View.GONE);
        } else {
            bubble.tvTraceCountBadge.setVisibility(View.VISIBLE);
            bubble.tvTraceCountBadge.setText(summary.countBadgeText);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(6));
            if (summary.hasError) {
                badgeBg.setColor(warnBg);
                bubble.tvTraceCountBadge.setTextColor(warnFg);
            } else if (summary.active) {
                badgeBg.setColor(palette.softPrimaryBg);
                bubble.tvTraceCountBadge.setTextColor(readableAccent);
            } else {
                badgeBg.setColor(palette.surface);
                badgeBg.setStroke(Math.max(1, dp(1)), palette.stroke);
                bubble.tvTraceCountBadge.setTextColor(palette.textSecondary);
            }
            bubble.tvTraceCountBadge.setBackground(badgeBg);
        }

        bubble.traceStepsContainer.removeAllViews();
        if (summary.steps.isEmpty()) {
            bubble.traceStepsContainer.setVisibility(View.GONE);
        } else {
            bubble.traceStepsContainer.setVisibility(View.VISIBLE);
            for (AgentTraceSummaryHelper.TraceStep step : summary.steps) {
                bubble.traceStepsContainer.addView(
                        buildTraceStepRowView(step, palette, readableAccent, successFg, warnFg, warnBg)
                );
            }
        }

        boolean showThinking = modelSettings.isShowReasoningChainEnabled() && summary.hasThinking;
        if (showThinking) {
            bubble.traceThinkingContainer.setVisibility(View.VISIBLE);
            bubble.tvTraceThinkingBody.setText(summary.thinkingText);
            bubble.tvTraceThinkingBody.setTextColor(palette.textSecondary);
        } else {
            bubble.traceThinkingContainer.setVisibility(View.GONE);
        }

        if (autoCollapseOnFinish) {
            setTraceExpanded(bubble, false, true);
        }
        if (wasHidden) {
            UiMotionHelper.springPopIn(bubble.traceBox, 0L);
        }
    }

    private void setTraceExpanded(
            @NonNull AssistantBubbleViews bubble,
            boolean expanded,
            boolean animate
    ) {
        boolean changed = bubble.traceExpanded != expanded;
        bubble.traceExpanded = expanded;
        if (animate && changed) {
            AgentComposerDockHelper.beginSmoothHeightTransition(bubble.traceBox);
        }
        bubble.traceContentContainer.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (expanded && animate && changed) {
            UiMotionHelper.softFadeSlideIn(bubble.traceContentContainer, dp(6));
        }
        animateChevronRotation(bubble.ivTraceChevron, expanded, animate);
    }

    private void animateChevronRotation(@NonNull ImageView chevron, boolean expanded, boolean animate) {
        float targetRotation = expanded ? 180f : 0f;
        chevron.animate().cancel();
        boolean animatorsEnabled = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O
                || ValueAnimator.areAnimatorsEnabled();
        if (!animate || !animatorsEnabled) {
            chevron.setRotation(targetRotation);
            return;
        }
        chevron.animate()
                .rotation(targetRotation)
                .setDuration(220L)
                .setInterpolator(new OvershootInterpolator(1.35f))
                .start();
    }

    @NonNull
    private View buildTraceStepRowView(
            @NonNull AgentTraceSummaryHelper.TraceStep step,
            @NonNull AppThemeStyler.Palette palette,
            int readableAccent,
            int successFg,
            int warnFg,
            int warnBg
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(5);
        row.setLayoutParams(rLp);

        TextView tvGlyph = new TextView(activity);
        tvGlyph.setIncludeFontPadding(false);
        tvGlyph.setGravity(Gravity.CENTER);
        tvGlyph.setTextSize(10.5f);
        tvGlyph.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        gLp.setMarginEnd(dp(6));
        tvGlyph.setLayoutParams(gLp);
        if (step.status == AgentTraceSummaryHelper.StepStatus.RUNNING) {
            tvGlyph.setText("●");
            tvGlyph.setTextColor(readableAccent);
        } else if (step.status == AgentTraceSummaryHelper.StepStatus.FAILED) {
            tvGlyph.setText("!");
            tvGlyph.setTextColor(warnFg);
        } else {
            tvGlyph.setText("✓");
            tvGlyph.setTextColor(successFg);
        }
        row.addView(tvGlyph);

        TextView tvBadge = new TextView(activity);
        tvBadge.setText(step.badgeLabel);
        tvBadge.setTextSize(10.5f);
        tvBadge.setTypeface(null, Typeface.BOLD);
        tvBadge.setIncludeFontPadding(false);
        tvBadge.setPadding(dp(6), dp(2), dp(6), dp(2));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(6));
        if (step.status == AgentTraceSummaryHelper.StepStatus.FAILED) {
            badgeBg.setColor(warnBg);
            tvBadge.setTextColor(warnFg);
        } else if (step.status == AgentTraceSummaryHelper.StepStatus.RUNNING) {
            badgeBg.setColor(palette.softPrimaryBg);
            tvBadge.setTextColor(readableAccent);
        } else {
            badgeBg.setColor(palette.surface);
            badgeBg.setStroke(Math.max(1, dp(1)), palette.stroke);
            tvBadge.setTextColor(palette.textSecondary);
        }
        tvBadge.setBackground(badgeBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMarginEnd(dp(7));
        tvBadge.setLayoutParams(bLp);
        row.addView(tvBadge);

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(step.status == AgentTraceSummaryHelper.StepStatus.RUNNING
                ? (step.displayLabel + "…")
                : step.displayLabel);
        tvLabel.setTextSize(12f);
        tvLabel.setTextColor(step.status == AgentTraceSummaryHelper.StepStatus.RUNNING
                ? palette.textPrimary
                : (step.status == AgentTraceSummaryHelper.StepStatus.FAILED ? warnFg : palette.textSecondary));
        tvLabel.setLineSpacing(dp(2), 1f);
        tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tvLabel);

        return row;
    }

    private void setAssistantBodyMarkdown(@NonNull AssistantBubbleViews bubble, @NonNull String rawText) {
        bubble.tvBody.setTag(rawText);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        if (!AgentMarkdownRenderer.containsStructuredBlocks(rawText)) {
            bubble.bodyBlocksContainer.setVisibility(View.GONE);
            bubble.bodyBlocksContainer.removeAllViews();
            bubble.tvBody.setVisibility(View.VISIBLE);
            bubble.tvBody.setText(AgentMarkdownRenderer.render(rawText, palette, density));
            ResearchLinks.enable(bubble.tvBody);
            return;
        }
        List<AgentMarkdownRenderer.MarkdownSegment> segments = AgentMarkdownRenderer.splitSegments(rawText);
        bubble.tvBody.setVisibility(View.GONE);
        bubble.bodyBlocksContainer.removeAllViews();
        bubble.bodyBlocksContainer.setVisibility(View.VISIBLE);
        for (int i = 0; i < segments.size(); i++) {
            AgentMarkdownRenderer.MarkdownSegment seg = segments.get(i);
            if (seg.kind == AgentMarkdownRenderer.MarkdownSegment.KIND_CODE_BLOCK) {
                bubble.bodyBlocksContainer.addView(buildCodeBlockCardView(seg.language, seg.content, palette));
            } else if (seg.kind == AgentMarkdownRenderer.MarkdownSegment.KIND_TABLE && seg.table != null) {
                bubble.bodyBlocksContainer.addView(buildMarkdownTableCardView(seg.table, palette));
            } else {
                TextView tvPart = new TextView(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = dp(4);
                tvPart.setLayoutParams(lp);
                tvPart.setTextColor(palette.textBody);
                tvPart.setTextSize(14.5f);
                tvPart.setLineSpacing(dp(5), 1f);
                tvPart.setTextIsSelectable(true);
                tvPart.setText(AgentMarkdownRenderer.render(seg.content, palette, density));
                ResearchLinks.enable(tvPart);
                bubble.bodyBlocksContainer.addView(tvPart);
            }
        }
    }

    @NonNull
    private View buildMarkdownTableCardView(
            @NonNull AgentMarkdownRenderer.TableData table,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(8);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(palette.surfaceElevated);
        card.setStrokeWidth(Math.max(1, dp(1)));
        card.setStrokeColor(palette.stroke);
        card.setPreventCornerOverlap(true);
        card.setUseCompatPadding(false);

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setHorizontalFadingEdgeEnabled(true);
        hsv.setFadingEdgeLength(dp(14));
        hsv.setFillViewport(true);

        TableLayout tableLayout = new TableLayout(activity);
        tableLayout.setLayoutParams(new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int colCount = table.headers.size();
        int[] maxCellLens = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            maxCellLens[c] = plainCellLength(table.headers.get(c));
        }
        for (List<String> row : table.rows) {
            for (int c = 0; c < colCount && c < row.size(); c++) {
                int len = plainCellLength(row.get(c));
                if (len > maxCellLens[c]) {
                    maxCellLens[c] = len;
                }
            }
        }

        boolean hasWideColumn = false;
        for (int c = 0; c < colCount; c++) {
            if (maxCellLens[c] > 4) {
                hasWideColumn = true;
                break;
            }
        }

        int screenWidthPx = activity.getResources().getDisplayMetrics().widthPixels;
        int feedWidthPx = layoutFeed.getWidth();
        int viewportBudgetPx = feedWidthPx > dp(120)
                ? Math.max(dp(240), feedWidthPx - dp(10))
                : Math.max(dp(240), screenWidthPx - dp(44));
        int[] colMaxWidths = new int[colCount];
        boolean[] isCompactCol = new boolean[colCount];
        int compactBudgetPx = 0;
        int wideCount = 0;
        boolean stretchedAny = false;
        for (int c = 0; c < colCount; c++) {
            boolean isCompact = maxCellLens[c] <= 4 && hasWideColumn && colCount >= 2;
            isCompactCol[c] = isCompact;
            if (!isCompact) {
                tableLayout.setColumnStretchable(c, true);
                stretchedAny = true;
                wideCount++;
            } else {
                int compactMaxPx = maxCellLens[c] <= 2 ? dp(42) : dp(74);
                colMaxWidths[c] = compactMaxPx;
                compactBudgetPx += compactMaxPx;
            }
        }
        if (colCount == 1) {
            colMaxWidths[0] = viewportBudgetPx;
        } else if (colCount <= 3) {
            int targetCount = wideCount > 0 ? wideCount : colCount;
            int[] targetCols = new int[targetCount];
            int idx = 0;
            for (int c = 0; c < colCount; c++) {
                if (wideCount == 0 || !isCompactCol[c]) {
                    targetCols[idx++] = c;
                }
            }
            int remainingBudgetPx = wideCount > 0
                    ? Math.max(0, viewportBudgetPx - compactBudgetPx)
                    : viewportBudgetPx;
            int minWideColPx = targetCount >= 3 ? dp(92) : dp(104);
            allocateProportionalColumnWidths(
                    colMaxWidths,
                    maxCellLens,
                    targetCols,
                    remainingBudgetPx,
                    minWideColPx
            );
        } else {
            for (int c = 0; c < colCount; c++) {
                if (!isCompactCol[c]) {
                    colMaxWidths[c] = dp(156);
                }
            }
        }
        if (!stretchedAny && colCount > 0) {
            tableLayout.setStretchAllColumns(true);
        }

        int padH = dp(10);
        int padV = dp(8);
        int dividerHeight = Math.max(1, dp(1));
        int headerDividerColor = palette.stroke;
        int rowDividerColor = Color.argb(
                palette.isDark ? 165 : 190,
                Color.red(palette.stroke),
                Color.green(palette.stroke),
                Color.blue(palette.stroke)
        );

        TableRow headerRow = new TableRow(activity);
        headerRow.setBackgroundColor(palette.softPrimaryBg);
        for (int c = 0; c < colCount; c++) {
            int alignment = c < table.alignments.size()
                    ? table.alignments.get(c)
                    : AgentMarkdownRenderer.TableData.ALIGN_LEFT;
            TextView tvHeader = new TextView(activity);
            tvHeader.setLayoutParams(new TableRow.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tvHeader.setText(AgentMarkdownRenderer.renderInline(table.headers.get(c), palette));
            tvHeader.setTextSize(12.5f);
            tvHeader.setTypeface(null, Typeface.BOLD);
            tvHeader.setTextColor(palette.textPrimary);
            tvHeader.setLineSpacing(dp(2), 1f);
            tvHeader.setPadding(padH, padV, padH, padV);
            tvHeader.setSingleLine(false);
            tvHeader.setMaxWidth(colMaxWidths[c]);
            tvHeader.setGravity(tableAlignmentToGravity(alignment) | Gravity.CENTER_VERTICAL);
            tvHeader.setTextIsSelectable(true);
            headerRow.addView(tvHeader);
        }
        tableLayout.addView(headerRow);

        View headerDivider = new View(activity);
        headerDivider.setLayoutParams(new TableLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dividerHeight));
        headerDivider.setBackgroundColor(headerDividerColor);
        tableLayout.addView(headerDivider);

        for (int r = 0; r < table.rows.size(); r++) {
            if (r > 0) {
                View rowDivider = new View(activity);
                rowDivider.setLayoutParams(new TableLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dividerHeight));
                rowDivider.setBackgroundColor(rowDividerColor);
                tableLayout.addView(rowDivider);
            }
            List<String> rowCells = table.rows.get(r);
            TableRow bodyRow = new TableRow(activity);
            bodyRow.setBackgroundColor(r % 2 == 0 ? palette.surface : palette.surfaceElevated);
            for (int c = 0; c < colCount; c++) {
                String cellText = c < rowCells.size() ? rowCells.get(c) : "";
                int alignment = c < table.alignments.size()
                        ? table.alignments.get(c)
                        : AgentMarkdownRenderer.TableData.ALIGN_LEFT;
                TextView tvCell = new TextView(activity);
                tvCell.setLayoutParams(new TableRow.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                tvCell.setText(AgentMarkdownRenderer.renderInline(cellText, palette));
                tvCell.setTextSize(13f);
                tvCell.setTextColor(palette.textBody);
                tvCell.setLineSpacing(dp(3), 1f);
                tvCell.setPadding(padH, padV, padH, padV);
                tvCell.setSingleLine(false);
                tvCell.setMaxWidth(colMaxWidths[c]);
                tvCell.setGravity(tableAlignmentToGravity(alignment) | Gravity.TOP);
                tvCell.setTextIsSelectable(true);
                bodyRow.addView(tvCell);
            }
            tableLayout.addView(bodyRow);
        }

        hsv.addView(tableLayout);
        card.addView(hsv);
        return card;
    }

    private static void allocateProportionalColumnWidths(
            @NonNull int[] colMaxWidths,
            @NonNull int[] maxCellLens,
            @NonNull int[] targetCols,
            int totalBudgetPx,
            int minColPx
    ) {
        int count = targetCols.length;
        if (count == 0) {
            return;
        }
        if (totalBudgetPx <= minColPx * count) {
            for (int col : targetCols) {
                colMaxWidths[col] = minColPx;
            }
            return;
        }
        int[] weights = new int[count];
        int weightSum = 0;
        for (int i = 0; i < count; i++) {
            int w = Math.max(4, Math.min(28, maxCellLens[targetCols[i]]));
            weights[i] = w;
            weightSum += w;
        }
        int[] alloc = new int[count];
        int allocSum = 0;
        for (int i = 0; i < count; i++) {
            int width = Math.max(minColPx, (int) (((long) totalBudgetPx * weights[i]) / weightSum));
            alloc[i] = width;
            allocSum += width;
        }
        while (allocSum > totalBudgetPx) {
            int widestIdx = -1;
            int widestSlack = 0;
            for (int i = 0; i < count; i++) {
                int slack = alloc[i] - minColPx;
                if (slack > widestSlack) {
                    widestSlack = slack;
                    widestIdx = i;
                }
            }
            if (widestIdx < 0) {
                break;
            }
            int trim = Math.min(widestSlack, allocSum - totalBudgetPx);
            alloc[widestIdx] -= trim;
            allocSum -= trim;
        }
        if (allocSum < totalBudgetPx) {
            int widestIdx = 0;
            for (int i = 1; i < count; i++) {
                if (weights[i] > weights[widestIdx]) {
                    widestIdx = i;
                }
            }
            alloc[widestIdx] += (totalBudgetPx - allocSum);
        }
        for (int i = 0; i < count; i++) {
            colMaxWidths[targetCols[i]] = alloc[i];
        }
    }

    private static int tableAlignmentToGravity(int alignment) {
        if (alignment == AgentMarkdownRenderer.TableData.ALIGN_CENTER) {
            return Gravity.CENTER_HORIZONTAL;
        }
        if (alignment == AgentMarkdownRenderer.TableData.ALIGN_RIGHT) {
            return Gravity.END;
        }
        return Gravity.START;
    }

    private static int plainCellLength(@NonNull String rawCell) {
        return AgentMarkdownRenderer.stripToPlainText(rawCell).trim().length();
    }

    @NonNull
    private View buildCodeBlockCardView(
            @NonNull String language,
            @NonNull String codeText,
            @NonNull AppThemeStyler.Palette palette
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(16));
        cardBg.setColor(palette.surfaceElevated);
        cardBg.setStroke(dp(1), palette.stroke);
        card.setBackground(cardBg);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(7), dp(12), dp(7));

        TextView tvLang = new TextView(activity);
        tvLang.setText(language.isEmpty() ? "代码块" : language.toUpperCase(Locale.US));
        tvLang.setTextSize(11f);
        tvLang.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvLang.setTextColor(palette.textSecondary);
        tvLang.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(tvLang);

        TextView btnCopyCode = new TextView(activity);
        btnCopyCode.setText("复制代码");
        btnCopyCode.setTextSize(11f);
        btnCopyCode.setTypeface(null, Typeface.BOLD);
        btnCopyCode.setTextColor(palette.primary);
        btnCopyCode.setPadding(dp(10), dp(3), dp(10), dp(3));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(99));
        btnBg.setColor(palette.softPrimaryBg);
        btnCopyCode.setBackground(btnBg);
        btnCopyCode.setClickable(true);
        btnCopyCode.setFocusable(true);
        UiMotionHelper.attachSpringPress(btnCopyCode);
        btnCopyCode.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("pilgrim_code_block", codeText));
                Toast.makeText(activity, "已复制代码块", Toast.LENGTH_SHORT).show();
                btnCopyCode.setText("✓ 已复制");
                btnCopyCode.postDelayed(() -> {
                    if (!destroyed && btnCopyCode.isAttachedToWindow()) {
                        btnCopyCode.setText("复制代码");
                    }
                }, 1500L);
            }
        });
        header.addView(btnCopyCode);
        card.addView(header);

        View divider = new View(activity);
        divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        divider.setBackgroundColor(palette.stroke);
        card.addView(divider);

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(true);
        TextView tvCode = new TextView(activity);
        tvCode.setText(codeText);
        tvCode.setTypeface(Typeface.MONOSPACE);
        tvCode.setTextSize(12.5f);
        tvCode.setTextColor(palette.textPrimary);
        tvCode.setLineSpacing(dp(3), 1f);
        tvCode.setPadding(dp(12), dp(10), dp(12), dp(10));
        tvCode.setTextIsSelectable(true);
        hsv.addView(tvCode);
        card.addView(hsv);
        return card;
    }

    private void appendRetryableErrorCard(
            @NonNull String messageText,
            @NonNull String retryPrompt,
            @NonNull String retryIntent,
            boolean showModelShortcut
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(6);
        card.setLayoutParams(lp);
        card.setTag(AppThemeStyler.TAG_GROUPED_CARD);
        card.setCardBackgroundColor(palette.surface);
        card.setRadius(dp(20));
        card.setCardElevation(0f);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(13), dp(16), dp(13));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(showModelShortcut ? "✦ 暂时未能收到回复" : "✦ 已停止生成");
        tvTitle.setTextColor(palette.primary);
        tvTitle.setTextSize(12.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        inner.addView(tvTitle);

        TextView tvBody = new TextView(activity);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(6);
        tvBody.setLayoutParams(bLp);
        tvBody.setText(messageText);
        tvBody.setTextColor(palette.textBody);
        tvBody.setTextSize(13.5f);
        tvBody.setLineSpacing(dp(3), 1f);
        inner.addView(tvBody);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(10);
        actions.setLayoutParams(aLp);

        MaterialButton btnRetry = new MaterialButton(activity);
        btnRetry.setText(showModelShortcut ? "重试本轮" : "重新发送");
        btnRetry.setAllCaps(false);
        btnRetry.setTextSize(12f);
        btnRetry.setCornerRadius(dp(12));
        btnRetry.setMinHeight(dp(36));
        btnRetry.setInsetTop(0);
        btnRetry.setInsetBottom(0);
        btnRetry.setPadding(dp(14), dp(6), dp(14), dp(6));
        btnRetry.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
        btnRetry.setTextColor(palette.primaryButtonFg);
        UiMotionHelper.attachSpringPress(btnRetry);
        int failedTurn = planActionId;
        String failedChat = sessionId;
        String failedUser = authSession.getCurrentAppUserId();
        java.util.function.BooleanSupplier valid = () -> !destroyed && !isRequestRunning && !isCompacting
                && failedTurn == planActionId && java.util.Objects.equals(failedChat, sessionId)
                && java.util.Objects.equals(failedUser, authSession.getCurrentAppUserId());
        btnRetry.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (!valid.getAsBoolean()) {
                Toast.makeText(activity, "会话已变化，请重新提问", Toast.LENGTH_SHORT).show();
                return;
            }
            layoutFeed.removeView(card);
            executeSubmitPromptInternal(retryPrompt, retryIntent, false);
        });
        actions.addView(btnRetry);

        if (showModelShortcut) {
            MaterialButton btnSwitch = new MaterialButton(activity);
            btnSwitch.setText("切换模型");
            btnSwitch.setAllCaps(false);
            btnSwitch.setTextSize(12f);
            btnSwitch.setCornerRadius(dp(12));
            btnSwitch.setMinHeight(dp(36));
            btnSwitch.setInsetTop(0);
            btnSwitch.setInsetBottom(0);
            btnSwitch.setPadding(dp(14), dp(6), dp(14), dp(6));
            btnSwitch.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnSwitch.setTextColor(palette.primary);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.setMarginStart(dp(8));
            btnSwitch.setLayoutParams(sLp);
            UiMotionHelper.attachSpringPress(btnSwitch);
            btnSwitch.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                AgentModelPickerSheet.show(activity, modelSettings, this::refreshModelControls);
            });
            actions.addView(btnSwitch);
        }

        inner.addView(actions);
        if (showModelShortcut && !modelSettings.getCustomProfiles().isEmpty()) {
            MaterialButton once = new MaterialButton(activity);
            once.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            once.setText("选备用模型 · 仅本次");
            once.setAllCaps(false);
            once.setTextSize(12f);
            once.setTypeface(null, Typeface.BOLD);
            once.setCornerRadius(dp(12));
            once.setMinHeight(dp(36));
            once.setInsetTop(0);
            once.setInsetBottom(0);
            once.setElevation(0f);
            once.setStateListAnimator(null);
            once.setPadding(dp(14), dp(6), dp(14), dp(6));
            once.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            once.setTextColor(palette.isDark ? palette.primary : palette.primaryButtonBg);
            once.setStrokeWidth(Math.max(1, dp(1)));
            once.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            LinearLayout.LayoutParams onceLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            onceLp.topMargin = dp(8);
            once.setLayoutParams(onceLp);
            UiMotionHelper.attachSpringPress(once);
            once.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                if (!valid.getAsBoolean()) {
                    Toast.makeText(activity, "会话已变化，请重新提问", Toast.LENGTH_SHORT).show();
                    return;
                }
                chooseBackup(ep -> {
                    if (!valid.getAsBoolean()) return;
                    layoutFeed.removeView(card);
                    sendModelTurn(retryPrompt, retryIntent, ++planActionId, ep, true);
                });
            });
            inner.addView(once);
        }
        card.addView(inner);
        layoutFeed.addView(card);
        UiMotionHelper.springPopIn(card, 0L);
    }

    private void chooseBackup(java.util.function.Consumer<AgentModelSettings.ResolvedEndpoint> send) {
        List<AgentModelSettings.CustomModelProfile> profiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        labels.add("巡礼服务端");
        for (AgentModelSettings.CustomModelProfile profile : modelSettings.getCustomProfiles()) {
            if (!modelSettings.endpointFor(profile).isReady()) continue;
            profiles.add(profile);
            labels.add(profile.channelName() + " · " + profile.label + " ›");
        }
        PilgrimThemedDialogHelper.showStyled(
                activity,
                PilgrimThemedDialogHelper.createBuilder(activity, "本次使用哪个渠道？")
                        .setItems(labels.toArray(new String[0]), (dialog, index) -> {
                            if (index == 0) {
                                confirmBackup(null, send);
                                return;
                            }
                            AgentModelSettings.CustomModelProfile profile = profiles.get(index - 1);
                            List<AgentModelSettings.ModelOption> models = modelSettings.modelsForProfile(profile);
                            String[] names = new String[models.size()];
                            for (int i = 0; i < names.length; i++) names[i] = models.get(i).id;
                            PilgrimThemedDialogHelper.showStyled(
                                    activity,
                                    PilgrimThemedDialogHelper.createBuilder(activity, profile.channelName() + " · 仅本次")
                                            .setItems(names, (d, selected) -> confirmBackup(
                                                    modelSettings.endpointFor(profile, names[selected]), send))
                                            .setNegativeButton("取消", null)
                            );
                        })
                        .setNegativeButton("取消", null)
        );
    }

    private void confirmBackup(@Nullable AgentModelSettings.ResolvedEndpoint ep,
                               java.util.function.Consumer<AgentModelSettings.ResolvedEndpoint> send) {
        PilgrimThemedDialogHelper.showStyled(
                activity,
                PilgrimThemedDialogHelper.createBuilder(activity, ModelPolicy.label(ep, ""))
                        .setMessage("将重新发送原问题、对话上下文和相关地点或行程信息，可能再次调用工具并产生费用。仅限本轮，不更改默认模型。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("同意并发送", (d, which) -> send.accept(ep))
        );
    }

    private void appendSceneEvidenceToFeed(@NonNull TourAgentModels.SceneEvidence evidence) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        View evidenceCard = PilgrimV01Sheets.createSceneEvidenceBlockView(
                activity,
                palette,
                evidence,
                currentContext,
                spotConfirmed
        );
        layoutFeed.addView(evidenceCard);
        UiMotionHelper.springPopIn(evidenceCard, 30L);
    }

    private void appendUserBubble(@NonNull String text) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        wrapper.setGravity(Gravity.END);
        wrapper.setPadding(dp(48), dp(6), 0, dp(10));

        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextColor(palette.primaryButtonFg);
        tv.setTextSize(14.5f);
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(15), dp(10), dp(15), dp(10));
        GradientDrawable bubbleBg = new GradientDrawable();
        float r = dp(18);
        float rSmall = dp(5);
        bubbleBg.setCornerRadii(new float[]{r, r, rSmall, rSmall, r, r, r, r});
        bubbleBg.setColor(palette.primaryButtonBg);
        tv.setBackground(bubbleBg);
        tv.setElevation(dp(1));

        wrapper.addView(tv);
        layoutFeed.addView(wrapper);
        UiMotionHelper.springPopIn(tv, 0L);
    }

    @NonNull
    private AssistantBubbleViews createAssistantBubbleShell(@NonNull String stateLabel) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);

        // Borderless editorial container directly on the ambient sky canvas
        LinearLayout container = new LinearLayout(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(10);
        container.setLayoutParams(lp);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(4), dp(2), dp(4), dp(2));

        // Minimal editorial identity header
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvAvatar = new TextView(activity);
        tvAvatar.setText("✦");
        tvAvatar.setTextColor(Color.WHITE);
        tvAvatar.setTextSize(11f);
        tvAvatar.setGravity(Gravity.CENTER);
        tvAvatar.setIncludeFontPadding(false);
        GradientDrawable avatarBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{palette.primary, palette.secondaryAccent}
        );
        avatarBg.setShape(GradientDrawable.OVAL);
        tvAvatar.setBackground(avatarBg);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        avLp.rightMargin = dp(8);
        tvAvatar.setLayoutParams(avLp);
        head.addView(tvAvatar);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("巡礼领航");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvTitle.setLayoutParams(titleLp);
        head.addView(tvTitle);

        TextView tvBadge = new TextView(activity);
        tvBadge.setText(stateLabel);
        tvBadge.setTextSize(10.5f);
        tvBadge.setTypeface(null, android.graphics.Typeface.BOLD);
        tvBadge.setTextColor(palette.primary);
        tvBadge.setPadding(dp(9), dp(3), dp(9), dp(3));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(99));
        badgeBg.setColor(palette.softPrimaryBg);
        tvBadge.setBackground(badgeBg);
        head.addView(tvBadge);

        container.addView(head);

        // Unified collapsible Trace accordion (thinking + multi-step tool execution, DESIGN.md TraceCollapsible)
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        int hairlineStroke = Color.argb(
                palette.isDark ? 180 : 210,
                Color.red(palette.stroke),
                Color.green(palette.stroke),
                Color.blue(palette.stroke)
        );
        LinearLayout traceBox = new LinearLayout(activity);
        traceBox.setTag(AppThemeStyler.TAG_SURFACE_INSET);
        traceBox.setOrientation(LinearLayout.VERTICAL);
        traceBox.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable traceBg = new GradientDrawable();
        traceBg.setCornerRadius(dp(16));
        traceBg.setColor(palette.surfaceElevated);
        traceBg.setStroke(Math.max(1, dp(1)), hairlineStroke);
        traceBox.setBackground(traceBg);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(8);
        traceBox.setLayoutParams(tLp);
        traceBox.setVisibility(View.GONE);
        traceBox.setClickable(true);
        traceBox.setFocusable(true);
        UiMotionHelper.attachSpringPress(traceBox);

        LinearLayout traceHeaderRow = new LinearLayout(activity);
        traceHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        traceHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        traceBox.addView(traceHeaderRow);

        FrameLayout statusSlot = new FrameLayout(activity);
        LinearLayout.LayoutParams slotLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        statusSlot.setLayoutParams(slotLp);

        View traceLiveDot = new View(activity);
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER);
        traceLiveDot.setLayoutParams(dotLp);
        GradientDrawable initialDotBg = new GradientDrawable();
        initialDotBg.setShape(GradientDrawable.OVAL);
        initialDotBg.setColor(readableAccent);
        traceLiveDot.setBackground(initialDotBg);
        statusSlot.addView(traceLiveDot);

        TextView tvTraceStatusIcon = new TextView(activity);
        tvTraceStatusIcon.setLayoutParams(new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        tvTraceStatusIcon.setGravity(Gravity.CENTER);
        tvTraceStatusIcon.setIncludeFontPadding(false);
        tvTraceStatusIcon.setTextSize(10.5f);
        tvTraceStatusIcon.setTypeface(null, Typeface.BOLD);
        tvTraceStatusIcon.setVisibility(View.GONE);
        statusSlot.addView(tvTraceStatusIcon);
        traceHeaderRow.addView(statusSlot);

        TextView tvTraceHeader = new TextView(activity);
        tvTraceHeader.setText("思考中…");
        tvTraceHeader.setTextSize(12f);
        tvTraceHeader.setTypeface(null, Typeface.BOLD);
        tvTraceHeader.setTextColor(readableAccent);
        tvTraceHeader.setSingleLine(true);
        tvTraceHeader.setEllipsize(TextUtils.TruncateAt.END);
        tvTraceHeader.setIncludeFontPadding(false);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        thLp.setMarginStart(dp(8));
        thLp.setMarginEnd(dp(6));
        tvTraceHeader.setLayoutParams(thLp);
        traceHeaderRow.addView(tvTraceHeader);

        TextView tvTraceCountBadge = new TextView(activity);
        tvTraceCountBadge.setTextSize(10.5f);
        tvTraceCountBadge.setTypeface(null, Typeface.BOLD);
        tvTraceCountBadge.setIncludeFontPadding(false);
        tvTraceCountBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        tvTraceCountBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbLp.setMarginEnd(dp(6));
        tvTraceCountBadge.setLayoutParams(cbLp);
        traceHeaderRow.addView(tvTraceCountBadge);

        ImageView ivTraceChevron = new ImageView(activity);
        ivTraceChevron.setLayoutParams(new LinearLayout.LayoutParams(dp(16), dp(16)));
        ivTraceChevron.setImageResource(R.drawable.ic_chevron_down);
        ivTraceChevron.setImageTintList(ColorStateList.valueOf(palette.textSecondary));
        ivTraceChevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        traceHeaderRow.addView(ivTraceChevron);

        LinearLayout traceContentContainer = new LinearLayout(activity);
        traceContentContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tcLp.topMargin = dp(8);
        traceContentContainer.setLayoutParams(tcLp);
        traceContentContainer.setVisibility(View.GONE);

        View traceDivider = new View(activity);
        traceDivider.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        traceDivider.setBackgroundColor(hairlineStroke);
        traceContentContainer.addView(traceDivider);

        LinearLayout traceStepsContainer = new LinearLayout(activity);
        traceStepsContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = dp(4);
        traceStepsContainer.setLayoutParams(tsLp);
        traceContentContainer.addView(traceStepsContainer);

        LinearLayout traceThinkingContainer = new LinearLayout(activity);
        traceThinkingContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tkLp.topMargin = dp(7);
        traceThinkingContainer.setLayoutParams(tkLp);
        traceThinkingContainer.setVisibility(View.GONE);

        TextView tvThinkingLabel = new TextView(activity);
        tvThinkingLabel.setText("深度思考");
        tvThinkingLabel.setTextSize(10.5f);
        tvThinkingLabel.setTypeface(null, Typeface.BOLD);
        tvThinkingLabel.setTextColor(palette.textSecondary);
        tvThinkingLabel.setIncludeFontPadding(false);
        traceThinkingContainer.addView(tvThinkingLabel);

        TextView tvTraceThinkingBody = new TextView(activity);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = dp(4);
        tvTraceThinkingBody.setLayoutParams(tbLp);
        tvTraceThinkingBody.setTextColor(palette.textSecondary);
        tvTraceThinkingBody.setTextSize(12f);
        tvTraceThinkingBody.setLineSpacing(dp(3), 1f);
        tvTraceThinkingBody.setTextIsSelectable(true);
        traceThinkingContainer.addView(tvTraceThinkingBody);
        traceContentContainer.addView(traceThinkingContainer);

        traceBox.addView(traceContentContainer);
        container.addView(traceBox);

        // Airy Markdown body directly on canvas
        TextView tvBody = new TextView(activity);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bodyLp.topMargin = dp(9);
        tvBody.setLayoutParams(bodyLp);
        tvBody.setTextColor(palette.textBody);
        tvBody.setTextSize(14.5f);
        tvBody.setLineSpacing(dp(5), 1f);
        tvBody.setTextIsSelectable(true);
        container.addView(tvBody);

        LinearLayout bodyBlocksContainer = new LinearLayout(activity);
        bodyBlocksContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bbLp.topMargin = dp(9);
        bodyBlocksContainer.setLayoutParams(bbLp);
        bodyBlocksContainer.setVisibility(View.GONE);
        container.addView(bodyBlocksContainer);

        // Minimal editorial footer action strip (left-aligned: Copy + Regenerate)
        LinearLayout footerRow = new LinearLayout(activity);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        fLp.topMargin = dp(10);
        footerRow.setLayoutParams(fLp);
        footerRow.setVisibility(View.GONE);

        TextView btnCopy = new TextView(activity);
        btnCopy.setText("复制");
        btnCopy.setTextSize(11.5f);
        btnCopy.setTypeface(null, Typeface.BOLD);
        btnCopy.setTextColor(palette.textSecondary);
        btnCopy.setPadding(dp(11), dp(5), dp(11), dp(5));
        GradientDrawable copyBg = new GradientDrawable();
        copyBg.setCornerRadius(dp(99));
        copyBg.setColor(palette.surface);
        copyBg.setStroke(dp(1), palette.stroke);
        btnCopy.setBackground(copyBg);
        UiMotionHelper.attachSpringPress(btnCopy);
        btnCopy.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String copyText;
            if (tvBody.getTag() instanceof String) {
                copyText = AgentMarkdownRenderer.stripToPlainText((String) tvBody.getTag()).trim();
            } else {
                CharSequence raw = tvBody.getText();
                copyText = raw == null ? "" : raw.toString().trim();
            }
            if (copyText.isEmpty()) return;
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("pilgrim_reply", copyText));
                Toast.makeText(activity, "已复制建议内容", Toast.LENGTH_SHORT).show();
            }
        });
        footerRow.addView(btnCopy);

        TextView btnRegen = new TextView(activity);
        btnRegen.setText("重新生成");
        btnRegen.setTextSize(11.5f);
        btnRegen.setTypeface(null, Typeface.BOLD);
        btnRegen.setTextColor(palette.textSecondary);
        btnRegen.setPadding(dp(11), dp(5), dp(11), dp(5));
        GradientDrawable regenBg = new GradientDrawable();
        regenBg.setCornerRadius(dp(99));
        regenBg.setColor(palette.surface);
        regenBg.setStroke(dp(1), palette.stroke);
        btnRegen.setBackground(regenBg);
        LinearLayout.LayoutParams rgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rgLp.leftMargin = dp(8);
        btnRegen.setLayoutParams(rgLp);
        UiMotionHelper.attachSpringPress(btnRegen);
        btnRegen.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (isRequestRunning || isCompacting) {
                Toast.makeText(activity, "当前回复进行中，请稍候", Toast.LENGTH_SHORT).show();
                return;
            }
            String lastUserPrompt = findLastUserMessageText();
            if (lastUserPrompt.isEmpty()) {
                Toast.makeText(activity, "暂无可重新生成的提问", Toast.LENGTH_SHORT).show();
                return;
            }
            executeSubmitPromptInternal(lastUserPrompt, activeRequestIntent, false);
        });
        footerRow.addView(btnRegen);

        final String audioItemKey = "agent_msg_" + (++audioBubbleSequence);
        TextView btnAudioSpeak = new TextView(activity);
        btnAudioSpeak.setText("🎧 朗读");
        btnAudioSpeak.setTextSize(11.5f);
        btnAudioSpeak.setTypeface(null, Typeface.BOLD);
        btnAudioSpeak.setSingleLine(true);
        btnAudioSpeak.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.leftMargin = dp(8);
        btnAudioSpeak.setLayoutParams(spLp);
        UiMotionHelper.attachSpringPress(btnAudioSpeak);
        btnAudioSpeak.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String speakSource;
            if (tvBody.getTag() instanceof String) {
                speakSource = ((String) tvBody.getTag()).trim();
            } else {
                CharSequence raw = tvBody.getText();
                speakSource = raw == null ? "" : raw.toString().trim();
            }
            if (speakSource.isEmpty()) {
                Toast.makeText(activity, "暂无可朗读内容", Toast.LENGTH_SHORT).show();
                return;
            }
            audioGuidePlayer.toggleSpeak(audioItemKey, speakSource);
        });
        footerRow.addView(btnAudioSpeak);

        TextView btnAudioSpeed = new TextView(activity);
        btnAudioSpeed.setText(PilgrimAudioGuideHelper.formatSpeedLabel(audioGuidePlayer.getCurrentSpeed()));
        btnAudioSpeed.setTextSize(11f);
        btnAudioSpeed.setTypeface(null, Typeface.BOLD);
        btnAudioSpeed.setSingleLine(true);
        btnAudioSpeed.setPadding(dp(9), dp(5), dp(9), dp(5));
        btnAudioSpeed.setVisibility(View.GONE);
        btnAudioSpeed.setContentDescription("切换朗读倍速");
        LinearLayout.LayoutParams spdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spdLp.leftMargin = dp(6);
        btnAudioSpeed.setLayoutParams(spdLp);
        UiMotionHelper.attachSpringPress(btnAudioSpeed);
        btnAudioSpeed.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            float nextSpeed = audioGuidePlayer.cycleSpeed();
            btnAudioSpeed.setText(PilgrimAudioGuideHelper.formatSpeedLabel(nextSpeed));
        });
        footerRow.addView(btnAudioSpeed);

        styleAssistantAudioButtons(btnAudioSpeak, btnAudioSpeed, false, audioGuidePlayer.getCurrentSpeed(), palette);

        container.addView(footerRow);

        layoutFeed.addView(container);
        UiMotionHelper.springPopIn(container, 0L);
        AssistantBubbleViews bubbleViews = new AssistantBubbleViews(
                container,
                tvBadge,
                traceBox,
                traceHeaderRow,
                traceLiveDot,
                tvTraceStatusIcon,
                tvTraceHeader,
                tvTraceCountBadge,
                ivTraceChevron,
                traceContentContainer,
                traceStepsContainer,
                traceThinkingContainer,
                tvTraceThinkingBody,
                tvBody,
                bodyBlocksContainer,
                footerRow,
                audioItemKey,
                btnAudioSpeak,
                btnAudioSpeed
        );
        renderedAssistantBubbles.add(bubbleViews);
        traceBox.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            bubbleViews.traceUserToggled = true;
            setTraceExpanded(bubbleViews, !bubbleViews.traceExpanded, true);
        });
        return bubbleViews;
    }

    private void refreshAssistantAudioControls(boolean playing, @Nullable String activeKey, float speed) {
        if (destroyed || renderedAssistantBubbles.isEmpty()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        for (AssistantBubbleViews bubble : renderedAssistantBubbles) {
            if (bubble == null) continue;
            boolean isThisPlaying = playing && activeKey != null && activeKey.equals(bubble.audioItemKey);
            styleAssistantAudioButtons(bubble.btnAudioSpeak, bubble.btnAudioSpeed, isThisPlaying, speed, palette);
        }
    }

    private void styleAssistantAudioButtons(
            @NonNull TextView btnSpeak,
            @NonNull TextView btnSpeed,
            boolean isPlayingThis,
            float speed,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        GradientDrawable speakBg = new GradientDrawable();
        speakBg.setCornerRadius(dp(99));
        if (isPlayingThis) {
            speakBg.setColor(palette.softPrimaryBg);
            speakBg.setStroke(dp(1), readableAccent);
            btnSpeak.setText("⏹ 停止");
            btnSpeak.setTextColor(readableAccent);
        } else {
            speakBg.setColor(palette.surface);
            speakBg.setStroke(dp(1), palette.stroke);
            btnSpeak.setText("🎧 朗读");
            btnSpeak.setTextColor(palette.textSecondary);
        }
        btnSpeak.setBackground(speakBg);

        GradientDrawable speedBg = new GradientDrawable();
        speedBg.setCornerRadius(dp(99));
        speedBg.setColor(palette.softPrimaryBg);
        speedBg.setStroke(dp(1), palette.stroke);
        btnSpeed.setBackground(speedBg);
        btnSpeed.setTextColor(readableAccent);
        btnSpeed.setText(PilgrimAudioGuideHelper.formatSpeedLabel(speed));
        btnSpeed.setVisibility(isPlayingThis ? View.VISIBLE : View.GONE);
    }

    @NonNull
    private String findLastUserMessageText() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            TourAgentModels.AgentChatMessage m = messages.get(i);
            if (m != null && m.fromUser && !m.text.trim().isEmpty()) {
                return m.text.trim();
            }
        }
        return activeRequestPrompt.trim();
    }

    private void appendStructuredCard(@NonNull TourAgentModels.AgentCard card) {
        appendStructuredCard(card, false);
    }

    private void appendStructuredCard(@NonNull TourAgentModels.AgentCard card, boolean isRestoring) {
        if ("spot_list".equals(card.type) && !card.spots.isEmpty()) {
            spotCarouselBinder.appendSpotListCard(layoutFeed, card);
        } else if ("route_draft".equals(card.type) && !card.stops.isEmpty()) {
            if (!isRestoring) {
                autoSaveRouteDraftCard(card);
            }
            proposalCardBinder.appendRouteDraftCard(layoutFeed, card);
        } else if ("action_proposal".equals(card.type)
                && (!card.items.isEmpty() || !card.proposedOrder.isEmpty())) {
            activeProposals.add(card);
            proposalCardBinder.appendActionProposalCard(layoutFeed, card);
        }
    }

    private void autoSaveRouteDraftCard(@NonNull TourAgentModels.AgentCard card) {
        String appUserId = authSession.getCurrentAppUserId();
        String draftWorkName = resolveWorkNameForDraftCard(card);
        String depMode = PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT;
        int remMinutes = 180;
        String cloudId = "";
        int cloudRev = 0;
        String targetKey = PilgrimAssistantStore.draftKeyForWork(draftWorkName);
        for (PilgrimAssistantStore.WorkRouteDraft existing : pilgrimStore.loadDrafts(appUserId)) {
            if (existing.draftKey.equals(targetKey) || existing.workName.equalsIgnoreCase(draftWorkName)) {
                depMode = existing.departureMode;
                remMinutes = existing.remainingMinutes;
                cloudId = existing.cloudId;
                cloudRev = existing.cloudRevision;
                break;
            }
        }
        PilgrimAssistantStore.WorkRouteDraft autoDraft = PilgrimAssistantStore.buildDraftSeparatingUnknownHours(
                draftWorkName,
                currentContext.subjectId,
                depMode,
                remMinutes,
                card.stops
        ).withCloudSync(cloudId, cloudRev, null);
        pilgrimStore.saveDraft(appUserId, autoDraft);
        latestReceivedRouteDraft = autoDraft;
        refreshPilgrimV01Strip();
    }

    @NonNull
    private String resolveWorkNameForDraftCard(@NonNull TourAgentModels.AgentCard card) {
        if (!currentContext.animeName.isEmpty()) {
            return currentContext.animeName;
        }
        for (TourAgentModels.AgentStopItem stop : card.stops) {
            if (stop != null && !stop.workName.isEmpty()) {
                return stop.workName;
            }
        }
        if (!card.targetPlanTitle.isEmpty()) {
            return card.targetPlanTitle;
        }
        if (!card.title.isEmpty()) {
            int sep = card.title.indexOf(" · ");
            return sep > 0 ? card.title.substring(0, sep).trim() : card.title;
        }
        return "当前巡礼路线";
    }

    public void refreshPilgrimV01Strip() {
        if (destroyed) return;
        if (tvPilgrimVisionFallbackBadge != null) {
            if (currentContext.visionFallbackUsed) {
                AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
                String label = currentContext.visionModelLabel.trim();
                String badgeText;
                if (label.isEmpty()) {
                    badgeText = "⚡ 备用识图模型";
                } else if (label.contains("备用")) {
                    badgeText = "⚡ " + label;
                } else {
                    badgeText = "⚡ 备用识图 · " + label;
                }
                tvPilgrimVisionFallbackBadge.setText(badgeText);
                AgentComposerDockHelper.styleStripChipAmber(activity, tvPilgrimVisionFallbackBadge, palette);
                tvPilgrimVisionFallbackBadge.setVisibility(View.VISIBLE);
            } else {
                tvPilgrimVisionFallbackBadge.setVisibility(View.GONE);
            }
        }
        notifySidebarStateChanged();
    }

    @NonNull
    public AgentSidebarController.ToolBadges buildSidebarToolBadges() {
        if (destroyed) {
            return AgentSidebarController.ToolBadges.empty();
        }
        String appUserId = authSession.getCurrentAppUserId();
        if (!currentProjectId.isEmpty() && sessionStore.findProject(appUserId, currentProjectId) == null) {
            currentProjectId = "";
        }

        PilgrimAssistantStore.CorrectionMemory existingMem = findExistingCorrectionForContext(appUserId);
        boolean hasUnappliedMem = existingMem != null
                && !existingMem.correctedWork.isEmpty()
                && !existingMem.correctedWork.equalsIgnoreCase(currentContext.animeName);
        int candidateTotal = !currentContext.verifiedWorkCandidates.isEmpty()
                ? currentContext.verifiedWorkCandidates.size()
                : currentContext.workCandidates.size();
        String workBadge;
        if (hasUnappliedMem) {
            workBadge = "待核对";
        } else if (!currentContext.animeName.isEmpty()) {
            workBadge = currentContext.animeName;
        } else if (candidateTotal > 0) {
            workBadge = candidateTotal + " 项候选";
        } else {
            workBadge = "";
        }

        String guideBadge;
        if (currentContext.sceneEvidence != null && currentContext.sceneEvidence.isSceneVerified()) {
            guideBadge = "已核实分镜";
        } else if (spotConfirmed && !currentContext.animeName.isEmpty()) {
            guideBadge = "已解锁";
        } else if (!currentContext.animeName.isEmpty() || !currentContext.locationName.isEmpty()) {
            guideBadge = "导览";
        } else {
            guideBadge = "";
        }

        List<PilgrimAssistantStore.WorkRouteDraft> allDrafts = pilgrimStore.loadDrafts(appUserId);
        PilgrimAssistantStore.WorkRouteDraft activeDraft = resolveCurrentRouteDraft(allDrafts, false);
        int draftCount = allDrafts.size();
        boolean nearbyMergeDetected = hasNearbyCrossWorkMerge(activeDraft, allDrafts);
        String draftsBadge;
        if (draftCount > 0) {
            draftsBadge = nearbyMergeDetected ? ("可合并 · " + draftCount) : (draftCount + " 份草稿");
        } else {
            draftsBadge = "";
        }

        boolean inTripOn = pilgrimStore.isInTripModeEnabled(appUserId);
        String inTripBadge;
        if (inTripOn) {
            PilgrimAssistantStore.WorkRouteDraft monitoredDraft = activeDraft != null
                    ? activeDraft
                    : resolveCurrentRouteDraft(allDrafts, true);
            int alertCount = monitoredDraft == null
                    ? 0
                    : PilgrimAssistantStore.evaluateInTripAlerts(monitoredDraft).size();
            inTripBadge = alertCount > 0 ? (alertCount + " 项提醒") : "已开启";
        } else {
            inTripBadge = "";
        }

        return new AgentSidebarController.ToolBadges(
                workBadge,
                guideBadge,
                draftsBadge,
                nearbyMergeDetected,
                inTripBadge,
                inTripOn
        );
    }

    private boolean hasNearbyCrossWorkMerge(
            @Nullable PilgrimAssistantStore.WorkRouteDraft primaryDraft,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> allDrafts
    ) {
        if (allDrafts.size() < 2) return false;
        if (primaryDraft != null) {
            for (PilgrimAssistantStore.WorkRouteDraft other : allDrafts) {
                if (other != null && !other.draftKey.equals(primaryDraft.draftKey)) {
                    if (PilgrimAssistantStore.evaluateCrossWorkMerge(
                            primaryDraft, other, primaryDraft.remainingMinutes).worthMerging) {
                        return true;
                    }
                }
            }
            return false;
        }
        for (int i = 0; i < allDrafts.size(); i++) {
            for (int j = i + 1; j < allDrafts.size(); j++) {
                PilgrimAssistantStore.WorkRouteDraft a = allDrafts.get(i);
                PilgrimAssistantStore.WorkRouteDraft b = allDrafts.get(j);
                if (PilgrimAssistantStore.evaluateCrossWorkMerge(a, b, a.remainingMinutes).worthMerging) {
                    return true;
                }
            }
        }
        return false;
    }

    public void openWorkCandidatesSheet() {
        if (destroyed) return;
        composerDockHelper.hideAllPopovers();
        final String appUserId = authSession.getCurrentAppUserId();
        final List<PilgrimAssistantStore.WorkCandidate> candidates = buildEffectiveWorkCandidates();
        final PilgrimAssistantStore.CorrectionMemory existingMem = findExistingCorrectionForContext(appUserId);

        PilgrimV01Sheets.showWorkCandidateAndCorrectionSheet(
                activity,
                currentContext,
                candidates,
                existingMem,
                new PilgrimV01Sheets.WorkSelectionCallback() {
                    @Override
                    public void onSelectionApplied(
                            @NonNull String workName,
                            int subjectId,
                            @NonNull String spotName,
                            boolean confirmed,
                            boolean saveLongTermMemory
                    ) {
                        onSelectionApplied(workName, subjectId, spotName, "", confirmed, saveLongTermMemory);
                    }

                    @Override
                    public void onSelectionApplied(
                            @NonNull String workName,
                            int subjectId,
                            @NonNull String spotName,
                            @NonNull String pointId,
                            boolean confirmed,
                            boolean saveLongTermMemory
                    ) {
                        applyWorkAndSpotCorrection(
                                appUserId,
                                workName,
                                subjectId,
                                spotName,
                                pointId,
                                confirmed,
                                saveLongTermMemory
                        );
                    }
                }
        );
    }

    private void applyWorkAndSpotCorrection(
            @NonNull String appUserId,
            @NonNull String workName,
            int subjectId,
            @NonNull String spotName,
            @NonNull String pointId,
            boolean confirmed,
            boolean saveLongTermMemory
    ) {
        String prevWork = currentContext.animeName;
        String prevSpot = currentContext.locationName;
        boolean prevConfirmed = spotConfirmed;
        String memoryLocationKey = !currentContext.locationName.isEmpty()
                ? currentContext.locationName
                : (!anchorLocationKey.isEmpty() ? anchorLocationKey : spotName);

        boolean canRememberWithFingerprint = PilgrimAssistantStore.canRememberCorrection(
                saveLongTermMemory,
                currentContext.imageFingerprint
        );
        String effectivePointId = confirmed ? pointId : "";

        // 1. Apply local context update immediately
        spotConfirmed = confirmed;
        currentContext = currentContext.withCorrection(
                workName,
                subjectId,
                spotName,
                effectivePointId,
                confirmed,
                null
        );
        if (anchorLocationKey.isEmpty() && !spotName.isEmpty()) {
            anchorLocationKey = spotName;
        }
        if (canRememberWithFingerprint) {
            String keyToSave = memoryLocationKey.isEmpty() ? spotName : memoryLocationKey;
            pilgrimStore.saveLongTermCorrection(appUserId, keyToSave, workName, spotName);
        }

        refreshContextPill();
        refreshPilgrimV01Strip();
        refreshContextMeter();

        if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
            cardWelcome.setVisibility(View.GONE);
        }

        // 2. When logged in, submit to /api/app/agent/corrections with fingerprint-gated remember
        if (authSession.isLoggedIn()) {
            String authCred = authSession.getToken();
            startThinkingIndicator("正在同步作品与机位纠正并刷新解说…");
            apiClient.submitCorrection(
                    authCred,
                    workName,
                    subjectId,
                    confirmed ? spotName : "",
                    effectivePointId,
                    canRememberWithFingerprint,
                    canRememberWithFingerprint ? currentContext.imageFingerprint : null,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.CorrectionResult>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.CorrectionResult res) {
                            mainHandler.post(() -> {
                                if (destroyed) return;
                                stopThinkingIndicator();
                                String syncedWork = res.confirmedWork.isEmpty() ? workName : res.confirmedWork;
                                int syncedSubject = res.subjectId > 0 ? res.subjectId : subjectId;
                                String syncedSpot = res.confirmedSpot.isEmpty() ? spotName : res.confirmedSpot;
                                String syncedPointId = res.confirmedPointId.isEmpty() ? effectivePointId : res.confirmedPointId;
                                spotConfirmed = !syncedSpot.isEmpty() || confirmed;
                                currentContext = currentContext.withCorrection(
                                        syncedWork,
                                        syncedSubject,
                                        syncedSpot,
                                        syncedPointId,
                                        spotConfirmed,
                                        res.sceneEvidence
                                );
                                if (!res.sessionId.isEmpty()) {
                                    sessionId = res.sessionId;
                                }
                                refreshContextPill();
                                refreshPilgrimV01Strip();
                                refreshContextMeter();

                                String body = PilgrimAssistantStore.scrubTechnicalJargon(res.reply);
                                if (body.isEmpty()) {
                                    body = PilgrimAssistantStore.buildGuidePresentation(
                                            currentContext,
                                            spotConfirmed,
                                            resolveVerifiedEpisodeCitation()
                                    ).briefSpoilerFree;
                                }
                                String badge = res.remembered ? "已记住同图纠正" : "已同步纠正";
                                AssistantBubbleViews views = createAssistantBubbleShell(badge);
                                setAssistantBodyMarkdown(views, body);
                                if (!body.trim().isEmpty()) {
                                    views.footerActions.setVisibility(View.VISIBLE);
                                }

                                if (res.sceneEvidence != null) {
                                    appendSceneEvidenceToFeed(res.sceneEvidence);
                                }

                                List<TourAgentModels.AgentCard> cardsToRender = new ArrayList<>(res.cards);
                                if (cardsToRender.isEmpty() && !res.stops.isEmpty()) {
                                    cardsToRender.add(new TourAgentModels.AgentCard(
                                            "spot_list",
                                            "corr_spots_" + System.currentTimeMillis(),
                                            "",
                                            "",
                                            "",
                                            syncedWork.isEmpty() ? "刷新后的推荐机位" : "《" + syncedWork + "》关联巡礼机位",
                                            "已根据你的纠正更新周边取景机位",
                                            "draft",
                                            0,
                                            "",
                                            false,
                                            "",
                                            "",
                                            res.stops,
                                            null,
                                            null,
                                            "",
                                            ""
                                    ));
                                }
                                if (res.refreshedTurn.savedProposal != null) {
                                    latestSavedProposal = res.refreshedTurn.savedProposal;
                                    boolean hasProp = false;
                                    for (TourAgentModels.AgentCard c : cardsToRender) {
                                        if (c != null && res.refreshedTurn.savedProposal.proposalId.equals(c.proposalId)) {
                                            hasProp = true;
                                            break;
                                        }
                                    }
                                    if (!hasProp) {
                                        cardsToRender.add(res.refreshedTurn.savedProposal.toAgentCard());
                                    }
                                }
                                for (TourAgentModels.AgentCard c : cardsToRender) {
                                    appendStructuredCard(c);
                                }
                                messages.add(new TourAgentModels.AgentChatMessage(false, body, cardsToRender, "pilgrim_v01"));
                                persistCurrentSessionIfNonEmpty();
                                notifyPendingCount();
                                refreshContextMeter();
                                scrollToBottom();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            mainHandler.post(() -> {
                                if (destroyed) return;
                                stopThinkingIndicator();
                                PilgrimAssistantStore.GuidePresentation guide = PilgrimAssistantStore.buildGuidePresentation(
                                        currentContext,
                                        spotConfirmed,
                                        resolveVerifiedEpisodeCitation()
                                );
                                appendLocalAssistantBubble(
                                        "本地导览",
                                        guide.briefSpoilerFree + "\n\n（已在本机应用你的纠正；云端解说暂未连接，当前展示本地导览）"
                                );
                                persistCurrentSessionIfNonEmpty();
                                refreshContextMeter();
                                scrollToBottom();
                            });
                        }
                    }
            );
            return;
        }

        // Offline / unauthenticated local fallback
        boolean changed = !workName.equalsIgnoreCase(prevWork)
                || !spotName.equalsIgnoreCase(prevSpot)
                || confirmed != prevConfirmed;
        if (changed) {
            PilgrimAssistantStore.GuidePresentation guide = PilgrimAssistantStore.buildGuidePresentation(
                    currentContext,
                    spotConfirmed,
                    resolveVerifiedEpisodeCitation()
            );
            appendLocalAssistantBubble("现场导览", guide.briefSpoilerFree);
            refreshContextMeter();
            scrollToBottom();
        }
        persistCurrentSessionIfNonEmpty();
    }

    public void openLayeredGuideSheet() {
        if (destroyed) return;
        composerDockHelper.hideAllPopovers();
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        String appUserId = authSession.getCurrentAppUserId();
        AgentModelSettings.ResolvedEndpoint fallbackDirect = modelSettings.resolveEffectiveDirectEndpoint();

        PilgrimV01Sheets.showLayeredGuideSheet(
                activity,
                currentContext,
                spotConfirmed,
                resolveVerifiedEpisodeCitation(),
                apiClient,
                authCred,
                appUserId,
                sessionId,
                new ArrayList<>(messages),
                fallbackDirect,
                new PilgrimV01Sheets.GuideActionCallback() {
                    @Override
                    public void onConfirmSpotRequested() {
                        spotConfirmed = true;
                        String resolvedSpot = !currentContext.locationName.isEmpty()
                                ? currentContext.locationName
                                : (!currentContext.address.isEmpty() ? currentContext.address : "当前确认机位");
                        currentContext = currentContext.withCorrection(
                                currentContext.animeName,
                                currentContext.subjectId,
                                resolvedSpot,
                                currentContext.pointId,
                                true,
                                currentContext.sceneEvidence
                        );
                        refreshContextPill();
                        refreshPilgrimV01Strip();
                        refreshContextMeter();
                        persistCurrentSessionIfNonEmpty();
                        Toast.makeText(activity, "已确认当前取景机位，已解锁现场导览与导航入口", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onNavigateSpotRequested() {
                        openCurrentContextSpotNavigation();
                    }

                    @Override
                    public void onAskDetailedInChat(@NonNull String prompt) {
                        sendUserMessage(prompt, "explain_detail");
                    }

                    @Override
                    public void onDetailedAnalysisLoaded(@NonNull TourAgentModels.AgentTurnResult turnResult) {
                        if (destroyed) return;
                        if (!turnResult.sessionId.isEmpty() && sessionId.isEmpty()) {
                            sessionId = turnResult.sessionId;
                        }
                        if (turnResult.sceneEvidence != null) {
                            currentContext = currentContext.withSceneEvidence(turnResult.sceneEvidence);
                        }
                        if (turnResult.savedProposal != null) {
                            latestSavedProposal = turnResult.savedProposal;
                        }
                        refreshPilgrimV01Strip();
                        persistCurrentSessionIfNonEmpty();
                    }
                }
        );
    }

    public void openRouteDraftsSheet() {
        if (destroyed) return;
        composerDockHelper.hideAllPopovers();
        final String appUserId = authSession.getCurrentAppUserId();
        final String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        final List<PilgrimAssistantStore.WorkRouteDraft> allDrafts = pilgrimStore.loadDrafts(appUserId);
        final PilgrimAssistantStore.WorkRouteDraft currentDraft = resolveCurrentRouteDraft(allDrafts, true);

        PilgrimV01Sheets.showRouteDraftAndMergeSheet(
                activity,
                pilgrimStore,
                appUserId,
                currentDraft,
                allDrafts,
                currentContext,
                apiClient,
                authCred,
                new PilgrimV01Sheets.RouteDraftCallback() {
                    @Override
                    public void onDraftUpdated(@NonNull PilgrimAssistantStore.WorkRouteDraft updated) {
                        pilgrimStore.saveDraft(appUserId, updated);
                        latestReceivedRouteDraft = updated;
                        refreshPilgrimV01Strip();
                    }

                    @Override
                    public void onRequestConfirmSaveToPlan(@NonNull PilgrimAssistantStore.WorkRouteDraft draft) {
                        if (authSession.isLoggedIn()) {
                            openFormalPlanPrepareSheetForDraft(draft);
                        } else {
                            appendProposalCardFromDraft(draft);
                        }
                    }

                    @Override
                    public void onRequestReorderExistingPlan(int planId, @NonNull String planTitle) {
                        openExistingPlanReorderSheet(planId, planTitle);
                    }
                }
        );
    }

    public void openExistingPlanReorderSheet(int planId, @Nullable String planTitle) {
        if (destroyed) return;
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        PilgrimV01Sheets.showPlanReorderPrepareSheet(
                activity,
                apiClient,
                authCred,
                planId,
                planTitle,
                confirmResult -> {
                    if (destroyed) return;
                    if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
                        cardWelcome.setVisibility(View.GONE);
                    }
                    String targetName = confirmResult.planName.isEmpty()
                            ? (planTitle == null || planTitle.isEmpty() ? ("行程 #" + confirmResult.planId) : planTitle)
                            : confirmResult.planName;
                    appendLocalAssistantBubble(
                            "已更新行程顺序",
                            "已确认更新正式待出行计划「" + targetName + "」的站点顺序。"
                    );
                    persistCurrentSessionIfNonEmpty();
                    refreshContextMeter();
                    scrollToBottom();
                    Toast.makeText(activity, confirmResult.message, Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void openFormalPlanPrepareSheetForDraft(@NonNull PilgrimAssistantStore.WorkRouteDraft draft) {
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        List<TourAgentModels.AgentStopItem> items = buildProposedStopsFromDraft(draft);
        String defaultDest = !currentContext.address.isEmpty()
                ? currentContext.address
                : (!currentContext.locationName.isEmpty() ? currentContext.locationName : draft.workName);
        PilgrimV01Sheets.showActionPrepareConfirmSheet(
                activity,
                apiClient,
                authCred,
                draft,
                items,
                currentContext.travelPlanId,
                currentContext.travelPlanTitle,
                defaultDest,
                confirmResult -> {
                    if (destroyed) return;
                    if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
                        cardWelcome.setVisibility(View.GONE);
                    }
                    String planTitle = confirmResult.planName.isEmpty()
                            ? (currentContext.travelPlanTitle.isEmpty() ? draft.title : currentContext.travelPlanTitle)
                            : confirmResult.planName;
                    String skipNote = confirmResult.skippedCount > 0
                            ? "（已自动跳过重复站点 " + confirmResult.skippedCount + " 处）"
                            : "";
                    TourAgentModels.AgentCard confirmedCard = new TourAgentModels.AgentCard(
                            "action_proposal",
                            "confirmed_" + System.currentTimeMillis(),
                            confirmResult.proposalId,
                            "",
                            "travel_plan_add_stops",
                            "已写入正式行程 · " + planTitle,
                            confirmResult.message + skipNote,
                            "confirmed",
                            confirmResult.planId,
                            planTitle,
                            false,
                            "已写入行程",
                            "暂不写入",
                            null,
                            null,
                            items,
                            "",
                            ""
                    );
                    appendStructuredCard(confirmedCard);
                    messages.add(new TourAgentModels.AgentChatMessage(
                            false,
                            "",
                            Collections.singletonList(confirmedCard),
                            "pilgrim_v01_draft"
                    ));
                    persistCurrentSessionIfNonEmpty();
                    notifyPendingCount();
                    refreshContextMeter();
                    scrollToBottom();
                    Toast.makeText(activity, confirmResult.message, Toast.LENGTH_SHORT).show();
                }
        );
    }

    public void openInTripAlertsSheet() {
        if (destroyed) return;
        composerDockHelper.hideAllPopovers();
        final String appUserId = authSession.getCurrentAppUserId();
        final List<PilgrimAssistantStore.WorkRouteDraft> allDrafts = pilgrimStore.loadDrafts(appUserId);
        final PilgrimAssistantStore.WorkRouteDraft currentDraft = resolveCurrentRouteDraft(allDrafts, true);

        PilgrimV01Sheets.showInTripAlertsSheet(
                activity,
                pilgrimStore,
                appUserId,
                currentDraft,
                new PilgrimV01Sheets.InTripCallback() {
                    @Override
                    public void onInTripToggled(boolean enabled) {
                        pilgrimStore.setInTripModeEnabled(appUserId, enabled);
                        refreshPilgrimV01Strip();
                    }

                    @Override
                    public void onApplySkipStopAndReplan(@NonNull PilgrimAssistantStore.WorkRouteDraft updatedDraft) {
                        pilgrimStore.saveDraft(appUserId, updatedDraft);
                        latestReceivedRouteDraft = updatedDraft;
                        if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
                            cardWelcome.setVisibility(View.GONE);
                        }
                        String confirmSummary = "已按你的确认更新「" + updatedDraft.workName + "」路线草稿：当前保留 "
                                + updatedDraft.activeStops.size() + " 站，预计总耗时约 "
                                + updatedDraft.estimateTotalMinutes() + " 分钟。如需写入正式行程，可在「路线草稿」中发起确认提案。";
                        appendLocalAssistantBubble("行程中重排", confirmSummary);
                        persistCurrentSessionIfNonEmpty();
                        refreshPilgrimV01Strip();
                        refreshContextMeter();
                        scrollToBottom();
                    }
                }
        );
    }

    @NonNull
    private List<TourAgentModels.AgentStopItem> buildProposedStopsFromDraft(
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft
    ) {
        List<TourAgentModels.AgentStopItem> proposedStops = new ArrayList<>();
        for (TourAgentModels.AgentStopItem stop : draft.activeStops) {
            if (stop == null) continue;
            proposedStops.add(new TourAgentModels.AgentStopItem(
                    stop.name,
                    stop.address,
                    stop.description,
                    stop.latitude,
                    stop.longitude,
                    stop.episode,
                    stop.imageUrl,
                    stop.distanceMeters,
                    stop.walkMinutes,
                    "proposed",
                    stop.openHoursStatus,
                    stop.openHoursLabel,
                    stop.workName.isEmpty() ? draft.workName : stop.workName,
                    stop.stayMinutes,
                    stop.pointId,
                    stop.subjectId,
                    stop.sourceUrl
            ));
        }
        return proposedStops;
    }

    private void appendProposalCardFromDraft(@NonNull PilgrimAssistantStore.WorkRouteDraft draft) {
        List<TourAgentModels.AgentStopItem> proposedStops = buildProposedStopsFromDraft(draft);
        if (proposedStops.isEmpty()) {
            Toast.makeText(activity, "当前路线草稿暂无可写入的站点", Toast.LENGTH_SHORT).show();
            return;
        }
        if (cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
            cardWelcome.setVisibility(View.GONE);
        }
        int targetPlanId = currentContext.travelPlanId;
        String planTitle = !currentContext.travelPlanTitle.isEmpty()
                ? currentContext.travelPlanTitle
                : (!draft.workName.isEmpty() ? draft.workName + " 巡礼路线" : "本次巡礼行程");
        String proposalHash = TourAgentModels.computeProposalHash(targetPlanId, proposedStops);
        String proposalId = "prop_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        boolean requiresLogin = !authSession.isLoggedIn();
        String subtitle = targetPlanId > 0
                ? "来自「" + draft.workName + "」草稿，点击确认后才会向「" + planTitle + "」写入 " + proposedStops.size() + " 处机位"
                : "已从「" + draft.workName + "」草稿整理 " + proposedStops.size() + " 处机位，点击确认后可选择或新建待出行计划";

        TourAgentModels.AgentCard proposalCard = new TourAgentModels.AgentCard(
                "action_proposal",
                "prop_card_" + System.currentTimeMillis(),
                proposalId,
                proposalHash,
                "travel_plan_add_stops",
                "行程更新提案 · " + draft.workName,
                subtitle,
                "pending_confirmation",
                targetPlanId,
                planTitle,
                requiresLogin,
                targetPlanId > 0 ? "确认加入行程" : "选择行程并加入",
                "暂不写入",
                null,
                null,
                proposedStops,
                "",
                ""
        );
        appendStructuredCard(proposalCard);
        messages.add(new TourAgentModels.AgentChatMessage(
                false,
                "",
                Collections.singletonList(proposalCard),
                "pilgrim_v01_draft"
        ));
        persistCurrentSessionIfNonEmpty();
        notifyPendingCount();
        refreshContextMeter();
        scrollToBottom();
    }

    private void openCurrentContextSpotNavigation() {
        String spotTitle = !currentContext.locationName.isEmpty()
                ? currentContext.locationName
                : (!currentContext.animeName.isEmpty() ? currentContext.animeName : "");
        boolean hasCoords = currentContext.latitude != null && currentContext.longitude != null;
        if (spotTitle.isEmpty() && currentContext.address.isEmpty() && !hasCoords) {
            Toast.makeText(activity, "请先确认具体机位地点后再开启导航", Toast.LENGTH_SHORT).show();
            return;
        }
        TourAgentModels.AgentStopItem target = new TourAgentModels.AgentStopItem(
                spotTitle.isEmpty() ? "巡礼机位" : spotTitle,
                currentContext.address,
                "",
                currentContext.latitude,
                currentContext.longitude,
                "",
                "",
                null,
                null,
                "existing"
        );
        spotCarouselBinder.openExternalNavigation(target);
    }

    private void appendLocalAssistantBubble(@NonNull String stateLabel, @NonNull String bodyText) {
        AssistantBubbleViews views = createAssistantBubbleShell(stateLabel);
        setAssistantBodyMarkdown(views, bodyText);
        if (!bodyText.trim().isEmpty()) {
            views.footerActions.setVisibility(View.VISIBLE);
        }
        messages.add(new TourAgentModels.AgentChatMessage(false, bodyText, null, "pilgrim_v01"));
    }

    @NonNull
    private List<PilgrimAssistantStore.WorkCandidate> buildEffectiveWorkCandidates() {
        if (!currentContext.verifiedWorkCandidates.isEmpty()) {
            List<PilgrimAssistantStore.WorkCandidate> fromVision = new ArrayList<>();
            for (TourAgentModels.VisionWorkCandidate vc : currentContext.verifiedWorkCandidates) {
                if (vc != null) {
                    fromVision.add(new PilgrimAssistantStore.WorkCandidate(
                            vc.workName,
                            vc.subjectId,
                            vc.spotName,
                            vc.verifiedSpotEvidence,
                            vc.evidenceNote,
                            vc.sourceUrl,
                            "",
                            vc.landmarkRelation
                    ));
                }
            }
            return fromVision;
        }
        if (!currentContext.workCandidates.isEmpty()) {
            return currentContext.workCandidates;
        }
        if (!currentContext.animeName.isEmpty()) {
            List<PilgrimAssistantStore.WorkCandidate> single = new ArrayList<>();
            single.add(new PilgrimAssistantStore.WorkCandidate(
                    currentContext.animeName,
                    currentContext.subjectId,
                    currentContext.locationName,
                    currentContext.subjectId > 0 || spotConfirmed,
                    ""
            ));
            return single;
        }
        return Collections.emptyList();
    }

    @Nullable
    private PilgrimAssistantStore.CorrectionMemory findExistingCorrectionForContext(@Nullable String appUserId) {
        if (!currentContext.locationName.isEmpty()) {
            PilgrimAssistantStore.CorrectionMemory direct =
                    pilgrimStore.findCorrection(appUserId, currentContext.locationName);
            if (direct != null) return direct;
        }
        if (!anchorLocationKey.isEmpty()) {
            PilgrimAssistantStore.CorrectionMemory anchored =
                    pilgrimStore.findCorrection(appUserId, anchorLocationKey);
            if (anchored != null) return anchored;
        }
        if (!currentContext.address.isEmpty()) {
            return pilgrimStore.findCorrection(appUserId, currentContext.address);
        }
        return null;
    }

    @Nullable
    private PilgrimAssistantStore.WorkRouteDraft resolveCurrentRouteDraft(
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            boolean allowFallbackBuild
    ) {
        if (!currentContext.animeName.isEmpty()) {
            String targetKey = PilgrimAssistantStore.draftKeyForWork(currentContext.animeName);
            for (PilgrimAssistantStore.WorkRouteDraft d : allDrafts) {
                if (d.draftKey.equals(targetKey) || d.workName.equalsIgnoreCase(currentContext.animeName)) {
                    return d;
                }
            }
            if (allowFallbackBuild) {
                if (latestReceivedRouteDraft != null
                        && latestReceivedRouteDraft.workName.equalsIgnoreCase(currentContext.animeName)) {
                    return latestReceivedRouteDraft;
                }
                if (!currentContext.existingStops.isEmpty()) {
                    return PilgrimAssistantStore.buildDraftSeparatingUnknownHours(
                            currentContext.animeName,
                            currentContext.subjectId,
                            PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                            180,
                            currentContext.existingStops
                    );
                }
            }
        }
        if (!allDrafts.isEmpty()) {
            return allDrafts.get(0);
        }
        if (allowFallbackBuild) {
            if (latestReceivedRouteDraft != null) {
                return latestReceivedRouteDraft;
            }
            if (!currentContext.existingStops.isEmpty()) {
                String fallbackWork = !currentContext.animeName.isEmpty()
                        ? currentContext.animeName
                        : (!currentContext.travelPlanTitle.isEmpty() ? currentContext.travelPlanTitle : "当前巡礼路线");
                return PilgrimAssistantStore.buildDraftSeparatingUnknownHours(
                        fallbackWork,
                        currentContext.subjectId,
                        PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                        180,
                        currentContext.existingStops
                );
            }
        }
        return null;
    }

    @NonNull
    private String resolveVerifiedEpisodeCitation() {
        if (currentContext.sceneEvidence != null && currentContext.sceneEvidence.isSceneVerified()) {
            StringBuilder sb = new StringBuilder();
            if (!currentContext.sceneEvidence.episode.isEmpty()) {
                sb.append(currentContext.sceneEvidence.episode);
            }
            String ts = currentContext.sceneEvidence.formatTimestamp();
            if (!ts.isEmpty()) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(ts);
            }
            if (sb.length() > 0) return sb.toString();
        }
        String loc = currentContext.locationName.trim();
        if (loc.isEmpty()) return "";
        for (TourAgentModels.AgentStopItem s : currentContext.existingStops) {
            if (s != null && s.name.equalsIgnoreCase(loc) && !s.episode.isEmpty()) {
                return s.episode;
            }
        }
        if (latestReceivedRouteDraft != null) {
            for (TourAgentModels.AgentStopItem s : latestReceivedRouteDraft.activeStops) {
                if (s != null && s.name.equalsIgnoreCase(loc) && !s.episode.isEmpty()) {
                    return s.episode;
                }
            }
        }
        for (TourAgentModels.AgentChatMessage msg : messages) {
            for (TourAgentModels.AgentCard card : msg.cards) {
                for (TourAgentModels.AgentStopItem s : card.spots) {
                    if (s != null && s.name.equalsIgnoreCase(loc) && !s.episode.isEmpty()) {
                        return s.episode;
                    }
                }
                for (TourAgentModels.AgentStopItem s : card.stops) {
                    if (s != null && s.name.equalsIgnoreCase(loc) && !s.episode.isEmpty()) {
                        return s.episode;
                    }
                }
            }
        }
        return "";
    }

    private void startThinkingIndicator(@NonNull String stageLabel) {
        composerDockHelper.startThinkingIndicator(stageLabel);
    }

    private void stopThinkingIndicator() {
        composerDockHelper.stopThinkingIndicator();
    }

    private void updateSendButtonState() {
        updateSendButtonState(true);
    }

    private void updateSendButtonState(boolean animate) {
        composerDockHelper.updateSendButtonState(isRequestRunning, animate);
    }

    private void notifyPendingCount() {
        int pending = 0;
        for (TourAgentModels.AgentCard p : activeProposals) {
            if ("pending_confirmation".equals(p.status)) pending++;
        }
        hostCallbacks.onPendingCountChanged(pending);
    }

    private void scrollToBottom() {
        scrollToBottom(true);
    }

    private void scrollToBottom(boolean force) {
        if (scrollMessages == null) return;
        if (!force && (userPausedAutoScroll || !isNearBottom())) return;
        scrollMessages.post(() -> {
            if (scrollMessages == null || scrollMessages.getChildCount() == 0) return;
            View child = scrollMessages.getChildAt(0);
            int targetY = Math.max(0, child.getBottom() - scrollMessages.getHeight() + scrollMessages.getPaddingBottom());
            scrollMessages.scrollTo(0, targetY);
        });
    }

    private boolean isNearBottom() {
        if (scrollMessages == null || scrollMessages.getChildCount() == 0) return true;
        View child = scrollMessages.getChildAt(0);
        int bottomEdge = child.getBottom() + scrollMessages.getPaddingBottom();
        int visibleBottom = scrollMessages.getScrollY() + scrollMessages.getHeight();
        return (bottomEdge - visibleBottom) <= dp(96);
    }

    private void handleAppTakeoverAction(@NonNull AppAgentBridge.TakeoverAction action) {
        appendTakeoverReceiptCard(action);
        if ("preference".equals(action.actionKind)) {
            if ("color_theme".equalsIgnoreCase(action.target) || "theme".equalsIgnoreCase(action.target)) {
                View activityRoot = activity.findViewById(R.id.mainAgentAssistant);
                if (activityRoot != null) {
                    AppThemeStyler.applyToSecondaryScreen(activity, activityRoot);
                }
            }
            refreshModelControls();
            refreshLiveAppChannel(false);
            Toast.makeText(activity, action.detail, Toast.LENGTH_SHORT).show();
            return;
        }
        if ("diary_note".equals(action.actionKind)) {
            refreshLiveAppChannel(false);
            Toast.makeText(activity, "已写入巡礼手帐：" + action.detail, Toast.LENGTH_SHORT).show();
            return;
        }
        if ("navigate".equals(action.actionKind) && action.autoExecute) {
            mainHandler.postDelayed(() -> {
                if (!destroyed) {
                    AppAgentBridge.executeNavigationTakeover(activity, action.target, action.params);
                }
            }, 520L);
        }
    }

    private void appendTakeoverReceiptCard(@NonNull AppAgentBridge.TakeoverAction action) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        card.setLayoutParams(lp);
        card.setTag(AppThemeStyler.TAG_GROUPED_CARD);
        card.setCardBackgroundColor(palette.surface);
        card.setRadius(dp(20));
        card.setCardElevation(0f);
        card.setStrokeColor(AgentComposerDockHelper.successStrokeColor(palette));
        card.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("✦ APP 接管 · " + action.title);
        tvTitle.setTextColor(AgentComposerDockHelper.successTextColor(palette));
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(tvTitle);

        TextView tvState = new TextView(activity);
        tvState.setText(action.autoExecute ? "已执行" : "已就绪");
        tvState.setTextSize(10.5f);
        tvState.setTypeface(null, Typeface.BOLD);
        AgentComposerDockHelper.styleSuccessBadgePill(activity, tvState, palette);
        tvState.setPadding(dp(8), dp(3), dp(8), dp(3));
        head.addView(tvState);
        inner.addView(head);

        if (!action.detail.isEmpty()) {
            TextView tvDetail = new TextView(activity);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(4);
            tvDetail.setLayoutParams(dlp);
            tvDetail.setText(action.detail);
            tvDetail.setTextColor(palette.textSecondary);
            tvDetail.setTextSize(12.5f);
            inner.addView(tvDetail);
        }

        if ("navigate".equals(action.actionKind) || "diary_note".equals(action.actionKind)) {
            MaterialButton btnGo = new MaterialButton(activity);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(8);
            btnGo.setLayoutParams(blp);
            btnGo.setText("diary_note".equals(action.actionKind) ? "打开巡礼手帐查看" : "立即前往");
            btnGo.setAllCaps(false);
            btnGo.setTextSize(12f);
            btnGo.setCornerRadius(dp(14));
            btnGo.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnGo.setTextColor(palette.primary);
            UiMotionHelper.attachSpringPress(btnGo);
            btnGo.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                AppAgentBridge.executeNavigationTakeover(activity, action.target, action.params);
            });
            inner.addView(btnGo);
        }

        card.addView(inner);
        layoutFeed.addView(card);
        UiMotionHelper.springPopIn(card, 20L);
        scrollToBottom();
    }

    // =========================================================================
    // Session Persistence, Codex Sidebar Bridge & Custom Project Lifecycle
    // =========================================================================

    public void startNewChatFromSidebar(@NonNull String projectId) {
        startFreshConversation(projectId);
    }

    public void restoreSessionFromSidebar(@NonNull AgentSessionStore.SavedSession session) {
        restoreSavedSession(session);
    }

    public void handleActiveSessionMutatedFromSidebar(@Nullable AgentSessionStore.SavedSession updatedOrNull) {
        if (destroyed) return;
        if (updatedOrNull == null) {
            if (isRequestRunning || isCompacting) {
                sessionId = "";
                currentSessionTitle = "";
                currentSessionCreatedAt = "";
                currentSessionPinned = false;
                refreshPilgrimV01Strip();
                return;
            }
            resetConversationWorkspace(currentProjectId, false);
        } else {
            String appUserId = authSession.getCurrentAppUserId();
            currentSessionTitle = updatedOrNull.title;
            currentProjectId = (!updatedOrNull.projectId.isEmpty()
                    && sessionStore.findProject(appUserId, updatedOrNull.projectId) != null)
                    ? updatedOrNull.projectId
                    : "";
            currentSessionPinned = updatedOrNull.pinned;
            refreshPilgrimV01Strip();
        }
    }

    public void startFreshConversation(@NonNull String initialProjectId) {
        if (destroyed) return;
        if (isRequestRunning || isCompacting) {
            Toast.makeText(activity, "请等待当前回复完成后再切换对话", Toast.LENGTH_SHORT).show();
            return;
        }
        resetConversationWorkspace(initialProjectId, true);
    }

    private void resetConversationWorkspace(@NonNull String initialProjectId, boolean persistBeforeReset) {
        ++planActionId;
        planConversation.clear();
        if (persistBeforeReset) {
            persistCurrentSessionIfNonEmpty();
        }
        composerDockHelper.hideAllPopovers();

        String appUserId = authSession.getCurrentAppUserId();
        String cleanProjectId = initialProjectId.trim();
        if (!cleanProjectId.isEmpty() && sessionStore.findProject(appUserId, cleanProjectId) == null) {
            cleanProjectId = "";
        }

        sessionId = "";
        currentSessionTitle = "";
        currentSessionCreatedAt = "";
        currentSessionPinned = false;
        currentProjectId = cleanProjectId;
        messages.clear();
        activeProposals.clear();
        latestSavedProposal = null;
        compressedSummary = "";
        foldedTurnCount = 0;
        compressionCount = 0;
        userPausedAutoScroll = false;
        clearStreamingViewRefs();
        stopAudioGuide();
        renderedAssistantBubbles.clear();
        spotCarouselBinder.hideActiveFollowUpStrip();
        activeStreamedContent = "";
        layoutFeed.removeAllViews();

        if (cardWelcome != null) {
            cardWelcome.setVisibility(View.VISIBLE);
            spotCarouselBinder.refreshWelcomeSuggestions(currentContext, liveTelemetry, false);
            spotCarouselBinder.animateWelcomeEntry();
        }
        if (btnScrollBottom != null) {
            btnScrollBottom.setVisibility(View.GONE);
        }
        notifyPendingCount();
        refreshContextMeter();
        refreshPilgrimV01Strip();
        if (scrollMessages != null) {
            scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_UP));
        }
    }

    public void restoreSavedSession(@NonNull AgentSessionStore.SavedSession saved) {
        if (destroyed) return;
        if (isRequestRunning || isCompacting) {
            Toast.makeText(activity, "请等待当前回复完成后再切换对话", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!sessionId.equals(saved.sessionId)) {
            persistCurrentSessionIfNonEmpty();
        }
        composerDockHelper.hideAllPopovers();

        String appUserId = authSession.getCurrentAppUserId();
        AgentSessionStore.SavedSession target = sessionStore.getSession(appUserId, saved.sessionId);
        ++planActionId;
        planConversation.clear();
        if (target == null) {
            target = saved;
        }

        sessionId = target.sessionId;
        currentSessionTitle = target.title;
        currentProjectId = (!target.projectId.isEmpty() && sessionStore.findProject(appUserId, target.projectId) != null)
                ? target.projectId
                : "";
        currentSessionCreatedAt = target.createdAtIso;
        currentSessionPinned = target.pinned;
        compressedSummary = target.compressedSummary;
        foldedTurnCount = target.foldedTurnCount;
        compressionCount = target.compressionCount;
        currentContext = stripInitialPromptFromSnapshot(target.contextSnapshot, target.contextSnapshot.spotConfirmed);
        carriedContextPhotoUri = "";
        spotConfirmed = currentContext.spotConfirmed;
        anchorLocationKey = !currentContext.locationName.isEmpty()
                ? currentContext.locationName
                : currentContext.address;

        messages.clear();
        messages.addAll(target.messages);
        activeProposals.clear();
        latestSavedProposal = null;
        userPausedAutoScroll = false;
        clearStreamingViewRefs();
        stopAudioGuide();
        renderedAssistantBubbles.clear();
        spotCarouselBinder.hideActiveFollowUpStrip();
        activeStreamedContent = "";
        layoutFeed.removeAllViews();

        if (!messages.isEmpty()) {
            String shortDate = formatShortSessionDate(target.updatedAtIso);
            String markerLabel = shortDate.isEmpty() ? "已恢复历史对话" : ("已恢复历史对话 · " + shortDate);
            composerDockHelper.appendMarkerDivider(layoutFeed, markerLabel, null, false);
        }
        if (!compressedSummary.isEmpty() && foldedTurnCount > 0) {
            appendRestoredCompactedSummaryBanner(compressedSummary, foldedTurnCount);
        }

        for (TourAgentModels.AgentChatMessage msg : messages) {
            if (msg == null) continue;
            if (msg.fromUser) {
                appendUserBubble(msg.text);
            } else {
                if (!msg.text.trim().isEmpty()) {
                    boolean offlineMode = "local_fallback".equals(msg.mode)
                            || "local_structured".equals(msg.mode)
                            || "local_assist".equals(msg.mode);
                    String badgeLabel = "pilgrim_v01".equals(msg.mode)
                            ? "现场导览"
                            : (offlineMode ? "离线兜底" : "已保存回复");
                    appendRestoredAssistantBubble(msg.localBadge.isEmpty() ? badgeLabel : msg.localBadge, msg.text);
                }
                for (TourAgentModels.AgentCard card : msg.cards) {
                    if (card != null) {
                        appendStructuredCard(card, true);
                    }
                }
            }
        }
        if (currentContext.sceneEvidence != null && !messages.isEmpty()) {
            appendSceneEvidenceToFeed(currentContext.sceneEvidence);
        }

        if (cardWelcome != null) {
            cardWelcome.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
        }
        refreshContextPill();
        refreshContextMeter();
        refreshPilgrimV01Strip();
        notifyPendingCount();
        scrollToBottom();
    }

    private void persistCurrentSessionIfNonEmpty() {
        if (destroyed || messages.isEmpty()) {
            return;
        }
        if (sessionId.trim().isEmpty()) {
            sessionId = "pa_chat_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        if (currentSessionTitle.trim().isEmpty()) {
            currentSessionTitle = AgentSessionStore.deriveAutoTitle(currentContext, messages);
        }
        String nowIso = formatNowIsoUtc();
        if (currentSessionCreatedAt.trim().isEmpty()) {
            currentSessionCreatedAt = nowIso;
        }
        String appUserId = authSession.getCurrentAppUserId();
        if (!currentProjectId.isEmpty() && sessionStore.findProject(appUserId, currentProjectId) == null) {
            currentProjectId = "";
        }
        TourAgentModels.AgentContextSnapshot cleanSnapshot = stripInitialPromptFromSnapshot(currentContext, spotConfirmed);
        AgentSessionStore.SavedSession saved = new AgentSessionStore.SavedSession(
                sessionId,
                currentSessionTitle,
                currentProjectId,
                "",
                currentSessionPinned,
                currentSessionCreatedAt,
                nowIso,
                compressedSummary,
                foldedTurnCount,
                compressionCount,
                cleanSnapshot,
                new ArrayList<>(messages)
        );
        AgentSessionStore.SavedSession stored = sessionStore.saveOrUpdateSession(appUserId, saved);
        currentSessionTitle = stored.title;
        currentSessionCreatedAt = stored.createdAtIso;
        refreshPilgrimV01Strip();
    }

    private void appendRestoredAssistantBubble(@NonNull String stateLabel, @NonNull String bodyText) {
        AssistantBubbleViews views = createAssistantBubbleShell(stateLabel);
        setAssistantBodyMarkdown(views, bodyText);
        if (!bodyText.trim().isEmpty()) {
            views.footerActions.setVisibility(View.VISIBLE);
        }
    }

    private void appendRestoredCompactedSummaryBanner(@NonNull String summaryText, int foldedTurns) {
        composerDockHelper.appendMarkerDivider(layoutFeed, "✦ 已折叠 " + foldedTurns + " 轮较早巡礼记忆", summaryText, true);
    }

    @NonNull
    private static String formatShortSessionDate(@Nullable String isoUtc) {
        if (isoUtc == null || isoUtc.trim().isEmpty()) {
            return "";
        }
        String raw = isoUtc.trim();
        if (raw.length() >= 10) {
            // yyyy-MM-dd... -> MM-dd
            char sep1 = raw.charAt(4);
            char sep2 = raw.charAt(7);
            if (sep1 == '-' && sep2 == '-') {
                return raw.substring(5, 10);
            }
        }
        return "";
    }

    @NonNull
    private static TourAgentModels.AgentContextSnapshot stripInitialPromptFromSnapshot(
            @Nullable TourAgentModels.AgentContextSnapshot src,
            boolean effectiveSpotConfirmed
    ) {
        if (src == null) {
            return TourAgentModels.AgentContextSnapshot.empty();
        }
        return new TourAgentModels.AgentContextSnapshot(
                src.sourceScreen,
                src.animeName,
                src.subjectId,
                src.locationName,
                src.address,
                src.latitude,
                src.longitude,
                src.travelPlanId,
                src.travelPlanTitle,
                src.existingStops,
                src.diaryEntries,
                "",
                "",
                src.visionModelLabel,
                src.visionFallbackUsed,
                src.visionFallbackReason,
                effectiveSpotConfirmed,
                src.workCandidates,
                src.imageFingerprint,
                effectiveSpotConfirmed ? src.pointId : "",
                src.verifiedWorkCandidates,
                src.sceneEvidence
        );
    }

    @NonNull
    private static String formatNowIsoUtc() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private int dp(int value) {
        return AgentComposerDockHelper.dp(activity, value);
    }
}
