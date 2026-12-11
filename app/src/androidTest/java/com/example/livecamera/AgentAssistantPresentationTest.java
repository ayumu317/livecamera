package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.security.KeyStore;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RunWith(AndroidJUnit4.class)
public class AgentAssistantPresentationTest {

    @Test
    public void fullScreenAgentAssistant_rendersGlassHeaderContextPillAndQuickCards() {
        Context appContext = ApplicationProvider.getApplicationContext();
        AgentSettingsSnapshot agentSettingsSnapshot = AgentSettingsSnapshot.capture(appContext);
        PrefsSnapshot pilgrimPrefsSnapshot = PrefsSnapshot.capture(appContext, PilgrimAssistantStore.PREFS_NAME);
        try {
            TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                    "home_result",
                    "LoveLive! 虹咲学园学园偶像同好会",
                    296659,
                    "东京国际展示场",
                    "东京都江东区有明 3-11-1",
                    35.6298,
                    139.7942,
                    0,
                    "",
                    null,
                    null,
                    "",
                    ""
            );
            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            intent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, snapshot.toJsonString());

            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    TextView tvTitle = activity.findViewById(R.id.tvSecondaryHeaderTitle);
                    View contextBar = activity.findViewById(R.id.layoutAgentContextBar);
                    TextView tvContext = activity.findViewById(R.id.tvAgentContextText);
                    View btnClear = activity.findViewById(R.id.btnAgentClearContext);
                    View cardWelcome = activity.findViewById(R.id.cardAgentWelcome);
                    View btnSend = activity.findViewById(R.id.btnAgentSend);

                    assertNotNull(tvTitle);
                    assertEquals("巡礼助手", tvTitle.getText().toString());
                    assertEquals(View.VISIBLE, contextBar.getVisibility());
                    assertTrue(tvContext.getText().toString().contains("东京国际展示场"));
                    assertEquals(View.VISIBLE, cardWelcome.getVisibility());
                    assertEquals(View.VISIBLE, btnSend.getVisibility());

                    btnClear.performClick();
                    assertEquals(View.GONE, contextBar.getVisibility());

                    // Verify Codex-style reasoning effort popover, 6-stop slider & UltraFast bolt
                    View btnEffort = activity.findViewById(R.id.btnAgentModelEffort);
                    View popover = activity.findViewById(R.id.cardAgentReasoningPopover);
                    ReasoningEffortSliderView slider = activity.findViewById(R.id.sliderReasoningEffort);
                    TextView tvLevel = activity.findViewById(R.id.tvEffortPopoverLevel);
                    View btnFast = activity.findViewById(R.id.btnEffortPopoverFast);
                    View tvFastBadge = activity.findViewById(R.id.tvUltraFastBadge);
                    View btnTopSettings = activity.findViewById(R.id.btnAgentTopSettings);
                    assertNotNull(btnEffort);
                    assertNotNull(popover);
                    assertNotNull(slider);
                    assertNotNull(btnFast);
                    assertNotNull(btnTopSettings);
                    assertEquals(View.GONE, popover.getVisibility());

                    btnEffort.performClick();
                    assertEquals(View.VISIBLE, popover.getVisibility());
                    slider.setCurrentStep(4, true);
                    assertEquals("Max", tvLevel.getText().toString());
                    slider.setCurrentStep(5, true);
                    assertEquals("Ultra", tvLevel.getText().toString());

                    boolean beforeFast = tvFastBadge.getVisibility() == View.VISIBLE;
                    btnFast.performClick();
                    assertEquals(beforeFast ? View.GONE : View.VISIBLE, tvFastBadge.getVisibility());
                    btnFast.performClick(); // restore cleanly

                    // Verify clean PA connectivity pill, Codex-style circular context ring & floating dark popover
                    TextView tvBridgeChip = activity.findViewById(R.id.tvAgentBridgeChip);
                    View layoutCtxStats = activity.findViewById(R.id.layoutAgentContextStats);
                    View ctxRing = activity.findViewById(R.id.viewAgentContextRing);
                    TextView tvCtxMeter = activity.findViewById(R.id.tvAgentContextMeterText);
                    View ctxPopover = activity.findViewById(R.id.cardAgentContextPopover);
                    TextView tvCtxPopoverDetail = activity.findViewById(R.id.tvContextPopoverDetail);
                    View btnCompact = activity.findViewById(R.id.btnAgentCompact);
                    assertNotNull(tvBridgeChip);
                    assertNotNull(layoutCtxStats);
                    assertNotNull(ctxRing);
                    assertNotNull(tvCtxMeter);
                    assertNotNull(ctxPopover);
                    assertNotNull(tvCtxPopoverDetail);
                    assertNotNull(btnCompact);
                    assertEquals(View.VISIBLE, tvBridgeChip.getVisibility());
                    assertTrue(tvBridgeChip.getText().toString().contains("PA"));
                    assertTrue(tvCtxMeter.getText().toString().endsWith("%"));
                    assertEquals(View.GONE, ctxPopover.getVisibility());

