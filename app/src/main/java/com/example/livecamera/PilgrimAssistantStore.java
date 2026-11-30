package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Account-isolated store and pure domain logic for Pilgrimage Assistant v0.1:
 * - Multi-work candidate partitioning (verified primary vs unverified "更多候选")
 * - Layered guide generation state (spoiler-free brief vs user-triggered detailed analysis + unverified beat tag)
 * - Opt-in long-term correction memory (scoped per account)
 * - Per-work editable route drafts (switching works never overwrites prior drafts)
 * - Backup stops for unknown opening hours ("开放时间待确认")
 * - Cross-work merge worthiness check & selective stop merge
 * - Return-deadline conflict advisor (keeps original options, recommends drop + saved minutes)
 * - User-opted "行程中" (in-trip) active risk alerts
 */
public final class PilgrimAssistantStore {

    public static final String PREFS_NAME = "livecamera_pilgrim_v01_store";
    public static final String DEPARTURE_CONFIRMED_SPOT = "confirmed_spot";
    public static final String DEPARTURE_MY_LOCATION = "my_location";

    public static final String HOURS_VERIFIED = "verified";
    public static final String HOURS_UNKNOWN = "unknown";
    public static final String HOURS_CLOSING_SOON = "closing_soon";

    public static final String UNVERIFIED_SCENE_NOTE = "此点位对应的具体桥段待核实";
    public static final String UNKNOWN_HOURS_LABEL = "开放时间待确认";

    private static final Gson GSON = new Gson();
    private final SharedPreferences prefs;

    public PilgrimAssistantStore(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static final class WorkCandidate {
        @NonNull public final String workName;
        public final int subjectId;
        @NonNull public final String spotName;
        public final boolean hasVerifiedSpotEvidence;
        @NonNull public final String evidenceNote;

        public WorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean hasVerifiedSpotEvidence,
                @Nullable String evidenceNote
        ) {
            this.workName = TourAgentModels.safeText(workName);
            this.subjectId = Math.max(0, subjectId);
            this.spotName = TourAgentModels.safeText(spotName);
            this.hasVerifiedSpotEvidence = hasVerifiedSpotEvidence;
            this.evidenceNote = TourAgentModels.safeText(evidenceNote);
        }

        @NonNull
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("work_name", workName);
            if (subjectId > 0) o.addProperty("subject_id", subjectId);
            if (!spotName.isEmpty()) o.addProperty("spot_name", spotName);
            o.addProperty("verified_spot_evidence", hasVerifiedSpotEvidence);
            if (!evidenceNote.isEmpty()) o.addProperty("evidence_note", evidenceNote);
            return o;
        }

