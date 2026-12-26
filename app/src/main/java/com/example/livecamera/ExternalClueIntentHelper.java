package com.example.livecamera;

import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure, JVM-testable parser for Stage S4 external pilgrimage clues:
 * 1) Android system text-selection toolbar (ACTION_PROCESS_TEXT)
 * 2) Map geo: URI intents (ACTION_VIEW with scheme="geo")
 * 3) User-triggered clipboard clue parsing (Anitabi, Google/AMap/Baidu/Apple Maps, XHS, Bilibili,
 *    geo: URIs, raw coordinates, or plain place/anime text)
 */
public final class ExternalClueIntentHelper {

    public static final String EXTRA_EXTERNAL_CLUE_HANDLED = "extra_external_clue_handled_once";

    static final int MAX_CLUE_CHARS = 360;
    private static final int MAX_PREVIEW_CHARS = 72;

    private static final Pattern HTTP_URL_PATTERN = Pattern.compile(
            "(?i)(https?://[^\\s<>\"'\\u3000\\uFF0C\\u3002\\uFF1B\\uFF09\\)]+)"
    );

    private static final Pattern BARE_KNOWN_URL_PATTERN = Pattern.compile(
            "(?i)\\b((?:www\\.)?(?:anitabi\\.cn|maps\\.app\\.goo\\.gl|goo\\.gl/maps|google\\.com/maps|maps\\.google\\.[a-z.]+|amap\\.com|uri\\.amap\\.com|surl\\.amap\\.com|ditu\\.amap\\.com|map\\.baidu\\.com|j\\.map\\.baidu\\.com|maps\\.apple\\.com|xhslink\\.com|xiaohongshu\\.com|b23\\.tv|bilibili\\.com)(?:/[^\\s<>\"'\\u3000\\uFF0C\\u3002\\uFF1B\\uFF09\\)]*)?)"
    );

    private static final Pattern GEO_URI_EMBEDDED_PATTERN = Pattern.compile(
            "(?i)(geo:[^\\s<>\"'\\u3000]+)"
    );

    private static final Pattern GEO_QUERY_COORD_PATTERN = Pattern.compile(
            "^\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*,\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*(?:\\((.*)\\))?\\s*$"
    );

    private static final Pattern RAW_COORD_EXACT_PATTERN = Pattern.compile(
            "^\\s*([+-]?\\d{1,2}(?:\\.\\d+)?)\\s*[,，]\\s*([+-]?\\d{1,3}(?:\\.\\d+)?)\\s*$"
    );

    private static final Pattern RAW_COORD_EMBEDDED_PATTERN = Pattern.compile(
            "(?<![\\d.])([+-]?\\d{1,2}\\.\\d{3,})\\s*[,，]\\s*([+-]?\\d{1,3}\\.\\d{3,})(?![\\d.])"
    );

    private static final Pattern GOOGLE_AT_COORD_PATTERN = Pattern.compile(
            "@([+-]?\\d{1,2}\\.\\d+)\\s*,\\s*([+-]?\\d{1,3}\\.\\d+)"
    );

    private static final Pattern URL_PARAM_COORD_PATTERN = Pattern.compile(
            "(?i)(?:[?&](?:q|ll|center|loc|destination)=)([+-]?\\d{1,2}\\.\\d+)\\s*(?:,|%2c)\\s*([+-]?\\d{1,3}\\.\\d+)"
    );

    public static final class GeoClue {
        public final boolean hasCoordinates;
        public final double latitude;
        public final double longitude;
        @NonNull public final String label;
        @NonNull public final String rawQuery;
        @NonNull public final String prompt;

        public GeoClue(
                boolean hasCoordinates,
                double latitude,
                double longitude,
                @Nullable String label,
                @Nullable String rawQuery,
                @Nullable String prompt
        ) {
            this.hasCoordinates = hasCoordinates;
            this.latitude = hasCoordinates ? latitude : 0.0;
            this.longitude = hasCoordinates ? longitude : 0.0;
            this.label = label == null ? "" : label.trim();
            this.rawQuery = rawQuery == null ? "" : rawQuery.trim();
            this.prompt = prompt == null ? "" : prompt.trim();
        }
    }

