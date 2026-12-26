package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Pure monthly timeline grouping & filtering helper for Pilgrim Diary records.
 */
public final class PilgrimTimelineHelper {

    public static final String ALL_MONTHS_KEY = "ALL";

    private PilgrimTimelineHelper() {
    }

    public static final class MonthBucket {
        public final String monthKey;
        public final String chipLabel;
        public final int count;

        public MonthBucket(@NonNull String monthKey, @NonNull String chipLabel, int count) {
            this.monthKey = monthKey;
            this.chipLabel = chipLabel;
            this.count = Math.max(0, count);
        }
    }

    @NonNull
    public static List<MonthBucket> buildMonthBuckets(@Nullable List<PilgrimRecord> records) {
        return buildMonthBuckets(records, TimeZone.getDefault());
    }

    @NonNull
    public static List<MonthBucket> buildMonthBuckets(
            @Nullable List<PilgrimRecord> records,
            @NonNull TimeZone timeZone
    ) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        TimeZone safeTz = timeZone != null ? timeZone : TimeZone.getDefault();
        Map<String, Integer> countsByMonth = new HashMap<>();

        for (PilgrimRecord record : records) {
            if (record == null || record.timestamp <= 0L) {
                continue;
            }
            String monthKey = formatMonthKey(record.timestamp, safeTz);
            if (monthKey.isEmpty()) {
                continue;
            }
            Integer existing = countsByMonth.get(monthKey);
            countsByMonth.put(monthKey, existing == null ? 1 : (existing + 1));
        }

        if (countsByMonth.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> sortedKeys = new ArrayList<>(countsByMonth.keySet());
        // Sort newest monthKey ("yyyy-MM") descending
        Collections.sort(sortedKeys, Collections.reverseOrder());

        List<MonthBucket> buckets = new ArrayList<>(sortedKeys.size());
        for (String key : sortedKeys) {
            int count = countsByMonth.get(key);
            String dotMonth = key.replace('-', '.');
            String chipLabel = dotMonth + " (" + count + ")";
            buckets.add(new MonthBucket(key, chipLabel, count));
        }
        return Collections.unmodifiableList(buckets);
    }

    public static boolean matchesMonth(
            @Nullable PilgrimRecord record,
            @Nullable String activeMonthKey
    ) {
        return matchesMonth(record, activeMonthKey, TimeZone.getDefault());
    }

    public static boolean matchesMonth(
            @Nullable PilgrimRecord record,
            @Nullable String activeMonthKey,
            @NonNull TimeZone timeZone
    ) {
        if (activeMonthKey == null
                || activeMonthKey.isEmpty()
                || ALL_MONTHS_KEY.equals(activeMonthKey)
                || activeMonthKey.trim().isEmpty()
                || ALL_MONTHS_KEY.equals(activeMonthKey.trim())) {
            return record != null;
        }
        if (record == null || record.timestamp <= 0L) {
            return false;
        }
        TimeZone safeTz = timeZone != null ? timeZone : TimeZone.getDefault();
        String recordMonthKey = formatMonthKey(record.timestamp, safeTz);
        return activeMonthKey.trim().equals(recordMonthKey);
    }

    @NonNull
    public static String formatMonthKey(long timestampMs, @NonNull TimeZone timeZone) {
        if (timestampMs <= 0L) {
            return "";
        }
        TimeZone safeTz = timeZone != null ? timeZone : TimeZone.getDefault();
        Calendar calendar = Calendar.getInstance(safeTz, Locale.US);
        calendar.setTimeInMillis(timestampMs);
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH) + 1;
        return String.format(Locale.US, "%04d-%02d", year, month);
    }
}
