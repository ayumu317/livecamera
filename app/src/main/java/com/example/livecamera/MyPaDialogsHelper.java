package com.example.livecamera;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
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

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Package-private BottomSheet builder helper for "我的 PA":
 * - Device management BottomSheet
 * - Remote controlled dispatch BottomSheet ({@link DispatchSheetHolder})
 * - Read-only task detail BottomSheet
 * - Themed confirmation BottomSheet
 */
final class MyPaDialogsHelper {

    interface DestroyCheck {
        boolean isDestroyed();
    }

    interface DispatchCallbacks extends DestroyCheck {
        @Nullable
        MyPaWorkspaceController.SessionCredentials resolveLiveCredentials();

        void onDispatchSucceeded(
                @NonNull PaMobileModels.MobileActionRecord record,
                @NonNull String feedbackText
        );

        void onLoginRequired();

        void onDeviceRevoked();

        void onManagementNotice(@NonNull String message, boolean isWarning);

        void onRefreshManagementRequested();

        void onDismissed(@NonNull DispatchSheetHolder holder);
    }

    private MyPaDialogsHelper() {
    }

    @Nullable
    static DispatchSheetHolder openDispatchBottomSheet(
            @NonNull Activity activity,
            @NonNull Handler mainHandler,
            @NonNull PaMobileBridgeClient bridgeClient,
            @NonNull List<PaMobileModels.AuthorizedProject> initialProjects,
            @Nullable String preferredProjectId,
            @NonNull DispatchCallbacks callbacks
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) return null;

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheetRoot = LayoutInflater.from(activity).inflate(R.layout.sheet_my_pa_dispatch, null, false);
        AppThemeStyler.applyToBottomSheet(activity, sheetRoot);

