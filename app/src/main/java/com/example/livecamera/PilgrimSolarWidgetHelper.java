package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java state resolver and target coordinate snapshot manager for the Stage 6B 4x2
 * Golden-Hour & Next-Stop Solar Home Screen Widget ({@link PilgrimSolarWidgetProvider}).
 * Reuses the offline NOAA ephemeris engine in {@link PilgrimSolarHelper} with zero network
 * or background GPS polling.
 */
public final class PilgrimSolarWidgetHelper {

    public static final String PREFS_NAME = "livecamera_solar_widget_state";

    private static final String KEY_PLAN_ID = "solar_plan_id";
    private static final String KEY_PLAN_NAME = "solar_plan_name";
    private static final String KEY_PLAN_STOP_NAME = "solar_plan_stop_name";
    private static final String KEY_PLAN_STOP_LAT = "solar_plan_stop_lat";
    private static final String KEY_PLAN_STOP_LNG = "solar_plan_stop_lng";

    private static final String KEY_FALLBACK_SPOT_NAME = "solar_fallback_spot_name";
    private static final String KEY_FALLBACK_SPOT_LAT = "solar_fallback_spot_lat";
    private static final String KEY_FALLBACK_SPOT_LNG = "solar_fallback_spot_lng";

    public static final double DEMO_TOKYO_ODAIBA_LAT = 35.6298;
    public static final double DEMO_TOKYO_ODAIBA_LNG = 139.7942;
    public static final String DEMO_SPOT_NAME = "东京台场（追光示例）";

    public static final String EYEBROW_NEXT_STOP = "下一站黄金追光";
    public static final String EYEBROW_RECENT_SPOT = "圣地黄金追光";
    public static final String EYEBROW_DEMO_PREVIEW = "黄金追光预览";

    public static final class TargetSpot {
        public final int planId;
        @NonNull
        public final String planName;
        @NonNull
        public final String spotName;
        public final double latitude;
        public final double longitude;
        public final boolean fromActivePlan;
        public final boolean isDemoFallback;

        public TargetSpot(
                int planId,
                @Nullable String planName,
                @Nullable String spotName,
                double latitude,
                double longitude,
                boolean fromActivePlan,
                boolean isDemoFallback
        ) {
            this.planId = Math.max(0, planId);
            this.planName = clean(planName);
            this.spotName = clean(spotName);
            this.latitude = latitude;
            this.longitude = longitude;
            this.fromActivePlan = fromActivePlan;
            this.isDemoFallback = isDemoFallback;
        }

