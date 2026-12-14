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