        @Nullable
        public static WorkCandidate fromJson(@Nullable JsonObject o) {
            if (o == null) return null;
            String name = TourAgentModels.optString(o, "work_name");
            if (name.isEmpty()) name = TourAgentModels.optString(o, "name_cn");
            if (name.isEmpty()) name = TourAgentModels.optString(o, "name");
            if (name.isEmpty()) return null;
            Integer sid = TourAgentModels.optInt(o, "subject_id");
            if (sid == null) sid = TourAgentModels.optInt(o, "bangumi_subject_id");
            boolean verified = o.has("verified_spot_evidence")
                    ? TourAgentModels.optBoolean(o, "verified_spot_evidence")
                    : (sid != null && sid > 0);
            return new WorkCandidate(
                    name,
                    sid == null ? 0 : sid,
                    TourAgentModels.optString(o, "spot_name"),
                    verified,
                    TourAgentModels.optString(o, "evidence_note")
            );
        }
    }

    public static final class CandidatePartition {
        @NonNull public final List<WorkCandidate> primaryVerified;
        @NonNull public final List<WorkCandidate> moreUnverified;

        public CandidatePartition(
                @NonNull List<WorkCandidate> primaryVerified,
                @NonNull List<WorkCandidate> moreUnverified
        ) {
            this.primaryVerified = Collections.unmodifiableList(primaryVerified);
            this.moreUnverified = Collections.unmodifiableList(moreUnverified);
        }
    }

    @NonNull
    public static CandidatePartition partitionCandidates(@Nullable List<WorkCandidate> raw) {
        List<WorkCandidate> primary = new ArrayList<>();
        List<WorkCandidate> more = new ArrayList<>();
        if (raw == null) return new CandidatePartition(primary, more);
        Map<String, WorkCandidate> dedup = new LinkedHashMap<>();
        for (WorkCandidate c : raw) {
            if (c == null || c.workName.isEmpty()) continue;
            String key = c.workName.toLowerCase(Locale.ROOT);
            WorkCandidate existing = dedup.get(key);
            if (existing == null || (!existing.hasVerifiedSpotEvidence && c.hasVerifiedSpotEvidence)) {
                dedup.put(key, c);
            }
        }
        for (WorkCandidate c : dedup.values()) {
            if (c.hasVerifiedSpotEvidence) {
                primary.add(c);
            } else {
                more.add(c);
            }
        }
        return new CandidatePartition(primary, more);
    }

    public static final class GuidePresentation {
        @NonNull public final String workName;
        @NonNull public final String spotName;
        public final boolean spotConfirmed;
        public final boolean hasVerifiedSceneBeat;
        @NonNull public final String briefSpoilerFree;
        @NonNull public final String detailedAnalysis;
        @NonNull public final String sceneCitation;

        public GuidePresentation(
                @NonNull String workName,
                @NonNull String spotName,
                boolean spotConfirmed,
                boolean hasVerifiedSceneBeat,
                @NonNull String briefSpoilerFree,
                @NonNull String detailedAnalysis,
                @NonNull String sceneCitation
        ) {
            this.workName = workName;
            this.spotName = spotName;
            this.spotConfirmed = spotConfirmed;
            this.hasVerifiedSceneBeat = hasVerifiedSceneBeat;
            this.briefSpoilerFree = briefSpoilerFree;
            this.detailedAnalysis = detailedAnalysis;
            this.sceneCitation = sceneCitation;
        }
    }

    /**
     * Builds deterministic layered guide content (spoiler-free brief + opt-in detailed analysis)
     * strictly obeying §2.1 & §2.2 verification and spoiler rules.
     */
    @NonNull
    public static GuidePresentation buildGuidePresentation(
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation
    ) {
        String work = ctx.animeName;
        String spot = ctx.locationName;
        String citation = TourAgentModels.safeText(verifiedEpisodeCitation);
        boolean hasBeat = !citation.isEmpty();

        StringBuilder brief = new StringBuilder();
        if (work.isEmpty()) {
            brief.append("尚未选定关联作品。请先从候选列表选择或手动搜索作品，再为你生成现场导游解说。");
        } else if (!spotConfirmed) {
            brief.append("当前已确认作品《").append(work).append("》，具体取景机位待你确认。\n");
            brief.append("• 现场概览：该区域与《").append(work).append("》圣地巡礼高度相关，建议先在下方核对具体机位，确认后将为你补充实景角度与导航入口。");
        } else {
            brief.append("欢迎来到《").append(work).append("》取景地「").append(spot.isEmpty() ? "当前点位" : spot).append("」。\n");
            brief.append("• 现场看点（无剧透）：留意建筑轮廓、步道透视与天际线比例，推荐站在外侧安全步行道取景同框。");
            if (hasBeat) {
                brief.append("\n• 已核实画面线索：").append(citation);
            } else {
                brief.append("\n• 提示：").append(UNVERIFIED_SCENE_NOTE);
            }
        }

        StringBuilder detail = new StringBuilder();
        if (work.isEmpty()) {
            detail.append("请先选定一部作品后，再生成作品、角色与场景意义的详细解读。");
        } else {
            detail.append("【详细解读 · 《").append(work).append("》】\n");
            detail.append("1. 作品与地标关联：").append(spot.isEmpty() ? "当前巡礼区域" : "「" + spot + "」")
                    .append("在《").append(work).append("》的现实舞台脉络中承担了重要日常或转场氛围，适合结合周边同作机位串联游览。\n");
            if (hasBeat) {
                detail.append("2. 动画桥段与取景意义（已核实）：对应 ").append(citation)
                        .append("，建议比对原片构图中的光影方向与站位高度，可还原角色视角。\n");
            } else {
                detail.append("2. 动画桥段说明：").append(UNVERIFIED_SCENE_NOTE)
                        .append("。当前仅确认作品与地点存在关联，具体集数与分镜时码需后续补充核实。\n");
            }
            detail.append("3. 巡礼拍摄贴士：避开人流高峰并遵守现场拍摄礼仪；若需要顺路逛完同作其他机位，可直接切至「路线草稿」生成可编辑行程。");
        }

        return new GuidePresentation(work, spot, spotConfirmed, hasBeat, brief.toString(), detail.toString(), citation);
    }

    public static final class CorrectionMemory {
        @NonNull public final String locationKey;
        @NonNull public final String correctedWork;
        @NonNull public final String correctedSpot;
        @NonNull public final String savedAtIso;

        public CorrectionMemory(
                @NonNull String locationKey,
                @NonNull String correctedWork,
                @NonNull String correctedSpot,
                @NonNull String savedAtIso
        ) {
            this.locationKey = locationKey;
            this.correctedWork = correctedWork;
            this.correctedSpot = correctedSpot;
            this.savedAtIso = savedAtIso;
        }

        @NonNull
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("location_key", locationKey);
            o.addProperty("corrected_work", correctedWork);
            o.addProperty("corrected_spot", correctedSpot);
            o.addProperty("saved_at", savedAtIso);
            return o;
        }

        @Nullable
        public static CorrectionMemory fromJson(@Nullable JsonObject o) {
            if (o == null) return null;
            String key = TourAgentModels.optString(o, "location_key");
            String work = TourAgentModels.optString(o, "corrected_work");
            if (key.isEmpty() || work.isEmpty()) return null;
            return new CorrectionMemory(
                    key,
                    work,
                    TourAgentModels.optString(o, "corrected_spot"),
                    TourAgentModels.optString(o, "saved_at")
            );
        }
    }

    public static final class WorkRouteDraft {
        @NonNull public final String draftKey;
        @NonNull public final String workName;
        public final int subjectId;
        @NonNull public final String departureMode;
        public final int remainingMinutes;
        @NonNull public final List<TourAgentModels.AgentStopItem> activeStops;
        @NonNull public final List<TourAgentModels.AgentStopItem> backupStops;
        @NonNull public final String updatedAtIso;

        public WorkRouteDraft(
                @NonNull String draftKey,
                @NonNull String workName,
                int subjectId,
                @Nullable String departureMode,
                int remainingMinutes,
                @Nullable List<TourAgentModels.AgentStopItem> activeStops,
                @Nullable List<TourAgentModels.AgentStopItem> backupStops,
                @Nullable String updatedAtIso
        ) {
            this.draftKey = TourAgentModels.safeText(draftKey);
            this.workName = TourAgentModels.safeText(workName);
            this.subjectId = Math.max(0, subjectId);
            this.departureMode = DEPARTURE_MY_LOCATION.equals(departureMode)
                    ? DEPARTURE_MY_LOCATION
                    : DEPARTURE_CONFIRMED_SPOT;
            this.remainingMinutes = Math.max(30, remainingMinutes);
            this.activeStops = activeStops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(activeStops));
            this.backupStops = backupStops == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(backupStops));
            this.updatedAtIso = TourAgentModels.safeText(updatedAtIso).isEmpty()
                    ? nowIsoUtc()
                    : TourAgentModels.safeText(updatedAtIso);
        }

        public int estimateTotalMinutes() {
            int sum = 0;
            for (TourAgentModels.AgentStopItem stop : activeStops) {
                int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
                int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
                sum += walk + stay;
            }
            return sum;
        }

        @NonNull
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("draft_key", draftKey);
            o.addProperty("work_name", workName);
            o.addProperty("subject_id", subjectId);
            o.addProperty("departure_mode", departureMode);
            o.addProperty("remaining_minutes", remainingMinutes);
            o.addProperty("updated_at", updatedAtIso);
            JsonArray act = new JsonArray();
            for (TourAgentModels.AgentStopItem s : activeStops) act.add(s.toJsonObject());
            o.add("active_stops", act);
            JsonArray bak = new JsonArray();
            for (TourAgentModels.AgentStopItem s : backupStops) bak.add(s.toJsonObject());
            o.add("backup_stops", bak);
            return o;
        }

        @Nullable
        public static WorkRouteDraft fromJson(@Nullable JsonObject o) {
            if (o == null) return null;
            String key = TourAgentModels.optString(o, "draft_key");
            String work = TourAgentModels.optString(o, "work_name");
            if (key.isEmpty() || work.isEmpty()) return null;
            Integer sid = TourAgentModels.optInt(o, "subject_id");
            Integer rem = TourAgentModels.optInt(o, "remaining_minutes");
            List<TourAgentModels.AgentStopItem> act = parseStops(o, "active_stops");
            List<TourAgentModels.AgentStopItem> bak = parseStops(o, "backup_stops");
            return new WorkRouteDraft(
                    key,
                    work,
                    sid == null ? 0 : sid,
                    TourAgentModels.optString(o, "departure_mode"),
                    rem == null ? 180 : rem,
                    act,
                    bak,
                    TourAgentModels.optString(o, "updated_at")
            );
        }

        private static List<TourAgentModels.AgentStopItem> parseStops(@NonNull JsonObject o, @NonNull String key) {
            List<TourAgentModels.AgentStopItem> out = new ArrayList<>();
            if (o.has(key) && o.get(key).isJsonArray()) {
                for (JsonElement el : o.getAsJsonArray(key)) {
                    if (el.isJsonObject()) {
                        TourAgentModels.AgentStopItem item = TourAgentModels.AgentStopItem.fromJson(el.getAsJsonObject());
                        if (item != null) out.add(item);
                    }
                }
            }
            return out;
        }
    }

    /**
     * Partitions raw stops so any stop with unknown opening hours goes into backupStops
     * labeled "开放时间待确认" per §2.3.
     */
    @NonNull
    public static WorkRouteDraft buildDraftSeparatingUnknownHours(
            @NonNull String workName,
            int subjectId,
            @Nullable String departureMode,
            int remainingMinutes,
            @NonNull List<TourAgentModels.AgentStopItem> rawStops
    ) {
        List<TourAgentModels.AgentStopItem> active = new ArrayList<>();
        List<TourAgentModels.AgentStopItem> backup = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : rawStops) {
            if (s == null) continue;
            if (HOURS_UNKNOWN.equals(s.openHoursStatus)) {
                backup.add(s);
            } else {
                active.add(s);
            }
        }
        return new WorkRouteDraft(
                draftKeyForWork(workName),
                workName,
                subjectId,
                departureMode,
                remainingMinutes,
                active,
                backup,
                nowIsoUtc()
        );
    }

    public static final class ReturnConflictAdvice {
        public final boolean hasConflict;
        public final int estimatedTotalMinutes;
        public final int remainingMinutes;
        public final int overflowMinutes;
        @Nullable public final TourAgentModels.AgentStopItem recommendedDropStop;
        public final int estimatedSavedMinutes;
        @NonNull public final String reason;

        public ReturnConflictAdvice(
                boolean hasConflict,
                int estimatedTotalMinutes,
                int remainingMinutes,
                int overflowMinutes,
                @Nullable TourAgentModels.AgentStopItem recommendedDropStop,
                int estimatedSavedMinutes,
                @NonNull String reason
        ) {
            this.hasConflict = hasConflict;
            this.estimatedTotalMinutes = estimatedTotalMinutes;
            this.remainingMinutes = remainingMinutes;
            this.overflowMinutes = overflowMinutes;
            this.recommendedDropStop = recommendedDropStop;
            this.estimatedSavedMinutes = estimatedSavedMinutes;
            this.reason = reason;
        }
    }

    /**
     * Evaluates return-time conflict without mutating the user's selected stops (§2.3):
     * recommends dropping the single highest time-cost stop and reports exact minutes saved.
     */
    @NonNull
    public static ReturnConflictAdvice evaluateReturnConflict(@NonNull WorkRouteDraft draft) {
        int total = draft.estimateTotalMinutes();
        int rem = draft.remainingMinutes;
        if (total <= rem || draft.activeStops.size() <= 1) {
            return new ReturnConflictAdvice(false, total, rem, 0, null, 0, "");
        }
        TourAgentModels.AgentStopItem worst = null;
        int worstCost = -1;
        // Prefer keeping the first anchor stop if multiple stops exist
        for (int i = 1; i < draft.activeStops.size(); i++) {
            TourAgentModels.AgentStopItem stop = draft.activeStops.get(i);
            int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
            int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
            int cost = walk + stay;
            if (cost > worstCost) {
                worstCost = cost;
                worst = stop;
            }
        }
        if (worst == null) {
            worst = draft.activeStops.get(draft.activeStops.size() - 1);
            int walk = worst.walkMinutes != null && worst.walkMinutes > 0 ? worst.walkMinutes : 12;
            int stay = worst.stayMinutes > 0 ? worst.stayMinutes : 20;
            worstCost = walk + stay;
        }
        int overflow = total - rem;
        String reason = "当前路线预计耗时 " + total + " 分钟，超出剩余返程时间 " + overflow + " 分钟；优先舍弃「"
                + worst.name + "」可为整条路线节省约 " + worstCost + " 分钟。";
        return new ReturnConflictAdvice(true, total, rem, overflow, worst, worstCost, reason);
    }

    public static final class CrossWorkMergeRecommendation {
        public final boolean worthMerging;
        @NonNull public final WorkRouteDraft draftA;
        @NonNull public final WorkRouteDraft draftB;
        public final int transferMinutes;
        @NonNull public final String summary;

        public CrossWorkMergeRecommendation(
                boolean worthMerging,
                @NonNull WorkRouteDraft draftA,
                @NonNull WorkRouteDraft draftB,
                int transferMinutes,
                @NonNull String summary
        ) {
            this.worthMerging = worthMerging;
            this.draftA = draftA;
            this.draftB = draftB;
            this.transferMinutes = transferMinutes;
            this.summary = summary;
        }
    }

    /**
     * Checks whether two distinct work drafts are close enough to be worth a combined route
     * given transit time and remaining time budget (§2.3).
     */
    @NonNull
    public static CrossWorkMergeRecommendation evaluateCrossWorkMerge(
            @NonNull WorkRouteDraft draftA,
            @NonNull WorkRouteDraft draftB,
            int remainingMinutes
    ) {
        if (draftA.workName.equalsIgnoreCase(draftB.workName)
                || draftA.activeStops.isEmpty() || draftB.activeStops.isEmpty()) {
            return new CrossWorkMergeRecommendation(false, draftA, draftB, 0, "");
        }
        TourAgentModels.AgentStopItem anchorA = draftA.activeStops.get(0);
        TourAgentModels.AgentStopItem anchorB = draftB.activeStops.get(0);
        int transferMin = 20;
        if (anchorA.hasCoordinates() && anchorB.hasCoordinates()) {
            double meters = haversineMeters(anchorA.latitude, anchorA.longitude, anchorB.latitude, anchorB.longitude);
            // Walking <= 2.5km (~80m/min), otherwise urban transit (~350m/min + 8min buffer)
            transferMin = meters <= 2500.0
                    ? Math.max(4, (int) Math.round(meters / 80.0))
                    : Math.max(15, (int) Math.round(meters / 350.0) + 8);
        }
        // Worth merging if inter-work transfer is <= 35 min and leaves >= 60 min for stops
        boolean worth = transferMin <= 35 && (remainingMinutes - transferMin) >= 60;
        String msg = worth
                ? "《" + draftA.workName + "》与《" + draftB.workName + "》两处地点顺路（跨作品移动约 "
                + transferMin + " 分钟），剩余时间充裕，是否从两部作品中勾选机位试排合并路线？"
                : "";
        return new CrossWorkMergeRecommendation(worth, draftA, draftB, transferMin, msg);
    }

    @NonNull
    public static WorkRouteDraft buildMergedDraft(
            @NonNull WorkRouteDraft draftA,
            @NonNull WorkRouteDraft draftB,
            @NonNull Set<String> selectedStopNames,
            int remainingMinutes
    ) {
        List<TourAgentModels.AgentStopItem> chosen = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : draftA.activeStops) {
            if (selectedStopNames.contains(s.name)) chosen.add(s);
        }
        for (TourAgentModels.AgentStopItem s : draftB.activeStops) {
            if (selectedStopNames.contains(s.name)) chosen.add(s);
        }
        String mergedName = draftA.workName + " × " + draftB.workName + " 合并路线";
        return buildDraftSeparatingUnknownHours(
                mergedName,
                draftA.subjectId,
                draftA.departureMode,
                remainingMinutes,
                chosen
        );
    }

    public static final class InTripRiskAlert {
        @NonNull public final String title;
        @NonNull public final String impactSummary;
        @Nullable public final TourAgentModels.AgentStopItem affectedStop;
        @NonNull public final String alternativeLabel;

        public InTripRiskAlert(
                @NonNull String title,
                @NonNull String impactSummary,
                @Nullable TourAgentModels.AgentStopItem affectedStop,
                @NonNull String alternativeLabel
        ) {
            this.title = title;
            this.impactSummary = impactSummary;
            this.affectedStop = affectedStop;
            this.alternativeLabel = alternativeLabel;
        }
    }

    @NonNull
    public static List<InTripRiskAlert> evaluateInTripAlerts(@NonNull WorkRouteDraft draft) {
        List<InTripRiskAlert> alerts = new ArrayList<>();
        for (TourAgentModels.AgentStopItem stop : draft.activeStops) {
            if (HOURS_CLOSING_SOON.equals(stop.openHoursStatus)) {
                int saved = (stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12)
                        + (stop.stayMinutes > 0 ? stop.stayMinutes : 20);
                alerts.add(new InTripRiskAlert(
                        "关门风险提醒：「" + stop.name + "」临近闭馆",
                        "若继续前往可能赶不上入场；跳过该站可提前约 " + saved + " 分钟到达后续站点与返程。",
                        stop,
                        "跳过此站并重排"
                ));
            }
        }
        ReturnConflictAdvice conflict = evaluateReturnConflict(draft);
        if (conflict.hasConflict && conflict.recommendedDropStop != null) {
            alerts.add(new InTripRiskAlert(
                    "返程时间预警：当前行程预计超支 " + conflict.overflowMinutes + " 分钟",
                    conflict.reason,
                    conflict.recommendedDropStop,
                    "按建议舍站并重排"
            ));
        }
        return alerts;
    }

    // ---- Account-Scoped Persistence ----

    @NonNull
    private static String scopeFor(@Nullable String appUserId) {
        String clean = TourAgentModels.safeText(appUserId);
        if (clean.isEmpty()) clean = TourAuthSession.LOCAL_APP_USER_ID;
        return PaDeviceKeyStore.sha256HexPrefix(clean, 16);
    }

    @NonNull
    public static String draftKeyForWork(@NonNull String workName) {
        return PaDeviceKeyStore.sha256HexPrefix(workName.trim().toLowerCase(Locale.ROOT), 12);
    }

    public boolean isInTripModeEnabled(@Nullable String appUserId) {
        return prefs.getBoolean("in_trip_" + scopeFor(appUserId), false);
    }

    public void setInTripModeEnabled(@Nullable String appUserId, boolean enabled) {
        prefs.edit().putBoolean("in_trip_" + scopeFor(appUserId), enabled).apply();
    }

    public void saveDraft(@Nullable String appUserId, @NonNull WorkRouteDraft draft) {
        List<WorkRouteDraft> all = new ArrayList<>(loadDrafts(appUserId));
        all.removeIf(d -> d.draftKey.equals(draft.draftKey));
        all.add(0, draft);
        while (all.size() > 8) all.remove(all.size() - 1);
        JsonArray arr = new JsonArray();
        for (WorkRouteDraft d : all) arr.add(d.toJson());
        prefs.edit().putString("drafts_" + scopeFor(appUserId), GSON.toJson(arr)).apply();
    }

    @NonNull
    public List<WorkRouteDraft> loadDrafts(@Nullable String appUserId) {
        String raw = prefs.getString("drafts_" + scopeFor(appUserId), "");
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        List<WorkRouteDraft> list = new ArrayList<>();
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonObject()) {
                        WorkRouteDraft d = WorkRouteDraft.fromJson(item.getAsJsonObject());
                        if (d != null) list.add(d);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void saveLongTermCorrection(
            @Nullable String appUserId,
            @NonNull String locationKey,
            @NonNull String correctedWork,
            @Nullable String correctedSpot
    ) {
        if (locationKey.trim().isEmpty() || correctedWork.trim().isEmpty()) return;
        List<CorrectionMemory> all = new ArrayList<>(loadCorrections(appUserId));
        String normKey = locationKey.trim().toLowerCase(Locale.ROOT);
        all.removeIf(c -> c.locationKey.equalsIgnoreCase(normKey));
        all.add(0, new CorrectionMemory(normKey, correctedWork.trim(), TourAgentModels.safeText(correctedSpot), nowIsoUtc()));
        while (all.size() > 40) all.remove(all.size() - 1);
        JsonArray arr = new JsonArray();
        for (CorrectionMemory c : all) arr.add(c.toJson());
        prefs.edit().putString("corrections_" + scopeFor(appUserId), GSON.toJson(arr)).apply();
    }

    @Nullable
    public CorrectionMemory findCorrection(@Nullable String appUserId, @Nullable String locationKey) {
        String norm = TourAgentModels.safeText(locationKey).toLowerCase(Locale.ROOT);
        if (norm.isEmpty()) return null;
        for (CorrectionMemory c : loadCorrections(appUserId)) {
            if (c.locationKey.equalsIgnoreCase(norm)) return c;
        }
        return null;
    }

    @NonNull
    public List<CorrectionMemory> loadCorrections(@Nullable String appUserId) {
        String raw = prefs.getString("corrections_" + scopeFor(appUserId), "");
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        List<CorrectionMemory> list = new ArrayList<>();
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonObject()) {
                        CorrectionMemory c = CorrectionMemory.fromJson(item.getAsJsonObject());
                        if (c != null) list.add(c);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    @NonNull
    private static String nowIsoUtc() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }
}
