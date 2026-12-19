package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Pure JVM-testable KPI summary and 4-stage timeline helper for the "我的 PA" cockpit workspace.
 * Translates raw desktop task projections, online controls, and queued/remote actions into
 * concise Chinese metrics and progression labels without leaking internal protocol jargon.
 */
public final class MyPaCockpitHelper {

    public static final int STAGE_STOPPED = -1;
    public static final int STAGE_QUEUED = 0;
    public static final int STAGE_RUNNING = 1;
    public static final int STAGE_ATTENTION = 2;
    public static final int STAGE_COMPLETED = 3;

    public static final String LABEL_STAGE_QUEUED = "已排队";
    public static final String LABEL_STAGE_RUNNING = "执行中";
    public static final String LABEL_STAGE_ATTENTION = "待确认";
    public static final String LABEL_STAGE_COMPLETED = "已完成";

    public static final String[] STAGE_LABELS = {
            LABEL_STAGE_QUEUED,
            LABEL_STAGE_RUNNING,
            LABEL_STAGE_ATTENTION,
            LABEL_STAGE_COMPLETED
    };

    private MyPaCockpitHelper() {
    }

    /**
     * Aggregated KPI counts displayed in the My PA cockpit summary bar.
     */
    public static final class CockpitSummary {
        public final int activeTaskCount;
        public final int attentionCount;
        public final int queuedActionCount;
        public final int completedTaskCount;
        public final int totalTaskCount;
        public final int totalActionCount;

        public CockpitSummary(
                int activeTaskCount,
                int attentionCount,
                int queuedActionCount,
                int completedTaskCount,
                int totalTaskCount,
                int totalActionCount
        ) {
            this.activeTaskCount = Math.max(0, activeTaskCount);
            this.attentionCount = Math.max(0, attentionCount);
            this.queuedActionCount = Math.max(0, queuedActionCount);
            this.completedTaskCount = Math.max(0, completedTaskCount);
            this.totalTaskCount = Math.max(0, totalTaskCount);
            this.totalActionCount = Math.max(0, totalActionCount);
        }

        public boolean hasAttention() {
            return attentionCount > 0;
        }

        public boolean hasQueuedActions() {
            return queuedActionCount > 0;
        }

        public boolean isIdle() {
            return activeTaskCount == 0 && attentionCount == 0 && queuedActionCount == 0;
        }

        @NonNull
        public static CockpitSummary empty() {
            return new CockpitSummary(0, 0, 0, 0, 0, 0);
        }
    }

    /**
     * Clean 4-stage progression descriptor for a single task or mobile action card.
     */
    public static final class StageProgress {
        /** 0 = 已排队, 1 = 执行中, 2 = 待确认, 3 = 已完成, -1 = 已中止/取消/过期/拒绝 */
        public final int stageIndex;
        @NonNull public final String stageLabel;
        @NonNull public final String progressionLabel;
        @NonNull public final PaMobileModels.PhaseTone tone;
        public final boolean requiresAttention;

        public StageProgress(
                int stageIndex,
                @NonNull String stageLabel,
                @NonNull String progressionLabel,
                @NonNull PaMobileModels.PhaseTone tone,
                boolean requiresAttention
        ) {
            this.stageIndex = stageIndex;
            this.stageLabel = stageLabel;
            this.progressionLabel = progressionLabel;
            this.tone = tone;
            this.requiresAttention = requiresAttention;
        }

        public boolean isTerminalAbnormal() {
            return stageIndex < 0;
        }
    }

    /**
     * Convenience overload computing cockpit metrics directly from live snapshots.
     * Respects offline privacy: task projections and online controls are only counted while online,
     * whereas queued/offline mobile actions remain counted in both online and offline states.
     */
    @NonNull
    public static CockpitSummary computeSummary(
            @Nullable PaMobileModels.PaTasksSnapshot tasksSnapshot,
            @Nullable PaMobileModels.ManagementSnapshot managementSnapshot
    ) {
        boolean desktopOnline = (tasksSnapshot != null && tasksSnapshot.online)
                || (managementSnapshot != null && managementSnapshot.online);
        List<PaMobileModels.PaTaskProjection> tasks = desktopOnline && tasksSnapshot != null
                ? tasksSnapshot.tasks
                : Collections.emptyList();
        List<PaMobileModels.TaskControlItem> controls = desktopOnline
                && managementSnapshot != null
                && managementSnapshot.online
                ? managementSnapshot.tasks
                : Collections.emptyList();
        List<PaMobileModels.MobileActionRecord> actions = managementSnapshot != null
                ? managementSnapshot.actions
                : Collections.emptyList();
        return computeSummary(tasks, controls, actions);
    }

