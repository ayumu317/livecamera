package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class Stage2FootprintVisualizationTest {

    @Test
    public void diaryMonthChipsAndTopologyCardPreserveRecordListContract() throws Exception {
        try (ActivityScenario<PilgrimDiaryActivity> scenario =
                     ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(700L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                Calendar decCal = Calendar.getInstance();
                decCal.set(2026, Calendar.DECEMBER, 15, 14, 30, 0);
                decCal.set(Calendar.MILLISECOND, 0);

                Calendar novCal = Calendar.getInstance();
                novCal.set(2026, Calendar.NOVEMBER, 18, 11, 15, 0);
                novCal.set(Calendar.MILLISECOND, 0);

                PilgrimRecord decRecord = new PilgrimRecord();
                decRecord.id = -201L;
                decRecord.animeName = "孤独摇滚！";
                decRecord.locationName = "下北泽 SHELTER";
                decRecord.description = "十二月冬日下北泽街角打卡。";
                decRecord.timestamp = decCal.getTimeInMillis();

                PilgrimRecord novRecord = new PilgrimRecord();
                novRecord.id = -202L;
                novRecord.animeName = "灌篮高手";
                novRecord.locationName = "镰仓高校前踏切";
                novRecord.description = "十一月湘南海岸晴空巡礼。";
                novRecord.timestamp = novCal.getTimeInMillis();

                try {
                    Method render = PilgrimDiaryActivity.class.getDeclaredMethod(
                            "renderRecords",
                            List.class
                    );
                    render.setAccessible(true);
                    render.invoke(activity, Arrays.asList(decRecord, novRecord));
                } catch (Exception e) {
                    throw new AssertionError("Failed to invoke renderRecords", e);
                }

                LinearLayout layoutDiaryRecords = activity.findViewById(R.id.layoutDiaryRecords);
                View hsvDiaryMonthChips = activity.findViewById(R.id.hsvDiaryMonthChips);
                LinearLayout layoutDiaryMonthChips = activity.findViewById(R.id.layoutDiaryMonthChips);
                View cardDiaryTopology = activity.findViewById(R.id.cardDiaryTopology);
                View layoutDiaryTopologyHeader = activity.findViewById(R.id.layoutDiaryTopologyHeader);
                View layoutDiaryTopologyBody = activity.findViewById(R.id.layoutDiaryTopologyBody);
                TextView tvDiaryCount = activity.findViewById(R.id.tvDiaryCount);

                assertNotNull(layoutDiaryRecords);
                assertNotNull(hsvDiaryMonthChips);
                assertNotNull(layoutDiaryMonthChips);
                assertNotNull(cardDiaryTopology);
                assertNotNull(layoutDiaryTopologyHeader);
                assertNotNull(layoutDiaryTopologyBody);
                assertNotNull(tvDiaryCount);

                assertEquals(2, layoutDiaryRecords.getChildCount());
                assertEquals("共 2 篇日记", tvDiaryCount.getText().toString());
                assertEquals(View.VISIBLE, hsvDiaryMonthChips.getVisibility());
                assertEquals(3, layoutDiaryMonthChips.getChildCount());

                assertEquals(View.VISIBLE, cardDiaryTopology.getVisibility());
                assertEquals(View.GONE, layoutDiaryTopologyBody.getVisibility());

                layoutDiaryTopologyHeader.performClick();
                assertEquals(View.VISIBLE, layoutDiaryTopologyBody.getVisibility());

                View decMonthChip = layoutDiaryMonthChips.getChildAt(1);
                assertNotNull(decMonthChip);
                decMonthChip.performClick();

                assertEquals(1, layoutDiaryRecords.getChildCount());
                assertEquals("找到 1 / 2 篇", tvDiaryCount.getText().toString());

                activity.findViewById(R.id.btnDiaryClearSearch).performClick();
                assertEquals(2, layoutDiaryRecords.getChildCount());
                assertEquals("共 2 篇日记", tvDiaryCount.getText().toString());
            });
        }
    }

    @Test
    public void longImageGeneratorsProduceValid1080pxBitmaps() {
        Context context = ApplicationProvider.getApplicationContext();
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(context);

        PilgrimRecord r1 = new PilgrimRecord();
        r1.id = -301L;
        r1.animeName = "你的名字。";
        r1.locationName = "须贺神社阶梯";
        r1.description = "夕阳下的红色扶手阶梯，还原经典重逢构图。";
        r1.timestamp = 1796500000000L;

        PilgrimRecord r2 = new PilgrimRecord();
        r2.id = -302L;
        r2.animeName = "铃芽之旅";
        r2.locationName = "御茶之水圣桥";
        r2.description = "俯瞰神田川与三条电车线交汇的都市风景。";
        r2.timestamp = 1796600000000L;

        List<PilgrimRecord> diaryRecords = Arrays.asList(r1, r2);
        List<RouteTopologyHelper.TopologyStop> diaryStops = Arrays.asList(
                new RouteTopologyHelper.TopologyStop(
                        "rec:301", "须贺神社阶梯", "你的名字。", 35.6852, 139.7225, true, true, r1.timestamp
                ),
                new RouteTopologyHelper.TopologyStop(
                        "rec:302", "御茶之水圣桥", "铃芽之旅", 35.6998, 139.7654, true, true, r2.timestamp
                )
        );
        RouteTopologyHelper.TopologyModel diaryTopology = RouteTopologyHelper.buildModel(diaryStops);

        Bitmap diaryBitmap = PilgrimLongImageGenerator.renderDiaryLongBitmap(
                context,
                "2026.12 · 共 2 站",
                diaryRecords,
                diaryTopology,
                palette
        );
        assertNotNull("Diary long image bitmap must not be null", diaryBitmap);
        try {
            assertEquals(1080, diaryBitmap.getWidth());
            assertTrue("Expected diary bitmap height > 400, got " + diaryBitmap.getHeight(),
                    diaryBitmap.getHeight() > 400);
        } finally {
            diaryBitmap.recycle();
        }

        List<RouteTopologyHelper.TopologyStop> travelStops = Arrays.asList(
                new RouteTopologyHelper.TopologyStop(
                        "id:1", "藤泽站江之电月台", "神奈川县藤泽市南藤泽", 35.3388, 139.4875, true, true, 0L
                ),
                new RouteTopologyHelper.TopologyStop(
                        "id:2", "镰仓高校前平交道", "神奈川县镰仓市腰越1-1", 35.3067, 139.5005, true, true, 0L
                ),
                new RouteTopologyHelper.TopologyStop(
                        "id:3", "七里滨海岸步道", "神奈川县镰仓市七里滨东", 35.3055, 139.5102, true, false, 0L
                )
        );
        RouteTopologyHelper.TopologyModel travelTopology = RouteTopologyHelper.buildModel(travelStops);

        Bitmap travelBitmap = PilgrimLongImageGenerator.renderTravelItineraryBitmap(
                context,
                "湘南海岸江之电一日巡礼",
                "日本镰仓 · 2026-12-25",
                travelStops,
                travelTopology,
                palette
        );
        assertNotNull("Travel itinerary bitmap must not be null", travelBitmap);
        try {
            assertEquals(1080, travelBitmap.getWidth());
            assertTrue("Expected travel bitmap height > 400, got " + travelBitmap.getHeight(),
                    travelBitmap.getHeight() > 400);
        } finally {
            travelBitmap.recycle();
        }
    }

    @Test
    public void longImageSheetOpensAndRendersWithoutCrashing() throws Exception {
        try (ActivityScenario<PilgrimDiaryActivity> diaryScenario =
                     ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(700L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            diaryScenario.onActivity(activity -> {
                PilgrimRecord rec1 = new PilgrimRecord();
                rec1.id = -401L;
                rec1.animeName = "你的名字。";
                rec1.locationName = "须贺神社阶梯";
                rec1.description = "夕阳下的红色扶手阶梯，经典重逢机位留档。";
                rec1.timestamp = 1796500000000L;

                PilgrimRecord rec2 = new PilgrimRecord();
                rec2.id = -402L;
                rec2.animeName = "孤独摇滚！";
                rec2.locationName = "下北泽 SHELTER";
                rec2.description = "冬日下北泽街角巡礼打卡。";
                rec2.timestamp = 1796600000000L;

                List<PilgrimRecord> sampleRecords = Arrays.asList(rec1, rec2);
                try {
                    Method render = PilgrimDiaryActivity.class.getDeclaredMethod(
                            "renderRecords",
                            List.class
                    );
                    render.setAccessible(true);
                    render.invoke(activity, sampleRecords);
                } catch (Exception e) {
                    throw new AssertionError("Failed to invoke renderRecords", e);
                }

                List<RouteTopologyHelper.TopologyStop> diaryStops = Arrays.asList(
                        new RouteTopologyHelper.TopologyStop(
                                "rec:401", "须贺神社阶梯", "你的名字。", 35.6852, 139.7225, true, true, rec1.timestamp
                        ),
                        new RouteTopologyHelper.TopologyStop(
                                "rec:402", "下北泽 SHELTER", "孤独摇滚！", 35.6619, 139.6681, true, true, rec2.timestamp
                        )
                );
                RouteTopologyHelper.TopologyModel diaryTopology = RouteTopologyHelper.buildModel(diaryStops);

                PilgrimLongImageSheet.showForDiary(
                        activity,
                        "2026.12 · 共 2 站",
                        sampleRecords,
                        diaryTopology
                );
            });

            SystemClock.sleep(900L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.tvLongImageSheetTitle))
                    .inRoot(isDialog())
                    .check(matches(withText("巡礼战绩手帐长图")));
            onView(withId(R.id.svLongImagePreview))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withId(R.id.btnLongImageSaveAlbum))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withId(R.id.btnLongImageShare))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            diaryScenario.onActivity(activity -> {
                assertFalse("PilgrimDiaryActivity must stay alive after opening diary long-image sheet",
                        activity.isFinishing());
                assertFalse("PilgrimDiaryActivity must not be destroyed after opening diary long-image sheet",
                        activity.isDestroyed());
            });
        }

        try (ActivityScenario<TravelPlanActivity> travelScenario =
                     ActivityScenario.launch(TravelPlanActivity.class)) {
            SystemClock.sleep(700L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            List<RouteTopologyHelper.TopologyStop> travelStops = Arrays.asList(
                    new RouteTopologyHelper.TopologyStop(
                            "id:11", "藤泽站江之电月台", "神奈川县藤泽市南藤泽", 35.3388, 139.4875, true, true, 0L
                    ),
                    new RouteTopologyHelper.TopologyStop(
                            "id:12", "镰仓高校前平交道", "神奈川县镰仓市腰越1-1", 35.3067, 139.5005, true, true, 0L
                    ),
                    new RouteTopologyHelper.TopologyStop(
                            "id:13", "七里滨海岸步道", "神奈川县镰仓市七里滨东", 35.3055, 139.5102, true, false, 0L
                    )
            );
            RouteTopologyHelper.TopologyModel travelTopology = RouteTopologyHelper.buildModel(travelStops);

            travelScenario.onActivity(activity -> PilgrimLongImageSheet.showForTravelPlan(
                    activity,
                    "湘南海岸江之电一日巡礼",
                    "日本镰仓 · 2026-12-25",
                    travelStops,
                    travelTopology
            ));

            SystemClock.sleep(900L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.tvLongImageSheetTitle))
                    .inRoot(isDialog())
                    .check(matches(withText("巡礼出行路书长图")));
            onView(withId(R.id.svLongImagePreview))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withId(R.id.btnLongImageSaveAlbum))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withId(R.id.btnLongImageShare))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            travelScenario.onActivity(activity -> {
                assertFalse("TravelPlanActivity must stay alive after opening roadbook long-image sheet",
                        activity.isFinishing());
                assertFalse("TravelPlanActivity must not be destroyed after opening roadbook long-image sheet",
                        activity.isDestroyed());
            });
        }
    }
}
