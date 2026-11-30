package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Structured data models for the built-in pilgrimage navigator Agent.
 */
public final class TourAgentModels {

    private static final Gson GSON = new Gson();

    private TourAgentModels() {
    }

    public static final class AgentStopItem {
        @NonNull public final String name;
        @NonNull public final String address;
        @NonNull public final String description;
        @Nullable public final Double latitude;
        @Nullable public final Double longitude;
        @NonNull public final String episode;
        @NonNull public final String imageUrl;
        @Nullable public final Integer distanceMeters;
        @Nullable public final Integer walkMinutes;
        @NonNull public final String statusTag;
        @NonNull public final String openHoursStatus;
        @NonNull public final String openHoursLabel;
        @NonNull public final String workName;
        public final int stayMinutes;

        public AgentStopItem(
                @NonNull String name,
                @Nullable String address,
                @Nullable String description,
                @Nullable Double latitude,
                @Nullable Double longitude,
                @Nullable String episode,
                @Nullable String imageUrl,
                @Nullable Integer distanceMeters,
                @Nullable Integer walkMinutes,
                @Nullable String statusTag
        ) {
            this(name, address, description, latitude, longitude, episode, imageUrl,
                    distanceMeters, walkMinutes, statusTag,
                    PilgrimAssistantStore.HOURS_VERIFIED, "", "", 20);
        }

        public AgentStopItem(
                @NonNull String name,
                @Nullable String address,
                @Nullable String description,
                @Nullable Double latitude,
                @Nullable Double longitude,
                @Nullable String episode,
                @Nullable String imageUrl,
                @Nullable Integer distanceMeters,
                @Nullable Integer walkMinutes,
                @Nullable String statusTag,
                @Nullable String openHoursStatus,
                @Nullable String openHoursLabel,
                @Nullable String workName,
                int stayMinutes
        ) {
            this.name = safeText(name);
            this.address = safeText(address);
            this.description = safeText(description);
            this.latitude = latitude;
            this.longitude = longitude;
            this.episode = safeText(episode);
            this.imageUrl = safeText(imageUrl);
            this.distanceMeters = distanceMeters;
            this.walkMinutes = walkMinutes;
            this.statusTag = "existing".equals(statusTag) ? "existing" : "proposed";
            String hrs = safeText(openHoursStatus);
            this.openHoursStatus = (PilgrimAssistantStore.HOURS_UNKNOWN.equals(hrs)
                    || PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(hrs))
                    ? hrs
                    : PilgrimAssistantStore.HOURS_VERIFIED;
            this.openHoursLabel = safeText(openHoursLabel);
            this.workName = safeText(workName);
            this.stayMinutes = stayMinutes > 0 ? stayMinutes : 20;
        }

        public boolean hasCoordinates() {
            return latitude != null && longitude != null
                    && Math.abs(latitude) <= 90.0
                    && Math.abs(longitude) <= 180.0
                    && (Math.abs(latitude) > 0.0001 || Math.abs(longitude) > 0.0001);
        }

        @NonNull
        public String buildDistanceLabel() {
            if (walkMinutes != null && walkMinutes > 0) {
                if (distanceMeters != null && distanceMeters >= 1000) {
                    return String.format(Locale.US, "约 %.1f km · 步行 %d 分钟", distanceMeters / 1000.0, walkMinutes);
                }
                return "步行约 " + walkMinutes + " 分钟";
            }
            if (distanceMeters != null && distanceMeters > 0) {
                if (distanceMeters >= 1000) {
                    return String.format(Locale.US, "约 %.1f km", distanceMeters / 1000.0);
                }
                return "约 " + distanceMeters + " m";
            }
            return "";
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", name);
            if (!address.isEmpty()) obj.addProperty("address", address);
            if (!description.isEmpty()) obj.addProperty("description", description);
            if (latitude != null) obj.addProperty("latitude", latitude);
            if (longitude != null) obj.addProperty("longitude", longitude);
            if (!episode.isEmpty()) obj.addProperty("episode", episode);
            if (!imageUrl.isEmpty()) obj.addProperty("image_url", imageUrl);
            if (distanceMeters != null) obj.addProperty("distance_meters", distanceMeters);
            if (walkMinutes != null) obj.addProperty("walk_minutes", walkMinutes);
            obj.addProperty("status_tag", statusTag);
            if (!PilgrimAssistantStore.HOURS_VERIFIED.equals(openHoursStatus)) {
                obj.addProperty("open_hours_status", openHoursStatus);
            }
            if (!openHoursLabel.isEmpty()) obj.addProperty("open_hours_label", openHoursLabel);
            if (!workName.isEmpty()) obj.addProperty("work_name", workName);
            if (stayMinutes != 20) obj.addProperty("stay_minutes", stayMinutes);
            return obj;
        }

