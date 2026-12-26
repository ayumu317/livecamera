package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PhotoExifMetadataHelperTest {

    @Test
    public void coordinateValidationRejectsZeroOutOfBoundsAndNan() {
        assertTrue(PhotoExifMetadataHelper.isValidCoordinate(35.6251, 139.7755));
        assertTrue(PhotoExifMetadataHelper.isValidCoordinate(-33.8688, 151.2093));
        assertTrue(PhotoExifMetadataHelper.isValidCoordinate(90.0, -180.0));
        assertTrue(PhotoExifMetadataHelper.isValidCoordinate(-90.0, 180.0));

        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(0.0, 0.0));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(1e-8, -1e-8));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(90.0001, 139.7755));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(-90.5, 139.7755));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(35.6251, 180.1));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(35.6251, -180.1));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(Double.NaN, 139.7755));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(35.6251, Double.NaN));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(Double.POSITIVE_INFINITY, 139.7755));
        assertFalse(PhotoExifMetadataHelper.isValidCoordinate(35.6251, Double.NEGATIVE_INFINITY));
    }

    @Test
    public void exifPhotoInfoIsValidReflectsLocationAndCoordinates() {
        PhotoExifMetadataHelper.ExifPhotoInfo valid =
                new PhotoExifMetadataHelper.ExifPhotoInfo(true, 35.6251, 139.7755, "2026-12-24 14:20");
        assertTrue(valid.isValid());

        PhotoExifMetadataHelper.ExifPhotoInfo missingLocation =
                new PhotoExifMetadataHelper.ExifPhotoInfo(false, 35.6251, 139.7755, "2026-12-24 14:20");
        assertFalse(missingLocation.isValid());

        PhotoExifMetadataHelper.ExifPhotoInfo zeroCoords =
                new PhotoExifMetadataHelper.ExifPhotoInfo(true, 0.0, 0.0, "");
        assertFalse(zeroCoords.isValid());
    }

    @Test
    public void exifDateFormattingNormalizesAndFallsBackSafely() {
        assertEquals(
                "2026-12-24 14:20",
                PhotoExifMetadataHelper.parseExifDateTimeDisplay("2026:12:24 14:20:05")
        );
        assertEquals(
                "2025-05-01 09:05",
                PhotoExifMetadataHelper.parseExifDateTimeDisplay("  2025:05:01 09:05:59 ")
        );
        assertEquals(
                "2026-12-24 14:20",
                PhotoExifMetadataHelper.parseExifDateTimeDisplay("2026-12-24 14:20")
        );
        assertEquals(
                "2026-12-24",
                PhotoExifMetadataHelper.parseExifDateTimeDisplay("2026:12:24")
        );

        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay(null));
        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay(""));
        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay("   "));
        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay("0000:00:00 00:00:00"));
        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay("not-a-date"));
        assertEquals("", PhotoExifMetadataHelper.parseExifDateTimeDisplay("2026:13:45 25:99:00"));
    }

    @Test
    public void subtitleFormattingCombinesCoordinatesAndCaptureTime() {
        assertEquals(
                "35.6251, 139.7755 · 2026-12-24 14:20",
                PhotoExifMetadataHelper.formatCoordinateSubtitle(35.6251, 139.7755, "2026-12-24 14:20")
        );
        assertEquals(
                "35.6251, 139.7755",
                PhotoExifMetadataHelper.formatCoordinateSubtitle(35.6251, 139.7755, "")
        );
        assertEquals(
                "35.6251, 139.7755",
                PhotoExifMetadataHelper.formatCoordinateSubtitle(35.6251, 139.7755, null)
        );
        assertEquals(
                "2026-12-24 14:20",
                PhotoExifMetadataHelper.formatCoordinateSubtitle(0.0, 0.0, "2026-12-24 14:20")
        );
    }

    @Test
    public void haversineDistanceIsAccurateBetweenKnownLandmarks() {
        assertEquals(0.0, PhotoExifMetadataHelper.haversineMeters(35.6251, 139.7755, 35.6251, 139.7755), 0.01);

        // Tokyo Tower (35.6586, 139.7454) <-> Odaiba DiverCity (35.6251, 139.7755) ~4.61 km
        double tokyoTowerToOdaiba = PhotoExifMetadataHelper.haversineMeters(
                35.6586, 139.7454,
                35.6251, 139.7755
        );
        assertTrue(
                "Expected ~4610m between Tokyo Tower and Odaiba, got " + tokyoTowerToOdaiba,
                tokyoTowerToOdaiba > 4450.0 && tokyoTowerToOdaiba < 4780.0
        );

        // ~111 meters for 0.001 deg latitude delta
        double shortHop = PhotoExifMetadataHelper.haversineMeters(
                35.6251, 139.7755,
                35.6261, 139.7755
        );
        assertTrue(
                "Expected ~111m for 0.001 deg lat, got " + shortHop,
                shortHop > 105.0 && shortHop < 118.0
        );
    }

    @Test
    public void findNearestUncheckedStopRespectsRadiusCheckedSetAndClosestSelection() {
        // Photo taken at Odaiba DiverCity (35.6251, 139.7755)
        DepartureNotificationHelper.StopEntry closestStop = new DepartureNotificationHelper.StopEntry(
                "id:101", "独角兽高达立像", "东京都江东区青海1-1-10", 35.6249, 139.7756, true
        );
        DepartureNotificationHelper.StopEntry secondStop = new DepartureNotificationHelper.StopEntry(
                "id:102", "台场海滨公园阶梯", "东京都港区台场1-4", 35.6264, 139.7755, true
        );
        DepartureNotificationHelper.StopEntry farStop = new DepartureNotificationHelper.StopEntry(
                "id:103", "东京塔", "东京都港区芝公园4-2-8", 35.6586, 139.7454, true
        );
        DepartureNotificationHelper.StopEntry noCoordsStop = new DepartureNotificationHelper.StopEntry(
                "id:104", "无坐标站点", "未知", 35.6251, 139.7755, false
        );

        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                farStop, noCoordsStop, secondStop, closestStop
        );

        // Chooses closest unchecked stop within 300m
        PhotoExifMetadataHelper.NearbyStopMatch match1 = PhotoExifMetadataHelper.findNearestUncheckedStop(
                42,
                "台场圣地巡礼",
                stops,
                Collections.emptySet(),
                35.6251,
                139.7755,
                PhotoExifMetadataHelper.DEFAULT_NEARBY_RADIUS_METERS
        );
        assertNotNull(match1);
        assertEquals(42, match1.planId);
        assertEquals("台场圣地巡礼", match1.planName);
        assertEquals("id:101", match1.stopKey);
        assertEquals("独角兽高达立像", match1.stopName);
        assertTrue("Expected < 50m, got " + match1.distanceMeters, match1.distanceMeters < 50);

        // Skips already-checked closest stop and picks next closest within 300m
        Set<String> checked = new HashSet<>(Collections.singletonList("id:101"));
        PhotoExifMetadataHelper.NearbyStopMatch match2 = PhotoExifMetadataHelper.findNearestUncheckedStop(
                42,
                "台场圣地巡礼",
                stops,
                checked,
                35.6251,
                139.7755,
                PhotoExifMetadataHelper.DEFAULT_NEARBY_RADIUS_METERS
        );
        assertNotNull(match2);
        assertEquals("id:102", match2.stopKey);
        assertEquals("台场海滨公园阶梯", match2.stopName);
        assertTrue(
                "Expected between 100m and 200m, got " + match2.distanceMeters,
                match2.distanceMeters >= 100 && match2.distanceMeters <= 200
        );

        // Returns null when all nearby stops are checked and remaining stop is beyond 300m
        checked.add("id:102");
        PhotoExifMetadataHelper.NearbyStopMatch noneNearby = PhotoExifMetadataHelper.findNearestUncheckedStop(
                42,
                "台场圣地巡礼",
                stops,
                checked,
                35.6251,
                139.7755,
                PhotoExifMetadataHelper.DEFAULT_NEARBY_RADIUS_METERS
        );
        assertNull(noneNearby);

        // Returns null when stop is beyond radius even if unchecked
        PhotoExifMetadataHelper.NearbyStopMatch beyondRadius = PhotoExifMetadataHelper.findNearestUncheckedStop(
                42,
                "台场圣地巡礼",
                Collections.singletonList(farStop),
                Collections.emptySet(),
                35.6251,
                139.7755,
                PhotoExifMetadataHelper.DEFAULT_NEARBY_RADIUS_METERS
        );
        assertNull(beyondRadius);

        // Guard against invalid planId or invalid query coordinates
        assertNull(PhotoExifMetadataHelper.findNearestUncheckedStop(
                0, "无效", stops, Collections.emptySet(), 35.6251, 139.7755, 300.0
        ));
        assertNull(PhotoExifMetadataHelper.findNearestUncheckedStop(
                42, "无效坐标", stops, Collections.emptySet(), 0.0, 0.0, 300.0
        ));
    }

    @Test
    public void extractNumericMediaIdParsesPickerDocumentsAndMediaStoreUris() {
        assertEquals(
                1000012345L,
                PhotoExifMetadataHelper.extractNumericMediaId(
                        "content://media/picker/0/com.android.providers.media.photopicker/media/1000012345"
                )
        );
        assertEquals(
                42L,
                PhotoExifMetadataHelper.extractNumericMediaId(
                        "content://com.android.providers.media.documents/document/image%3A42"
                )
        );
        assertEquals(
                98765L,
                PhotoExifMetadataHelper.extractNumericMediaId(
                        "content://media/external/images/media/98765"
                )
        );
        assertEquals(
                -1L,
                PhotoExifMetadataHelper.extractNumericMediaId(
                        "content://com.example.livecamera.fileprovider/captures/shared_1.jpg"
                )
        );
        assertEquals(-1L, PhotoExifMetadataHelper.extractNumericMediaId(null));
    }
}
