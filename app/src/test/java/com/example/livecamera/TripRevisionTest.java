package com.example.livecamera;

import com.google.gson.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.example.livecamera.TravelFieldQuery.str;

public class TripRevisionTest {
    final DayEdit.Draft draft = new DayEdit.Draft(new DayEditTest().base,-1);
    final TourTravelPlanOverviewResult original;

    private static JsonObject location(int n) {
        JsonObject ref=new JsonObject();
        ref.addProperty("place_id","location_test_"+n);
        return ref;
    }

    public TripRevisionTest() {
        JsonObject root=new JsonObject(), plan=new JsonObject();
        plan.addProperty("plan_name","东京");
        plan.addProperty("id",1);
        root.add("plan",plan);
        JsonArray rows=new JsonArray();
        for(int i=1;i<=7;i++) {
            JsonObject row=new JsonObject(), ref=location(i);
            ref.addProperty("stay_minutes",i*5);
            ref.addProperty("role","场馆或景点");
            row.addProperty("map_ref",ref.toString());
            row.addProperty("attraction_name","站"+i);
            rows.add(row);
        }
        root.add("attractions",rows);
        original=new Gson().fromJson(root,TourTravelPlanOverviewResult.class);
        draft.path.addAll(original.getAttractions());
        TripSchedule.nights(draft.schedule).get(1).addProperty("after",5);
        draft.requests.add(TripSchedule.segment(draft.path,1,2,null,location(21),"a","b"));
        draft.requests.add(TripSchedule.segment(draft.path,2,5,location(21),location(22),"c","d"));
        draft.requests.add(TripSchedule.segment(draft.path,5,7,location(22),location(23),"e","f"));
        draft.verified.addAll(Arrays.asList(true,true,true));
    }

    @Test public void relativeClocksAndPreservation() {
        TripRevision first=new TripRevision(draft,"把第二天改成10:30出发");
        TripRevision second=new TripRevision(first.next,"刚才那个方案还是太赶了，再晚一个小时出发");
        assertEquals(Collections.singletonList(1),second.affected);
        assertEquals("2027-01-01T03:30:00Z",str(second.next.requests.get(1),"depart_at"));
        assertEquals("2027-01-01T02:30:00Z",str(first.next.requests.get(1),"depart_at"));
        TripRevision third=new TripRevision(second.next,"再提前半小时");
        assertTrue(TripSchedule.summary(third.next.schedule).contains("11:00 从住宿点"));
        assertEquals(draft.requests.get(0),third.next.requests.get(0));
        assertEquals(draft.requests.get(2),third.next.requests.get(2));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(draft,"再晚一小时"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(third.next,"再晚十三小时"));
    }

