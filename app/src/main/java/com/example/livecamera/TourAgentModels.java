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
        @NonNull public final String pointId;
        public final int subjectId;
        @NonNull public final String sourceUrl;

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
            this(name, address, description, latitude, longitude, episode, imageUrl,
                    distanceMeters, walkMinutes, statusTag, openHoursStatus, openHoursLabel,
                    workName, stayMinutes, "", 0, "");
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
                int stayMinutes,
                @Nullable String pointId,
                int subjectId,
                @Nullable String sourceUrl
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
            this.pointId = safeText(pointId);
            this.subjectId = Math.max(0, subjectId);
            this.sourceUrl = safeText(sourceUrl);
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
            if (!pointId.isEmpty()) obj.addProperty("point_id", pointId);
            if (subjectId > 0) obj.addProperty("subject_id", subjectId);
            if (!sourceUrl.isEmpty()) obj.addProperty("source_url", sourceUrl);
            return obj;
        }

        /**
         * Draft-safe serialization: never includes image_url or reference image URLs.
         */
        @NonNull
        public JsonObject toDraftJsonObject() {
            JsonObject obj = toJsonObject();
            obj.remove("image_url");
            obj.remove("reference_image_url");
            obj.remove("image");
            return obj;
        }

        /**
         * Route-preview serialization including stay_minutes, subject_id, and point_id without image URLs.
         */
        @NonNull
        public JsonObject toRoutePreviewJsonObject() {
            JsonObject obj = toDraftJsonObject();
            obj.addProperty("stay_minutes", stayMinutes);
            return obj;
        }

        @Nullable
        public static AgentStopItem fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String name = optString(obj, "name");
            if (name.isEmpty()) name = optString(obj, "attraction_name");
            if (name.isEmpty()) return null;
            Integer stay = optInt(obj, "stay_minutes");
            Integer sid = optInt(obj, "subject_id");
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
                    stay == null ? 20 : stay,
                    optString(obj, "point_id"),
                    sid == null ? 0 : sid,
                    optString(obj, "source_url")
            );
        }
    }

    public static final class VisionWorkCandidate {
        @NonNull public final String workName;
        public final int subjectId;
        @NonNull public final String spotName;
        public final boolean verifiedSpotEvidence;
        @NonNull public final String evidenceNote;
        @NonNull public final String sourceUrl;
        @NonNull public final String landmarkRelation;

        public VisionWorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean verifiedSpotEvidence,
                @Nullable String evidenceNote,
                @Nullable String sourceUrl
        ) {
            this(workName, subjectId, spotName, verifiedSpotEvidence, evidenceNote, sourceUrl, "");
        }

        public VisionWorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean verifiedSpotEvidence,
                @Nullable String evidenceNote,
                @Nullable String sourceUrl,
                @Nullable String landmarkRelation
        ) {
            this.workName = safeText(workName);
            this.subjectId = Math.max(0, subjectId);
            this.spotName = safeText(spotName);
            this.verifiedSpotEvidence = verifiedSpotEvidence;
            this.evidenceNote = safeText(evidenceNote);
            this.sourceUrl = safeText(sourceUrl);
            this.landmarkRelation = safeText(landmarkRelation).toLowerCase(Locale.ROOT);
        }

        public boolean hasSubjectId() {
            return subjectId > 0;
        }

        @NonNull
        public PilgrimAssistantStore.WorkCandidate toStoreCandidate() {
            return new PilgrimAssistantStore.WorkCandidate(
                    workName,
                    subjectId,
                    spotName,
                    verifiedSpotEvidence,
                    evidenceNote,
                    sourceUrl,
                    "",
                    landmarkRelation
            );
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("work_name", workName);
            if (subjectId > 0) obj.addProperty("subject_id", subjectId);
            if (!spotName.isEmpty()) obj.addProperty("spot_name", spotName);
            obj.addProperty("verified_spot_evidence", verifiedSpotEvidence);
            if (!evidenceNote.isEmpty()) obj.addProperty("evidence_note", evidenceNote);
            if (!sourceUrl.isEmpty()) obj.addProperty("source_url", sourceUrl);
            if (!landmarkRelation.isEmpty()) obj.addProperty("landmark_relation", landmarkRelation);
            return obj;
        }

        @Nullable
        public static VisionWorkCandidate fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String workName = firstNonEmpty(
                    optString(obj, "work_name"),
                    optString(obj, "name"),
                    optString(obj, "name_cn"),
                    optString(obj, "name_ja")
            );
            if (workName.isEmpty()) return null;
            Integer sid = optInt(obj, "subject_id");
            if (sid == null) sid = optInt(obj, "bangumi_subject_id");
            String source = firstNonEmpty(
                    optString(obj, "source_url"),
                    optString(obj, "landmark_source_url")
            );
            String relation = optString(obj, "landmark_relation");
            boolean verified = obj.has("verified_spot_evidence")
                    ? optBoolean(obj, "verified_spot_evidence")
                    : (!source.isEmpty() || "scene".equalsIgnoreCase(relation));
            return new VisionWorkCandidate(
                    workName,
                    sid == null ? 0 : sid,
                    optString(obj, "spot_name"),
                    verified,
                    optString(obj, "evidence_note"),
                    source,
                    relation
            );
        }

        @Nullable
        public static VisionWorkCandidate fromOrgJson(@Nullable org.json.JSONObject obj) {
            if (obj == null) return null;
            String workName = firstNonEmpty(
                    optOrgString(obj, "work_name"),
                    optOrgString(obj, "name"),
                    optOrgString(obj, "name_cn"),
                    optOrgString(obj, "name_ja")
            );
            if (workName.isEmpty()) return null;
            int sid = optOrgInt(obj, "subject_id", optOrgInt(obj, "bangumi_subject_id", 0));
            String source = firstNonEmpty(
                    optOrgString(obj, "source_url"),
                    optOrgString(obj, "landmark_source_url")
            );
            String relation = optOrgString(obj, "landmark_relation");
            boolean verified = obj.has("verified_spot_evidence") && !obj.isNull("verified_spot_evidence")
                    ? obj.optBoolean("verified_spot_evidence", false)
                    : (!source.isEmpty() || "scene".equalsIgnoreCase(relation));
            return new VisionWorkCandidate(
                    workName,
                    sid,
                    optOrgString(obj, "spot_name"),
                    verified,
                    optOrgString(obj, "evidence_note"),
                    source,
                    relation
            );
        }
    }

    public static final class PersonalCorrection {
        @NonNull public final String workName;
        @NonNull public final String spotName;
        public final int subjectId;
        @NonNull public final String pointId;

        public PersonalCorrection(
                @Nullable String workName,
                @Nullable String spotName,
                int subjectId,
                @Nullable String pointId
        ) {
            this.workName = safeText(workName);
            this.spotName = safeText(spotName);
            this.subjectId = Math.max(0, subjectId);
            this.pointId = safeText(pointId);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            if (!workName.isEmpty()) obj.addProperty("work_name", workName);
            if (!spotName.isEmpty()) obj.addProperty("spot_name", spotName);
            if (subjectId > 0) obj.addProperty("subject_id", subjectId);
            if (!pointId.isEmpty()) obj.addProperty("point_id", pointId);
            return obj;
        }

        @Nullable
        public static PersonalCorrection fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String work = firstNonEmpty(optString(obj, "work_name"), optString(obj, "confirmed_work"));
            String spot = firstNonEmpty(optString(obj, "spot_name"), optString(obj, "confirmed_spot"));
            Integer sid = optInt(obj, "subject_id");
            String pid = firstNonEmpty(optString(obj, "point_id"), optString(obj, "confirmed_point_id"));
            if (work.isEmpty() && spot.isEmpty() && (sid == null || sid <= 0) && pid.isEmpty()) return null;
            return new PersonalCorrection(work, spot, sid == null ? 0 : sid, pid);
        }

        @Nullable
        public static PersonalCorrection fromOrgJson(@Nullable org.json.JSONObject obj) {
            if (obj == null) return null;
            String work = firstNonEmpty(optOrgString(obj, "work_name"), optOrgString(obj, "confirmed_work"));
            String spot = firstNonEmpty(optOrgString(obj, "spot_name"), optOrgString(obj, "confirmed_spot"));
            int sid = optOrgInt(obj, "subject_id", 0);
            String pid = firstNonEmpty(optOrgString(obj, "point_id"), optOrgString(obj, "confirmed_point_id"));
            if (work.isEmpty() && spot.isEmpty() && sid <= 0 && pid.isEmpty()) return null;
            return new PersonalCorrection(work, spot, sid, pid);
        }
    }

    public static final class SceneEvidence {
        @NonNull public final String workStatus;
        @NonNull public final String spotStatus;
        @NonNull public final String sceneStatus;
        @NonNull public final String workName;
        @NonNull public final String workUrl;
        @NonNull public final String releaseDate;
        @NonNull public final String platform;
        @NonNull public final String spotName;
        @NonNull public final String episode;
        @Nullable public final Integer seconds;
        @NonNull public final String imageUrl;
        @NonNull public final String sourceUrl;
        @NonNull public final String note;

        public SceneEvidence(
                @Nullable String workStatus,
                @Nullable String spotStatus,
                @Nullable String sceneStatus,
                @Nullable String workName,
                @Nullable String workUrl,
                @Nullable String releaseDate,
                @Nullable String platform,
                @Nullable String spotName,
                @Nullable String episode,
                @Nullable Integer seconds,
                @Nullable String imageUrl,
                @Nullable String sourceUrl,
                @Nullable String note
        ) {
            this.workStatus = safeText(workStatus).isEmpty() ? "unverified" : safeText(workStatus);
            this.spotStatus = safeText(spotStatus).isEmpty() ? "unverified" : safeText(spotStatus);
            this.sceneStatus = safeText(sceneStatus).isEmpty() ? "unverified" : safeText(sceneStatus);
            this.workName = safeText(workName);
            this.workUrl = safeText(workUrl);
            this.releaseDate = safeText(releaseDate);
            this.platform = safeText(platform);
            this.spotName = safeText(spotName);
            this.episode = safeText(episode);
            this.seconds = seconds != null && seconds >= 0 ? seconds : null;
            this.imageUrl = safeText(imageUrl);
            this.sourceUrl = safeText(sourceUrl);
            this.note = safeText(note);
        }

        public boolean isWorkVerified() {
            return "verified".equals(workStatus);
        }

        public boolean isSpotVerified() {
            return "verified".equals(spotStatus);
        }

        public boolean isSceneVerified() {
            return "verified".equals(sceneStatus);
        }

        @NonNull
        public String formatTimestamp() {
            if (seconds == null || seconds < 0) return "";
            int total = seconds;
            int hours = total / 3600;
            int mins = (total % 3600) / 60;
            int secs = total % 60;
            if (hours > 0) {
                return String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs);
            }
            return String.format(Locale.US, "%02d:%02d", mins, secs);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("work_status", workStatus);
            obj.addProperty("spot_status", spotStatus);
            obj.addProperty("scene_status", sceneStatus);
            if (!workName.isEmpty()) obj.addProperty("work_name", workName);
            if (!workUrl.isEmpty()) obj.addProperty("work_url", workUrl);
            if (!releaseDate.isEmpty()) obj.addProperty("release_date", releaseDate);
            if (!platform.isEmpty()) obj.addProperty("platform", platform);
            if (!spotName.isEmpty()) obj.addProperty("spot_name", spotName);
            if (!episode.isEmpty()) obj.addProperty("episode", episode);
            if (seconds != null) obj.addProperty("seconds", seconds);
            if (!imageUrl.isEmpty()) obj.addProperty("image_url", imageUrl);
            if (!sourceUrl.isEmpty()) obj.addProperty("source_url", sourceUrl);
            if (!note.isEmpty()) obj.addProperty("note", note);
            return obj;
        }

        @Nullable
        public static SceneEvidence fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String ws = optString(obj, "work_status");
            String ss = optString(obj, "spot_status");
            String cs = optString(obj, "scene_status");
            if (ws.isEmpty() && ss.isEmpty() && cs.isEmpty()
                    && optString(obj, "work_name").isEmpty()
                    && optString(obj, "spot_name").isEmpty()) {
                return null;
            }
            Integer secs = optInt(obj, "seconds");
            if (secs == null) secs = optInt(obj, "timestamp_seconds");
            return new SceneEvidence(
                    ws,
                    ss,
                    cs,
                    optString(obj, "work_name"),
                    optString(obj, "work_url"),
                    optString(obj, "release_date"),
                    optString(obj, "platform"),
                    optString(obj, "spot_name"),
                    optString(obj, "episode"),
                    secs,
                    optString(obj, "image_url"),
                    optString(obj, "source_url"),
                    optString(obj, "note")
            );
        }
    }

    public static final class CorrectionResult {
        @NonNull public final String confirmedWork;
        public final int subjectId;
        @NonNull public final String confirmedSpot;
        @NonNull public final String confirmedPointId;
        public final boolean remembered;
        @NonNull public final String reply;
        @NonNull public final String sessionId;
        @NonNull public final String intent;
        @NonNull public final List<AgentCard> cards;
        @NonNull public final List<AgentStopItem> stops;
        @Nullable public final SceneEvidence sceneEvidence;
        @NonNull public final AgentTurnResult refreshedTurn;

        public CorrectionResult(
                @Nullable String confirmedWork,
                int subjectId,
                @Nullable String confirmedSpot,
                @Nullable String confirmedPointId,
                boolean remembered,
                @NonNull AgentTurnResult refreshedTurn,
                @Nullable List<AgentStopItem> stops
        ) {
            this.confirmedWork = safeText(confirmedWork);
            this.subjectId = Math.max(0, subjectId);
            this.confirmedSpot = safeText(confirmedSpot);
            this.confirmedPointId = safeText(confirmedPointId);
            this.remembered = remembered;
            this.refreshedTurn = refreshedTurn;
            this.reply = refreshedTurn.reply;
            this.sessionId = refreshedTurn.sessionId;
            this.intent = refreshedTurn.intent;
            this.cards = refreshedTurn.cards;
            this.sceneEvidence = refreshedTurn.sceneEvidence;
            this.stops = stops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(stops));
        }

        @NonNull
        public static CorrectionResult fromJson(@NonNull JsonObject obj) {
            AgentTurnResult turn = AgentTurnResult.fromJson(obj);
            PersonalCorrection corr = obj.has("correction") && obj.get("correction").isJsonObject()
                    ? PersonalCorrection.fromJson(obj.getAsJsonObject("correction"))
                    : null;
            String work = corr != null ? corr.workName : firstNonEmpty(optString(obj, "confirmed_work"), optString(obj, "work_name"));
            String spot = corr != null ? corr.spotName : firstNonEmpty(optString(obj, "confirmed_spot"), optString(obj, "spot_name"));
            int sid = corr != null ? corr.subjectId : (optInt(obj, "subject_id") == null ? 0 : optInt(obj, "subject_id"));
            String pid = corr != null ? corr.pointId : firstNonEmpty(optString(obj, "confirmed_point_id"), optString(obj, "point_id"));
            boolean remembered = optBoolean(obj, "remembered");

            List<AgentStopItem> collectedStops = new ArrayList<>();
            if (obj.has("stops") && obj.get("stops").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stops")) {
                    if (el.isJsonObject()) {
                        AgentStopItem parsed = AgentStopItem.fromJson(el.getAsJsonObject());
                        if (parsed != null) collectedStops.add(parsed);
                    }
                }
            }
            if (collectedStops.isEmpty()) {
                for (AgentCard card : turn.cards) {
                    if (!card.spots.isEmpty()) {
                        collectedStops.addAll(card.spots);
                    } else if (!card.stops.isEmpty()) {
                        collectedStops.addAll(card.stops);
                    }
                }
            }
            return new CorrectionResult(work, sid, spot, pid, remembered, turn, collectedStops);
        }
    }

    public static final class CloudDraft {
        @NonNull public final String id;
        public final int revision;
        @NonNull public final String title;
        @NonNull public final String confirmedWork;
        public final int subjectId;
        @NonNull public final String confirmedSpot;
        @NonNull public final String confirmedPointId;
        @NonNull public final String commentary;
        @NonNull public final List<AgentStopItem> stops;
        @NonNull public final String updatedAt;

        public CloudDraft(
                @Nullable String id,
                int revision,
                @Nullable String title,
                @Nullable String confirmedWork,
                int subjectId,
                @Nullable String confirmedSpot,
                @Nullable String confirmedPointId,
                @Nullable String commentary,
                @Nullable List<AgentStopItem> stops,
                @Nullable String updatedAt
        ) {
            this.id = safeText(id);
            this.revision = Math.max(0, revision);
            this.title = safeText(title);
            this.confirmedWork = safeText(confirmedWork);
            this.subjectId = Math.max(0, subjectId);
            this.confirmedSpot = safeText(confirmedSpot);
            this.confirmedPointId = safeText(confirmedPointId);
            this.commentary = safeText(commentary);
            this.stops = stops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(stops));
            this.updatedAt = safeText(updatedAt);
        }

        /**
         * Serializes draft payload for POST / PUT /api/app/agent/drafts.
         * Never includes image_url or reference image URLs anywhere in the JSON.
         */
        @NonNull
        public JsonObject toWriteJsonObject(@Nullable Integer expectedRevision) {
            JsonObject obj = new JsonObject();
            if (expectedRevision != null && expectedRevision > 0) {
                obj.addProperty("revision", expectedRevision);
            }
            obj.addProperty("title", title.isEmpty() ? "巡礼草稿" : title);
            if (!confirmedWork.isEmpty()) obj.addProperty("confirmed_work", confirmedWork);
            if (subjectId > 0) obj.addProperty("subject_id", subjectId);
            if (!confirmedSpot.isEmpty()) obj.addProperty("confirmed_spot", confirmedSpot);
            if (!confirmedPointId.isEmpty()) obj.addProperty("confirmed_point_id", confirmedPointId);
            if (!commentary.isEmpty()) obj.addProperty("commentary", commentary);
            JsonArray stopsArr = new JsonArray();
            for (AgentStopItem stop : stops) {
                if (stop != null) stopsArr.add(stop.toDraftJsonObject());
            }
            obj.add("stops", stopsArr);
            return obj;
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = toWriteJsonObject(revision > 0 ? revision : null);
            if (!id.isEmpty()) obj.addProperty("id", id);
            if (!updatedAt.isEmpty()) obj.addProperty("updated_at", updatedAt);
            return obj;
        }

        @Nullable
        public static CloudDraft fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            List<AgentStopItem> stops = new ArrayList<>();
            if (obj.has("stops") && obj.get("stops").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stops")) {
                    if (el.isJsonObject()) {
                        AgentStopItem parsed = AgentStopItem.fromJson(el.getAsJsonObject());
                        if (parsed != null) stops.add(parsed);
                    }
                }
            }
            Integer rev = optInt(obj, "revision");
            Integer sid = optInt(obj, "subject_id");
            return new CloudDraft(
                    optString(obj, "id"),
                    rev == null ? 0 : rev,
                    optString(obj, "title"),
                    optString(obj, "confirmed_work"),
                    sid == null ? 0 : sid,
                    optString(obj, "confirmed_spot"),
                    optString(obj, "confirmed_point_id"),
                    optString(obj, "commentary"),
                    stops,
                    optString(obj, "updated_at")
            );
        }
    }

    public static final class DraftMergeSelection {
        @NonNull public final String draftId;
        public final int revision;
        @NonNull public final List<String> stopNames;

        public DraftMergeSelection(
                @NonNull String draftId,
                int revision,
                @Nullable List<String> stopNames
        ) {
            this.draftId = safeText(draftId);
            this.revision = Math.max(0, revision);
            List<String> clean = new ArrayList<>();
            if (stopNames != null) {
                for (String s : stopNames) {
                    String trimmed = safeText(s);
                    if (!trimmed.isEmpty()) clean.add(trimmed);
                }
            }
            this.stopNames = Collections.unmodifiableList(clean);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("draft_id", draftId);
            obj.addProperty("revision", revision);
            JsonArray arr = new JsonArray();
            for (String name : stopNames) arr.add(name);
            obj.add("stop_names", arr);
            return obj;
        }

        @Nullable
        public static DraftMergeSelection fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String id = optString(obj, "draft_id");
            Integer rev = optInt(obj, "revision");
            if (id.isEmpty()) return null;
            List<String> names = new ArrayList<>();
            if (obj.has("stop_names") && obj.get("stop_names").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stop_names")) {
                    if (el.isJsonPrimitive()) {
                        String n = safeText(el.getAsString());
                        if (!n.isEmpty()) names.add(n);
                    }
                }
            }
            return new DraftMergeSelection(id, rev == null ? 0 : rev, names);
        }
    }

    public static final class GeoCoordinate {
        public final double latitude;
        public final double longitude;

        public GeoCoordinate(double latitude, double longitude) {
            this.latitude = latitude;
            this.longitude = longitude;
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("latitude", latitude);
            obj.addProperty("longitude", longitude);
            return obj;
        }

        @Nullable
        public static GeoCoordinate fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            Double lat = optDouble(obj, "latitude");
            Double lng = optDouble(obj, "longitude");
            if (lat == null || lng == null) return null;
            return new GeoCoordinate(lat, lng);
        }
    }

    public static final class RoutePreviewRequest {
        public static final String START_KIND_CONFIRMED_SPOT = "confirmed_spot";
        public static final String START_KIND_CURRENT_LOCATION = "current_location";

        @NonNull public final GeoCoordinate start;
        @NonNull public final String startKind;
        public final boolean useCurrentLocation;
        @NonNull public final String departAt;
        @Nullable public final String returnBy;
        @Nullable public final GeoCoordinate returnTo;
        @NonNull public final List<AgentStopItem> stops;
        @NonNull public final List<String> includeUnverifiedNames;

        public RoutePreviewRequest(
                @NonNull GeoCoordinate start,
                @NonNull String startKind,
                boolean useCurrentLocation,
                @NonNull String departAt,
                @Nullable String returnBy,
                @Nullable GeoCoordinate returnTo,
                @NonNull List<AgentStopItem> stops,
                @Nullable List<String> includeUnverifiedNames
        ) {
            this.start = start;
            this.startKind = START_KIND_CURRENT_LOCATION.equals(safeText(startKind))
                    ? START_KIND_CURRENT_LOCATION
                    : START_KIND_CONFIRMED_SPOT;
            this.useCurrentLocation = useCurrentLocation;
            this.departAt = safeText(departAt);
            String rb = safeText(returnBy);
            this.returnBy = rb.isEmpty() ? null : rb;
            this.returnTo = returnTo;
            this.stops = Collections.unmodifiableList(new ArrayList<>(stops));
            List<String> included = new ArrayList<>();
            if (includeUnverifiedNames != null) {
                for (String n : includeUnverifiedNames) {
                    String clean = safeText(n);
                    if (!clean.isEmpty()) included.add(clean);
                }
            }
            this.includeUnverifiedNames = Collections.unmodifiableList(included);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.add("start", start.toJsonObject());
            obj.addProperty("start_kind", startKind);
            if (START_KIND_CURRENT_LOCATION.equals(startKind) || useCurrentLocation) {
                obj.addProperty("use_current_location", useCurrentLocation);
            }
            obj.addProperty("depart_at", departAt);
            if (returnBy != null && !returnBy.isEmpty()) {
                obj.addProperty("return_by", returnBy);
            }
            if (returnTo != null) {
                obj.add("return_to", returnTo.toJsonObject());
            }
            JsonArray stopsArr = new JsonArray();
            for (AgentStopItem stop : stops) {
                if (stop != null) stopsArr.add(stop.toRoutePreviewJsonObject());
            }
            obj.add("stops", stopsArr);
            if (!includeUnverifiedNames.isEmpty()) {
                JsonArray incArr = new JsonArray();
                for (String name : includeUnverifiedNames) incArr.add(name);
                obj.add("include_unverified_names", incArr);
            }
            return obj;
        }
    }

    public static final class RoutePreviewResult {
        public static final String STATUS_SCHEDULED = "scheduled";
        public static final String STATUS_NAVIGATION_UNAVAILABLE = "navigation_unavailable";
        public static final String STATUS_NO_ELIGIBLE_STOPS = "no_eligible_stops";
        public static final String STATUS_OPENING_HOURS_CONFLICT = "opening_hours_conflict";
        public static final String STATUS_RETURN_CONFLICT = "return_conflict";

        public static final class ScheduledStop {
            @NonNull public final AgentStopItem stop;
            @NonNull public final String arriveAt;
            @NonNull public final String departAt;
            @NonNull public final String openHoursStatus;
            @NonNull public final String openHoursLabel;
            @NonNull public final String openingSourceUrl;
            @NonNull public final String risk;

            public ScheduledStop(
                    @NonNull AgentStopItem stop,
                    @Nullable String arriveAt,
                    @Nullable String departAt,
                    @Nullable String openHoursStatus,
                    @Nullable String openHoursLabel,
                    @Nullable String openingSourceUrl,
                    @Nullable String risk
            ) {
                this.stop = stop;
                this.arriveAt = safeText(arriveAt);
                this.departAt = safeText(departAt);
                String hrs = safeText(openHoursStatus);
                this.openHoursStatus = hrs.isEmpty() ? stop.openHoursStatus : hrs;
                String lbl = safeText(openHoursLabel);
                this.openHoursLabel = lbl.isEmpty() ? stop.openHoursLabel : lbl;
                this.openingSourceUrl = safeText(openingSourceUrl);
                this.risk = safeText(risk);
            }

            @Nullable
            public static ScheduledStop fromJson(@Nullable JsonObject obj) {
                if (obj == null) return null;
                AgentStopItem stop = AgentStopItem.fromJson(obj);
                if (stop == null) return null;
                return new ScheduledStop(
                        stop,
                        optString(obj, "arrive_at"),
                        optString(obj, "depart_at"),
                        optString(obj, "open_hours_status"),
                        optString(obj, "open_hours_label"),
                        optString(obj, "opening_source_url"),
                        optString(obj, "risk")
                );
            }
        }

        public static final class AlternativeStop {
            @NonNull public final AgentStopItem stop;
            @NonNull public final String reason;
            @NonNull public final String openHoursStatus;
            @NonNull public final String openHoursLabel;

            public AlternativeStop(
                    @NonNull AgentStopItem stop,
                    @Nullable String reason,
                    @Nullable String openHoursStatus,
                    @Nullable String openHoursLabel
            ) {
                this.stop = stop;
                this.reason = safeText(reason);
                String hrs = safeText(openHoursStatus);
                this.openHoursStatus = hrs.isEmpty() ? stop.openHoursStatus : hrs;
                String lbl = safeText(openHoursLabel);
                this.openHoursLabel = lbl.isEmpty() ? stop.openHoursLabel : lbl;
            }

            @Nullable
            public static AlternativeStop fromJson(@Nullable JsonObject obj) {
                if (obj == null) return null;
                AgentStopItem stop = AgentStopItem.fromJson(obj);
                if (stop == null) return null;
                return new AlternativeStop(
                        stop,
                        optString(obj, "reason"),
                        optString(obj, "open_hours_status"),
                        optString(obj, "open_hours_label")
                );
            }
        }

        public static final class DropSuggestion {
            @NonNull public final String stopName;
            public final int savedMinutes;
            @NonNull public final String estimatedEndAt;
            public final boolean satisfiesReturn;

            public DropSuggestion(
                    @NonNull String stopName,
                    int savedMinutes,
                    @Nullable String estimatedEndAt,
                    boolean satisfiesReturn
            ) {
                this.stopName = safeText(stopName);
                this.savedMinutes = Math.max(0, savedMinutes);
                this.estimatedEndAt = safeText(estimatedEndAt);
                this.satisfiesReturn = satisfiesReturn;
            }

            @Nullable
            public static DropSuggestion fromJson(@Nullable JsonObject obj) {
                if (obj == null) return null;
                String name = firstNonEmpty(optString(obj, "name"), optString(obj, "stop_name"));
                if (name.isEmpty()) return null;
                Integer saved = optInt(obj, "saves_minutes");
                if (saved == null) saved = optInt(obj, "saved_minutes");
                boolean meets = obj.has("meets_return_by")
                        ? optBoolean(obj, "meets_return_by")
                        : optBoolean(obj, "satisfies_return");
                return new DropSuggestion(
                        name,
                        saved == null ? 0 : saved,
                        optString(obj, "estimated_end_at"),
                        meets
                );
            }
        }

        @NonNull public final String status;
        @NonNull public final String navigationSource;
        @NonNull public final List<ScheduledStop> stops;
        @NonNull public final List<AlternativeStop> alternatives;
        @NonNull public final String estimatedEndAt;
        @Nullable public final DropSuggestion dropSuggestion;

        public RoutePreviewResult(
                @NonNull String status,
                @Nullable String navigationSource,
                @Nullable List<ScheduledStop> stops,
                @Nullable List<AlternativeStop> alternatives,
                @Nullable String estimatedEndAt,
                @Nullable DropSuggestion dropSuggestion
        ) {
            this.status = safeText(status);
            this.navigationSource = safeText(navigationSource);
            this.stops = stops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(stops));
            this.alternatives = alternatives == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(alternatives));
            this.estimatedEndAt = safeText(estimatedEndAt);
            this.dropSuggestion = dropSuggestion;
        }

        @NonNull
        public static RoutePreviewResult fromJson(@NonNull JsonObject obj) {
            List<ScheduledStop> scheduled = new ArrayList<>();
            if (obj.has("stops") && obj.get("stops").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stops")) {
                    if (el.isJsonObject()) {
                        ScheduledStop parsed = ScheduledStop.fromJson(el.getAsJsonObject());
                        if (parsed != null) scheduled.add(parsed);
                    }
                }
            }
            List<AlternativeStop> alts = new ArrayList<>();
            if (obj.has("alternatives") && obj.get("alternatives").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("alternatives")) {
                    if (el.isJsonObject()) {
                        AlternativeStop parsed = AlternativeStop.fromJson(el.getAsJsonObject());
                        if (parsed != null) alts.add(parsed);
                    }
                }
            }
            DropSuggestion drop = obj.has("drop_suggestion") && obj.get("drop_suggestion").isJsonObject()
                    ? DropSuggestion.fromJson(obj.getAsJsonObject("drop_suggestion"))
                    : null;
            return new RoutePreviewResult(
                    optString(obj, "status"),
                    optString(obj, "navigation_source"),
                    scheduled,
                    alts,
                    optString(obj, "estimated_end_at"),
                    drop
            );
        }
    }

    public static final class OrderedStopRef {
        public final int id;
        @NonNull public final String name;

        public OrderedStopRef(int id, @Nullable String name) {
            this.id = Math.max(0, id);
            this.name = safeText(name);
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", id);
            obj.addProperty("name", name);
            return obj;
        }

        @Nullable
        public static OrderedStopRef fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            Integer id = optInt(obj, "id");
            String name = optString(obj, "name");
            if (id == null && name.isEmpty()) return null;
            return new OrderedStopRef(id == null ? 0 : id, name);
        }
    }

    public static final class ActionPrepareResult {
        @NonNull public final String id;
        @NonNull public final String proposalId;
        @NonNull public final String proposalHash;
        @NonNull public final String actionType;
        @NonNull public final String title;
        @NonNull public final String subtitle;
        @NonNull public final String status;
        public final int targetPlanId;
        @NonNull public final String targetPlanName;
        @NonNull public final String destinationName;
        @NonNull public final String expiresAt;
        public final int skippedCount;
        public final boolean requiresLogin;
        @NonNull public final String confirmLabel;
        @NonNull public final String cancelLabel;
        @NonNull public final List<AgentStopItem> items;
        @NonNull public final List<OrderedStopRef> previousOrder;
        @NonNull public final List<OrderedStopRef> proposedOrder;

        public ActionPrepareResult(
                @Nullable String id,
                @Nullable String proposalId,
                @Nullable String proposalHash,
                @Nullable String actionType,
                @Nullable String title,
                @Nullable String subtitle,
                @Nullable String status,
                int targetPlanId,
                @Nullable String targetPlanName,
                @Nullable String destinationName,
                @Nullable String expiresAt,
                int skippedCount,
                boolean requiresLogin,
                @Nullable String confirmLabel,
                @Nullable String cancelLabel,
                @Nullable List<AgentStopItem> items,
                @Nullable List<OrderedStopRef> previousOrder,
                @Nullable List<OrderedStopRef> proposedOrder
        ) {
            this.id = safeText(id);
            this.proposalId = safeText(proposalId);
            this.proposalHash = safeText(proposalHash);
            this.actionType = safeText(actionType);
            this.title = safeText(title);
            this.subtitle = safeText(subtitle);
            this.status = safeText(status).isEmpty() ? "pending_confirmation" : safeText(status);
            this.targetPlanId = Math.max(0, targetPlanId);
            this.targetPlanName = safeText(targetPlanName);
            this.destinationName = safeText(destinationName);
            this.expiresAt = safeText(expiresAt);
            this.skippedCount = Math.max(0, skippedCount);
            this.requiresLogin = requiresLogin;
            this.confirmLabel = safeText(confirmLabel).isEmpty() ? "确认写入行程" : safeText(confirmLabel);
            this.cancelLabel = safeText(cancelLabel).isEmpty() ? "暂不写入" : safeText(cancelLabel);
            this.items = items == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(items));
            this.previousOrder = previousOrder == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(previousOrder));
            this.proposedOrder = proposedOrder == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(proposedOrder));
        }

        @NonNull
        public AgentCard toAgentCard() {
            return new AgentCard(
                    "action_proposal",
                    id,
                    proposalId,
                    proposalHash,
                    actionType,
                    title,
                    subtitle,
                    status,
                    targetPlanId,
                    targetPlanName,
                    requiresLogin,
                    confirmLabel,
                    cancelLabel,
                    null,
                    null,
                    items,
                    "",
                    "",
                    destinationName,
                    expiresAt,
                    skippedCount,
                    previousOrder,
                    proposedOrder
            );
        }

        @NonNull
        public static ActionPrepareResult fromJson(@NonNull JsonObject obj) {
            Integer targetId = optInt(obj, "target_plan_id");
            Integer skipped = optInt(obj, "skipped_count");
            List<AgentStopItem> items = new ArrayList<>();
            if (obj.has("items") && obj.get("items").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("items")) {
                    if (el.isJsonObject()) {
                        AgentStopItem parsed = AgentStopItem.fromJson(el.getAsJsonObject());
                        if (parsed != null) items.add(parsed);
                    }
                }
            }
            return new ActionPrepareResult(
                    optString(obj, "id"),
                    optString(obj, "proposal_id"),
                    optString(obj, "proposal_hash"),
                    optString(obj, "action_type"),
                    optString(obj, "title"),
                    optString(obj, "subtitle"),
                    optString(obj, "status"),
                    targetId == null ? 0 : targetId,
                    firstNonEmpty(
                            optString(obj, "target_plan_title"),
                            optString(obj, "target_plan_name"),
                            optString(obj, "plan_name")
                    ),
                    optString(obj, "destination_name"),
                    optString(obj, "expires_at"),
                    skipped == null ? 0 : skipped,
                    optBoolean(obj, "requires_login"),
                    optString(obj, "confirm_label"),
                    optString(obj, "cancel_label"),
                    items,
                    parseOrderedStopRefs(obj, "previous_order"),
                    parseOrderedStopRefs(obj, "proposed_order")
            );
        }
    }

    public static final class ActionConfirmReceipt {
        @NonNull public final String proposalId;
        @NonNull public final String status;
        public final int planId;
        @NonNull public final String planName;
        public final int addedCount;
        public final int skippedCount;
        @NonNull public final List<OrderedStopRef> addedItems;
        @NonNull public final List<Integer> reorderedStopIds;
        @NonNull public final String summary;

        public ActionConfirmReceipt(
                @Nullable String proposalId,
                @Nullable String status,
                int planId,
                @Nullable String planName,
                int addedCount,
                int skippedCount,
                @Nullable List<OrderedStopRef> addedItems,
                @Nullable List<Integer> reorderedStopIds,
                @Nullable String summary
        ) {
            this.proposalId = safeText(proposalId);
            this.status = safeText(status).isEmpty() ? "confirmed" : safeText(status);
            this.planId = Math.max(0, planId);
            this.planName = safeText(planName);
            this.addedCount = Math.max(0, addedCount);
            this.skippedCount = Math.max(0, skippedCount);
            this.addedItems = addedItems == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(addedItems));
            this.reorderedStopIds = reorderedStopIds == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(reorderedStopIds));
            this.summary = safeText(summary);
        }

        @NonNull
        public AgentActionConfirmResult toLegacyConfirmResult() {
            return new AgentActionConfirmResult(
                    proposalId,
                    status,
                    planId,
                    planName,
                    addedCount,
                    skippedCount,
                    summary,
                    addedItems,
                    reorderedStopIds
            );
        }

        @NonNull
        public static ActionConfirmReceipt fromJson(@NonNull JsonObject data, @Nullable String envelopeMessage) {
            Integer planId = optInt(data, "plan_id");
            Integer addedCount = optInt(data, "added_count");
            Integer skippedCount = optInt(data, "skipped_count");
            List<OrderedStopRef> addedItems = parseOrderedStopRefs(data, "added_items");
            List<Integer> reordered = new ArrayList<>();
            if (data.has("reordered_stop_ids") && data.get("reordered_stop_ids").isJsonArray()) {
                for (JsonElement el : data.getAsJsonArray("reordered_stop_ids")) {
                    if (el.isJsonPrimitive()) {
                        try {
                            reordered.add(el.getAsInt());
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            String summary = firstNonEmpty(
                    optString(data, "summary"),
                    safeText(envelopeMessage),
                    "行程已确认"
            );
            return new ActionConfirmReceipt(
                    optString(data, "proposal_id"),
                    optString(data, "status"),
                    planId == null ? 0 : planId,
                    optString(data, "plan_name"),
                    addedCount == null ? addedItems.size() : addedCount,
                    skippedCount == null ? 0 : skippedCount,
                    addedItems,
                    reordered,
                    summary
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
        @NonNull public final String imageFingerprint;
        @NonNull public final String pointId;
        @NonNull public final List<VisionWorkCandidate> verifiedWorkCandidates;
        @Nullable public final SceneEvidence sceneEvidence;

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
                    visionModelLabel,
                    visionFallbackUsed,
                    visionFallbackReason,
                    spotConfirmed,
                    workCandidates,
                    "",
                    "",
                    null,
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
                @Nullable List<PilgrimAssistantStore.WorkCandidate> workCandidates,
                @Nullable String imageFingerprint,
                @Nullable String pointId,
                @Nullable List<VisionWorkCandidate> verifiedWorkCandidates,
                @Nullable SceneEvidence sceneEvidence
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
            this.imageFingerprint = safeText(imageFingerprint);
            this.pointId = safeText(pointId);
            this.verifiedWorkCandidates = verifiedWorkCandidates == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(verifiedWorkCandidates));
            this.sceneEvidence = sceneEvidence;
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
                    workCandidates,
                    imageFingerprint,
                    pointId,
                    verifiedWorkCandidates,
                    sceneEvidence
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
                    workCandidates,
                    imageFingerprint,
                    pointId,
                    verifiedWorkCandidates,
                    sceneEvidence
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
                    newWorkCandidates,
                    imageFingerprint,
                    pointId,
                    verifiedWorkCandidates,
                    sceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withImageFingerprint(@Nullable String newImageFingerprint) {
            return new AgentContextSnapshot(
                    sourceScreen, animeName, subjectId, locationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, spotConfirmed, workCandidates,
                    newImageFingerprint, pointId, verifiedWorkCandidates, sceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withPointId(@Nullable String newPointId) {
            return new AgentContextSnapshot(
                    sourceScreen, animeName, subjectId, locationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, spotConfirmed, workCandidates,
                    imageFingerprint, newPointId, verifiedWorkCandidates, sceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withSpotConfirmed(boolean newSpotConfirmed, @Nullable String newPointId) {
            return new AgentContextSnapshot(
                    sourceScreen, animeName, subjectId, locationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, newSpotConfirmed, workCandidates,
                    imageFingerprint, newPointId != null ? newPointId : pointId, verifiedWorkCandidates, sceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withVerifiedWorkCandidates(
                @Nullable List<VisionWorkCandidate> newVerifiedWorkCandidates
        ) {
            return new AgentContextSnapshot(
                    sourceScreen, animeName, subjectId, locationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, spotConfirmed, workCandidates,
                    imageFingerprint, pointId, newVerifiedWorkCandidates, sceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withSceneEvidence(@Nullable SceneEvidence newSceneEvidence) {
            return new AgentContextSnapshot(
                    sourceScreen, animeName, subjectId, locationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, spotConfirmed, workCandidates,
                    imageFingerprint, pointId, verifiedWorkCandidates, newSceneEvidence
            );
        }

        @NonNull
        public AgentContextSnapshot withCorrection(
                @Nullable String newAnimeName,
                int newSubjectId,
                @Nullable String newLocationName,
                @Nullable String newPointId,
                boolean newSpotConfirmed,
                @Nullable SceneEvidence newSceneEvidence
        ) {
            return new AgentContextSnapshot(
                    sourceScreen, newAnimeName, newSubjectId, newLocationName, address, latitude, longitude,
                    travelPlanId, travelPlanTitle, existingStops, diaryEntries, initialPrompt, initialIntent,
                    visionModelLabel, visionFallbackUsed, visionFallbackReason, newSpotConfirmed, workCandidates,
                    imageFingerprint, newPointId, verifiedWorkCandidates, newSceneEvidence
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
            obj.addProperty("spot_confirmed", spotConfirmed);
            if (!imageFingerprint.isEmpty()) obj.addProperty("image_fingerprint", imageFingerprint);
            if (!pointId.isEmpty()) obj.addProperty("point_id", pointId);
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
            if (!verifiedWorkCandidates.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (VisionWorkCandidate candidate : verifiedWorkCandidates) {
                    if (candidate != null) arr.add(candidate.toJsonObject());
                }
                obj.add("verified_work_candidates", arr);
            }
            if (sceneEvidence != null) {
                obj.add("scene_evidence", sceneEvidence.toJsonObject());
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
                List<VisionWorkCandidate> verifiedCandidates = new ArrayList<>();
                if (obj.has("verified_work_candidates") && obj.get("verified_work_candidates").isJsonArray()) {
                    for (JsonElement item : obj.getAsJsonArray("verified_work_candidates")) {
                        if (item.isJsonObject()) {
                            VisionWorkCandidate parsed = VisionWorkCandidate.fromJson(item.getAsJsonObject());
                            if (parsed != null) verifiedCandidates.add(parsed);
                        }
                    }
                }
                SceneEvidence evidence = obj.has("scene_evidence") && obj.get("scene_evidence").isJsonObject()
                        ? SceneEvidence.fromJson(obj.getAsJsonObject("scene_evidence"))
                        : null;
                Integer sub = optInt(obj, "subject_id");
                Integer plan = optInt(obj, "travel_plan_id");
                String pid = firstNonEmpty(optString(obj, "point_id"), optString(obj, "confirmed_point_id"));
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
                        candidates,
                        optString(obj, "image_fingerprint"),
                        pid,
                        verifiedCandidates,
                        evidence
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
        @NonNull public final String destinationName;
        @NonNull public final String expiresAt;
        public final int skippedCount;
        @NonNull public final List<OrderedStopRef> previousOrder;
        @NonNull public final List<OrderedStopRef> proposedOrder;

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
            this(
                    type, id, proposalId, proposalHash, actionType, title, subtitle, status,
                    targetPlanId, targetPlanTitle, requiresLogin, confirmLabel, cancelLabel,
                    spots, stops, items, phase, summary, "", "", 0, null, null
            );
        }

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
                @Nullable String summary,
                @Nullable String destinationName,
                @Nullable String expiresAt,
                int skippedCount,
                @Nullable List<OrderedStopRef> previousOrder,
                @Nullable List<OrderedStopRef> proposedOrder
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
            this.destinationName = safeText(destinationName);
            this.expiresAt = safeText(expiresAt);
            this.skippedCount = Math.max(0, skippedCount);
            this.previousOrder = previousOrder == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(previousOrder));
            this.proposedOrder = proposedOrder == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(proposedOrder));
        }

        @Nullable
        public ActionPrepareResult toActionPrepareResult() {
            if (!"action_proposal".equals(type) || proposalId.isEmpty()) return null;
            return new ActionPrepareResult(
                    id,
                    proposalId,
                    proposalHash,
                    actionType,
                    title,
                    subtitle,
                    status,
                    targetPlanId,
                    targetPlanTitle,
                    destinationName,
                    expiresAt,
                    skippedCount,
                    requiresLogin,
                    confirmLabel,
                    cancelLabel,
                    items,
                    previousOrder,
                    proposedOrder
            );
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
            if (!destinationName.isEmpty()) obj.addProperty("destination_name", destinationName);
            if (!expiresAt.isEmpty()) obj.addProperty("expires_at", expiresAt);
            if (skippedCount > 0) obj.addProperty("skipped_count", skippedCount);
            if (!previousOrder.isEmpty()) obj.add("previous_order", toOrderArray(previousOrder));
            if (!proposedOrder.isEmpty()) obj.add("proposed_order", toOrderArray(proposedOrder));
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

        @NonNull
        private static JsonArray toOrderArray(@NonNull List<OrderedStopRef> list) {
            JsonArray arr = new JsonArray();
            for (OrderedStopRef ref : list) {
                if (ref != null) arr.add(ref.toJsonObject());
            }
            return arr;
        }

        @Nullable
        public static AgentCard fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String type = optString(obj, "type");
            if (type.isEmpty()) return null;
            Integer targetId = optInt(obj, "target_plan_id");
            Integer skipped = optInt(obj, "skipped_count");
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
                    optString(obj, "summary"),
                    optString(obj, "destination_name"),
                    optString(obj, "expires_at"),
                    skipped == null ? 0 : skipped,
                    parseOrderedStopRefs(obj, "previous_order"),
                    parseOrderedStopRefs(obj, "proposed_order")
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
        @Nullable public final SceneEvidence sceneEvidence;
        @Nullable public final ActionPrepareResult savedProposal;

        public AgentTurnResult(
                @Nullable String sessionId,
                @Nullable String intent,
                @Nullable List<String> stages,
                @Nullable String reply,
                @Nullable List<AgentCard> cards,
                @Nullable String model,
                @Nullable String mode
        ) {
            this(sessionId, intent, stages, reply, cards, model, mode, null, null);
        }

        public AgentTurnResult(
                @Nullable String sessionId,
                @Nullable String intent,
                @Nullable List<String> stages,
                @Nullable String reply,
                @Nullable List<AgentCard> cards,
                @Nullable String model,
                @Nullable String mode,
                @Nullable SceneEvidence sceneEvidence
        ) {
            this(sessionId, intent, stages, reply, cards, model, mode, sceneEvidence, null);
        }

        public AgentTurnResult(
                @Nullable String sessionId,
                @Nullable String intent,
                @Nullable List<String> stages,
                @Nullable String reply,
                @Nullable List<AgentCard> cards,
                @Nullable String model,
                @Nullable String mode,
                @Nullable SceneEvidence sceneEvidence,
                @Nullable ActionPrepareResult savedProposal
        ) {
            this.sessionId = safeText(sessionId);
            this.intent = safeText(intent);
            this.stages = stages == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(stages));
            this.reply = safeText(reply);
            this.cards = cards == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(cards));
            this.model = safeText(model);
            this.mode = safeText(mode);
            this.sceneEvidence = sceneEvidence;
            ActionPrepareResult resolved = savedProposal;
            if (resolved == null) {
                for (AgentCard card : this.cards) {
                    if (card != null && "action_proposal".equals(card.type)
                            && !card.proposalId.isEmpty() && !card.proposalHash.isEmpty()) {
                        resolved = card.toActionPrepareResult();
                        break;
                    }
                }
            }
            this.savedProposal = resolved;
        }

        @Nullable
        public AgentCard findActionProposalCard() {
            for (AgentCard card : cards) {
                if (card != null && "action_proposal".equals(card.type)) {
                    return card;
                }
            }
            return null;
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
            SceneEvidence evidence = obj.has("scene_evidence") && obj.get("scene_evidence").isJsonObject()
                    ? SceneEvidence.fromJson(obj.getAsJsonObject("scene_evidence"))
                    : null;
            ActionPrepareResult explicitProposal = null;
            if (obj.has("action_proposal") && obj.get("action_proposal").isJsonObject()) {
                explicitProposal = ActionPrepareResult.fromJson(obj.getAsJsonObject("action_proposal"));
            } else if (obj.has("proposal") && obj.get("proposal").isJsonObject()) {
                explicitProposal = ActionPrepareResult.fromJson(obj.getAsJsonObject("proposal"));
            }
            return new AgentTurnResult(
                    optString(obj, "session_id"),
                    optString(obj, "intent"),
                    stages,
                    optString(obj, "reply"),
                    cards,
                    optString(obj, "model"),
                    optString(obj, "mode"),
                    evidence,
                    explicitProposal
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
        @NonNull public final List<OrderedStopRef> addedItems;
        @NonNull public final List<Integer> reorderedStopIds;

        public AgentActionConfirmResult(
                @Nullable String proposalId,
                @Nullable String status,
                int planId,
                @Nullable String planName,
                int addedCount,
                int skippedCount,
                @Nullable String message
        ) {
            this(proposalId, status, planId, planName, addedCount, skippedCount, message, null, null);
        }

        public AgentActionConfirmResult(
                @Nullable String proposalId,
                @Nullable String status,
                int planId,
                @Nullable String planName,
                int addedCount,
                int skippedCount,
                @Nullable String message,
                @Nullable List<OrderedStopRef> addedItems,
                @Nullable List<Integer> reorderedStopIds
        ) {
            this.proposalId = safeText(proposalId);
            this.status = safeText(status);
            this.planId = Math.max(0, planId);
            this.planName = safeText(planName);
            this.addedCount = Math.max(0, addedCount);
            this.skippedCount = Math.max(0, skippedCount);
            this.message = safeText(message);
            this.addedItems = addedItems == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(addedItems));
            this.reorderedStopIds = reorderedStopIds == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(reorderedStopIds));
        }
    }

    public static final class AgentChatMessage {
        public final boolean fromUser;
        @NonNull public final String text;
        @NonNull public final List<AgentCard> cards;
        @NonNull public final String mode;

        // Local display metadata. Never include it in the wire history.
        @NonNull final String localBadge;

        public AgentChatMessage(boolean fromUser, @Nullable String text, @Nullable List<AgentCard> cards, @Nullable String mode) {
            this(fromUser, text, cards, mode, "");
        }

        AgentChatMessage(boolean fromUser, String text, List<AgentCard> cards, String mode, String badge) {
            this.localBadge = safeText(badge);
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
        return computeProposalHash(planId, items, null);
    }

    @NonNull
    public static String computeProposalHash(
            int planId,
            @NonNull List<AgentStopItem> items,
            @Nullable List<Integer> reorderIds
    ) {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("plan_id", Math.max(0, planId));
        if (reorderIds != null) {
            JsonArray reorderArr = new JsonArray();
            for (Integer id : reorderIds) {
                if (id != null) reorderArr.add(id);
            }
            root.add("reorder_ids", reorderArr);
        }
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

    @NonNull
    static List<OrderedStopRef> parseOrderedStopRefs(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || !obj.get(key).isJsonArray()) return Collections.emptyList();
        List<OrderedStopRef> list = new ArrayList<>();
        for (JsonElement el : obj.getAsJsonArray(key)) {
            if (el.isJsonObject()) {
                OrderedStopRef ref = OrderedStopRef.fromJson(el.getAsJsonObject());
                if (ref != null) list.add(ref);
            }
        }
        return list;
    }

    @NonNull
    static String firstNonEmpty(@Nullable String... values) {
        if (values != null) {
            for (String v : values) {
                String clean = safeText(v);
                if (!clean.isEmpty()) return clean;
            }
        }
        return "";
    }

    @NonNull
    static String optOrgString(@NonNull org.json.JSONObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.isNull(key)) return "";
        Object val = obj.opt(key);
        return val == null || val == org.json.JSONObject.NULL ? "" : String.valueOf(val).trim();
    }

    static int optOrgInt(@NonNull org.json.JSONObject obj, @NonNull String key, int fallback) {
        if (!obj.has(key) || obj.isNull(key)) return fallback;
        try {
            return obj.getInt(key);
        } catch (Exception ignored) {
            return fallback;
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