                    layoutCtxStats.performClick();
                    assertEquals(View.VISIBLE, ctxPopover.getVisibility());
                    assertEquals(View.GONE, popover.getVisibility());
                    String expectedWindow = new AgentModelSettings(appContext).getContextWindowDisplayLabel();
                    assertTrue("Expected popover detail to include " + expectedWindow + " but got: " + tvCtxPopoverDetail.getText(),
                            tvCtxPopoverDetail.getText().toString().contains(expectedWindow));
                    layoutCtxStats.performClick();
                    assertEquals(View.GONE, ctxPopover.getVisibility());
                });
            }

            // Also verify dedicated AgentSettingsActivity shows My PA bridge + server-default advanced direct switch + context window + auto-compact + takeover
            try (ActivityScenario<AgentSettingsActivity> s2 = ActivityScenario.launch(AgentSettingsActivity.class)) {
                s2.onActivity(settingsActivity -> {
                    TextView title = settingsActivity.findViewById(R.id.tvSecondaryHeaderTitle);
                    View rowMyPaBridge = settingsActivity.findViewById(R.id.rowAgentMyPaBridge);
                    View rowMyPaDevices = settingsActivity.findViewById(R.id.rowAgentMyPaDevices);
                    View rowAdvancedDirect = settingsActivity.findViewById(R.id.rowAgentAdvancedDirect);
                    View rowCtx = settingsActivity.findViewById(R.id.rowAgentContextWindow);
                    View rowAutoCompact = settingsActivity.findViewById(R.id.rowAgentAutoCompact);
                    View rowAppTakeover = settingsActivity.findViewById(R.id.rowAgentAppTakeover);
                    TextView ctxVal = rowCtx.findViewById(R.id.tvSettingValue);
                    String expectedWindow = new AgentModelSettings(appContext).getContextWindowDisplayLabel();
                    assertEquals("巡礼助手设置", title.getText().toString());
                    assertNotNull(rowMyPaBridge);
                    assertNotNull(rowMyPaDevices);
                    assertNotNull(rowAdvancedDirect);
                    assertEquals(View.VISIBLE, rowMyPaBridge.getVisibility());
                    assertEquals(View.VISIBLE, rowMyPaDevices.getVisibility());
                    assertEquals(View.VISIBLE, rowAdvancedDirect.getVisibility());
                    assertTrue(ctxVal.getText().toString().contains(expectedWindow));
                    assertNotNull(rowAutoCompact);
                    assertNotNull(rowAppTakeover);
                    assertEquals(View.VISIBLE, rowAutoCompact.getVisibility());
                    assertEquals(View.VISIBLE, rowAppTakeover.getVisibility());
                });
            }
        } finally {
            pilgrimPrefsSnapshot.restore();
            agentSettingsSnapshot.restore();
        }
    }

    @Test
    public void myPaTab_switchesCleanlyAndExposesModelPrefsAndPairingOrLoginCard() {
        Context appContext = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(appContext, AgentAssistantActivity.class);
        intent.putExtra(AgentAssistantActivity.EXTRA_INITIAL_TAB, AgentAssistantActivity.TAB_MY_PA);

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                TextView tvTitle = activity.findViewById(R.id.tvSecondaryHeaderTitle);
                View pilgrimWorkspace = activity.findViewById(R.id.layoutAgentWorkspace);
                View myPaWorkspace = activity.findViewById(R.id.layoutMyPaWorkspace);
                View cardStatus = activity.findViewById(R.id.cardMyPaStatus);
                View rowModelPrefs = activity.findViewById(R.id.rowMyPaModelPrefs);
                View btnRefresh = activity.findViewById(R.id.btnMyPaRefresh);
                View btnDevices = activity.findViewById(R.id.btnMyPaDevices);
                View tabPilgrim = activity.findViewById(R.id.tabModePilgrim);
                View tabMyPa = activity.findViewById(R.id.tabModeMyPa);

                assertEquals("我的 PA", tvTitle.getText().toString());
                assertEquals(View.GONE, pilgrimWorkspace.getVisibility());
                assertEquals(View.VISIBLE, myPaWorkspace.getVisibility());
                assertEquals(View.VISIBLE, cardStatus.getVisibility());
                assertEquals(View.VISIBLE, rowModelPrefs.getVisibility());
                assertEquals(View.VISIBLE, btnRefresh.getVisibility());
                assertEquals(View.VISIBLE, btnDevices.getVisibility());
                assertNotNull(tabPilgrim);
                assertNotNull(tabMyPa);

                // Switch back to 巡礼助手 and verify clean restoration
                tabPilgrim.performClick();
                assertEquals("巡礼助手", tvTitle.getText().toString());
                assertEquals(View.VISIBLE, pilgrimWorkspace.getVisibility());
                assertEquals(View.GONE, myPaWorkspace.getVisibility());
            });
        }
    }

    @Test
    public void androidKeyStoreSigner_generatesValidP256SpkiAndVerifiableEcdsaProof() throws Exception {
        Context appContext = ApplicationProvider.getApplicationContext();
        PaDeviceKeyStore store = new PaDeviceKeyStore(appContext);
        String testUser = "android-keystore-stage-c-selftest";
        String alias = "pa_stage_c_ec_" + PaDeviceKeyStore.accountScopeKey(testUser)
                + "_v" + store.getKeyGeneration(testUser);
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        boolean aliasExistedBefore = ks.containsAlias(alias);

        try {
            PaDeviceKeyStore.DeviceSigner signer = store.createAndroidSigner(testUser);

            String spkiB64 = signer.getPublicKeySpkiBase64Url();
            assertTrue("Android Keystore SPKI must match Stage C regex: " + spkiB64,
                    spkiB64.matches("^[A-Za-z0-9_-]{100,180}$"));

            String deviceId = "11111111-2222-4333-8444-555555555555";
            String challenge = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefg";
            String sigB64 = signer.signProofBase64Url(deviceId, challenge);
            assertTrue("Android Keystore DER ECDSA signature must match Stage C regex: " + sigB64,
                    sigB64.matches("^[A-Za-z0-9_-]{80,110}$"));

            java.security.PublicKey pub = java.security.KeyFactory.getInstance("EC")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(PaMobileModels.base64UrlDecode(spkiB64)));
            java.security.Signature verifier = java.security.Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pub);
            verifier.update(PaMobileModels.buildProofBytes(deviceId, challenge));
            assertTrue("Android Keystore signature must verify cleanly against exact Stage C proof string",
                    verifier.verify(PaMobileModels.base64UrlDecode(sigB64)));
        } finally {
            if (!aliasExistedBefore) {
                try {
                    ks.load(null);
                    if (ks.containsAlias(alias)) {
                        ks.deleteEntry(alias);
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Test
    public void homeToolbarAgentButton_visibleAndDoesNotOverlapDiary() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View btnAgent = activity.findViewById(R.id.btn_agent);
                View btnDiary = activity.findViewById(R.id.btn_diary);
                assertNotNull(btnAgent);
                assertNotNull(btnDiary);
                assertEquals(View.VISIBLE, btnAgent.getVisibility());
                assertEquals(View.VISIBLE, btnDiary.getVisibility());
                assertTrue("btn_agent should sit cleanly to the left of btn_diary",
                        btnAgent.getRight() <= btnDiary.getLeft());
            });
        }
    }

    @Test
    public void pilgrimV01ToolStrip_rendersFallbackBadgeAndOpensWorkAndGuideSheets() {
        Context appContext = ApplicationProvider.getApplicationContext();
        AgentSettingsSnapshot agentSettingsSnapshot = AgentSettingsSnapshot.capture(appContext);
        PrefsSnapshot pilgrimPrefsSnapshot = PrefsSnapshot.capture(appContext, PilgrimAssistantStore.PREFS_NAME);
        SessionSnapshot sessionSnapshot = SessionSnapshot.capture(appContext);

        try {
            // 1) Normal session (visionFallbackUsed = false): top fallback banner must stay GONE
            TourAgentModels.AgentContextSnapshot normalSnapshot = new TourAgentModels.AgentContextSnapshot(
                    "home_result",
                    "孤独摇滚！",
                    328609,
                    "下北泽站北口",
                    "东京都世田谷区北泽 2 丁目",
                    35.6616,
                    139.6666,
                    0,
                    "",
                    null,
                    null,
                    "",
                    "",
                    "默认主识图模型",
                    false,
                    "",
                    false,
                    null
            );
            Intent normalIntent = new Intent(appContext, AgentAssistantActivity.class);
            normalIntent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, normalSnapshot.toJsonString());
            try (ActivityScenario<AgentAssistantActivity> normalScenario = ActivityScenario.launch(normalIntent)) {
                normalScenario.onActivity(activity -> {
                    View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);
                    View btnTopSettings = activity.findViewById(R.id.btnAgentTopSettings);
                    TextView tvFallback = activity.findViewById(R.id.tvPilgrimVisionFallbackBadge);
                    assertNotNull(btnSidebar);
                    assertNotNull(btnTopSettings);
                    assertNotNull(tvFallback);
                    assertEquals(View.VISIBLE, btnSidebar.getVisibility());
                    assertTrue(btnSidebar.isClickable());
                    assertTrue("btnAgentSidebar should sit cleanly to the left of btnAgentTopSettings",
                            btnSidebar.getRight() <= btnTopSettings.getLeft());
                    assertEquals("Fallback banner must be GONE when visionFallbackUsed is false",
                            View.GONE, tvFallback.getVisibility());
                });
            }

            // 2) Fallback session (visionFallbackUsed = true) + Codex left sidebar tools & sheets
            List<PilgrimAssistantStore.WorkCandidate> candidates = Arrays.asList(
                    new PilgrimAssistantStore.WorkCandidate(
                            "孤独摇滚！",
                            328609,
                            "下北泽 Shelter",
                            true,
                            "已核实实景地标"
                    ),
                    new PilgrimAssistantStore.WorkCandidate(
                            "路人女主的养成方法",
                            0,
                            "",
                            false,
                            "视觉特征相近"
                    )
            );
            TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                    "home_result",
                    "孤独摇滚！",
                    328609,
                    "下北泽站北口",
                    "东京都世田谷区北泽 2 丁目",
                    35.6616,
                    139.6666,
                    0,
                    "",
                    null,
                    null,
                    "",
                    "",
                    "备用识图模型",
                    true,
                    "主模型 429 已切换",
                    false,
                    candidates
            );
            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            intent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, snapshot.toJsonString());

            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                    View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);
                    TextView tvFallback = activity.findViewById(R.id.tvPilgrimVisionFallbackBadge);

                    assertNotNull(drawer);
                    assertNotNull(btnSidebar);
                    assertNotNull(tvFallback);

                    assertEquals(View.VISIBLE, btnSidebar.getVisibility());
                    assertTrue(btnSidebar.isClickable());
                    assertFalse(drawer.isDrawerOpen(GravityCompat.START));

                    assertEquals(View.VISIBLE, tvFallback.getVisibility());
                    assertTrue("Expected fallback badge to contain 备用, got: " + tvFallback.getText(),
                            tvFallback.getText().toString().contains("备用"));
                    assertTrue(tvFallback.isClickable());
                    tvFallback.performClick();

                    btnSidebar.performClick();
                });

                waitForDrawerOpenState(scenario, true);

                scenario.onActivity(activity -> {
                    DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                    View btnNewChat = activity.findViewById(R.id.btnSidebarNewChat);
                    TextView tvNewChatLabel = activity.findViewById(R.id.tvSidebarNewChatLabel);
                    View btnCreateProject = activity.findViewById(R.id.btnSidebarCreateProject);
                    ViewGroup projectsTree = activity.findViewById(R.id.layoutSidebarProjectsTree);
                    View rowCandidates = activity.findViewById(R.id.rowSidebarWorkCandidates);
                    View rowGuide = activity.findViewById(R.id.rowSidebarLayeredGuide);
                    View rowDrafts = activity.findViewById(R.id.rowSidebarRouteDrafts);
                    View rowInTrip = activity.findViewById(R.id.rowSidebarInTripMode);
                    TextView tvWorkBadge = activity.findViewById(R.id.tvSidebarWorkBadge);
                    TextView tvGuideBadge = activity.findViewById(R.id.tvSidebarGuideBadge);

                    assertTrue("Drawer should be open after clicking btnAgentSidebar",
                            drawer.isDrawerOpen(GravityCompat.START));
                    assertNotNull(btnNewChat);
                    assertNotNull(tvNewChatLabel);
                    assertNotNull(btnCreateProject);
                    assertNotNull(projectsTree);
                    assertNotNull(rowCandidates);
                    assertNotNull(rowGuide);
                    assertNotNull(rowDrafts);
                    assertNotNull(rowInTrip);

                    assertEquals(View.VISIBLE, btnNewChat.getVisibility());
                    assertTrue(btnNewChat.isClickable());
                    assertEquals("新聊天", tvNewChatLabel.getText().toString());
                    assertEquals(View.VISIBLE, btnCreateProject.getVisibility());
                    assertTrue(btnCreateProject.isClickable());
                    assertEquals(View.VISIBLE, projectsTree.getVisibility());

                    assertEquals(View.VISIBLE, rowCandidates.getVisibility());
                    assertTrue(rowCandidates.isClickable());
                    assertEquals(View.VISIBLE, rowGuide.getVisibility());
                    assertTrue(rowGuide.isClickable());
                    assertEquals(View.VISIBLE, rowDrafts.getVisibility());
                    assertTrue(rowDrafts.isClickable());
                    assertEquals(View.VISIBLE, rowInTrip.getVisibility());
                    assertTrue(rowInTrip.isClickable());

                    assertNotNull(tvWorkBadge);
                    assertEquals(View.VISIBLE, tvWorkBadge.getVisibility());
                    assertTrue(tvWorkBadge.getText().toString().contains("孤独摇滚"));
                    assertNotNull(tvGuideBadge);
                    assertEquals(View.VISIBLE, tvGuideBadge.getVisibility());

                    // Back press closes drawer instead of finishing activity
                    activity.getOnBackPressedDispatcher().onBackPressed();
                });

                waitForDrawerOpenState(scenario, false);

                scenario.onActivity(activity -> {
                    DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                    assertFalse(drawer.isDrawerOpen(GravityCompat.START));
                    assertFalse(activity.isFinishing());

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);
                        btnSidebar.performClick();
                    }
                });

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    waitForDrawerOpenState(scenario, true);
                    scenario.onActivity(activity -> {
                        View rowGuide = activity.findViewById(R.id.rowSidebarLayeredGuide);
                        rowGuide.performClick();
                    });

                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View guideHeading = findInGlobalWindows("现场导游解说");
                        View confirmSpotBtn = findInGlobalWindows("确认当前机位，解锁场景解说与导航");
                        assertNotNull("Layered guide sheet heading should be visible", guideHeading);
                        assertNotNull("Confirm spot button should be visible when spotConfirmed is false", confirmSpotBtn);
                        confirmSpotBtn.performClick();

                        View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);
                        btnSidebar.performClick();
                    });

                    waitForDrawerOpenState(scenario, true);
                    scenario.onActivity(activity -> {
                        View rowCandidates = activity.findViewById(R.id.rowSidebarWorkCandidates);
                        rowCandidates.performClick();
                    });

                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View workHeading = findInGlobalWindows("核对作品与取景机位");
                        View moreToggle = findInGlobalWindows("更多候选");
                        View applyBtn = findInGlobalWindows("应用并刷新解说与机位");
                        assertNotNull("Work candidate sheet heading should be visible", workHeading);
                        assertNotNull("Collapsible unverified candidates toggle should be visible", moreToggle);
                        assertNotNull("Apply button should be visible", applyBtn);
                        applyBtn.performClick();
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                }
            }
        } finally {
            sessionSnapshot.deleteCreatedSessions();
            pilgrimPrefsSnapshot.restore();
            agentSettingsSnapshot.restore();
        }
    }

    @Test
    public void sessionHistoryAndCustomProjects_rendersChipsOpensSheetAndRestoresSavedSession() {
        Context appContext = ApplicationProvider.getApplicationContext();
        AgentSessionStore store = new AgentSessionStore(appContext);
        String appUserId = new TourAuthSession(appContext).getCurrentAppUserId();
        String testProjectName = "东京秋叶原巡礼";
        String testSessionId = "test_sess_akihabara_restore";

        boolean projectExistedBefore = false;
        for (AgentSessionStore.AgentProject existing : store.listProjects(appUserId)) {
            if (existing.name.equalsIgnoreCase(testProjectName)) {
                projectExistedBefore = true;
                break;
            }
        }

        String createdProjectId = null;
        try {
            AgentSessionStore.AgentProject project = store.createProject(appUserId, testProjectName, "#4666F6");
            createdProjectId = project.id;

            List<TourAgentModels.AgentChatMessage> savedMessages = Arrays.asList(
                    new TourAgentModels.AgentChatMessage(
                            true,
                            "帮我规划秋叶原无线电会馆周边的巡礼路线",
                            null,
                            ""
                    ),
                    new TourAgentModels.AgentChatMessage(
                            false,
                            "建议从秋叶原电气街口出发，依次探访无线电会馆与芳林公园周边实景机位。",
                            null,
                            "cloud"
                    )
            );
            TourAgentModels.AgentContextSnapshot savedCtx = new TourAgentModels.AgentContextSnapshot(
                    "home_result",
                    "命运石之门",
                    3154,
                    "秋叶原无线电会馆",
                    "东京都千代田区外神田 1-15-16",
                    35.6980,
                    139.7719,
                    0,
                    "",
                    null,
                    null,
                    "",
                    ""
            );
            AgentSessionStore.SavedSession savedSession = new AgentSessionStore.SavedSession(
                    testSessionId,
                    "命运石之门秋叶原巡礼",
                    project.id,
                    "",
                    true,
                    null,
                    null,
                    "",
                    0,
                    0,
                    savedCtx,
                    savedMessages
            );
            store.saveOrUpdateSession(appUserId, savedSession);

            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);
                    TextView tvFallback = activity.findViewById(R.id.tvPilgrimVisionFallbackBadge);

                    assertNotNull(btnSidebar);
                    assertNotNull(tvFallback);
                    assertEquals(View.VISIBLE, btnSidebar.getVisibility());
                    assertTrue(btnSidebar.isClickable());
                    assertEquals(View.GONE, tvFallback.getVisibility());

                    btnSidebar.performClick();
                });

                waitForDrawerOpenState(scenario, true);

                scenario.onActivity(activity -> {
                    DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                    ViewGroup projectsTree = activity.findViewById(R.id.layoutSidebarProjectsTree);

                    assertTrue("Sidebar drawer should be open", drawer.isDrawerOpen(GravityCompat.START));
                    assertNotNull(projectsTree);
                    assertEquals(View.VISIBLE, projectsTree.getVisibility());

                    View projectFolderRow = findViewContainingText(projectsTree, testProjectName);
                    View sessionTitleView = findViewContainingText(projectsTree, "命运石之门秋叶原巡礼");
                    assertNotNull("Custom project folder should appear in layoutSidebarProjectsTree", projectFolderRow);
                    assertNotNull("Saved session row should appear in layoutSidebarProjectsTree", sessionTitleView);

                    assertTrue("Clicking saved session row in sidebar should succeed",
                            performClickOnSelfOrClickableParent(sessionTitleView));
                });

                waitForDrawerOpenState(scenario, false);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                    View cardWelcome = activity.findViewById(R.id.cardAgentWelcome);
                    ViewGroup layoutFeed = activity.findViewById(R.id.layoutAgentFeed);
                    View contextBar = activity.findViewById(R.id.layoutAgentContextBar);
                    TextView tvContext = activity.findViewById(R.id.tvAgentContextText);
                    View btnSidebar = activity.findViewById(R.id.btnAgentSidebar);

                    assertFalse(drawer.isDrawerOpen(GravityCompat.START));
                    assertEquals(View.GONE, cardWelcome.getVisibility());
                    assertTrue("Restored feed should contain user + assistant bubbles",
                            layoutFeed.getChildCount() >= 2);
                    assertEquals(View.VISIBLE, contextBar.getVisibility());
                    assertTrue(tvContext.getText().toString().contains("秋叶原无线电会馆"));

                    btnSidebar.performClick();
                });

                waitForDrawerOpenState(scenario, true);

                scenario.onActivity(activity -> {
                    View btnNewChat = activity.findViewById(R.id.btnSidebarNewChat);
                    assertNotNull(btnNewChat);
                    btnNewChat.performClick();
                });

                waitForDrawerOpenState(scenario, false);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    View cardWelcome = activity.findViewById(R.id.cardAgentWelcome);
                    ViewGroup layoutFeed = activity.findViewById(R.id.layoutAgentFeed);
                    assertEquals(View.VISIBLE, cardWelcome.getVisibility());
                    assertEquals(0, layoutFeed.getChildCount());
                });
            }
        } finally {
            store.deleteSession(appUserId, testSessionId);
            if (!projectExistedBefore && createdProjectId != null) {
                store.deleteProject(appUserId, createdProjectId);
            }
        }
    }

    @Test
    public void myPaManagement_rendersEnrollmentTicketOnlineControlsAndThreeStageActions() {
        Context appContext = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(appContext, AgentAssistantActivity.class);
        intent.putExtra(AgentAssistantActivity.EXTRA_INITIAL_TAB, AgentAssistantActivity.TAB_MY_PA);

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            // 1) Enrollment ticket onboarding (unpaired state)
            scenario.onActivity(activity -> {
                MyPaWorkspaceController controller = MyPaWorkspaceController.fromActivity(activity);
                assertNotNull("MyPaWorkspaceController must be retrievable from the activity", controller);

                assertEquals("我的 PA", ((TextView) activity.findViewById(R.id.tvSecondaryHeaderTitle)).getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutMyPaWorkspace).getVisibility());

                controller.renderEnrollmentTicketForTest(null);
                View cardPairing = activity.findViewById(R.id.cardMyPaPairing);
                View enrollBox = activity.findViewById(R.id.layoutMyPaEnrollmentBox);
                TextView btnTicket = activity.findViewById(R.id.btnMyPaEnrollmentTicket);
                View ticketResult = activity.findViewById(R.id.layoutMyPaEnrollmentTicketResult);
                assertEquals(View.VISIBLE, cardPairing.getVisibility());
                assertEquals(View.VISIBLE, enrollBox.getVisibility());
                assertEquals(View.VISIBLE, btnTicket.getVisibility());
                assertEquals("获取登记票据", btnTicket.getText().toString());
                assertEquals("No ticket yet: result block must stay GONE", View.GONE, ticketResult.getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.layoutMyPaConnectedSection).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.btnMyPaDispatch).getVisibility());

                controller.renderEnrollmentTicketForTest(
                        new PaMobileModels.EnrollmentTicket("ENR-DEMO-TICKET-0001", "", 0L));
                TextView tvTicketValue = activity.findViewById(R.id.tvMyPaEnrollmentTicketValue);
                TextView tvTicketHint = activity.findViewById(R.id.tvMyPaEnrollmentTicketHint);
                assertEquals(View.VISIBLE, ticketResult.getVisibility());
                assertEquals("ENR-DEMO-TICKET-0001", tvTicketValue.getText().toString());
                assertEquals("将该登记票据提交给电脑端个人助手获取配对码，5 分钟内一次有效",
                        tvTicketHint.getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnMyPaCopyTicket).getVisibility());
            });

            // 2) Online task controls + 3-stage dispatch actions (paired / online)
            scenario.onActivity(activity -> {
                MyPaWorkspaceController controller = MyPaWorkspaceController.fromActivity(activity);
                assertNotNull(controller);

                PaMobileModels.PaTasksSnapshot tasks = new PaMobileModels.PaTasksSnapshot(
                        true,
                        7L,
                        Collections.singletonList(new PaMobileModels.PaTaskProjection(
                                "task-online-1",
                                "修复登录页文案",
                                PaMobileModels.PHASE_RUNNING,
                                "2026-12-01T07:30:00Z",
                                false,
                                null
                        ))
                );
                PaMobileModels.ActionPreview approvalPreview = new PaMobileModels.ActionPreview(
                        "追加运行 lint 校验",
                        "app/src/main/java/Foo.java",
                        "./gradlew lint",
                        "仅读取并校验，不改动文件",
                        "abcdef1234567890",
                        false,
                        null,
                        null
                );
                PaMobileModels.TaskControlItem control = new PaMobileModels.TaskControlItem(
                        "task-online-1",
                        "input-1",
                        true,
                        new PaMobileModels.TaskQuestion("q-1", "style", "是否保留旧版按钮样式？"),
                        new PaMobileModels.TaskApproval("ap-1", "hash-ap-1", approvalPreview),
                        null
                );
                PaMobileModels.AuthorizedProject project = new PaMobileModels.AuthorizedProject(
                        "proj-1",
                        "PA 手机端",
                        "profile-hash-1",
                        "abcdef1234567890",
                        "app/src/main/java/Foo.java",
                        "./gradlew test",
                        true
                );

                PaMobileModels.ActionPreview confirmPreview = new PaMobileModels.ActionPreview(
                        "修改单个文件",
                        "app/src/main/java/Foo.java",
                        "./gradlew test",
                        "仅修改 Foo.java 一个文件",
                        "1234567890abcdef",
                        true,
                        null,
                        null
                );
                PaMobileModels.MobileActionRecord waiting = new PaMobileModels.MobileActionRecord(
                        "req-waiting", PaMobileModels.ACTION_KIND_DISPATCH,
                        PaMobileModels.ACTION_STATUS_WAITING_PC,
                        "2026-12-01T08:00:00Z", 0L, "2026-12-01T07:30:00Z", "2026-12-01T07:30:00Z",
                        null, null, null, null, null, null, null);
                PaMobileModels.MobileActionRecord confirm = new PaMobileModels.MobileActionRecord(
                        "req-confirm", PaMobileModels.ACTION_KIND_DISPATCH,
                        PaMobileModels.ACTION_STATUS_REQUIRES_CONFIRMATION,
                        "2026-12-01T08:00:00Z", 0L, "2026-12-01T07:30:00Z", "2026-12-01T07:31:00Z",
                        confirmPreview, "preview-hash-1", null, null, null, null, null);
                PaMobileModels.MobileActionRecord applied = new PaMobileModels.MobileActionRecord(
                        "req-applied", PaMobileModels.ACTION_KIND_DISPATCH,
                        PaMobileModels.ACTION_STATUS_APPLIED,
                        "2026-12-01T08:00:00Z", 0L, "2026-12-01T07:30:00Z", "2026-12-01T07:32:00Z",
                        null, null,
                        new PaMobileModels.ActionReceipt(true, "DISPATCHED", "task-online-1", null),
                        null, null, null, null);
                PaMobileModels.MobileActionRecord replan = new PaMobileModels.MobileActionRecord(
                        "req-replan", PaMobileModels.ACTION_KIND_DISPATCH,
                        PaMobileModels.ACTION_STATUS_NEEDS_REPLAN,
                        "2026-12-01T08:00:00Z", 0L, "2026-12-01T07:30:00Z", "2026-12-01T07:33:00Z",
                        null, null, null, null,
                        "aaaaaaaa11", "bbbbbbbb2222222222", "app 目录下有 3 个文件发生变化");

                PaMobileModels.ManagementSnapshot management = new PaMobileModels.ManagementSnapshot(
                        true,
                        Collections.singletonList(project),
                        Collections.singletonList(control),
                        Arrays.asList(waiting, confirm, applied, replan),
                        7L,
                        1L,
                        "2026-12-01T07:33:30Z"
                );
                controller.renderTasksAndManagementForTest(tasks, management);

                // Header / connected section
                assertEquals(View.GONE, activity.findViewById(R.id.cardMyPaPairing).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutMyPaConnectedSection).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.btnMyPaDispatch).getVisibility());
                assertEquals("桌面 PA 在线", ((TextView) activity.findViewById(R.id.tvMyPaStatusTitle)).getText().toString());
                assertEquals(View.GONE, activity.findViewById(R.id.cardMyPaEmpty).getVisibility());

                // Online task card + controls
                ViewGroup taskList = activity.findViewById(R.id.layoutMyPaTaskList);
                assertEquals(1, taskList.getChildCount());
                assertEquals("修复登录页文案", ((TextView) activity.findViewById(R.id.tvPaTaskTitle)).getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutPaTaskControls).getVisibility());

                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutPaTaskQuestion).getVisibility());
                assertEquals("是否保留旧版按钮样式？",
                        ((TextView) activity.findViewById(R.id.tvPaTaskQuestionPrompt)).getText().toString());
                assertEquals("发送回答", ((TextView) activity.findViewById(R.id.btnPaTaskSendAnswer)).getText().toString());

                ViewGroup approvals = activity.findViewById(R.id.layoutPaTaskApprovals);
                assertEquals(View.VISIBLE, approvals.getVisibility());
                assertEquals(1, approvals.getChildCount());
                assertEquals("执行动作：追加运行 lint 校验",
                        ((TextView) approvals.findViewById(R.id.tvPaApprovalPreviewAction)).getText().toString());
                assertEquals("目标范围：app/src/main/java/Foo.java",
                        ((TextView) approvals.findViewById(R.id.tvPaApprovalPreviewResource)).getText().toString());
                assertEquals("校验指令：./gradlew lint",
                        ((TextView) approvals.findViewById(R.id.tvPaApprovalPreviewCommand)).getText().toString());
                assertEquals("变更影响：仅读取并校验，不改动文件",
                        ((TextView) approvals.findViewById(R.id.tvPaApprovalPreviewImpact)).getText().toString());
                assertEquals("本地提交：不创建本地提交",
                        ((TextView) approvals.findViewById(R.id.tvPaApprovalPreviewCommit)).getText().toString());
                assertEquals("同意校验", ((TextView) approvals.findViewById(R.id.btnPaTaskApproveAccept)).getText().toString());
                assertEquals("拒绝", ((TextView) approvals.findViewById(R.id.btnPaTaskApproveReject)).getText().toString());

                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutPaTaskStopRow).getVisibility());
                assertEquals("停止任务", ((TextView) activity.findViewById(R.id.btnPaTaskStop)).getText().toString());

                // Actions section
                assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutMyPaActionsSection).getVisibility());
                assertEquals("3 项待处理 / 同步中",
                        ((TextView) activity.findViewById(R.id.tvMyPaActionsCount)).getText().toString());
                ViewGroup actionList = activity.findViewById(R.id.layoutMyPaActionsList);
                assertEquals(4, actionList.getChildCount());

                // 2a) waiting_pc: 「等待电脑」
                View cardWaiting = actionList.getChildAt(0);
                assertEquals("等待电脑", ((TextView) cardWaiting.findViewById(R.id.tvPaActionStageBadge)).getText().toString());
                assertEquals("远程受控派单", ((TextView) cardWaiting.findViewById(R.id.tvPaActionTitle)).getText().toString());
                assertEquals(View.VISIBLE, cardWaiting.findViewById(R.id.layoutPaActionStepper).getVisibility());
                assertEquals("等待电脑", ((TextView) cardWaiting.findViewById(R.id.tvPaActionStep1Label)).getText().toString());
                assertEquals("请重新确认", ((TextView) cardWaiting.findViewById(R.id.tvPaActionStep2Label)).getText().toString());
                assertEquals("已经应用", ((TextView) cardWaiting.findViewById(R.id.tvPaActionStep3Label)).getText().toString());
                assertTrue(((TextView) cardWaiting.findViewById(R.id.tvPaActionSummary)).getText().toString()
                        .contains("等待电脑上线"));
                assertEquals(View.GONE, cardWaiting.findViewById(R.id.layoutPaActionPreviewBox).getVisibility());
                assertEquals(View.GONE, cardWaiting.findViewById(R.id.layoutPaActionReplanBox).getVisibility());
                assertEquals(View.GONE, cardWaiting.findViewById(R.id.layoutPaActionReceiptBox).getVisibility());

                // 2b) requires_confirmation: 「请重新确认」+ preview + confirm button
                View cardConfirm = actionList.getChildAt(1);
                assertEquals("请重新确认", ((TextView) cardConfirm.findViewById(R.id.tvPaActionStageBadge)).getText().toString());
                assertEquals(View.VISIBLE, cardConfirm.findViewById(R.id.layoutPaActionPreviewBox).getVisibility());
                assertEquals("执行动作：修改单个文件",
                        ((TextView) cardConfirm.findViewById(R.id.tvPaActionPreviewAction)).getText().toString());
                assertEquals("目标范围：app/src/main/java/Foo.java",
                        ((TextView) cardConfirm.findViewById(R.id.tvPaActionPreviewResource)).getText().toString());
                assertEquals("校验指令：./gradlew test",
                        ((TextView) cardConfirm.findViewById(R.id.tvPaActionPreviewCommand)).getText().toString());
                assertEquals("变更影响：仅修改 Foo.java 一个文件",
                        ((TextView) cardConfirm.findViewById(R.id.tvPaActionPreviewImpact)).getText().toString());
                assertEquals("本地提交：允许（仅创建本地提交，不涉及推送或发布）",
                        ((TextView) cardConfirm.findViewById(R.id.tvPaActionPreviewCommit)).getText().toString());
                TextView btnConfirm = cardConfirm.findViewById(R.id.btnPaActionConfirm);
                assertEquals(View.VISIBLE, btnConfirm.getVisibility());
                assertTrue(btnConfirm.isEnabled());
                assertEquals("核对预览并确认执行", btnConfirm.getText().toString());
                assertEquals(View.GONE, cardConfirm.findViewById(R.id.layoutPaActionReplanBox).getVisibility());
                assertEquals(View.GONE, cardConfirm.findViewById(R.id.layoutPaActionReceiptBox).getVisibility());

                // 2c) applied: 「已经应用」+ receipt + view-task button
                View cardApplied = actionList.getChildAt(2);
                assertEquals("已经应用", ((TextView) cardApplied.findViewById(R.id.tvPaActionStageBadge)).getText().toString());
                assertEquals(View.VISIBLE, cardApplied.findViewById(R.id.layoutPaActionReceiptBox).getVisibility());
                String receipt = ((TextView) cardApplied.findViewById(R.id.tvPaActionReceipt)).getText().toString();
                assertTrue(receipt, receipt.startsWith("电脑端已接收派单并创建任务"));
                assertTrue(receipt, receipt.contains("最终人工验收与确认交付仍在电脑端完成"));
                TextView btnViewTask = cardApplied.findViewById(R.id.btnPaActionViewTask);
                assertEquals(View.VISIBLE, btnViewTask.getVisibility());
                assertEquals("查看任务结果", btnViewTask.getText().toString());
                assertEquals(View.GONE, cardApplied.findViewById(R.id.layoutPaActionPreviewBox).getVisibility());
                assertEquals(View.GONE, cardApplied.findViewById(R.id.layoutPaActionReplanBox).getVisibility());

                // 2d) needs_replan: old/new baseline + replan button
                View cardReplan = actionList.getChildAt(3);
                assertEquals("项目基线已变化，请重选范围",
                        ((TextView) cardReplan.findViewById(R.id.tvPaActionStageBadge)).getText().toString());
                assertEquals(View.VISIBLE, cardReplan.findViewById(R.id.layoutPaActionReplanBox).getVisibility());
                assertEquals("旧基线：aaaaaaaa11",
                        ((TextView) cardReplan.findViewById(R.id.tvPaActionOldBaseline)).getText().toString());
                assertEquals("新基线：bbbbbbbb (bbbbbbbb2222222222)",
                        ((TextView) cardReplan.findViewById(R.id.tvPaActionNewBaseline)).getText().toString());
                TextView tvDiff = cardReplan.findViewById(R.id.tvPaActionBaselineDiff);
                assertEquals(View.VISIBLE, tvDiff.getVisibility());
                assertEquals("app 目录下有 3 个文件发生变化", tvDiff.getText().toString());
                TextView btnReplan = cardReplan.findViewById(R.id.btnPaActionReplan);
                assertEquals(View.VISIBLE, btnReplan.getVisibility());
                assertEquals("刷新并重选范围", btnReplan.getText().toString());
                assertEquals(View.GONE, cardReplan.findViewById(R.id.layoutPaActionPreviewBox).getVisibility());
                assertEquals(View.GONE, cardReplan.findViewById(R.id.layoutPaActionReceiptBox).getVisibility());

                // Desktop goes offline: online controls and stale task cards must disappear
                controller.renderTasksAndManagementForTest(
                        PaMobileModels.PaTasksSnapshot.offline(),
                        PaMobileModels.ManagementSnapshot.offline());
                assertEquals("桌面 PA 当前离线",
                        ((TextView) activity.findViewById(R.id.tvMyPaStatusTitle)).getText().toString());
                assertEquals(0, ((ViewGroup) activity.findViewById(R.id.layoutMyPaTaskList)).getChildCount());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.cardMyPaEmpty).getVisibility());
                assertEquals(View.GONE, activity.findViewById(R.id.layoutMyPaActionsSection).getVisibility());
            });
        }
    }

    @Test
    public void pilgrimModelPill_defaultsToServerChannelAndShowsVerifiedCandidates() {
        Context appContext = ApplicationProvider.getApplicationContext();
        AgentSettingsSnapshot agentSettingsSnapshot = AgentSettingsSnapshot.capture(appContext);
        PrefsSnapshot pilgrimPrefsSnapshot = PrefsSnapshot.capture(appContext, PilgrimAssistantStore.PREFS_NAME);
        AgentModelSettings settings = new AgentModelSettings(appContext);

        try {
            settings.setAdvancedDirectModelEnabled(false);
            List<PilgrimAssistantStore.WorkCandidate> candidates = Arrays.asList(
                    new PilgrimAssistantStore.WorkCandidate(
                            "孤独摇滚！",
                            328609,
                            "下北泽 Shelter",
                            true,
                            "已核实实景地标",
                            "https://example.invalid/source/shelter",
                            "pt-shelter"
                    ),
                    new PilgrimAssistantStore.WorkCandidate(
                            "路人女主的养成方法",
                            0,
                            "",
                            false,
                            "视觉特征相近"
                    )
            );
            TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                    "home_result",
                    "孤独摇滚！",
                    328609,
                    "下北泽站北口",
                    "东京都世田谷区北泽 2 丁目",
                    35.6616,
                    139.6666,
                    0,
                    "",
                    null,
                    null,
                    "",
                    ""
            );
            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            intent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, snapshot.toJsonString());

            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    TextView pill = activity.findViewById(R.id.btnAgentModelEffort);
                    TextView popoverModel = activity.findViewById(R.id.btnEffortPopoverModel);
                    assertNotNull(pill);
                    assertNotNull(popoverModel);
                    assertEquals(View.VISIBLE, pill.getVisibility());
                    String pillText = pill.getText().toString();
                    assertTrue("Default pill must show 巡礼服务端, got: " + pillText,
                            pillText.contains("巡礼服务端"));
                    assertFalse("Default pill must not show DeepSeek V4.1, got: " + pillText,
                            pillText.contains("DeepSeek"));
                    assertEquals("巡礼服务端（默认） ›", popoverModel.getText().toString());
                    assertFalse(popoverModel.getText().toString().contains("DeepSeek"));
                });

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    scenario.onActivity(activity -> PilgrimV01Sheets.showWorkCandidateAndCorrectionSheet(
                            activity,
                            snapshot,
                            candidates,
                            null,
                            new PilgrimV01Sheets.WorkSelectionCallback() {
                                @Override
                                public void onSelectionApplied(
                                        @NonNull String workName,
                                        int subjectId,
                                        @NonNull String spotName,
                                        boolean spotConfirmed,
                                        boolean saveLongTermMemory
                                ) {
                                }
                            }
                    ));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    scenario.onActivity(activity -> {
                        assertNotNull("Candidate sheet heading", findInGlobalWindows("核对作品与取景机位"));
                        View verifiedHeader = findTagInGlobalWindows(PilgrimV01Sheets.TAG_CANDIDATE_VERIFIED_SECTION);
                        assertNotNull("Verified section must render", verifiedHeader);
                        assertNotNull("已核实取景来源 header", findInGlobalWindows("已核实取景来源"));
                        assertNotNull("Verified spot name must render", findInGlobalWindows("下北泽 Shelter"));
                        assertNotNull("Verified source link action", findInGlobalWindows("查看来源 ↗"));

                        View unverifiedToggle = findTagInGlobalWindows(PilgrimV01Sheets.TAG_CANDIDATE_UNVERIFIED_TOGGLE);
                        assertNotNull("Unverified toggle must render", unverifiedToggle);
                        assertNotNull(findInGlobalWindows("待核实线索 · 更多候选（1）"));
                        View unverifiedWork = findInGlobalWindows("路人女主的养成方法");
                        assertNotNull("Unverified candidate card exists", unverifiedWork);
                        assertFalse("Unverified candidates must stay collapsed by default", unverifiedWork.isShown());
                    });

                    scenario.onActivity(activity -> PilgrimV01Sheets.showLayeredGuideSheet(
                            activity,
                            snapshot,
                            true,
                            null,
                            new PilgrimV01Sheets.GuideActionCallback() {
                                @Override
                                public void onConfirmSpotRequested() {
                                }

                                @Override
                                public void onNavigateSpotRequested() {
                                }

                                @Override
                                public void onAskDetailedInChat(@NonNull String prompt) {
                                }
                            }
                    ));
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    scenario.onActivity(activity -> {
                        assertNotNull("Layered guide heading", findInGlobalWindows("现场导游解说"));
                        View note = findExactTextInGlobalWindows(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE);
                        assertNotNull("Unverified scene tag must render exactly", note);
                        assertEquals("此点位对应的具体桥段待核实", ((TextView) note).getText().toString());
                    });
                }
            }
        } finally {
            pilgrimPrefsSnapshot.restore();
            agentSettingsSnapshot.restore();
        }
    }

    @Test
    public void longRouteDraftCard_collapsesExtraStopsShowsHoursBadgesAndCopyAction() {
        Context appContext = ApplicationProvider.getApplicationContext();
        TourAuthSession auth = new TourAuthSession(appContext);
        String appUserId = auth.getCurrentAppUserId();
        AgentSessionStore sessionStore = new AgentSessionStore(appContext);
        PrefsSnapshot pilgrimPrefsSnapshot = PrefsSnapshot.capture(appContext, PilgrimAssistantStore.PREFS_NAME);
        String testSessionId = "test_long_route_card_" + System.currentTimeMillis();

        List<TourAgentModels.AgentStopItem> stops = Arrays.asList(
                new TourAgentModels.AgentStopItem("第1站 须贺神社", "新宿区", "经典阶梯", 35.6852, 139.7224, "主场景", "", 0, 0, "existing", PilgrimAssistantStore.HOURS_VERIFIED, "全天开放", "你的名字。", 20),
                new TourAgentModels.AgentStopItem("第2站 国立新美术馆", "港区", "咖啡厅", 35.6653, 139.7264, "中段", "", 900, 12, "proposed", PilgrimAssistantStore.HOURS_CLOSING_SOON, "18:00 闭馆", "你的名字。", 30),
                new TourAgentModels.AgentStopItem("第3站 信浓町天桥", "新宿区", "黄昏桥段", 35.6801, 139.7202, "傍晚", "", 600, 8, "proposed", PilgrimAssistantStore.HOURS_UNKNOWN, "", "你的名字。", 15),
                new TourAgentModels.AgentStopItem("第4站 四谷站", "新宿区", "汇合点", 35.6860, 139.7306, "前段", "", 500, 7, "proposed", PilgrimAssistantStore.HOURS_VERIFIED, "全天开放", "你的名字。", 15),
                new TourAgentModels.AgentStopItem("第5站 东京站丸之内", "千代田区", "延伸机位", 35.6812, 139.7671, "延伸", "", 1500, 18, "proposed", PilgrimAssistantStore.HOURS_VERIFIED, "全天开放", "你的名字。", 20),
                new TourAgentModels.AgentStopItem("第6站 涩谷晴空展望", "涩谷区", "夜景机位", 35.6580, 139.7016, "夜景", "", 1200, 15, "proposed", PilgrimAssistantStore.HOURS_CLOSING_SOON, "21:30 截止", "你的名字。", 25)
        );
        TourAgentModels.AgentCard routeCard = new TourAgentModels.AgentCard(
                "route_draft",
                "route_long_test",
                "", "", "",
                "你的名字。 · 顺路顺序建议",
                "共 6 站 · 草稿尚未写入",
                "draft",
                0,
                "你的名字。 巡礼路线",
                false,
                "", "",
                null,
                stops,
                null,
                "", ""
        );
        List<TourAgentModels.AgentChatMessage> msgs = Arrays.asList(
                new TourAgentModels.AgentChatMessage(true, "帮我排 6 个点位的一日顺路巡礼", null, ""),
                new TourAgentModels.AgentChatMessage(false, "已为你整理 6 处顺路点位与闭馆风险提醒。", Collections.singletonList(routeCard), "direct_fallback")
        );
        AgentSessionStore.SavedSession saved = new AgentSessionStore.SavedSession(
                testSessionId,
                "长路线折叠验收",
                "",
                "",
                false,
                "2026-12-03T05:00:00Z",
                "2026-12-03T05:01:00Z",
                "",
                0,
                0,
                TourAgentModels.AgentContextSnapshot.empty(),
                msgs
        );

        try {
            sessionStore.saveOrUpdateSession(appUserId, saved);
            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    AgentAssistantController controller = activity.getAgentController();
                    assertNotNull(controller);
                    controller.restoreSavedSession(saved);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    View feed = activity.findViewById(R.id.layoutAgentFeed);
                    assertNotNull(feed);
                    assertNotNull("Expected copy action on assistant bubble", findViewWithExactText(feed, "复制"));
                    assertNotNull("Expected closing soon risk summary", findViewContainingText(feed, "临近关门"));
                    assertNotNull("Expected stop 1 visible", findViewContainingText(feed, "第1站 须贺神社"));
                    View expandBtn = findViewContainingText(feed, "展开其余 2 站");
                    assertNotNull("Long route (>4 stops) must render collapse toggle", expandBtn);
                    View stop5Before = findViewContainingText(feed, "第5站 东京站丸之内");
                    assertNotNull(stop5Before);
                    assertFalse("Stop 5 should be collapsed initially", stop5Before.isShown());

                    expandBtn.performClick();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    View feed = activity.findViewById(R.id.layoutAgentFeed);
                    View collapseBtn = findViewContainingText(feed, "收起部分站点");
                    assertNotNull("Toggle should update to collapse label", collapseBtn);
                    View stop6After = findViewContainingText(feed, "第6站 涩谷晴空展望");
                    assertNotNull(stop6After);
                    assertTrue("Stop 6 should be visible after expanding", stop6After.isShown());
                });
            }
        } finally {
            sessionStore.deleteSession(appUserId, testSessionId);
            pilgrimPrefsSnapshot.restore();
        }
    }

    @Test
    public void modelPickerSheet_exposesOnlyUnifiedCustomThirdPartyChannelWithoutOpenCodeSection() {
        Context appContext = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(appContext, AgentAssistantActivity.class);
        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                View btnModels = activity.findViewById(R.id.btnAgentModelSettings);
                assertNotNull(btnModels);
                btnModels.performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            SystemClock.sleep(300L);

            scenario.onActivity(activity -> {
                assertNotNull("Expected unified custom model heading", findInGlobalWindows("自定义第三方模型"));
                assertNotNull("Expected add custom model button", findInGlobalWindows("添加模型"));
                assertTrue("Dedicated OpenCode Go section must be removed",
                        findInGlobalWindows("OpenCode Go 频道") == null);
                assertTrue("Dedicated OpenCode Go key row must be removed",
                        findInGlobalWindows("OpenCode Go 频道密钥") == null);
            });
        }
    }

    @Test
    public void restoredSession_rendersCompactionMarkerAndCopyableCodeBlock() {
        Context appContext = ApplicationProvider.getApplicationContext();
        TourAuthSession auth = new TourAuthSession(appContext);
        String appUserId = auth.getCurrentAppUserId();
        AgentSessionStore sessionStore = new AgentSessionStore(appContext);
        String testSessionId = "test_marker_codeblock_" + System.currentTimeMillis();

        List<TourAgentModels.AgentChatMessage> msgs = Arrays.asList(
                new TourAgentModels.AgentChatMessage(true, "给我梦之大桥机位坐标", null, ""),
                new TourAgentModels.AgentChatMessage(
                        false,
                        "坐标信息如下：\n```coords\n35.6298, 139.7942\n```\n可直接复制到地图检索。",
                        Collections.emptyList(),
                        "direct_fallback"
                )
        );
        AgentSessionStore.SavedSession saved = new AgentSessionStore.SavedSession(
                testSessionId,
                "Marker 与代码块验收",
                "",
                "",
                false,
                "2026-12-08T05:00:00Z",
                "2026-12-08T05:05:00Z",
                "已确认台场梦之大桥机位与 16:30 黄金光线时段",
                4,
                1,
                TourAgentModels.AgentContextSnapshot.empty(),
                msgs
        );

        try {
            sessionStore.saveOrUpdateSession(appUserId, saved);
            Intent intent = new Intent(appContext, AgentAssistantActivity.class);
            try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> {
                    AgentAssistantController controller = activity.getAgentController();
                    assertNotNull(controller);
                    controller.restoreSavedSession(saved);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    View feed = activity.findViewById(R.id.layoutAgentFeed);
                    assertNotNull(feed);

                    View markerPill = findViewContainingText(feed, "已折叠 4 轮");
                    assertNotNull("Compaction marker pill should render", markerPill);
                    assertTrue(markerPill.isShown());

                    View summaryDetail = findViewContainingText(feed, "已确认台场梦之大桥机位");
                    assertNotNull("Compaction marker detail should exist", summaryDetail);
                    assertFalse("Compaction marker detail should stay collapsed initially", summaryDetail.isShown());

                    markerPill.performClick();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                scenario.onActivity(activity -> {
                    View feed = activity.findViewById(R.id.layoutAgentFeed);
                    View summaryDetailAfter = findViewContainingText(feed, "已确认台场梦之大桥机位");
                    assertNotNull(summaryDetailAfter);
                    assertTrue("Compaction marker detail should expand when clicked", summaryDetailAfter.isShown());

                    assertNotNull("Restore divider marker should render", findViewContainingText(feed, "已恢复历史对话"));
                    assertNotNull("CodeBlock language label should render", findViewWithExactText(feed, "COORDS"));
                    assertNotNull("CodeBlock content should render", findViewWithExactText(feed, "35.6298, 139.7942"));
                    assertNotNull("CodeBlock copy button should render", findViewWithExactText(feed, "复制代码"));
                    assertNotNull("Assistant footer copy button should preserve exact text", findViewWithExactText(feed, "复制"));
                });
            }
        } finally {
            sessionStore.deleteSession(appUserId, testSessionId);
        }
    }

    @Nullable
    private static View findTagInGlobalWindows(@NonNull String tag) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
            View found = windowRoot.findViewWithTag(tag);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Nullable
    private static View findExactTextInGlobalWindows(@NonNull String exact) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
            View found = findViewWithExactText(windowRoot, exact);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Nullable
    private static View findViewWithExactText(@NonNull View root, @NonNull String exact) {
        if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null && exact.equals(text.toString())) {
                return root;
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewWithExactText(group.getChildAt(i), exact);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void waitForDrawerOpenState(
            @NonNull ActivityScenario<AgentAssistantActivity> scenario,
            boolean expectedOpen
    ) {
        long deadline = SystemClock.uptimeMillis() + 2000L;
        final boolean[] matched = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                DrawerLayout drawer = activity.findViewById(R.id.drawerAgentAssistant);
                if (drawer != null) {
                    drawer.invalidate();
                    matched[0] = drawer.isDrawerOpen(GravityCompat.START) == expectedOpen;
                }
            });
            if (matched[0]) {
                return;
            }
            SystemClock.sleep(35L);
        }
    }

    private static boolean performClickOnSelfOrClickableParent(@Nullable View target) {
        View cur = target;
        while (cur != null) {
            if (cur.hasOnClickListeners()) {
                return cur.performClick();
            }
            if (cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
            } else {
                break;
            }
        }
        return false;
    }

    @Nullable
    private static View findInGlobalWindows(@NonNull String substring) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
            View found = findViewContainingText(windowRoot, substring);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Nullable
    private static View findViewContainingText(@NonNull View root, @NonNull String substring) {
        if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null && text.toString().contains(substring)) {
                return root;
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewContainingText(group.getChildAt(i), substring);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class AgentSettingsSnapshot {
        private static final String KEY_REASONING_EFFORT = "agent_reasoning_effort";
        private static final String KEY_ULTRA_FAST = "agent_ultra_fast_enabled";
        private static final String KEY_ADVANCED_DIRECT = "agent_advanced_direct_enabled";

        private final SharedPreferences prefs;
        private final boolean hasEffort;
        @Nullable private final String effort;
        private final boolean hasUltraFast;
        private final boolean ultraFast;
        private final boolean hasAdvancedDirect;
        private final boolean advancedDirect;

        private AgentSettingsSnapshot(
                @NonNull SharedPreferences prefs,
                boolean hasEffort,
                @Nullable String effort,
                boolean hasUltraFast,
                boolean ultraFast,
                boolean hasAdvancedDirect,
                boolean advancedDirect
        ) {
            this.prefs = prefs;
            this.hasEffort = hasEffort;
            this.effort = effort;
            this.hasUltraFast = hasUltraFast;
            this.ultraFast = ultraFast;
            this.hasAdvancedDirect = hasAdvancedDirect;
            this.advancedDirect = advancedDirect;
        }

        @NonNull
        static AgentSettingsSnapshot capture(@NonNull Context context) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(AgentModelSettings.PREFS_NAME, Context.MODE_PRIVATE);
            return new AgentSettingsSnapshot(
                    prefs,
                    prefs.contains(KEY_REASONING_EFFORT),
                    prefs.getString(KEY_REASONING_EFFORT, null),
                    prefs.contains(KEY_ULTRA_FAST),
                    prefs.getBoolean(KEY_ULTRA_FAST, false),
                    prefs.contains(KEY_ADVANCED_DIRECT),
                    prefs.getBoolean(KEY_ADVANCED_DIRECT, false)
            );
        }

        void restore() {
            SharedPreferences.Editor editor = prefs.edit();
            if (hasEffort) {
                editor.putString(KEY_REASONING_EFFORT, effort);
            } else {
                editor.remove(KEY_REASONING_EFFORT);
            }
            if (hasUltraFast) {
                editor.putBoolean(KEY_ULTRA_FAST, ultraFast);
            } else {
                editor.remove(KEY_ULTRA_FAST);
            }
            if (hasAdvancedDirect) {
                editor.putBoolean(KEY_ADVANCED_DIRECT, advancedDirect);
            } else {
                editor.remove(KEY_ADVANCED_DIRECT);
            }
            editor.commit();
        }
    }

    private static final class PrefsSnapshot {
        private final SharedPreferences prefs;
        private final Map<String, Object> entries;

        private PrefsSnapshot(@NonNull SharedPreferences prefs, @NonNull Map<String, Object> entries) {
            this.prefs = prefs;
            this.entries = entries;
        }

        @NonNull
        static PrefsSnapshot capture(@NonNull Context context, @NonNull String prefsName) {
            SharedPreferences prefs = context.getApplicationContext()
                    .getSharedPreferences(prefsName, Context.MODE_PRIVATE);
            Map<String, Object> copy = new HashMap<>();
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                Object val = entry.getValue();
                if (val instanceof Set) {
                    Set<String> setCopy = new HashSet<>();
                    for (Object item : (Set<?>) val) {
                        if (item instanceof String) {
                            setCopy.add((String) item);
                        }
                    }
                    copy.put(entry.getKey(), setCopy);
                } else {
                    copy.put(entry.getKey(), val);
                }
            }
            return new PrefsSnapshot(prefs, copy);
        }

        @SuppressWarnings("unchecked")
        void restore() {
            SharedPreferences.Editor editor = prefs.edit().clear();
            for (Map.Entry<String, Object> entry : entries.entrySet()) {
                String key = entry.getKey();
                Object val = entry.getValue();
                if (val instanceof String) {
                    editor.putString(key, (String) val);
                } else if (val instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) val);
                } else if (val instanceof Integer) {
                    editor.putInt(key, (Integer) val);
                } else if (val instanceof Long) {
                    editor.putLong(key, (Long) val);
                } else if (val instanceof Float) {
                    editor.putFloat(key, (Float) val);
                } else if (val instanceof Set) {
                    editor.putStringSet(key, new HashSet<>((Set<String>) val));
                }
            }
            editor.commit();
        }
    }

    private static final class SessionSnapshot {
        private final AgentSessionStore sessionStore;
        private final String appUserId;
        private final Set<String> originalIds;

        private SessionSnapshot(
                @NonNull AgentSessionStore sessionStore,
                @NonNull String appUserId,
                @NonNull Set<String> originalIds
        ) {
            this.sessionStore = sessionStore;
            this.appUserId = appUserId;
            this.originalIds = originalIds;
        }

        @NonNull
        static SessionSnapshot capture(@NonNull Context context) {
            AgentSessionStore store = new AgentSessionStore(context);
            String userId = new TourAuthSession(context).getCurrentAppUserId();
            Set<String> ids = new HashSet<>();
            for (AgentSessionStore.SavedSession s : store.listSessions(userId)) {
                ids.add(s.sessionId);
            }
            return new SessionSnapshot(store, userId, ids);
        }

        void deleteCreatedSessions() {
            for (AgentSessionStore.SavedSession s : sessionStore.listSessions(appUserId)) {
                if (!originalIds.contains(s.sessionId)) {
                    sessionStore.deleteSession(appUserId, s.sessionId);
                }
            }
        }
    }
}
