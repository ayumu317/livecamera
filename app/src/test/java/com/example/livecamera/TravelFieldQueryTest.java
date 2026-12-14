package com.example.livecamera;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static com.example.livecamera.TravelFieldQuery.*;
import static org.junit.Assert.*;

public class TravelFieldQueryTest {
    private TourTravelAttractionResult stop(String name, String ref) {
        JsonObject item = new JsonObject();
        item.addProperty("attraction_name", name);
        item.addProperty("map_ref", ref);
        return new Gson().fromJson(item, TourTravelAttractionResult.class);
    }

    private List<TourTravelAttractionResult> stops() {
        return Arrays.asList(stop("车站", "{\"place_id\":\"ref_place01\",\"stay_minutes\":10,\"notes\":\"private\"}"),
                stop("走廊", "{\"place_id\":\"ref_place02\",\"stay_minutes\":20,\"role\":\"入口\"}"));
    }

    @Test public void plainChatAndPlanWritesRemainSeparate() {
        assertNull(match("今天会下雨吗", false));
        assertNull(match("查询行程「有天气和爬坡」", true));
        assertNull(match("删除计划里的第二站，查天气", true));
        assertNull(match("看看从当前位置步行多久", true));
        assertNull(match("不要查天气", true));
        assertEquals(WALK, match("第一站到第二站走多久", true));
        assertEquals(WALK, match("行程的开放时间", false));
        assertEquals(CLIMB, match("哪些路段要爬坡", true));
        assertEquals(STREET, match("第二站入口街景", true));
        assertEquals(WEATHER, match("第二个计划天气", false));
        assertEquals(INDOOR, match("下午下雨，帮我优先安排室内地点", true));
        assertEquals(CHOOSE, match("查一下天气和坡度", true));
    }

    @Test public void numbersReferToStopsOrLegsAndNotTitles() {
        assertTrue(hasPlanIndex("查第二个计划第一站天气"));
        assertFalse(hasPlanIndex("查第二个站点天气"));
        assertTrue(hasNamedPlan("查行程「东京」天气"));
        assertEquals(Arrays.asList(2, 0), indices("第三站到第一站走多久", 3));
        assertEquals(Arrays.asList(1, 2), indices("第二段爬坡", 3));
        assertEquals(Arrays.asList(1), indices("「第九站」计划第2站天气", 3));
        assertThrows(IllegalArgumentException.class, () -> indices("第0站天气", 2));
        assertThrows(IllegalArgumentException.class, () -> indices("第二段爬坡", 2));
        assertThrows(IllegalArgumentException.class, () -> indices("第一站到第一站", 2));
    }

    @Test public void onlyConfirmedReferencesLeaveThePhone() {
        JsonObject body = route(stops(), "time", "deadline");
        assertEquals("confirmed_spot", str(body, "start_kind"));
        assertFalse(body.has("use_current_location"));
        assertFalse(body.toString().contains("private"));
        assertFalse(body.toString().contains("车站"));
        assertEquals(1, body.getAsJsonArray("stops").size());
        assertEquals("deadline", str(body, "return_by"));
        assertFalse(route(stops(), "time", "").has("return_by"));
        assertThrows(IllegalArgumentException.class, () -> point(stop("旧站", "{}")));
        assertThrows(IllegalArgumentException.class, () -> route(stops().subList(0, 1), "time", ""));
    }

    @Test public void weatherKeepsAttributionAndDoesNotInventMissingForecast() {
        JsonObject data = JsonParser.parseString("{\"rain\":75,\"zone\":\"Asia/Tokyo\"}").getAsJsonObject();
        assertTrue(forecast(data).contains("75%"));
        assertTrue(forecast(data).contains("ウェザーニューズ"));
        assertTrue(forecast(data).contains("雨天备选"));
        assertFalse(forecast(new JsonObject()).contains("%"));
    }

    @Test public void hoursAndReturnRisksStayVisibleAndBrokenLegsHaveNoTotal() {
        JsonObject data = JsonParser.parseString("{\"current\":{\"items\":[{\"index\":0,\"risk\":\"closed\",\"hours\":\"当天未开放\",\"leg\":{\"seconds\":65,\"source\":\"Google Maps\"}}],\"walk_minutes\":2,\"late_minutes\":8}}").getAsJsonObject();
        String answer = describe(data, stops());
        assertTrue(answer.contains("预计无法入场"));
        assertTrue(answer.contains("1 分 5 秒"));
        assertTrue(answer.contains("超出返程时限 8 分钟"));
        data.getAsJsonObject("current").getAsJsonArray("items").get(0).getAsJsonObject().addProperty("risk", "unavailable");
        assertFalse(describe(data, stops()).contains("合计步行"));
    }
}
