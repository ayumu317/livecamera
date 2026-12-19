package com.example.livecamera;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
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

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.imageview.ShapeableImageView;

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
                @NonNull LinearLayout footerActions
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
        }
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
    private final View rootView;
    private final HostCallbacks hostCallbacks;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TourAgentApiClient apiClient;
    private final TourAuthSession authSession;
    private final AgentModelSettings modelSettings;
    private final PilgrimAssistantStore pilgrimStore;
    private final AgentSessionStore sessionStore;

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
    private volatile String sessionId = "";
    private String currentSessionTitle = "";
    private String currentProjectId = "";
    private String currentSessionCreatedAt = "";
    private boolean currentSessionPinned = false;
    private volatile boolean isRequestRunning = false;
    private volatile boolean destroyed = false;

    private final View layoutContextBar;
    @Nullable private final ImageView ivContextIcon;
    @Nullable private final ShapeableImageView ivContextThumb;
    private final TextView tvContextText;
    private final View btnClearContext;
    @NonNull private String carriedContextPhotoUri = "";
    @Nullable private final TextView tvPilgrimVisionFallbackBadge;
    @Nullable private Runnable onSidebarStateChanged;
    @Nullable private final TextView tvBridgeChip;
    @Nullable private final View layoutContextStats;
    @Nullable private final ContextRingView viewContextRing;
    @Nullable private final TextView tvContextMeterText;
    @Nullable private final TextView btnCompactContext;
    @Nullable private final View cardContextPopover;
    @Nullable private final TextView tvContextPopoverPercent;
    @Nullable private final TextView tvContextPopoverDetail;
    @Nullable private final View btnContextPopoverCompact;
    @Nullable private final View btnContextPopoverLimit;
    private final NestedScrollView scrollMessages;
    @Nullable private final MaterialButton btnScrollBottom;
    private final View cardWelcome;
    @Nullable private final LinearLayout layoutDynamicSuggestions;
    private final LinearLayout layoutFeed;
    private final View layoutThinkingPill;
    private final ImageView ivThinkingSparkle;
    private final TextView tvThinkingStage;
    private final EditText etInput;
    private final MaterialButton btnSend;

    @Nullable private final View cardReasoningPopover;
    @Nullable private final ImageView btnEffortPopoverFast;
    @Nullable private final TextView tvUltraFastBadge;
    @Nullable private final TextView tvEffortPopoverLevel;
    @Nullable private final TextView btnEffortPopoverModel;
    @Nullable private final View btnEffortPopoverReset;
    @Nullable private final ReasoningEffortSliderView sliderReasoningEffort;
    @Nullable private final TextView tvEffortPopoverDesc;
    @Nullable private final MaterialButton btnModelEffort;
    @Nullable private final MaterialButton btnModelSettings;

    @Nullable private ObjectAnimator sparkleAnimator;
    @Nullable private AssistantBubbleViews activeStreamingBubble;
    private final List<AgentTraceSummaryHelper.TraceStep> activeTraceSteps = new ArrayList<>();
    private final StringBuilder activeTraceReasoning = new StringBuilder();
    private boolean activeTraceThinkingLive = false;
    private boolean activeTraceAutoCollapsed = false;
    @Nullable private ObjectAnimator tracePulseAnimator;
    @Nullable private View activeFollowUpStrip;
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
        this.rootView = workspaceRoot;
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

        this.layoutContextBar = workspaceRoot.findViewById(R.id.layoutAgentContextBar);
        this.ivContextIcon = workspaceRoot.findViewById(R.id.ivAgentContextIcon);
        this.ivContextThumb = workspaceRoot.findViewById(R.id.ivAgentContextThumb);
        this.tvContextText = workspaceRoot.findViewById(R.id.tvAgentContextText);
        this.btnClearContext = workspaceRoot.findViewById(R.id.btnAgentClearContext);
        if (this.ivContextThumb != null) {
            this.ivContextThumb.setShapeAppearanceModel(
                    this.ivContextThumb.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(dp(8))
                            .build()
            );
        }
        this.carriedContextPhotoUri = readCarriedPhotoUriFromIntent(activity.getIntent());
        this.tvPilgrimVisionFallbackBadge = workspaceRoot.findViewById(R.id.tvPilgrimVisionFallbackBadge);
        this.tvBridgeChip = workspaceRoot.findViewById(R.id.tvAgentBridgeChip);
        this.layoutContextStats = workspaceRoot.findViewById(R.id.layoutAgentContextStats);
        this.viewContextRing = workspaceRoot.findViewById(R.id.viewAgentContextRing);
        this.tvContextMeterText = workspaceRoot.findViewById(R.id.tvAgentContextMeterText);
        this.btnCompactContext = workspaceRoot.findViewById(R.id.btnAgentCompact);
        this.cardContextPopover = workspaceRoot.findViewById(R.id.cardAgentContextPopover);
        this.tvContextPopoverPercent = workspaceRoot.findViewById(R.id.tvContextPopoverPercent);
        this.tvContextPopoverDetail = workspaceRoot.findViewById(R.id.tvContextPopoverDetail);
        this.btnContextPopoverCompact = workspaceRoot.findViewById(R.id.btnContextPopoverCompact);
        this.btnContextPopoverLimit = workspaceRoot.findViewById(R.id.btnContextPopoverLimit);
        this.scrollMessages = workspaceRoot.findViewById(R.id.scrollAgentMessages);
        this.btnScrollBottom = workspaceRoot.findViewById(R.id.btnAgentScrollBottom);
        this.cardWelcome = workspaceRoot.findViewById(R.id.cardAgentWelcome);
        this.layoutDynamicSuggestions = workspaceRoot.findViewById(R.id.layoutAgentDynamicSuggestions);
        this.layoutFeed = workspaceRoot.findViewById(R.id.layoutAgentFeed);
        this.layoutThinkingPill = workspaceRoot.findViewById(R.id.layoutAgentThinkingPill);
        this.ivThinkingSparkle = workspaceRoot.findViewById(R.id.ivAgentThinkingSparkle);
        this.tvThinkingStage = workspaceRoot.findViewById(R.id.tvAgentThinkingStage);
        this.etInput = workspaceRoot.findViewById(R.id.etAgentInput);
        this.btnSend = workspaceRoot.findViewById(R.id.btnAgentSend);

        this.cardReasoningPopover = workspaceRoot.findViewById(R.id.cardAgentReasoningPopover);
        this.btnEffortPopoverFast = workspaceRoot.findViewById(R.id.btnEffortPopoverFast);
        this.tvUltraFastBadge = workspaceRoot.findViewById(R.id.tvUltraFastBadge);
        this.tvEffortPopoverLevel = workspaceRoot.findViewById(R.id.tvEffortPopoverLevel);
        this.btnEffortPopoverModel = workspaceRoot.findViewById(R.id.btnEffortPopoverModel);
        this.btnEffortPopoverReset = workspaceRoot.findViewById(R.id.btnEffortPopoverReset);
        this.sliderReasoningEffort = workspaceRoot.findViewById(R.id.sliderReasoningEffort);
        this.tvEffortPopoverDesc = workspaceRoot.findViewById(R.id.tvEffortPopoverDesc);
        this.btnModelEffort = workspaceRoot.findViewById(R.id.btnAgentModelEffort);
        this.btnModelSettings = workspaceRoot.findViewById(R.id.btnAgentModelSettings);

        bindInteractions();
        refreshContextPill();
        refreshModelControls();
        refreshWelcomeSuggestions(false);
        refreshLiveAppChannel(false);
        refreshContextMeter();
        updateSendButtonState(false);
        animateWelcomeEntry();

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
        stopTraceHeaderPulse();
        stopThinkingIndicator();
        if (ivContextThumb != null && !activity.isDestroyed()) {
            try {
                Glide.with(activity).clear(ivContextThumb);
            } catch (Exception ignored) {
            }
        }
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void bindInteractions() {
        if (btnClearContext != null) {
            btnClearContext.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                currentContext = TourAgentModels.AgentContextSnapshot.empty();
                carriedContextPhotoUri = "";
                spotConfirmed = false;
                anchorLocationKey = "";
                refreshContextPill();
                refreshPilgrimV01Strip();
                refreshWelcomeSuggestions(true);
                refreshContextMeter();
                persistCurrentSessionIfNonEmpty();
            });
        }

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

        View chipNearby = rootView.findViewById(R.id.chipQuickNearby);
        View chipPlan = rootView.findViewById(R.id.chipQuickPlan);
        View chipDiary = rootView.findViewById(R.id.chipQuickDiary);
        View chipPhoto = rootView.findViewById(R.id.chipQuickPhotoTips);

        if (chipNearby != null) {
            UiMotionHelper.attachSpringPress(chipNearby);
            chipNearby.setOnClickListener(v -> submitPrompt("帮我查一下附近步行可达的同作品取景机位", "nearby_spots"));
        }
        if (chipPlan != null) {
            UiMotionHelper.attachSpringPress(chipPlan);
            chipPlan.setOnClickListener(v -> submitPrompt("帮我按顺路顺序整理一份半日巡礼路线草案", "plan_route"));
        }
        if (chipDiary != null) {
            UiMotionHelper.attachSpringPress(chipDiary);
            chipDiary.setOnClickListener(v -> submitPrompt("帮我总结目前的巡礼手帐足迹并给出补拍建议", "summarize_diary"));
        }
        if (chipPhoto != null) {
            UiMotionHelper.attachSpringPress(chipPhoto);
            chipPhoto.setOnClickListener(v -> submitPrompt("这个机位什么时间段光线最好、怎么构图更还原？", "ask_scene"));
        }

        UiMotionHelper.attachSpringPress(btnSend);
        btnSend.setOnClickListener(v -> {
            if (isRequestRunning) {
                cancelActiveRequestGracefully();
                return;
            }
            String text = etInput.getText() == null ? "" : etInput.getText().toString().trim();
            if (text.isEmpty()) return;
            etInput.setText("");
            submitPrompt(text, "");
        });

        etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND && !isRequestRunning) {
                btnSend.performClick();
                return true;
            }
            return false;
        });

        if (btnModelEffort != null) {
            UiMotionHelper.attachSpringPress(btnModelEffort);
            btnModelEffort.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                toggleReasoningPopover();
            });
        }
        if (btnModelSettings != null) {
            UiMotionHelper.attachSpringPress(btnModelSettings);
            btnModelSettings.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideReasoningPopover();
                AgentModelPickerSheet.show(activity, modelSettings, this::refreshModelControls);
            });
        }
        if (btnEffortPopoverModel != null) {
            btnEffortPopoverModel.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideReasoningPopover();
                AgentModelPickerSheet.showQuickModelSwitcher(activity, modelSettings, this::refreshModelControls);
            });
        }
        if (btnEffortPopoverFast != null) {
            UiMotionHelper.attachSpringPress(btnEffortPopoverFast);
            btnEffortPopoverFast.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                boolean next = !modelSettings.isUltraFastEnabled();
                modelSettings.setUltraFastEnabled(next);
                refreshModelControls();
                Toast.makeText(activity, next ? "⚡ UltraFast · 1.5 倍速度已开启" : "已关闭 UltraFast 加速", Toast.LENGTH_SHORT).show();
            });
        }
        if (btnEffortPopoverReset != null) {
            btnEffortPopoverReset.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                modelSettings.resetReasoningEffort();
                refreshModelControls();
            });
        }
        if (sliderReasoningEffort != null) {
            sliderReasoningEffort.setStepCount(AgentModelSettings.EFFORT_VALUES.length);
            sliderReasoningEffort.setOnStepChangedListener((stepIndex, fromUser) -> {
                modelSettings.setReasoningEffortByIndex(stepIndex);
                refreshModelControls();
            });
        }
        if (tvBridgeChip != null) {
            UiMotionHelper.attachSpringPress(tvBridgeChip);
            tvBridgeChip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                hideReasoningPopover();
                showPaConnectivitySheet();
            });
        }
        if (layoutContextStats != null) {
            UiMotionHelper.attachSpringPress(layoutContextStats);
            layoutContextStats.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                toggleContextPopover();
            });
        }
        if (btnCompactContext != null) {
            UiMotionHelper.attachSpringPress(btnCompactContext);
            btnCompactContext.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                triggerContextCompaction(true, null);
            });
        }
        if (btnContextPopoverCompact != null) {
            btnContextPopoverCompact.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                triggerContextCompaction(true, null);
            });
        }
        if (btnContextPopoverLimit != null) {
            btnContextPopoverLimit.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                activity.startActivity(new Intent(activity, AgentSettingsActivity.class));
            });
        }
        etInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshContextMeter();
            }
        });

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

    private void animateWelcomeEntry() {
        if (cardWelcome == null || cardWelcome.getVisibility() != View.VISIBLE) {
            return;
        }
        UiMotionHelper.springPopIn(cardWelcome, 0L);
        UiMotionHelper.staggerSpringPopIn(
                55L,
                rootView.findViewById(R.id.chipQuickNearby),
                rootView.findViewById(R.id.chipQuickPlan),
                rootView.findViewById(R.id.chipQuickDiary),
                rootView.findViewById(R.id.chipQuickPhotoTips)
        );
    }

    private void refreshWelcomeSuggestions(boolean animate) {
        if (destroyed || layoutDynamicSuggestions == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        List<String[]> items = new ArrayList<>();

        if (currentContext != null && !currentContext.animeName.isEmpty()) {
            String work = currentContext.animeName.trim();
            String shortWork = work.length() > 14 ? work.substring(0, 13) + "…" : work;
            String label = !currentContext.locationName.isEmpty()
                    ? "继续探索《" + shortWork + "》周边顺路机位"
                    : "整理《" + shortWork + "》精选半日巡礼路线";
            String prompt = !currentContext.locationName.isEmpty()
                    ? "基于当前《" + work + "》· " + currentContext.locationName + "，帮我查周边步行可达的同作品机位并给顺路建议"
                    : "帮我整理《" + work + "》的核心巡礼机位与顺路半日路线";
            items.add(new String[]{"✦ 当前上下文", label, prompt, "nearby_spots"});
        }

        if (liveTelemetry != null && items.size() < 2 && !liveTelemetry.travelPlans.isEmpty()) {
            AppAgentBridge.TravelPlanSummary plan = liveTelemetry.travelPlans.get(0);
            if (plan != null && !plan.name.isEmpty()) {
                String shortPlan = plan.name.length() > 14 ? plan.name.substring(0, 13) + "…" : plan.name;
                String sub = plan.stops.isEmpty()
                        ? "为「" + shortPlan + "」推荐首批顺路圣地"
                        : "优化待出行「" + shortPlan + "」的 " + plan.stops.size() + " 站顺序";
                String prompt = plan.stops.isEmpty()
                        ? "帮我为待出行计划「" + plan.name + "」推荐几个顺路的巡礼机位草案"
                        : "帮我检查待出行计划「" + plan.name + "」的站点顺序，给出更顺路的调整建议";
                items.add(new String[]{"待出行计划", sub, prompt, "plan_route"});
            }
        }

        if (liveTelemetry != null && items.size() < 2 && !liveTelemetry.recentDiaries.isEmpty()) {
            TourAgentModels.AgentDiaryDigest diary = liveTelemetry.recentDiaries.get(0);
            if (diary != null && !diary.work.isEmpty()) {
                String shortWork = diary.work.length() > 12 ? diary.work.substring(0, 11) + "…" : diary.work;
                String label = "回顾《" + shortWork + "》手帐并推荐未打卡机位";
                String prompt = "结合我最近打卡的《" + diary.work + "》手帐记录，总结足迹并推荐周边还没去过的同作机位";
                items.add(new String[]{"近期手帐", label, prompt, "summarize_diary"});
            }
        }

        if (authSession.isLoggedIn()) {
            items.add(new String[]{"我的行程", "查询、新建或管理待出行计划", "管理我的待出行计划", ""});
        }
        layoutDynamicSuggestions.removeAllViews();
        if (items.isEmpty()) {
            layoutDynamicSuggestions.setVisibility(View.GONE);
            return;
        }
        layoutDynamicSuggestions.setVisibility(View.VISIBLE);

        List<View> addedRows = new ArrayList<>();
        int glassFill = palette.isDark
                ? Color.argb(190, Color.red(palette.surfaceElevated), Color.green(palette.surfaceElevated), Color.blue(palette.surfaceElevated))
                : Color.argb(220, 255, 255, 255);
        int glassStroke = Color.argb(palette.isDark ? 160 : 120, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary));

        for (int i = 0; i < items.size(); i++) {
            final String tag = items.get(i)[0];
            final String title = items.get(i)[1];
            final String prompt = items.get(i)[2];
            final String intent = items.get(i)[3];

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(dp(15));
            rowBg.setColor(glassFill);
            rowBg.setStroke(Math.max(1, dp(1)), glassStroke);
            row.setBackground(rowBg);

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rLp.topMargin = dp(8);
            row.setLayoutParams(rLp);

            TextView tvTag = new TextView(activity);
            tvTag.setText(tag);
            tvTag.setTextSize(10.5f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setTextColor(palette.primary);
            tvTag.setIncludeFontPadding(false);
            tvTag.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable tagBg = new GradientDrawable();
            tagBg.setCornerRadius(dp(99));
            tagBg.setColor(palette.softPrimaryBg);
            tvTag.setBackground(tagBg);
            row.addView(tvTag);

            TextView tvLabel = new TextView(activity);
            tvLabel.setText(title);
            tvLabel.setTextSize(12.5f);
            tvLabel.setTypeface(null, Typeface.BOLD);
            tvLabel.setTextColor(palette.textPrimary);
            tvLabel.setSingleLine(true);
            tvLabel.setEllipsize(TextUtils.TruncateAt.END);
            tvLabel.setIncludeFontPadding(false);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tLp.setMarginStart(dp(8));
            tLp.setMarginEnd(dp(6));
            row.addView(tvLabel, tLp);

            TextView tvArrow = new TextView(activity);
            tvArrow.setText("↗");
            tvArrow.setTextSize(13f);
            tvArrow.setTextColor(palette.primary);
            tvArrow.setIncludeFontPadding(false);
            row.addView(tvArrow);

            UiMotionHelper.attachSpringPress(row);
            row.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                submitPrompt(prompt, intent);
            });

            layoutDynamicSuggestions.addView(row);
            addedRows.add(row);
        }
        if (animate && cardWelcome != null && cardWelcome.getVisibility() == View.VISIBLE) {
            UiMotionHelper.staggerSpringPopInList(50L, addedRows);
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

    private void toggleReasoningPopover() {
        if (cardReasoningPopover == null) return;
        if (cardReasoningPopover.getVisibility() == View.VISIBLE) {
            hideReasoningPopover();
        } else {
            hideContextPopover();
            refreshModelControls();
            UiMotionHelper.animatePopoverShow(cardReasoningPopover);
        }
    }

    private void hideReasoningPopover() {
        if (cardReasoningPopover != null && cardReasoningPopover.getVisibility() == View.VISIBLE) {
            cardReasoningPopover.animate().cancel();
            cardReasoningPopover.setVisibility(View.GONE);
        }
    }

    private void toggleContextPopover() {
        if (cardContextPopover == null) return;
        if (cardContextPopover.getVisibility() == View.VISIBLE) {
            hideContextPopover();
        } else {
            hideReasoningPopover();
            refreshContextMeter();
            UiMotionHelper.animatePopoverShow(cardContextPopover);
        }
    }

    private void hideContextPopover() {
        if (cardContextPopover != null && cardContextPopover.getVisibility() == View.VISIBLE) {
            cardContextPopover.animate().cancel();
            cardContextPopover.setVisibility(View.GONE);
        }
    }

    public void refreshModelControls() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        AgentModelSettings.ResolvedEndpoint directEp = modelSettings.resolveEffectiveDirectEndpoint();
        int stepIdx = modelSettings.getReasoningEffortIndex();
        boolean fast = modelSettings.isUltraFastEnabled();
        String effortLabel = AgentModelSettings.effortLabelForIndex(stepIdx);
        String effortDesc = AgentModelSettings.EFFORT_DESCRIPTIONS[stepIdx];
        int tierAccent = AgentModelSettings.effortAccentColorForIndex(stepIdx, palette.isDark);

        if (btnModelEffort != null) {
            if (directEp == null) {
                btnModelEffort.setText((fast ? "⚡ " : "") + "巡礼服务端 · " + effortLabel);
            } else {
                String shortModel = directEp.displayLabel;
                if (shortModel.length() > 14) shortModel = shortModel.substring(0, 13) + "…";
                btnModelEffort.setText((fast ? "⚡ " : "") + shortModel + " · " + effortLabel);
            }
            btnModelEffort.setTextColor(stepIdx >= 4 || fast ? tierAccent : palette.textPrimary);
            btnModelEffort.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            btnModelEffort.setStrokeColor(ColorStateList.valueOf(stepIdx >= 4 || fast ? tierAccent : palette.stroke));
        }
        if (btnEffortPopoverFast != null) {
            int boltColor = fast
                    ? (palette.isDark ? Color.parseColor("#C084FC") : Color.parseColor("#9333EA"))
                    : palette.textSecondary;
            btnEffortPopoverFast.setImageTintList(ColorStateList.valueOf(boltColor));
            if (fast) {
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(Color.argb(palette.isDark ? 52 : 36, 147, 51, 234));
                btnEffortPopoverFast.setBackground(bg);
            } else {
                btnEffortPopoverFast.setBackground(null);
            }
        }
        if (tvUltraFastBadge != null) {
            tvUltraFastBadge.setVisibility(fast ? View.VISIBLE : View.GONE);
        }
        if (tvEffortPopoverLevel != null) {
            tvEffortPopoverLevel.setText(effortLabel);
            tvEffortPopoverLevel.setTextColor(tierAccent);
        }
        if (btnEffortPopoverModel != null) {
            btnEffortPopoverModel.setText(directEp == null
                    ? "巡礼服务端（默认） ›"
                    : (directEp.displayLabel + " ›"));
            btnEffortPopoverModel.setTextColor(palette.textSecondary);
        }
        if (tvEffortPopoverDesc != null) {
            tvEffortPopoverDesc.setText(effortDesc);
            tvEffortPopoverDesc.setTextColor(palette.textSecondary);
        }
        if (sliderReasoningEffort != null) {
            sliderReasoningEffort.applyTheme(palette);
            sliderReasoningEffort.setUltraFast(fast);
            if (sliderReasoningEffort.getCurrentStep() != stepIdx) {
                sliderReasoningEffort.setCurrentStep(stepIdx, false);
            }
        }
        applyWelcomeDeskTheme(palette);
        refreshPilgrimV01Strip();
        refreshBridgeChip();
        refreshContextMeter();
    }

    private void applyWelcomeDeskTheme(@NonNull AppThemeStyler.Palette palette) {
        if (cardWelcome == null) {
            return;
        }
        TextView tvTitle = cardWelcome.findViewById(R.id.tvAgentWelcomeTitle);
        if (tvTitle != null) {
            tvTitle.setTextColor(palette.textPrimary);
        }
        TextView tvSub = cardWelcome.findViewById(R.id.tvAgentWelcomeSub);
        if (tvSub != null) {
            tvSub.setTextColor(palette.textSecondary);
        }
        int[] quickCardIds = {
                R.id.chipQuickNearby,
                R.id.chipQuickPlan,
                R.id.chipQuickDiary,
                R.id.chipQuickPhotoTips
        };
        for (int id : quickCardIds) {
            View card = cardWelcome.findViewById(id);
            if (!(card instanceof ViewGroup)) {
                continue;
            }
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(16));
            bg.setColor(palette.isDark ? palette.surface : palette.surfaceElevated);
            bg.setStroke(Math.max(1, dp(1)), palette.stroke);
            card.setBackground(bg);

            ViewGroup group = (ViewGroup) card;
            if (group.getChildCount() > 0 && group.getChildAt(0) instanceof TextView) {
                ((TextView) group.getChildAt(0)).setTextColor(palette.primary);
            }
            if (group.getChildCount() > 1 && group.getChildAt(1) instanceof TextView) {
                ((TextView) group.getChildAt(1)).setTextColor(palette.textSecondary);
            }
        }
    }

    public void refreshLiveAppChannel() {
        refreshLiveAppChannel(false);
    }

    private void refreshLiveAppChannel(boolean showToast) {
        if (destroyed) return;
        refreshBridgeChip();
        AppAgentBridge.collectLiveTelemetryAsync(activity, true, telemetry -> mainHandler.post(() -> {
            if (destroyed) return;
            liveTelemetry = telemetry;
            refreshBridgeChip();
            refreshContextMeter();
            refreshWelcomeSuggestions(true);
            if (showToast) {
                Toast.makeText(activity, modelSettings.isAppTakeoverEnabled() ? "PA 联通状态正常" : "PA 通道已暂停", Toast.LENGTH_SHORT).show();
            }
        }));
    }

    private void refreshBridgeChip() {
        if (tvBridgeChip == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        boolean enabled = modelSettings.isAppTakeoverEnabled();
        if (!enabled) {
            tvBridgeChip.setText("○ PA 已暂停");
            styleDraftBadgePill(tvBridgeChip, palette);
            return;
        }
        tvBridgeChip.setText("● PA 已联通");
        styleSuccessBadgePill(tvBridgeChip, palette);
    }

    private int successTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58");
    }

    private int successStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#245B49") : Color.parseColor("#18B797");
    }

    private void styleSuccessBadgePill(@NonNull TextView view, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(palette.isDark ? Color.parseColor("#132B24") : Color.parseColor("#E3F9F3"));
        bg.setStroke(Math.max(1, dp(1)), palette.isDark ? Color.parseColor("#245B49") : Color.parseColor("#9BE5D4"));
        view.setBackground(bg);
        view.setTextColor(successTextColor(palette));
    }

    private void styleDraftBadgePill(@NonNull TextView view, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(1)), palette.stroke);
        view.setBackground(bg);
        view.setTextColor(palette.textSecondary);
    }

    @NonNull
    public AgentContextCompactor.ContextUsageSnapshot measureCurrentContextUsage() {
        String sysPrompt = TourAgentApiClient.buildDirectSystemPrompt(
                currentContext,
                liveTelemetry,
                "",
                modelSettings.isAppTakeoverEnabled()
        );
        String draft = etInput.getText() == null ? "" : etInput.getText().toString();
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
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        AgentContextCompactor.ContextUsageSnapshot usage = measureCurrentContextUsage();
        int accentColor = usage.usagePercent >= 85
                ? (palette.isDark ? Color.parseColor("#F87171") : Color.parseColor("#DC2626"))
                : (usage.usagePercent >= 60
                        ? (palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                        : (palette.isDark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B")));
        int trackColor = palette.isDark ? Color.parseColor("#33FFFFFF") : Color.parseColor("#22000000");

        if (viewContextRing != null) {
            viewContextRing.setRingColors(trackColor, accentColor);
            float fraction = usage.contextWindowTokens > 0
                    ? (usage.totalUsedTokens / (float) usage.contextWindowTokens)
                    : 0f;
            viewContextRing.setProgressFraction(fraction, usage.totalUsedTokens > 0);
        }
        if (tvContextMeterText != null) {
            tvContextMeterText.setText(usage.usagePercent + "%");
            tvContextMeterText.setTextColor(usage.usagePercent >= 60 ? accentColor : palette.textSecondary);
        }
        if (tvContextPopoverPercent != null) {
            String compactNote = usage.compressionCount > 0 ? (" · 已压缩×" + usage.compressionCount) : "";
            tvContextPopoverPercent.setText(usage.usagePercent + "% 已用" + compactNote);
            tvContextPopoverPercent.setTextColor(usage.usagePercent >= 85
                    ? Color.parseColor("#FCA5A5")
                    : (usage.usagePercent >= 60 ? Color.parseColor("#FCD34D") : Color.parseColor("#D1D5DB")));
        }
        if (tvContextPopoverDetail != null) {
            tvContextPopoverDetail.setText("已用 "
                    + AgentContextCompactor.formatTokenCount(usage.totalUsedTokens)
                    + " 标记，共 "
                    + AgentContextCompactor.formatTokenCount(usage.contextWindowTokens));
        }
        if (btnCompactContext != null) {
            boolean showInlineCompact = usage.usagePercent >= 75 || isCompacting;
            boolean wasGone = btnCompactContext.getVisibility() != View.VISIBLE;
            btnCompactContext.setVisibility(showInlineCompact ? View.VISIBLE : View.GONE);
            btnCompactContext.setEnabled(!isCompacting && !isRequestRunning);
            btnCompactContext.setAlpha((isCompacting || isRequestRunning) ? 0.55f : 1.0f);
            btnCompactContext.setText(isCompacting ? "压缩中" : "压缩");
            btnCompactContext.setTextColor(usage.usagePercent >= 85
                    ? (palette.isDark ? Color.parseColor("#F87171") : Color.parseColor("#DC2626"))
                    : palette.primary);
            if (showInlineCompact && wasGone) {
                UiMotionHelper.springPopIn(btnCompactContext, 0L);
            }
        }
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
                        appendCompactionSummaryCard(outcome, manualTrigger);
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
        if (layoutContextBar == null || tvContextText == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (currentContext.hasVisibleContext()) {
            layoutContextBar.setVisibility(View.VISIBLE);
            tvContextText.setText("已携带：" + currentContext.buildContextLabel());
            tvContextText.setTextColor(readableAccent);
            if (ivContextIcon != null) {
                ivContextIcon.setImageTintList(ColorStateList.valueOf(readableAccent));
            }
            String thumbUri = AgentTraceSummaryHelper.resolveContextThumbnailUri(
                    currentContext,
                    carriedContextPhotoUri
            );
            bindContextThumbnail(thumbUri, palette);
        } else {
            layoutContextBar.setVisibility(View.GONE);
            bindContextThumbnail("", palette);
        }
        refreshPilgrimV01Strip();
    }

    private void bindContextThumbnail(
            @NonNull String thumbUri,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (ivContextThumb == null) {
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (thumbUri.isEmpty() || destroyed || activity.isFinishing() || activity.isDestroyed()) {
            ivContextThumb.setVisibility(View.GONE);
            if (!activity.isDestroyed()) {
                try {
                    Glide.with(activity).clear(ivContextThumb);
                } catch (Exception ignored) {
                }
            }
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
            return;
        }
        ivContextThumb.setBackgroundColor(palette.placeholderBg);
        ivContextThumb.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        ivContextThumb.setStrokeWidth(Math.max(1, dp(1)));
        ivContextThumb.setVisibility(View.VISIBLE);
        if (ivContextIcon != null) {
            ivContextIcon.setVisibility(View.GONE);
        }
        try {
            Glide.with(activity)
                    .load(thumbUri)
                    .transform(new CenterCrop(), new RoundedCorners(dp(8)))
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(
                                @Nullable GlideException e,
                                Object model,
                                Target<Drawable> target,
                                boolean isFirstResource
                        ) {
                            if (!destroyed && ivContextThumb != null) {
                                ivContextThumb.setVisibility(View.GONE);
                                if (ivContextIcon != null) {
                                    ivContextIcon.setVisibility(View.VISIBLE);
                                }
                            }
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(
                                Drawable resource,
                                Object model,
                                Target<Drawable> target,
                                DataSource dataSource,
                                boolean isFirstResource
                        ) {
                            return false;
                        }
                    })
                    .into(ivContextThumb);
        } catch (Exception ignored) {
            ivContextThumb.setVisibility(View.GONE);
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
        }
    }

    @NonNull
    private static String readCarriedPhotoUriFromIntent(@Nullable Intent intent) {
        if (intent == null) {
            return "";
        }
        String[] extraKeys = {
                "extra_agent_context_photo_uri",
                "extra_photo_uri",
                "photo_uri"
        };
        for (String key : extraKeys) {
            String candidate = AgentTraceSummaryHelper.normalizeThumbnailUri(intent.getStringExtra(key));
            if (!candidate.isEmpty()) {
                return candidate;
            }
        }
        String rawCtxJson = intent.getStringExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON);
        return AgentTraceSummaryHelper.extractThumbnailUriFromContextJson(rawCtxJson);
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
        hideActiveFollowUpStrip();
        hideReasoningPopover();
        hideContextPopover();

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
        boolean followRoute = planConversation.route.accepts(clean)
                && (originPlan > 0 || planConversation.hasContext() || clean.matches(".*(计划|行程).*"));
        TravelPlanCommand planCommand = followRoute || TravelFieldQuery.match(clean, planConversation.hasContext() || originPlan > 0) != null
                ? TravelPlanCommand.FIELD : TravelPlanCommand.parse(clean, planConversation.hasContext());
        if (((planCommand == TravelPlanCommand.LIST && TripReviewTool.requested(clean))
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
        planConversation.clear();

        isRequestRunning = true;
        userPausedAutoScroll = false;
        activeRequestPrompt = clean;
        activeRequestIntent = resolvedIntent;
        activeStreamedContent = "";
        updateSendButtonState();
        refreshContextMeter();
        AgentModelSettings.ResolvedEndpoint directEndpoint = modelSettings.resolveEffectiveDirectEndpoint();
        AgentModelSettings.ResolvedEndpoint fallbackDirectEndpoint = directEndpoint == null
                ? modelSettings.resolveFallbackDirectEndpoint()
                : null;
        String thinkingModelLabel = directEndpoint != null ? directEndpoint.displayLabel : "巡礼服务端";
        final String[] activeBadgeLabel = {
                thinkingModelLabel + " · " + modelSettings.getReasoningEffortLabel()
        };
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
                fallbackDirectEndpoint,
                new TourAgentApiClient.StreamCallback() {
                    private volatile TravelRouteCopy suggested;
                    private final String routeChat = sessionId;
                    @Override public boolean routeActive() {
                        return !destroyed && isRequestRunning && request == planActionId
                                && java.util.Objects.equals(routeChat, sessionId) && modelSettings.isAppTakeoverEnabled();
                    }
                    @Override public void onRouteOption(TravelRouteCopy route) { suggested = route; }

                    final StringBuilder streamed = new StringBuilder();
                    final StringBuilder streamedReasoning = new StringBuilder();
                    final List<TourAgentModels.AgentCard> receivedCards = new ArrayList<>();

                    @Override
                    public void onStage(@NonNull String stageLabel) {
                        mainHandler.post(() -> {
                            if (destroyed || !isRequestRunning) return;
                            if (directEndpoint == null
                                    && fallbackDirectEndpoint != null
                                    && stageLabel.contains("自动切换")) {
                                activeBadgeLabel[0] = fallbackDirectEndpoint.displayLabel + " · 自动直连";
                                if (activeStreamingBubble != null) {
                                    activeStreamingBubble.tvBadge.setText(activeBadgeLabel[0]);
                                }
                            }
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel[0]);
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
                            if (destroyed || !isRequestRunning) return;
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel[0]);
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
                            if (destroyed || !isRequestRunning) return;
                            activeStreamedContent = snapshot;
                            if (activeStreamingBubble == null) {
                                activeStreamingBubble = ensureActiveStreamingBubble(activeBadgeLabel[0]);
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
                            if (destroyed) return;
                            handleAppTakeoverAction(action);
                        });
                    }

                    @Override
                    public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        mainHandler.post(() -> {
                            if (destroyed || !isRequestRunning) return;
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
                            boolean isDirectFallbackMode = "direct_fallback".equals(result.mode);
                            String effectiveBadgeLabel;
                            if (isOfflineFallbackMode) {
                                effectiveBadgeLabel = "离线兜底";
                            } else if (isDirectFallbackMode && fallbackDirectEndpoint != null) {
                                effectiveBadgeLabel = fallbackDirectEndpoint.displayLabel + " · 自动直连";
                            } else {
                                effectiveBadgeLabel = activeBadgeLabel[0];
                            }
                            String finalReply = !result.reply.isEmpty() ? result.reply : streamed.toString().trim();
                            if (ready) {
                                planConversation.bind(sessionId, authCredential);
                                planConversation.showDetail(suggested.source);
                                planConversation.alternative = suggested;
                                finalReply += "\n\n已试算，未写入。回复「应用备选」可预览并确认另存。\n" + suggested.preview();
                            }
                            if (!finalReply.isEmpty()) {
                                if (activeStreamingBubble == null) {
                                    activeStreamingBubble = ensureActiveStreamingBubble(effectiveBadgeLabel);
                                } else if (isOfflineFallbackMode || isDirectFallbackMode) {
                                    activeStreamingBubble.tvBadge.setText(effectiveBadgeLabel);
                                }
                                setAssistantBodyMarkdown(activeStreamingBubble, finalReply);
                                activeStreamingBubble.footerActions.setVisibility(View.VISIBLE);
                                UiMotionHelper.springPopIn(activeStreamingBubble.footerActions, 25L);
                            } else if ((isOfflineFallbackMode || isDirectFallbackMode) && activeStreamingBubble != null) {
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
                                appendContextualFollowUpStrip(finalReply, cardsToShow);
                            }
                            messages.add(new TourAgentModels.AgentChatMessage(false, finalReply, cardsToShow, result.mode));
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
                            if (destroyed || !isRequestRunning) return;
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
                            String friendly = PilgrimAssistantStore.formatFriendlySitesError(
                                    error, "巡礼助手暂时无法响应，请检查网络后重试。");
                            appendRetryableErrorCard(friendly, clean, resolvedIntent, true);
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

    private void hideActiveFollowUpStrip() {
        if (activeFollowUpStrip != null) {
            activeFollowUpStrip.setVisibility(View.GONE);
            activeFollowUpStrip = null;
        }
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
            beginSmoothHeightTransition(bubble.traceBox);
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

    private void beginSmoothHeightTransition(@NonNull ViewGroup container) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
                && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        AutoTransition transition = new AutoTransition();
        transition.setDuration(220L);
        transition.setInterpolator(new DecelerateInterpolator());
        TransitionManager.beginDelayedTransition(container, transition);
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

    private void appendContextualFollowUpStrip(
            @NonNull String replyText,
            @NonNull List<TourAgentModels.AgentCard> cards
    ) {
        hideActiveFollowUpStrip();
        List<String> prompts = buildContextualFollowUps(replyText, cards);
        if (prompts.isEmpty()) return;

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(2);
        hLp.bottomMargin = dp(8);
        hsv.setLayoutParams(hLp);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        List<View> chipViews = new ArrayList<>();

        for (int i = 0; i < prompts.size(); i++) {
            final String prompt = prompts.get(i);
            TextView chip = new TextView(activity);
            chip.setText("✦ " + prompt);
            chip.setTextSize(12f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setTextColor(palette.primary);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(99));
            bg.setColor(palette.surface);
            bg.setStroke(dp(1), palette.stroke);
            chip.setBackground(bg);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) cLp.leftMargin = dp(8);
            chip.setLayoutParams(cLp);
            chip.setClickable(true);
            chip.setFocusable(true);
            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                submitPrompt(prompt, "");
            });
            row.addView(chip);
            chipViews.add(chip);
        }

        hsv.addView(row);
        layoutFeed.addView(hsv);
        activeFollowUpStrip = hsv;
        UiMotionHelper.staggerSpringPopInList(45L, chipViews);
    }

    @NonNull
    private List<String> buildContextualFollowUps(
            @NonNull String replyText,
            @NonNull List<TourAgentModels.AgentCard> cards
    ) {
        List<String> out = new ArrayList<>();
        boolean hasSpotOrRoute = false;
        boolean hasProposal = false;
        for (TourAgentModels.AgentCard c : cards) {
            if (c == null) continue;
            if ("spot_list".equals(c.type) || "route_draft".equals(c.type)) hasSpotOrRoute = true;
            if ("action_proposal".equals(c.type)) hasProposal = true;
        }
        if (hasProposal) {
            out.add("按黄金光线时段再优化顺序");
            out.add("补充沿途休息与咖啡补给点");
            out.add("整理拍摄器材与机位贴士");
        } else if (hasSpotOrRoute || replyText.contains("步行") || replyText.contains("路线") || replyText.contains("顺路")) {
            out.add("帮我加入待出行行程");
            out.add("按黄金光线重排先后顺序");
            out.add("看看每个机位的最佳构图角度");
        } else if (replyText.contains("手帐") || replyText.contains("打卡") || replyText.contains("足迹")) {
            out.add("列出周边还没打卡的同作机位");
            out.add("顺路排一份下次补拍半日行程");
        } else {
            out.add("查附近步行可达的同作品机位");
            out.add("按顺路顺序排个半日行程");
            out.add("这个场景什么光线拍最还原？");
        }
        return out;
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
        btnRetry.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (isRequestRunning || isCompacting) return;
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
        card.addView(inner);
        layoutFeed.addView(card);
        UiMotionHelper.springPopIn(card, 0L);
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
                footerRow
        );
        traceBox.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            bubbleViews.traceUserToggled = true;
            setTraceExpanded(bubbleViews, !bubbleViews.traceExpanded, true);
        });
        return bubbleViews;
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
            appendSpotListCard(card);
        } else if ("route_draft".equals(card.type) && !card.stops.isEmpty()) {
            if (!isRestoring) {
                autoSaveRouteDraftCard(card);
            }
            appendRouteDraftCard(card);
        } else if ("action_proposal".equals(card.type)
                && (!card.items.isEmpty() || !card.proposedOrder.isEmpty())) {
            activeProposals.add(card);
            appendActionProposalCard(card);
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
                styleStripChipAmber(tvPilgrimVisionFallbackBadge, palette);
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

    private void styleStripChipAmber(@NonNull TextView chip, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(palette.isDark ? Color.parseColor("#3D2D14") : Color.parseColor("#FFF7E6"));
        bg.setStroke(Math.max(1, dp(1)), palette.isDark ? Color.parseColor("#92400E") : Color.parseColor("#F4C97A"));
        chip.setBackground(bg);
        chip.setTextColor(palette.isDark ? Color.parseColor("#FCD34D") : Color.parseColor("#9A5400"));
    }

    public void openWorkCandidatesSheet() {
        if (destroyed) return;
        hideReasoningPopover();
        hideContextPopover();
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
        hideReasoningPopover();
        hideContextPopover();
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        String appUserId = authSession.getCurrentAppUserId();
        AgentModelSettings.ResolvedEndpoint fallbackDirect = modelSettings.resolveEffectiveDirectEndpoint();
        if (fallbackDirect == null) {
            fallbackDirect = modelSettings.resolveFallbackDirectEndpoint();
        }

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
        hideReasoningPopover();
        hideContextPopover();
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
        hideReasoningPopover();
        hideContextPopover();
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
        openExternalNavigation(target);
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

    private void appendSpotListCard(@NonNull TourAgentModels.AgentCard card) {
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
        inner.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(activity);
        title.setText(card.title.isEmpty() ? "周边推荐巡礼机位" : card.title);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(14.5f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        inner.addView(title);

        if (!card.subtitle.isEmpty()) {
            TextView sub = new TextView(activity);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(3);
            sub.setLayoutParams(subLp);
            sub.setText(card.subtitle);
            sub.setTextColor(palette.textSecondary);
            sub.setTextSize(12f);
            inner.addView(sub);
        }

        HorizontalScrollView hsv = new HorizontalScrollView(activity);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.topMargin = dp(12);
        hsv.setLayoutParams(hsvLp);
        hsv.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LayoutInflater inflater = LayoutInflater.from(activity);
        List<View> spotCardViews = new ArrayList<>();

        for (TourAgentModels.AgentStopItem spot : card.spots) {
            View itemView = inflater.inflate(R.layout.item_agent_spot_card, row, false);
            ImageView ivThumb = itemView.findViewById(R.id.ivAgentSpotThumb);
            View thumbWrap = itemView.findViewById(R.id.layoutSpotThumbWrap);
            TextView tvEp = itemView.findViewById(R.id.tvAgentSpotEpisode);
            TextView tvCheckinBadge = itemView.findViewById(R.id.tvAgentSpotCheckinBadge);
            TextView tvCheckinInline = itemView.findViewById(R.id.tvAgentSpotCheckinInline);
            TextView tvName = itemView.findViewById(R.id.tvAgentSpotName);
            TextView tvWork = itemView.findViewById(R.id.tvAgentSpotWork);
            TextView tvMeta = itemView.findViewById(R.id.tvAgentSpotMeta);
            MaterialButton btnNav = itemView.findViewById(R.id.btnAgentSpotNavigate);
            MaterialButton btnAddCand = itemView.findViewById(R.id.btnAgentSpotAddCandidate);

            tvName.setText(spot.name);
            tvName.setTextColor(palette.textPrimary);
            if (tvWork != null) {
                if (!spot.workName.isEmpty()) {
                    tvWork.setVisibility(View.VISIBLE);
                    tvWork.setText("《" + spot.workName + "》");
                    tvWork.setTextColor(palette.textSecondary);
                } else {
                    tvWork.setVisibility(View.GONE);
                }
            }
            String distLabel = spot.buildDistanceLabel();
            tvMeta.setText(!distLabel.isEmpty() ? distLabel : (spot.address.isEmpty() ? "同作实景机位" : spot.address));
            tvMeta.setTextColor(palette.primary);

            if (!spot.episode.isEmpty()) {
                tvEp.setVisibility(View.VISIBLE);
                tvEp.setText(spot.episode);
            } else {
                tvEp.setVisibility(View.GONE);
            }

            boolean hasThumb = !spot.imageUrl.isEmpty();
            if (hasThumb) {
                thumbWrap.setVisibility(View.VISIBLE);
                Glide.with(activity).load(spot.imageUrl).centerCrop().into(ivThumb);
            } else {
                thumbWrap.setVisibility(View.GONE);
            }

            boolean checkedIn = isSpotCheckedInDiary(spot);
            boolean showCheckinState = checkedIn || (liveTelemetry != null && liveTelemetry.totalDiaryCount > 0);
            TextView activeBadge = hasThumb ? tvCheckinBadge : tvCheckinInline;
            TextView inactiveBadge = hasThumb ? tvCheckinInline : tvCheckinBadge;
            if (inactiveBadge != null) inactiveBadge.setVisibility(View.GONE);
            if (activeBadge != null) {
                if (showCheckinState) {
                    activeBadge.setVisibility(View.VISIBLE);
                    activeBadge.setText(checkedIn ? "✓ 已打卡" : "未打卡");
                    GradientDrawable badgeBg = new GradientDrawable();
                    badgeBg.setCornerRadius(dp(99));
                    if (checkedIn) {
                        badgeBg.setColor(palette.isDark ? Color.parseColor("#CC143127") : Color.parseColor("#E6E3F9F0"));
                        badgeBg.setStroke(Math.max(1, dp(1)), palette.isDark ? Color.parseColor("#1F634D") : Color.parseColor("#86EFAC"));
                        activeBadge.setTextColor(palette.isDark ? Color.parseColor("#34D399") : Color.parseColor("#047857"));
                    } else {
                        badgeBg.setColor(hasThumb ? Color.parseColor("#990F172A") : palette.surface);
                        if (!hasThumb) {
                            badgeBg.setStroke(Math.max(1, dp(1)), palette.stroke);
                        }
                        activeBadge.setTextColor(hasThumb ? Color.WHITE : palette.textSecondary);
                    }
                    activeBadge.setBackground(badgeBg);
                } else {
                    activeBadge.setVisibility(View.GONE);
                }
            }

            if (itemView instanceof MaterialCardView) {
                MaterialCardView mc = (MaterialCardView) itemView;
                mc.setCardBackgroundColor(palette.surfaceElevated);
                mc.setStrokeColor(palette.stroke);
            }
            btnNav.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnNav.setTextColor(palette.primary);
            btnNav.setIconTint(ColorStateList.valueOf(palette.primary));
            UiMotionHelper.attachSpringPress(btnNav);
            btnNav.setOnClickListener(v -> openExternalNavigation(spot));

            if (btnAddCand != null) {
                btnAddCand.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
                btnAddCand.setTextColor(palette.textPrimary);
                btnAddCand.setStrokeColor(ColorStateList.valueOf(palette.stroke));
                UiMotionHelper.attachSpringPress(btnAddCand);
                btnAddCand.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    String workHint = spot.workName.isEmpty() ? "" : ("（《" + spot.workName + "》）");
                    submitPrompt("把「" + spot.name + "」" + workHint + "加入候选巡礼路线，帮我看看怎么顺路衔接", "plan_route");
                });
            }

            row.addView(itemView);
            spotCardViews.add(itemView);
        }

        hsv.addView(row);
        inner.addView(hsv);
        box.addView(inner);
        layoutFeed.addView(box);
        UiMotionHelper.springPopIn(box, 20L);
        UiMotionHelper.staggerSpringPopInList(65L, spotCardViews);
    }

    private boolean isSpotCheckedInDiary(@NonNull TourAgentModels.AgentStopItem spot) {
        if (liveTelemetry == null || liveTelemetry.recentDiaries.isEmpty()) {
            return false;
        }
        String spotName = spot.name.trim().toLowerCase(Locale.ROOT);
        if (spotName.isEmpty()) return false;
        for (TourAgentModels.AgentDiaryDigest diary : liveTelemetry.recentDiaries) {
            if (diary == null) continue;
            String loc = diary.location.trim().toLowerCase(Locale.ROOT);
            if (loc.isEmpty()) continue;
            if (loc.contains(spotName) || spotName.contains(loc)) {
                return true;
            }
        }
        return false;
    }

    private void appendRouteDraftCard(@NonNull TourAgentModels.AgentCard card) {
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
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);

        TextView badge = new TextView(activity);
        badge.setText("草稿 · 未写入");
        badge.setTextSize(10.5f);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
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
            openRouteDraftsSheet();
        });
        inner.addView(btnEditDraft);

        box.addView(inner);
        layoutFeed.addView(box);
        UiMotionHelper.springPopIn(box, 35L);
    }

    private void appendActionProposalCard(@NonNull TourAgentModels.AgentCard proposal) {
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
                                                currentContext.locationName,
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
            styleSuccessBadgePill(tvBadge, palette);
            card.setStrokeColor(successStrokeColor(palette));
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
            persistCurrentSessionIfNonEmpty();
            notifyPendingCount();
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
            hostCallbacks.onOpenTravelPlans();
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
                            if (destroyed) return;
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
                            if (destroyed) return;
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
                currentContext.locationName,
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
                            if (destroyed) return;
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
                            if (destroyed) return;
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
                            if (destroyed) return;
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
                            if (destroyed) return;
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
            apiClient.prepareCreatePlanAction(
                    authCred,
                    state.targetPlanTitle.isEmpty() ? "圣地巡礼行程" : state.targetPlanTitle,
                    currentContext.locationName.isEmpty() ? "巡礼目的地" : currentContext.locationName,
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
        styleSuccessBadgePill(tvBadge, palette);
        card.setStrokeColor(successStrokeColor(palette));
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
        persistCurrentSessionIfNonEmpty();
        notifyPendingCount();
    }

    private static final int INITIAL_TIMELINE_VISIBLE_STOPS = 4;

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

    private void openExternalNavigation(@NonNull TourAgentModels.AgentStopItem spot) {
        try {
            String query = spot.hasCoordinates()
                    ? String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                    spot.latitude, spot.longitude, spot.latitude, spot.longitude, Uri.encode(spot.name))
                    : "geo:0,0?q=" + Uri.encode(spot.name + (spot.address.isEmpty() ? "" : " " + spot.address));
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(query));
            activity.startActivity(mapIntent);
        } catch (Exception e) {
            Toast.makeText(activity, "未找到可用的地图导航应用", Toast.LENGTH_SHORT).show();
        }
    }

    private void startThinkingIndicator(@NonNull String stageLabel) {
        if (layoutThinkingPill == null || tvThinkingStage == null) return;
        tvThinkingStage.setText(stageLabel);
        layoutThinkingPill.setVisibility(View.VISIBLE);
        if (ivThinkingSparkle != null && sparkleAnimator == null && ValueAnimator.areAnimatorsEnabled()) {
            sparkleAnimator = ObjectAnimator.ofFloat(ivThinkingSparkle, View.ROTATION, 0f, 360f);
            sparkleAnimator.setDuration(2200L);
            sparkleAnimator.setRepeatCount(ValueAnimator.INFINITE);
            sparkleAnimator.setInterpolator(new LinearInterpolator());
            sparkleAnimator.start();
        }
    }

    private void stopThinkingIndicator() {
        if (sparkleAnimator != null) {
            sparkleAnimator.cancel();
            sparkleAnimator = null;
        }
        if (ivThinkingSparkle != null) {
            ivThinkingSparkle.setRotation(0f);
        }
        if (layoutThinkingPill != null) {
            layoutThinkingPill.setVisibility(View.GONE);
        }
    }

    private void updateSendButtonState() {
        updateSendButtonState(true);
    }

    private void updateSendButtonState(boolean animate) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        btnSend.setAlpha(1.0f);
        if (isRequestRunning) {
            btnSend.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D92D20")));
            btnSend.setIconTint(ColorStateList.valueOf(Color.WHITE));
            btnSend.setCornerRadius(dp(10));
            btnSend.setIconResource(R.drawable.ic_stop_square);
            btnSend.setContentDescription("停止生成");
        } else {
            btnSend.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
            btnSend.setIconTint(ColorStateList.valueOf(palette.primaryButtonFg));
            btnSend.setCornerRadius(dp(18));
            btnSend.setIconResource(R.drawable.ic_send_arrow);
            btnSend.setContentDescription("发送给巡礼助手");
        }
        if (animate) {
            UiMotionHelper.pulseMorph(btnSend);
        }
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
        card.setStrokeColor(successStrokeColor(palette));
        card.setStrokeWidth(dp(1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("✦ APP 接管 · " + action.title);
        tvTitle.setTextColor(successTextColor(palette));
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(tvTitle);

        TextView tvState = new TextView(activity);
        tvState.setText(action.autoExecute ? "已执行" : "已就绪");
        tvState.setTextSize(10.5f);
        tvState.setTypeface(null, Typeface.BOLD);
        styleSuccessBadgePill(tvState, palette);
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

    private void appendCompactionSummaryCard(
            @NonNull AgentContextCompactor.CompactionOutcome outcome,
            boolean manualTrigger
    ) {
        String label = "✦ 已折叠 " + outcome.foldedTurnCount + " 轮 · 省 "
                + AgentContextCompactor.formatTokenCount(outcome.savedTokens());
        String meta = "已" + (manualTrigger ? "手动" : "自动") + "折叠 " + outcome.foldedTurnCount + " 轮较早对话 · 保留最近 "
                + outcome.keptTurns.size() + " 轮 · "
                + AgentContextCompactor.formatTokenCount(outcome.tokensBefore) + " → "
                + AgentContextCompactor.formatTokenCount(outcome.tokensAfter)
                + (outcome.usedLlm ? "（智能提炼）" : "（本地提炼）");
        String detail = outcome.newSummary.trim().isEmpty() ? meta : (meta + "\n\n" + outcome.newSummary.trim());
        appendMarkerDivider(label, detail, true);
    }

    private void appendMarkerDivider(
            @NonNull String centerLabel,
            @Nullable String expandableDetail,
            boolean accentStyle
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wLp.topMargin = dp(8);
        wLp.bottomMargin = dp(8);
        wrapper.setLayoutParams(wLp);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        int hairlineColor = Color.argb(
                palette.isDark ? 160 : 190,
                Color.red(palette.stroke),
                Color.green(palette.stroke),
                Color.blue(palette.stroke)
        );
        View leftLine = new View(activity);
        leftLine.setLayoutParams(new LinearLayout.LayoutParams(0, Math.max(1, dp(1)), 1f));
        leftLine.setBackgroundColor(hairlineColor);
        row.addView(leftLine);

        boolean hasDetail = expandableDetail != null && !expandableDetail.trim().isEmpty();
        final String baseLabel = centerLabel.trim();

        TextView pill = new TextView(activity);
        pill.setText(hasDetail ? (baseLabel + " ▾") : baseLabel);
        pill.setTextSize(11.5f);
        pill.setTypeface(null, accentStyle ? Typeface.BOLD : Typeface.NORMAL);
        pill.setTextColor(accentStyle ? palette.primary : palette.textSecondary);
        pill.setPadding(dp(11), dp(4), dp(11), dp(4));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(99));
        pillBg.setColor(accentStyle ? palette.softPrimaryBg : palette.surfaceElevated);
        pillBg.setStroke(Math.max(1, dp(1)), palette.stroke);
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.leftMargin = dp(10);
        pLp.rightMargin = dp(10);
        pill.setLayoutParams(pLp);
        row.addView(pill);

        View rightLine = new View(activity);
        rightLine.setLayoutParams(new LinearLayout.LayoutParams(0, Math.max(1, dp(1)), 1f));
        rightLine.setBackgroundColor(hairlineColor);
        row.addView(rightLine);

        wrapper.addView(row);

        if (hasDetail) {
            TextView tvDetail = new TextView(activity);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(6);
            tvDetail.setLayoutParams(dLp);
            tvDetail.setText(expandableDetail.trim());
            tvDetail.setTextColor(palette.textBody);
            tvDetail.setTextSize(12f);
            tvDetail.setLineSpacing(dp(3), 1f);
            tvDetail.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable detailBg = new GradientDrawable();
            detailBg.setCornerRadius(dp(16));
            detailBg.setColor(palette.surfaceElevated);
            detailBg.setStroke(dp(1), palette.stroke);
            tvDetail.setBackground(detailBg);
            tvDetail.setVisibility(View.GONE);
            wrapper.addView(tvDetail);

            pill.setClickable(true);
            pill.setFocusable(true);
            UiMotionHelper.attachSpringPress(pill);
            pill.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                beginSmoothHeightTransition(wrapper);
                boolean expand = tvDetail.getVisibility() != View.VISIBLE;
                tvDetail.setVisibility(expand ? View.VISIBLE : View.GONE);
                pill.setText(baseLabel + (expand ? " ▴" : " ▾"));
            });
        }

        layoutFeed.addView(wrapper);
        UiMotionHelper.springPopIn(wrapper, 0L);
    }

    private void showPaConnectivitySheet() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        boolean appChannelOn = modelSettings.isAppTakeoverEnabled();

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(20), dp(16), dp(20), dp(22));

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText("PA 联通状态");
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(palette.textPrimary);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(title);

        TextView badge = new TextView(activity);
        badge.setText(appChannelOn ? "● 已联通" : "○ 已暂停");
        badge.setTextSize(11.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        if (appChannelOn) {
            styleSuccessBadgePill(badge, palette);
        } else {
            styleDraftBadgePill(badge, palette);
        }
        headerRow.addView(badge);
        root.addView(headerRow);

        AgentModelSettings.ResolvedEndpoint directEp = modelSettings.resolveEffectiveDirectEndpoint();
        AgentModelSettings.ResolvedEndpoint fallbackEp = directEp == null
                ? modelSettings.resolveFallbackDirectEndpoint()
                : null;
        String engineLabel;
        if (directEp != null) {
            engineLabel = "高级自配 · 第三方 · " + directEp.displayLabel;
        } else if (fallbackEp != null) {
            engineLabel = "巡礼服务端优先 · 备选 " + fallbackEp.displayLabel;
        } else {
            engineLabel = "巡礼服务端（默认）";
        }

        PaDeviceKeyStore.DeviceBinding paBinding = authSession.isLoggedIn()
                ? new PaDeviceKeyStore(activity).getBinding(authSession.getCurrentAppUserId())
                : null;
        String desktopPaLabel = paBinding != null
                ? "已配对 · " + (paBinding.label.isEmpty() ? "本机设备" : paBinding.label)
                : "未配对（可切至「我的 PA」绑定）";

        addConnectivityRow(
                root,
                palette,
                "内置巡礼 PA 通道",
                appChannelOn ? "已联通" : "已暂停",
                appChannelOn
        );
        addConnectivityRow(
                root,
                palette,
                "对话推理引擎",
                engineLabel,
                true
        );
        addConnectivityRow(
                root,
                palette,
                "本机 PA 桌面端",
                desktopPaLabel,
                paBinding != null
        );

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(16);
        actions.setLayoutParams(alp);

        MaterialButton btnRecheck = new MaterialButton(activity);
        btnRecheck.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnRecheck.setText("重新检测");
        btnRecheck.setAllCaps(false);
        btnRecheck.setCornerRadius(dp(14));
        btnRecheck.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
        btnRecheck.setTextColor(palette.primaryButtonFg);
        btnRecheck.setOnClickListener(v -> {
            dialog.dismiss();
            refreshLiveAppChannel(true);
        });
        actions.addView(btnRecheck);

        MaterialButton btnSettings = new MaterialButton(activity);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMarginStart(dp(10));
        btnSettings.setLayoutParams(slp);
        btnSettings.setText("助手设置");
        btnSettings.setAllCaps(false);
        btnSettings.setCornerRadius(dp(14));
        btnSettings.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnSettings.setTextColor(palette.primary);
        btnSettings.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, AgentSettingsActivity.class));
        });
        actions.addView(btnSettings);
        root.addView(actions);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void addConnectivityRow(
            @NonNull LinearLayout container,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            @NonNull String status,
            boolean active
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        row.setLayoutParams(rlp);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(dp(1), palette.stroke);
        row.setBackground(bg);

        TextView tvDot = new TextView(activity);
        tvDot.setText(active ? "●" : "○");
        tvDot.setTextSize(12f);
        tvDot.setTextColor(active ? Color.parseColor("#10B981") : palette.textSecondary);
        row.addView(tvDot);

        TextView tvLabel = new TextView(activity);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.setMarginStart(dp(8));
        tvLabel.setLayoutParams(llp);
        tvLabel.setText(label);
        tvLabel.setTextSize(13.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(palette.textPrimary);
        row.addView(tvLabel);

        TextView tvStatus = new TextView(activity);
        tvStatus.setText(status);
        tvStatus.setTextSize(12f);
        tvStatus.setTextColor(active ? successTextColor(palette) : palette.textSecondary);
        row.addView(tvStatus);

        container.addView(row);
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
        hideReasoningPopover();
        hideContextPopover();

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
        hideActiveFollowUpStrip();
        activeStreamedContent = "";
        layoutFeed.removeAllViews();

        if (cardWelcome != null) {
            cardWelcome.setVisibility(View.VISIBLE);
            refreshWelcomeSuggestions(false);
            animateWelcomeEntry();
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
        hideReasoningPopover();
        hideContextPopover();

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
        hideActiveFollowUpStrip();
        activeStreamedContent = "";
        layoutFeed.removeAllViews();

        if (!messages.isEmpty()) {
            String shortDate = formatShortSessionDate(target.updatedAtIso);
            String markerLabel = shortDate.isEmpty() ? "已恢复历史对话" : ("已恢复历史对话 · " + shortDate);
            appendMarkerDivider(markerLabel, null, false);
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
                    appendRestoredAssistantBubble(badgeLabel, msg.text);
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
        appendMarkerDivider("✦ 已折叠 " + foldedTurns + " 轮较早巡礼记忆", summaryText, true);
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
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
