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
    private String prompt = "比较路线";
    private boolean wetSecond, wetThird, steepShortcut, missingForecast, variedTime;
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
            item.addProperty("arrival_utc", "2026-12-15T0" + (i+1) + (variedTime ? ":0" + id + ":00.000Z" : ":00:00.000Z"));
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

    private JsonObject finish;
    @Test public void customReturnIncludedInPreviewAndClimb() {
        finish = new JsonObject();
        finish.addProperty("place_id", "ref_final_101");
        assertTrue(runComparison().contains("返回上野站"));
        assertTrue(field.stream().anyMatch(key -> key.contains("ref_final_101") && key.contains("climb")));
    }

    private String runComparison() {
        List<TourTravelAttractionResult> stops = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            JsonObject item = new JsonObject();
            item.addProperty("attraction_name", "私有站名" + i);
            item.addProperty("map_ref", "{\"stay_minutes\":10,\"place_id\":\"ref_place0" + i + "\"}");
            stops.add(new Gson().fromJson(item, TourTravelAttractionResult.class));
        }
        new TravelRouteComparison(stops, "2026-12-15T00:00:00Z", "2026-12-15T08:00:00Z", prompt, (req, callback) -> {
            assertFalse(req.toString().contains("私有站名"));
            if (!req.has("tool")) {
                assertEquals("2026-12-15T08:00:00Z", req.get("return_by").getAsString());
                if (finish != null) assertEquals(finish,req.get("return_to"));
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
                    if (missingForecast && req.toString().contains("ref_place02")) break;
                    result.addProperty("rain", (wetThird && req.toString().contains("ref_place03"))
                            || (wetSecond && req.toString().contains("ref_place02")) ? 95 : 75);
                    break;
                case "climb":
                    if (missingHeight) result.addProperty("unknown", true);
                    else result.addProperty("ascent", steepShortcut && req.toString().contains("ref_place01")
                            && req.toString().contains("ref_place03") ? 65 : 10);
                    break;
                default: fail();
            }
            callback.accept(result);
        }, (answer, skip) -> {
            assertEquals(noWinner ? 0 : answer.contains("略过第4站") ? 3 : 2, skip.intValue());
            answers.add(answer);
        }).returnTo(finish,finish == null ? "起点" : "上野站").start();
        assertEquals(5, previews);
        assertTrue(field.size() <= 15);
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
        assertEquals(13, field.size());
    }

    @Test public void rainOutranksTimeEvenWithoutElevation() {
        wetThird = missingHeight = true;
        String result = runComparison();
        assertTrue(result.contains("略过第4站"));
        assertTrue(result.contains("晚约 20 分钟"));
        assertTrue(result.contains("爬升数据不全"));
    }

    @Test public void conflictingPreferences() {
        wetSecond = steepShortcut = true;
        assertTrue(runComparison().contains("略过第3站"));
        TravelRouteComparisonTest hills = new TravelRouteComparisonTest();
        hills.wetSecond = hills.steepShortcut = true;
        hills.prompt = "比较路线，尽量少爬坡";
        String result = hills.runComparison();
        assertTrue(result.contains("略过第4站"));
        assertTrue(result.contains("75.0% → 95.0%"));
    }

    @Test public void prioritizesClimb() {
        prompt = "比较路线，尽量少爬坡";
        steepShortcut = true;
        String result = runComparison();
        assertTrue(result.contains("略过第4站"));
        assertTrue(result.contains("爬升 95 → 40 米"));
    }

    @Test public void missingProbabilityDoesNotMeanDry() {
        wetThird = missingForecast = true;
        String result = runComparison();
        assertTrue(result.contains("降水数据不全"));
        assertTrue(result.contains("略过第3站"));
    }

    @Test public void deadlinePreferenceWins() {
        wetThird = steepShortcut = true;
        prompt = "比较路线，尽早返回";
        assertTrue(runComparison().contains("略过第3站"));
        assertEquals(12, field.size());
    }

    @Test public void differentArrivalTimesStayWithinBudget() {
        variedTime = true;
        assertTrue(runComparison().contains("已达预算"));
        assertEquals(15, field.size());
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
