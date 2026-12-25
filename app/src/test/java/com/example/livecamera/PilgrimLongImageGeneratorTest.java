package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PilgrimLongImageGeneratorTest {

    @Test
    public void frozenExportConstantsMatchStage2Contract() {
        assertEquals(1080, PilgrimLongImageGenerator.EXPORT_WIDTH);
        assertEquals(12, PilgrimLongImageGenerator.MAX_FEATURED_STOPS);
        assertEquals(9600, PilgrimLongImageGenerator.MAX_CANVAS_HEIGHT);
        assertEquals(16, PilgrimLongImageGenerator.MAX_ITINERARY_STOPS);
        assertEquals("✦ 巡礼相机 · 圣地与沿途风景手帐", PilgrimLongImageGenerator.FOOTER_POSTMARK);
    }

    @Test
    public void computeCanvasHeightScalesWithStopsTopologyAndCapsAboveTwelveItems() {
        int emptyNoTopo = PilgrimLongImageGenerator.computeCanvasHeight(0, false);
        int emptyWithTopo = PilgrimLongImageGenerator.computeCanvasHeight(0, true);
        int negativeSafe = PilgrimLongImageGenerator.computeCanvasHeight(-5, false);

        assertTrue(emptyNoTopo > 400);
        assertEquals(emptyNoTopo, negativeSafe);
        assertTrue(emptyWithTopo > emptyNoTopo);
        assertTrue((emptyWithTopo - emptyNoTopo) >= PilgrimLongImageGenerator.TOPOLOGY_CARD_HEIGHT);

        int oneItem = PilgrimLongImageGenerator.computeCanvasHeight(1, true);
        int sixItems = PilgrimLongImageGenerator.computeCanvasHeight(6, true);
        int twelveItems = PilgrimLongImageGenerator.computeCanvasHeight(12, true);
        int thirteenItems = PilgrimLongImageGenerator.computeCanvasHeight(13, true);
        int fiftyItems = PilgrimLongImageGenerator.computeCanvasHeight(50, true);

        assertTrue(sixItems > oneItem);
        assertTrue(twelveItems > sixItems);
        // 13th item adds the "... 及另外 N 站珍藏巡礼足迹" overflow summary bar
        assertTrue(thirteenItems > twelveItems);
        // Any count above 12 keeps the same capped 12-featured + overflow height
        assertEquals(thirteenItems, fiftyItems);
        assertTrue(fiftyItems <= PilgrimLongImageGenerator.MAX_CANVAS_HEIGHT);
    }

    @Test
    public void computeTravelCanvasHeightScalesUpToSixteenStopsAndRespectsMaxBound() {
        int emptyNoTopo = PilgrimLongImageGenerator.computeTravelCanvasHeight(0, false);
        int emptyWithTopo = PilgrimLongImageGenerator.computeTravelCanvasHeight(0, true);
        assertTrue(emptyNoTopo > 400);
        assertTrue(emptyWithTopo > emptyNoTopo);

        int fourStops = PilgrimLongImageGenerator.computeTravelCanvasHeight(4, true);
        int sixteenStops = PilgrimLongImageGenerator.computeTravelCanvasHeight(16, true);
        int twentyStops = PilgrimLongImageGenerator.computeTravelCanvasHeight(20, true);
        int eightyStops = PilgrimLongImageGenerator.computeTravelCanvasHeight(80, true);

        assertTrue(sixteenStops > fourStops);
        assertTrue(twentyStops > sixteenStops);
        assertEquals(twentyStops, eightyStops);
        assertTrue(eightyStops <= PilgrimLongImageGenerator.MAX_CANVAS_HEIGHT);
    }

    @Test
    public void overflowAndSubtitleCopyStayCleanChineseEditorialText() {
        assertEquals(
                "… 及另外 5 站珍藏巡礼足迹",
                PilgrimLongImageGenerator.formatDiaryOverflowSummary(5)
        );
        assertEquals(
                "… 及另外 1 站珍藏巡礼足迹",
                PilgrimLongImageGenerator.formatDiaryOverflowSummary(0)
        );
        assertEquals(
                "… 及另外 3 站行程节点",
                PilgrimLongImageGenerator.formatTravelOverflowSummary(3)
        );

        assertEquals(
                "2026.12 · 孤独摇滚",
                PilgrimLongImageGenerator.resolveDiarySubtitle("  2026.12 · 孤独摇滚 ", 4)
        );
        assertEquals(
                "全部时间 · 共收录 8 站巡礼足迹",
                PilgrimLongImageGenerator.resolveDiarySubtitle(null, 8)
        );
        assertEquals(
                "全部时间 · 巡礼手帐珍藏留档",
                PilgrimLongImageGenerator.resolveDiarySubtitle("   ", 0)
        );

        assertEquals("圣地巡礼出行计划", PilgrimLongImageGenerator.resolveTravelTitle(null));
        assertEquals("镰仓江之电一日巡礼", PilgrimLongImageGenerator.resolveTravelTitle(" 镰仓江之电一日巡礼 "));
        assertEquals(
                "共规划 6 站 · 已完成 2 站打卡",
                PilgrimLongImageGenerator.resolveTravelSubtitle("", 6, 2)
        );
    }

    @Test
    public void travelStopSublabelResolvesAddressCoordinatesOrCleanFallback() {
        RouteTopologyHelper.TopologyStop withSublabel = new RouteTopologyHelper.TopologyStop(
                "s1", "镰仓高校前踏切", "神奈川县镰仓市腰越1丁目", 35.3067, 139.5005, true, true, 1700000000000L
        );
        assertEquals(
                "神奈川县镰仓市腰越1丁目",
                PilgrimLongImageGenerator.resolveTravelStopSublabel(withSublabel)
        );

        RouteTopologyHelper.TopologyStop coordsOnly = new RouteTopologyHelper.TopologyStop(
                "s2", "江之岛弁天桥", "   ", 35.3031, 139.4819, true, false, 0L
        );
        String coordSub = PilgrimLongImageGenerator.resolveTravelStopSublabel(coordsOnly);
        assertTrue(coordSub.contains("35.3031"));
        assertTrue(coordSub.contains("139.4819"));

        RouteTopologyHelper.TopologyStop pendingNoCoords = new RouteTopologyHelper.TopologyStop(
                "s3", "下北泽车站南口", null, 0.0, 0.0, false, false, 0L
        );
        assertFalse(PilgrimLongImageGenerator.resolveTravelStopSublabel(pendingNoCoords).isEmpty());
    }
}
