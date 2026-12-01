package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

public class DoubaoVisionClientTest {

    @Test
    public void extractUsageStatsReadsResponsesTokenFields() throws Exception {
        JSONObject root = new JSONObject("{\"usage\":{\"input_tokens\":1200,\"output_tokens\":360,\"total_tokens\":1560}}");

        DoubaoVisionClient.UsageStats usageStats = DoubaoVisionClient.extractUsageStats(root);

        assertEquals(1200, usageStats.inputTokens);
        assertEquals(360, usageStats.outputTokens);
    }

    @Test
    public void extractUsageStatsFallsBackToLegacyTokenFields() throws Exception {
        JSONObject root = new JSONObject("{\"usage\":{\"prompt_tokens\":900,\"completion_tokens\":120}}");

        DoubaoVisionClient.UsageStats usageStats = DoubaoVisionClient.extractUsageStats(root);

        assertEquals(900, usageStats.inputTokens);
        assertEquals(120, usageStats.outputTokens);
    }

    @Test
    public void extractUsageStatsReturnsNullWhenMissing() throws Exception {
        JSONObject root = new JSONObject("{\"id\":\"resp_1\"}");

        assertNull(DoubaoVisionClient.extractUsageStats(root));
    }

    @Test
    public void parsesSitesGatewayBusinessJsonUsageAndEventId() throws Exception {
        String body = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[\\\"作品A\\\"],"
                + "\\\"location_name\\\":\\\"东京\\\",\\\"is_domestic\\\":false}\","
                + "\"usage_event_id\":\"usage_123\",\"model\":\"doubao-seed-evolving-latest-version\","
                + "\"usage\":{\"input_tokens\":100,\"output_tokens\":20,"
                + "\"total_tokens\":120,\"cached_input_tokens\":10}}}";

        DoubaoVisionClient.RecognitionResponse response =
                DoubaoVisionClient.parseGatewayResponse(body);

        assertEquals("usage_123", response.usageEventId);
        assertEquals("doubao-seed-evolving-latest-version", response.modelName);
        assertNotNull(response.usageStats);
        assertEquals(100, response.usageStats.inputTokens);
        assertEquals(20, response.usageStats.outputTokens);
        assertEquals(10, response.usageStats.cachedInputTokens);
        assertEquals(
                "东京",
                new JSONObject(response.businessJson).getString("location_name")
        );
    }

    @Test
    public void parsesObjectResultWhenCleanedJsonIsMissing() throws Exception {
        String body = "{\"success\":true,\"data\":{\"result\":{"
                + "\"anime_names\":[],\"location_name\":\"上海 东方明珠\","
                + "\"is_domestic\":true}}}";

        DoubaoVisionClient.RecognitionResponse response =
                DoubaoVisionClient.parseGatewayResponse(body);

        assertEquals(
                "上海 东方明珠",
                new JSONObject(response.businessJson).getString("location_name")
        );
        assertNull(response.usageEventId);
    }

    @Test
    public void noArgClientFailsClearlyInsteadOfCallingProviderDirectly() {
        AtomicReference<Exception> failure = new AtomicReference<>();

        new DoubaoVisionClient().identifyLocation(
                "ZmFrZS1pbWFnZQ==",
                null,
                new DoubaoVisionClient.Callback() {
                    @Override
                    public void onSuccess(String responseBody) {
                        // Not expected.
                    }

                    @Override
                    public void onFailure(Exception exception) {
                        failure.set(exception);
                    }
                }
        );

        assertNotNull(failure.get());
        assertTrue(failure.get().getMessage().contains("Context"));
    }

    @Test
    public void parsesPilgrimageVisionRouteFallbackFingerprintAndWorkCandidates() throws Exception {
        String fp = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String body = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[\\\"吹响！上低音号\\\",\\\"某待核实作品\\\"],"
                + "\\\"location_name\\\":\\\"宇治桥\\\",\\\"is_domestic\\\":false}\","
                + "\"model\":\"doubao-seed-2-0-lite-260428\","
                + "\"actual_model_label\":\"豆包 Seed 2.0 Lite\","
                + "\"fallback_used\":true,"
                + "\"fallback_reason\":\"主识图模型达到频率限制，已使用备用模型\","
                + "\"image_fingerprint\":\"" + fp + "\","
                + "\"vision_route\":{"
                + "\"revision\":3,"
                + "\"requested_model\":\"doubao-seed-2-1-lite-260915\","
                + "\"effective_model\":\"doubao-seed-2-0-lite-260428\","
                + "\"fallback_used\":true,"
                + "\"fallback_reason\":\"primary_rate_limited\""
                + "},"
                + "\"work_candidates\":["
                + "{\"work_name\":\"吹响！上低音号\",\"subject_id\":115908,\"spot_name\":\"宇治桥\","
                + "\"verified_spot_evidence\":true,\"evidence_note\":\"该地标有作品取景资料，具体分镜需核实\","
                + "\"source_url\":\"https://anitabi.cn/map?c=115908\"},"
                + "{\"name\":\"某待核实作品\",\"subject_id\":null,\"spot_name\":\"宇治桥\","
                + "\"verified_spot_evidence\":false,\"evidence_note\":\"识图线索，点位待核实\",\"source_url\":null}"
                + "],"
                + "\"personal_correction\":{\"work_name\":\"吹响！上低音号\",\"spot_name\":\"宇治桥\",\"subject_id\":115908,\"point_id\":\"pt_uji_01\"}"
                + "}}";

        DoubaoVisionClient.RecognitionResponse response = DoubaoVisionClient.parseGatewayResponse(body);

        assertEquals("豆包 Seed 2.0 Lite", response.getActualModelLabel());
        assertTrue(response.isFallbackUsed());
        assertEquals("主识图模型达到频率限制，已使用备用模型", response.getFallbackReason());
        assertEquals(fp, response.getImageFingerprint());
        assertNotNull(response.getVisionRoute());
        assertNotNull(response.getVisionRouteInfo());
        assertEquals(Integer.valueOf(3), response.visionRouteInfo.revision);
        assertEquals("doubao-seed-2-1-lite-260915", response.visionRouteInfo.requestedModel);
        assertEquals("doubao-seed-2-0-lite-260428", response.visionRouteInfo.effectiveModel);
        assertTrue(response.visionRouteInfo.fallbackUsed);
        assertEquals("primary_rate_limited", response.visionRouteInfo.fallbackReason);

        assertEquals(2, response.getWorkCandidates().size());
        TourAgentModels.VisionWorkCandidate verified = response.workCandidates.get(0);
        assertEquals("吹响！上低音号", verified.workName);
        assertEquals(115908, verified.subjectId);
        assertEquals("宇治桥", verified.spotName);
        assertTrue(verified.verifiedSpotEvidence);
        assertEquals("该地标有作品取景资料，具体分镜需核实", verified.evidenceNote);
        assertEquals("https://anitabi.cn/map?c=115908", verified.sourceUrl);

        TourAgentModels.VisionWorkCandidate unverified = response.workCandidates.get(1);
        assertEquals("某待核实作品", unverified.workName);
        assertEquals(0, unverified.subjectId);
        assertFalse(unverified.verifiedSpotEvidence);
        assertEquals("", unverified.sourceUrl);

        assertNotNull(response.getPersonalCorrection());
        assertEquals("吹响！上低音号", response.personalCorrection.workName);
        assertEquals("pt_uji_01", response.personalCorrection.pointId);
    }

    @Test
    public void parsesStringVisionRouteAndNullImageFingerprintCleanly() throws Exception {
        String body = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[],\\\"location_name\\\":\\\"故宫\\\",\\\"is_domestic\\\":true}\","
                + "\"model\":\"doubao-seed-2-1-lite-260915\","
                + "\"actual_model_label\":\"豆包 Seed 2.1 Lite\","
                + "\"fallback_used\":false,"
                + "\"fallback_reason\":null,"
                + "\"image_fingerprint\":null,"
                + "\"vision_route\":\"ark-primary\""
                + "}}";

        DoubaoVisionClient.RecognitionResponse response = DoubaoVisionClient.parseGatewayResponse(body);

        assertEquals("豆包 Seed 2.1 Lite", response.actualModelLabel);
        assertFalse(response.fallbackUsed);
        assertNull(response.fallbackReason);
        assertNull(response.imageFingerprint);
        assertEquals("ark-primary", response.visionRoute);
        assertNotNull(response.visionRouteInfo);
        assertEquals("ark-primary", response.visionRouteInfo.rawValue);
        assertTrue(response.workCandidates.isEmpty());
    }
}
