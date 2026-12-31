package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class Stage5BBearingAndSolarTest {

    private static final double TOKYO_ODAIBA_LAT = 35.6297;
    private static final double TOKYO_ODAIBA_LNG = 139.7939;
    private static final String TOKYO_SPOT_TITLE = "台场彩虹大桥";

    @Test
    public void ghostOverlayCameraDisplaysSolarBadgeControlsAndBearingDialCleanly() {
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(context, GhostOverlayCameraActivity.class);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_TARGET_LATITUDE, TOKYO_ODAIBA_LAT);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_TARGET_LONGITUDE, TOKYO_ODAIBA_LNG);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, TOKYO_SPOT_TITLE);

        try (ActivityScenario<GhostOverlayCameraActivity> scenario = ActivityScenario.launch(intent)) {
            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                TextView tvSolarBadge = activity.findViewById(R.id.tvGhostSolarBadge);
                MaterialButton btnZoom = activity.findViewById(R.id.btnGhostZoom);
                MaterialButton btnTimer = activity.findViewById(R.id.btnGhostTimer);
                PilgrimBearingDialView bearingDial = activity.findViewById(R.id.viewGhostBearingDial);

                assertNotNull("Expected R.id.tvGhostSolarBadge", tvSolarBadge);
                assertNotNull("Expected R.id.btnGhostZoom", btnZoom);
                assertNotNull("Expected R.id.btnGhostTimer", btnTimer);
                assertNotNull("Expected R.id.viewGhostBearingDial", bearingDial);

                // 1. Offline solar / golden-hour badge is immediately visible for Tokyo target coords
                assertEquals(View.VISIBLE, tvSolarBadge.getVisibility());
                String solarText = tvSolarBadge.getText() == null ? "" : tvSolarBadge.getText().toString().trim();
                assertFalse("Expected non-empty solar badge text", solarText.isEmpty());
                assertTrue(
                        "Expected solar/golden-hour copy in tvGhostSolarBadge, got: " + solarText,
                        solarText.contains("黄金")
                                || solarText.contains("蓝调")
                                || solarText.contains("日间")
                                || solarText.contains("星夜")
                                || solarText.contains("日出")
                );

                // 2. Zoom button starts at 1.0x and remains responsive on tap
                assertEquals("1.0x", btnZoom.getText().toString());
                assertTrue("Zoom button should be enabled", btnZoom.isEnabled());
                btnZoom.performClick();
                String zoomAfterTap = btnZoom.getText() == null ? "" : btnZoom.getText().toString().trim();
                assertTrue(
                        "Expected valid zoom label after tap, got: " + zoomAfterTap,
                        zoomAfterTap.matches("\\d+\\.\\dx")
                );
                assertTrue("Zoom button should stay enabled after tap", btnZoom.isEnabled());

                // 3. Timer button cycles 定时关 -> 3s -> 5s -> 定时关
                assertEquals("定时关", btnTimer.getText().toString());
                btnTimer.performClick();
                assertEquals("3s", btnTimer.getText().toString());
                btnTimer.performClick();
                assertEquals("5s", btnTimer.getText().toString());
                btnTimer.performClick();
                assertEquals("定时关", btnTimer.getText().toString());

                // 4. Bearing dial handles unaligned and aligned states cleanly
                bearingDial.setVisibility(View.VISIBLE);
                bearingDial.setSunRelativeAngle(48f, true);
                bearingDial.setTargetState(24f, false);
                float angleAfterUnaligned = bearingDial.getDisplayedTurnDegrees();
                assertTrue(
                        "Displayed turn angle should stay finite in [-180, 180], got: " + angleAfterUnaligned,
                        Float.isFinite(angleAfterUnaligned)
                                && angleAfterUnaligned >= -180f
                                && angleAfterUnaligned <= 180f
                );

                bearingDial.setTargetState(4f, true);
                float angleAfterAligned = bearingDial.getDisplayedTurnDegrees();
                assertTrue(
                        "Displayed turn angle should stay finite in [-180, 180], got: " + angleAfterAligned,
                        Float.isFinite(angleAfterAligned)
                                && angleAfterAligned >= -180f
                                && angleAfterAligned <= 180f
                );
            });
        }
    }

    @Test
    public void bearingDialViewDrawsNonEmptyPixelsForUnalignedAndAlignedStatesWithSunDot() {
        Context context = ApplicationProvider.getApplicationContext();
        PilgrimBearingDialView dial = new PilgrimBearingDialView(context);
        dial.setThemeColors(
                Color.parseColor("#5B6CFF"),
                Color.parseColor("#10B981"),
                Color.parseColor("#CC0E1324"),
                Color.parseColor("#66DCE3FA")
        );

        int sizePx = 128;
        int exactSpec = View.MeasureSpec.makeMeasureSpec(sizePx, View.MeasureSpec.EXACTLY);
        dial.measure(exactSpec, exactSpec);
        dial.layout(0, 0, sizePx, sizePx);
        assertEquals(sizePx, dial.getMeasuredWidth());
        assertEquals(sizePx, dial.getMeasuredHeight());

        Bitmap unalignedBmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Bitmap alignedBmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        try {
            // Unaligned arrow + outer amber sun dot
            dial.setTargetState(24f, false);
            dial.setSunRelativeAngle(65f, true);
            assertEquals(24f, dial.getDisplayedTurnDegrees(), 0.001f);
            Canvas c1 = new Canvas(unalignedBmp);
            dial.draw(c1);
            int unalignedOpaque = countVisiblePixels(unalignedBmp);
            assertTrue("Expected non-empty pixels for unaligned dial, got " + unalignedOpaque,
                    unalignedOpaque > 500);

            // Aligned arrow (mint glow) + moved sun dot
            dial.setTargetState(4f, true);
            dial.setSunRelativeAngle(-35f, true);
            assertEquals(4f, dial.getDisplayedTurnDegrees(), 0.001f);
            Canvas c2 = new Canvas(alignedBmp);
            dial.draw(c2);
            int alignedOpaque = countVisiblePixels(alignedBmp);
            assertTrue("Expected non-empty pixels for aligned dial, got " + alignedOpaque,
                    alignedOpaque > 500);

            assertFalse(
                    "Aligned mint-glow render with rotated arrow & sun dot should differ from unaligned render",
                    unalignedBmp.sameAs(alignedBmp)
            );
        } finally {
            unalignedBmp.recycle();
            alignedBmp.recycle();
        }
    }

    @Test
    public void travelPlanBindsSolarStripSheetAndOnsiteRadarCompassWithTokyoFixture() throws Exception {
        TourTravelAttractionResult tokyoStop = createFixtureStop(
                9001,
                77,
                TOKYO_SPOT_TITLE,
                "东京都港区台场海滨公园",
                TOKYO_ODAIBA_LAT,
                TOKYO_ODAIBA_LNG
        );

        try (ActivityScenario<TravelPlanActivity> scenario = ActivityScenario.launch(TravelPlanActivity.class)) {
            SystemClock.sleep(400L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                try {
                    // Cancel any in-flight backend requests so offline UI state stays deterministic
                    Field apiClientField = TravelPlanActivity.class.getDeclaredField("tourInfoApiClient");
                    apiClientField.setAccessible(true);
                    Object apiClient = apiClientField.get(activity);
                    if (apiClient instanceof TourInfoApiClient) {
                        ((TourInfoApiClient) apiClient).cancelAll();
                    }

                    // Ensure detail containers are visible in offline/logged-out state
                    View detailCard = activity.findViewById(R.id.cardTravelPlanDetail);
                    View progressBlock = activity.findViewById(R.id.layoutDepartureProgressBlock);
                    if (detailCard != null) {
                        detailCard.setVisibility(View.VISIBLE);
                    }
                    if (progressBlock != null) {
                        progressBlock.setVisibility(View.VISIBLE);
                    }

                    List<TourTravelAttractionResult> stops = new ArrayList<>();
                    stops.add(tokyoStop);
                    AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);

                    setField(activity, "currentDisplayedStops", stops);
                    setField(activity, "selectedPlanId", 77);

                    // 1. Verify cardTravelSolarLightStrip binds cleanly for Tokyo stop
                    Method updateSolarMethod = TravelPlanActivity.class.getDeclaredMethod(
                            "updateSolarLightStrip",
                            List.class,
                            AppThemeStyler.Palette.class
                    );
                    updateSolarMethod.setAccessible(true);
                    updateSolarMethod.invoke(activity, stops, palette);

                    View solarStrip = activity.findViewById(R.id.cardTravelSolarLightStrip);
                    TextView tvSolarSummary = activity.findViewById(R.id.tvTravelSolarSummary);
                    TextView tvSolarAction = activity.findViewById(R.id.tvTravelSolarAction);
                    assertNotNull("Expected R.id.cardTravelSolarLightStrip", solarStrip);
                    assertNotNull("Expected R.id.tvTravelSolarSummary", tvSolarSummary);
                    assertNotNull("Expected R.id.tvTravelSolarAction", tvSolarAction);
                    assertEquals(View.VISIBLE, solarStrip.getVisibility());
                    String stripText = tvSolarSummary.getText() == null ? "" : tvSolarSummary.getText().toString();
                    assertTrue(
                            "Expected solar strip summary to contain stop title, got: " + stripText,
                            stripText.contains(TOKYO_SPOT_TITLE)
                    );
                    assertEquals("追光表 ›", tvSolarAction.getText().toString());

                    // 2. Verify layoutOnsiteRadarCompassRow (dial + direction + sun hint) binds cleanly
                    // User stands ~89m due South of Odaiba stop (bearing ~0° North)
                    TravelOnsiteRadarHelper.RadarSnapshot snapshot = TravelOnsiteRadarHelper.evaluate(
                            35.6289,
                            TOKYO_ODAIBA_LNG,
                            stops,
                            Collections.emptySet(),
                            System.currentTimeMillis()
                    );
                    assertNotNull("Expected non-null radar snapshot", snapshot);
                    assertNotNull("Expected nearestUncheckedStop", snapshot.nearestUncheckedStop);

                    setField(activity, "onsiteRadarActive", true);
                    setField(activity, "radarCompassHasFix", true);
                    setField(activity, "lastRadarCompassAzimuth", 336.0f); // +24° right turn
                    setField(activity, "currentRadarSnapshot", snapshot);

                    Method renderRadarMethod = TravelPlanActivity.class.getDeclaredMethod(
                            "renderOnsiteRadarCard",
                            AppThemeStyler.Palette.class
                    );
                    renderRadarMethod.setAccessible(true);
                    renderRadarMethod.invoke(activity, palette);

                    LinearLayout compassRow = activity.findViewById(R.id.layoutOnsiteRadarCompassRow);
                    PilgrimBearingDialView compassDial = activity.findViewById(R.id.viewOnsiteRadarCompassDial);
                    TextView tvDirection = activity.findViewById(R.id.tvOnsiteRadarDirection);
                    TextView tvSunHint = activity.findViewById(R.id.tvOnsiteRadarSunHint);

                    assertNotNull("Expected R.id.layoutOnsiteRadarCompassRow", compassRow);
                    assertNotNull("Expected R.id.viewOnsiteRadarCompassDial", compassDial);
                    assertNotNull("Expected R.id.tvOnsiteRadarDirection", tvDirection);
                    assertNotNull("Expected R.id.tvOnsiteRadarSunHint", tvSunHint);
                    assertEquals(View.VISIBLE, compassRow.getVisibility());

                    String rightTurnText = tvDirection.getText() == null ? "" : tvDirection.getText().toString();
                    assertTrue(
                            "Expected right-turn guidance for +24 deg turn, got: " + rightTurnText,
                            rightTurnText.contains("右转") && rightTurnText.contains("m")
                    );
                    String sunHintText = tvSunHint.getText() == null ? "" : tvSunHint.getText().toString();
                    assertFalse("Expected non-empty radar sun hint", sunHintText.isEmpty());

                    // Verify aligned state update on the compass row
                    setField(activity, "lastRadarCompassAzimuth", 358.0f); // +2° aligned
                    Method updateCompassMethod = TravelPlanActivity.class.getDeclaredMethod(
                            "updateOnsiteRadarCompassUi",
                            AppThemeStyler.Palette.class,
                            boolean.class
                    );
                    updateCompassMethod.setAccessible(true);
                    updateCompassMethod.invoke(activity, palette, false);

                    String alignedText = tvDirection.getText() == null ? "" : tvDirection.getText().toString();
                    assertTrue(
                            "Expected aligned guidance text, got: " + alignedText,
                            alignedText.contains("正对机位")
                    );

                    // 3. Open offline solar schedule BottomSheet directly
                    PilgrimSolarHelper.SolarSchedule schedule = PilgrimSolarHelper.compute(
                            TOKYO_ODAIBA_LAT,
                            TOKYO_ODAIBA_LNG,
                            System.currentTimeMillis()
                    );
                    activity.showSolarLightScheduleSheet(tokyoStop, schedule);
                } catch (Exception e) {
                    throw new AssertionError("Failed TravelPlan Stage 5B solar/compass verification", e);
                }
            });

            SystemClock.sleep(300L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 追光时刻表 · 黄金时刻"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(TOKYO_SPOT_TITLE))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(containsString("JST")))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("◎ 打开追光叠影相机"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("TravelPlanActivity should remain alive after closing solar sheet",
                        activity.isFinishing());
                assertFalse("TravelPlanActivity should not be destroyed after closing solar sheet",
                        activity.isDestroyed());
            });
        }
    }

    private static TourTravelAttractionResult createFixtureStop(
            int id,
            int planId,
            String name,
            String address,
            double latitude,
            double longitude
    ) throws ReflectiveOperationException {
        TourTravelAttractionResult stop = new TourTravelAttractionResult();
        setField(stop, "id", id);
        setField(stop, "planId", planId);
        setField(stop, "attractionName", name);
        setField(stop, "address", address);
        setField(stop, "latitude", Double.valueOf(latitude));
        setField(stop, "longitude", Double.valueOf(longitude));
        setField(stop, "sortOrder", 1);
        return stop;
    }

    private static void setField(Object target, String fieldName, Object value)
            throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static int countVisiblePixels(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        int visible = 0;
        for (int pixel : pixels) {
            if (((pixel >>> 24) & 0xFF) > 0) {
                visible++;
            }
        }
        return visible;
    }
}
