package com.example.livecamera;

import androidx.annotation.NonNull;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pure-Java offline NOAA Solar Position & Great-Circle Bearing Compass engine.
 * Computes local golden-hour / blue-hour schedules, live solar elevation & azimuth,
 * initial forward bearing between coordinates, shortest signed turn guidance, and
 * relative sun-to-target lighting classification with zero Android dependencies.
 */
public final class PilgrimSolarHelper {

    public static final float TARGET_ALIGNMENT_TOLERANCE_DEGREES = 12.0f;

    private static final double MILLIS_PER_DAY = 86_400_000.0;
    private static final double MILLIS_PER_MINUTE = 60_000.0;
    private static final double UNIX_EPOCH_JULIAN_DAY = 2_440_587.5;
    private static final double J2000_JULIAN_DAY = 2_451_545.0;
    private static final double DAYS_PER_JULIAN_CENTURY = 36_525.0;

    private static final double ZENITH_SUNRISE_SUNSET = 90.833;
    private static final double ZENITH_GOLDEN_HOUR = 84.0;
    private static final double ZENITH_CIVIL_TWILIGHT = 96.0;

    private static final float BEHIND_THRESHOLD_DEGREES = 135.0f;
    private static final String INVALID_TIME_LABEL = "--:--";

    private static final String PHASE_MORNING_GOLDEN = "晨间黄金时刻";
    private static final String PHASE_DAYLIGHT = "日间光照";
    private static final String PHASE_EVENING_GOLDEN = "傍晚黄金时刻";
    private static final String PHASE_BLUE_HOUR = "蓝调时刻";
    private static final String PHASE_NIGHT = "星夜时段";

    private static final String[] COMPASS_SECTORS = {
            "正北", "东北", "正东", "东南", "正南", "西南", "正西", "西北"
    };

    private PilgrimSolarHelper() {
    }

    /**
     * Immutable offline solar ephemeris & golden-hour schedule snapshot for a location and instant.
     */
    public static final class SolarSchedule {
        public final double latitude;
        public final double longitude;
        @NonNull
        public final String timeZoneId;
        @NonNull
        public final String sunriseLabel;
        @NonNull
        public final String morningGoldenEndLabel;
        @NonNull
        public final String eveningGoldenStartLabel;
        @NonNull
        public final String sunsetLabel;
        @NonNull
        public final String blueHourEndLabel;
        public final double currentAzimuthDegrees;
        public final double currentElevationDegrees;
        @NonNull
        public final String currentPhaseLabel;
        @NonNull
        public final String lightingAdvice;
        @NonNull
        public final String compactBadgeText;
        public final boolean isGoldenOrBlueHour;

