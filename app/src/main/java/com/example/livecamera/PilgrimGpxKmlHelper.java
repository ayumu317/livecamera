package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/**
 * Pure-Java GPX 1.1 & KML 2.2 codec for exporting and importing pilgrimage routes
 * with zero extra dependencies and strict XXE / oversize protection.
 */
public final class PilgrimGpxKmlHelper {

    public static final String MIME_GPX = "application/gpx+xml";
    public static final String MIME_KML = "application/vnd.google-earth.kml+xml";
    public static final int MAX_IMPORT_BYTES = 4 * 1024 * 1024;
    public static final int MAX_IMPORT_POINTS = 200;

    private static final String DEFAULT_FILE_STEM = "pilgrimage_route";
    private static final String DEFAULT_TRACK_NAME = "巡礼路线";
    private static final int MAX_FILENAME_CODE_POINTS = 48;
    private static final double DUPLICATE_COORD_EPSILON = 1e-7;
    private static final Gson GSON = new Gson();

    private PilgrimGpxKmlHelper() {
    }

    public static final class TrackWaypoint {
        @NonNull
        public final String name;
        @NonNull
        public final String description;
        public final double latitude;
        public final double longitude;

        public TrackWaypoint(
                @Nullable String name,
                @Nullable String description,
                double latitude,
                double longitude
        ) {
            this.name = clean(name);
            this.description = clean(description);
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public static final class ParsedTrack {
        @NonNull
        public final String trackName;
        @NonNull
        public final String sourceFormat;
        @NonNull
        public final List<TrackWaypoint> waypoints;

        public ParsedTrack(
                @Nullable String trackName,
                @Nullable String sourceFormat,
                @Nullable List<TrackWaypoint> waypoints
        ) {
            this.trackName = clean(trackName);
            this.sourceFormat = clean(sourceFormat);
            this.waypoints = waypoints == null || waypoints.isEmpty()
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(waypoints));
        }
    }

    @NonNull
    public static String buildExportFileName(
            @Nullable String planName,
            @NonNull String extension,
            long timestampMs
    ) {
        String safeStem = sanitizeFileStem(planName);
        String safeExt = sanitizeExtension(extension);
        long safeTime = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyyMMdd", Locale.US);
        String datePart = dateFormat.format(new Date(safeTime));
        return safeStem + "_" + datePart + "." + safeExt;
    }

    @NonNull
    public static String exportToGpx(
            @Nullable String trackName,
            @Nullable List<TrackWaypoint> waypoints,
            long timestampMs
    ) {
        String safeTrackName = clean(trackName);
        if (safeTrackName.isEmpty()) {
            safeTrackName = DEFAULT_TRACK_NAME;
        }
        List<TrackWaypoint> valid = filterValidWaypoints(waypoints);
        String isoTimestamp = formatUtcIsoTimestamp(timestampMs);

        StringBuilder sb = new StringBuilder(512 + valid.size() * 192);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<gpx version=\"1.1\" creator=\"LiveCamera-LBS\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        sb.append("  <metadata>\n");
        sb.append("    <name>").append(escapeXml(safeTrackName)).append("</name>\n");
        sb.append("    <time>").append(isoTimestamp).append("</time>\n");
        sb.append("  </metadata>\n");

        for (int i = 0; i < valid.size(); i++) {
            TrackWaypoint wp = valid.get(i);
            String wpName = wp.name.isEmpty() ? ("站点 " + (i + 1)) : wp.name;
            sb.append("  <wpt lat=\"")
                    .append(formatCoord(wp.latitude))
                    .append("\" lon=\"")
                    .append(formatCoord(wp.longitude))
                    .append("\">\n");
            sb.append("    <name>").append(escapeXml(wpName)).append("</name>\n");
            if (!wp.description.isEmpty()) {
                sb.append("    <desc>").append(escapeXml(wp.description)).append("</desc>\n");
            }
            sb.append("  </wpt>\n");
        }

        if (!valid.isEmpty()) {
            sb.append("  <trk>\n");
            sb.append("    <name>").append(escapeXml(safeTrackName)).append("</name>\n");
            sb.append("    <trkseg>\n");
            for (int i = 0; i < valid.size(); i++) {
                TrackWaypoint wp = valid.get(i);
                String wpName = wp.name.isEmpty() ? ("站点 " + (i + 1)) : wp.name;
                sb.append("      <trkpt lat=\"")
                        .append(formatCoord(wp.latitude))
                        .append("\" lon=\"")
                        .append(formatCoord(wp.longitude))
                        .append("\">\n");
                sb.append("        <name>").append(escapeXml(wpName)).append("</name>\n");
                if (!wp.description.isEmpty()) {
                    sb.append("        <desc>").append(escapeXml(wp.description)).append("</desc>\n");
                }
                sb.append("      </trkpt>\n");
            }
            sb.append("    </trkseg>\n");
            sb.append("  </trk>\n");
        }

        sb.append("</gpx>\n");
        return sb.toString();
    }

