package com.example.livecamera;

import android.content.Intent;
import android.provider.CalendarContract;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Zero-permission system calendar export helper for travel plans.
 * Builds an {@link Intent#ACTION_INSERT} intent targeting {@link CalendarContract.Events#CONTENT_URI}
 * with structured title, location, date range, and ordered pilgrimage stop checklist.
 */
public final class TravelCalendarExportHelper {

    private static final int DEFAULT_START_HOUR = 9;
    private static final int DEFAULT_END_HOUR = 18;

    private TravelCalendarExportHelper() {
    }

    @NonNull
    public static Intent buildInsertEventIntent(
            @Nullable String planName,
            @Nullable String destination,
            @Nullable String startDate,
            @Nullable String endDate,
            @Nullable String summary,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        Intent intent = new Intent(Intent.ACTION_INSERT);
        intent.setData(CalendarContract.Events.CONTENT_URI);
        intent.putExtra(CalendarContract.Events.TITLE, buildEventTitle(planName));

        String location = buildEventLocation(destination, stops);
        if (!location.isEmpty()) {
            intent.putExtra(CalendarContract.Events.EVENT_LOCATION, location);
        }

        intent.putExtra(
                CalendarContract.Events.DESCRIPTION,
                buildEventDescription(destination, summary, stops)
        );

        long[] timeRange = resolveEventTimeRangeMillis(
                startDate,
                endDate,
                System.currentTimeMillis(),
                TimeZone.getDefault()
        );
        intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, timeRange[0]);
        intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, timeRange[1]);
        return intent;
    }

    @NonNull
    public static String buildEventTitle(@Nullable String planName) {
        String cleanName = clean(planName);
        if (cleanName.isEmpty()) {
            return "巡礼行程";
        }
        return "巡礼行程 · " + cleanName;
    }

    @NonNull
    public static String buildEventLocation(
            @Nullable String destination,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        if (stops != null) {
            for (DepartureNotificationHelper.StopEntry stop : stops) {
                if (stop == null) {
                    continue;
                }
                String stopName = clean(stop.name);
                String stopAddress = clean(stop.address);
                if (!stopName.isEmpty() && !stopAddress.isEmpty() && !stopAddress.equals(stopName)) {
                    return stopName + " · " + stopAddress;
                }
                if (!stopName.isEmpty()) {
                    return stopName;
                }
                if (!stopAddress.isEmpty()) {
                    return stopAddress;
                }
            }
        }
        return clean(destination);
    }

    @NonNull
    public static String buildEventDescription(
            @Nullable String destination,
            @Nullable String summary,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        StringBuilder sb = new StringBuilder();
        String cleanDestination = clean(destination);
        String cleanSummary = clean(summary);

        if (!cleanDestination.isEmpty()) {
            sb.append("目的地：").append(cleanDestination);
        }
        if (!cleanSummary.isEmpty()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append("行程简介：").append(cleanSummary);
        }

        List<DepartureNotificationHelper.StopEntry> validStops = filterNamedStops(stops);
        if (!validStops.isEmpty()) {
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append("巡礼站点清单：");
            for (int i = 0; i < validStops.size(); i++) {
                DepartureNotificationHelper.StopEntry stop = validStops.get(i);
                sb.append('\n').append(i + 1).append(". ");
                String stopName = clean(stop.name);
                String stopAddress = clean(stop.address);
                if (!stopName.isEmpty()) {
                    sb.append(stopName);
                    if (!stopAddress.isEmpty() && !stopAddress.equals(stopName)) {
                        sb.append("（").append(stopAddress).append("）");
                    }
                } else {
                    sb.append(stopAddress);
                }
            }
        }

        if (sb.length() == 0) {
            return "由「巡礼匹配助手」导出的巡礼行程";
        }
        return sb.toString();
    }

    @NonNull
    public static long[] resolveEventTimeRangeMillis(
            @Nullable String startDate,
            @Nullable String endDate,
            long nowMillis
    ) {
        return resolveEventTimeRangeMillis(startDate, endDate, nowMillis, TimeZone.getDefault());
    }

    @NonNull
    public static long[] resolveEventTimeRangeMillis(
            @Nullable String startDate,
            @Nullable String endDate,
            long nowMillis,
            @Nullable TimeZone timeZone
    ) {
        TimeZone tz = timeZone != null ? timeZone : TimeZone.getDefault();
        int[] parsedStart = parseIsoDateParts(startDate);
        int[] parsedEnd = parseIsoDateParts(endDate);

        if (parsedStart != null) {
            long beginMillis = buildLocalMillis(
                    tz,
                    parsedStart[0],
                    parsedStart[1],
                    parsedStart[2],
                    DEFAULT_START_HOUR
            );
            long sameDayEndMillis = buildLocalMillis(
                    tz,
                    parsedStart[0],
                    parsedStart[1],
                    parsedStart[2],
                    DEFAULT_END_HOUR
            );
            if (parsedEnd != null) {
                long candidateEndMillis = buildLocalMillis(
                        tz,
                        parsedEnd[0],
                        parsedEnd[1],
                        parsedEnd[2],
                        DEFAULT_END_HOUR
                );
                if (candidateEndMillis > beginMillis) {
                    return new long[] {beginMillis, candidateEndMillis};
                }
            }
            return new long[] {beginMillis, sameDayEndMillis};
        }

        if (parsedEnd != null) {
            long beginMillis = buildLocalMillis(
                    tz,
                    parsedEnd[0],
                    parsedEnd[1],
                    parsedEnd[2],
                    DEFAULT_START_HOUR
            );
            long endMillis = buildLocalMillis(
                    tz,
                    parsedEnd[0],
                    parsedEnd[1],
                    parsedEnd[2],
                    DEFAULT_END_HOUR
            );
            return new long[] {beginMillis, endMillis};
        }

        Calendar fallback = Calendar.getInstance(tz, Locale.US);
        fallback.setTimeInMillis(nowMillis);
        fallback.add(Calendar.DAY_OF_YEAR, 1);
        int year = fallback.get(Calendar.YEAR);
        int month = fallback.get(Calendar.MONTH) + 1;
        int day = fallback.get(Calendar.DAY_OF_MONTH);
        long beginMillis = buildLocalMillis(tz, year, month, day, DEFAULT_START_HOUR);
        long endMillis = buildLocalMillis(tz, year, month, day, DEFAULT_END_HOUR);
        return new long[] {beginMillis, endMillis};
    }

    @Nullable
    static int[] parseIsoDateParts(@Nullable String rawDate) {
        String value = clean(rawDate);
        if (value.length() < 10) {
            return null;
        }
        String prefix = value.substring(0, 10);
        if (prefix.charAt(4) != '-' || prefix.charAt(7) != '-') {
            return null;
        }
        if (value.length() > 10) {
            char sep = value.charAt(10);
            if (sep != 'T' && sep != 't' && sep != ' ') {
                return null;
            }
        }
        int year = parseDigits(prefix.substring(0, 4));
        int month = parseDigits(prefix.substring(5, 7));
        int day = parseDigits(prefix.substring(8, 10));
        if (year < 1970 || year > 2100 || month < 1 || month > 12 || day < 1 || day > 31) {
            return null;
        }
        Calendar check = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        check.setLenient(false);
        check.clear();
        check.set(year, month - 1, day, 0, 0, 0);
        try {
            check.getTimeInMillis();
            return new int[] {year, month, day};
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static long buildLocalMillis(
            @NonNull TimeZone tz,
            int year,
            int monthOneBased,
            int dayOfMonth,
            int hourOfDay
    ) {
        Calendar cal = Calendar.getInstance(tz, Locale.US);
        cal.clear();
        cal.set(year, monthOneBased - 1, dayOfMonth, hourOfDay, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static int parseDigits(@NonNull String digits) {
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    @NonNull
    private static List<DepartureNotificationHelper.StopEntry> filterNamedStops(
            @Nullable List<DepartureNotificationHelper.StopEntry> stops
    ) {
        List<DepartureNotificationHelper.StopEntry> result = new ArrayList<>();
        if (stops == null) {
            return result;
        }
        for (DepartureNotificationHelper.StopEntry stop : stops) {
            if (stop == null) {
                continue;
            }
            if (!clean(stop.name).isEmpty() || !clean(stop.address).isEmpty()) {
                result.add(stop);
            }
        }
        return result;
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
