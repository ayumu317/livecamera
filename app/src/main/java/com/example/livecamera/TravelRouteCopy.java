package com.example.livecamera;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import static com.example.livecamera.TravelFieldQuery.*;

/** Bound to the exact comparison, never reconstructed from a model reply. */
final class TravelRouteCopy {
    final TourTravelPlanOverviewResult source;
    final int skip;
    final JsonObject schedule;
    final String title;
    final JsonArray items = new JsonArray();

    TravelRouteCopy(TourTravelPlanOverviewResult source, int skip) {
        this(source, skip, null);
    }

    TravelRouteCopy(TourTravelPlanOverviewResult source, int skip, JsonObject schedule) {
        this(source, skip, schedule, null);
    }

    TravelRouteCopy(TourTravelPlanOverviewResult source, int skip, JsonObject schedule,
                    java.util.List<TourTravelAttractionResult> edited) {
        this.schedule = schedule == null ? null : schedule.deepCopy();
        this.source = source;
        this.skip = skip;
        if ((skip < 1 && !(skip == -1 && schedule != null)) || skip >= source.getAttractions().size()) throw new IllegalArgumentException();
        title = source.getPlan().getPlanName() + "（备选）";
        java.util.List<TourTravelAttractionResult> path = edited == null ? source.getAttractions() : edited;
        for (int i = 0; i < path.size(); i++) {
            if (edited == null && i == skip) continue;
            TourTravelAttractionResult stop = path.get(i);
            JsonObject item = point(stop);
            item.addProperty("name", stop.getAttractionName());
            items.add(item);
        }
    }

    JsonObject prepare() {
        JsonObject body = new JsonObject();
        body.addProperty("target_plan_id", 0);
        body.addProperty("action_type", "travel_plan_create");
        body.addProperty("plan_name", title);
        String destination = source.getPlan().getDestinationName();
        body.addProperty("destination_name", destination == null || destination.trim().isEmpty()
                ? str(items.get(0).getAsJsonObject(), "name") : destination);
        if (schedule != null) body.add("schedule", schedule.deepCopy());
        body.add("items", items.deepCopy());
        return body;
    }

    boolean matches(JsonObject card) {
        if (!"travel_plan_create".equals(str(card, "action_type"))
                || !"pending_confirmation".equals(str(card, "status"))
                || !"0".equals(str(card, "target_plan_id"))
                || !title.equals(str(card, "target_plan_title"))
                || !str(card, "proposal_id").matches("prop_[a-f0-9]{32}")
                || !str(card, "proposal_hash").matches("[a-f0-9]{64}")
                || !card.has("items") || !card.get("items").isJsonArray()) return false;
        if (!java.util.Objects.equals(schedule, card.get("schedule"))) return false;
        JsonArray actual = card.getAsJsonArray("items");
        if (actual.size() != items.size()) return false;
        for (int i = 0; i < items.size(); i++) {
            JsonObject expected = items.get(i).getAsJsonObject().deepCopy();
            if (!actual.get(i).isJsonObject()) return false;
            JsonObject row = actual.get(i).getAsJsonObject();
            if (!expected.remove("name").equals(row.get("name"))) return false;
            if (expected.has("latitude") && (!expected.remove("latitude").equals(row.get("latitude"))
                    || !expected.remove("longitude").equals(row.get("longitude")))) return false;
            if (!expected.equals(row.get("map_ref"))) return false;
        }
        return true;
    }

    String preview() {
        StringBuilder text = new StringBuilder("新建「").append(title).append("」\n目的地 ")
                .append(str(prepare(), "destination_name")).append("\n");
        for (int i = 0; i < items.size(); i++) {
            JsonObject row = items.get(i).getAsJsonObject();
            text.append("\n").append(i + 1).append(". ").append(str(row, "name"))
                    .append(" · ").append(str(row, "stay_minutes")).append(" 分钟");
        }
        if (skip > 0) text.append("\n\n略过原第").append(skip + 1).append("站「")
                .append(source.getAttractions().get(skip).getAttractionName()).append("」。");
        text.append("\n原行程保留。复制站点、位置、顺序和停留设置，含首站。");
        if (schedule == null) return text.append("日期、酒店及路线试算不复制。").toString();
        return text.append("\n同时保存以下安排，不预订酒店。\n").append(TripSchedule.summary(schedule)).toString();
    }

    boolean canUndo(JsonObject receipt, TourTravelPlanOverviewResult copy) {
        if (schedule != null && !TripSchedule.summary(schedule).equals(copy.getPlan().getRouteOverview())) return false;
        if (!copy.supportsGuardedChanges() || copy.getPlan().getId() == source.getPlan().getId()
                || !title.equals(copy.getPlan().getPlanName()) || !copy.getRoutes().isEmpty()
                || !copy.getHotels().isEmpty() || (copy.getWeatherRecords() != null && !copy.getWeatherRecords().isEmpty())
                || !receipt.has("added_items") || !receipt.get("added_items").isJsonArray()
                || !String.valueOf(copy.getPlan().getId()).equals(str(receipt, "plan_id"))) return false;
        JsonArray added = receipt.getAsJsonArray("added_items");
        if (added.size() != items.size() || copy.getAttractions().size() != items.size()) return false;
        for (int i = 0; i < items.size(); i++) {
            TourTravelAttractionResult stop = copy.getAttractions().get(i);
            if (!added.get(i).isJsonObject() || stop.getPlanId() != copy.getPlan().getId()
                    || !String.valueOf(stop.getId()).equals(str(added.get(i).getAsJsonObject(), "id"))) return false;
            try {
                JsonObject saved = point(stop);
                saved.addProperty("name", stop.getAttractionName());
                if (!saved.equals(items.get(i))) return false;
            } catch (IllegalArgumentException invalid) {
                return false;
            }
        }
        return true;
    }
}