    @NonNull
    public static String exportToKml(
            @Nullable String trackName,
            @Nullable List<TrackWaypoint> waypoints
    ) {
        String safeTrackName = clean(trackName);
        if (safeTrackName.isEmpty()) {
            safeTrackName = DEFAULT_TRACK_NAME;
        }
        List<TrackWaypoint> valid = filterValidWaypoints(waypoints);

        StringBuilder sb = new StringBuilder(512 + valid.size() * 224);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n");
        sb.append("  <Document>\n");
        sb.append("    <name>").append(escapeXml(safeTrackName)).append("</name>\n");

        for (int i = 0; i < valid.size(); i++) {
            TrackWaypoint wp = valid.get(i);
            String wpName = wp.name.isEmpty() ? ("站点 " + (i + 1)) : wp.name;
            sb.append("    <Placemark>\n");
            sb.append("      <name>").append(escapeXml(wpName)).append("</name>\n");
            if (!wp.description.isEmpty()) {
                sb.append("      <description>").append(escapeXml(wp.description)).append("</description>\n");
            }
            sb.append("      <Point>\n");
            sb.append("        <coordinates>")
                    .append(formatCoord(wp.longitude))
                    .append(',')
                    .append(formatCoord(wp.latitude))
                    .append(",0</coordinates>\n");
            sb.append("      </Point>\n");
            sb.append("    </Placemark>\n");
        }

        if (valid.size() >= 2) {
            sb.append("    <Placemark>\n");
            sb.append("      <name>").append(escapeXml(safeTrackName + " 路线")).append("</name>\n");
            sb.append("      <LineString>\n");
            sb.append("        <tessellate>1</tessellate>\n");
            sb.append("        <coordinates>\n");
            for (TrackWaypoint wp : valid) {
                sb.append("          ")
                        .append(formatCoord(wp.longitude))
                        .append(',')
                        .append(formatCoord(wp.latitude))
                        .append(",0\n");
            }
            sb.append("        </coordinates>\n");
            sb.append("      </LineString>\n");
            sb.append("    </Placemark>\n");
        }

        sb.append("  </Document>\n");
        sb.append("</kml>\n");
        return sb.toString();
    }

