package com.example.livecamera;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocationCandidatePresentationTest {
    private static Object field(Object target,String name)throws Exception {
        Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);
    }
    private void open(ActivityScenario<MainActivity> scenario){
        scenario.onActivity(activity->{try{
            Method parse=MainActivity.class.getDeclaredMethod("parseAssistantReply",String.class);parse.setAccessible(true);
            Object parsed=parse.invoke(activity,"{\"is_domestic\":true,\"location_name\":\"广州塔\",\"anime_names\":[],\"description\":\"离线测试\"}");
            Field last=MainActivity.class.getDeclaredField("lastParsedResult");last.setAccessible(true);last.set(activity,parsed);
            LocationSearchClient.LocationResult result=LocationSearchClient.parseGatewayResult(
                "{\"success\":true,\"data\":{\"name\":\"广州塔\",\"attribution\":\"© OpenStreetMap contributors · Photon / komoot\",\"candidates\":[{\"name\":\"广州塔候选\",\"address\":\"测试地址\",\"latitude\":23.1,\"longitude\":113.3,\"coordinate_type\":\"WGS84\"}]}}"
            ).locationResult;
            Method apply=MainActivity.class.getDeclaredMethod("applyGatewayLocationResult",parsed.getClass(),LocationSearchClient.LocationResult.class);apply.setAccessible(true);apply.invoke(activity,parsed,result);
            Object target=field(activity,"currentNavigationTarget");assertNull(field(target,"latitude"));
        }catch(Exception e){throw new RuntimeException(e);}});
    }
    @Test public void coordinatesBecomeNavigableOnlyAfterChoosingCandidate(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            open(scenario);
            onView(withText(containsString("广州塔候选"))).perform(click());
            scenario.onActivity(a->{try{Object target=field(a,"currentNavigationTarget");assertEquals(23.1,(Double)field(target,"latitude"),.000001);}catch(Exception e){throw new RuntimeException(e);}});
        }
    }
    @Test public void cancelKeepsOriginalNameAndNoCoordinates(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            open(scenario);
            onView(withText("暂不选择")).perform(click());
            scenario.onActivity(a->{try{Object target=field(a,"currentNavigationTarget");assertEquals("广州塔",field(target,"displayName"));assertNull(field(target,"latitude"));}catch(Exception e){throw new RuntimeException(e);}});
        }
    }
}