    public static final class ClipboardClue {
        @NonNull public final String sourceLabel;
        @NonNull public final String displayPreview;
        @NonNull public final String prefillPrompt;
        @NonNull public final String detectedUrl;
        public final boolean hasCoordinates;
        public final double latitude;
        public final double longitude;

        public ClipboardClue(
                @Nullable String sourceLabel,
                @Nullable String displayPreview,
                @Nullable String prefillPrompt,
                @Nullable String detectedUrl,
                boolean hasCoordinates,
                double latitude,
                double longitude
        ) {
            this.sourceLabel = sourceLabel == null ? "" : sourceLabel.trim();
            this.displayPreview = displayPreview == null ? "" : displayPreview.trim();
            this.prefillPrompt = prefillPrompt == null ? "" : prefillPrompt.trim();
            this.detectedUrl = detectedUrl == null ? "" : detectedUrl.trim();
            this.hasCoordinates = hasCoordinates;
            this.latitude = hasCoordinates ? latitude : 0.0;
            this.longitude = hasCoordinates ? longitude : 0.0;
        }
    }

    public static final class ExternalIntentResult {
        public enum Kind {
            PROCESS_TEXT,
            GEO_URI,
            NONE
        }

        @NonNull public final Kind kind;
        @NonNull public final String prefillPrompt;
        @NonNull public final String contextLocationName;
        public final boolean hasCoordinates;
        public final double latitude;
        public final double longitude;
        @NonNull public final String sourceSummary;

        public ExternalIntentResult(
                @NonNull Kind kind,
                @Nullable String prefillPrompt,
                @Nullable String contextLocationName,
                boolean hasCoordinates,
                double latitude,
                double longitude,
                @Nullable String sourceSummary
        ) {
            this.kind = kind;
            this.prefillPrompt = prefillPrompt == null ? "" : prefillPrompt.trim();
            this.contextLocationName = contextLocationName == null ? "" : contextLocationName.trim();
            this.hasCoordinates = hasCoordinates;
            this.latitude = hasCoordinates ? latitude : 0.0;
            this.longitude = hasCoordinates ? longitude : 0.0;
            this.sourceSummary = sourceSummary == null ? "" : sourceSummary.trim();
        }

        @NonNull
        public static ExternalIntentResult none() {
            return new ExternalIntentResult(Kind.NONE, "", "", false, 0.0, 0.0, "");
        }
    }

    private ExternalClueIntentHelper() {
    }

    @NonNull
    public static String parseProcessText(@Nullable CharSequence rawText) {
        String cleaned = cleanAndClamp(rawText, MAX_CLUE_CHARS);
        if (cleaned.isEmpty()) {
            return "";
        }
        String detectedUrl = extractFirstUrl(cleaned);
        if (!detectedUrl.isEmpty() || cleaned.toLowerCase(Locale.ROOT).startsWith("geo:")) {
            return "请帮我解析这条圣地巡礼链接/线索中的地点与对应作品，整理附近同作打卡机位、交通建议和实用拍摄注意事项：\n" + cleaned;
        }
        return "请帮我查一下「" + cleaned + "」相关的动漫圣地巡礼地点、对应作品集数、周边顺路机位与实用拍摄建议。";
    }

