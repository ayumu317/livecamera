package com.example.livecamera;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Controller for the "我的 PA" workspace tab implementing Stage C read-only projection plus
 * controlled mobile management:
 * - Account isolation and logout/switch view wiping
 * - First-time enrollment ticket generation + one-time 5-min pairing code binding
 * - Live task event stream with strict sequence rebuild and backoff reconnect
 * - Controlled /management fetch + 2.5s active-action polling (strictly paused when hidden/backgrounded)
 * - Online task controls (question answer, extra check approval preview, stop confirmation)
 * - Controlled single-file remote fix dispatch bottom sheet
 * - 3-stage action lifecycle stepper (等待电脑 -> 请重新确认 -> 已经应用) & needs_replan baseline diff
 */
public final class MyPaWorkspaceController {

    public interface HostCallbacks {
        void onHeaderBadgeChanged(@NonNull String badgeText);

        void onOpenAgentSettings();
    }

    public static final long MANAGEMENT_POLL_INTERVAL_MS = 2500L;
    private static final long[] RECONNECT_DELAYS_MS = {1500L, 3000L, 6000L, 10000L};

    private final Activity activity;
    private final View rootView;
    private final HostCallbacks callbacks;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TourAuthSession authSession;
    private final PaDeviceKeyStore keyStore;
    private final PaMobileBridgeClient bridgeClient;
    private final AgentModelSettings modelSettings;

    @Nullable private final NestedScrollView scrollWorkspace;
    private final MaterialCardView cardStatus;
    private final View viewStatusDot;
    private final TextView tvStatusTitle;
    private final TextView tvStatusSubtitle;
    private final TextView tvConnectionBadge;
    @Nullable private final View layoutCockpitBar;
    @Nullable private final View tileKpiActive;
    @Nullable private final TextView tvKpiActiveCount;
    @Nullable private final TextView tvKpiActiveLabel;
    @Nullable private final View tileKpiAttention;
    @Nullable private final TextView tvKpiAttentionCount;
    @Nullable private final TextView tvKpiAttentionLabel;
    @Nullable private final View tileKpiQueued;
    @Nullable private final TextView tvKpiQueuedCount;
    @Nullable private final TextView tvKpiQueuedLabel;
    private final MaterialButton btnRefresh;
    private final MaterialButton btnDevices;
    private final View spacerDispatch;
    private final MaterialButton btnDispatch;
    private final View rowModelPrefs;
    private final TextView tvModelPrefsSummary;

    private final View cardLoginRequired;
    private final MaterialButton btnGoLogin;

    private final View cardPairing;
    private final View layoutEnrollmentBox;
    private final MaterialButton btnEnrollmentTicket;
    private final View layoutEnrollmentTicketResult;
    private final TextView tvEnrollmentTicketValue;
    private final MaterialButton btnCopyTicket;
    private final TextView tvEnrollmentTicketHint;
    private final EditText etDeviceLabel;
    private final EditText etPairCode;
    private final View btnPasteCode;
    private final TextView tvPairError;
    private final MaterialButton btnPairSubmit;

    private final View layoutConnectedSection;
    private final TextView tvManagementNotice;
    private final View layoutActionsSection;
    private final TextView tvActionsCount;
    private final LinearLayout layoutActionsList;
    @Nullable private final View layoutTasksHeader;
    private final TextView tvSyncBanner;
    private final MaterialCardView cardEmpty;
    @Nullable private final TextView tvEmptyBadge;
    private final TextView tvEmptyTitle;
    private final TextView tvEmptyDesc;
    private final LinearLayout layoutTaskList;

    private boolean isVisible;
    private boolean isResumed = true;
    private boolean isDestroyed;
    private boolean isPairingBusy;
    private boolean isEnrollmentBusy;
    private boolean isManagementPollingScheduled;
    private boolean isTestPreviewMode;
    private boolean statusDotShouldPulse;
    private int reconnectAttempt;
    @Nullable private ObjectAnimator statusDotPulseAnimator;