    @NonNull
    public static ParsedTrack parseFromStream(
            @NonNull InputStream in,
            @Nullable String fileNameHint
    ) throws IOException {
        if (in == null) {
            throw new IOException("输入流为空，无法解析路线文件");
        }
        byte[] rawBytes = readBoundedBytes(in, MAX_IMPORT_BYTES);
        if (rawBytes.length == 0) {
            throw new IOException("导入文件内容为空");
        }

        // Fast pre-parse guard against DTD / XXE declarations across both JVM and Android parsers
        String headerProbe = new String(rawBytes, StandardCharsets.UTF_8);
        String upperProbe = headerProbe.toUpperCase(Locale.US);
        if (upperProbe.contains("<!DOCTYPE") || upperProbe.contains("<!ENTITY")) {
            throw new IOException("检测到不安全的 XML DOCTYPE 或外部实体声明，已拒绝导入");
        }

        Document document = parseXmlDocumentSafely(rawBytes);
        Element root = document.getDocumentElement();
        if (root == null) {
            throw new IOException("XML 缺少根节点");
        }

        String rootName = localNameOf(root).toLowerCase(Locale.US);
        if ("gpx".equals(rootName)) {
            return parseGpxDocument(root, fileNameHint);
        }
        if ("kml".equals(rootName)) {
            return parseKmlDocument(root, fileNameHint);
        }

        // Fallback detection for wrapped XML documents
        if (hasAnyDescendantByLocalName(root, "wpt")
                || hasAnyDescendantByLocalName(root, "rtept")
                || hasAnyDescendantByLocalName(root, "trkpt")) {
            return parseGpxDocument(root, fileNameHint);
        }
        if (hasAnyDescendantByLocalName(root, "Placemark")) {
            return parseKmlDocument(root, fileNameHint);
        }

        throw new IOException("不支持的路线格式，请选择 GPX 或 KML 文件");
    }

    @NonNull
    public static List<TrackWaypoint> fromTravelStops(
            @Nullable List<TourTravelAttractionResult> stops
    ) {
        List<TrackWaypoint> result = new ArrayList<>();
        if (stops == null || stops.isEmpty()) {
            return result;
        }
        for (TourTravelAttractionResult stop : stops) {
            if (!TravelDepartureHelper.hasValidCoordinates(stop)) {
                continue;
            }
            String name = clean(stop.getAttractionName());
            String address = clean(stop.getAddress());
            String desc = clean(stop.getDescription());
            if (name.isEmpty()) {
                name = address;
            }
            String combinedDesc = combineAddressAndDescription(address, desc);
            result.add(new TrackWaypoint(
                    name,
                    combinedDesc,
                    stop.getLatitude(),
                    stop.getLongitude()
            ));
        }
        return result;
    }

    @NonNull
    public static List<TourTravelAttractionResult> toTravelAttractions(
            @Nullable List<TrackWaypoint> waypoints
    ) {
        List<TourTravelAttractionResult> result = new ArrayList<>();
        if (waypoints == null || waypoints.isEmpty()) {
            return result;
        }
        int sortOrder = 0;
        for (TrackWaypoint wp : waypoints) {
            if (wp == null || !TravelDepartureHelper.isValidCoordinatePair(wp.latitude, wp.longitude)) {
                continue;
            }
            sortOrder++;
            String name = wp.name.isEmpty() ? ("站点 " + sortOrder) : wp.name;
            JsonObject obj = new JsonObject();
            obj.addProperty("id", 0);
            obj.addProperty("plan_id", 0);
            obj.addProperty("attraction_name", name);
            obj.addProperty("address", "");
            obj.addProperty("longitude", wp.longitude);
            obj.addProperty("latitude", wp.latitude);
            obj.addProperty("description", wp.description);
            obj.addProperty("sort_order", sortOrder);
            TourTravelAttractionResult attraction = GSON.fromJson(obj, TourTravelAttractionResult.class);
            if (attraction != null) {
                result.add(attraction);
            }
        }
        return result;
    }

    @NonNull
    private static ParsedTrack parseGpxDocument(
            @NonNull Element root,
            @Nullable String fileNameHint
    ) throws IOException {
        String trackName = findGpxTrackName(root, fileNameHint);

        List<TrackWaypoint> wptPoints = extractGpxPointsByTag(root, "wpt");
        List<TrackWaypoint> rtePoints = extractGpxPointsByTag(root, "rtept");
        List<TrackWaypoint> trkPoints = extractGpxPointsByTag(root, "trkpt");

        List<TrackWaypoint> chosen;
        if (!wptPoints.isEmpty()) {
            chosen = wptPoints;
        } else if (!rtePoints.isEmpty()) {
            chosen = rtePoints;
        } else {
            chosen = trkPoints;
        }

        if (chosen.isEmpty()) {
            throw new IOException("GPX 文件中未找到有效坐标点");
        }
        return new ParsedTrack(trackName, "GPX", chosen);
    }

