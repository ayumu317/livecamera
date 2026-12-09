package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

public class LocationSearchClientTest {

    @Test public void pilotCandidatesRequireExplicitCoordinateSystemAndAcceptZero() throws Exception {
        LocationSearchClient.LocationResult value = LocationSearchClient.parseGatewayResult(
                "{\"success\":true,\"data\":{\"name\":\"测试点\",\"coordinate_type\":\"WGS84\","
                + "\"requires_confirmation\":true,\"candidates\":["
                + "{\"name\":\"有效点\",\"latitude\":0,\"longitude\":0,\"coordinate_type\":\"WGS84\"},"
                + "{\"name\":\"未知坐标系\",\"latitude\":1,\"longitude\":1},"
                + "{\"name\":\"越界\",\"latitude\":200,\"longitude\":1,\"coordinate_type\":\"WGS84\"}]}}"
        ).locationResult;
        org.junit.Assert.assertFalse(value.hasNavigableCoordinates());
        assertEquals(1, value.getCandidates().size());
        assertTrue(value.getCandidates().get(0).hasNavigableCoordinates());
    }

    @Test public void legacyCoordinatesAreNotSilentlyTreatedAsWgs84() throws Exception {
        LocationSearchClient.LocationResult value = LocationSearchClient.parseGatewayResult(
                "{\"success\":true,\"data\":{\"name\":\"旧点位\",\"latitude\":30,\"longitude\":120}}"
        ).locationResult;
        assertTrue(value.hasCoordinates());
        org.junit.Assert.assertFalse(value.hasNavigableCoordinates());
    }

    @Test public void googleCandidatesUsePlaceIdsWithoutExposingCoordinatesForStorage() throws Exception {
        LocationSearchClient.LocationResult value = LocationSearchClient.parseGatewayResult(
                "{\"success\":true,\"data\":{\"name\":\"东京国际展示场\",\"source\":\"google_places\","
                + "\"attribution\":\"Google Maps\",\"candidates\":["
                + "{\"name\":\"Tokyo Big Sight\",\"source\":\"google_places\","
                + "\"place_id\":\"ChIJ_example\",\"latitude\":35,\"longitude\":139,\"coordinate_type\":\"WGS84\"},"
                + "{\"name\":\"不完整的地点\",\"source\":\"google_places\"}]}}"
        ).locationResult;
        assertEquals("Google Maps", value.getAttribution());
        assertEquals(1, value.getCandidates().size());
        LocationSearchClient.LocationResult candidate = value.getCandidates().get(0);
        assertEquals("ChIJ_example", candidate.getGooglePlaceId());
        assertNull(candidate.getLatitude());
        assertNull(candidate.getLongitude());
    }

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
