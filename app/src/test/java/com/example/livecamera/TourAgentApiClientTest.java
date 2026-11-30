package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class TourAgentApiClientTest {

    private MockWebServer server;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws Exception {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void sendMessage_parsesSseStagesDeltaAndProposalCard() throws Exception {
        List<TourAgentModels.AgentStopItem> stops = Collections.singletonList(
                new TourAgentModels.AgentStopItem(
                        "梦之大桥", "东京都江东区有明", "第 03 话取景地",
                        35.6291, 139.7845, "第 03 话", "", 850, 11, "proposed"
                )
        );
        String expectedHash = TourAgentModels.computeProposalHash(7, stops);
        String sseBody = ""
                + "event: stage\n"
                + "data: {\"label\":\"正在检索同作品周边实景机位\"}\n\n"
                + "event: delta\n"
                + "data: {\"text\":\"已找到 1 处顺路机位。\"}\n\n"
                + "event: card\n"
                + "data: {\"type\":\"action_proposal\",\"id\":\"c1\",\"proposal_id\":\"prop_demo\","
                + "\"proposal_hash\":\"" + expectedHash + "\",\"action_type\":\"travel_plan_add_stops\","
                + "\"title\":\"行程更新提案\",\"subtitle\":\"确认后写入\",\"status\":\"pending_confirmation\","
                + "\"target_plan_id\":7,\"target_plan_title\":\"台场巡礼\","
                + "\"items\":[{\"name\":\"梦之大桥\",\"address\":\"东京都江东区有明\",\"latitude\":35.6291,\"longitude\":139.7845}]}\n\n"
                + "event: done\n"
                + "data: {\"session_id\":\"pa_agent_demo\",\"intent\":\"plan_route\",\"mode\":\"cloud_structured\"}\n\n";

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream; charset=utf-8")
                .setBody(sseBody));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        List<String> stages = new ArrayList<>();
        AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errorRef = new AtomicReference<>();

        client.sendMessage(
                "",
                "帮我排顺路路线",
                "plan_route",
                Collections.emptyList(),
                new TourAgentModels.AgentContextSnapshot(
                        "home_result", "虹咲学园", 296659, "东京国际展示场", "有明",
                        35.6298, 139.7942, 7, "台场巡礼", null, null, "", ""
                ),
                "bearer-demo-cred",
                "tester",
                new TourAgentApiClient.StreamCallback() {
                    @Override
                    public void onStage(@NonNull String stageLabel) {
                        stages.add(stageLabel);
                    }

                    @Override
                    public void onDelta(@NonNull String textChunk) {
                    }

                    @Override
                    public void onCard(@NonNull TourAgentModels.AgentCard card) {
                    }

                    @Override
                    public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        resultRef.set(result);
                        latch.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        errorRef.set(error);
                        latch.countDown();
                    }
                }
        );

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errorRef.get());
        TourAgentModels.AgentTurnResult result = resultRef.get();
        assertNotNull(result);
        assertEquals("pa_agent_demo", result.sessionId);
        assertEquals(1, stages.size());
        assertEquals("已找到 1 处顺路机位。", result.reply);
        assertEquals(1, result.cards.size());
        assertEquals("action_proposal", result.cards.get(0).type);
        assertEquals("pending_confirmation", result.cards.get(0).status);
        assertEquals(expectedHash, result.cards.get(0).proposalHash);

        RecordedRequest recorded = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(recorded);
        assertEquals("/api/app/agent/chat", recorded.getPath());
        assertEquals("Bearer bearer-demo-cred", recorded.getHeader("Authorization"));
    }

    @Test
    public void confirmAction_submitsSignedProposalHashAndParsesResult() throws Exception {
        List<TourAgentModels.AgentStopItem> stops = Collections.singletonList(
                new TourAgentModels.AgentStopItem(
                        "梦之大桥", "有明", "第 03 话", 35.6291, 139.7845, "第 03 话", "", 850, 11, "proposed"
                )
        );
        String hash = TourAgentModels.computeProposalHash(7, stops);
        TourAgentModels.AgentCard proposal = new TourAgentModels.AgentCard(
                "action_proposal", "c1", "prop_77", hash, "travel_plan_add_stops",
                "行程更新提案", "确认后写入", "pending_confirmation",
                7, "台场巡礼", false, "确认加入行程", "暂不写入",
                null, null, stops, "", ""
        );

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"message\":\"已成功加入 1 处巡礼机位\",\"data\":{\"proposal_id\":\"prop_77\",\"status\":\"confirmed\",\"plan_id\":7,\"plan_name\":\"台场巡礼\",\"added_count\":1,\"skipped_count\":0}}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentActionConfirmResult> resRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.confirmAction(proposal, 7, "台场巡礼", "bearer-demo-cred", new TourAgentApiClient.ConfirmCallback() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.AgentActionConfirmResult result) {
                resRef.set(result);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        assertNotNull(resRef.get());
        assertEquals("confirmed", resRef.get().status);
        assertEquals(1, resRef.get().addedCount);

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("/api/app/agent/actions/prop_77/confirm", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains(hash));
        assertTrue(body.contains("\"target_plan_id\":7"));
    }

    @Test
    public void contextSnapshot_roundTripsJsonCleanly() {
        TourAgentModels.AgentContextSnapshot original = new TourAgentModels.AgentContextSnapshot(
                "home_result", "虹咲学园", 296659, "东京国际展示场", "有明 3-11-1",
                35.6298, 139.7942, 7, "台场巡礼", null, null, "查附近机位", "nearby_spots"
        );
        TourAgentModels.AgentContextSnapshot restored =
                TourAgentModels.AgentContextSnapshot.fromJsonString(original.toJsonString());
        assertEquals("《虹咲学园》· 东京国际展示场", restored.buildContextLabel());
        assertEquals(296659, restored.subjectId);
        assertEquals(7, restored.travelPlanId);
        assertEquals("nearby_spots", restored.initialIntent);
        assertFalse(TourAgentModels.AgentContextSnapshot.empty().hasVisibleContext());
    }

    @Test
    public void trimHistoryToBudget_preservesRecentTurnsWithin300kAndTrimsUnderTightLimit() {
        List<TourAgentModels.AgentChatMessage> history = new ArrayList<>();
        StringBuilder longBlock = new StringBuilder();
        for (int i = 0; i < 4000; i++) longBlock.append("巡礼路线记录");
        for (int i = 0; i < 6; i++) {
            history.add(new TourAgentModels.AgentChatMessage(i % 2 == 0, "Turn " + i + " " + longBlock, null, ""));
        }
        List<TourAgentModels.AgentChatMessage> full300k = OpenCodeDirectClient.trimHistoryToBudget(
                history, "system", "user", AgentModelSettings.DEFAULT_CONTEXT_WINDOW_TOKENS
        );
        assertEquals(6, full300k.size());

        List<TourAgentModels.AgentChatMessage> tight16k = OpenCodeDirectClient.trimHistoryToBudget(
                history, "system", "user", AgentModelSettings.MIN_CONTEXT_WINDOW_TOKENS
        );
        assertTrue(tight16k.size() < 6);
        assertTrue(tight16k.size() >= 1);
        assertTrue(tight16k.get(tight16k.size() - 1).text.startsWith("Turn 5"));
    }

    @Test
    public void contextCompactor_measuresLiveUsageAndSplitsCleanly() {
        List<TourAgentModels.AgentChatMessage> msgs = new ArrayList<>();
        StringBuilder block = new StringBuilder();
        for (int i = 0; i < 600; i++) block.append("东京国际展示场圣地巡礼");
        for (int i = 0; i < 6; i++) {
            msgs.add(new TourAgentModels.AgentChatMessage(i % 2 == 0, "轮次" + i + ":" + block, null, ""));
        }

        AgentContextCompactor.ContextUsageSnapshot usage = AgentContextCompactor.measure(
                "系统与APP状态", "", msgs, "草稿输入", 16_000, 0, 0
        );
        assertTrue(usage.totalUsedTokens > 0);
        assertTrue(usage.usagePercent >= 80);
        assertTrue(usage.shouldAutoCompact(80));
        assertEquals("300K", AgentContextCompactor.formatTokenCount(300_000));
        assertEquals("1M", AgentContextCompactor.formatTokenCount(1_000_000));

        AgentContextCompactor.CompactionSplit split = AgentContextCompactor.planSplit(msgs, true);
        assertTrue(split.canCompact());
        assertEquals(4, split.turnsToFold.size());
        assertEquals(2, split.turnsToKeep.size());

        String summary = AgentContextCompactor.buildDeterministicSummary(
                "", split.turnsToFold, TourAgentModels.AgentContextSnapshot.empty()
        );
        assertTrue(summary.contains("轮次0"));
        assertTrue(summary.length() <= 1400);
    }

    @Test
    public void openCodeDirectClient_executesMultiRoundAppToolCalls() throws Exception {
        // Round 1: model requests get_app_state tool
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"cmpl_1\",\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":null,\"tool_calls\":[{\"id\":\"call_app_1\",\"type\":\"function\",\"function\":{\"name\":\"get_app_state\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}"));
        // Round 2: model consumes tool output and replies cleanly
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"cmpl_2\",\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"已为你读取当前手帐共 3 篇，主题为晴空天蓝。\"},\"finish_reason\":\"stop\"}]}"));

        OpenCodeDirectClient direct = new OpenCodeDirectClient(null);
        AgentModelSettings.ResolvedEndpoint ep = new AgentModelSettings.ResolvedEndpoint(
                AgentModelSettings.PROVIDER_OPENCODE_GO,
                "DeepSeek V4.1 Flash",
                server.url("/v1").toString(),
                "deepseek-v4.1-flash",
                AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                "demo-test-cred",
                "medium",
                true,
                false,
                300_000
        );

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> toolCalled = new AtomicReference<>("");
        AtomicReference<String> finalText = new AtomicReference<>("");
        AtomicReference<Exception> errRef = new AtomicReference<>();

        direct.streamChatWithTools(
                ep,
                "sess_tool_test",
                "system",
                "帮我看看APP里的手帐数量",
                Collections.emptyList(),
                AppAgentBridge.buildOpenAiToolsSchema(),
                (toolName, args) -> {
                    toolCalled.set(toolName);
                    return "{\"ok\":true,\"total_diary_count\":3,\"color_theme_label\":\"晴空天蓝\"}";
                },
                new OpenCodeDirectClient.ChatStreamCallback() {
                    @Override
                    public void onReasoningDelta(@NonNull String reasoningChunk) {
                    }

                    @Override
                    public void onContentDelta(@NonNull String contentChunk) {
                    }

                    @Override
                    public void onComplete(@NonNull String fullReasoning, @NonNull String fullContent, @NonNull String resolvedModel) {
                        finalText.set(fullContent);
                        latch.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        errRef.set(error);
                        latch.countDown();
                    }
                }
        );

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        assertEquals("get_app_state", toolCalled.get());
        assertTrue(finalText.get().contains("3 篇"));
        assertEquals(8, AppAgentBridge.buildOpenAiToolsSchema().size());
        assertEquals(AppThemeStyler.THEME_DARK, AppAgentBridge.normalizeThemeValue("暗夜模式"));
        assertEquals("ANIME", AppAgentBridge.normalizeIdentifyMode("动漫圣地"));
    }
}
