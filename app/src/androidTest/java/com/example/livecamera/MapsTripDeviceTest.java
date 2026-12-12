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

public class MapsTripDeviceTest {
    private ViewInteraction waitFor(String text) throws Exception {
        for(int i=0;i<30;i++){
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

    private void pinch(WalkingMap map){
        android.app.Instrumentation device=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
        int[] xy=new int[2];
        device.runOnMainSync(()->map.getLocationOnScreen(xy));
        long start=android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent.PointerProperties[] fingers=new android.view.MotionEvent.PointerProperties[2];
        android.view.MotionEvent.PointerCoords[] points=new android.view.MotionEvent.PointerCoords[2];
        for(int i=0;i<2;i++){
            fingers[i]=new android.view.MotionEvent.PointerProperties();fingers[i].id=i;fingers[i].toolType=1;
            points[i]=new android.view.MotionEvent.PointerCoords();points[i].pressure=1;points[i].size=1;
            points[i].y=xy[1]+map.getHeight()*.5f;
        }
        for(int i=0;i<14;i++){
            float distance=map.getWidth()*(.11f+.019f*i);
            points[0].x=xy[0]+map.getWidth()*.5f-distance;
            points[1].x=xy[0]+map.getWidth()*.5f+distance;
            int action=i==0?0:i==1?261:i==12?262:i==13?1:2;
            android.view.MotionEvent e=android.view.MotionEvent.obtain(start,android.os.SystemClock.uptimeMillis(),
                action,i==0||i==13?1:2,fingers,points,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            device.sendPointerSync(e);e.recycle();android.os.SystemClock.sleep(25);
        }
        device.waitForIdleSync();
    }
    @Test public void confirmedPlacesRouteAndReceipt() throws Exception {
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
            tap("用当前位置出发");
            tap("取消");
            tap("选择出发地");
            onView(isAssignableFrom(EditText.class)).perform(replaceText("東京都江東区有明3丁目11-1"),closeSoftKeyboard());
            tap("按地址核对");
            waitFor("11-1 Ariake");
            tap("取消");
            search("秋葉原駅","Akihabara Station",true);
            search("神田明神","神田神社",false);
            search("神田明神 随神門","Zuishin Gate",false);
            search("明神男坂","Otoko-zaka",false);
            tap("Zuishin Gate");tap("更改地点类型");tap("入口");
            tap("比较推荐顺序");
            waitFor("当前顺序").check(matches(withText(containsString("Asia/Tokyo"))))
                    .check(matches(withText(containsString("合计步行"))));
            tap("查看行程地图");
            waitFor("全程步行图");
            onView(withContentDescription("Google Maps 步行路线图")).check(matches(isEnabled()));
            waitFor("地图数据");
            WalkingMap[] live=new WalkingMap[1];
            onView(withContentDescription("Google Maps 步行路线图")).perform(scrollTo()).check((v,e)->live[0]=(WalkingMap)v);
            double initial=live[0].zoomLevel(),center=live[0].centerX();
            pinch(live[0]);
            assertTrue(live[0].zoomLevel()>initial);
            Thread.sleep(1400);
            onView(withContentDescription("放大地图")).perform(scrollTo(),click());
            Thread.sleep(1700);
            onView(withContentDescription("Google Maps 步行路线图")).perform(scrollTo(),swipeLeft());
            Thread.sleep(1700);
            assertTrue(Math.abs(live[0].centerX()-center)>1e-8);
            onView(withContentDescription("复位地图")).perform(scrollTo(),click());
            waitFor("地图数据");
            assertEquals(initial,live[0].zoomLevel(),1e-5);
            Thread.sleep(1700);
            tap("现场工具");tap("入口街景");tap("Zuishin Gate");
            waitFor("打开街景");tap("打开街景");waitFor("返回路线");tap("返回路线");
            tap("现场工具");tap("步行圈");tap("15 分钟");waitFor("逐站往返");tap("完成");
            tap("现场工具");tap("分段爬升");tap("→ 1 ");waitFor("步行起伏");tap("完成");
            tap("现场工具");tap("到达时天气");tap("神田神社");waitFor("降水概率");
            tap("试排室内路线");tap("神田神社");tap("试算");waitFor("室内备选");tap("取消");
            tap("切换全程或分段地图");
            tap("→ 1 ");
            waitFor("地图数据");
            onView(withContentDescription("Google Maps 步行路线图")).check(matches(isEnabled()));
            tap("采纳建议并重新核对");
            waitFor("当前顺序").check(matches(withText(containsString("合计步行"))));
            tap("撤销推荐顺序");
            waitFor("1  神田神社");
            tap("保存站点");tap("新建行程并保存站点");
            onView(isAssignableFrom(EditText.class)).perform(replaceText("神田三站"),closeSoftKeyboard());
            tap("预览");tap("确认写入行程");
            Thread.sleep(1800);
            onView(withId(R.id.btnMapsTrip)).perform(click());

            waitFor("Otoko-zaka");
            tap("选择出发地");
            onView(isAssignableFrom(EditText.class)).perform(replaceText("東京ビッグサイト"),closeSoftKeyboard());
            tap("搜索");tap("东京国际会展中心");
            tap("查看开放时间与步行路线");
            waitFor("赶不上返程");
            if ("emulator".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("gpsFixture"))) {
                tap("编辑路线");tap("用当前位置出发");
                tap("允许本次使用");
                waitFor("从 当前位置");
                tap("查看开放时间与步行路线");
                waitFor("当前顺序").check(matches(withText(containsString("合计步行"))));
            }
        }
        // Inject only the vision payload. Candidate lookup and the subsequent requests use the local Worker.
        try(ActivityScenario<MainActivity> home=ActivityScenario.launch(MainActivity.class)){
            home.onActivity(activity->{
                try {
                    java.lang.reflect.Method gen=MainActivity.class.getDeclaredMethod("beginNewSearchGeneration");
                    gen.setAccessible(true);
                    Class<?> mode=Class.forName("com.example.livecamera.MainActivity$IdentifyMode");
                    java.lang.reflect.Method handle=MainActivity.class.getDeclaredMethod(
                            "handleDoubaoSuccess",String.class,int.class,mode,String.class);
                    handle.setAccessible(true);
                    Object auto=java.util.Arrays.stream(mode.getEnumConstants())
                            .filter(m->"AUTO".equals(((Enum<?>)m).name())).findFirst().get();
                    handle.invoke(activity,"{\"is_domestic\":false,\"location_name\":\"東京ビッグサイト\",\"anime_names\":[\"虹咲学园学园偶像同好会\"]}",
                            gen.invoke(activity),auto,null);
                    assertTrue(activity.findViewById(R.id.tvLocationName).performClick());
                } catch(Exception e){throw new AssertionError(e);}
            });
            tap("东京国际会展中心");tap("确认并规划行程");tap("加入规划");
            waitFor("1  东京国际会展中心");
            tap("保存站点");tap("追加到已有行程");tap("神田三站");
            waitFor("确认写入行程");
            tap("取消");
        } finally { session.clear(); }
    }
}
