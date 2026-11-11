package com.example.livecamera;

import static org.junit.Assert.assertEquals;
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
}
