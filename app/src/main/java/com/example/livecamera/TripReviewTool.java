package com.example.livecamera;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** One model turn. No address, raw map reference, coordinates or personal notes leave the app. */
final class TripReviewTool {
    static final String NAME = "review_trip_stops";
    private final Set<Integer> allowed = new HashSet<>();

    static boolean requested(String text) {
        String s = TravelPlanCommand.masked(text);
        return s.matches(".*(停留|步行规划设置|步行规划条件).*")
                && !s.matches(".*(删除|移除|新增|添加|修改|改成|保存|替换|取消|不要|新建|移动).*");
    }

    static boolean permitted(String name) {
        return NAME.equals(name) || "list_travel_plans".equals(name);
    }

    static JsonArray tools() {
        JsonArray result = new JsonArray();
        for (com.google.gson.JsonElement item : AppAgentBridge.buildOpenAiToolsSchema()) {
            String name = item.getAsJsonObject().getAsJsonObject("function").get("name").getAsString();
            if (permitted(name)) result.add(item);
        }
        return result;
    }

    TripReviewTool(int currentPlan) {
        if (currentPlan > 0) allowed.add(currentPlan);
    }

    void remember(List<AppAgentBridge.TravelPlanSummary> plans) {
        for (AppAgentBridge.TravelPlanSummary plan : plans)
            if (plan.id > 0 && "pending".equals(plan.status)) allowed.add(plan.id);
    }

    int resolve(JsonObject args) {
        if (args.size() != 1 || !args.has("plan_id") || !args.get("plan_id").isJsonPrimitive()
                || !args.getAsJsonPrimitive("plan_id").isNumber()) return 0;
        try {
            int id = Integer.parseInt(args.get("plan_id").getAsString());
            return allowed.contains(id) ? id : 0;
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    static String read(TourInfoApiClient client, TourAuthSession auth, String token, int id) throws InterruptedException {
        if (id <= 0 || token == null || !auth.isLoggedIn() || !token.equals(auth.getToken()))
            return "{\"ok\":false,\"error\":\"select_own_pending_plan_first\"}";
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<TourTravelPlanOverviewResult> ref = new AtomicReference<>();
        client.getTravelPlanOverview(id, token, new TourInfoApiClient.ApiCallback<TourTravelPlanOverviewResult>() {
            @Override public void onSuccess(TourTravelPlanOverviewResult data) { ref.set(data); ready.countDown(); }
            @Override public void onFailure(Exception error) { ready.countDown(); }
        });
        if (!ready.await(6, TimeUnit.SECONDS) || ref.get() == null || !token.equals(auth.getToken())
                || !auth.ownsTravelPlan(ref.get().getPlan())) return "{\"ok\":false,\"error\":\"trip_unavailable\"}";
        return summarize(id, ref.get());
    }

    static String summarize(int id, TourTravelPlanOverviewResult data) {
        List<TourTravelAttractionResult> stops = data.getAttractions();
        if (data.getPlan() == null || data.getPlan().getId() != id || !"pending".equals(data.getPlan().getTravelStatus())
                || stops == null || stops.size() > 100) return "{\"ok\":false,\"error\":\"trip_unavailable\"}";
        JsonArray rows = new JsonArray();
        int total = 0, missing = 0;
        for (TourTravelAttractionResult stop : stops) {
            if (stop == null || stop.getPlanId() != id) return "{\"ok\":false,\"error\":\"invalid_stop\"}";
            JsonObject row = new JsonObject();
            row.addProperty("number", rows.size() + 1);
            row.addProperty("name", stop.getAttractionName());
            JsonObject point = MapsTripSheet.savedPoint(stop);
            row.addProperty("ready_for_walking_preview", point != null);
            if (point == null) missing++;
            else {
                int minutes = point.get("stay_minutes").getAsInt();
                total += minutes;
                row.addProperty("stay_minutes", minutes);
            }
            rows.add(row);
        }
        JsonObject result = new JsonObject();
        result.addProperty("ok", true);
        result.add("stops", rows);
        result.addProperty("known_stay_minutes", total);
        result.addProperty("needs_check", missing);
        result.addProperty("scope", "含首站的已知停留小计，不含交通、等待，未检查开放时间。未就绪站需核对位置或停留设置。");
        return result.toString();
    }
}
