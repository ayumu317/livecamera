package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * Unit tests covering PilgrimAssistantStore domain logic, DoubaoVisionClient gateway
 * fallback parsing, TourAgentModels open hours / work route draft serialization,
 * and Sites pilgrimage cloud draft / correction / scene_evidence / route_preview / reorder helpers.
 */
public class PilgrimAssistantStoreTest {

    private static final String[] BANNED_UI_TERMS = {
            "SQLite", "ECDSA", "SSE", "Bearer", "Nonce",
            "Anitabi", "Bangumi", "JSON", "API", "HTTP", "Valhalla"
    };

    @Test
    public void doubaoVisionResponse_parses429FallbackModelAndMaintainsBackwardCompat() throws Exception {
        // 1. JSON envelope with fallback fields (429 rate limit fallback)
        String fallbackEnvelope = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[\\\"轻音少女\\\"],\\\"location_name\\\":\\\"丰乡小学校舍旧馆\\\",\\\"is_domestic\\\":false}\","
                + "\"model\":\"doubao-vision-pro\","
                + "\"actual_model_label\":\"doubao-seed-fallback-v1\","
                + "\"fallback_used\":true,"
                + "\"fallback_reason\":\"主识图模型限流（429），已自动切换备用模型\""
                + "}}";

        DoubaoVisionClient.RecognitionResponse fallbackResp =
                DoubaoVisionClient.parseGatewayResponse(fallbackEnvelope);

        assertNotNull(fallbackResp);
        assertEquals("doubao-seed-fallback-v1", fallbackResp.actualModelLabel);
        assertTrue(fallbackResp.fallbackUsed);
        assertNotNull(fallbackResp.fallbackReason);
        assertFalse(fallbackResp.fallbackReason.trim().isEmpty());
        assertTrue(fallbackResp.fallbackReason.contains("429"));
        assertEquals("doubao-vision-pro", fallbackResp.modelName);

        // 2. Legacy response without fallback fields (only model and cleaned_json)
        String legacyEnvelope = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[\\\"吹响！上低音号\\\"],\\\"location_name\\\":\\\"宇治桥\\\",\\\"is_domestic\\\":false}\","
                + "\"model\":\"doubao-vision-pro\""
                + "}}";

        DoubaoVisionClient.RecognitionResponse legacyResp =
                DoubaoVisionClient.parseGatewayResponse(legacyEnvelope);

        assertNotNull(legacyResp);
        assertFalse(legacyResp.fallbackUsed);
        assertEquals("doubao-vision-pro", legacyResp.modelName);
        assertEquals(legacyResp.modelName, legacyResp.actualModelLabel);
        assertNull(legacyResp.fallbackReason);

        // 3. Degraded flag variant should also resolve fallbackUsed and fallbackReason
        String degradedEnvelope = "{\"success\":true,\"data\":{"
                + "\"cleaned_json\":\"{\\\"anime_names\\\":[\\\"冰菓\\\"],\\\"location_name\\\":\\\"斐太高中\\\"}\","
                + "\"model\":\"doubao-vision-pro\","
                + "\"degraded\":true"
                + "}}";

        DoubaoVisionClient.RecognitionResponse degradedResp =
                DoubaoVisionClient.parseGatewayResponse(degradedEnvelope);

        assertNotNull(degradedResp);
        assertTrue(degradedResp.fallbackUsed);
        assertNotNull(degradedResp.fallbackReason);
        assertTrue(degradedResp.fallbackReason.contains("429"));
        assertEquals("doubao-vision-pro", degradedResp.actualModelLabel);
    }

    @Test
    public void partitionCandidates_separatesVerifiedPrimaryFromUnverifiedMoreAndDeduplicates() {
        PilgrimAssistantStore.WorkCandidate candidateKOnVerified = new PilgrimAssistantStore.WorkCandidate(
                "轻音少女", 101, "丰乡小学校舍旧馆", true, "片头曲取景地"
        );
        PilgrimAssistantStore.WorkCandidate candidateEuphUnverified = new PilgrimAssistantStore.WorkCandidate(
                "吹响！上低音号", 0, "宇治桥", false, "弱线索候选"
        );
        PilgrimAssistantStore.WorkCandidate candidateKOnDuplicateUnverified = new PilgrimAssistantStore.WorkCandidate(
                "轻音少女", 0, "", false, "同名但未核实"
        );
        PilgrimAssistantStore.WorkCandidate candidateHyoukaWeakFirst = new PilgrimAssistantStore.WorkCandidate(
                "冰菓", 0, "斐太高校", false, "未核实点位"
        );
        PilgrimAssistantStore.WorkCandidate candidateHyoukaVerifiedLater = new PilgrimAssistantStore.WorkCandidate(
                "冰菓", 202, "岐阜县立斐太高等学校", true, "第1话校门取景实证"
        );
        PilgrimAssistantStore.WorkCandidate candidateBocchiVerified = new PilgrimAssistantStore.WorkCandidate(
                "孤独摇滚！", 303, "下北泽SHELTER", true, "LIVE HOUSE原型"
        );

        List<PilgrimAssistantStore.WorkCandidate> raw = Arrays.asList(
                candidateKOnVerified,
                candidateEuphUnverified,
                candidateKOnDuplicateUnverified,
                candidateHyoukaWeakFirst,
                candidateHyoukaVerifiedLater,
                candidateBocchiVerified
        );

        PilgrimAssistantStore.CandidatePartition partition = PilgrimAssistantStore.partitionCandidates(raw);

        assertNotNull(partition);
        assertEquals(3, partition.primaryVerified.size());
        assertEquals(1, partition.moreUnverified.size());

        // Verified list should contain 轻音少女 (verified version kept), 冰菓 (verified version replaced weak), and 孤独摇滚！
        Set<String> verifiedWorkNames = new HashSet<>();
        for (PilgrimAssistantStore.WorkCandidate c : partition.primaryVerified) {
            assertTrue(c.hasVerifiedSpotEvidence);
            verifiedWorkNames.add(c.workName);
        }
        assertTrue(verifiedWorkNames.contains("轻音少女"));
        assertTrue(verifiedWorkNames.contains("冰菓"));
        assertTrue(verifiedWorkNames.contains("孤独摇滚！"));

        // Deduplication preferred the verified candidate for 冰菓
        for (PilgrimAssistantStore.WorkCandidate c : partition.primaryVerified) {
            if ("冰菓".equals(c.workName)) {
                assertEquals(202, c.subjectId);
                assertEquals("岐阜县立斐太高等学校", c.spotName);
            }
            if ("轻音少女".equals(c.workName)) {
                assertEquals(101, c.subjectId);
            }
        }

        // More list contains only the unverified work (吹响！上低音号)
        assertEquals("吹响！上低音号", partition.moreUnverified.get(0).workName);
        assertFalse(partition.moreUnverified.get(0).hasVerifiedSpotEvidence);

        // Edge case: null input safely produces empty partitions
        PilgrimAssistantStore.CandidatePartition emptyPartition = PilgrimAssistantStore.partitionCandidates(null);
        assertNotNull(emptyPartition);
        assertTrue(emptyPartition.primaryVerified.isEmpty());
        assertTrue(emptyPartition.moreUnverified.isEmpty());
    }

    @Test
    public void buildGuidePresentation_enforcesSpoilerFreeUnconfirmedSpotAndUnverifiedBeatNote() {
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "home", "轻音少女", 101, "丰乡小学校舍旧馆", "滋贺县犬上郡", 35.2031, 136.2335, 0, "", null, null, "", ""
        );

        // 1. Unconfirmed spot: brief mentions work background and asks user to confirm spot
        PilgrimAssistantStore.GuidePresentation unconfirmedSpotGuide =
                PilgrimAssistantStore.buildGuidePresentation(ctx, false, null);

        assertFalse(unconfirmedSpotGuide.spotConfirmed);
        assertFalse(unconfirmedSpotGuide.hasVerifiedSceneBeat);
        assertTrue(unconfirmedSpotGuide.briefSpoilerFree.contains("轻音少女"));
        assertTrue(unconfirmedSpotGuide.briefSpoilerFree.contains("待你确认"));
        assertTrue(unconfirmedSpotGuide.briefSpoilerFree.contains("核对具体机位"));

        // 2. Confirmed spot without episode citation: must include exact UNVERIFIED_SCENE_NOTE
        PilgrimAssistantStore.GuidePresentation confirmedWithoutBeatGuide =
                PilgrimAssistantStore.buildGuidePresentation(ctx, true, null);

        assertTrue(confirmedWithoutBeatGuide.spotConfirmed);
        assertFalse(confirmedWithoutBeatGuide.hasVerifiedSceneBeat);
        assertTrue(confirmedWithoutBeatGuide.briefSpoilerFree.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE));
        assertTrue(confirmedWithoutBeatGuide.detailedAnalysis.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE));
        assertEquals("此点位对应的具体桥段待核实", PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE);

