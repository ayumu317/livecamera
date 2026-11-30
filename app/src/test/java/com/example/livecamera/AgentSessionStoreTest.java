package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests for {@link AgentSessionStore} and {@link TourAgentModels.AgentCard} /
 * {@link TourAgentModels.AgentChatMessage} JSON serialization.
 */
public class AgentSessionStoreTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void projectCrud_deleteMovesSessionsToUnassignedWithoutLosingThem() {
        AgentSessionStore store = new AgentSessionStore(tempFolder.getRoot());
        String user = "pilgrim_alice";

        // Create with whitespace & deduplication
        AgentSessionStore.AgentProject kyoto = store.createProject(user, "  京都圣地巡礼  ", null);
        assertNotNull(kyoto);
        assertEquals("京都圣地巡礼", kyoto.name);
        assertEquals(AgentSessionStore.PROJECT_COLOR_PALETTE.get(0), kyoto.colorHex);

        AgentSessionStore.AgentProject duplicate = store.createProject(user, "京都圣地巡礼", "#D97706");
        assertEquals(kyoto.id, duplicate.id);
        assertEquals(1, store.listProjects(user).size());

        // Second project gets next palette color and caps long name cleanly
        AgentSessionStore.AgentProject longNamed = store.createProject(
                user,
                "这是一个超过二十四个字符长度限制的超长巡礼项目分类名称测试",
                "#059669"
        );
        assertTrue(longNamed.name.length() <= AgentSessionStore.MAX_PROJECT_NAME_LENGTH);
        assertEquals("#059669", longNamed.colorHex);
        assertEquals(2, store.listProjects(user).size());

        // Rename project
        assertTrue(store.renameProject(user, kyoto.id, "宇治与京都巡礼"));
        AgentSessionStore.AgentProject found = store.findProject(user, kyoto.id);
        assertNotNull(found);
        assertEquals("宇治与京都巡礼", found.name);
        // Reject rename colliding with existing project or blank name
        assertFalse(store.renameProject(user, kyoto.id, longNamed.name));
        assertFalse(store.renameProject(user, kyoto.id, "   "));

        // Save two sessions in kyoto project and one in longNamed project
        AgentSessionStore.SavedSession s1 = new AgentSessionStore.SavedSession(
                "sess_k1", "宇治桥行程", kyoto.id, "宇治桥怎么去", false,
                "2026-11-30T08:00:00.000Z", "2026-11-30T08:10:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(), Collections.emptyList()
        );
        AgentSessionStore.SavedSession s2 = new AgentSessionStore.SavedSession(
                "sess_k2", "伏见稻荷机位", kyoto.id, "千本鸟居拍照时间", true,
                "2026-11-30T09:00:00.000Z", "2026-11-30T09:10:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(), Collections.emptyList()
        );
        AgentSessionStore.SavedSession s3 = new AgentSessionStore.SavedSession(
                "sess_other", "东京秋叶原", longNamed.id, "神田明神路线", false,
                "2026-11-30T07:00:00.000Z", "2026-11-30T07:10:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(), Collections.emptyList()
        );
        store.saveOrUpdateSession(user, s1);
        store.saveOrUpdateSession(user, s2);
        store.saveOrUpdateSession(user, s3);

        // Delete kyoto project -> sessions s1 and s2 MUST remain and move to "" (未归类)
        assertTrue(store.deleteProject(user, kyoto.id));
        assertNull(store.findProject(user, kyoto.id));
        assertEquals(1, store.listProjects(user).size());

