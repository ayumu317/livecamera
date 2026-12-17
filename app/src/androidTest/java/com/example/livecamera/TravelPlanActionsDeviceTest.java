package com.example.livecamera;

import android.content.Context;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.ViewInteraction;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;
import java.util.UUID;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class TravelPlanActionsDeviceTest {
    private final OkHttpClient http = new OkHttpClient();
    private String credential;

    private JsonObject call(String path, String body) throws Exception {
        Request.Builder request = new Request.Builder().url(BuildConfig.SITES_BASE_URL + "/api/" + path);
        if (credential != null) request.header("Authorization", "Bearer " + credential);
        if (body != null) request.post(RequestBody.create(body, MediaType.get("application/json")));
        try (Response response = http.newCall(request.build()).execute()) {
            assertTrue(response.isSuccessful());
            return JsonParser.parseString(response.body().string()).getAsJsonObject().getAsJsonObject("data");
        }
    }

    private ViewInteraction waitFor(String text) throws Exception {
        for (int attempt = 0; attempt < 32; attempt++) {
            try {
                return onView(withText(containsString(text))).check(matches(isEnabled()));
            } catch (androidx.test.espresso.NoMatchingViewException | AssertionError pending) {
                Thread.sleep(200);
            }
        }
        throw new AssertionError("Missing " + text);
    }

    private void tap(String text) throws Exception {
        ViewInteraction view = waitFor(text);
        Thread.sleep(350);
        try {
            view.perform(scrollTo(), click());
        } catch (androidx.test.espresso.PerformException unsupportedScroll) {
            view.perform(click());
        }
    }

    private void send(String prompt) {
        onView(withId(R.id.etAgentInput)).perform(replaceText(prompt), closeSoftKeyboard());
        onView(withId(R.id.btnAgentSend)).perform(click());
    }

    @Test public void overnightWithLiveMapsAndIsolatedWrites() throws Exception {
        assumeTrue("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("overnightMaps")));
        registerLocalAccount();
        String actions = "app/agent/actions/";
        JsonObject create = new JsonObject();
        create.addProperty("plan_name","上野分日测试");
        create.addProperty("destination_name","东京");
        create.addProperty("target_plan_id",0);
        com.google.gson.JsonArray items = new com.google.gson.JsonArray();
        boolean multi="true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("multi"));
        String[] names=multi ? new String[]{"上野駅","東京国立博物館","国立科学博物館","上野動物園"}
                : new String[]{"上野駅","東京国立博物館","国立科学博物館"};
        for (String name : names) {
            JsonObject result = call("app/location/search?isDomestic=false&locationVersion=2&googlePlaceId=1&keyword="+name,null);
            JsonObject point = new JsonObject();
            point.addProperty("name",name);
            point.add("place_id",result.getAsJsonArray("candidates").get(0).getAsJsonObject().get("place_id"));
            point.addProperty("stay_minutes",30);
            items.add(point);
        }
        create.add("items",items);
        JsonObject card = call(actions+"prepare",create.toString());
        JsonObject confirm = new JsonObject();
        confirm.addProperty("target_plan_id",0);
        confirm.add("proposal_hash",card.get("proposal_hash"));
        int id = call(actions+card.get("proposal_id").getAsString()+"/confirm",confirm.toString()).get("plan_id").getAsInt();
        String path = "admin/travel-plans/"+id+"/overview";
        JsonObject original = call(path,null);
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查询我的待出行计划");
            waitFor("第3站 · 国立科学博物館");
            if (multi) {
                send("三天两晚");
                waitFor("分日住宿规划");
                onView(withText("核对时间")).perform(click());
            } else {
            send("分日规划，明天09:00出发，18:00前返回秋葉原駅");
            waitFor("选择返程点");
            androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.anything()).atPosition(0).perform(click());
            }
            waitFor("确认步行时间");
            onView(withText("查询")).perform(click());
            if (!multi) {
            waitFor("跨天步行安排");
            onView(withText("住宿分日")).perform(click());
            }
            tap("首日到「");
            onView(withHint("住宿点名称和城市")).perform(replaceText("三井ガーデンホテル上野"),closeSoftKeyboard());
            onView(withHint("首日最晚到店，如 21:00")).perform(replaceText("20:00"),closeSoftKeyboard());
            onView(withHint("次日出发，如 08:30")).perform(replaceText("09:30"),closeSoftKeyboard());
            tap("查找住宿点");
            waitFor("选择住宿点");
            androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.anything()).atPosition(0).perform(click());
            if (multi) {
                tap("第2天到「");
                onView(withHint("住宿点名称和城市")).perform(replaceText("ホテルサンルートステラ上野"),closeSoftKeyboard());
                onView(withHint("当晚最晚到店，如 21:00")).perform(replaceText("21:00"),closeSoftKeyboard());
                onView(withHint("次日出发，如 08:30")).perform(replaceText("09:00"),closeSoftKeyboard());
                tap("查找住宿点");
                waitFor("选择住宿点");
                androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.anything()).atPosition(0).perform(click());
            }
            for (int i=0;i<4;i++) {
                try { waitFor("住宿仅作路线衔接"); break; }
                catch (AssertionError timeout) { if (i==3) throw timeout; }
            }
            waitFor("预览并确认另存");
            if (multi) {
                send("把第二天改成10:30出发");
                waitFor("仅重算第2天");
                send("第二天19:00前到店");
                waitFor("19:00 前到住宿点").check(matches(withText(containsString("10:30 从住宿点出发"))))
                    .check(matches(withText(containsString("09:00 从住宿点出发"))))
                    .check(matches(withText(containsString("20:00 前到住宿点"))))
                    .check(matches(withText(containsString("18:00 前返回"))));
            }
            send("应用备选");
            waitFor("另存为待出行计划");
            assertEquals(original,call(path,null));
            onView(withText("确认另存")).perform(click());
            waitFor("返程安排已回读核对");
            assertEquals(original,call(path,null));
        }
    }

    @Test public void assistantFieldQueriesAreReadOnly() throws Exception {
        assumeTrue("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("fieldFixtures")));
        registerLocalAccount();
        String plans = "admin/travel-plans";
        int id = call(plans, "{\"plan_name\":\"现场测试\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        String path = plans + "/" + id;
        for (String title : new String[]{"车站", "展馆入口", "图书馆"}) {
            call(path + "/attractions/from-place", "{\"title\":\"" + title + "\"}");
        }
        JsonObject before = call(path + "/overview", null);
        assertTrue(before.getAsJsonArray("attractions").get(0).getAsJsonObject().get("map_ref").isJsonPrimitive());
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查询我的待出行计划");
            waitFor("第3站 · 图书馆");
            send("第一站到第二站走多久");
            waitFor("确认步行时间");
            onView(withText("查询")).perform(click());
            waitFor("合计步行 10 分钟");
            send("第二站天气");
            waitFor("确认预报时刻");
            onView(withText("查询")).perform(click());
            waitFor("降水概率 75%");
            send("第二站街景");
            waitFor("入口街景");
            onView(withText("取消")).perform(click());
            send("哪里需要爬坡");
            waitFor("估算爬升");
            send("雨天备选");
            tap("第3站 · 图书馆");
            tap("试排备选");
            waitFor("确认步行时间");
            onView(withText("查询")).perform(click());
            waitFor("室内备选，路段仍可能露天");
            send("第九站天气");
            waitFor("找不到该站");
            assertEquals(before, call(path + "/overview", null));
        }
    }

    @Test public void createFromAssistantRequiresFormConfirmation() throws Exception {
        registerLocalAccount();
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("新建待出行计划「东京新行程」");
            waitFor("东京新行程");
            assertEquals(0, call("admin/travel-plans", null).get("total").getAsInt());
            onView(withHint("例如：日本镰仓 / 东京秋叶原")).perform(replaceText("东京"), closeSoftKeyboard());
            tap("创建待出行计划");
            waitFor("已同步 1 个待出行路线");
            JsonObject page = call("admin/travel-plans", null);
            assertEquals(1, page.get("total").getAsInt());
            assertEquals("东京新行程", page.getAsJsonArray("items").get(0).getAsJsonObject().get("plan_name").getAsString());
            androidx.test.espresso.Espresso.pressBack();
        }
    }

    private void registerLocalAccount() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        assumeTrue(context.getPackageName().equals("com.example.livecamera.mapsqa"));
        assumeTrue(BuildConfig.SITES_BASE_URL.equals("http://127.0.0.1:17581"));
        JsonObject registration = call("auth/register", "{\"username\":\"qa_" + UUID.randomUUID()
                + "\",\"password\":\"" + UUID.randomUUID() + "\"}");
        TourAuthResult login = new Gson().fromJson(registration, TourAuthResult.class);
        new TourAuthSession(context).save(login);
        credential = login.getToken();
    }

    @Test public void followDisplayedOrderAndRejectStaleConfirmation() throws Exception {
        registerLocalAccount();
        String plans = "admin/travel-plans";
        int id = call(plans, "{\"plan_name\":\"台场\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        call(plans, "{\"plan_name\":\"另一份计划\",\"destination_name\":\"京都\"}");
        String path = plans + "/" + id;
        call(path + "/attractions/from-place", "{\"title\":\"水之广场\"}");
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查询我的待出行计划");
            waitFor("共 2 个待出行计划");
            call(plans, "{\"plan_name\":\"后来插入的计划\",\"destination_name\":\"东京\"}");
            send("查看第二个");
            waitFor("第1站 · 水之广场");
            send("把刚才第二个计划删掉");
            waitFor("将同时删除1 个站点");
            tap("取消");
            assertEquals(3, call(plans, null).get("total").getAsInt());
            send("移除第一站");
            waitFor("移除这个站点");
            call(path + "/attractions/from-place", "{\"title\":\"其他设备新增\"}");
            tap("确认移除站点");
            waitFor("计划内容有变化");
            assertEquals(2, call(path + "/overview", null).getAsJsonArray("attractions").size());
            send("删除第二个计划");
            waitFor("没有这个序号");
            assertEquals(3, call(plans, null).get("total").getAsInt());
        }
    }

    @Test public void editThenReplaceAndMoveInOneChat() throws Exception {
        registerLocalAccount();
        String plans = "admin/travel-plans";
        int id = call(plans, "{\"plan_name\":\"东京\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        int target = call(plans, "{\"plan_name\":\"收集路线\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        String path = plans + "/" + id;
        call(path + "/attractions/from-place", "{\"title\":\"旧机位\",\"latitude\":35.4,\"longitude\":139.2}");
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查看计划「东京」");
            waitFor("第1站 · 旧机位");
            send("改名为「秋日东京」，改成三天，2027年1月31日出发");
            tap("预览修改");
            waitFor("2027-02-02");
            assertEquals("东京", call(path + "/overview", null).getAsJsonObject("plan").get("plan_name").getAsString());
            onView(withText("确认修改")).perform(click());
            waitFor("共 3 天");
            JsonObject saved = call(path + "/overview", null).getAsJsonObject("plan");
            assertEquals("秋日东京", saved.get("plan_name").getAsString());
            assertEquals("2027-02-02", saved.get("end_date").getAsString());
            send("把第一站换成秋叶原");
            tap("预览替换");
            waitFor("确认替换站点");
            onView(withText("确认替换")).perform(click());
            waitFor("第1站 · 秋叶原");
            assertTrue(call(path + "/overview", null).getAsJsonArray("attractions").get(0).getAsJsonObject().get("latitude").isJsonNull());
            send("加一站「神田」");
            tap("确认添加");
            waitFor("第2站 · 神田");
            send("把第一站和第二站移到另一个计划");
            tap("1. 秋叶原");
            tap("2. 神田");
            tap("选择目标计划");
            tap("· #" + target);
            waitFor("确认移动 2 个站点");
            assertEquals(2, call(path + "/overview", null).getAsJsonArray("attractions").size());
            onView(withText("确认移动")).perform(click());
            waitFor("已移动 2 个站点");
            assertEquals(0, call(path + "/overview", null).getAsJsonArray("attractions").size());
            assertEquals(2, call(plans + "/" + target + "/overview", null).getAsJsonArray("attractions").size());
        }
    }

    @Test public void legacyServiceStillEditsAndNeverSplitsAnUnsupportedMove() throws Exception {
        assumeTrue("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("legacyOverview")));
        registerLocalAccount();
        String plans = "admin/travel-plans";
        int id = call(plans, "{\"plan_name\":\"兼容测试\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        String path = plans + "/" + id;
        call(path + "/attractions/from-place", "{\"title\":\"保留站点\"}");
        assertFalse(call(path + "/overview?for_change=1", null).has("change_version"));
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查看行程");
            waitFor("第1站 · 保留站点");
            send("改成三天，周五出发");
            tap("预览修改");
            waitFor("确认修改行程");
            onView(withText("确认修改")).perform(click());
            waitFor("共 3 天");
            send("把第一站移到另一个计划");
            waitFor("当前服务尚未支持安全替换");
            JsonObject saved = call(path + "/overview", null);
            assertEquals(3, saved.getAsJsonObject("plan").get("travel_days").getAsInt());
            assertEquals("保留站点", saved.getAsJsonArray("attractions").get(0).getAsJsonObject().get("attraction_name").getAsString());
        }
    }

    @Test public void confirmOnlyOwnPendingPlan() throws Exception {
        registerLocalAccount();
        String plans = "admin/travel-plans";
        int id = call(plans, "{\"plan_name\":\"台场试点\",\"destination_name\":\"东京\"}").get("id").getAsInt();
        String detail = plans + "/" + id + "/overview";
        try (ActivityScenario<TravelPlanActivity> screen = ActivityScenario.launch(TravelPlanActivity.class)) {
            tap("增删站点");
            tap("新增站点");
            onView(isAssignableFrom(EditText.class)).perform(replaceText("水之广场"), closeSoftKeyboard());
            tap("确认添加");
            waitFor("水之广场");
            assertEquals(1, call(detail, null).getAsJsonArray("attractions").size());
            tap("增删站点");
            tap("移除站点");
            tap("1. 水之广场");
            tap("确认移除站点");
            waitFor("该路线暂未添加景点");
            assertEquals(0, call(detail, null).getAsJsonArray("attractions").size());
        }
        try (ActivityScenario<AgentAssistantActivity> screen = ActivityScenario.launch(AgentAssistantActivity.class)) {
            send("查一下我的待出行计划");
            waitFor("0 个站点");
            send("删除待出行计划「台场试点」");
            tap("· #" + id);
            tap("取消");
            assertEquals(1, call(plans, null).get("total").getAsInt());
            send("删除待出行计划「台场试点」");
            tap("· #" + id);
            tap("确认删除计划");
            waitFor("已删除计划");
            assertEquals(0, call(plans, null).get("total").getAsInt());
        }
    }
}