        // 3. Confirmed spot with verified episode citation: cites it and flags hasVerifiedSceneBeat = true
        String citation = "第1季第1话 04:15 樱高轻音部活动室门前";
        PilgrimAssistantStore.GuidePresentation verifiedBeatGuide =
                PilgrimAssistantStore.buildGuidePresentation(ctx, true, citation);

        assertTrue(verifiedBeatGuide.spotConfirmed);
        assertTrue(verifiedBeatGuide.hasVerifiedSceneBeat);
        assertEquals(citation, verifiedBeatGuide.sceneCitation);
        assertTrue(verifiedBeatGuide.briefSpoilerFree.contains(citation));
        assertTrue(verifiedBeatGuide.detailedAnalysis.contains(citation));
        assertFalse(verifiedBeatGuide.briefSpoilerFree.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE));

        // 4. Missing work name prompts selection
        TourAgentModels.AgentContextSnapshot emptyWorkCtx = TourAgentModels.AgentContextSnapshot.empty();
        PilgrimAssistantStore.GuidePresentation noWorkGuide =
                PilgrimAssistantStore.buildGuidePresentation(emptyWorkCtx, false, null);
        assertTrue(noWorkGuide.briefSpoilerFree.contains("尚未选定关联作品"));
    }

    @Test
    public void buildDraftSeparatingUnknownHours_movesUnknownHoursStopsToBackup() {
        TourAgentModels.AgentStopItem stop1Verified = new TourAgentModels.AgentStopItem(
                "丰乡小学旧馆", "滋贺县", "活动室", 35.2031, 136.2335, "01话", "",
                400, 5, "existing", PilgrimAssistantStore.HOURS_VERIFIED, "09:00 - 17:00", "轻音少女", 25
        );
        TourAgentModels.AgentStopItem stop2Unknown = new TourAgentModels.AgentStopItem(
                "丰乡酬德纪念馆", "滋贺县", "周边展区", 35.2035, 136.2340, "", "",
                200, 3, "proposed", PilgrimAssistantStore.HOURS_UNKNOWN, PilgrimAssistantStore.UNKNOWN_HOURS_LABEL, "轻音少女", 20
        );
        TourAgentModels.AgentStopItem stop3ClosingSoon = new TourAgentModels.AgentStopItem(
                "伊藤忠兵卫旧邸", "滋贺县", "旧宅", 35.2040, 136.2350, "", "",
                500, 7, "proposed", PilgrimAssistantStore.HOURS_CLOSING_SOON, "16:30 停止入场", "轻音少女", 20
        );
        TourAgentModels.AgentStopItem stop4Unknown = new TourAgentModels.AgentStopItem(
                "白山神社", "滋贺县", "神社", 35.2050, 136.2360, "", "",
                600, 8, "proposed", PilgrimAssistantStore.HOURS_UNKNOWN, "开放时间待确认", "轻音少女", 20
        );

        List<TourAgentModels.AgentStopItem> rawStops = Arrays.asList(
                stop1Verified, stop2Unknown, stop3ClosingSoon, stop4Unknown
        );

        PilgrimAssistantStore.WorkRouteDraft draft = PilgrimAssistantStore.buildDraftSeparatingUnknownHours(
                "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 150, rawStops
        );

        assertNotNull(draft);
        assertEquals("轻音少女", draft.workName);
        assertEquals(101, draft.subjectId);
        assertEquals(PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, draft.departureMode);
        assertEquals(150, draft.remainingMinutes);

        // Active stops must include verified and closing_soon stops
        assertEquals(2, draft.activeStops.size());
        assertEquals("丰乡小学旧馆", draft.activeStops.get(0).name);
        assertEquals("伊藤忠兵卫旧邸", draft.activeStops.get(1).name);

        // Backup stops must receive all unknown open hours stops
        assertEquals(2, draft.backupStops.size());
        assertEquals("丰乡酬德纪念馆", draft.backupStops.get(0).name);
        assertEquals(PilgrimAssistantStore.HOURS_UNKNOWN, draft.backupStops.get(0).openHoursStatus);
        assertEquals(PilgrimAssistantStore.UNKNOWN_HOURS_LABEL, draft.backupStops.get(0).openHoursLabel);
        assertEquals("白山神社", draft.backupStops.get(1).name);
        assertEquals(PilgrimAssistantStore.HOURS_UNKNOWN, draft.backupStops.get(1).openHoursStatus);
    }

    @Test
    public void evaluateReturnConflict_keepsOriginalStopsAndReportsDropAdviceWithSavedMinutes() {
        // Stop 1 (Anchor): walk 10, stay 20 -> cost 30
        TourAgentModels.AgentStopItem stop1 = new TourAgentModels.AgentStopItem(
                "丰乡小学旧馆", "", "", 35.2031, 136.2335, "", "", 800, 10, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 20
        );
        // Stop 2: walk 15, stay 25 -> cost 40
        TourAgentModels.AgentStopItem stop2 = new TourAgentModels.AgentStopItem(
                "酬德纪念馆", "", "", 35.2035, 136.2340, "", "", 1000, 15, "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 25
        );
        // Stop 3: walk 20, stay 40 -> cost 60 (highest non-anchor cost)
        TourAgentModels.AgentStopItem stop3 = new TourAgentModels.AgentStopItem(
                "远郊展望台", "", "", 35.2100, 136.2400, "", "", 1500, 20, "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 40
        );

        List<TourAgentModels.AgentStopItem> activeStops = Arrays.asList(stop1, stop2, stop3);
        // Total minutes = 30 + 40 + 60 = 130 min

        // 1. Over budget test: remainingMinutes = 90 min (overflow = 40 min)
        PilgrimAssistantStore.WorkRouteDraft draftWithConflict = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_1", "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 90,
                activeStops, Collections.emptyList(), null
        );

        assertEquals(130, draftWithConflict.estimateTotalMinutes());
        int originalSize = draftWithConflict.activeStops.size();

        PilgrimAssistantStore.ReturnConflictAdvice advice =
                PilgrimAssistantStore.evaluateReturnConflict(draftWithConflict);

        assertTrue(advice.hasConflict);
        assertEquals(130, advice.estimatedTotalMinutes);
        assertEquals(90, advice.remainingMinutes);
        assertEquals(40, advice.overflowMinutes);
        assertNotNull(advice.recommendedDropStop);
        assertEquals("远郊展望台", advice.recommendedDropStop.name);
        assertEquals(60, advice.estimatedSavedMinutes);
        assertTrue(advice.reason.contains("130"));
        assertTrue(advice.reason.contains("40"));
        assertTrue(advice.reason.contains("远郊展望台"));
        assertTrue(advice.reason.contains("60"));

        // Critical requirement: draft.activeStops is NOT mutated
        assertEquals(originalSize, draftWithConflict.activeStops.size());
        assertEquals("丰乡小学旧馆", draftWithConflict.activeStops.get(0).name);
        assertEquals("酬德纪念馆", draftWithConflict.activeStops.get(1).name);
        assertEquals("远郊展望台", draftWithConflict.activeStops.get(2).name);

        // 2. Within budget test: remainingMinutes = 150 min (total 130 <= 150)
        PilgrimAssistantStore.WorkRouteDraft draftWithinBudget = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_2", "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 150,
                activeStops, Collections.emptyList(), null
        );

        PilgrimAssistantStore.ReturnConflictAdvice adviceWithinBudget =
                PilgrimAssistantStore.evaluateReturnConflict(draftWithinBudget);

        assertFalse(adviceWithinBudget.hasConflict);
        assertEquals(130, adviceWithinBudget.estimatedTotalMinutes);
        assertEquals(150, adviceWithinBudget.remainingMinutes);
        assertEquals(0, adviceWithinBudget.overflowMinutes);
        assertNull(adviceWithinBudget.recommendedDropStop);
        assertEquals(0, adviceWithinBudget.estimatedSavedMinutes);
        assertTrue(adviceWithinBudget.reason.isEmpty());
    }

    @Test
    public void evaluateCrossWorkMergeAndBuildMergedDraft_detectsNearbyWorksAndMergesSelectedStops() {
        // Stop A: lat 35.2000, lng 136.2000
        TourAgentModels.AgentStopItem stopA1 = new TourAgentModels.AgentStopItem(
                "轻音_旧校舍", "", "", 35.2000, 136.2000, "", "", 400, 5, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 20
        );
        TourAgentModels.AgentStopItem stopA2 = new TourAgentModels.AgentStopItem(
                "轻音_部室", "", "", 35.2005, 136.2005, "", "", 200, 3, "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 20
        );
        PilgrimAssistantStore.WorkRouteDraft draftA = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_a", "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 180,
                Arrays.asList(stopA1, stopA2), Collections.emptyList(), null
        );

        // Stop B: lat 35.2050, lng 136.2000 (~556m away from Stop A1)
        TourAgentModels.AgentStopItem stopB1 = new TourAgentModels.AgentStopItem(
                "声之形_水乡", "", "", 35.2050, 136.2000, "", "", 300, 4, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "声之形", 20
        );
        TourAgentModels.AgentStopItem stopB2 = new TourAgentModels.AgentStopItem(
                "声之形_拱桥", "", "", 35.2055, 136.2005, "", "", 250, 3, "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "声之形", 20
        );
        PilgrimAssistantStore.WorkRouteDraft draftB = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_b", "声之形", 102, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 180,
                Arrays.asList(stopB1, stopB2), Collections.emptyList(), null
        );

        // 1. Nearby works (~556m apart) with 180 min remaining budget
        PilgrimAssistantStore.CrossWorkMergeRecommendation nearbyRec =
                PilgrimAssistantStore.evaluateCrossWorkMerge(draftA, draftB, 180);

        assertTrue(nearbyRec.worthMerging);
        assertTrue(nearbyRec.transferMinutes > 0);
        assertTrue(nearbyRec.transferMinutes <= 35);
        assertTrue(nearbyRec.summary.contains("轻音少女"));
        assertTrue(nearbyRec.summary.contains("声之形"));

        // Build merged draft with selected stops: only keep stopA1 and stopB2
        Set<String> selectedStops = new HashSet<>(Arrays.asList("轻音_旧校舍", "声之形_拱桥"));
        PilgrimAssistantStore.WorkRouteDraft mergedDraft =
                PilgrimAssistantStore.buildMergedDraft(draftA, draftB, selectedStops, 180);

        assertNotNull(mergedDraft);
        assertEquals(2, mergedDraft.activeStops.size());
        assertEquals("轻音_旧校舍", mergedDraft.activeStops.get(0).name);
        assertEquals("声之形_拱桥", mergedDraft.activeStops.get(1).name);
        assertTrue(mergedDraft.workName.contains("轻音少女"));
        assertTrue(mergedDraft.workName.contains("声之形"));
        assertTrue(mergedDraft.workName.contains("合并路线"));

        // 2. Far-apart works (> 50km apart, e.g. Kyoto vs Tokyo ~370km)
        TourAgentModels.AgentStopItem stopFar = new TourAgentModels.AgentStopItem(
                "秋叶原_神田明神", "", "", 35.7020, 139.7679, "", "", 500, 6, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "LoveLive!", 20
        );
        PilgrimAssistantStore.WorkRouteDraft draftFar = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_far", "LoveLive!", 103, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 180,
                Collections.singletonList(stopFar), Collections.emptyList(), null
        );

        PilgrimAssistantStore.CrossWorkMergeRecommendation farRec =
                PilgrimAssistantStore.evaluateCrossWorkMerge(draftA, draftFar, 180);

        assertFalse(farRec.worthMerging);

        // 3. Same work name should not prompt merge
        PilgrimAssistantStore.CrossWorkMergeRecommendation sameWorkRec =
                PilgrimAssistantStore.evaluateCrossWorkMerge(draftA, draftA, 180);
        assertFalse(sameWorkRec.worthMerging);
    }

    @Test
    public void evaluateInTripAlerts_detectsClosingSoonAndReturnOverflow() {
        // Stop 1: Verified normal (walk 10, stay 20 -> cost 30)
        TourAgentModels.AgentStopItem stop1 = new TourAgentModels.AgentStopItem(
                "旧校舍大门", "", "", 35.2031, 136.2335, "", "", 400, 10, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "09:00 - 17:00", "轻音少女", 20
        );
        // Stop 2: Closing soon (walk 15, stay 25 -> cost 40)
        TourAgentModels.AgentStopItem stop2Closing = new TourAgentModels.AgentStopItem(
                "酬德纪念馆", "", "", 35.2035, 136.2340, "", "", 500, 15, "proposed",
                PilgrimAssistantStore.HOURS_CLOSING_SOON, "16:00 停止入场", "轻音少女", 25
        );
        // Stop 3: Verified normal (walk 20, stay 30 -> cost 50, highest non-anchor drop candidate)
        TourAgentModels.AgentStopItem stop3 = new TourAgentModels.AgentStopItem(
                "水乡长廊", "", "", 35.2050, 136.2360, "", "", 800, 20, "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED, "全天开放", "轻音少女", 30
        );

        // Total minutes = 30 + 40 + 50 = 120 min. Budget = 90 min -> overflow = 30 min.
        PilgrimAssistantStore.WorkRouteDraft draft = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_alerts", "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 90,
                Arrays.asList(stop1, stop2Closing, stop3), Collections.emptyList(), null
        );

        List<PilgrimAssistantStore.InTripRiskAlert> alerts =
                PilgrimAssistantStore.evaluateInTripAlerts(draft);

        assertNotNull(alerts);
        assertEquals(2, alerts.size());

        // Alert 1: Closing soon alert
        PilgrimAssistantStore.InTripRiskAlert closingAlert = alerts.get(0);
        assertTrue(closingAlert.title.contains("关门风险提醒"));
        assertTrue(closingAlert.title.contains("酬德纪念馆"));
        assertTrue(closingAlert.impactSummary.contains("跳过该站可提前约 40 分钟"));
        assertNotNull(closingAlert.affectedStop);
        assertEquals("酬德纪念馆", closingAlert.affectedStop.name);
        assertEquals("跳过此站并重排", closingAlert.alternativeLabel);

        // Alert 2: Return deadline overflow alert
        PilgrimAssistantStore.InTripRiskAlert overflowAlert = alerts.get(1);
        assertTrue(overflowAlert.title.contains("返程时间预警"));
        assertTrue(overflowAlert.title.contains("30"));
        assertTrue(overflowAlert.impactSummary.contains("120 分钟"));
        assertTrue(overflowAlert.impactSummary.contains("30 分钟"));
        assertNotNull(overflowAlert.affectedStop);
        assertEquals("水乡长廊", overflowAlert.affectedStop.name);
        assertEquals("按建议舍站并重排", overflowAlert.alternativeLabel);
    }

    @Test
    public void stopItemJson_roundTripsOpenHoursAndWorkNameCleanly() {
        // 1. Round-trip stop with explicit closing_soon status and custom stayMinutes
        TourAgentModels.AgentStopItem fullItem = new TourAgentModels.AgentStopItem(
                "丰乡小学校舍旧馆",
                "滋贺县犬上郡丰乡町石畑518",
                "轻音部活动教室原型",
                35.2031,
                136.2335,
                "第1季第1话",
                "https://example.com/toyosato.jpg",
                450,
                6,
                "existing",
                PilgrimAssistantStore.HOURS_CLOSING_SOON,
                "16:30 停止入馆",
                "轻音少女",
                35
        );

        JsonObject json = fullItem.toJsonObject();
        assertNotNull(json);
        assertEquals("丰乡小学校舍旧馆", json.get("name").getAsString());
        assertEquals("closing_soon", json.get("open_hours_status").getAsString());
        assertEquals("16:30 停止入馆", json.get("open_hours_label").getAsString());
        assertEquals("轻音少女", json.get("work_name").getAsString());
        assertEquals(35, json.get("stay_minutes").getAsInt());

        TourAgentModels.AgentStopItem restoredFull = TourAgentModels.AgentStopItem.fromJson(json);
        assertNotNull(restoredFull);
        assertEquals(fullItem.name, restoredFull.name);
        assertEquals(fullItem.address, restoredFull.address);
        assertEquals(fullItem.description, restoredFull.description);
        assertNotNull(restoredFull.latitude);
        assertNotNull(restoredFull.longitude);
        assertEquals(fullItem.latitude, restoredFull.latitude, 0.0001);
        assertEquals(fullItem.longitude, restoredFull.longitude, 0.0001);
        assertEquals(fullItem.episode, restoredFull.episode);
        assertEquals(fullItem.imageUrl, restoredFull.imageUrl);
        assertEquals(fullItem.distanceMeters, restoredFull.distanceMeters);
        assertEquals(fullItem.walkMinutes, restoredFull.walkMinutes);
        assertEquals(fullItem.statusTag, restoredFull.statusTag);
        assertEquals(PilgrimAssistantStore.HOURS_CLOSING_SOON, restoredFull.openHoursStatus);
        assertEquals("16:30 停止入馆", restoredFull.openHoursLabel);
        assertEquals("轻音少女", restoredFull.workName);
        assertEquals(35, restoredFull.stayMinutes);
        assertTrue(restoredFull.hasCoordinates());

        // 2. Round-trip stop with unknown hours
        TourAgentModels.AgentStopItem unknownItem = new TourAgentModels.AgentStopItem(
                "丰乡酬德纪念馆",
                "",
                "",
                null,
                null,
                "",
                "",
                null,
                null,
                "proposed",
                PilgrimAssistantStore.HOURS_UNKNOWN,
                PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                "轻音少女",
                20
        );

        JsonObject unknownJson = unknownItem.toJsonObject();
        TourAgentModels.AgentStopItem restoredUnknown = TourAgentModels.AgentStopItem.fromJson(unknownJson);
        assertNotNull(restoredUnknown);
        assertEquals("丰乡酬德纪念馆", restoredUnknown.name);
        assertEquals(PilgrimAssistantStore.HOURS_UNKNOWN, restoredUnknown.openHoursStatus);
        assertEquals(PilgrimAssistantStore.UNKNOWN_HOURS_LABEL, restoredUnknown.openHoursLabel);
        assertEquals("轻音少女", restoredUnknown.workName);
        assertEquals(20, restoredUnknown.stayMinutes);
        assertFalse(restoredUnknown.hasCoordinates());

        // 3. Round-trip default verified stop (open_hours_status omitted in JSON when verified, default stay is 20)
        TourAgentModels.AgentStopItem defaultItem = new TourAgentModels.AgentStopItem(
                "校门前", "滋贺县", "", 35.2030, 136.2330, "", "", 100, 2, "proposed"
        );
        assertEquals(PilgrimAssistantStore.HOURS_VERIFIED, defaultItem.openHoursStatus);
        assertEquals(20, defaultItem.stayMinutes);

        JsonObject defaultJson = defaultItem.toJsonObject();
        assertFalse(defaultJson.has("open_hours_status"));
        assertFalse(defaultJson.has("stay_minutes"));

        TourAgentModels.AgentStopItem restoredDefault = TourAgentModels.AgentStopItem.fromJson(defaultJson);
        assertNotNull(restoredDefault);
        assertEquals(PilgrimAssistantStore.HOURS_VERIFIED, restoredDefault.openHoursStatus);
        assertEquals(20, restoredDefault.stayMinutes);
    }

    @Test
    public void workCandidateJson_roundTripsCorrectly() {
        PilgrimAssistantStore.WorkCandidate candidate = new PilgrimAssistantStore.WorkCandidate(
                "轻音少女", 101, "丰乡小学校舍旧馆", true, "片头曲取景地"
        );
        JsonObject json = candidate.toJson();
        PilgrimAssistantStore.WorkCandidate restored = PilgrimAssistantStore.WorkCandidate.fromJson(json);

        assertNotNull(restored);
        assertEquals("轻音少女", restored.workName);
        assertEquals(101, restored.subjectId);
        assertEquals("丰乡小学校舍旧馆", restored.spotName);
        assertTrue(restored.hasVerifiedSpotEvidence);
        assertEquals("片头曲取景地", restored.evidenceNote);
    }

    @Test
    public void workRouteDraftJson_roundTripsCorrectly() {
        TourAgentModels.AgentStopItem activeStop = new TourAgentModels.AgentStopItem(
                "丰乡小学旧馆", "", "", 35.2031, 136.2335, "", "", 400, 5, "existing",
                PilgrimAssistantStore.HOURS_VERIFIED, "", "轻音少女", 25
        );
        TourAgentModels.AgentStopItem backupStop = new TourAgentModels.AgentStopItem(
                "酬德纪念馆", "", "", 35.2035, 136.2340, "", "", 200, 3, "proposed",
                PilgrimAssistantStore.HOURS_UNKNOWN, PilgrimAssistantStore.UNKNOWN_HOURS_LABEL, "轻音少女", 20
        );

        PilgrimAssistantStore.WorkRouteDraft draft = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_123", "轻音少女", 101, PilgrimAssistantStore.DEPARTURE_MY_LOCATION, 120,
                Collections.singletonList(activeStop), Collections.singletonList(backupStop), "2026-11-30T10:00:00Z"
        );

        JsonObject json = draft.toJson();
        PilgrimAssistantStore.WorkRouteDraft restored = PilgrimAssistantStore.WorkRouteDraft.fromJson(json);

        assertNotNull(restored);
        assertEquals("draft_123", restored.draftKey);
        assertEquals("轻音少女", restored.workName);
        assertEquals(101, restored.subjectId);
        assertEquals(PilgrimAssistantStore.DEPARTURE_MY_LOCATION, restored.departureMode);
        assertEquals(120, restored.remainingMinutes);
        assertEquals("2026-11-30T10:00:00Z", restored.updatedAtIso);
        assertEquals(1, restored.activeStops.size());
        assertEquals("丰乡小学旧馆", restored.activeStops.get(0).name);
        assertEquals(1, restored.backupStops.size());
        assertEquals("酬德纪念馆", restored.backupStops.get(0).name);
    }

    @Test
    public void correctionMemoryJson_roundTripsCorrectly() {
        PilgrimAssistantStore.CorrectionMemory mem = new PilgrimAssistantStore.CorrectionMemory(
                "toyosato_elem", "轻音少女", "丰乡小学校舍旧馆", "2026-11-30T12:00:00.000Z"
        );
        JsonObject json = mem.toJson();
        PilgrimAssistantStore.CorrectionMemory restored = PilgrimAssistantStore.CorrectionMemory.fromJson(json);

        assertNotNull(restored);
        assertEquals("toyosato_elem", restored.locationKey);
        assertEquals("轻音少女", restored.correctedWork);
        assertEquals("丰乡小学校舍旧馆", restored.correctedSpot);
        assertEquals("2026-11-30T12:00:00.000Z", restored.savedAtIso);
    }

    @Test
    public void draftKeyForWork_producesConsistentKey() {
        String key1 = PilgrimAssistantStore.draftKeyForWork("轻音少女");
        String key2 = PilgrimAssistantStore.draftKeyForWork("轻音少女");
        String keyDifferent = PilgrimAssistantStore.draftKeyForWork("吹响！上低音号");

        assertNotNull(key1);
        assertEquals(12, key1.length());
        assertEquals(key1, key2);
        assertFalse(key1.equals(keyDifferent));
    }

    // =========================================================================
    // New Sites Pilgrimage Contract Unit Tests
    // =========================================================================

    @Test
    public void cloudDraftRevisionConflictAndMerge_stripsImagesAndResolves409Cleanly() {
        TourAgentModels.AgentStopItem stopWithImage = new TourAgentModels.AgentStopItem(
                "东京国际展示场正门",
                "江东区有明",
                "学园偶像同好会校舍外观",
                35.6298,
                139.7942,
                "第1话",
                "https://cdn.example.com/private-ref.jpg",
                300,
                4,
                "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED,
                "09:00 - 20:00",
                "虹咲学园",
                25,
                "pt_bigsight_1",
                296659,
                "https://anitabi.cn/map?bangumiId=296659"
        );
        TourAgentModels.AgentStopItem backupUnknown = new TourAgentModels.AgentStopItem(
                "台场海滨公园栈桥",
                "港区台场",
                "夜色看台",
                35.6305,
                139.7760,
                "",
                "https://cdn.example.com/should-never-sync.jpg",
                500,
                7,
                "proposed",
                PilgrimAssistantStore.HOURS_UNKNOWN,
                PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                "虹咲学园",
                20
        );

        PilgrimAssistantStore.Draft localSynced = new PilgrimAssistantStore.Draft(
                "draft_nijigasaki",
                "虹咲学园",
                296659,
                PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                180,
                Collections.singletonList(stopWithImage),
                Collections.singletonList(backupUnknown),
                "2026-12-01T06:00:00Z",
                "cloud_draft_01",
                2
        );
        assertTrue(localSynced.isCloudSynced());
        assertEquals("cloud_draft_01", localSynced.cloudId);
        assertEquals(2, localSynced.cloudRevision);

        // Round-trip local JSON preserves cloudId & cloudRevision
        PilgrimAssistantStore.WorkRouteDraft restored =
                PilgrimAssistantStore.WorkRouteDraft.fromJson(localSynced.toJson());
        assertNotNull(restored);
        assertEquals("cloud_draft_01", restored.cloudId);
        assertEquals(2, restored.cloudRevision);
        assertTrue(restored.isCloudSynced());

        // Cloud write payload NEVER contains image_url
        TourAgentModels.CloudDraft outboundCloud = localSynced.toCloudDraft(null);
        JsonObject writeJson = outboundCloud.toWriteJsonObject(localSynced.cloudRevision);
        String serializedWrite = new Gson().toJson(writeJson);
        assertEquals(2, writeJson.get("revision").getAsInt());
        assertFalse("Cloud draft payload must never emit image_url: " + serializedWrite,
                serializedWrite.contains("image_url"));
        assertFalse(serializedWrite.contains("should-never-sync.jpg"));

        // Simulate 409 conflict: server has revision 3 with different stops
        TourAgentModels.AgentStopItem cloudNewStop = new TourAgentModels.AgentStopItem(
                "梦之大桥", "江东区青海", "插曲舞台", 35.6269, 139.7808, "第2话", "",
                400, 5, "proposed", PilgrimAssistantStore.HOURS_VERIFIED, "", "虹咲学园", 20
        );
        TourAgentModels.CloudDraft serverRev3 = new TourAgentModels.CloudDraft(
                "cloud_draft_01",
                3,
                "虹咲台场新版路线",
                "虹咲学园",
                296659,
                "东京国际展示场正门",
                "pt_bigsight_1",
                "更新解说",
                Arrays.asList(cloudNewStop, backupUnknown),
                "2026-12-01T06:30:00Z"
        );

        PilgrimAssistantStore.DraftConflictComparison cmp =
                PilgrimAssistantStore.buildDraftConflictComparison(localSynced, serverRev3);
        assertEquals(2, cmp.localRevision);
        assertEquals(3, cmp.cloudRevision);
        assertTrue(cmp.localSummary.contains("东京国际展示场正门"));
        assertTrue(cmp.cloudSummary.contains("梦之大桥"));

        // Option A: 采用云端最新
        PilgrimAssistantStore.WorkRouteDraft adoptedCloud =
                PilgrimAssistantStore.resolveConflictUseCloud(localSynced, serverRev3);
        assertEquals("cloud_draft_01", adoptedCloud.cloudId);
        assertEquals(3, adoptedCloud.cloudRevision);
        assertEquals(1, adoptedCloud.activeStops.size());
        assertEquals("梦之大桥", adoptedCloud.activeStops.get(0).name);
        assertEquals(1, adoptedCloud.backupStops.size());

        // Option B: 基于最新版本覆盖保存 (keeps local stops, rebases revision to 3)
        PilgrimAssistantStore.WorkRouteDraft rebasedOverwrite =
                PilgrimAssistantStore.resolveConflictOverwriteWithLocal(localSynced, serverRev3);
        assertEquals("cloud_draft_01", rebasedOverwrite.cloudId);
        assertEquals(3, rebasedOverwrite.cloudRevision);
        assertEquals(1, rebasedOverwrite.activeStops.size());
        assertEquals("东京国际展示场正门", rebasedOverwrite.activeStops.get(0).name);

        // Cloud merge selections preserve both original drafts and emit draft_id + revision + stop_names
        PilgrimAssistantStore.WorkRouteDraft secondCloudDraft = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_second",
                "孤独摇滚！",
                328609,
                PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                180,
                Collections.singletonList(new TourAgentModels.AgentStopItem(
                        "下北泽站北口", "", "", 35.6616, 139.6666, "", "", 100, 2, "proposed")),
                Collections.emptyList(),
                "2026-12-01T06:10:00Z",
                "cloud_draft_02",
                4
        );
        Set<String> mergePick = new HashSet<>(Arrays.asList("东京国际展示场正门", "下北泽站北口"));
        List<TourAgentModels.DraftMergeSelection> selections =
                PilgrimAssistantStore.buildCloudMergeSelections(localSynced, secondCloudDraft, mergePick);
        assertEquals(2, selections.size());
        assertEquals("cloud_draft_01", selections.get(0).draftId);
        assertEquals(2, selections.get(0).revision);
        assertEquals(Collections.singletonList("东京国际展示场正门"), selections.get(0).stopNames);
        assertEquals("cloud_draft_02", selections.get(1).draftId);
        assertEquals(4, selections.get(1).revision);
        assertEquals(Collections.singletonList("下北泽站北口"), selections.get(1).stopNames);
    }

    @Test
    public void canRememberCorrectionAndVisionPartition_enforceFingerprintGateAndSourceLinks() {
        // Strict remember=true gating on user checkbox + non-empty imageFingerprint
        assertFalse(PilgrimAssistantStore.canRememberCorrection(false, "fp_sha256_abc123"));
        assertFalse(PilgrimAssistantStore.canRememberCorrection(true, null));
        assertFalse(PilgrimAssistantStore.canRememberCorrection(true, ""));
        assertFalse(PilgrimAssistantStore.canRememberCorrection(true, "   "));
        assertTrue(PilgrimAssistantStore.canRememberCorrection(true, "fp_sha256_abc123"));

        // VisionWorkCandidate partitioning into 已核实取景来源 vs 待核实线索
        TourAgentModels.VisionWorkCandidate verifiedCand = new TourAgentModels.VisionWorkCandidate(
                "LoveLive! 虹咲学园学园偶像同好会",
                296659,
                "东京国际展示场",
                true,
                "主角学园外观原型",
                "https://example.org/evidence/nijigasaki"
        );
        TourAgentModels.VisionWorkCandidate unverifiedClue = new TourAgentModels.VisionWorkCandidate(
                "命运石之门",
                0,
                "有明会展走廊",
                false,
                "建筑玻璃幕墙风格近似",
                ""
        );
        PilgrimAssistantStore.VisionCandidatePartition part =
                PilgrimAssistantStore.partitionVisionCandidates(
                        Arrays.asList(verifiedCand, unverifiedClue),
                        null
                );
        assertEquals(1, part.verifiedSources.size());
        assertEquals("东京国际展示场", part.verifiedSources.get(0).spotName);
        assertEquals("https://example.org/evidence/nijigasaki", part.verifiedSources.get(0).sourceUrl);
        assertEquals(1, part.unverifiedClues.size());
        assertEquals("命运石之门", part.unverifiedClues.get(0).workName);
        assertFalse(part.unverifiedClues.get(0).verifiedSpotEvidence);
    }

    @Test
    public void presentSceneEvidenceAndOutboundIntent_separateStatusesAndEnforceUnverifiedShotTag() {
        TourAgentModels.AgentContextSnapshot sceneCtx = new TourAgentModels.AgentContextSnapshot(
                "home_result", "孤独摇滚！", 328609, "下北泽 SHELTER", "", 35.6616, 139.6666, 0, "", null, null, "", ""
        ).withSpotConfirmed(true, "pt_shelter");

        assertEquals("ask_scene", PilgrimAssistantStore.resolveOutboundChatIntent("", "这里早上几点拍照光线最好？", sceneCtx));
        assertEquals("explain_detail", PilgrimAssistantStore.resolveOutboundChatIntent("explain_detail", "查看详细解读", sceneCtx));
        assertEquals("nearby_spots", PilgrimAssistantStore.resolveOutboundChatIntent("", "查一下附近同作机位", sceneCtx));
        assertEquals("plan_route", PilgrimAssistantStore.resolveOutboundChatIntent("", "帮我排一条顺路路线", sceneCtx));

        // 1. Verified work + spot + shot
        TourAgentModels.SceneEvidence verifiedShot = new TourAgentModels.SceneEvidence(
                "verified",
                "verified",
                "verified",
                "孤独摇滚！",
                "https://bgm.tv/subject/328609",
                "2022-10-08",
                "",
                "下北泽 SHELTER",
                "第8话",
                1105,
                "",
                "https://example.org/scene/ep8",
                "地下演出入口台阶"
        );
        PilgrimAssistantStore.SceneEvidencePresentation verifiedPres =
                PilgrimAssistantStore.presentSceneEvidence(verifiedShot, sceneCtx, true);
        assertTrue(verifiedPres.workVerified);
        assertTrue(verifiedPres.spotVerified);
        assertTrue(verifiedPres.sceneVerified);
        assertEquals("第8话", verifiedPres.episodeLabel);
        assertEquals("18:25", verifiedPres.timestampLabel);
        assertEquals("https://example.org/scene/ep8", verifiedPres.sourceUrl);
        assertEquals("", verifiedPres.unverifiedTag);

        // 2. Verified work & spot, unverified shot -> MUST display exact 此点位对应的具体桥段待核实
        TourAgentModels.SceneEvidence unverifiedShot = new TourAgentModels.SceneEvidence(
                "verified",
                "verified",
                "unverified",
                "孤独摇滚！",
                "",
                "",
                "",
                "下北泽 SHELTER",
                "第8话",
                1105,
                "",
                "https://example.org/should-hide-when-unverified",
                ""
        );
        PilgrimAssistantStore.SceneEvidencePresentation unverifiedPres =
                PilgrimAssistantStore.presentSceneEvidence(unverifiedShot, sceneCtx, true);
        assertTrue(unverifiedPres.workVerified);
        assertTrue(unverifiedPres.spotVerified);
        assertFalse(unverifiedPres.sceneVerified);
        assertEquals("", unverifiedPres.episodeLabel);
        assertEquals("", unverifiedPres.sourceUrl);
        assertEquals("此点位对应的具体桥段待核实", unverifiedPres.unverifiedTag);

        // 3. Offline / null SceneEvidence -> also enforces exact 此点位对应的具体桥段待核实
        PilgrimAssistantStore.SceneEvidencePresentation offlinePres =
                PilgrimAssistantStore.presentSceneEvidence(null, sceneCtx, true);
        assertFalse(offlinePres.sceneVerified);
        assertEquals("此点位对应的具体桥段待核实", offlinePres.unverifiedTag);
    }

    @Test
    public void routePreviewHelpers_enforceOptInCurrentLocationCapSixStopsAndRenderAllFiveStatuses() {
        List<TourAgentModels.AgentStopItem> sevenStops = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            sevenStops.add(new TourAgentModels.AgentStopItem(
                    "机位" + i, "", "", 35.60 + i * 0.001, 139.70 + i * 0.001, "", "",
                    200, 3, "proposed", PilgrimAssistantStore.HOURS_VERIFIED, "", "测试作品", 20
            ));
        }
        PilgrimAssistantStore.WorkRouteDraft draft = new PilgrimAssistantStore.WorkRouteDraft(
                "draft_7", "测试作品", 100, PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT, 180,
                sevenStops, Collections.emptyList(), null
        );
        TimeZone tokyoTz = TimeZone.getTimeZone("GMT+09:00");
        String departIso = PilgrimAssistantStore.formatIsoWithTimezone(1_764_570_000_000L, tokyoTz);
        String returnIso = PilgrimAssistantStore.formatIsoPlusMinutes(1_764_570_000_000L, 180, tokyoTz);
        assertTrue(departIso.endsWith("+09:00"));
        assertTrue(returnIso.endsWith("+09:00"));

        // Default (not opted in): confirmed_spot, use_current_location omitted/false, capped at 6 stops
        TourAgentModels.RoutePreviewRequest defaultReq = PilgrimAssistantStore.buildRoutePreviewRequest(
                draft, null, false, departIso, returnIso, null
        );
        assertEquals(TourAgentModels.RoutePreviewRequest.START_KIND_CONFIRMED_SPOT, defaultReq.startKind);
        assertFalse(defaultReq.useCurrentLocation);
        assertEquals(6, defaultReq.stops.size());

        // Explicit user opt-in: current_location + use_current_location=true
        TourAgentModels.RoutePreviewRequest optInReq = PilgrimAssistantStore.buildRoutePreviewRequest(
                draft, null, true, departIso, null, Collections.singletonList("待确认神社")
        );
        JsonObject optInJson = optInReq.toJsonObject();
        assertEquals("current_location", optInJson.get("start_kind").getAsString());
        assertTrue(optInJson.get("use_current_location").getAsBoolean());
        assertEquals(1, optInReq.includeUnverifiedNames.size());

        // All 5 RoutePreviewResult statuses
        TourAgentModels.AgentStopItem sampleStop = sevenStops.get(0);
        TourAgentModels.RoutePreviewResult.ScheduledStop sched =
                new TourAgentModels.RoutePreviewResult.ScheduledStop(
                        sampleStop, "2026-12-01T10:00:00+09:00", "2026-12-01T10:25:00+09:00",
                        PilgrimAssistantStore.HOURS_VERIFIED, "09:00-17:00", "", ""
                );
        TourAgentModels.RoutePreviewResult.AlternativeStop altUnknown =
                new TourAgentModels.RoutePreviewResult.AlternativeStop(
                        new TourAgentModels.AgentStopItem("未知营业纪念馆", "", "", 35.61, 139.71, "", "",
                                300, 4, "proposed", PilgrimAssistantStore.HOURS_UNKNOWN, "开放时间待确认", "测试作品", 20),
                        "开放时间待确认",
                        PilgrimAssistantStore.HOURS_UNKNOWN,
                        "开放时间待确认"
                );

        // 1) scheduled
        PilgrimAssistantStore.RoutePreviewPresentation pScheduled =
                PilgrimAssistantStore.presentRoutePreviewResult(new TourAgentModels.RoutePreviewResult(
                        TourAgentModels.RoutePreviewResult.STATUS_SCHEDULED, "walk",
                        Collections.singletonList(sched), Collections.emptyList(), "2026-12-01T11:00:00+09:00", null
                ));
        assertFalse(pScheduled.isNavigationFallback);
        assertFalse(pScheduled.hasReturnConflict);
        assertEquals(1, pScheduled.scheduledStops.size());
        assertNoBannedTerms(pScheduled.noticeText);

        // 2) navigation_unavailable
        PilgrimAssistantStore.RoutePreviewPresentation pNavUnavail =
                PilgrimAssistantStore.presentRoutePreviewResult(new TourAgentModels.RoutePreviewResult(
                        TourAgentModels.RoutePreviewResult.STATUS_NAVIGATION_UNAVAILABLE, "",
                        Collections.emptyList(), Collections.emptyList(), "", null
                ));
        assertTrue(pNavUnavail.isNavigationFallback);
        assertNoBannedTerms(pNavUnavail.noticeText);

        // 3) no_eligible_stops & 4) opening_hours_conflict -> move unknown alternatives to backup
        PilgrimAssistantStore.RoutePreviewPresentation pNoEligible =
                PilgrimAssistantStore.presentRoutePreviewResult(new TourAgentModels.RoutePreviewResult(
                        TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS, "",
                        Collections.emptyList(), Collections.singletonList(altUnknown), "", null
                ));
        assertTrue(pNoEligible.requiresUnverifiedSelection);
        assertTrue(pNoEligible.noticeText.contains(PilgrimAssistantStore.BACKUP_UNKNOWN_SECTION_TITLE));

        PilgrimAssistantStore.RoutePreviewPresentation pHoursConflict =
                PilgrimAssistantStore.presentRoutePreviewResult(new TourAgentModels.RoutePreviewResult(
                        TourAgentModels.RoutePreviewResult.STATUS_OPENING_HOURS_CONFLICT, "",
                        Collections.singletonList(sched), Collections.singletonList(altUnknown), "", null
                ));
        assertTrue(pHoursConflict.requiresUnverifiedSelection);
        PilgrimAssistantStore.WorkRouteDraft withBackupMerged =
                PilgrimAssistantStore.mergePreviewAlternativesIntoBackup(draft, pHoursConflict.unverifiedAlternatives);
        assertEquals(1, withBackupMerged.backupStops.size());
        assertEquals("未知营业纪念馆", withBackupMerged.backupStops.get(0).name);

        // 5) return_conflict -> preserves draft stops until user explicitly accepts drop suggestion
        TourAgentModels.RoutePreviewResult.DropSuggestion drop =
                new TourAgentModels.RoutePreviewResult.DropSuggestion("机位6", 38, "2026-12-01T12:40:00+09:00", true);
        PilgrimAssistantStore.RoutePreviewPresentation pReturnConflict =
                PilgrimAssistantStore.presentRoutePreviewResult(new TourAgentModels.RoutePreviewResult(
                        TourAgentModels.RoutePreviewResult.STATUS_RETURN_CONFLICT, "walk",
                        Collections.singletonList(sched), Collections.emptyList(), "2026-12-01T13:18:00+09:00", drop
                ));
        assertTrue(pReturnConflict.hasReturnConflict);
        assertNotNull(pReturnConflict.dropSuggestion);
        assertEquals("机位6", pReturnConflict.dropSuggestion.stopName);
        assertEquals(38, pReturnConflict.dropSuggestion.savedMinutes);
        assertTrue(pReturnConflict.dropSuggestion.satisfiesReturn);
        assertTrue(pReturnConflict.dropSuggestionText.contains("机位6"));
        assertTrue(pReturnConflict.dropSuggestionText.contains("38"));
        assertEquals(7, draft.activeStops.size()); // Unmutated!

        PilgrimAssistantStore.WorkRouteDraft afterUserConfirmedDrop =
                PilgrimAssistantStore.applyAcceptedDropSuggestion(draft, "机位6");
        assertEquals(6, afterUserConfirmedDrop.activeStops.size());
    }

    @Test
    public void actionPrepareReorderDiffAndFriendlyErrors_renderBeforeAfterAndDeEngineeredCopy() {
        List<TourAgentModels.OrderedStopRef> prevOrder = Arrays.asList(
                new TourAgentModels.OrderedStopRef(11, "秋叶原无线电会馆"),
                new TourAgentModels.OrderedStopRef(12, "神田明神"),
                new TourAgentModels.OrderedStopRef(13, "柳森神社")
        );
        List<TourAgentModels.OrderedStopRef> nextOrder = Arrays.asList(
                new TourAgentModels.OrderedStopRef(13, "柳森神社"),
                new TourAgentModels.OrderedStopRef(11, "秋叶原无线电会馆"),
                new TourAgentModels.OrderedStopRef(12, "神田明神")
        );

        TourAgentModels.ActionPrepareResult reorderPrep = new TourAgentModels.ActionPrepareResult(
                "card_reorder_1",
                "prop_reorder_99",
                "hash_reorder_99",
                "travel_plan_reorder_stops",
                "重排站点预览",
                "",
                "pending_confirmation",
                42,
                "秋叶原一日巡礼",
                "东京",
                "",
                0,
                false,
                "确认调整顺序",
                "暂不调整",
                Collections.emptyList(),
                prevOrder,
                nextOrder
        );

        PilgrimAssistantStore.ReorderDiffPresentation reorderPres =
                PilgrimAssistantStore.presentActionPrepare(reorderPrep);
        assertTrue(reorderPres.hasReorderDiff);
        assertEquals("秋叶原一日巡礼", reorderPres.targetPlanLabel);
        assertEquals("1.秋叶原无线电会馆 → 2.神田明神 → 3.柳森神社", reorderPres.beforeOrderText);
        assertEquals("1.柳森神社 → 2.秋叶原无线电会馆 → 3.神田明神", reorderPres.afterOrderText);
        assertNoBannedTerms(reorderPres.countsSummary);

        // Legacy route-missing 404 vs domain 404
        TourAgentApiClient.SitesApiException legacyHtml404 =
                new TourAgentApiClient.SitesApiException(404, "Not Found", "404", "<html>404 Not Found</html>");
        TourAgentApiClient.SitesApiException domainPlan404 =
                new TourAgentApiClient.SitesApiException(
                        404,
                        "行程不存在",
                        "plan_not_found",
                        "{\"success\":false,\"error_code\":\"plan_not_found\",\"message\":\"行程不存在\"}"
                );
        TourAgentApiClient.SitesApiException auth401 =
                new TourAgentApiClient.SitesApiException(401, "未登录", "unauthorized", "{\"success\":false}");
        TourAgentApiClient.SitesApiException conflict409 =
                new TourAgentApiClient.SitesApiException(409, "预览已过期", "proposal_conflict", "{\"success\":false}");

        assertTrue(PilgrimAssistantStore.isRouteMissingOnLegacyServer(legacyHtml404));
        assertFalse(PilgrimAssistantStore.isRouteMissingOnLegacyServer(domainPlan404));

        String msg401 = PilgrimAssistantStore.formatFriendlySitesError(auth401, "默认提示");
        String msg404 = PilgrimAssistantStore.formatFriendlySitesError(domainPlan404, "默认提示");
        String msg409 = PilgrimAssistantStore.formatFriendlySitesError(conflict409, "默认提示");
        assertTrue(msg401.contains("登录"));
        assertTrue(msg404.contains("不存在") || msg404.contains("不属于当前登录账号"));
        assertTrue(msg409.contains("过期") || msg409.contains("变化"));

        String scrubbed = PilgrimAssistantStore.scrubTechnicalJargon(
                "来自 Bangumi 与 Anitabi 的 JSON API HTTP SSE SQLite Valhalla ECDSA Bearer Nonce 说明"
        );
        assertNoBannedTerms(scrubbed);
        assertNoBannedTerms(msg401);
        assertNoBannedTerms(msg404);
        assertNoBannedTerms(msg409);
    }

    @Test
    public void partitionVisionCandidates_ordersByLandmarkRelationTierAndMapsSemanticBadges() {
        List<TourAgentModels.VisionWorkCandidate> raw = Arrays.asList(
                new TourAgentModels.VisionWorkCandidate("AI 推测作品", 0, "彩虹大桥", false, "AI 推测 · 待核实", "", ""),
                new TourAgentModels.VisionWorkCandidate("联网线索作品", 9001, "彩虹大桥", false, "联网找到的地标线索 · 待核实", "", "web_search"),
                new TourAgentModels.VisionWorkCandidate("虹咲学园第二季", 336624, "彩虹大桥", false, "官方联名或展览", "", "collaboration"),
                new TourAgentModels.VisionWorkCandidate("官方巡礼作品", 8002, "彩虹大桥", false, "官方巡礼关联 · 分镜待核实", "", "pilgrimage"),
                new TourAgentModels.VisionWorkCandidate("东京地震8.0", 1728, "彩虹大桥", true, "取景 · 第 1 集", "https://example.com/s", "scene")
        );

        PilgrimAssistantStore.VisionCandidatePartition part =
                PilgrimAssistantStore.partitionVisionCandidates(raw, Collections.emptyList());

        assertEquals(1, part.verifiedSources.size());
        assertEquals("东京地震8.0", part.verifiedSources.get(0).workName);
        assertEquals("已核实取景", PilgrimAssistantStore.candidateRelationBadgeLabel(part.verifiedSources.get(0)));

        assertEquals(4, part.unverifiedClues.size());
        assertEquals("官方巡礼作品", part.unverifiedClues.get(0).workName);
        assertEquals("官方巡礼关联", PilgrimAssistantStore.candidateRelationBadgeLabel(part.unverifiedClues.get(0)));
        assertTrue(PilgrimAssistantStore.isOfficialAssociationCandidate(part.unverifiedClues.get(0)));

        assertEquals("虹咲学园第二季", part.unverifiedClues.get(1).workName);
        assertEquals("官方联名或展览", PilgrimAssistantStore.candidateRelationBadgeLabel(part.unverifiedClues.get(1)));
        assertTrue(PilgrimAssistantStore.isOfficialAssociationCandidate(part.unverifiedClues.get(1)));

        assertEquals("联网线索作品", part.unverifiedClues.get(2).workName);
        assertEquals("联网线索待核实", PilgrimAssistantStore.candidateRelationBadgeLabel(part.unverifiedClues.get(2)));
        assertFalse(PilgrimAssistantStore.isOfficialAssociationCandidate(part.unverifiedClues.get(2)));

        assertEquals("AI 推测作品", part.unverifiedClues.get(3).workName);
        assertEquals("待核实线索", PilgrimAssistantStore.candidateRelationBadgeLabel(part.unverifiedClues.get(3)));
    }

    @Test
    public void summarizeRouteStops_computesDurationClosingRiskAndHoursBadges() {
        List<TourAgentModels.AgentStopItem> stops = Arrays.asList(
                new TourAgentModels.AgentStopItem(
                        "须贺神社阶梯", "新宿区须贺町", "经典取景地", 35.6852, 139.7224,
                        "剧场版", "", 0, 0, "existing",
                        PilgrimAssistantStore.HOURS_VERIFIED, "全天开放", "你的名字。", 20
                ),
                new TourAgentModels.AgentStopItem(
                        "国立新美术馆", "港区六本木", "咖啡厅取景", 35.6653, 139.7264,
                        "剧场版", "", 1200, 15, "proposed",
                        PilgrimAssistantStore.HOURS_CLOSING_SOON, "18:00 闭馆", "你的名字。", 30
                ),
                new TourAgentModels.AgentStopItem(
                        "信浓町天桥", "新宿区信浓町", "黄昏通话桥段", 35.6801, 139.7202,
                        "剧场版", "", 600, 10, "proposed",
                        PilgrimAssistantStore.HOURS_UNKNOWN, "", "你的名字。", 15
                )
        );

        PilgrimAssistantStore.RouteCardSummary summary = PilgrimAssistantStore.summarizeRouteStops(stops);
        assertEquals(3, summary.stopCount);
        assertEquals(25, summary.totalWalkMinutes);
        assertEquals(65, summary.totalStayMinutes);
        assertEquals(90, summary.totalEstimatedMinutes);
        assertEquals(1, summary.closingSoonCount);
        assertEquals(1, summary.unknownHoursCount);
        assertEquals("共 3 站 · 约 1 小时 30 分钟", summary.durationLabel);
        assertEquals("1 站临近关门 · 1 站开放时间待确认", summary.riskLabel);
        assertNoBannedTerms(summary.durationLabel);
        assertNoBannedTerms(summary.riskLabel);

        assertEquals("全天开放", PilgrimAssistantStore.formatStopHoursBadge(stops.get(0)));
        assertEquals("临近关门 · 18:00 闭馆", PilgrimAssistantStore.formatStopHoursBadge(stops.get(1)));
        assertEquals("开放时间待确认", PilgrimAssistantStore.formatStopHoursBadge(stops.get(2)));
    }

    private static void assertNoBannedTerms(String text) {
        for (String term : BANNED_UI_TERMS) {
            assertFalse("UI copy must never expose '" + term + "' in: " + text,
                    text.toLowerCase().contains(term.toLowerCase()));
        }
    }
}
