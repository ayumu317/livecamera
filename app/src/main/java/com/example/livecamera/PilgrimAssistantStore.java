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
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Account-isolated store and pure domain logic for Pilgrimage Assistant v0.1 & Sites integration:
 * - Multi-work candidate partitioning (verified spot evidence vs unverified clues)
 * - Layered guide generation state & SceneEvidence verification summary (work / spot / shot)
 * - Opt-in long-term correction memory & imageFingerprint remember gating
 * - Per-work & cloud-synced editable route drafts (revision tracking, 409 conflict compare, selective merge)
 * - Cloud route preview request/response presentation (5 statuses, backup unknown-hours stops, return conflict)
 * - Formal travel plan prepare/confirm & reorder diff presentation helpers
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
    public static final String BACKUP_UNKNOWN_SECTION_TITLE = "备选站点";
    public static final int MAX_ROUTE_PREVIEW_STOPS = 6;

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
        @NonNull public final String sourceUrl;
        @NonNull public final String pointId;
        @NonNull public final String landmarkRelation;

        public WorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean hasVerifiedSpotEvidence,
                @Nullable String evidenceNote
        ) {
            this(workName, subjectId, spotName, hasVerifiedSpotEvidence, evidenceNote, "", "", "");
        }

        public WorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean hasVerifiedSpotEvidence,
                @Nullable String evidenceNote,
                @Nullable String sourceUrl,
                @Nullable String pointId
        ) {
            this(workName, subjectId, spotName, hasVerifiedSpotEvidence, evidenceNote, sourceUrl, pointId, "");
        }

        public WorkCandidate(
                @NonNull String workName,
                int subjectId,
                @Nullable String spotName,
                boolean hasVerifiedSpotEvidence,
                @Nullable String evidenceNote,
                @Nullable String sourceUrl,
                @Nullable String pointId,
                @Nullable String landmarkRelation
        ) {
            this.workName = TourAgentModels.safeText(workName);
            this.subjectId = Math.max(0, subjectId);
            this.spotName = TourAgentModels.safeText(spotName);
            this.hasVerifiedSpotEvidence = hasVerifiedSpotEvidence;
            this.evidenceNote = TourAgentModels.safeText(evidenceNote);
            this.sourceUrl = TourAgentModels.safeText(sourceUrl);
            this.pointId = TourAgentModels.safeText(pointId);
            this.landmarkRelation = TourAgentModels.safeText(landmarkRelation).toLowerCase(Locale.ROOT);
        }

        @NonNull
        public TourAgentModels.VisionWorkCandidate toVisionCandidate() {
            return new TourAgentModels.VisionWorkCandidate(
                    workName,
                    subjectId,
                    spotName,
                    hasVerifiedSpotEvidence,
                    evidenceNote,
                    sourceUrl,
                    landmarkRelation
            );
        }

        @NonNull
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("work_name", workName);
            if (subjectId > 0) o.addProperty("subject_id", subjectId);
            if (!spotName.isEmpty()) o.addProperty("spot_name", spotName);
            o.addProperty("verified_spot_evidence", hasVerifiedSpotEvidence);
            if (!evidenceNote.isEmpty()) o.addProperty("evidence_note", evidenceNote);
            if (!sourceUrl.isEmpty()) o.addProperty("source_url", sourceUrl);
            if (!pointId.isEmpty()) o.addProperty("point_id", pointId);
            if (!landmarkRelation.isEmpty()) o.addProperty("landmark_relation", landmarkRelation);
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
            String srcUrl = TourAgentModels.firstNonEmpty(
                    TourAgentModels.optString(o, "source_url"),
                    TourAgentModels.optString(o, "landmark_source_url")
            );
            String relation = TourAgentModels.optString(o, "landmark_relation");
            boolean verified = o.has("verified_spot_evidence")
                    ? TourAgentModels.optBoolean(o, "verified_spot_evidence")
                    : (sid != null && sid > 0 && (relation.isEmpty() || "scene".equalsIgnoreCase(relation)));
            return new WorkCandidate(
                    name,
                    sid == null ? 0 : sid,
                    TourAgentModels.optString(o, "spot_name"),
                    verified,
                    TourAgentModels.optString(o, "evidence_note"),
                    srcUrl,
                    TourAgentModels.optString(o, "point_id"),
                    relation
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

    public static final class VisionCandidatePartition {
        @NonNull public final List<TourAgentModels.VisionWorkCandidate> verifiedSources;
        @NonNull public final List<TourAgentModels.VisionWorkCandidate> unverifiedClues;

        public VisionCandidatePartition(
                @NonNull List<TourAgentModels.VisionWorkCandidate> verifiedSources,
                @NonNull List<TourAgentModels.VisionWorkCandidate> unverifiedClues
        ) {
            this.verifiedSources = Collections.unmodifiableList(new ArrayList<>(verifiedSources));
            this.unverifiedClues = Collections.unmodifiableList(new ArrayList<>(unverifiedClues));
        }
    }

    /**
     * Partitions Sites VisionWorkCandidate entries into 已核实取景来源 (verifiedSpotEvidence == true)
     * vs 待核实线索 (verifiedSpotEvidence == false), falling back to local WorkCandidate entries when
     * no vision candidates were attached yet.
     */
    @NonNull
    public static VisionCandidatePartition partitionVisionCandidates(
            @Nullable List<TourAgentModels.VisionWorkCandidate> visionCandidates,
            @Nullable List<WorkCandidate> fallbackCandidates
    ) {
        Map<String, TourAgentModels.VisionWorkCandidate> dedup = new LinkedHashMap<>();
        if (visionCandidates != null && !visionCandidates.isEmpty()) {
            for (TourAgentModels.VisionWorkCandidate vc : visionCandidates) {
                if (vc == null || vc.workName.isEmpty()) continue;
                String key = vc.workName.toLowerCase(Locale.ROOT);
                TourAgentModels.VisionWorkCandidate existing = dedup.get(key);
                if (existing == null
                        || (!existing.verifiedSpotEvidence && vc.verifiedSpotEvidence)
                        || (existing.sourceUrl.isEmpty() && !vc.sourceUrl.isEmpty())) {
                    dedup.put(key, vc);
                }
            }
        }
        if (dedup.isEmpty() && fallbackCandidates != null) {
            for (WorkCandidate fc : fallbackCandidates) {
                if (fc == null || fc.workName.isEmpty()) continue;
                String key = fc.workName.toLowerCase(Locale.ROOT);
                TourAgentModels.VisionWorkCandidate converted = fc.toVisionCandidate();
                TourAgentModels.VisionWorkCandidate existing = dedup.get(key);
                if (existing == null || (!existing.verifiedSpotEvidence && converted.verifiedSpotEvidence)) {
                    dedup.put(key, converted);
                }
            }
        }
        List<TourAgentModels.VisionWorkCandidate> verified = new ArrayList<>();
        List<TourAgentModels.VisionWorkCandidate> unverified = new ArrayList<>();
        for (TourAgentModels.VisionWorkCandidate item : dedup.values()) {
            if (item.verifiedSpotEvidence) {
                verified.add(item);
            } else {
                unverified.add(item);
            }
        }
        verified.sort((a, b) -> Integer.compare(candidatePriorityRank(a), candidatePriorityRank(b)));
        unverified.sort((a, b) -> Integer.compare(candidatePriorityRank(a), candidatePriorityRank(b)));
        return new VisionCandidatePartition(verified, unverified);
    }

    public static int candidatePriorityRank(@NonNull TourAgentModels.VisionWorkCandidate cand) {
        String rel = cand.landmarkRelation;
        if ("scene".equals(rel)) return 0;
        if (cand.verifiedSpotEvidence) return 1;
        if ("pilgrimage".equals(rel)) return 2;
        if ("live".equals(rel) || "collaboration".equals(rel)) return 3;
        if ("web_search".equals(rel)) return 4;
        String note = cand.evidenceNote;
        if (note.contains("取景") && !note.contains("待核实")) return 0;
        if (note.contains("官方联名") || note.contains("官方巡礼")) return 3;
        if (note.contains("联网")) return 4;
        return 5;
    }

    public static boolean isOfficialAssociationCandidate(@NonNull TourAgentModels.VisionWorkCandidate cand) {
        if ("live".equals(cand.landmarkRelation) || "collaboration".equals(cand.landmarkRelation) || "pilgrimage".equals(cand.landmarkRelation)) {
            return true;
        }
        return cand.evidenceNote.contains("官方联名") || cand.evidenceNote.contains("官方巡礼");
    }

    @NonNull
    public static String candidateRelationBadgeLabel(@NonNull TourAgentModels.VisionWorkCandidate cand) {
        if (cand.verifiedSpotEvidence) {
            return "scene".equals(cand.landmarkRelation) ? "已核实取景" : "已核实来源";
        }
        if ("live".equals(cand.landmarkRelation)) return "官方演出";
        if ("collaboration".equals(cand.landmarkRelation) || cand.evidenceNote.contains("官方联名")) {
            return "官方联名或展览";
        }
        if ("pilgrimage".equals(cand.landmarkRelation) || cand.evidenceNote.contains("官方巡礼")) {
            return "官方巡礼关联";
        }
        if ("web_search".equals(cand.landmarkRelation) || cand.evidenceNote.contains("联网")) {
            return "联网线索待核实";
        }
        return "待核实线索";
    }

    /**
     * Strictly gates cloud同图记忆 (remember=true) on explicit user checkbox + non-empty imageFingerprint.
     */
    public static boolean canRememberCorrection(boolean rememberChecked, @Nullable String imageFingerprint) {
        return rememberChecked && imageFingerprint != null && !imageFingerprint.trim().isEmpty();
    }

    /**
     * Resolves outbound chat intent so normal scene/guide queries always submit "ask_scene",
     * while preserving explicit intents such as "explain_detail", "nearby_spots", or "plan_route".
     */
    @NonNull
    public static String resolveOutboundChatIntent(
            @Nullable String explicitIntent,
            @Nullable String userMessage,
            @Nullable TourAgentModels.AgentContextSnapshot ctx
    ) {
        String cleanExplicit = TourAgentModels.safeText(explicitIntent);
        if (!cleanExplicit.isEmpty()) {
            return cleanExplicit;
        }
        String msg = TourAgentModels.safeText(userMessage);
        if (msg.contains("手帐") || msg.contains("日记") || msg.contains("游记") || msg.contains("总结")
                || (ctx != null && "diary".equals(ctx.sourceScreen))) {
            return "summarize_diary";
        }
        if (msg.contains("行程") || msg.contains("路线") || msg.contains("排程") || msg.contains("顺路")
                || (ctx != null && "travel_plan".equals(ctx.sourceScreen))) {
            return "plan_route";
        }
        if (msg.contains("附近") || msg.contains("周边") || msg.contains("同作")) {
            return "nearby_spots";
        }
        if (ctx != null && (!ctx.animeName.isEmpty() || ctx.subjectId > 0 || !ctx.locationName.isEmpty())) {
            return "ask_scene";
        }
        return "free_chat";
    }

    public static final class SceneEvidencePresentation {
        public final boolean workVerified;
        public final boolean spotVerified;
        public final boolean sceneVerified;
        @NonNull public final String workStatusLabel;
        @NonNull public final String spotStatusLabel;
        @NonNull public final String sceneStatusLabel;
        @NonNull public final String episodeLabel;
        @NonNull public final String timestampLabel;
        @NonNull public final String sourceUrl;
        @NonNull public final String workUrl;
        @NonNull public final String noteText;
        @NonNull public final String unverifiedTag;

        public SceneEvidencePresentation(
                boolean workVerified,
                boolean spotVerified,
                boolean sceneVerified,
                @NonNull String workStatusLabel,
                @NonNull String spotStatusLabel,
                @NonNull String sceneStatusLabel,
                @NonNull String episodeLabel,
                @NonNull String timestampLabel,
                @NonNull String sourceUrl,
                @NonNull String workUrl,
                @NonNull String noteText,
                @NonNull String unverifiedTag
        ) {
            this.workVerified = workVerified;
            this.spotVerified = spotVerified;
            this.sceneVerified = sceneVerified;
            this.workStatusLabel = workStatusLabel;
            this.spotStatusLabel = spotStatusLabel;
            this.sceneStatusLabel = sceneStatusLabel;
            this.episodeLabel = episodeLabel;
            this.timestampLabel = timestampLabel;
            this.sourceUrl = sourceUrl;
            this.workUrl = workUrl;
            this.noteText = noteText;
            this.unverifiedTag = unverifiedTag;
        }
    }

    /**
     * Builds structured SceneEvidence verification status across work, spot, and shot/beat.
     * Guarantees UNVERIFIED_SCENE_NOTE ("此点位对应的具体桥段待核实") whenever shot evidence is unverified or offline.
     */
    @NonNull
    public static SceneEvidencePresentation presentSceneEvidence(
            @Nullable TourAgentModels.SceneEvidence evidence,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean spotConfirmed
    ) {
        if (evidence != null) {
            boolean wv = evidence.isWorkVerified();
            boolean sv = evidence.isSpotVerified();
            boolean cv = evidence.isSceneVerified();
            String ep = cv ? evidence.episode : "";
            String ts = cv ? evidence.formatTimestamp() : "";
            String src = cv ? evidence.sourceUrl : "";
            return new SceneEvidencePresentation(
                    wv,
                    sv,
                    cv,
                    wv ? "作品：已核实" : "作品：待核实",
                    sv ? "机位：已核实" : "机位：待核实",
                    cv ? "分镜：已核实" : "分镜：待核实",
                    ep,
                    ts,
                    src,
                    evidence.workUrl,
                    scrubTechnicalJargon(evidence.note),
                    cv ? "" : UNVERIFIED_SCENE_NOTE
            );
        }
        boolean hasWork = ctx != null && (!ctx.animeName.isEmpty() || ctx.subjectId > 0);
        boolean wv = ctx != null && ctx.subjectId > 0;
        boolean sv = spotConfirmed && ctx != null && !ctx.locationName.isEmpty();
        return new SceneEvidencePresentation(
                wv,
                sv,
                false,
                wv ? "作品：已核实" : (hasWork ? "作品：已选定" : "作品：待核实"),
                sv ? "机位：已确认" : "机位：待确认",
                "分镜：待核实",
                "",
                "",
                "",
                "",
                "",
                UNVERIFIED_SCENE_NOTE
        );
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
        if (citation.isEmpty() && ctx.sceneEvidence != null && ctx.sceneEvidence.isSceneVerified()) {
            StringBuilder csb = new StringBuilder();
            if (!ctx.sceneEvidence.episode.isEmpty()) csb.append(ctx.sceneEvidence.episode);
            String ts = ctx.sceneEvidence.formatTimestamp();
            if (!ts.isEmpty()) {
                if (csb.length() > 0) csb.append(" ");
                csb.append(ts);
            }
            citation = csb.toString();
        }
        boolean hasBeat = !citation.isEmpty();

        StringBuilder brief = new StringBuilder();
        if (work.isEmpty()) {
            brief.append("尚未选定关联作品。请先从候选列表选择或手动搜索作品，再为你生成现场导游解说。");
        } else if (!spotConfirmed) {
            brief.append("当前已确认作品《").append(work).append("》，具体取景机位待你确认。\n");
            brief.append("• 现场概览：该区域与《").append(work).append("》圣地巡礼高度相关，建议先在下方核对具体机位，确认后将为你补充实景角度与导航入口。");
        } else {
            brief.append("欢迎来到《").append(work).append("》取景地「").append(spot.isEmpty() ? "当前点位" : spot).append("」。\n");
            brief.append("• 现场看点：留意建筑轮廓、步道透视与天际线比例，推荐站在外侧安全步行道取景同框。");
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
                detail.append("2. 动画桥段与取景意义：对应 ").append(citation)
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

    public static final class RouteCardSummary {
        public final int stopCount;
        public final int totalWalkMinutes;
        public final int totalStayMinutes;
        public final int totalEstimatedMinutes;
        public final int closingSoonCount;
        public final int unknownHoursCount;
        @NonNull public final String durationLabel;
        @NonNull public final String riskLabel;

        public RouteCardSummary(
                int stopCount,
                int totalWalkMinutes,
                int totalStayMinutes,
                int closingSoonCount,
                int unknownHoursCount,
                @NonNull String durationLabel,
                @NonNull String riskLabel
        ) {
            this.stopCount = stopCount;
            this.totalWalkMinutes = totalWalkMinutes;
            this.totalStayMinutes = totalStayMinutes;
            this.totalEstimatedMinutes = totalWalkMinutes + totalStayMinutes;
            this.closingSoonCount = closingSoonCount;
            this.unknownHoursCount = unknownHoursCount;
            this.durationLabel = durationLabel;
            this.riskLabel = riskLabel;
        }
    }

    @NonNull
    public static RouteCardSummary summarizeRouteStops(@Nullable List<TourAgentModels.AgentStopItem> stops) {
        if (stops == null || stops.isEmpty()) {
            return new RouteCardSummary(0, 0, 0, 0, 0, "", "");
        }
        int count = 0;
        int walk = 0;
        int stay = 0;
        int closingSoon = 0;
        int unknownHours = 0;
        for (TourAgentModels.AgentStopItem s : stops) {
            if (s == null) continue;
            count++;
            if (s.walkMinutes != null && s.walkMinutes > 0) {
                walk += s.walkMinutes;
            }
            stay += Math.max(10, s.stayMinutes);
            if (HOURS_CLOSING_SOON.equals(s.openHoursStatus)) {
                closingSoon++;
            } else if (HOURS_UNKNOWN.equals(s.openHoursStatus)) {
                unknownHours++;
            }
        }
        int total = walk + stay;
        String duration;
        if (total >= 60) {
            int hrs = total / 60;
            int mins = total % 60;
            duration = mins == 0
                    ? ("共 " + count + " 站 · 约 " + hrs + " 小时")
                    : ("共 " + count + " 站 · 约 " + hrs + " 小时 " + mins + " 分钟");
        } else {
            duration = "共 " + count + " 站 · 约 " + total + " 分钟";
        }
        String risk = "";
        if (closingSoon > 0 && unknownHours > 0) {
            risk = closingSoon + " 站临近关门 · " + unknownHours + " 站开放时间待确认";
        } else if (closingSoon > 0) {
            risk = closingSoon + " 站临近关门，建议优先前往";
        } else if (unknownHours > 0) {
            risk = unknownHours + " 站开放时间待确认";
        }
        return new RouteCardSummary(count, walk, stay, closingSoon, unknownHours, duration, risk);
    }

    @NonNull
    public static String formatStopHoursBadge(@NonNull TourAgentModels.AgentStopItem stop) {
        String cleanLabel = scrubTechnicalJargon(stop.openHoursLabel);
        if (HOURS_CLOSING_SOON.equals(stop.openHoursStatus)) {
            return cleanLabel.isEmpty() ? "临近关门" : "临近关门 · " + cleanLabel;
        }
        if (HOURS_UNKNOWN.equals(stop.openHoursStatus)) {
            return cleanLabel.isEmpty() ? UNKNOWN_HOURS_LABEL : cleanLabel;
        }
        return cleanLabel;
    }

    public static class WorkRouteDraft {
        @NonNull public final String draftKey;
        @NonNull public final String workName;
        public final int subjectId;
        @NonNull public final String departureMode;
        public final int remainingMinutes;
        @NonNull public final List<TourAgentModels.AgentStopItem> activeStops;
        @NonNull public final List<TourAgentModels.AgentStopItem> backupStops;
        @NonNull public final String updatedAtIso;
        @NonNull public final String cloudId;
        public final int cloudRevision;
        @NonNull public final String title;
        @NonNull public final String confirmedSpot;
        @NonNull public final String confirmedPointId;
        @NonNull public final String commentary;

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
            this(
                    draftKey,
                    workName,
                    subjectId,
                    departureMode,
                    remainingMinutes,
                    activeStops,
                    backupStops,
                    updatedAtIso,
                    "",
                    0,
                    "",
                    "",
                    "",
                    ""
            );
        }

        public WorkRouteDraft(
                @NonNull String draftKey,
                @NonNull String workName,
                int subjectId,
                @Nullable String departureMode,
                int remainingMinutes,
                @Nullable List<TourAgentModels.AgentStopItem> activeStops,
                @Nullable List<TourAgentModels.AgentStopItem> backupStops,
                @Nullable String updatedAtIso,
                @Nullable String cloudId,
                int cloudRevision
        ) {
            this(
                    draftKey,
                    workName,
                    subjectId,
                    departureMode,
                    remainingMinutes,
                    activeStops,
                    backupStops,
                    updatedAtIso,
                    cloudId,
                    cloudRevision,
                    "",
                    "",
                    "",
                    ""
            );
        }

        public WorkRouteDraft(
                @NonNull String draftKey,
                @NonNull String workName,
                int subjectId,
                @Nullable String departureMode,
                int remainingMinutes,
                @Nullable List<TourAgentModels.AgentStopItem> activeStops,
                @Nullable List<TourAgentModels.AgentStopItem> backupStops,
                @Nullable String updatedAtIso,
                @Nullable String cloudId,
                int cloudRevision,
                @Nullable String title,
                @Nullable String confirmedSpot,
                @Nullable String confirmedPointId,
                @Nullable String commentary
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
            this.cloudId = TourAgentModels.safeText(cloudId);
            this.cloudRevision = Math.max(0, cloudRevision);
            String cleanTitle = TourAgentModels.safeText(title);
            this.title = !cleanTitle.isEmpty()
                    ? cleanTitle
                    : (this.workName.isEmpty() ? "巡礼路线草稿" : (this.workName.contains("路线") ? this.workName : this.workName + " 巡礼路线"));
            this.confirmedSpot = TourAgentModels.safeText(confirmedSpot);
            this.confirmedPointId = TourAgentModels.safeText(confirmedPointId);
            this.commentary = TourAgentModels.safeText(commentary);
        }

        public boolean isCloudSynced() {
            return !cloudId.isEmpty() && cloudRevision > 0;
        }

        @NonNull
        public WorkRouteDraft withCloudSync(
                @Nullable String newCloudId,
                int newCloudRevision,
                @Nullable String newUpdatedAtIso
        ) {
            return new WorkRouteDraft(
                    draftKey,
                    workName,
                    subjectId,
                    departureMode,
                    remainingMinutes,
                    activeStops,
                    backupStops,
                    TourAgentModels.safeText(newUpdatedAtIso).isEmpty() ? updatedAtIso : newUpdatedAtIso,
                    newCloudId,
                    newCloudRevision,
                    title,
                    confirmedSpot,
                    confirmedPointId,
                    commentary
            );
        }

        /**
         * Converts this draft to a CloudDraft for POST / PUT /api/app/agent/drafts.
         * CloudDraft.toWriteJsonObject uses AgentStopItem.toDraftJsonObject() which NEVER emits image_url.
         */
        @NonNull
        public TourAgentModels.CloudDraft toCloudDraft(@Nullable TourAgentModels.AgentContextSnapshot ctx) {
            List<TourAgentModels.AgentStopItem> combinedStops = new ArrayList<>();
            for (TourAgentModels.AgentStopItem s : activeStops) {
                if (s != null) combinedStops.add(stripStopImages(s));
            }
            for (TourAgentModels.AgentStopItem s : backupStops) {
                if (s != null) combinedStops.add(stripStopImages(s));
            }
            String effSpot = !confirmedSpot.isEmpty()
                    ? confirmedSpot
                    : (ctx != null && ctx.spotConfirmed ? ctx.locationName : "");
            String effPointId = !confirmedPointId.isEmpty()
                    ? confirmedPointId
                    : (ctx != null && ctx.spotConfirmed ? ctx.pointId : "");
            int effSubject = subjectId > 0 ? subjectId : (ctx != null ? ctx.subjectId : 0);
            return new TourAgentModels.CloudDraft(
                    cloudId,
                    cloudRevision,
                    title,
                    workName,
                    effSubject,
                    effSpot,
                    effPointId,
                    commentary,
                    combinedStops,
                    updatedAtIso
            );
        }

        @NonNull
        public static WorkRouteDraft fromCloudDraft(
                @NonNull TourAgentModels.CloudDraft cloud,
                @Nullable WorkRouteDraft localBase
        ) {
            List<TourAgentModels.AgentStopItem> active = new ArrayList<>();
            List<TourAgentModels.AgentStopItem> backup = new ArrayList<>();
            for (TourAgentModels.AgentStopItem s : cloud.stops) {
                if (s == null) continue;
                if (HOURS_UNKNOWN.equals(s.openHoursStatus)) {
                    backup.add(s);
                } else {
                    active.add(s);
                }
            }
            String resolvedWork = !cloud.confirmedWork.isEmpty()
                    ? cloud.confirmedWork
                    : (!cloud.title.isEmpty() ? cloud.title : (localBase != null ? localBase.workName : "巡礼草稿"));
            String resolvedKey = localBase != null && !localBase.draftKey.isEmpty()
                    ? localBase.draftKey
                    : (!cloud.id.isEmpty() ? "cloud_" + cloud.id : draftKeyForWork(resolvedWork));
            String depMode = localBase != null ? localBase.departureMode : DEPARTURE_CONFIRMED_SPOT;
            int remMinutes = localBase != null ? localBase.remainingMinutes : 180;
            return new WorkRouteDraft(
                    resolvedKey,
                    resolvedWork,
                    cloud.subjectId > 0 ? cloud.subjectId : (localBase != null ? localBase.subjectId : 0),
                    depMode,
                    remMinutes,
                    active,
                    backup,
                    cloud.updatedAt,
                    cloud.id,
                    cloud.revision,
                    cloud.title,
                    cloud.confirmedSpot,
                    cloud.confirmedPointId,
                    cloud.commentary
            );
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
            if (!cloudId.isEmpty()) o.addProperty("cloud_id", cloudId);
            if (cloudRevision > 0) o.addProperty("cloud_revision", cloudRevision);
            if (!title.isEmpty()) o.addProperty("title", title);
            if (!confirmedSpot.isEmpty()) o.addProperty("confirmed_spot", confirmedSpot);
            if (!confirmedPointId.isEmpty()) o.addProperty("confirmed_point_id", confirmedPointId);
            if (!commentary.isEmpty()) o.addProperty("commentary", commentary);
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
            Integer rev = TourAgentModels.optInt(o, "cloud_revision");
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
                    TourAgentModels.optString(o, "updated_at"),
                    TourAgentModels.optString(o, "cloud_id"),
                    rev == null ? 0 : rev,
                    TourAgentModels.optString(o, "title"),
                    TourAgentModels.optString(o, "confirmed_spot"),
                    TourAgentModels.optString(o, "confirmed_point_id"),
                    TourAgentModels.optString(o, "commentary")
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
     * Alias subclass for Sites Draft references while preserving WorkRouteDraft identity.
     */
    public static final class Draft extends WorkRouteDraft {
        public Draft(
                @NonNull String draftKey,
                @NonNull String workName,
                int subjectId,
                @Nullable String departureMode,
                int remainingMinutes,
                @Nullable List<TourAgentModels.AgentStopItem> activeStops,
                @Nullable List<TourAgentModels.AgentStopItem> backupStops,
                @Nullable String updatedAtIso,
                @Nullable String cloudId,
                int cloudRevision
        ) {
            super(
                    draftKey,
                    workName,
                    subjectId,
                    departureMode,
                    remainingMinutes,
                    activeStops,
                    backupStops,
                    updatedAtIso,
                    cloudId,
                    cloudRevision
            );
        }
    }

    @NonNull
    private static TourAgentModels.AgentStopItem stripStopImages(@NonNull TourAgentModels.AgentStopItem stop) {
        return new TourAgentModels.AgentStopItem(
                stop.name,
                stop.address,
                stop.description,
                stop.latitude,
                stop.longitude,
                stop.episode,
                "",
                stop.distanceMeters,
                stop.walkMinutes,
                stop.statusTag,
                stop.openHoursStatus,
                stop.openHoursLabel,
                stop.workName,
                stop.stayMinutes,
                stop.pointId,
                stop.subjectId,
                stop.sourceUrl
        );
    }

    public static final class DraftConflictComparison {
        @NonNull public final WorkRouteDraft localDraft;
        @NonNull public final TourAgentModels.CloudDraft cloudDraft;
        public final int localRevision;
        public final int cloudRevision;
        @NonNull public final String localTitle;
        @NonNull public final String cloudTitle;
        @NonNull public final List<String> localStopNames;
        @NonNull public final List<String> cloudStopNames;
        @NonNull public final String localSummary;
        @NonNull public final String cloudSummary;

        public DraftConflictComparison(
                @NonNull WorkRouteDraft localDraft,
                @NonNull TourAgentModels.CloudDraft cloudDraft,
                int localRevision,
                int cloudRevision,
                @NonNull String localTitle,
                @NonNull String cloudTitle,
                @NonNull List<String> localStopNames,
                @NonNull List<String> cloudStopNames,
                @NonNull String localSummary,
                @NonNull String cloudSummary
        ) {
            this.localDraft = localDraft;
            this.cloudDraft = cloudDraft;
            this.localRevision = localRevision;
            this.cloudRevision = cloudRevision;
            this.localTitle = localTitle;
            this.cloudTitle = cloudTitle;
            this.localStopNames = Collections.unmodifiableList(new ArrayList<>(localStopNames));
            this.cloudStopNames = Collections.unmodifiableList(new ArrayList<>(cloudStopNames));
            this.localSummary = localSummary;
            this.cloudSummary = cloudSummary;
        }
    }

    @NonNull
    public static DraftConflictComparison buildDraftConflictComparison(
            @NonNull WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud
    ) {
        List<String> localNames = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : localDraft.activeStops) {
            if (s != null && !s.name.isEmpty()) localNames.add(s.name);
        }
        for (TourAgentModels.AgentStopItem s : localDraft.backupStops) {
            if (s != null && !s.name.isEmpty()) localNames.add(s.name + "（备选）");
        }
        List<String> cloudNames = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : latestCloud.stops) {
            if (s != null && !s.name.isEmpty()) {
                cloudNames.add(HOURS_UNKNOWN.equals(s.openHoursStatus) ? s.name + "（备选）" : s.name);
            }
        }
        String localTitle = localDraft.title.isEmpty() ? localDraft.workName : localDraft.title;
        String cloudTitle = latestCloud.title.isEmpty() ? latestCloud.confirmedWork : latestCloud.title;
        String localSum = "本机修改（第 " + Math.max(1, localDraft.cloudRevision) + " 版）· 「" + localTitle + "」\n"
                + (localNames.isEmpty() ? "暂无站点" : joinWithArrow(localNames));
        String cloudSum = "云端最新（第 " + Math.max(1, latestCloud.revision) + " 版）· 「" + cloudTitle + "」\n"
                + (cloudNames.isEmpty() ? "暂无站点" : joinWithArrow(cloudNames));
        return new DraftConflictComparison(
                localDraft,
                latestCloud,
                localDraft.cloudRevision,
                latestCloud.revision,
                localTitle,
                cloudTitle,
                localNames,
                cloudNames,
                localSum,
                cloudSum
        );
    }

    @NonNull
    public static WorkRouteDraft resolveConflictUseCloud(
            @NonNull WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud
    ) {
        return WorkRouteDraft.fromCloudDraft(latestCloud, localDraft);
    }

    @NonNull
    public static WorkRouteDraft resolveConflictOverwriteWithLocal(
            @NonNull WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud
    ) {
        return localDraft.withCloudSync(latestCloud.id, latestCloud.revision, nowIsoUtc());
    }

    @NonNull
    public static List<TourAgentModels.DraftMergeSelection> buildCloudMergeSelections(
            @NonNull WorkRouteDraft draftA,
            @NonNull WorkRouteDraft draftB,
            @NonNull Set<String> selectedStopNames
    ) {
        if (!draftA.isCloudSynced() || !draftB.isCloudSynced()) {
            return Collections.emptyList();
        }
        List<String> namesA = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : draftA.activeStops) {
            if (s != null && selectedStopNames.contains(s.name)) namesA.add(s.name);
        }
        for (TourAgentModels.AgentStopItem s : draftA.backupStops) {
            if (s != null && selectedStopNames.contains(s.name)) namesA.add(s.name);
        }
        List<String> namesB = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : draftB.activeStops) {
            if (s != null && selectedStopNames.contains(s.name)) namesB.add(s.name);
        }
        for (TourAgentModels.AgentStopItem s : draftB.backupStops) {
            if (s != null && selectedStopNames.contains(s.name)) namesB.add(s.name);
        }
        List<TourAgentModels.DraftMergeSelection> out = new ArrayList<>();
        if (!namesA.isEmpty()) {
            out.add(new TourAgentModels.DraftMergeSelection(draftA.cloudId, draftA.cloudRevision, namesA));
        }
        if (!namesB.isEmpty()) {
            out.add(new TourAgentModels.DraftMergeSelection(draftB.cloudId, draftB.cloudRevision, namesB));
        }
        return out;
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

    // ---- Cloud Route Preview Helpers (/api/app/agent/routes/preview) ----

    @NonNull
    public static String formatIsoWithTimezone(long epochMillis, @NonNull TimeZone tz) {
        Calendar cal = Calendar.getInstance(tz, Locale.US);
        cal.setTimeInMillis(epochMillis);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        fmt.setTimeZone(tz);
        String base = fmt.format(new Date(epochMillis));
        int offsetMillis = tz.getOffset(epochMillis);
        if (offsetMillis == 0) {
            return base + "Z";
        }
        char sign = offsetMillis >= 0 ? '+' : '-';
        int absMinutes = Math.abs(offsetMillis) / 60000;
        int hours = absMinutes / 60;
        int minutes = absMinutes % 60;
        return String.format(Locale.US, "%s%c%02d:%02d", base, sign, hours, minutes);
    }

    @NonNull
    public static String formatIsoPlusMinutes(long baseEpochMillis, int plusMinutes, @NonNull TimeZone tz) {
        long targetMillis = baseEpochMillis + Math.max(0L, plusMinutes) * 60_000L;
        return formatIsoWithTimezone(targetMillis, tz);
    }

    /**
     * Builds a RoutePreviewRequest enforcing explicit user opt-in for current_location,
     * ISO-8601 depart_at / optional return_by, and capping stops at MAX_ROUTE_PREVIEW_STOPS (6).
     */
    @NonNull
    public static TourAgentModels.RoutePreviewRequest buildRoutePreviewRequest(
            @NonNull WorkRouteDraft draft,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean optInCurrentLocation,
            @NonNull String departAtIso,
            @Nullable String returnByIso,
            @Nullable List<String> includeUnverifiedNames
    ) {
        String startKind = optInCurrentLocation
                ? TourAgentModels.RoutePreviewRequest.START_KIND_CURRENT_LOCATION
                : TourAgentModels.RoutePreviewRequest.START_KIND_CONFIRMED_SPOT;

        TourAgentModels.GeoCoordinate startCoord = resolvePreviewStartCoordinate(draft, ctx, optInCurrentLocation);

        Set<String> includedSet = new LinkedHashSet<>();
        if (includeUnverifiedNames != null) {
            for (String n : includeUnverifiedNames) {
                String clean = TourAgentModels.safeText(n);
                if (!clean.isEmpty()) includedSet.add(clean);
            }
        }

        List<TourAgentModels.AgentStopItem> selectedStops = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : draft.activeStops) {
            if (s == null) continue;
            selectedStops.add(stripStopImages(s));
            if (selectedStops.size() >= MAX_ROUTE_PREVIEW_STOPS) break;
        }
        if (selectedStops.size() < MAX_ROUTE_PREVIEW_STOPS) {
            for (TourAgentModels.AgentStopItem b : draft.backupStops) {
                if (b == null) continue;
                if (includedSet.contains(b.name) || draft.activeStops.isEmpty()) {
                    selectedStops.add(stripStopImages(b));
                    if (selectedStops.size() >= MAX_ROUTE_PREVIEW_STOPS) break;
                }
            }
        }

        return new TourAgentModels.RoutePreviewRequest(
                startCoord,
                startKind,
                optInCurrentLocation,
                departAtIso,
                returnByIso,
                null,
                selectedStops,
                new ArrayList<>(includedSet)
        );
    }

    @NonNull
    private static TourAgentModels.GeoCoordinate resolvePreviewStartCoordinate(
            @NonNull WorkRouteDraft draft,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean optInCurrentLocation
    ) {
        if (optInCurrentLocation && ctx != null && ctx.latitude != null && ctx.longitude != null) {
            return new TourAgentModels.GeoCoordinate(ctx.latitude, ctx.longitude);
        }
        if (!optInCurrentLocation && ctx != null && ctx.latitude != null && ctx.longitude != null) {
            return new TourAgentModels.GeoCoordinate(ctx.latitude, ctx.longitude);
        }
        for (TourAgentModels.AgentStopItem s : draft.activeStops) {
            if (s != null && s.hasCoordinates() && s.latitude != null && s.longitude != null) {
                return new TourAgentModels.GeoCoordinate(s.latitude, s.longitude);
            }
        }
        for (TourAgentModels.AgentStopItem b : draft.backupStops) {
            if (b != null && b.hasCoordinates() && b.latitude != null && b.longitude != null) {
                return new TourAgentModels.GeoCoordinate(b.latitude, b.longitude);
            }
        }
        // Safe fallback coordinate (Tokyo Station WGS84) when no stop has coordinates yet
        return new TourAgentModels.GeoCoordinate(35.681236, 139.767125);
    }

    public static final class RoutePreviewPresentation {
        @NonNull public final String status;
        @NonNull public final String statusBadge;
        @NonNull public final String headline;
        @NonNull public final String noticeText;
        public final boolean isNavigationFallback;
        public final boolean requiresUnverifiedSelection;
        public final boolean hasReturnConflict;
        @NonNull public final List<TourAgentModels.RoutePreviewResult.ScheduledStop> scheduledStops;
        @NonNull public final List<TourAgentModels.RoutePreviewResult.AlternativeStop> unverifiedAlternatives;
        @Nullable public final TourAgentModels.RoutePreviewResult.DropSuggestion dropSuggestion;
        @NonNull public final String dropSuggestionText;

        public RoutePreviewPresentation(
                @NonNull String status,
                @NonNull String statusBadge,
                @NonNull String headline,
                @NonNull String noticeText,
                boolean isNavigationFallback,
                boolean requiresUnverifiedSelection,
                boolean hasReturnConflict,
                @NonNull List<TourAgentModels.RoutePreviewResult.ScheduledStop> scheduledStops,
                @NonNull List<TourAgentModels.RoutePreviewResult.AlternativeStop> unverifiedAlternatives,
                @Nullable TourAgentModels.RoutePreviewResult.DropSuggestion dropSuggestion,
                @NonNull String dropSuggestionText
        ) {
            this.status = status;
            this.statusBadge = statusBadge;
            this.headline = headline;
            this.noticeText = noticeText;
            this.isNavigationFallback = isNavigationFallback;
            this.requiresUnverifiedSelection = requiresUnverifiedSelection;
            this.hasReturnConflict = hasReturnConflict;
            this.scheduledStops = Collections.unmodifiableList(new ArrayList<>(scheduledStops));
            this.unverifiedAlternatives = Collections.unmodifiableList(new ArrayList<>(unverifiedAlternatives));
            this.dropSuggestion = dropSuggestion;
            this.dropSuggestionText = dropSuggestionText;
        }
    }

    @NonNull
    public static RoutePreviewPresentation presentRoutePreviewResult(
            @NonNull TourAgentModels.RoutePreviewResult result
    ) {
        String st = result.status;
        if (TourAgentModels.RoutePreviewResult.STATUS_NAVIGATION_UNAVAILABLE.equals(st)) {
            return new RoutePreviewPresentation(
                    st,
                    "导航暂未就绪",
                    "实时路线导航服务暂不可用",
                    "当前未能获取实时路网通行时长，已为你保留全部所选站点与本地步行估算顺序。",
                    true,
                    false,
                    false,
                    result.stops,
                    result.alternatives,
                    null,
                    ""
            );
        }
        if (TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS.equals(st)
                || TourAgentModels.RoutePreviewResult.STATUS_OPENING_HOURS_CONFLICT.equals(st)) {
            boolean noStops = TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS.equals(st);
            String badge = noStops ? "暂无可排站点" : "开放时间冲突";
            String headline = noStops
                    ? "所选站点暂未确认开放时间或当前时段不可入场"
                    : "部分站点存在开放时间冲突或待确认";
            String notice = "已将开放时间待确认的机位放入「" + BACKUP_UNKNOWN_SECTION_TITLE
                    + "」。若你已在现场确认开放，可勾选对应机位重新试排。";
            return new RoutePreviewPresentation(
                    st,
                    badge,
                    headline,
                    notice,
                    false,
                    true,
                    false,
                    result.stops,
                    result.alternatives,
                    null,
                    ""
            );
        }
        if (TourAgentModels.RoutePreviewResult.STATUS_RETURN_CONFLICT.equals(st)) {
            TourAgentModels.RoutePreviewResult.DropSuggestion drop = result.dropSuggestion;
            String dropText = "";
            if (drop != null && !drop.stopName.isEmpty()) {
                String returnStatus = drop.satisfiesReturn
                        ? "移除后预计可满足最晚返程时间"
                        : "移除后时间仍较紧凑，建议再酌情精简";
                dropText = "建议优先移除「" + drop.stopName + "」，重算后可节省约 "
                        + drop.savedMinutes + " 分钟（" + returnStatus + "）。未确认前不会改动你的原站点。";
            } else {
                dropText = "当前路线预计结束时间超出最晚返程时间，建议精简部分站点或放宽返程时间。";
            }
            return new RoutePreviewPresentation(
                    st,
                    "返程时间超支",
                    "预计结束时间晚于最晚返程时间",
                    dropText,
                    false,
                    !result.alternatives.isEmpty(),
                    true,
                    result.stops,
                    result.alternatives,
                    drop,
                    dropText
            );
        }
        // Default: STATUS_SCHEDULED
        String endHint = result.estimatedEndAt.isEmpty()
                ? "已按顺路顺序排好时间轴"
                : "预计结束时间：" + formatFriendlyClock(result.estimatedEndAt);
        return new RoutePreviewPresentation(
                TourAgentModels.RoutePreviewResult.STATUS_SCHEDULED,
                "已生成时间轴",
                "路线时间轴试排就绪",
                endHint,
                false,
                !result.alternatives.isEmpty(),
                false,
                result.stops,
                result.alternatives,
                null,
                ""
        );
    }

    @NonNull
    public static WorkRouteDraft mergePreviewAlternativesIntoBackup(
            @NonNull WorkRouteDraft draft,
            @Nullable List<TourAgentModels.RoutePreviewResult.AlternativeStop> alternatives
    ) {
        if (alternatives == null || alternatives.isEmpty()) return draft;
        Set<String> altNames = new LinkedHashSet<>();
        List<TourAgentModels.AgentStopItem> nextBackup = new ArrayList<>(draft.backupStops);
        Set<String> existingBackupNames = new LinkedHashSet<>();
        for (TourAgentModels.AgentStopItem b : nextBackup) {
            if (b != null) existingBackupNames.add(b.name);
        }
        for (TourAgentModels.RoutePreviewResult.AlternativeStop alt : alternatives) {
            if (alt == null) continue;
            if (HOURS_UNKNOWN.equals(alt.openHoursStatus) || alt.openHoursStatus.isEmpty()) {
                altNames.add(alt.stop.name);
                if (!existingBackupNames.contains(alt.stop.name)) {
                    nextBackup.add(new TourAgentModels.AgentStopItem(
                            alt.stop.name,
                            alt.stop.address,
                            alt.stop.description,
                            alt.stop.latitude,
                            alt.stop.longitude,
                            alt.stop.episode,
                            alt.stop.imageUrl,
                            alt.stop.distanceMeters,
                            alt.stop.walkMinutes,
                            alt.stop.statusTag,
                            HOURS_UNKNOWN,
                            alt.openHoursLabel.isEmpty() ? UNKNOWN_HOURS_LABEL : alt.openHoursLabel,
                            alt.stop.workName,
                            alt.stop.stayMinutes,
                            alt.stop.pointId,
                            alt.stop.subjectId,
                            alt.stop.sourceUrl
                    ));
                    existingBackupNames.add(alt.stop.name);
                }
            }
        }
        if (altNames.isEmpty()) return draft;
        List<TourAgentModels.AgentStopItem> nextActive = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : draft.activeStops) {
            if (s != null && !altNames.contains(s.name)) {
                nextActive.add(s);
            }
        }
        return new WorkRouteDraft(
                draft.draftKey,
                draft.workName,
                draft.subjectId,
                draft.departureMode,
                draft.remainingMinutes,
                nextActive,
                nextBackup,
                nowIsoUtc(),
                draft.cloudId,
                draft.cloudRevision,
                draft.title,
                draft.confirmedSpot,
                draft.confirmedPointId,
                draft.commentary
        );
    }

    @NonNull
    public static WorkRouteDraft applyAcceptedDropSuggestion(
            @NonNull WorkRouteDraft draft,
            @NonNull String stopNameToDrop
    ) {
        String target = TourAgentModels.safeText(stopNameToDrop);
        List<TourAgentModels.AgentStopItem> nextActive = new ArrayList<>();
        boolean removed = false;
        for (TourAgentModels.AgentStopItem s : draft.activeStops) {
            if (s == null) continue;
            if (!removed && s.name.equalsIgnoreCase(target)) {
                removed = true;
                continue;
            }
            nextActive.add(s);
        }
        return new WorkRouteDraft(
                draft.draftKey,
                draft.workName,
                draft.subjectId,
                draft.departureMode,
                draft.remainingMinutes,
                nextActive,
                draft.backupStops,
                nowIsoUtc(),
                draft.cloudId,
                draft.cloudRevision,
                draft.title,
                draft.confirmedSpot,
                draft.confirmedPointId,
                draft.commentary
        );
    }

    @NonNull
    public static String formatFriendlyClock(@Nullable String isoOrClock) {
        String s = TourAgentModels.safeText(isoOrClock);
        if (s.isEmpty()) return "";
        int tIdx = s.indexOf('T');
        if (tIdx >= 0 && tIdx + 6 <= s.length()) {
            return s.substring(tIdx + 1, tIdx + 6);
        }
        return s;
    }

    // ---- Formal Travel Plan Prepare, Reorder Diff & Friendly Error Copy ----

    public static final class ReorderDiffPresentation {
        public final boolean hasReorderDiff;
        @NonNull public final String targetPlanLabel;
        public final int addedCount;
        public final int skippedCount;
        @NonNull public final String countsSummary;
        @NonNull public final String beforeOrderText;
        @NonNull public final String afterOrderText;
        @NonNull public final List<String> beforeLines;
        @NonNull public final List<String> afterLines;

        public ReorderDiffPresentation(
                boolean hasReorderDiff,
                @NonNull String targetPlanLabel,
                int addedCount,
                int skippedCount,
                @NonNull String countsSummary,
                @NonNull String beforeOrderText,
                @NonNull String afterOrderText,
                @NonNull List<String> beforeLines,
                @NonNull List<String> afterLines
        ) {
            this.hasReorderDiff = hasReorderDiff;
            this.targetPlanLabel = targetPlanLabel;
            this.addedCount = addedCount;
            this.skippedCount = skippedCount;
            this.countsSummary = countsSummary;
            this.beforeOrderText = beforeOrderText;
            this.afterOrderText = afterOrderText;
            this.beforeLines = Collections.unmodifiableList(new ArrayList<>(beforeLines));
            this.afterLines = Collections.unmodifiableList(new ArrayList<>(afterLines));
        }
    }

    @NonNull
    public static ReorderDiffPresentation presentActionPrepare(
            @NonNull TourAgentModels.ActionPrepareResult prep
    ) {
        String targetLabel = !prep.targetPlanName.isEmpty()
                ? prep.targetPlanName
                : (prep.targetPlanId == 0 ? "新建待出行计划" : "待出行计划 #" + prep.targetPlanId);
        boolean isReorder = "travel_plan_reorder_stops".equals(prep.actionType)
                || (!prep.previousOrder.isEmpty() && !prep.proposedOrder.isEmpty());
        List<String> beforeLines = formatOrderedStopLines(prep.previousOrder);
        List<String> afterLines = formatOrderedStopLines(prep.proposedOrder);
        String beforeText = formatOrderedStopChain(prep.previousOrder);
        String afterText = formatOrderedStopChain(prep.proposedOrder);

        String countsSummary;
        if (isReorder) {
            countsSummary = "目标行程：「" + targetLabel + "」· 共调整 " + prep.proposedOrder.size() + " 处站点顺序";
        } else {
            String skipPart = prep.skippedCount > 0 ? "，自动跳过重复站点 " + prep.skippedCount + " 处" : "";
            countsSummary = (prep.targetPlanId == 0 ? "将新建行程「" : "目标行程：「")
                    + targetLabel + "」· 拟写入 " + prep.items.size() + " 处站点" + skipPart;
        }
        return new ReorderDiffPresentation(
                isReorder,
                targetLabel,
                prep.items.size(),
                prep.skippedCount,
                countsSummary,
                beforeText,
                afterText,
                beforeLines,
                afterLines
        );
    }

    @NonNull
    public static List<String> formatOrderedStopLines(@Nullable List<TourAgentModels.OrderedStopRef> refs) {
        if (refs == null || refs.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < refs.size(); i++) {
            TourAgentModels.OrderedStopRef ref = refs.get(i);
            if (ref == null) continue;
            String label = ref.name.isEmpty() ? ("站点 #" + ref.id) : ref.name;
            out.add((i + 1) + ". " + label);
        }
        return out;
    }

    @NonNull
    public static String formatOrderedStopChain(@Nullable List<TourAgentModels.OrderedStopRef> refs) {
        if (refs == null || refs.isEmpty()) return "";
        List<String> names = new ArrayList<>();
        for (int i = 0; i < refs.size(); i++) {
            TourAgentModels.OrderedStopRef ref = refs.get(i);
            if (ref == null) continue;
            String label = ref.name.isEmpty() ? ("站点 #" + ref.id) : ref.name;
            names.add((i + 1) + "." + label);
        }
        return joinWithArrow(names);
    }

    /**
     * Distinguishes an unswitched legacy server that does not have the new /api/app/agent/* route yet
     * from a domain 404 (resource missing or owned by a different user).
     */
    public static boolean isRouteMissingOnLegacyServer(@Nullable Exception error) {
        if (!(error instanceof TourAgentApiClient.SitesApiException)) {
            return false;
        }
        TourAgentApiClient.SitesApiException ex = (TourAgentApiClient.SitesApiException) error;
        if (ex.httpStatus != 404) {
            return false;
        }
        String raw = ex.rawBody.trim();
        if (raw.isEmpty() || !raw.startsWith("{")) {
            return true;
        }
        String msg = ex.serverMessage.trim();
        return ("404".equals(ex.errorCode) || ex.errorCode.isEmpty())
                && ("接口不存在".equals(msg) || "Not Found".equalsIgnoreCase(msg) || "404 Not Found".equalsIgnoreCase(msg));
    }

    @NonNull
    public static String formatFriendlySitesError(@Nullable Exception error, @NonNull String fallbackMessage) {
        if (error instanceof TourAgentApiClient.SitesApiException) {
            TourAgentApiClient.SitesApiException ex = (TourAgentApiClient.SitesApiException) error;
            if (ex.isAuthRequired()) {
                return "请先登录账号后再执行此操作";
            }
            if (ex.isNotFoundOrForbidden()) {
                String specific = sanitizeFriendlyServerMessage(ex.serverMessage);
                if (!specific.isEmpty()) {
                    return specific;
                }
                return "目标行程或草稿不存在，或不属于当前登录账号";
            }
            if (ex.isConflict()) {
                return "预览已过期或目标行程已发生变化，正在为你刷新最新内容，请核对后再确认";
            }
            String cleaned = scrubTechnicalJargon(ex.serverMessage);
            if (!cleaned.isEmpty()) return cleaned;
        }
        if (error != null && error.getMessage() != null) {
            String cleaned = scrubTechnicalJargon(error.getMessage());
            if (!cleaned.isEmpty()) return cleaned;
        }
        return fallbackMessage;
    }

    @NonNull
    private static String sanitizeFriendlyServerMessage(@Nullable String raw) {
        String cleaned = scrubTechnicalJargon(raw);
        if (cleaned.isEmpty()) return "";
        String lower = cleaned.toLowerCase(Locale.US);
        if ("not found".equals(lower)
                || "404 not found".equals(lower)
                || "forbidden".equals(lower)
                || "403 forbidden".equals(lower)
                || "route not found".equals(lower)
                || "接口不存在".equals(cleaned)
                || "资源不存在".equals(cleaned)
                || "资源不存在或无权访问".equals(cleaned)
                || "记录不存在".equals(cleaned)) {
            return "";
        }
        boolean hasCjk = false;
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') {
                hasCjk = true;
                break;
            }
        }
        return hasCjk ? cleaned : "";
    }

    @NonNull
    public static String scrubTechnicalJargon(@Nullable String text) {
        String s = TourAgentModels.safeText(text);
        if (s.isEmpty()) return "";
        String[] banned = {
                "SQLite", "ECDSA", "SSE", "Bearer", "Nonce",
                "Anitabi", "Bangumi", "JSON", "API", "HTTP", "Valhalla"
        };
        String out = s;
        for (String term : banned) {
            out = out.replaceAll("(?i)" + java.util.regex.Pattern.quote(term), "");
        }
        return out.replaceAll("\\s{2,}", " ").trim();
    }

    @NonNull
    private static String joinWithArrow(@NonNull List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(" → ");
            sb.append(items.get(i));
        }
        return sb.toString();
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
        all.removeIf(d -> d.draftKey.equals(draft.draftKey)
                || (!draft.cloudId.isEmpty() && draft.cloudId.equals(d.cloudId)));
        all.add(0, draft);
        while (all.size() > 16) all.remove(all.size() - 1);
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
