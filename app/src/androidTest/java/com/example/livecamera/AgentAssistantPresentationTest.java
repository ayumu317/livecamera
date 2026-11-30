package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class AgentAssistantPresentationTest {

    @Test
    public void fullScreenAgentAssistant_rendersGlassHeaderContextPillAndQuickCards() {
        Context appContext = ApplicationProvider.getApplicationContext();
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
                View strip = activity.findViewById(R.id.layoutPilgrimV01Strip);
                TextView tvFallback = activity.findViewById(R.id.tvPilgrimVisionFallbackBadge);
                TextView btnCandidates = activity.findViewById(R.id.btnPilgrimWorkCandidates);
                TextView btnGuide = activity.findViewById(R.id.btnPilgrimLayeredGuide);
                TextView btnDrafts = activity.findViewById(R.id.btnPilgrimRouteDrafts);
                TextView btnInTrip = activity.findViewById(R.id.btnPilgrimInTripMode);

                assertNotNull(strip);
                assertNotNull(tvFallback);
                assertNotNull(btnCandidates);
                assertNotNull(btnGuide);
                assertNotNull(btnDrafts);
                assertNotNull(btnInTrip);

                assertEquals(View.VISIBLE, strip.getVisibility());
                assertEquals(View.VISIBLE, tvFallback.getVisibility());
                assertTrue("Expected fallback badge to contain 备用, got: " + tvFallback.getText(),
                        tvFallback.getText().toString().contains("备用"));
                assertTrue(tvFallback.isClickable());

                assertEquals(View.VISIBLE, btnCandidates.getVisibility());
                assertTrue(btnCandidates.isClickable());
                assertEquals(View.VISIBLE, btnGuide.getVisibility());
                assertTrue(btnGuide.isClickable());
                assertEquals(View.VISIBLE, btnDrafts.getVisibility());
                assertTrue(btnDrafts.isClickable());
                assertEquals(View.VISIBLE, btnInTrip.getVisibility());
                assertTrue(btnInTrip.isClickable());

                tvFallback.performClick();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    btnGuide.performClick();
                }
            });

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> {
                    View guideHeading = findInGlobalWindows("无剧透现场导游解说");
                    View confirmSpotBtn = findInGlobalWindows("确认当前机位，解锁场景解说与导航");
                    assertNotNull("Layered guide sheet heading should be visible", guideHeading);
                    assertNotNull("Confirm spot button should be visible when spotConfirmed is false", confirmSpotBtn);
                    confirmSpotBtn.performClick();

                    TextView btnCandidates = activity.findViewById(R.id.btnPilgrimWorkCandidates);
                    btnCandidates.performClick();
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
                    TextView btnHistory = activity.findViewById(R.id.btnPilgrimHistory);
                    TextView btnNewChat = activity.findViewById(R.id.btnPilgrimNewChat);

                    assertNotNull(btnHistory);
                    assertNotNull(btnNewChat);
                    assertEquals(View.VISIBLE, btnHistory.getVisibility());
                    assertEquals(View.VISIBLE, btnNewChat.getVisibility());
                    assertTrue(btnHistory.isClickable());
                    assertTrue(btnNewChat.isClickable());
                    assertTrue("Expected btnPilgrimHistory to show 历史会话, got: " + btnHistory.getText(),
                            btnHistory.getText().toString().contains("历史会话"));

                    btnHistory.performClick();
                });

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View sheetHeading = findInGlobalWindows("历史会话与项目");
                        View projectChip = findInGlobalWindows(testProjectName);
                        View sessionTitleView = findInGlobalWindows("命运石之门秋叶原巡礼");
                        assertNotNull("Session history sheet heading should be visible", sheetHeading);
                        assertNotNull("Custom project chip should be visible", projectChip);
                        assertNotNull("Saved session card should be visible", sessionTitleView);

                        assertTrue("Clicking saved session card should succeed",
                                performClickOnSelfOrClickableParent(sessionTitleView));
                    });

                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View cardWelcome = activity.findViewById(R.id.cardAgentWelcome);
                        ViewGroup layoutFeed = activity.findViewById(R.id.layoutAgentFeed);
                        TextView btnHistory = activity.findViewById(R.id.btnPilgrimHistory);
                        TextView btnNewChat = activity.findViewById(R.id.btnPilgrimNewChat);
                        View contextBar = activity.findViewById(R.id.layoutAgentContextBar);
                        TextView tvContext = activity.findViewById(R.id.tvAgentContextText);

                        assertEquals(View.GONE, cardWelcome.getVisibility());
                        assertTrue("Restored feed should contain user + assistant bubbles",
                                layoutFeed.getChildCount() >= 2);
                        assertEquals("历史 · " + testProjectName, btnHistory.getText().toString());
                        assertEquals(View.VISIBLE, contextBar.getVisibility());
                        assertTrue(tvContext.getText().toString().contains("秋叶原无线电会馆"));

                        btnNewChat.performClick();
                        assertEquals(View.VISIBLE, cardWelcome.getVisibility());
                        assertEquals(0, layoutFeed.getChildCount());
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                }
            }
        } finally {
            store.deleteSession(appUserId, testSessionId);
            if (!projectExistedBefore && createdProjectId != null) {
                store.deleteProject(appUserId, createdProjectId);
            }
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
}
