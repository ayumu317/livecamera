package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

public class SerpApiClientTest {

    @Test
    public void parsesSitesImageAndUsageEvent() throws Exception {
        SerpApiClient.ImageSearchResult result = SerpApiClient.parseGatewayResult(
                "{\"success\":true,\"data\":{"
                        + "\"image_url\":\"https://images.example.com/cover.jpg\","
                        + "\"usage\":{\"usage_event_id\":\"serp_usage_1\"}}}"
        );

        assertEquals("https://images.example.com/cover.jpg", result.imageUrl);
        assertEquals("serp_usage_1", result.usageEventId);
    }

    @Test
    public void remainsCompatibleWithRawSerpShape() throws Exception {
        SerpApiClient.ImageSearchResult result = SerpApiClient.parseGatewayResult(
                "{\"images_results\":[{\"original\":\"https://images.example.com/raw.jpg\"}]}"
        );

        assertEquals("https://images.example.com/raw.jpg", result.imageUrl);
        assertNull(result.usageEventId);
    }

    @Test
    public void noArgClientFailsClearlyAndStartsWithoutUsageEvent() {
        SerpApiClient client = new SerpApiClient();
        AtomicReference<Exception> failure = new AtomicReference<>();

        client.fetchImageByQuery("test", new SerpApiClient.Callback() {
            @Override
            public void onSuccess(String imageUrl) {
                // Not expected.
            }

            @Override
            public void onFailure(Exception exception) {
                failure.set(exception);
            }
        });

        assertNull(client.getLastUsageEventId());
        assertNotNull(failure.get());
        assertTrue(failure.get().getMessage().contains("Context"));
    }
}
