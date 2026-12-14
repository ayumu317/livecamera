package com.example.livecamera;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class TravelRouteComparisonTest {
    private int previews;
    private final Set<String> field = new HashSet<>();
    private final List<String> answers = new ArrayList<>();
    private boolean rateLimited, broken, noWinner, missingHeight;

    private JsonObject preview(int n) {
        int id = previews++;
        JsonObject data = new JsonObject(), trip = new JsonObject(), leg = new JsonObject();
        leg.addProperty("seconds", 420);
        data.add("current", trip);
        JsonArray items = new JsonArray();
        trip.add("items", items);
        for (int i = 0; i < n; i++) {
            JsonObject item = new JsonObject();
            item.addProperty("index", i);
            item.add("leg", leg);
            item.addProperty("arrival_utc", "2026-12-15T0" + (i+1) + ":00:00.000Z");
            item.addProperty("hours", "全天");
            item.addProperty("risk", i == 0 && (id == 1 || noWinner) ? "unknown" : "");
            items.add(item);
        }
        trip.addProperty("walk_minutes", 7 * (n+1));
        trip.addProperty("status", id == 0 ? "return_conflict" : "scheduled");
        trip.addProperty("late_minutes", id == 0 ? 10 : 0);
        if (id != 0 || !broken) {
            trip.add("back", leg);
            trip.addProperty("end", "2026-12-15T" + new String[]{"08:10","05:00","06:40","07:00","07:30"}[id] + ":00.000Z");
        }
        return data;
    }

    private String runComparison() {
        List<TourTravelAttractionResult> stops = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            JsonObject item = new JsonObject();
            item.addProperty("attraction_name", "私有站名" + i);
            item.addProperty("map_ref", "{\"stay_minutes\":10,\"place_id\":\"ref_place0" + i + "\"}");
            stops.add(new Gson().fromJson(item, TourTravelAttractionResult.class));
        }
        new TravelRouteComparison(stops, "2026-12-15T00:00:00Z", "2026-12-15T08:00:00Z", (req, callback) -> {
            assertFalse(req.toString().contains("私有站名"));
            if (!req.has("tool")) {
                assertEquals("2026-12-15T08:00:00Z", req.get("return_by").getAsString());
                callback.accept(preview(req.getAsJsonArray("stops").size()));
                return;
            }
            assertTrue(field.add(req.toString()));
            JsonObject result = new JsonObject();
            if (rateLimited) {
                result.addProperty("field_error", "现场查询已限流");
                callback.accept(result);
                return;
            }
            switch (req.get("tool").getAsString()) {
                case "weather":
                    assertTrue(req.has("arrival_utc"));
                    result.addProperty("rain", 75);
                    break;
                case "climb":
                    if (missingHeight) result.addProperty("unknown", true);
                    else result.addProperty("ascent", 10);
                    break;
                default: fail();
            }
            callback.accept(result);
        }, answers::add).start();
        assertEquals(5, previews);
        assertTrue(field.size() <= 13);
        assertEquals(5, stops.size());
        assertEquals(1, answers.size());
        return answers.get(0);
    }

    @Test public void skipsUnverifiedFastestAndCountsReturnClimb() {
        String result = runComparison();
        assertTrue(result.contains("略过第3站「私有站名2」"));
        assertTrue(result.contains("提前90 分钟"));
        assertTrue(result.contains("50 米"));
        assertTrue(result.contains("40 米"));
        assertTrue(result.contains("75%"));
        assertEquals(12, field.size());
    }

    @Test public void fieldFailureStopsRequestsButKeepsComparison() {
        rateLimited = true;
        String text = runComparison();
        assertTrue(text.contains("提前90 分钟"));
        assertTrue(text.contains("现场查询已限流"));
        assertEquals(1, field.size());
    }

    @Test public void missingReturnCannotClaimSavings() {
        broken = true;
        assertTrue(runComparison().contains("无法计算节省时间"));
    }

    @Test public void noVerifiedOptionDoesNotRecommend() {
        noWinner = true;
        missingHeight = true;
        String text = runComparison();
        assertTrue(text.contains("爬升待核实"));
        assertTrue(text.contains("没有能同时核实"));
        assertFalse(text.contains("略过第"));
    }

    @Test public void comparisonRespectsContextAndWrites() {
        assertEquals(TravelFieldQuery.COMPARE, TravelFieldQuery.match("明天下雨，重新安排东京巡礼路线，少爬坡", true));
        assertEquals(TravelFieldQuery.COMPARE, TravelFieldQuery.match("比较路线，行程里少去哪一站", false));
        assertNull(TravelFieldQuery.match("比较路线", false));
        assertNull(TravelFieldQuery.match("比较路线并删除第二站", true));
        assertNull(TravelFieldQuery.match("不要比较路线", true));
    }
}
