package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AgentTraceSummaryHelperTest {

    @Test
    public void emptyTrace_isHiddenAndInactive() {
        AgentTraceSummaryHelper.TraceSummary nullInputs =
                AgentTraceSummaryHelper.summarize(null, false, null, false);
        assertFalse(nullInputs.visible);
        assertFalse(nullInputs.active);
        assertFalse(nullInputs.hasError);
        assertFalse(nullInputs.hasThinking);
        assertEquals(0, nullInputs.totalSteps);
        assertEquals("", nullInputs.headerText);

        AgentTraceSummaryHelper.TraceSummary blankInputs =
                AgentTraceSummaryHelper.summarize("   \n\t ", false, Collections.emptyList(), true);
        assertFalse(blankInputs.visible);
        assertFalse(blankInputs.active);
        assertEquals("", blankInputs.headerText);
    }

    @Test
    public void thinkingOnly_activeAndCompletedSummaries() {
        AgentTraceSummaryHelper.TraceSummary active = AgentTraceSummaryHelper.summarize(
                "先对比下北泽与涩谷的顺路步行距离",
                true,
                0L,
                Collections.emptyList(),
                false
        );
        assertTrue(active.visible);
        assertTrue(active.active);
        assertTrue(active.hasThinking);
        assertFalse(active.hasError);
        assertEquals("思考中…", active.headerText);
        assertEquals("思考中", active.countBadgeText);

        AgentTraceSummaryHelper.TraceSummary completedNoDuration = AgentTraceSummaryHelper.summarize(
                "已整理 3 个顺路机位优先级",
                false,
                0L,
                Collections.emptyList(),
                true
        );
        assertTrue(completedNoDuration.visible);
        assertFalse(completedNoDuration.active);
        assertTrue(completedNoDuration.hasThinking);
        assertEquals("已完成深度思考", completedNoDuration.headerText);

        AgentTraceSummaryHelper.TraceSummary completedWithDuration = AgentTraceSummaryHelper.summarize(
                "已整理 3 个顺路机位优先级",
                false,
                1420L,
                Collections.emptyList(),
                true
        );
        assertTrue(completedWithDuration.visible);
        assertFalse(completedWithDuration.active);
        assertEquals("已完成深度思考（1.4s）", completedWithDuration.headerText);
    }

    @Test
    public void multiStepTools_runningCompletedAndErrorStates() {
        List<AgentTraceSummaryHelper.TraceStep> runningSteps = Arrays.asList(
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在读取本地巡礼手帐记录",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                ),
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在检索《孤独摇滚！》实景巡礼机位…",
                        AgentTraceSummaryHelper.StepStatus.RUNNING
                )
        );
        AgentTraceSummaryHelper.TraceSummary activeSummary = AgentTraceSummaryHelper.summarize(
                "",
                false,
                runningSteps,
                false
        );
        assertTrue(activeSummary.visible);
        assertTrue(activeSummary.active);
        assertFalse(activeSummary.hasError);
        assertEquals(2, activeSummary.totalSteps);
        assertEquals(1, activeSummary.completedSteps);
        assertEquals(1, activeSummary.runningSteps);
        assertTrue("Expected step number in active header, got: " + activeSummary.headerText,
                activeSummary.headerText.contains("第 2 步") && activeSummary.headerText.endsWith("…"));
        assertEquals("巡礼手帐", activeSummary.steps.get(0).badgeLabel);
        assertEquals("已读取本地巡礼手帐记录", activeSummary.steps.get(0).displayLabel);
        assertEquals("圣地检索", activeSummary.steps.get(1).badgeLabel);

        // Turn completion finalizes any lingering RUNNING step cleanly
        AgentTraceSummaryHelper.TraceSummary completedSummary = AgentTraceSummaryHelper.summarize(
                "",
                false,
                runningSteps,
                true
        );
        assertTrue(completedSummary.visible);
        assertFalse(completedSummary.active);
        assertFalse(completedSummary.hasError);
        assertEquals(0, completedSummary.runningSteps);
        assertEquals(2, completedSummary.completedSteps);
        assertEquals("已完成 2 步工具调用", completedSummary.headerText);
        assertEquals("2 步", completedSummary.countBadgeText);
        assertEquals(AgentTraceSummaryHelper.StepStatus.COMPLETED, completedSummary.steps.get(1).status);
        assertEquals("已检索《孤独摇滚！》实景巡礼机位", completedSummary.steps.get(1).displayLabel);

        // Partial error summary
        List<AgentTraceSummaryHelper.TraceStep> partialErrorSteps = Arrays.asList(
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在读取云端待出行计划",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                ),
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在检索作品实景巡礼机位",
                        AgentTraceSummaryHelper.StepStatus.FAILED
                )
        );
        AgentTraceSummaryHelper.TraceSummary partialError = AgentTraceSummaryHelper.summarize(
                "",
                false,
                partialErrorSteps,
                true
        );
        assertTrue(partialError.visible);
        assertFalse(partialError.active);
        assertTrue(partialError.hasError);
        assertEquals(1, partialError.completedSteps);
        assertEquals(1, partialError.failedSteps);
        assertEquals("已完成 1 步工具调用（1 步异常）", partialError.headerText);
        assertEquals("1 项异常", partialError.countBadgeText);
        assertTrue(partialError.steps.get(1).displayLabel.contains("未能完成"));

        // Failure stage heuristic
        assertTrue(AgentTraceSummaryHelper.looksLikeFailureStage("检索超时，请稍后重试"));
        assertFalse(AgentTraceSummaryHelper.looksLikeFailureStage("巡礼云端对话暂未开放，已自动切换备用模型"));
    }

    @Test
    public void mixedThinkingAndTools_aggregatesCleanlyWithoutRawNoise() {
        List<AgentTraceSummaryHelper.TraceStep> noisySteps = Arrays.asList(
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "search_anime_spots {\"anime_name\":\"孤独摇滚\",\"subject_id\":328609}",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                ),
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在读取云端待出行计划 /api/app/travel-plans HTTP 200 status=ok",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                ),
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "<tool_call>{\"name\":\"propose_add_spots_to_plan\"}</tool_call>",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                )
        );

        AgentTraceSummaryHelper.TraceSummary mixedDone = AgentTraceSummaryHelper.summarize(
                "先核实下北泽机位，再检查当前待出行计划是否有重复站点。",
                false,
                980L,
                noisySteps,
                true
        );
        assertTrue(mixedDone.visible);
        assertFalse(mixedDone.active);
        assertTrue(mixedDone.hasThinking);
        assertFalse(mixedDone.hasError);
        assertEquals(3, mixedDone.totalSteps);
        assertEquals("已思考并完成 3 步检索", mixedDone.headerText);
        assertEquals("3 步", mixedDone.countBadgeText);

        for (AgentTraceSummaryHelper.TraceStep step : mixedDone.steps) {
            assertFalse("Must not leak raw JSON braces: " + step.displayLabel,
                    step.displayLabel.contains("{") || step.displayLabel.contains("}"));
            assertFalse("Must not leak raw API path: " + step.displayLabel,
                    step.displayLabel.contains("/api/"));
            assertFalse("Must not leak raw HTTP status: " + step.displayLabel,
                    step.displayLabel.contains("HTTP"));
            assertFalse("Must not leak raw snake_case tool name: " + step.displayLabel,
                    step.displayLabel.contains("search_anime_spots") || step.displayLabel.contains("propose_add_spots"));
            assertFalse("Must not leak XML tags: " + step.displayLabel,
                    step.displayLabel.contains("<tool_call>"));
        }
        assertEquals("圣地检索", mixedDone.steps.get(0).badgeLabel);
        assertEquals("行程规划", mixedDone.steps.get(1).badgeLabel);
        assertEquals("行程规划", mixedDone.steps.get(2).badgeLabel);

        // Mixed thinking + failed step
        List<AgentTraceSummaryHelper.TraceStep> mixedWithErrorSteps = Arrays.asList(
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "正在检索同作品周边实景机位",
                        AgentTraceSummaryHelper.StepStatus.COMPLETED
                ),
                AgentTraceSummaryHelper.TraceStep.fromRaw(
                        "list_travel_plans java.net.SocketTimeoutException: timeout",
                        AgentTraceSummaryHelper.StepStatus.FAILED
                )
        );
        AgentTraceSummaryHelper.TraceSummary mixedError = AgentTraceSummaryHelper.summarize(
                "正在核对路线顺序",
                false,
                mixedWithErrorSteps,
                true
        );
        assertTrue(mixedError.hasError);
        assertEquals("已思考并完成 1 步检索（1 步异常）", mixedError.headerText);
        assertFalse(mixedError.steps.get(1).displayLabel.contains("SocketTimeoutException"));
    }

    @Test
    public void thumbnailUriNormalizationAndContextResolution_handlesValidAndUnsafeInputs() {
        // Valid local/content/http URIs
        assertEquals(
                "content://media/external/images/media/42",
                AgentTraceSummaryHelper.normalizeThumbnailUri("  content://media/external/images/media/42  ")
        );
        assertEquals(
                "file:///storage/emulated/0/DCIM/Pilgrim/shot_01.jpg",
                AgentTraceSummaryHelper.normalizeThumbnailUri("/storage/emulated/0/DCIM/Pilgrim/shot_01.jpg")
        );
        assertEquals(
                "file:///data/user/0/com.example.livecamera/cache/ref.jpg",
                AgentTraceSummaryHelper.normalizeThumbnailUri("file:/data/user/0/com.example.livecamera/cache/ref.jpg")
        );
        assertEquals(
                "https://cdn.example.com/spots/suga.jpg",
                AgentTraceSummaryHelper.normalizeThumbnailUri("\"https://cdn.example.com/spots/suga.jpg\"")
        );
        assertEquals(
                "android.resource://com.example.livecamera/drawable/sample",
                AgentTraceSummaryHelper.normalizeThumbnailUri("android.resource://com.example.livecamera/drawable/sample")
        );

        // Unsafe / malformed / blank inputs must return ""
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri(null));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("   "));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("null"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("undefined"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("javascript:alert(1)"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("data:image/png;base64,AAAA"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("sha256:abcdef1234567890"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("relative/path/image.jpg"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("file:///"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("content://"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("https://"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("/storage/../etc/passwd"));
        assertEquals("", AgentTraceSummaryHelper.normalizeThumbnailUri("file:///tmp/a\nb.jpg"));

        // Context resolution priority: explicit > sceneEvidence > existingStops > empty
        TourAgentModels.AgentStopItem stopWithPhoto = new TourAgentModels.AgentStopItem(
                "须贺神社", "新宿区", "", 35.6852, 139.7224, "主场景",
                "https://cdn.example.com/stop_suga.jpg", 0, 0, "existing"
        );
        TourAgentModels.SceneEvidence evidenceWithPhoto = new TourAgentModels.SceneEvidence(
                "verified", "verified", "verified",
                "你的名字。", "", "", "", "须贺神社", "01", 120,
                "https://cdn.example.com/evidence_suga.jpg", "", ""
        );
        TourAgentModels.AgentContextSnapshot ctxWithBoth = new TourAgentModels.AgentContextSnapshot(
                "home_result", "你的名字。", 160209, "须贺神社", "", 35.6852, 139.7224,
                0, "", Collections.singletonList(stopWithPhoto), null, "", ""
        ).withSceneEvidence(evidenceWithPhoto);

        assertEquals(
                "file:///storage/emulated/0/photo.jpg",
                AgentTraceSummaryHelper.resolveContextThumbnailUri(ctxWithBoth, "/storage/emulated/0/photo.jpg")
        );
        assertEquals(
                "https://cdn.example.com/evidence_suga.jpg",
                AgentTraceSummaryHelper.resolveContextThumbnailUri(ctxWithBoth, "   ")
        );
        TourAgentModels.AgentContextSnapshot ctxStopOnly = new TourAgentModels.AgentContextSnapshot(
                "travel_plan", "你的名字。", 160209, "须贺神社", "", 35.6852, 139.7224,
                1, "东京巡礼", Collections.singletonList(stopWithPhoto), null, "", ""
        );
        assertEquals(
                "https://cdn.example.com/stop_suga.jpg",
                AgentTraceSummaryHelper.resolveContextThumbnailUri(ctxStopOnly, null)
        );
        assertEquals(
                "",
                AgentTraceSummaryHelper.resolveContextThumbnailUri(TourAgentModels.AgentContextSnapshot.empty(), null)
        );

        // JSON extraction (including corrupted JSON resilience)
        assertEquals(
                "content://com.example.livecamera.fileprovider/photos/diary_1.jpg",
                AgentTraceSummaryHelper.extractThumbnailUriFromContextJson(
                        "{\"source_screen\":\"diary_detail\",\"photo_uri\":\"content://com.example.livecamera.fileprovider/photos/diary_1.jpg\"}"
                )
        );
        assertEquals(
                "file:///storage/emulated/0/diary_cover.jpg",
                AgentTraceSummaryHelper.extractThumbnailUriFromContextJson(
                        "{\"diary_entries\":[{\"work\":\"孤独摇滚！\",\"photo_path\":\"/storage/emulated/0/diary_cover.jpg\"}]}"
                )
        );
        assertEquals("", AgentTraceSummaryHelper.extractThumbnailUriFromContextJson("{broken_json"));
        assertEquals("", AgentTraceSummaryHelper.extractThumbnailUriFromContextJson(null));
    }
}