    @Nullable
    public static GeoClue parseGeoUriString(@Nullable String rawGeoUri) {
        if (rawGeoUri == null) {
            return null;
        }
        String trimmed = rawGeoUri.trim();
        if (trimmed.length() <= 4 || !trimmed.regionMatches(true, 0, "geo:", 0, 4)) {
            return null;
        }

        String remainder = trimmed.substring(4);
        int fragmentIdx = remainder.indexOf('#');
        if (fragmentIdx >= 0) {
            remainder = remainder.substring(0, fragmentIdx);
        }

        String pathPart = remainder;
        String queryPart = "";
        int queryIdx = remainder.indexOf('?');
        if (queryIdx >= 0) {
            pathPart = remainder.substring(0, queryIdx);
            queryPart = remainder.substring(queryIdx + 1);
        }

        int paramIdx = pathPart.indexOf(';');
        if (paramIdx >= 0) {
            pathPart = pathPart.substring(0, paramIdx);
        }

        boolean hasCoords = false;
        double lat = 0.0;
        double lng = 0.0;

        String[] coordPieces = pathPart.split(",");
        if (coordPieces.length >= 2) {
            Double parsedLat = parseFiniteDouble(coordPieces[0]);
            Double parsedLng = parseFiniteDouble(coordPieces[1]);
            if (parsedLat != null && parsedLng != null && isValidCoordinate(parsedLat, parsedLng)) {
                hasCoords = true;
                lat = parsedLat;
                lng = parsedLng;
            }
        }

        String rawQuery = "";
        String label = "";

        if (!queryPart.isEmpty()) {
            String[] queryEntries = queryPart.split("&");
            for (String entry : queryEntries) {
                if (entry == null || entry.isEmpty()) {
                    continue;
                }
                int eqIdx = entry.indexOf('=');
                String key = eqIdx >= 0 ? entry.substring(0, eqIdx) : entry;
                String encodedVal = eqIdx >= 0 ? entry.substring(eqIdx + 1) : "";
                if (!"q".equalsIgnoreCase(key.trim())) {
                    continue;
                }
                String decodedQuery = cleanAndClamp(safeUrlDecode(encodedVal), MAX_CLUE_CHARS);
                if (decodedQuery.isEmpty()) {
                    continue;
                }
                rawQuery = decodedQuery;
                Matcher coordMatcher = GEO_QUERY_COORD_PATTERN.matcher(decodedQuery);
                if (coordMatcher.matches()) {
                    Double qLat = parseFiniteDouble(coordMatcher.group(1));
                    Double qLng = parseFiniteDouble(coordMatcher.group(2));
                    if (qLat != null && qLng != null && isValidCoordinate(qLat, qLng)) {
                        hasCoords = true;
                        lat = qLat;
                        lng = qLng;
                    }
                    String parenLabel = coordMatcher.group(3);
                    if (parenLabel != null) {
                        label = cleanAndClamp(parenLabel, 120);
                    }
                } else {
                    label = cleanAndClamp(decodedQuery, 120);
                }
                break;
            }
        }

        if (!hasCoords && label.isEmpty()) {
            return null;
        }

        String prompt = buildGeoPrompt(hasCoords, lat, lng, label);
        return new GeoClue(hasCoords, lat, lng, label, rawQuery, prompt);
    }

    @NonNull
    public static ExternalIntentResult parseIntent(@Nullable Intent intent) {
        if (intent == null) {
            return ExternalIntentResult.none();
        }
        boolean alreadyHandled = intent.getBooleanExtra(EXTRA_EXTERNAL_CLUE_HANDLED, false);
        String action = intent.getAction();
        CharSequence processText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        if (processText == null) {
            processText = intent.getStringExtra(Intent.EXTRA_PROCESS_TEXT);
        }
        String dataUriString = intent.getDataString();
        if (dataUriString == null) {
            Uri dataUri = intent.getData();
            if (dataUri != null) {
                dataUriString = dataUri.toString();
            }
        }
        return parseIntentFields(alreadyHandled, action, processText, dataUriString);
    }