        @Nullable
        public static AgentStopItem fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String name = optString(obj, "name");
            if (name.isEmpty()) name = optString(obj, "attraction_name");
            if (name.isEmpty()) return null;
            Integer stay = optInt(obj, "stay_minutes");
            return new AgentStopItem(
                    name,
                    optString(obj, "address"),
                    optString(obj, "description"),
                    optDouble(obj, "latitude"),
                    optDouble(obj, "longitude"),
                    optString(obj, "episode"),
                    optString(obj, "image_url"),
                    optInt(obj, "distance_meters"),
                    optInt(obj, "walk_minutes"),
                    optString(obj, "status_tag"),
                    optString(obj, "open_hours_status"),
                    optString(obj, "open_hours_label"),
                    optString(obj, "work_name"),
                    stay == null ? 20 : stay
            );
        }
    }

    public static final class AgentDiaryDigest {
        @NonNull public final String work;
        @NonNull public final String location;
        @NonNull public final String date;
        @NonNull public final String summary;

        public AgentDiaryDigest(
                @Nullable String work,
                @Nullable String location,
                @Nullable String date,
                @Nullable String summary
        ) {
            this.work = safeText(work);
            this.location = safeText(location);
            this.date = safeText(date);
            this.summary = safeText(summary);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            if (!work.isEmpty()) obj.addProperty("work", work);
            if (!location.isEmpty()) obj.addProperty("location", location);
            if (!date.isEmpty()) obj.addProperty("date", date);
            if (!summary.isEmpty()) obj.addProperty("summary", summary);
            return obj;
        }

        @Nullable
        public static AgentDiaryDigest fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String work = optString(obj, "work");
            String location = optString(obj, "location");
            if (work.isEmpty() && location.isEmpty()) return null;
            return new AgentDiaryDigest(work, location, optString(obj, "date"), optString(obj, "summary"));
        }
    }

    public static final class AgentContextSnapshot {
        @NonNull public final String sourceScreen;
        @NonNull public final String animeName;
        public final int subjectId;
        @NonNull public final String locationName;
        @NonNull public final String address;
        @Nullable public final Double latitude;
        @Nullable public final Double longitude;
        public final int travelPlanId;
        @NonNull public final String travelPlanTitle;
        @NonNull public final List<AgentStopItem> existingStops;
        @NonNull public final List<AgentDiaryDigest> diaryEntries;
        @NonNull public final String initialPrompt;
        @NonNull public final String initialIntent;
        @NonNull public final String visionModelLabel;
        public final boolean visionFallbackUsed;
        @NonNull public final String visionFallbackReason;
        public final boolean spotConfirmed;
        @NonNull public final List<PilgrimAssistantStore.WorkCandidate> workCandidates;

        public AgentContextSnapshot(
                @Nullable String sourceScreen,
                @Nullable String animeName,
                int subjectId,
                @Nullable String locationName,
                @Nullable String address,
                @Nullable Double latitude,
                @Nullable Double longitude,
                int travelPlanId,
                @Nullable String travelPlanTitle,
                @Nullable List<AgentStopItem> existingStops,
                @Nullable List<AgentDiaryDigest> diaryEntries,
                @Nullable String initialPrompt,
                @Nullable String initialIntent
        ) {
            this(
                    sourceScreen,
                    animeName,
                    subjectId,
                    locationName,
                    address,
                    latitude,
                    longitude,
                    travelPlanId,
                    travelPlanTitle,
                    existingStops,
                    diaryEntries,
                    initialPrompt,
                    initialIntent,
                    "",
                    false,
                    "",
                    false,
                    null
            );
        }

        public AgentContextSnapshot(
                @Nullable String sourceScreen,
                @Nullable String animeName,
                int subjectId,
                @Nullable String locationName,
                @Nullable String address,
                @Nullable Double latitude,
                @Nullable Double longitude,
                int travelPlanId,
                @Nullable String travelPlanTitle,
                @Nullable List<AgentStopItem> existingStops,
                @Nullable List<AgentDiaryDigest> diaryEntries,
                @Nullable String initialPrompt,
                @Nullable String initialIntent,
                @Nullable String visionModelLabel,
                boolean visionFallbackUsed,
                @Nullable String visionFallbackReason,
                boolean spotConfirmed,
                @Nullable List<PilgrimAssistantStore.WorkCandidate> workCandidates
        ) {
            this.sourceScreen = safeText(sourceScreen).isEmpty() ? "home" : safeText(sourceScreen);
            this.animeName = safeText(animeName);
            this.subjectId = Math.max(0, subjectId);
            this.locationName = safeText(locationName);
            this.address = safeText(address);
            this.latitude = latitude;
            this.longitude = longitude;
            this.travelPlanId = Math.max(0, travelPlanId);
            this.travelPlanTitle = safeText(travelPlanTitle);
            this.existingStops = existingStops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(existingStops));
            this.diaryEntries = diaryEntries == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(diaryEntries));
            this.initialPrompt = safeText(initialPrompt);
            this.initialIntent = safeText(initialIntent);
            this.visionModelLabel = safeText(visionModelLabel);
            this.visionFallbackUsed = visionFallbackUsed;
            this.visionFallbackReason = safeText(visionFallbackReason);
            this.spotConfirmed = spotConfirmed;
            this.workCandidates = workCandidates == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(workCandidates));
        }

        @NonNull
        public AgentContextSnapshot withWorkAndSpot(
                @Nullable String newAnimeName,
                int newSubjectId,
                @Nullable String newLocationName,
                boolean newSpotConfirmed
        ) {
            return new AgentContextSnapshot(
                    sourceScreen,
                    newAnimeName,
                    newSubjectId,
                    newLocationName,
                    address,
                    latitude,
                    longitude,
                    travelPlanId,
                    travelPlanTitle,
                    existingStops,
                    diaryEntries,
                    initialPrompt,
                    initialIntent,
                    visionModelLabel,
                    visionFallbackUsed,
                    visionFallbackReason,
                    newSpotConfirmed,
                    workCandidates
            );
        }

        @NonNull
        public AgentContextSnapshot withVisionMeta(
                @Nullable String newVisionModelLabel,
                boolean newVisionFallbackUsed,
                @Nullable String newVisionFallbackReason
        ) {
            return new AgentContextSnapshot(
                    sourceScreen,
                    animeName,
                    subjectId,
                    locationName,
                    address,
                    latitude,
                    longitude,
                    travelPlanId,
                    travelPlanTitle,
                    existingStops,
                    diaryEntries,
                    initialPrompt,
                    initialIntent,
                    newVisionModelLabel,
                    newVisionFallbackUsed,
                    newVisionFallbackReason,
                    spotConfirmed,
                    workCandidates
            );
        }

        @NonNull
        public AgentContextSnapshot withWorkCandidates(
                @Nullable List<PilgrimAssistantStore.WorkCandidate> newWorkCandidates
        ) {
            return new AgentContextSnapshot(
                    sourceScreen,
                    animeName,
                    subjectId,
                    locationName,
                    address,
                    latitude,
                    longitude,
                    travelPlanId,
                    travelPlanTitle,
                    existingStops,
                    diaryEntries,
                    initialPrompt,
                    initialIntent,
                    visionModelLabel,
                    visionFallbackUsed,
                    visionFallbackReason,
                    spotConfirmed,
                    newWorkCandidates
            );
        }

        public static AgentContextSnapshot empty() {
            return new AgentContextSnapshot("home", "", 0, "", "", null, null, 0, "", null, null, "", "");
        }

        public boolean hasVisibleContext() {
            return !animeName.isEmpty()
                    || !locationName.isEmpty()
                    || !travelPlanTitle.isEmpty()
                    || !diaryEntries.isEmpty();
        }

        @NonNull
        public String buildContextLabel() {
            if (!animeName.isEmpty() && !locationName.isEmpty()) {
                return "《" + animeName + "》· " + locationName;
            }
            if (!animeName.isEmpty()) {
                return "《" + animeName + "》";
            }
            if (!locationName.isEmpty()) {
                return locationName;
            }
            if (!travelPlanTitle.isEmpty()) {
                return "行程：" + travelPlanTitle + "（" + existingStops.size() + " 站）";
            }
            if (!diaryEntries.isEmpty()) {
                return "手帐摘要（" + diaryEntries.size() + " 篇）";
            }
            return "";
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("source_screen", sourceScreen);
            if (!animeName.isEmpty()) obj.addProperty("anime_name", animeName);
            if (subjectId > 0) obj.addProperty("subject_id", subjectId);
            if (!locationName.isEmpty()) obj.addProperty("location_name", locationName);
            if (!address.isEmpty()) obj.addProperty("address", address);
            if (latitude != null) obj.addProperty("latitude", latitude);
            if (longitude != null) obj.addProperty("longitude", longitude);
            if (travelPlanId > 0) obj.addProperty("travel_plan_id", travelPlanId);
            if (!travelPlanTitle.isEmpty()) obj.addProperty("travel_plan_title", travelPlanTitle);
            if (!initialPrompt.isEmpty()) obj.addProperty("initial_prompt", initialPrompt);
            if (!initialIntent.isEmpty()) obj.addProperty("initial_intent", initialIntent);
            if (!visionModelLabel.isEmpty()) obj.addProperty("vision_model_label", visionModelLabel);
            if (visionFallbackUsed) obj.addProperty("vision_fallback_used", true);
            if (!visionFallbackReason.isEmpty()) obj.addProperty("vision_fallback_reason", visionFallbackReason);
            if (spotConfirmed) obj.addProperty("spot_confirmed", true);
            if (!existingStops.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (AgentStopItem stop : existingStops) arr.add(stop.toJsonObject());
                obj.add("existing_stops", arr);
            }
            if (!diaryEntries.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (AgentDiaryDigest entry : diaryEntries) arr.add(entry.toJsonObject());
                obj.add("diary_entries", arr);
            }
            if (!workCandidates.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (PilgrimAssistantStore.WorkCandidate candidate : workCandidates) {
                    if (candidate != null) arr.add(candidate.toJson());
                }
                obj.add("work_candidates", arr);
            }
            return obj;
        }

        @NonNull
        public String toJsonString() {
            return GSON.toJson(toJsonObject());
        }

        @NonNull
        public static AgentContextSnapshot fromJsonString(@Nullable String raw) {
            if (raw == null || raw.trim().isEmpty()) return empty();
            try {
                JsonElement el = JsonParser.parseString(raw);
                if (!el.isJsonObject()) return empty();
                return fromJsonObject(el.getAsJsonObject());
            } catch (Exception ignored) {
                return empty();
            }
        }

        @NonNull
        public static AgentContextSnapshot fromJsonObject(@Nullable JsonObject obj) {
            if (obj == null) return empty();
            try {
                List<AgentStopItem> stops = new ArrayList<>();
                if (obj.has("existing_stops") && obj.get("existing_stops").isJsonArray()) {
                    for (JsonElement item : obj.getAsJsonArray("existing_stops")) {
                        if (item.isJsonObject()) {
                            AgentStopItem parsed = AgentStopItem.fromJson(item.getAsJsonObject());
                            if (parsed != null) stops.add(parsed);
                        }
                    }
                }
                List<AgentDiaryDigest> diaries = new ArrayList<>();
                if (obj.has("diary_entries") && obj.get("diary_entries").isJsonArray()) {
                    for (JsonElement item : obj.getAsJsonArray("diary_entries")) {
                        if (item.isJsonObject()) {
                            AgentDiaryDigest parsed = AgentDiaryDigest.fromJson(item.getAsJsonObject());
                            if (parsed != null) diaries.add(parsed);
                        }
                    }
                }
                List<PilgrimAssistantStore.WorkCandidate> candidates = new ArrayList<>();
                if (obj.has("work_candidates") && obj.get("work_candidates").isJsonArray()) {
                    for (JsonElement item : obj.getAsJsonArray("work_candidates")) {
                        if (item.isJsonObject()) {
                            PilgrimAssistantStore.WorkCandidate parsed =
                                    PilgrimAssistantStore.WorkCandidate.fromJson(item.getAsJsonObject());
                            if (parsed != null) candidates.add(parsed);
                        }
                    }
                }
                Integer sub = optInt(obj, "subject_id");
                Integer plan = optInt(obj, "travel_plan_id");
                return new AgentContextSnapshot(
                        optString(obj, "source_screen"),
                        optString(obj, "anime_name"),
                        sub == null ? 0 : sub,
                        optString(obj, "location_name"),
                        optString(obj, "address"),
                        optDouble(obj, "latitude"),
                        optDouble(obj, "longitude"),
                        plan == null ? 0 : plan,
                        optString(obj, "travel_plan_title"),
                        stops,
                        diaries,
                        optString(obj, "initial_prompt"),
                        optString(obj, "initial_intent"),
                        optString(obj, "vision_model_label"),
                        optBoolean(obj, "vision_fallback_used"),
                        optString(obj, "vision_fallback_reason"),
                        optBoolean(obj, "spot_confirmed"),
                        candidates
                );
            } catch (Exception ignored) {
                return empty();
            }
        }
    }

    public static final class AgentCard {
        @NonNull public final String type;
        @NonNull public final String id;
        @NonNull public final String proposalId;
        @NonNull public final String proposalHash;
        @NonNull public final String actionType;
        @NonNull public final String title;
        @NonNull public final String subtitle;
        @NonNull public String status;
        public int targetPlanId;
        @NonNull public String targetPlanTitle;
        public final boolean requiresLogin;
        @NonNull public final String confirmLabel;
        @NonNull public final String cancelLabel;
        @NonNull public final List<AgentStopItem> spots;
        @NonNull public final List<AgentStopItem> stops;
        @NonNull public final List<AgentStopItem> items;
        @NonNull public final String phase;
        @NonNull public final String summary;

        public AgentCard(
                @NonNull String type,
                @Nullable String id,
                @Nullable String proposalId,
                @Nullable String proposalHash,
                @Nullable String actionType,
                @Nullable String title,
                @Nullable String subtitle,
                @Nullable String status,
                int targetPlanId,
                @Nullable String targetPlanTitle,
                boolean requiresLogin,
                @Nullable String confirmLabel,
                @Nullable String cancelLabel,
                @Nullable List<AgentStopItem> spots,
                @Nullable List<AgentStopItem> stops,
                @Nullable List<AgentStopItem> items,
                @Nullable String phase,
                @Nullable String summary
        ) {
            this.type = safeText(type);
            this.id = safeText(id);
            this.proposalId = safeText(proposalId);
            this.proposalHash = safeText(proposalHash);
            this.actionType = safeText(actionType);
            this.title = safeText(title);
            this.subtitle = safeText(subtitle);
            this.status = safeText(status);
            this.targetPlanId = Math.max(0, targetPlanId);
            this.targetPlanTitle = safeText(targetPlanTitle);
            this.requiresLogin = requiresLogin;
            this.confirmLabel = safeText(confirmLabel).isEmpty() ? "确认加入行程" : safeText(confirmLabel);
            this.cancelLabel = safeText(cancelLabel).isEmpty() ? "暂不写入" : safeText(cancelLabel);
            this.spots = spots == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(spots));
            this.stops = stops == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(stops));
            this.items = items == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(items));
            this.phase = safeText(phase);
            this.summary = safeText(summary);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("type", type);
            if (!id.isEmpty()) obj.addProperty("id", id);
            if (!proposalId.isEmpty()) obj.addProperty("proposal_id", proposalId);
            if (!proposalHash.isEmpty()) obj.addProperty("proposal_hash", proposalHash);
            if (!actionType.isEmpty()) obj.addProperty("action_type", actionType);
            if (!title.isEmpty()) obj.addProperty("title", title);
            if (!subtitle.isEmpty()) obj.addProperty("subtitle", subtitle);
            if (!status.isEmpty()) obj.addProperty("status", status);
            if (targetPlanId > 0) obj.addProperty("target_plan_id", targetPlanId);
            if (!targetPlanTitle.isEmpty()) obj.addProperty("target_plan_title", targetPlanTitle);
            if (requiresLogin) obj.addProperty("requires_login", true);
            if (!confirmLabel.isEmpty()) obj.addProperty("confirm_label", confirmLabel);
            if (!cancelLabel.isEmpty()) obj.addProperty("cancel_label", cancelLabel);
            if (!spots.isEmpty()) obj.add("spots", toStopArray(spots));
            if (!stops.isEmpty()) obj.add("stops", toStopArray(stops));
            if (!items.isEmpty()) obj.add("items", toStopArray(items));
            if (!phase.isEmpty()) obj.addProperty("phase", phase);
            if (!summary.isEmpty()) obj.addProperty("summary", summary);
            return obj;
        }

        @NonNull
        private static JsonArray toStopArray(@NonNull List<AgentStopItem> list) {
            JsonArray arr = new JsonArray();
            for (AgentStopItem item : list) {
                if (item != null) arr.add(item.toJsonObject());
            }
            return arr;
        }

        @Nullable
        public static AgentCard fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String type = optString(obj, "type");
            if (type.isEmpty()) return null;
            Integer targetId = optInt(obj, "target_plan_id");
            return new AgentCard(
                    type,
                    optString(obj, "id"),
                    optString(obj, "proposal_id"),
                    optString(obj, "proposal_hash"),
                    optString(obj, "action_type"),
                    optString(obj, "title"),
                    optString(obj, "subtitle"),
                    optString(obj, "status"),
                    targetId == null ? 0 : targetId,
                    optString(obj, "target_plan_title"),
                    optBoolean(obj, "requires_login"),
                    optString(obj, "confirm_label"),
                    optString(obj, "cancel_label"),
                    parseStopArray(obj, "spots"),
                    parseStopArray(obj, "stops"),
                    parseStopArray(obj, "items"),
                    optString(obj, "phase"),
                    optString(obj, "summary")
            );
        }

        private static List<AgentStopItem> parseStopArray(@NonNull JsonObject obj, @NonNull String key) {
            if (!obj.has(key) || !obj.get(key).isJsonArray()) return Collections.emptyList();
            List<AgentStopItem> list = new ArrayList<>();
            for (JsonElement item : obj.getAsJsonArray(key)) {
                if (item.isJsonObject()) {
                    AgentStopItem parsed = AgentStopItem.fromJson(item.getAsJsonObject());
                    if (parsed != null) list.add(parsed);
                }
            }
            return list;
        }
    }

    public static final class AgentTurnResult {
        @NonNull public final String sessionId;
        @NonNull public final String intent;
        @NonNull public final List<String> stages;
        @NonNull public final String reply;
        @NonNull public final List<AgentCard> cards;
        @NonNull public final String model;
        @NonNull public final String mode;

        public AgentTurnResult(
                @Nullable String sessionId,
                @Nullable String intent,
                @Nullable List<String> stages,
                @Nullable String reply,
                @Nullable List<AgentCard> cards,
                @Nullable String model,
                @Nullable String mode
        ) {
            this.sessionId = safeText(sessionId);
            this.intent = safeText(intent);
            this.stages = stages == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(stages));
            this.reply = safeText(reply);
            this.cards = cards == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(cards));
            this.model = safeText(model);
            this.mode = safeText(mode);
        }

        @NonNull
        public static AgentTurnResult fromJson(@NonNull JsonObject obj) {
            List<String> stages = new ArrayList<>();
            if (obj.has("stages") && obj.get("stages").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stages")) {
                    if (el.isJsonPrimitive()) {
                        String s = el.getAsString().trim();
                        if (!s.isEmpty()) stages.add(s);
                    }
                }
            }
            List<AgentCard> cards = new ArrayList<>();
            if (obj.has("cards") && obj.get("cards").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("cards")) {
                    if (el.isJsonObject()) {
                        AgentCard card = AgentCard.fromJson(el.getAsJsonObject());
                        if (card != null) cards.add(card);
                    }
                }
            }
            return new AgentTurnResult(
                    optString(obj, "session_id"),
                    optString(obj, "intent"),
                    stages,
                    optString(obj, "reply"),
                    cards,
                    optString(obj, "model"),
                    optString(obj, "mode")
            );
        }
    }

    public static final class AgentActionConfirmResult {
        @NonNull public final String proposalId;
        @NonNull public final String status;
        public final int planId;
        @NonNull public final String planName;
        public final int addedCount;
        public final int skippedCount;
        @NonNull public final String message;

        public AgentActionConfirmResult(
                @Nullable String proposalId,
                @Nullable String status,
                int planId,
                @Nullable String planName,
                int addedCount,
                int skippedCount,
                @Nullable String message
        ) {
            this.proposalId = safeText(proposalId);
            this.status = safeText(status);
            this.planId = Math.max(0, planId);
            this.planName = safeText(planName);
            this.addedCount = Math.max(0, addedCount);
            this.skippedCount = Math.max(0, skippedCount);
            this.message = safeText(message);
        }
    }

    public static final class AgentChatMessage {
        public final boolean fromUser;
        @NonNull public final String text;
        @NonNull public final List<AgentCard> cards;
        @NonNull public final String mode;

        public AgentChatMessage(boolean fromUser, @Nullable String text, @Nullable List<AgentCard> cards, @Nullable String mode) {
            this.fromUser = fromUser;
            this.text = safeText(text);
            this.cards = cards == null ? Collections.emptyList() : new ArrayList<>(cards);
            this.mode = safeText(mode);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("from_user", fromUser);
            obj.addProperty("text", text);
            if (!mode.isEmpty()) obj.addProperty("mode", mode);
            if (!cards.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (AgentCard card : cards) {
                    if (card != null) arr.add(card.toJsonObject());
                }
                obj.add("cards", arr);
            }
            return obj;
        }

        @Nullable
        public static AgentChatMessage fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            boolean fromUser = optBoolean(obj, "from_user");
            String text = optString(obj, "text");
            String mode = optString(obj, "mode");
            List<AgentCard> cards = new ArrayList<>();
            if (obj.has("cards") && obj.get("cards").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("cards")) {
                    if (el.isJsonObject()) {
                        AgentCard card = AgentCard.fromJson(el.getAsJsonObject());
                        if (card != null) cards.add(card);
                    }
                }
            }
            if (text.isEmpty() && cards.isEmpty()) return null;
            return new AgentChatMessage(fromUser, text, cards, mode);
        }
    }

    @NonNull
    public static String computeProposalHash(int planId, @NonNull List<AgentStopItem> items) {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("plan_id", Math.max(0, planId));
        JsonArray arr = new JsonArray();
        for (AgentStopItem item : items) {
            JsonObject row = new JsonObject();
            row.addProperty("name", item.name.trim());
            row.addProperty("address", item.address.trim());
            if (item.latitude == null) {
                row.add("latitude", com.google.gson.JsonNull.INSTANCE);
            } else {
                row.addProperty("latitude", Double.parseDouble(String.format(Locale.US, "%.6f", item.latitude)));
            }
            if (item.longitude == null) {
                row.add("longitude", com.google.gson.JsonNull.INSTANCE);
            } else {
                row.addProperty("longitude", Double.parseDouble(String.format(Locale.US, "%.6f", item.longitude)));
            }
            arr.add(row);
        }
        root.add("items", arr);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String safeText(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    static String optString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return "";
        try {
            return obj.get(key).getAsString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    @Nullable
    static Double optDouble(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            double v = obj.get(key).getAsDouble();
            return Double.isFinite(v) ? v : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    static Integer optInt(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            return obj.get(key).getAsInt();
        } catch (Exception ignored) {
            return null;
        }
    }

    static boolean optBoolean(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return false;
        try {
            return obj.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }
}
