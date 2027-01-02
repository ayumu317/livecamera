package com.example.livecamera;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.example.livecamera.TripDiscovery.*;

public class TripDiscoveryTest {
    static final String EXAMPLE = "明天下午才到东京，帮我看看收藏里哪些机位跟待出行计划「东京晴空」顺路，晚上八点前要回新宿，尽量不要走太多路。";
    static final String NOW = "现在从首站出发，看看计划「东京晴空」如何少走路，顺路查开放时间";
    static final JsonObject EMPTY = new JsonObject();
    static JsonObject obj(String text) { return JsonParser.parseString(text).getAsJsonObject(); }
    static final JsonObject ID = obj("{plan_id:853}");
    static class Sample implements TripDiscovery.Source {
        boolean active = true;
        int reads, walks;
        final Gson gson = new Gson();
        public JsonObject favorites() {
            reads++;
            return obj("{total:3,items:[{user_id:42,route_name:'月见桥 导航路线',route_summary:'private'},"
                    + "{user_id:42,route_name:'月见桥 导航路线'},{user_id:9,route_name:'private'}]}");
        }
        public List<TourTravelPlanResult> plans() {
            return Arrays.asList(plan(42,853,"东京晴空"),plan(9,852,"private"));
        }
        TourTravelPlanResult plan(int owner, int id, String name) {
            return gson.fromJson(obj("{user_id:"+owner+",id:"+id+",travel_status:pending,plan_name:'"+name+"'}"),TourTravelPlanResult.class);
        }
        public TourTravelPlanOverviewResult overview(int id) {
            JsonObject root = gson.toJsonTree(TripReviewToolTest.sample()).getAsJsonObject();
            root.add("plan", gson.toJsonTree(plans().get(0)));
            root.getAsJsonArray("attractions").remove(1);
            return gson.fromJson(root,TourTravelPlanOverviewResult.class);
        }
        public JsonObject walk(JsonObject req) {
            walks++;
            assertFalse(req.has("return_by"));
            assertEquals(1, req.getAsJsonArray("stops").size());
            return obj("{current:{items:[{index:0,leg:{seconds:720,meters:840,source:maps},hours:'今日开放时段 10:00–18:00'}],walk_minutes:12}}");
        }
        public List<TourAgentModels.AgentStopItem> spots(String anime) { return Collections.emptyList(); }
        TripDiscovery tool(String message) { return new TripDiscovery(message,"42",this,()->active,label->{}); }
    }
    static boolean ok(String result) { return obj(result).get("ok").getAsBoolean(); }
    @Test public void routeComplexAdviceOnly() {
        assertTrue(requested(EXAMPLE));
        assertTrue(requested("明天下午到东京，看看收藏里哪些顺路，少走路，晚上八点回新宿"));
        assertTrue(requested(NOW));
        assertFalse(requested("保存行程，顺路加入收藏"));
        assertFalse(requested("删除计划「收藏里哪些顺路」"));
        assertFalse(requested("别查收藏，看看计划"));
        assertFalse(requested("帮我查计划各站停留时间"));
    }
    @Test public void favoritesOnlyAndNoWrite() {
        Sample sample = new Sample();
        TripDiscovery d = sample.tool("看看我收藏的机位");
        assertEquals(1,d.tools().size());
        for (String key : Arrays.asList(PLANS,REVIEW,WALK,SPOTS,"propose_add_spots_to_plan","save_pilgrim_diary_note"))
            assertFalse(ok(d.executeTool(key,EMPTY)));
        assertFalse(ok(d.executeTool(FAVORITES,ID)));
        String f = d.executeTool(FAVORITES,EMPTY);
        assertTrue(f.contains("月见桥"));
        assertFalse(f.contains("private"));
        assertEquals(1,obj(f).getAsJsonArray("items").size());
        assertEquals(f,d.executeTool(FAVORITES,EMPTY));
        assertEquals(1,sample.reads);
    }
    @Test public void checkAccountBeforeAndAfter() {
        Sample sample = new Sample() {
            public JsonObject favorites() { active=false; return super.favorites(); }
        };
        TripDiscovery d = sample.tool(EXAMPLE);
        assertFalse(ok(d.executeTool(FAVORITES,EMPTY)));
        assertFalse(d.finish("secret").contains("secret"));
        assertFalse(ok(d.executeTool(PLANS,EMPTY)));
    }
    @Test public void noFabricatedOrForeignIds() {
        TripDiscovery d = new Sample().tool(EXAMPLE);
        assertFalse(ok(d.executeTool(REVIEW,ID)));
        assertFalse(d.executeTool(PLANS,EMPTY).contains("private"));
        for (String arg : Arrays.asList("{plan_id:'853'}","{plan_id:852}","{plan_id:853,extra:1}","{plan_id:853.1}"))
            assertFalse(ok(d.executeTool(REVIEW,obj(arg))));
        String result=d.executeTool(REVIEW,ID);
        assertTrue(result.contains("南岸"));
        assertFalse(result.contains("private"));
        assertFalse(ok(d.executeTool(WALK,ID)));
    }
    @Test public void walkOnlyAfterReview() {
        Sample sample = new Sample();
        TripDiscovery d = sample.tool(NOW);
        assertTrue(ok(d.executeTool(PLANS,EMPTY)));
        assertFalse(ok(d.executeTool(WALK,ID)));
        assertTrue(ok(d.executeTool(REVIEW,ID)));
        assertTrue(d.executeTool(WALK,ID).contains("840"));
        assertTrue(d.executeTool(WALK,ID).contains("10:00–18:00"));
        assertEquals(1,sample.walks);
        assertTrue(d.finish("建议").contains("不含返程"));
        assertTrue(d.finish("建议").contains("今日开放时段 10:00–18:00"));
        assertFalse(d.finish("建议").contains("private"));
    }
    @Test public void failClosedOnStalePlan() {
        Sample s = new Sample(){
            public TourTravelPlanOverviewResult overview(int id) {
                TourTravelPlanOverviewResult data = super.overview(id);
                JsonObject root=gson.toJsonTree(data).getAsJsonObject();
                root.add("plan",gson.toJsonTree(plan(9,853,"东京晴空")));
                return gson.fromJson(root,TourTravelPlanOverviewResult.class);
            }
        };
        TripDiscovery d = s.tool(NOW);
        d.executeTool(PLANS,EMPTY);
        assertFalse(ok(d.executeTool(REVIEW,ID)));
        assertFalse(ok(d.executeTool(WALK,ID)));
        assertEquals(0,s.walks);
    }
    @Test public void unknownIsNotEmptyAndCanRecover() {
        Sample s = new Sample(){ public JsonObject favorites() { return ++reads==1 ? null : super.favorites(); } };
        TripDiscovery d = s.tool(EXAMPLE);
        assertFalse(ok(d.executeTool(FAVORITES,EMPTY)));
        assertFalse(d.finish("没有收藏").contains("没有收藏"));
        assertTrue(ok(d.executeTool(FAVORITES,EMPTY)));
        assertTrue(d.finish("建议").contains("未核实步行"));
    }
    @Test public void invalidArgumentsCannotBecomeEmptyRequests() {
        for (String raw : Arrays.asList("[]","{","null","false","123"))
            assertNull(OpenCodeDirectClient.parseToolArguments(raw));
        assertEquals(ID,OpenCodeDirectClient.parseToolArguments("{\"plan_id\":853}"));
    }
    @Test public void clarificationPreservesConstraintsWithoutCarryingCommands() {
        String reply = "下午两点半到东京站";
        String joined = TripDiscovery.clarify(EXAMPLE, reply);
        assertTrue(joined.contains("新宿") && joined.endsWith(reply));
        assertEquals(reply,TripDiscovery.clarify(joined,reply));
        for (String other : Arrays.asList("删除下午三点的计划","改名到东京站","别查了，三点到","今天三点天气怎么样？","拍照"))
            assertEquals(other,TripDiscovery.clarify(EXAMPLE,other));
    }
    @Test public void mapRequiresUniqueUserTitleAndActiveTurn() {
        Sample s = new Sample();
        TripDiscovery d=s.tool("现在从首站出发，看看计划怎么少走路");
        d.executeTool(PLANS,EMPTY);
        d.executeTool(REVIEW,ID);
        assertFalse(ok(d.executeTool(WALK,ID)));
        assertEquals(0,s.walks);
        s.active=false;
        assertFalse(d.activeForNextRound());
    }
    @Test public void clarificationAndRoutePrecedence() {
        String prompt = "下午三点出发，看看行程里的收藏哪些顺路，晚上八点回到新宿";
        assertTrue(new RouteDialogue().accepts(prompt));
        assertTrue(TripDiscovery.preferDiscovery(prompt,true,true));
        assertFalse(TripDiscovery.preferDiscovery("明天出发，计划怎么走得少",true,true));
        assertTrue(TripDiscovery.preferDiscovery("明天出发，计划怎么走得少",true,false));
        assertFalse(TripDiscovery.preferDiscovery("删除计划里的收藏",false,false));
    }
    @Test public void onlyExplicitWorkMayBeLookedUp() {
        Sample sample = new Sample(){
            public List<TourAgentModels.AgentStopItem> spots(String name) { reads++; return Collections.emptyList(); }
        };
        TripDiscovery d = sample.tool("帮我看看收藏中有哪些《晴空》的机位");
        assertFalse(ok(d.executeTool(SPOTS,obj("{anime_name:'其他'}"))));
        assertEquals(0,sample.reads);
        assertFalse(ok(d.executeTool(SPOTS,obj("{anime_name:'晴空'}"))));
        assertEquals(1,sample.reads);
    }
    @Test public void authenticatedFavoriteRouteRequest() throws Exception {
        try (okhttp3.mockwebserver.MockWebServer server = new okhttp3.mockwebserver.MockWebServer()) {
            server.start();
            server.enqueue(new okhttp3.mockwebserver.MockResponse()
                    .setBody("{\"success\":true,\"code\":200,\"data\":{\"items\":[],\"total\":0}}"));
            TourInfoApiClient client = new TourInfoApiClient(server.url("/").toString());
            JsonObject page = TripComparisonTool.await(cb -> client.listFavoriteRoutes("fixture", cb));
            assertNotNull(page);
            assertEquals(0,page.getAsJsonArray("items").size());
            okhttp3.mockwebserver.RecordedRequest req = server.takeRequest();
            assertEquals("GET",req.getMethod());
            assertEquals("/api/admin/favorite-routes?page=1&page_size=30",req.getPath());
            assertEquals("Bearer fixture",req.getHeader("Authorization"));
            assertNull(TripComparisonTool.<JsonObject>await(cb -> client.listFavoriteRoutes("", cb)));
            assertEquals(1,server.getRequestCount());
        }
    }
}