        assertEquals(3, store.listSessions(user).size());
        AgentSessionStore.SavedSession restored1 = store.getSession(user, "sess_k1");
        AgentSessionStore.SavedSession restored2 = store.getSession(user, "sess_k2");
        AgentSessionStore.SavedSession restored3 = store.getSession(user, "sess_other");
        assertNotNull(restored1);
        assertNotNull(restored2);
        assertNotNull(restored3);
        assertEquals("", restored1.projectId);
        assertEquals("", restored2.projectId);
        assertTrue(restored2.pinned);
        assertEquals(longNamed.id, restored3.projectId);
    }

    @Test
    public void sessionRoundTrip_preservesMessagesAllCardTypesSummaryAndContext() {
        File dir = tempFolder.getRoot();
        AgentSessionStore writer = new AgentSessionStore(dir);
        String user = "pilgrim_roundtrip";

        TourAgentModels.AgentStopItem spotStop = new TourAgentModels.AgentStopItem(
                "丰乡小学校舍旧馆",
                "滋贺县犬上郡丰乡町石畑518",
                "樱高轻音部旧校舍原型",
                35.2031,
                136.2335,
                "第1季第1话",
                "https://example.com/toyosato.jpg",
                420,
                6,
                "existing",
                PilgrimAssistantStore.HOURS_CLOSING_SOON,
                "16:30 停止入馆",
                "轻音少女",
                30
        );
        TourAgentModels.AgentStopItem routeStop = new TourAgentModels.AgentStopItem(
                "丰乡酬德纪念馆",
                "滋贺县犬上郡丰乡町",
                "周边展陈与旅游问询处",
                35.2036,
                136.2341,
                "第1季第4话",
                "",
                200,
                3,
                "proposed",
                PilgrimAssistantStore.HOURS_UNKNOWN,
                PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                "轻音少女",
                20
        );

        TourAgentModels.AgentCard spotListCard = new TourAgentModels.AgentCard(
                "spot_list", "card_spot_1", "", "", "",
                "周边取景机位", "共找到 1 处核心机位", "ready",
                0, "", false, "", "",
                Collections.singletonList(spotStop), null, null,
                "discovery", "靠近丰乡小学核心区域"
        );
        TourAgentModels.AgentCard routeDraftCard = new TourAgentModels.AgentCard(
                "route_draft", "card_route_1", "", "", "",
                "轻音少女半日巡礼草稿", "预计步行 9 分钟", "draft",
                0, "", false, "", "",
                null, Arrays.asList(spotStop, routeStop), null,
                "planning", "先看旧校舍再逛酬德纪念馆"
        );
        TourAgentModels.AgentCard actionProposalCard = new TourAgentModels.AgentCard(
                "action_proposal", "card_act_1", "prop_9981", "hash_abcdef1234",
                "append_stops", "确认加入行程《滋贺巡礼》", "将追加 2 个机位", "pending",
                42, "滋贺巡礼", true, "确认写入行程", "稍后再说",
                null, null, Arrays.asList(spotStop, routeStop),
                "confirm", "写入后可在行程页继续排序"
        );

        List<TourAgentModels.AgentChatMessage> messages = Arrays.asList(
                new TourAgentModels.AgentChatMessage(true, "帮我整理丰乡小学周边机位并排一条路线", null, "chat"),
                new TourAgentModels.AgentChatMessage(
                        false,
                        "已为你整理《轻音少女》丰乡核心机位和半日步行路线草稿。",
                        Arrays.asList(spotListCard, routeDraftCard, actionProposalCard),
                        "live"
                )
        );

        PilgrimAssistantStore.WorkCandidate candidate = new PilgrimAssistantStore.WorkCandidate(
                "轻音少女", 101, "丰乡小学校舍旧馆", true, "片头曲实景原型"
        );
        TourAgentModels.AgentDiaryDigest diary = new TourAgentModels.AgentDiaryDigest(
                "轻音少女", "丰乡小学", "2026-11-29", "上午光线柔和适合拍阶梯兔子雕像"
        );
        TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                "detail", "轻音少女", 101, "丰乡小学校舍旧馆", "滋贺县犬上郡",
                35.2031, 136.2335, 42, "滋贺巡礼",
                Collections.singletonList(spotStop),
                Collections.singletonList(diary),
                "帮我排路线", "route_plan",
                "doubao-vision-pro", false, "", true,
                Collections.singletonList(candidate)
        );

        AgentSessionStore.SavedSession original = new AgentSessionStore.SavedSession(
                "sess_full_01",
                "轻音少女丰乡巡礼",
                "",
                "",
                true,
                "2026-11-30T08:00:00.000Z",
                "2026-11-30T09:30:00.000Z",
                "此前已确认作品为《轻音少女》，偏好步行优先并避开闭馆风险。",
                4,
                2,
                snapshot,
                messages
        );

        writer.saveOrUpdateSession(user, original);

        // Read back through a fresh AgentSessionStore instance from disk
        AgentSessionStore reader = new AgentSessionStore(dir);
        AgentSessionStore.SavedSession restored = reader.getSession(user, "sess_full_01");
        assertNotNull(restored);
        assertEquals("sess_full_01", restored.sessionId);
        assertEquals("轻音少女丰乡巡礼", restored.title);
        assertTrue(restored.pinned);
        assertEquals("2026-11-30T08:00:00.000Z", restored.createdAtIso);
        assertEquals("2026-11-30T09:30:00.000Z", restored.updatedAtIso);
        assertEquals("此前已确认作品为《轻音少女》，偏好步行优先并避开闭馆风险。", restored.compressedSummary);
        assertEquals(4, restored.foldedTurnCount);
        assertEquals(2, restored.compressionCount);
        assertTrue(restored.previewText.contains("丰乡核心机位"));

        // Verify AgentContextSnapshot round-trip
        assertEquals("detail", restored.contextSnapshot.sourceScreen);
        assertEquals("轻音少女", restored.contextSnapshot.animeName);
        assertEquals(101, restored.contextSnapshot.subjectId);
        assertEquals("丰乡小学校舍旧馆", restored.contextSnapshot.locationName);
        assertEquals(42, restored.contextSnapshot.travelPlanId);
        assertTrue(restored.contextSnapshot.spotConfirmed);
        assertEquals(1, restored.contextSnapshot.workCandidates.size());
        assertEquals("轻音少女", restored.contextSnapshot.workCandidates.get(0).workName);
        assertEquals(1, restored.contextSnapshot.diaryEntries.size());

        // Verify messages and all 3 AgentCard types
        assertEquals(2, restored.messages.size());
        assertTrue(restored.messages.get(0).fromUser);
        assertEquals("帮我整理丰乡小学周边机位并排一条路线", restored.messages.get(0).text);

        TourAgentModels.AgentChatMessage assistantMsg = restored.messages.get(1);
        assertFalse(assistantMsg.fromUser);
        assertEquals("live", assistantMsg.mode);
        assertEquals(3, assistantMsg.cards.size());

        TourAgentModels.AgentCard rSpot = assistantMsg.cards.get(0);
        assertEquals("spot_list", rSpot.type);
        assertEquals(1, rSpot.spots.size());
        assertEquals("丰乡小学校舍旧馆", rSpot.spots.get(0).name);
        assertEquals(PilgrimAssistantStore.HOURS_CLOSING_SOON, rSpot.spots.get(0).openHoursStatus);
        assertEquals(30, rSpot.spots.get(0).stayMinutes);

        TourAgentModels.AgentCard rRoute = assistantMsg.cards.get(1);
        assertEquals("route_draft", rRoute.type);
        assertEquals(2, rRoute.stops.size());
        assertEquals("丰乡酬德纪念馆", rRoute.stops.get(1).name);
        assertEquals(PilgrimAssistantStore.HOURS_UNKNOWN, rRoute.stops.get(1).openHoursStatus);

        TourAgentModels.AgentCard rAction = assistantMsg.cards.get(2);
        assertEquals("action_proposal", rAction.type);
        assertEquals("prop_9981", rAction.proposalId);
        assertEquals("hash_abcdef1234", rAction.proposalHash);
        assertEquals("append_stops", rAction.actionType);
        assertEquals("pending", rAction.status);
        assertEquals(42, rAction.targetPlanId);
        assertEquals("滋贺巡礼", rAction.targetPlanTitle);
        assertTrue(rAction.requiresLogin);
        assertEquals("确认写入行程", rAction.confirmLabel);
        assertEquals("稍后再说", rAction.cancelLabel);
        assertEquals(2, rAction.items.size());
    }

    @Test
    public void assignAndFilterSessions_supportsAllUnassignedProjectAndKeywordSearch() {
        AgentSessionStore store = new AgentSessionStore(tempFolder.getRoot());
        String user = "pilgrim_filter";

        AgentSessionStore.AgentProject projUji = store.createProject(user, "宇治吹奏部", "#4666F6");
        AgentSessionStore.AgentProject projTokyo = store.createProject(user, "Tokyo 下北泽", "#DB2777");

        AgentSessionStore.SavedSession sUji = new AgentSessionStore.SavedSession(
                "s_uji", "京吹取景地笔记", "", "大吉山夜景机位", false,
                "2026-11-30T08:00:00.000Z", "2026-11-30T08:30:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(),
                Collections.singletonList(new TourAgentModels.AgentChatMessage(
                        true, "大吉山展望台几点上去看夕阳最合适？", null, "chat"
                ))
        );
        AgentSessionStore.SavedSession sBocchi = new AgentSessionStore.SavedSession(
                "s_bocchi", "孤独摇滚 LIVE HOUSE", "", "SHELTER 门口拍照礼仪", false,
                "2026-11-30T09:00:00.000Z", "2026-11-30T09:30:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(),
                Collections.singletonList(new TourAgentModels.AgentChatMessage(
                        true, "Shimokitazawa Shelter 怎么走不打扰排队观众？", null, "chat"
                ))
        );
        AgentSessionStore.SavedSession sUnassigned = new AgentSessionStore.SavedSession(
                "s_free", "随手问路", "", "新干线换乘建议", false,
                "2026-11-30T10:00:00.000Z", "2026-11-30T10:30:00.000Z",
                "", 0, 0, TourAgentModels.AgentContextSnapshot.empty(),
                Collections.singletonList(new TourAgentModels.AgentChatMessage(
                        true, "京都站换乘奈良线在哪个月台？", null, "chat"
                ))
        );

        store.saveOrUpdateSession(user, sUji);
        store.saveOrUpdateSession(user, sBocchi);
        store.saveOrUpdateSession(user, sUnassigned);

        // Assign and move between projects
        assertTrue(store.assignSessionToProject(user, "s_uji", projUji.id));
        assertTrue(store.assignSessionToProject(user, "s_bocchi", projUji.id));
        assertTrue(store.assignSessionToProject(user, "s_bocchi", projTokyo.id));
        // Non-existent project must be rejected
        assertFalse(store.assignSessionToProject(user, "s_uji", "proj_does_not_exist"));

        // Filter: all (null)
        assertEquals(3, store.filterSessions(user, null, null).size());
        // Filter: unassigned ("")
        List<AgentSessionStore.SavedSession> unassigned = store.filterSessions(user, "", null);
        assertEquals(1, unassigned.size());
        assertEquals("s_free", unassigned.get(0).sessionId);
        // Filter: specific project
        List<AgentSessionStore.SavedSession> ujiList = store.filterSessions(user, projUji.id, null);
        assertEquals(1, ujiList.size());
        assertEquals("s_uji", ujiList.get(0).sessionId);

        // Keyword search: title
        assertEquals(1, store.filterSessions(user, null, "京吹").size());
        // Keyword search: previewText
        assertEquals(1, store.filterSessions(user, null, "换乘建议").size());
        // Keyword search: project name (case-insensitive)
        List<AgentSessionStore.SavedSession> byProjectName = store.filterSessions(user, null, "tokyo");
        assertEquals(1, byProjectName.size());
        assertEquals("s_bocchi", byProjectName.get(0).sessionId);
        // Keyword search: message body (case-insensitive)
        List<AgentSessionStore.SavedSession> byMessageText = store.filterSessions(user, null, "shimokitazawa");
        assertEquals(1, byMessageText.size());
        assertEquals("s_bocchi", byMessageText.get(0).sessionId);

        // Clear project assignment back to unassigned via null
        assertTrue(store.assignSessionToProject(user, "s_uji", null));
        assertEquals(2, store.filterSessions(user, "", null).size());
    }

    @Test
    public void pinnedSortingOrder_cap60AndDeriveAutoTitle() {
        AgentSessionStore store = new AgentSessionStore(tempFolder.getRoot());
        String user = "pilgrim_sort";

        store.saveOrUpdateSession(user, new AgentSessionStore.SavedSession(
                "s_old", "旧对话", "", "old", false,
                "2026-11-30T08:00:00.000Z", "2026-11-30T08:00:00.000Z",
                "", 0, 0, null, null
        ));
        store.saveOrUpdateSession(user, new AgentSessionStore.SavedSession(
                "s_mid", "中对话", "", "mid", false,
                "2026-11-30T09:00:00.000Z", "2026-11-30T09:00:00.000Z",
                "", 0, 0, null, null
        ));
        store.saveOrUpdateSession(user, new AgentSessionStore.SavedSession(
                "s_new", "新对话", "", "new", false,
                "2026-11-30T10:00:00.000Z", "2026-11-30T10:00:00.000Z",
                "", 0, 0, null, null
        ));

        // Pin the oldest session -> it must sort first
        assertTrue(store.toggleSessionPinned(user, "s_old"));
        List<AgentSessionStore.SavedSession> ordered = store.listSessions(user);
        assertEquals("s_old", ordered.get(0).sessionId);
        assertTrue(ordered.get(0).pinned);
        assertEquals("s_new", ordered.get(1).sessionId);
        assertEquals("s_mid", ordered.get(2).sessionId);

        // Rename & delete session
        assertTrue(store.renameSession(user, "s_mid", "已重命名对话"));
        assertEquals("已重命名对话", store.getSession(user, "s_mid").title);
        assertTrue(store.deleteSession(user, "s_mid"));
        assertNull(store.getSession(user, "s_mid"));

        // Verify 60-session cap preserves pinned sessions first
        AgentSessionStore capStore = new AgentSessionStore(new File(tempFolder.getRoot(), "cap_test"));
        capStore.saveOrUpdateSession(user, new AgentSessionStore.SavedSession(
                "s_pinned_oldest", "置顶老会话", "", "keep me", true,
                "2026-01-01T00:00:00.000Z", "2026-01-01T00:00:00.000Z",
                "", 0, 0, null, null
        ));
        for (int i = 0; i < 65; i++) {
            String ts = String.format(java.util.Locale.US, "2026-11-30T10:%02d:00.000Z", i % 60);
            if (i >= 60) {
                ts = String.format(java.util.Locale.US, "2026-11-30T11:%02d:00.000Z", i - 60);
            }
            capStore.saveOrUpdateSession(user, new AgentSessionStore.SavedSession(
                    "s_unpinned_" + i, "普通对话 " + i, "", "body", false,
                    ts, ts, "", 0, 0, null, null
            ));
        }
        List<AgentSessionStore.SavedSession> capped = capStore.listSessions(user);
        assertEquals(AgentSessionStore.MAX_SESSIONS_PER_ACCOUNT, capped.size());
        assertEquals("s_pinned_oldest", capped.get(0).sessionId);
        assertNotNull(capStore.getSession(user, "s_pinned_oldest"));

        // Verify deriveAutoTitle cases (all <= 24 chars)
        String longUserTitle = AgentSessionStore.deriveAutoTitle(
                null,
                Collections.singletonList(new TourAgentModels.AgentChatMessage(
                        true,
                        "帮我规划京都宇治《吹响！上低音号》完整一日巡礼路线并附带沿途咖啡店与机位角度推荐？",
                        null,
                        "chat"
                ))
        );
        assertTrue(longUserTitle.length() <= AgentSessionStore.MAX_AUTO_TITLE_LENGTH);
        assertTrue(longUserTitle.endsWith("…"));

        String shortUserTitle = AgentSessionStore.deriveAutoTitle(
                null,
                Collections.singletonList(new TourAgentModels.AgentChatMessage(true, "丰乡小学怎么去？", null, "chat"))
        );
        assertEquals("丰乡小学怎么去", shortUserTitle);

        TourAgentModels.AgentContextSnapshot workAndSpotCtx = new TourAgentModels.AgentContextSnapshot(
                "home", "轻音少女", 101, "丰乡小学旧馆", "", null, null, 0, "", null, null, "", ""
        );
        assertEquals("《轻音少女》丰乡小学旧馆", AgentSessionStore.deriveAutoTitle(workAndSpotCtx, Collections.emptyList()));

        TourAgentModels.AgentContextSnapshot workOnlyCtx = new TourAgentModels.AgentContextSnapshot(
                "home", "冰菓", 202, "", "", null, null, 0, "", null, null, "", ""
        );
        assertEquals("《冰菓》巡礼对话", AgentSessionStore.deriveAutoTitle(workOnlyCtx, Collections.emptyList()));

        TourAgentModels.AgentContextSnapshot spotOnlyCtx = new TourAgentModels.AgentContextSnapshot(
                "home", "", 0, "镰仓高校前站", "", null, null, 0, "", null, null, "", ""
        );
        assertEquals("镰仓高校前站 巡礼", AgentSessionStore.deriveAutoTitle(spotOnlyCtx, Collections.emptyList()));

        assertEquals(
                AgentSessionStore.DEFAULT_SESSION_TITLE,
                AgentSessionStore.deriveAutoTitle(TourAgentModels.AgentContextSnapshot.empty(), Collections.emptyList())
        );
    }

    @Test
    public void accountIsolation_userACannotSeeUserBAndLocalFallbackMatches() {
        AgentSessionStore store = new AgentSessionStore(tempFolder.getRoot());

        AgentSessionStore.AgentProject projA = store.createProject("userA", "A的巡礼", "#4666F6");
        AgentSessionStore.AgentProject projB = store.createProject("userB", "B的巡礼", "#059669");

        store.saveOrUpdateSession("userA", new AgentSessionStore.SavedSession(
                "shared_id_1", "用户A专属对话", projA.id, "A的内容", false,
                "2026-11-30T08:00:00.000Z", "2026-11-30T08:00:00.000Z",
                "", 0, 0, null, null
        ));
        store.saveOrUpdateSession("userB", new AgentSessionStore.SavedSession(
                "shared_id_1", "用户B专属对话", projB.id, "B的内容", false,
                "2026-11-30T09:00:00.000Z", "2026-11-30T09:00:00.000Z",
                "", 0, 0, null, null
        ));

        // Strict isolation across projects and sessions
        assertEquals(1, store.listProjects("userA").size());
        assertEquals("A的巡礼", store.listProjects("userA").get(0).name);
        assertNull(store.findProject("userA", projB.id));

        assertEquals(1, store.listProjects("userB").size());
        assertEquals("B的巡礼", store.listProjects("userB").get(0).name);
        assertNull(store.findProject("userB", projA.id));

        assertEquals("用户A专属对话", store.getSession("userA", "shared_id_1").title);
        assertEquals("用户B专属对话", store.getSession("userB", "shared_id_1").title);

        // Deleting in userA does not affect userB
        assertTrue(store.deleteSession("userA", "shared_id_1"));
        assertTrue(store.listSessions("userA").isEmpty());
        assertEquals(1, store.listSessions("userB").size());

        // Null, blank, and LOCAL_APP_USER_ID map to the same local scoped file
        File nullFile = store.resolveAccountFile(null);
        File emptyFile = store.resolveAccountFile("   ");
        File localFile = store.resolveAccountFile(TourAuthSession.LOCAL_APP_USER_ID);
        assertEquals(localFile, nullFile);
        assertEquals(localFile, emptyFile);
        assertTrue(localFile.getName().matches("^sessions_[0-9a-f]{16}\\.json$"));
    }
}