        public SolarSchedule(
                double latitude,
                double longitude,
                @NonNull String timeZoneId,
                @NonNull String sunriseLabel,
                @NonNull String morningGoldenEndLabel,
                @NonNull String eveningGoldenStartLabel,
                @NonNull String sunsetLabel,
                @NonNull String blueHourEndLabel,
                double currentAzimuthDegrees,
                double currentElevationDegrees,
                @NonNull String currentPhaseLabel,
                @NonNull String lightingAdvice,
                @NonNull String compactBadgeText,
                boolean isGoldenOrBlueHour
        ) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.timeZoneId = timeZoneId;
            this.sunriseLabel = sunriseLabel;
            this.morningGoldenEndLabel = morningGoldenEndLabel;
            this.eveningGoldenStartLabel = eveningGoldenStartLabel;
            this.sunsetLabel = sunsetLabel;
            this.blueHourEndLabel = blueHourEndLabel;
            this.currentAzimuthDegrees = currentAzimuthDegrees;
            this.currentElevationDegrees = currentElevationDegrees;
            this.currentPhaseLabel = currentPhaseLabel;
            this.lightingAdvice = lightingAdvice;
            this.compactBadgeText = compactBadgeText;
            this.isGoldenOrBlueHour = isGoldenOrBlueHour;
        }
    }

    private static final class SolarEphemeris {
        final double declinationRad;
        final double equationOfTimeMinutes;

        SolarEphemeris(double declinationRad, double equationOfTimeMinutes) {
            this.declinationRad = declinationRad;
            this.equationOfTimeMinutes = equationOfTimeMinutes;
        }
    }

    /**
     * Computes an offline NOAA solar schedule and instantaneous sun position for the given
     * geographic coordinates and UTC epoch timestamp. Invalid or NaN coordinates return a safe
     * fallback schedule without throwing.
     */
    @NonNull
    public static SolarSchedule compute(double lat, double lng, long epochMillis) {
        if (!isValidCoordinate(lat, lng)) {
            return new SolarSchedule(
                    Double.isFinite(lat) ? lat : 0.0,
                    Double.isFinite(lng) ? lng : 0.0,
                    "GMT+0",
                    INVALID_TIME_LABEL,
                    INVALID_TIME_LABEL,
                    INVALID_TIME_LABEL,
                    INVALID_TIME_LABEL,
                    INVALID_TIME_LABEL,
                    0.0,
                    0.0,
                    PHASE_NIGHT,
                    "暂无有效经纬度坐标 · 无法计算日照时刻",
                    "☀ 暂无日照坐标",
                    false
            );
        }

        String timeZoneId = resolveTimeZoneId(lat, lng);
        TimeZone timeZone = TimeZone.getTimeZone(timeZoneId);

        GregorianCalendar localCal = new GregorianCalendar(timeZone, Locale.US);
        localCal.setTimeInMillis(epochMillis);
        double localMinutesOfDay = localCal.get(Calendar.HOUR_OF_DAY) * 60.0
                + localCal.get(Calendar.MINUTE)
                + localCal.get(Calendar.SECOND) / 60.0
                + localCal.get(Calendar.MILLISECOND) / MILLIS_PER_MINUTE;

        // Anchor the daily schedule on local 12:00 of the current local calendar date.
        GregorianCalendar localNoonCal = new GregorianCalendar(timeZone, Locale.US);
        localNoonCal.set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                12,
                0,
                0
        );
        localNoonCal.set(Calendar.MILLISECOND, 0);
        long localNoonEpochMillis = localNoonCal.getTimeInMillis();
        double tzOffsetMinutes = timeZone.getOffset(localNoonEpochMillis) / MILLIS_PER_MINUTE;

        SolarEphemeris noonEphemeris = computeEphemeris(localNoonEpochMillis);
        double solarNoonLocalMin = 720.0 - 4.0 * lng - noonEphemeris.equationOfTimeMinutes + tzOffsetMinutes;

        double dawnBlueStartMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_CIVIL_TWILIGHT, true
        );
        double sunriseMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_SUNRISE_SUNSET, true
        );
        double morningGoldenEndMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_GOLDEN_HOUR, true
        );
        double eveningGoldenStartMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_GOLDEN_HOUR, false
        );
        double sunsetMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_SUNRISE_SUNSET, false
        );
        double blueHourEndMin = computeEventLocalMinutes(
                lat, lng, tzOffsetMinutes, localNoonEpochMillis, noonEphemeris, ZENITH_CIVIL_TWILIGHT, false
        );

        // Compute instantaneous solar position at exact epochMillis.
        SolarEphemeris nowEphemeris = computeEphemeris(epochMillis);
        double utcMinutesOfDay = positiveMod(epochMillis / MILLIS_PER_MINUTE, 1440.0);
        double trueSolarTimeMin = positiveMod(
                utcMinutesOfDay + nowEphemeris.equationOfTimeMinutes + 4.0 * lng,
                1440.0
        );
        double hourAngleDeg = (trueSolarTimeMin / 4.0) - 180.0;
        double hourAngleRad = Math.toRadians(hourAngleDeg);
        double latRad = Math.toRadians(lat);
        double declRad = nowEphemeris.declinationRad;

        double cosZenith = Math.sin(latRad) * Math.sin(declRad)
                + Math.cos(latRad) * Math.cos(declRad) * Math.cos(hourAngleRad);
        cosZenith = clamp(cosZenith, -1.0, 1.0);
        double zenithDeg = Math.toDegrees(Math.acos(cosZenith));
        double geometricElevationDeg = 90.0 - zenithDeg;
        double refractionDeg = computeAtmosphericRefractionDegrees(geometricElevationDeg);
        double currentElevation = clamp(geometricElevationDeg + refractionDeg, -90.0, 90.0);

        // Horizontal sun vector components (East, North) for quadrant-safe azimuth.
        double eastComponent = -Math.cos(declRad) * Math.sin(hourAngleRad);
        double northComponent = Math.sin(declRad) * Math.cos(latRad)
                - Math.cos(declRad) * Math.sin(latRad) * Math.cos(hourAngleRad);
        double currentAzimuth = normalizeDegrees360(
                Math.toDegrees(Math.atan2(eastComponent, northComponent))
        );

        String sunriseLabel = formatMinutesOfDay(sunriseMin);
        String morningGoldenEndLabel = formatMinutesOfDay(morningGoldenEndMin);
        String eveningGoldenStartLabel = formatMinutesOfDay(eveningGoldenStartMin);
        String sunsetLabel = formatMinutesOfDay(sunsetMin);
        String blueHourEndLabel = formatMinutesOfDay(blueHourEndMin);

        String phaseLabel = resolvePhaseLabel(
                localMinutesOfDay,
                solarNoonLocalMin,
                dawnBlueStartMin,
                sunriseMin,
                morningGoldenEndMin,
                eveningGoldenStartMin,
                sunsetMin,
                blueHourEndMin,
                currentElevation
        );
        boolean isGoldenOrBlue = PHASE_MORNING_GOLDEN.equals(phaseLabel)
                || PHASE_EVENING_GOLDEN.equals(phaseLabel)
                || PHASE_BLUE_HOUR.equals(phaseLabel);

        String sunCompass = formatCompassDirection(currentAzimuth);
        int roundedElevation = (int) Math.round(currentElevation);

        String lightingAdvice = buildLightingAdvice(
                phaseLabel,
                sunCompass,
                roundedElevation,
                localMinutesOfDay,
                morningGoldenEndMin,
                eveningGoldenStartMin,
                sunsetMin,
                blueHourEndMin,
                sunriseLabel,
                morningGoldenEndLabel
        );
        String compactBadgeText = buildCompactBadgeText(
                phaseLabel,
                sunCompass,
                sunriseLabel,
                morningGoldenEndLabel,
                eveningGoldenStartLabel,
                sunsetLabel,
                blueHourEndLabel
        );

        return new SolarSchedule(
                lat,
                lng,
                timeZoneId,
                sunriseLabel,
                morningGoldenEndLabel,
                eveningGoldenStartLabel,
                sunsetLabel,
                blueHourEndLabel,
                currentAzimuth,
                currentElevation,
                phaseLabel,
                lightingAdvice,
                compactBadgeText,
                isGoldenOrBlue
        );
    }

    /**
     * Computes spherical great-circle initial forward azimuth from origin to target in {@code [0.0, 360.0)}.
     */
    public static double computeInitialBearingDegrees(
            double fromLat,
            double fromLng,
            double toLat,
            double toLng
    ) {
        if (!isValidCoordinate(fromLat, fromLng) || !isValidCoordinate(toLat, toLng)) {
            return 0.0;
        }
        if (Math.abs(fromLat - toLat) < 1e-12 && Math.abs(fromLng - toLng) < 1e-12) {
            return 0.0;
        }
        double phi1 = Math.toRadians(fromLat);
        double phi2 = Math.toRadians(toLat);
        double deltaLambda = Math.toRadians(toLng - fromLng);
        double y = Math.sin(deltaLambda) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2)
                - Math.sin(phi1) * Math.cos(phi2) * Math.cos(deltaLambda);
        if (Math.abs(x) < 1e-15 && Math.abs(y) < 1e-15) {
            return 0.0;
        }
        return normalizeDegrees360(Math.toDegrees(Math.atan2(y, x)));
    }

    /**
     * Returns the signed shortest turn angle in {@code (-180f, 180f]} needed to rotate from
     * {@code deviceAzimuthDegrees} to {@code targetBearingDegrees}. Positive means turn right
     * (clockwise), negative means turn left (counter-clockwise). NaN/Infinite inputs return {@code 0f}.
     */
    public static float computeRelativeTurnDegrees(
            float deviceAzimuthDegrees,
            double targetBearingDegrees
    ) {
        if (Float.isNaN(deviceAzimuthDegrees) || Float.isInfinite(deviceAzimuthDegrees)
                || Double.isNaN(targetBearingDegrees) || Double.isInfinite(targetBearingDegrees)) {
            return 0f;
        }
        double deviceNorm = normalizeDegrees360(deviceAzimuthDegrees);
        double targetNorm = normalizeDegrees360(targetBearingDegrees);
        return wrapSignedTurnDegrees(targetNorm - deviceNorm);
    }

    /**
     * Returns {@code true} when the relative turn angle is within {@link #TARGET_ALIGNMENT_TOLERANCE_DEGREES}.
     */
    public static boolean isAlignedWithTarget(float relativeTurnDegrees) {
        if (Float.isNaN(relativeTurnDegrees) || Float.isInfinite(relativeTurnDegrees)) {
            return false;
        }
        return Math.abs(relativeTurnDegrees) <= TARGET_ALIGNMENT_TOLERANCE_DEGREES;
    }

    /**
     * Formats directional turn guidance with distance formatting consistent with
     * {@link TravelOnsiteRadarHelper}.
     */
    @NonNull
    public static String formatTurnGuidance(float relativeTurnDegrees, double distanceMeters) {
        String distanceText = formatCompactDistance(distanceMeters);
        if (Float.isNaN(relativeTurnDegrees) || Float.isInfinite(relativeTurnDegrees)) {
            return "◎ 方向校准中 · 距 " + distanceText;
        }
        float wrappedTurn = wrapSignedTurnDegrees(relativeTurnDegrees);
        if (isAlignedWithTarget(wrappedTurn)) {
            return "↑ 正对机位 · 前方 " + distanceText;
        }
        if (Math.abs(wrappedTurn) >= BEHIND_THRESHOLD_DEGREES) {
            return "↓ 机位在身后 · 距 " + distanceText;
        }
        int roundedDegrees = Math.max(1, Math.round(Math.abs(wrappedTurn)));
        if (wrappedTurn > 0f) {
            return "↗ 右转 " + roundedDegrees + "° · 前方 " + distanceText;
        }
        return "↖ 左转 " + roundedDegrees + "° · 前方 " + distanceText;
    }

    /**
     * Classifies relative sun lighting for a shot looking along {@code targetBearingDegrees}.
     */
    @NonNull
    public static String formatLightingRelativeToTarget(
            double sunAzimuthDegrees,
            double targetBearingDegrees,
            double sunElevationDegrees
    ) {
        if (Double.isNaN(sunElevationDegrees) || Double.isInfinite(sunElevationDegrees)
                || sunElevationDegrees <= 0.0) {
            return "蓝调/夜景时段";
        }
        if (Double.isNaN(sunAzimuthDegrees) || Double.isInfinite(sunAzimuthDegrees)
                || Double.isNaN(targetBearingDegrees) || Double.isInfinite(targetBearingDegrees)) {
            return "侧光立体";
        }
        double sunNorm = normalizeDegrees360(sunAzimuthDegrees);
        double targetNorm = normalizeDegrees360(targetBearingDegrees);
        double separation = Math.abs(sunNorm - targetNorm);
        if (separation > 180.0) {
            separation = 360.0 - separation;
        }
        if (separation <= 45.0) {
            return "逆光剪影";
        }
        if (separation >= 135.0) {
            return "顺光通透";
        }
        return "侧光立体";
    }

    @NonNull
    private static String resolveTimeZoneId(double lat, double lng) {
        if (lat >= 24.0 && lat <= 46.0 && lng >= 128.0 && lng <= 146.0) {
            return "Asia/Tokyo";
        }
        if (lat >= 18.0 && lat <= 54.0 && lng >= 73.0 && lng <= 135.0) {
            return "Asia/Shanghai";
        }
        int offsetHours = (int) Math.round(lng / 15.0);
        if (offsetHours > 14) {
            offsetHours = 14;
        } else if (offsetHours < -12) {
            offsetHours = -12;
        }
        return offsetHours >= 0 ? ("GMT+" + offsetHours) : ("GMT" + offsetHours);
    }

    @NonNull
    private static SolarEphemeris computeEphemeris(long epochMillis) {
        double julianDay = (epochMillis / MILLIS_PER_DAY) + UNIX_EPOCH_JULIAN_DAY;
        double julianCentury = (julianDay - J2000_JULIAN_DAY) / DAYS_PER_JULIAN_CENTURY;

        double meanLongDeg = normalizeDegrees360(
                280.46646 + julianCentury * (36000.76983 + 0.0003032 * julianCentury)
        );
        double meanAnomalyDeg = 357.52911
                + julianCentury * (35999.05029 - 0.0001537 * julianCentury);
        double meanAnomalyRad = Math.toRadians(meanAnomalyDeg);

        double eccentricity = 0.016708634
                - julianCentury * (0.000042037 + 0.0000001267 * julianCentury);

        double equationOfCenterDeg = Math.sin(meanAnomalyRad)
                * (1.914602 - julianCentury * (0.004817 + 0.000014 * julianCentury))
                + Math.sin(2.0 * meanAnomalyRad) * (0.019993 - 0.000101 * julianCentury)
                + Math.sin(3.0 * meanAnomalyRad) * 0.000289;

        double trueLongDeg = meanLongDeg + equationOfCenterDeg;
        double omegaDeg = 125.04 - 1934.136 * julianCentury;
        double omegaRad = Math.toRadians(omegaDeg);
        double apparentLongDeg = trueLongDeg - 0.00569 - 0.00478 * Math.sin(omegaRad);
        double apparentLongRad = Math.toRadians(apparentLongDeg);

        double meanObliquityDeg = 23.0 + (26.0 + (21.448
                - julianCentury * (46.815 + julianCentury * (0.00059 - julianCentury * 0.001813))) / 60.0) / 60.0;
        double correctedObliquityDeg = meanObliquityDeg + 0.00256 * Math.cos(omegaRad);
        double obliquityRad = Math.toRadians(correctedObliquityDeg);

        double sinDecl = clamp(Math.sin(obliquityRad) * Math.sin(apparentLongRad), -1.0, 1.0);
        double declinationRad = Math.asin(sinDecl);

        double tanHalfObliquity = Math.tan(obliquityRad / 2.0);
        double varY = tanHalfObliquity * tanHalfObliquity;
        double twoMeanLongRad = 2.0 * Math.toRadians(meanLongDeg);

        double equationOfTimeRad = varY * Math.sin(twoMeanLongRad)
                - 2.0 * eccentricity * Math.sin(meanAnomalyRad)
                + 4.0 * eccentricity * varY * Math.sin(meanAnomalyRad) * Math.cos(twoMeanLongRad)
                - 0.5 * varY * varY * Math.sin(2.0 * twoMeanLongRad)
                - 1.25 * eccentricity * eccentricity * Math.sin(2.0 * meanAnomalyRad);
        double equationOfTimeMinutes = 4.0 * Math.toDegrees(equationOfTimeRad);

        return new SolarEphemeris(declinationRad, equationOfTimeMinutes);
    }

    private static double computeEventLocalMinutes(
            double lat,
            double lng,
            double tzOffsetMinutes,
            long localNoonEpochMillis,
            @NonNull SolarEphemeris noonEphemeris,
            double zenithDegrees,
            boolean rising
    ) {
        double firstPass = solveEventLocalMinutes(
                lat, lng, tzOffsetMinutes, noonEphemeris, zenithDegrees, rising
        );
        if (Double.isNaN(firstPass)) {
            return Double.NaN;
        }
        long refinedEpochMillis = localNoonEpochMillis + Math.round((firstPass - 720.0) * MILLIS_PER_MINUTE);
        SolarEphemeris refinedEphemeris = computeEphemeris(refinedEpochMillis);
        double secondPass = solveEventLocalMinutes(
                lat, lng, tzOffsetMinutes, refinedEphemeris, zenithDegrees, rising
        );
        return Double.isNaN(secondPass) ? firstPass : secondPass;
    }

    private static double solveEventLocalMinutes(
            double lat,
            double lng,
            double tzOffsetMinutes,
            @NonNull SolarEphemeris ephemeris,
            double zenithDegrees,
            boolean rising
    ) {
        double latRad = Math.toRadians(lat);
        double cosLat = Math.cos(latRad);
        double cosDecl = Math.cos(ephemeris.declinationRad);
        if (Math.abs(cosLat) < 1e-9 || Math.abs(cosDecl) < 1e-9) {
            return Double.NaN;
        }
        double cosHourAngle = (Math.cos(Math.toRadians(zenithDegrees)) / (cosLat * cosDecl))
                - Math.tan(latRad) * Math.tan(ephemeris.declinationRad);
        if (cosHourAngle < -1.0 || cosHourAngle > 1.0) {
            return Double.NaN;
        }
        double hourAngleDeg = Math.toDegrees(Math.acos(cosHourAngle));
        double solarNoonLocalMin = 720.0 - 4.0 * lng - ephemeris.equationOfTimeMinutes + tzOffsetMinutes;
        return rising
                ? (solarNoonLocalMin - 4.0 * hourAngleDeg)
                : (solarNoonLocalMin + 4.0 * hourAngleDeg);
    }

    private static double computeAtmosphericRefractionDegrees(double geometricElevationDeg) {
        if (geometricElevationDeg > 85.0) {
            return 0.0;
        }
        double refractionArcSeconds;
        if (geometricElevationDeg > 5.0) {
            double tanElev = Math.tan(Math.toRadians(geometricElevationDeg));
            refractionArcSeconds = (58.1 / tanElev)
                    - (0.07 / (tanElev * tanElev * tanElev))
                    + (0.000086 / (tanElev * tanElev * tanElev * tanElev * tanElev));
        } else if (geometricElevationDeg > -0.575) {
            refractionArcSeconds = 1735.0 + geometricElevationDeg * (
                    -518.2 + geometricElevationDeg * (
                            103.4 + geometricElevationDeg * (
                                    -12.79 + geometricElevationDeg * 0.711
                            )
                    )
            );
        } else {
            double tanElev = Math.tan(Math.toRadians(geometricElevationDeg));
            if (Math.abs(tanElev) < 1e-9) {
                return 0.0;
            }
            refractionArcSeconds = -20.772 / tanElev;
        }
        return refractionArcSeconds / 3600.0;
    }

    @NonNull
    private static String resolvePhaseLabel(
            double localMinutes,
            double solarNoonMin,
            double dawnBlueStartMin,
            double sunriseMin,
            double morningGoldenEndMin,
            double eveningGoldenStartMin,
            double sunsetMin,
            double blueHourEndMin,
            double currentElevation
    ) {
        boolean hasSunBounds = !Double.isNaN(sunriseMin) && !Double.isNaN(sunsetMin);
        if (hasSunBounds) {
            if (localMinutes >= sunriseMin && localMinutes <= sunsetMin) {
                boolean hasGoldenBounds = !Double.isNaN(morningGoldenEndMin)
                        && !Double.isNaN(eveningGoldenStartMin);
                if (hasGoldenBounds) {
                    if (localMinutes <= morningGoldenEndMin) {
                        return PHASE_MORNING_GOLDEN;
                    }
                    if (localMinutes >= eveningGoldenStartMin) {
                        return PHASE_EVENING_GOLDEN;
                    }
                    return PHASE_DAYLIGHT;
                }
                return localMinutes <= solarNoonMin ? PHASE_MORNING_GOLDEN : PHASE_EVENING_GOLDEN;
            }
            if (!Double.isNaN(dawnBlueStartMin)
                    && localMinutes >= dawnBlueStartMin
                    && localMinutes < sunriseMin) {
                return PHASE_BLUE_HOUR;
            }
            if (!Double.isNaN(blueHourEndMin)
                    && localMinutes > sunsetMin
                    && localMinutes <= blueHourEndMin) {
                return PHASE_BLUE_HOUR;
            }
            return PHASE_NIGHT;
        }

        // Polar day / polar night fallback based on live solar elevation.
        if (currentElevation > 6.0) {
            return PHASE_DAYLIGHT;
        }
        if (currentElevation >= -0.833) {
            return localMinutes <= solarNoonMin ? PHASE_MORNING_GOLDEN : PHASE_EVENING_GOLDEN;
        }
        if (currentElevation >= -6.0) {
            return PHASE_BLUE_HOUR;
        }
        return PHASE_NIGHT;
    }

    @NonNull
    private static String buildLightingAdvice(
            @NonNull String phaseLabel,
            @NonNull String sunCompass,
            int roundedElevation,
            double localMinutes,
            double morningGoldenEndMin,
            double eveningGoldenStartMin,
            double sunsetMin,
            double blueHourEndMin,
            @NonNull String sunriseLabel,
            @NonNull String morningGoldenEndLabel
    ) {
        if (PHASE_MORNING_GOLDEN.equals(phaseLabel)) {
            if (!Double.isNaN(morningGoldenEndMin) && morningGoldenEndMin > localMinutes) {
                int remain = Math.max(1, (int) Math.round(morningGoldenEndMin - localMinutes));
                return "✦ 正值晨间黄金时刻 · 柔光出片佳（剩余 " + formatMinutesDuration(remain) + "）";
            }
            return "✦ 正值晨间黄金时刻 · 柔光出片佳";
        }
        if (PHASE_EVENING_GOLDEN.equals(phaseLabel)) {
            if (!Double.isNaN(sunsetMin) && sunsetMin > localMinutes) {
                int remain = Math.max(1, (int) Math.round(sunsetMin - localMinutes));
                return "✦ 正值傍晚黄金时刻 · 柔光出片佳（剩余 " + formatMinutesDuration(remain) + "）";
            }
            return "✦ 正值傍晚黄金时刻 · 柔光出片佳";
        }
        if (PHASE_BLUE_HOUR.equals(phaseLabel)) {
            if (!Double.isNaN(blueHourEndMin) && blueHourEndMin > localMinutes) {
                int remain = Math.max(1, (int) Math.round(blueHourEndMin - localMinutes));
                return "✦ 正值蓝调时刻 · 暮色氛围佳（剩余 " + formatMinutesDuration(remain) + "）";
            }
            return "✦ 正值蓝调时刻 · 暮色氛围佳";
        }
        if (PHASE_DAYLIGHT.equals(phaseLabel)) {
            if (!Double.isNaN(eveningGoldenStartMin) && eveningGoldenStartMin > localMinutes) {
                int until = Math.max(1, (int) Math.round(eveningGoldenStartMin - localMinutes));
                return "☀ 太阳在" + sunCompass + "（仰角 " + roundedElevation
                        + "°）· 距傍晚黄金时刻 " + formatMinutesDuration(until);
            }
            return "☀ 太阳在" + sunCompass + "（仰角 " + roundedElevation + "°）· 日间光照充足";
        }
        if (isValidTimeLabel(sunriseLabel)) {
            if (isValidTimeLabel(morningGoldenEndLabel)) {
                return "☾ 星夜时段 · 日出 " + sunriseLabel + "（晨间黄金至 " + morningGoldenEndLabel + "）";
            }
            return "☾ 星夜时段 · 日出 " + sunriseLabel;
        }
        return "☾ 星夜时段 · 太阳位于地平线下（仰角 " + roundedElevation + "°）";
    }

    @NonNull
    private static String buildCompactBadgeText(
            @NonNull String phaseLabel,
            @NonNull String sunCompass,
            @NonNull String sunriseLabel,
            @NonNull String morningGoldenEndLabel,
            @NonNull String eveningGoldenStartLabel,
            @NonNull String sunsetLabel,
            @NonNull String blueHourEndLabel
    ) {
        if (PHASE_MORNING_GOLDEN.equals(phaseLabel)) {
            return "✦ 晨间黄金时刻 · " + sunCompass;
        }
        if (PHASE_EVENING_GOLDEN.equals(phaseLabel)) {
            return "✦ 傍晚黄金时刻 · " + sunCompass;
        }
        if (PHASE_BLUE_HOUR.equals(phaseLabel)) {
            if (isValidTimeLabel(blueHourEndLabel)) {
                return "✦ 蓝调时刻至 " + blueHourEndLabel + " · " + sunCompass;
            }
            return "✦ 蓝调时刻 · " + sunCompass;
        }
        if (PHASE_DAYLIGHT.equals(phaseLabel)) {
            if (isValidTimeLabel(eveningGoldenStartLabel) && isValidTimeLabel(sunsetLabel)) {
                return "☀ 黄金时刻 " + eveningGoldenStartLabel + "-" + sunsetLabel + " · " + sunCompass;
            }
            return "☀ 日间光照 · " + sunCompass;
        }
        if (isValidTimeLabel(sunriseLabel) && isValidTimeLabel(morningGoldenEndLabel)) {
            return "☾ 晨间黄金 " + sunriseLabel + "-" + morningGoldenEndLabel;
        }
        if (isValidTimeLabel(sunriseLabel)) {
            return "☾ 星夜时段 · 日出 " + sunriseLabel;
        }
        return "☾ 星夜时段";
    }

    @NonNull
    private static String formatMinutesOfDay(double minutes) {
        if (Double.isNaN(minutes) || Double.isInfinite(minutes)) {
            return INVALID_TIME_LABEL;
        }
        int totalMinutes = (int) Math.round(minutes);
        int wrapped = ((totalMinutes % 1440) + 1440) % 1440;
        int hours = wrapped / 60;
        int mins = wrapped % 60;
        return String.format(Locale.US, "%02d:%02d", hours, mins);
    }

    @NonNull
    private static String formatMinutesDuration(int minutes) {
        if (minutes < 60) {
            return minutes + " 分";
        }
        int hours = minutes / 60;
        int remain = minutes % 60;
        if (remain == 0) {
            return hours + " 小时";
        }
        return hours + " 小时 " + remain + " 分";
    }

    @NonNull
    private static String formatCompassDirection(double azimuthDegrees) {
        double normalized = normalizeDegrees360(azimuthDegrees);
        int rounded = ((int) Math.round(normalized)) % 360;
        if (rounded < 0) {
            rounded += 360;
        }
        int sectorIndex = ((int) Math.floor((rounded + 22.5) / 45.0)) % COMPASS_SECTORS.length;
        return COMPASS_SECTORS[sectorIndex] + " " + rounded + "°";
    }

    @NonNull
    private static String formatCompactDistance(double meters) {
        if (Double.isNaN(meters) || Double.isInfinite(meters)) {
            return "--";
        }
        double clampedMeters = Math.max(0.0, meters);
        if (clampedMeters < 10.0) {
            return "<10m";
        }
        if (clampedMeters < 1000.0) {
            long roundedMeters = Math.round(clampedMeters);
            if (roundedMeters >= 1000L) {
                return String.format(Locale.US, "%.1fkm", clampedMeters / 1000.0);
            }
            return roundedMeters + "m";
        }
        if (clampedMeters < 100_000.0) {
            return String.format(Locale.US, "%.1fkm", clampedMeters / 1000.0);
        }
        return Math.round(clampedMeters / 1000.0) + "km";
    }

    private static boolean isValidCoordinate(double lat, double lng) {
        if (Double.isNaN(lat) || Double.isInfinite(lat)
                || Double.isNaN(lng) || Double.isInfinite(lng)) {
            return false;
        }
        return lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0;
    }

    private static boolean isValidTimeLabel(@NonNull String label) {
        return !INVALID_TIME_LABEL.equals(label);
    }

    private static double normalizeDegrees360(double rawDegrees) {
        if (Double.isNaN(rawDegrees) || Double.isInfinite(rawDegrees)) {
            return 0.0;
        }
        double normalized = rawDegrees % 360.0;
        if (normalized < 0.0) {
            normalized += 360.0;
        }
        if (normalized >= 360.0 || Math.abs(normalized) < 1e-12) {
            return 0.0;
        }
        return normalized;
    }

    private static float wrapSignedTurnDegrees(double rawDelta) {
        if (Double.isNaN(rawDelta) || Double.isInfinite(rawDelta)) {
            return 0f;
        }
        double wrapped = rawDelta % 360.0;
        if (wrapped <= -180.0) {
            wrapped += 360.0;
        } else if (wrapped > 180.0) {
            wrapped -= 360.0;
        }
        float result = (float) wrapped;
        if (result == -180f) {
            return 180f;
        }
        if (Math.abs(result) < 1e-5f) {
            return 0f;
        }
        return result;
    }

    private static double positiveMod(double value, double modulus) {
        double result = value % modulus;
        if (result < 0.0) {
            result += modulus;
        }
        return result;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
