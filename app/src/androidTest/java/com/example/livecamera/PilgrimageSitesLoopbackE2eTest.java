package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.any;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;

import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Live real-device E2E acceptance test against isolated local Sites Worker at http://127.0.0.1:5176
 * over ADB reverse (tcp:5176 -> tcp:5176).
 *
 * Run explicitly via:
 *   adb shell am instrument -w -e class com.example.livecamera.PilgrimageSitesLoopbackE2eTest \
 *       com.example.livecamera.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4.class)
@LargeTest
public class PilgrimageSitesLoopbackE2eTest {

    private static final String TAG = "SitesLoopbackE2E";
    private static final String LOOPBACK_BASE_URL = "http://127.0.0.1:5176";
    private static final String AUTH_PREFS_NAME = "tour_auth_session";

    private Context appContext;
    private String savedBackendOverride;
    private boolean hadBackendOverride;
    private Map<String, ?> savedAuthPrefs;
    private String testUsername;
    private String testAuthCred;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();

        // Snapshot existing user settings & auth session so real account data is never lost
        SharedPreferences settingsPrefs = appContext.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE);
        hadBackendOverride = settingsPrefs.contains(
                TourManagementBackendConfig.PREF_MANAGEMENT_BASE_URL_OVERRIDE);
        savedBackendOverride = settingsPrefs.getString(
                TourManagementBackendConfig.PREF_MANAGEMENT_BASE_URL_OVERRIDE, "");

        SharedPreferences authPrefs = appContext.getSharedPreferences(
                AUTH_PREFS_NAME, Context.MODE_PRIVATE);
        savedAuthPrefs = new HashMap<>(authPrefs.getAll());

        // Point Debug backend override to local Sites loopback gateway
        TourManagementBackendConfig.saveOverride(appContext, LOOPBACK_BASE_URL);
        assertEquals(LOOPBACK_BASE_URL, TourManagementBackendConfig.resolveBaseUrl(appContext));

        // Register a fresh isolated test account on local Sites D1
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        testUsername = "e2e_" + suffix;
        String testPass = "Pass_" + suffix + "_99";

        TourInfoApiClient infoClient = TourManagementBackendConfig.newClient(appContext);
        AtomicReference<TourAuthResult> authRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();
        CountDownLatch regLatch = new CountDownLatch(1);
        infoClient.register(testUsername, testPass, testPass, new TourInfoApiClient.ApiCallback<TourAuthResult>() {
            @Override
            public void onSuccess(TourAuthResult result) {
                authRef.set(result);
                regLatch.countDown();
            }

            @Override
            public void onFailure(Exception error) {
                errRef.set(error);
                regLatch.countDown();
            }
        });
        assertTrue("Register timed out against " + LOOPBACK_BASE_URL, regLatch.await(12, TimeUnit.SECONDS));
        if (errRef.get() != null) {
            throw new AssertionError("Register failed against " + LOOPBACK_BASE_URL + ": " + errRef.get().getMessage(), errRef.get());
        }
        TourAuthResult authResult = authRef.get();
        assertNotNull("Expected non-null TourAuthResult", authResult);
        testAuthCred = authResult.getToken();
        assertFalse("Expected non-empty session credential", testAuthCred == null || testAuthCred.trim().isEmpty());

        TourAuthSession session = new TourAuthSession(appContext);
        session.save(authResult);
        assertTrue(session.isLoggedIn());
        assertEquals(testUsername, session.getCurrentAppUserId());

        // Ensure clean local drafts for this fresh test user
        clearLocalDraftsForUser(testUsername);
    }

    @After
    public void tearDown() {
        if (appContext == null) return;
        if (testUsername != null) {
            clearLocalDraftsForUser(testUsername);
        }
        // Restore backend override
        if (hadBackendOverride) {
            TourManagementBackendConfig.saveOverride(appContext, savedBackendOverride);
        } else {
            TourManagementBackendConfig.clearOverride(appContext);
        }
        // Restore original auth session verbatim
        SharedPreferences authPrefs = appContext.getSharedPreferences(
                AUTH_PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = authPrefs.edit().clear();
        if (savedAuthPrefs != null) {
            for (Map.Entry<String, ?> entry : savedAuthPrefs.entrySet()) {
                Object val = entry.getValue();
                if (val instanceof String) {
                    editor.putString(entry.getKey(), (String) val);
                } else if (val instanceof Boolean) {
                    editor.putBoolean(entry.getKey(), (Boolean) val);
                } else if (val instanceof Integer) {
                    editor.putInt(entry.getKey(), (Integer) val);
                } else if (val instanceof Long) {
                    editor.putLong(entry.getKey(), (Long) val);
                } else if (val instanceof Float) {
                    editor.putFloat(entry.getKey(), (Float) val);
                }
            }
        }
        editor.commit();
    }

    @Test
    public void pilgrimageRouteDraft_saveEditReenterAndConfirmFormalPlan_againstLoopbackSites() throws Exception {
        TourAgentModels.AgentStopItem stop1 = new TourAgentModels.AgentStopItem(
                "须贺神社阶梯",
                "东京都新宿区须贺町 5-6",
                "经典阶梯同框机位",
                35.6852,
                139.7219,
                "第 1 幕",
                "",
                0,
                0,
                "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED,
                "09:00-17:00",
                "你的名字。",
                25
        );
        TourAgentModels.AgentStopItem stop2 = new TourAgentModels.AgentStopItem(
                "信浓町天桥",
                "东京都新宿区信浓町站前",
                "黄昏剪影取景天桥",
                35.6801,
                139.7203,
                "第 2 幕",
                "",
                620,
                8,
                "proposed",
                PilgrimAssistantStore.HOURS_VERIFIED,
                "全天开放",
                "你的名字。",
                20
        );

        TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                "result",
                "你的名字。",
                160209,
                "须贺神社阶梯",
                "东京都新宿区须贺町 5-6",
                35.6852,
                139.7219,
                0,
                "",
                Arrays.asList(stop1, stop2),
                Collections.emptyList(),
                "",
                ""
        ).withSpotConfirmed(true, "pt_suga_01").withImageFingerprint("e2e_fp_suga_01");

        TourAgentApiClient agentClient = new TourAgentApiClient(appContext);
        TourInfoApiClient infoClient = TourManagementBackendConfig.newClient(appContext);

        String cloudDraftId;
        int initialRevision;
        int updatedRevision;
        String routePreviewStatus;

        // ============================================================
        // STEP 1 & STEP 2 (part A): Generate draft in UI, sync to Sites (rev 1),
        // run route preview (capture fallback), edit order in UI & sync (rev 2)
        // ============================================================
        Intent launchIntent = new Intent(appContext, AgentAssistantActivity.class);
        launchIntent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, snapshot.toJsonString());
        launchIntent.putExtra(AgentAssistantActivity.EXTRA_INITIAL_TAB, AgentAssistantActivity.TAB_PILGRIM);

        try (ActivityScenario<AgentAssistantActivity> scenario1 = ActivityScenario.launch(launchIntent)) {
            openRouteDraftSheetFromSidebar();

            // Step 1: Click "上传到云端" (POST /api/app/agent/drafts)
            waitForDialogContentDescription(PilgrimV01Sheets.TAG_DRAFT_SYNC_CLOUD_BUTTON, 8_000L);
            onView(withContentDescription(PilgrimV01Sheets.TAG_DRAFT_SYNC_CLOUD_BUTTON))
                    .inRoot(isDialog())
                    .perform(clickDirectly());

            waitForDialogText("云端草稿 · 第 1 版", 10_000L);

            List<TourAgentModels.CloudDraft> draftsAfterCreate = fetchCloudDraftsSync(agentClient);
            assertEquals("Expected 1 cloud draft created on Sites", 1, draftsAfterCreate.size());
            TourAgentModels.CloudDraft created = draftsAfterCreate.get(0);
            cloudDraftId = created.id;
            initialRevision = created.revision;
            assertFalse(cloudDraftId.isEmpty());
            assertEquals(1, initialRevision);
            assertEquals(2, created.stops.size());
            assertEquals("须贺神社阶梯", created.stops.get(0).name);
            assertEquals("信浓町天桥", created.stops.get(1).name);

            Log.i(TAG, "STEP1_DRAFT_CREATED device=" + Build.MODEL
                    + " base_url=" + LOOPBACK_BASE_URL
                    + " test_user=" + testUsername
                    + " draft_id=" + cloudDraftId
                    + " initial_revision=" + initialRevision
                    + " stops=" + joinStopNames(created.stops));

            // Also verify /api/app/agent/routes/preview live response & fallback against Sites
            TourAgentModels.RoutePreviewRequest previewReq = new TourAgentModels.RoutePreviewRequest(
                    new TourAgentModels.GeoCoordinate(35.6852, 139.7219),
                    TourAgentModels.RoutePreviewRequest.START_KIND_CONFIRMED_SPOT,
                    false,
                    "2026-12-02T10:00:00+09:00",
                    null,
                    null,
                    Arrays.asList(stop1, stop2),
                    Collections.emptyList()
            );
            TourAgentModels.RoutePreviewResult previewRes = previewRouteSync(agentClient, previewReq);
            routePreviewStatus = previewRes.status + " (alternatives=" + previewRes.alternatives.size()
                    + ", scheduled=" + previewRes.stops.size() + ")";
            Log.i(TAG, "STEP1_ROUTE_PREVIEW status=" + previewRes.status
                    + " nav_source=" + previewRes.navigationSource
                    + " scheduled_stops=" + previewRes.stops.size()
                    + " alternatives=" + previewRes.alternatives.size());

            // Step 2 (part A): Modify stop order in UI (click enabled "下移" on first stop)
            onView(allOf(withText("下移"), isEnabled()))
                    .inRoot(isDialog())
                    .perform(clickDirectly());

            // Save modified draft back to Sites (PUT /api/app/agent/drafts/{id} with revision=1)
            onView(withContentDescription(PilgrimV01Sheets.TAG_DRAFT_SYNC_CLOUD_BUTTON))
                    .inRoot(isDialog())
                    .perform(clickDirectly());

            waitForDialogText("云端草稿 · 第 2 版", 10_000L);
        }

        // ============================================================
        // STEP 2 (part B): Clear local draft cache, re-enter Activity,
        // read back updated revision=2 & reordered stops from Sites
        // ============================================================
        clearLocalDraftsForUser(testUsername);

        Intent reenterIntent = new Intent(appContext, AgentAssistantActivity.class);
        reenterIntent.putExtra(AgentAssistantActivity.EXTRA_INITIAL_TAB, AgentAssistantActivity.TAB_PILGRIM);

        try (ActivityScenario<AgentAssistantActivity> scenario2 = ActivityScenario.launch(reenterIntent)) {
            openRouteDraftSheetFromSidebar();

            // Wait for automatic GET /api/app/agent/drafts sync to populate revision 2 in UI
            waitForDialogText("云端草稿 · 第 2 版", 10_000L);

            TourAgentModels.CloudDraft fetched = fetchCloudDraftByIdSync(agentClient, cloudDraftId);
            updatedRevision = fetched.revision;
            assertEquals("Expected revision 2 after reorder edit", 2, updatedRevision);
            assertEquals(2, fetched.stops.size());
            assertEquals("信浓町天桥", fetched.stops.get(0).name);
            assertEquals("须贺神社阶梯", fetched.stops.get(1).name);

            Log.i(TAG, "STEP2_DRAFT_REENTER_VERIFIED draft_id=" + cloudDraftId
                    + " initial_revision=" + initialRevision
                    + " updated_revision=" + updatedRevision
                    + " stops=" + joinStopNames(fetched.stops));

            // ============================================================
            // STEP 3: Trigger server confirmation card (POST /actions/prepare),
            // explicitly click Confirm in UI (POST /actions/{id}/confirm),
            // and read back formal test travel plan from Sites
            // ============================================================
            onView(withText("生成行程确认提案（确认后写入正式行程）"))
                    .inRoot(isDialog())
                    .perform(clickDirectly());

            // Wait for server prepare confirmation sheet with Confirm button
            waitForDialogContentDescription(PilgrimV01Sheets.TAG_PREPARE_CONFIRM_BUTTON, 12_000L);

            // Explicitly click Confirm in UI
            onView(withContentDescription(PilgrimV01Sheets.TAG_PREPARE_CONFIRM_BUTTON))
                    .inRoot(isDialog())
                    .perform(clickDirectly());

            // Poll formal travel plans on Sites until the confirmed plan appears
            TourTravelPlanResult formalPlan = waitForFormalPlanOnSites(infoClient, 12_000L);
            assertNotNull("Expected formal travel plan created after UI confirmation", formalPlan);
            assertTrue("Expected positive formal plan_id", formalPlan.getId() > 0);

            TourTravelPlanOverviewResult overview = fetchTravelPlanOverviewSync(infoClient, formalPlan.getId());
            assertNotNull("Expected non-null travel plan overview", overview);
            assertNotNull("Expected non-null attractions list", overview.getAttractions());
            assertEquals("Expected 2 formal stops written", 2, overview.getAttractions().size());

            List<String> writtenNames = new ArrayList<>();
            for (TourTravelAttractionResult attr : overview.getAttractions()) {
                writtenNames.add(attr.getAttractionName());
            }
            assertEquals(Arrays.asList("信浓町天桥", "须贺神社阶梯"), writtenNames);

            Log.i(TAG, "STEP3_FORMAL_PLAN_CONFIRMED plan_id=" + formalPlan.getId()
                    + " plan_name=" + formalPlan.getPlanName()
                    + " added_count=" + writtenNames.size()
                    + " written_stops=" + String.join(" -> ", writtenNames)
                    + " route_preview=" + routePreviewStatus);
        }
    }

    private static ViewAction clickDirectly() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return any(View.class);
            }

            @Override
            public String getDescription() {
                return "perform direct UI click";
            }

            @Override
            public void perform(UiController uiController, View view) {
                view.performClick();
                uiController.loopMainThreadForAtLeast(250L);
            }
        };
    }

    private void openRouteDraftSheetFromSidebar() {
        onView(withId(R.id.btnAgentSidebar)).perform(click());
        waitMillis(450L);
        onView(withId(R.id.rowSidebarRouteDrafts)).perform(scrollTo(), click());
        waitMillis(450L);
    }

    private void waitForDialogText(@NonNull String expectedText, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        AssertionError lastError = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withText(containsString(expectedText)))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));
                return;
            } catch (Throwable err) {
                lastError = new AssertionError("Waiting for dialog text: " + expectedText, err);
                waitMillis(300L);
            }
        }
        if (lastError != null) throw lastError;
    }

    private void waitForDialogContentDescription(@NonNull String desc, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        AssertionError lastError = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withContentDescription(desc))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));
                return;
            } catch (Throwable err) {
                lastError = new AssertionError("Waiting for dialog view: " + desc, err);
                waitMillis(300L);
            }
        }
        if (lastError != null) throw lastError;
    }

    @NonNull
    private List<TourAgentModels.CloudDraft> fetchCloudDraftsSync(@NonNull TourAgentApiClient client) throws Exception {
        AtomicReference<List<TourAgentModels.CloudDraft>> out = new AtomicReference<>();
        AtomicReference<Exception> err = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        client.listDrafts(testAuthCred, new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
            @Override
            public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> result) {
                out.set(result);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                err.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        if (err.get() != null) throw err.get();
        return out.get() == null ? Collections.emptyList() : out.get();
    }

    @NonNull
    private TourAgentModels.CloudDraft fetchCloudDraftByIdSync(
            @NonNull TourAgentApiClient client,
            @NonNull String draftId
    ) throws Exception {
        AtomicReference<TourAgentModels.CloudDraft> out = new AtomicReference<>();
        AtomicReference<Exception> err = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        client.getDraft(testAuthCred, draftId, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                out.set(result);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                err.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        if (err.get() != null) throw err.get();
        assertNotNull(out.get());
        return out.get();
    }

    @NonNull
    private TourAgentModels.RoutePreviewResult previewRouteSync(
            @NonNull TourAgentApiClient client,
            @NonNull TourAgentModels.RoutePreviewRequest request
    ) throws Exception {
        AtomicReference<TourAgentModels.RoutePreviewResult> out = new AtomicReference<>();
        AtomicReference<Exception> err = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        client.previewRoute(testAuthCred, request, new TourAgentApiClient.ApiCallback<TourAgentModels.RoutePreviewResult>() {
            @Override
            public void onSuccess(@NonNull TourAgentModels.RoutePreviewResult result) {
                out.set(result);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                err.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        if (err.get() != null) throw err.get();
        assertNotNull(out.get());
        return out.get();
    }

    private TourTravelPlanResult waitForFormalPlanOnSites(
            @NonNull TourInfoApiClient client,
            long timeoutMs
    ) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            AtomicReference<TourTravelPlanPageResult> pageRef = new AtomicReference<>();
            CountDownLatch latch = new CountDownLatch(1);
            client.listTravelPlans(1, 20, testAuthCred, new TourInfoApiClient.ApiCallback<TourTravelPlanPageResult>() {
                @Override
                public void onSuccess(TourTravelPlanPageResult result) {
                    pageRef.set(result);
                    latch.countDown();
                }

                @Override
                public void onFailure(Exception error) {
                    latch.countDown();
                }
            });
            latch.await(6, TimeUnit.SECONDS);
            TourTravelPlanPageResult page = pageRef.get();
            if (page != null && page.getItems() != null && !page.getItems().isEmpty()) {
                return page.getItems().get(0);
            }
            waitMillis(400L);
        }
        return null;
    }

    @NonNull
    private TourTravelPlanOverviewResult fetchTravelPlanOverviewSync(
            @NonNull TourInfoApiClient client,
            int planId
    ) throws Exception {
        AtomicReference<TourTravelPlanOverviewResult> out = new AtomicReference<>();
        AtomicReference<Exception> err = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        client.getTravelPlanOverview(planId, testAuthCred, new TourInfoApiClient.ApiCallback<TourTravelPlanOverviewResult>() {
            @Override
            public void onSuccess(TourTravelPlanOverviewResult result) {
                out.set(result);
                latch.countDown();
            }

            @Override
            public void onFailure(Exception error) {
                err.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS));
        if (err.get() != null) throw err.get();
        assertNotNull(out.get());
        return out.get();
    }

    @NonNull
    private static String joinStopNames(@NonNull List<TourAgentModels.AgentStopItem> stops) {
        List<String> names = new ArrayList<>();
        for (TourAgentModels.AgentStopItem s : stops) {
            names.add(s.name);
        }
        return String.join(" -> ", names);
    }

    private void clearLocalDraftsForUser(@NonNull String userId) {
        String scope = userId.trim().replaceAll("[^A-Za-z0-9_.-]", "_");
        appContext.getSharedPreferences(PilgrimAssistantStore.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("drafts_" + scope)
                .commit();
    }

    private static void waitMillis(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
