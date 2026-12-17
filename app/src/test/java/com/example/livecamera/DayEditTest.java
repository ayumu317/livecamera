package com.example.livecamera;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DayEditTest {
    final JsonObject base=TripSchedule.timing("2026-12-31 09:00","2027-01-02 18:00","Asia/Shanghai","站");
    final List<JsonObject> req=Arrays.asList(new JsonObject(),new JsonObject(),new JsonObject());
    public DayEditTest() {
        JsonArray n=new JsonArray();
        n.add(TripSchedule.night(TripSchedule.timing("2026-12-31 09:00","2027-01-01 23:59","Asia/Shanghai","站"),"甲",2,4,"20:00","09:30"));
        n.add(TripSchedule.night(TripSchedule.timing("2027-01-01 09:30","2027-01-02 18:00","Asia/Shanghai","站"),"乙",3,4,"21:00","09:00"));
        base.add("nights",n);
    }
    @Test public void twoEditsPreserveAllOtherFields() throws Exception {
        DayEdit a=new DayEdit("把第二天改成10:30出发",base,req);
        req.set(a.index,a.request);
        DayEdit b=new DayEdit("第二天19:00前到店",a.schedule,req);
        assertEquals(1,b.index);
        assertEquals("2027-01-01T02:30:00Z",b.request.get("depart_at").getAsString());
        assertEquals("2027-01-01T11:00:00Z",b.request.get("return_by").getAsString());
        assertEquals(base.toString().replace("09:30","10:30").replace("21:00","19:00"),b.schedule.toString());
        assertFalse(a.request.has("return_by"));
    }
    @Test public void boundaryDays() throws Exception {
        assertEquals("2026-12-31 08:00",new DayEdit("第1天8:00出发",base,req).schedule.get("from").getAsString());
        assertEquals("2027-01-02 17:00",new DayEdit("第三天返程时间改到17:00",base,req).schedule.get("by").getAsString());
    }
    @Test public void rejectAmbiguityAndConflicts() {
        for(String s:new String[]{"第二天改成10:30","第二天22:00出发","第三天19:00到店","第二天18:00返回","第4天10:00出发","第一天25:00出发","不要第二天10:00出发"})
            assertThrows(IllegalArgumentException.class,()->new DayEdit(s,base,req));
    }
    @Test public void spokenAndUnrelatedOvernightPrompts() throws Exception {
        assertEquals("10:30",new DayEdit("第二天上午十点半出发",base,req).clock);
        assertEquals("19:15",new DayEdit("第二天晚上七点一刻前到店",base,req).clock);
        assertThrows(IllegalArgumentException.class,()->new DayEdit("第二天七点出发",base,req));
        assertFalse(DayEdit.requested("明天早上出发，第二天18:00返回车站"));
    }
    @Test public void accountSwitchLosesDraft() {
        TravelPlanConversation c=new TravelPlanConversation();
        c.bind("x","a");
        c.route.draft=new DayEdit.Draft(base,-1);
        c.bind("y","a");
        assertNull(c.route.draft);
    }
}
