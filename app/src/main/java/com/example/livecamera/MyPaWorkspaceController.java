package com.example.livecamera;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Controller for the "我的 PA" workspace tab implementing Stage C read-only bridge UX:
 * - Account isolation & logout/switch view wiping
 * - One-time 5-min pairing code binding with Android Keystore P-256 EC keys
 * - Live SSE event stream with strict sequence rebuild & backoff reconnect
 * - 10-phase product status cards & on-demand plain-text result viewer (only after desktop manual release)
 * - Paired device list & one-tap revocation
 * - Direct entry to AgentSettingsActivity for advanced self-configured models / reasoning / context window
 */
public final class MyPaWorkspaceController {

    public interface HostCallbacks {
        void onHeaderBadgeChanged(@NonNull String badgeText);

        void onOpenAgentSettings();
    }

    private static final long[] RECONNECT_DELAYS_MS = {1500L, 3000L, 6000L, 10000L};

    private final Activity activity;
    private final View rootView;
    private final HostCallbacks callbacks;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TourAuthSession authSession;
    private final PaDeviceKeyStore keyStore;
    private final PaMobileBridgeClient bridgeClient;
    private final AgentModelSettings modelSettings;

    private final View viewStatusDot;
    private final TextView tvStatusTitle;
    private final TextView tvStatusSubtitle;
    private final TextView tvConnectionBadge;
    private final MaterialButton btnRefresh;
    private final MaterialButton btnDevices;
    private final View rowModelPrefs;
    private final TextView tvModelPrefsSummary;

    private final View cardLoginRequired;
    private final MaterialButton btnGoLogin;

    private final View cardPairing;
    private final EditText etDeviceLabel;
    private final EditText etPairCode;
    private final View btnPasteCode;
    private final TextView tvPairError;
    private final MaterialButton btnPairSubmit;

    private final View layoutConnectedSection;
    private final TextView tvSyncBanner;
    private final View cardEmpty;
    private final TextView tvEmptyTitle;
    private final TextView tvEmptyDesc;
    private final LinearLayout layoutTaskList;

    private boolean isVisible;
    private boolean isDestroyed;
    private boolean isPairingBusy;
    private int reconnectAttempt;
    @Nullable private String activeAccountKey;
    @Nullable private PaMobileBridgeClient.StreamHandle streamHandle;
    @NonNull private PaMobileModels.PaTasksSnapshot currentSnapshot = PaMobileModels.PaTasksSnapshot.offline();
    private final Map<String, PaMobileModels.PaTaskProjection> cachedTaskDetails = new HashMap<>();

    private final Runnable reconnectRunnable = () -> {
        if (!isVisible || isDestroyed) return;
        startLiveSync();
    };

    public MyPaWorkspaceController(
            @NonNull Activity activity,
            @NonNull View rootView,
            @NonNull HostCallbacks callbacks
    ) {
        this.activity = activity;
        this.rootView = rootView;
        this.callbacks = callbacks;
        this.authSession = new TourAuthSession(activity);
        this.keyStore = new PaDeviceKeyStore(activity);
        this.bridgeClient = new PaMobileBridgeClient(activity);
        this.modelSettings = new AgentModelSettings(activity);

        this.viewStatusDot = rootView.findViewById(R.id.viewMyPaStatusDot);
        this.tvStatusTitle = rootView.findViewById(R.id.tvMyPaStatusTitle);
        this.tvStatusSubtitle = rootView.findViewById(R.id.tvMyPaStatusSubtitle);
        this.tvConnectionBadge = rootView.findViewById(R.id.tvMyPaConnectionBadge);
        this.btnRefresh = rootView.findViewById(R.id.btnMyPaRefresh);
        this.btnDevices = rootView.findViewById(R.id.btnMyPaDevices);
        this.rowModelPrefs = rootView.findViewById(R.id.rowMyPaModelPrefs);
        this.tvModelPrefsSummary = rootView.findViewById(R.id.tvMyPaModelPrefsSummary);

        this.cardLoginRequired = rootView.findViewById(R.id.cardMyPaLoginRequired);
        this.btnGoLogin = rootView.findViewById(R.id.btnMyPaGoLogin);

        this.cardPairing = rootView.findViewById(R.id.cardMyPaPairing);
        this.etDeviceLabel = rootView.findViewById(R.id.etMyPaDeviceLabel);
        this.etPairCode = rootView.findViewById(R.id.etMyPaPairCode);
        this.btnPasteCode = rootView.findViewById(R.id.btnMyPaPasteCode);
        this.tvPairError = rootView.findViewById(R.id.tvMyPaPairError);
        this.btnPairSubmit = rootView.findViewById(R.id.btnMyPaPairSubmit);

        this.layoutConnectedSection = rootView.findViewById(R.id.layoutMyPaConnectedSection);
        this.tvSyncBanner = rootView.findViewById(R.id.tvMyPaSyncBanner);
        this.cardEmpty = rootView.findViewById(R.id.cardMyPaEmpty);
        this.tvEmptyTitle = rootView.findViewById(R.id.tvMyPaEmptyTitle);
        this.tvEmptyDesc = rootView.findViewById(R.id.tvMyPaEmptyDesc);
        this.layoutTaskList = rootView.findViewById(R.id.layoutMyPaTaskList);

        if (etDeviceLabel != null && etDeviceLabel.getText().length() == 0) {
            etDeviceLabel.setText(PaDeviceKeyStore.defaultDeviceLabel());
        }

        bindInteractions();
        refreshModelPrefsSummary();
        refreshUiState(false);
    }