    @Test public void rememberDeadlineInsteadOfDeparture() {
        TripRevision first=new TripRevision(draft,"第三天17:00返程");
        TripRevision second=new TripRevision(first.next,"再提前一刻钟");
        assertEquals("2027-01-02 16:45",str(second.next.schedule,"by"));
        assertEquals("2027-01-02 18:00",str(draft.schedule,"by"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(draft,"第二天晚十二小时出发"));
    }

    @Test public void moveAcrossDaysPreservesUnrelatedDataAndSavePath() {
        TripRevision rev=new TripRevision(draft,"第二天的第三站挪到第三天上午");
        assertEquals(Arrays.asList(1,2),rev.affected);
        assertEquals(Arrays.asList(true,false,false),rev.next.verified);
        assertEquals(4,TripSchedule.nights(rev.next.schedule).get(1).get("after").getAsInt());
        assertEquals(2,rev.next.requests.get(1).getAsJsonArray("stops").size());
        assertEquals("站5",rev.segment(2).get(1).getAttractionName());
        assertEquals(draft.requests.get(0),rev.next.requests.get(0));
        assertEquals("站5",draft.path.get(4).getAttractionName());
        TripRevision move=new TripRevision(rev.next,"第三天第二站移到第二天第一站");
        TravelRouteCopy copy=new TravelRouteCopy(original,-1,move.next.schedule,move.next.path);
        assertEquals("站6",str(copy.items.get(2).getAsJsonObject(),"name"));
        assertEquals("站3",copy.source.getAttractions().get(2).getAttractionName());
        assertSame(original,copy.source);
        assertEquals(move.next.schedule,copy.prepare().get("schedule"));
    }

    @Test public void removeThenAddAndReplace() {
        TripRevision gone=new TripRevision(draft,"删除第二天的第二站");
        assertEquals(6,gone.next.path.size());
        assertEquals("站5",gone.next.path.get(3).getAttractionName());
        assertEquals(Collections.singletonList(1),gone.affected);
        TripRevision add=new TripRevision(gone.next,"第二天加一站东京塔");
        assertEquals("东京塔",add.query);
        add.choose(location(88),"东京塔");
        assertEquals(15,TravelFieldQuery.point(add.next.path.get(4)).get("stay_minutes").getAsInt());
        TripRevision replace=new TripRevision(add.next,"第二天第一站换成博物馆，其他日期不变");
        replace.choose(location(89),"博物馆");
        assertEquals("博物馆",replace.next.path.get(2).getAttractionName());
        assertEquals("站3",add.next.path.get(2).getAttractionName());
        assertEquals(draft.requests.get(2),replace.next.requests.get(2));
    }

    @Test public void rainNeedsManualChoice() {
        TripRevision rain=new TripRevision(draft,"第二天下雨了，把室外机位换成室内的，其他两天别动。");
        assertTrue(rain.rain);
        assertArrayEquals(new String[]{"站3","站4","站5"},rain.rainChoices());
        assertThrows(IllegalArgumentException.class,()->rain.choose(location(8),"馆"));
        rain.rainChoice(1);
        rain.choose(location(8),"馆");
        assertEquals("馆",rain.next.path.get(3).getAttractionName());
        assertEquals(20,TravelFieldQuery.point(rain.next.path.get(3)).get("stay_minutes").getAsInt());
        assertEquals(Collections.singletonList(1),rain.affected);
    }

    @Test public void hotelRequiresBothLegs() {
        TripRevision edit=new TripRevision(draft,"第一晚换一家酒店");
        assertEquals("",edit.query);
        edit.choose(location(31),"新住宿");
        assertEquals(Arrays.asList(0,1),edit.affected);
        assertEquals(location(31),edit.next.requests.get(0).get("return_to"));
        assertEquals(location(31),edit.next.requests.get(1).get("start"));
        assertEquals(draft.requests.get(2),edit.next.requests.get(2));
        assertEquals(location(21),draft.requests.get(1).get("start"));
        assertTrue(TripSchedule.summary(edit.next.schedule).contains("新住宿"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(draft,"第三晚换成上野"));
    }

    @Test public void lockRejectsBothMoveAndHotel() {
        TripRevision lock=new TripRevision(draft,"锁定第二天");
        assertTrue(lock.lockOnly);
        assertThrows(IllegalArgumentException.class,()->new TripRevision(lock.next,"第三天第一站移到第二天"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(lock.next,"第二天晚一小时出发"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(lock.next,"第一晚换成上野").choose(location(7),"上野"));
        assertTrue(draft.locked.isEmpty());
        assertTrue(new TripRevision(lock.next,"解锁第二天").next.locked.isEmpty());
    }

    @Test public void preventEmptyDayStartChangeAndDuplicate() {
        for(String text:Arrays.asList("第一天删除第一站","第一天删除第二站","第二天第一站移到第一天第一站","第二天第五站移到第三天","第四天删除第二站"))
            assertThrows(IllegalArgumentException.class,()->new TripRevision(draft,text));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(draft,"第二天加一站站6").choose(location(6),"站6"));
    }

    @Test public void undoRedoAndBranch() {
        TripRevision.History h=new TripRevision.History();
        h.add(draft);
        DayEdit.Draft two=new TripRevision(draft,"第二天删除第一站").next;
        h.add(two);
        assertSame(draft,h.select("恢复到上一个方案"));
        assertSame(two,h.select("重做"));
        assertTrue(h.comparison().contains("站3"));
        assertSame(draft,h.select("恢复到第1版"));
        h.add(new TripRevision(draft,"锁定第二天").next);
        assertThrows(IllegalArgumentException.class,()->h.select("重做"));
        assertTrue(h.overview().contains("锁定"));
        assertFalse(h.overview().contains("移除"));
    }

    @Test public void historyIsBoundedAndAccountScoped() {
        TravelPlanConversation c=new TravelPlanConversation();
        c.bind("x","a");
        c.route.draft=draft;
        for (int i=0;i<23;i++) c.route.versions.add(draft.copy());
        assertEquals(23,c.route.versions.version());
        assertThrows(IllegalArgumentException.class,()->c.route.versions.select("恢复到第3版"));
        assertTrue(c.route.accepts("再晚一小时出发"));
        c.bind("x","b");
        assertNull(c.route.draft);
        assertEquals(0,c.route.versions.version());
        assertFalse(c.route.accepts("撤销上一步"));
    }

    @Test public void noImplicitCloudUndoOrBroadCommands() {
        RouteDialogue route=new RouteDialogue();
        route.draft=draft;
        for(String text:Arrays.asList("撤销上一步","第二天的第三站挪到第三天上午","第一晚换一家酒店","再晚一个小时出发","查看版本","恢复到第2版","删除第二天第一站"))
            assertTrue(text,route.editing(text));
        for(String text:Arrays.asList("撤销备选","应用备选","撤销另存","删除第二个计划","不要删除第二天第一站"))
            assertFalse(text,route.editing(text));
    }
    private JsonObject response(TripRevision edit,int day,String arrival) {
        JsonObject data=JsonParser.parseString("{current:{status:scheduled,end:ok,back:{seconds:120},items:[]}}").getAsJsonObject();
        JsonArray items=data.getAsJsonObject("current").getAsJsonArray("items");
        for (int i=0;i<edit.next.requests.get(day).getAsJsonArray("stops").size();i++) {
            JsonObject item=JsonParser.parseString("{leg:{seconds:120},risk:'',hours:'9-18'}").getAsJsonObject();
            item.addProperty("index",i);
            item.addProperty("arrive",arrival);
            items.add(item);
        }
        return data;
    }

    @Test public void partialSuccessCannotPublishOrAlterHistory() {
        TripRevision.History h=new TripRevision.History();
        h.add(draft);
        TripRevision edit=new TripRevision(draft,"第二天的第三站挪到第三天上午");
        assertTrue(edit.verifyDay(1,response(edit,1,"01-01 10:00")));
        assertFalse(edit.ready());
        for(String value:Arrays.asList("01-02 12:00","01-02 09:00 UTC","01-03 09:00","")) {
            assertFalse(edit.verifyDay(2,response(edit,2,value)));
            assertFalse(edit.ready());
        }
        assertSame(draft,h.select("查看版本"));
        assertEquals(5,TripSchedule.nights(draft.schedule).get(1).get("after").getAsInt());
        assertTrue(edit.verifyDay(2,response(edit,2,"01-02 11:59")));
        assertTrue(edit.ready());
        assertTrue(edit.describeDay(2,response(edit,2,"01-02 11:59")).contains("站5"));
    }

    @Test public void secondHotelLegConflictPreventsPublishing() {
        TripRevision edit=new TripRevision(draft,"第二晚住宿改到浅草");
        edit.choose(location(33),"浅草");
        assertTrue(edit.verifyDay(1,response(edit,1,"01-01 09:00")));
        JsonObject failed=response(edit,2,"01-02 10:00");
        failed.getAsJsonObject("current").addProperty("status","return_conflict");
        assertFalse(edit.verifyDay(2,failed));
        assertFalse(edit.ready());
        assertEquals(location(22),draft.requests.get(2).get("start"));
        assertTrue(TripRevision.itinerary(draft).contains("乙"));
    }

    @Test public void noDuplicateMapForSameTimeOrUnchangedOrder() {
        TripRevision first=new TripRevision(draft,"第二天10:30出发");
        TripRevision second=new TripRevision(first.next,"第二天10:30出发");
        assertTrue(second.affected.isEmpty());
        assertTrue(new TripRevision(draft,"第二天第二站移到第二天第二站").affected.isEmpty());
    }
    @Test public void pinBlocksIndirectChangesButNotDifferentDays() {
        TripRevision pin=new TripRevision(draft,"锁定第二天的第二站");
        assertTrue(pin.lockOnly);
        assertTrue(TripRevision.itinerary(pin.next).contains("站4（锁定）"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(pin.next,"第二天删除第一站"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(pin.next,"第二天第二站移到第三天"));
        assertThrows(IllegalArgumentException.class,()->new TripRevision(pin.next,"第二天第二站换成塔").choose(location(44),"塔"));
        TripRevision other=new TripRevision(pin.next,"第一天加一站车站");
        other.choose(location(44),"车站");
        assertTrue(TripRevision.itinerary(other.next).contains("2. 站4（锁定）"));
        TripRevision unlock=new TripRevision(other.next,"解锁第二天第二站");
        assertTrue(unlock.next.pinned.isEmpty());
        assertFalse(pin.next.pinned.isEmpty());
    }
}