    private final View.OnAttachStateChangeListener statusDotAttachListener =
            new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                    if (statusDotShouldPulse) {
                        updateStatusDotPulse(true);
                    }
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) {
                    stopStatusDotPulse();
                }
            };

    @Nullable private String activeAccountKey;
    @Nullable private PaMobileBridgeClient.StreamHandle streamHandle;
    @Nullable private PaMobileModels.EnrollmentTicket currentEnrollmentTicket;
    @NonNull private PaMobileModels.PaTasksSnapshot currentSnapshot = PaMobileModels.PaTasksSnapshot.offline();
    @NonNull private PaMobileModels.ManagementSnapshot currentManagement = PaMobileModels.ManagementSnapshot.offline();
    private final Map<String, PaMobileModels.PaTaskProjection> cachedTaskDetails = new HashMap<>();
    private final Map<String, String> answerDrafts = new HashMap<>();
    private final Set<String> inFlightActionKeys = new HashSet<>();
    private final MyPaCardBinder cardBinder;
    @Nullable private MyPaDialogsHelper.DispatchSheetHolder activeDispatchSheet;

    private final Runnable reconnectRunnable = () -> {
        if (!isVisible || !isResumed || isDestroyed) return;
        startLiveSync();
    };

    private final Runnable managementPollRunnable = new Runnable() {
        @Override
        public void run() {
            isManagementPollingScheduled = false;
            if (!isVisible || !isResumed || isDestroyed || !shouldPollManagement(currentManagement)) {
                stopManagementPolling();
                return;
            }
            if (isTestPreviewMode && !hasLiveAccountAndBinding()) {
                isManagementPollingScheduled = true;
                mainHandler.postDelayed(this, MANAGEMENT_POLL_INTERVAL_MS);
                return;
            }
            fetchManagementSnapshot(null);
        }
    };

    public MyPaWorkspaceController(
            @NonNull Activity activity,
            @NonNull View rootView,
            @NonNull HostCallbacks callbacks
    ) {
        this(
                activity,
                rootView,
                callbacks,
                new TourAuthSession(activity),
                new PaDeviceKeyStore(activity),
                new PaMobileBridgeClient(activity),
                new AgentModelSettings(activity)
        );
    }

    MyPaWorkspaceController(
            @NonNull Activity activity,
            @NonNull View rootView,
            @NonNull HostCallbacks callbacks,
            @NonNull TourAuthSession authSession,
            @NonNull PaDeviceKeyStore keyStore,
            @NonNull PaMobileBridgeClient bridgeClient,
            @NonNull AgentModelSettings modelSettings
    ) {
        this.activity = activity;
        this.rootView = rootView;
        this.callbacks = callbacks;
        this.authSession = authSession;
        this.keyStore = keyStore;
        this.bridgeClient = bridgeClient;
        this.modelSettings = modelSettings;

        this.scrollWorkspace = rootView instanceof NestedScrollView
                ? (NestedScrollView) rootView
                : rootView.findViewById(R.id.scrollMyPaWorkspace);
        this.cardStatus = rootView.findViewById(R.id.cardMyPaStatus);
        this.viewStatusDot = rootView.findViewById(R.id.viewMyPaStatusDot);
        this.tvStatusTitle = rootView.findViewById(R.id.tvMyPaStatusTitle);
        this.tvStatusSubtitle = rootView.findViewById(R.id.tvMyPaStatusSubtitle);
        this.tvConnectionBadge = rootView.findViewById(R.id.tvMyPaConnectionBadge);
        this.layoutCockpitBar = rootView.findViewById(R.id.layoutMyPaCockpitBar);
        this.tileKpiActive = rootView.findViewById(R.id.tileMyPaKpiActive);
        this.tvKpiActiveCount = rootView.findViewById(R.id.tvMyPaKpiActiveCount);
        this.tvKpiActiveLabel = rootView.findViewById(R.id.tvMyPaKpiActiveLabel);
        this.tileKpiAttention = rootView.findViewById(R.id.tileMyPaKpiAttention);
        this.tvKpiAttentionCount = rootView.findViewById(R.id.tvMyPaKpiAttentionCount);
        this.tvKpiAttentionLabel = rootView.findViewById(R.id.tvMyPaKpiAttentionLabel);
        this.tileKpiQueued = rootView.findViewById(R.id.tileMyPaKpiQueued);
        this.tvKpiQueuedCount = rootView.findViewById(R.id.tvMyPaKpiQueuedCount);
        this.tvKpiQueuedLabel = rootView.findViewById(R.id.tvMyPaKpiQueuedLabel);
        this.btnRefresh = rootView.findViewById(R.id.btnMyPaRefresh);
        this.btnDevices = rootView.findViewById(R.id.btnMyPaDevices);
        this.spacerDispatch = rootView.findViewById(R.id.spacerMyPaDispatch);
        this.btnDispatch = rootView.findViewById(R.id.btnMyPaDispatch);
        this.rowModelPrefs = rootView.findViewById(R.id.rowMyPaModelPrefs);
        this.tvModelPrefsSummary = rootView.findViewById(R.id.tvMyPaModelPrefsSummary);

        this.cardLoginRequired = rootView.findViewById(R.id.cardMyPaLoginRequired);
        this.btnGoLogin = rootView.findViewById(R.id.btnMyPaGoLogin);

        this.cardPairing = rootView.findViewById(R.id.cardMyPaPairing);
        this.layoutEnrollmentBox = rootView.findViewById(R.id.layoutMyPaEnrollmentBox);
        this.btnEnrollmentTicket = rootView.findViewById(R.id.btnMyPaEnrollmentTicket);
        this.layoutEnrollmentTicketResult = rootView.findViewById(R.id.layoutMyPaEnrollmentTicketResult);
        this.tvEnrollmentTicketValue = rootView.findViewById(R.id.tvMyPaEnrollmentTicketValue);
        this.btnCopyTicket = rootView.findViewById(R.id.btnMyPaCopyTicket);
        this.tvEnrollmentTicketHint = rootView.findViewById(R.id.tvMyPaEnrollmentTicketHint);
        this.etDeviceLabel = rootView.findViewById(R.id.etMyPaDeviceLabel);
        this.etPairCode = rootView.findViewById(R.id.etMyPaPairCode);
        this.btnPasteCode = rootView.findViewById(R.id.btnMyPaPasteCode);
        this.tvPairError = rootView.findViewById(R.id.tvMyPaPairError);
        this.btnPairSubmit = rootView.findViewById(R.id.btnMyPaPairSubmit);

        this.layoutConnectedSection = rootView.findViewById(R.id.layoutMyPaConnectedSection);
        this.tvManagementNotice = rootView.findViewById(R.id.tvMyPaManagementNotice);
        this.layoutActionsSection = rootView.findViewById(R.id.layoutMyPaActionsSection);
        this.tvActionsCount = rootView.findViewById(R.id.tvMyPaActionsCount);
        this.layoutActionsList = rootView.findViewById(R.id.layoutMyPaActionsList);
        this.layoutTasksHeader = rootView.findViewById(R.id.layoutMyPaTasksHeader);
        this.tvSyncBanner = rootView.findViewById(R.id.tvMyPaSyncBanner);
        this.cardEmpty = rootView.findViewById(R.id.cardMyPaEmpty);
        this.tvEmptyBadge = rootView.findViewById(R.id.tvMyPaEmptyBadge);
        this.tvEmptyTitle = rootView.findViewById(R.id.tvMyPaEmptyTitle);
        this.tvEmptyDesc = rootView.findViewById(R.id.tvMyPaEmptyDesc);
        this.layoutTaskList = rootView.findViewById(R.id.layoutMyPaTaskList);

        this.cardBinder = new MyPaCardBinder(
                activity,
                answerDrafts,
                inFlightActionKeys,
                new MyPaCardBinder.Callbacks() {
                    @Override
                    public void onConfirmDispatchPreview(@NonNull PaMobileModels.MobileActionRecord action) {
                        submitConfirmDispatchPreview(action);
                    }

                    @Override
                    public void onReplanAction(@NonNull PaMobileModels.MobileActionRecord action) {
                        String preferredProjectId = resolveProjectIdFromAction(action);
                        fetchManagementSnapshot(null);
                        openDispatchBottomSheet(preferredProjectId);
                    }

                    @Override
                    public void onOpenTaskDetailById(@NonNull String taskId) {
                        openTaskDetailById(taskId);
                    }

                    @Override
                    public void onShowTaskDetail(@NonNull PaMobileModels.PaTaskProjection task) {
                        showTaskDetailSheet(task);
                    }

                    @Override
                    public void onSubmitTaskAnswer(
                            @NonNull PaMobileModels.TaskControlItem control,
                            @NonNull PaMobileModels.TaskQuestion question,
                            @NonNull String answerText,
                            @NonNull String draftKey
                    ) {
                        submitTaskAnswer(control, question, answerText, draftKey);
                    }

                    @Override
                    public void onSubmitTaskApprovalDecision(
                            @NonNull PaMobileModels.TaskControlItem control,
                            @NonNull PaMobileModels.TaskApproval approval,
                            boolean accept,
                            @NonNull String flightKey
                    ) {
                        submitTaskApprovalDecision(control, approval, accept, flightKey);
                    }

                    @Override
                    public void onConfirmAndSubmitStop(
                            @NonNull PaMobileModels.TaskControlItem control,
                            @NonNull String taskTitle
                    ) {
                        confirmAndSubmitStop(control, taskTitle);
                    }
                }
        );

        rootView.setTag(R.id.cardMyPaStatus, this);
        if (cardStatus != null) {
            cardStatus.setTag(R.id.cardMyPaStatus, this);
        }

        if (etDeviceLabel != null && etDeviceLabel.getText().length() == 0) {
            etDeviceLabel.setText(PaDeviceKeyStore.defaultDeviceLabel());
        }

        bindInteractions();
        refreshModelPrefsSummary();
        refreshUiState(false);
    }

    @Nullable
    public static MyPaWorkspaceController fromActivity(@NonNull Activity activity) {
        View statusCard = activity.findViewById(R.id.cardMyPaStatus);
        if (statusCard != null) {
            Object tagged = statusCard.getTag(R.id.cardMyPaStatus);
            if (tagged instanceof MyPaWorkspaceController) {
                return (MyPaWorkspaceController) tagged;
            }
        }
        View workspace = activity.findViewById(R.id.layoutMyPaWorkspace);
        return workspace == null ? null : fromView(workspace);
    }

    @Nullable
    public static MyPaWorkspaceController fromView(@NonNull View view) {
        Object direct = view.getTag(R.id.cardMyPaStatus);
        if (direct instanceof MyPaWorkspaceController) {
            return (MyPaWorkspaceController) direct;
        }
        View statusCard = view.findViewById(R.id.cardMyPaStatus);
        if (statusCard != null) {
            Object nested = statusCard.getTag(R.id.cardMyPaStatus);
            if (nested instanceof MyPaWorkspaceController) {
                return (MyPaWorkspaceController) nested;
            }
        }
        return null;
    }

    private void bindInteractions() {
        UiMotionHelper.attachSpringPress(btnRefresh);
        UiMotionHelper.attachSpringPress(btnDevices);
        UiMotionHelper.attachSpringPress(rowModelPrefs);
        UiMotionHelper.attachSpringPress(btnGoLogin);
        UiMotionHelper.attachSpringPress(btnPairSubmit);
        if (btnDispatch != null) {
            UiMotionHelper.attachSpringPress(btnDispatch);
        }
        if (btnEnrollmentTicket != null) {
            UiMotionHelper.attachSpringPress(btnEnrollmentTicket);
        }
        if (btnCopyTicket != null) {
            UiMotionHelper.attachSpringPress(btnCopyTicket);
        }
        if (viewStatusDot != null) {
            viewStatusDot.addOnAttachStateChangeListener(statusDotAttachListener);
        }
        if (tileKpiActive != null) {
            UiMotionHelper.attachSpringPress(tileKpiActive);
            tileKpiActive.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                smoothScrollToSection(resolveTasksScrollTarget());
            });
        }
        if (tileKpiAttention != null) {
            UiMotionHelper.attachSpringPress(tileKpiAttention);
            tileKpiAttention.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                smoothScrollToSection(resolveAttentionScrollTarget());
            });
        }
        if (tileKpiQueued != null) {
            UiMotionHelper.attachSpringPress(tileKpiQueued);
            tileKpiQueued.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                smoothScrollToSection(resolveQueuedScrollTarget());
            });
        }

        btnRefresh.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideManagementNotice();
            if (isTestPreviewMode && !hasLiveAccountAndBinding()) {
                renderConnectedState(syntheticTestBinding());
                return;
            }
            isTestPreviewMode = false;
            refreshUiState(true);
        });

        btnDevices.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (!authSession.isLoggedIn()) {
                Toast.makeText(activity, "请先登录巡礼账号", Toast.LENGTH_SHORT).show();
                activity.startActivity(new Intent(activity, AccountActivity.class));
                return;
            }
            showDeviceManagementSheet(activity, keyStore, bridgeClient, authSession, () -> {
                isTestPreviewMode = false;
                clearInMemoryView();
                refreshUiState(true);
            });
        });

        if (btnDispatch != null) {
            btnDispatch.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                openDispatchBottomSheet(null);
            });
        }

        rowModelPrefs.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onOpenAgentSettings();
        });

        btnGoLogin.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            activity.startActivity(new Intent(activity, AccountActivity.class));
        });

        if (btnEnrollmentTicket != null) {
            btnEnrollmentTicket.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                requestEnrollmentTicket();
            });
        }

        if (btnCopyTicket != null) {
            btnCopyTicket.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                copyEnrollmentTicket();
            });
        }

        btnPasteCode.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData clip = cm.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                    String text = clip.getItemAt(0).getText().toString().trim();
                    etPairCode.setText(text);
                    etPairCode.setSelection(text.length());
                    tvPairError.setVisibility(View.GONE);
                    return;
                }
            }
            Toast.makeText(activity, "剪贴板中暂无文本", Toast.LENGTH_SHORT).show();
        });

        etPairCode.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (tvPairError.getVisibility() == View.VISIBLE) {
                    tvPairError.setVisibility(View.GONE);
                }
            }
        });

        btnPairSubmit.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            submitPairing();
        });
    }

    public void setVisible(boolean visible) {
        if (visible) {
            onVisible();
        } else {
            onHidden();
        }
    }

    public void onVisible() {
        isVisible = true;
        refreshModelPrefsSummary();
        if (isTestPreviewMode && !hasLiveAccountAndBinding()) {
            renderConnectedState(syntheticTestBinding());
            syncManagementPollingState();
            return;
        }
        refreshUiState(true);
    }

    public void onHidden() {
        isVisible = false;
        stopStatusDotPulse();
        stopManagementPolling();
        stopLiveSync();
    }

    public void onResume() {
        isResumed = true;
        refreshModelPrefsSummary();
        applyHeaderTheme();
        if (isVisible) {
            if (isTestPreviewMode && !hasLiveAccountAndBinding()) {
                renderConnectedState(syntheticTestBinding());
                syncManagementPollingState();
                return;
            }
            refreshUiState(true);
        }
    }

    public void onPause() {
        isResumed = false;
        stopStatusDotPulse();
        stopManagementPolling();
        stopLiveSync();
    }

    public void destroy() {
        isDestroyed = true;
        isVisible = false;
        isResumed = false;
        statusDotShouldPulse = false;
        stopStatusDotPulse();
        if (viewStatusDot != null) {
            viewStatusDot.removeOnAttachStateChangeListener(statusDotAttachListener);
        }
        stopManagementPolling();
        stopLiveSync();
        if (activeDispatchSheet != null && activeDispatchSheet.isShowing()) {
            activeDispatchSheet.dismiss();
        }
        activeDispatchSheet = null;
        clearInMemoryView();
    }

    public void refreshModelPrefsSummary() {
        AgentModelSettings.ResolvedEndpoint ep = modelSettings.resolveActiveEndpoint();
        boolean advancedOn = modelSettings.isAdvancedDirectModelEnabled();
        String engineText = advancedOn && ep.isReady()
                ? ep.displayLabel + "（高级自配）"
                : "巡礼服务端默认";
        String effort = (modelSettings.isUltraFastEnabled() ? "⚡ " : "") + modelSettings.getReasoningEffortLabel();
        tvModelPrefsSummary.setText(engineText + " · 思考 " + effort + " · " + modelSettings.getContextWindowDisplayLabel());
    }

    private void applyHeaderTheme() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        if (cardStatus != null) {
            cardStatus.setCardElevation(0f);
            cardStatus.setCardBackgroundColor(palette.surface);
            cardStatus.setStrokeColor(palette.stroke);
            cardStatus.setStrokeWidth(Math.max(1, dp(1)));
        }
        MyPaCardBinder.styleNeutralOutlinedButton(activity, btnRefresh, palette);
        MyPaCardBinder.styleNeutralOutlinedButton(activity, btnDevices, palette);
        if (btnDispatch != null) {
            MyPaCardBinder.stylePrimaryButton(btnDispatch, palette);
        }
        if (layoutEnrollmentBox != null) {
            MyPaCardBinder.styleInsetBox(activity, layoutEnrollmentBox, palette);
        }
        if (btnEnrollmentTicket != null) {
            MyPaCardBinder.styleOutlinedButton(activity, btnEnrollmentTicket, palette);
        }
        if (btnCopyTicket != null) {
            MyPaCardBinder.styleNeutralOutlinedButton(activity, btnCopyTicket, palette);
        }
        MyPaCardBinder.stylePrimaryButton(btnPairSubmit, palette);
        MyPaCardBinder.stylePrimaryButton(btnGoLogin, palette);
        if (layoutCockpitBar != null && layoutCockpitBar.getVisibility() == View.VISIBLE) {
            MyPaCockpitHelper.CockpitSummary summary =
                    MyPaCockpitHelper.computeSummary(currentSnapshot, currentManagement);
            bindCockpitSummaryBar(summary, palette);
        }
    }

    private boolean hasLiveAccountAndBinding() {
        if (!authSession.isLoggedIn()) return false;
        String userId = authSession.getCurrentAppUserId();
        return keyStore.getBinding(userId) != null;
    }

    @NonNull
    private static PaDeviceKeyStore.DeviceBinding syntheticTestBinding() {
        return new PaDeviceKeyStore.DeviceBinding("test-scope", "test-device", "测试手机", "");
    }

    private void refreshUiState(boolean connectStreamIfPaired) {
        if (isDestroyed) return;
        applyHeaderTheme();

        boolean loggedIn = authSession.isLoggedIn();
        String currentUser = loggedIn ? authSession.getCurrentAppUserId() : "";
        String currentScope = PaDeviceKeyStore.accountScopeKey(currentUser);

        if (activeAccountKey == null || !activeAccountKey.equals(currentScope)) {
            stopManagementPolling();
            stopLiveSync();
            clearInMemoryView();
            activeAccountKey = currentScope;
        }

        if (!loggedIn || currentScope.isEmpty()) {
            stopManagementPolling();
            stopLiveSync();
            clearInMemoryView();
            renderLoginRequiredState();
            return;
        }

        PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(currentUser);
        if (binding == null) {
            stopManagementPolling();
            stopLiveSync();
            clearConnectedMemoryOnly();
            renderUnpairedState(null);
            return;
        }

        renderConnectedState(binding);
        if (connectStreamIfPaired && isVisible && isResumed) {
            reconnectAttempt = 0;
            startLiveSync();
            fetchManagementSnapshot(null);
        }
    }

    private void clearInMemoryView() {
        clearConnectedMemoryOnly();
        currentEnrollmentTicket = null;
        if (tvEnrollmentTicketValue != null) {
            tvEnrollmentTicketValue.setText("");
        }
        if (layoutEnrollmentTicketResult != null) {
            layoutEnrollmentTicketResult.setVisibility(View.GONE);
        }
    }

    private void clearConnectedMemoryOnly() {
        bridgeClient.clearCachedDeviceSession();
        currentSnapshot = PaMobileModels.PaTasksSnapshot.offline();
        currentManagement = PaMobileModels.ManagementSnapshot.offline();
        cachedTaskDetails.clear();
        answerDrafts.clear();
        inFlightActionKeys.clear();
        hideManagementNotice();
        layoutTaskList.removeAllViews();
        if (layoutActionsList != null) {
            layoutActionsList.removeAllViews();
        }
        if (layoutActionsSection != null) {
            layoutActionsSection.setVisibility(View.GONE);
        }
    }

    private void stopLiveSync() {
        mainHandler.removeCallbacks(reconnectRunnable);
        if (streamHandle != null) {
            streamHandle.close();
            streamHandle = null;
        }
    }

    public static boolean shouldPollManagement(@Nullable PaMobileModels.ManagementSnapshot snapshot) {
        if (snapshot == null) return false;
        if (snapshot.hasActiveActions()) return true;
        for (PaMobileModels.MobileActionRecord record : snapshot.actions) {
            String status = record.status.trim();
            if (PaMobileModels.ACTION_STATUS_WAITING_PC.equals(status)
                    || PaMobileModels.ACTION_STATUS_READY.equals(status)
                    || PaMobileModels.ACTION_STATUS_APPLYING.equals(status)) {
                return true;
            }
        }
        return false;
    }

    private void syncManagementPollingState() {
        if (!isVisible || !isResumed || isDestroyed || !shouldPollManagement(currentManagement)) {
            stopManagementPolling();
            return;
        }
        if (!isManagementPollingScheduled) {
            isManagementPollingScheduled = true;
            mainHandler.postDelayed(managementPollRunnable, MANAGEMENT_POLL_INTERVAL_MS);
        }
    }

    private void restartManagementPollingImmediate() {
        stopManagementPolling();
        if (isVisible && isResumed && !isDestroyed && shouldPollManagement(currentManagement)) {
            isManagementPollingScheduled = true;
            mainHandler.postDelayed(managementPollRunnable, MANAGEMENT_POLL_INTERVAL_MS);
        }
    }

    private void stopManagementPolling() {
        mainHandler.removeCallbacks(managementPollRunnable);
        isManagementPollingScheduled = false;
    }

    private void startLiveSync() {
        stopLiveSync();
        if (!isVisible || !isResumed || isDestroyed || !authSession.isLoggedIn()) return;
        final String userId = authSession.getCurrentAppUserId();
        final String accountCred = authSession.getToken();
        final PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(userId);
        if (binding == null || accountCred == null || accountCred.trim().isEmpty()) {
            refreshUiState(false);
            return;
        }

        tvSyncBanner.setText("正在连接桌面 PA…");
        updateConnectionBadge("同步中", PaMobileModels.PhaseTone.ACTIVE);
        PaDeviceKeyStore.DeviceSigner signer = keyStore.createAndroidSigner(userId);

        streamHandle = bridgeClient.openEventStream(accountCred, binding.deviceId, signer, new PaMobileBridgeClient.EventStreamListener() {
            @Override
            public void onConnected() {
                mainHandler.post(() -> {
                    if (isDestroyed || !isVisible) return;
                    reconnectAttempt = 0;
                    tvSyncBanner.setText("已建立实时通道，等待快照…");
                });
            }

            @Override
            public void onSnapshot(@NonNull PaMobileModels.PaTasksSnapshot snapshot, long seq) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    if (!authSession.isLoggedIn()
                            || !PaDeviceKeyStore.accountScopeKey(authSession.getCurrentAppUserId()).equals(activeAccountKey)) {
                        stopManagementPolling();
                        stopLiveSync();
                        clearInMemoryView();
                        refreshUiState(false);
                        return;
                    }
                    boolean wasOnline = currentSnapshot.online;
                    Long prevRevision = currentSnapshot.revision;
                    reconnectAttempt = 0;
                    currentSnapshot = snapshot;
                    if (!snapshot.online) {
                        cachedTaskDetails.clear();
                        currentManagement = new PaMobileModels.ManagementSnapshot(
                                false,
                                currentManagement.projects,
                                Collections.emptyList(),
                                currentManagement.actions,
                                currentManagement.revision,
                                currentManagement.epoch,
                                currentManagement.observedAt
                        );
                    }
                    PaDeviceKeyStore.DeviceBinding latestBinding = keyStore.getBinding(authSession.getCurrentAppUserId());
                    if (latestBinding != null) {
                        renderConnectedState(latestBinding);
                        boolean revisionChanged = snapshot.revision != null && !snapshot.revision.equals(prevRevision);
                        if (wasOnline != snapshot.online || (snapshot.online && revisionChanged)) {
                            fetchManagementSnapshot(null);
                        }
                    }
                });
            }

            @Override
            public void onDisconnected(@Nullable Exception error, boolean shouldReconnect) {
                mainHandler.post(() -> {
                    if (isDestroyed || !isVisible) return;
                    if (error instanceof PaMobileModels.PaApiException) {
                        PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
                        tvSyncBanner.setText(apiErr.getMessage());
                        updateConnectionBadge("待重试", PaMobileModels.PhaseTone.WAITING);
                    } else {
                        tvSyncBanner.setText(shouldReconnect ? "连接已断开，正在重连…" : "已断开同步");
                        updateConnectionBadge("重连中", PaMobileModels.PhaseTone.WAITING);
                    }
                    if (shouldReconnect && isResumed) {
                        long delay = RECONNECT_DELAYS_MS[Math.min(reconnectAttempt, RECONNECT_DELAYS_MS.length - 1)];
                        reconnectAttempt++;
                        mainHandler.removeCallbacks(reconnectRunnable);
                        mainHandler.postDelayed(reconnectRunnable, delay);
                    }
                });
            }

            @Override
            public void onDeviceRevoked(@NonNull PaMobileModels.PaApiException error) {
                mainHandler.post(() -> handleDeviceRevokedOnMain());
            }

            @Override
            public void onLoginRequired(@NonNull PaMobileModels.PaApiException error) {
                mainHandler.post(() -> handleLoginRequiredOnMain());
            }
        });
    }

    private void fetchManagementSnapshot(@Nullable Runnable afterRefresh) {
        if (isDestroyed || !authSession.isLoggedIn()) {
            if (afterRefresh != null) afterRefresh.run();
            return;
        }
        final String userId = authSession.getCurrentAppUserId();
        final String expectedScope = PaDeviceKeyStore.accountScopeKey(userId);
        final String accountCred = authSession.getToken();
        final PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(userId);
        if (binding == null || accountCred == null || accountCred.trim().isEmpty()) {
            if (afterRefresh != null) afterRefresh.run();
            return;
        }

        PaDeviceKeyStore.DeviceSigner signer = keyStore.createAndroidSigner(userId);
        bridgeClient.getManagement(accountCred, binding.deviceId, signer,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.ManagementSnapshot>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.ManagementSnapshot snapshot) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            if (!authSession.isLoggedIn()
                                    || !expectedScope.equals(PaDeviceKeyStore.accountScopeKey(authSession.getCurrentAppUserId()))) {
                                return;
                            }
                            currentManagement = snapshot;
                            PaDeviceKeyStore.DeviceBinding latestBinding = keyStore.getBinding(userId);
                            if (latestBinding != null) {
                                renderConnectedState(latestBinding);
                            }
                            if (activeDispatchSheet != null && activeDispatchSheet.isShowing()) {
                                activeDispatchSheet.refreshProjects(snapshot.projects);
                            }
                            syncManagementPollingState();
                            if (afterRefresh != null) afterRefresh.run();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            if (error instanceof PaMobileModels.PaApiException) {
                                PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
                                if (apiErr.isLoginRequired()) {
                                    handleLoginRequiredOnMain();
                                    return;
                                }
                                if (apiErr.isDeviceSessionRequired()) {
                                    handleDeviceRevokedOnMain();
                                    return;
                                }
                            }
                            syncManagementPollingState();
                            if (afterRefresh != null) afterRefresh.run();
                        });
                    }
                });
    }

    private void handleDeviceRevokedOnMain() {
        if (isDestroyed) return;
        stopManagementPolling();
        stopLiveSync();
        String uid = authSession.getCurrentAppUserId();
        keyStore.clearBinding(uid);
        try {
            keyStore.createAndroidSigner(uid).rotateKey();
        } catch (Exception ignored) {
        }
        clearInMemoryView();
        renderUnpairedState("本机配对已失效或已在电脑端撤销，请重新生成配对码进行绑定");
    }

    private void handleLoginRequiredOnMain() {
        if (isDestroyed) return;
        stopManagementPolling();
        stopLiveSync();
        clearInMemoryView();
        renderLoginRequiredState();
    }

    private void requestEnrollmentTicket() {
        if (isEnrollmentBusy) return;
        if (!authSession.isLoggedIn()) {
            renderLoginRequiredState();
            return;
        }
        String accountCred = authSession.getToken();
        if (accountCred == null || accountCred.trim().isEmpty()) {
            renderLoginRequiredState();
            return;
        }

        isEnrollmentBusy = true;
        tvPairError.setVisibility(View.GONE);
        if (btnEnrollmentTicket != null) {
            btnEnrollmentTicket.setEnabled(false);
            btnEnrollmentTicket.setText("生成中…");
        }

        bridgeClient.createEnrollmentTicket(accountCred, new PaMobileBridgeClient.ApiCallback<PaMobileModels.EnrollmentTicket>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.EnrollmentTicket ticket) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    isEnrollmentBusy = false;
                    if (btnEnrollmentTicket != null) {
                        btnEnrollmentTicket.setEnabled(true);
                        btnEnrollmentTicket.setText("重新获取");
                    }
                    bindEnrollmentTicket(ticket);
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    isEnrollmentBusy = false;
                    if (btnEnrollmentTicket != null) {
                        btnEnrollmentTicket.setEnabled(true);
                        btnEnrollmentTicket.setText("获取登记票据");
                    }
                    if (error instanceof PaMobileModels.PaApiException
                            && ((PaMobileModels.PaApiException) error).isLoginRequired()) {
                        handleLoginRequiredOnMain();
                        return;
                    }
                    String msg = error instanceof PaMobileModels.PaApiException
                            ? ((PaMobileModels.PaApiException) error).userMessage
                            : (error.getMessage() == null ? "生成登记票据失败，请稍后重试" : error.getMessage());
                    showPairError(msg);
                });
            }
        });
    }

    private void bindEnrollmentTicket(@Nullable PaMobileModels.EnrollmentTicket ticket) {
        currentEnrollmentTicket = ticket;
        if (layoutEnrollmentTicketResult == null || tvEnrollmentTicketValue == null || tvEnrollmentTicketHint == null) {
            return;
        }
        if (ticket == null || ticket.ticket.isEmpty()) {
            tvEnrollmentTicketValue.setText("");
            layoutEnrollmentTicketResult.setVisibility(View.GONE);
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        layoutEnrollmentTicketResult.setVisibility(View.VISIBLE);
        tvEnrollmentTicketValue.setText(ticket.ticket);
        tvEnrollmentTicketValue.setTextColor(palette.textPrimary);

        String expDisplay = PaMobileModels.formatDisplayTime(ticket.expiresAt);
        String baseHint = "将该登记票据提交给电脑端个人助手获取配对码，5 分钟内一次有效";
        tvEnrollmentTicketHint.setText(expDisplay.isEmpty() ? baseHint : baseHint + "（有效期至 " + expDisplay + "）");
        tvEnrollmentTicketHint.setTextColor(palette.textSecondary);
    }

    private void copyEnrollmentTicket() {
        String ticketText = currentEnrollmentTicket != null && !currentEnrollmentTicket.ticket.isEmpty()
                ? currentEnrollmentTicket.ticket
                : (tvEnrollmentTicketValue == null || tvEnrollmentTicketValue.getText() == null
                        ? ""
                        : tvEnrollmentTicketValue.getText().toString().trim());
        if (ticketText.isEmpty()) {
            Toast.makeText(activity, "请先获取登记票据", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("PA登记票据", ticketText));
            Toast.makeText(activity, "已复制登记票据，请前往电脑端粘贴换取配对码", Toast.LENGTH_SHORT).show();
        }
    }

    private void submitPairing() {
        if (isPairingBusy) return;
        if (!authSession.isLoggedIn()) {
            renderLoginRequiredState();
            return;
        }
        String code = etPairCode.getText() == null ? "" : etPairCode.getText().toString().trim();
        String label = etDeviceLabel.getText() == null ? "" : etDeviceLabel.getText().toString().trim();
        if (code.isEmpty()) {
            showPairError("请先输入或粘贴电脑端生成的一次性配对码");
            return;
        }
        if (label.isEmpty()) {
            label = PaDeviceKeyStore.defaultDeviceLabel();
            etDeviceLabel.setText(label);
        }

        final String userId = authSession.getCurrentAppUserId();
        final String accountCred = authSession.getToken();
        final String finalLabel = PaMobileModels.truncateUtf8Label(label, 80);
        final PaDeviceKeyStore.DeviceSigner signer = keyStore.createAndroidSigner(userId);

        isPairingBusy = true;
        tvPairError.setVisibility(View.GONE);
        btnPairSubmit.setEnabled(false);
        btnPairSubmit.setText("正在安全配对…");

        bridgeClient.pairDevice(accountCred, code, finalLabel, signer, new PaMobileBridgeClient.ApiCallback<String>() {
            @Override
            public void onSuccess(@NonNull String deviceId) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    isPairingBusy = false;
                    btnPairSubmit.setEnabled(true);
                    btnPairSubmit.setText("确认配对本机");
                    etPairCode.setText("");
                    bindEnrollmentTicket(null);
                    keyStore.saveBinding(userId, deviceId, finalLabel, nowIsoUtc());
                    Toast.makeText(activity, "配对成功，正在连接桌面 PA", Toast.LENGTH_SHORT).show();
                    refreshUiState(true);
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    isPairingBusy = false;
                    btnPairSubmit.setEnabled(true);
                    btnPairSubmit.setText("确认配对本机");
                    if (error instanceof PaMobileModels.PaApiException
                            && PaMobileModels.ERR_ALREADY_PAIRED.equals(((PaMobileModels.PaApiException) error).errorCode)) {
                        try {
                            signer.rotateKey();
                        } catch (Exception ignored) {
                        }
                    }
                    showPairError(error.getMessage() == null ? "配对失败，请核对配对码后重试" : error.getMessage());
                });
            }
        });
    }

    private void showPairError(@NonNull String message) {
        tvPairError.setText(message);
        tvPairError.setVisibility(View.VISIBLE);
        UiMotionHelper.shakeError(etPairCode);
    }

    private void setHeaderDispatchVisible(boolean paired) {
        if (spacerDispatch != null) {
            spacerDispatch.setVisibility(paired ? View.VISIBLE : View.GONE);
        }
        if (btnDispatch != null) {
            btnDispatch.setVisibility(paired ? View.VISIBLE : View.GONE);
        }
    }

    private void renderLoginRequiredState() {
        tvStatusTitle.setText("请先登录巡礼账号");
        tvStatusSubtitle.setText("登录后可将手机与本人桌面个人助手配对");
        updateStatusDot(0xFF94A3B8);
        updateStatusDotPulse(false);
        updateConnectionBadge("未登录", PaMobileModels.PhaseTone.NEUTRAL);
        callbacks.onHeaderBadgeChanged("未登录");
        setHeaderDispatchVisible(false);
        if (layoutCockpitBar != null) {
            layoutCockpitBar.setVisibility(View.GONE);
        }

        cardLoginRequired.setVisibility(View.VISIBLE);
        cardPairing.setVisibility(View.GONE);
        layoutConnectedSection.setVisibility(View.GONE);
    }

    private void renderUnpairedState(@Nullable String errorMessage) {
        String displayName = authSession.getDisplayName();
        tvStatusTitle.setText("尚未配对桌面 PA");
        tvStatusSubtitle.setText("当前账号：" + displayName + " · 绑定后自动同步桌面任务");
        updateStatusDot(0xFFF59E0B);
        updateStatusDotPulse(false);
        updateConnectionBadge("待配对", PaMobileModels.PhaseTone.WAITING);
        callbacks.onHeaderBadgeChanged("待配对");
        setHeaderDispatchVisible(false);
        if (layoutCockpitBar != null) {
            layoutCockpitBar.setVisibility(View.GONE);
        }

        cardLoginRequired.setVisibility(View.GONE);
        cardPairing.setVisibility(View.VISIBLE);
        layoutConnectedSection.setVisibility(View.GONE);

        bindEnrollmentTicket(currentEnrollmentTicket);
        if (errorMessage != null && !errorMessage.trim().isEmpty()) {
            showPairError(errorMessage);
        } else {
            tvPairError.setVisibility(View.GONE);
        }
    }

    private void renderConnectedState(@NonNull PaDeviceKeyStore.DeviceBinding binding) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        cardLoginRequired.setVisibility(View.GONE);
        cardPairing.setVisibility(View.GONE);
        layoutConnectedSection.setVisibility(View.VISIBLE);
        setHeaderDispatchVisible(true);
        if (btnDispatch != null) {
            MyPaCardBinder.stylePrimaryButton(btnDispatch, palette);
        }

        boolean desktopOnline = currentSnapshot.online || (isTestPreviewMode && currentManagement.online);
        String devName = binding.label.isEmpty() ? "本机" : binding.label;
        if (desktopOnline) {
            tvStatusTitle.setText("桌面 PA 在线");
            Long rev = currentSnapshot.revision != null ? currentSnapshot.revision : currentManagement.revision;
            String revPart = rev == null ? "" : " · 版本 #" + rev;
            tvStatusSubtitle.setText("已绑定设备：" + devName + revPart);
            updateStatusDot(0xFF10B981);
            updateStatusDotPulse(true);
            updateConnectionBadge("在线", PaMobileModels.PhaseTone.SUCCESS);
            callbacks.onHeaderBadgeChanged(currentSnapshot.tasks.isEmpty() ? "PA 在线" : currentSnapshot.tasks.size() + " 项任务");
            tvSyncBanner.setText("实时同步中 · 共 " + currentSnapshot.tasks.size() + " 项");
        } else {
            tvStatusTitle.setText("桌面 PA 当前离线");
            tvStatusSubtitle.setText("已绑定设备：" + devName + " · 电脑上线后自动恢复同步，支持发起排队派单");
            updateStatusDot(0xFF94A3B8);
            updateStatusDotPulse(false);
            updateConnectionBadge("离线", PaMobileModels.PhaseTone.NEUTRAL);
            callbacks.onHeaderBadgeChanged("PA 离线");
            tvSyncBanner.setText("桌面离线 · 已清空临时任务视图");
        }

        if (layoutCockpitBar != null) {
            layoutCockpitBar.setVisibility(View.VISIBLE);
            MyPaCockpitHelper.CockpitSummary summary =
                    MyPaCockpitHelper.computeSummary(currentSnapshot, currentManagement);
            bindCockpitSummaryBar(summary, palette);
        }

        renderActionsSection(palette);

        layoutTaskList.removeAllViews();
        if (!desktopOnline) {
            boolean becameVisible = cardEmpty.getVisibility() != View.VISIBLE;
            cardEmpty.setVisibility(View.VISIBLE);
            cardEmpty.setCardElevation(0f);
            cardEmpty.setCardBackgroundColor(palette.surface);
            cardEmpty.setStrokeColor(palette.stroke);
            styleEmptyBadge("✦ 桌面离线", PaMobileModels.PhaseTone.NEUTRAL, palette);
            tvEmptyTitle.setText("桌面 PA 当前离线");
            tvEmptyTitle.setTextColor(palette.textPrimary);
            tvEmptyDesc.setText("为保障内容安全，电脑离线期间不保留旧任务正文。你仍可点击上方「远程派单」发起受控小修排队，电脑上线后核对预览即可确认执行。");
            tvEmptyDesc.setTextColor(palette.textSecondary);
            if (becameVisible) {
                UiMotionHelper.springPopIn(cardEmpty, 0L);
            }
            return;
        }
        if (currentSnapshot.tasks.isEmpty()) {
            boolean becameVisible = cardEmpty.getVisibility() != View.VISIBLE;
            cardEmpty.setVisibility(View.VISIBLE);
            cardEmpty.setCardElevation(0f);
            cardEmpty.setCardBackgroundColor(palette.surface);
            cardEmpty.setStrokeColor(palette.stroke);
            styleEmptyBadge("✦ 实时待命", PaMobileModels.PhaseTone.SUCCESS, palette);
            tvEmptyTitle.setText("桌面端在线，暂无同步任务");
            tvEmptyTitle.setTextColor(palette.textPrimary);
            tvEmptyDesc.setText("在电脑端个人助手选中需要分享到手机的任务，或点击上方「远程派单」发起受控单文件修改后，进度会自动展示在这里。");
            tvEmptyDesc.setTextColor(palette.textSecondary);
            if (becameVisible) {
                UiMotionHelper.springPopIn(cardEmpty, 0L);
            }
            return;
        }

        cardEmpty.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(activity);
        for (PaMobileModels.PaTaskProjection task : currentSnapshot.tasks) {
            View card = inflater.inflate(R.layout.item_my_pa_task_card, layoutTaskList, false);
            cardBinder.bindTaskCard(card, task, currentManagement, palette, desktopOnline);
            layoutTaskList.addView(card);
        }
    }

    private void renderActionsSection(@NonNull AppThemeStyler.Palette palette) {
        if (layoutActionsSection == null || layoutActionsList == null) return;
        layoutActionsList.removeAllViews();
        List<PaMobileModels.MobileActionRecord> actions = currentManagement.actions;
        if (actions.isEmpty()) {
            layoutActionsSection.setVisibility(View.GONE);
            return;
        }

        layoutActionsSection.setVisibility(View.VISIBLE);
        int activeOrWaitingConfirm = 0;
        for (PaMobileModels.MobileActionRecord record : actions) {
            if (record.isInProgress() || record.needsConfirmation() || record.needsReplan()) {
                activeOrWaitingConfirm++;
            }
        }
        if (tvActionsCount != null) {
            tvActionsCount.setText(activeOrWaitingConfirm > 0
                    ? activeOrWaitingConfirm + " 项待处理 / 同步中"
                    : "共 " + actions.size() + " 条记录");
            tvActionsCount.setTextColor(activeOrWaitingConfirm > 0
                    ? MyPaCardBinder.resolveAccentTextColor(palette)
                    : palette.textSecondary);
        }

        LayoutInflater inflater = LayoutInflater.from(activity);
        for (PaMobileModels.MobileActionRecord action : actions) {
            View actionCard = inflater.inflate(R.layout.item_my_pa_action_card, layoutActionsList, false);
            cardBinder.bindActionCard(actionCard, action, palette);
            layoutActionsList.addView(actionCard);
        }
    }

    @Nullable
    private String resolveProjectIdFromAction(@NonNull PaMobileModels.MobileActionRecord action) {
        if (action.preview == null || action.preview.resource.isEmpty()) return null;
        String res = action.preview.resource;
        for (PaMobileModels.AuthorizedProject proj : currentManagement.projects) {
            if (res.contains(proj.id) || (!proj.path.isEmpty() && res.contains(proj.path))) {
                return proj.id;
            }
        }
        return null;
    }

    private void submitTaskAnswer(
            @NonNull PaMobileModels.TaskControlItem control,
            @NonNull PaMobileModels.TaskQuestion question,
            @NonNull String answerText,
            @NonNull String draftKey
    ) {
        SessionCredentials creds = resolveLiveCredentials();
        if (creds == null) return;

        String flightKey = "answer:" + draftKey;
        inFlightActionKeys.add(flightKey);
        rerenderCurrentConnected();

        String reqId = PaMobileBridgeClient.newRequestId();
        bridgeClient.submitAnswerAction(
                creds.accountCred,
                creds.binding.deviceId,
                creds.signer,
                reqId,
                control.taskId,
                control.inputId,
                question.questionId,
                answerText,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.MobileActionRecord record) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            answerDrafts.remove(draftKey);
                            onActionMutationSucceeded(record, "已向电脑端发送回答");
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            handleActionMutationFailure(error);
                        });
                    }
                }
        );
    }

    private void submitTaskApprovalDecision(
            @NonNull PaMobileModels.TaskControlItem control,
            @NonNull PaMobileModels.TaskApproval approval,
            boolean accept,
            @NonNull String flightKey
    ) {
        SessionCredentials creds = resolveLiveCredentials();
        if (creds == null) return;

        inFlightActionKeys.add(flightKey);
        rerenderCurrentConnected();

        String reqId = PaMobileBridgeClient.newRequestId();
        bridgeClient.submitApproveAction(
                creds.accountCred,
                creds.binding.deviceId,
                creds.signer,
                reqId,
                control.taskId,
                control.inputId,
                approval.approvalId,
                approval.previewHash,
                accept,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.MobileActionRecord record) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            onActionMutationSucceeded(record, accept ? "已同意该项额外校验" : "已拒绝该项额外校验");
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            handleActionMutationFailure(error);
                        });
                    }
                }
        );
    }

    private void confirmAndSubmitStop(
            @NonNull PaMobileModels.TaskControlItem control,
            @NonNull String taskTitle
    ) {
        String displayTitle = taskTitle.isEmpty() ? control.taskId : taskTitle;
        MyPaDialogsHelper.showThemedConfirmBottomSheet(
                activity,
                "确认停止任务",
                "确定要通知电脑端停止「" + displayTitle + "」当前正在执行的这一轮输入吗？",
                "确认停止",
                true,
                () -> submitTaskStop(control)
        );
    }

    private void submitTaskStop(@NonNull PaMobileModels.TaskControlItem control) {
        SessionCredentials creds = resolveLiveCredentials();
        if (creds == null) return;

        String flightKey = "stop:" + control.taskId + ":" + control.inputId;
        inFlightActionKeys.add(flightKey);
        rerenderCurrentConnected();

        String reqId = PaMobileBridgeClient.newRequestId();
        bridgeClient.submitStopAction(
                creds.accountCred,
                creds.binding.deviceId,
                creds.signer,
                reqId,
                control.taskId,
                control.inputId,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.MobileActionRecord record) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            onActionMutationSucceeded(record, "已向电脑端发送停止请求");
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            handleActionMutationFailure(error);
                        });
                    }
                }
        );
    }

    private void submitConfirmDispatchPreview(@NonNull PaMobileModels.MobileActionRecord action) {
        if (action.previewHash == null || action.previewHash.trim().isEmpty()) {
            showManagementNotice("当前预览缺少校验摘要，请先刷新状态", true);
            return;
        }
        SessionCredentials creds = resolveLiveCredentials();
        if (creds == null) return;

        String flightKey = "confirm:" + action.requestId;
        inFlightActionKeys.add(flightKey);
        rerenderCurrentConnected();

        bridgeClient.confirmAction(
                creds.accountCred,
                creds.binding.deviceId,
                creds.signer,
                action.requestId,
                action.previewHash,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.MobileActionRecord updated) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            onActionMutationSucceeded(updated, "已确认预览，正在提交给电脑端执行");
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed) return;
                            inFlightActionKeys.remove(flightKey);
                            handleActionMutationFailure(error);
                        });
                    }
                }
        );
    }

    private void onActionMutationSucceeded(
            @NonNull PaMobileModels.MobileActionRecord record,
            @NonNull String feedbackText
    ) {
        upsertActionRecordInMemory(record);
        showManagementNotice(feedbackText, false);
        rerenderCurrentConnected();
        restartManagementPollingImmediate();
        fetchManagementSnapshot(null);
    }

    private void handleActionMutationFailure(@NonNull Exception error) {
        if (error instanceof PaMobileModels.PaApiException) {
            PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
            if (apiErr.isLoginRequired()) {
                handleLoginRequiredOnMain();
                return;
            }
            if (apiErr.isDeviceSessionRequired()) {
                handleDeviceRevokedOnMain();
                return;
            }
            if (apiErr.isConflict()
                    || apiErr.isPreviewChanged()
                    || apiErr.isControlNotCurrent()
                    || apiErr.isProjectScopeChanged()
                    || apiErr.isRequestIdConflict()) {
                showManagementNotice(apiErr.userMessage, true);
                Toast.makeText(activity, apiErr.userMessage, Toast.LENGTH_SHORT).show();
                rerenderCurrentConnected();
                fetchManagementSnapshot(null);
                return;
            }
            showManagementNotice(apiErr.userMessage, true);
            Toast.makeText(activity, apiErr.userMessage, Toast.LENGTH_SHORT).show();
            rerenderCurrentConnected();
            return;
        }
        String msg = error.getMessage() == null ? "操作未能完成，请稍后重试" : error.getMessage();
        showManagementNotice(msg, true);
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
        rerenderCurrentConnected();
    }

    private void upsertActionRecordInMemory(@NonNull PaMobileModels.MobileActionRecord updated) {
        List<PaMobileModels.MobileActionRecord> next = new ArrayList<>();
        boolean replaced = false;
        for (PaMobileModels.MobileActionRecord existing : currentManagement.actions) {
            if (existing.requestId.equals(updated.requestId)) {
                next.add(updated);
                replaced = true;
            } else {
                next.add(existing);
            }
        }
        if (!replaced) {
            next.add(0, updated);
        }
        currentManagement = new PaMobileModels.ManagementSnapshot(
                currentManagement.online,
                currentManagement.projects,
                currentManagement.tasks,
                next,
                currentManagement.revision,
                currentManagement.epoch,
                currentManagement.observedAt
        );
    }

    private void rerenderCurrentConnected() {
        if (isTestPreviewMode && !hasLiveAccountAndBinding()) {
            renderConnectedState(syntheticTestBinding());
            return;
        }
        if (!authSession.isLoggedIn()) return;
        PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(authSession.getCurrentAppUserId());
        if (binding != null) {
            renderConnectedState(binding);
        }
    }

    private void showManagementNotice(@NonNull String message, boolean isWarning) {
        if (tvManagementNotice == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        tvManagementNotice.setVisibility(View.VISIBLE);
        tvManagementNotice.setText(message);
        if (isWarning) {
            MyPaCardBinder.styleWarningBox(activity, tvManagementNotice, palette);
            tvManagementNotice.setTextColor(palette.isDark ? 0xFFFECACA : 0xFFB91C1C);
        } else {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(14));
            gd.setColor(palette.softPrimaryBg);
            gd.setStroke(Math.max(1, dp(1)), palette.stroke);
            tvManagementNotice.setBackground(gd);
            tvManagementNotice.setTextColor(palette.textPrimary);
        }
    }

    private void hideManagementNotice() {
        if (tvManagementNotice != null) {
            tvManagementNotice.setVisibility(View.GONE);
            tvManagementNotice.setText("");
        }
    }

    public void openDispatchBottomSheet(@Nullable String preferredProjectId) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (activeDispatchSheet != null && activeDispatchSheet.isShowing()) {
            activeDispatchSheet.dismiss();
        }
        activeDispatchSheet = MyPaDialogsHelper.openDispatchBottomSheet(
                activity,
                mainHandler,
                bridgeClient,
                currentManagement.projects,
                preferredProjectId,
                new MyPaDialogsHelper.DispatchCallbacks() {
                    @Override
                    public boolean isDestroyed() {
                        return isDestroyed;
                    }

                    @Nullable
                    @Override
                    public SessionCredentials resolveLiveCredentials() {
                        return MyPaWorkspaceController.this.resolveLiveCredentials();
                    }

                    @Override
                    public void onDispatchSucceeded(
                            @NonNull PaMobileModels.MobileActionRecord record,
                            @NonNull String feedbackText
                    ) {
                        onActionMutationSucceeded(record, feedbackText);
                    }

                    @Override
                    public void onLoginRequired() {
                        handleLoginRequiredOnMain();
                    }

                    @Override
                    public void onDeviceRevoked() {
                        handleDeviceRevokedOnMain();
                    }

                    @Override
                    public void onManagementNotice(@NonNull String message, boolean isWarning) {
                        showManagementNotice(message, isWarning);
                    }

                    @Override
                    public void onRefreshManagementRequested() {
                        fetchManagementSnapshot(null);
                    }

                    @Override
                    public void onDismissed(@NonNull MyPaDialogsHelper.DispatchSheetHolder holder) {
                        if (activeDispatchSheet == holder) {
                            activeDispatchSheet = null;
                        }
                    }
                }
        );
    }

    static final class SessionCredentials {
        @NonNull final String accountCred;
        @NonNull final PaDeviceKeyStore.DeviceBinding binding;
        @NonNull final PaDeviceKeyStore.DeviceSigner signer;

        SessionCredentials(
                @NonNull String accountCred,
                @NonNull PaDeviceKeyStore.DeviceBinding binding,
                @NonNull PaDeviceKeyStore.DeviceSigner signer
        ) {
            this.accountCred = accountCred;
            this.binding = binding;
            this.signer = signer;
        }
    }

    @Nullable
    private SessionCredentials resolveLiveCredentials() {
        if (!authSession.isLoggedIn()) {
            if (!isTestPreviewMode) {
                renderLoginRequiredState();
            }
            return null;
        }
        String userId = authSession.getCurrentAppUserId();
        String accountCred = authSession.getToken();
        PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(userId);
        if (binding == null || accountCred == null || accountCred.trim().isEmpty()) {
            if (!isTestPreviewMode) {
                refreshUiState(false);
            }
            return null;
        }
        return new SessionCredentials(accountCred, binding, keyStore.createAndroidSigner(userId));
    }

    private void openTaskDetailById(@NonNull String taskId) {
        for (PaMobileModels.PaTaskProjection task : currentSnapshot.tasks) {
            if (taskId.equals(task.id)) {
                showTaskDetailSheet(task);
                return;
            }
        }
        PaMobileModels.PaTaskProjection cached = cachedTaskDetails.get(taskId);
        if (cached != null) {
            showTaskDetailSheet(cached);
            return;
        }
        PaMobileModels.PaTaskProjection placeholder = new PaMobileModels.PaTaskProjection(
                taskId,
                "远程派单关联任务",
                PaMobileModels.PHASE_RUNNING,
                nowIsoUtc(),
                false,
                null
        );
        showTaskDetailSheet(placeholder);
    }

    private void showTaskDetailSheet(@NonNull PaMobileModels.PaTaskProjection task) {
        MyPaDialogsHelper.showTaskDetailSheet(
                activity,
                mainHandler,
                authSession,
                keyStore,
                bridgeClient,
                task,
                isTestPreviewMode,
                currentSnapshot.online,
                cachedTaskDetails,
                () -> isDestroyed
        );
    }

    // -------------------------------------------------------------------------
    // Offline-previewable instrumentation test seam helpers
    // -------------------------------------------------------------------------

    public void renderManagementSnapshotForTest(@NonNull PaMobileModels.ManagementSnapshot managementSnapshot) {
        List<PaMobileModels.PaTaskProjection> mergedTasks = new ArrayList<>(currentSnapshot.tasks);
        if (managementSnapshot.online) {
            Set<String> existingIds = new HashSet<>();
            for (PaMobileModels.PaTaskProjection t : mergedTasks) {
                existingIds.add(t.id);
            }
            for (PaMobileModels.TaskControlItem tc : managementSnapshot.tasks) {
                if (!existingIds.contains(tc.taskId)) {
                    mergedTasks.add(new PaMobileModels.PaTaskProjection(
                            tc.taskId,
                            "桌面任务 " + tc.taskId,
                            PaMobileModels.PHASE_RUNNING,
                            managementSnapshot.observedAt,
                            false,
                            null
                    ));
                    existingIds.add(tc.taskId);
                }
            }
        } else {
            mergedTasks.clear();
        }
        PaMobileModels.PaTasksSnapshot synthesizedTasks = new PaMobileModels.PaTasksSnapshot(
                managementSnapshot.online,
                managementSnapshot.revision,
                mergedTasks
        );
        renderTasksAndManagementForTest(synthesizedTasks, managementSnapshot);
    }

    public void renderTasksAndManagementForTest(
            @NonNull PaMobileModels.PaTasksSnapshot tasksSnapshot,
            @NonNull PaMobileModels.ManagementSnapshot managementSnapshot
    ) {
        stopLiveSync();
        isTestPreviewMode = true;
        currentSnapshot = tasksSnapshot;
        currentManagement = managementSnapshot;
        if (!tasksSnapshot.online) {
            cachedTaskDetails.clear();
        } else {
            for (PaMobileModels.PaTaskProjection t : tasksSnapshot.tasks) {
                if (t.result != null) {
                    cachedTaskDetails.put(t.id, t);
                }
            }
        }
        PaDeviceKeyStore.DeviceBinding binding = authSession.isLoggedIn()
                ? keyStore.getBinding(authSession.getCurrentAppUserId())
                : null;
        renderConnectedState(binding != null ? binding : syntheticTestBinding());
        syncManagementPollingState();
    }

    public void renderEnrollmentTicketForTest(@Nullable PaMobileModels.EnrollmentTicket ticket) {
        stopManagementPolling();
        stopLiveSync();
        isTestPreviewMode = true;
        currentEnrollmentTicket = ticket;
        renderUnpairedState(null);
    }

    public boolean isManagementPollingActiveForTest() {
        return isManagementPollingScheduled;
    }

    public static void showDeviceManagementSheet(
            @NonNull Activity activity,
            @NonNull PaDeviceKeyStore keyStore,
            @NonNull PaMobileBridgeClient bridgeClient,
            @NonNull TourAuthSession authSession,
            @Nullable Runnable onChanged
    ) {
        MyPaDialogsHelper.showDeviceManagementSheet(activity, keyStore, bridgeClient, authSession, onChanged);
    }

    private void bindCockpitSummaryBar(
            @NonNull MyPaCockpitHelper.CockpitSummary summary,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (tvKpiActiveCount != null) {
            tvKpiActiveCount.setText(String.valueOf(summary.activeTaskCount));
        }
        if (tvKpiAttentionCount != null) {
            tvKpiAttentionCount.setText(String.valueOf(summary.attentionCount));
        }
        if (tvKpiQueuedCount != null) {
            tvKpiQueuedCount.setText(String.valueOf(summary.queuedActionCount));
        }
        if (tileKpiActive != null && tvKpiActiveCount != null && tvKpiActiveLabel != null) {
            styleCockpitTileNormal(tileKpiActive, tvKpiActiveCount, tvKpiActiveLabel, summary.activeTaskCount > 0, palette);
        }
        if (tileKpiAttention != null && tvKpiAttentionCount != null && tvKpiAttentionLabel != null) {
            if (summary.hasAttention()) {
                styleCockpitTileAmber(tileKpiAttention, tvKpiAttentionCount, tvKpiAttentionLabel, palette);
            } else {
                styleCockpitTileNormal(tileKpiAttention, tvKpiAttentionCount, tvKpiAttentionLabel, false, palette);
            }
        }
        if (tileKpiQueued != null && tvKpiQueuedCount != null && tvKpiQueuedLabel != null) {
            styleCockpitTileNormal(tileKpiQueued, tvKpiQueuedCount, tvKpiQueuedLabel, summary.queuedActionCount > 0, palette);
        }
    }

    private void styleCockpitTileNormal(
            @NonNull View tile,
            @NonNull TextView tvCount,
            @NonNull TextView tvLabel,
            boolean emphasizeCount,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(1)), palette.stroke);
        tile.setBackground(bg);
        tvCount.setTextColor(emphasizeCount
                ? MyPaCardBinder.resolveAccentTextColor(palette)
                : palette.textSecondary);
        tvLabel.setTextColor(palette.textSecondary);
    }

    private void styleCockpitTileAmber(
            @NonNull View tile,
            @NonNull TextView tvCount,
            @NonNull TextView tvLabel,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int bgColor = palette.isDark ? 0xFF2B2112 : 0xFFFFF7E6;
        int strokeColor = MyPaCardBinder.resolveAmberStrokeColor(palette);
        int textColor = MyPaCardBinder.resolveToneColor(PaMobileModels.PhaseTone.WAITING, palette);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        tile.setBackground(bg);
        tvCount.setTextColor(textColor);
        tvLabel.setTextColor(textColor);
    }

    @Nullable
    private View resolveTasksScrollTarget() {
        if (layoutTasksHeader != null && layoutTasksHeader.getVisibility() == View.VISIBLE) {
            return layoutTasksHeader;
        }
        return layoutTaskList;
    }

    @Nullable
    private View resolveAttentionScrollTarget() {
        boolean hasActionAttention = false;
        for (PaMobileModels.MobileActionRecord record : currentManagement.actions) {
            if (record.needsConfirmation() || record.needsReplan()) {
                hasActionAttention = true;
                break;
            }
        }
        if (hasActionAttention
                && layoutActionsSection != null
                && layoutActionsSection.getVisibility() == View.VISIBLE) {
            return layoutActionsSection;
        }
        if (layoutTaskList != null && layoutTaskList.getChildCount() > 0) {
            return resolveTasksScrollTarget();
        }
        if (layoutActionsSection != null && layoutActionsSection.getVisibility() == View.VISIBLE) {
            return layoutActionsSection;
        }
        return resolveTasksScrollTarget();
    }

    @Nullable
    private View resolveQueuedScrollTarget() {
        if (layoutActionsSection != null && layoutActionsSection.getVisibility() == View.VISIBLE) {
            return layoutActionsSection;
        }
        return resolveTasksScrollTarget();
    }

    private void smoothScrollToSection(@Nullable View target) {
        if (scrollWorkspace == null || target == null || target.getVisibility() != View.VISIBLE) {
            return;
        }
        View scrollChild = scrollWorkspace.getChildCount() > 0 ? scrollWorkspace.getChildAt(0) : null;
        if (scrollChild == null) {
            return;
        }
        int offsetY = 0;
        View cursor = target;
        while (cursor != null && cursor != scrollChild) {
            offsetY += cursor.getTop();
            if (!(cursor.getParent() instanceof View)) {
                break;
            }
            cursor = (View) cursor.getParent();
        }
        if (cursor == scrollChild) {
            scrollWorkspace.smoothScrollTo(0, Math.max(0, offsetY - dp(8)));
        }
    }

    private void updateStatusDotPulse(boolean shouldPulse) {
        statusDotShouldPulse = shouldPulse;
        if (viewStatusDot == null) {
            return;
        }
        boolean canAnimate = shouldPulse
                && isVisible
                && isResumed
                && !isDestroyed
                && viewStatusDot.isAttachedToWindow()
                && areAnimatorsEnabled();
        if (!canAnimate) {
            stopStatusDotPulse();
            return;
        }
        if (statusDotPulseAnimator != null && statusDotPulseAnimator.isRunning()) {
            return;
        }
        stopStatusDotPulse();
        ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(
                viewStatusDot,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.38f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.22f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.22f)
        );
        pulse.setDuration(1100L);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.setInterpolator(new AccelerateDecelerateInterpolator());
        statusDotPulseAnimator = pulse;
        pulse.start();
    }

    private void stopStatusDotPulse() {
        if (statusDotPulseAnimator != null) {
            statusDotPulseAnimator.cancel();
            statusDotPulseAnimator = null;
        }
        if (viewStatusDot != null) {
            viewStatusDot.setAlpha(1f);
            viewStatusDot.setScaleX(1f);
            viewStatusDot.setScaleY(1f);
        }
    }

    private static boolean areAnimatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private void styleEmptyBadge(
            @NonNull String text,
            @NonNull PaMobileModels.PhaseTone tone,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (tvEmptyBadge == null) {
            return;
        }
        MyPaCardBinder.styleStatusPill(activity, tvEmptyBadge, text, tone, palette);
    }

    private void updateStatusDot(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        viewStatusDot.setBackground(gd);
    }

    private void updateConnectionBadge(@NonNull String text, @NonNull PaMobileModels.PhaseTone tone) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        MyPaCardBinder.styleStatusPill(activity, tvConnectionBadge, text, tone, palette);
    }

    @NonNull
    private static String nowIsoUtc() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private int dp(int value) {
        return MyPaCardBinder.dp(activity, value);
    }
}
