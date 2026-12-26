package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.livecamera.RouteTopologyHelper.MapViewport;
import com.example.livecamera.RouteTopologyHelper.PositionedNode;
import com.example.livecamera.RouteTopologyHelper.TopologyModel;
import com.example.livecamera.RouteTopologyHelper.TopologyStop;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RouteTopologyHelperTest {

    @Test
    public void buildModel_nullAndEmptyLists_returnSafeEmptyModel() {
        TopologyModel nullModel = RouteTopologyHelper.buildModel(null);
        assertTrue(nullModel.isEmpty());
        assertEquals(0, nullModel.nodes.size());
        assertFalse(nullModel.isGeographic);
        assertEquals(0.0, nullModel.totalRouteKm, 0.0001);
        assertEquals(0, nullModel.completedCount);
        assertEquals(0, nullModel.totalCount);
        assertEquals("足迹脉络", nullModel.modeBadgeText);
        assertEquals("共 0 站", nullModel.spanBadgeText);

        TopologyModel emptyModel = RouteTopologyHelper.buildModel(Collections.emptyList());
        assertTrue(emptyModel.isEmpty());
        assertEquals("共 0 站", emptyModel.spanBadgeText);

        List<TopologyStop> onlyNulls = new ArrayList<>();
        onlyNulls.add(null);
        onlyNulls.add(null);
        TopologyModel nullItemsModel = RouteTopologyHelper.buildModel(onlyNulls);
        assertTrue(nullItemsModel.isEmpty());
        assertEquals(0, nullItemsModel.totalCount);
    }

    @Test
    public void buildModel_geographicProjection_preservesOrientationAspectAndKmSpan() {
        // Shinjuku (NW) -> Shibuya (SW) -> Tokyo Tower (Center) -> Odaiba (SE)
        List<TopologyStop> tokyoStops = Arrays.asList(
                new TopologyStop("s1", "新宿须贺神社", "你的名字", 35.6873, 139.7235, true, true, 1000L),
                new TopologyStop("s2", "涩谷十字路口", "咒术回战", 35.6595, 139.7005, true, true, 2000L),
                new TopologyStop("s3", "东京铁塔展望台", "魔卡少女樱", 35.6586, 139.7454, true, false, 3000L),
                new TopologyStop("s4", "台场海滨公园", "LoveLive!", 35.6251, 139.7755, true, false, 4000L)
        );

        TopologyModel model = RouteTopologyHelper.buildModel(tokyoStops);

        assertFalse(model.isEmpty());
        assertTrue(model.isGeographic);
        assertEquals(4, model.totalCount);
        assertEquals(2, model.completedCount);
        assertEquals(4, model.nodes.size());
        assertEquals("地理拓扑", model.modeBadgeText);
        assertTrue("Expected > 10 km route, got " + model.totalRouteKm, model.totalRouteKm > 10.0);
        assertTrue(
                "Expected 全程 X.X km badge, got " + model.spanBadgeText,
                model.spanBadgeText.startsWith("全程 ") && model.spanBadgeText.endsWith(" km")
        );

        PositionedNode shinjuku = model.nodes.get(0);
        PositionedNode shibuya = model.nodes.get(1);
        PositionedNode tokyoTower = model.nodes.get(2);
        PositionedNode odaiba = model.nodes.get(3);

        // Shibuya is westmost (smallest normX), Odaiba is eastmost (largest normX)
        assertTrue(shibuya.normX < shinjuku.normX);
        assertTrue(shinjuku.normX < tokyoTower.normX);
        assertTrue(tokyoTower.normX < odaiba.normX);

        // Shinjuku is northmost (smallest normY), Odaiba is southmost (largest normY)
        assertTrue(shinjuku.normY < shibuya.normY);
        assertTrue(tokyoTower.normY < odaiba.normY);

        for (PositionedNode node : model.nodes) {
            assertTrue(node.normX >= 0.13f - 1e-4f && node.normX <= 0.87f + 1e-4f);
            assertTrue(node.normY >= 0.20f - 1e-4f && node.normY <= 0.80f + 1e-4f);
        }

        // Sub-kilometer route (~333m) formats spanBadgeText in meters ("跨度 XXX m")
        List<TopologyStop> shortWalk = Arrays.asList(
                new TopologyStop("w1", "镰仓高校前站", "站台", 35.3067, 139.5005, true, true, 1000L),
                new TopologyStop("w2", "海岸踏切路口", "路口", 35.3067, 139.5045, true, true, 2000L)
        );
        TopologyModel shortModel = RouteTopologyHelper.buildModel(shortWalk);
        assertTrue(shortModel.isGeographic);
        assertTrue(shortModel.totalRouteKm > 0.05 && shortModel.totalRouteKm < 1.0);
        assertTrue(
                "Expected 跨度 XXX m badge, got " + shortModel.spanBadgeText,
                shortModel.spanBadgeText.startsWith("跨度 ") && shortModel.spanBadgeText.endsWith(" m")
        );
    }

    @Test
    public void buildModel_serpentineFallback_whenNoCoordsOrClusterUnder35Meters() {
        List<TopologyStop> unlocatedStops = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            unlocatedStops.add(new TopologyStop(
                    "u" + i,
                    "圣地第" + i + "站",
                    "无定位",
                    0.0,
                    0.0,
                    false,
                    i <= 3,
                    i * 1000L
            ));
        }

        TopologyModel serpModel = RouteTopologyHelper.buildModel(unlocatedStops);
        assertFalse(serpModel.isGeographic);
        assertEquals(0.0, serpModel.totalRouteKm, 0.0001);
        assertEquals(7, serpModel.totalCount);
        assertEquals(3, serpModel.completedCount);
        assertEquals("足迹脉络", serpModel.modeBadgeText);
        assertEquals("共 7 站", serpModel.spanBadgeText);
        assertEquals(7, serpModel.nodes.size());

        // Row 0 (indices 0..3) runs left-to-right
        assertTrue(serpModel.nodes.get(0).normX < serpModel.nodes.get(1).normX);
        assertTrue(serpModel.nodes.get(1).normX < serpModel.nodes.get(2).normX);
        assertTrue(serpModel.nodes.get(2).normX < serpModel.nodes.get(3).normX);

        // Row 1 (indices 4..6) runs right-to-left below Row 0
        assertTrue(serpModel.nodes.get(4).normY > serpModel.nodes.get(3).normY);
        assertEquals(serpModel.nodes.get(3).normX, serpModel.nodes.get(4).normX, 1e-4f);
        assertTrue(serpModel.nodes.get(4).normX > serpModel.nodes.get(5).normX);
        assertTrue(serpModel.nodes.get(5).normX > serpModel.nodes.get(6).normX);

        for (PositionedNode node : serpModel.nodes) {
            assertTrue(node.normX >= 0.14f - 1e-4f && node.normX <= 0.86f + 1e-4f);
            assertTrue(node.normY >= 0.22f - 1e-4f && node.normY <= 0.78f + 1e-4f);
        }

        // Micro-cluster (< 35m bounding box, ~11m apart) also falls back to serpentine mode
        List<TopologyStop> tinyCluster = Arrays.asList(
                new TopologyStop("c1", "店内一楼", "下北泽", 35.66120, 139.66810, true, true, 100L),
                new TopologyStop("c2", "店内地下", "下北泽", 35.66128, 139.66815, true, false, 200L)
        );
        TopologyModel clusterModel = RouteTopologyHelper.buildModel(tinyCluster);
        assertFalse(clusterModel.isGeographic);
        assertEquals("足迹脉络", clusterModel.modeBadgeText);
        assertEquals("共 2 站", clusterModel.spanBadgeText);
    }

    @Test
    public void buildModel_aboveMaxDisplayNodes_samplesEvenlyPreservingFirstAndLast() {
        List<TopologyStop> twentyFiveStops = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            twentyFiveStops.add(new TopologyStop(
                    "stop-" + i,
                    "宇治巡礼点位" + i,
                    "吹响吧！上低音号",
                    34.8890 + i * 0.0020,
                    135.8000 + (i % 3) * 0.0015,
                    true,
                    i % 2 == 1, // 13 odd-numbered stops completed
                    i * 60_000L
            ));
        }

        TopologyModel model = RouteTopologyHelper.buildModel(twentyFiveStops);

        assertEquals(25, model.totalCount);
        assertEquals(13, model.completedCount);
        assertEquals(RouteTopologyHelper.MAX_DISPLAY_NODES, model.nodes.size());
        assertTrue(model.isGeographic);

        PositionedNode first = model.nodes.get(0);
        PositionedNode last = model.nodes.get(model.nodes.size() - 1);
        assertEquals(0, first.index);
        assertEquals(1, first.displayNumber);
        assertEquals("stop-1", first.stop.id);

        assertEquals(15, last.index);
        assertEquals(25, last.displayNumber);
        assertEquals("stop-25", last.stop.id);

        for (int i = 1; i < model.nodes.size(); i++) {
            assertEquals(i, model.nodes.get(i).index);
            assertTrue(model.nodes.get(i).displayNumber > model.nodes.get(i - 1).displayNumber);
        }
    }

    @Test
    public void buildModel_mixedCoordinates_interpolatesUnpositionedStopsLinearly() {
        List<TopologyStop> mixedStops = Arrays.asList(
                new TopologyStop("m0", "起点无坐标", "", 0.0, 0.0, false, true, 100L),
                new TopologyStop("m1", "东京站丸之内", "", 35.6812, 139.7671, true, true, 200L),
                new TopologyStop("m2", "中途手帐记录A", "", 0.0, 0.0, false, true, 300L),
                new TopologyStop("m3", "中途手帐记录B", "", 0.0, 0.0, false, false, 400L),
                new TopologyStop("m4", "秋叶原电器街口", "", 35.6984, 139.7731, true, false, 500L),
                new TopologyStop("m5", "终点无坐标", "", 0.0, 0.0, false, false, 600L)
        );

        TopologyModel model = RouteTopologyHelper.buildModel(mixedStops);
        assertTrue(model.isGeographic);
        assertEquals(6, model.nodes.size());

        PositionedNode anchorA = model.nodes.get(1);
        PositionedNode mid1 = model.nodes.get(2);
        PositionedNode mid2 = model.nodes.get(3);
        PositionedNode anchorB = model.nodes.get(4);

        float expectedMid1X = anchorA.normX + (anchorB.normX - anchorA.normX) / 3f;
        float expectedMid1Y = anchorA.normY + (anchorB.normY - anchorA.normY) / 3f;
        float expectedMid2X = anchorA.normX + 2f * (anchorB.normX - anchorA.normX) / 3f;
        float expectedMid2Y = anchorA.normY + 2f * (anchorB.normY - anchorA.normY) / 3f;

        assertEquals(expectedMid1X, mid1.normX, 1e-4f);
        assertEquals(expectedMid1Y, mid1.normY, 1e-4f);
        assertEquals(expectedMid2X, mid2.normX, 1e-4f);
        assertEquals(expectedMid2Y, mid2.normY, 1e-4f);

        for (PositionedNode node : model.nodes) {
            assertTrue(node.normX >= 0.10f && node.normX <= 0.90f);
            assertTrue(node.normY >= 0.18f && node.normY <= 0.82f);
        }
    }

    @Test
    public void truncateStopLabel_truncatesAboveSevenCodePointsAndHandlesBlanks() {
        assertEquals("下北泽车站北口", RouteTopologyHelper.truncateStopLabel("下北泽车站北口", 1));
        assertEquals("东京都新宿区须…", RouteTopologyHelper.truncateStopLabel("东京都新宿区须贺神社阶梯", 2));
        assertEquals("第3站", RouteTopologyHelper.truncateStopLabel("   ", 3));
        assertEquals("第1站", RouteTopologyHelper.truncateStopLabel(null, 1));
    }

    @Test
    public void computeWebMercatorViewport_preservesTrueAspectOrientationZoomAndScale() {
        // Null / non-geographic / invalid canvas size safely return null
        assertNull(RouteTopologyHelper.computeWebMercatorViewport(null, 600f, 300f));
        TopologyModel nonGeo = RouteTopologyHelper.buildModel(Arrays.asList(
                new TopologyStop("n1", "站1", "", 0.0, 0.0, false, true, 100L),
                new TopologyStop("n2", "站2", "", 0.0, 0.0, false, false, 200L)
        ));
        assertNull(RouteTopologyHelper.computeWebMercatorViewport(nonGeo, 600f, 300f));

        // Construct a true square geographic bounding box in Tokyo (~2km x ~2km on the ground)
        double baseLat = 35.6600;
        double baseLng = 139.7200;
        double dLat = 0.0180; // ~2.0 km North-South
        double dLng = dLat / Math.cos(Math.toRadians(baseLat)); // ~2.0 km East-West

        List<TopologyStop> squareStops = Arrays.asList(
                new TopologyStop("nw", "西北角", "", baseLat + dLat, baseLng, true, true, 100L),
                new TopologyStop("ne", "东北角", "", baseLat + dLat, baseLng + dLng, true, true, 200L),
                new TopologyStop("se", "东南角", "", baseLat, baseLng + dLng, true, false, 300L),
                new TopologyStop("sw", "西南角", "", baseLat, baseLng, true, false, 400L)
        );
        TopologyModel squareModel = RouteTopologyHelper.buildModel(squareStops);
        assertNull(RouteTopologyHelper.computeWebMercatorViewport(squareModel, 0f, 300f));
        assertNull(RouteTopologyHelper.computeWebMercatorViewport(squareModel, 600f, -10f));

        // Wide 2:1 canvas (600x300) MUST still preserve 1:1 pixel aspect ratio
        MapViewport viewport = RouteTopologyHelper.computeWebMercatorViewport(squareModel, 600f, 300f);
        assertNotNull(viewport);
        assertTrue("Expected zoom in [4..16], got " + viewport.zoom, viewport.zoom >= 4 && viewport.zoom <= 16);
        assertTrue("Expected metersPerPixel > 0, got " + viewport.metersPerPixel, viewport.metersPerPixel > 0.0);
        assertFalse("Tokyo stops must use WGS-84 tiles", viewport.useGcj02Tiles);
        assertEquals(4, viewport.nodeScreenX.length);
        assertEquals(4, viewport.nodeScreenY.length);

        // North strictly smaller Y than South; East strictly larger X than West
        assertTrue("North must have smaller Y than South", viewport.nodeScreenY[0] < viewport.nodeScreenY[3]);
        assertTrue("North must have smaller Y than South", viewport.nodeScreenY[1] < viewport.nodeScreenY[2]);
        assertTrue("East must have larger X than West", viewport.nodeScreenX[1] > viewport.nodeScreenX[0]);
        assertTrue("East must have larger X than West", viewport.nodeScreenX[2] > viewport.nodeScreenX[3]);

        // True 1:1 geographic aspect ratio on wide 600x300 canvas
        float pixelSpanX = viewport.nodeScreenX[1] - viewport.nodeScreenX[0];
        float pixelSpanY = viewport.nodeScreenY[3] - viewport.nodeScreenY[0];
        assertTrue("Expected positive pixel spans", pixelSpanX > 10f && pixelSpanY > 10f);
        float aspectRatio = pixelSpanX / pixelSpanY;
        assertEquals("Square geographic box must maintain ~1:1 pixel ratio on 600x300 canvas", 1.0f, aspectRatio, 0.03f);

        // Mainland China route sets useGcj02Tiles = true
        List<TopologyStop> hangzhouStops = Arrays.asList(
                new TopologyStop("hz1", "西湖断桥", "杭州", 30.2591, 120.1513, true, true, 100L),
                new TopologyStop("hz2", "雷峰塔景区", "杭州", 30.2314, 120.1489, true, false, 200L)
        );
        MapViewport chinaViewport = RouteTopologyHelper.computeWebMercatorViewport(
                RouteTopologyHelper.buildModel(hangzhouStops),
                600f,
                300f
        );
        assertNotNull(chinaViewport);
        assertTrue("Hangzhou stops must use GCJ-02 AMap tiles", chinaViewport.useGcj02Tiles);
        assertTrue(chinaViewport.zoom >= 4 && chinaViewport.zoom <= 16);
        assertTrue(chinaViewport.metersPerPixel > 0.0);
    }

    @Test
    public void routeMapTileLoader_mainlandChinaDetectionAndGcj02Transform() {
        // Mainland China cities
        assertTrue("Hangzhou must be inside Mainland China", RouteMapTileLoader.isInMainlandChina(30.2741, 120.1551));
        assertTrue("Shanghai must be inside Mainland China", RouteMapTileLoader.isInMainlandChina(31.2304, 121.4737));
        assertTrue("Beijing must be inside Mainland China", RouteMapTileLoader.isInMainlandChina(39.9042, 116.4074));

        // Overseas anime pilgrimage spots (Japan)
        assertFalse("Tokyo must be outside Mainland China", RouteMapTileLoader.isInMainlandChina(35.6895, 139.6917));
        assertFalse("Odaiba must be outside Mainland China", RouteMapTileLoader.isInMainlandChina(35.6251, 139.7755));
        assertFalse("Kamakura must be outside Mainland China", RouteMapTileLoader.isInMainlandChina(35.3067, 139.5005));
        assertFalse("Kyoto must be outside Mainland China", RouteMapTileLoader.isInMainlandChina(35.0116, 135.7681));
        assertFalse("Fukuoka must be outside Mainland China", RouteMapTileLoader.isInMainlandChina(33.5902, 130.4017));

        // GCJ-02 shifts coordinates inside China by ~50-600m
        double[][] chinaPoints = new double[][] {
                { 30.2741, 120.1551 }, // Hangzhou
                { 31.2304, 121.4737 }, // Shanghai
                { 39.9042, 116.4074 }  // Beijing
        };
        for (double[] pt : chinaPoints) {
            double[] gcj = RouteMapTileLoader.wgs84ToGcj02(pt[0], pt[1]);
            double shiftMeters = PhotoExifMetadataHelper.haversineMeters(pt[0], pt[1], gcj[0], gcj[1]);
            assertTrue(
                    "Expected GCJ-02 shift in [50..600]m, got " + shiftMeters + "m",
                    shiftMeters >= 50.0 && shiftMeters <= 600.0
            );
        }

        // Overseas (Tokyo) coordinates remain strictly unchanged
        double tokyoLat = 35.6873;
        double tokyoLng = 139.7235;
        double[] tokyoResult = RouteMapTileLoader.wgs84ToGcj02(tokyoLat, tokyoLng);
        assertEquals(tokyoLat, tokyoResult[0], 0.0);
        assertEquals(tokyoLng, tokyoResult[1], 0.0);
    }
}