    @NonNull
    static ExternalIntentResult parseIntentFields(
            boolean alreadyHandled,
            @Nullable String action,
            @Nullable CharSequence processText,
            @Nullable String dataUriString
    ) {
        if (alreadyHandled || action == null) {
            return ExternalIntentResult.none();
        }
        if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
            String cleaned = cleanAndClamp(processText, MAX_CLUE_CHARS);
            String prompt = parseProcessText(cleaned);
            if (prompt.isEmpty()) {
                return ExternalIntentResult.none();
            }
            boolean isLink = !extractFirstUrl(cleaned).isEmpty();
            String preview = buildPreview(cleaned);
            String summary = isLink
                    ? "已载入选中链接线索"
                    : "已载入选中文本「" + preview + "」";
            return new ExternalIntentResult(
                    ExternalIntentResult.Kind.PROCESS_TEXT,
                    prompt,
                    "",
                    false,
                    0.0,
                    0.0,
                    summary
            );
        }

        if (Intent.ACTION_VIEW.equals(action) && dataUriString != null) {
            GeoClue geoClue = parseGeoUriString(dataUriString);
            if (geoClue == null) {
                return ExternalIntentResult.none();
            }
            String locationName = !geoClue.label.isEmpty()
                    ? geoClue.label
                    : (geoClue.hasCoordinates ? formatCoordinatePair(geoClue.latitude, geoClue.longitude) : geoClue.rawQuery);
            String summary = !geoClue.label.isEmpty()
                    ? "已导入地图坐标「" + buildPreview(geoClue.label) + "」"
                    : "已导入地图坐标 " + formatCoordinatePair(geoClue.latitude, geoClue.longitude);
            return new ExternalIntentResult(
                    ExternalIntentResult.Kind.GEO_URI,
                    geoClue.prompt,
                    locationName,
                    geoClue.hasCoordinates,
                    geoClue.latitude,
                    geoClue.longitude,
                    summary
            );
        }

