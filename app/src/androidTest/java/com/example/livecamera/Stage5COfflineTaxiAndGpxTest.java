package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.Context;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class Stage5COfflineTaxiAndGpxTest {

    private static final int TEST_OFFLINE_PLAN_ID = 998877;
    private static final Gson GSON = new Gson();

    @Test
    public void fullscreenTaxiCardDisplaysJapanesePhraseAndDismissesCleanly() {
        try (ActivityScenario<TravelPlanActivity> scenario = ActivityScenario.launch(TravelPlanActivity.class)) {
            SystemClock.sleep(400L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            AtomicReference<Dialog> dialogRef = new AtomicReference<>();
            scenario.onActivity(activity -> {
                cancelPendingTravelRequests(activity);
                PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                        "東京ビッグサイト",
                        "江東区有明 3-11-1",
                        "虹咲学园",
                        35.6297,
                        139.7939
                );
                assertTrue("Expected Japanese locale for Tokyo Big Sight", payload.isJapaneseLocale);
                Dialog dialog = PilgrimTaxiCardHelper.show(activity, payload);
                assertNotNull("Expected fullscreen Taxi Card dialog", dialog);
                dialogRef.set(dialog);
            });

            SystemClock.sleep(300L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("東京ビッグサイト"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("すみません、ここへ行きたいです"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(containsString("语音播报")))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("复制地址"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            onView(withText("关闭"))
                    .inRoot(isDialog())
                    .perform(directClick());

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                Dialog shown = dialogRef.get();
                assertNotNull(shown);
                assertFalse("Taxi Card dialog should be dismissed after clicking 关闭", shown.isShowing());
                assertFalse("TravelPlanActivity should remain alive", activity.isFinishing());
                assertFalse("TravelPlanActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    @Test
    public void offlinePackAndGpxKmlRoundTripPersistOnDevice() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        // Clean any stale leftover before writing
        TravelOfflinePackHelper.deletePack(context, TEST_OFFLINE_PLAN_ID);

        try {
            TourTravelPlanOverviewResult overview = buildSyntheticTokyoOverview(TEST_OFFLINE_PLAN_ID);
            AtomicInteger lastProgress = new AtomicInteger(0);
            TravelOfflinePackHelper.OfflinePackSummary written =
                    TravelOfflinePackHelper.buildAndCacheOfflinePack(
                            context,
                            overview,
                            (percent, stepLabel) -> lastProgress.set(percent)
                    );

            assertNotNull("Expected non-null OfflinePackSummary", written);
            assertEquals(TEST_OFFLINE_PLAN_ID, written.planId);
            assertEquals(2, written.stopCount);
            assertEquals(100, lastProgress.get());
            assertTrue("Expected positive estimatedBytes", written.estimatedBytes > 0L);

            TravelOfflinePackHelper.OfflinePackSummary summary =
                    TravelOfflinePackHelper.readPackSummary(context, TEST_OFFLINE_PLAN_ID);
            assertNotNull("Expected persisted OfflinePackSummary", summary);
            assertEquals(TEST_OFFLINE_PLAN_ID, summary.planId);
            assertEquals("东京台场离线急救包测试", summary.planName);
            assertEquals(2, summary.stopCount);
            assertTrue(
                    "Expected status label to report 2 stops, got: " + summary.formatStatusLabel(),
                    summary.formatStatusLabel().contains("2 站点")
            );

            TourTravelPlanOverviewResult restored =
                    TravelOfflinePackHelper.loadCachedOverview(context, TEST_OFFLINE_PLAN_ID);
            assertNotNull("Expected persisted TourTravelPlanOverviewResult", restored);
            assertNotNull(restored.getPlan());
            assertEquals(TEST_OFFLINE_PLAN_ID, restored.getPlan().getId());
            assertEquals("东京台场离线急救包测试", restored.getPlan().getPlanName());
            assertNotNull(restored.getAttractions());
            assertEquals(2, restored.getAttractions().size());
            assertEquals("東京ビッグサイト", restored.getAttractions().get(0).getAttractionName());
            assertEquals(35.6297, restored.getAttractions().get(0).getLatitude(), 1e-4);
            assertEquals(139.7939, restored.getAttractions().get(0).getLongitude(), 1e-4);
            assertEquals("台场彩虹大桥", restored.getAttractions().get(1).getAttractionName());
            assertEquals(35.6366, restored.getAttractions().get(1).getLatitude(), 1e-4);
            assertEquals(139.7631, restored.getAttractions().get(1).getLongitude(), 1e-4);

            // GPX 1.1 & KML 2.2 round-trip on Android runtime XML parser
            List<PilgrimGpxKmlHelper.TrackWaypoint> waypoints =
                    PilgrimGpxKmlHelper.fromTravelStops(restored.getAttractions());
            assertEquals(2, waypoints.size());

            String gpxXml = PilgrimGpxKmlHelper.exportToGpx(
                    "东京台场巡礼路线",
                    waypoints,
                    1776254400000L
            );
            assertTrue("Expected GPX 1.1 header", gpxXml.contains("<gpx version=\"1.1\""));
            PilgrimGpxKmlHelper.ParsedTrack parsedGpx = PilgrimGpxKmlHelper.parseFromStream(
                    new ByteArrayInputStream(gpxXml.getBytes(StandardCharsets.UTF_8)),
                    "odaiba_route.gpx"
            );
            assertEquals("GPX", parsedGpx.sourceFormat);
            assertEquals("东京台场巡礼路线", parsedGpx.trackName);
            assertEquals(2, parsedGpx.waypoints.size());
            assertEquals("東京ビッグサイト", parsedGpx.waypoints.get(0).name);
            assertEquals(35.6297, parsedGpx.waypoints.get(0).latitude, 1e-4);
            assertEquals(139.7939, parsedGpx.waypoints.get(0).longitude, 1e-4);
            assertEquals("台场彩虹大桥", parsedGpx.waypoints.get(1).name);

            String kmlXml = PilgrimGpxKmlHelper.exportToKml("东京台场巡礼路线", waypoints);
            assertTrue("Expected KML 2.2 header", kmlXml.contains("http://www.opengis.net/kml/2.2"));
            PilgrimGpxKmlHelper.ParsedTrack parsedKml = PilgrimGpxKmlHelper.parseFromStream(
                    new ByteArrayInputStream(kmlXml.getBytes(StandardCharsets.UTF_8)),
                    "odaiba_route.kml"
            );
            assertEquals("KML", parsedKml.sourceFormat);
            assertEquals("东京台场巡礼路线", parsedKml.trackName);
            assertEquals(2, parsedKml.waypoints.size());
            assertEquals("東京ビッグサイト", parsedKml.waypoints.get(0).name);
            assertEquals(35.6297, parsedKml.waypoints.get(0).latitude, 1e-4);
            assertEquals(139.7939, parsedKml.waypoints.get(0).longitude, 1e-4);
            assertEquals("台场彩虹大桥", parsedKml.waypoints.get(1).name);
            assertEquals(35.6366, parsedKml.waypoints.get(1).latitude, 1e-4);
            assertEquals(139.7631, parsedKml.waypoints.get(1).longitude, 1e-4);
        } finally {
            TravelOfflinePackHelper.deletePack(context, TEST_OFFLINE_PLAN_ID);
            assertNull(
                    "Test offline pack should be cleaned up in finally",
                    TravelOfflinePackHelper.readPackSummary(context, TEST_OFFLINE_PLAN_ID)
            );
        }
    }

    @Test
    public void travelPlanShowsOfflineAndGpxToolsAndImportedTrackPreview() throws Exception {
        List<PilgrimGpxKmlHelper.TrackWaypoint> tokyoStops = Arrays.asList(
                new PilgrimGpxKmlHelper.TrackWaypoint(
                        "東京ビッグサイト",
                        "江東区有明 3-11-1 · 虹咲学园圣地",
                        35.6297,
                        139.7939
                ),
                new PilgrimGpxKmlHelper.TrackWaypoint(
                        "台场彩虹大桥",
                        "港区台场海滨公园步道",
                        35.6366,
                        139.7631
                )
        );
        PilgrimGpxKmlHelper.ParsedTrack parsedTrack = new PilgrimGpxKmlHelper.ParsedTrack(
                "东京台场圣地轨迹",
                "GPX",
                tokyoStops
        );

        try (ActivityScenario<TravelPlanActivity> scenario = ActivityScenario.launch(TravelPlanActivity.class)) {
            SystemClock.sleep(400L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                cancelPendingTravelRequests(activity);

                MaterialButton btnOfflinePack = activity.findViewById(R.id.btnTravelOfflinePack);
                MaterialButton btnGpxKml = activity.findViewById(R.id.btnTravelGpxKml);
                assertNotNull("Expected R.id.btnTravelOfflinePack in TravelPlanActivity", btnOfflinePack);
                assertNotNull("Expected R.id.btnTravelGpxKml in TravelPlanActivity", btnGpxKml);

                String offlineLabel = btnOfflinePack.getText() == null ? "" : btnOfflinePack.getText().toString();
                String gpxLabel = btnGpxKml.getText() == null ? "" : btnGpxKml.getText().toString();
                assertTrue(
                        "Expected offline pack button label, got: " + offlineLabel,
                        offlineLabel.contains("离线")
                );
                assertTrue(
                        "Expected GPX / KML button label, got: " + gpxLabel,
                        gpxLabel.contains("GPX")
                );

                try {
                    Method previewMethod = TravelPlanActivity.class.getDeclaredMethod(
                            "showImportedTrackPreviewSheet",
                            PilgrimGpxKmlHelper.ParsedTrack.class
                    );
                    previewMethod.setAccessible(true);
                    previewMethod.invoke(activity, parsedTrack);
                } catch (Exception e) {
                    throw new AssertionError("Failed to invoke showImportedTrackPreviewSheet", e);
                }
            });

            SystemClock.sleep(350L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 导入轨迹预览 · GPX"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("东京台场圣地轨迹"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("東京ビッグサイト"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("台场彩虹大桥"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("TravelPlanActivity should remain alive after closing preview", activity.isFinishing());
                assertFalse("TravelPlanActivity should not be destroyed after closing preview", activity.isDestroyed());
            });
        }
    }

    @Test
    public void diaryDetailShowsTaxiCardButtonAndOpensFullscreenCard() {
        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(600L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                PilgrimRecord fixture = new PilgrimRecord();
                fixture.id = -509L;
                fixture.animeName = "虹咲学园学园偶像同好会";
                fixture.locationName = "東京ビッグサイト";
                fixture.description = "江东区有明圣地打卡纪念，坐标 35.6297, 139.7939。";
                fixture.timestamp = 1789800000000L;
                try {
                    Method renderMethod = PilgrimDiaryActivity.class.getDeclaredMethod("renderRecords", List.class);
                    renderMethod.setAccessible(true);
                    renderMethod.invoke(activity, Collections.singletonList(fixture));

                    LinearLayout rows = activity.findViewById(R.id.layoutDiaryRecords);
                    assertNotNull("Expected layoutDiaryRecords", rows);
                    assertEquals(1, rows.getChildCount());
                    View detailButton = rows.getChildAt(0).findViewById(R.id.btnRecordDetail);
                    assertNotNull("Expected btnRecordDetail on rendered record row", detailButton);
                    detailButton.performClick();
                } catch (Exception e) {
                    throw new AssertionError("Failed to render fixture record and open detail sheet", e);
                }
            });

            SystemClock.sleep(650L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.btnDetailTaxiCard))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("问路卡")))
                    .perform(directClick());

            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 问路大字卡 · 离线可用"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("東京ビッグサイト"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("すみません、ここへ行きたいです"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("复制地址"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            onView(withText("关闭"))
                    .inRoot(isDialog())
                    .perform(directClick());
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("PilgrimDiaryActivity should remain alive", activity.isFinishing());
                assertFalse("PilgrimDiaryActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    private static ViewAction directClick() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return "perform direct View.performClick() without being intercepted by system/PiP overlays";
            }

            @Override
            public void perform(UiController uiController, View view) {
                view.performClick();
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    private static void cancelPendingTravelRequests(TravelPlanActivity activity) {
        try {
            Field apiClientField = TravelPlanActivity.class.getDeclaredField("tourInfoApiClient");
            apiClientField.setAccessible(true);
            Object apiClient = apiClientField.get(activity);
            if (apiClient instanceof TourInfoApiClient) {
                ((TourInfoApiClient) apiClient).cancelAll();
            }
        } catch (Exception ignored) {
            // Best-effort cancellation of background calls during offline UI test
        }
    }

    private static TourTravelPlanOverviewResult buildSyntheticTokyoOverview(int planId) {
        JsonObject plan = new JsonObject();
        plan.addProperty("id", planId);
        plan.addProperty("plan_name", "东京台场离线急救包测试");
        plan.addProperty("destination_name", "东京台场");
        plan.addProperty("destination_city", "东京");
        plan.addProperty("destination_country", "日本");
        plan.addProperty("start_date", "2026-05-01");
        plan.addProperty("end_date", "2026-05-02");
        plan.addProperty("travel_days", 2);

        JsonArray attractions = new JsonArray();

        JsonObject stop1 = new JsonObject();
        stop1.addProperty("id", planId * 10 + 1);
        stop1.addProperty("plan_id", planId);
        stop1.addProperty("attraction_name", "東京ビッグサイト");
        stop1.addProperty("address", "江東区有明 3-11-1");
        stop1.addProperty("latitude", 35.6297);
        stop1.addProperty("longitude", 139.7939);
        stop1.addProperty("description", "虹咲学园圣地打卡点");
        stop1.addProperty("sort_order", 1);
        attractions.add(stop1);

        JsonObject stop2 = new JsonObject();
        stop2.addProperty("id", planId * 10 + 2);
        stop2.addProperty("plan_id", planId);
        stop2.addProperty("attraction_name", "台场彩虹大桥");
        stop2.addProperty("address", "东京都港区台场海滨公园");
        stop2.addProperty("latitude", 35.6366);
        stop2.addProperty("longitude", 139.7631);
        stop2.addProperty("description", "海滨公园展望台机位");
        stop2.addProperty("sort_order", 2);
        attractions.add(stop2);

        JsonObject root = new JsonObject();
        root.add("plan", plan);
        root.add("attractions", attractions);
        return GSON.fromJson(root, TourTravelPlanOverviewResult.class);
    }
}
