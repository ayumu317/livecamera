package com.example.livecamera;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class TravelCalendarExportHelperTest {

    @Test
    public void buildEventTitlePrefixesPlanNameWithFallback() {
        assertEquals(
                "巡礼行程 · 镰仓江之电三日行",
                TravelCalendarExportHelper.buildEventTitle("  镰仓江之电三日行 ")
        );
        assertEquals("巡礼行程", TravelCalendarExportHelper.buildEventTitle("  "));
        assertEquals("巡礼行程", TravelCalendarExportHelper.buildEventTitle(null));
    }

    @Test
    public void buildEventLocationPrefersFirstNamedStopThenFallsBackToDestination() {
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry("id:1", "镰仓高校前站", "神奈川县镰仓市", 35.3067, 139.5005, true),
                new DepartureNotificationHelper.StopEntry("id:2", "江之岛", "神奈川县藤泽市", 35.2999, 139.4783, true)
        );
        assertEquals(
                "镰仓高校前站 · 神奈川县镰仓市",
                TravelCalendarExportHelper.buildEventLocation("日本镰仓", stops)
        );

        List<DepartureNotificationHelper.StopEntry> nameOnlyStops = Collections.singletonList(
                new DepartureNotificationHelper.StopEntry("id:3", "下北泽 SHELTER", "", 0.0, 0.0, false)
        );
        assertEquals(
                "下北泽 SHELTER",
                TravelCalendarExportHelper.buildEventLocation("东京世田谷区", nameOnlyStops)
        );

        assertEquals(
                "京都宇治",
                TravelCalendarExportHelper.buildEventLocation("  京都宇治 ", Collections.emptyList())
        );
        assertEquals("", TravelCalendarExportHelper.buildEventLocation(null, null));
    }

    @Test
    public void buildEventDescriptionBuildsOrderedChecklistAndSummary() {
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry("id:1", "须贺神社阶梯", "东京都新宿区", 35.6852, 139.7224, true),
                new DepartureNotificationHelper.StopEntry("id:2", "信浓町人行天桥", "", 0.0, 0.0, false),
                new DepartureNotificationHelper.StopEntry("id:3", "新宿警察署后路口", "新宿警察署后路口", 0.0, 0.0, false)
        );

        String description = TravelCalendarExportHelper.buildEventDescription(
                "日本东京",
                "沿着《你的名字。》经典取景地步行打卡",
                stops
        );
        assertTrue(description.contains("目的地：日本东京"));
        assertTrue(description.contains("行程简介：沿着《你的名字。》经典取景地步行打卡"));
        assertTrue(description.contains("巡礼站点清单："));
        assertTrue(description.contains("1. 须贺神社阶梯（东京都新宿区）"));
        assertTrue(description.contains("2. 信浓町人行天桥"));
        assertTrue(description.contains("3. 新宿警察署后路口"));
        assertEquals(
                description.indexOf("新宿警察署后路口"),
                description.lastIndexOf("新宿警察署后路口")
        );

        assertEquals(
                "由「巡礼匹配助手」导出的巡礼行程",
                TravelCalendarExportHelper.buildEventDescription("", null, Collections.emptyList())
        );
    }

    @Test
    public void parseIsoDatePartsValidatesStrictCalendarDates() {
        assertArrayEquals(new int[] {2026, 5, 1}, TravelCalendarExportHelper.parseIsoDateParts("2026-05-01"));
        assertArrayEquals(new int[] {2026, 5, 1}, TravelCalendarExportHelper.parseIsoDateParts("2026-05-01T10:30:00Z"));
        assertArrayEquals(new int[] {2024, 2, 29}, TravelCalendarExportHelper.parseIsoDateParts("2024-02-29"));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts("2026-02-29"));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts("2026-02-30"));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts("2026/05/01"));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts("invalid"));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts(""));
        assertNull(TravelCalendarExportHelper.parseIsoDateParts(null));
    }

    @Test
    public void resolveEventTimeRangeParsesRangeAndFallsBackToNextDayNineToEighteen() {
        TimeZone tz = TimeZone.getTimeZone("Asia/Shanghai");

        long[] multiDay = TravelCalendarExportHelper.resolveEventTimeRangeMillis(
                "2026-05-01",
                "2026-05-03",
                0L,
                tz
        );
        assertCalendarDateTime(multiDay[0], tz, 2026, 5, 1, 9, 0);
        assertCalendarDateTime(multiDay[1], tz, 2026, 5, 3, 18, 0);

        long[] singleStart = TravelCalendarExportHelper.resolveEventTimeRangeMillis(
                "2026-05-01",
                null,
                0L,
                tz
        );
        assertCalendarDateTime(singleStart[0], tz, 2026, 5, 1, 9, 0);
        assertCalendarDateTime(singleStart[1], tz, 2026, 5, 1, 18, 0);

        // End date earlier than start date clamps to same-day 18:00
        long[] reversed = TravelCalendarExportHelper.resolveEventTimeRangeMillis(
                "2026-05-05",
                "2026-05-02",
                0L,
                tz
        );
        assertCalendarDateTime(reversed[0], tz, 2026, 5, 5, 9, 0);
        assertCalendarDateTime(reversed[1], tz, 2026, 5, 5, 18, 0);

        // Fallback on invalid / missing dates: next day 09:00-18:00 across year rollover
        Calendar dec31 = Calendar.getInstance(tz, Locale.US);
        dec31.clear();
        dec31.set(2026, Calendar.DECEMBER, 31, 14, 30, 0);
        long[] fallback = TravelCalendarExportHelper.resolveEventTimeRangeMillis(
                "not-a-date",
                "",
                dec31.getTimeInMillis(),
                tz
        );
        assertCalendarDateTime(fallback[0], tz, 2027, 1, 1, 9, 0);
        assertCalendarDateTime(fallback[1], tz, 2027, 1, 1, 18, 0);
    }

    @Test
    public void buildInsertEventIntentConstructsSafelyOnJvm() {
        Intent intent = TravelCalendarExportHelper.buildInsertEventIntent(
                "台场一日巡礼",
                "东京台场",
                "2026-06-01",
                "2026-06-01",
                "虹咲学园周边机位巡礼",
                Collections.singletonList(
                        new DepartureNotificationHelper.StopEntry("id:1", "DiverCity 东京", "江东区青海", 35.625, 139.775, true)
                )
        );
        assertNotNull(intent);
    }

    private static void assertCalendarDateTime(
            long millis,
            TimeZone tz,
            int expectedYear,
            int expectedMonthOneBased,
            int expectedDay,
            int expectedHour,
            int expectedMinute
    ) {
        Calendar cal = Calendar.getInstance(tz, Locale.US);
        cal.setTimeInMillis(millis);
        assertEquals(expectedYear, cal.get(Calendar.YEAR));
        assertEquals(expectedMonthOneBased, cal.get(Calendar.MONTH) + 1);
        assertEquals(expectedDay, cal.get(Calendar.DAY_OF_MONTH));
        assertEquals(expectedHour, cal.get(Calendar.HOUR_OF_DAY));
        assertEquals(expectedMinute, cal.get(Calendar.MINUTE));
    }
}
