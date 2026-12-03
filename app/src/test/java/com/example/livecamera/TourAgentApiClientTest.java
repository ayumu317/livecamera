package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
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

    @Test
    public void chat_jsonAskSceneAndExplainDetailParsesSceneEvidenceAndSavedProposal() throws Exception {
        String jsonResp = "{\"code\":200,\"success\":true,\"data\":{"
                + "\"session_id\":\"pa_scene_1\","
                + "\"intent\":\"explain_detail\","
                + "\"stages\":[\"正在检索同作品周边实景机位\"],"
                + "\"reply\":\"东京国际展示场是《虹咲学园》有点位记录的地点。\\n\\n作品详细解读 · 含剧情资料\\n角色日常舞台。\","
                + "\"model\":\"deepseek-v4.1-flash\","
                + "\"mode\":\"cloud_llm\","
                + "\"scene_evidence\":{"
                + "\"work_status\":\"verified\",\"spot_status\":\"verified\",\"scene_status\":\"verified\","
                + "\"work_name\":\"Love Live! 虹咲学园学园偶像同好会\",\"work_url\":\"https://bgm.tv/subject/296659\","
                + "\"release_date\":\"2020-10-03\",\"platform\":\"TV\",\"spot_name\":\"东京国际展示场\","
                + "\"episode\":\"1\",\"seconds\":185,\"image_url\":\"https://image.anitabi.cn/pt1.jpg\","
                + "\"source_url\":\"https://anitabi.cn/map?c=296659&pid=pt_big_sight\""
                + "},"
                + "\"cards\":[{\"type\":\"action_proposal\",\"id\":\"card_p1\",\"proposal_id\":\"prop_saved_1\","
                + "\"proposal_hash\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\","
                + "\"action_type\":\"travel_plan_add_stops\",\"title\":\"行程更新提案\",\"subtitle\":\"确认后写入\","
                + "\"status\":\"pending_confirmation\",\"target_plan_id\":12,\"target_plan_title\":\"台场巡礼\","
                + "\"expires_at\":\"2026-12-02T10:00:00Z\",\"skipped_count\":1,"
                + "\"items\":[{\"name\":\"梦之大桥\",\"address\":\"有明\",\"latitude\":35.6291,\"longitude\":139.7845}]}]"
                + "}}";
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(jsonResp));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "home_result", "虹咲学园", 296659, "东京国际展示场", "有明",
                35.6298, 139.7942, 12, "台场巡礼", null, null, "", ""
        ).withSpotConfirmed(true, "pt_big_sight");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.chat("pa_scene_1", "", "explain_detail", Collections.emptyList(), ctx, "account-cred-1", "u1",
                new TourAgentApiClient.ApiCallback<TourAgentModels.AgentTurnResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.AgentTurnResult result) {
                        resultRef.set(result);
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
        TourAgentModels.AgentTurnResult turn = resultRef.get();
        assertNotNull(turn);
        assertEquals("explain_detail", turn.intent);
        assertNotNull(turn.sceneEvidence);
        assertTrue(turn.sceneEvidence.isWorkVerified());
        assertTrue(turn.sceneEvidence.isSpotVerified());
        assertTrue(turn.sceneEvidence.isSceneVerified());
        assertEquals("1", turn.sceneEvidence.episode);
        assertEquals(Integer.valueOf(185), turn.sceneEvidence.seconds);
        assertEquals("03:05", turn.sceneEvidence.formatTimestamp());
        assertEquals("https://anitabi.cn/map?c=296659&pid=pt_big_sight", turn.sceneEvidence.sourceUrl);
        assertNotNull(turn.savedProposal);
        assertEquals("prop_saved_1", turn.savedProposal.proposalId);
        assertEquals(12, turn.savedProposal.targetPlanId);
        assertEquals(1, turn.savedProposal.skippedCount);

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("application/json", req.getHeader("Accept"));
        JsonObject sent = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals("explain_detail", sent.get("intent").getAsString());
        JsonObject sentCtx = sent.getAsJsonObject("context");
        assertEquals(296659, sentCtx.get("subject_id").getAsInt());
        assertTrue(sentCtx.get("spot_confirmed").getAsBoolean());
        assertEquals("pt_big_sight", sentCtx.get("point_id").getAsString());
    }

    @Test
    public void chatStream_parsesAskSceneSseDoneWithSceneEvidence() throws Exception {
        String sseBody = ""
                + "event: stage\n"
                + "data: {\"label\":\"正在检索同作品周边实景机位\"}\n\n"
                + "event: delta\n"
                + "data: {\"text\":\"已核实作品为《虹咲学园》。选定机位后再确认取景关联。\"}\n\n"
                + "event: done\n"
                + "data: {\"session_id\":\"pa_sse_scene\",\"intent\":\"ask_scene\",\"model\":\"pilgrimage-navigator-structured\",\"mode\":\"cloud_structured\","
                + "\"scene_evidence\":{\"work_status\":\"verified\",\"spot_status\":\"unconfirmed\",\"scene_status\":\"unverified\","
                + "\"work_name\":\"虹咲学园\",\"work_url\":\"https://bgm.tv/subject/296659\",\"spot_name\":\"有明\",\"episode\":\"\",\"seconds\":null,\"image_url\":\"\",\"source_url\":\"\"}}\n\n";

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream; charset=utf-8")
                .setBody(sseBody));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "home_result", "虹咲学园", 296659, "有明", "", null, null, 0, "", null, null, "", ""
        );
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.chatStream("", "", "ask_scene", Collections.emptyList(), ctx, null, "anon",
                new TourAgentApiClient.StreamCallback() {
                    @Override
                    public void onStage(@NonNull String stageLabel) {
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
                        errRef.set(error);
                        latch.countDown();
                    }
                });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        TourAgentModels.AgentTurnResult result = resultRef.get();
        assertNotNull(result);
        assertEquals("ask_scene", result.intent);
        assertNotNull(result.sceneEvidence);
        assertTrue(result.sceneEvidence.isWorkVerified());
        assertEquals("unconfirmed", result.sceneEvidence.spotStatus);
        assertFalse(result.sceneEvidence.isSceneVerified());

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        JsonObject sent = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals("ask_scene", sent.get("intent").getAsString());
        assertFalse(sent.getAsJsonObject("context").get("spot_confirmed").getAsBoolean());
    }

    @Test
    public void submitCorrection_distinguishesRememberFalseAndRememberTrueWithFingerprint() throws Exception {
        String fp = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789";
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":{"
                        + "\"correction\":{\"work_name\":\"用户更正作品\",\"spot_name\":\"用户更正机位\",\"subject_id\":0,\"point_id\":\"\"},"
                        + "\"remembered\":false,\"session_id\":\"pa_corr_1\",\"intent\":\"ask_scene\","
                        + "\"reply\":\"作品资料待确认。\",\"cards\":[],\"model\":\"pilgrimage-navigator-structured\",\"mode\":\"cloud_structured\","
                        + "\"scene_evidence\":{\"work_status\":\"unverified\",\"spot_status\":\"unverified\",\"scene_status\":\"unverified\",\"work_name\":\"用户更正作品\",\"spot_name\":\"用户更正机位\"}}}"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":{"
                        + "\"correction\":{\"work_name\":\"吹响！上低音号\",\"spot_name\":\"宇治桥\",\"subject_id\":115908,\"point_id\":\"pt_uji\"},"
                        + "\"remembered\":true,\"session_id\":\"pa_corr_2\",\"intent\":\"ask_scene\","
                        + "\"reply\":\"宇治桥是《吹响！上低音号》有点位记录的地点。\",\"cards\":[{\"type\":\"spot_list\",\"id\":\"s1\",\"title\":\"周边\",\"spots\":[{\"name\":\"宇治神社\",\"latitude\":34.892,\"longitude\":135.811}]}],"
                        + "\"model\":\"pilgrimage-navigator-structured\",\"mode\":\"cloud_structured\","
                        + "\"scene_evidence\":{\"work_status\":\"verified\",\"spot_status\":\"verified\",\"scene_status\":\"unverified\",\"work_name\":\"吹响！上低音号\",\"spot_name\":\"宇治桥\"}}}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());

        // 1. remember=false: fingerprint must NOT be sent
        CountDownLatch latch1 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.CorrectionResult> res1 = new AtomicReference<>();
        client.submitCorrection("account-cred-a", "用户更正作品", 0, "用户更正机位", "", false, fp,
                new TourAgentApiClient.ApiCallback<TourAgentModels.CorrectionResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.CorrectionResult result) {
                        res1.set(result);
                        latch1.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        latch1.countDown();
                    }
                });
        assertTrue(latch1.await(5, TimeUnit.SECONDS));
        assertNotNull(res1.get());
        assertFalse(res1.get().remembered);
        assertEquals("unverified", res1.get().sceneEvidence.spotStatus);

        RecordedRequest req1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/corrections", req1.getPath());
        JsonObject body1 = JsonParser.parseString(req1.getBody().readUtf8()).getAsJsonObject();
        assertFalse(body1.get("remember").getAsBoolean());
        assertFalse(body1.has("image_fingerprint"));

        // 2. remember=true: fingerprint MUST be sent
        CountDownLatch latch2 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.CorrectionResult> res2 = new AtomicReference<>();
        client.submitCorrection("account-cred-a", "吹响！上低音号", 115908, "宇治桥", "pt_uji", true, fp,
                new TourAgentApiClient.ApiCallback<TourAgentModels.CorrectionResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.CorrectionResult result) {
                        res2.set(result);
                        latch2.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        latch2.countDown();
                    }
                });
        assertTrue(latch2.await(5, TimeUnit.SECONDS));
        assertNotNull(res2.get());
        assertTrue(res2.get().remembered);
        assertEquals(115908, res2.get().subjectId);
        assertEquals("pt_uji", res2.get().confirmedPointId);
        assertEquals(1, res2.get().stops.size());
        assertEquals("宇治神社", res2.get().stops.get(0).name);

        RecordedRequest req2 = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject body2 = JsonParser.parseString(req2.getBody().readUtf8()).getAsJsonObject();
        assertTrue(body2.get("remember").getAsBoolean());
        assertEquals(fp, body2.get("image_fingerprint").getAsString());
    }

    @Test
    public void drafts_crudStripsImageUrlHandles409ConflictAndMerges() throws Exception {
        // 1. POST /drafts
        server.enqueue(new MockResponse().setResponseCode(201).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":201,\"success\":true,\"data\":{\"id\":\"draft_a\",\"revision\":1,\"title\":\"东京巡礼\","
                        + "\"confirmed_work\":\"作品甲\",\"subject_id\":101,\"confirmed_spot\":\"站点 A\",\"confirmed_point_id\":\"pt_a\","
                        + "\"commentary\":\"已选作品\",\"stops\":[{\"name\":\"站点 A\",\"image_url\":\"\"}],\"updated_at\":\"2026-12-01T10:00:00Z\"}}"));
        // 2. GET /drafts
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":[{\"id\":\"draft_a\",\"revision\":1,\"title\":\"东京巡礼\","
                        + "\"confirmed_work\":\"作品甲\",\"subject_id\":101,\"confirmed_spot\":\"站点 A\",\"confirmed_point_id\":\"pt_a\","
                        + "\"commentary\":\"已选作品\",\"stops\":[{\"name\":\"站点 A\"}],\"updated_at\":\"2026-12-01T10:00:00Z\"}]}"));
        // 3. GET /drafts/draft_a
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":{\"id\":\"draft_a\",\"revision\":2,\"title\":\"设备一\","
                        + "\"confirmed_work\":\"作品甲\",\"stops\":[{\"name\":\"站点 A\"}],\"updated_at\":\"2026-12-01T10:05:00Z\"}}"));
        // 4. PUT /drafts/draft_a -> 409 conflict
        server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":409,\"success\":false,\"message\":\"草稿已在其他设备更新，请刷新后重试\"}"));
        // 5. POST /drafts/merge
        server.enqueue(new MockResponse().setResponseCode(201).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":201,\"success\":true,\"data\":{\"id\":\"draft_merged\",\"revision\":1,\"title\":\"合并路线\","
                        + "\"confirmed_work\":\"作品甲 / 作品乙\",\"stops\":[{\"name\":\"站点 A\",\"work_name\":\"作品甲\"},{\"name\":\"站点 B\",\"work_name\":\"作品乙\"}],"
                        + "\"updated_at\":\"2026-12-01T10:10:00Z\"}}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        TourAgentModels.AgentStopItem stopWithPrivateImage = new TourAgentModels.AgentStopItem(
                "站点 A", "东京", "描述", 35.63, 139.79, "第 1 话",
                "https://private.example.test/secret-photo.jpg", 100, 2, "proposed"
        );
        TourAgentModels.CloudDraft draftToCreate = new TourAgentModels.CloudDraft(
                "", 0, "东京巡礼", "作品甲", 101, "站点 A", "pt_a", "已选作品",
                Collections.singletonList(stopWithPrivateImage), ""
        );

        // createDraft
        CountDownLatch createLatch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.CloudDraft> createdRef = new AtomicReference<>();
        client.createDraft("account-cred-a", draftToCreate, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                createdRef.set(result);
                createLatch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                createLatch.countDown();
            }
        });
        assertTrue(createLatch.await(5, TimeUnit.SECONDS));
        assertNotNull(createdRef.get());
        assertEquals("draft_a", createdRef.get().id);
        assertEquals(1, createdRef.get().revision);

        RecordedRequest createReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("POST", createReq.getMethod());
        assertEquals("/api/app/agent/drafts", createReq.getPath());
        String createBody = createReq.getBody().readUtf8();
        assertFalse("Draft write JSON must NEVER send image_url", createBody.contains("image_url"));
        assertFalse("Draft write JSON must NEVER send private image URL", createBody.contains("secret-photo.jpg"));

        // listDrafts
        CountDownLatch listLatch = new CountDownLatch(1);
        AtomicReference<List<TourAgentModels.CloudDraft>> listRef = new AtomicReference<>();
        client.listDrafts("account-cred-a", new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
            @Override
            public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> result) {
                listRef.set(result);
                listLatch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                listLatch.countDown();
            }
        });
        assertTrue(listLatch.await(5, TimeUnit.SECONDS));
        assertNotNull(listRef.get());
        assertEquals(1, listRef.get().size());
        assertEquals("GET", server.takeRequest(2, TimeUnit.SECONDS).getMethod());

        // getDraft
        CountDownLatch getLatch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.CloudDraft> getRef = new AtomicReference<>();
        client.getDraft("account-cred-a", "draft_a", new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                getRef.set(result);
                getLatch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                getLatch.countDown();
            }
        });
        assertTrue(getLatch.await(5, TimeUnit.SECONDS));
        assertEquals(2, getRef.get().revision);
        assertEquals("/api/app/agent/drafts/draft_a", server.takeRequest(2, TimeUnit.SECONDS).getPath());

        // updateDraft -> 409 conflict
        CountDownLatch putLatch = new CountDownLatch(1);
        AtomicReference<Exception> conflictErr = new AtomicReference<>();
        client.updateDraft("account-cred-a", "draft_a", 1, draftToCreate, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                putLatch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                conflictErr.set(error);
                putLatch.countDown();
            }
        });
        assertTrue(putLatch.await(5, TimeUnit.SECONDS));
        assertTrue(conflictErr.get() instanceof TourAgentApiClient.SitesApiException);
        TourAgentApiClient.SitesApiException apiErr = (TourAgentApiClient.SitesApiException) conflictErr.get();
        assertEquals(409, apiErr.httpStatus);
        assertTrue(apiErr.isConflict());
        assertTrue(apiErr.serverMessage.contains("其他设备"));

        RecordedRequest putReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("PUT", putReq.getMethod());
        String putBody = putReq.getBody().readUtf8();
        assertFalse(putBody.contains("image_url"));
        assertEquals(1, JsonParser.parseString(putBody).getAsJsonObject().get("revision").getAsInt());

        // mergeDrafts
        CountDownLatch mergeLatch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.CloudDraft> mergedRef = new AtomicReference<>();
        client.mergeDrafts("account-cred-a", "合并路线", Arrays.asList(
                new TourAgentModels.DraftMergeSelection("draft_a", 2, Collections.singletonList("站点 A")),
                new TourAgentModels.DraftMergeSelection("draft_b", 1, Collections.singletonList("站点 B"))
        ), new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                mergedRef.set(result);
                mergeLatch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                mergeLatch.countDown();
            }
        });
        assertTrue(mergeLatch.await(5, TimeUnit.SECONDS));
        assertNotNull(mergedRef.get());
        assertEquals("draft_merged", mergedRef.get().id);
        assertEquals(2, mergedRef.get().stops.size());
        assertEquals("作品甲", mergedRef.get().stops.get(0).workName);
        assertEquals("作品乙", mergedRef.get().stops.get(1).workName);

        RecordedRequest mergeReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/drafts/merge", mergeReq.getPath());
        JsonObject mergeBody = JsonParser.parseString(mergeReq.getBody().readUtf8()).getAsJsonObject();
        assertEquals("合并路线", mergeBody.get("title").getAsString());
        assertEquals(2, mergeBody.getAsJsonArray("selections").size());
    }

    @Test
    public void previewRoute_handlesCurrentLocationNoEligibleStopsAndReturnConflictWithIncludeUnverified() throws Exception {
        // 1. no_eligible_stops + alternatives
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":{"
                        + "\"status\":\"no_eligible_stops\","
                        + "\"stops\":[],"
                        + "\"alternatives\":[{\"name\":\"待核实站\",\"latitude\":35.001,\"longitude\":139.001,\"open_hours_status\":\"unknown\",\"open_hours_label\":\"开放时间待确认\",\"reason\":\"开放时间待确认\"}],"
                        + "\"estimated_end_at\":null,\"drop_suggestion\":null}}"));
        // 2. return_conflict + drop_suggestion with include_unverified_names
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"data\":{"
                        + "\"status\":\"return_conflict\","
                        + "\"navigation_source\":\"valhalla\","
                        + "\"stops\":[{\"name\":\"待核实站\",\"latitude\":35.001,\"longitude\":139.001,\"walk_minutes\":12,"
                        + "\"arrive_at\":\"2026-12-01T01:12:00.000Z\",\"depart_at\":\"2026-12-01T01:42:00.000Z\","
                        + "\"open_hours_status\":\"unknown\",\"open_hours_label\":\"开放时间待确认\",\"opening_source_url\":null,\"risk\":null}],"
                        + "\"alternatives\":[],"
                        + "\"estimated_end_at\":\"2026-12-01T02:10:00.000Z\","
                        + "\"drop_suggestion\":{\"name\":\"待核实站\",\"saves_minutes\":42,\"estimated_end_at\":\"2026-12-01T01:28:00.000Z\",\"meets_return_by\":true}}}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        TourAgentModels.AgentStopItem stop = new TourAgentModels.AgentStopItem(
                "待核实站", "东京", "", 35.001, 139.001, "", "https://ignore.example/img.jpg",
                null, null, "proposed", PilgrimAssistantStore.HOURS_UNKNOWN, "开放时间待确认", "作品甲", 30,
                "pt_1", 296659, ""
        );

        // Request 1: explicit current_location + use_current_location=true
        TourAgentModels.RoutePreviewRequest reqModel1 = new TourAgentModels.RoutePreviewRequest(
                new TourAgentModels.GeoCoordinate(35.0, 139.0),
                TourAgentModels.RoutePreviewRequest.START_KIND_CURRENT_LOCATION,
                true,
                "2026-12-01T10:00:00+09:00",
                null,
                null,
                Collections.singletonList(stop),
                null
        );
        CountDownLatch latch1 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.RoutePreviewResult> res1 = new AtomicReference<>();
        client.previewRoute("account-cred-a", reqModel1, new TourAgentApiClient.ApiCallback<TourAgentModels.RoutePreviewResult>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.RoutePreviewResult result) {
                res1.set(result);
                latch1.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                latch1.countDown();
            }
        });
        assertTrue(latch1.await(5, TimeUnit.SECONDS));
        assertNotNull(res1.get());
        assertEquals(TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS, res1.get().status);
        assertEquals(1, res1.get().alternatives.size());
        assertEquals("unknown", res1.get().alternatives.get(0).openHoursStatus);
        assertEquals("开放时间待确认", res1.get().alternatives.get(0).reason);

        RecordedRequest recorded1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/routes/preview", recorded1.getPath());
        JsonObject body1 = JsonParser.parseString(recorded1.getBody().readUtf8()).getAsJsonObject();
        assertEquals("current_location", body1.get("start_kind").getAsString());
        assertTrue(body1.get("use_current_location").getAsBoolean());
        JsonObject firstStop = body1.getAsJsonArray("stops").get(0).getAsJsonObject();
        assertEquals(30, firstStop.get("stay_minutes").getAsInt());
        assertEquals(296659, firstStop.get("subject_id").getAsInt());
        assertEquals("pt_1", firstStop.get("point_id").getAsString());
        assertFalse(firstStop.has("image_url"));

        // Request 2: return_by + return_to + include_unverified_names
        TourAgentModels.RoutePreviewRequest reqModel2 = new TourAgentModels.RoutePreviewRequest(
                new TourAgentModels.GeoCoordinate(35.0, 139.0),
                TourAgentModels.RoutePreviewRequest.START_KIND_CONFIRMED_SPOT,
                false,
                "2026-12-01T10:00:00+09:00",
                "2026-12-01T10:45:00+09:00",
                new TourAgentModels.GeoCoordinate(35.002, 139.002),
                Collections.singletonList(stop),
                Collections.singletonList("待核实站")
        );
        CountDownLatch latch2 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.RoutePreviewResult> res2 = new AtomicReference<>();
        client.previewRoute("account-cred-a", reqModel2, new TourAgentApiClient.ApiCallback<TourAgentModels.RoutePreviewResult>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.RoutePreviewResult result) {
                res2.set(result);
                latch2.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                latch2.countDown();
            }
        });
        assertTrue(latch2.await(5, TimeUnit.SECONDS));
        assertNotNull(res2.get());
        assertEquals(TourAgentModels.RoutePreviewResult.STATUS_RETURN_CONFLICT, res2.get().status);
        assertEquals("valhalla", res2.get().navigationSource);
        assertEquals(1, res2.get().stops.size());
        assertEquals(Integer.valueOf(12), res2.get().stops.get(0).stop.walkMinutes);
        assertNotNull(res2.get().dropSuggestion);
        assertEquals("待核实站", res2.get().dropSuggestion.stopName);
        assertEquals(42, res2.get().dropSuggestion.savedMinutes);
        assertTrue(res2.get().dropSuggestion.satisfiesReturn);

        RecordedRequest recorded2 = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject body2 = JsonParser.parseString(recorded2.getBody().readUtf8()).getAsJsonObject();
        assertEquals("2026-12-01T10:45:00+09:00", body2.get("return_by").getAsString());
        assertNotNull(body2.getAsJsonObject("return_to"));
        assertEquals("待核实站", body2.getAsJsonArray("include_unverified_names").get(0).getAsString());
    }

    @Test
    public void actions_prepareAndConfirmCoversCreateAppendReorderAnd409StaleConflict() throws Exception {
        String hashCreate = "1111111111111111111111111111111111111111111111111111111111111111";
        String hashAppend = "2222222222222222222222222222222222222222222222222222222222222222";
        String hashReorder = "3333333333333333333333333333333333333333333333333333333333333333";

        // 1. prepare create from draft
        server.enqueue(new MockResponse().setResponseCode(201).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":201,\"success\":true,\"data\":{\"type\":\"action_proposal\",\"id\":\"c_new\",\"proposal_id\":\"prop_new\","
                        + "\"proposal_hash\":\"" + hashCreate + "\",\"action_type\":\"travel_plan_create\",\"title\":\"新行程预览\","
                        + "\"target_plan_id\":0,\"target_plan_title\":\"关东巡礼\",\"destination_name\":\"关东\",\"skipped_count\":0,"
                        + "\"items\":[{\"name\":\"站点 A\"},{\"name\":\"站点 B\"}]}}"));
        // 2. confirm create (target_plan_id = 0)
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"message\":\"行程已确认\",\"data\":{\"proposal_id\":\"prop_new\",\"status\":\"confirmed\","
                        + "\"plan_id\":42,\"plan_name\":\"关东巡礼\",\"added_count\":2,\"skipped_count\":0,"
                        + "\"added_items\":[{\"id\":101,\"name\":\"站点 A\"},{\"id\":102,\"name\":\"站点 B\"}]}}"));
        // 3. prepare append stops
        server.enqueue(new MockResponse().setResponseCode(201).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":201,\"success\":true,\"data\":{\"type\":\"action_proposal\",\"id\":\"c_app\",\"proposal_id\":\"prop_app\","
                        + "\"proposal_hash\":\"" + hashAppend + "\",\"action_type\":\"travel_plan_add_stops\",\"title\":\"行程更新预览\","
                        + "\"target_plan_id\":42,\"target_plan_title\":\"关东巡礼\",\"skipped_count\":1,"
                        + "\"items\":[{\"name\":\"站点 C\"}]}}"));
        // 4. confirm append -> 409 stale proposal
        server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":409,\"success\":false,\"message\":\"行程内容已变化，请重新预览后确认\"}"));
        // 5. prepare reorder stops
        server.enqueue(new MockResponse().setResponseCode(201).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":201,\"success\":true,\"data\":{\"type\":\"action_proposal\",\"id\":\"c_ord\",\"proposal_id\":\"prop_ord\","
                        + "\"proposal_hash\":\"" + hashReorder + "\",\"action_type\":\"travel_plan_reorder_stops\",\"title\":\"行程更新预览\","
                        + "\"target_plan_id\":42,\"target_plan_title\":\"关东巡礼\",\"skipped_count\":0,\"items\":[],"
                        + "\"previous_order\":[{\"id\":101,\"name\":\"站点 A\"},{\"id\":102,\"name\":\"站点 B\"}],"
                        + "\"proposed_order\":[{\"id\":102,\"name\":\"站点 B\"},{\"id\":101,\"name\":\"站点 A\"}]}}"));
        // 6. confirm reorder stops
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"code\":200,\"success\":true,\"message\":\"行程已确认\",\"data\":{\"proposal_id\":\"prop_ord\",\"status\":\"confirmed\","
                        + "\"plan_id\":42,\"plan_name\":\"关东巡礼\",\"added_count\":0,\"skipped_count\":0,"
                        + "\"added_items\":[],\"reordered_stop_ids\":[102,101]}}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());

        // 1 & 2: Create new plan from draft
        CountDownLatch l1 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.ActionPrepareResult> prepCreateRef = new AtomicReference<>();
        client.prepareCreatePlanFromDraftAction("account-cred-a", "关东巡礼", "关东", "draft_merged", 1,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                        prepCreateRef.set(result);
                        l1.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        l1.countDown();
                    }
                });
        assertTrue(l1.await(5, TimeUnit.SECONDS));
        assertNotNull(prepCreateRef.get());
        assertEquals("travel_plan_create", prepCreateRef.get().actionType);
        assertEquals("关东", prepCreateRef.get().destinationName);
        assertEquals(0, prepCreateRef.get().targetPlanId);

        RecordedRequest r1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/actions/prepare", r1.getPath());
        JsonObject b1 = JsonParser.parseString(r1.getBody().readUtf8()).getAsJsonObject();
        assertEquals(0, b1.get("target_plan_id").getAsInt());
        assertEquals("draft_merged", b1.get("draft_id").getAsString());
        assertEquals(1, b1.get("draft_revision").getAsInt());

        CountDownLatch l2 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.ActionConfirmReceipt> receiptCreateRef = new AtomicReference<>();
        client.confirmPreparedAction("account-cred-a", "prop_new", 0, hashCreate,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt result) {
                        receiptCreateRef.set(result);
                        l2.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        l2.countDown();
                    }
                });
        assertTrue(l2.await(5, TimeUnit.SECONDS));
        assertNotNull(receiptCreateRef.get());
        assertEquals(42, receiptCreateRef.get().planId);
        assertEquals(2, receiptCreateRef.get().addedCount);
        assertEquals(101, receiptCreateRef.get().addedItems.get(0).id);
        assertEquals("/api/app/agent/actions/prop_new/confirm", server.takeRequest(2, TimeUnit.SECONDS).getPath());

        // 3 & 4: Append + 409 stale conflict
        CountDownLatch l3 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.ActionPrepareResult> prepAppendRef = new AtomicReference<>();
        client.prepareAppendStopsAction("account-cred-a", 42,
                Collections.singletonList(new TourAgentModels.AgentStopItem("站点 C", "", "", null, null, "", "", null, null, "proposed")),
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                        prepAppendRef.set(result);
                        l3.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        l3.countDown();
                    }
                });
        assertTrue(l3.await(5, TimeUnit.SECONDS));
        assertEquals(1, prepAppendRef.get().skippedCount);
        server.takeRequest(2, TimeUnit.SECONDS);

        CountDownLatch l4 = new CountDownLatch(1);
        AtomicReference<Exception> staleErr = new AtomicReference<>();
        client.confirmPreparedAction("account-cred-a", "prop_app", 42, hashAppend,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt result) {
                        l4.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        staleErr.set(error);
                        l4.countDown();
                    }
                });
        assertTrue(l4.await(5, TimeUnit.SECONDS));
        assertTrue(staleErr.get() instanceof TourAgentApiClient.SitesApiException);
        assertTrue(((TourAgentApiClient.SitesApiException) staleErr.get()).isConflict());
        server.takeRequest(2, TimeUnit.SECONDS);

        // 5 & 6: Reorder stops
        CountDownLatch l5 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.ActionPrepareResult> prepReorderRef = new AtomicReference<>();
        client.prepareReorderStopsAction("account-cred-a", 42, Arrays.asList(102, 101),
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                        prepReorderRef.set(result);
                        l5.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        l5.countDown();
                    }
                });
        assertTrue(l5.await(5, TimeUnit.SECONDS));
        assertNotNull(prepReorderRef.get());
        assertEquals("travel_plan_reorder_stops", prepReorderRef.get().actionType);
        assertEquals(2, prepReorderRef.get().previousOrder.size());
        assertEquals(101, prepReorderRef.get().previousOrder.get(0).id);
        assertEquals(102, prepReorderRef.get().proposedOrder.get(0).id);

        RecordedRequest r5 = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject b5 = JsonParser.parseString(r5.getBody().readUtf8()).getAsJsonObject();
        assertEquals("travel_plan_reorder_stops", b5.get("action_type").getAsString());
        JsonArray ids = b5.getAsJsonArray("stop_ids");
        assertEquals(102, ids.get(0).getAsInt());
        assertEquals(101, ids.get(1).getAsInt());

        CountDownLatch l6 = new CountDownLatch(1);
        AtomicReference<TourAgentModels.ActionConfirmReceipt> receiptReorderRef = new AtomicReference<>();
        client.confirmPreparedAction("account-cred-a", "prop_ord", 42, hashReorder,
                new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt result) {
                        receiptReorderRef.set(result);
                        l6.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        l6.countDown();
                    }
                });
        assertTrue(l6.await(5, TimeUnit.SECONDS));
        assertNotNull(receiptReorderRef.get());
        assertEquals(Arrays.asList(102, 101), receiptReorderRef.get().reorderedStopIds);
        server.takeRequest(2, TimeUnit.SECONDS);
    }

    @Test
    public void contextSnapshot_roundTripsNewPilgrimageFieldsCleanly() {
        TourAgentModels.VisionWorkCandidate candidate = new TourAgentModels.VisionWorkCandidate(
                "吹响！上低音号", 115908, "宇治桥", true, "该地标有作品取景资料", "https://anitabi.cn/map?c=115908"
        );
        TourAgentModels.SceneEvidence evidence = new TourAgentModels.SceneEvidence(
                "verified", "verified", "verified", "吹响！上低音号", "https://bgm.tv/subject/115908",
                "2015-04-07", "TV", "宇治桥", "8", 640, "", "https://anitabi.cn/map?c=115908", ""
        );
        String fp64 = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff";
        TourAgentModels.AgentContextSnapshot original = new TourAgentModels.AgentContextSnapshot(
                "home_result", "吹响！上低音号", 115908, "宇治桥", "京都府宇治市",
                34.8923, 135.8054, 7, "京都巡礼", null, null, "", "ask_scene"
        ).withImageFingerprint(fp64)
                .withSpotConfirmed(true, "pt_uji_bridge")
                .withVerifiedWorkCandidates(Collections.singletonList(candidate))
                .withSceneEvidence(evidence);

        TourAgentModels.AgentContextSnapshot restored =
                TourAgentModels.AgentContextSnapshot.fromJsonString(original.toJsonString());
        assertEquals(fp64, restored.imageFingerprint);
        assertEquals("pt_uji_bridge", restored.pointId);
        assertTrue(restored.spotConfirmed);
        assertEquals(1, restored.verifiedWorkCandidates.size());
        assertEquals("https://anitabi.cn/map?c=115908", restored.verifiedWorkCandidates.get(0).sourceUrl);
        assertNotNull(restored.sceneEvidence);
        assertEquals("10:40", restored.sceneEvidence.formatTimestamp());
    }

    @Test
    public void sendMessage_on404FreeFormQuestion_usesLocalFallbackWithActionableReply() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .setHeader("Content-Type", "text/html")
                .setBody("<html><body>404 Not Found</body></html>"));
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":404,\"success\":false,\"message\":\"接口不存在\"}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());

        // 1. Concrete free-form question must NOT return the generic greeting template
        CountDownLatch qLatch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> qResultRef = new AtomicReference<>();
        AtomicReference<Exception> qErrRef = new AtomicReference<>();
        String question = "查看有哪些动漫作品跟东京国际展示场有关";

        client.sendMessage(
                "",
                question,
                "",
                Collections.emptyList(),
                TourAgentModels.AgentContextSnapshot.empty(),
                null,
                "anon",
                new TourAgentApiClient.StreamCallback() {
                    @Override
                    public void onStage(@NonNull String stageLabel) {
                    }

                    @Override
                    public void onDelta(@NonNull String textChunk) {
                    }

                    @Override
                    public void onCard(@NonNull TourAgentModels.AgentCard card) {
                    }

                    @Override
                    public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        qResultRef.set(result);
                        qLatch.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        qErrRef.set(error);
                        qLatch.countDown();
                    }
                }
        );

        assertTrue(qLatch.await(5, TimeUnit.SECONDS));
        assertNull(qErrRef.get());
        TourAgentModels.AgentTurnResult qResult = qResultRef.get();
        assertNotNull(qResult);
        assertEquals("local_fallback", qResult.mode);
        assertTrue(qResult.reply.contains(question));
        assertTrue(qResult.reply.contains("高级自配直连模型"));
        assertTrue(qResult.reply.contains("模型与识图"));
        assertFalse(qResult.reply.contains("你好，我是你的巡礼领航助手"));
        assertFalse(qResult.reply.contains("404"));
        assertFalse(qResult.reply.contains("HTTP"));
        assertFalse(qResult.reply.contains("API"));

        RecordedRequest req1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req1);
        assertEquals("/api/app/agent/chat", req1.getPath());

        // 2. Short greeting still gets the brief welcome intro with local_fallback mode
        CountDownLatch gLatch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> gResultRef = new AtomicReference<>();
        AtomicReference<Exception> gErrRef = new AtomicReference<>();

        client.sendMessage(
                "",
                "你好",
                "",
                Collections.emptyList(),
                TourAgentModels.AgentContextSnapshot.empty(),
                null,
                "anon",
                new TourAgentApiClient.StreamCallback() {
                    @Override
                    public void onStage(@NonNull String stageLabel) {
                    }

                    @Override
                    public void onDelta(@NonNull String textChunk) {
                    }

                    @Override
                    public void onCard(@NonNull TourAgentModels.AgentCard card) {
                    }

                    @Override
                    public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        gResultRef.set(result);
                        gLatch.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        gErrRef.set(error);
                        gLatch.countDown();
                    }
                }
        );

        assertTrue(gLatch.await(5, TimeUnit.SECONDS));
        assertNull(gErrRef.get());
        TourAgentModels.AgentTurnResult gResult = gResultRef.get();
        assertNotNull(gResult);
        assertEquals("local_fallback", gResult.mode);
        assertTrue(gResult.reply.contains("你好，我是你的巡礼领航助手"));
        server.takeRequest(2, TimeUnit.SECONDS);
    }

    @Test
    public void sendMessageWithEndpoint_routesReadyEndpointDirectlyWithoutLocalFallback() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"cmpl_direct_1\",\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"东京国际展示场常见于《虹咲学园学园偶像同好会》等作品。\"},\"finish_reason\":\"stop\"}]}"));

        TourAgentApiClient client = new TourAgentApiClient(null, "https://unreachable.invalid");
        AgentModelSettings.ResolvedEndpoint endpoint = new AgentModelSettings.ResolvedEndpoint(
                AgentModelSettings.PROVIDER_OPENCODE_GO,
                "DeepSeek V4.1 Flash",
                server.url("/v1").toString(),
                "deepseek-v4.1-flash",
                AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                "demo-direct-cred",
                "medium",
                true,
                false,
                300_000
        );

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.sendMessageWithEndpoint(
                "sess_direct",
                "查看有哪些动漫作品跟东京国际展示场有关",
                "",
                Collections.emptyList(),
                TourAgentModels.AgentContextSnapshot.empty(),
                null,
                "anon",
                endpoint,
                new TourAgentApiClient.StreamCallback() {
                    @Override
                    public void onStage(@NonNull String stageLabel) {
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
                        errRef.set(error);
                        latch.countDown();
                    }
                }
        );

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        TourAgentModels.AgentTurnResult result = resultRef.get();
        assertNotNull(result);
        assertEquals(AgentModelSettings.PROVIDER_OPENCODE_GO, result.mode);
        assertTrue(result.reply.contains("虹咲学园"));

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("/v1/chat/completions", req.getPath());
    }

    @Test
    public void sendMessageWithEndpoint_cloud404_autoFallsBackToConfiguredDirectModelWithCarriedContext() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":404,\"success\":false,\"data\":null,\"message\":\"接口不存在\"}"));

        MockWebServer directServer = new MockWebServer();
        directServer.start();
        try {
            directServer.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody("{\"id\":\"cmpl_fb_1\",\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"彩虹大桥在《东京地震8.0》有已核实取景，《虹咲学园第二季》为官方联名。\"},\"finish_reason\":\"stop\"}]}"));

            TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
            AgentModelSettings.ResolvedEndpoint fallbackEp = new AgentModelSettings.ResolvedEndpoint(
                    AgentModelSettings.PROVIDER_OPENCODE_GO,
                    "DeepSeek V4.1 Flash",
                    directServer.url("/v1").toString(),
                    "deepseek-v4.1-flash",
                    AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                    "demo-fallback-cred",
                    "medium",
                    true,
                    false,
                    300_000
            );

            List<TourAgentModels.VisionWorkCandidate> candidates = Arrays.asList(
                    new TourAgentModels.VisionWorkCandidate(
                            "东京地震8.0", 1728, "彩虹大桥", true, "取景 · 第 1 集 · 桥体全景", "https://example.com/scene", "scene"
                    ),
                    new TourAgentModels.VisionWorkCandidate(
                            "LoveLive! 虹咲学园学园偶像同好会 第二季", 336624, "彩虹大桥", false, "官方联名或展览", "", "collaboration"
                    )
            );
            TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                    "home_result", "东京地震8.0", 1728, "彩虹大桥", "东京都港区台场",
                    35.6366, 139.7631, 0, "", null, null, "", ""
            ).withVerifiedWorkCandidates(candidates);

            CountDownLatch latch = new CountDownLatch(1);
            List<String> stages = new ArrayList<>();
            AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
            AtomicReference<Exception> errRef = new AtomicReference<>();

            client.sendMessageWithEndpoint(
                    "sess_cloud_fb",
                    "刚才识别出的候选作品里哪个是真正取景的？",
                    "ask_scene",
                    Collections.emptyList(),
                    ctx,
                    null,
                    null,
                    false,
                    "bearer-demo-cred",
                    "tester",
                    null,
                    fallbackEp,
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
                            errRef.set(error);
                            latch.countDown();
                        }
                    }
            );

            assertTrue(latch.await(5, TimeUnit.SECONDS));
            assertNull(errRef.get());
            TourAgentModels.AgentTurnResult result = resultRef.get();
            assertNotNull(result);
            assertEquals("direct_fallback", result.mode);
            assertTrue(result.reply.contains("东京地震8.0"));
            assertTrue(stages.stream().anyMatch(s -> s.contains("自动切换") && s.contains("DeepSeek V4.1 Flash")));

            RecordedRequest cloudReq = server.takeRequest(2, TimeUnit.SECONDS);
            assertNotNull(cloudReq);
            assertEquals("/api/app/agent/chat", cloudReq.getPath());

            RecordedRequest directReq = directServer.takeRequest(2, TimeUnit.SECONDS);
            assertNotNull(directReq);
            assertEquals("/v1/chat/completions", directReq.getPath());
            String directBody = directReq.getBody().readUtf8();
            assertTrue("Expected 4096 max_tokens for reasoning safety", directBody.contains("\"max_tokens\":4096"));
            assertTrue("Expected carried verified work in prompt", directBody.contains("东京地震8.0"));
            assertTrue("Expected carried collaboration work in prompt", directBody.contains("官方联名或展览"));
        } finally {
            directServer.shutdown();
        }
    }

    @Test
    public void sendMessageWithEndpoint_cloud404_noDirectFallback_acknowledgesCarriedContextAndQuestion() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":404,\"success\":false,\"data\":null,\"message\":\"接口不存在\"}"));

        TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "home_result", "东京地震8.0", 0, "彩虹大桥", "东京都港区",
                35.6366, 139.7631, 0, "", null, null, "", ""
        ).withVerifiedWorkCandidates(Collections.singletonList(
                new TourAgentModels.VisionWorkCandidate("东京地震8.0", 1728, "彩虹大桥", true, "取景 · 第 1 集", "", "scene")
        ));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.sendMessageWithEndpoint(
                "",
                "彩虹大桥晚上什么时候亮灯？",
                "ask_scene",
                Collections.emptyList(),
                ctx,
                null,
                null,
                false,
                null,
                "anon",
                null,
                null,
                new TourAgentApiClient.StreamCallback() {
                    @Override public void onStage(@NonNull String stageLabel) {}
                    @Override public void onDelta(@NonNull String textChunk) {}
                    @Override public void onCard(@NonNull TourAgentModels.AgentCard card) {}
                    @Override public void onComplete(@NonNull TourAgentModels.AgentTurnResult result) {
                        resultRef.set(result);
                        latch.countDown();
                    }
                    @Override public void onFailure(@NonNull Exception error) {
                        errRef.set(error);
                        latch.countDown();
                    }
                }
        );

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        TourAgentModels.AgentTurnResult res = resultRef.get();
        assertNotNull(res);
        assertEquals("local_fallback", res.mode);
        assertTrue(res.reply.contains("彩虹大桥"));
        assertTrue(res.reply.contains("什么时候亮灯"));
        assertTrue(res.reply.contains("模型与识图"));
    }

    @Test
    public void chat_cloud404_autoFallsBackToDirectModelForExplainDetail() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(404)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":404,\"success\":false,\"data\":null,\"message\":\"接口不存在\"}"));

        MockWebServer directServer = new MockWebServer();
        directServer.start();
        try {
            directServer.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody("{\"id\":\"cmpl_detail_1\",\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"详细解读：此处为台场海滨公园遥望彩虹大桥的经典机位。\"}}]}"));

            TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
            AgentModelSettings.ResolvedEndpoint fallbackEp = new AgentModelSettings.ResolvedEndpoint(
                    AgentModelSettings.PROVIDER_OPENCODE_GO,
                    "DeepSeek V4.1 Flash",
                    directServer.url("/v1").toString(),
                    "deepseek-v4.1-flash",
                    AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                    "demo-fallback-cred",
                    "medium",
                    true,
                    false,
                    300_000
            );
            TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                    "home_result", "东京地震8.0", 1728, "彩虹大桥", "台场",
                    35.6366, 139.7631, 0, "", null, null, "", ""
            );

            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<TourAgentModels.AgentTurnResult> resultRef = new AtomicReference<>();
            AtomicReference<Exception> errRef = new AtomicReference<>();

            client.chat(
                    "sess_detail",
                    "请详细解读这个机位",
                    "explain_detail",
                    Collections.emptyList(),
                    ctx,
                    null,
                    "anon",
                    fallbackEp,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.AgentTurnResult>() {
                        @Override public void onSuccess(@NonNull TourAgentModels.AgentTurnResult result) {
                            resultRef.set(result);
                            latch.countDown();
                        }
                        @Override public void onFailure(@NonNull Exception error) {
                            errRef.set(error);
                            latch.countDown();
                        }
                    }
            );

            assertTrue(latch.await(5, TimeUnit.SECONDS));
            assertNull(errRef.get());
            assertNotNull(resultRef.get());
            assertEquals("direct_fallback", resultRef.get().mode);
            assertTrue(resultRef.get().reply.contains("台场海滨公园"));
        } finally {
            directServer.shutdown();
        }
    }
}
