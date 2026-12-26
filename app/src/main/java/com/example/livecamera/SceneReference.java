package com.example.livecamera;

import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import okhttp3.HttpUrl;

final class SceneReference {
    // Broad areas and nearby landmarks are useful for ranking, but not for an automatic comparison.
    private static final String[][] LANDMARK_NAMES = {
            {"彩虹大橋", "レインボーブリッジ", "rainbowbridge"},
            {"東京国際展示場", "東京ビッグサイト", "tokyobigsight", "東京bigsight", "bigsight"},
            {"大阪城音乐厅", "大阪城音楽ホール", "大阪城ホール", "osakajohall"},
            {"神田明神","神田神社","kandamyojin","kandashrine"},
            {"東京タワー", "東京塔", "tokyotower"}
    };

    private static final java.util.regex.Pattern PUNCTUATION =
            java.util.regex.Pattern.compile("[\\s\\p{P}]");
    static {
        for (String[] aliases : LANDMARK_NAMES) {
            for (int i=0; i<aliases.length; i++) aliases[i]=landmarkKey(aliases[i]);
        }
    }

    static boolean matchesLandmark(String location, String... pointNames) {
        String expected = landmarkKey(location);
        if (expected.length() < 3) return false;
        for (String pointName : pointNames) {
            String actual = landmarkKey(pointName);
            if (actual.isEmpty()) continue;
            if (expected.equals(actual)) return true;
            for (String[] aliases : LANDMARK_NAMES) {
                if (containsLandmark(expected, aliases) && containsLandmark(actual, aliases)) return true;
            }
        }
        return false;
    }

    static boolean matchesPoint(String location, String pointName, String pointNameCn, @Nullable String mark) {
        if (matchesLandmark(location, pointName, pointNameCn)) return true;
        if (!hasText(mark)) return false;
        String expected = landmarkKey(location);
        for (String tag : mark.split("[,，、]")) {
            String actual = landmarkKey(tag);
            for (String[] aliases : LANDMARK_NAMES) {
                if (!containsLandmark(expected, aliases)) continue;
                for (String alias : aliases) {
                    // Point remarks can include nearby sights in prose. Only a complete
                    // landmark tag can establish where a point belongs.
                    if (actual.equals(alias)) return true;
                }
            }
        }
        return false;
    }

    private static boolean containsLandmark(String value, String[] aliases) {
        for (String alias : aliases) {
            String aliasKey=alias;
            int at=value.indexOf(aliasKey);
            if(at<0)continue;
            String suffix=value.substring(at+aliasKey.length());
            if(suffix.startsWith("駅") || suffix.startsWith("station") || suffix.startsWith("バス停"))continue;
            return true;
        }
        return false;
    }

    static String landmarkKey(String value) {
        if (!hasText(value)) return "";
        return PUNCTUATION.matcher(Normalizer.normalize(value, Normalizer.Form.NFKC)).replaceAll("")
                .replace('东', '東').replace('國', '国')
                .replace('际', '際').replace('广', '広').replace('场', '場')
                .replace('桥', '橋').replace('镰', '鎌').replace('仓', '倉').replace('站', '駅')
                .replace('樂', '乐').replace('廳', '厅')
                .toLowerCase(Locale.ROOT);
    }

    final String imageUrl;
    final String location;
    final String episode;
    final String seconds;
    final String note;
    final String source;
    final String sourceUrl;
    final boolean candidate;
    final boolean pointFrame;

    private SceneReference(String imageUrl, String location, String episode, String seconds,
                           String note, String source, String sourceUrl, boolean candidate, boolean pointFrame) {
        this.imageUrl = imageUrl;
        this.location = location;
        this.episode = episode;
        this.seconds = seconds;
        this.note = note;
        this.source = source;
        this.sourceUrl = sourceUrl;
        this.candidate = candidate;
        this.pointFrame = pointFrame;
    }