    @NonNull
    private static List<TrackWaypoint> extractGpxPointsByTag(
            @NonNull Element root,
            @NonNull String targetLocalName
    ) {
        List<Element> elements = findDescendantsByLocalName(root, targetLocalName);
        List<TrackWaypoint> result = new ArrayList<>();
        for (Element el : elements) {
            if (result.size() >= MAX_IMPORT_POINTS) {
                break;
            }
            Double lat = parseDoubleAttr(el, "lat");
            Double lon = parseDoubleAttr(el, "lon");
            if (!TravelDepartureHelper.isValidCoordinatePair(lat, lon)) {
                continue;
            }
            if (isAdjacentDuplicate(result, lat, lon)) {
                continue;
            }
            String name = getDirectChildText(el, "name");
            String desc = getDirectChildText(el, "desc");
            if (desc.isEmpty()) {
                desc = getDirectChildText(el, "cmt");
            }
            result.add(new TrackWaypoint(name, desc, lat, lon));
        }
        return result;
    }

    @NonNull
    private static ParsedTrack parseKmlDocument(
            @NonNull Element root,
            @Nullable String fileNameHint
    ) throws IOException {
        String trackName = findKmlTrackName(root, fileNameHint);

        List<Element> placemarks = findDescendantsByLocalName(root, "Placemark");
        List<TrackWaypoint> pointWaypoints = new ArrayList<>();
        List<TrackWaypoint> lineWaypoints = new ArrayList<>();

        for (Element placemark : placemarks) {
            String pmName = getDirectChildText(placemark, "name");
            String pmDesc = getDirectChildText(placemark, "description");

            List<Element> pointNodes = findDescendantsByLocalName(placemark, "Point");
            for (Element pointNode : pointNodes) {
                if (pointWaypoints.size() >= MAX_IMPORT_POINTS) {
                    break;
                }
                String coordText = getFirstDescendantText(pointNode, "coordinates");
                List<double[]> coords = parseKmlCoordinates(coordText);
                for (double[] pair : coords) {
                    if (pointWaypoints.size() >= MAX_IMPORT_POINTS) {
                        break;
                    }
                    double lat = pair[0];
                    double lng = pair[1];
                    if (isAdjacentDuplicate(pointWaypoints, lat, lng)) {
                        continue;
                    }
                    pointWaypoints.add(new TrackWaypoint(pmName, pmDesc, lat, lng));
                }
            }

            List<Element> lineNodes = findDescendantsByLocalName(placemark, "LineString");
            for (Element lineNode : lineNodes) {
                if (lineWaypoints.size() >= MAX_IMPORT_POINTS) {
                    break;
                }
                String coordText = getFirstDescendantText(lineNode, "coordinates");
                List<double[]> coords = parseKmlCoordinates(coordText);
                for (double[] pair : coords) {
                    if (lineWaypoints.size() >= MAX_IMPORT_POINTS) {
                        break;
                    }
                    double lat = pair[0];
                    double lng = pair[1];
                    if (isAdjacentDuplicate(lineWaypoints, lat, lng)) {
                        continue;
                    }
                    int pointIndex = lineWaypoints.size() + 1;
                    String label = pmName.isEmpty()
                            ? ("站点 " + pointIndex)
                            : (pmName + " #" + pointIndex);
                    lineWaypoints.add(new TrackWaypoint(label, pmDesc, lat, lng));
                }
            }
        }

        List<TrackWaypoint> chosen = !pointWaypoints.isEmpty() ? pointWaypoints : lineWaypoints;
        if (chosen.isEmpty()) {
            throw new IOException("KML 文件中未找到有效坐标点");
        }
        return new ParsedTrack(trackName, "KML", chosen);
    }

