package com.example.livecamera;

import android.content.Context;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.ViewInteraction;
import com.google.gson.Gson;
import java.util.UUID;
import okhttp3.*;
import org.junit.Test;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class WorkLayerDeviceTest {
    private ViewInteraction waitFor(String text) throws Exception {
        for(int i=0;i<65;i++){
            try {return onView(withText(containsString(text))).check(matches(isEnabled()));}
            catch(androidx.test.espresso.NoMatchingViewException | AssertionError e){Thread.sleep(250);}
        }
        throw new AssertionError("Missing UI: "+text);
    }
    private void tap(String text) throws Exception {
        ViewInteraction v=waitFor(text);
        Thread.sleep(380); // Let OEM dialog transitions finish before injecting a tap.
        try {v.perform(scrollTo(),click());}
        catch(androidx.test.espresso.PerformException e){v.perform(click());}
    }
    private void search(String query,String expected,boolean origin) throws Exception {
        tap(origin?"选择出发地":"添加巡礼站点");
        onView(isAssignableFrom(EditText.class)).perform(replaceText(query),closeSoftKeyboard());
        tap("搜索");tap(expected);
        if(!origin)tap("加入规划");
    }

    @Test public void workPinsDetourAndUndo() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();
        assumeTrue(context.getPackageName().equals("com.example.livecamera.mapsqa"));
        assumeTrue(BuildConfig.SITES_BASE_URL.equals("http://127.0.0.1:17581"));
        TourAuthSession session=new TourAuthSession(context);
        String payload="{\"username\":\"qa_"+UUID.randomUUID()+"\",\"password\":\""+UUID.randomUUID()+"\"}";
        Request request=new Request.Builder().header("X-Client-Platform","android").url(BuildConfig.SITES_BASE_URL+"/api/auth/register")
                .post(RequestBody.create(payload,MediaType.get("application/json"))).build();
        try(Response response=new OkHttpClient().newCall(request).execute()){
            assertEquals(201,response.code());
            TourAuthResult account=new Gson().fromJson(SitesApiSupport.unwrapData(response.body().string()),TourAuthResult.class);
            assertEquals(2592000L,account.getExpiresIn());
            session.save(account);
        }
        assertTrue(session.isLoggedIn());
        try(ActivityScenario<TravelPlanActivity> scene=ActivityScenario.launch(TravelPlanActivity.class)){
            onView(withId(R.id.btnMapsTrip)).perform(click());
            search("東京ビッグサイト","东京国际会展中心",true);
            search("お台場海浜公園駅","台场海滨公园",false);
            tap("查看开放时间与步行路线");
            waitFor("当前顺序");
            tap("查看行程地图");
            waitFor("地图数据");
            tap("沿途作品");
            tap("东京 · 神田明神");
            tap("东京彩虹大桥");
            tap("东京地震8.0");
            tap("确认地点并试算");
            waitFor("总用时变化");
            tap("插入草稿");
            waitFor("撤销插入");
            tap("撤销插入");
            waitFor("1  台场海滨公园");
        }
    }
}
