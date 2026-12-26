package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure, JVM-testable helper for Departure Mode Foreground-Only Onsite Radar:
 * computes live distances to route stops, formats compact distance badges,
 * detects <150m arrival matches on unchecked stops, and generates banner copy.
 */
public final class TravelOnsiteRadarHelper {

    public static final double ARRIVAL_RADIUS_METERS = 150.0;

    private TravelOnsiteRadarHelper() {
    }

    public static final class StopDistance {
        @NonNull
        public final String stopKey;
        @NonNull
        public final String stopName;
        public final double distanceMeters;
        @NonNull
        public final String formattedBadge;
        public final boolean checked;
        public final boolean withinArrivalRadius;

        public StopDistance(
                @NonNull String stopKey,
                @NonNull String stopName,
                double distanceMeters,
                @NonNull String formattedBadge,
                boolean checked,
                boolean withinArrivalRadius
        ) {
            this.stopKey = stopKey;
            this.stopName = stopName;
            this.distanceMeters = distanceMeters;
            this.formattedBadge = formattedBadge;
            this.checked = checked;
            this.withinArrivalRadius = withinArrivalRadius;
        }
    }

    public static final class RadarSnapshot {
        public final double userLatitude;
        public final double userLongitude;
        public final long capturedAtMs;
        @NonNull
        public final Map<String, StopDistance> distancesByKey;
        @Nullable
        public final TourTravelAttractionResult nearestUncheckedStop;
        public final double nearestUncheckedMeters;
        public final boolean hasArrivalMatch;
        @Nullable
        public final TourTravelAttractionResult nearestAnyStop;
        public final double nearestAnyMeters;

        public RadarSnapshot(
                double userLatitude,
                double userLongitude,
                long capturedAtMs,
                @NonNull Map<String, StopDistance> distancesByKey,
                @Nullable TourTravelAttractionResult nearestUncheckedStop,
                double nearestUncheckedMeters,
                boolean hasArrivalMatch,
                @Nullable TourTravelAttractionResult nearestAnyStop,
                double nearestAnyMeters
        ) {
            this.userLatitude = userLatitude;
            this.userLongitude = userLongitude;
            this.capturedAtMs = capturedAtMs;
            this.distancesByKey = Collections.unmodifiableMap(new LinkedHashMap<>(distancesByKey));
            this.nearestUncheckedStop = nearestUncheckedStop;
            this.nearestUncheckedMeters = nearestUncheckedMeters;
            this.hasArrivalMatch = hasArrivalMatch;
            this.nearestAnyStop = nearestAnyStop;
            this.nearestAnyMeters = nearestAnyMeters;
        }
    }

    @Nullable
    public static RadarSnapshot evaluate(
            double userLat,
            double userLng,
            @Nullable List<TourTravelAttractionResult> stops,
            @Nullable Set<String> checkedKeys,
            long capturedAtMs
    ) {
        if (!TravelDepartureHelper.isValidCoordinatePair(userLat, userLng)) {
            return null;
        }

        Map<String, StopDistance> distancesByKey = new LinkedHashMap<>();
        TourTravelAttractionResult nearestUncheckedStop = null;
        double nearestUncheckedMeters = Double.POSITIVE_INFINITY;
        TourTravelAttractionResult nearestAnyStop = null;
        double nearestAnyMeters = Double.POSITIVE_INFINITY;

        if (stops != null) {
            for (TourTravelAttractionResult stop : stops) {
                if (stop == null || !TravelDepartureHelper.hasValidCoordinates(stop)) {
                    continue;
                }
                String stopKey = TravelDepartureHelper.buildStopKey(stop);
                String stopName = normalizeStopName(stop);
                double distanceMeters = TravelDepartureHelper.haversineMeters(
                        userLat,
                        userLng,
                        stop.getLatitude(),
                        stop.getLongitude()
                );
                boolean checked = checkedKeys != null && !stopKey.isEmpty() && checkedKeys.contains(stopKey);
                boolean withinArrivalRadius = distanceMeters <= ARRIVAL_RADIUS_METERS;
                String formattedBadge = formatDistanceBadge(distanceMeters);

                if (!stopKey.isEmpty()) {
                    distancesByKey.put(
                            stopKey,
                            new StopDistance(
                                    stopKey,
                                    stopName,
                                    distanceMeters,
                                    formattedBadge,
                                    checked,
                                    withinArrivalRadius
                            )
                    );
                }

                if (distanceMeters < nearestAnyMeters) {
                    nearestAnyMeters = distanceMeters;
                    nearestAnyStop = stop;
                }
                if (!checked && distanceMeters < nearestUncheckedMeters) {
                    nearestUncheckedMeters = distanceMeters;
                    nearestUncheckedStop = stop;
                }
            }
        }

        boolean hasArrivalMatch = nearestUncheckedStop != null
                && nearestUncheckedMeters <= ARRIVAL_RADIUS_METERS;

        return new RadarSnapshot(
                userLat,
                userLng,
                capturedAtMs,
                distancesByKey,
                nearestUncheckedStop,
                nearestUncheckedMeters,
                hasArrivalMatch,
                nearestAnyStop,
                nearestAnyMeters
        );
    }

