package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AlbumExifFootprintHelperTest {

    @Test
    public void formatOfflineRegionLabel_matchesPilgrimageDistrictsAndCoordinateFallback() {
        assertEquals("东京 · 台场 / 有明", AlbumExifFootprintHelper.formatOfflineRegionLabel(35.6298, 139.7942));
        assertEquals("东京 · 下北泽", AlbumExifFootprintHelper.formatOfflineRegionLabel(35.6616, 139.6666));
        assertEquals("神奈川 · 镰仓 / 江之岛", AlbumExifFootprintHelper.formatOfflineRegionLabel(35.3067, 139.5005));
        assertEquals("浙江 · 杭州", AlbumExifFootprintHelper.formatOfflineRegionLabel(30.2489, 120.1489));
        assertEquals("广东 · 潮州", AlbumExifFootprintHelper.formatOfflineRegionLabel(23.6660, 116.6470));

        String fallback = AlbumExifFootprintHelper.formatOfflineRegionLabel(48.8584, 2.2945);
        assertTrue(fallback.contains("北纬 48.86°"));
        assertTrue(fallback.contains("东经 2.29°"));
        assertEquals("未知坐标区域", AlbumExifFootprintHelper.formatOfflineRegionLabel(Double.NaN, 139.7));
    }

    @Test
    public void clusterPhotos_groupsNearbyShotsAndSortsNewestFirst() {
        AlbumExifFootprintHelper.ScannedPhoto odaiba1 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/101",
                "IMG_101.jpg",
                1_760_100_000_000L,
                "2026-11-28",
                35.6298,
                139.7942,
                "Camera"
        );
        AlbumExifFootprintHelper.ScannedPhoto odaiba2 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/102",
                "IMG_102.jpg",
                1_760_200_000_000L,
                "2026-11-29",
                35.6265,
                139.7755,
                "Camera"
        );
        AlbumExifFootprintHelper.ScannedPhoto duplicateOdaiba = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/102",
                "IMG_102.jpg",
                1_760_200_000_000L,
                "2026-11-29",
                35.6265,
                139.7755,
                "Camera"
        );
        AlbumExifFootprintHelper.ScannedPhoto kamakura = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/201",
                "IMG_201.jpg",
                1_759_500_000_000L,
                "2026-11-20",
                35.3067,
                139.5005,
                "Camera"
        );
        AlbumExifFootprintHelper.ScannedPhoto invalidCoords = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/external/images/media/999",
                "SCREENSHOT.png",
                1_760_300_000_000L,
                "2026-11-30",
                0.0,
                0.0,
                "Screenshots"
        );

        List<AlbumExifFootprintHelper.FootprintCluster> clusters = AlbumExifFootprintHelper.clusterPhotos(
                Arrays.asList(kamakura, odaiba1, duplicateOdaiba, odaiba2, invalidCoords),
                AlbumExifFootprintHelper.DEFAULT_CLUSTER_RADIUS_METERS
        );

        assertEquals(2, clusters.size());
        AlbumExifFootprintHelper.FootprintCluster first = clusters.get(0);
        assertEquals("东京 · 台场 / 有明", first.regionLabel);
        assertEquals(2, first.getPhotoCount());
        assertEquals("2026-11-28 ~ 11-29", first.dateSpanLabel);
        assertTrue(first.spanKm >= 0.0 && first.spanKm < 3.0);

        AlbumExifFootprintHelper.FootprintCluster second = clusters.get(1);
        assertEquals("神奈川 · 镰仓 / 江之岛", second.regionLabel);
        assertEquals(1, second.getPhotoCount());
        assertEquals("2026-11-20", second.dateSpanLabel);
    }

    @Test
    public void buildClusterTopologyModel_producesGeographicNodes() {
        AlbumExifFootprintHelper.ScannedPhoto p1 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/1", "1.jpg", 1_760_100_000_000L, "2026-11-28", 35.6298, 139.7942, "");
        AlbumExifFootprintHelper.ScannedPhoto p2 = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://media/2", "2.jpg", 1_760_000_000_000L, "2026-11-27", 35.3067, 139.5005, "");

        List<AlbumExifFootprintHelper.FootprintCluster> clusters =
                AlbumExifFootprintHelper.clusterPhotos(Arrays.asList(p1, p2), 5_000.0);
        RouteTopologyHelper.TopologyModel model =
                AlbumExifFootprintHelper.buildClusterTopologyModel(clusters);

        assertNotNull(model);
        assertTrue(model.isGeographic);
        assertEquals(2, model.nodes.size());
        assertEquals("东京 · 台场 / 有明", model.nodes.get(0).stop.label);
        assertEquals("神奈川 · 镰仓 / 江之岛", model.nodes.get(1).stop.label);
    }

    @Test
    public void collectBatchUriKeys_respectsMaxBatchCapAndDeduplicates() {
        List<AlbumExifFootprintHelper.ScannedPhoto> photos = Arrays.asList(
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/1", "1", 10L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/2", "2", 9L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/3", "3", 8L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/4", "4", 7L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/5", "5", 6L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/6", "6", 5L, "2026-11-01", 35.63, 139.79, ""),
                new AlbumExifFootprintHelper.ScannedPhoto("content://m/7", "7", 4L, "2026-11-01", 35.63, 139.79, "")
        );
        List<AlbumExifFootprintHelper.FootprintCluster> clusters =
                AlbumExifFootprintHelper.clusterPhotos(photos, 5_000.0);
        assertEquals(1, clusters.size());

        List<String> keys = AlbumExifFootprintHelper.collectBatchUriKeys(clusters.get(0), 20);
        assertEquals(BatchIdentifyQueueHelper.MAX_BATCH_SIZE, keys.size());
        assertEquals("content://m/1", keys.get(0));
    }

    @Test
    public void buildQuickDiaryRecord_createsValidZeroSchemaRecord() {
        AlbumExifFootprintHelper.ScannedPhoto photo = new AlbumExifFootprintHelper.ScannedPhoto(
                "content://m/1",
                "DSC0042.JPG",
                1_760_100_000_000L,
                "2026-11-28",
                35.6298,
                139.7942,
                "Camera"
        );
        AlbumExifFootprintHelper.FootprintCluster cluster =
                AlbumExifFootprintHelper.clusterPhotos(Collections.singletonList(photo), 5_000.0).get(0);

        PilgrimRecord record = AlbumExifFootprintHelper.buildQuickDiaryRecord(
                cluster,
                photo,
                "file:///data/user/0/com.example.livecamera/files/livecamera_diary/diary_exif_1.jpg"
        );
        assertEquals("东京 · 台场 / 有明", record.animeName);
        assertEquals("东京 · 台场 / 有明", record.locationName);
        assertTrue(record.description.contains("35.6298, 139.7942"));
        assertTrue(record.description.contains("DSC0042.JPG"));
        assertEquals("", record.referenceImageUrl);
        assertEquals(1_760_100_000_000L, record.timestamp);
    }

    @Test
    public void emptyOrNullInputs_returnSafeEmptyCollections() {
        assertTrue(AlbumExifFootprintHelper.clusterPhotos(null, 5_000.0).isEmpty());
        assertTrue(AlbumExifFootprintHelper.clusterPhotos(Collections.emptyList(), -10.0).isEmpty());
        assertFalse(AlbumExifFootprintHelper.buildClusterTopologyModel(null).isGeographic);
        assertTrue(AlbumExifFootprintHelper.collectBatchUriKeys(null, 6).isEmpty());
    }
}