    private void bindInteractions() {
        UiMotionHelper.attachSpringPress(btnRefresh);
        UiMotionHelper.attachSpringPress(btnDevices);
        UiMotionHelper.attachSpringPress(btnGoLogin);
        UiMotionHelper.attachSpringPress(btnPairSubmit);

        btnRefresh.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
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
                clearInMemoryView();
                refreshUiState(true);
            });
        });

        rowModelPrefs.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onOpenAgentSettings();
        });

        btnGoLogin.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            activity.startActivity(new Intent(activity, AccountActivity.class));
        });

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

        btnPairSubmit.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            submitPairing();
        });
    }

    public void onVisible() {
        isVisible = true;
        refreshModelPrefsSummary();
        refreshUiState(true);
    }

    public void onHidden() {
        isVisible = false;
        stopLiveSync();
    }

    public void onResume() {
        refreshModelPrefsSummary();
        if (isVisible) {
            // Returning from background or another screen: always re-handshake for a fresh snapshot
            refreshUiState(true);
        }
    }

    public void onPause() {
        stopLiveSync();
    }

    public void destroy() {
        isDestroyed = true;
        isVisible = false;
        stopLiveSync();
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

    private void refreshUiState(boolean connectStreamIfPaired) {
        if (isDestroyed) return;
        boolean loggedIn = authSession.isLoggedIn();
        String currentUser = loggedIn ? authSession.getCurrentAppUserId() : "";
        String currentScope = PaDeviceKeyStore.accountScopeKey(currentUser);

        // Enforce strict account isolation: account logout or switch wipes all memory views & stops stream
        if (activeAccountKey == null || !activeAccountKey.equals(currentScope)) {
            stopLiveSync();
            clearInMemoryView();
            activeAccountKey = currentScope;
        }

        if (!loggedIn || currentScope.isEmpty()) {
            stopLiveSync();
            clearInMemoryView();
            renderLoginRequiredState();
            return;
        }

        PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(currentUser);
        if (binding == null) {
            stopLiveSync();
            clearInMemoryView();
            renderUnpairedState(null);
            return;
        }

        renderConnectedState(binding);
        if (connectStreamIfPaired && isVisible) {
            reconnectAttempt = 0;
            startLiveSync();
        }
    }

    private void clearInMemoryView() {
        bridgeClient.clearCachedDeviceSession();
        currentSnapshot = PaMobileModels.PaTasksSnapshot.offline();
        cachedTaskDetails.clear();
        layoutTaskList.removeAllViews();
    }

    private void stopLiveSync() {
        mainHandler.removeCallbacks(reconnectRunnable);
        if (streamHandle != null) {
            streamHandle.close();
            streamHandle = null;
        }
    }

    private void startLiveSync() {
        stopLiveSync();
        if (!isVisible || isDestroyed || !authSession.isLoggedIn()) return;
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

        // Also issue a fast GET /tasks fallback alongside SSE if needed; SSE sends immediate seq=0 snapshot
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
                    // Verify account hasn't changed while in flight
                    if (!authSession.isLoggedIn()
                            || !PaDeviceKeyStore.accountScopeKey(authSession.getCurrentAppUserId()).equals(activeAccountKey)) {
                        stopLiveSync();
                        clearInMemoryView();
                        refreshUiState(false);
                        return;
                    }
                    reconnectAttempt = 0;
                    currentSnapshot = snapshot;
                    if (!snapshot.online) {
                        // Stage C contract: offline frame clears cached task details too
                        cachedTaskDetails.clear();
                    }
                    PaDeviceKeyStore.DeviceBinding latestBinding = keyStore.getBinding(authSession.getCurrentAppUserId());
                    if (latestBinding != null) {
                        renderConnectedState(latestBinding);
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
                    if (shouldReconnect) {
                        long delay = RECONNECT_DELAYS_MS[Math.min(reconnectAttempt, RECONNECT_DELAYS_MS.length - 1)];
                        reconnectAttempt++;
                        mainHandler.removeCallbacks(reconnectRunnable);
                        mainHandler.postDelayed(reconnectRunnable, delay);
                    }
                });
            }

            @Override
            public void onDeviceRevoked(@NonNull PaMobileModels.PaApiException error) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    stopLiveSync();
                    String uid = authSession.getCurrentAppUserId();
                    keyStore.clearBinding(uid);
                    try {
                        keyStore.createAndroidSigner(uid).rotateKey();
                    } catch (Exception ignored) {
                    }
                    clearInMemoryView();
                    renderUnpairedState("本机配对已失效或已在电脑端撤销，请重新生成配对码进行绑定");
                });
            }

            @Override
            public void onLoginRequired(@NonNull PaMobileModels.PaApiException error) {
                mainHandler.post(() -> {
                    if (isDestroyed) return;
                    stopLiveSync();
                    clearInMemoryView();
                    renderLoginRequiredState();
                });
            }
        });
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
                        // Rotate local key so a fresh retry won't collide with a stale unbound key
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
    }

    private void renderLoginRequiredState() {
        tvStatusTitle.setText("请先登录巡礼账号");
        tvStatusSubtitle.setText("登录后可将手机与本人桌面 Personal Agent 配对");
        updateStatusDot(0xFF94A3B8);
        updateConnectionBadge("未登录", PaMobileModels.PhaseTone.NEUTRAL);
        callbacks.onHeaderBadgeChanged("未登录");

        cardLoginRequired.setVisibility(View.VISIBLE);
        cardPairing.setVisibility(View.GONE);
        layoutConnectedSection.setVisibility(View.GONE);
    }

    private void renderUnpairedState(@Nullable String errorMessage) {
        String displayName = authSession.getDisplayName();
        tvStatusTitle.setText("尚未配对桌面 PA");
        tvStatusSubtitle.setText("当前账号：" + displayName + " · 绑定后自动同步桌面任务");
        updateStatusDot(0xFFF59E0B);
        updateConnectionBadge("待配对", PaMobileModels.PhaseTone.WAITING);
        callbacks.onHeaderBadgeChanged("待配对");

        cardLoginRequired.setVisibility(View.GONE);
        cardPairing.setVisibility(View.VISIBLE);
        layoutConnectedSection.setVisibility(View.GONE);

        if (errorMessage != null && !errorMessage.trim().isEmpty()) {
            showPairError(errorMessage);
        } else {
            tvPairError.setVisibility(View.GONE);
        }
    }

    private void renderConnectedState(@NonNull PaDeviceKeyStore.DeviceBinding binding) {
        cardLoginRequired.setVisibility(View.GONE);
        cardPairing.setVisibility(View.GONE);
        layoutConnectedSection.setVisibility(View.VISIBLE);

        String devName = binding.label.isEmpty() ? "本机" : binding.label;
        if (currentSnapshot.online) {
            tvStatusTitle.setText("桌面 PA 在线");
            String revPart = currentSnapshot.revision == null ? "" : " · 版本 #" + currentSnapshot.revision;
            tvStatusSubtitle.setText("已绑定设备：" + devName + revPart);
            updateStatusDot(0xFF10B981);
            updateConnectionBadge("在线", PaMobileModels.PhaseTone.SUCCESS);
            callbacks.onHeaderBadgeChanged(currentSnapshot.tasks.isEmpty() ? "PA 在线" : currentSnapshot.tasks.size() + " 项任务");
            tvSyncBanner.setText("实时同步中 · 共 " + currentSnapshot.tasks.size() + " 项");
        } else {
            tvStatusTitle.setText("桌面 PA 当前离线");
            tvStatusSubtitle.setText("已绑定设备：" + devName + " · 电脑上线后自动恢复同步");
            updateStatusDot(0xFF94A3B8);
            updateConnectionBadge("离线", PaMobileModels.PhaseTone.NEUTRAL);
            callbacks.onHeaderBadgeChanged("PA 离线");
            tvSyncBanner.setText("桌面离线 · 已清空临时任务视图");
        }

        layoutTaskList.removeAllViews();
        if (!currentSnapshot.online) {
            cardEmpty.setVisibility(View.VISIBLE);
            tvEmptyTitle.setText("桌面 PA 当前离线");
            tvEmptyDesc.setText("为保障内容安全，电脑离线期间不保留旧任务正文。请在电脑端启动 Personal Agent 后自动同步，或点击上方「刷新状态」。");
            return;
        }
        if (currentSnapshot.tasks.isEmpty()) {
            cardEmpty.setVisibility(View.VISIBLE);
            tvEmptyTitle.setText("桌面端在线，暂无同步任务");
            tvEmptyDesc.setText("在电脑端 Personal Agent 选中需要分享到手机的任务后，进度卡片与交付正文会自动出现在这里。");
            return;
        }

        cardEmpty.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(activity);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        for (PaMobileModels.PaTaskProjection task : currentSnapshot.tasks) {
            View card = inflater.inflate(R.layout.item_my_pa_task_card, layoutTaskList, false);
            bindTaskCard(card, task, palette);
            layoutTaskList.addView(card);
        }
    }

    private void bindTaskCard(
            @NonNull View card,
            @NonNull PaMobileModels.PaTaskProjection task,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (card instanceof com.google.android.material.card.MaterialCardView) {
            com.google.android.material.card.MaterialCardView mcv =
                    (com.google.android.material.card.MaterialCardView) card;
            mcv.setCardBackgroundColor(palette.surface);
            mcv.setStrokeColor(palette.stroke);
        }
        PaMobileModels.PhaseMeta meta = task.phaseMeta();

        TextView tvTitle = card.findViewById(R.id.tvPaTaskTitle);
        TextView tvPhaseBadge = card.findViewById(R.id.tvPaTaskPhaseBadge);
        TextView tvDesc = card.findViewById(R.id.tvPaTaskDesc);
        View step1 = card.findViewById(R.id.viewPaStep1);
        View step2 = card.findViewById(R.id.viewPaStep2);
        View step3 = card.findViewById(R.id.viewPaStep3);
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

        int activeBar = toneColor;
        int idleBar = palette.stroke;
        applyStepBar(step1, meta.stepIndex >= 1 ? activeBar : idleBar);
        applyStepBar(step2, meta.stepIndex >= 2 ? activeBar : idleBar);
        applyStepBar(step3, meta.stepIndex >= 3 ? activeBar : idleBar);

        if (task.resultAvailable) {
            tvDelivery.setText("✓ 正文已确认交付 · 点此查看");
            tvDelivery.setTextColor(0xFF059669);
        } else if (PaMobileModels.PHASE_WAITING_REVIEW.equals(task.phase)
                || PaMobileModels.PHASE_WAITING_RELEASE.equals(task.phase)) {
            tvDelivery.setText("等待桌面端完成验收与确认交付");
            tvDelivery.setTextColor(0xFFD97706);
        } else {
            tvDelivery.setText("点击查看任务详情");
            tvDelivery.setTextColor(palette.primary);
        }

        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showTaskDetailSheet(task);
        });
    }

    private void applyStepBar(@NonNull View bar, int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(4));
        gd.setColor(color);
        bar.setBackground(gd);
    }

    private void showTaskDetailSheet(@NonNull PaMobileModels.PaTaskProjection task) {
        if (!authSession.isLoggedIn()) return;
        String userId = authSession.getCurrentAppUserId();
        String accountCred = authSession.getToken();
        PaDeviceKeyStore.DeviceBinding binding = keyStore.getBinding(userId);
        if (binding == null) return;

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
        tvDesc.setText(meta.description);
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
        AppThemeStyler.presentBottomSheet(dialog, root);

        PaMobileModels.PaTaskProjection cached = cachedTaskDetails.get(task.id);
        if (cached != null && cached.result != null && currentSnapshot.online) {
            progress.setVisibility(View.GONE);
            bindDetailBody(tvBody, btnCopy, cached, palette);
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
            // Strictly render as plain text per Stage C contract
            tvBody.setText(detail.result);
            btnCopy.setVisibility(View.VISIBLE);
            btnCopy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("PA任务交付正文", detail.result));
                    Toast.makeText(activity, "已复制交付正文", Toast.LENGTH_SHORT).show();
                }
            });
        } else {
            tvBody.setTextColor(palette.textSecondary);
            tvBody.setText("桌面端尚未完成人工确认交付，正文暂不可见。\n请在电脑端 Personal Agent 中核对并确认交付后再次查看。");
            btnCopy.setVisibility(View.GONE);
        }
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
                        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                        row.setBackgroundResource(R.drawable.bg_account_field);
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
                        btnRevoke.setTextColor(0xFFDC2626);
                        btnRevoke.setStrokeColor(ColorStateList.valueOf(0x55DC2626));
                        btnRevoke.setCornerRadius(dp12);
                        btnRevoke.setOnClickListener(v -> new AlertDialog.Builder(activity)
                                .setTitle("撤销设备绑定")
                                .setMessage("确定要撤销「" + (device.label.isEmpty() ? "该设备" : device.label) + "」的访问权限吗？撤销后将立即断开其同步通道。")
                                .setNegativeButton("取消", null)
                                .setPositiveButton("确认撤销", (d, which) -> {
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
                                })
                                .show());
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
                return palette.primary;
            case WAITING:
                return 0xFFD97706;
            case SUCCESS:
                return 0xFF059669;
            case DANGER:
                return 0xFFDC2626;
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
                return 0x22F59E0B;
            case SUCCESS:
                return 0x2210B981;
            case DANGER:
                return 0x22DC2626;
            case NEUTRAL:
            default:
                return 0x1A64748B;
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
