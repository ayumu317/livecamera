package com.example.livecamera;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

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
    @Nullable private DispatchSheetHolder activeDispatchSheet;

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
        if (activeDispatchSheet != null && activeDispatchSheet.dialog.isShowing()) {
            activeDispatchSheet.dialog.dismiss();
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
        styleNeutralOutlinedButton(btnRefresh, palette);
        styleNeutralOutlinedButton(btnDevices, palette);
        if (btnDispatch != null) {
            stylePrimaryButton(btnDispatch, palette);
        }
        if (layoutEnrollmentBox != null) {
            styleInsetBox(layoutEnrollmentBox, palette);
        }
        if (btnEnrollmentTicket != null) {
            styleOutlinedButton(btnEnrollmentTicket, palette);
        }
        if (btnCopyTicket != null) {
            styleNeutralOutlinedButton(btnCopyTicket, palette);
        }
        stylePrimaryButton(btnPairSubmit, palette);
        stylePrimaryButton(btnGoLogin, palette);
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
                            if (activeDispatchSheet != null && activeDispatchSheet.dialog.isShowing()) {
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
            stylePrimaryButton(btnDispatch, palette);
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
            bindTaskCard(card, task, palette, desktopOnline);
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
                    ? resolveAccentTextColor(palette)
                    : palette.textSecondary);
        }

        LayoutInflater inflater = LayoutInflater.from(activity);
        for (PaMobileModels.MobileActionRecord action : actions) {
            View actionCard = inflater.inflate(R.layout.item_my_pa_action_card, layoutActionsList, false);
            bindActionCard(actionCard, action, palette);
            layoutActionsList.addView(actionCard);
        }
    }

    private void bindActionCard(
            @NonNull View cardView,
            @NonNull PaMobileModels.MobileActionRecord action,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (cardView instanceof MaterialCardView) {
            MaterialCardView mcv = (MaterialCardView) cardView;
            mcv.setCardElevation(0f);
            mcv.setCardBackgroundColor(palette.surface);
            mcv.setStrokeWidth(Math.max(1, dp(1)));
            mcv.setStrokeColor(action.needsReplan() ? 0x88DC2626 : palette.stroke);
        }

        TextView tvTitle = cardView.findViewById(R.id.tvPaActionTitle);
        TextView tvStageBadge = cardView.findViewById(R.id.tvPaActionStageBadge);
        TextView tvSummary = cardView.findViewById(R.id.tvPaActionSummary);
        View layoutTimelineStrip = cardView.findViewById(R.id.layoutPaActionTimelineStrip);
        View viewTimelineDot = cardView.findViewById(R.id.viewPaActionTimelineDot);
        TextView tvTimelinePill = cardView.findViewById(R.id.tvPaActionTimelinePill);
        TextView tvTimelineHint = cardView.findViewById(R.id.tvPaActionTimelineHint);
        View layoutStepper = cardView.findViewById(R.id.layoutPaActionStepper);
        View step1 = cardView.findViewById(R.id.viewPaActionStep1);
        View step2 = cardView.findViewById(R.id.viewPaActionStep2);
        View step3 = cardView.findViewById(R.id.viewPaActionStep3);
        TextView tvStep1 = cardView.findViewById(R.id.tvPaActionStep1Label);
        TextView tvStep2 = cardView.findViewById(R.id.tvPaActionStep2Label);
        TextView tvStep3 = cardView.findViewById(R.id.tvPaActionStep3Label);

        View layoutPreviewBox = cardView.findViewById(R.id.layoutPaActionPreviewBox);
        TextView tvPreviewHeader = cardView.findViewById(R.id.tvPaActionPreviewHeader);
        TextView tvPreviewBadge = cardView.findViewById(R.id.tvPaActionPreviewBadge);
        TextView tvPreviewAction = cardView.findViewById(R.id.tvPaActionPreviewAction);
        TextView tvPreviewResource = cardView.findViewById(R.id.tvPaActionPreviewResource);
        TextView tvPreviewCommand = cardView.findViewById(R.id.tvPaActionPreviewCommand);
        TextView tvPreviewImpact = cardView.findViewById(R.id.tvPaActionPreviewImpact);
        TextView tvPreviewBaseline = cardView.findViewById(R.id.tvPaActionPreviewBaseline);
        TextView tvPreviewCommit = cardView.findViewById(R.id.tvPaActionPreviewCommit);
        MaterialButton btnConfirm = cardView.findViewById(R.id.btnPaActionConfirm);

        View layoutReplanBox = cardView.findViewById(R.id.layoutPaActionReplanBox);
        TextView tvReplanTitle = cardView.findViewById(R.id.tvPaActionReplanTitle);
        TextView tvReplanReason = cardView.findViewById(R.id.tvPaActionReplanReason);
        TextView tvOldBaseline = cardView.findViewById(R.id.tvPaActionOldBaseline);
        TextView tvNewBaseline = cardView.findViewById(R.id.tvPaActionNewBaseline);
        TextView tvBaselineDiff = cardView.findViewById(R.id.tvPaActionBaselineDiff);
        MaterialButton btnReplan = cardView.findViewById(R.id.btnPaActionReplan);

        View layoutReceiptBox = cardView.findViewById(R.id.layoutPaActionReceiptBox);
        TextView tvReceipt = cardView.findViewById(R.id.tvPaActionReceipt);
        MaterialButton btnViewTask = cardView.findViewById(R.id.btnPaActionViewTask);

        TextView tvReason = cardView.findViewById(R.id.tvPaActionReason);
        TextView tvTime = cardView.findViewById(R.id.tvPaActionTime);

        tvTitle.setText(describeActionKind(action.kind));
        tvTitle.setTextColor(palette.textPrimary);

        PaMobileModels.PhaseTone tone = action.stageTone();
        int toneColor = resolveToneColor(tone, palette);
        int toneBg = resolveToneBg(tone, palette);
        tvStageBadge.setText(action.stageLabel());
        tvStageBadge.setTextColor(toneColor);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(99));
        pillBg.setColor(toneBg);
        tvStageBadge.setBackground(pillBg);

        tvSummary.setText(describeActionSummary(action));
        tvSummary.setTextColor(palette.textSecondary);

        MyPaCockpitHelper.StageProgress actionProgress = MyPaCockpitHelper.resolveActionStage(action);
        bindStageStrip(
                layoutTimelineStrip,
                viewTimelineDot,
                tvTimelinePill,
                tvTimelineHint,
                actionProgress,
                palette
        );

        boolean isDispatch = PaMobileModels.ACTION_KIND_DISPATCH.equals(action.kind);
        if (isDispatch) {
            layoutStepper.setVisibility(View.VISIBLE);
            tvStep1.setText("等待电脑");
            tvStep2.setText("请重新确认");
            tvStep3.setText("已经应用");

            int idleBar = palette.stroke;
            String st = action.status.trim();
            if (PaMobileModels.ACTION_STATUS_APPLIED.equals(st)) {
                int doneColor = resolveToneColor(PaMobileModels.PhaseTone.SUCCESS, palette);
                applyStepBar(step1, doneColor);
                applyStepBar(step2, doneColor);
                applyStepBar(step3, doneColor);
                styleStepLabel(tvStep1, palette.textSecondary, false);
                styleStepLabel(tvStep2, palette.textSecondary, false);
                styleStepLabel(tvStep3, doneColor, true);
            } else if (PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION.equals(st)
                    || PaMobileModels.ACTION_STATUS_READY.equals(st)
                    || PaMobileModels.ACTION_STATUS_APPLYING.equals(st)) {
                applyStepBar(step1, toneColor);
                applyStepBar(step2, toneColor);
                applyStepBar(step3, idleBar);
                styleStepLabel(tvStep1, palette.textSecondary, false);
                styleStepLabel(tvStep2, toneColor, true);
                styleStepLabel(tvStep3, palette.textSecondary, false);
            } else if (PaMobileModels.ACTION_STATUS_WAITING_PC.equals(st)) {
                applyStepBar(step1, toneColor);
                applyStepBar(step2, idleBar);
                applyStepBar(step3, idleBar);
                styleStepLabel(tvStep1, toneColor, true);
                styleStepLabel(tvStep2, palette.textSecondary, false);
                styleStepLabel(tvStep3, palette.textSecondary, false);
            } else {
                applyStepBar(step1, toneColor);
                applyStepBar(step2, idleBar);
                applyStepBar(step3, idleBar);
                styleStepLabel(tvStep1, palette.textSecondary, false);
                styleStepLabel(tvStep2, palette.textSecondary, false);
                styleStepLabel(tvStep3, palette.textSecondary, false);
            }
        } else {
            layoutStepper.setVisibility(View.GONE);
        }

        if (action.needsConfirmation()) {
            layoutPreviewBox.setVisibility(View.VISIBLE);
            styleInsetBox(layoutPreviewBox, palette);
            tvPreviewHeader.setTextColor(resolveAccentTextColor(palette));
            if (tvPreviewBadge != null) {
                styleStatusPill(tvPreviewBadge, "待确认", PaMobileModels.PhaseTone.WAITING, palette);
            }
            bindActionPreviewFields(
                    action.preview,
                    tvPreviewAction,
                    tvPreviewResource,
                    tvPreviewCommand,
                    tvPreviewImpact,
                    tvPreviewBaseline,
                    tvPreviewCommit,
                    palette
            );
            boolean busy = inFlightActionKeys.contains("confirm:" + action.requestId);
            boolean hasHash = action.previewHash != null && !action.previewHash.trim().isEmpty();
            stylePrimaryButton(btnConfirm, palette);
            btnConfirm.setEnabled(!busy && hasHash);
            btnConfirm.setText(busy ? "正在确认…" : "核对预览并确认执行");
            UiMotionHelper.attachSpringPress(btnConfirm);
            btnConfirm.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                submitConfirmDispatchPreview(action);
            });
        } else {
            layoutPreviewBox.setVisibility(View.GONE);
        }

        if (action.needsReplan()) {
            layoutReplanBox.setVisibility(View.VISIBLE);
            styleWarningBox(layoutReplanBox, palette);
            int dangerFg = palette.isDark ? 0xFFFCA5A5 : 0xFFDC2626;
            tvReplanTitle.setTextColor(dangerFg);
            String friendly = action.friendlyReason();
            tvReplanReason.setText(friendly.isEmpty()
                    ? "电脑端项目基线或选定文件已发生变化，原请求已安全中止，请刷新后重新选择范围。"
                    : friendly);
            tvReplanReason.setTextColor(palette.textPrimary);

            tvOldBaseline.setText("旧基线：" + formatBaselineForDisplay(action.oldBaseline));
            tvOldBaseline.setTextColor(palette.textSecondary);
            tvNewBaseline.setText("新基线：" + formatBaselineForDisplay(action.newBaseline));
            tvNewBaseline.setTextColor(palette.textPrimary);

            if (action.baselineDiff != null && !action.baselineDiff.trim().isEmpty()) {
                tvBaselineDiff.setVisibility(View.VISIBLE);
                tvBaselineDiff.setText(action.baselineDiff.trim());
                tvBaselineDiff.setTextColor(palette.textSecondary);
            } else {
                tvBaselineDiff.setVisibility(View.GONE);
            }

            styleOutlinedButton(btnReplan, palette);
            UiMotionHelper.attachSpringPress(btnReplan);
            btnReplan.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                String preferredProjectId = resolveProjectIdFromAction(action);
                fetchManagementSnapshot(null);
                openDispatchBottomSheet(preferredProjectId);
            });
        } else {
            layoutReplanBox.setVisibility(View.GONE);
        }

        if (PaMobileModels.ACTION_STATUS_APPLIED.equals(action.status)) {
            layoutReceiptBox.setVisibility(View.VISIBLE);
            styleInsetBox(layoutReceiptBox, palette);
            String receiptMsg = action.receipt != null
                    ? action.receipt.displayMessage()
                    : "电脑端已接收本次操作";
            tvReceipt.setText(receiptMsg + "\n提示：最终人工验收与确认交付仍在电脑端完成。");
            tvReceipt.setTextColor(palette.textPrimary);

            String receiptTaskId = action.receipt == null || action.receipt.taskId == null
                    ? ""
                    : action.receipt.taskId.trim();
            if (!receiptTaskId.isEmpty()) {
                btnViewTask.setVisibility(View.VISIBLE);
                styleOutlinedButton(btnViewTask, palette);
                UiMotionHelper.attachSpringPress(btnViewTask);
                btnViewTask.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    openTaskDetailById(receiptTaskId);
                });
            } else {
                btnViewTask.setVisibility(View.GONE);
            }
        } else {
            layoutReceiptBox.setVisibility(View.GONE);
        }

        if (!action.needsReplan() && (PaMobileModels.ACTION_STATUS_EXPIRED.equals(action.status)
                || PaMobileModels.ACTION_STATUS_REVOKED.equals(action.status)
                || PaMobileModels.ACTION_STATUS_REJECTED.equals(action.status))) {
            tvReason.setVisibility(View.VISIBLE);
            String reasonText = action.friendlyReason();
            tvReason.setText(reasonText.isEmpty() ? defaultTerminalReason(action.status) : reasonText);
            tvReason.setTextColor(palette.textSecondary);
        } else {
            tvReason.setVisibility(View.GONE);
        }

        String updatedStr = PaMobileModels.formatDisplayTime(
                action.updatedAt.isEmpty() ? action.createdAt : action.updatedAt
        );
        String expStr = (action.isInProgress() || action.needsConfirmation())
                ? PaMobileModels.formatDisplayTime(action.expiresAt)
                : "";
        StringBuilder timeBuilder = new StringBuilder();
        if (!updatedStr.isEmpty()) {
            timeBuilder.append("更新于 ").append(updatedStr);
        }
        if (!expStr.isEmpty()) {
            if (timeBuilder.length() > 0) timeBuilder.append(" · ");
            timeBuilder.append("有效至 ").append(expStr);
        }
        if (timeBuilder.length() == 0) {
            tvTime.setVisibility(View.GONE);
        } else {
            tvTime.setVisibility(View.VISIBLE);
            tvTime.setText(timeBuilder.toString());
            tvTime.setTextColor(palette.textSecondary);
        }
    }

    private void styleStepLabel(@NonNull TextView tv, int color, boolean bold) {
        tv.setTextColor(color);
        tv.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    @NonNull
    private static String describeActionKind(@NonNull String kind) {
        switch (kind) {
            case PaMobileModels.ACTION_KIND_DISPATCH:
                return "远程受控派单";
            case PaMobileModels.ACTION_KIND_ANSWER:
                return "任务提问回答";
            case PaMobileModels.ACTION_KIND_APPROVE:
                return "额外校验审批";
            case PaMobileModels.ACTION_KIND_STOP:
                return "停止任务请求";
            default:
                return "移动控制请求";
        }
    }

    @NonNull
    private static String describeActionSummary(@NonNull PaMobileModels.MobileActionRecord action) {
        String st = action.status.trim();
        switch (st) {
            case PaMobileModels.ACTION_STATUS_WAITING_PC:
                return "已在安全通道排队（最多保留 30 分钟），等待电脑上线核对范围与生成预览，尚未派单执行";
            case PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION:
                return "电脑端已核对项目范围并生成受控预览，请核对下方预览并确认后才会正式创建任务";
            case PaMobileModels.ACTION_STATUS_READY:
            case PaMobileModels.ACTION_STATUS_APPLYING:
                return "已收到确认信息，正在交给电脑端接收并执行";
            case PaMobileModels.ACTION_STATUS_APPLIED:
                return "电脑端已接收该请求，点击下方可查看关联任务只读详情";
            case PaMobileModels.ACTION_STATUS_NEEDS_REPLAN:
                return "电脑端检测到原仓库基线或目标文件已变化，原请求未执行";
            case PaMobileModels.ACTION_STATUS_EXPIRED:
                return "等待超时未完成确认或接收，本次请求已自动过期";
            case PaMobileModels.ACTION_STATUS_REVOKED:
                return "设备配对授权已撤销，未执行的排队请求已失效";
            case PaMobileModels.ACTION_STATUS_REJECTED:
                return "电脑端未能接受本次请求";
            default:
                return "正在同步最新动作状态…";
        }
    }

    @NonNull
    private static String defaultTerminalReason(@NonNull String status) {
        switch (status) {
            case PaMobileModels.ACTION_STATUS_EXPIRED:
                return "该操作等待超时已过期，请重新发起";
            case PaMobileModels.ACTION_STATUS_REVOKED:
                return "设备授权已被撤销，请重新配对后再操作";
            case PaMobileModels.ACTION_STATUS_REJECTED:
                return "电脑端未能接受该操作，请回电脑查看任务状态";
            default:
                return "该操作已结束";
        }
    }

    @NonNull
    private static String formatBaselineForDisplay(@Nullable String rawBaseline) {
        if (rawBaseline == null || rawBaseline.trim().isEmpty()) {
            return "未记录";
        }
        String clean = rawBaseline.trim();
        if (clean.length() > 10) {
            return PaMobileModels.shortCommitHash(clean) + " (" + clean + ")";
        }
        return clean;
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

    private void bindActionPreviewFields(
            @Nullable PaMobileModels.ActionPreview preview,
            @NonNull TextView tvAction,
            @NonNull TextView tvResource,
            @NonNull TextView tvCommand,
            @NonNull TextView tvImpact,
            @NonNull TextView tvBaseline,
            @NonNull TextView tvCommit,
            @NonNull AppThemeStyler.Palette palette
    ) {
        String actText = preview == null || preview.action.isEmpty() ? "受控操作" : preview.action;
        String resText = preview == null || preview.resource.isEmpty() ? "当前授权范围" : preview.resource;
        String cmdText = preview == null || preview.command.isEmpty() ? "桌面端受控校验" : preview.command;
        String impText = preview == null || preview.impact.isEmpty() ? "仅在授权范围内执行" : preview.impact;
        String baseText = preview == null || preview.baseline == null || preview.baseline.trim().isEmpty()
                ? "当前工作区基线"
                : formatBaselineForDisplay(preview.baseline);
        boolean commitAllowed = preview != null && preview.localCommit;

        tvAction.setText("执行动作：" + actText);
        tvAction.setTextColor(palette.textPrimary);

        tvResource.setText("目标范围：" + resText);
        tvResource.setTextColor(palette.textPrimary);

        tvCommand.setText("校验指令：" + cmdText);
        tvCommand.setTextColor(palette.textSecondary);

        tvImpact.setText("变更影响：" + impText);
        tvImpact.setTextColor(palette.textSecondary);

        tvBaseline.setText("代码基线：" + baseText);
        tvBaseline.setTextColor(palette.textSecondary);

        tvCommit.setText("本地提交：" + (commitAllowed
                ? "允许（仅创建本地提交，不涉及推送或发布）"
                : "不创建本地提交"));
        tvCommit.setTextColor(commitAllowed ? resolveAccentTextColor(palette) : palette.textSecondary);
    }

    private void bindTaskCard(
            @NonNull View card,
            @NonNull PaMobileModels.PaTaskProjection task,
            @NonNull AppThemeStyler.Palette palette,
            boolean desktopOnline
    ) {
        PaMobileModels.TaskControlItem control = desktopOnline && currentManagement.online
                ? currentManagement.findTaskControl(task.id)
                : null;
        MyPaCockpitHelper.StageProgress stageProgress = MyPaCockpitHelper.resolveTaskStage(task, control);

        if (card instanceof MaterialCardView) {
            MaterialCardView mcv = (MaterialCardView) card;
            mcv.setCardElevation(0f);
            mcv.setCardBackgroundColor(palette.surface);
            mcv.setStrokeColor(stageProgress.requiresAttention
                    ? resolveAmberStrokeColor(palette)
                    : palette.stroke);
            mcv.setStrokeWidth(Math.max(1, dp(1)));
        }
        PaMobileModels.PhaseMeta meta = task.phaseMeta();

        TextView tvTitle = card.findViewById(R.id.tvPaTaskTitle);
        TextView tvPhaseBadge = card.findViewById(R.id.tvPaTaskPhaseBadge);
        TextView tvDesc = card.findViewById(R.id.tvPaTaskDesc);
        View layoutStageStrip = card.findViewById(R.id.layoutPaTaskStageStrip);
        View viewStageDot = card.findViewById(R.id.viewPaTaskStageDot);
        TextView tvStagePill = card.findViewById(R.id.tvPaTaskStagePill);
        TextView tvStageProgression = card.findViewById(R.id.tvPaTaskStageProgression);
        View step1 = card.findViewById(R.id.viewPaStep1);
        View step2 = card.findViewById(R.id.viewPaStep2);
        View step3 = card.findViewById(R.id.viewPaStep3);
        View step4 = card.findViewById(R.id.viewPaStep4);
        TextView tvStep1Label = card.findViewById(R.id.tvPaStep1Label);
        TextView tvStep2Label = card.findViewById(R.id.tvPaStep2Label);
        TextView tvStep3Label = card.findViewById(R.id.tvPaStep3Label);
        TextView tvStep4Label = card.findViewById(R.id.tvPaStep4Label);
        TextView tvDelivery = card.findViewById(R.id.tvPaTaskDeliveryBadge);
        TextView tvTime = card.findViewById(R.id.tvPaTaskTime);

        tvTitle.setText(task.title.isEmpty() ? "未命名桌面任务" : task.title);
        tvTitle.setTextColor(palette.textPrimary);
        tvDesc.setText(meta.description);
        tvDesc.setTextColor(palette.textSecondary);
        tvTime.setText(PaMobileModels.formatDisplayTime(task.updatedAt));
        tvTime.setTextColor(palette.textSecondary);

        int toneColor = resolveToneColor(meta.tone, palette);
        int toneBg = resolveToneBg(meta.tone, palette);
        tvPhaseBadge.setText(meta.label);
        tvPhaseBadge.setTextColor(toneColor);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(99));
        badgeBg.setColor(toneBg);
        tvPhaseBadge.setBackground(badgeBg);

        bindStageStrip(
                layoutStageStrip,
                viewStageDot,
                tvStagePill,
                tvStageProgression,
                stageProgress,
                palette
        );

        int stageColor = resolveToneColor(stageProgress.tone, palette);
        int idleBar = palette.stroke;
        if (stageProgress.isTerminalAbnormal()) {
            applyStepBar(step1, stageColor);
            applyStepBar(step2, idleBar);
            applyStepBar(step3, idleBar);
            if (step4 != null) applyStepBar(step4, idleBar);
            if (tvStep1Label != null) styleStepLabel(tvStep1Label, palette.textSecondary, false);
            if (tvStep2Label != null) styleStepLabel(tvStep2Label, palette.textSecondary, false);
            if (tvStep3Label != null) styleStepLabel(tvStep3Label, palette.textSecondary, false);
            if (tvStep4Label != null) styleStepLabel(tvStep4Label, palette.textSecondary, false);
        } else {
            int idx = stageProgress.stageIndex;
            applyStepBar(step1, idx >= MyPaCockpitHelper.STAGE_QUEUED ? stageColor : idleBar);
            applyStepBar(step2, idx >= MyPaCockpitHelper.STAGE_RUNNING ? stageColor : idleBar);
            applyStepBar(step3, idx >= MyPaCockpitHelper.STAGE_ATTENTION ? stageColor : idleBar);
            if (step4 != null) {
                applyStepBar(step4, idx >= MyPaCockpitHelper.STAGE_COMPLETED ? stageColor : idleBar);
            }
            if (tvStep1Label != null) {
                styleStepLabel(tvStep1Label,
                        idx == MyPaCockpitHelper.STAGE_QUEUED ? stageColor : palette.textSecondary,
                        idx == MyPaCockpitHelper.STAGE_QUEUED);
            }
            if (tvStep2Label != null) {
                styleStepLabel(tvStep2Label,
                        idx == MyPaCockpitHelper.STAGE_RUNNING ? stageColor : palette.textSecondary,
                        idx == MyPaCockpitHelper.STAGE_RUNNING);
            }
            if (tvStep3Label != null) {
                styleStepLabel(tvStep3Label,
                        idx == MyPaCockpitHelper.STAGE_ATTENTION ? stageColor : palette.textSecondary,
                        idx == MyPaCockpitHelper.STAGE_ATTENTION);
            }
            if (tvStep4Label != null) {
                styleStepLabel(tvStep4Label,
                        idx == MyPaCockpitHelper.STAGE_COMPLETED ? stageColor : palette.textSecondary,
                        idx == MyPaCockpitHelper.STAGE_COMPLETED);
            }
        }

        if (task.resultAvailable) {
            tvDelivery.setText("✓ 正文已确认交付 · 点此查看");
            tvDelivery.setTextColor(resolveToneColor(PaMobileModels.PhaseTone.SUCCESS, palette));
        } else if (PaMobileModels.PHASE_WAITING_REVIEW.equals(task.phase)
                || PaMobileModels.PHASE_WAITING_RELEASE.equals(task.phase)) {
            tvDelivery.setText("等待桌面端完成验收与确认交付");
            tvDelivery.setTextColor(resolveToneColor(PaMobileModels.PhaseTone.WAITING, palette));
        } else {
            tvDelivery.setText("点击查看任务详情");
            tvDelivery.setTextColor(resolveAccentTextColor(palette));
        }

        bindTaskOnlineControls(card, task, control, palette, desktopOnline);

        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showTaskDetailSheet(task);
        });
    }

    private void bindTaskOnlineControls(
            @NonNull View card,
            @NonNull PaMobileModels.PaTaskProjection task,
            @Nullable PaMobileModels.TaskControlItem control,
            @NonNull AppThemeStyler.Palette palette,
            boolean desktopOnline
    ) {
        View layoutControls = card.findViewById(R.id.layoutPaTaskControls);
        if (layoutControls == null) return;

        boolean validControl = desktopOnline
                && currentManagement.online
                && control != null
                && task.id.equals(control.taskId)
                && !control.inputId.isEmpty()
                && control.hasInteractiveControl();
        if (!validControl) {
            layoutControls.setVisibility(View.GONE);
            return;
        }

        layoutControls.setVisibility(View.VISIBLE);
        View divider = card.findViewById(R.id.dividerPaTaskControls);
        if (divider != null) {
            divider.setBackgroundColor(palette.stroke);
        }

        // 1. Question Prompt & Answer
        View layoutQuestion = card.findViewById(R.id.layoutPaTaskQuestion);
        TextView tvQuestionLabel = card.findViewById(R.id.tvPaTaskQuestionLabel);
        TextView tvQuestionBadge = card.findViewById(R.id.tvPaTaskQuestionBadge);
        TextView tvQuestionPrompt = card.findViewById(R.id.tvPaTaskQuestionPrompt);
        EditText etAnswerInput = card.findViewById(R.id.etPaTaskAnswerInput);
        MaterialButton btnSendAnswer = card.findViewById(R.id.btnPaTaskSendAnswer);

        if (control.question != null) {
            final PaMobileModels.TaskQuestion question = control.question;
            final String draftKey = control.taskId + ":" + control.inputId + ":" + question.questionId;
            layoutQuestion.setVisibility(View.VISIBLE);
            styleInsetBox(layoutQuestion, palette);
            tvQuestionLabel.setTextColor(resolveAccentTextColor(palette));
            if (tvQuestionBadge != null) {
                styleStatusPill(tvQuestionBadge, "待回答", PaMobileModels.PhaseTone.WAITING, palette);
            }
            tvQuestionPrompt.setText(question.text);
            tvQuestionPrompt.setTextColor(palette.textPrimary);

            styleInputField(etAnswerInput, palette);
            String savedDraft = answerDrafts.get(draftKey);
            etAnswerInput.setText(savedDraft == null ? "" : savedDraft);
            etAnswerInput.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    answerDrafts.put(draftKey, s == null ? "" : s.toString());
                }
            });

            boolean answerBusy = inFlightActionKeys.contains("answer:" + draftKey);
            stylePrimaryButton(btnSendAnswer, palette);
            btnSendAnswer.setEnabled(!answerBusy);
            btnSendAnswer.setText(answerBusy ? "正在发送…" : "发送回答");
            UiMotionHelper.attachSpringPress(btnSendAnswer);
            btnSendAnswer.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                String rawAnswer = etAnswerInput.getText() == null ? "" : etAnswerInput.getText().toString().trim();
                if (rawAnswer.isEmpty()) {
                    Toast.makeText(activity, "请先输入回答内容", Toast.LENGTH_SHORT).show();
                    return;
                }
                submitTaskAnswer(control, question, rawAnswer, draftKey);
            });
        } else {
            layoutQuestion.setVisibility(View.GONE);
        }

        // 2. Approvals
        LinearLayout layoutApprovals = card.findViewById(R.id.layoutPaTaskApprovals);
        layoutApprovals.removeAllViews();
        if (!control.approvals.isEmpty()) {
            layoutApprovals.setVisibility(View.VISIBLE);
            LayoutInflater inflater = LayoutInflater.from(activity);
            for (PaMobileModels.TaskApproval approval : control.approvals) {
                View approvalView = inflater.inflate(R.layout.item_my_pa_approval_box, layoutApprovals, false);
                bindTaskApprovalBox(approvalView, control, approval, palette);
                layoutApprovals.addView(approvalView);
            }
        } else {
            layoutApprovals.setVisibility(View.GONE);
        }

        // 3. Stop Task
        View layoutStopRow = card.findViewById(R.id.layoutPaTaskStopRow);
        MaterialButton btnStop = card.findViewById(R.id.btnPaTaskStop);
        if (control.stop) {
            layoutStopRow.setVisibility(View.VISIBLE);
            String stopKey = "stop:" + control.taskId + ":" + control.inputId;
            boolean stopBusy = inFlightActionKeys.contains(stopKey);
            styleDangerOutlinedButton(btnStop, palette);
            btnStop.setEnabled(!stopBusy);
            btnStop.setText(stopBusy ? "正在停止…" : "停止任务");
            UiMotionHelper.attachSpringPress(btnStop);
            btnStop.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                confirmAndSubmitStop(control, task.title);
            });
        } else {
            layoutStopRow.setVisibility(View.GONE);
        }
    }

    private void bindTaskApprovalBox(
            @NonNull View box,
            @NonNull PaMobileModels.TaskControlItem control,
            @NonNull PaMobileModels.TaskApproval approval,
            @NonNull AppThemeStyler.Palette palette
    ) {
        styleInsetBox(box, palette);
        TextView tvApprovalTitle = box.findViewById(R.id.tvPaApprovalTitle);
        TextView tvApprovalBadge = box.findViewById(R.id.tvPaApprovalBadge);
        TextView tvAction = box.findViewById(R.id.tvPaApprovalPreviewAction);
        TextView tvResource = box.findViewById(R.id.tvPaApprovalPreviewResource);
        TextView tvCommand = box.findViewById(R.id.tvPaApprovalPreviewCommand);
        TextView tvImpact = box.findViewById(R.id.tvPaApprovalPreviewImpact);
        TextView tvBaseline = box.findViewById(R.id.tvPaApprovalPreviewBaseline);
        TextView tvCommit = box.findViewById(R.id.tvPaApprovalPreviewCommit);
        MaterialButton btnAccept = box.findViewById(R.id.btnPaTaskApproveAccept);
        MaterialButton btnReject = box.findViewById(R.id.btnPaTaskApproveReject);

        tvApprovalTitle.setTextColor(resolveAccentTextColor(palette));
        if (tvApprovalBadge != null) {
            styleStatusPill(tvApprovalBadge, "待确认", PaMobileModels.PhaseTone.WAITING, palette);
        }
        bindActionPreviewFields(
                approval.preview,
                tvAction,
                tvResource,
                tvCommand,
                tvImpact,
                tvBaseline,
                tvCommit,
                palette
        );

        String flightKey = "approve:" + control.taskId + ":" + control.inputId + ":" + approval.approvalId;
        boolean busy = inFlightActionKeys.contains(flightKey);
        stylePrimaryButton(btnAccept, palette);
        styleDangerOutlinedButton(btnReject, palette);
        btnAccept.setEnabled(!busy);
        btnReject.setEnabled(!busy);
        btnAccept.setText(busy ? "处理中…" : "同意校验");
        btnReject.setText("拒绝");

        UiMotionHelper.attachSpringPress(btnAccept);
        UiMotionHelper.attachSpringPress(btnReject);
        btnAccept.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            submitTaskApprovalDecision(control, approval, true, flightKey);
        });
        btnReject.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            submitTaskApprovalDecision(control, approval, false, flightKey);
        });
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
        showThemedConfirmBottomSheet(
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
            styleWarningBox(tvManagementNotice, palette);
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
        if (activeDispatchSheet != null && activeDispatchSheet.dialog.isShowing()) {
            activeDispatchSheet.dialog.dismiss();
        }

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheetRoot = LayoutInflater.from(activity).inflate(R.layout.sheet_my_pa_dispatch, null, false);
        AppThemeStyler.applyToBottomSheet(activity, sheetRoot);

        DispatchSheetHolder holder = new DispatchSheetHolder(dialog, sheetRoot, palette, preferredProjectId);
        activeDispatchSheet = holder;
        dialog.setOnDismissListener(d -> {
            if (activeDispatchSheet == holder) {
                activeDispatchSheet = null;
            }
        });
        AppThemeStyler.presentBottomSheet(dialog, sheetRoot);
    }

    private final class DispatchSheetHolder {
        final BottomSheetDialog dialog;
        final AppThemeStyler.Palette palette;
        final TextView tvProjectsEmpty;
        final LinearLayout layoutProjectList;
        final EditText etDispatchText;
        final View layoutCommitRow;
        final MaterialSwitch switchLocalCommit;
        final TextView tvCommitNote;
        final TextView tvError;
        final MaterialButton btnSubmit;

        @NonNull List<PaMobileModels.AuthorizedProject> projects;
        @Nullable String selectedProjectId;
        @NonNull String activeRequestId;
        boolean submitting;

        DispatchSheetHolder(
                @NonNull BottomSheetDialog dialog,
                @NonNull View root,
                @NonNull AppThemeStyler.Palette palette,
                @Nullable String preferredProjectId
        ) {
            this.dialog = dialog;
            this.palette = palette;
            this.projects = new ArrayList<>(currentManagement.projects);
            this.selectedProjectId = preferredProjectId;
            this.activeRequestId = PaMobileBridgeClient.newRequestId();

            View handle = root.findViewById(R.id.viewPaDispatchHandle);
            if (handle != null) {
                GradientDrawable hBg = new GradientDrawable();
                hBg.setCornerRadius(dp(99));
                hBg.setColor(palette.stroke);
                handle.setBackground(hBg);
            }

            this.tvProjectsEmpty = root.findViewById(R.id.tvPaDispatchProjectsEmpty);
            this.layoutProjectList = root.findViewById(R.id.layoutPaDispatchProjectList);
            this.etDispatchText = root.findViewById(R.id.etPaDispatchText);
            this.layoutCommitRow = root.findViewById(R.id.layoutPaDispatchCommitRow);
            this.switchLocalCommit = root.findViewById(R.id.switchPaDispatchLocalCommit);
            this.tvCommitNote = root.findViewById(R.id.tvPaDispatchCommitNote);
            this.tvError = root.findViewById(R.id.tvPaDispatchError);
            this.btnSubmit = root.findViewById(R.id.btnPaDispatchSubmit);

            styleInsetBox(tvProjectsEmpty, palette);
            styleInputField(etDispatchText, palette);
            styleInsetBox(layoutCommitRow, palette);
            tvCommitNote.setTextColor(palette.textSecondary);
            stylePrimaryButton(btnSubmit, palette);

            etDispatchText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    tvError.setVisibility(View.GONE);
                    activeRequestId = PaMobileBridgeClient.newRequestId();
                }
            });

            switchLocalCommit.setOnCheckedChangeListener((buttonView, isChecked) ->
                    activeRequestId = PaMobileBridgeClient.newRequestId());

            UiMotionHelper.attachSpringPress(btnSubmit);
            btnSubmit.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                submitDispatch();
            });

            ensureValidSelection();
            renderProjects();
        }

        void refreshProjects(@NonNull List<PaMobileModels.AuthorizedProject> latestProjects) {
            this.projects = new ArrayList<>(latestProjects);
            this.activeRequestId = PaMobileBridgeClient.newRequestId();
            ensureValidSelection();
            renderProjects();
        }

        private void ensureValidSelection() {
            if (projects.isEmpty()) {
                selectedProjectId = null;
                return;
            }
            if (selectedProjectId != null) {
                for (PaMobileModels.AuthorizedProject p : projects) {
                    if (p.id.equals(selectedProjectId)) {
                        return;
                    }
                }
            }
            selectedProjectId = projects.get(0).id;
        }

        @Nullable
        private PaMobileModels.AuthorizedProject getSelectedProject() {
            if (selectedProjectId == null) return null;
            for (PaMobileModels.AuthorizedProject p : projects) {
                if (p.id.equals(selectedProjectId)) return p;
            }
            return null;
        }

        private void renderProjects() {
            layoutProjectList.removeAllViews();
            if (projects.isEmpty()) {
                tvProjectsEmpty.setVisibility(View.VISIBLE);
                switchLocalCommit.setChecked(false);
                switchLocalCommit.setEnabled(false);
                btnSubmit.setEnabled(false);
                stylePrimaryButton(btnSubmit, palette);
                return;
            }

            tvProjectsEmpty.setVisibility(View.GONE);
            btnSubmit.setEnabled(!submitting);
            stylePrimaryButton(btnSubmit, palette);

            LayoutInflater inflater = LayoutInflater.from(activity);
            for (PaMobileModels.AuthorizedProject project : projects) {
                boolean selected = project.id.equals(selectedProjectId);
                View itemView = inflater.inflate(R.layout.item_my_pa_project_option, layoutProjectList, false);
                if (itemView instanceof MaterialCardView) {
                    MaterialCardView card = (MaterialCardView) itemView;
                    card.setCardElevation(0f);
                    card.setCardBackgroundColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
                    card.setStrokeColor(selected ? palette.primary : palette.stroke);
                    card.setStrokeWidth(dp(selected ? 2 : 1));
                }

                TextView tvLabel = itemView.findViewById(R.id.tvPaProjectLabel);
                TextView tvBadge = itemView.findViewById(R.id.tvPaProjectSelectBadge);
                TextView tvPath = itemView.findViewById(R.id.tvPaProjectPath);
                TextView tvBaseline = itemView.findViewById(R.id.tvPaProjectBaseline);
                TextView tvVerify = itemView.findViewById(R.id.tvPaProjectVerify);
                TextView tvCommitCap = itemView.findViewById(R.id.tvPaProjectCommitCap);

                String title = project.label.isEmpty() ? project.id : project.label;
                tvLabel.setText(title);
                tvLabel.setTextColor(selected ? resolveAccentTextColor(palette) : palette.textPrimary);

                tvBadge.setText(selected ? "✦ 已选" : "选择");
                tvBadge.setTextColor(selected ? palette.primaryButtonFg : resolveAccentTextColor(palette));
                GradientDrawable bBg = new GradientDrawable();
                bBg.setCornerRadius(dp(99));
                bBg.setColor(selected ? palette.primaryButtonBg : palette.softPrimaryBg);
                tvBadge.setBackground(bBg);

                tvPath.setText("受控文件：" + (project.path.isEmpty() ? "未指定路径" : project.path));
                tvPath.setTextColor(palette.textPrimary);

                String shortBase = project.shortBaseline();
                tvBaseline.setText("代码基线：" + (shortBase.isEmpty() ? "未记录" : shortBase));
                tvBaseline.setTextColor(palette.textSecondary);

                tvVerify.setText("校验规则：" + (project.verify.isEmpty() ? "桌面端受控规则校验" : project.verify));
                tvVerify.setTextColor(palette.textSecondary);

                tvCommitCap.setText("提交权限：" + (project.localCommit ? "可选本地提交" : "仅修改与校验（不允许本地提交）"));
                tvCommitCap.setTextColor(project.localCommit ? resolveAccentTextColor(palette) : palette.textSecondary);

                UiMotionHelper.attachSpringPress(itemView);
                itemView.setOnClickListener(v -> {
                    if (submitting) return;
                    UiMotionHelper.tick(v);
                    selectedProjectId = project.id;
                    activeRequestId = PaMobileBridgeClient.newRequestId();
                    tvError.setVisibility(View.GONE);
                    renderProjects();
                });

                layoutProjectList.addView(itemView);
            }

            PaMobileModels.AuthorizedProject activeProject = getSelectedProject();
            boolean allowLocalCommit = activeProject != null && activeProject.localCommit;
            if (!allowLocalCommit && switchLocalCommit.isChecked()) {
                switchLocalCommit.setChecked(false);
            }
            switchLocalCommit.setEnabled(allowLocalCommit && !submitting);
            tvCommitNote.setText(allowLocalCommit
                    ? "仅创建本地提交，不涉及推送或发布，最终验收仍在电脑端完成"
                    : "该项目未开启本地提交授权；仅在隔离副本修改并校验，不涉及推送或发布，最终验收仍在电脑端完成");
        }

        private void submitDispatch() {
            if (submitting) return;
            PaMobileModels.AuthorizedProject selected = getSelectedProject();
            if (selected == null) {
                showSheetError("请先选择一个已授权的项目范围");
                return;
            }
            String fixText = etDispatchText.getText() == null ? "" : etDispatchText.getText().toString().trim();
            if (fixText.isEmpty()) {
                showSheetError("请先填写本次小修的需求说明");
                return;
            }
            boolean wantLocalCommit = selected.localCommit && switchLocalCommit.isChecked();

            SessionCredentials creds = resolveLiveCredentials();
            if (creds == null) {
                showSheetError("请先登录巡礼账号并完成设备配对后再发起派单");
                return;
            }

            submitting = true;
            tvError.setVisibility(View.GONE);
            btnSubmit.setEnabled(false);
            btnSubmit.setText("正在提交派单…");

            bridgeClient.submitDispatchAction(
                    creds.accountCred,
                    creds.binding.deviceId,
                    creds.signer,
                    activeRequestId,
                    selected.id,
                    selected.profileHash,
                    fixText,
                    wantLocalCommit,
                    new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
                        @Override
                        public void onSuccess(@NonNull PaMobileModels.MobileActionRecord record) {
                            mainHandler.post(() -> {
                                if (isDestroyed) return;
                                submitting = false;
                                if (dialog.isShowing()) {
                                    dialog.dismiss();
                                }
                                String msg = PaMobileModels.ACTION_STATUS_WAITING_PC.equals(record.status)
                                        ? "派单已进入等待电脑队列，电脑上线后将生成预览供你确认"
                                        : "派单请求已提交，请核对预览后确认执行";
                                onActionMutationSucceeded(record, msg);
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            mainHandler.post(() -> {
                                if (isDestroyed) return;
                                submitting = false;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("提交远程派单");
                                if (error instanceof PaMobileModels.PaApiException) {
                                    PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
                                    if (apiErr.isLoginRequired()) {
                                        dialog.dismiss();
                                        handleLoginRequiredOnMain();
                                        return;
                                    }
                                    if (apiErr.isDeviceSessionRequired()) {
                                        dialog.dismiss();
                                        handleDeviceRevokedOnMain();
                                        return;
                                    }
                                    if (apiErr.isConflict()
                                            || apiErr.isPreviewChanged()
                                            || apiErr.isControlNotCurrent()
                                            || apiErr.isProjectScopeChanged()
                                            || apiErr.isRequestIdConflict()) {
                                        activeRequestId = PaMobileBridgeClient.newRequestId();
                                        showSheetError(apiErr.userMessage);
                                        showManagementNotice(apiErr.userMessage, true);
                                        fetchManagementSnapshot(null);
                                        return;
                                    }
                                    showSheetError(apiErr.userMessage);
                                    return;
                                }
                                showSheetError(error.getMessage() == null ? "提交派单失败，请检查网络后重试" : error.getMessage());
                            });
                        }
                    }
            );
        }

        private void showSheetError(@NonNull String message) {
            tvError.setText(message);
            tvError.setVisibility(View.VISIBLE);
            UiMotionHelper.shakeError(etDispatchText);
        }
    }

    private static final class SessionCredentials {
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

    private void applyStepBar(@NonNull View bar, int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(4));
        gd.setColor(color);
        bar.setBackground(gd);
    }

    private void showTaskDetailSheet(@NonNull PaMobileModels.PaTaskProjection task) {
        boolean liveAuthed = authSession.isLoggedIn();
        if (!liveAuthed && !isTestPreviewMode) return;

        String userId = liveAuthed ? authSession.getCurrentAppUserId() : "";
        String accountCred = liveAuthed ? authSession.getToken() : "";
        PaDeviceKeyStore.DeviceBinding binding = liveAuthed ? keyStore.getBinding(userId) : null;
        if (binding == null && !isTestPreviewMode) return;

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(20), dp(16), dp(20), dp(24));

        PaMobileModels.PhaseMeta meta = task.phaseMeta();

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(task.title.isEmpty() ? "桌面任务详情" : task.title);
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvMeta = new TextView(activity);
        String timeStr = PaMobileModels.formatDisplayTime(task.updatedAt);
        tvMeta.setText(meta.label + (timeStr.isEmpty() ? "" : " · 更新于 " + timeStr));
        tvMeta.setTextSize(12.5f);
        tvMeta.setTextColor(resolveToneColor(meta.tone, palette));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp(4);
        tvMeta.setLayoutParams(mLp);
        root.addView(tvMeta);

        TextView tvDesc = new TextView(activity);
        tvDesc.setText(meta.description + "（最终人工验收与确认交付仍在电脑端完成）");
        tvDesc.setTextSize(13f);
        tvDesc.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        tvDesc.setLayoutParams(dLp);
        root.addView(tvDesc);

        ProgressBar progress = new ProgressBar(activity);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        pLp.topMargin = dp(16);
        progress.setLayoutParams(pLp);
        root.addView(progress);

        TextView tvBody = new TextView(activity);
        tvBody.setTextSize(14f);
        tvBody.setTextColor(palette.textPrimary);
        tvBody.setTextIsSelectable(true);
        tvBody.setLineSpacing(dp(3), 1f);
        tvBody.setBackgroundResource(R.drawable.bg_account_field);
        tvBody.setPadding(dp(14), dp(12), dp(14), dp(12));
        tvBody.setVisibility(View.GONE);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(14);
        tvBody.setLayoutParams(bLp);
        root.addView(tvBody);

        MaterialButton btnCopy = new MaterialButton(activity);
        btnCopy.setText("复制交付正文");
        btnCopy.setAllCaps(false);
        btnCopy.setCornerRadius(dp(16));
        btnCopy.setBackgroundTintList(ColorStateList.valueOf(palette.primary));
        btnCopy.setTextColor(Color.WHITE);
        btnCopy.setVisibility(View.GONE);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = dp(12);
        btnCopy.setLayoutParams(cLp);
        root.addView(btnCopy);

        AppThemeStyler.applyToBottomSheet(activity, root);
        styleInsetBox(tvBody, palette);
        stylePrimaryButton(btnCopy, palette);
        AppThemeStyler.presentBottomSheet(dialog, root);

        PaMobileModels.PaTaskProjection cached = cachedTaskDetails.get(task.id);
        if (cached != null && cached.result != null && currentSnapshot.online) {
            progress.setVisibility(View.GONE);
            bindDetailBody(tvBody, btnCopy, cached, palette);
            return;
        }
        if (task.result != null) {
            progress.setVisibility(View.GONE);
            bindDetailBody(tvBody, btnCopy, task, palette);
            return;
        }
        if (binding == null || accountCred == null || accountCred.trim().isEmpty()) {
            progress.setVisibility(View.GONE);
            bindDetailBody(tvBody, btnCopy, task, palette);
            return;
        }

        PaDeviceKeyStore.DeviceSigner signer = keyStore.createAndroidSigner(userId);
        bridgeClient.fetchTaskDetail(accountCred, binding.deviceId, task.id, signer,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaTaskProjection>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.PaTaskProjection detail) {
                        mainHandler.post(() -> {
                            if (isDestroyed || !dialog.isShowing()) return;
                            progress.setVisibility(View.GONE);
                            if (detail.result != null) {
                                cachedTaskDetails.put(detail.id, detail);
                            }
                            bindDetailBody(tvBody, btnCopy, detail, palette);
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (isDestroyed || !dialog.isShowing()) return;
                            progress.setVisibility(View.GONE);
                            tvBody.setVisibility(View.VISIBLE);
                            tvBody.setTextColor(palette.textSecondary);
                            tvBody.setText(error.getMessage() == null ? "暂时无法读取任务详情" : error.getMessage());
                        });
                    }
                });
    }

    private void bindDetailBody(
            @NonNull TextView tvBody,
            @NonNull MaterialButton btnCopy,
            @NonNull PaMobileModels.PaTaskProjection detail,
            @NonNull AppThemeStyler.Palette palette
    ) {
        tvBody.setVisibility(View.VISIBLE);
        if (detail.result != null && !detail.result.isEmpty()) {
            tvBody.setTextColor(palette.textPrimary);
            tvBody.setText(detail.result);
            btnCopy.setVisibility(View.VISIBLE);
            stylePrimaryButton(btnCopy, palette);
            btnCopy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("PA任务交付正文", detail.result));
                    Toast.makeText(activity, "已复制交付正文", Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            tvBody.setTextColor(palette.textSecondary);
            tvBody.setText("桌面端尚未完成人工验收与确认交付，正文暂不可见。\n请在电脑端个人助手中核对验收并确认交付后再次查看。");
            btnCopy.setVisibility(View.GONE);
        }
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
        if (!authSession.isLoggedIn()) {
            Toast.makeText(activity, "请先登录巡礼账号", Toast.LENGTH_SHORT).show();
            return;
        }
        final String userId = authSession.getCurrentAppUserId();
        final String accountCred = authSession.getToken();
        final PaDeviceKeyStore.DeviceBinding localBinding = keyStore.getBinding(userId);
        final String localDeviceId = localBinding == null ? "" : localBinding.deviceId;

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        Handler handler = new Handler(Looper.getMainLooper());

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        root.setPadding(pad, Math.round(16 * activity.getResources().getDisplayMetrics().density), pad,
                Math.round(24 * activity.getResources().getDisplayMetrics().density));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("已配对设备管理");
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText("撤销设备后将立即断开同步通道，该设备需在电脑端重新生成配对码才能再次连接。");
        tvSub.setTextSize(12.5f);
        tvSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = Math.round(4 * activity.getResources().getDisplayMetrics().density);
        tvSub.setLayoutParams(sLp);
        root.addView(tvSub);

        ProgressBar pb = new ProgressBar(activity);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                Math.round(28 * activity.getResources().getDisplayMetrics().density),
                Math.round(28 * activity.getResources().getDisplayMetrics().density));
        pbLp.topMargin = Math.round(14 * activity.getResources().getDisplayMetrics().density);
        pb.setLayoutParams(pbLp);
        root.addView(pb);

        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = Math.round(12 * activity.getResources().getDisplayMetrics().density);
        listContainer.setLayoutParams(lLp);
        root.addView(listContainer);

        if (localBinding != null) {
            MaterialButton btnResetLocal = new MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btnResetLocal.setText("清除本机配对记录（重新配对）");
            btnResetLocal.setAllCaps(false);
            btnResetLocal.setCornerRadius(Math.round(14 * activity.getResources().getDisplayMetrics().density));
            btnResetLocal.setTextColor(palette.textSecondary);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = Math.round(12 * activity.getResources().getDisplayMetrics().density);
            btnResetLocal.setLayoutParams(rLp);
            btnResetLocal.setOnClickListener(v -> {
                keyStore.clearBinding(userId);
                bridgeClient.clearCachedDeviceSession();
                try {
                    keyStore.createAndroidSigner(userId).rotateKey();
                } catch (Exception ignored) {
                }
                dialog.dismiss();
                Toast.makeText(activity, "已清除本机配对记录", Toast.LENGTH_SHORT).show();
                if (onChanged != null) onChanged.run();
            });
            root.addView(btnResetLocal);
        }

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);

        bridgeClient.listDevices(accountCred, new PaMobileBridgeClient.ApiCallback<List<PaMobileModels.PaPairedDevice>>() {
            @Override
            public void onSuccess(@NonNull List<PaMobileModels.PaPairedDevice> devices) {
                handler.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || !dialog.isShowing()) return;
                    pb.setVisibility(View.GONE);
                    listContainer.removeAllViews();
                    if (devices.isEmpty()) {
                        TextView tvEmpty = new TextView(activity);
                        tvEmpty.setText("当前账号下暂无已配对设备");
                        tvEmpty.setTextSize(13.5f);
                        tvEmpty.setTextColor(palette.textSecondary);
                        listContainer.addView(tvEmpty);
                        return;
                    }
                    int dp8 = Math.round(8 * activity.getResources().getDisplayMetrics().density);
                    int dp12 = Math.round(12 * activity.getResources().getDisplayMetrics().density);
                    for (PaMobileModels.PaPairedDevice device : devices) {
                        boolean isCurrent = device.deviceId.equals(localDeviceId);
                        LinearLayout row = new LinearLayout(activity);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        GradientDrawable rowBg = new GradientDrawable();
                        rowBg.setCornerRadius(dp12);
                        rowBg.setColor(palette.surfaceElevated);
                        rowBg.setStroke(Math.max(1, Math.round(activity.getResources().getDisplayMetrics().density)), palette.stroke);
                        row.setBackground(rowBg);
                        row.setPadding(dp12, dp12, dp12, dp12);
                        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rowLp.bottomMargin = dp8;
                        row.setLayoutParams(rowLp);

                        LinearLayout info = new LinearLayout(activity);
                        info.setOrientation(LinearLayout.VERTICAL);
                        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                        TextView name = new TextView(activity);
                        name.setText((device.label.isEmpty() ? "已配对设备" : device.label) + (isCurrent ? "（本机）" : ""));
                        name.setTextSize(14f);
                        name.setTypeface(null, Typeface.BOLD);
                        name.setTextColor(palette.textPrimary);
                        info.addView(name);

                        TextView time = new TextView(activity);
                        String boundDisplay = PaMobileModels.formatDisplayTime(device.boundAt);
                        time.setText(boundDisplay.isEmpty() ? "已绑定" : "绑定于 " + boundDisplay);
                        time.setTextSize(11.5f);
                        time.setTextColor(palette.textSecondary);
                        info.addView(time);
                        row.addView(info);

                        MaterialButton btnRevoke = new MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        btnRevoke.setText("撤销");
                        btnRevoke.setAllCaps(false);
                        btnRevoke.setTextSize(12.5f);
                        btnRevoke.setTextColor(palette.isDark ? 0xFFFCA5A5 : 0xFFD92D20);
                        btnRevoke.setBackgroundTintList(ColorStateList.valueOf(palette.isDark ? 0xFF341822 : 0xFFFFF1F0));
                        btnRevoke.setStrokeColor(ColorStateList.valueOf(palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9));
                        btnRevoke.setCornerRadius(dp12);
                        UiMotionHelper.attachSpringPress(btnRevoke);
                        btnRevoke.setOnClickListener(v -> {
                            UiMotionHelper.tick(v);
                            String deviceLabel = device.label.isEmpty() ? "该设备" : device.label;
                            showThemedConfirmBottomSheet(
                                    activity,
                                    "撤销设备绑定",
                                    "确定要撤销「" + deviceLabel + "」的访问权限吗？撤销后将立即断开其同步通道。",
                                    "确认撤销",
                                    true,
                                    () -> {
                                        btnRevoke.setEnabled(false);
                                        bridgeClient.revokeDevice(accountCred, device.deviceId, new PaMobileBridgeClient.ApiCallback<Boolean>() {
                                            @Override
                                            public void onSuccess(@NonNull Boolean ok) {
                                                handler.post(() -> {
                                                    if (isCurrent) {
                                                        keyStore.clearBinding(userId);
                                                        bridgeClient.clearCachedDeviceSession();
                                                        try {
                                                            keyStore.createAndroidSigner(userId).rotateKey();
                                                        } catch (Exception ignored) {
                                                        }
                                                    }
                                                    Toast.makeText(activity, "已撤销设备绑定", Toast.LENGTH_SHORT).show();
                                                    dialog.dismiss();
                                                    if (onChanged != null) onChanged.run();
                                                });
                                            }

                                            @Override
                                            public void onFailure(@NonNull Exception err) {
                                                handler.post(() -> {
                                                    btnRevoke.setEnabled(true);
                                                    Toast.makeText(activity,
                                                            err.getMessage() == null ? "撤销失败，请重试" : err.getMessage(),
                                                            Toast.LENGTH_SHORT).show();
                                                });
                                            }
                                        });
                                    }
                            );
                        });
                        row.addView(btnRevoke);
                        listContainer.addView(row);
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                handler.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || !dialog.isShowing()) return;
                    pb.setVisibility(View.GONE);
                    TextView tvErr = new TextView(activity);
                    tvErr.setText(error.getMessage() == null ? "暂时无法读取设备列表" : error.getMessage());
                    tvErr.setTextSize(13f);
                    tvErr.setTextColor(palette.textSecondary);
                    listContainer.addView(tvErr);
                });
            }
        });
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
        tvCount.setTextColor(emphasizeCount ? resolveAccentTextColor(palette) : palette.textSecondary);
        tvLabel.setTextColor(palette.textSecondary);
    }

    private void styleCockpitTileAmber(
            @NonNull View tile,
            @NonNull TextView tvCount,
            @NonNull TextView tvLabel,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int bgColor = palette.isDark ? 0xFF2B2112 : 0xFFFFF7E6;
        int strokeColor = resolveAmberStrokeColor(palette);
        int textColor = resolveToneColor(PaMobileModels.PhaseTone.WAITING, palette);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        tile.setBackground(bg);
        tvCount.setTextColor(textColor);
        tvLabel.setTextColor(textColor);
    }

    private void bindStageStrip(
            @Nullable View stripContainer,
            @Nullable View dotView,
            @Nullable TextView tvPill,
            @Nullable TextView tvHint,
            @NonNull MyPaCockpitHelper.StageProgress progress,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (stripContainer == null) {
            return;
        }
        int toneColor = resolveToneColor(progress.tone, palette);
        GradientDrawable stripBg = new GradientDrawable();
        stripBg.setCornerRadius(dp(12));
        if (progress.requiresAttention && progress.tone == PaMobileModels.PhaseTone.WAITING) {
            stripBg.setColor(palette.isDark ? 0xFF2B2112 : 0xFFFFF7E6);
            stripBg.setStroke(Math.max(1, dp(1)), resolveAmberStrokeColor(palette));
        } else if (progress.tone == PaMobileModels.PhaseTone.DANGER) {
            stripBg.setColor(palette.isDark ? 0xFF341822 : 0xFFFFF1F0);
            stripBg.setStroke(Math.max(1, dp(1)), palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9);
        } else {
            stripBg.setColor(palette.surfaceElevated);
            stripBg.setStroke(Math.max(1, dp(1)), palette.stroke);
        }
        stripContainer.setBackground(stripBg);

        if (dotView != null) {
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(toneColor);
            dotView.setBackground(dotBg);
        }
        if (tvPill != null) {
            tvPill.setText(progress.stageLabel);
            tvPill.setTextColor(toneColor);
        }
        if (tvHint != null) {
            String hint = progress.progressionLabel;
            String prefix = progress.stageLabel + " · ";
            if (hint.startsWith(prefix)) {
                hint = hint.substring(prefix.length());
            }
            tvHint.setText(hint);
            tvHint.setTextColor(progress.requiresAttention ? toneColor : palette.textSecondary);
        }
    }

    private void styleStatusPill(
            @NonNull TextView pill,
            @NonNull String label,
            @NonNull PaMobileModels.PhaseTone tone,
            @NonNull AppThemeStyler.Palette palette
    ) {
        pill.setText(label);
        pill.setTextColor(resolveToneColor(tone, palette));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(resolveToneBg(tone, palette));
        pill.setBackground(bg);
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

    private static void showThemedConfirmBottomSheet(
            @NonNull Activity activity,
            @NonNull String title,
            @NonNull String message,
            @NonNull String confirmLabel,
            boolean isDestructive,
            @NonNull Runnable onConfirm
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        int dp4 = Math.round(4 * density);
        int dp8 = Math.round(8 * density);
        int dp10 = Math.round(10 * density);
        int dp12 = Math.round(12 * density);
        int dp16 = Math.round(16 * density);
        int dp20 = Math.round(20 * density);
        int dp28 = Math.round(28 * density);
        int dp42 = Math.round(42 * density);
        int dp44 = Math.round(44 * density);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp20, dp12, dp20, dp28);

        View handle = new View(activity);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(Math.round(99 * density));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp42, dp4);
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp16;
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(title);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvMessage = new TextView(activity);
        tvMessage.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvMessage.setText(message);
        tvMessage.setTextSize(14f);
        tvMessage.setLineSpacing(Math.round(3 * density), 1f);
        tvMessage.setTextColor(palette.textBody);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp8;
        root.addView(tvMessage, mLp);

        LinearLayout actionsRow = new LinearLayout(activity);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp20;
        root.addView(actionsRow, aLp);

        MaterialButton btnCancel = new MaterialButton(
                activity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnCancel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnCancel.setText("取消");
        btnCancel.setAllCaps(false);
        btnCancel.setTextSize(14f);
        btnCancel.setTypeface(null, Typeface.BOLD);
        btnCancel.setInsetTop(0);
        btnCancel.setInsetBottom(0);
        btnCancel.setMinHeight(0);
        btnCancel.setCornerRadius(dp16);
        btnCancel.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCancel.setTextColor(palette.textPrimary);
        btnCancel.setStrokeWidth(Math.max(1, Math.round(density)));
        btnCancel.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        actionsRow.addView(btnCancel, new LinearLayout.LayoutParams(0, dp44, 1f));

        View spacer = new View(activity);
        actionsRow.addView(spacer, new LinearLayout.LayoutParams(dp10, 1));

        MaterialButton btnConfirm = new MaterialButton(activity);
        btnConfirm.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnConfirm.setText(confirmLabel);
        btnConfirm.setAllCaps(false);
        btnConfirm.setTextSize(14f);
        btnConfirm.setTypeface(null, Typeface.BOLD);
        btnConfirm.setInsetTop(0);
        btnConfirm.setInsetBottom(0);
        btnConfirm.setMinHeight(0);
        btnConfirm.setCornerRadius(dp16);
        btnConfirm.setStrokeWidth(0);
        if (isDestructive) {
            // DESIGN.md Alert Crimson #D92D20 with #FFFFFF text (WCAG AA 5.05:1 in light & dark)
            btnConfirm.setBackgroundTintList(ColorStateList.valueOf(0xFFD92D20));
            btnConfirm.setTextColor(Color.WHITE);
        } else {
            AppThemeStyler.stylePrimaryFilledButton(btnConfirm, palette);
        }
        actionsRow.addView(btnConfirm, new LinearLayout.LayoutParams(0, dp44, 1f));

        AppThemeStyler.applyToBottomSheet(activity, root);

        UiMotionHelper.attachSpringPress(btnCancel);
        UiMotionHelper.attachSpringPress(btnConfirm);
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        btnConfirm.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            onConfirm.run();
        });

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static int resolveAccentTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    private static int resolveAmberStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF855318 : 0xFFF4D49C;
    }

    private void styleEmptyBadge(
            @NonNull String text,
            @NonNull PaMobileModels.PhaseTone tone,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (tvEmptyBadge == null) {
            return;
        }
        tvEmptyBadge.setText(text);
        tvEmptyBadge.setTextColor(resolveToneColor(tone, palette));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(resolveToneBg(tone, palette));
        tvEmptyBadge.setBackground(bg);
    }

    private void stylePrimaryButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        AppThemeStyler.stylePrimaryFilledButton(button, palette);
        button.setStrokeWidth(0);
    }

    private void styleNeutralOutlinedButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.surfaceElevated}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, palette.textPrimary}
        ));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
    }

    private void styleOutlinedButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.softPrimaryBg}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, resolveAccentTextColor(palette)}
        ));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
    }

    private void styleDangerOutlinedButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        int dangerFg = palette.isDark ? 0xFFFCA5A5 : 0xFFD92D20;
        int dangerBg = palette.isDark ? 0xFF341822 : 0xFFFFF1F0;
        int dangerStroke = palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9;
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, dangerBg}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, dangerFg}
        ));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(dangerStroke));
    }

    private void styleInsetBox(@NonNull View view, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(palette.surfaceElevated);
        gd.setStroke(Math.max(1, dp(1)), palette.stroke);
        view.setBackground(gd);
    }

    private void styleWarningBox(@NonNull View view, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(palette.isDark ? 0xFF341822 : 0xFFFFF1F0);
        gd.setStroke(Math.max(1, dp(1)), palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9);
        view.setBackground(gd);
    }

    private void styleInputField(@NonNull EditText editText, @NonNull AppThemeStyler.Palette palette) {
        editText.setTextColor(palette.textPrimary);
        editText.setHintTextColor(palette.textSecondary);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(palette.surface);
        gd.setStroke(Math.max(1, dp(1)), palette.stroke);
        editText.setBackground(gd);
    }

    private void updateStatusDot(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        viewStatusDot.setBackground(gd);
    }

    private void updateConnectionBadge(@NonNull String text, @NonNull PaMobileModels.PhaseTone tone) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        tvConnectionBadge.setText(text);
        tvConnectionBadge.setTextColor(resolveToneColor(tone, palette));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(resolveToneBg(tone, palette));
        tvConnectionBadge.setBackground(bg);
    }

    private static int resolveToneColor(@NonNull PaMobileModels.PhaseTone tone, @NonNull AppThemeStyler.Palette palette) {
        switch (tone) {
            case ACTIVE:
                return resolveAccentTextColor(palette);
            case WAITING:
                return palette.isDark ? 0xFFFCD34D : 0xFF9A5400;
            case SUCCESS:
                return palette.isDark ? 0xFF34D399 : 0xFF0F7B58;
            case DANGER:
                return palette.isDark ? 0xFFFCA5A5 : 0xFFD92D20;
            case NEUTRAL:
            default:
                return palette.textSecondary;
        }
    }

    private static int resolveToneBg(@NonNull PaMobileModels.PhaseTone tone, @NonNull AppThemeStyler.Palette palette) {
        switch (tone) {
            case ACTIVE:
                return palette.softPrimaryBg;
            case WAITING:
                return palette.isDark ? 0xFF2B2112 : 0xFFFFF7E6;
            case SUCCESS:
                return palette.isDark ? 0xFF12312B : 0xFFE3F9F3;
            case DANGER:
                return palette.isDark ? 0xFF341822 : 0xFFFFF1F0;
            case NEUTRAL:
            default:
                return palette.surfaceElevated;
        }
    }

    @NonNull
    private static String nowIsoUtc() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
