package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

public class LocationSearchClientTest {

    @Test
    public void parsesSitesLocationAndUsageEvent() throws Exception {
        LocationSearchClient.GatewayLocationResult result =
                LocationSearchClient.parseGatewayResult(
                        "{\"success\":true,\"data\":{"
                                + "\"name\":\"东京国际展示场\","
                                + "\"address\":\"东京都江东区有明\","
                                + "\"longitude\":139.7976,\"latitude\":35.6298,"
                                + "\"usage\":{\"usage_event_id\":\"map_usage_1\"}}}"
                );

        assertEquals("东京国际展示场", result.locationResult.getName());
        assertEquals("东京都江东区有明", result.locationResult.getAddress());
        assertTrue(result.locationResult.hasCoordinates());
        assertEquals("map_usage_1", result.usageEventId);
    }

    @Test
    public void noArgClientFailsClearlyAndStartsWithoutUsageEvent() {
        LocationSearchClient client = new LocationSearchClient();
        AtomicReference<Exception> failure = new AtomicReference<>();

        client.search("东京", false, new LocationSearchClient.Callback() {
            @Override
            public void onSuccess(LocationSearchClient.LocationResult locationResult) {
                // Not expected.
            }

            @Override
            public void onNotFound() {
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
