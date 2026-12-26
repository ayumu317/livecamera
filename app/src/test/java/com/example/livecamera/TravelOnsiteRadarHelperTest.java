package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TravelOnsiteRadarHelperTest {

    private static final Gson GSON = new Gson();

    @Test
    public void evaluate_detectsArrivalWithin150MetersAndBuildsArrivedBanner() {
        // Kamakura Koko-Mae Station crossing
        TourTravelAttractionResult stopNear = stop(1, "镰仓高校前站", 35.3067, 139.5005);
        // ~1.8 km away
        TourTravelAttractionResult stopFar = stop(2, "稻村崎公园", 35.3036, 139.5245);
        List<TourTravelAttractionResult> stops = Arrays.asList(stopNear, stopFar);

        // ~60m north of Kamakura Koko-Mae Station
        double userLat = 35.30724;
        double userLng = 139.5005;

        TravelOnsiteRadarHelper.RadarSnapshot snapshot = TravelOnsiteRadarHelper.evaluate(
                userLat,
                userLng,
                stops,
                Collections.emptySet(),
                1700000000000L
        );

        assertNotNull(snapshot);
        assertTrue(snapshot.hasArrivalMatch);
        assertNotNull(snapshot.nearestUncheckedStop);
        assertEquals(1, snapshot.nearestUncheckedStop.getId());
        assertTrue(snapshot.nearestUncheckedMeters <= TravelOnsiteRadarHelper.ARRIVAL_RADIUS_METERS);
        assertTrue(snapshot.nearestUncheckedMeters > 40.0 && snapshot.nearestUncheckedMeters < 80.0);
        assertEquals(2, snapshot.distancesByKey.size());

        TravelOnsiteRadarHelper.StopDistance nearDist =
                snapshot.distancesByKey.get(TravelDepartureHelper.buildStopKey(stopNear));
        assertNotNull(nearDist);
        assertTrue(nearDist.withinArrivalRadius);
        assertFalse(nearDist.checked);
        assertEquals("镰仓高校前站", nearDist.stopName);

        TravelOnsiteRadarHelper.StopDistance farDist =
                snapshot.distancesByKey.get(TravelDepartureHelper.buildStopKey(stopFar));
        assertNotNull(farDist);
        assertFalse(farDist.withinArrivalRadius);
        assertFalse(farDist.checked);

        assertEquals("✦ 已抵达「镰仓高校前站」附近", TravelOnsiteRadarHelper.buildBannerTitle(snapshot));
        assertEquals(
                nearDist.formattedBadge + " · 可直接叠影拍同款或立即打卡",
                TravelOnsiteRadarHelper.buildBannerSubtitle(snapshot)
        );
    }

    @Test
    public void evaluate_skipsCheckedStopsAndAdvancesToNextUncheckedStop() {
        TourTravelAttractionResult stopNearChecked = stop(10, "江之岛站", 35.3110, 139.4803);
        TourTravelAttractionResult stopNextUnchecked = stop(11, "镰仓高校前站", 35.3067, 139.5005);
        List<TourTravelAttractionResult> stops = Arrays.asList(stopNearChecked, stopNextUnchecked);

        Set<String> checkedKeys = new HashSet<>();
        checkedKeys.add(TravelDepartureHelper.buildStopKey(stopNearChecked));

        // User is standing right at the already-checked Enoshima station (~20m away)
        TravelOnsiteRadarHelper.RadarSnapshot snapshot = TravelOnsiteRadarHelper.evaluate(
                35.31118,
                139.4803,
                stops,
                checkedKeys,
                1700000001000L
        );

        assertNotNull(snapshot);
        assertFalse(snapshot.hasArrivalMatch);
        assertNotNull(snapshot.nearestUncheckedStop);
        assertEquals(11, snapshot.nearestUncheckedStop.getId());
        assertNotNull(snapshot.nearestAnyStop);
        assertEquals(10, snapshot.nearestAnyStop.getId());

        TravelOnsiteRadarHelper.StopDistance checkedDist =
                snapshot.distancesByKey.get(TravelDepartureHelper.buildStopKey(stopNearChecked));
        assertNotNull(checkedDist);
        assertTrue(checkedDist.checked);
        assertTrue(checkedDist.withinArrivalRadius);

        assertEquals("近点雷达追踪中 · 最近未打卡", TravelOnsiteRadarHelper.buildBannerTitle(snapshot));
        String expectedBadge = TravelOnsiteRadarHelper.formatDistanceBadge(snapshot.nearestUncheckedMeters);
        assertEquals(
                "镰仓高校前站（" + expectedBadge + "）",
                TravelOnsiteRadarHelper.buildBannerSubtitle(snapshot)
        );
    }

    @Test
    public void evaluate_allStopsCheckedFallsBackToNearestAnyStop() {
        TourTravelAttractionResult s1 = stop(21, "长谷寺", 35.3123, 139.5332);
        TourTravelAttractionResult s2 = stop(22, "鹤冈八幡宫", 35.3260, 139.5564);
        List<TourTravelAttractionResult> stops = Arrays.asList(s1, s2);

        Set<String> checkedKeys = new HashSet<>(Arrays.asList(
                TravelDepartureHelper.buildStopKey(s1),
                TravelDepartureHelper.buildStopKey(s2)
        ));

        // User near Hasedera (~110m away)
        TravelOnsiteRadarHelper.RadarSnapshot snapshot = TravelOnsiteRadarHelper.evaluate(
                35.3133,
                139.5332,
                stops,
                checkedKeys,
                1700000002000L
        );

        assertNotNull(snapshot);
        assertFalse(snapshot.hasArrivalMatch);
        assertNull(snapshot.nearestUncheckedStop);
        assertTrue(Double.isInfinite(snapshot.nearestUncheckedMeters));
        assertNotNull(snapshot.nearestAnyStop);
        assertEquals(21, snapshot.nearestAnyStop.getId());

        assertEquals("本路线已全部打卡完成", TravelOnsiteRadarHelper.buildBannerTitle(snapshot));
        String expectedBadge = TravelOnsiteRadarHelper.formatDistanceBadge(snapshot.nearestAnyMeters);
        assertEquals(
                "最近站点：长谷寺（" + expectedBadge + "）",
                TravelOnsiteRadarHelper.buildBannerSubtitle(snapshot)
        );
    }

    @Test
    public void evaluate_handlesMissingCoordinateStopsGracefully() {
        TourTravelAttractionResult noCoords = stop(31, "无坐标咖啡店", null, null);
        TourTravelAttractionResult zeroCoords = stop(32, "零坐标地点", 0.0, 0.0);
        TourTravelAttractionResult validStop = stop(33, "秋叶原站", 35.6984, 139.7731);

        // Mix of invalid and valid stops -> only validStop is tracked
        TravelOnsiteRadarHelper.RadarSnapshot mixed = TravelOnsiteRadarHelper.evaluate(
                35.6990,
                139.7731,
                Arrays.asList(noCoords, zeroCoords, validStop),
                Collections.emptySet(),
                1700000003000L
        );
        assertNotNull(mixed);
        assertEquals(1, mixed.distancesByKey.size());
        assertTrue(mixed.hasArrivalMatch);
        assertEquals(33, mixed.nearestUncheckedStop.getId());

        // Only stops without coordinates -> standby banner
        TravelOnsiteRadarHelper.RadarSnapshot noneValid = TravelOnsiteRadarHelper.evaluate(
                35.6990,
                139.7731,
                Arrays.asList(noCoords, zeroCoords),
                Collections.emptySet(),
                1700000004000L
        );
        assertNotNull(noneValid);
        assertTrue(noneValid.distancesByKey.isEmpty());
        assertFalse(noneValid.hasArrivalMatch);
        assertNull(noneValid.nearestUncheckedStop);
        assertNull(noneValid.nearestAnyStop);
        assertEquals("近点雷达待命", TravelOnsiteRadarHelper.buildBannerTitle(noneValid));
        assertEquals("当前路线站点暂无经纬度坐标", TravelOnsiteRadarHelper.buildBannerSubtitle(noneValid));
    }

    @Test
    public void evaluate_returnsNullForInvalidUserCoordinates() {
        List<TourTravelAttractionResult> stops = Collections.singletonList(
                stop(41, "涉谷站", 35.6580, 139.7016)
        );

        assertNull(TravelOnsiteRadarHelper.evaluate(0.0, 0.0, stops, null, 1L));
        assertNull(TravelOnsiteRadarHelper.evaluate(Double.NaN, 139.7, stops, null, 1L));
        assertNull(TravelOnsiteRadarHelper.evaluate(35.6, Double.POSITIVE_INFINITY, stops, null, 1L));
        assertNull(TravelOnsiteRadarHelper.evaluate(95.0, 139.7, stops, null, 1L));
        assertNull(TravelOnsiteRadarHelper.evaluate(35.6, -181.0, stops, null, 1L));
    }

    @Test
    public void formatDistanceBadge_coversAllRangesAccurately() {
        assertEquals("距你 <10m", TravelOnsiteRadarHelper.formatDistanceBadge(0.0));
        assertEquals("距你 <10m", TravelOnsiteRadarHelper.formatDistanceBadge(4.2));
        assertEquals("距你 <10m", TravelOnsiteRadarHelper.formatDistanceBadge(9.9));
        assertEquals("距你 10m", TravelOnsiteRadarHelper.formatDistanceBadge(10.0));
        assertEquals("距你 120m", TravelOnsiteRadarHelper.formatDistanceBadge(120.4));
        assertEquals("距你 999m", TravelOnsiteRadarHelper.formatDistanceBadge(999.4));
        assertEquals("距你 1.0km", TravelOnsiteRadarHelper.formatDistanceBadge(1000.0));
        assertEquals("距你 2.4km", TravelOnsiteRadarHelper.formatDistanceBadge(2350.0));
        assertEquals("距你 99.9km", TravelOnsiteRadarHelper.formatDistanceBadge(99_940.0));
        assertEquals("距你 100km", TravelOnsiteRadarHelper.formatDistanceBadge(100_000.0));
        assertEquals("距你 256km", TravelOnsiteRadarHelper.formatDistanceBadge(256_400.0));
    }

    private static TourTravelAttractionResult stop(
            int id,
            String name,
            @Nullable Double lat,
            @Nullable Double lng
    ) {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", id);
        obj.addProperty("plan_id", 1);
        obj.addProperty("attraction_name", name);
        obj.addProperty("address", "");
        obj.addProperty("description", "");
        obj.addProperty("sort_order", id);
        if (lat != null) {
            obj.addProperty("latitude", lat);
        }
        if (lng != null) {
            obj.addProperty("longitude", lng);
        }
        return GSON.fromJson(obj, TourTravelAttractionResult.class);
    }
}
