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