    @Nullable
    static SceneReference forPoint(AnitabiApiClient.PointDetail point,
                                   @Nullable AnitabiApiClient.BangumiLiteResponse work, boolean candidate) {
        if (point == null) {
            return null;
        }
        String workId = work != null ? work.getId() : null;
        String displayName = hasText(point.getCn()) && hasText(point.getName())
                && !point.getCn().trim().equals(point.getName().trim())
                ? point.getCn().trim() + "（" + point.getName().trim() + "）"
                : hasText(point.getCn()) ? point.getCn().trim() : point.getName();
        HttpUrl image = pointImage(point.getImage());
        if (image == null && hasText(point.getId()) && work != null && work.getLitePoints() != null) {
            for (AnitabiApiClient.LitePoint lite : work.getLitePoints()) {
                if (lite != null && point.getId().equals(lite.getId())) {
                    String note = hasText(point.getMark()) ? point.getMark().trim() : clean(lite.getMark());
                    return anitabi(pointImage(lite.getImage()), workId, displayName,
                            hasText(point.getEp()) ? point.getEp() : lite.getEp(),
                            hasText(point.getS()) ? point.getS() : lite.getS(),
                            note, point.getOrigin(), point.getOriginURL(), candidate);
                }
            }
        }
        return anitabi(image, workId, displayName, point.getEp(), point.getS(),
                clean(point.getMark()), point.getOrigin(), point.getOriginURL(), candidate);
    }

    @Nullable
    static SceneReference forLitePoint(AnitabiApiClient.LitePoint point, boolean candidate) {
        return forLitePoint(point, null, candidate);
    }

    @Nullable
    static SceneReference forLitePoint(AnitabiApiClient.LitePoint point,
                                       @Nullable AnitabiApiClient.BangumiLiteResponse work,
                                       boolean candidate) {
        if (point == null) {
            return null;
        }
        String workId = work != null ? work.getId() : null;
        return anitabi(pointImage(point.getImage()), workId,
                hasText(point.getCn()) ? point.getCn() : point.getName(),
                point.getEp(), point.getS(), clean(point.getMark()), null, null, candidate);
    }

    @Nullable
    static SceneReference forWebImage(String imageUrl, String location) {
        HttpUrl image = webUrl(imageUrl);
        return image == null ? null : new SceneReference(image.toString(), location, null, null,
                null, null, null, false, false);
    }

    @Nullable
    private static SceneReference anitabi(@Nullable HttpUrl image, @Nullable String workId,
                                          String location, String episode, String seconds,
                                          @Nullable String note, String origin, String originUrl,
                                          boolean candidate) {
        if (image == null) {
            return null;
        }
        HttpUrl sourceUrl = webUrl(originUrl);
        String source = hasText(origin) ? "Anitabi · " + origin.trim() : "Anitabi";
        String bangumiId = resolveBangumiId(workId, image);
        String mapUrl = bangumiId != null
                ? "https://www.anitabi.cn/map?bangumiId=" + bangumiId
                : "https://www.anitabi.cn/map";
        return new SceneReference(image.toString(), location, episode, seconds, note, source,
                sourceUrl != null ? sourceUrl.toString() : mapUrl, candidate, true);
    }

    @Nullable
    private static String resolveBangumiId(@Nullable String workId, HttpUrl image) {
        if (hasText(workId) && workId.trim().matches("[0-9]+")) {
            return workId.trim();
        }
        List<String> path = image.pathSegments();
        if (path.size() >= 2 && "points".equals(path.get(0)) && path.get(1).matches("[0-9]+")) {
            return path.get(1);
        }
        return null;
    }

    @Nullable
    private static HttpUrl pointImage(String value) {
        HttpUrl url = webUrl(value);
        if (url == null || !url.isHttps() || !url.host().equals("image.anitabi.cn")) {
            return null;
        }
        List<String> path = url.pathSegments();
        if (path.size() >= 3
                && "points".equals(path.get(0))
                && path.get(1).matches("[0-9]+")
                && !path.get(2).isEmpty()) {
            return url.newBuilder().setQueryParameter("plan", "h360").build();
        }
        if (path.size() >= 2
                && "user".equals(path.get(0))
                && !path.get(path.size() - 1).isEmpty()) {
            return url.newBuilder().setQueryParameter("plan", "h360").build();
        }
        return null;
    }

    @Nullable
    private static HttpUrl webUrl(String value) {
        HttpUrl url = hasText(value) ? HttpUrl.parse(value.trim()) : null;
        return url != null && url.username().isEmpty() && url.password().isEmpty() ? url : null;
    }

    @Nullable
    private static String clean(@Nullable String value) {
        return hasText(value) ? value.trim() : null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