    /**
     * Pure list-based cockpit KPI calculator. Null lists and null list items are safely ignored.
     */
    @NonNull
    public static CockpitSummary computeSummary(
            @Nullable List<PaMobileModels.PaTaskProjection> tasks,
            @Nullable List<PaMobileModels.TaskControlItem> controls,
            @Nullable List<PaMobileModels.MobileActionRecord> actions
    ) {
        int activeTasks = 0;
        int attention = 0;
        int queuedActions = 0;
        int completedTasks = 0;
        int validTasks = 0;
        int validActions = 0;

        if (tasks != null) {
            for (PaMobileModels.PaTaskProjection task : tasks) {
                if (task == null) {
                    continue;
                }
                validTasks++;
                String phase = normalize(task.phase);
                if (PaMobileModels.PHASE_COMPLETED.equals(phase)) {
                    completedTasks++;
                } else if (PaMobileModels.PHASE_WAITING_REVIEW.equals(phase)
                        || PaMobileModels.PHASE_WAITING_RELEASE.equals(phase)) {
                    attention++;
                } else if (isActiveTaskPhase(phase)) {
                    activeTasks++;
                }
            }
        }

        if (controls != null) {
            for (PaMobileModels.TaskControlItem control : controls) {
                if (control == null) {
                    continue;
                }
                if (control.question != null) {
                    attention++;
                }
                if (!control.approvals.isEmpty()) {
                    attention += control.approvals.size();
                }
            }
        }

        if (actions != null) {
            for (PaMobileModels.MobileActionRecord action : actions) {
                if (action == null) {
                    continue;
                }
                validActions++;
                if (action.needsConfirmation() || action.needsReplan()) {
                    attention++;
                } else if (action.isInProgress()) {
                    queuedActions++;
                }
            }
        }

        return new CockpitSummary(
                activeTasks,
                attention,
                queuedActions,
                completedTasks,
                validTasks,
                validActions
        );
    }

