package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.livecamera.PilgrimTimelineHelper.MonthBucket;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class PilgrimTimelineHelperTest {

    private static final TimeZone SHANGHAI_TZ = TimeZone.getTimeZone("Asia/Shanghai");
    private static final TimeZone UTC_TZ = TimeZone.getTimeZone("UTC");

    @Test
    public void buildMonthBuckets_groupsCountsSortsDescendingAndFormatsChipLabels() {
        List<PilgrimRecord> records = Arrays.asList(
                recordAt(utcMillis(2025, 7, 15, 8, 0)),
                recordAt(utcMillis(2026, 12, 24, 9, 30)),
                recordAt(utcMillis(2026, 11, 10, 4, 15)),
                recordAt(utcMillis(2026, 12, 1, 2, 0)),
                recordAt(utcMillis(2025, 7, 20, 12, 0)),
                recordAt(utcMillis(2026, 12, 25, 6, 45))
        );

        List<MonthBucket> buckets = PilgrimTimelineHelper.buildMonthBuckets(records, SHANGHAI_TZ);

        assertEquals(3, buckets.size());

        assertEquals("2026-12", buckets.get(0).monthKey);
        assertEquals("2026.12 (3)", buckets.get(0).chipLabel);
        assertEquals(3, buckets.get(0).count);

        assertEquals("2026-11", buckets.get(1).monthKey);
        assertEquals("2026.11 (1)", buckets.get(1).chipLabel);
        assertEquals(1, buckets.get(1).count);

        assertEquals("2025-07", buckets.get(2).monthKey);
        assertEquals("2025.07 (2)", buckets.get(2).chipLabel);
        assertEquals(2, buckets.get(2).count);
    }

    @Test
    public void matchesMonth_supportsAllNullEmptyAndSpecificMonthFiltering() {
        PilgrimRecord decRecord = recordAt(utcMillis(2026, 12, 18, 5, 0));
        PilgrimRecord novRecord = recordAt(utcMillis(2026, 11, 5, 5, 0));
        PilgrimRecord undatedRecord = recordAt(0L);

        assertTrue(PilgrimTimelineHelper.matchesMonth(decRecord, PilgrimTimelineHelper.ALL_MONTHS_KEY, SHANGHAI_TZ));
        assertTrue(PilgrimTimelineHelper.matchesMonth(decRecord, null, SHANGHAI_TZ));
        assertTrue(PilgrimTimelineHelper.matchesMonth(decRecord, "", SHANGHAI_TZ));
        assertTrue(PilgrimTimelineHelper.matchesMonth(undatedRecord, PilgrimTimelineHelper.ALL_MONTHS_KEY, SHANGHAI_TZ));

        assertTrue(PilgrimTimelineHelper.matchesMonth(decRecord, "2026-12", SHANGHAI_TZ));
        assertFalse(PilgrimTimelineHelper.matchesMonth(novRecord, "2026-12", SHANGHAI_TZ));
        assertFalse(PilgrimTimelineHelper.matchesMonth(undatedRecord, "2026-12", SHANGHAI_TZ));
        assertFalse(PilgrimTimelineHelper.matchesMonth(null, "2026-12", SHANGHAI_TZ));
        assertFalse(PilgrimTimelineHelper.matchesMonth(null, PilgrimTimelineHelper.ALL_MONTHS_KEY, SHANGHAI_TZ));
    }

    @Test
    public void invalidTimestampsAndTimeZoneBoundaries_areHandledSafely() {
        assertEquals("", PilgrimTimelineHelper.formatMonthKey(0L, SHANGHAI_TZ));
        assertEquals("", PilgrimTimelineHelper.formatMonthKey(-999L, SHANGHAI_TZ));

        assertTrue(PilgrimTimelineHelper.buildMonthBuckets(null, SHANGHAI_TZ).isEmpty());
        assertTrue(PilgrimTimelineHelper.buildMonthBuckets(Collections.emptyList(), SHANGHAI_TZ).isEmpty());

        List<PilgrimRecord> invalidOnly = new ArrayList<>();
        invalidOnly.add(null);
        invalidOnly.add(recordAt(0L));
        invalidOnly.add(recordAt(-12345L));
        assertTrue(PilgrimTimelineHelper.buildMonthBuckets(invalidOnly, SHANGHAI_TZ).isEmpty());

        // 2026-11-30 18:30 UTC == 2026-12-01 02:30 Asia/Shanghai
        long boundaryTs = utcMillis(2026, 11, 30, 18, 30);
        assertEquals("2026-11", PilgrimTimelineHelper.formatMonthKey(boundaryTs, UTC_TZ));
        assertEquals("2026-12", PilgrimTimelineHelper.formatMonthKey(boundaryTs, SHANGHAI_TZ));

        PilgrimRecord boundaryRecord = recordAt(boundaryTs);
        assertTrue(PilgrimTimelineHelper.matchesMonth(boundaryRecord, "2026-11", UTC_TZ));
        assertFalse(PilgrimTimelineHelper.matchesMonth(boundaryRecord, "2026-12", UTC_TZ));
        assertTrue(PilgrimTimelineHelper.matchesMonth(boundaryRecord, "2026-12", SHANGHAI_TZ));
    }

    private static PilgrimRecord recordAt(long timestampMs) {
        PilgrimRecord record = new PilgrimRecord();
        record.animeName = "孤独摇滚！";
        record.locationName = "下北泽";
        record.timestamp = timestampMs;
        return record;
    }

    private static long utcMillis(int year, int month1Based, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance(UTC_TZ, Locale.US);
        cal.clear();
        cal.set(year, month1Based - 1, day, hour, minute, 0);
        return cal.getTimeInMillis();
    }
}