    @NonNull
    private static List<double[]> parseKmlCoordinates(@Nullable String rawCoordinates) {
        List<double[]> parsed = new ArrayList<>();
        String trimmed = clean(rawCoordinates);
        if (trimmed.isEmpty()) {
            return parsed;
        }
        String[] entries = trimmed.split("\\s+");
        for (String coordEntry : entries) {
            if (coordEntry == null || coordEntry.isEmpty()) {
                continue;
            }
            String[] parts = coordEntry.split(",");
            if (parts.length < 2) {
                continue;
            }
            Double lng = parseDoubleText(parts[0]);
            Double lat = parseDoubleText(parts[1]);
            if (TravelDepartureHelper.isValidCoordinatePair(lat, lng)) {
                parsed.add(new double[] { lat, lng });
            }
        }
        return parsed;
    }

    @NonNull
    private static String findGpxTrackName(@NonNull Element root, @Nullable String fileNameHint) {
        List<Element> metadataList = findDescendantsByLocalName(root, "metadata");
        for (Element metadata : metadataList) {
            String metaName = getDirectChildText(metadata, "name");
            if (!metaName.isEmpty()) {
                return metaName;
            }
        }
        List<Element> trkList = findDescendantsByLocalName(root, "trk");
        for (Element trk : trkList) {
            String trkName = getDirectChildText(trk, "name");
            if (!trkName.isEmpty()) {
                return trkName;
            }
        }
        List<Element> rteList = findDescendantsByLocalName(root, "rte");
        for (Element rte : rteList) {
            String rteName = getDirectChildText(rte, "name");
            if (!rteName.isEmpty()) {
                return rteName;
            }
        }
        String fromHint = stripFileExtension(fileNameHint);
        return fromHint.isEmpty() ? DEFAULT_TRACK_NAME : fromHint;
    }

    @NonNull
    private static String findKmlTrackName(@NonNull Element root, @Nullable String fileNameHint) {
        List<Element> docs = findDescendantsByLocalName(root, "Document");
        for (Element doc : docs) {
            String docName = getDirectChildText(doc, "name");
            if (!docName.isEmpty()) {
                return docName;
            }
        }
        List<Element> folders = findDescendantsByLocalName(root, "Folder");
        for (Element folder : folders) {
            String folderName = getDirectChildText(folder, "name");
            if (!folderName.isEmpty()) {
                return folderName;
            }
        }
        String fromHint = stripFileExtension(fileNameHint);
        return fromHint.isEmpty() ? DEFAULT_TRACK_NAME : fromHint;
    }

    @NonNull
    private static Document parseXmlDocumentSafely(@NonNull byte[] rawBytes) throws IOException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try {
            factory.setExpandEntityReferences(false);
        } catch (Throwable ignored) {
            // Optional on some Android XML parser implementations
        }
        setFeatureQuietly(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
        setFeatureQuietly(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
        setFeatureQuietly(factory, "http://xml.org/sax/features/external-general-entities", false);
        setFeatureQuietly(factory, "http://xml.org/sax/features/external-parameter-entities", false);
        setFeatureQuietly(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        setAttributeQuietly(factory, "http://javax.xml.XMLConstants/property/accessExternalDTD", "");
        setAttributeQuietly(factory, "http://javax.xml.XMLConstants/property/accessExternalSchema", "");
        try {
            factory.setXIncludeAware(false);
        } catch (Throwable ignored) {
            // Unsupported on some Android builds
        }

        try {
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("External XML entities are disabled");
            });
            return builder.parse(new InputSource(new ByteArrayInputStream(rawBytes)));
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("XML 文件解析失败: " + e.getMessage(), e);
        }
    }

    private static void setFeatureQuietly(
            @NonNull DocumentBuilderFactory factory,
            @NonNull String feature,
            boolean value
    ) {
        try {
            factory.setFeature(feature, value);
        } catch (Throwable ignored) {
            // Android's Expat/XML parser may not recognize every Xerces feature
        }
    }

