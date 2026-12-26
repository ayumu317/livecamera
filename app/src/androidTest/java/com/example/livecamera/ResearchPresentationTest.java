package com.example.livecamera;

import android.widget.LinearLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ResearchPresentationTest {
    static class Deferred extends TourAgentApiClient {
        ApiCallback<JsonObject> pending;
        Deferred(){super(null,"http://127.0.0.1:17581");}
        @Override void research(String place,String focus,String token,ApiCallback<JsonObject> callback){
            assertEquals("星月美術館",place);
            pending=callback;
        }
    }
    private Field field(String key) throws Exception {
        Field f=MainActivity.class.getDeclaredField(key);
        f.setAccessible(true);
        return f;
    }

    @Test public void lateCandidateReachesAssistantButCannotReplaceNextPhotoOrChoice() {
        try (ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a->{
                try {
                    field("tourInfoApiClient").set(a,null);
                    Deferred deferred=new Deferred();
                    field("researchClient").set(a,deferred);
                    Method begin=MainActivity.class.getDeclaredMethod("beginNewSearchGeneration");
                    begin.setAccessible(true);
                    Class<?> mode=Class.forName("com.example.livecamera.MainActivity$IdentifyMode");
                    Object auto=java.util.Arrays.stream(mode.getEnumConstants()).filter(v->"AUTO".equals(((Enum<?>)v).name())).findFirst().get();
                    Method handle=MainActivity.class.getDeclaredMethod("handleDoubaoSuccess",String.class,int.class,mode,String.class);
                    handle.setAccessible(true);
                    String photo="{\"location_name\":\"星月美術館\",\"is_domestic\":false,\"anime_names\":[],\"research_place\":\"星月美術館\"}";
                    JsonObject response=JsonParser.parseString("{\"location_name\":\"星月美術館\",\"anime_candidates\":[{\"name_cn\":\"春之星\",\"bangumi_subject_id\":5000,\"landmark_relation\":\"web_search\",\"research_status\":\"cross_checked\",\"landmark_source_url\":\"https://screenpilgrimage.com/ja/title/hoshi/\"}]}").getAsJsonObject();
                    LinearLayout list=a.findViewById(R.id.layoutAnimeCandidateList);
                    handle.invoke(a,photo,begin.invoke(a),auto,null);
                    assertEquals(0,list.getChildCount());
                    deferred.pending.onSuccess(response);
                    assertEquals(2,list.getChildCount());
                    Method forAssistant=MainActivity.class.getDeclaredMethod("buildAgentWorkCandidates",String.class,int.class);
                    forAssistant.setAccessible(true);
                    java.util.List<?> items=(java.util.List<?>)forAssistant.invoke(a,"星月美術館",0);
                    assertEquals(1,items.size());
                    PilgrimAssistantStore.WorkCandidate hit=(PilgrimAssistantStore.WorkCandidate)items.get(0);
                    assertFalse(hit.hasVerifiedSpotEvidence);
                    assertTrue(hit.sourceUrl.contains("screenpilgrimage"));
                    assertTrue(hit.evidenceNote.contains("多来源"));
                    Method capture=MainActivity.class.getDeclaredMethod("captureCurrentBatchDisplay");
                    capture.setAccessible(true);
                    field("lastVisionImageFingerprint").set(a,"batch-photo-A");
                    ((java.util.Map)field("batchDisplayCache").get(a)).put("A",capture.invoke(a));
                    field("lastVisionImageFingerprint").set(a,"batch-photo-B");
                    list.removeAllViews();
                    Method restore=MainActivity.class.getDeclaredMethod("restoreBatchCachedDisplay",BatchIdentifyQueueHelper.QueueItem.class);
                    restore.setAccessible(true);
                    restore.invoke(a,new BatchIdentifyQueueHelper.QueueItem("A",null,"key-A"));
                    assertEquals(2,list.getChildCount());
                    assertEquals("batch-photo-A",field("lastVisionImageFingerprint").get(a));
                    handle.invoke(a,photo,begin.invoke(a),auto,null);
                    TourAgentApiClient.ApiCallback<JsonObject> old=deferred.pending;
                    handle.invoke(a,photo,begin.invoke(a),auto,null);
                    old.onSuccess(response);
                    assertEquals(0,list.getChildCount());
                    field("confirmedAnimeName").set(a,"已确认作品");
                    deferred.pending.onSuccess(response);
                    assertEquals(0,list.getChildCount());
                } catch(Exception e){throw new AssertionError(e);}
            });
        }
    }
}
