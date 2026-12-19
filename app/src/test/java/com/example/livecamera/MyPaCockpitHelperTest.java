package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MyPaCockpitHelperTest {

    @Test
    public void computeSummary_nullAndEmptyInputs_returnsZeroedIdleSummary() {
        MyPaCockpitHelper.CockpitSummary fromNullLists =
                MyPaCockpitHelper.computeSummary(null, null, null);
        assertEquals(0, fromNullLists.activeTaskCount);
        assertEquals(0, fromNullLists.attentionCount);
        assertEquals(0, fromNullLists.queuedActionCount);
        assertEquals(0, fromNullLists.completedTaskCount);
        assertEquals(0, fromNullLists.totalTaskCount);
        assertEquals(0, fromNullLists.totalActionCount);
        assertFalse(fromNullLists.hasAttention());
        assertFalse(fromNullLists.hasQueuedActions());
        assertTrue(fromNullLists.isIdle());

        MyPaCockpitHelper.CockpitSummary fromEmptyLists = MyPaCockpitHelper.computeSummary(
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
        assertTrue(fromEmptyLists.isIdle());
        assertFalse(fromEmptyLists.hasAttention());

        MyPaCockpitHelper.CockpitSummary fromNullSnapshots =
                MyPaCockpitHelper.computeSummary(
                        (PaMobileModels.PaTasksSnapshot) null,
                        (PaMobileModels.ManagementSnapshot) null
                );
        assertTrue(fromNullSnapshots.isIdle());
    }

    @Test
    public void computeSummary_mixedTasksControlsAndActions_countsAllBucketsAccurately() {
        List<PaMobileModels.PaTaskProjection> tasks = new ArrayList<>();
        tasks.add(null);
        tasks.add(task("t-obs", PaMobileModels.PHASE_OBSERVED, false));
        tasks.add(task("t-q", PaMobileModels.PHASE_QUEUED, false));
        tasks.add(task("t-run", PaMobileModels.PHASE_RUNNING, false));
        tasks.add(task("t-retry", PaMobileModels.PHASE_RETRY_WAIT, false));
        tasks.add(task("t-rev", PaMobileModels.PHASE_WAITING_REVIEW, false));
        tasks.add(task("t-rel", PaMobileModels.PHASE_WAITING_RELEASE, false));
        tasks.add(task("t-done", PaMobileModels.PHASE_COMPLETED, true));
        tasks.add(task("t-fail", PaMobileModels.PHASE_FAILED, false));
        tasks.add(task("t-cancel", PaMobileModels.PHASE_CANCELLED, false));

        PaMobileModels.TaskControlItem controlWithQuestionAndTwoApprovals = new PaMobileModels.TaskControlItem(
                "t-run",
                "in-1",
                true,
                new PaMobileModels.TaskQuestion("q-1", "style", "保留圆角？"),
                null,
                Arrays.asList(
                        new PaMobileModels.TaskApproval("ap-1", "h1", null),
                        new PaMobileModels.TaskApproval("ap-2", "h2", null)
                )
        );
        PaMobileModels.TaskControlItem stopOnlyControl = new PaMobileModels.TaskControlItem(
                "t-retry",
                "in-2",
                true,
                null,
                null,
                null
        );

        List<PaMobileModels.MobileActionRecord> actions = Arrays.asList(
                null,
                action("a-wait", PaMobileModels.ACTION_STATUS_WAITING_PC),
                action("a-ready", PaMobileModels.ACTION_STATUS_READY),
                action("a-apply", PaMobileModels.ACTION_STATUS_APPLYING),
                action("a-confirm", PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION),
                action("a-replan", PaMobileModels.ACTION_STATUS_NEEDS_REPLAN),
                action("a-done", PaMobileModels.ACTION_STATUS_APPLIED),
                action("a-exp", PaMobileModels.ACTION_STATUS_EXPIRED),
                action("a-rej", PaMobileModels.ACTION_STATUS_REJECTED)
        );

        MyPaCockpitHelper.CockpitSummary summary = MyPaCockpitHelper.computeSummary(
                tasks,
                Arrays.asList(null, controlWithQuestionAndTwoApprovals, stopOnlyControl),
                actions
        );

        // Active tasks: observed + queued + running + retry_wait = 4
        assertEquals(4, summary.activeTaskCount);
        // Attention: waiting_review(1) + waiting_release(1) + question(1) + 2 approvals + requires_confirmation(1) + needs_replan(1) = 7
        assertEquals(7, summary.attentionCount);
        // Queued / in-flight actions: waiting_pc + ready + applying = 3
        assertEquals(3, summary.queuedActionCount);
        // Completed tasks: 1
        assertEquals(1, summary.completedTaskCount);
        assertEquals(9, summary.totalTaskCount);
        assertEquals(8, summary.totalActionCount);
        assertTrue(summary.hasAttention());
        assertTrue(summary.hasQueuedActions());
        assertFalse(summary.isIdle());
    }

    @Test
    public void computeSummary_offlineSnapshots_ignoresStaleTasksButKeepsOfflineQueuedActions() {
        PaMobileModels.PaTasksSnapshot offlineTasks = new PaMobileModels.PaTasksSnapshot(
                false,
                2L,
                Collections.singletonList(task("t-stale", PaMobileModels.PHASE_RUNNING, false))
        );
        PaMobileModels.ManagementSnapshot offlineMgmt = new PaMobileModels.ManagementSnapshot(
                false,
                Collections.emptyList(),
                Collections.singletonList(new PaMobileModels.TaskControlItem(
                        "t-stale",
                        "in-1",
                        true,
                        new PaMobileModels.TaskQuestion("q-1", null, "stale?"),
                        null,
                        null
                )),
                Arrays.asList(
                        action("a-wait", PaMobileModels.ACTION_STATUS_WAITING_PC),
                        action("a-replan", PaMobileModels.ACTION_STATUS_NEEDS_REPLAN)
                ),
                2L,
                1L,
                ""
        );

        MyPaCockpitHelper.CockpitSummary summary =
                MyPaCockpitHelper.computeSummary(offlineTasks, offlineMgmt);

        assertEquals(0, summary.activeTaskCount);
        assertEquals(0, summary.completedTaskCount);
        assertEquals(1, summary.queuedActionCount);
        assertEquals(1, summary.attentionCount);
        assertTrue(summary.hasAttention());
        assertTrue(summary.hasQueuedActions());
    }

    @Test
    public void resolveTaskStage_mapsAllPhasesAndControlOverridesCleanly() {
        MyPaCockpitHelper.StageProgress queued =
                MyPaCockpitHelper.resolveTaskStage(task("t1", PaMobileModels.PHASE_QUEUED, false), null);
        assertEquals(MyPaCockpitHelper.STAGE_QUEUED, queued.stageIndex);
        assertEquals("已排队", queued.stageLabel);
        assertFalse(queued.requiresAttention);

        MyPaCockpitHelper.StageProgress running =
                MyPaCockpitHelper.resolveTaskStage(task("t2", PaMobileModels.PHASE_RUNNING, false), null);
        assertEquals(MyPaCockpitHelper.STAGE_RUNNING, running.stageIndex);
        assertEquals("执行中", running.stageLabel);
        assertFalse(running.requiresAttention);

        // Running task with an active question elevates to 待确认
        PaMobileModels.TaskControlItem questionControl = new PaMobileModels.TaskControlItem(
                "t2", "in-1", true,
                new PaMobileModels.TaskQuestion("q-1", null, "需要确认么？"),
                null, null
        );
        MyPaCockpitHelper.StageProgress waitingAnswer =
                MyPaCockpitHelper.resolveTaskStage(task("t2", PaMobileModels.PHASE_RUNNING, false), questionControl);
        assertEquals(MyPaCockpitHelper.STAGE_ATTENTION, waitingAnswer.stageIndex);
        assertEquals("待确认", waitingAnswer.stageLabel);
        assertTrue(waitingAnswer.requiresAttention);
        assertTrue(waitingAnswer.progressionLabel.contains("回答"));

        // Running task with approval elevates to 待确认
        PaMobileModels.TaskControlItem approvalControl = new PaMobileModels.TaskControlItem(
                "t2", "in-1", false, null,
                new PaMobileModels.TaskApproval("ap-1", "h1", null),
                null
        );
        MyPaCockpitHelper.StageProgress waitingApproval =
                MyPaCockpitHelper.resolveTaskStage(task("t2", PaMobileModels.PHASE_RUNNING, false), approvalControl);
        assertEquals(MyPaCockpitHelper.STAGE_ATTENTION, waitingApproval.stageIndex);
        assertEquals("待确认", waitingApproval.stageLabel);
        assertTrue(waitingApproval.requiresAttention);
        assertTrue(waitingApproval.progressionLabel.contains("校验"));

        MyPaCockpitHelper.StageProgress review =
                MyPaCockpitHelper.resolveTaskStage(task("t3", PaMobileModels.PHASE_WAITING_REVIEW, false), null);
        assertEquals(MyPaCockpitHelper.STAGE_ATTENTION, review.stageIndex);
        assertEquals("待确认", review.stageLabel);
        assertTrue(review.requiresAttention);

        MyPaCockpitHelper.StageProgress completed =
                MyPaCockpitHelper.resolveTaskStage(task("t4", PaMobileModels.PHASE_COMPLETED, true), null);
        assertEquals(MyPaCockpitHelper.STAGE_COMPLETED, completed.stageIndex);
        assertEquals("已完成", completed.stageLabel);
        assertFalse(completed.requiresAttention);
        assertEquals(PaMobileModels.PhaseTone.SUCCESS, completed.tone);

        MyPaCockpitHelper.StageProgress failed =
                MyPaCockpitHelper.resolveTaskStage(task("t5", PaMobileModels.PHASE_FAILED, false), null);
        assertEquals(MyPaCockpitHelper.STAGE_STOPPED, failed.stageIndex);
        assertTrue(failed.isTerminalAbnormal());
        assertEquals(PaMobileModels.PhaseTone.DANGER, failed.tone);
    }

    @Test
    public void resolveActionStage_mapsLifecycleWithoutInternalJargon() {
        MyPaCockpitHelper.StageProgress waiting =
                MyPaCockpitHelper.resolveActionStage(action("a1", PaMobileModels.ACTION_STATUS_WAITING_PC));
        assertEquals(MyPaCockpitHelper.STAGE_QUEUED, waiting.stageIndex);
        assertEquals("已排队", waiting.stageLabel);
        assertFalse(waiting.progressionLabel.contains("waiting_pc"));

        MyPaCockpitHelper.StageProgress applying =
                MyPaCockpitHelper.resolveActionStage(action("a2", PaMobileModels.ACTION_STATUS_APPLYING));
        assertEquals(MyPaCockpitHelper.STAGE_RUNNING, applying.stageIndex);
        assertEquals("执行中", applying.stageLabel);
        assertFalse(applying.progressionLabel.contains("applying"));

        MyPaCockpitHelper.StageProgress confirm =
                MyPaCockpitHelper.resolveActionStage(action("a3", PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION));
        assertEquals(MyPaCockpitHelper.STAGE_ATTENTION, confirm.stageIndex);
        assertEquals("待确认", confirm.stageLabel);
        assertTrue(confirm.requiresAttention);
        assertFalse(confirm.progressionLabel.contains("requires_confirmation"));

        MyPaCockpitHelper.StageProgress replan =
                MyPaCockpitHelper.resolveActionStage(action("a4", PaMobileModels.ACTION_STATUS_NEEDS_REPLAN));
        assertEquals(MyPaCockpitHelper.STAGE_ATTENTION, replan.stageIndex);
        assertEquals("待确认", replan.stageLabel);
        assertTrue(replan.requiresAttention);
        assertEquals(PaMobileModels.PhaseTone.DANGER, replan.tone);
        assertFalse(replan.progressionLabel.contains("needs_replan"));

        MyPaCockpitHelper.StageProgress applied =
                MyPaCockpitHelper.resolveActionStage(action("a5", PaMobileModels.ACTION_STATUS_APPLIED));
        assertEquals(MyPaCockpitHelper.STAGE_COMPLETED, applied.stageIndex);
        assertEquals("已完成", applied.stageLabel);
        assertEquals(PaMobileModels.PhaseTone.SUCCESS, applied.tone);

        MyPaCockpitHelper.StageProgress expired =
                MyPaCockpitHelper.resolveActionStage(action("a6", PaMobileModels.ACTION_STATUS_EXPIRED));
        assertEquals(MyPaCockpitHelper.STAGE_STOPPED, expired.stageIndex);
        assertTrue(expired.isTerminalAbnormal());
        assertEquals("已过期", expired.stageLabel);

        assertEquals("已排队", MyPaCockpitHelper.stageLabelForIndex(0));
        assertEquals("执行中", MyPaCockpitHelper.stageLabelForIndex(1));
        assertEquals("待确认", MyPaCockpitHelper.stageLabelForIndex(2));
        assertEquals("已完成", MyPaCockpitHelper.stageLabelForIndex(3));
        assertEquals("已结束", MyPaCockpitHelper.stageLabelForIndex(-1));
    }

    private static PaMobileModels.PaTaskProjection task(String id, String phase, boolean resultAvailable) {
        return new PaMobileModels.PaTaskProjection(
                id,
                "任务 " + id,
                phase,
                "2026-12-01T07:30:00Z",
                resultAvailable,
                resultAvailable ? "正文内容" : null
        );
    }

    private static PaMobileModels.MobileActionRecord action(String id, String status) {
        return new PaMobileModels.MobileActionRecord(
                id,
                PaMobileModels.ACTION_KIND_DISPATCH,
                status,
                "2026-12-01T08:00:00Z",
                0L,
                "2026-12-01T07:30:00Z",
                "2026-12-01T07:31:00Z",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }
}
