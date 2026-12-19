package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TravelDepartureHelperTest {

    private static final Gson GSON = new Gson();

    @Test
    public void progressMath_calculatesZeroPartialAllCompletedAndIgnoresStaleKeys() {
        MemoryStorage storage = new MemoryStorage();
        TravelDepartureHelper helper = new TravelDepartureHelper(storage);

        TourTravelAttractionResult s1 = stop(101, "镰仓高校前站", "镰仓市腰越", 35.3067, 139.5005);
        TourTravelAttractionResult s2 = stop(102, "稻村崎公园", "镰仓市稻村崎", 35.3036, 139.5245);
        TourTravelAttractionResult s3 = stop(103, "长谷寺", "镰仓市长谷", 35.3123, 139.5332);
        List<TourTravelAttractionResult> stops = Arrays.asList(s1, s2, s3);

        // 0 / 3
        TravelDepartureHelper.ProgressSummary p0 = helper.calculateProgress(7, stops);
        assertEquals(0, p0.completedCount);
        assertEquals(3, p0.totalCount);
        assertEquals(0, p0.progressPercent);
        assertFalse(p0.isAllCompleted);

        // Stale checked key that is no longer in stops should not count
        helper.setStopChecked(7, "id:999", true);
        TravelDepartureHelper.ProgressSummary pStale = helper.calculateProgress(7, stops);
        assertEquals(0, pStale.completedCount);
        assertEquals(0, pStale.progressPercent);
        assertFalse(pStale.isAllCompleted);

        // 1 / 3 -> 33%
        helper.toggleStopChecked(7, s1);
        TravelDepartureHelper.ProgressSummary p1 = helper.calculateProgress(7, stops);
        assertEquals(1, p1.completedCount);
        assertEquals(3, p1.totalCount);
        assertEquals(33, p1.progressPercent);
        assertFalse(p1.isAllCompleted);

        // 2 / 3 -> 67%
        helper.toggleStopChecked(7, s2);
        TravelDepartureHelper.ProgressSummary p2 = helper.calculateProgress(7, stops);
        assertEquals(2, p2.completedCount);
        assertEquals(3, p2.totalCount);
        assertEquals(67, p2.progressPercent);
        assertFalse(p2.isAllCompleted);

        // 3 / 3 -> 100%, all completed
        helper.toggleStopChecked(7, s3);
        TravelDepartureHelper.ProgressSummary p3 = helper.calculateProgress(7, stops);
        assertEquals(3, p3.completedCount);
        assertEquals(3, p3.totalCount);
        assertEquals(100, p3.progressPercent);
        assertTrue(p3.isAllCompleted);
    }

    @Test
    public void checkInToggling_persistsPerPlanAndSupportsStopsWithoutServerId() {
        MemoryStorage storage = new MemoryStorage();
        TravelDepartureHelper helper = new TravelDepartureHelper(storage);

        TourTravelAttractionResult idStop = stop(42, "丰乡小学校舍旧馆", "滋贺县丰乡町", 35.2031, 136.2335);
        TourTravelAttractionResult noIdStop = stop(0, "下北泽 SHELTER", "世田谷区北泽", 35.6616, 139.6666);

        assertFalse(helper.isStopChecked(1, idStop));
        assertTrue(helper.toggleStopChecked(1, idStop));
        assertTrue(helper.isStopChecked(1, idStop));
        // Plan 2 remains isolated
        assertFalse(helper.isStopChecked(2, idStop));

        // Toggle stop without server ID
        assertTrue(helper.toggleStopChecked(1, noIdStop));
        assertTrue(helper.isStopChecked(1, noIdStop));

        // Re-instantiate helper against same storage -> state persists
        TravelDepartureHelper reloaded = new TravelDepartureHelper(storage);
        assertTrue(reloaded.isStopChecked(1, idStop));
        assertTrue(reloaded.isStopChecked(1, noIdStop));

        // Toggle off -> returns false and removes state
        assertFalse(reloaded.toggleStopChecked(1, idStop));
        assertFalse(reloaded.isStopChecked(1, idStop));
        assertTrue(reloaded.isStopChecked(1, noIdStop));

        reloaded.clearCheckedStops(1);
        assertFalse(reloaded.isStopChecked(1, noIdStop));
    }

    @Test
    public void moveUpDown_clampsAtBoundariesPersistsAndResetsOrderCleanly() {
        MemoryStorage storage = new MemoryStorage();
        TravelDepartureHelper helper = new TravelDepartureHelper(storage);

        TourTravelAttractionResult a = stop(1, "第一站", "", 35.30, 139.48);
        TourTravelAttractionResult b = stop(2, "第二站", "", 35.31, 139.50);
        TourTravelAttractionResult c = stop(3, "第三站", "", 35.32, 139.53);
        List<TourTravelAttractionResult> initial = Arrays.asList(a, b, c);

        assertFalse(helper.hasCustomOrder(10));

        // Clamping at top boundary (index 0 moving up) -> no change, no custom order saved
        List<TourTravelAttractionResult> clampedTop = helper.moveStopUp(10, initial, 0);
        assertEquals(Arrays.asList(1, 2, 3), idsOf(clampedTop));
        assertFalse(helper.hasCustomOrder(10));

        // Clamping at bottom boundary (last index moving down) -> no change
        List<TourTravelAttractionResult> clampedBottom = helper.moveStopDown(10, initial, 2);
        assertEquals(Arrays.asList(1, 2, 3), idsOf(clampedBottom));
        assertFalse(helper.hasCustomOrder(10));

        // Move index 2 up -> [1, 3, 2]
        List<TourTravelAttractionResult> movedUp = helper.moveStopUp(10, initial, 2);
        assertEquals(Arrays.asList(1, 3, 2), idsOf(movedUp));
        assertTrue(helper.hasCustomOrder(10));

        // Move index 0 down -> [3, 1, 2]
        List<TourTravelAttractionResult> movedDown = helper.moveStopDown(10, movedUp, 0);
        assertEquals(Arrays.asList(3, 1, 2), idsOf(movedDown));

        // Applying saved order to refreshed server list preserves custom order and appends new stop
        TourTravelAttractionResult d = stop(4, "新增站", "", null, null);
        List<TourTravelAttractionResult> refreshedServer = Arrays.asList(a, b, c, d);
        List<TourTravelAttractionResult> restored = helper.applySavedOrder(10, refreshedServer);
        assertEquals(Arrays.asList(3, 1, 2, 4), idsOf(restored));

        // Pure moveStop clamps extreme deltas and out-of-range indices safely
        assertEquals(Arrays.asList(3, 1, 2), idsOf(TravelDepartureHelper.moveStop(movedDown, -1, 1)));
        assertEquals(Arrays.asList(3, 1, 2), idsOf(TravelDepartureHelper.moveStop(movedDown, 99, -1)));

        // Reset restores original server order
        helper.resetStopOrder(10);
        assertFalse(helper.hasCustomOrder(10));
        assertEquals(Arrays.asList(1, 2, 3, 4), idsOf(helper.applySavedOrder(10, refreshedServer)));
    }

    @Test
    public void sortStopsByNearestDistance_ordersByHaversineAndAppendsNonCoordinateStops() {
        // West-to-east Enoden corridor:
        // Enoshima (139.4803) -> KamakuraKokoMae (139.5005) -> Inamuragasaki (139.5245) -> Hase (139.5332)
        TourTravelAttractionResult enoshima = stop(1, "江之岛站", "藤泽市", 35.3110, 139.4803);
        TourTravelAttractionResult hase = stop(2, "长谷站", "镰仓市", 35.3112, 139.5332);
        TourTravelAttractionResult noCoordsA = stop(3, "未标注咖啡馆", "镰仓小町通", null, null);
        TourTravelAttractionResult kokoMae = stop(4, "镰仓高校前站", "镰仓市腰越", 35.3067, 139.5005);
        TourTravelAttractionResult zeroZeroInvalid = stop(5, "无效坐标点", "待补全", 0.0, 0.0);
        TourTravelAttractionResult inamura = stop(6, "稻村崎站", "镰仓市稻村崎", 35.3043, 139.5223);

        // Input scrambled: starts at Enoshima, jumps to Hase, mixes non-coord stops in middle
        List<TourTravelAttractionResult> scrambled = Arrays.asList(
                enoshima, hase, noCoordsA, kokoMae, zeroZeroInvalid, inamura
        );

        assertEquals(4, TravelDepartureHelper.countStopsWithCoordinates(scrambled));

        List<TourTravelAttractionResult> sorted =
                TravelDepartureHelper.sortStopsByNearestDistance(scrambled);

        // Expected nearest-neighbor sequence starting from Enoshima (first coord stop):
        // Enoshima -> KamakuraKokoMae -> Inamuragasaki -> Hase, then non-coord stops in original relative order
        assertEquals(Arrays.asList(1, 4, 6, 2, 3, 5), idsOf(sorted));

        // Explicit start anchor near Hase should start from Hase and walk westward:
        // Hase -> Inamuragasaki -> KamakuraKokoMae -> Enoshima, then non-coord stops
        List<TourTravelAttractionResult> sortedFromEast =
                TravelDepartureHelper.sortStopsByNearestDistance(scrambled, 35.3120, 139.5360);
        assertEquals(Arrays.asList(2, 6, 4, 1, 3, 5), idsOf(sortedFromEast));

        // Sanity-check Haversine distance (~1 degree latitude ~ 111.19 km)
        double oneDegLatMeters = TravelDepartureHelper.haversineMeters(35.0, 139.0, 36.0, 139.0);
        assertTrue(oneDegLatMeters > 110_000.0 && oneDegLatMeters < 112_500.0);
    }

    @Test
    public void sortStopsByNearestDistance_preservesOrderWhenFewerThanTwoHaveCoordinates() {
        MemoryStorage storage = new MemoryStorage();
        TravelDepartureHelper helper = new TravelDepartureHelper(storage);

        TourTravelAttractionResult noCoords1 = stop(1, "地点A", "", null, null);
        TourTravelAttractionResult onlyCoord = stop(2, "地点B", "", 35.6895, 139.6917);
        TourTravelAttractionResult noCoords2 = stop(3, "地点C", "", null, 139.7000);
        List<TourTravelAttractionResult> input = Arrays.asList(noCoords1, onlyCoord, noCoords2);

        assertEquals(1, TravelDepartureHelper.countStopsWithCoordinates(input));
        List<TourTravelAttractionResult> result = helper.sortAndSaveNearestOrder(5, input);

        assertEquals(Arrays.asList(1, 2, 3), idsOf(result));
        assertFalse(helper.hasCustomOrder(5));
    }

    @Test
    public void emptyNullAndCorruptedStorageSafety_neverThrows() {
        MemoryStorage storage = new MemoryStorage();
        storage.putString("checked_stops_plan_9", "{not-a-json-array");
        storage.putString("stop_order_plan_9", "corrupted!!!");
        TravelDepartureHelper helper = new TravelDepartureHelper(storage);

        assertTrue(helper.getCheckedStopKeys(9).isEmpty());
        assertTrue(helper.getSavedStopOrder(9).isEmpty());
        assertFalse(helper.hasCustomOrder(9));

        // Null / invalid plan IDs & keys
        assertFalse(helper.toggleStopChecked(0, "id:1"));
        assertFalse(helper.toggleStopChecked(-3, "id:1"));
        assertFalse(helper.toggleStopChecked(9, (String) null));
        assertFalse(helper.toggleStopChecked(9, "   "));
        assertFalse(helper.toggleStopChecked(9, (TourTravelAttractionResult) null));
        assertEquals("", TravelDepartureHelper.buildStopKey(null));

        // Null & empty stop lists
        TravelDepartureHelper.ProgressSummary nullProgress = helper.calculateProgress(9, null);
        assertEquals(0, nullProgress.completedCount);
        assertEquals(0, nullProgress.totalCount);
        assertEquals(0, nullProgress.progressPercent);
        assertFalse(nullProgress.isAllCompleted);

        TravelDepartureHelper.ProgressSummary emptyProgress = helper.calculateProgress(9, Collections.emptyList());
        assertEquals(0, emptyProgress.totalCount);
        assertFalse(emptyProgress.isAllCompleted);

        assertTrue(TravelDepartureHelper.sortStopsByNearestDistance(null).isEmpty());
        assertTrue(TravelDepartureHelper.sortStopsByNearestDistance(Collections.emptyList()).isEmpty());
        assertTrue(TravelDepartureHelper.moveStop(null, 0, 1).isEmpty());
        assertEquals(0, TravelDepartureHelper.countStopsWithCoordinates(null));

        // List containing null entries is filtered cleanly
        TourTravelAttractionResult valid = stop(88, "宇治桥", "京都府宇治市", 34.8926, 135.8068);
        List<TourTravelAttractionResult> withNulls = Arrays.asList(null, valid, null);
        assertEquals(Collections.singletonList(88), idsOf(helper.applySavedOrder(9, withNulls)));
        assertEquals(1, helper.calculateProgress(9, withNulls).totalCount);

        // Out-of-range coordinates rejected
        TourTravelAttractionResult outOfRange = stop(89, "越界坐标", "", 95.0, 139.0);
        assertFalse(TravelDepartureHelper.hasValidCoordinates(outOfRange));
        assertFalse(TravelDepartureHelper.isValidCoordinatePair(Double.NaN, 139.0));
        assertFalse(TravelDepartureHelper.isValidCoordinatePair(35.0, Double.POSITIVE_INFINITY));
    }

    private static TourTravelAttractionResult stop(
            int id,
            @Nullable String name,
            @Nullable String address,
            @Nullable Double lat,
            @Nullable Double lng
    ) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        if (name != null) {
            json.addProperty("attraction_name", name);
        }
        if (address != null) {
            json.addProperty("address", address);
        }
        if (lat != null) {
            json.addProperty("latitude", lat);
        }
        if (lng != null) {
            json.addProperty("longitude", lng);
        }
        return GSON.fromJson(json, TourTravelAttractionResult.class);
    }

    private static List<Integer> idsOf(List<TourTravelAttractionResult> stops) {
        Integer[] ids = new Integer[stops.size()];
        for (int i = 0; i < stops.size(); i++) {
            ids[i] = stops.get(i).getId();
        }
        return Arrays.asList(ids);
    }

    private static final class MemoryStorage implements TravelDepartureHelper.Storage {
        private final Map<String, String> values = new HashMap<>();

        @Override
        @Nullable
        public String getString(@NonNull String key) {
            return values.get(key);
        }

        @Override
        public void putString(@NonNull String key, @Nullable String value) {
            values.put(key, value == null ? "" : value);
        }

        @Override
        public void remove(@NonNull String key) {
            values.remove(key);
        }
    }
}
