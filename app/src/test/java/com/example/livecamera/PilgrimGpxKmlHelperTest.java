package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class PilgrimGpxKmlHelperTest {

    private static final Gson GSON = new Gson();

    @Test
    public void exportAndParseGpx_roundTripPreservesTrackNameAndWaypoints() throws Exception {
        List<PilgrimGpxKmlHelper.TrackWaypoint> input = Arrays.asList(
                new PilgrimGpxKmlHelper.TrackWaypoint("镰仓高校前站", "湘南海边平交道", 35.306712, 139.500518),
                new PilgrimGpxKmlHelper.TrackWaypoint("稻村崎公园", "远眺富士山与江之岛", 35.303610, 139.524520),
                new PilgrimGpxKmlHelper.TrackWaypoint("江之岛弁财天仲见世通", "参道商店街", 35.299800, 139.480100)
        );
        long timestampMs = 1776254400000L; // 2026-04-15T12:00:00Z

        String gpxXml = PilgrimGpxKmlHelper.exportToGpx("镰仓圣地巡礼", input, timestampMs);
        assertTrue(gpxXml.contains("<gpx version=\"1.1\""));
        assertTrue(gpxXml.contains("<wpt lat=\"35.306712\" lon=\"139.500518\">"));
        assertTrue(gpxXml.contains("<trkseg>"));
        assertTrue(gpxXml.contains("<trkpt lat=\"35.299800\" lon=\"139.480100\">"));

        PilgrimGpxKmlHelper.ParsedTrack parsed = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(gpxXml.getBytes(StandardCharsets.UTF_8)),
                "kamakura.gpx"
        );
        assertEquals("GPX", parsed.sourceFormat);
        assertEquals("镰仓圣地巡礼", parsed.trackName);
        assertEquals(3, parsed.waypoints.size());
        assertEquals("镰仓高校前站", parsed.waypoints.get(0).name);
        assertEquals("湘南海边平交道", parsed.waypoints.get(0).description);
        assertEquals(35.306712, parsed.waypoints.get(0).latitude, 1e-6);
        assertEquals(139.500518, parsed.waypoints.get(0).longitude, 1e-6);
        assertEquals("江之岛弁财天仲见世通", parsed.waypoints.get(2).name);
    }

    @Test
    public void exportAndParseKml_roundTripAndLineStringFallbackWorkCleanly() throws Exception {
        List<PilgrimGpxKmlHelper.TrackWaypoint> input = Arrays.asList(
                new PilgrimGpxKmlHelper.TrackWaypoint("须贺神社阶梯", "你的名字经典取景地", 35.685231, 139.722411),
                new PilgrimGpxKmlHelper.TrackWaypoint("新宿南口", "车站天桥视角", 35.689487, 139.700553)
        );

        String kmlXml = PilgrimGpxKmlHelper.exportToKml("东京巡礼", input);
        assertTrue(kmlXml.contains("<kml xmlns=\"http://www.opengis.net/kml/2.2\">"));
        assertTrue(kmlXml.contains("<coordinates>139.722411,35.685231,0</coordinates>"));
        assertTrue(kmlXml.contains("<LineString>"));

        PilgrimGpxKmlHelper.ParsedTrack parsed = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(kmlXml.getBytes(StandardCharsets.UTF_8)),
                "tokyo.kml"
        );
        assertEquals("KML", parsed.sourceFormat);
        assertEquals("东京巡礼", parsed.trackName);
        assertEquals(2, parsed.waypoints.size());
        assertEquals("须贺神社阶梯", parsed.waypoints.get(0).name);
        assertEquals("你的名字经典取景地", parsed.waypoints.get(0).description);
        assertEquals(35.685231, parsed.waypoints.get(0).latitude, 1e-6);
        assertEquals(139.722411, parsed.waypoints.get(0).longitude, 1e-6);

        // LineString-only KML with adjacent duplicate coordinate should deduplicate cleanly
        String lineOnlyKml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>轨迹线</name>"
                + "<Placemark><name>宇治</name><LineString><coordinates>"
                + "135.8048,34.8893,12 135.8048,34.8893,12 135.8077,34.8925,18"
                + "</coordinates></LineString></Placemark></Document></kml>";
        PilgrimGpxKmlHelper.ParsedTrack lineParsed = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(lineOnlyKml.getBytes(StandardCharsets.UTF_8)),
                "uji.kml"
        );
        assertEquals("KML", lineParsed.sourceFormat);
        assertEquals("轨迹线", lineParsed.trackName);
        assertEquals(2, lineParsed.waypoints.size());
        assertEquals(34.8893, lineParsed.waypoints.get(0).latitude, 1e-5);
        assertEquals(135.8077, lineParsed.waypoints.get(1).longitude, 1e-5);
    }

    @Test
    public void exportXmlEscaping_handlesSpecialCharactersWithoutBreakingParsing() throws Exception {
        PilgrimGpxKmlHelper.TrackWaypoint tricky = new PilgrimGpxKmlHelper.TrackWaypoint(
                "Cafe & \"Bar\" <Test> '1'",
                "Notes: A < B & C > D \"quoted\"",
                35.6616,
                139.6666
        );
        String gpx = PilgrimGpxKmlHelper.exportToGpx("Rock & Roll <Live>", Collections.singletonList(tricky), 1776254400000L);
        assertTrue(gpx.contains("Rock &amp; Roll &lt;Live&gt;"));
        assertTrue(gpx.contains("Cafe &amp; &quot;Bar&quot; &lt;Test&gt; &apos;1&apos;"));

        PilgrimGpxKmlHelper.ParsedTrack parsedGpx = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(gpx.getBytes(StandardCharsets.UTF_8)),
                null
        );
        assertEquals("Rock & Roll <Live>", parsedGpx.trackName);
        assertEquals("Cafe & \"Bar\" <Test> '1'", parsedGpx.waypoints.get(0).name);
        assertEquals("Notes: A < B & C > D \"quoted\"", parsedGpx.waypoints.get(0).description);

        String kml = PilgrimGpxKmlHelper.exportToKml("Rock & Roll <Live>", Collections.singletonList(tricky));
        PilgrimGpxKmlHelper.ParsedTrack parsedKml = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(kml.getBytes(StandardCharsets.UTF_8)),
                null
        );
        assertEquals("Cafe & \"Bar\" <Test> '1'", parsedKml.waypoints.get(0).name);
    }

    @Test
    public void invalidCoordinates_areFilteredDuringExportImportAndStopConversion() throws Exception {
        List<PilgrimGpxKmlHelper.TrackWaypoint> mixed = Arrays.asList(
                new PilgrimGpxKmlHelper.TrackWaypoint("零点无效", "", 0.0, 0.0),
                new PilgrimGpxKmlHelper.TrackWaypoint("越界纬度", "", 95.0, 139.0),
                new PilgrimGpxKmlHelper.TrackWaypoint("NaN点", "", Double.NaN, 139.0),
                new PilgrimGpxKmlHelper.TrackWaypoint("有效站点", "滋贺县丰乡町", 35.2031, 136.2335)
        );

        String gpx = PilgrimGpxKmlHelper.exportToGpx("筛选测试", mixed, 1776254400000L);
        assertFalse(gpx.contains("零点无效"));
        assertFalse(gpx.contains("越界纬度"));
        assertTrue(gpx.contains("有效站点"));

        List<TourTravelAttractionResult> attractions = PilgrimGpxKmlHelper.toTravelAttractions(mixed);
        assertEquals(1, attractions.size());
        assertEquals("有效站点", attractions.get(0).getAttractionName());
        assertEquals("滋贺县丰乡町", attractions.get(0).getDescription());
        assertEquals(35.2031, attractions.get(0).getLatitude(), 1e-6);
        assertEquals(136.2335, attractions.get(0).getLongitude(), 1e-6);

        // Also test fromTravelStops skipping stops without valid coords
        TourTravelAttractionResult invalidStop = makeAttraction(1, "无坐标点", "未知", 0.0, 0.0, "");
        TourTravelAttractionResult validStop = makeAttraction(2, "宇治桥", "京都府宇治市", 34.8923, 135.8058, "京吹取景");
        List<PilgrimGpxKmlHelper.TrackWaypoint> converted = PilgrimGpxKmlHelper.fromTravelStops(
                Arrays.asList(invalidStop, validStop)
        );
        assertEquals(1, converted.size());
        assertEquals("宇治桥", converted.get(0).name);
        assertTrue(converted.get(0).description.contains("京都府宇治市"));
        assertTrue(converted.get(0).description.contains("京吹取景"));

        // GPX with only invalid coords should throw IOException
        String invalidOnlyGpx = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<gpx version=\"1.1\"><wpt lat=\"0.0\" lon=\"0.0\"><name>Zero</name></wpt>"
                + "<wpt lat=\"200.0\" lon=\"139.0\"><name>OOB</name></wpt></gpx>";
        try {
            PilgrimGpxKmlHelper.parseFromStream(
                    new ByteArrayInputStream(invalidOnlyGpx.getBytes(StandardCharsets.UTF_8)),
                    "bad.gpx"
            );
            fail("Expected IOException when no valid waypoints exist");
        } catch (IOException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    public void securityGuards_rejectXxeDoctypeAndOversizedStreamsAndCapPoints() throws Exception {
        // 1. XXE / DOCTYPE payload must be rejected
        String xxePayload = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<!DOCTYPE gpx [ <!ENTITY secret SYSTEM \"file:///etc/passwd\"> ]>\n"
                + "<gpx version=\"1.1\"><wpt lat=\"35.3\" lon=\"139.5\"><name>&secret;</name></wpt></gpx>";
        try {
            PilgrimGpxKmlHelper.parseFromStream(
                    new ByteArrayInputStream(xxePayload.getBytes(StandardCharsets.UTF_8)),
                    "evil.gpx"
            );
            fail("Expected IOException for XXE DOCTYPE payload");
        } catch (IOException expected) {
            assertNotNull(expected.getMessage());
        }

        // 2. Oversized stream (> MAX_IMPORT_BYTES) must be rejected
        byte[] oversized = new byte[PilgrimGpxKmlHelper.MAX_IMPORT_BYTES + 128];
        Arrays.fill(oversized, (byte) ' ');
        try {
            PilgrimGpxKmlHelper.parseFromStream(new ByteArrayInputStream(oversized), "huge.gpx");
            fail("Expected IOException for oversized stream");
        } catch (IOException expected) {
            assertNotNull(expected.getMessage());
        }

        // 3. More than MAX_IMPORT_POINTS must be capped at MAX_IMPORT_POINTS
        StringBuilder manyPoints = new StringBuilder();
        manyPoints.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><gpx version=\"1.1\"><trk><trkseg>");
        for (int i = 0; i < PilgrimGpxKmlHelper.MAX_IMPORT_POINTS + 45; i++) {
            double lat = 35.0 + i * 0.001;
            double lon = 139.0 + i * 0.001;
            manyPoints.append(String.format(Locale.US, "<trkpt lat=\"%.5f\" lon=\"%.5f\"/>", lat, lon));
        }
        manyPoints.append("</trkseg></trk></gpx>");

        PilgrimGpxKmlHelper.ParsedTrack capped = PilgrimGpxKmlHelper.parseFromStream(
                new ByteArrayInputStream(manyPoints.toString().getBytes(StandardCharsets.UTF_8)),
                "long_track.gpx"
        );
        assertEquals("GPX", capped.sourceFormat);
        assertEquals("long_track", capped.trackName);
        assertEquals(PilgrimGpxKmlHelper.MAX_IMPORT_POINTS, capped.waypoints.size());
    }

    @Test
    public void buildExportFileName_sanitizesForbiddenCharsAndAppendsDateAndExtension() {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(2026, Calendar.APRIL, 15, 12, 0, 0);
        long timestampMs = cal.getTimeInMillis();

        String sanitized = PilgrimGpxKmlHelper.buildExportFileName("  镰仓 / 江之岛: Day*1?  ", "gpx", timestampMs);
        assertEquals("镰仓_江之岛_Day_1_20260415.gpx", sanitized);

        String fallback = PilgrimGpxKmlHelper.buildExportFileName("///:::***", ".KML", timestampMs);
        assertEquals("pilgrimage_route_20260415.kml", fallback);

        String nullName = PilgrimGpxKmlHelper.buildExportFileName(null, "gpx", timestampMs);
        assertEquals("pilgrimage_route_20260415.gpx", nullName);
    }

    private static TourTravelAttractionResult makeAttraction(
            int id,
            String name,
            String address,
            double lat,
            double lng,
            String description
    ) {
        JsonObject obj = new JsonObject();
        obj.addProperty("id", id);
        obj.addProperty("plan_id", 1);
        obj.addProperty("attraction_name", name);
        obj.addProperty("address", address);
        obj.addProperty("latitude", lat);
        obj.addProperty("longitude", lng);
        obj.addProperty("description", description);
        obj.addProperty("sort_order", id);
        return GSON.fromJson(obj, TourTravelAttractionResult.class);
    }
}
