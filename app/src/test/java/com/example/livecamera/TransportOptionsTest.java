package com.example.livecamera;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.example.livecamera.TransportOptions.*;
import static com.example.livecamera.TravelFieldQuery.*;

public class TransportOptionsTest {
    private static final String TOKYO="Asia/Tokyo", CN="Asia/Shanghai", NY="America/New_York";
    private final long now=instant("2027-01-01 22:30",CN);
    private static TourTravelAttractionResult stop(int n) {
        JsonObject row=new JsonObject();
        row.addProperty("attraction_name","私人站名"+n);
        row.addProperty("map_ref","{\"stay_minutes\":15,\"place_id\":\"confirmed_id_"+n+"\",\"note\":\"private\"}");
        return new Gson().fromJson(row,TourTravelAttractionResult.class);
    }
    @Test public void transportAndWritesAreSeparate() {
        assertEquals(TRANSPORT,match("比较计划里的公交和步行，尽量少换乘",false));
        assertEquals(TRANSPORT,match("第一站到第三站坐地铁",false));
        assertEquals(TRANSPORT,match("比较跨时区混合路线",true));
        assertNull(match("查询我的计划「地铁」",true));
        for(String s:Arrays.asList("不要坐公交","删除地铁站","添加公交车站","修改地铁行程","从当前位置查公交","别查公交"))
            assertFalse(requested(s));
        assertEquals(WALK,match("第一站步行到第二站走多久",true));
        assertEquals(Arrays.asList(2,0),indices("第三站到第一站怎么坐地铁",3));
    }
    @Test public void onlyConfirmedMapReferences() {
        JsonObject p=path(Arrays.asList(stop(1),stop(2),stop(3)));
        assertEquals("transport_zones",str(p,"tool"));
        assertFalse(p.toString().contains("私人"));
        assertFalse(p.toString().contains("private"));
        assertEquals("confirmed_spot",str(p,"start_kind"));
        assertEquals(2,p.getAsJsonArray("stops").size());
        assertThrows(IllegalArgumentException.class,()->path(Collections.nCopies(6,stop(1))));
        assertThrows(IllegalArgumentException.class,()->path(Arrays.asList(stop(1),new TourTravelAttractionResult())));
    }
    @Test public void crossMidnightAndZoneConversion() {
        JsonObject p=path(Arrays.asList(stop(1),stop(2)));
        JsonObject q=request(p,"2027-01-01 23:50","2027-01-02 01:15",CN,TOKYO,now);
        assertEquals("2027-01-01T15:50:00Z",str(q,"depart_at"));
        assertEquals("2027-01-01T16:15:00Z",str(q,"arrive_by"));
        assertEquals("transport",str(q,"tool"));
        assertFalse(p.has("depart_at"));
        assertThrows(IllegalArgumentException.class,()->request(p,"2027-01-01 23:50","2027-01-02 00:10",CN,TOKYO,now));
    }
    @Test public void dstAndUnknownZonesFailClosed() {
        assertThrows(IllegalArgumentException.class,()->instant("2027-03-14 02:30",NY));
        assertThrows(IllegalArgumentException.class,()->instant("2027-11-07 01:30",NY));
        assertThrows(IllegalArgumentException.class,()->instant("2027-02-29 01:30",CN));
        assertThrows(IllegalArgumentException.class,()->instant("2027-01-02 03:00","Asia/Unknown"));
        assertEquals("2027-03-14 07:30",local(instant("2027-03-14 03:30",NY),"UTC"));
    }
    @Test public void noPhoneZoneOrUnconfirmedDeadline() {
        assertEquals("2027-01-02 08:30",suggested("明天08:30出发，次日18:00前返程",TOKYO,now,false));
        assertEquals("2027-01-03 18:00",suggested("明天08:30出发，次日18:00前返程",TOKYO,now,true));
        assertEquals("",suggested("晚上8:30出发",CN,now,false));
        assertEquals("",suggested("明天到",CN,now,false));
        assertEquals("",suggested("现在出发","",now,false));
        assertFalse(request(new JsonObject(),"2027-01-02 00:01","",TOKYO,TOKYO,now).has("arrive_by"));
        assertThrows(IllegalArgumentException.class,()->request(new JsonObject(),"2027-07-02 00:01","",TOKYO,TOKYO,now));
    }
    @Test public void realFieldsAndPartialCoverageAreVisible() {
        JsonObject data=JsonParser.parseString("{missingTransit:[2],missingWalk:[],options:[{objectives:['fastest','least_walk','fewest_transfers'],"
                +"elapsed:900,at:"+(now+900000)+",margin:-120,walking:120,meters:158,wait:60,transfers:0,boardings:1,risks:1,"
                +"legs:[{meters:100,stay:10,openingWait:0,zone:'Asia/Tokyo',hours:'待核实',arrival:"+now+",fare:'JPY 150',"
                +"rides:[{line:'银座线',from:'甲',to:'乙',board:"+now+",alight:"+(now+120000)+",operators:['铁路公司']}]},"
                +"{meters:58,rides:[]}]}]}").getAsJsonObject();
        String text=TransportOptions.describe(data,Arrays.asList("站一","站二","站三"),CN,TOKYO,"22:30","23:43");
        for(String word:Arrays.asList("23:45","超时2分钟","仅作备选","银座线","JPY 150","铁路公司","158 米","少换乘","未核实末班车"))
            assertTrue(word,text.contains(word));
    }
    @Test public void outageHasNoFakeArrival() {
        JsonObject data=JsonParser.parseString("{failed_leg:2,options:[]}").getAsJsonObject();
        assertTrue(TransportOptions.describe(data,Collections.emptyList(),CN,CN,"","").contains("第2段"));
    }
    @Test public void dayUsesEditedHotelPairAndPreservesOriginalDraft() {
        TripRevisionTest example=new TripRevisionTest();
        DayEdit.Draft draft=example.draft;
        JsonObject old=draft.requests.get(1);
        old.addProperty("depart_at","2027-01-01T15:50:00Z");
        old.addProperty("return_by","2027-01-01T16:15:00Z");
        JsonObject snapshot=old.deepCopy();
        List<String> names=new ArrayList<>();
        JsonObject p=dayPath(draft,requestedDay("第二天比较公交和步行"),names);
        assertEquals(Arrays.asList("甲","站3","站4","站5","乙"),names);
        assertEquals(old.get("start"),p.get("start"));
        assertEquals(old.get("return_to"),p.getAsJsonArray("stops").get(3));
        assertEquals(snapshot,old);
        assertEquals("2027-01-01 23:50",draftTime(old,"depart_at",CN));
        assertEquals("2027-01-02 01:15",draftTime(old,"return_by",TOKYO));
        assertThrows(IllegalArgumentException.class,()->requestedDay("第一天和第二天查公交"));
        assertThrows(IllegalArgumentException.class,()->dayPath(draft,3,new ArrayList<>()));
    }

