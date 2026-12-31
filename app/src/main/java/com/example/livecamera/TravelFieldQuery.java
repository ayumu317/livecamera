package com.example.livecamera;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read-only requests against confirmed map references. Never sends the chat or a GPS fix. */
enum TravelFieldQuery {
    WALK, CLIMB, WEATHER, STREET, INDOOR, COMPARE, TRANSPORT, CHOOSE;

    private static final Pattern INDEX = Pattern.compile("第([一二两三四五六七八九十百零〇0-9]+)(站|段|个站点|个机位|个景点)");
    private static final Pattern PLAN_INDEX = Pattern.compile("第[一二两三四五六七八九十百零〇0-9]+(个|份|条)(?!站点|机位|景点|地点)");

    static boolean hasPlanIndex(String prompt) {
        return PLAN_INDEX.matcher(TravelPlanCommand.masked(prompt)).find();
    }

    static boolean hasNamedPlan(String prompt) {
        return TravelPlanCommand.masked(prompt).matches(".*((行程|计划)标题|标题(行程|计划)).*");
    }

    static TravelFieldQuery match(String prompt, boolean context) {
        String s = TravelPlanCommand.masked(prompt);
        if (TransportOptions.requested(prompt) && (context || s.matches(".*(行程|待出行|计划).*") || INDEX.matcher(s).find())) return TRANSPORT;
        if (!context && !s.matches(".*(行程|待出行|计划).*")) return null;
        if (s.matches(".*(不要|不用|不想|别查|取消|删|移除|新增|添加|加入|保存|替换|修改|新建|改名|移动到|附近机位|识图|解说|手帐|拍照|取景构图|当前位置|我的位置).*")) return null;
        if (s.matches(".*(比较路线|对比路线|路线对比|路线比较|少去哪一站|舍弃哪一站|赶得上返程|赶不上返程|重新安排.*路线|重排.*路线).*")
                && !s.matches(".*(街景|公交|驾车|骑行).*")) return COMPARE;
        if (s.matches(".*(室内备选|室内路线|雨天备选|下雨.*室内|室内优先).*")) return INDOOR;
        boolean weather = s.matches(".*(天气|下雨|降雨|降水|气温|带伞).*");
        boolean street = s.contains("街景");
        boolean climb = s.matches(".*(爬坡|爬升|上坡|起伏|坡度|哪.*陡).*");
        boolean walk = s.matches(".*(步行时间|步行耗时|走多久|走多远|步行.*(多久|多少|多远|几分钟)|开放时间|营业时间|几点关|几点开|开门吗|闭馆|走路.*(多久|多远)).*");
        int count = (weather ? 1 : 0) + (street ? 1 : 0) + (climb ? 1 : 0) + (walk ? 1 : 0);
        if (count > 1 || s.contains("现场工具")) return CHOOSE;
        return weather ? WEATHER : street ? STREET : climb ? CLIMB : walk ? WALK : null;
    }

    static List<Integer> indices(String prompt, int count) {
        List<Integer> result = new ArrayList<>();
        Matcher m = INDEX.matcher(TravelPlanCommand.masked(prompt));
        while (m.find()) {
            int n = TravelPlanConversation.number(m.group(1));
            if ("段".equals(m.group(2))) {
                if (!result.isEmpty() || n <= 0 || n >= count) throw new IllegalArgumentException("请核对步行分段序号。");
                result.add(n - 1);
                result.add(n);
            } else {
                if (n < 1 || n > count) throw new IllegalArgumentException("找不到该站，请先核对行程中的站点序号。");
                result.add(n - 1);
            }
        }
        if (result.size() > 2 || (result.size() == 2 && result.get(0).equals(result.get(1)))) {
            throw new IllegalArgumentException("请指定一对不同的起终点，或直接查询整条行程。");
        }
        return result;
    }

