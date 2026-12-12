package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class OpenCodeDirectClientDsmlTest {

    @Test
    public void extractAndStrip_parsesFullwidthDsmlCallsWithTypedJsonParameters() {
        String raw = "好的，我先为你整理行程更新提案。\n"
                + "<\uFF5CDSML\uFF5Ccalls>\n"
                + "<\uFF5CDSML\uFF5Cinvoke name=\"propose_add_spots_to_plan\">\n"
                + "<\uFF5CDSML\uFF5Cparameter name=\"plan_id\" string=\"false\">3</\uFF5CDSML\uFF5Cparameter>\n"
                + "<\uFF5CDSML\uFF5Cparameter name=\"plan_title\" string=\"true\">003</\uFF5CDSML\uFF5Cparameter>\n"
                + "<\uFF5CDSML\uFF5Cparameter name=\"spots\" string=\"false\">"
                + "[{\"name\":\"须贺神社\",\"address\":\"东京都新宿区\",\"latitude\":35.6852,\"longitude\":139.7224}]"
                + "</\uFF5CDSML\uFF5Cparameter>\n"
                + "</\uFF5CDSML\uFF5Cinvoke>\n"
                + "</\uFF5CDSML\uFF5Ccalls>\n";

        OpenCodeDirectClient.DsmlToolCallParser.Result res =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(raw);

        assertEquals("好的，我先为你整理行程更新提案。", res.cleanContent);
        assertFalse(res.cleanContent.contains("DSML"));
        assertEquals(1, res.calls.size());

        OpenCodeDirectClient.DsmlToolCallParser.ParsedDsmlCall call = res.calls.get(0);
        assertEquals("propose_add_spots_to_plan", call.name);

        JsonObject args = JsonParser.parseString(call.argumentsJson).getAsJsonObject();
        assertTrue(args.get("plan_id").isJsonPrimitive());
        assertTrue(args.get("plan_id").getAsJsonPrimitive().isNumber());
        assertEquals(Integer.valueOf(3), TourAgentModels.optInt(args, "plan_id"));

        assertTrue(args.get("plan_title").isJsonPrimitive());
        assertTrue(args.get("plan_title").getAsJsonPrimitive().isString());
        assertEquals("003", args.get("plan_title").getAsString());

        assertTrue(args.has("spots"));
        assertTrue(args.get("spots").isJsonArray());
        JsonArray spots = args.getAsJsonArray("spots");
        assertEquals(1, spots.size());
        assertEquals("须贺神社", spots.get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    public void extractAndStrip_parsesAsciiSpacedAndStandaloneDsmlVariants() {
        String ascii = "准备查询计划。\n"
                + "<|DSML|calls>\n"
                + "<|DSML|invoke name=\"list_travel_plans\">\n"
                + "<|DSML|parameter name=\"plan_id\" string=\"false\">7</|DSML|parameter>\n"
                + "</|DSML|invoke>\n"
                + "</|DSML|calls>";
        OpenCodeDirectClient.DsmlToolCallParser.Result r1 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(ascii);
        assertEquals("准备查询计划。", r1.cleanContent);
        assertEquals(1, r1.calls.size());
        assertEquals("list_travel_plans", r1.calls.get(0).name);
        JsonObject a1 = JsonParser.parseString(r1.calls.get(0).argumentsJson).getAsJsonObject();
        assertEquals(Integer.valueOf(7), TourAgentModels.optInt(a1, "plan_id"));

        String spaced = "说明如下：\n"
                + "< | DSML | calls >\n"
                + "< | DSML | invoke name=\"search_anime_spots\" >\n"
                + "< | DSML | parameter name=\"anime_name\" string=\"true\" >你的名字</ | DSML | parameter >\n"
                + "< | DSML | parameter name=\"max_results\" >5</ | DSML | parameter >\n"
                + "</ | DSML | invoke >\n"
                + "</ | DSML | calls >\n"
                + "请稍候。";
        OpenCodeDirectClient.DsmlToolCallParser.Result r2 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(spaced);
        assertEquals("说明如下：\n\n请稍候。", r2.cleanContent);
        assertEquals(1, r2.calls.size());
        assertEquals("search_anime_spots", r2.calls.get(0).name);
        JsonObject a2 = JsonParser.parseString(r2.calls.get(0).argumentsJson).getAsJsonObject();
        assertEquals("你的名字", a2.get("anime_name").getAsString());
        assertEquals(Integer.valueOf(5), TourAgentModels.optInt(a2, "max_results"));

        String standalone = "<\uFF5CDSML\uFF5Cinvoke name=\"get_app_state\"></\uFF5CDSML\uFF5Cinvoke>";
        OpenCodeDirectClient.DsmlToolCallParser.Result r3 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(standalone);
        assertEquals("", r3.cleanContent);
        assertEquals(1, r3.calls.size());
        assertEquals("get_app_state", r3.calls.get(0).name);
        assertEquals("{}", r3.calls.get(0).argumentsJson);
    }

    @Test
    public void extractAndStrip_parsesToolCallJsonFallback() {
        String raw = "先读取手帐。\n<tool_call>{\"name\":\"list_pilgrim_diary\",\"arguments\":{\"limit\":10}}</tool_call>";
        OpenCodeDirectClient.DsmlToolCallParser.Result res =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(raw);
        assertEquals("先读取手帐。", res.cleanContent);
        assertEquals(1, res.calls.size());
        assertEquals("list_pilgrim_diary", res.calls.get(0).name);
        JsonObject args = JsonParser.parseString(res.calls.get(0).argumentsJson).getAsJsonObject();
        assertEquals(Integer.valueOf(10), TourAgentModels.optInt(args, "limit"));
    }

    @Test
    public void extractAndStrip_stripsUnclosedTrailingDsmlFragments() {
        String unclosedBlock = "已为你定位周边机位。\n"
                + "<\uFF5CDSML\uFF5Cinvoke name=\"propose_add_spots_to_plan\">\n"
                + "<\uFF5CDSML\uFF5Cparameter name=\"plan_id\" string=\"false\">3";
        OpenCodeDirectClient.DsmlToolCallParser.Result r1 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(unclosedBlock);
        assertEquals("已为你定位周边机位。", r1.cleanContent);
        assertTrue(r1.calls.isEmpty());

        String unclosedOpenTag = "建议先去须贺神社。\n<\uFF5CDSML\uFF5Cinvoke name=\"propose_add_spots_to_plan\"";
        OpenCodeDirectClient.DsmlToolCallParser.Result r2 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(unclosedOpenTag);
        assertEquals("建议先去须贺神社。", r2.cleanContent);
        assertTrue(r2.calls.isEmpty());

        String truncatedPrefix = "路线如下：<\uFF5CDSML";
        OpenCodeDirectClient.DsmlToolCallParser.Result r3 =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(truncatedPrefix);
        assertEquals("路线如下：", r3.cleanContent);
        assertTrue(r3.calls.isEmpty());
    }

    @Test
    public void extractAndStrip_preservesNormalLessThanComparisons() {
        String prose = "推荐步行 < 10 分钟的机位，单程预算 < 500 日元，且 3 < 5。";
        OpenCodeDirectClient.DsmlToolCallParser.Result res =
                OpenCodeDirectClient.DsmlToolCallParser.extractAndStrip(prose);
        assertEquals(prose, res.cleanContent);
        assertTrue(res.calls.isEmpty());
    }

    @Test
    public void streamFilter_suppressesDsmlSplitAcrossTokenBoundariesWithoutLeaking() {
        String[] chunks = new String[]{
                "我先读取", "计划。", "\n",
                "<", "\uFF5C", "DS", "ML", "\uFF5C", "calls", ">\n",
                "<", "\uFF5CDSML\uFF5C", "invoke name=\"propose_add_spots_to_plan\">\n",
                "<\uFF5CDSML\uFF5Cparameter name=\"plan_id\" string=\"false\">3</\uFF5CDSML\uFF5Cparameter>\n",
                "<\uFF5CDSML\uFF5Cparameter name=\"spots\" string=\"false\">[{\"name\":\"梦之大桥\"}]</\uFF5CDSML\uFF5Cparameter>\n",
                "</\uFF5CDSML\uFF5Cinvoke>\n",
                "</", "\uFF5C", "DS", "ML", "\uFF5C", "calls", ">",
                "后续可见补充。"
        };

        OpenCodeDirectClient.DsmlStreamFilter filter = new OpenCodeDirectClient.DsmlStreamFilter();
        StringBuilder emitted = new StringBuilder();
        for (String chunk : chunks) {
            emitted.append(filter.feed(chunk));
        }
        emitted.append(filter.flush());

        String out = emitted.toString();
        assertEquals("我先读取计划。\n后续可见补充。", out);
        assertFalse(out.contains("DSML"));
        assertFalse(out.contains("\uFF5C"));
        assertFalse(out.contains("propose_add_spots_to_plan"));
    }

    @Test
    public void streamFilter_handlesDoubleAngleBracketAndToolCallAndTrailingIncomplete() {
        OpenCodeDirectClient.DsmlStreamFilter f1 = new OpenCodeDirectClient.DsmlStreamFilter();
        String s1 = "A <<\uFF5CDSML\uFF5Ccalls><\uFF5CDSML\uFF5Cinvoke name=\"x\"></\uFF5CDSML\uFF5Cinvoke></\uFF5CDSML\uFF5Ccalls> B";
        StringBuilder out1 = new StringBuilder();
        for (int i = 0; i < s1.length(); i++) {
            out1.append(f1.feed(String.valueOf(s1.charAt(i))));
        }
        out1.append(f1.flush());
        assertEquals("A < B", out1.toString());

        OpenCodeDirectClient.DsmlStreamFilter f2 = new OpenCodeDirectClient.DsmlStreamFilter();
        String s2 = "先查：<tool_call>{\"name\":\"get_app_state\"}</tool_call>完成";
        StringBuilder out2 = new StringBuilder();
        for (int i = 0; i < s2.length(); i++) {
            out2.append(f2.feed(String.valueOf(s2.charAt(i))));
        }
        out2.append(f2.flush());
        assertEquals("先查：完成", out2.toString());

        OpenCodeDirectClient.DsmlStreamFilter f3 = new OpenCodeDirectClient.DsmlStreamFilter();
        String s3 = "好的。\n<\uFF5CDSML\uFF5Cinvoke name=\"propose_add_spots_to_plan\"";
        StringBuilder out3 = new StringBuilder();
        for (int i = 0; i < s3.length(); i++) {
            out3.append(f3.feed(String.valueOf(s3.charAt(i))));
        }
        out3.append(f3.flush());
        assertEquals("好的。\n", out3.toString());
    }

    @Test
    public void streamFilter_preservesNormalLessThanComparisonsCharByChar() {
        String text = "步行 < 10 分钟，耗时 < 15 分钟，且 a < b。";
        OpenCodeDirectClient.DsmlStreamFilter filter = new OpenCodeDirectClient.DsmlStreamFilter();
        StringBuilder emitted = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            emitted.append(filter.feed(String.valueOf(text.charAt(i))));
        }
        emitted.append(filter.flush());
        assertEquals(text, emitted.toString());
    }

    @Test
    public void streamChatWithTools_executesDsmlCallsAndSeparatesMultiRoundNarration() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            String round0Sse = ""
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"我先读取一下这份计划包含的完整站点信息。\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"<\\uff5cDS\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"ML\\uff5ccalls>\\n<\\uff5cDSML\\uff5cinvoke name=\\\"propose_add_spots_to_plan\\\">\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"<\\uff5cDSML\\uff5cparameter name=\\\"plan_id\\\" string=\\\"false\\\">3</\\uff5cDSML\\uff5cparameter>\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"<\\uff5cDSML\\uff5cparameter name=\\\"spots\\\" string=\\\"false\\\">[{\\\"name\\\":\\\"须贺神社\\\"}]</\\uff5cDSML\\uff5cparameter>\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"</\\uff5cDSML\\uff5cinvoke></\\uff5cDSML\\uff5ccalls>\"}}]}\n\n"
                    + "data: [DONE]\n\n";

            String round1Sse = ""
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"已读取这份计划。\"}}]}\n\n"
                    + "data: {\"model\":\"deepseek-v4.1-flash\",\"choices\":[{\"delta\":{\"content\":\"先说明一个前提：须贺神社步行 < 10 分钟可达。\"}}]}\n\n"
                    + "data: [DONE]\n\n";

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "text/event-stream")
                    .setBody(round0Sse));
            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "text/event-stream")
                    .setBody(round1Sse));

            AgentModelSettings.ResolvedEndpoint endpoint = new AgentModelSettings.ResolvedEndpoint(
                    "custom",
                    "Test DeepSeek",
                    server.url("/v1").toString(),
                    "deepseek-v4.1-flash",
                    AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                    "test-token",
                    "low",
                    false,
                    false,
                    64000
            );

            JsonArray toolsSchema = new JsonArray();
            JsonObject dummyTool = new JsonObject();
            dummyTool.addProperty("type", "function");
            toolsSchema.add(dummyTool);

            AtomicReference<String> executedTool = new AtomicReference<>();
            AtomicReference<JsonObject> executedArgs = new AtomicReference<>();
            StringBuilder liveDeltas = new StringBuilder();
            AtomicReference<String> completedContent = new AtomicReference<>();
            AtomicReference<Exception> errorRef = new AtomicReference<>();
            CountDownLatch latch = new CountDownLatch(1);

            OpenCodeDirectClient client = new OpenCodeDirectClient(null);
            client.streamChatWithTools(
                    endpoint,
                    "sess-dsml-test",
                    "sys",
                    "请把须贺神社加入计划 3",
                    Collections.emptyList(),
                    toolsSchema,
                    (toolName, arguments) -> {
                        executedTool.set(toolName);
                        executedArgs.set(arguments);
                        return "{\"ok\":true,\"status\":\"pending_user_confirmation\",\"proposed_count\":1}";
                    },
                    new OpenCodeDirectClient.ChatStreamCallback() {
                        @Override
                        public void onReasoningDelta(@NonNull String reasoningChunk) {
                        }

                        @Override
                        public void onContentDelta(@NonNull String contentChunk) {
                            liveDeltas.append(contentChunk);
                        }

                        @Override
                        public void onComplete(@NonNull String fullReasoning, @NonNull String fullContent, @NonNull String resolvedModel) {
                            completedContent.set(fullContent);
                            latch.countDown();
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            errorRef.set(error);
                            latch.countDown();
                        }
                    }
            );

            assertTrue("Timed out waiting for streamChatWithTools", latch.await(5, TimeUnit.SECONDS));
            assertEquals(null, errorRef.get());

            // Tool was extracted from DSML and executed with typed JSON args
            assertEquals("propose_add_spots_to_plan", executedTool.get());
            assertNotNull(executedArgs.get());
            assertEquals(Integer.valueOf(3), TourAgentModels.optInt(executedArgs.get(), "plan_id"));
            assertTrue(executedArgs.get().has("spots"));
            assertTrue(executedArgs.get().get("spots").isJsonArray());
            assertEquals(1, executedArgs.get().getAsJsonArray("spots").size());

            // Live stream separated Round 0 and Round 1 with a paragraph break and leaked zero DSML
            String streamed = liveDeltas.toString();
            assertFalse(streamed.contains("DSML"));
            assertFalse(streamed.contains("\uFF5C"));
            assertTrue(streamed.contains("我先读取一下这份计划包含的完整站点信息。\n\n已读取这份计划。"));

            // Final settled onComplete content uses clean final round answer (no pre-tool filler)
            assertEquals("已读取这份计划。先说明一个前提：须贺神社步行 < 10 分钟可达。", completedContent.get());

            // Second HTTP request sent clean assistant content (without raw DSML) + structured tool_calls
            RecordedRequest req1 = server.takeRequest(2, TimeUnit.SECONDS);
            RecordedRequest req2 = server.takeRequest(2, TimeUnit.SECONDS);
            assertNotNull(req1);
            assertNotNull(req2);
            String req2Body = req2.getBody().readUtf8();
            assertFalse(req2Body.contains("DSML"));
            assertTrue(req2Body.contains("\"dsml_call_1\""));
            assertTrue(req2Body.contains("\"role\":\"tool\""));
        } finally {
            server.shutdown();
        }
    }

    @Test
    public void buildDirectSystemPrompt_containsMobileFormattingAndNoRawMarkupGuidance() {
        TourAgentModels.AgentContextSnapshot ctx = TourAgentModels.AgentContextSnapshot.empty();
        String prompt = TourAgentApiClient.buildDirectSystemPrompt(ctx, null, null, true);
        assertTrue(prompt.contains("最多 3 列"));
        assertTrue(prompt.contains("DSML"));
    }

    @Test
    public void proposeAddSpotsHelpers_sanitizePlanTitleAndExposeWritableHints() {
        assertEquals(
                "测试",
                TourAgentApiClient.sanitizeProposalPlanTitle("测试（建议更名为：东京临海 + 镰仓）", "默认计划")
        );
        assertEquals(
                "东京巡礼",
                TourAgentApiClient.sanitizeProposalPlanTitle("东京巡礼 (建议更名: 新宿半日游)", "默认计划")
        );
        assertEquals(
                "东京巡礼（Day 1）",
                TourAgentApiClient.sanitizeProposalPlanTitle("东京巡礼（Day 1）", "默认计划")
        );
        assertEquals(
                "默认计划",
                TourAgentApiClient.sanitizeProposalPlanTitle("（建议更名为：镰仓）", "默认计划")
        );
        assertEquals(
                "巡礼行程",
                TourAgentApiClient.sanitizeProposalPlanTitle("", "")
        );

        assertEquals(3, TourAgentApiClient.resolveProposalPlanId(3, 3));
        assertEquals(7, TourAgentApiClient.resolveProposalPlanId(7, 3));
        assertEquals(0, TourAgentApiClient.resolveProposalPlanId(0, 3));
        assertEquals(0, TourAgentApiClient.resolveProposalPlanId(-2, 3));
        assertEquals(5, TourAgentApiClient.resolveProposalPlanId(null, 5));
        assertEquals(0, TourAgentApiClient.resolveProposalPlanId(null, 0));

        TourAgentModels.AgentStopItem stop = new TourAgentModels.AgentStopItem(
                "须贺神社", "新宿区", "台阶机位", 35.6852, 139.7224, "", "", 200, 3, "proposed"
        );
        TourAgentModels.AgentCard createNewCard = TourAgentApiClient.buildProposalActionCard(
                0, "测试（建议更名为：东京临海 + 镰仓）", Collections.singletonList(stop), false
        );
        assertEquals(0, createNewCard.targetPlanId);
        assertEquals("测试", createNewCard.targetPlanTitle);
        assertEquals("选择或新建待出行计划", createNewCard.confirmLabel);

        TourAgentModels.AgentCard existingCard = TourAgentApiClient.buildProposalActionCard(
                3, "测试（建议更名为：东京临海 + 镰仓）", Collections.singletonList(stop), false
        );
        assertEquals(3, existingCard.targetPlanId);
        assertEquals("测试", existingCard.targetPlanTitle);
        assertEquals("确认加入行程", existingCard.confirmLabel);

        AppAgentBridge.TravelPlanSummary pendingPlan = new AppAgentBridge.TravelPlanSummary(
                3, "东京巡礼", "东京", "2026-05-01", "pending", Collections.emptyList()
        );
        AppAgentBridge.TravelPlanSummary completedPlan = new AppAgentBridge.TravelPlanSummary(
                4, "京都旧行程", "京都", "2025-10-01", "completed", Collections.emptyList()
        );
        JsonObject toolOut = TourAgentApiClient.buildListTravelPlansToolOutput(
                java.util.Arrays.asList(pendingPlan, completedPlan)
        );
        assertEquals(2, toolOut.get("count").getAsInt());
        assertEquals(1, toolOut.get("writable_count").getAsInt());
        JsonArray plansArr = toolOut.getAsJsonArray("plans");
        assertEquals("pending", plansArr.get(0).getAsJsonObject().get("travel_status").getAsString());
        assertTrue(plansArr.get(0).getAsJsonObject().get("writable").getAsBoolean());
        assertEquals("completed", plansArr.get(1).getAsJsonObject().get("travel_status").getAsString());
        assertFalse(plansArr.get(1).getAsJsonObject().get("writable").getAsBoolean());
    }
}
