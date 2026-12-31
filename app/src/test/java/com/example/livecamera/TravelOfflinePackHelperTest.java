package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.Test;

public class TravelOfflinePackHelperTest {

    private static final Gson GSON = new Gson();

    @Test
    public void serializeAndParseOverview_roundTripPreservesPlanAndAttractions() {
        TourTravelPlanOverviewResult overview = buildSampleOverview(42, "镰仓圣地一日巡礼", 3);
        long savedAt = 1776254400000L;

        String json = TravelOfflinePackHelper.serializePackJson(overview, savedAt, 10, 4, 1_258_291L);
        assertNotNull(json);
        assertTrue(json.contains("镰仓圣地一日巡礼"));

        TourTravelPlanOverviewResult restored = TravelOfflinePackHelper.parseCachedOverview(json);
        assertNotNull(restored);
        assertNotNull(restored.getPlan());
        assertEquals(42, restored.getPlan().getId());
        assertEquals("镰仓圣地一日巡礼", restored.getPlan().getPlanName());
        assertEquals("镰仓", restored.getPlan().getDestinationCity());
        assertNotNull(restored.getAttractions());
        assertEquals(3, restored.getAttractions().size());
        assertEquals("站点 1", restored.getAttractions().get(0).getAttractionName());
        assertEquals(35.3067, restored.getAttractions().get(0).getLatitude(), 1e-6);
        assertEquals(139.5005, restored.getAttractions().get(0).getLongitude(), 1e-6);
    }

    @Test
    public void parsePackSummary_extractsAllMetadataFieldsAccurately() {
        TourTravelPlanOverviewResult overview = buildSampleOverview(88, "京都宇治京吹之旅", 6);
        long savedAt = 1776258000000L;

        String json = TravelOfflinePackHelper.serializePackJson(overview, savedAt, 12, 5, 2_097_152L);
        TravelOfflinePackHelper.OfflinePackSummary summary = TravelOfflinePackHelper.parsePackSummary(json);

        assertNotNull(summary);
        assertEquals(88, summary.planId);
        assertEquals("京都宇治京吹之旅", summary.planName);
        assertEquals(6, summary.stopCount);
        assertEquals(12, summary.cachedMapTiles);
        assertEquals(5, summary.cachedImages);
        assertEquals(savedAt, summary.savedAtMs);
        assertEquals(2_097_152L, summary.estimatedBytes);
    }

    @Test
    public void formatStatusLabel_formatsMegabytesKilobytesAndSmallSizesCleanly() {
        TravelOfflinePackHelper.OfflinePackSummary mbPack = new TravelOfflinePackHelper.OfflinePackSummary(
                1, "镰仓", 6, 8, 2, 1000L, 1_258_291L
        );
        assertEquals("已离线缓存 · 6 站点 · 1.2 MB", mbPack.formatStatusLabel());

        TravelOfflinePackHelper.OfflinePackSummary kbPack = new TravelOfflinePackHelper.OfflinePackSummary(
                2, "宇治", 4, 4, 0, 1000L, 15_360L
        );
        assertEquals("已离线缓存 · 4 站点 · 15.0 KB", kbPack.formatStatusLabel());

        TravelOfflinePackHelper.OfflinePackSummary smallPack = new TravelOfflinePackHelper.OfflinePackSummary(
                3, "草稿", 1, 0, 0, 1000L, 512L
        );
        assertEquals("已离线缓存 · 1 站点 · 512 B", smallPack.formatStatusLabel());

        TravelOfflinePackHelper.OfflinePackSummary zeroPack = new TravelOfflinePackHelper.OfflinePackSummary(
                4, "空行程", 0, 0, 0, 1000L, 0L
        );
        assertEquals("已离线缓存 · 0 站点 · 0 KB", zeroPack.formatStatusLabel());
    }

    @Test
    public void parseMethods_handleNullBlankCorruptAndUnrelatedJsonSafely() {
        assertNull(TravelOfflinePackHelper.parsePackSummary(null));
        assertNull(TravelOfflinePackHelper.parsePackSummary("   "));
        assertNull(TravelOfflinePackHelper.parsePackSummary("{not valid json"));
        assertNull(TravelOfflinePackHelper.parsePackSummary("[]"));
        assertNull(TravelOfflinePackHelper.parsePackSummary("{\"unrelated\":true}"));

        assertNull(TravelOfflinePackHelper.parseCachedOverview(null));
        assertNull(TravelOfflinePackHelper.parseCachedOverview(""));
        assertNull(TravelOfflinePackHelper.parseCachedOverview("{corrupt"));
        assertNull(TravelOfflinePackHelper.parseCachedOverview("{\"plan_id\":1}"));
    }

    @Test
    public void parsePackSummary_fallsBackToNestedOverviewWhenTopLevelFieldsOmitted() {
        TourTravelPlanOverviewResult overview = buildSampleOverview(19, "飞驒高山巡礼", 2);
        JsonObject minimal = new JsonObject();
        minimal.add("overview", GSON.toJsonTree(overview));
        minimal.addProperty("saved_at_ms", 1776260000000L);
        minimal.addProperty("estimated_bytes", 4096L);

        TravelOfflinePackHelper.OfflinePackSummary summary = TravelOfflinePackHelper.parsePackSummary(
                GSON.toJson(minimal)
        );
        assertNotNull(summary);
        assertEquals(19, summary.planId);
        assertEquals("飞驒高山巡礼", summary.planName);
        assertEquals(2, summary.stopCount);
        assertEquals(0, summary.cachedMapTiles);
        assertEquals(0, summary.cachedImages);
        assertEquals(4096L, summary.estimatedBytes);
        assertEquals("已离线缓存 · 2 站点 · 4.0 KB", summary.formatStatusLabel());
    }

    private static TourTravelPlanOverviewResult buildSampleOverview(int planId, String planName, int stopCount) {
        JsonObject plan = new JsonObject();
        plan.addProperty("id", planId);
        plan.addProperty("plan_name", planName);
        plan.addProperty("destination_name", "镰仓江之岛");
        plan.addProperty("destination_city", "镰仓");
        plan.addProperty("destination_country", "日本");
        plan.addProperty("start_date", "2026-05-01");
        plan.addProperty("end_date", "2026-05-02");
        plan.addProperty("travel_days", 2);

        JsonArray attractions = new JsonArray();
        for (int i = 0; i < stopCount; i++) {
            JsonObject stop = new JsonObject();
            stop.addProperty("id", planId * 100 + i + 1);
            stop.addProperty("plan_id", planId);
            stop.addProperty("attraction_name", "站点 " + (i + 1));
            stop.addProperty("address", "镰仓市区域 " + (i + 1));
            stop.addProperty("latitude", 35.3067 + i * 0.005);
            stop.addProperty("longitude", 139.5005 + i * 0.005);
            stop.addProperty("description", "圣地打卡点 #" + (i + 1));
            stop.addProperty("sort_order", i + 1);
            attractions.add(stop);
        }

        JsonObject root = new JsonObject();
        root.add("plan", plan);
        root.add("attractions", attractions);
        return GSON.fromJson(root, TourTravelPlanOverviewResult.class);
    }
}