    static String str(JsonObject obj, String key) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : "";
    }

    static JsonObject point(TourTravelAttractionResult stop) {
        JsonObject raw = MapsTripSheet.savedPoint(stop);
        if (raw == null) throw new IllegalArgumentException("「" + stop.getAttractionName()
                + "」尚未核对位置。请在待出行计划的步行规划中确认地点，不能仅凭名称推算。");
        JsonObject result = new JsonObject();
        if (raw.has("place_id")) result.add("place_id", raw.get("place_id"));
        else {
            result.addProperty("coordinate_type", "WGS84");
            result.add("latitude", raw.get("latitude"));
            result.add("longitude", raw.get("longitude"));
        }
        result.addProperty("stay_minutes", raw.get("stay_minutes").getAsInt());
        result.addProperty("role", str(raw, "role"));
        return result;
    }

    static JsonObject route(List<TourTravelAttractionResult> stops, String departure, String deadline) {
        if (stops.size() < 2 || stops.size() > 7) {
            throw new IllegalArgumentException("请选一个起点和 1–6 个目的站。也可以直接问「第一站到第二站走多久」。");
        }
        JsonObject req = new JsonObject();
        req.addProperty("maps_version", 1);
        req.addProperty("start_kind", "confirmed_spot");
        req.add("start", point(stops.get(0)));
        JsonArray places = new JsonArray();
        for (int i = 1; i < stops.size(); i++) places.add(point(stops.get(i)));
        req.add("stops", places);
        req.addProperty("depart_at", departure);
        if (!deadline.isEmpty()) req.addProperty("return_by", deadline);
        return req;
    }

    static String forecast(JsonObject data) {
        String rain = str(data, "rain"), degrees = str(data, "degrees"), description = str(data, "description");
        if (data.has("unknown") || (rain.isEmpty() && degrees.isEmpty() && description.isEmpty())) {
            return "该时段暂无可靠预报，请临近出行再查。";
        }
        String zone = str(data, "zone");
        StringBuilder answer = new StringBuilder(description);
        if (!degrees.isEmpty()) answer.append(" ").append(degrees).append("°C");
        if (!rain.isEmpty()) {
            answer.append(" · 降水概率 ").append(rain).append("%");
            if (data.get("rain").getAsDouble() >= 50) answer.append("\n建议带伞，可继续问「雨天备选」，勾选室内站点试排。");
        }
        answer.append("\n\nGoogle Maps\nSource: Includes weather data from Google.");
        if ("Asia/Tokyo".equals(zone)) answer.append("\n気象データ提供：株式会社ウェザーニューズ");
        if ("Asia/Seoul".equals(zone)) answer.append("\n날씨 정보 제공: 웨더뉴스");
        return answer.toString();
    }

    static String describe(JsonObject data, List<TourTravelAttractionResult> stops) {
        return describe(data, stops, stops.get(0).getAttractionName());
    }

    static String describe(JsonObject data, List<TourTravelAttractionResult> stops, String origin) {
        JsonObject trip = data.getAsJsonObject("current");
        JsonArray items = trip.getAsJsonArray("items");
        if (items.size() != stops.size() - 1) throw new IllegalArgumentException("路线数据不完整。");
        StringBuilder answer = new StringBuilder("起点 ").append(origin)
                .append("（起点不计停留，未查起点开放时间）");
        boolean incomplete = false;
        boolean uncertain = false;
        for (int i = 0; i < items.size(); i++) {
            JsonObject item = items.get(i).getAsJsonObject();
            if (item.get("index").getAsInt() != i) throw new IllegalArgumentException("站序不一致。");
            answer.append("\n\n→ ").append(stops.get(i + 1).getAttractionName()).append("  ");
            String risk = str(item, "risk");
            if ("unavailable".equals(risk) || !item.has("leg") || !item.get("leg").isJsonObject()) {
                answer.append("路线中断，无法估计到达时间");
                incomplete = true;
            } else {
                answer.append(leg(item.getAsJsonObject("leg"))).append("\n").append(str(item, "arrive"))
                        .append(" 到达 ").append(str(item, "zone"));
                if (item.has("wait_minutes") && item.get("wait_minutes").getAsInt() > 0) {
                    answer.append(" · 等待 ").append(str(item, "wait_minutes")).append(" 分钟");
                }
            }
            answer.append("\n").append(str(item, "hours"));
            if ("closed".equals(risk)) answer.append(" · 预计无法入场");
            if ("closing_soon".equals(risk)) answer.append(" · 临近闭馆");
            uncertain |= !risk.isEmpty() || str(item, "hours").isEmpty();
        }
        if (trip.has("back") && trip.get("back").isJsonObject()) answer.append("\n\n返回起点  ").append(leg(trip.getAsJsonObject("back")));
        if (incomplete || str(trip, "walk_minutes").isEmpty()) answer.append("\n\n全程步行耗时待核实。");
        else answer.append("\n\n合计步行 ").append(str(trip, "walk_minutes")).append(" 分钟，不含停留与等待。");
        if (!str(trip, "late_minutes").isEmpty() && trip.get("late_minutes").getAsInt() > 0) {
            answer.append("\n预计超出返程时限 ").append(str(trip, "late_minutes")).append(" 分钟。");
        }
        if (uncertain) answer.append("\n有开放时间风险或待核实站点，请勿将本次试算当成已确认行程。");
        return answer.append("\n\n开放信息来源 Google Maps，实际情况以现场为准。").toString();
    }

    private static String leg(JsonObject leg) {
        int seconds = leg.get("seconds").getAsInt();
        if (seconds < 0) throw new IllegalArgumentException();
        String meters = str(leg, "meters");
        return (meters.isEmpty() ? "" : meters + " 米 · ") + seconds / 60 + " 分 " + seconds % 60
                + " 秒 · " + str(leg, "source");
    }
}
