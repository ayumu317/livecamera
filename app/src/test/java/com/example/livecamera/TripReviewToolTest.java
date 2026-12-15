package com.example.livecamera;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TripReviewToolTest {
    static final List<AppAgentBridge.TravelPlanSummary> plans = Arrays.asList(
            new AppAgentBridge.TravelPlanSummary(706, "大阪散步", "大阪", "", "pending", null),
            new AppAgentBridge.TravelPlanSummary(853, "东京晴空", "东京", "", "pending", null));

    static TourTravelPlanOverviewResult sample() {
        JsonObject root = new JsonObject(), plan = new JsonObject();
        plan.addProperty("id", 853);
        plan.addProperty("travel_status", "pending");
        root.add("plan", plan);
        JsonArray stops = new JsonArray();
        for (int i = 1; i <= 3; i++) {
            JsonObject stop = new JsonObject();
            stop.addProperty("plan_id", 853);
            stop.addProperty("attraction_name", new String[]{"", "白桥", "星丘", "南岸"}[i]);
            stop.addProperty("address", "private");
            if (i != 2) stop.addProperty("map_ref", "{\"place_id\":\"private_ref_00" + i
                    + "\",\"stay_minutes\":" + (i == 1 ? 23 : 34) + "}");
            stops.add(stop);
        }
        root.add("attractions", stops);
        return new Gson().fromJson(root, TourTravelPlanOverviewResult.class);
    }

    @Test public void readOnlyRouting() {
        assertTrue(TripReviewTool.requested("看看计划每站的停留时间"));
        assertFalse(TripReviewTool.requested("修改计划的停留时间"));
        assertFalse(TripReviewTool.requested("查询计划「停留」"));
        assertEquals(2, TripReviewTool.tools().size());
        assertFalse(TripReviewTool.permitted("save_pilgrim_diary_note"));
    }

    @Test public void scopedIdsOnly() {
        TripReviewTool tool = new TripReviewTool(0);
        JsonObject args = new JsonObject();
        args.addProperty("plan_id", 853);
        assertEquals(0, tool.resolve(args));
        tool.remember(plans);
        assertEquals(853, tool.resolve(args));
        args.addProperty("delete", true);
        assertEquals(0, tool.resolve(args));
        args.remove("delete");
        args.addProperty("plan_id", 853.5);
        assertEquals(0, tool.resolve(args));
    }

    @Test public void countsOnlyVerifiedStays() {
        String result = TripReviewTool.summarize(853, sample());
        assertFalse(result.contains("private"));
        JsonObject data = JsonParser.parseString(result).getAsJsonObject();
        assertEquals(57, data.get("known_stay_minutes").getAsInt());
        assertEquals(1, data.get("needs_check").getAsInt());
        assertFalse(data.getAsJsonArray("stops").get(1).getAsJsonObject().has("stay_minutes"));
        assertFalse(TripReviewTool.summarize(706, sample()).contains("星丘"));
    }
}