    @NonNull
    public static String formatDistanceBadge(double meters) {
        if (Double.isNaN(meters) || Double.isInfinite(meters)) {
            return "距你 --";
        }
        double clampedMeters = Math.max(0.0, meters);
        if (clampedMeters < 10.0) {
            return "距你 <10m";
        }
        if (clampedMeters < 1000.0) {
            long roundedMeters = Math.round(clampedMeters);
            if (roundedMeters >= 1000L) {
                return String.format(Locale.US, "距你 %.1fkm", clampedMeters / 1000.0);
            }
            return "距你 " + roundedMeters + "m";
        }
        if (clampedMeters < 100_000.0) {
            return String.format(Locale.US, "距你 %.1fkm", clampedMeters / 1000.0);
        }
        return "距你 " + Math.round(clampedMeters / 1000.0) + "km";
    }

    @NonNull
    public static String buildBannerTitle(@Nullable RadarSnapshot snapshot) {
        if (snapshot == null) {
            return "近点雷达待命";
        }
        if (snapshot.hasArrivalMatch && snapshot.nearestUncheckedStop != null) {
            return "✦ 已抵达「" + normalizeStopName(snapshot.nearestUncheckedStop) + "」附近";
        }
        if (snapshot.nearestUncheckedStop != null) {
            return "近点雷达追踪中 · 最近未打卡";
        }
        if (snapshot.nearestAnyStop != null) {
            return "本路线已全部打卡完成";
        }
        return "近点雷达待命";
    }

    @NonNull
    public static String buildBannerSubtitle(@Nullable RadarSnapshot snapshot) {
        if (snapshot == null) {
            return "当前路线站点暂无经纬度坐标";
        }
        if (snapshot.hasArrivalMatch && snapshot.nearestUncheckedStop != null) {
            String badge = formatDistanceBadge(snapshot.nearestUncheckedMeters);
            return badge + " · 可直接叠影拍同款或立即打卡";
        }
        if (snapshot.nearestUncheckedStop != null) {
            String name = normalizeStopName(snapshot.nearestUncheckedStop);
            String badge = formatDistanceBadge(snapshot.nearestUncheckedMeters);
            return name + "（" + badge + "）";
        }
        if (snapshot.nearestAnyStop != null) {
            String name = normalizeStopName(snapshot.nearestAnyStop);
            String badge = formatDistanceBadge(snapshot.nearestAnyMeters);
            return "最近站点：" + name + "（" + badge + "）";
        }
        return "当前路线站点暂无经纬度坐标";
    }

    @NonNull
    private static String normalizeStopName(@Nullable TourTravelAttractionResult stop) {
        if (stop == null || stop.getAttractionName() == null) {
            return "未命名站点";
        }
        String trimmed = stop.getAttractionName().trim();
        return trimmed.isEmpty() ? "未命名站点" : trimmed;
    }
}