    @Test public void routeClientUsesAuthenticatedFieldEndpoint() throws Exception {
        try (okhttp3.mockwebserver.MockWebServer server=new okhttp3.mockwebserver.MockWebServer()) {
            server.start();
            server.enqueue(new okhttp3.mockwebserver.MockResponse().setBody(
                    "{\"code\":200,\"success\":true,\"data\":{\"options\":[],\"failed_leg\":1}}"));
            TourInfoApiClient client=new TourInfoApiClient(server.url("/").toString());
            JsonObject body=request(path(Arrays.asList(stop(1),stop(2))),"2027-01-01 23:50","",CN,TOKYO,now);
            JsonObject result=TripComparisonTool.await(cb->client.queryTripField(body,"fixture",cb));
            assertNotNull(result);
            assertEquals("1",str(result,"failed_leg"));
            okhttp3.mockwebserver.RecordedRequest req=server.takeRequest();
            assertEquals("/api/app/agent/routes/field",req.getPath());
            assertEquals("Bearer fixture",req.getHeader("Authorization"));
            assertEquals(body,JsonParser.parseString(req.getBody().readUtf8()));
        }
    }
    @Test public void spokenDeadlineAndDateBoundaries() {
        String q="明天上午九点半从第一站出发，晚上八点前必须回新宿，尽量少换乘";
        assertTrue(requiresDeadline(q));
        assertEquals("2027-01-02 09:30",suggested(q,TOKYO,now,false));
        assertEquals("2027-01-02 20:00",suggested(q,TOKYO,now,true));
        assertTrue(requiresDeadline("查地铁，最晚八点到"));
        assertEquals("",suggested("最晚八点到",CN,now,true));
        assertFalse(requiresDeadline("地铁和步行哪个更快"));
        assertEquals("2027-01-02 00:30",suggested("次日凌晨十二点半前回酒店",TOKYO,now,true));
    }
    @Test public void offerOneReadOnlyAlternativeOnlyWhenAllLate() {
        JsonObject req=JsonParser.parseString("{arrive_by:'limit',stops:[{stay_minutes:5},{stay_minutes:40},{stay_minutes:90}]}").getAsJsonObject();
        JsonObject before=JsonParser.parseString("{options:[{at:900000,margin:-180},{at:960000,margin:-240}]}").getAsJsonObject();
        JsonObject after=JsonParser.parseString("{options:[{at:540000,margin:180}]}").getAsJsonObject();
        assertEquals(1,skipCandidate(req,before));
        assertEquals(-1,skipCandidate(req,after));
        assertTrue(savings(before,after).contains("提前6分钟"));
        assertTrue(savings(after,before).contains("推迟6分钟"));
        assertEquals(3,req.getAsJsonArray("stops").size());
    }
}