        return ExternalIntentResult.none();
    }

    public static void markIntentHandled(@Nullable Intent intent) {
        if (intent != null) {
            intent.putExtra(EXTRA_EXTERNAL_CLUE_HANDLED, true);
        }
    }

    @Nullable
    public static ClipboardClue parseClipboardClue(@Nullable CharSequence rawClipboard) {
        String cleaned = cleanAndClamp(rawClipboard, MAX_CLUE_CHARS);
        if (cleaned.isEmpty()) {
            return null;
        }

        // 1) Direct or embedded geo: URI
        Matcher geoMatcher = GEO_URI_EMBEDDED_PATTERN.matcher(cleaned);
        if (geoMatcher.find()) {
            String geoUri = trimTrailingUrlPunctuation(geoMatcher.group(1));
            GeoClue geoClue = parseGeoUriString(geoUri);
            if (geoClue != null) {
                String preview = !geoClue.label.isEmpty()
                        ? buildPreview(geoClue.label)
                        : formatCoordinatePair(geoClue.latitude, geoClue.longitude);
                return new ClipboardClue(
                        "地图坐标",
                        preview,
                        geoClue.prompt,
                        geoUri,
                        geoClue.hasCoordinates,
                        geoClue.latitude,
                        geoClue.longitude
                );
            }
        }

        // 2) Recognized pilgrimage / map / social URLs or general web links
        String detectedUrl = extractFirstUrl(cleaned);
        if (!detectedUrl.isEmpty()) {
            String sourceLabel = classifyUrlSource(detectedUrl);
            double[] embeddedCoords = extractCoordsFromUrl(detectedUrl);
            boolean hasCoords = embeddedCoords != null;
            double lat = hasCoords ? embeddedCoords[0] : 0.0;
            double lng = hasCoords ? embeddedCoords[1] : 0.0;

            StringBuilder prompt = new StringBuilder();
            prompt.append("我刚复制了一条「").append(sourceLabel).append("」线索，请帮我提取地点与对应作品，查周边同作圣地打卡机位、顺路路线和拍摄建议");
            if (hasCoords) {
                prompt.append("（参考坐标 ").append(formatCoordinatePair(lat, lng)).append("）");
            }
            prompt.append("：\n").append(cleaned);

            return new ClipboardClue(
                    sourceLabel,
                    buildPreview(cleaned),
                    prompt.toString(),
                    detectedUrl,
                    hasCoords,
                    lat,
                    lng
            );
        }

        // 3) Raw latitude,longitude coordinates
        double[] rawCoords = extractRawCoordinates(cleaned);
        if (rawCoords != null) {
            double lat = rawCoords[0];
            double lng = rawCoords[1];
            String coordText = formatCoordinatePair(lat, lng);
            String prompt = "请帮我查一下坐标 " + coordText + " 周边的动漫圣地巡礼打卡点、对应作品集数、步行顺路建议和实地拍摄注意事项（原始线索：" + cleaned + "）。";
            return new ClipboardClue(
                    "经纬度坐标",
                    coordText,
                    prompt,
                    "",
                    true,
                    lat,
                    lng
            );
        }

        // 4) Plain place / anime text clue
        String plainPrompt = "我刚复制了这条巡礼线索，请帮我查一下「" + cleaned + "」相关的动漫圣地地点、对应作品集数、周边顺路机位与拍摄建议。";
        return new ClipboardClue(
                "地点文本",
                buildPreview(cleaned),
                plainPrompt,
                "",
                false,
                0.0,
                0.0
        );
    }

    @NonNull
    static String buildGeoPrompt(boolean hasCoords, double lat, double lng, @NonNull String label) {
        String cleanLabel = label.trim();
        if (hasCoords && !cleanLabel.isEmpty()) {
            return "请帮我查一下「" + cleanLabel + "」（坐标 " + formatCoordinatePair(lat, lng)
                    + "）周边的动漫圣地巡礼打卡点、对应作品集数、步行顺路路线与实用拍摄机位建议。";
        }
        if (hasCoords) {
            return "请帮我查一下坐标 " + formatCoordinatePair(lat, lng)
                    + " 周边的动漫圣地巡礼打卡点、对应作品集数、步行顺路路线与实用拍摄机位建议。";
        }
        return "请帮我查一下「" + cleanLabel
                + "」周边的动漫圣地巡礼打卡点、对应作品集数、步行顺路路线与实用拍摄机位建议。";
    }

    @NonNull
    static String formatCoordinatePair(double lat, double lng) {
        return String.format(Locale.US, "%.5f, %.5f", lat, lng);
    }

    @NonNull
    private static String classifyUrlSource(@NonNull String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("anitabi.cn")) {
            return "Anitabi 巡礼地图";
        }
        if (lower.contains("maps.app.goo.gl")
                || lower.contains("goo.gl/maps")
                || lower.contains("google.com/maps")
                || lower.contains("maps.google.")) {
            return "Google 地图";
        }
        if (lower.contains("amap.com")) {
            return "高德地图";
        }
        if (lower.contains("map.baidu.com")) {
            return "百度地图";
        }
        if (lower.contains("maps.apple.com")) {
            return "Apple 地图";
        }
        if (lower.contains("xhslink.com") || lower.contains("xiaohongshu.com")) {
            return "小红书";
        }
        if (lower.contains("b23.tv") || lower.contains("bilibili.com")) {
            return "Bilibili";
        }
        return "网页链接";
    }

    @NonNull
    private static String extractFirstUrl(@NonNull String text) {
        Matcher httpMatcher = HTTP_URL_PATTERN.matcher(text);
        if (httpMatcher.find()) {
            return trimTrailingUrlPunctuation(httpMatcher.group(1));
        }
        Matcher bareMatcher = BARE_KNOWN_URL_PATTERN.matcher(text);
        if (bareMatcher.find()) {
            return trimTrailingUrlPunctuation(bareMatcher.group(1));
        }
        return "";
    }

    @NonNull
    private static String trimTrailingUrlPunctuation(@Nullable String rawUrl) {
        if (rawUrl == null) {
            return "";
        }
        String result = rawUrl.trim();
        while (!result.isEmpty()) {
            char last = result.charAt(result.length() - 1);
            if (last == '.' || last == ',' || last == ';' || last == '!' || last == '?'
                    || last == '。' || last == '，' || last == '；' || last == '！' || last == '？'
                    || last == '】' || last == '」' || last == '』' || last == '》' || last == ']') {
                result = result.substring(0, result.length() - 1);
            } else {
                break;
            }
        }
        return result;
    }

    @Nullable
    private static double[] extractCoordsFromUrl(@NonNull String url) {
        Matcher atMatcher = GOOGLE_AT_COORD_PATTERN.matcher(url);
        if (atMatcher.find()) {
            Double lat = parseFiniteDouble(atMatcher.group(1));
            Double lng = parseFiniteDouble(atMatcher.group(2));
            if (lat != null && lng != null && isValidCoordinate(lat, lng)) {
                return new double[]{lat, lng};
            }
        }
        Matcher paramMatcher = URL_PARAM_COORD_PATTERN.matcher(url);
        if (paramMatcher.find()) {
            Double lat = parseFiniteDouble(paramMatcher.group(1));
            Double lng = parseFiniteDouble(paramMatcher.group(2));
            if (lat != null && lng != null && isValidCoordinate(lat, lng)) {
                return new double[]{lat, lng};
            }
        }
        return null;
    }

    @Nullable
    private static double[] extractRawCoordinates(@NonNull String text) {
        Matcher exactMatcher = RAW_COORD_EXACT_PATTERN.matcher(text);
        if (exactMatcher.matches()) {
            Double lat = parseFiniteDouble(exactMatcher.group(1));
            Double lng = parseFiniteDouble(exactMatcher.group(2));
            if (lat != null && lng != null && isValidCoordinate(lat, lng)) {
                return new double[]{lat, lng};
            }
        }
        Matcher embeddedMatcher = RAW_COORD_EMBEDDED_PATTERN.matcher(text);
        if (embeddedMatcher.find()) {
            Double lat = parseFiniteDouble(embeddedMatcher.group(1));
            Double lng = parseFiniteDouble(embeddedMatcher.group(2));
            if (lat != null && lng != null && isValidCoordinate(lat, lng)) {
                return new double[]{lat, lng};
            }
        }
        return null;
    }

    static boolean isValidCoordinate(double lat, double lng) {
        if (!Double.isFinite(lat) || !Double.isFinite(lng)) {
            return false;
        }
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            return false;
        }
        return Math.abs(lat) > 0.0001 || Math.abs(lng) > 0.0001;
    }

    @Nullable
    private static Double parseFiniteDouble(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String clean = raw.trim();
        if (clean.isEmpty()) {
            return null;
        }
        try {
            double val = Double.parseDouble(clean);
            return Double.isFinite(val) ? val : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @NonNull
    static String safeUrlDecode(@Nullable String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return "";
        }
        try {
            return URLDecoder.decode(encoded, "UTF-8");
        } catch (IllegalArgumentException | UnsupportedEncodingException ignored) {
            // Fall back to replacing '+' with spaces if malformed percent sequences exist
            return encoded.replace('+', ' ');
        }
    }

    @NonNull
    static String cleanAndClamp(@Nullable CharSequence raw, int maxChars) {
        if (raw == null) {
            return "";
        }
        String collapsed = raw.toString().replaceAll("[\\s\\u00A0\\u3000]+", " ").trim();
        if (collapsed.isEmpty() || maxChars <= 0) {
            return "";
        }
        if (collapsed.length() <= maxChars) {
            return collapsed;
        }
        if (maxChars == 1) {
            return "…";
        }
        return collapsed.substring(0, maxChars - 1).trim() + "…";
    }

    @NonNull
    private static String buildPreview(@NonNull String cleaned) {
        return cleanAndClamp(cleaned, MAX_PREVIEW_CHARS);
    }
}