        DispatchSheetHolder holder = new DispatchSheetHolder(
                activity,
                mainHandler,
                bridgeClient,
                dialog,
                sheetRoot,
                palette,
                initialProjects,
                preferredProjectId,
                callbacks
        );
        dialog.setOnDismissListener(d -> callbacks.onDismissed(holder));
        AppThemeStyler.presentBottomSheet(dialog, sheetRoot);
        return holder;
    }

    static final class DispatchSheetHolder {
        final Activity activity;
        final Handler mainHandler;
        final PaMobileBridgeClient bridgeClient;
        final BottomSheetDialog dialog;
        final AppThemeStyler.Palette palette;
        final DispatchCallbacks callbacks;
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
                @NonNull Activity activity,
                @NonNull Handler mainHandler,
                @NonNull PaMobileBridgeClient bridgeClient,
                @NonNull BottomSheetDialog dialog,
                @NonNull View root,
                @NonNull AppThemeStyler.Palette palette,
                @NonNull List<PaMobileModels.AuthorizedProject> initialProjects,
                @Nullable String preferredProjectId,
                @NonNull DispatchCallbacks callbacks
        ) {
            this.activity = activity;
            this.mainHandler = mainHandler;
            this.bridgeClient = bridgeClient;
            this.dialog = dialog;
            this.palette = palette;
            this.callbacks = callbacks;
            this.projects = new ArrayList<>(initialProjects);
            this.selectedProjectId = preferredProjectId;
            this.activeRequestId = PaMobileBridgeClient.newRequestId();

            View handle = root.findViewById(R.id.viewPaDispatchHandle);
            if (handle != null) {
                GradientDrawable hBg = new GradientDrawable();
                hBg.setCornerRadius(MyPaCardBinder.dp(activity, 99));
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

            MyPaCardBinder.styleInsetBox(activity, tvProjectsEmpty, palette);
            MyPaCardBinder.styleInputField(activity, etDispatchText, palette);
            MyPaCardBinder.styleInsetBox(activity, layoutCommitRow, palette);
            tvCommitNote.setTextColor(palette.textSecondary);
            MyPaCardBinder.stylePrimaryButton(btnSubmit, palette);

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

        boolean isShowing() {
            return dialog.isShowing();
        }

        void dismiss() {
            dialog.dismiss();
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
                MyPaCardBinder.stylePrimaryButton(btnSubmit, palette);
                return;
            }

            tvProjectsEmpty.setVisibility(View.GONE);
            btnSubmit.setEnabled(!submitting);
            MyPaCardBinder.stylePrimaryButton(btnSubmit, palette);

            LayoutInflater inflater = LayoutInflater.from(activity);
            for (PaMobileModels.AuthorizedProject project : projects) {
                boolean selected = project.id.equals(selectedProjectId);
                View itemView = inflater.inflate(R.layout.item_my_pa_project_option, layoutProjectList, false);
                if (itemView instanceof MaterialCardView) {
                    MaterialCardView card = (MaterialCardView) itemView;
                    card.setCardElevation(0f);
                    card.setCardBackgroundColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
                    card.setStrokeColor(selected ? palette.primary : palette.stroke);
                    card.setStrokeWidth(MyPaCardBinder.dp(activity, selected ? 2 : 1));
                }

                TextView tvLabel = itemView.findViewById(R.id.tvPaProjectLabel);
                TextView tvBadge = itemView.findViewById(R.id.tvPaProjectSelectBadge);
                TextView tvPath = itemView.findViewById(R.id.tvPaProjectPath);
                TextView tvBaseline = itemView.findViewById(R.id.tvPaProjectBaseline);
                TextView tvVerify = itemView.findViewById(R.id.tvPaProjectVerify);
                TextView tvCommitCap = itemView.findViewById(R.id.tvPaProjectCommitCap);

                String title = project.label.isEmpty() ? project.id : project.label;
                tvLabel.setText(title);
                tvLabel.setTextColor(selected
                        ? MyPaCardBinder.resolveAccentTextColor(palette)
                        : palette.textPrimary);

                tvBadge.setText(selected ? "✦ 已选" : "选择");
                tvBadge.setTextColor(selected
                        ? palette.primaryButtonFg
                        : MyPaCardBinder.resolveAccentTextColor(palette));
                GradientDrawable bBg = new GradientDrawable();
                bBg.setCornerRadius(MyPaCardBinder.dp(activity, 99));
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
                tvCommitCap.setTextColor(project.localCommit
                        ? MyPaCardBinder.resolveAccentTextColor(palette)
                        : palette.textSecondary);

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

            MyPaWorkspaceController.SessionCredentials creds = callbacks.resolveLiveCredentials();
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
                                if (callbacks.isDestroyed()) return;
                                submitting = false;
                                if (dialog.isShowing()) {
                                    dialog.dismiss();
                                }
                                String msg = PaMobileModels.ACTION_STATUS_WAITING_PC.equals(record.status)
                                        ? "派单已进入等待电脑队列，电脑上线后将生成预览供你确认"
                                        : "派单请求已提交，请核对预览后确认执行";
                                callbacks.onDispatchSucceeded(record, msg);
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            mainHandler.post(() -> {
                                if (callbacks.isDestroyed()) return;
                                submitting = false;
                                btnSubmit.setEnabled(true);
                                btnSubmit.setText("提交远程派单");
                                if (error instanceof PaMobileModels.PaApiException) {
                                    PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
                                    if (apiErr.isLoginRequired()) {
                                        dialog.dismiss();
                                        callbacks.onLoginRequired();
                                        return;
                                    }
                                    if (apiErr.isDeviceSessionRequired()) {
                                        dialog.dismiss();
                                        callbacks.onDeviceRevoked();
                                        return;
                                    }
                                    if (apiErr.isConflict()
                                            || apiErr.isPreviewChanged()
                                            || apiErr.isControlNotCurrent()
                                            || apiErr.isProjectScopeChanged()
                                            || apiErr.isRequestIdConflict()) {
                                        activeRequestId = PaMobileBridgeClient.newRequestId();
                                        showSheetError(apiErr.userMessage);
                                        callbacks.onManagementNotice(apiErr.userMessage, true);
                                        callbacks.onRefreshManagementRequested();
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

    static void showTaskDetailSheet(
            @NonNull Activity activity,
            @NonNull Handler mainHandler,
            @NonNull TourAuthSession authSession,
            @NonNull PaDeviceKeyStore keyStore,
            @NonNull PaMobileBridgeClient bridgeClient,
            @NonNull PaMobileModels.PaTaskProjection task,
            boolean isTestPreviewMode,
            boolean snapshotOnline,
            @NonNull Map<String, PaMobileModels.PaTaskProjection> cachedTaskDetails,
            @NonNull DestroyCheck destroyCheck
    ) {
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
        root.setPadding(
                MyPaCardBinder.dp(activity, 20),
                MyPaCardBinder.dp(activity, 16),
                MyPaCardBinder.dp(activity, 20),
                MyPaCardBinder.dp(activity, 24)
        );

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
        tvMeta.setTextColor(MyPaCardBinder.resolveToneColor(meta.tone, palette));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = MyPaCardBinder.dp(activity, 4);
        tvMeta.setLayoutParams(mLp);
        root.addView(tvMeta);

        TextView tvDesc = new TextView(activity);
        tvDesc.setText(meta.description + "（最终人工验收与确认交付仍在电脑端完成）");
        tvDesc.setTextSize(13f);
        tvDesc.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = MyPaCardBinder.dp(activity, 6);
        tvDesc.setLayoutParams(dLp);
        root.addView(tvDesc);

        ProgressBar progress = new ProgressBar(activity);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                MyPaCardBinder.dp(activity, 28),
                MyPaCardBinder.dp(activity, 28)
        );
        pLp.topMargin = MyPaCardBinder.dp(activity, 16);
        progress.setLayoutParams(pLp);
        root.addView(progress);

        TextView tvBody = new TextView(activity);
        tvBody.setTextSize(14f);
        tvBody.setTextColor(palette.textPrimary);
        tvBody.setTextIsSelectable(true);
        tvBody.setLineSpacing(MyPaCardBinder.dp(activity, 3), 1f);
        tvBody.setBackgroundResource(R.drawable.bg_account_field);
        tvBody.setPadding(
                MyPaCardBinder.dp(activity, 14),
                MyPaCardBinder.dp(activity, 12),
                MyPaCardBinder.dp(activity, 14),
                MyPaCardBinder.dp(activity, 12)
        );
        tvBody.setVisibility(View.GONE);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = MyPaCardBinder.dp(activity, 14);
        tvBody.setLayoutParams(bLp);
        root.addView(tvBody);

        MaterialButton btnCopy = new MaterialButton(activity);
        btnCopy.setText("复制交付正文");
        btnCopy.setAllCaps(false);
        btnCopy.setCornerRadius(MyPaCardBinder.dp(activity, 16));
        btnCopy.setBackgroundTintList(ColorStateList.valueOf(palette.primary));
        btnCopy.setTextColor(Color.WHITE);
        btnCopy.setVisibility(View.GONE);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = MyPaCardBinder.dp(activity, 12);
        btnCopy.setLayoutParams(cLp);
        root.addView(btnCopy);

        AppThemeStyler.applyToBottomSheet(activity, root);
        MyPaCardBinder.styleInsetBox(activity, tvBody, palette);
        MyPaCardBinder.stylePrimaryButton(btnCopy, palette);
        AppThemeStyler.presentBottomSheet(dialog, root);

        PaMobileModels.PaTaskProjection cached = cachedTaskDetails.get(task.id);
        if (cached != null && cached.result != null && snapshotOnline) {
            progress.setVisibility(View.GONE);
            bindDetailBody(activity, tvBody, btnCopy, cached, palette);
            return;
        }
        if (task.result != null) {
            progress.setVisibility(View.GONE);
            bindDetailBody(activity, tvBody, btnCopy, task, palette);
            return;
        }
        if (binding == null || accountCred == null || accountCred.trim().isEmpty()) {
            progress.setVisibility(View.GONE);
            bindDetailBody(activity, tvBody, btnCopy, task, palette);
            return;
        }

        PaDeviceKeyStore.DeviceSigner signer = keyStore.createAndroidSigner(userId);
        bridgeClient.fetchTaskDetail(accountCred, binding.deviceId, task.id, signer,
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaTaskProjection>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.PaTaskProjection detail) {
                        mainHandler.post(() -> {
                            if (destroyCheck.isDestroyed() || !dialog.isShowing()) return;
                            progress.setVisibility(View.GONE);
                            if (detail.result != null) {
                                cachedTaskDetails.put(detail.id, detail);
                            }
                            bindDetailBody(activity, tvBody, btnCopy, detail, palette);
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        mainHandler.post(() -> {
                            if (destroyCheck.isDestroyed() || !dialog.isShowing()) return;
                            progress.setVisibility(View.GONE);
                            tvBody.setVisibility(View.VISIBLE);
                            tvBody.setTextColor(palette.textSecondary);
                            tvBody.setText(error.getMessage() == null ? "暂时无法读取任务详情" : error.getMessage());
                        });
                    }
                });
    }

    private static void bindDetailBody(
            @NonNull Activity activity,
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
            MyPaCardBinder.stylePrimaryButton(btnCopy, palette);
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

    static void showDeviceManagementSheet(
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

    static void showThemedConfirmBottomSheet(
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
}