        public boolean hasValidCoordinate() {
            return PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude);
        }
    }

    public static final class SolarWidgetState {
        @NonNull
        public final String eyebrow;
        @NonNull
        public final String spotName;
        @NonNull
        public final String phaseLabel;
        public final boolean isGoldenOrBlue;
        @NonNull
        public final String goldenWindowLine;
        @NonNull
        public final String sunTimesLine;
        @NonNull
        public final String lightingHint;
        public final int daylightProgressPercent;
        public final int planId;
        public final double latitude;
        public final double longitude;
        public final boolean hasRealTarget;
        public final boolean isDarkTheme;
        @NonNull
        public final String themeKey;

        public SolarWidgetState(
                @NonNull String eyebrow,
                @NonNull String spotName,
                @NonNull String phaseLabel,
                boolean isGoldenOrBlue,
                @NonNull String goldenWindowLine,
                @NonNull String sunTimesLine,
                @NonNull String lightingHint,
                int daylightProgressPercent,
                int planId,
                double latitude,
                double longitude,
                boolean hasRealTarget,
                boolean isDarkTheme,
                @Nullable String themeKey
        ) {
            this.eyebrow = clean(eyebrow);
            this.spotName = clean(spotName);
            this.phaseLabel = clean(phaseLabel);
            this.isGoldenOrBlue = isGoldenOrBlue;
            this.goldenWindowLine = clean(goldenWindowLine);
            this.sunTimesLine = clean(sunTimesLine);
            this.lightingHint = clean(lightingHint);
            this.daylightProgressPercent = Math.max(0, Math.min(100, daylightProgressPercent));
            this.planId = Math.max(0, planId);
            this.latitude = latitude;
            this.longitude = longitude;
            this.hasRealTarget = hasRealTarget;
            this.isDarkTheme = isDarkTheme;
            String normalized = clean(themeKey);
            this.themeKey = normalized.isEmpty() ? AppThemeStyler.THEME_DEFAULT : normalized;
        }
    }

    private PilgrimSolarWidgetHelper() {
    }

    public static void saveActivePlanTarget(
            @Nullable Context context,
            int planId,
            @Nullable String planName,
            @Nullable String stopName,
            double latitude,
            double longitude
    ) {
        if (context == null || planId <= 0 || !PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude)) {
            return;
        }
        saveActivePlanTarget(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                planId,
                planName,
                stopName,
                latitude,
                longitude
        );
    }

    public static void saveActivePlanTarget(
            @Nullable SharedPreferences prefs,
            int planId,
            @Nullable String planName,
            @Nullable String stopName,
            double latitude,
            double longitude
    ) {
        if (prefs == null || planId <= 0 || !PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude)) {
            return;
        }
        prefs.edit()
                .putInt(KEY_PLAN_ID, planId)
                .putString(KEY_PLAN_NAME, clean(planName))
                .putString(KEY_PLAN_STOP_NAME, clean(stopName))
                .putString(KEY_PLAN_STOP_LAT, String.format(Locale.US, "%.6f", latitude))
                .putString(KEY_PLAN_STOP_LNG, String.format(Locale.US, "%.6f", longitude))
                .apply();
    }

    public static void saveDiaryFallbackSpot(
            @Nullable Context context,
            @Nullable String spotName,
            double latitude,
            double longitude
    ) {
        if (context == null || !PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude)) {
            return;
        }
        saveDiaryFallbackSpot(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                spotName,
                latitude,
                longitude
        );
    }

    public static void saveDiaryFallbackSpot(
            @Nullable SharedPreferences prefs,
            @Nullable String spotName,
            double latitude,
            double longitude
    ) {
        if (prefs == null || !PhotoExifMetadataHelper.isValidCoordinate(latitude, longitude)) {
            return;
        }
        prefs.edit()
                .putString(KEY_FALLBACK_SPOT_NAME, clean(spotName))
                .putString(KEY_FALLBACK_SPOT_LAT, String.format(Locale.US, "%.6f", latitude))
                .putString(KEY_FALLBACK_SPOT_LNG, String.format(Locale.US, "%.6f", longitude))
                .apply();
    }

    @NonNull
    public static SolarWidgetState resolveCurrentState(@NonNull Context context, long nowEpochMillis) {
        String themeKey = AppThemeStyler.getSavedThemeKey(context);
        boolean isDarkTheme = PilgrimWidgetStateHelper.resolveIsDarkTheme(
                themeKey,
                AppThemeStyler.isSystemNightMode(context)
        );

        SharedPreferences solarPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int companionPlanId = DepartureNotificationHelper.getSavedCompanionPlanId(context);
        String companionPlanName = DepartureNotificationHelper.getSavedCompanionPlanName(context);
        List<DepartureNotificationHelper.StopEntry> companionStops =
                DepartureNotificationHelper.loadSavedPlanStops(context);
        Set<String> checkedKeys = companionPlanId > 0
                ? new TravelDepartureHelper(context).getCheckedStopKeys(companionPlanId)
                : null;

        TargetSpot target = resolveTargetSpot(
                companionPlanId,
                companionPlanName,
                companionStops,
                checkedKeys,
                loadActivePlanTarget(solarPrefs),
                loadFallbackSpot(solarPrefs)
        );
        return buildState(target, nowEpochMillis, isDarkTheme, themeKey);
    }

    /**
     * Pure-Java priority resolution for the widget's target solar spot:
     * 1) Active travel plan's next unchecked stop with valid coordinates
     * 2) Active travel plan's first stop with valid coordinates
     * 3) Explicitly cached active travel plan stop
     * 4) Cached diary / recognition spot with valid coordinates
     * 5) Graceful Tokyo Odaiba preview fallback
     */
    @NonNull
    public static TargetSpot resolveTargetSpot(
            int companionPlanId,
            @Nullable String companionPlanName,
            @Nullable List<DepartureNotificationHelper.StopEntry> companionStops,
            @Nullable Set<String> checkedStopKeys,
            @Nullable TargetSpot cachedPlanTarget,
            @Nullable TargetSpot cachedFallbackSpot
    ) {
        if (companionPlanId > 0 && companionStops != null && !companionStops.isEmpty()) {
            DepartureNotificationHelper.StopEntry firstValid = null;
            for (DepartureNotificationHelper.StopEntry stop : companionStops) {
                if (stop == null || !stop.hasCoords
                        || !PhotoExifMetadataHelper.isValidCoordinate(stop.latitude, stop.longitude)) {
                    continue;
                }
                if (firstValid == null) {
                    firstValid = stop;
                }
                boolean checked = checkedStopKeys != null
                        && !stop.stopKey.isEmpty()
                        && checkedStopKeys.contains(stop.stopKey);
                if (!checked) {
                    String name = !stop.name.isEmpty() ? stop.name : clean(companionPlanName);
                    return new TargetSpot(
                            companionPlanId,
                            companionPlanName,
                            name.isEmpty() ? "下一站巡礼点" : name,
                            stop.latitude,
                            stop.longitude,
                            true,
                            false
                    );
                }
            }
            if (firstValid != null) {
                String name = !firstValid.name.isEmpty() ? firstValid.name : clean(companionPlanName);
                return new TargetSpot(
                        companionPlanId,
                        companionPlanName,
                        name.isEmpty() ? "巡礼行程站点" : name,
                        firstValid.latitude,
                        firstValid.longitude,
                        true,
                        false
                );
            }
        }

        if (cachedPlanTarget != null && cachedPlanTarget.hasValidCoordinate()) {
            return cachedPlanTarget;
        }
        if (cachedFallbackSpot != null && cachedFallbackSpot.hasValidCoordinate()) {
            return cachedFallbackSpot;
        }
        return new TargetSpot(
                0,
                "",
                DEMO_SPOT_NAME,
                DEMO_TOKYO_ODAIBA_LAT,
                DEMO_TOKYO_ODAIBA_LNG,
                false,
                true
        );
    }

    /**
     * Pure-Java builder that transforms a resolved {@link TargetSpot} and epoch timestamp
     * into a ready-to-render {@link SolarWidgetState} using offline NOAA solar ephemeris.
     */
    @NonNull
    public static SolarWidgetState buildState(
            @NonNull TargetSpot target,
            long epochMillis,
            boolean isDarkTheme,
            @Nullable String themeKey
    ) {
        double lat = target.hasValidCoordinate() ? target.latitude : DEMO_TOKYO_ODAIBA_LAT;
        double lng = target.hasValidCoordinate() ? target.longitude : DEMO_TOKYO_ODAIBA_LNG;
        PilgrimSolarHelper.SolarSchedule schedule = PilgrimSolarHelper.compute(lat, lng, epochMillis);

        String eyebrow;
        if (target.isDemoFallback) {
            eyebrow = EYEBROW_DEMO_PREVIEW;
        } else if (target.fromActivePlan) {
            eyebrow = target.planName.isEmpty()
                    ? EYEBROW_NEXT_STOP
                    : (EYEBROW_NEXT_STOP + " · " + shorten(target.planName, 8));
        } else {
            eyebrow = EYEBROW_RECENT_SPOT;
        }

        String displaySpot = target.spotName.isEmpty()
                ? AlbumExifFootprintHelper.formatOfflineRegionLabel(lat, lng)
                : target.spotName;

        String goldenWindowLine = buildGoldenWindowLine(schedule);
        String sunTimesLine = String.format(
                Locale.CHINA,
                "日出 %s · 日落 %s · 蓝调 %s",
                schedule.sunriseLabel,
                schedule.sunsetLabel,
                schedule.blueHourEndLabel
        );
        int daylightProgress = computeDaylightProgressPercent(
                schedule.sunriseLabel,
                schedule.sunsetLabel,
                schedule.currentElevationDegrees,
                schedule.currentAzimuthDegrees
        );

        return new SolarWidgetState(
                eyebrow,
                displaySpot,
                schedule.currentPhaseLabel,
                schedule.isGoldenOrBlueHour,
                goldenWindowLine,
                sunTimesLine,
                schedule.lightingAdvice,
                daylightProgress,
                target.fromActivePlan ? target.planId : 0,
                lat,
                lng,
                !target.isDemoFallback,
                isDarkTheme,
                themeKey
        );
    }

    @NonNull
    static String buildGoldenWindowLine(@NonNull PilgrimSolarHelper.SolarSchedule schedule) {
        if ("晨间黄金时刻".equals(schedule.currentPhaseLabel)) {
            return "晨间黄金至 " + schedule.morningGoldenEndLabel + " · 傍晚 " + schedule.eveningGoldenStartLabel;
        }
        if ("傍晚黄金时刻".equals(schedule.currentPhaseLabel)) {
            return "傍晚黄金进行中 · 日落 " + schedule.sunsetLabel + " · 蓝调至 " + schedule.blueHourEndLabel;
        }
        if ("蓝调时刻".equals(schedule.currentPhaseLabel)) {
            return "蓝调余晖至 " + schedule.blueHourEndLabel + " · 明日日出 " + schedule.sunriseLabel;
        }
        return "黄金时刻 " + schedule.eveningGoldenStartLabel + "–" + schedule.sunsetLabel
                + " · 晨光 " + schedule.sunriseLabel + "–" + schedule.morningGoldenEndLabel;
    }

    /**
     * Maps sun elevation & east/west hemisphere into a smooth 0–100 daylight arc progress value
     * for the widget's horizontal sunlight progress bar.
     */
    public static int computeDaylightProgressPercent(
            @Nullable String sunriseLabel,
            @Nullable String sunsetLabel,
            double currentElevationDegrees,
            double currentAzimuthDegrees
    ) {
        if (!Double.isFinite(currentElevationDegrees) || currentElevationDegrees <= -6.0) {
            return 0;
        }
        if (currentElevationDegrees <= 0.0) {
            // Civil twilight / blue hour: near left (dawn) or right (dusk) horizon
            boolean isMorning = Double.isFinite(currentAzimuthDegrees) && currentAzimuthDegrees < 180.0;
            return isMorning ? 4 : 96;
        }
        // Daytime: normalize azimuth progression from east (<180°) through solar noon (~180°) to west (>180°)
        double clampedElev = Math.max(0.0, Math.min(75.0, currentElevationDegrees));
        double elevFactor = Math.sin(Math.toRadians(clampedElev)) / Math.sin(Math.toRadians(75.0));
        boolean isMorning = Double.isFinite(currentAzimuthDegrees) && currentAzimuthDegrees < 180.0;
        double progress = isMorning
                ? (8.0 + 42.0 * elevFactor)
                : (92.0 - 42.0 * elevFactor);
        return Math.max(5, Math.min(95, (int) Math.round(progress)));
    }

    @Nullable
    private static TargetSpot loadActivePlanTarget(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return null;
        }
        int planId = prefs.getInt(KEY_PLAN_ID, 0);
        double lat = parseDouble(prefs.getString(KEY_PLAN_STOP_LAT, ""));
        double lng = parseDouble(prefs.getString(KEY_PLAN_STOP_LNG, ""));
        if (planId <= 0 || !PhotoExifMetadataHelper.isValidCoordinate(lat, lng)) {
            return null;
        }
        return new TargetSpot(
                planId,
                prefs.getString(KEY_PLAN_NAME, ""),
                prefs.getString(KEY_PLAN_STOP_NAME, ""),
                lat,
                lng,
                true,
                false
        );
    }

    @Nullable
    private static TargetSpot loadFallbackSpot(@Nullable SharedPreferences prefs) {
        if (prefs == null) {
            return null;
        }
        double lat = parseDouble(prefs.getString(KEY_FALLBACK_SPOT_LAT, ""));
        double lng = parseDouble(prefs.getString(KEY_FALLBACK_SPOT_LNG, ""));
        if (!PhotoExifMetadataHelper.isValidCoordinate(lat, lng)) {
            return null;
        }
        return new TargetSpot(
                0,
                "",
                prefs.getString(KEY_FALLBACK_SPOT_NAME, ""),
                lat,
                lng,
                false,
                false
        );
    }

    private static double parseDouble(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ignored) {
            return Double.NaN;
        }
    }

    @NonNull
    private static String shorten(@NonNull String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(1, maxChars - 1)) + "…";
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
