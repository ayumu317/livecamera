package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Unit tests covering PilgrimAssistantStore domain logic, DoubaoVisionClient gateway
 * fallback parsing, and TourAgentModels open hours / work route draft serialization.
 */
public class PilgrimAssistantStoreTest {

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
        assertFalse(defaultJson.has("open_hours_status")); // verified is default, omitted
        assertFalse(defaultJson.has("stay_minutes")); // 20 is default, omitted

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
}