    /**
     * Maps a desktop task (and optional live online control) into the 4-stage Chinese progression model.
     */
    @NonNull
    public static StageProgress resolveTaskStage(
            @Nullable PaMobileModels.PaTaskProjection task,
            @Nullable PaMobileModels.TaskControlItem control
    ) {
        boolean hasQuestion = control != null && control.question != null;
        boolean hasApproval = control != null && !control.approvals.isEmpty();
        if (hasQuestion || hasApproval) {
            String detail;
            if (hasQuestion && hasApproval) {
                detail = "待确认 · 等待回答提问并审批校验";
            } else if (hasQuestion) {
                detail = "待确认 · 等待你的回答";
            } else {
                detail = "待确认 · 等待审批额外校验";
            }
            return new StageProgress(
                    STAGE_ATTENTION,
                    LABEL_STAGE_ATTENTION,
                    detail,
                    PaMobileModels.PhaseTone.WAITING,
                    true
            );
        }

        String phase = task == null ? "" : normalize(task.phase);
        boolean resultAvailable = task != null && task.resultAvailable;
        switch (phase) {
            case PaMobileModels.PHASE_OBSERVED:
            case PaMobileModels.PHASE_QUEUED:
                return new StageProgress(
                        STAGE_QUEUED,
                        LABEL_STAGE_QUEUED,
                        "已排队 · 等待桌面端安排执行",
                        PaMobileModels.PhaseTone.NEUTRAL,
                        false
                );
            case PaMobileModels.PHASE_RUNNING:
                return new StageProgress(
                        STAGE_RUNNING,
                        LABEL_STAGE_RUNNING,
                        "执行中 · 桌面助手正在处理",
                        PaMobileModels.PhaseTone.ACTIVE,
                        false
                );
            case PaMobileModels.PHASE_RETRY_WAIT:
                return new StageProgress(
                        STAGE_RUNNING,
                        LABEL_STAGE_RUNNING,
                        "执行中 · 短暂波动后将自动继续",
                        PaMobileModels.PhaseTone.WAITING,
                        false
                );
            case PaMobileModels.PHASE_WAITING_REVIEW:
                return new StageProgress(
                        STAGE_ATTENTION,
                        LABEL_STAGE_ATTENTION,
                        "待确认 · 阶段结果已就绪，待桌面验收",
                        PaMobileModels.PhaseTone.WAITING,
                        true
                );
            case PaMobileModels.PHASE_WAITING_RELEASE:
                return new StageProgress(
                        STAGE_ATTENTION,
                        LABEL_STAGE_ATTENTION,
                        "待确认 · 已验收，待桌面确认交付正文",
                        PaMobileModels.PhaseTone.WAITING,
                        true
                );
            case PaMobileModels.PHASE_COMPLETED:
                return new StageProgress(
                        STAGE_COMPLETED,
                        LABEL_STAGE_COMPLETED,
                        resultAvailable ? "已完成 · 正文已确认交付" : "已完成 · 等待发送正文",
                        PaMobileModels.PhaseTone.SUCCESS,
                        false
                );
            case PaMobileModels.PHASE_FAILED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "未完成",
                        "执行未完成 · 请回电脑端查看详情",
                        PaMobileModels.PhaseTone.DANGER,
                        false
                );
            case PaMobileModels.PHASE_INTERRUPTED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "已中断",
                        "执行已中断 · 可在电脑端恢复继续",
                        PaMobileModels.PhaseTone.DANGER,
                        false
                );
            case PaMobileModels.PHASE_CANCELLED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "已取消",
                        "已取消 · 该任务已在桌面端取消",
                        PaMobileModels.PhaseTone.NEUTRAL,
                        false
                );
            default:
                return new StageProgress(
                        STAGE_QUEUED,
                        LABEL_STAGE_QUEUED,
                        "已排队 · 正在同步桌面任务状态",
                        PaMobileModels.PhaseTone.NEUTRAL,
                        false
                );
        }
    }

    /**
     * Maps a remote control / dispatch action into the 4-stage Chinese progression model.
     */
    @NonNull
    public static StageProgress resolveActionStage(@Nullable PaMobileModels.MobileActionRecord action) {
        String status = action == null ? "" : normalize(action.status);
        switch (status) {
            case PaMobileModels.ACTION_STATUS_WAITING_PC:
            case "pending":
                return new StageProgress(
                        STAGE_QUEUED,
                        LABEL_STAGE_QUEUED,
                        "已排队 · 等待电脑上线核对范围",
                        PaMobileModels.PhaseTone.WAITING,
                        false
                );
            case PaMobileModels.ACTION_STATUS_READY:
            case PaMobileModels.ACTION_STATUS_APPLYING:
                return new StageProgress(
                        STAGE_RUNNING,
                        LABEL_STAGE_RUNNING,
                        "执行中 · 电脑端正在接收并处理",
                        PaMobileModels.PhaseTone.ACTIVE,
                        false
                );
            case PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION:
                return new StageProgress(
                        STAGE_ATTENTION,
                        LABEL_STAGE_ATTENTION,
                        "待确认 · 请核对下方预览并确认执行",
                        PaMobileModels.PhaseTone.WAITING,
                        true
                );
            case PaMobileModels.ACTION_STATUS_NEEDS_REPLAN:
                return new StageProgress(
                        STAGE_ATTENTION,
                        LABEL_STAGE_ATTENTION,
                        "待确认 · 项目基线已变化，请刷新重选范围",
                        PaMobileModels.PhaseTone.DANGER,
                        true
                );
            case PaMobileModels.ACTION_STATUS_APPLIED:
                return new StageProgress(
                        STAGE_COMPLETED,
                        LABEL_STAGE_COMPLETED,
                        "已完成 · 电脑端已接收本次操作",
                        PaMobileModels.PhaseTone.SUCCESS,
                        false
                );
            case PaMobileModels.ACTION_STATUS_EXPIRED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "已过期",
                        "已过期 · 等待超时，请重新发起",
                        PaMobileModels.PhaseTone.NEUTRAL,
                        false
                );
            case PaMobileModels.ACTION_STATUS_REVOKED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "已撤销",
                        "已撤销 · 设备配对授权已失效",
                        PaMobileModels.PhaseTone.DANGER,
                        false
                );
            case PaMobileModels.ACTION_STATUS_REJECTED:
                return new StageProgress(
                        STAGE_STOPPED,
                        "未接受",
                        "未接受 · 请回电脑端查看任务状态",
                        PaMobileModels.PhaseTone.DANGER,
                        false
                );
            default:
                return new StageProgress(
                        STAGE_QUEUED,
                        LABEL_STAGE_QUEUED,
                        "已排队 · 正在同步操作状态",
                        PaMobileModels.PhaseTone.NEUTRAL,
                        false
                );
        }
    }

    @NonNull
    public static String stageLabelForIndex(int stageIndex) {
        if (stageIndex >= 0 && stageIndex < STAGE_LABELS.length) {
            return STAGE_LABELS[stageIndex];
        }
        return "已结束";
    }

    private static boolean isActiveTaskPhase(@NonNull String phase) {
        return PaMobileModels.PHASE_OBSERVED.equals(phase)
                || PaMobileModels.PHASE_QUEUED.equals(phase)
                || PaMobileModels.PHASE_RUNNING.equals(phase)
                || PaMobileModels.PHASE_RETRY_WAIT.equals(phase);
    }

    @NonNull
    private static String normalize(@Nullable String raw) {
        return raw == null ? "" : raw.trim();
    }
}