    private static void setAttributeQuietly(
            @NonNull DocumentBuilderFactory factory,
            @NonNull String attribute,
            @NonNull String value
    ) {
        try {
            factory.setAttribute(attribute, value);
        } catch (Throwable ignored) {
            // Android's XML parser may not recognize JAXP 1.5 access attributes
        }
    }

    @NonNull
    private static byte[] readBoundedBytes(@NonNull InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 8192));
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("导入文件过大，不能超过 " + (maxBytes / (1024 * 1024)) + " MB");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    @NonNull
    private static List<TrackWaypoint> filterValidWaypoints(@Nullable List<TrackWaypoint> waypoints) {
        List<TrackWaypoint> valid = new ArrayList<>();
        if (waypoints == null || waypoints.isEmpty()) {
            return valid;
        }
        for (TrackWaypoint wp : waypoints) {
            if (wp == null) {
                continue;
            }
            if (TravelDepartureHelper.isValidCoordinatePair(wp.latitude, wp.longitude)) {
                valid.add(wp);
            }
        }
        return valid;
    }

    private static boolean isAdjacentDuplicate(
            @NonNull List<TrackWaypoint> list,
            double latitude,
            double longitude
    ) {
        if (list.isEmpty()) {
            return false;
        }
        TrackWaypoint last = list.get(list.size() - 1);
        return Math.abs(last.latitude - latitude) < DUPLICATE_COORD_EPSILON
                && Math.abs(last.longitude - longitude) < DUPLICATE_COORD_EPSILON;
    }

    private static boolean hasAnyDescendantByLocalName(
            @NonNull Element root,
            @NonNull String targetLocalName
    ) {
        return !findDescendantsByLocalName(root, targetLocalName).isEmpty();
    }

