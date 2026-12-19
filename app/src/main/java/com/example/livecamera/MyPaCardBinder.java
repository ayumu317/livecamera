package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.Map;
import java.util.Set;

/**
 * Package-private card binder and WCAG tone/styling helper for "我的 PA" task cards,
 * queued/remote control action cards, approval boxes, and 4-stage progression strips.
 */
final class MyPaCardBinder {

    interface Callbacks {
        void onConfirmDispatchPreview(@NonNull PaMobileModels.MobileActionRecord action);

        void onReplanAction(@NonNull PaMobileModels.MobileActionRecord action);

        void onOpenTaskDetailById(@NonNull String taskId);

        void onShowTaskDetail(@NonNull PaMobileModels.PaTaskProjection task);

        void onSubmitTaskAnswer(
                @NonNull PaMobileModels.TaskControlItem control,
                @NonNull PaMobileModels.TaskQuestion question,
                @NonNull String answerText,
                @NonNull String draftKey
        );

        void onSubmitTaskApprovalDecision(
                @NonNull PaMobileModels.TaskControlItem control,
                @NonNull PaMobileModels.TaskApproval approval,
                boolean accept,
                @NonNull String flightKey
        );

        void onConfirmAndSubmitStop(
                @NonNull PaMobileModels.TaskControlItem control,
                @NonNull String taskTitle
        );
    }

    private final Activity activity;
    private final Map<String, String> answerDrafts;
    private final Set<String> inFlightActionKeys;
    private final Callbacks callbacks;

    MyPaCardBinder(
            @NonNull Activity activity,
            @NonNull Map<String, String> answerDrafts,
            @NonNull Set<String> inFlightActionKeys,
            @NonNull Callbacks callbacks
    ) {
        this.activity = activity;
        this.answerDrafts = answerDrafts;
        this.inFlightActionKeys = inFlightActionKeys;
        this.callbacks = callbacks;
    }

    void bindActionCard(
            @NonNull View cardView,
            @NonNull PaMobileModels.MobileActionRecord action,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (cardView instanceof MaterialCardView) {
            MaterialCardView mcv = (MaterialCardView) cardView;
            mcv.setCardElevation(0f);
            mcv.setCardBackgroundColor(palette.surface);
            mcv.setStrokeWidth(Math.max(1, dp(activity, 1)));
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
        pillBg.setCornerRadius(dp(activity, 99));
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
            styleInsetBox(activity, layoutPreviewBox, palette);
            tvPreviewHeader.setTextColor(resolveAccentTextColor(palette));
            if (tvPreviewBadge != null) {
                styleStatusPill(activity, tvPreviewBadge, "待确认", PaMobileModels.PhaseTone.WAITING, palette);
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
                callbacks.onConfirmDispatchPreview(action);
            });
        } else {
            layoutPreviewBox.setVisibility(View.GONE);
        }

