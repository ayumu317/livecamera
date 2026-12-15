package com.example.livecamera;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.example.livecamera.TravelPlanCommand.*;

public class TravelRouteCopyTest {
    private final String version = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private final JsonObject receipt = new JsonObject();

    private TourTravelPlanOverviewResult plan(int id, boolean guarded) {
        JsonObject root = new JsonObject(), plan = new JsonObject();
        root.add("plan", plan);
        plan.addProperty("id", id);
        plan.addProperty("plan_name", id == 1 ? "东京" : "东京（备选）");
        if (guarded) root.addProperty("change_version", version);
        root.add("routes", new JsonArray());
        root.add("hotels", new JsonArray());
        JsonArray rows = new JsonArray(), added = new JsonArray();
        for (int i = 1; i <= 3; i++) {
            if (id != 1 && i == 2) continue;
            JsonObject row = new JsonObject();
            row.addProperty("plan_id", id);
            row.addProperty("id", id * 10 + i);
            row.addProperty("attraction_name", "站" + i);
            row.addProperty("map_ref", "{\"stay_minutes\":10,\"place_id\":\"ref_place0" + i + "\"}");
            rows.add(row);
            added.add(row.deepCopy());
        }
        root.add("attractions", rows);
        receipt.addProperty("plan_id", id);
        receipt.add("added_items", added);
        return new Gson().fromJson(root, TourTravelPlanOverviewResult.class);
    }

    private TravelRouteCopy route() { return new TravelRouteCopy(plan(1, true), 1); }

    @Test public void overnightUsesHotelTwiceAndReturnsToOriginalStart() {
        TourTravelPlanOverviewResult source = plan(1,true);
        JsonObject s = TripSchedule.timing("2026-12-31 08:30","2027-01-01 19:00","Asia/Tokyo","站1");
        s.add("night",TripSchedule.night(s,"酒店",2,3,"20:00","09:00"));
        JsonObject hotel = new JsonObject();
        hotel.addProperty("place_id","place_hotel");
        JsonObject[] days = TripSchedule.days(source.getAttractions(),2,hotel,null,"start","in","out","by");
        assertEquals(hotel,days[0].get("return_to"));
        assertEquals(hotel,days[1].get("start"));
        assertEquals(days[0].get("start"),days[1].get("return_to"));
        assertEquals("out",days[1].get("depart_at").getAsString());
        assertEquals(1,days[0].getAsJsonArray("stops").size());
        assertEquals("ref_place03",days[1].getAsJsonArray("stops").get(0).getAsJsonObject().get("place_id").getAsString());
        TravelRouteCopy copy = new TravelRouteCopy(source,-1,s);
        assertEquals(3,copy.items.size());
        assertTrue(copy.preview().contains("第2天 2027-01-01 09:00 从住宿点出发"));
        assertEquals(s,copy.prepare().get("schedule"));
        assertThrows(IllegalArgumentException.class,()->TripSchedule.night(s,"酒店",2,3,"08:00","09:00"));
        assertThrows(IllegalArgumentException.class,()->TripSchedule.night(s,"酒店",2,3,"20:00","19:00"));
    }

    @Test public void overnightFollowUpKeepsTheSecondDay() {
        RouteDialogue d = new RouteDialogue();
        assertTrue(d.accepts("分日规划"));
        java.util.Calendar now = new java.util.GregorianCalendar(2026,11,30);
        d.update("分日规划","站1",3,now);
        d.update("明天09:00出发","站1",3,now);
        assertEquals("",d.update("18:00前返回上野站","站1",3,now));
        assertEquals("2027-01-01 18:00",d.deadline());
        assertTrue(d.wantsNight);
    }

    @Test public void exactCommandsOnly() {
        assertEquals(APPLY_ROUTE, parse("应用备选"));
        assertEquals(UNDO_ROUTE, parse("撤销备选。"));
        assertNotEquals(APPLY_ROUTE, parse("不要应用备选"));
        assertNotEquals(UNDO_ROUTE, parse("可以撤销备选吗？"));
    }

    @Test public void onlyNewPlanWithOriginalOrderAndNoOldIds() {
        TravelRouteCopy route = route();
        JsonObject body = route.prepare();
        assertEquals(0, body.get("target_plan_id").getAsInt());
        assertEquals(2, body.getAsJsonArray("items").size());
        assertFalse(body.toString().contains("站2"));
        assertFalse(body.toString().contains("\"id\""));
        assertTrue(route.preview().contains("略过原第2站"));
        assertEquals(3, route.source.getAttractions().size());
    }

    @Test public void serverMustKeepEveryConfirmedPoint() {
        TravelRouteCopy route = route();
        JsonObject card = route.prepare();
        card.addProperty("status", "pending_confirmation");
        card.addProperty("proposal_id", "prop_" + version.substring(0,32));
        card.addProperty("proposal_hash", version);
        card.addProperty("target_plan_title", route.title);
        JsonArray rows = new JsonArray();
        for (int i = 0; i < 2; i++) {
            JsonObject ref = route.items.get(i).getAsJsonObject().deepCopy(), row = new JsonObject();
            row.add("name", ref.remove("name"));
            row.add("map_ref", ref);
            rows.add(row);
        }
        card.add("items", rows);
        assertTrue(route.matches(card));
        card.addProperty("target_plan_id", 1);
        assertFalse(route.matches(card));
        card.addProperty("target_plan_id", 0);
        rows.get(0).getAsJsonObject().getAsJsonObject("map_ref").addProperty("stay_minutes", 90);
        assertFalse(route.matches(card));
        rows.remove(0);
        assertFalse(route.matches(card));
    }

    @Test public void undoRequiresVerifiedCopyAndReceipt() {
        TravelRouteCopy route = route();
        TourTravelPlanOverviewResult copy = plan(2, true);
        assertTrue(route.canUndo(receipt, copy));
        receipt.getAsJsonArray("added_items").get(0).getAsJsonObject().addProperty("id", 99);
        assertFalse(route.canUndo(receipt, copy));
        assertFalse(route.canUndo(receipt, plan(2, false)));
        assertFalse(route.canUndo(receipt, plan(1, true)));
        assertFalse(TravelPlanConversation.sameSnapshot(copy, plan(2, false)));
    }

    @Test public void accountAndTopicChangesForgetBothPointers() {
        TravelPlanConversation c = new TravelPlanConversation();
        c.bind("a", "one");
        c.alternative = route();
        c.savedCopy = plan(2, true);
        c.bind("a", "two");
        assertNull(c.alternative);
        assertNull(c.savedCopy);
        c.alternative = route();
        c.bind("b", "two");
        assertNull(c.alternative);
    }
}