    @NonNull
    private static List<Element> findDescendantsByLocalName(
            @NonNull Element root,
            @NonNull String targetLocalName
    ) {
        List<Element> matches = new ArrayList<>();
        NodeList nodes = root.getElementsByTagName("*");
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element) {
                Element el = (Element) node;
                if (targetLocalName.equalsIgnoreCase(localNameOf(el))) {
                    matches.add(el);
                }
            }
        }
        return matches;
    }

    @NonNull
    private static String getDirectChildText(@NonNull Element parent, @NonNull String childLocalName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element && childLocalName.equalsIgnoreCase(localNameOf((Element) child))) {
                return clean(child.getTextContent());
            }
        }
        return "";
    }

    @NonNull
    private static String getFirstDescendantText(@NonNull Element parent, @NonNull String targetLocalName) {
        List<Element> elements = findDescendantsByLocalName(parent, targetLocalName);
        for (Element el : elements) {
            String text = clean(el.getTextContent());
            if (!text.isEmpty()) {
                return text;
            }
        }
        return "";
    }

    @NonNull
    private static String localNameOf(@NonNull Element element) {
        String local = element.getLocalName();
        if (local != null && !local.isEmpty()) {
            return local;
        }
        String tag = element.getTagName();
        if (tag == null) {
            return "";
        }
        int colon = tag.indexOf(':');
        return colon >= 0 ? tag.substring(colon + 1) : tag;
    }

    @Nullable
    private static Double parseDoubleAttr(@NonNull Element element, @NonNull String attrName) {
        if (!element.hasAttribute(attrName)) {
            return null;
        }
        return parseDoubleText(element.getAttribute(attrName));
    }

    @Nullable
    private static Double parseDoubleText(@Nullable String raw) {
        String value = clean(raw);
        if (value.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @NonNull
    private static String formatCoord(double value) {
        return String.format(Locale.US, "%.6f", value);
    }

    @NonNull
    private static String formatUtcIsoTimestamp(long timestampMs) {
        long safeTime = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        isoFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        return isoFormat.format(new Date(safeTime));
    }

    @NonNull
    private static String escapeXml(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '&':
                    sb.append("&amp;");
                    break;
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                case '"':
                    sb.append("&quot;");
                    break;
                case '\'':
                    sb.append("&apos;");
                    break;
                default:
                    if (c == '\t' || c == '\n' || c == '\r' || c >= 0x20) {
                        sb.append(c);
                    }
                    break;
            }
        }
        return sb.toString();
    }

    @NonNull
    private static String sanitizeFileStem(@Nullable String rawName) {
        String trimmed = clean(rawName);
        if (trimmed.isEmpty()) {
            return DEFAULT_FILE_STEM;
        }
        StringBuilder sb = new StringBuilder(trimmed.length());
        boolean lastWasSep = false;
        int i = 0;
        while (i < trimmed.length()) {
            int cp = trimmed.codePointAt(i);
            i += Character.charCount(cp);
            if (isForbiddenFilenameCodePoint(cp)) {
                if (!lastWasSep && sb.length() > 0) {
                    sb.append('_');
                    lastWasSep = true;
                }
            } else if (Character.isWhitespace(cp) || cp == '_') {
                if (!lastWasSep && sb.length() > 0) {
                    sb.append('_');
                    lastWasSep = true;
                }
            } else {
                sb.appendCodePoint(cp);
                lastWasSep = false;
            }
        }

        String sanitized = sb.toString();
        while (sanitized.startsWith("_") || sanitized.startsWith(".")) {
            sanitized = sanitized.substring(1);
        }
        while (sanitized.endsWith("_") || sanitized.endsWith(".")) {
            sanitized = sanitized.substring(0, sanitized.length() - 1);
        }
        if (sanitized.isEmpty()) {
            return DEFAULT_FILE_STEM;
        }
        if (sanitized.codePointCount(0, sanitized.length()) > MAX_FILENAME_CODE_POINTS) {
            int endIdx = sanitized.offsetByCodePoints(0, MAX_FILENAME_CODE_POINTS);
            sanitized = sanitized.substring(0, endIdx);
            while (sanitized.endsWith("_") || sanitized.endsWith(".")) {
                sanitized = sanitized.substring(0, sanitized.length() - 1);
            }
        }
        return sanitized.isEmpty() ? DEFAULT_FILE_STEM : sanitized;
    }

    private static boolean isForbiddenFilenameCodePoint(int cp) {
        if (cp < 0x20 || cp == 0x7F) {
            return true;
        }
        switch (cp) {
            case '\\':
            case '/':
            case ':':
            case '*':
            case '?':
            case '"':
            case '<':
            case '>':
            case '|':
                return true;
            default:
                return false;
        }
    }

    @NonNull
    private static String sanitizeExtension(@Nullable String extension) {
        String cleaned = clean(extension).toLowerCase(Locale.US);
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        if ("kml".equals(cleaned)) {
            return "kml";
        }
        if ("gpx".equals(cleaned)) {
            return "gpx";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.length() > 0 ? sb.toString() : "gpx";
    }

    @NonNull
    private static String stripFileExtension(@Nullable String fileNameHint) {
        String cleaned = clean(fileNameHint);
        if (cleaned.isEmpty()) {
            return "";
        }
        int slash = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
        if (slash >= 0 && slash + 1 < cleaned.length()) {
            cleaned = cleaned.substring(slash + 1);
        }
        int dot = cleaned.lastIndexOf('.');
        if (dot > 0) {
            cleaned = cleaned.substring(0, dot);
        }
        return cleaned.trim();
    }

    @NonNull
    private static String combineAddressAndDescription(
            @NonNull String address,
            @NonNull String description
    ) {
        if (address.isEmpty()) {
            return description;
        }
        if (description.isEmpty() || description.equals(address)) {
            return address;
        }
        if (description.contains(address)) {
            return description;
        }
        return address + " · " + description;
    }

    @NonNull
    private static String clean(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