        if (action.needsReplan()) {
            layoutReplanBox.setVisibility(View.VISIBLE);
            styleWarningBox(activity, layoutReplanBox, palette);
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

            styleOutlinedButton(activity, btnReplan, palette);
            UiMotionHelper.attachSpringPress(btnReplan);
            btnReplan.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                callbacks.onReplanAction(action);
            });
        } else {
            layoutReplanBox.setVisibility(View.GONE);
        }

        if (PaMobileModels.ACTION_STATUS_APPLIED.equals(action.status)) {
            layoutReceiptBox.setVisibility(View.VISIBLE);
            styleInsetBox(activity, layoutReceiptBox, palette);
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
                styleOutlinedButton(activity, btnViewTask, palette);
                UiMotionHelper.attachSpringPress(btnViewTask);
                btnViewTask.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    callbacks.onOpenTaskDetailById(receiptTaskId);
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

    void bindTaskCard(
            @NonNull View card,
            @NonNull PaMobileModels.PaTaskProjection task,
            @NonNull PaMobileModels.ManagementSnapshot currentManagement,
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
            mcv.setStrokeWidth(Math.max(1, dp(activity, 1)));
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
        badgeBg.setCornerRadius(dp(activity, 99));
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

        bindTaskOnlineControls(card, task, control, currentManagement.online, palette, desktopOnline);

        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onShowTaskDetail(task);
        });
    }

    private void bindTaskOnlineControls(
            @NonNull View card,
            @NonNull PaMobileModels.PaTaskProjection task,
            @Nullable PaMobileModels.TaskControlItem control,
            boolean managementOnline,
            @NonNull AppThemeStyler.Palette palette,
            boolean desktopOnline
    ) {
        View layoutControls = card.findViewById(R.id.layoutPaTaskControls);
        if (layoutControls == null) return;

        boolean validControl = desktopOnline
                && managementOnline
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
            styleInsetBox(activity, layoutQuestion, palette);
            tvQuestionLabel.setTextColor(resolveAccentTextColor(palette));
            if (tvQuestionBadge != null) {
                styleStatusPill(activity, tvQuestionBadge, "待回答", PaMobileModels.PhaseTone.WAITING, palette);
            }
            tvQuestionPrompt.setText(question.text);
            tvQuestionPrompt.setTextColor(palette.textPrimary);

            styleInputField(activity, etAnswerInput, palette);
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
                callbacks.onSubmitTaskAnswer(control, question, rawAnswer, draftKey);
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
            styleDangerOutlinedButton(activity, btnStop, palette);
            btnStop.setEnabled(!stopBusy);
            btnStop.setText(stopBusy ? "正在停止…" : "停止任务");
            UiMotionHelper.attachSpringPress(btnStop);
            btnStop.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                callbacks.onConfirmAndSubmitStop(control, task.title);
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
        styleInsetBox(activity, box, palette);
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
            styleStatusPill(activity, tvApprovalBadge, "待确认", PaMobileModels.PhaseTone.WAITING, palette);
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
        styleDangerOutlinedButton(activity, btnReject, palette);
        btnAccept.setEnabled(!busy);
        btnReject.setEnabled(!busy);
        btnAccept.setText(busy ? "处理中…" : "同意校验");
        btnReject.setText("拒绝");

        UiMotionHelper.attachSpringPress(btnAccept);
        UiMotionHelper.attachSpringPress(btnReject);
        btnAccept.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onSubmitTaskApprovalDecision(control, approval, true, flightKey);
        });
        btnReject.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            callbacks.onSubmitTaskApprovalDecision(control, approval, false, flightKey);
        });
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
        stripBg.setCornerRadius(dp(activity, 12));
        if (progress.requiresAttention && progress.tone == PaMobileModels.PhaseTone.WAITING) {
            stripBg.setColor(palette.isDark ? 0xFF2B2112 : 0xFFFFF7E6);
            stripBg.setStroke(Math.max(1, dp(activity, 1)), resolveAmberStrokeColor(palette));
        } else if (progress.tone == PaMobileModels.PhaseTone.DANGER) {
            stripBg.setColor(palette.isDark ? 0xFF341822 : 0xFFFFF1F0);
            stripBg.setStroke(Math.max(1, dp(activity, 1)), palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9);
        } else {
            stripBg.setColor(palette.surfaceElevated);
            stripBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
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

    private void applyStepBar(@NonNull View bar, int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(activity, 4));
        gd.setColor(color);
        bar.setBackground(gd);
    }

    private static void styleStepLabel(@NonNull TextView tv, int color, boolean bold) {
        tv.setTextColor(color);
        tv.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    @NonNull
    static String describeActionKind(@NonNull String kind) {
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
    static String describeActionSummary(@NonNull PaMobileModels.MobileActionRecord action) {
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
    static String defaultTerminalReason(@NonNull String status) {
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
    static String formatBaselineForDisplay(@Nullable String rawBaseline) {
        if (rawBaseline == null || rawBaseline.trim().isEmpty()) {
            return "未记录";
        }
        String clean = rawBaseline.trim();
        if (clean.length() > 10) {
            return PaMobileModels.shortCommitHash(clean) + " (" + clean + ")";
        }
        return clean;
    }

    static int resolveAccentTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    static int resolveAmberStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF855318 : 0xFFF4D49C;
    }

    static void styleStatusPill(
            @NonNull Context context,
            @NonNull TextView pill,
            @NonNull String label,
            @NonNull PaMobileModels.PhaseTone tone,
            @NonNull AppThemeStyler.Palette palette
    ) {
        pill.setText(label);
        pill.setTextColor(resolveToneColor(tone, palette));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(resolveToneBg(tone, palette));
        pill.setBackground(bg);
    }

    static void stylePrimaryButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        AppThemeStyler.stylePrimaryFilledButton(button, palette);
        button.setStrokeWidth(0);
    }

    static void styleNeutralOutlinedButton(
            @NonNull Context context,
            @NonNull MaterialButton button,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.surfaceElevated}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, palette.textPrimary}
        ));
        button.setStrokeWidth(Math.max(1, dp(context, 1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
    }

    static void styleOutlinedButton(
            @NonNull Context context,
            @NonNull MaterialButton button,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.softPrimaryBg}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, resolveAccentTextColor(palette)}
        ));
        button.setStrokeWidth(Math.max(1, dp(context, 1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
    }

    static void styleDangerOutlinedButton(
            @NonNull Context context,
            @NonNull MaterialButton button,
            @NonNull AppThemeStyler.Palette palette
    ) {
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
        button.setStrokeWidth(Math.max(1, dp(context, 1)));
        button.setStrokeColor(ColorStateList.valueOf(dangerStroke));
    }

    static void styleInsetBox(
            @NonNull Context context,
            @NonNull View view,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(context, 16));
        gd.setColor(palette.surfaceElevated);
        gd.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        view.setBackground(gd);
    }

    static void styleWarningBox(
            @NonNull Context context,
            @NonNull View view,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(context, 16));
        gd.setColor(palette.isDark ? 0xFF341822 : 0xFFFFF1F0);
        gd.setStroke(Math.max(1, dp(context, 1)), palette.isDark ? 0xFF7F2D33 : 0xFFFECDC9);
        view.setBackground(gd);
    }

    static void styleInputField(
            @NonNull Context context,
            @NonNull EditText editText,
            @NonNull AppThemeStyler.Palette palette
    ) {
        editText.setTextColor(palette.textPrimary);
        editText.setHintTextColor(palette.textSecondary);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(context, 16));
        gd.setColor(palette.surface);
        gd.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        editText.setBackground(gd);
    }

    static int resolveToneColor(@NonNull PaMobileModels.PhaseTone tone, @NonNull AppThemeStyler.Palette palette) {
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

    static int resolveToneBg(@NonNull PaMobileModels.PhaseTone tone, @NonNull AppThemeStyler.Palette palette) {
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

    static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
